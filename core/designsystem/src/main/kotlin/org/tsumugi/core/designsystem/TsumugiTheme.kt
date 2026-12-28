package org.tsumugi.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.tsumugi.core.model.AppThemeMode

@Immutable
data class TsumugiSemanticColors(
    val knownMoss: Color,
    val learningIndigo: Color,
    val unknownVermilion: Color,
    val iPlusOneTint: Color,
    val pitchStroke: Color,
    val subtleBorder: Color,
    val heatmapEmpty: Color,
    val heatmapLow: Color,
    val heatmapMid: Color,
    val heatmapHigh: Color,
)

private val WashiLightScheme = lightColorScheme(
    primary = Color(0xFFB8432E),         // Shu Vermilion
    onPrimary = Color(0xFFFFFBF7),
    primaryContainer = Color(0xFFF6DCD5),
    onPrimaryContainer = Color(0xFF471108),
    secondary = Color(0xFF4A6B53),       // Matcha Moss
    onSecondary = Color(0xFFF7F4EE),
    secondaryContainer = Color(0xFFDCE7DF),
    onSecondaryContainer = Color(0xFF132A1B),
    tertiary = Color(0xFF2E4A62),        // Ai Indigo
    onTertiary = Color(0xFFF7F4EE),
    tertiaryContainer = Color(0xFFD6E2EC),
    onTertiaryContainer = Color(0xFF0E2030),
    background = Color(0xFFF7F4EE),      // Warm Washi Paper
    onBackground = Color(0xFF1C1B18),    // Sumi Ink
    surface = Color(0xFFF7F4EE),
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFEBE6DC),
    onSurfaceVariant = Color(0xFF555148),
    surfaceContainerLowest = Color(0xFFFFFDFA),
    surfaceContainerLow = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFEEE9DF),
    surfaceContainerHigh = Color(0xFFE7E1D5),
    surfaceContainerHighest = Color(0xFFE0D9CC),
    outline = Color(0xFFD4CEC2),
    outlineVariant = Color(0xFFE2DCD0),
)

private val SumiAmoledScheme = darkColorScheme(
    primary = Color(0xFFE2735E),
    onPrimary = Color(0xFF2B0A04),
    primaryContainer = Color(0xFF5A1E13),
    onPrimaryContainer = Color(0xFFFCE2DC),
    secondary = Color(0xFF7BA888),
    onSecondary = Color(0xFF0B2112),
    secondaryContainer = Color(0xFF213A29),
    onSecondaryContainer = Color(0xFFD5E9DA),
    tertiary = Color(0xFF7FA8CA),
    onTertiary = Color(0xFF0B1E2E),
    tertiaryContainer = Color(0xFF1F364A),
    onTertiaryContainer = Color(0xFFD5E5F3),
    background = Color(0xFF000000),      // True AMOLED Black
    onBackground = Color(0xFFECE8DF),
    surface = Color(0xFF0E0E0C),
    onSurface = Color(0xFFECE8DF),
    surfaceVariant = Color(0xFF1A1916),
    onSurfaceVariant = Color(0xFFAFA99D),
    surfaceContainerLowest = Color(0xFF050504),
    surfaceContainerLow = Color(0xFF121210),
    surfaceContainer = Color(0xFF171614),
    surfaceContainerHigh = Color(0xFF201F1B),
    surfaceContainerHighest = Color(0xFF2A2823),
    outline = Color(0xFF3A3731),
    outlineVariant = Color(0xFF282622),
)

private val EInkScheme = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF222222),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEEEEEE),
    onSecondaryContainer = Color(0xFF000000),
    tertiary = Color(0xFF333333),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE8E8E8),
    onTertiaryContainer = Color(0xFF000000),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF2F2F2),
    onSurfaceVariant = Color(0xFF111111),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F8F8),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEAEAEA),
    surfaceContainerHighest = Color(0xFFE0E0E0),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF333333),
)

private val WashiSemantics = TsumugiSemanticColors(
    knownMoss = Color(0xFF34573E),
    learningIndigo = Color(0xFF2E4A62),
    unknownVermilion = Color(0xFFB8432E),
    iPlusOneTint = Color(0x33D9A441),
    pitchStroke = Color(0xFFB8432E),
    subtleBorder = Color(0xFFDAD3C6),
    heatmapEmpty = Color(0xFFE5DFD3),
    heatmapLow = Color(0xFFB7CBB8),
    heatmapMid = Color(0xFF799B81),
    heatmapHigh = Color(0xFF3F6149),
)

private val SumiSemantics = TsumugiSemanticColors(
    knownMoss = Color(0xFF7BA888),
    learningIndigo = Color(0xFF7FA8CA),
    unknownVermilion = Color(0xFFE2735E),
    iPlusOneTint = Color(0x33E3B341),
    pitchStroke = Color(0xFFE2735E),
    subtleBorder = Color(0xFF2C2A25),
    heatmapEmpty = Color(0xFF1C1B18),
    heatmapLow = Color(0xFF26422F),
    heatmapMid = Color(0xFF467554),
    heatmapHigh = Color(0xFF7BA888),
)

private val EInkSemantics = TsumugiSemanticColors(
    knownMoss = Color(0xFF444444),
    learningIndigo = Color(0xFF222222),
    unknownVermilion = Color(0xFF000000),
    iPlusOneTint = Color(0xFFDDDDDD),
    pitchStroke = Color(0xFF000000),
    subtleBorder = Color(0xFF000000),
    heatmapEmpty = Color(0xFFFFFFFF),
    heatmapLow = Color(0xFFCCCCCC),
    heatmapMid = Color(0xFF666666),
    heatmapHigh = Color(0xFF000000),
)

val LocalTsumugiColors = staticCompositionLocalOf { WashiSemantics }
val LocalIsEInkMode = staticCompositionLocalOf { false }

private val TsumugiTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun TsumugiTheme(
    themeMode: AppThemeMode = AppThemeMode.WASHI_LIGHT,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.WASHI_LIGHT -> WashiLightScheme
        AppThemeMode.SUMI_AMOLED -> SumiAmoledScheme
        AppThemeMode.E_INK -> EInkScheme
    }
    val semantics = when (themeMode) {
        AppThemeMode.WASHI_LIGHT -> WashiSemantics
        AppThemeMode.SUMI_AMOLED -> SumiSemantics
        AppThemeMode.E_INK -> EInkSemantics
    }
    val isEInk = themeMode == AppThemeMode.E_INK

    CompositionLocalProvider(
        LocalTsumugiColors provides semantics,
        LocalIsEInkMode provides isEInk,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TsumugiTypography,
            content = content,
        )
    }
}

@Composable
fun tsumugiCardBorder(): BorderStroke {
    val isEInk = LocalIsEInkMode.current
    val colors = LocalTsumugiColors.current
    return BorderStroke(
        width = if (isEInk) 1.5.dp else 1.dp,
        color = colors.subtleBorder,
    )
}
