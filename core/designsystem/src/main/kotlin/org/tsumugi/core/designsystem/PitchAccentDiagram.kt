package org.tsumugi.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.tsumugi.core.nlp.KanaUtils

enum class PitchAccentCategory(val labelJp: String, val labelRu: String) {
    HEIBAN("平板", "Хэйбан"),
    ATAMADAKA("頭高", "Атамадака"),
    NAKADAKA("中高", "Накадака"),
    ODAKA("尾高", "Одака"),
}

data class PitchClassification(
    val category: PitchAccentCategory,
    val downstep: Int,
) {
    val compactBadge: String get() = "${category.labelJp}·$downstep"
}

private val FIRST_PITCH_NUMBER = Regex("\\d+")

/** Classifies a Kanjium numeric pitch pattern (0, 1, N) into Heiban/Atamadaka/Nakadaka/Odaka. */
fun classifyPitchAccent(reading: String, pitchPattern: String): PitchClassification? {
    val downstep = FIRST_PITCH_NUMBER.find(pitchPattern)?.value?.toIntOrNull() ?: return null
    val moraCount = KanaUtils.splitMorae(reading).size
    if (moraCount <= 0) return null
    val cat = when {
        downstep == 0 -> PitchAccentCategory.HEIBAN
        downstep == 1 -> PitchAccentCategory.ATAMADAKA
        downstep >= moraCount -> PitchAccentCategory.ODAKA
        else -> PitchAccentCategory.NAKADAKA
    }
    return PitchClassification(cat, downstep)
}

/**
 * Quiet AJT-inspired pitch tint for isolated headwords ONLY (never applied to sentences).
 * Automatically falls back to [Color.Unspecified] when disabled or in E-Ink monochrome mode.
 */
@Composable
fun pitchAccentTintColor(
    reading: String,
    pitchPattern: String,
    enabled: Boolean,
): Color {
    if (!enabled) return Color.Unspecified
    if (LocalIsEInkMode.current) return Color.Unspecified
    val semantics = LocalTsumugiColors.current
    val cls = classifyPitchAccent(reading, pitchPattern) ?: return Color.Unspecified
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when (cls.category) {
        PitchAccentCategory.HEIBAN -> semantics.learningIndigo
        PitchAccentCategory.ATAMADAKA -> MaterialTheme.colorScheme.primary
        PitchAccentCategory.NAKADAKA -> if (isDark) Color(0xFFE3B341) else Color(0xFF9E6814)
        PitchAccentCategory.ODAKA -> semantics.knownMoss
    }
}

/**
 * Renders an authentic Japanese pitch-accent diagram from a Kanjium numeric downstep index:
 *   0 -> Heiban (L-H-H-H + particle H)
 *   1 -> Atamadaka (H-L-L-L + particle L)
 *   N -> Nakadaka/Odaka (L-H..H[N] -> drop -> L)
 */
@Composable
fun PitchAccentDiagram(
    reading: String,
    pitchPattern: String,
    modifier: Modifier = Modifier,
    showPitchColor: Boolean = false,
) {
    val downstep = FIRST_PITCH_NUMBER.find(pitchPattern)?.value?.toIntOrNull()
    val morae = KanaUtils.splitMorae(reading)
    if (morae.isEmpty()) return

    val semantics = LocalTsumugiColors.current
    val isEInk = LocalIsEInkMode.current
    val classification = classifyPitchAccent(reading, pitchPattern)
    val accentTint = pitchAccentTintColor(reading, pitchPattern, enabled = showPitchColor)
    val strokeColor = if (showPitchColor && !isEInk && accentTint != Color.Unspecified) {
        accentTint
    } else {
        semantics.pitchStroke
    }
    val textColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (downstep == null) {
        Text(
            text = reading,
            style = MaterialTheme.typography.titleMedium,
            color = mutedColor,
            modifier = modifier,
        )
        return
    }

    // Include trailing particle slot (e.g. が) so Odaka vs Heiban is visually unmistakable
    val levels = List(morae.size + 1) { idx ->
        when {
            downstep == 0 -> idx >= 1
            downstep == 1 -> idx == 0
            else -> idx in 1 until downstep
        }
    }

    val cellWidth = if (morae.size >= 7) 28.dp else 34.dp
    val totalWidth = cellWidth * (morae.size + 1)

    Column(
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        Canvas(
            modifier = Modifier
                .width(totalWidth)
                .height(22.dp),
        ) {
            val stepPx = size.width / (morae.size + 1)
            val highY = 5.dp.toPx()
            val lowY = size.height - 5.dp.toPx()
            val dotRadius = 3.2.dp.toPx()

            val points = levels.mapIndexed { idx, isHigh ->
                Offset(
                    x = stepPx * idx + stepPx / 2f,
                    y = if (isHigh) highY else lowY,
                )
            }

            for (i in 0 until points.lastIndex) {
                drawLine(
                    color = strokeColor,
                    start = points[i],
                    end = points[i + 1],
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            points.forEachIndexed { idx, pt ->
                val isParticle = idx == points.lastIndex
                if (isParticle) {
                    // Open circle for following particle pitch
                    drawCircle(
                        color = strokeColor,
                        radius = dotRadius,
                        center = pt,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                } else {
                    drawCircle(
                        color = strokeColor,
                        radius = dotRadius,
                        center = pt,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            morae.forEachIndexed { idx, mora ->
                val isDownstepMora = downstep > 0 && idx == downstep - 1
                Text(
                    text = if (isDownstepMora) "${mora}ꜜ" else mora,
                    fontSize = 14.sp,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.width(cellWidth),
                )
            }
            Text(
                text = if (showPitchColor && !isEInk && classification != null) classification.compactBadge else "[$downstep]",
                fontSize = 11.sp,
                color = if (showPitchColor && !isEInk && accentTint != Color.Unspecified) accentTint else mutedColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
