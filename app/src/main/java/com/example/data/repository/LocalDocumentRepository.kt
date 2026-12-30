package com.example.data.repository

import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.local.DocumentRevisionDao
import com.example.data.local.DocumentRevisionEntity
import com.example.data.serializer.DocumentJsonMapper
import com.example.domain.engine.DocumentAnalysisEngine
import com.example.domain.engine.FormattingEngine
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentRevisionSummary
import com.example.domain.model.DocumentSummary
import com.example.domain.model.ListStyleType
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageSetup
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableRowModel
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.repository.BackupDocumentSnapshot
import com.example.domain.repository.BackupRevisionSnapshot
import com.example.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

class LocalDocumentRepository(
    private val documentDao: DocumentDao,
    private val revisionDao: DocumentRevisionDao
) : DocumentRepository {

    override fun observeDocumentSummaries(): Flow<List<DocumentSummary>> {
        return documentDao.observeAll().map { entities -> entities.map { it.toSummary() } }
    }

    override fun searchDocumentSummaries(query: String): Flow<List<DocumentSummary>> {
        val trimmed = query.trim()
        val source = if (trimmed.isEmpty()) documentDao.observeAll() else documentDao.searchDocuments(trimmed)
        return source.map { entities -> entities.map { it.toSummary() } }
    }

    override suspend fun getDocumentById(id: String): DocumentModel? = withContext(Dispatchers.IO) {
        val entity = documentDao.getById(id) ?: return@withContext null
        DocumentJsonMapper.fromJson(entity.payloadJson)
    }

    override suspend fun saveDocument(document: DocumentModel) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingPinned = documentDao.getById(document.id)?.isPinned ?: false
        val updated = document.copy(updatedAt = now)
        val stats = DocumentAnalysisEngine.computeStats(updated)
        val snippet = DocumentAnalysisEngine.extractPreviewSnippet(updated)
        val entity = DocumentEntity(
            id = updated.id,
            title = updated.title,
            language = updated.language,
            previewSnippet = snippet,
            wordCount = stats.wordCount,
            pageCount = stats.pageCount,
            tableCount = stats.tableCount,
            isPinned = existingPinned,
            schemaVersion = 3,
            academicFormat = updated.academicConfig.style.name,
            payloadJson = DocumentJsonMapper.toJson(updated),
            createdAt = updated.createdAt,
            updatedAt = now
        )
        documentDao.upsert(entity)
    }

    override suspend fun togglePin(id: String, pinned: Boolean) = withContext(Dispatchers.IO) {
        documentDao.setPinned(id, pinned)
    }

    override suspend fun deleteDocument(id: String) = withContext(Dispatchers.IO) {
        documentDao.deleteById(id)
    }

    override suspend fun ensureDefaultDocument(): DocumentModel = withContext(Dispatchers.IO) {
        val recent = documentDao.getMostRecent()
        if (recent != null) {
            DocumentJsonMapper.fromJson(recent.payloadJson)?.let { return@withContext it }
        }
        val seed = createInitialSeedDocument()
        saveDocument(seed)
        saveRevisionSnapshot(seed, "Versión inicial")
        seed
    }

    override suspend fun createBlankDocument(title: String): DocumentModel = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val blank = DocumentModel(
            id = UUID.randomUUID().toString(),
            title = if (title.endsWith(".docx", ignoreCase = true)) title else "$title.docx",
            language = "Español (España)",
            pageSetup = PageSetup(),
            blocks = listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("", FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL))),
                    styleType = ParagraphStyleType.NORMAL
                )
            ),
            createdAt = now,
            updatedAt = now
        )
        saveDocument(blank)
        blank
    }

    override suspend fun createTemplateDocument(title: String): DocumentModel = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val h1 = FormattingEngine.stylePresetFormat(ParagraphStyleType.HEADING_1)
        val subtitle = FormattingEngine.stylePresetFormat(ParagraphStyleType.SUBTITLE)
        val body = FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
        val headerBg = 0xFFE3EDF9L

        val template = DocumentModel(
            id = UUID.randomUUID().toString(),
            title = if (title.endsWith(".docx", ignoreCase = true)) title else "$title.docx",
            language = "Español (España)",
            pageSetup = PageSetup(),
            blocks = listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("Informe Ejecutivo Mensual", h1)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Resumen de desempeño, indicadores clave y próximos pasos", subtitle)),
                    styleType = ParagraphStyleType.SUBTITLE,
                    spaceAfterDp = 12f
                ),
                ParagraphBlock(
                    runs = listOf(
                        TextRun("Este informe consolidado resume los resultados operativos del trimestre actual y establece las metas prioritarias para el siguiente ciclo.", body)
                    ),
                    spaceAfterDp = 12f
                ),
                TableBlock(
                    caption = "Indicadores Clave (KPI)",
                    rows = listOf(
                        TableRowModel(
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(id = "k-0-0", text = "Área", isBold = true, backgroundColorArgb = headerBg),
                                TableCellModel(
                                    id = "k-0-1",
                                    text = "Desempeño Q4",
                                    isBold = true,
                                    colSpan = 2,
                                    backgroundColorArgb = headerBg,
                                    textColorArgb = 0xFF1F497DL
                                ),
                                TableCellModel(id = "k-0-2", text = "", mergedIntoCellId = "k-0-1")
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Producto", isBold = true),
                                TableCellModel(text = "94%", alignment = TextAlignment.CENTER),
                                TableCellModel(text = "En meta", textColorArgb = 0xFF2E7D32L)
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Operaciones", isBold = true),
                                TableCellModel(text = "88%", alignment = TextAlignment.CENTER),
                                TableCellModel(text = "En revisión", textColorArgb = 0xFFD97706L)
                            )
                        )
                    ),
                    borders = TableBorders(
                        style = TableBorderStyle.ALL_GRID,
                        lineType = TableBorderLineType.SOLID,
                        widthDp = 1f,
                        colorArgb = 0xFF1F497DL
                    ),
                    bandedRows = true
                )
            ),
            createdAt = now,
            updatedAt = now
        )
        saveDocument(template)
        saveRevisionSnapshot(template, "Plantilla inicial")
        template
    }

    override fun observeRevisions(documentId: String): Flow<List<DocumentRevisionSummary>> {
        return revisionDao.observeRevisions(documentId).map { list ->
            list.map { entity ->
                DocumentRevisionSummary(
                    id = entity.id,
                    documentId = entity.documentId,
                    label = entity.label,
                    wordCount = entity.wordCount,
                    createdAt = entity.createdAt
                )
            }
        }
    }

    override suspend fun saveRevisionSnapshot(document: DocumentModel, label: String) = withContext(Dispatchers.IO) {
        // Ensure parent row exists to satisfy foreign-key integrity
        if (documentDao.getById(document.id) == null) {
            saveDocument(document)
        }
        val stats = DocumentAnalysisEngine.computeStats(document)
        val snapshot = DocumentRevisionEntity(
            id = UUID.randomUUID().toString(),
            documentId = document.id,
            label = label.ifBlank { "Instantánea guardada" },
            wordCount = stats.wordCount,
            payloadJson = DocumentJsonMapper.toJson(document),
            createdAt = System.currentTimeMillis()
        )
        revisionDao.insert(snapshot)
        revisionDao.pruneOldRevisions(document.id, keepCount = 15)
    }

    override suspend fun restoreRevision(revisionId: String): DocumentModel? = withContext(Dispatchers.IO) {
        val revision = revisionDao.getById(revisionId) ?: return@withContext null
        val restored = DocumentJsonMapper.fromJson(revision.payloadJson) ?: return@withContext null
        saveDocument(restored)
        restored
    }

    override suspend fun getAllDocumentsForBackup(): List<BackupDocumentSnapshot> = withContext(Dispatchers.IO) {
        documentDao.getAll().mapNotNull { entity ->
            val model = DocumentJsonMapper.fromJson(entity.payloadJson) ?: return@mapNotNull null
            val revisions = revisionDao.getRevisionsForDocument(entity.id).map { rev ->
                BackupRevisionSnapshot(
                    id = rev.id,
                    label = rev.label,
                    wordCount = rev.wordCount,
                    payloadJson = rev.payloadJson,
                    createdAt = rev.createdAt
                )
            }
            BackupDocumentSnapshot(
                document = model,
                isPinned = entity.isPinned,
                revisions = revisions
            )
        }
    }

    override suspend fun saveRestoredDocument(snapshot: BackupDocumentSnapshot) = withContext(Dispatchers.IO) {
        val doc = snapshot.document
        val stats = DocumentAnalysisEngine.computeStats(doc)
        val snippet = DocumentAnalysisEngine.extractPreviewSnippet(doc)
        val entity = DocumentEntity(
            id = doc.id,
            title = doc.title,
            language = doc.language,
            previewSnippet = snippet,
            wordCount = stats.wordCount,
            pageCount = stats.pageCount,
            tableCount = stats.tableCount,
            isPinned = snapshot.isPinned,
            schemaVersion = 3,
            academicFormat = doc.academicConfig.style.name,
            payloadJson = DocumentJsonMapper.toJson(doc),
            createdAt = doc.createdAt,
            updatedAt = doc.updatedAt
        )
        documentDao.upsert(entity)
        snapshot.revisions.forEach { rev ->
            revisionDao.insert(
                DocumentRevisionEntity(
                    id = rev.id,
                    documentId = doc.id,
                    label = rev.label,
                    wordCount = rev.wordCount,
                    payloadJson = rev.payloadJson,
                    createdAt = rev.createdAt
                )
            )
        }
        if (snapshot.revisions.isNotEmpty()) {
            revisionDao.pruneOldRevisions(doc.id, keepCount = 15)
        }
    }

    private fun DocumentEntity.toSummary(): DocumentSummary = DocumentSummary(
        id = id,
        title = title,
        language = language,
        previewSnippet = previewSnippet,
        wordCount = wordCount,
        pageCount = pageCount,
        tableCount = tableCount,
        isPinned = isPinned,
        academicFormat = AcademicFormatStyle.entries.firstOrNull { it.name == academicFormat }
            ?: AcademicFormatStyle.NONE,
        updatedAt = updatedAt
    )

    private fun createInitialSeedDocument(): DocumentModel {
        val heading1Format = FormattingEngine.stylePresetFormat(ParagraphStyleType.HEADING_1)
        val bodyFormat = FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
        val boldBodyFormat = bodyFormat.copy(isBold = true, fontSizePt = 13f)
        val headerBg = 0xFFF2F4F8L

        return DocumentModel(
            id = "seed-documento-1",
            title = "Documento1.docx",
            language = "Español (España)",
            pageSetup = PageSetup(),
            blocks = listOf(
                ParagraphBlock(
                    id = "p-title",
                    runs = listOf(TextRun("Información del Proyecto", heading1Format)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceBeforeDp = 2f,
                    spaceAfterDp = 10f
                ),
                ParagraphBlock(
                    id = "p-intro",
                    runs = listOf(
                        TextRun(
                            "Este documento presenta el esquema inicial y los objetivos clave para el desarrollo del Proyecto de Investigación 2024, orientado a analizar el impacto real de la innovación digital y la competitividad del sector.",
                            bodyFormat
                        )
                    ),
                    styleType = ParagraphStyleType.NORMAL,
                    lineSpacing = 1.15f,
                    spaceAfterDp = 14f
                ),
                ParagraphBlock(
                    id = "p-obj-header",
                    runs = listOf(TextRun("Objetivos Principales:", boldBodyFormat)),
                    styleType = ParagraphStyleType.HEADING_2,
                    spaceBeforeDp = 4f,
                    spaceAfterDp = 6f
                ),
                ParagraphBlock(
                    id = "p-bullet-1",
                    runs = listOf(TextRun("Investigar el impacto del mercado local.", bodyFormat)),
                    listType = ListStyleType.BULLET,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    id = "p-bullet-2",
                    runs = listOf(TextRun("Desarrollar una estrategia de contenido.", bodyFormat)),
                    listType = ListStyleType.BULLET,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    id = "p-bullet-3",
                    runs = listOf(TextRun("Analizar la competencia del sector.", bodyFormat)),
                    listType = ListStyleType.BULLET,
                    spaceAfterDp = 14f
                ),
                TableBlock(
                    id = "t-quarterly",
                    caption = "Resultados Trimestrales",
                    rows = listOf(
                        TableRowModel(
                            id = "r-header",
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(
                                    id = "c-q1",
                                    text = "Q1",
                                    isBold = true,
                                    alignment = TextAlignment.CENTER,
                                    backgroundColorArgb = headerBg
                                ),
                                TableCellModel(
                                    id = "c-q2",
                                    text = "Q2",
                                    isBold = true,
                                    alignment = TextAlignment.CENTER,
                                    backgroundColorArgb = headerBg
                                ),
                                TableCellModel(
                                    id = "c-q3",
                                    text = "Q3",
                                    isBold = true,
                                    alignment = TextAlignment.CENTER,
                                    backgroundColorArgb = headerBg
                                )
                            )
                        ),
                        TableRowModel(
                            id = "r-dates",
                            isHeaderRow = false,
                            cells = listOf(
                                TableCellModel(id = "c-jan", text = "Ene-Mar", alignment = TextAlignment.CENTER),
                                TableCellModel(id = "c-apr", text = "Abr-Jun", alignment = TextAlignment.CENTER),
                                TableCellModel(id = "c-jul", text = "Jul-Sep", alignment = TextAlignment.CENTER)
                            )
                        )
                    ),
                    borders = TableBorders(
                        style = TableBorderStyle.ALL_GRID,
                        lineType = TableBorderLineType.SOLID,
                        widthDp = 1f,
                        colorArgb = 0xFF3E4551L
                    ),
                    bandedRows = false
                ),
                PageBreakBlock(id = "pb-1"),
                ParagraphBlock(
                    id = "p-page2-title",
                    runs = listOf(TextRun("Plan de Ejecución y Métricas", heading1Format)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceBeforeDp = 2f,
                    spaceAfterDp = 8f
                ),
                ParagraphBlock(
                    id = "p-page2-body",
                    runs = listOf(
                        TextRun("La arquitectura del documento admite ", bodyFormat),
                        TextRun("flujo continuo", bodyFormat.copy(isBold = true)),
                        TextRun(", paginación automática y ", bodyFormat),
                        TextRun("tablas complejas", bodyFormat.copy(isItalic = true, textColorArgb = 0xFF1F497DL)),
                        TextRun(" con celdas fusionadas, bordes personalizables y guardado local en Room.", bodyFormat)
                    ),
                    styleType = ParagraphStyleType.NORMAL,
                    lineSpacing = 1.15f,
                    spaceAfterDp = 12f
                ),
                TableBlock(
                    id = "t-milestones",
                    caption = "Hitos de Entrega 2024",
                    rows = listOf(
                        TableRowModel(
                            id = "rm-0",
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(
                                    id = "cm-0-0",
                                    text = "Fase",
                                    isBold = true,
                                    rowSpan = 2,
                                    colSpan = 1,
                                    backgroundColorArgb = headerBg
                                ),
                                TableCellModel(
                                    id = "cm-0-1",
                                    text = "Seguimiento Operativo",
                                    isBold = true,
                                    colSpan = 2,
                                    rowSpan = 1,
                                    backgroundColorArgb = 0xFFE3EDF9L,
                                    textColorArgb = 0xFF1F497DL
                                ),
                                TableCellModel(
                                    id = "cm-0-2",
                                    text = "",
                                    mergedIntoCellId = "cm-0-1"
                                )
                            )
                        ),
                        TableRowModel(
                            id = "rm-1",
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(
                                    id = "cm-1-0",
                                    text = "",
                                    mergedIntoCellId = "cm-0-0"
                                ),
                                TableCellModel(id = "cm-2", text = "Entregable", isBold = true, backgroundColorArgb = headerBg),
                                TableCellModel(id = "cm-3", text = "Estado", isBold = true, backgroundColorArgb = headerBg)
                            )
                        ),
                        TableRowModel(
                            id = "rm-2",
                            cells = listOf(
                                TableCellModel(id = "cm-4", text = "Fase 1", isBold = true),
                                TableCellModel(id = "cm-5", text = "Investigación", alignment = TextAlignment.LEFT),
                                TableCellModel(id = "cm-6", text = "Completado", textColorArgb = 0xFF2E7D32L)
                            )
                        ),
                        TableRowModel(
                            id = "rm-3",
                            cells = listOf(
                                TableCellModel(id = "cm-7", text = "Fase 2", isBold = true),
                                TableCellModel(id = "cm-8", text = "Prototipo UX", alignment = TextAlignment.LEFT),
                                TableCellModel(id = "cm-9", text = "En progreso", textColorArgb = 0xFF1F497DL)
                            )
                        )
                    ),
                    borders = TableBorders(
                        style = TableBorderStyle.ALL_GRID,
                        lineType = TableBorderLineType.SOLID,
                        widthDp = 1f,
                        colorArgb = 0xFF1F497DL
                    ),
                    columnWeights = listOf(0.85f, 1.35f, 1.0f),
                    bandedRows = true
                )
            )
        )
    }
}
