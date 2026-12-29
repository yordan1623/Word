package com.example.presentation.ribbon

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableOfContentsBlock
import com.example.presentation.state.EditorUiState

@Composable
fun ReferencesRibbonTab(
    uiState: EditorUiState,
    actions: RibbonActions
) {
    val config = uiState.document.academicConfig
    val style = config.style
    val existingToc = uiState.document.blocks.filterIsInstance<TableOfContentsBlock>().firstOrNull()
    var showQuickInsertMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Group 0: Tabla de contenido (Índice automático)
        RibbonGroupSection(title = "Tabla de contenido") {
            RibbonLargeAction(
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                label = when {
                    existingToc?.isOutdated == true -> "Tabla de\ncontenido (!)"
                    existingToc != null -> "Tabla de\ncontenido"
                    else -> "Tabla de\ncontenido"
                },
                active = existingToc != null,
                testTag = "ref_table_of_contents",
                onClick = actions.onOpenTocOptions
            )
        }

        // Group 1: Formato académico (APA 7 / Vancouver) & Numeración de páginas
        RibbonGroupSection(title = "Formato académico") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.School,
                    label = if (style == AcademicFormatStyle.NONE) "APA 7 /\nVancouver" else "Estilo:\n${style.labelEs}",
                    active = style != AcademicFormatStyle.NONE,
                    testTag = "ref_academic_setup",
                    onClick = actions.onOpenAcademicSetup
                )
                RibbonLargeAction(
                    icon = Icons.Filled.FormatListNumbered,
                    label = "Núm. de\npágina",
                    active = uiState.document.pageSetup.showPageNumbers,
                    testTag = "ref_toggle_page_numbers",
                    onClick = actions.onTogglePageNumbers
                )
            }
        }

        // Group 2: Citas y Fuentes
        RibbonGroupSection(title = "Citas y Referencias") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box {
                    RibbonLargeAction(
                        icon = Icons.Filled.FormatQuote,
                        label = "Insertar\ncita",
                        active = false,
                        testTag = "ref_insert_citation",
                        onClick = {
                            if (config.sources.isEmpty()) {
                                actions.onOpenCitationManager()
                            } else {
                                showQuickInsertMenu = true
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = showQuickInsertMenu,
                        onDismissRequest = { showQuickInsertMenu = false }
                    ) {
                        config.sources.forEach { source ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${source.authors} (${source.year}) — ${source.title}",
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                },
                                onClick = {
                                    showQuickInsertMenu = false
                                    actions.onInsertQuickCitation(source.id)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("+ Registrar o gestionar fuentes...", fontSize = 12.sp) },
                            onClick = {
                                showQuickInsertMenu = false
                                actions.onOpenCitationManager()
                            }
                        )
                    }
                }
                RibbonLargeAction(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    label = "Fuentes\n(${config.sources.size})",
                    active = false,
                    testTag = "ref_manage_sources",
                    onClick = actions.onOpenCitationManager
                )
            }
        }

        // Group 3: Niveles de Título (APA 1-5)
        RibbonGroupSection(title = "Niveles de título") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RibbonTextToggle(
                        label = "N1",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.HEADING_1,
                        contentDesc = "Título Nivel 1",
                        testTag = "ref_heading_1",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.HEADING_1) }
                    )
                    RibbonTextToggle(
                        label = "N2",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.HEADING_2,
                        contentDesc = "Título Nivel 2",
                        testTag = "ref_heading_2",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.HEADING_2) }
                    )
                    RibbonTextToggle(
                        label = "N3",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.HEADING_3,
                        contentDesc = "Título Nivel 3",
                        testTag = "ref_heading_3",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.HEADING_3) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RibbonTextToggle(
                        label = "N4",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.HEADING_4,
                        contentDesc = "Título Nivel 4",
                        testTag = "ref_heading_4",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.HEADING_4) }
                    )
                    RibbonTextToggle(
                        label = "N5",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.HEADING_5,
                        contentDesc = "Título Nivel 5",
                        testTag = "ref_heading_5",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.HEADING_5) }
                    )
                    RibbonTextToggle(
                        label = "Normal",
                        active = uiState.activeParagraphStyle == ParagraphStyleType.NORMAL,
                        contentDesc = "Párrafo Normal",
                        testTag = "ref_heading_normal",
                        onClick = { actions.onApplyStylePreset(ParagraphStyleType.NORMAL) }
                    )
                }
            }
        }

        // Group 4: Reordenar párrafo (actualiza citas y referencias automáticamente)
        RibbonGroupSection(title = "Orden de párrafos", showTrailingDivider = false) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.ArrowUpward,
                    label = "Subir\npárrafo",
                    active = false,
                    testTag = "ref_move_paragraph_up",
                    onClick = { actions.onMoveActiveParagraph(-1) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.ArrowDownward,
                    label = "Bajar\npárrafo",
                    active = false,
                    testTag = "ref_move_paragraph_down",
                    onClick = { actions.onMoveActiveParagraph(1) }
                )
            }
        }
    }
}
