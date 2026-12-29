package com.example.presentation.academic

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.engine.AcademicCitationEngine
import com.example.domain.engine.PeruvianDocumentGenerator
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AcademicSource
import com.example.domain.model.AcademicSourceType
import com.example.domain.model.ApaCoverPageData
import com.example.domain.model.DocumentModel
import com.example.domain.model.ParagraphBlock
import com.example.ui.theme.RibbonActiveBg
import com.example.ui.theme.RibbonActiveBorder
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonIconDefault
import com.example.ui.theme.RibbonIconMuted
import com.example.ui.theme.WordBluePrimary
import java.util.UUID

@Composable
fun AcademicSetupDialog(
    createNewDocument: Boolean,
    initialStyle: AcademicFormatStyle,
    currentDocumentTitle: String,
    initialCoverPage: ApaCoverPageData,
    initialIncludeCoverPage: Boolean,
    onConfirm: (
        style: AcademicFormatStyle,
        documentTitle: String,
        coverPage: ApaCoverPageData,
        includeCoverPage: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStyle by remember(initialStyle) {
        mutableStateOf(
            if (createNewDocument && initialStyle == AcademicFormatStyle.NONE) {
                AcademicFormatStyle.APA_7
            } else {
                initialStyle
            }
        )
    }
    var docTitle by remember(createNewDocument, currentDocumentTitle, initialStyle) {
        mutableStateOf(
            if (createNewDocument) {
                when (initialStyle) {
                    AcademicFormatStyle.VANCOUVER -> "Trabajo_Vancouver.docx"
                    else -> "Trabajo_APA7.docx"
                }
            } else {
                currentDocumentTitle
            }
        )
    }
    var includeCoverPage by remember(initialIncludeCoverPage, createNewDocument) {
        mutableStateOf(if (createNewDocument) true else initialIncludeCoverPage)
    }
    var coverPage by remember(initialCoverPage) {
        mutableStateOf(
            initialCoverPage.copy(
                date = initialCoverPage.date.ifBlank { PeruvianDocumentGenerator.defaultTodaySpanish() }
            )
        )
    }

    BackHandler(enabled = true, onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("academic_setup_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WordBluePrimary)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.School,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = if (createNewDocument) "Nuevo documento académico" else "Formato académico",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "APA 7 y Vancouver sin internet · Exportable a Word y PDF",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("academic_setup_close")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Selecciona el estilo académico",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = RibbonIconDefault
                    )

                    val styleOptions = if (createNewDocument) {
                        listOf(AcademicFormatStyle.APA_7, AcademicFormatStyle.VANCOUVER)
                    } else {
                        listOf(AcademicFormatStyle.APA_7, AcademicFormatStyle.VANCOUVER, AcademicFormatStyle.NONE)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        styleOptions.forEach { style ->
                            val selected = selectedStyle == style
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) RibbonActiveBg else Color.White,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) WordBluePrimary else RibbonBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        selectedStyle = style
                                        if (createNewDocument) {
                                            docTitle = when (style) {
                                                AcademicFormatStyle.APA_7 -> "Trabajo_APA7.docx"
                                                AcademicFormatStyle.VANCOUVER -> "Trabajo_Vancouver.docx"
                                                AcademicFormatStyle.NONE -> "Documento.docx"
                                            }
                                        }
                                    }
                                    .testTag("academic_style_${style.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = style.labelEs,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (selected) WordBluePrimary else RibbonIconDefault
                                    )
                                    Text(
                                        text = when (style) {
                                            AcademicFormatStyle.APA_7 -> "Autor-año, 2,54 cm, doble"
                                            AcademicFormatStyle.VANCOUVER -> "Numérico (1), por orden"
                                            AcademicFormatStyle.NONE -> "Sin formato académico"
                                        },
                                        fontSize = 10.5.sp,
                                        color = RibbonIconMuted,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }

                    if (createNewDocument) {
                        OutlinedTextField(
                            value = docTitle,
                            onValueChange = { docTitle = it },
                            label = { Text("Nombre del archivo") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("academic_doc_title_input")
                        )
                    }

                    // Format Rules Summary Card
                    if (selectedStyle != AcademicFormatStyle.NONE) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF3F6FA),
                            border = BorderStroke(1.dp, RibbonBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (selectedStyle == AcademicFormatStyle.APA_7) {
                                        "Configuración APA 7 incluida:"
                                    } else {
                                        "Configuración Vancouver incluida:"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = WordBluePrimary
                                )
                                Text(
                                    text = if (selectedStyle == AcademicFormatStyle.APA_7) {
                                        "• Márgenes de 2,54 cm en los cuatro lados\n" +
                                            "• Interlineado doble (2,0) y numeración de páginas superior derecha\n" +
                                            "• Niveles de título 1 a 5 según APA 7\n" +
                                            "• Citas autor-año y Referencias en orden alfabético con sangría francesa"
                                    } else {
                                        "• Citas numéricas correlativas según orden de aparición: (1), (2)...\n" +
                                            "• Si repites una fuente, conserva exactamente su mismo número\n" +
                                            "• Referencias numeradas automáticamente en ese orden\n" +
                                            "• Al mover o borrar citas, todo se actualiza automáticamente"
                                    },
                                    fontSize = 11.5.sp,
                                    color = RibbonIconDefault
                                )
                            }
                        }
                    }

                    // APA 7 Student Cover Page Section
                    if (selectedStyle == AcademicFormatStyle.APA_7) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Carátula de estudiante (APA 7)",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = RibbonIconDefault
                                )
                                Text(
                                    text = "Incluye título centrado en negrita, autor, afiliación, curso, docente y fecha",
                                    fontSize = 11.sp,
                                    color = RibbonIconMuted
                                )
                            }
                            Switch(
                                checked = includeCoverPage,
                                onCheckedChange = { includeCoverPage = it },
                                modifier = Modifier.testTag("academic_apa_cover_switch")
                            )
                        }

                        if (includeCoverPage) {
                            OutlinedTextField(
                                value = coverPage.paperTitle,
                                onValueChange = { coverPage = coverPage.copy(paperTitle = it) },
                                label = { Text("Título del trabajo") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apa_cover_title")
                            )
                            OutlinedTextField(
                                value = coverPage.studentName,
                                onValueChange = { coverPage = coverPage.copy(studentName = it) },
                                label = { Text("Estudiante") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apa_cover_student")
                            )
                            OutlinedTextField(
                                value = coverPage.institution,
                                onValueChange = { coverPage = coverPage.copy(institution = it) },
                                label = { Text("Universidad y facultad") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apa_cover_institution")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = coverPage.course,
                                    onValueChange = { coverPage = coverPage.copy(course = it) },
                                    label = { Text("Curso") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("apa_cover_course")
                                )
                                OutlinedTextField(
                                    value = coverPage.instructor,
                                    onValueChange = { coverPage = coverPage.copy(instructor = it) },
                                    label = { Text("Docente") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("apa_cover_instructor")
                                )
                            }
                            OutlinedTextField(
                                value = coverPage.date,
                                onValueChange = { coverPage = coverPage.copy(date = it) },
                                label = { Text("Fecha") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apa_cover_date")
                            )
                        }
                    }
                }

                HorizontalDivider(color = RibbonBorder)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                selectedStyle,
                                docTitle.trim().ifBlank { "Documento_Academico.docx" },
                                coverPage,
                                includeCoverPage
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("academic_setup_confirm")
                    ) {
                        Text(if (createNewDocument) "Crear documento" else "Aplicar formato")
                    }
                }
            }
        }
    }
}

@Composable
fun CitationManagerDialog(
    document: DocumentModel,
    onChangeAcademicStyle: (AcademicFormatStyle) -> Unit,
    onSaveSource: (AcademicSource) -> Unit,
    onDeleteSource: (String) -> Unit,
    onInsertCitation: (sourceId: String, pageNumber: String?) -> Unit,
    onRemoveCitationOccurrence: (blockId: String, runIndex: Int) -> Unit,
    onMoveParagraphBlock: (blockId: String, delta: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Fuentes, 1 = Citas en texto, 2 = Referencias
    var showSourceForm by remember { mutableStateOf(document.academicConfig.sources.isEmpty()) }
    var editingSource by remember { mutableStateOf<AcademicSource?>(null) }
    var apaPageInput by remember { mutableStateOf("") }

    val config = document.academicConfig
    val activeStyle = config.style
    val effectiveStyle = if (activeStyle == AcademicFormatStyle.NONE) AcademicFormatStyle.APA_7 else activeStyle
    val occurrences = remember(document) { AcademicCitationEngine.listCitationOccurrences(document) }
    val autoReferenceBlocks = remember(document) {
        document.blocks
            .filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) && it.id != AcademicCitationEngine.AUTO_REF_HEADING_ID }
    }

    BackHandler(enabled = true, onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .heightIn(max = 700.dp)
                .testTag("citation_manager_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WordBluePrimary)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Fuentes, Citas y Referencias",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp
                            )
                            Text(
                                text = "Formato activo: ${activeStyle.labelEs} · ${config.sources.size} fuentes · ${occurrences.size} citas",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("citation_manager_close")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Cerrar gestor de citas", tint = Color.White)
                    }
                }

                // Quick Style Switcher Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF3F6FA))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Estilo:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RibbonIconMuted
                    )
                    listOf(AcademicFormatStyle.APA_7, AcademicFormatStyle.VANCOUVER).forEach { style ->
                        val active = activeStyle == style
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) WordBluePrimary else Color.White,
                            border = BorderStroke(1.dp, if (active) WordBluePrimary else RibbonBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onChangeAcademicStyle(style) }
                                .testTag("citation_switch_${style.name.lowercase()}")
                        ) {
                            Text(
                                text = style.labelEs,
                                color = if (active) Color.White else RibbonIconDefault,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // 3-Tab Strip
                val tabs = listOf(
                    "Fuentes (${config.sources.size})",
                    "Citas (${occurrences.size})",
                    "Referencias (${autoReferenceBlocks.size})"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEachIndexed { idx, title ->
                        val selected = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) RibbonActiveBg else Color.Transparent,
                            border = BorderStroke(1.dp, if (selected) RibbonActiveBorder else RibbonBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable { selectedTab = idx }
                                .testTag("citation_tab_$idx")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = title,
                                    color = if (selected) WordBluePrimary else RibbonIconDefault,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = RibbonBorder)

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Bibliografía registrada",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = RibbonIconDefault
                                )
                                Button(
                                    onClick = {
                                        editingSource = null
                                        showSourceForm = !showSourceForm
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("citation_toggle_new_source")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (showSourceForm) "Ocultar formulario" else "Nueva fuente", fontSize = 12.sp)
                                }
                            }

                            if (showSourceForm) {
                                SourceEditorCard(
                                    initialSource = editingSource,
                                    onSave = { saved ->
                                        onSaveSource(saved)
                                        editingSource = null
                                        showSourceForm = false
                                    },
                                    onCancel = {
                                        editingSource = null
                                        showSourceForm = false
                                    }
                                )
                            }

                            if (effectiveStyle == AcademicFormatStyle.APA_7 && config.sources.isNotEmpty()) {
                                OutlinedTextField(
                                    value = apaPageInput,
                                    onValueChange = { apaPageInput = it },
                                    label = { Text("Página opcional al insertar cita APA (ej.: 45)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("citation_apa_page_input")
                                )
                            }

                            if (config.sources.isEmpty() && !showSourceForm) {
                                EmptyCitationBox(
                                    title = "Aún no tienes fuentes registradas",
                                    subtitle = "Registra un libro, artículo, página web o tesis para insertar citas y generar la lista de referencias automática."
                                )
                            } else {
                                config.sources.forEach { source ->
                                    SourceItemCard(
                                        source = source,
                                        effectiveStyle = effectiveStyle,
                                        onInsert = {
                                            onInsertCitation(
                                                source.id,
                                                apaPageInput.trim().takeIf { effectiveStyle == AcademicFormatStyle.APA_7 && it.isNotEmpty() }
                                            )
                                            onDismiss()
                                        },
                                        onEdit = {
                                            editingSource = source
                                            showSourceForm = true
                                        },
                                        onDelete = { onDeleteSource(source.id) }
                                    )
                                }
                            }
                        }

                        1 -> {
                            Text(
                                text = "Al mover o eliminar citas, la numeración y las referencias se recalculan automáticamente.",
                                fontSize = 11.5.sp,
                                color = RibbonIconMuted
                            )
                            if (occurrences.isEmpty()) {
                                EmptyCitationBox(
                                    title = "Sin citas insertadas en el documento",
                                    subtitle = "Ve a la pestaña Fuentes y toca «Insertar cita» para agregar una cita en la posición actual del cursor."
                                )
                            } else {
                                occurrences.forEach { occ ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF9FAFB),
                                        border = BorderStroke(1.dp, RibbonBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("citation_occ_${occ.blockId}_${occ.runIndex}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = RibbonActiveBg
                                            ) {
                                                Text(
                                                    text = occ.renderedText,
                                                    color = WordBluePrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            val sourceTitle = config.sources
                                                .firstOrNull { it.id == occ.sourceId }
                                                ?.title ?: "Fuente"
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = sourceTitle,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp,
                                                    color = RibbonIconDefault,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = occ.snippet,
                                                    fontSize = 11.sp,
                                                    color = RibbonIconMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { onMoveParagraphBlock(occ.blockId, -1) },
                                                modifier = Modifier.testTag("citation_move_up_${occ.blockId}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ArrowUpward,
                                                    contentDescription = "Subir párrafo",
                                                    tint = WordBluePrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onMoveParagraphBlock(occ.blockId, 1) },
                                                modifier = Modifier.testTag("citation_move_down_${occ.blockId}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.ArrowDownward,
                                                    contentDescription = "Bajar párrafo",
                                                    tint = WordBluePrimary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRemoveCitationOccurrence(occ.blockId, occ.runIndex) },
                                                modifier = Modifier.testTag("citation_remove_${occ.blockId}_${occ.runIndex}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Eliminar cita",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            Text(
                                text = if (effectiveStyle == AcademicFormatStyle.APA_7) {
                                    "Referencias APA 7 (orden alfabético con sangría francesa)"
                                } else {
                                    "Referencias Vancouver (numeradas según orden de aparición)"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = WordBluePrimary
                            )
                            if (autoReferenceBlocks.isEmpty()) {
                                EmptyCitationBox(
                                    title = "Lista de referencias vacía",
                                    subtitle = "Cuando insertes al menos una cita en el texto, WordStudio generará y actualizará automáticamente la sección Referencias al final del documento."
                                )
                            } else {
                                autoReferenceBlocks.forEach { block ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF9FAFB),
                                        border = BorderStroke(1.dp, RibbonBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = block.plainText,
                                            fontSize = 12.sp,
                                            color = RibbonIconDefault,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = RibbonBorder)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceEditorCard(
    initialSource: AcademicSource?,
    onSave: (AcademicSource) -> Unit,
    onCancel: () -> Unit
) {
    var type by remember(initialSource) { mutableStateOf(initialSource?.type ?: AcademicSourceType.BOOK) }
    var authors by remember(initialSource) { mutableStateOf(initialSource?.authors ?: "") }
    var year by remember(initialSource) { mutableStateOf(initialSource?.year ?: "") }
    var title by remember(initialSource) { mutableStateOf(initialSource?.title ?: "") }
    var containerOrPublisher by remember(initialSource) { mutableStateOf(initialSource?.containerOrPublisher ?: "") }
    var volumeOrEdition by remember(initialSource) { mutableStateOf(initialSource?.volumeOrEdition ?: "") }
    var issueOrCity by remember(initialSource) { mutableStateOf(initialSource?.issueOrCity ?: "") }
    var pages by remember(initialSource) { mutableStateOf(initialSource?.pages ?: "") }
    var urlOrDoi by remember(initialSource) { mutableStateOf(initialSource?.urlOrDoi ?: "") }
    var accessDate by remember(initialSource) { mutableStateOf(initialSource?.accessDate ?: "") }
    var validationErrors by remember(initialSource) { mutableStateOf<Map<String, String>>(emptyMap()) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF3F6FA),
        border = BorderStroke(1.dp, WordBluePrimary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_editor_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (initialSource == null) "Registrar nueva fuente" else "Editar fuente",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = WordBluePrimary
            )

            // Source Type Chips (Libro, Artículo, Página web, Tesis)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AcademicSourceType.entries.forEach { sourceType ->
                    val selected = type == sourceType
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) WordBluePrimary else Color.White,
                        border = BorderStroke(1.dp, if (selected) WordBluePrimary else RibbonBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { type = sourceType }
                            .testTag("source_type_${sourceType.name.lowercase()}")
                    ) {
                        Text(
                            text = sourceType.labelEs,
                            color = if (selected) Color.White else RibbonIconDefault,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = authors,
                onValueChange = {
                    authors = it
                    validationErrors = validationErrors - "authors"
                },
                label = { Text("Autor(es) * (separa múltiples con ;)") },
                placeholder = { Text("Ej.: García, M.; López, A.") },
                isError = validationErrors.containsKey("authors"),
                supportingText = validationErrors["authors"]?.let { err -> { Text(err) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("source_field_authors")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = year,
                    onValueChange = {
                        year = it
                        validationErrors = validationErrors - "year"
                    },
                    label = { Text("Año") },
                    placeholder = { Text("2024 o s. f.") },
                    isError = validationErrors.containsKey("year"),
                    supportingText = validationErrors["year"]?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.4f)
                        .testTag("source_field_year")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationErrors = validationErrors - "title"
                    },
                    label = { Text("Título *") },
                    placeholder = { Text("Título completo") },
                    isError = validationErrors.containsKey("title"),
                    supportingText = validationErrors["title"]?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.6f)
                        .testTag("source_field_title")
                )
            }

            val venueLabel = when (type) {
                AcademicSourceType.BOOK -> "Editorial *"
                AcademicSourceType.ARTICLE -> "Nombre de la revista *"
                AcademicSourceType.WEB_PAGE -> "Sitio web / Organización"
                AcademicSourceType.THESIS -> "Universidad / Institución *"
            }
            OutlinedTextField(
                value = containerOrPublisher,
                onValueChange = {
                    containerOrPublisher = it
                    validationErrors = validationErrors - "containerOrPublisher"
                },
                label = { Text(venueLabel) },
                isError = validationErrors.containsKey("containerOrPublisher"),
                supportingText = validationErrors["containerOrPublisher"]?.let { err -> { Text(err) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("source_field_venue")
            )

            if (type == AcademicSourceType.ARTICLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = volumeOrEdition,
                        onValueChange = { volumeOrEdition = it },
                        label = { Text("Vol.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = issueOrCity,
                        onValueChange = { issueOrCity = it },
                        label = { Text("Núm.") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pages,
                        onValueChange = { pages = it },
                        label = { Text("Páginas") },
                        placeholder = { Text("12-25") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }

            if (type == AcademicSourceType.THESIS) {
                OutlinedTextField(
                    value = volumeOrEdition,
                    onValueChange = { volumeOrEdition = it },
                    label = { Text("Tipo de tesis (ej.: Tesis de licenciatura)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = urlOrDoi,
                onValueChange = {
                    urlOrDoi = it
                    validationErrors = validationErrors - "urlOrDoi"
                },
                label = { Text(if (type == AcademicSourceType.WEB_PAGE) "URL *" else "DOI o URL (opcional)") },
                placeholder = { Text("https://...") },
                isError = validationErrors.containsKey("urlOrDoi"),
                supportingText = validationErrors["urlOrDoi"]?.let { err -> { Text(err) } },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("source_field_url")
            )

            if (type == AcademicSourceType.WEB_PAGE) {
                OutlinedTextField(
                    value = accessDate,
                    onValueChange = { accessDate = it },
                    label = { Text("Fecha de consulta (opcional)") },
                    placeholder = { Text("Ej.: 15 de mayo de 2025") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Cancelar")
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        val candidate = AcademicSource(
                            id = initialSource?.id ?: UUID.randomUUID().toString(),
                            type = type,
                            authors = authors.trim(),
                            year = year.trim(),
                            title = title.trim(),
                            containerOrPublisher = containerOrPublisher.trim(),
                            volumeOrEdition = volumeOrEdition.trim(),
                            issueOrCity = issueOrCity.trim(),
                            pages = pages.trim(),
                            urlOrDoi = urlOrDoi.trim(),
                            accessDate = accessDate.trim()
                        )
                        val validation = AcademicCitationEngine.validateSource(candidate)
                        if (validation.isValid) {
                            onSave(candidate)
                        } else {
                            validationErrors = validation.fieldErrors
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("source_save_button")
                ) {
                    Text("Guardar fuente")
                }
            }
        }
    }
}

@Composable
private fun SourceItemCard(
    source: AcademicSource,
    effectiveStyle: AcademicFormatStyle,
    onInsert: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_item_${source.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = RibbonActiveBg
                    ) {
                        Text(
                            text = source.type.labelEs,
                            color = WordBluePrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${source.authors} (${source.year})",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = RibbonIconDefault,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("source_edit_${source.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Editar fuente",
                            tint = RibbonIconMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("source_delete_${source.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Eliminar fuente",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = source.title,
                fontSize = 12.sp,
                fontStyle = if (source.type == AcademicSourceType.BOOK || source.type == AcademicSourceType.THESIS) {
                    FontStyle.Italic
                } else {
                    FontStyle.Normal
                },
                color = RibbonIconDefault,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (effectiveStyle == AcademicFormatStyle.APA_7) {
                        AcademicCitationEngine.formatApaInTextCitation(source)
                    } else {
                        "Cita numérica Vancouver"
                    },
                    fontSize = 11.sp,
                    color = RibbonIconMuted
                )
                Button(
                    onClick = onInsert,
                    colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("source_insert_citation_${source.id}")
                ) {
                    Icon(Icons.Filled.FormatQuote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Insertar cita", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyCitationBox(
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF9FAFB),
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = RibbonIconDefault
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = RibbonIconMuted
            )
        }
    }
}
