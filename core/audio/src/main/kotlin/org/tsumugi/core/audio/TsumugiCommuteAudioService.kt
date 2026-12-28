package org.tsumugi.core.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

data class CommuteQueueLine(
    val trackId: String,
    val trackTitle: String,
    val speaker: String,
    val jp: String,
    val reading: String,
    val ru: String,
    val audioKey: String,
)

data class CommuteQueueRequest(
    val lines: List<CommuteQueueLine>,
    val startIndex: Int = 0,
    val speed: Float = 1.0f,
    val shadowingPause: Boolean = false,
    val repeatLine: Boolean = false,
    val onSessionFinished: (suspend (charsHeard: Int, elapsedMs: Long) -> Unit)? = null,
)

data class CommutePlaybackState(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val trackId: String = "",
    val trackTitle: String = "",
    val lineIndex: Int = -1,
    val totalLines: Int = 0,
    val currentJp: String = "",
    val currentRu: String = "",
)

/**
 * Process-wide coordinator bridging Compose ViewModels and [TsumugiCommuteAudioService].
 * Keeps lock-screen MediaSession playback 100% synchronized with in-app UI state
 * and pauses cleanly if the user plays audio in Dictionary / Reader / SRS.
 */
object CommuteAudioController {
    private val _state = MutableStateFlow(CommutePlaybackState())
    val state: StateFlow<CommutePlaybackState> = _state.asStateFlow()

    // App-lifetime IO scope for persisting commute immersion even after the launching ViewModel is cleared.
    internal val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    internal var audioEngine: TsumugiAudioEngine? = null

    private val requestLock = Any()
    private var latestRequestId: Long = 0L
    private var pendingRequestPair: Pair<Long, CommuteQueueRequest>? = null

    @Volatile
    private var serviceRef: WeakReference<TsumugiCommuteAudioService>? = null

    internal fun attachService(service: TsumugiCommuteAudioService) {
        serviceRef = WeakReference(service)
    }

    internal fun detachService(service: TsumugiCommuteAudioService) {
        if (serviceRef?.get() === service) {
            serviceRef = null
        }
    }

    internal fun consumePendingRequest(requestId: Long): CommuteQueueRequest? = synchronized(requestLock) {
        val pair = pendingRequestPair ?: return null
        if (requestId > 0L && pair.first != requestId) return null
        pendingRequestPair = null
        pair.second
    }

    internal fun hasNewerRequest(requestId: Long): Boolean = synchronized(requestLock) {
        requestId > 0L && latestRequestId > requestId
    }

    fun startCommute(context: Context, engine: TsumugiAudioEngine, request: CommuteQueueRequest): Boolean {
        if (request.lines.isEmpty()) return false
        audioEngine = engine
        val reqId = synchronized(requestLock) {
            latestRequestId += 1L
            pendingRequestPair = latestRequestId to request
            latestRequestId
        }
        val intent = Intent(context.applicationContext, TsumugiCommuteAudioService::class.java).apply {
            action = TsumugiCommuteAudioService.ACTION_START
            putExtra(TsumugiCommuteAudioService.EXTRA_REQUEST_ID, reqId)
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.applicationContext.startForegroundService(intent)
            } else {
                context.applicationContext.startService(intent)
            }
            true
        }.getOrElse {
            synchronized(requestLock) {
                if (pendingRequestPair?.first == reqId) pendingRequestPair = null
            }
            _state.value = CommutePlaybackState()
            false
        }
    }

    fun stopCommute(context: Context) {
        if (!_state.value.isActive) return
        val intent = Intent(context.applicationContext, TsumugiCommuteAudioService::class.java).apply {
            action = TsumugiCommuteAudioService.ACTION_STOP
        }
        runCatching { context.applicationContext.startService(intent) }
    }

    /** Called by [TsumugiAudioEngine.speak]/[speakAndAwait] so in-app audio pauses background commute cleanly. */
    internal fun onExternalAudioStarted() {
        val svc = serviceRef?.get() ?: return
        if (_state.value.isActive && !_state.value.isPaused) {
            svc.pauseFromExternalAudio()
        }
    }

    internal fun updateState(transform: (CommutePlaybackState) -> CommutePlaybackState) {
        _state.update(transform)
    }
}

/**
 * Pure FOSS Foreground MediaSession Service for screen-off / lock-screen Japanese audio immersion.
 *
 * Uses its own isolated [MediaPlayer] (never racing with singleton [TsumugiAudioEngine]),
 * tracks active listening duration via monotonic elapsedRealtime (excluding paused intervals),
 * logs immersion via an app-lifetime IO scope (surviving ViewModel teardown), updates per-line
 * [CommuteQueueLine.trackTitle], guards Android 12-16 background foreground-promotion, and stops
 * cleanly if killed/detached or denied audio focus.
 */
class TsumugiCommuteAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var playbackJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    @Volatile
    private var dedicatedPlayer: MediaPlayer? = null
    private var pendingPlayerDone: CompletableDeferred<Unit>? = null

    private var currentRequest: CommuteQueueRequest? = null
    private var currentIndex: Int = 0
    private var isPaused: Boolean = false
    private var isInForeground: Boolean = false

    // Active playback timer using monotonic SystemClock.elapsedRealtime() (excludes paused time!)
    private var activeSegmentStartMs: Long = 0L
    private var accumulatedActiveMs: Long = 0L
    private var sessionCharsHeard: Int = 0

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pausePlayback()
            }
        }
    }
    private var noisyRegistered = false

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> pausePlayback()
        }
    }

    override fun onCreate() {
        super.onCreate()
        CommuteAudioController.attachService(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ensureNotificationChannel()
        initMediaSession()
        runCatching {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(noisyReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                registerReceiver(noisyReceiver, filter)
            }
            noisyRegistered = true
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val reqId = intent.getLongExtra(EXTRA_REQUEST_ID, -1L)
                val req = CommuteAudioController.consumePendingRequest(reqId)
                if (req == null || req.lines.isEmpty()) {
                    if (CommuteAudioController.hasNewerRequest(reqId) || currentRequest != null) {
                        // A newer ACTION_START intent is already queued or active; do not stop it.
                        return START_NOT_STICKY
                    }
                    promoteForeground(buildFallbackNotification())
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                flushSessionProgress()
                currentRequest = req
                currentIndex = req.startIndex.coerceIn(0, req.lines.lastIndex)
                accumulatedActiveMs = 0L
                activeSegmentStartMs = 0L
                sessionCharsHeard = 0
                isPaused = false
                val firstLine = req.lines[currentIndex]
                if (!promoteForeground(buildNotification(firstLine, currentIndex, req.lines.size, paused = false))) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                startPlaybackLoop()
            }
            ACTION_TOGGLE -> {
                if (currentRequest == null) {
                    stopSelfSafely()
                } else if (isPaused) {
                    resumePlayback()
                } else {
                    pausePlayback()
                }
            }
            ACTION_PREV -> {
                if (currentRequest == null) stopSelfSafely() else stepTrack(-1)
            }
            ACTION_NEXT -> {
                if (currentRequest == null) stopSelfSafely() else stepTrack(+1)
            }
            ACTION_STOP, null -> stopSelfSafely()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelfSafely()
        super.onTaskRemoved(rootIntent)
    }

    internal fun pauseFromExternalAudio() {
        serviceScope.launch { pausePlayback() }
    }

    private fun initMediaSession() {
        val session = MediaSession(this, "TsumugiCommuteAudio")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = resumePlayback()
            override fun onPause() = pausePlayback()
            override fun onSkipToNext() = stepTrack(+1)
            override fun onSkipToPrevious() = stepTrack(-1)
            override fun onStop() = stopSelfSafely()
        })
        session.isActive = true
        mediaSession = session
    }

    private fun requestFocus(): Boolean {
        val am = audioManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) ==
                AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusListener)
        }
    }

    private fun stopDedicatedPlayer() {
        pendingPlayerDone?.complete(Unit)
        pendingPlayerDone = null
        runCatching { dedicatedPlayer?.stop() }
        runCatching { dedicatedPlayer?.release() }
        dedicatedPlayer = null
    }

    private suspend fun playBundledAssetAndAwait(assetPath: String, rate: Float): Boolean {
        stopDedicatedPlayer()
        val done = CompletableDeferred<Unit>()
        pendingPlayerDone = done
        var created: MediaPlayer? = null
        val prepared = try {
            withContext(Dispatchers.IO) {
                runCatching {
                    val player = MediaPlayer().also { created = it }
                    assets.openFd(assetPath).use { afd ->
                        player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    player.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    player.setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (dedicatedPlayer === mp) dedicatedPlayer = null
                        done.complete(Unit)
                    }
                    player.setOnErrorListener { mp, _, _ ->
                        runCatching { mp.release() }
                        if (dedicatedPlayer === mp) dedicatedPlayer = null
                        done.complete(Unit)
                        true
                    }
                    player.prepare()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && kotlin.math.abs(rate - 1.0f) > 0.03f) {
                        runCatching {
                            player.playbackParams = PlaybackParams().setSpeed(rate.coerceIn(0.6f, 1.5f))
                        }
                    }
                    player
                }.onFailure {
                    runCatching { created?.release() }
                    created = null
                }.getOrNull()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            runCatching { created?.release() }
            if (pendingPlayerDone === done) pendingPlayerDone = null
            throw ce
        }
        if (prepared == null) {
            if (pendingPlayerDone === done) pendingPlayerDone = null
            return false
        }
        dedicatedPlayer = prepared
        return try {
            val started = runCatching {
                prepared.start()
                true
            }.getOrDefault(false)
            if (!started) return false
            done.await()
            true
        } finally {
            if (dedicatedPlayer === prepared) {
                runCatching { prepared.stop() }
                runCatching { prepared.release() }
                dedicatedPlayer = null
            }
            if (pendingPlayerDone === done) pendingPlayerDone = null
        }
    }

    private fun startActiveTimingSegment() {
        if (activeSegmentStartMs == 0L) {
            activeSegmentStartMs = SystemClock.elapsedRealtime()
        }
    }

    private fun pauseActiveTimingSegment() {
        if (activeSegmentStartMs > 0L) {
            accumulatedActiveMs += (SystemClock.elapsedRealtime() - activeSegmentStartMs).coerceAtLeast(0L)
            activeSegmentStartMs = 0L
        }
    }

    private fun startPlaybackLoop() {
        val req = currentRequest ?: return
        val engine = CommuteAudioController.audioEngine ?: run {
            stopSelfSafely()
            return
        }
        playbackJob?.cancel()
        stopDedicatedPlayer()
        if (!requestFocus()) {
            isPaused = true
            val linePaused = req.lines.getOrNull(currentIndex)
            if (linePaused != null) {
                publishNowPlaying(req, linePaused, currentIndex, paused = true)
            }
            return
        }
        isPaused = false
        startActiveTimingSegment()

        val lineNow = req.lines.getOrNull(currentIndex)
        if (lineNow != null && !isInForeground) {
            promoteForeground(buildNotification(lineNow, currentIndex, req.lines.size, paused = false))
        }

        playbackJob = serviceScope.launch {
            while (isActive && currentIndex in req.lines.indices) {
                val line = req.lines[currentIndex]
                publishNowPlaying(req, line, currentIndex, paused = false)

                val assetPath = withContext(Dispatchers.IO) {
                    engine.findBundledCourseAsset(line.audioKey, line.jp, line.reading)
                }
                val passes = if (req.repeatLine) 2 else 1
                for (pass in 0 until passes) {
                    if (!isActive || isPaused) break
                    val playedAsset = if (assetPath != null) {
                        playBundledAssetAndAwait(assetPath, req.speed)
                    } else {
                        false
                    }
                    if (!playedAsset && isActive && !isPaused) {
                        engine.speakAndAwait(
                            text = line.jp,
                            reading = line.reading,
                            rateOverride = req.speed,
                            audioKey = line.audioKey,
                            pauseCommute = false,
                        )
                    }
                    if (!isActive || isPaused) break
                    if (pass == 0) {
                        sessionCharsHeard += line.jp.length
                    }
                    delay(if (req.shadowingPause) 3000L else 550L)
                }
                if (!isActive || isPaused) return@launch
                currentIndex += 1
            }
            stopSelfSafely()
        }
    }

    private fun pausePlayback() {
        if (isPaused) return
        isPaused = true
        pauseActiveTimingSegment()
        playbackJob?.cancel()
        playbackJob = null
        stopDedicatedPlayer()
        CommuteAudioController.audioEngine?.stop(forceStopCommuteFallback = true)
        val req = currentRequest
        val line = req?.lines?.getOrNull(currentIndex)
        if (req != null && line != null) {
            publishNowPlaying(req, line, currentIndex, paused = true)
            if (isInForeground) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                    } else {
                        @Suppress("DEPRECATION")
                        stopForeground(false)
                    }
                }
                isInForeground = false
            }
        }
    }

    private fun resumePlayback() {
        if (currentRequest == null) {
            stopSelfSafely()
            return
        }
        if (!isPaused && playbackJob?.isActive == true) return
        startPlaybackLoop()
    }

    private fun stepTrack(delta: Int) {
        val req = currentRequest ?: run {
            stopSelfSafely()
            return
        }
        if (req.lines.isEmpty()) return
        currentIndex = (currentIndex + delta).coerceIn(0, req.lines.lastIndex)
        stopDedicatedPlayer()
        startPlaybackLoop()
    }

    private fun publishNowPlaying(
        req: CommuteQueueRequest,
        line: CommuteQueueLine,
        idx: Int,
        paused: Boolean,
    ) {
        CommuteAudioController.updateState {
            CommutePlaybackState(
                isActive = true,
                isPaused = paused,
                trackId = line.trackId,
                trackTitle = line.trackTitle,
                lineIndex = idx,
                totalLines = req.lines.size,
                currentJp = line.jp,
                currentRu = line.ru,
            )
        }

        val actions = PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_STOP

        mediaSession?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING,
                    idx.toLong() * 1000L,
                    if (paused) 0f else req.speed,
                )
                .build()
        )
        mediaSession?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "${line.trackTitle} (${idx + 1}/${req.lines.size})")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, line.jp)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "Tsumugi · Фоновое аудирование")
                .build()
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(NOTIFICATION_ID, buildNotification(line, idx, req.lines.size, paused))
    }

    private fun promoteForeground(notification: Notification): Boolean {
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
        isInForeground = ok
        return ok
    }

    private fun buildFallbackNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Tsumugi · Аудирование")
            .build()
    }

    private fun buildNotification(
        line: CommuteQueueLine,
        idx: Int,
        totalLines: Int,
        paused: Boolean,
    ): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPi = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        fun actionPi(action: String, code: Int): PendingIntent =
            PendingIntent.getService(
                this,
                code,
                Intent(this, TsumugiCommuteAudioService::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val playPauseIcon = if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        val playPauseLabel = if (paused) "Продолжить" else "Пауза"

        builder
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("${line.trackTitle} · ${idx + 1}/$totalLines")
            .setContentText(line.jp)
            .setSubText(line.ru.take(60))
            .setOngoing(!paused)
            .setDeleteIntent(actionPi(ACTION_STOP, 5))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_previous, "Назад", actionPi(ACTION_PREV, 1)).build())
            .addAction(Notification.Action.Builder(playPauseIcon, playPauseLabel, actionPi(ACTION_TOGGLE, 2)).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_media_next, "Вперёд", actionPi(ACTION_NEXT, 3)).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Стоп", actionPi(ACTION_STOP, 4)).build())
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        if (contentPi != null) builder.setContentIntent(contentPi)
        return builder.build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Фоновое аудирование Tsumugi",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Управление воспроизведением диалогов и рассказов на экране блокировки"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun flushSessionProgress() {
        pauseActiveTimingSegment()
        val req = currentRequest ?: return
        val callback = req.onSessionFinished
        val chars = sessionCharsHeard
        val elapsed = accumulatedActiveMs
        sessionCharsHeard = 0
        accumulatedActiveMs = 0L
        if (callback != null && chars > 0 && elapsed >= 5_000L) {
            CommuteAudioController.persistenceScope.launch {
                runCatching { callback(chars, elapsed) }
            }
        }
    }

    private fun stopSelfSafely() {
        flushSessionProgress()
        playbackJob?.cancel()
        playbackJob = null
        stopDedicatedPlayer()
        abandonFocus()
        currentRequest = null
        CommuteAudioController.updateState { CommutePlaybackState() }
        if (isInForeground) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isInForeground = false
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
        stopSelf()
    }

    override fun onDestroy() {
        flushSessionProgress()
        CommuteAudioController.detachService(this)
        playbackJob?.cancel()
        stopDedicatedPlayer()
        abandonFocus()
        if (noisyRegistered) {
            runCatching { unregisterReceiver(noisyReceiver) }
            noisyRegistered = false
        }
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        currentRequest = null
        CommuteAudioController.updateState { CommutePlaybackState() }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "tsumugi_commute_audio"
        const val NOTIFICATION_ID = 6042
        const val EXTRA_REQUEST_ID = "org.tsumugi.audio.EXTRA_REQUEST_ID"
        const val ACTION_START = "org.tsumugi.audio.ACTION_START"
        const val ACTION_TOGGLE = "org.tsumugi.audio.ACTION_TOGGLE"
        const val ACTION_PREV = "org.tsumugi.audio.ACTION_PREV"
        const val ACTION_NEXT = "org.tsumugi.audio.ACTION_NEXT"
        const val ACTION_STOP = "org.tsumugi.audio.ACTION_STOP"
    }
}
