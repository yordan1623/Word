package com.example.presentation.responsive

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Adaptive window width tiers following Material Design 3 canonical breakpoints:
 * - COMPACT: < 600.dp (phones portrait)
 * - MEDIUM: 600.dp .. 839.dp (phones landscape, foldables, small tablets portrait)
 * - EXPANDED: >= 840.dp (tablets landscape, large tablets, desktop/ChromeOS)
 */
enum class WindowWidthTier {
    COMPACT,
    MEDIUM,
    EXPANDED
}

/**
 * Pure, container-measured responsive layout specification derived from [BoxWithConstraints]
 * dimensions (never hardcoded screen pixels). Drives all adaptive restructuring across the
 * Start screen, Ribbon toolbar, Editor canvas + Tablet side panel, Reading Mode, and Preview dialogs.
 */
data class ResponsiveLayoutMetrics(
    val widthDp: Float,
    val heightDp: Float,
    val widthTier: WindowWidthTier,
    val isLandscapeViewport: Boolean,
    val isShortHeightLandscape: Boolean,
    val isPhoneLandscape: Boolean,
    val isTabletPortrait: Boolean,
    val isTabletLandscape: Boolean,
    val startSidebarWidthDp: Dp,
    val useExpandedStartSidebar: Boolean,
    val showTwoPaneStartDashboard: Boolean,
    val startTemplateColumns: Int,
    val showEditorSidePanelCapable: Boolean,
    val editorSidePanelWidthDp: Dp,
    val useCompactRibbonChrome: Boolean,
    val useSingleRowCompactRibbon: Boolean,
    val useWideRibbonLayout: Boolean,
    val maxPortraitPageWidthDp: Dp,
    val maxLandscapePageWidthDp: Dp,
    val useSideBySidePdfPreview: Boolean,
    val useSideBySideTemplateDialog: Boolean,
    val useReadingTwoPageSpread: Boolean,
    val readingMaxPageWidthDp: Dp
) {
    companion object {
        fun compute(widthDp: Float, heightDp: Float): ResponsiveLayoutMetrics {
            val safeW = widthDp.coerceAtLeast(240f)
            val safeH = heightDp.coerceAtLeast(240f)

            val tier = when {
                safeW >= 840f -> WindowWidthTier.EXPANDED
                safeW >= 600f -> WindowWidthTier.MEDIUM
                else -> WindowWidthTier.COMPACT
            }

            val isLandscape = safeW > safeH
            val isShortLandscape = isLandscape && safeH < 480f
            val isPhoneLandscape = isShortLandscape
            val isTabletPortrait = !isLandscape && safeW >= 600f
            val isTabletLandscape = isLandscape && safeW >= 840f && safeH >= 480f

            // Keep compact rail on short smartphone landscape so document cards & templates maximize width
            val useExpandedStartSidebar = safeW >= 600f && safeH >= 480f
            val startSidebarWidth = if (!useExpandedStartSidebar) {
                72.dp
            } else when {
                safeW >= 1024f -> 288.dp
                safeW >= 840f -> 264.dp
                else -> 236.dp
            }

            // Show templates & recent files side-by-side on wide tablet landscape start screens
            val showTwoPaneStartDashboard = safeW >= 920f && safeH >= 500f

            val startTemplateColumns = when {
                showTwoPaneStartDashboard && safeW >= 1200f -> 4
                showTwoPaneStartDashboard -> 3
                isPhoneLandscape && safeW >= 840f -> 4
                isPhoneLandscape -> 3
                safeW >= 900f -> 4
                safeW >= 600f -> 3
                else -> 2
            }

            // Tablet landscape & large portrait tablets have ample width for the collapsible Outline/Files side panel
            val showEditorSidePanelCapable = safeW >= 840f && safeH >= 480f
            val editorSidePanelWidth = when {
                safeW >= 1140f -> 272.dp
                safeW >= 960f -> 248.dp
                else -> 228.dp
            }

            val maxPortraitPageWidth = when {
                safeW >= 1100f -> 640.dp
                safeW >= 840f -> 600.dp
                else -> 560.dp
            }
            val maxLandscapePageWidth = when {
                safeW >= 1100f -> 820.dp
                safeW >= 840f -> 780.dp
                else -> 740.dp
            }

            return ResponsiveLayoutMetrics(
                widthDp = safeW,
                heightDp = safeH,
                widthTier = tier,
                isLandscapeViewport = isLandscape,
                isShortHeightLandscape = isShortLandscape,
                isPhoneLandscape = isPhoneLandscape,
                isTabletPortrait = isTabletPortrait,
                isTabletLandscape = isTabletLandscape,
                startSidebarWidthDp = startSidebarWidth,
                useExpandedStartSidebar = useExpandedStartSidebar,
                showTwoPaneStartDashboard = showTwoPaneStartDashboard,
                startTemplateColumns = startTemplateColumns,
                showEditorSidePanelCapable = showEditorSidePanelCapable,
                editorSidePanelWidthDp = editorSidePanelWidth,
                useCompactRibbonChrome = isShortLandscape,
                useSingleRowCompactRibbon = isPhoneLandscape,
                useWideRibbonLayout = tier == WindowWidthTier.EXPANDED && !isPhoneLandscape,
                maxPortraitPageWidthDp = maxPortraitPageWidth,
                maxLandscapePageWidthDp = maxLandscapePageWidth,
                useSideBySidePdfPreview = safeW >= 600f || isLandscape,
                useSideBySideTemplateDialog = safeW >= 680f,
                useReadingTwoPageSpread = safeW >= 840f && isLandscape && !isPhoneLandscape,
                readingMaxPageWidthDp = if (isTabletLandscape) 720.dp else 640.dp
            )
        }
    }

}
