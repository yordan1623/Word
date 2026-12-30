package com.example.presentation.file

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AcademicFormatStyle
import com.example.presentation.state.EditorUiState
import com.example.presentation.state.SaveStatus
import com.example.ui.theme.AccentSaveSuccess
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBlueOnPrimary
import com.example.ui.theme.WordBluePrimary

enum class FileBackstageSection(
    val titleEs: String,
    val subtitleEs: String,
    val icon: ImageVector,
    val testTag: String
) {
    SAVE_EXPORT(
        titleEs = "Guardar y exportar",
        subtitleEs = "Local, Word (.docx) y PDF",
        icon = Icons.Filled.Save,
        testTag = "file_section_save_export"
    ),
    NEW_OPEN(
        titleEs = "Nuevo y abrir",
        subtitleEs = "Inicio, plantillas e importar",
        icon = Icons.Filled.FolderOpen,
        testTag = "file_section_new_open"
    ),
    INFO(
        titleEs = "Información",
        subtitleEs = "Historial, copias y métricas",
        icon = Icons.Filled.Info,
        testTag = "file_section_info"
    ),
    BACKUP(
        titleEs = "Copia de seguridad",
        subtitleEs = "Respaldar y restaurar biblioteca",
        icon = Icons.Filled.Backup,
        testTag = "file_section_backup"
    ),
    PREFERENCES(
        titleEs = "Preferencias",
        subtitleEs = "Idioma, IA y atajos",
        icon = Icons.Filled.Tune,
        testTag = "file_section_preferences"
    )
}

@Immutable
data class FileBackstageActions(
    val onReturnToEditor: () -> Unit,
    val onOpenStartHome: () -> Unit,
    val onNewDocument: () -> Unit,
    val onNewFromTemplate: () -> Unit,
    val onImportDocx: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onSaveLocalNow: () -> Unit,
    val onOpenSaveAsDialog: () -> Unit,
    val onExportPdf: () -> Unit,
    val onOpenRevisionHistory: () -> Unit,
    val onRenameDocument: () -> Unit,
    val onDuplicateDocument: () -> Unit,
    val onOpenWordStats: () -> Unit,
    val onBackupLibrary: () -> Unit,
    val onRestoreLibrary: () -> Unit,
    val onOpenLanguagePicker: () -> Unit,
    val onOpenShortcutsGuide: () -> Unit,
    val onOpenAiAssistant: () -> Unit,
    val onOpenAiSettings: () -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onToggleDarkMode: () -> Unit
)

/**
 * Dedicated TopAppBar for the full-screen File Backstage view, replicating the editor's
 * Royal Blue header with back navigation to the editor, clickable document title, and
 * quick-access action icons.
 */
@Composable
fun FileBackstageTopAppBar(
    documentTitle: String,
    saveStatus: SaveStatus,
    canUndo: Boolean,
    canRedo: Boolean,
    isDarkMode: Boolean,
    isAiActive: Boolean,
    actions: FileBackstageActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val statusLabel = when (saveStatus) {
        SaveStatus.SAVED -> stringResource(R.string.status_saved)
        SaveStatus.SAVING -> stringResource(R.string.status_saving)
        SaveStatus.UNSAVED -> stringResource(R.string.status_unsaved)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.chromeTopStart, palette.chromeTopEnd)
                )
            )
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Leading back button returning cleanly to the active editor canvas
        IconButton(
            onClick = actions.onReturnToEditor,
            modifier = Modifier.testTag("file_backstage_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_return_to_editor),
                tint = WordBlueOnPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        // Document title + live save status subtitle (tap to rename)
        Column(
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = actions.onRenameDocument)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("file_backstage_title_button"),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = documentTitle,
                color = WordBlueOnPrimary,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Archivo · $statusLabel",
                color = WordBlueOnPrimary.copy(alpha = 0.80f),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Replicated Quick Access Icons (Save, Undo, Redo, AI, Dark Mode)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = actions.onSaveLocalNow,
                modifier = Modifier.testTag("file_qat_save")
            ) {
                Icon(
                    imageVector = Icons.Filled.Save,
                    contentDescription = stringResource(R.string.cd_save_document),
                    tint = if (saveStatus == SaveStatus.UNSAVED) AccentSaveSuccess else WordBlueOnPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = actions.onUndo,
                enabled = canUndo,
                modifier = Modifier.testTag("file_qat_undo")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    tint = if (canUndo) WordBlueOnPrimary else WordBlueOnPrimary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = actions.onRedo,
                enabled = canRedo,
                modifier = Modifier.testTag("file_qat_redo")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = stringResource(R.string.cd_redo),
                    tint = if (canRedo) WordBlueOnPrimary else WordBlueOnPrimary.copy(alpha = 0.38f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = actions.onOpenAiAssistant,
                modifier = Modifier.testTag("file_qat_ai")
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = stringResource(
                        if (isAiActive) R.string.cd_ai_assistant else R.string.cd_ai_settings
                    ),
                    tint = if (isAiActive) AccentSaveSuccess else WordBlueOnPrimary.copy(alpha = 0.80f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = actions.onToggleDarkMode,
                modifier = Modifier.testTag("file_qat_dark_mode")
            ) {
                Icon(
                    imageVector = if (isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = stringResource(R.string.cd_toggle_dark_mode),
                    tint = if (isDarkMode) Color(0xFFFFD54F) else WordBlueOnPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
fun FileDocumentSummaryBanner(
    uiState: EditorUiState,
    onSaveAs: () -> Unit,
    onExportPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val doc = uiState.document
    val stats = uiState.stats
    val academicBadge = when (doc.academicConfig.style) {
        AcademicFormatStyle.APA_7 -> "APA 7"
        AcademicFormatStyle.VANCOUVER -> "Vancouver"
        AcademicFormatStyle.NONE -> null
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.ribbonSurfaceElevated,
        border = BorderStroke(1.dp, palette.ribbonBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(palette.chromeTopStart, palette.chromeTopEnd)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = WordBlueOnPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = doc.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.ribbonIconDefault,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (academicBadge != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = palette.ribbonActiveBg,
                                border = BorderStroke(1.dp, palette.ribbonActiveBorder.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = academicBadge,
                                    color = palette.ribbonAccentText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${stats.pageCount} pág · ${stats.wordCount} palabras · ${doc.language}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ribbonIconMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveAs,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WordBluePrimary,
                        contentColor = WordBlueOnPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("file_banner_save_as")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar como...", fontSize = 12.5.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("file_banner_export_pdf")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar PDF", fontSize = 12.5.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun FileSectionGroupCard(
    title: String,
    accentColor: Color = WordBluePrimary,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.ribbonSurfaceElevated,
        border = BorderStroke(1.dp, palette.ribbonBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = palette.ribbonIconDefault
                )
            }
            HorizontalDivider(thickness = 1.dp, color = palette.ribbonBorder.copy(alpha = 0.7f))
            content()
        }
    }
}

@Composable
fun FileMenuOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    accentTint: Color? = null,
    badgeText: String? = null,
    showDivider: Boolean = true
) {
    val palette = LocalWordPalette.current
    val iconColor = accentTint ?: palette.ribbonAccentText

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(iconColor.copy(alpha = if (palette.isDark) 0.18f else 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = palette.ribbonIconDefault,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = palette.ribbonIconMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (badgeText != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.ribbonActiveBg
                ) {
                    Text(
                        text = badgeText,
                        color = palette.ribbonAccentText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.ribbonIconMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = palette.ribbonBorder.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = 68.dp, end = 16.dp)
            )
        }
    }
}
