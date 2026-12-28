package org.tsumugi.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import org.tsumugi.core.model.KanjiStrokeData
import org.tsumugi.core.nlp.KanjiStrokeEngine
import org.tsumugi.core.nlp.Point2D

enum class PracticeGuideMode {
    GUIDED,
    HINTS,
    RECALL,
}

/**
 * Interactive KanjiVG calligraphy canvas supporting both animated stroke-order playback
 * and real stroke-by-stroke user handwriting verification.
 */
@Composable
fun KanjiPracticeCanvas(
    strokeData: KanjiStrokeData,
    guideMode: PracticeGuideMode,
    completedStrokes: Int,
    animateTrigger: Int,
    onStrokeEvaluated: (matched: Boolean, wrongDirection: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEInk = LocalIsEInkMode.current
    val semantics = LocalTsumugiColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val inkColor = MaterialTheme.colorScheme.onSurface
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isEInk) 0.22f else 0.14f)
    val gridColor = semantics.subtleBorder
    val accentColor = MaterialTheme.colorScheme.primary
    val completedColor = semantics.knownMoss

    val parsedStrokes = remember(strokeData.literal) {
        strokeData.svgPaths.map { KanjiStrokeEngine.parseSvgPath(it, curveSteps = 12) }
    }

    var canvasPx by remember { mutableFloatStateOf(300f) }
    val activeDragPoints = remember { mutableStateListOf<Point2D>() }
    var isAnimating by remember { mutableStateOf(false) }
    val animProgress = remember { Animatable(0f) }
    var lastAnimTrigger by remember(strokeData.literal) { mutableStateOf(0) }
    var cancelAnimToken by remember(strokeData.literal) { mutableStateOf(0) }
    var wrongStrokeHintTrigger by remember { mutableStateOf(0) }
    val hintFlashAlpha = remember { Animatable(0f) }

    LaunchedEffect(wrongStrokeHintTrigger) {
        if (wrongStrokeHintTrigger > 0) {
            hintFlashAlpha.snapTo(1f)
            hintFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 1000, easing = LinearEasing))
        }
    }

    LaunchedEffect(animateTrigger, strokeData.literal, cancelAnimToken) {
        if (animateTrigger > lastAnimTrigger && parsedStrokes.isNotEmpty()) {
            lastAnimTrigger = animateTrigger
            isAnimating = true
            try {
                animProgress.snapTo(0f)
                val durationMs = if (isEInk) 1 else (parsedStrokes.size * 520).coerceIn(600, 6500)
                animProgress.animateTo(
                    targetValue = parsedStrokes.size.toFloat(),
                    animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
                )
            } finally {
                isAnimating = false
            }
        }
    }

    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(surfaceColor)
            .border(width = if (isEInk) 1.5.dp else 1.dp, color = gridColor, shape = shape)
            .onSizeChanged { canvasPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(strokeData.literal, completedStrokes) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (completedStrokes >= strokeData.strokeCount) return@detectDragGestures
                        if (isAnimating) {
                            isAnimating = false
                            cancelAnimToken += 1
                        }
                        activeDragPoints.clear()
                        activeDragPoints.add(Point2D(offset.x, offset.y))
                    },
                    onDrag = { change, _ ->
                        if (completedStrokes >= strokeData.strokeCount) return@detectDragGestures
                        change.consume()
                        activeDragPoints.add(Point2D(change.position.x, change.position.y))
                    },
                    onDragEnd = {
                        if (completedStrokes >= strokeData.strokeCount || activeDragPoints.isEmpty()) return@detectDragGestures
                        val drawn = activeDragPoints.toList()
                        activeDragPoints.clear()
                        val refVec = strokeData.vectors.getOrNull(completedStrokes) ?: return@detectDragGestures
                        val result = KanjiStrokeEngine.verifyUserStroke(
                            userPoints = drawn,
                            canvasSize = canvasPx,
                            referenceVector = refVec,
                        )
                        if (!result.matched) {
                            wrongStrokeHintTrigger += 1
                        }
                        onStrokeEvaluated(result.matched, result.wrongDirection)
                    },
                    onDragCancel = { activeDragPoints.clear() },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val scale = w / 109f

            // Traditional Japanese calligraphy cross-grid (genkoyoshi square)
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            drawLine(gridColor, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx(), pathEffect = dash)

            if (isAnimating) {
                val p = animProgress.value
                parsedStrokes.forEachIndexed { idx, pts ->
                    if (pts.size < 2) return@forEachIndexed
                    when {
                        idx + 1 <= p -> drawPolyline(pts, scale, inkColor, 7.5.dp.toPx())
                        idx < p -> {
                            val frac = (p - idx).coerceIn(0f, 1f)
                            val cut = (pts.size * frac).toInt().coerceIn(2, pts.size)
                            val sub = pts.subList(0, cut)
                            drawPolyline(sub, scale, accentColor, 8.dp.toPx())
                            val tip = sub.last()
                            drawCircle(accentColor, radius = 5.dp.toPx(), center = Offset(tip.x * scale, tip.y * scale))
                        }
                        else -> drawPolyline(pts, scale, guideColor, 6.dp.toPx())
                    }
                }
            } else {
                // Reference guides
                when (guideMode) {
                    PracticeGuideMode.GUIDED -> {
                        parsedStrokes.forEachIndexed { idx, pts ->
                            if (idx >= completedStrokes) {
                                val color = if (idx == completedStrokes) accentColor.copy(alpha = 0.28f) else guideColor
                                drawPolyline(pts, scale, color, 6.5.dp.toPx())
                            }
                        }
                    }
                    PracticeGuideMode.HINTS -> {
                        val nextPts = parsedStrokes.getOrNull(completedStrokes)
                        if (nextPts != null && nextPts.isNotEmpty()) {
                            drawCircle(
                                color = accentColor.copy(alpha = 0.75f),
                                radius = 6.dp.toPx(),
                                center = Offset(nextPts.first().x * scale, nextPts.first().y * scale),
                            )
                        }
                    }
                    PracticeGuideMode.RECALL -> Unit
                }

                // Completed verified strokes snapped crisply to authentic KanjiVG curves
                val strokeTint = if (completedStrokes >= strokeData.strokeCount) completedColor else inkColor
                for (k in 0 until completedStrokes.coerceAtMost(parsedStrokes.size)) {
                    drawPolyline(parsedStrokes[k], scale, strokeTint, 8.dp.toPx())
                }

                // Kanji Study Pro: flashing vermilion directional arrow guide when a stroke misses or reverses
                val flash = hintFlashAlpha.value
                if (flash > 0.02f) {
                    val targetPts = parsedStrokes.getOrNull(completedStrokes)
                    if (targetPts != null && targetPts.size >= 2) {
                        val errColor = Color(0xFFD9381E).copy(alpha = flash * 0.92f)
                        drawPolyline(targetPts, scale, errColor, 7.5.dp.toPx())
                        val pStart = Offset(targetPts.first().x * scale, targetPts.first().y * scale)
                        val pEnd = Offset(targetPts.last().x * scale, targetPts.last().y * scale)
                        val pPrev = Offset(targetPts[targetPts.lastIndex - 1].x * scale, targetPts[targetPts.lastIndex - 1].y * scale)
                        drawCircle(errColor, radius = 6.5.dp.toPx(), center = pStart)
                        val angle = kotlin.math.atan2((pEnd.y - pPrev.y).toDouble(), (pEnd.x - pPrev.x).toDouble())
                        val headLen = 14.dp.toPx()
                        val wing1 = Offset(
                            pEnd.x - (headLen * kotlin.math.cos(angle - 0.52)).toFloat(),
                            pEnd.y - (headLen * kotlin.math.sin(angle - 0.52)).toFloat(),
                        )
                        val wing2 = Offset(
                            pEnd.x - (headLen * kotlin.math.cos(angle + 0.52)).toFloat(),
                            pEnd.y - (headLen * kotlin.math.sin(angle + 0.52)).toFloat(),
                        )
                        drawLine(errColor, pEnd, wing1, strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(errColor, pEnd, wing2, strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                }

                // Highlight start dot of next stroke in GUIDED mode
                if (guideMode == PracticeGuideMode.GUIDED) {
                    parsedStrokes.getOrNull(completedStrokes)?.firstOrNull()?.let { start ->
                        drawCircle(
                            color = accentColor,
                            radius = 5.dp.toPx(),
                            center = Offset(start.x * scale, start.y * scale),
                        )
                    }
                }

                // User's live active brush stroke
                if (activeDragPoints.size >= 2) {
                    drawRawPolyline(activeDragPoints, accentColor, 8.dp.toPx())
                }
            }
        }
    }
}

/**
 * Multi-stroke freehand drawing pad for offline Kanji handwriting search in Dictionary.
 */
@Composable
fun HandwritingSearchPad(
    strokes: List<List<Point2D>>,
    onStrokeAdded: (List<Point2D>, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEInk = LocalIsEInkMode.current
    val semantics = LocalTsumugiColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val inkColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary
    val gridColor = semantics.subtleBorder

    var canvasPx by remember { mutableFloatStateOf(300f) }
    val activeDragPoints = remember { mutableStateListOf<Point2D>() }
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(surfaceColor)
            .border(width = if (isEInk) 1.5.dp else 1.dp, color = gridColor, shape = shape)
            .onSizeChanged { canvasPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        activeDragPoints.clear()
                        activeDragPoints.add(Point2D(offset.x, offset.y))
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        activeDragPoints.add(Point2D(change.position.x, change.position.y))
                    },
                    onDragEnd = {
                        val copy = activeDragPoints.toList()
                        activeDragPoints.clear()
                        if (copy.size >= 2) {
                            onStrokeAdded(copy, canvasPx)
                        }
                    },
                    onDragCancel = { activeDragPoints.clear() },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            drawLine(gridColor, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.dp.toPx(), pathEffect = dash)

            strokes.forEach { pts ->
                if (pts.size >= 2) drawRawPolyline(pts, inkColor, 7.dp.toPx())
            }
            if (activeDragPoints.size >= 2) {
                drawRawPolyline(activeDragPoints, accentColor, 7.5.dp.toPx())
            }
        }
    }
}

private fun DrawScope.drawPolyline(
    pts: List<Point2D>,
    scale: Float,
    color: Color,
    strokeWidth: Float,
) {
    if (pts.size < 2) return
    val path = Path().apply {
        moveTo(pts[0].x * scale, pts[0].y * scale)
        for (i in 1 until pts.size) {
            lineTo(pts[i].x * scale, pts[i].y * scale)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawRawPolyline(
    pts: List<Point2D>,
    color: Color,
    strokeWidth: Float,
) {
    if (pts.size < 2) return
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) {
            lineTo(pts[i].x, pts[i].y)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
