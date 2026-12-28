package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class WordStudioPalette(
    val isDark: Boolean,
    val chromeTopStart: Color,
    val chromeTopEnd: Color,
    val tabStripBg: Color,
    val tabInactiveText: Color,
    val ribbonSurface: Color,
    val ribbonSurfaceElevated: Color,
    val ribbonBorder: Color,
    val ribbonActiveBg: Color,
    val ribbonActiveBorder: Color,
    val ribbonIconDefault: Color,
    val ribbonIconMuted: Color,
    val ribbonAccentText: Color,
    val workspaceCanvas: Color,
    val rulerOuterBg: Color,
    val rulerMarginBg: Color,
    val rulerActiveTrack: Color,
    val statusBarBg: Color,
    val statusBarDivider: Color,
    val paperSurface: Color,
    val paperInkPrimary: Color,
    val paperHeadingTint: Color,
    val paperSubtitleTint: Color,
    val paperTableHeaderBg: Color,
    val paperTableBandBg: Color,
    val paperTableBorder: Color,
    val cursorColor: Color
)

val LightWordPalette = WordStudioPalette(
    isDark = false,
    chromeTopStart = WordBlueDark,
    chromeTopEnd = WordBluePrimary,
    tabStripBg = WordBluePrimary,
    tabInactiveText = WordBlueOnPrimary.copy(alpha = 0.92f),
    ribbonSurface = RibbonSurface,
    ribbonSurfaceElevated = RibbonSurfaceElevated,
    ribbonBorder = RibbonBorder,
    ribbonActiveBg = RibbonActiveBg,
    ribbonActiveBorder = RibbonActiveBorder,
    ribbonIconDefault = RibbonIconDefault,
    ribbonIconMuted = RibbonIconMuted,
    ribbonAccentText = WordBluePrimary,
    workspaceCanvas = WorkspaceCanvasDark,
    rulerOuterBg = Color(0xFF23262B),
    rulerMarginBg = WorkspaceRulerBg,
    rulerActiveTrack = WorkspaceRulerActiveTrack,
    statusBarBg = WorkspaceStatusBarBg,
    statusBarDivider = Color(0xFF313339),
    paperSurface = PaperSurface,
    paperInkPrimary = PaperInkPrimary,
    paperHeadingTint = PaperHeadingBlue,
    paperSubtitleTint = PaperSubtitleSlate,
    paperTableHeaderBg = PaperTableHeaderBg,
    paperTableBandBg = Color(0xFFF7F9FC),
    paperTableBorder = PaperTableBorder,
    cursorColor = WordBluePrimary
)

val DarkWordPalette = WordStudioPalette(
    isDark = true,
    chromeTopStart = Color(0xFF10151F),
    chromeTopEnd = Color(0xFF172030),
    tabStripBg = Color(0xFF172030),
    tabInactiveText = Color(0xFFC5D0E0),
    ribbonSurface = Color(0xFF1D222A),
    ribbonSurfaceElevated = Color(0xFF262D38),
    ribbonBorder = Color(0xFF364050),
    ribbonActiveBg = Color(0xFF243B5C),
    ribbonActiveBorder = Color(0xFF64A4FF),
    ribbonIconDefault = Color(0xFFE5EAF3),
    ribbonIconMuted = Color(0xFF9AA6BA),
    ribbonAccentText = Color(0xFF82BAFF),
    workspaceCanvas = Color(0xFF101318),
    rulerOuterBg = Color(0xFF13161C),
    rulerMarginBg = Color(0xFF1B2029),
    rulerActiveTrack = Color(0xFF2B3342),
    statusBarBg = Color(0xFF12151B),
    statusBarDivider = Color(0xFF28303E),
    paperSurface = Color(0xFF1E232B),
    paperInkPrimary = Color(0xFFE7ECF4),
    paperHeadingTint = Color(0xFF82BAFF),
    paperSubtitleTint = Color(0xFFA5B2C6),
    paperTableHeaderBg = Color(0xFF262F3E),
    paperTableBandBg = Color(0xFF222935),
    paperTableBorder = Color(0xFF4A5568),
    cursorColor = Color(0xFF82BAFF)
)

val LocalWordPalette = staticCompositionLocalOf { LightWordPalette }

private val WordStudioLightColorScheme = lightColorScheme(
    primary = WordBluePrimary,
    onPrimary = WordBlueOnPrimary,
    primaryContainer = WordBlueSurfaceTint,
    onPrimaryContainer = WordBlueDark,
    secondary = WordBlueLight,
    onSecondary = WordBlueOnPrimary,
    secondaryContainer = RibbonActiveBg,
    onSecondaryContainer = WordBlueDark,
    background = WorkspaceCanvasDark,
    onBackground = WorkspaceStatusText,
    surface = RibbonSurface,
    onSurface = RibbonIconDefault,
    surfaceVariant = RibbonSurfaceElevated,
    onSurfaceVariant = RibbonIconMuted,
    outline = RibbonBorder,
    outlineVariant = PaperTableBorder,
    error = AccentFontRed,
    onError = WordBlueOnPrimary
)

private val WordStudioDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7CB4FF),
    onPrimary = Color(0xFF0E213D),
    primaryContainer = Color(0xFF213A5E),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF8FB8F0),
    onSecondary = Color(0xFF10223A),
    secondaryContainer = Color(0xFF243B5C),
    onSecondaryContainer = Color(0xFFDCE9FF),
    background = Color(0xFF101318),
    onBackground = Color(0xFFE5EAF3),
    surface = Color(0xFF1D222A),
    onSurface = Color(0xFFE5EAF3),
    surfaceVariant = Color(0xFF262D38),
    onSurfaceVariant = Color(0xFF9AA6BA),
    outline = Color(0xFF3A4456),
    outlineVariant = Color(0xFF4A5568),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3E0A0A)
)

val WordStudioShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun WordStudioTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkWordPalette else LightWordPalette
    val colorScheme = if (darkTheme) WordStudioDarkColorScheme else WordStudioLightColorScheme

    CompositionLocalProvider(LocalWordPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WordStudioTypography,
            shapes = WordStudioShapes,
            content = content
        )
    }
}
