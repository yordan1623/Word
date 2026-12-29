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
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import java.util.Locale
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.RibbonBorder

/**
 * Diseño (Design & Page Layout) Ribbon Tab — Document Themes, Page Tints, Margins, Orientation & Spacing.
 */
@Composable
fun DesignRibbonTab(
    uiState: EditorUiState,
    actions: RibbonActions
) {
    val setup = uiState.document.pageSetup
    var showMargins by remember { mutableStateOf(false) }
    var showPageSize by remember { mutableStateOf(false) }
    var showPageTint by remember { mutableStateOf(false) }
    var showParaSpacing by remember { mutableStateOf(false) }

    val pageTints = listOf(
        0xFFFFFFFFL to "Blanco puro",
        0xFFFDF8EEL to "Marfil cálido",
        0xFFF4F6F9L to "Gris papel",
        0xFFF0F6FDL to "Azul hielo"
    )
    val paragraphSpacingPresets = listOf(
        Triple("Compacto", 2f, 3f),
        Triple("Normal", 4f, 6f),
        Triple("Amplio", 8f, 12f)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 28.dp, top = 5.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // GROUP 1: TEMAS DEL DOCUMENTO
        RibbonGroupSection(title = "Temas del documento") {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                DocumentThemePreset.entries.forEach { theme ->
                    ThemePreviewCard(
                        theme = theme,
                        isSelected = setup.themePreset == theme,
                        onClick = { actions.onApplyDocumentTheme(theme) }
                    )
                }
            }
        }

        // GROUP 2: FONDO Y ESPACIADO
        RibbonGroupSection(title = "Fondo y Espaciado") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    RibbonLargeAction(
                        icon = Icons.Filled.Palette,
                        label = "Color\npágina",
                        active = setup.pageBackgroundArgb != 0xFFFFFFFFL,
                        testTag = "design_page_color",
                        onClick = { showPageTint = true }
                    )
                    DropdownMenu(expanded = showPageTint, onDismissRequest = { showPageTint = false }) {
                        pageTints.forEach { (argb, label) ->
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
                                                .border(1.dp, RibbonBorder, CircleShape)
                                        )
                                        Text(label)
                                    }
                                },
                                onClick = {
                                    showPageTint = false
                                    actions.onSelectPageBackground(argb)
                                }
                            )
                        }
                    }
                }

                Box {
                    RibbonLargeAction(
                        icon = Icons.Filled.FormatLineSpacing,
                        label = "Espaciado",
                        active = false,
                        testTag = "design_paragraph_spacing",
                        onClick = { showParaSpacing = true }
                    )
                    DropdownMenu(expanded = showParaSpacing, onDismissRequest = { showParaSpacing = false }) {
                        paragraphSpacingPresets.forEach { (label, before, after) ->
                            DropdownMenuItem(
                                text = { Text("Espaciado $label") },
                                onClick = {
                                    showParaSpacing = false
                                    actions.onApplyParagraphSpacing(before, after)
                                }
                            )
                        }
                    }
                }

                RibbonLargeAction(
                    icon = Icons.AutoMirrored.Filled.FormatIndentIncrease,
                    label = "Sangría 1ª",
                    active = false,
                    testTag = "layout_first_line_indent",
                    onClick = actions.onToggleFirstLineIndent
                )
            }
        }

        // GROUP 3: CONFIGURAR PÁGINA
        RibbonGroupSection(title = "Configurar página", showTrailingDivider = false) {
            val palette = LocalWordPalette.current
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    RibbonLargeAction(
                        icon = Icons.Filled.Straighten,
                        label = "Márgenes\n${setup.marginPreset.labelEs}",
                        active = setup.hasCustomMargins,
                        testTag = "layout_margins",
                        onClick = { showMargins = true }
                    )
                    DropdownMenu(
                        expanded = showMargins,
                        onDismissRequest = { showMargins = false },
                        containerColor = palette.ribbonSurfaceElevated,
                        modifier = Modifier.width(248.dp)
                    ) {
                        val scale = setup.pageSize.marginScaleFactor
                        MarginPreset.entries.forEach { preset ->
                            val isSelected = !setup.hasCustomMargins && setup.marginPreset == preset
                            val hCm = String.format(Locale.forLanguageTag("es-ES"), "%.1f", preset.horizontalCm * scale)
                            val vCm = String.format(Locale.forLanguageTag("es-ES"), "%.1f", preset.verticalCm * scale)
                            DropdownMenuItem(
                                modifier = Modifier
                                    .background(if (isSelected) palette.ribbonActiveBg.copy(alpha = 0.55f) else Color.Transparent)
                                    .testTag("margin_preset_${preset.name.lowercase()}"),
                                text = {
                                    Column {
                                        Text(
                                            text = preset.labelEs,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Sup/Inf $vCm cm · Izq/Der $hCm cm",
                                            color = palette.ribbonIconMuted,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                },
                                trailingIcon = {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = palette.ribbonAccentText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    showMargins = false
                                    actions.onSelectMarginPreset(preset)
                                }
                            )
                        }
                    }
                }

                RibbonLargeAction(
                    icon = Icons.AutoMirrored.Filled.InsertDriveFile,
                    label = "Vertical",
                    active = setup.orientation == PageOrientation.PORTRAIT,
                    testTag = "layout_portrait",
                    onClick = { actions.onSelectOrientation(PageOrientation.PORTRAIT) }
                )

                RibbonLargeAction(
                    icon = Icons.Filled.ViewAgenda,
                    label = "Horizontal",
                    active = setup.orientation == PageOrientation.LANDSCAPE,
                    testTag = "layout_landscape",
                    onClick = { actions.onSelectOrientation(PageOrientation.LANDSCAPE) }
                )

                Box {
                    RibbonLargeAction(
                        icon = Icons.Filled.ViewDay,
                        label = "Tamaño\n${setup.pageSize.shortLabelEs}",
                        active = false,
                        testTag = "layout_page_size",
                        onClick = { showPageSize = true }
                    )
                    DropdownMenu(
                        expanded = showPageSize,
                        onDismissRequest = { showPageSize = false },
                        containerColor = palette.ribbonSurfaceElevated,
                        modifier = Modifier.width(276.dp)
                    ) {
                        PageSizePreset.entries.forEach { size ->
                            val isSelected = setup.pageSize == size
                            DropdownMenuItem(
                                modifier = Modifier
                                    .background(if (isSelected) palette.ribbonActiveBg.copy(alpha = 0.55f) else Color.Transparent)
                                    .testTag("page_size_${size.name.lowercase()}"),
                                text = {
                                    Column {
                                        Text(
                                            text = size.shortLabelEs,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = size.dimensionsSubtitleEs,
                                            color = palette.ribbonIconMuted,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                trailingIcon = {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = palette.ribbonAccentText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    showPageSize = false
                                    actions.onSelectPageSize(size)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    theme: DocumentThemePreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("design_theme_${theme.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .width(68.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(theme.primaryHeadingArgb))
            )
            Text(
                text = "Aa",
                fontFamily = DocumentFonts.resolve(theme.fontFamily),
                color = if (palette.isDark) palette.ribbonAccentText else Color(theme.primaryHeadingArgb),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = theme.labelEs,
                color = if (isSelected) palette.ribbonIconDefault else palette.ribbonIconMuted,
                fontSize = 9.5.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
