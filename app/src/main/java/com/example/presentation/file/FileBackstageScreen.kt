package com.example.presentation.file

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueOnPrimary
import com.example.ui.theme.WordBluePrimary

/**
 * Full-screen dedicated File (Archivo / Backstage) view built with its own Material 3 Scaffold.
 *
 * - TopBar: Replicates the back button to return to the editor, clickable document title with
 *   save status, and quick-access toolbar icons.
 * - Body: Organizes the sidebar file options cleanly in the main workspace — single-column
 *   grouped menu on phones and two-pane sidebar + workspace detail panel on tablets/landscape.
 */
@Composable
fun FileBackstageScreen(
    uiState: EditorUiState,
    actions: FileBackstageActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    var selectedSection by rememberSaveable { mutableStateOf(FileBackstageSection.SAVE_EXPORT) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("file_backstage_screen"),
        containerColor = palette.ribbonSurface,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            FileBackstageTopAppBar(
                documentTitle = uiState.document.title,
                saveStatus = uiState.saveStatus,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                isDarkMode = uiState.isDarkMode,
                isAiActive = uiState.aiState.config.isAiActive,
                actions = actions
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        ) {
            val useTwoPaneLayout = maxWidth >= 680.dp

            if (useTwoPaneLayout) {
                FileBackstageTwoPaneBody(
                    uiState = uiState,
                    selectedSection = selectedSection,
                    onSelectSection = { selectedSection = it },
                    actions = actions
                )
            } else {
                FileBackstageCompactBody(
                    uiState = uiState,
                    actions = actions
                )
            }
        }
    }
}

@Composable
private fun FileBackstageCompactBody(
    uiState: EditorUiState,
    actions: FileBackstageActions
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 640.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "file_summary_banner") {
                FileDocumentSummaryBanner(
                    uiState = uiState,
                    onSaveAs = actions.onOpenSaveAsDialog,
                    onExportPdf = actions.onExportPdf
                )
            }

            item(key = "file_group_save_export") {
                SaveAndExportGroupCard(uiState = uiState, actions = actions)
            }

            item(key = "file_group_new_open") {
                NewAndOpenGroupCard(uiState = uiState, actions = actions)
            }

            item(key = "file_group_info") {
                DocumentInfoGroupCard(uiState = uiState, actions = actions)
            }

            item(key = "file_group_backup") {
                BackupAndRestoreGroupCard(actions = actions)
            }

            item(key = "file_group_preferences") {
                PreferencesGroupCard(uiState = uiState, actions = actions)
            }

            item(key = "file_bottom_spacer") {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FileBackstageTwoPaneBody(
    uiState: EditorUiState,
    selectedSection: FileBackstageSection,
    onSelectSection: (FileBackstageSection) -> Unit,
    actions: FileBackstageActions
) {
    val palette = LocalWordPalette.current

    Row(modifier = Modifier.fillMaxSize()) {
        // Organized Left Sidebar Menu inside the main body
        Column(
            modifier = Modifier
                .width(248.dp)
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(palette.chromeTopEnd, palette.chromeTopStart)
                    )
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "MENÚ DE ARCHIVO",
                color = WordBlueOnPrimary.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )

            FileBackstageSection.entries.forEach { section ->
                val isSelected = selectedSection == section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) WordBlueOnPrimary.copy(alpha = 0.18f) else Color.Transparent
                        )
                        .clickable { onSelectSection(section) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag(section.testTag),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = null,
                        tint = if (isSelected) WordBlueOnPrimary else WordBlueOnPrimary.copy(alpha = 0.78f),
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.titleEs,
                            color = WordBlueOnPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = section.subtitleEs,
                            color = WordBlueOnPrimary.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        VerticalDivider(thickness = 1.dp, color = palette.ribbonBorder)

        // Right Workspace Pane displaying the selected Backstage section cleanly
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = selectedSection,
                transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                label = "file_backstage_section_transition",
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            ) { section ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "two_pane_summary") {
                        FileDocumentSummaryBanner(
                            uiState = uiState,
                            onSaveAs = actions.onOpenSaveAsDialog,
                            onExportPdf = actions.onExportPdf
                        )
                    }
                    item(key = "two_pane_section_${section.name}") {
                        when (section) {
                            FileBackstageSection.SAVE_EXPORT -> SaveAndExportGroupCard(uiState, actions)
                            FileBackstageSection.NEW_OPEN -> NewAndOpenGroupCard(uiState, actions)
                            FileBackstageSection.INFO -> DocumentInfoGroupCard(uiState, actions)
                            FileBackstageSection.BACKUP -> BackupAndRestoreGroupCard(actions)
                            FileBackstageSection.PREFERENCES -> PreferencesGroupCard(uiState, actions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveAndExportGroupCard(
    uiState: EditorUiState,
    actions: FileBackstageActions
) {
    val folderHint = uiState.savedFolderInfo?.displayName?.let { "Carpeta actual: $it" }
        ?: "Elige nombre, formato (.docx o .pdf) y carpeta"

    FileSectionGroupCard(
        title = "Guardar y exportar",
        accentColor = WordBluePrimary
    ) {
        FileMenuOptionRow(
            icon = Icons.Filled.Save,
            title = "Guardar en biblioteca local",
            subtitle = "Guarda inmediatamente todos los cambios en el dispositivo",
            testTag = "file_menu_save_local",
            onClick = actions.onSaveLocalNow
        )
        FileMenuOptionRow(
            icon = Icons.Filled.SaveAs,
            title = "Guardar como...",
            subtitle = folderHint,
            testTag = "file_menu_save_as",
            onClick = actions.onOpenSaveAsDialog
        )
        FileMenuOptionRow(
            icon = Icons.Filled.PictureAsPdf,
            title = "Exportar a PDF",
            subtitle = "Vista previa paginada y generación de archivo PDF",
            testTag = "file_menu_export_pdf",
            onClick = actions.onExportPdf,
            accentTint = Color(0xFFC62828),
            showDivider = false
        )
    }
}

@Composable
private fun NewAndOpenGroupCard(
    uiState: EditorUiState,
    actions: FileBackstageActions
) {
    FileSectionGroupCard(
        title = "Nuevo y abrir",
        accentColor = Color(0xFF0F766E)
    ) {
        FileMenuOptionRow(
            icon = Icons.Filled.Home,
            title = "Pantalla de Inicio",
            subtitle = "Plantillas, trámites peruanos, APA 7, Vancouver y recientes",
            testTag = "file_menu_start_home",
            onClick = actions.onOpenStartHome,
            accentTint = WordBluePrimary
        )
        FileMenuOptionRow(
            icon = Icons.Filled.CreateNewFolder,
            title = "Nuevo documento en blanco",
            subtitle = "Crea un archivo Word nuevo listo para redactar",
            testTag = "file_menu_new_blank",
            onClick = actions.onNewDocument,
            accentTint = Color(0xFF0F766E)
        )
        FileMenuOptionRow(
            icon = Icons.AutoMirrored.Filled.NoteAdd,
            title = "Crear desde plantilla",
            subtitle = "Elige entre informes, cartas, CV y formatos profesionales",
            testTag = "file_menu_new_template",
            onClick = actions.onNewFromTemplate,
            accentTint = Color(0xFF0F766E)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.FolderOpen,
            title = "Biblioteca local",
            subtitle = "Explora, busca, ancla o administra tus documentos guardados",
            badgeText = "${uiState.savedDocuments.size}",
            testTag = "file_menu_open_library",
            onClick = actions.onOpenLibrary,
            accentTint = WordBluePrimary
        )
        FileMenuOptionRow(
            icon = Icons.Filled.UploadFile,
            title = "Importar archivo .docx",
            subtitle = "Abre un documento Word externo conservando una copia de respaldo",
            testTag = "file_menu_import_docx",
            onClick = actions.onImportDocx,
            accentTint = WordBluePrimary,
            showDivider = false
        )
    }
}

@Composable
private fun DocumentInfoGroupCard(
    uiState: EditorUiState,
    actions: FileBackstageActions
) {
    FileSectionGroupCard(
        title = "Información del documento",
        accentColor = Color(0xFF5B4BB7)
    ) {
        FileMenuOptionRow(
            icon = Icons.Filled.DriveFileRenameOutline,
            title = "Renombrar documento",
            subtitle = "Nombre actual: ${uiState.document.title}",
            testTag = "file_menu_rename",
            onClick = actions.onRenameDocument,
            accentTint = Color(0xFF5B4BB7)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.ContentCopy,
            title = "Duplicar documento",
            subtitle = "Crea una copia independiente en tu biblioteca local",
            testTag = "file_menu_duplicate",
            onClick = actions.onDuplicateDocument,
            accentTint = Color(0xFF5B4BB7)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.History,
            title = "Historial de versiones",
            subtitle = "Crea puntos de control y restaura revisiones anteriores",
            badgeText = if (uiState.currentRevisions.isNotEmpty()) "${uiState.currentRevisions.size}" else null,
            testTag = "file_menu_history",
            onClick = actions.onOpenRevisionHistory,
            accentTint = Color(0xFF5B4BB7)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.Info,
            title = "Estadísticas y propiedades",
            subtitle = "${uiState.stats.wordCount} palabras · ${uiState.stats.charCount} caracteres · ${uiState.stats.pageCount} páginas",
            testTag = "file_menu_stats",
            onClick = actions.onOpenWordStats,
            accentTint = Color(0xFF5B4BB7),
            showDivider = false
        )
    }
}

@Composable
private fun BackupAndRestoreGroupCard(
    actions: FileBackstageActions
) {
    FileSectionGroupCard(
        title = "Copia de seguridad y restauración",
        accentColor = Color(0xFF1E6B52)
    ) {
        FileMenuOptionRow(
            icon = Icons.Filled.Backup,
            title = "Crear copia de seguridad (.zip)",
            subtitle = "Respalda sin conexión todos tus documentos, historial e imágenes",
            testTag = "file_menu_backup_library",
            onClick = actions.onBackupLibrary,
            accentTint = Color(0xFF1E6B52)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.SettingsBackupRestore,
            title = "Restaurar copia de seguridad",
            subtitle = "Recupera un respaldo pidiendo confirmación antes de sobrescribir",
            testTag = "file_menu_restore_library",
            onClick = actions.onRestoreLibrary,
            accentTint = WordBluePrimary,
            showDivider = false
        )
    }
}

@Composable
private fun PreferencesGroupCard(
    uiState: EditorUiState,
    actions: FileBackstageActions
) {
    FileSectionGroupCard(
        title = "Preferencias y herramientas",
        accentColor = Color(0xFFB45309)
    ) {
        FileMenuOptionRow(
            icon = Icons.Filled.Language,
            title = "Idioma del documento",
            subtitle = "Actual: ${uiState.document.language}",
            testTag = "file_menu_language",
            onClick = actions.onOpenLanguagePicker,
            accentTint = Color(0xFFB45309)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.AutoAwesome,
            title = "Configuración de Asistente IA",
            subtitle = if (uiState.aiState.config.isAiActive) {
                "Clave API activa (${uiState.aiState.config.provider.labelEs})"
            } else {
                "Configura tu propia clave API de forma cifrada"
            },
            testTag = "file_menu_ai_settings",
            onClick = actions.onOpenAiSettings,
            accentTint = Color(0xFF7C3AED)
        )
        FileMenuOptionRow(
            icon = Icons.Filled.Keyboard,
            title = "Atajos de teclado",
            subtitle = "Consulta los atajos disponibles para teclado físico",
            testTag = "file_menu_shortcuts",
            onClick = actions.onOpenShortcutsGuide,
            accentTint = Color(0xFFB45309),
            showDivider = false
        )
    }
}
