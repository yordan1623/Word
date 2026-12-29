package com.example.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.storage.ExportDocumentFormat
import com.example.data.storage.SavedFolderInfo
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary

@Composable
fun SaveDocumentDialog(
    initialDocumentTitle: String,
    savedFolder: SavedFolderInfo?,
    isSaving: Boolean,
    isImportedDocx: Boolean = false,
    originalBackupFileName: String? = null,
    onChangeFolder: () -> Unit,
    onSave: (fileName: String, format: ExportDocumentFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    val initialBaseName = initialDocumentTitle
        .removeSuffix(".docx")
        .removeSuffix(".DOCX")
        .removeSuffix(".pdf")
        .removeSuffix(".PDF")
        .ifBlank { "Documento" }

    // Default to a non-destructive "Guardar como" copy name for imported .docx files so the original stays intact
    val suggestedBaseName = if (isImportedDocx && !initialBaseName.endsWith("_editado", ignoreCase = true)) {
        "${initialBaseName}_editado"
    } else {
        initialBaseName
    }

    var fileName by rememberSaveable(initialDocumentTitle, isImportedDocx) { mutableStateOf(suggestedBaseName) }
    var selectedFormatName by rememberSaveable { mutableStateOf(ExportDocumentFormat.DOCX.name) }
    val selectedFormat = ExportDocumentFormat.entries.firstOrNull { it.name == selectedFormatName }
        ?: ExportDocumentFormat.DOCX

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.Save,
                contentDescription = "Guardar documento",
                tint = WordBluePrimary
            )
        },
        title = {
            Text(
                text = "Guardar en carpeta local",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    enabled = !isSaving,
                    singleLine = true,
                    label = { Text("Nombre del archivo") },
                    suffix = {
                        Text(
                            text = ".${selectedFormat.extension}",
                            fontWeight = FontWeight.SemiBold,
                            color = WordBluePrimary
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_dialog_filename_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Formato de archivo",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.ribbonIconDefault
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportDocumentFormat.entries.forEach { format ->
                            val isSelected = selectedFormat == format
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isSaving) {
                                        selectedFormatName = format.name
                                    }
                                    .testTag(
                                        if (format == ExportDocumentFormat.DOCX) {
                                            "save_dialog_format_docx"
                                        } else {
                                            "save_dialog_format_pdf"
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (format == ExportDocumentFormat.DOCX) {
                                            Icons.Filled.Description
                                        } else {
                                            Icons.Filled.PictureAsPdf
                                        },
                                        contentDescription = format.labelEs,
                                        tint = if (isSelected) WordBluePrimary else palette.ribbonIconMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = format.labelEs,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Destination folder selector section
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.ribbonSurface,
                    border = BorderStroke(1.dp, palette.ribbonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (savedFolder != null) Icons.Filled.Folder else Icons.Filled.FolderOpen,
                                contentDescription = "Carpeta seleccionada",
                                tint = if (savedFolder != null) WordBluePrimary else palette.ribbonIconMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Carpeta de destino",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.ribbonIconMuted
                                )
                                Text(
                                    text = savedFolder?.displayName ?: "Ninguna carpeta seleccionada",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (savedFolder != null) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (savedFolder != null) {
                                        palette.ribbonIconDefault
                                    } else {
                                        palette.ribbonIconMuted
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (savedFolder != null) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Permiso activo",
                                    tint = Color(0xFF1F7A4C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onChangeFolder,
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_dialog_change_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (savedFolder != null) "Cambiar carpeta" else "Elegir carpeta",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (selectedFormat == ExportDocumentFormat.DOCX) {
                    // Mandatory backup safeguard badge
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (palette.isDark) Color(0xFF152A22) else Color(0xFFEAF7F0),
                        border = BorderStroke(1.dp, if (palette.isDark) Color(0xFF285C45) else Color(0xFFB7E4C7)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_dialog_backup_notice")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Respaldo de seguridad",
                                tint = Color(0xFF1F7A4C),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (originalBackupFileName != null) {
                                    "Protección activa: se conserva una copia intacta del archivo original ($originalBackupFileName). Si guardas sobre un archivo existente, se creará un respaldo automático previo."
                                } else {
                                    "Protección activa: usa un nombre nuevo (Guardar como) o, si ya existe un .docx con ese nombre, la app creará automáticamente un respaldo intacto antes de guardar."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (palette.isDark) Color(0xFFD8F3DC) else Color(0xFF1B4332)
                            )
                        }
                    }

                    // Preventive Word / Google Docs compatibility warning
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (palette.isDark) Color(0xFF2B2214) else Color(0xFFFFF8E6),
                        border = BorderStroke(1.dp, if (palette.isDark) Color(0xFF705421) else Color(0xFFF3D18A)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_dialog_docx_compatibility_warning")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "Aviso preventivo de compatibilidad",
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Aviso preventivo (.docx): se conservan párrafos, tablas, imágenes y listas, pero elementos complejos de Word como gráficos, ecuaciones matemáticas, SmartArt o notas al pie podrían perderse o desconfigurarse al exportar. Te recomendamos revisar el resultado final en Microsoft Word o Google Docs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (palette.isDark) Color(0xFFFDE68A) else Color(0xFF6B4605)
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Se exportará un PDF fiel a la maquetación actual (formato de papel, márgenes, estilos, tablas e imágenes).",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ribbonIconMuted
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(fileName.trim().ifBlank { "Documento" }, selectedFormat)
                },
                enabled = !isSaving && fileName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_dialog_confirm_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Guardando...")
                } else {
                    Text(if (savedFolder != null) "Guardar" else "Elegir carpeta y guardar")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun DocxImportNoticeDialog(
    documentTitle: String,
    warnings: List<String>,
    backupFileName: String? = null,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "Aviso de compatibilidad .docx",
                tint = Color(0xFFD97706)
            )
        },
        title = {
            Text(
                text = if (warnings.isNotEmpty()) "Importado con avisos (.docx)" else "Documento .docx importado",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (palette.isDark) Color(0xFF152A22) else Color(0xFFEAF7F0),
                    border = BorderStroke(1.dp, if (palette.isDark) Color(0xFF285C45) else Color(0xFFB7E4C7)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (backupFileName != null) {
                            "Copia de seguridad intacta creada: \"$backupFileName\". El archivo original permanecerá protegido."
                        } else {
                            "El archivo original de \"$documentTitle\" no se sobrescribirá automáticamente; al guardar se sugerirá una copia nueva."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (palette.isDark) Color(0xFFD8F3DC) else Color(0xFF1B4332),
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "Aviso preventivo: elementos complejos como gráficos, ecuaciones matemáticas, SmartArt o notas al pie podrían perderse o desconfigurarse al exportar. Revisa siempre el resultado final en Microsoft Word o Google Docs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ribbonIconDefault
                )

                if (warnings.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Detalles detectados en este archivo:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.ribbonIconDefault
                    )
                    warnings.forEach { warning ->
                        Text(
                            text = "• $warning",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.ribbonIconMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("docx_import_notice_ok")
            ) {
                Text("Entendido")
            }
        }
    )
}
