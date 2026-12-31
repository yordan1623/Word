package com.example.presentation.ribbon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ListStyleType
import java.util.Locale
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextScript
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.AccentFontRed
import com.example.ui.theme.AccentHighlightYellow
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.RibbonBorder

/**
 * Inicio (Home) Ribbon Tab — Advanced character typography, styles gallery, and paragraph layout.
 */
@Composable
fun HomeRibbonTab(
    uiState: EditorUiState,
    actions: RibbonActions,
    isCompactLandscape: Boolean = false
) {
    val fmt = uiState.activeFormat
    var showSizeMenu by remember { mutableStateOf(false) }
    var showTrackingMenu by remember { mutableStateOf(false) }
    var showHighlightMenu by remember { mutableStateOf(false) }
    var showColorMenu by remember { mutableStateOf(false) }
    var showSpacingMenu by remember { mutableStateOf(false) }

    val fontSizes = listOf(9f, 10f, 11f, 12f, 14f, 16f, 18f, 20f, 24f, 28f)
    val trackingOptions = listOf(
        (-0.3f) to "Ajustado (-0.3)",
        0f to "Normal (0.0)",
        0.8f to "Expandido (+0.8)",
        1.8f to "Amplio (+1.8)"
    )
    val textColors = listOf(
        0xFF1A1C20L to "Automático",
        0xFF1F497DL to "Azul Word",
        0xFFC62828L to "Rojo",
        0xFF2E7D32L to "Verde",
        0xFFE65100L to "Naranja",
        0xFF6A1B9AL to "Púrpura",
        0xFF535D6BL to "Gris pizarra"
    )
    val highlightColors = listOf(
        null to "Sin color",
        0xFFFFF176L to "Amarillo",
        0xFFB9F6CAL to "Verde menta",
        0xFF80D8FFL to "Cian",
        0xFFFFCDD2L to "Rosa suave"
    )

    if (isCompactLandscape) {
        val palette = LocalWordPalette.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 8.dp, end = 36.dp, top = 2.dp, bottom = 2.dp)
                .testTag("compact_landscape_home_ribbon"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FontFamilyPickerControl(
                selectedFontFamily = fmt.fontFamily,
                onSelectFontFamily = actions.onSelectFontFamily
            )

            Box {
                RibbonDropdownField(
                    text = "${fmt.fontSizePt.toInt()}pt",
                    widthDp = 50,
                    testTag = "ribbon_font_size",
                    onClick = { showSizeMenu = true }
                )
                DropdownMenu(expanded = showSizeMenu, onDismissRequest = { showSizeMenu = false }) {
                    fontSizes.forEach { pt ->
                        DropdownMenuItem(
                            text = { Text("${pt.toInt()} pt") },
                            onClick = {
                                showSizeMenu = false
                                actions.onSelectFontSize(pt)
                            }
                        )
                    }
                }
            }

            RibbonIconToggle(
                icon = Icons.Filled.FormatBold,
                active = fmt.isBold,
                contentDesc = stringResource(R.string.cd_bold),
                testTag = "ribbon_bold",
                onClick = actions.onToggleBold
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatItalic,
                active = fmt.isItalic,
                contentDesc = stringResource(R.string.cd_italic),
                testTag = "ribbon_italic",
                onClick = actions.onToggleItalic
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatUnderlined,
                active = fmt.isUnderline,
                contentDesc = stringResource(R.string.cd_underline),
                testTag = "ribbon_underline",
                onClick = actions.onToggleUnderline
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatStrikethrough,
                active = fmt.isStrikethrough,
                contentDesc = stringResource(R.string.cd_strikethrough),
                testTag = "ribbon_strike",
                onClick = actions.onToggleStrikethrough
            )

            Box {
                RibbonColorSwatchButton(
                    label = "ab",
                    indicatorColor = fmt.highlightColorArgb?.let { Color(it) } ?: AccentHighlightYellow,
                    contentDesc = stringResource(R.string.cd_highlight_color),
                    testTag = "ribbon_highlight",
                    onClick = { showHighlightMenu = true }
                )
                DropdownMenu(expanded = showHighlightMenu, onDismissRequest = { showHighlightMenu = false }) {
                    highlightColors.forEach { (argb, label) ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(argb?.let { Color(it) } ?: Color.White)
                                            .border(1.dp, RibbonBorder, CircleShape)
                                    )
                                    Text(label)
                                }
                            },
                            onClick = {
                                showHighlightMenu = false
                                actions.onSelectHighlight(argb)
                            }
                        )
                    }
                }
            }

            Box {
                RibbonColorSwatchButton(
                    label = "A",
                    indicatorColor = if (fmt.textColorArgb == 0xFF1A1C20L) AccentFontRed else Color(fmt.textColorArgb),
                    contentDesc = stringResource(R.string.cd_font_color),
                    testTag = "ribbon_text_color",
                    onClick = { showColorMenu = true }
                )
                DropdownMenu(expanded = showColorMenu, onDismissRequest = { showColorMenu = false }) {
                    textColors.forEach { (argb, label) ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                    )
                                    Text(label)
                                }
                            },
                            onClick = {
                                showColorMenu = false
                                actions.onSelectTextColor(argb)
                            }
                        )
                    }
                }
            }

            RibbonIconToggle(
                icon = Icons.Filled.FormatClear,
                active = false,
                contentDesc = stringResource(R.string.cd_clear_format),
                testTag = "ribbon_clear_format",
                onClick = actions.onClearFormatting
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(palette.ribbonBorder)
            )

            RibbonIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                active = uiState.activeAlignment == TextAlignment.LEFT,
                contentDesc = stringResource(R.string.cd_align_left),
                testTag = "ribbon_align_left",
                onClick = { actions.onSelectAlignment(TextAlignment.LEFT) }
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatAlignCenter,
                active = uiState.activeAlignment == TextAlignment.CENTER,
                contentDesc = stringResource(R.string.cd_align_center),
                testTag = "ribbon_align_center",
                onClick = { actions.onSelectAlignment(TextAlignment.CENTER) }
            )
            RibbonIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                active = uiState.activeAlignment == TextAlignment.RIGHT,
                contentDesc = stringResource(R.string.cd_align_right),
                testTag = "ribbon_align_right",
                onClick = { actions.onSelectAlignment(TextAlignment.RIGHT) }
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatAlignJustify,
                active = uiState.activeAlignment == TextAlignment.JUSTIFY,
                contentDesc = stringResource(R.string.cd_align_justify),
                testTag = "ribbon_align_justify",
                onClick = { actions.onSelectAlignment(TextAlignment.JUSTIFY) }
            )

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(palette.ribbonBorder)
            )

            RibbonIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                active = uiState.activeListType == ListStyleType.BULLET,
                contentDesc = stringResource(R.string.cd_bullet_list),
                testTag = "ribbon_bullet_list",
                onClick = { actions.onToggleList(ListStyleType.BULLET) }
            )
            RibbonIconToggle(
                icon = Icons.Filled.FormatListNumbered,
                active = uiState.activeListType == ListStyleType.NUMBERED,
                contentDesc = stringResource(R.string.cd_numbered_list),
                testTag = "ribbon_numbered_list",
                onClick = { actions.onToggleList(ListStyleType.NUMBERED) }
            )
            RibbonIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
                active = false,
                contentDesc = "Disminuir sangría",
                testTag = "ribbon_indent_dec",
                onClick = { actions.onChangeIndent(-1) }
            )
            RibbonIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                active = false,
                contentDesc = "Aumentar sangría",
                testTag = "ribbon_indent_inc",
                onClick = { actions.onChangeIndent(1) }
            )
            RibbonIconToggle(
                icon = if (uiState.isDictating) Icons.Filled.MicOff else Icons.Filled.Mic,
                active = uiState.isDictating,
                contentDesc = if (uiState.isDictating) "Detener dictado" else "Dictar por voz",
                testTag = "ribbon_dictate_button",
                onClick = actions.onToggleVoiceDictation
            )
        }
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 28.dp, top = 5.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // GROUP 1: FUENTE (Advanced Character Formatting)
        RibbonGroupSection(title = "Fuente") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Row 1: Font Family (Sans-serif / Serif / Monospace) | Font Size | A▲ | A▼
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FontFamilyPickerControl(
                        selectedFontFamily = fmt.fontFamily,
                        onSelectFontFamily = actions.onSelectFontFamily
                    )

                    Box {
                        RibbonDropdownField(
                            text = "${fmt.fontSizePt.toInt()}pt",
                            widthDp = 54,
                            testTag = "ribbon_font_size",
                            onClick = { showSizeMenu = true }
                        )
                        DropdownMenu(expanded = showSizeMenu, onDismissRequest = { showSizeMenu = false }) {
                            fontSizes.forEach { pt ->
                                DropdownMenuItem(
                                    text = { Text("${pt.toInt()} pt") },
                                    onClick = {
                                        showSizeMenu = false
                                        actions.onSelectFontSize(pt)
                                    }
                                )
                            }
                        }
                    }

                    RibbonTextToggle(
                        label = "A▲",
                        active = false,
                        contentDesc = stringResource(R.string.cd_increase_font),
                        testTag = "ribbon_font_up",
                        onClick = { actions.onStepFontSize(1f) }
                    )
                    RibbonTextToggle(
                        label = "A▼",
                        active = false,
                        contentDesc = stringResource(R.string.cd_decrease_font),
                        testTag = "ribbon_font_down",
                        onClick = { actions.onStepFontSize(-1f) }
                    )
                }

                // Row 2: B | I | U | S | x₂ | x²
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatBold,
                        active = fmt.isBold,
                        contentDesc = stringResource(R.string.cd_bold),
                        testTag = "ribbon_bold",
                        onClick = actions.onToggleBold
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatItalic,
                        active = fmt.isItalic,
                        contentDesc = stringResource(R.string.cd_italic),
                        testTag = "ribbon_italic",
                        onClick = actions.onToggleItalic
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatUnderlined,
                        active = fmt.isUnderline,
                        contentDesc = stringResource(R.string.cd_underline),
                        testTag = "ribbon_underline",
                        onClick = actions.onToggleUnderline
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatStrikethrough,
                        active = fmt.isStrikethrough,
                        contentDesc = stringResource(R.string.cd_strikethrough),
                        testTag = "ribbon_strike",
                        onClick = actions.onToggleStrikethrough
                    )
                    RibbonTextToggle(
                        label = "x₂",
                        active = fmt.script == TextScript.SUBSCRIPT,
                        contentDesc = stringResource(R.string.cd_subscript),
                        testTag = "ribbon_subscript",
                        onClick = { actions.onToggleScript(TextScript.SUBSCRIPT) }
                    )
                    RibbonTextToggle(
                        label = "x²",
                        active = fmt.script == TextScript.SUPERSCRIPT,
                        contentDesc = stringResource(R.string.cd_superscript),
                        testTag = "ribbon_superscript",
                        onClick = { actions.onToggleScript(TextScript.SUPERSCRIPT) }
                    )
                }

                // Row 3: Case (Aa) | Character Tracking (AV) | Highlight | Font Color | Clear
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RibbonTextToggle(
                        label = "Aa",
                        active = false,
                        contentDesc = stringResource(R.string.cd_text_case),
                        testTag = "ribbon_case",
                        onClick = actions.onTransformCase
                    )

                    Box {
                        RibbonTextToggle(
                            label = "AV",
                            active = fmt.letterSpacingSp != 0f,
                            contentDesc = "Espaciado entre caracteres",
                            testTag = "ribbon_letter_spacing",
                            onClick = { showTrackingMenu = true }
                        )
                        DropdownMenu(expanded = showTrackingMenu, onDismissRequest = { showTrackingMenu = false }) {
                            trackingOptions.forEach { (sp, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontWeight = if (fmt.letterSpacingSp == sp) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showTrackingMenu = false
                                        actions.onSelectLetterSpacing(sp)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        RibbonColorSwatchButton(
                            label = "ab",
                            indicatorColor = fmt.highlightColorArgb?.let { Color(it) } ?: AccentHighlightYellow,
                            contentDesc = stringResource(R.string.cd_highlight_color),
                            testTag = "ribbon_highlight",
                            onClick = { showHighlightMenu = true }
                        )
                        DropdownMenu(expanded = showHighlightMenu, onDismissRequest = { showHighlightMenu = false }) {
                            highlightColors.forEach { (argb, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(argb?.let { Color(it) } ?: Color.White)
                                                    .border(1.dp, RibbonBorder, CircleShape)
                                            )
                                            Text(label)
                                        }
                                    },
                                    onClick = {
                                        showHighlightMenu = false
                                        actions.onSelectHighlight(argb)
                                    }
                                )
                            }
                        }
                    }

                    Box {
                        RibbonColorSwatchButton(
                            label = "A",
                            indicatorColor = if (fmt.textColorArgb == 0xFF1A1C20L) AccentFontRed else Color(fmt.textColorArgb),
                            contentDesc = stringResource(R.string.cd_font_color),
                            testTag = "ribbon_text_color",
                            onClick = { showColorMenu = true }
                        )
                        DropdownMenu(expanded = showColorMenu, onDismissRequest = { showColorMenu = false }) {
                            textColors.forEach { (argb, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb))
                                            )
                                            Text(label)
                                        }
                                    },
                                    onClick = {
                                        showColorMenu = false
                                        actions.onSelectTextColor(argb)
                                    }
                                )
                            }
                        }
                    }

                    RibbonIconToggle(
                        icon = Icons.Filled.FormatClear,
                        active = false,
                        contentDesc = stringResource(R.string.cd_clear_format),
                        testTag = "ribbon_clear_format",
                        onClick = actions.onClearFormatting
                    )
                }
            }
        }

        // GROUP 2: ESTILOS + PÁRRAFO
        RibbonGroupSection(title = "Estilos y Párrafo", showTrailingDivider = true) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ParagraphStyleType.entries.forEach { style ->
                        StyleGalleryCard(
                            styleType = style,
                            isSelected = uiState.activeParagraphStyle == style,
                            headingTint = Color(uiState.document.pageSetup.themePreset.primaryHeadingArgb),
                            onClick = { actions.onApplyStylePreset(style) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    RibbonIconToggle(
                        icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                        active = uiState.activeAlignment == TextAlignment.LEFT,
                        contentDesc = stringResource(R.string.cd_align_left),
                        testTag = "ribbon_align_left",
                        onClick = { actions.onSelectAlignment(TextAlignment.LEFT) }
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatAlignCenter,
                        active = uiState.activeAlignment == TextAlignment.CENTER,
                        contentDesc = stringResource(R.string.cd_align_center),
                        testTag = "ribbon_align_center",
                        onClick = { actions.onSelectAlignment(TextAlignment.CENTER) }
                    )
                    RibbonIconToggle(
                        icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                        active = uiState.activeAlignment == TextAlignment.RIGHT,
                        contentDesc = stringResource(R.string.cd_align_right),
                        testTag = "ribbon_align_right",
                        onClick = { actions.onSelectAlignment(TextAlignment.RIGHT) }
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatAlignJustify,
                        active = uiState.activeAlignment == TextAlignment.JUSTIFY,
                        contentDesc = stringResource(R.string.cd_align_justify),
                        testTag = "ribbon_align_justify",
                        onClick = { actions.onSelectAlignment(TextAlignment.JUSTIFY) }
                    )

                    Box {
                        RibbonDropdownField(
                            text = String.format(Locale.US, "%.2f", uiState.activeLineSpacing).removeSuffix("0"),
                            widthDp = 50,
                            testTag = "ribbon_line_spacing",
                            onClick = { showSpacingMenu = true }
                        )
                        DropdownMenu(expanded = showSpacingMenu, onDismissRequest = { showSpacingMenu = false }) {
                            listOf(1.0f, 1.15f, 1.5f, 2.0f).forEach { sp ->
                                DropdownMenuItem(
                                    text = { Text("Interlineado $sp") },
                                    onClick = {
                                        showSpacingMenu = false
                                        actions.onSelectLineSpacing(sp)
                                    }
                                )
                            }
                        }
                    }

                    RibbonIconToggle(
                        icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                        active = uiState.activeListType == ListStyleType.BULLET,
                        contentDesc = stringResource(R.string.cd_bullet_list),
                        testTag = "ribbon_bullet_list",
                        onClick = { actions.onToggleList(ListStyleType.BULLET) }
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatListNumbered,
                        active = uiState.activeListType == ListStyleType.NUMBERED,
                        contentDesc = stringResource(R.string.cd_numbered_list),
                        testTag = "ribbon_numbered_list",
                        onClick = { actions.onToggleList(ListStyleType.NUMBERED) }
                    )
                    RibbonIconToggle(
                        icon = Icons.AutoMirrored.Filled.FormatIndentDecrease,
                        active = false,
                        contentDesc = "Disminuir sangría",
                        testTag = "ribbon_indent_dec",
                        onClick = { actions.onChangeIndent(-1) }
                    )
                    RibbonIconToggle(
                        icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                        active = false,
                        contentDesc = "Aumentar sangría",
                        testTag = "ribbon_indent_inc",
                        onClick = { actions.onChangeIndent(1) }
                    )
                    RibbonIconToggle(
                        icon = Icons.Filled.FormatPaint,
                        active = uiState.formatPainterFormat != null,
                        contentDesc = stringResource(R.string.cd_format_painter),
                        testTag = "ribbon_format_painter",
                        onClick = actions.onToggleFormatPainter
                    )
                }
            }
        }

        // GROUP 3: VOZ (Voice-to-Text Dictation)
        RibbonGroupSection(title = "Voz", showTrailingDivider = false) {
            RibbonLargeAction(
                icon = if (uiState.isDictating) Icons.Filled.MicOff else Icons.Filled.Mic,
                label = if (uiState.isDictating) "Detener" else "Dictar",
                active = uiState.isDictating,
                testTag = "ribbon_dictate_button",
                onClick = actions.onToggleVoiceDictation
            )
        }
    }
}

@Composable
private fun StyleGalleryCard(
    styleType: ParagraphStyleType,
    isSelected: Boolean,
    headingTint: Color,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("style_card_${styleType.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .width(72.dp)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val previewColor = when (styleType) {
                ParagraphStyleType.HEADING_1 -> if (palette.isDark) palette.paperHeadingTint else headingTint
                ParagraphStyleType.SUBTITLE -> palette.paperSubtitleTint
                else -> palette.ribbonIconDefault
            }
            Text(
                text = styleType.previewText,
                color = previewColor,
                fontSize = when (styleType) {
                    ParagraphStyleType.HEADING_1 -> 13.sp
                    ParagraphStyleType.HEADING_2 -> 12.sp
                    else -> 11.5.sp
                },
                fontWeight = when (styleType) {
                    ParagraphStyleType.HEADING_1,
                    ParagraphStyleType.HEADING_2,
                    ParagraphStyleType.HEADING_3,
                    ParagraphStyleType.HEADING_4,
                    ParagraphStyleType.HEADING_5 -> FontWeight.Bold
                    ParagraphStyleType.NORMAL -> FontWeight.SemiBold
                    else -> FontWeight.Normal
                },
                fontStyle = if (
                    styleType == ParagraphStyleType.SUBTITLE ||
                    styleType == ParagraphStyleType.QUOTE ||
                    styleType == ParagraphStyleType.HEADING_3 ||
                    styleType == ParagraphStyleType.HEADING_5
                ) {
                    FontStyle.Italic
                } else FontStyle.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = styleType.labelEs,
                color = palette.ribbonIconMuted,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
