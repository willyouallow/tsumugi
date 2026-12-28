package org.tsumugi.core.nlp

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin

class SpeechPitchTest {
    @Test fun silenceHasNoScore() {
        val silent = SpeechPitch.analyze(ShortArray(16000)).first
        assertTrue(silent.isEmpty())
        assertNull(SpeechPitch.similarity(silent, silent))
    }

    @Test fun slowerRisingToneBeatsFallingTone() {
        fun tone(size: Int) = ShortArray(size) { i ->
            (15000 * sin(2 * Math.PI * i * (140.0 + 60.0 * i / size) / 16000)).toInt().toShort()
        }
        val reference = SpeechPitch.analyze(tone(16000)).first
        val slower = SpeechPitch.analyze(tone(20000)).first
        assertTrue(reference.size > 30 && reference.first() < reference.last())
        assertEquals(100, SpeechPitch.similarity(reference, reference))
        assertTrue(SpeechPitch.similarity(slower, reference)!! > SpeechPitch.similarity(slower.reversed(), reference)!!)
    }
}
