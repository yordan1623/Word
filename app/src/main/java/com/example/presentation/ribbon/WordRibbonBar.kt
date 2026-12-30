package com.example.presentation.ribbon

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AiAssistAction
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextScript
import com.example.domain.model.ViewLayoutMode
import com.example.presentation.state.EditorUiState
import com.example.presentation.state.EditorWorkspaceMode
import com.example.presentation.state.RibbonTab
import com.example.ui.theme.LocalWordPalette

data class RibbonActions(
    val onSelectTab: (RibbonTab) -> Unit,
    val onToggleRibbonExpanded: () -> Unit,
    // Home (Inicio) actions
    val onSelectFontFamily: (String) -> Unit,
    val onSelectFontSize: (Float) -> Unit,
    val onStepFontSize: (Float) -> Unit,
    val onToggleBold: () -> Unit,
    val onToggleItalic: () -> Unit,
    val onToggleUnderline: () -> Unit,
    val onToggleStrikethrough: () -> Unit,
    val onToggleScript: (TextScript) -> Unit,
    val onSelectLetterSpacing: (Float) -> Unit,
    val onTransformCase: () -> Unit,
    val onSelectHighlight: (Long?) -> Unit,
    val onSelectTextColor: (Long) -> Unit,
    val onClearFormatting: () -> Unit,
    val onApplyStylePreset: (ParagraphStyleType) -> Unit,
    val onSelectAlignment: (TextAlignment) -> Unit,
    val onSelectLineSpacing: (Float) -> Unit,
    val onToggleList: (ListStyleType) -> Unit,
    val onChangeIndent: (Int) -> Unit,
    val onToggleFormatPainter: () -> Unit,
    val onToggleVoiceDictation: () -> Unit,
    // File (Archivo) actions
    val onOpenStartHome: () -> Unit,
    val onNewDocument: () -> Unit,
    val onNewFromTemplate: () -> Unit,
    val onImportDocx: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onSaveDocument: () -> Unit,
    val onOpenSaveAsDialog: () -> Unit,
    val onOpenRevisionHistory: () -> Unit,
    val onRenameDocument: () -> Unit,
    val onDuplicateDocument: () -> Unit,
    val onExportPdf: () -> Unit,
    val onBackupLibrary: () -> Unit = {},
    val onRestoreLibrary: () -> Unit = {},
    // Insert (Insertar) actions
    val onInsertImage: () -> Unit,
    val onInsertCoverHeader: () -> Unit,
    val onOpenTableDialog: () -> Unit,
    val onQuickInsertTable: () -> Unit,
    val onInsertMergedKpiTable: () -> Unit,
    val onInsertPageBreak: () -> Unit,
    val onInsertDivider: () -> Unit,
    val onInsertQuoteBlock: () -> Unit,
    val onInsertCalloutNote: () -> Unit,
    val onInsertDateStamp: () -> Unit,
    // Design (Diseño) actions
    val onApplyDocumentTheme: (DocumentThemePreset) -> Unit,
    val onSelectPageBackground: (Long) -> Unit,
    val onApplyParagraphSpacing: (Float, Float) -> Unit,
    val onSelectMarginPreset: (MarginPreset) -> Unit,
    val onSelectOrientation: (PageOrientation) -> Unit,
    val onSelectPageSize: (PageSizePreset) -> Unit,
    val onToggleFirstLineIndent: () -> Unit,
    // Review (Revisar) actions
    val onOpenWordStats: () -> Unit,
    val onToggleSearchBar: () -> Unit,
    val onRunProofing: () -> Unit,
    val onOpenLanguagePicker: () -> Unit,
    // References (Referencias / Tabla de contenido / APA 7 / Vancouver) actions
    val onOpenTocOptions: () -> Unit = {},
    val onOpenAcademicSetup: () -> Unit,
    val onOpenCitationManager: () -> Unit,
    val onInsertQuickCitation: (String) -> Unit,
    val onMoveActiveParagraph: (Int) -> Unit,
    val onTogglePageNumbers: () -> Unit,
    // AI Assistant (IA) actions
    val onOpenAiSettings: () -> Unit = {},
    val onLaunchAiAction: (AiAssistAction) -> Unit = {},
    val onToggleAiRealtimeGrammar: (Boolean) -> Unit = {},
    // View (Vista) actions
    val onSelectViewMode: (ViewLayoutMode) -> Unit,
    val onToggleRulers: () -> Unit,
    val onToggleReadingMode: () -> Unit,
    val onToggleFocusMode: () -> Unit,
    val onToggleDarkMode: () -> Unit,
    val onOpenShortcutsGuide: () -> Unit,
    val onSetZoom: (Int) -> Unit
)

@Composable
fun WordRibbonBar(
    uiState: EditorUiState,
    actions: RibbonActions,
    isCompactLandscape: Boolean = false,
    isWideTablet: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    Column(modifier = modifier.fillMaxWidth()) {
        // Desktop Tab Strip (Archivo | Inicio | Insertar | Diseño | Revisar | Vista)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.tabStripBg)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = if (isWideTablet) 10.dp else 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (isWideTablet) 4.dp else 0.dp)
            ) {
                RibbonTab.entries.forEach { tab ->
                    val isFileTab = tab == RibbonTab.FILE
                    val isSelected = !isFileTab && uiState.activeTab == tab && uiState.isRibbonExpanded
                    val tabBg = when {
                        isSelected -> palette.ribbonSurface
                        isFileTab -> Color.White.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    }
                    val tabTextColor = when {
                        isSelected -> palette.ribbonAccentText
                        isFileTab -> Color.White
                        else -> palette.tabInactiveText
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                            .background(tabBg)
                            .clickable { actions.onSelectTab(tab) }
                            .padding(
                                horizontal = if (isWideTablet) 16.dp else 12.dp,
                                vertical = if (isCompactLandscape) 5.dp else 8.dp
                            )
                            .testTag(tab.tag),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.labelEs,
                            color = tabTextColor,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = if (isWideTablet) 13.5.sp else 13.sp,
                                fontWeight = if (isSelected || isFileTab) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            if (isWideTablet) {
                val setup = uiState.document.pageSetup
                Text(
                    text = "${setup.pageSize.shortLabelEs} · ${setup.orientation.labelEs} · ${uiState.zoomPercent}%",
                    color = palette.tabInactiveText.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        // Collapsible Ribbon Surface
        AnimatedVisibility(
            visible = uiState.isRibbonExpanded,
            enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
            exit = shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.ribbonSurface)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (uiState.activeTab) {
                        RibbonTab.HOME -> HomeRibbonTab(
                            uiState = uiState,
                            actions = actions,
                            isCompactLandscape = isCompactLandscape
                        )
                        RibbonTab.INSERT -> InsertRibbonTab(actions)
                        RibbonTab.DESIGN -> DesignRibbonTab(uiState, actions)
                        RibbonTab.REFERENCES -> ReferencesRibbonTab(uiState, actions)
                        RibbonTab.FILE -> FileRibbonTab(actions)
                        RibbonTab.REVIEW -> ReviewRibbonTab(uiState, actions)
                        RibbonTab.AI_ASSISTANT -> AiRibbonTab(uiState, actions)
                        RibbonTab.VIEW -> ViewRibbonTab(uiState, actions)
                    }
                    HorizontalDivider(thickness = 1.dp, color = palette.ribbonBorder)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = actions.onToggleRibbonExpanded)
                        .padding(4.dp)
                        .testTag("ribbon_collapse_button"),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.cd_toggle_ribbon),
                        tint = palette.ribbonIconMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Compact Status Strip when Ribbon is collapsed
        if (!uiState.isRibbonExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.ribbonSurface)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .clickable(onClick = actions.onToggleRibbonExpanded)
                    .padding(horizontal = 12.dp, vertical = 3.dp)
                    .testTag("ribbon_expand_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${uiState.activeFormat.fontFamily} · ${uiState.activeFormat.fontSizePt.toInt()}pt · ${uiState.activeParagraphStyle.labelEs} · ${uiState.document.pageSetup.themePreset.labelEs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ribbonIconMuted
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.cd_toggle_ribbon),
                    tint = palette.ribbonIconMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = palette.ribbonBorder)
        }
    }
}

@Composable
private fun FileRibbonTab(actions: RibbonActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        RibbonLargeAction(Icons.Filled.Home, "Inicio", false, "file_start_home", actions.onOpenStartHome)
        RibbonLargeAction(Icons.Filled.UploadFile, "Importar\n.docx", false, "file_import_docx", actions.onImportDocx)
        RibbonLargeAction(Icons.Filled.Save, "Guardar", false, "file_save", actions.onSaveDocument)
        RibbonLargeAction(Icons.Filled.SaveAs, "Guardar\ncomo...", false, "file_save_as", actions.onOpenSaveAsDialog)
        RibbonLargeAction(Icons.Filled.PictureAsPdf, "Exportar\nPDF", false, "file_export_pdf", actions.onExportPdf)
        RibbonLargeAction(Icons.Filled.CreateNewFolder, "Nuevo", false, "file_new", actions.onNewDocument)
        RibbonLargeAction(Icons.AutoMirrored.Filled.NoteAdd, "Plantillas", false, "file_template", actions.onNewFromTemplate)
        RibbonLargeAction(Icons.Filled.FolderOpen, "Abrir local", false, "file_open", actions.onOpenLibrary)
        RibbonLargeAction(Icons.Filled.History, "Historial", false, "file_history", actions.onOpenRevisionHistory)
        RibbonLargeAction(Icons.Filled.DriveFileRenameOutline, "Renombrar", false, "file_rename", actions.onRenameDocument)
        RibbonLargeAction(Icons.Filled.ContentCopy, "Duplicar", false, "file_duplicate", actions.onDuplicateDocument)
        RibbonLargeAction(Icons.Filled.Backup, "Copia de\nseguridad", false, "file_backup_library", actions.onBackupLibrary)
        RibbonLargeAction(Icons.Filled.SettingsBackupRestore, "Restaurar\ncopia", false, "file_restore_library", actions.onRestoreLibrary)
    }
}

@Composable
private fun ReviewRibbonTab(uiState: EditorUiState, actions: RibbonActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonLargeAction(Icons.Filled.Spellcheck, "Ortografía", false, "review_proofing", actions.onRunProofing)
        RibbonLargeAction(Icons.Filled.TextFields, "Palabras\n(${uiState.stats.wordCount})", false, "review_word_count", actions.onOpenWordStats)
        RibbonLargeAction(Icons.Filled.FindReplace, "Buscar", uiState.isSearchBarVisible, "review_find_replace", actions.onToggleSearchBar)
        RibbonLargeAction(Icons.Filled.Language, "Idioma", false, "review_language", actions.onOpenLanguagePicker)
    }
}

@Composable
private fun ViewRibbonTab(uiState: EditorUiState, actions: RibbonActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RibbonLargeAction(
            icon = if (uiState.isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
            label = if (uiState.isDarkMode) "Modo\nClaro" else "Modo\nOscuro",
            active = uiState.isDarkMode,
            testTag = "view_dark_mode",
            onClick = actions.onToggleDarkMode
        )
        RibbonLargeAction(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            label = "Modo\nLectura",
            active = uiState.workspaceMode == EditorWorkspaceMode.READING,
            testTag = "view_reading_mode",
            onClick = actions.onToggleReadingMode
        )
        RibbonLargeAction(
            icon = Icons.Filled.CenterFocusStrong,
            label = "Modo\nEnfoque",
            active = uiState.workspaceMode == EditorWorkspaceMode.FOCUS,
            testTag = "view_focus_mode",
            onClick = actions.onToggleFocusMode
        )
        RibbonLargeAction(
            icon = Icons.AutoMirrored.Filled.InsertDriveFile,
            label = "Impresión",
            active = uiState.viewMode == ViewLayoutMode.PRINT_LAYOUT,
            testTag = "view_print_layout",
            onClick = { actions.onSelectViewMode(ViewLayoutMode.PRINT_LAYOUT) }
        )
        RibbonLargeAction(
            icon = Icons.Filled.ViewDay,
            label = "Continuo",
            active = uiState.viewMode == ViewLayoutMode.CONTINUOUS_FLOW,
            testTag = "view_continuous_flow",
            onClick = { actions.onSelectViewMode(ViewLayoutMode.CONTINUOUS_FLOW) }
        )
        RibbonLargeAction(
            icon = Icons.Filled.Straighten,
            label = "Reglas",
            active = uiState.document.pageSetup.showRulers,
            testTag = "view_toggle_rulers",
            onClick = actions.onToggleRulers
        )
        RibbonLargeAction(
            icon = Icons.Filled.ZoomIn,
            label = "Zoom 100%",
            active = uiState.zoomPercent == 100,
            testTag = "view_zoom_100",
            onClick = { actions.onSetZoom(100) }
        )
        RibbonLargeAction(
            icon = Icons.Filled.ZoomIn,
            label = "Zoom 125%",
            active = uiState.zoomPercent == 125,
            testTag = "view_zoom_125",
            onClick = { actions.onSetZoom(125) }
        )
        RibbonLargeAction(
            icon = Icons.Filled.Keyboard,
            label = "Atajos y\nGestos",
            active = false,
            testTag = "view_shortcuts_guide",
            onClick = actions.onOpenShortcutsGuide
        )
    }
}
