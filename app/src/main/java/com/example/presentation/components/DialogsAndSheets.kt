package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.backup.RestoreConflictPolicy
import com.example.domain.model.DocumentRevisionSummary
import com.example.domain.model.DocumentStats
import com.example.domain.model.DocumentSummary
import com.example.domain.model.ProofingIssue
import com.example.domain.model.TableBorderStyle
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.RibbonActiveBg
import com.example.ui.theme.RibbonActiveBorder
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonIconDefault
import com.example.ui.theme.RibbonIconMuted
import com.example.ui.theme.RibbonSurface
import com.example.ui.theme.WordBluePrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FindReplaceBar(
    visible: Boolean,
    searchQuery: String,
    replaceQuery: String,
    matchCount: Int,
    focusReplaceEpoch: Long = 0L,
    onFocusStateChanged: (Boolean) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val findFocusRequester = remember { FocusRequester() }
    val replaceFocusRequester = remember { FocusRequester() }
    var isFindFocused by remember { mutableStateOf(false) }
    var isReplaceFocused by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) {
            isFindFocused = false
            isReplaceFocused = false
            onFocusStateChanged(false)
        } else {
            runCatching { findFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(focusReplaceEpoch) {
        if (visible && focusReplaceEpoch > 0L) {
            runCatching { replaceFocusRequester.requestFocus() }
        }
    }

    AnimatedVisibility(visible = visible, modifier = modifier) {
        Surface(
            color = palette.ribbonSurface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                val useSingleRow = maxWidth >= 560.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = if (useSingleRow) 4.dp else 6.dp),
                    verticalArrangement = Arrangement.spacedBy(if (useSingleRow) 4.dp else 6.dp)
                ) {
                    if (useSingleRow) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Buscar...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(findFocusRequester)
                                    .onFocusChanged {
                                        isFindFocused = it.isFocused
                                        onFocusStateChanged(isFindFocused || isReplaceFocused)
                                    }
                                    .testTag("find_input")
                            )
                            Text(
                                text = "$matchCount",
                                color = if (matchCount > 0) palette.ribbonAccentText else palette.ribbonIconMuted,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = onReplaceQueryChange,
                                placeholder = { Text("Reemplazar...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(replaceFocusRequester)
                                    .onFocusChanged {
                                        isReplaceFocused = it.isFocused
                                        onFocusStateChanged(isFindFocused || isReplaceFocused)
                                    }
                                    .testTag("replace_input")
                            )
                            Button(
                                onClick = onReplaceAll,
                                enabled = searchQuery.isNotBlank() && matchCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                                modifier = Modifier.testTag("replace_all_button")
                            ) {
                                Text("Reemplazar", fontSize = 12.sp, color = Color.White)
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("close_find_bar")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = palette.ribbonIconDefault,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Buscar en el documento...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(findFocusRequester)
                                    .onFocusChanged {
                                        isFindFocused = it.isFocused
                                        onFocusStateChanged(isFindFocused || isReplaceFocused)
                                    }
                                    .testTag("find_input")
                            )
                            Text(
                                text = "$matchCount",
                                color = if (matchCount > 0) palette.ribbonAccentText else palette.ribbonIconMuted,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("close_find_bar")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = palette.ribbonIconDefault,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = replaceQuery,
                                onValueChange = onReplaceQueryChange,
                                placeholder = { Text("Reemplazar por...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(replaceFocusRequester)
                                    .onFocusChanged {
                                        isReplaceFocused = it.isFocused
                                        onFocusStateChanged(isFindFocused || isReplaceFocused)
                                    }
                                    .testTag("replace_input")
                            )
                            Button(
                                onClick = onReplaceAll,
                                enabled = searchQuery.isNotBlank() && matchCount > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                                modifier = Modifier.testTag("replace_all_button")
                            ) {
                                Text("Reemplazar", fontSize = 12.sp, color = Color.White)
                            }
                        }
                    }
                    HorizontalDivider(color = palette.ribbonBorder)
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteDocumentDialog(
    documentTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "¿Eliminar documento?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = "¿Seguro que deseas eliminar \"$documentTitle\"? Esta acción no se puede deshacer.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_document_button")
            ) {
                Text("Eliminar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_document_button")
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun RestoreBackupConfirmationDialog(
    sourceLabel: String?,
    backupCreatedAt: Long,
    totalDocuments: Int,
    newDocumentCount: Int,
    conflictingTitles: List<String>,
    onConfirmPolicy: (RestoreConflictPolicy) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.SettingsBackupRestore,
                contentDescription = null,
                tint = WordBluePrimary
            )
        },
        title = {
            Text(
                text = "Confirmar restauración",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = buildString {
                        append("La copia ")
                        if (!sourceLabel.isNullOrBlank()) {
                            append("\"$sourceLabel\" ")
                        }
                        append("(${dateFormat.format(Date(backupCreatedAt))}) contiene $totalDocuments ")
                        append(if (totalDocuments == 1) "documento" else "documentos")
                        if (newDocumentCount > 0) {
                            append(" ($newDocumentCount nuevos)")
                        }
                        append(".")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = RibbonIconMuted
                )

                Text(
                    text = if (conflictingTitles.size == 1) {
                        "1 documento ya existe en tu biblioteca. Elige qué hacer para no sobrescribirlo sin tu permiso:"
                    } else {
                        "${conflictingTitles.size} documentos ya existen en tu biblioteca. Elige qué hacer para no sobrescribirlos sin tu permiso:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = RibbonIconDefault
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFFF8E6),
                    border = BorderStroke(1.dp, Color(0xFFE5C07B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 120.dp)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(conflictingTitles) { title ->
                            Text(
                                text = "• $title",
                                fontSize = 12.sp,
                                color = Color(0xFF6B4F1D),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onConfirmPolicy(RestoreConflictPolicy.SKIP_CONFLICTS) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_skip_conflicts_button")
                    ) {
                        Text("Conservar existentes (omitir repetidos)")
                    }
                    OutlinedButton(
                        onClick = { onConfirmPolicy(RestoreConflictPolicy.KEEP_BOTH_AS_COPY) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_keep_copies_button")
                    ) {
                        Text("Guardar repetidos como copias")
                    }
                    Button(
                        onClick = { onConfirmPolicy(RestoreConflictPolicy.OVERWRITE_EXISTING) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_overwrite_button")
                    ) {
                        Text("Sobrescribir existentes")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("restore_cancel_button")
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun DocumentLibraryDialog(
    documents: List<DocumentSummary>,
    currentDocumentId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onCreateNew: () -> Unit,
    onCreateTemplate: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }
    var pendingDeleteDocId by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDeleteDoc = remember(pendingDeleteDocId, documents) {
        pendingDeleteDocId?.let { targetId -> documents.firstOrNull { it.id == targetId } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Biblioteca local (Room)", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onCreateNew,
                        modifier = Modifier.testTag("library_new_doc")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("En blanco")
                    }
                    TextButton(
                        onClick = onCreateTemplate,
                        modifier = Modifier.testTag("library_new_template")
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Plantilla")
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Buscar por título o texto...", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )

                if (documents.isEmpty()) {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No se encontraron coincidencias." else "No hay documentos guardados aún.",
                        color = RibbonIconMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(documents, key = { it.id }) { doc ->
                            val isCurrent = doc.id == currentDocumentId
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCurrent) WordBluePrimary.copy(alpha = 0.08f) else Color.White,
                                border = BorderStroke(
                                    width = if (isCurrent) 1.5.dp else 1.dp,
                                    color = if (isCurrent) WordBluePrimary else RibbonBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenDocument(doc.id) }
                                    .testTag("library_doc_${doc.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = WordBluePrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.title,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RibbonIconDefault,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = doc.previewSnippet,
                                            color = RibbonIconMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${doc.pageCount} pág · ${doc.tableCount} tab · ${doc.wordCount} pal · ${dateFormat.format(Date(doc.updatedAt))}",
                                            color = RibbonIconMuted,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onTogglePin(doc.id, !doc.isPinned) },
                                        modifier = Modifier.testTag("pin_doc_${doc.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (doc.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = if (doc.isPinned) "Desfijar" else "Fijar",
                                            tint = if (doc.isPinned) WordBluePrimary else RibbonIconMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    if (documents.size > 1 || searchQuery.isNotBlank()) {
                                        IconButton(
                                            onClick = { pendingDeleteDocId = doc.id },
                                            modifier = Modifier.testTag("delete_doc_${doc.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Eliminar documento",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )

    if (pendingDeleteDoc != null) {
        ConfirmDeleteDocumentDialog(
            documentTitle = pendingDeleteDoc.title,
            onConfirm = {
                val idToDelete = pendingDeleteDoc.id
                pendingDeleteDocId = null
                onDeleteDocument(idToDelete)
            },
            onDismiss = { pendingDeleteDocId = null }
        )
    }
}

@Composable
fun RevisionHistoryDialog(
    documentTitle: String,
    revisions: List<DocumentRevisionSummary>,
    onSaveCheckpoint: (String) -> Unit,
    onRestoreRevision: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var checkpointLabel by remember { mutableStateOf("") }
    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, tint = WordBluePrimary)
                Text("Historial local", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Instantáneas guardadas en Room para $documentTitle",
                    color = RibbonIconMuted,
                    fontSize = 12.sp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = checkpointLabel,
                        onValueChange = { checkpointLabel = it },
                        placeholder = { Text("Ej. Antes de editar tabla", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("revision_label_input")
                    )
                    Button(
                        onClick = {
                            onSaveCheckpoint(checkpointLabel.trim().ifEmpty { "Punto guardado" })
                            checkpointLabel = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                        modifier = Modifier.testTag("save_revision_button")
                    ) {
                        Text("Guardar", fontSize = 12.sp)
                    }
                }

                if (revisions.isEmpty()) {
                    Text(
                        text = "Aún no hay instantáneas guardadas para este documento.",
                        color = RibbonIconMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(revisions, key = { it.id }) { rev ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, RibbonBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rev.label,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RibbonIconDefault,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${rev.wordCount} palabras · ${dateFormat.format(Date(rev.createdAt))}",
                                            color = RibbonIconMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRestoreRevision(rev.id) },
                                        modifier = Modifier.testTag("restore_rev_${rev.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Restore,
                                            contentDescription = "Restaurar versión",
                                            tint = WordBluePrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
fun InsertTableDialog(
    onConfirm: (
        rows: Int,
        cols: Int,
        caption: String,
        includeHeader: Boolean,
        banded: Boolean,
        borderStyle: TableBorderStyle
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableIntStateOf(3) }
    var cols by remember { mutableIntStateOf(3) }
    var caption by remember { mutableStateOf("") }
    var includeHeader by remember { mutableStateOf(true) }
    var banded by remember { mutableStateOf(true) }
    var borderStyle by remember { mutableStateOf(TableBorderStyle.ALL_GRID) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insertar tabla compleja", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Título opcional") },
                    placeholder = { Text("Ej. Resumen de Costes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                StepperRow(
                    label = "Filas",
                    value = rows,
                    onDecrement = { if (rows > 1) rows-- },
                    onIncrement = { if (rows < 10) rows++ }
                )
                StepperRow(
                    label = "Columnas",
                    value = cols,
                    onDecrement = { if (cols > 1) cols-- },
                    onIncrement = { if (cols < 6) cols++ }
                )

                Text("Estilo inicial de bordes", color = RibbonIconMuted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        TableBorderStyle.ALL_GRID,
                        TableBorderStyle.HORIZONTAL_ONLY,
                        TableBorderStyle.OUTSIDE_ONLY
                    ).forEach { style ->
                        val selected = borderStyle == style
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) RibbonActiveBg else Color.White,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) RibbonActiveBorder else RibbonBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { borderStyle = style }
                        ) {
                            Text(
                                text = style.labelEs,
                                color = if (selected) WordBluePrimary else RibbonIconDefault,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeHeader, onCheckedChange = { includeHeader = it })
                    Text("Fila de encabezado sombreada", fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = banded, onCheckedChange = { banded = it })
                    Text("Filas con bandas alternas", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(rows, cols, caption.trim(), includeHeader, banded, borderStyle) },
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier.testTag("confirm_insert_table")
            ) {
                Text("Insertar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun StepperRow(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement) {
                Icon(Icons.Filled.Remove, contentDescription = "Disminuir $label", modifier = Modifier.size(18.dp))
            }
            Text(
                text = value.toString(),
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(onClick = onIncrement) {
                Icon(Icons.Filled.Add, contentDescription = "Aumentar $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun WordStatsDialog(
    stats: DocumentStats,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Contar palabras", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatLine("Páginas", stats.pageCount.toString())
                StatLine("Palabras", stats.wordCount.toString())
                StatLine("Caracteres (sin espacios)", stats.charNoSpacesCount.toString())
                StatLine("Caracteres (con espacios)", stats.charCount.toString())
                StatLine("Párrafos", stats.paragraphCount.toString())
                StatLine("Tablas", stats.tableCount.toString())
                StatLine("Lectura estimada", "${stats.readingTimeMinutes} min")
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary)
            ) {
                Text("Aceptar")
            }
        }
    )
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = RibbonIconMuted, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.SemiBold, color = RibbonIconDefault, fontSize = 13.sp)
    }
}

@Composable
fun ProofingReportDialog(
    issues: List<ProofingIssue>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Revisión del documento", style = MaterialTheme.typography.titleLarge) },
        text = {
            if (issues.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(28.dp)
                    )
                    Text("No se detectaron problemas de formato, espacios dobles ni palabras repetidas.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(issues) { issue ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = RibbonSurface,
                            border = BorderStroke(1.dp, RibbonBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(issue.reason, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = WordBluePrimary)
                                Spacer(Modifier.height(2.dp))
                                Text("“${issue.snippet}”", fontSize = 12.sp, color = RibbonIconDefault)
                                Text("Sugerencia: ${issue.suggestion}", fontSize = 11.sp, color = Color(0xFF2E7D32))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary)
            ) {
                Text("Entendido")
            }
        }
    )
}

@Composable
fun RenameDocumentDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember(currentTitle) { mutableStateOf(currentTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renombrar documento", style = MaterialTheme.typography.titleLarge) },
        text = {
            OutlinedTextField(
                value = titleInput,
                onValueChange = { titleInput = it },
                label = { Text("Nombre del archivo") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_doc_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (titleInput.isNotBlank()) onConfirm(titleInput.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier.testTag("confirm_rename_doc")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun LanguagePickerDialog(
    currentLanguage: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val languages = listOf(
        "Español (España)",
        "Español (México)",
        "Español (Latinoamérica)",
        "English (US)",
        "Português (Brasil)",
        "Français (France)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Idioma de corrección", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                languages.forEach { lang ->
                    val selected = lang == currentLanguage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) WordBluePrimary.copy(alpha = 0.1f) else Color.Transparent,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelect(lang) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = lang,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) WordBluePrimary else RibbonIconDefault
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = WordBluePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}
