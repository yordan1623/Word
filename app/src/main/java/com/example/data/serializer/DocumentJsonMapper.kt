package com.example.data.serializer

import com.example.domain.model.AcademicDocumentConfig
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AcademicSource
import com.example.domain.model.AcademicSourceType
import com.example.domain.model.ApaCoverPageData
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageNumberPosition
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSetup
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableCellPadding
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TableRowModel
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextScript
import com.example.domain.model.TextStyleFormat
import com.example.domain.model.TocEntry
import com.example.domain.model.TocLeaderStyle
import com.example.ui.theme.DocumentFonts
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Deterministic JSON serializer for persisting rich DocumentModel graphs locally in Room.
 */
object DocumentJsonMapper {

    fun toJson(document: DocumentModel): String {
        val root = JSONObject()
        root.put("id", document.id)
        root.put("title", document.title)
        root.put("language", document.language)
        root.put("createdAt", document.createdAt)
        root.put("updatedAt", document.updatedAt)

        val setupJson = JSONObject().apply {
            put("marginPreset", document.pageSetup.marginPreset.name)
            put("orientation", document.pageSetup.orientation.name)
            put("pageSize", document.pageSetup.pageSize.name)
            put("showRulers", document.pageSetup.showRulers)
            put("themePreset", document.pageSetup.themePreset.name)
            put("pageBackgroundArgb", document.pageSetup.pageBackgroundArgb)
            document.pageSetup.leftMarginDp?.let { put("leftMarginDp", it.toDouble()) }
            document.pageSetup.rightMarginDp?.let { put("rightMarginDp", it.toDouble()) }
            document.pageSetup.topMarginDp?.let { put("topMarginDp", it.toDouble()) }
            document.pageSetup.bottomMarginDp?.let { put("bottomMarginDp", it.toDouble()) }
            put("showPageNumbers", document.pageSetup.showPageNumbers)
            put("pageNumberPosition", document.pageSetup.pageNumberPosition.name)
        }
        root.put("pageSetup", setupJson)
        root.put("academicConfig", encodeAcademicConfig(document.academicConfig))

        val blocksArray = JSONArray()
        for (block in document.blocks) {
            blocksArray.put(encodeBlock(block))
        }
        root.put("blocks", blocksArray)
        return root.toString()
    }

    fun fromJson(json: String): DocumentModel? = runCatching {
        val root = JSONObject(json)
        val setupObj = root.optJSONObject("pageSetup")
        fun optNullableFloat(obj: JSONObject?, key: String): Float? =
            if (obj != null && obj.has(key) && !obj.isNull(key)) obj.optDouble(key).toFloat() else null

        val pageSetup = PageSetup(
            marginPreset = parseEnum(setupObj?.optString("marginPreset"), MarginPreset.NORMAL),
            orientation = parseEnum(setupObj?.optString("orientation"), PageOrientation.PORTRAIT),
            pageSize = parseEnum(setupObj?.optString("pageSize"), PageSizePreset.A4),
            showRulers = setupObj?.optBoolean("showRulers", true) ?: true,
            themePreset = parseEnum(setupObj?.optString("themePreset"), DocumentThemePreset.OFFICE_CLASSIC),
            pageBackgroundArgb = setupObj?.optLong("pageBackgroundArgb", 0xFFFFFFFFL) ?: 0xFFFFFFFFL,
            leftMarginDp = optNullableFloat(setupObj, "leftMarginDp"),
            rightMarginDp = optNullableFloat(setupObj, "rightMarginDp"),
            topMarginDp = optNullableFloat(setupObj, "topMarginDp"),
            bottomMarginDp = optNullableFloat(setupObj, "bottomMarginDp"),
            showPageNumbers = setupObj?.optBoolean("showPageNumbers", false) ?: false,
            pageNumberPosition = parseEnum(setupObj?.optString("pageNumberPosition"), PageNumberPosition.BOTTOM_RIGHT)
        )

        val academicConfig = decodeAcademicConfig(root.optJSONObject("academicConfig"))

        val blocksArray = root.optJSONArray("blocks") ?: JSONArray()
        val blocks = mutableListOf<DocumentBlock>()
        for (i in 0 until blocksArray.length()) {
            val blockObj = blocksArray.optJSONObject(i) ?: continue
            decodeBlock(blockObj)?.let { blocks.add(it) }
        }

        DocumentModel(
            id = root.optString("id", UUID.randomUUID().toString()),
            title = root.optString("title", "Documento1.docx"),
            language = root.optString("language", "Español (España)"),
            pageSetup = pageSetup,
            blocks = blocks,
            academicConfig = academicConfig,
            createdAt = root.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = root.optLong("updatedAt", System.currentTimeMillis())
        )
    }.getOrNull()

    private fun encodeAcademicConfig(config: AcademicDocumentConfig): JSONObject = JSONObject().apply {
        put("style", config.style.name)
        put("includeCoverPage", config.includeCoverPage)
        put("coverPage", JSONObject().apply {
            put("paperTitle", config.coverPage.paperTitle)
            put("studentName", config.coverPage.studentName)
            put("institution", config.coverPage.institution)
            put("course", config.coverPage.course)
            put("instructor", config.coverPage.instructor)
            put("date", config.coverPage.date)
        })
        val sourcesArr = JSONArray()
        for (src in config.sources) {
            sourcesArr.put(JSONObject().apply {
                put("id", src.id)
                put("type", src.type.name)
                put("authors", src.authors)
                put("year", src.year)
                put("title", src.title)
                put("containerOrPublisher", src.containerOrPublisher)
                put("volumeOrEdition", src.volumeOrEdition)
                put("issueOrCity", src.issueOrCity)
                put("pages", src.pages)
                put("urlOrDoi", src.urlOrDoi)
                put("accessDate", src.accessDate)
            })
        }
        put("sources", sourcesArr)
    }

    private fun decodeAcademicConfig(obj: JSONObject?): AcademicDocumentConfig {
        if (obj == null) return AcademicDocumentConfig()
        val coverObj = obj.optJSONObject("coverPage")
        val cover = ApaCoverPageData(
            paperTitle = coverObj?.optString("paperTitle", "") ?: "",
            studentName = coverObj?.optString("studentName", "") ?: "",
            institution = coverObj?.optString("institution", "") ?: "",
            course = coverObj?.optString("course", "") ?: "",
            instructor = coverObj?.optString("instructor", "") ?: "",
            date = coverObj?.optString("date", "") ?: ""
        )
        val sourcesArr = obj.optJSONArray("sources") ?: JSONArray()
        val sources = mutableListOf<AcademicSource>()
        for (i in 0 until sourcesArr.length()) {
            val sObj = sourcesArr.optJSONObject(i) ?: continue
            sources.add(
                AcademicSource(
                    id = sObj.optString("id", UUID.randomUUID().toString()),
                    type = parseEnum(sObj.optString("type"), AcademicSourceType.BOOK),
                    authors = sObj.optString("authors", ""),
                    year = sObj.optString("year", ""),
                    title = sObj.optString("title", ""),
                    containerOrPublisher = sObj.optString("containerOrPublisher", ""),
                    volumeOrEdition = sObj.optString("volumeOrEdition", ""),
                    issueOrCity = sObj.optString("issueOrCity", ""),
                    pages = sObj.optString("pages", ""),
                    urlOrDoi = sObj.optString("urlOrDoi", ""),
                    accessDate = sObj.optString("accessDate", "")
                )
            )
        }
        return AcademicDocumentConfig(
            style = parseEnum(obj.optString("style"), AcademicFormatStyle.NONE),
            coverPage = cover,
            includeCoverPage = obj.optBoolean("includeCoverPage", false),
            sources = sources
        )
    }

    private fun encodeBlock(block: DocumentBlock): JSONObject = when (block) {
        is ParagraphBlock -> JSONObject().apply {
            put("type", "paragraph")
            put("id", block.id)
            put("styleType", block.styleType.name)
            put("alignment", block.alignment.name)
            put("listType", block.listType.name)
            put("lineSpacing", block.lineSpacing.toDouble())
            put("indentLevel", block.indentLevel)
            put("firstLineIndentDp", block.firstLineIndentDp.toDouble())
            put("leftIndentDp", block.leftIndentDp.toDouble())
            put("rightIndentDp", block.rightIndentDp.toDouble())
            put("spaceBeforeDp", block.spaceBeforeDp.toDouble())
            put("spaceAfterDp", block.spaceAfterDp.toDouble())
            val runsArr = JSONArray()
            for (run in block.runs) {
                runsArr.put(encodeRun(run))
            }
            put("runs", runsArr)
        }
        is TableBlock -> JSONObject().apply {
            put("type", "table")
            put("id", block.id)
            put("caption", block.caption)
            put("borders", JSONObject().apply {
                put("style", block.borders.style.name)
                put("lineType", block.borders.lineType.name)
                put("widthDp", block.borders.widthDp.toDouble())
                put("colorArgb", block.borders.colorArgb)
            })
            val weightsArr = JSONArray()
            block.resolvedColumnWeights.forEach { weightsArr.put(it.toDouble()) }
            put("columnWeights", weightsArr)
            put("cellPadding", block.cellPadding.name)
            put("bandedRows", block.bandedRows)
            val rowsArr = JSONArray()
            for (row in block.rows) {
                val rowObj = JSONObject().apply {
                    put("id", row.id)
                    put("isHeaderRow", row.isHeaderRow)
                    val cellsArr = JSONArray()
                    for (cell in row.cells) {
                        cellsArr.put(JSONObject().apply {
                            put("id", cell.id)
                            put("text", cell.text)
                            put("isBold", cell.isBold)
                            put("isItalic", cell.isItalic)
                            put("alignment", cell.alignment.name)
                            if (cell.backgroundColorArgb != null) {
                                put("backgroundColorArgb", cell.backgroundColorArgb)
                            }
                            put("textColorArgb", cell.textColorArgb)
                            put("fontSizePt", cell.fontSizePt.toDouble())
                            put("colSpan", cell.colSpan)
                            put("rowSpan", cell.rowSpan)
                            if (cell.mergedIntoCellId != null) {
                                put("mergedIntoCellId", cell.mergedIntoCellId)
                            }
                        })
                    }
                    put("cells", cellsArr)
                }
                rowsArr.put(rowObj)
            }
            put("rows", rowsArr)
        }
        is PageBreakBlock -> JSONObject().apply {
            put("type", "page_break")
            put("id", block.id)
        }
        is DividerBlock -> JSONObject().apply {
            put("type", "divider")
            put("id", block.id)
        }
        is ImageBlock -> JSONObject().apply {
            put("type", "image")
            put("id", block.id)
            put("localFilePath", block.localFilePath)
            put("caption", block.caption)
            put("naturalWidthPx", block.naturalWidthPx)
            put("naturalHeightPx", block.naturalHeightPx)
            put("widthDp", block.widthDp.toDouble())
            put("heightDp", block.heightDp.toDouble())
            put("lockAspectRatio", block.lockAspectRatio)
            put("wrapMode", block.wrapMode.name)
            put("alignment", block.alignment.name)
            put("offsetXFraction", block.offsetXFraction.toDouble())
            put("offsetYDp", block.offsetYDp.toDouble())
            put("wrapMarginDp", block.wrapMarginDp.toDouble())
            put("opacity", block.opacity.toDouble())
        }
        is TableOfContentsBlock -> JSONObject().apply {
            put("type", "toc")
            put("id", block.id)
            put("title", block.title)
            put("maxLevel", block.maxLevel)
            put("includeSubtitle", block.includeSubtitle)
            put("leaderStyle", block.leaderStyle.name)
            put("isOutdated", block.isOutdated)
            put("lastUpdatedAt", block.lastUpdatedAt)
            val entriesArr = JSONArray()
            for (entry in block.entries) {
                entriesArr.put(JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("level", entry.level)
                    put("pageNumber", entry.pageNumber)
                    put("blockIndex", entry.blockIndex)
                })
            }
            put("entries", entriesArr)
        }
    }

    private fun encodeRun(run: TextRun): JSONObject = JSONObject().apply {
        put("text", run.text)
        put("fontFamily", run.format.fontFamily)
        put("fontSizePt", run.format.fontSizePt.toDouble())
        put("isBold", run.format.isBold)
        put("isItalic", run.format.isItalic)
        put("isUnderline", run.format.isUnderline)
        put("isStrikethrough", run.format.isStrikethrough)
        put("script", run.format.script.name)
        put("letterSpacingSp", run.format.letterSpacingSp.toDouble())
        put("textColorArgb", run.format.textColorArgb)
        if (run.format.highlightColorArgb != null) {
            put("highlightColorArgb", run.format.highlightColorArgb)
        }
        if (run.citationSourceId != null) {
            put("citationSourceId", run.citationSourceId)
        }
        if (run.citationPage != null) {
            put("citationPage", run.citationPage)
        }
    }

    private fun decodeBlock(obj: JSONObject): DocumentBlock? {
        val id = obj.optString("id", UUID.randomUUID().toString())
        return when (obj.optString("type")) {
            "paragraph" -> {
                val runsArr = obj.optJSONArray("runs") ?: JSONArray()
                val runs = mutableListOf<TextRun>()
                for (i in 0 until runsArr.length()) {
                    val runObj = runsArr.optJSONObject(i) ?: continue
                    runs.add(decodeRun(runObj))
                }
                ParagraphBlock(
                    id = id,
                    runs = runs.ifEmpty { listOf(TextRun("")) },
                    styleType = parseEnum(obj.optString("styleType"), ParagraphStyleType.NORMAL),
                    alignment = parseEnum(obj.optString("alignment"), TextAlignment.LEFT),
                    listType = parseEnum(obj.optString("listType"), ListStyleType.NONE),
                    lineSpacing = obj.optDouble("lineSpacing", 1.15).toFloat(),
                    indentLevel = obj.optInt("indentLevel", 0),
                    firstLineIndentDp = obj.optDouble("firstLineIndentDp", 0.0).toFloat(),
                    leftIndentDp = obj.optDouble("leftIndentDp", 0.0).toFloat(),
                    rightIndentDp = obj.optDouble("rightIndentDp", 0.0).toFloat(),
                    spaceBeforeDp = obj.optDouble("spaceBeforeDp", 0.0).toFloat(),
                    spaceAfterDp = obj.optDouble("spaceAfterDp", 6.0).toFloat()
                )
            }
            "table" -> {
                val rowsArr = obj.optJSONArray("rows") ?: JSONArray()
                val rows = mutableListOf<TableRowModel>()
                for (r in 0 until rowsArr.length()) {
                    val rowObj = rowsArr.optJSONObject(r) ?: continue
                    val cellsArr = rowObj.optJSONArray("cells") ?: JSONArray()
                    val cells = mutableListOf<TableCellModel>()
                    for (c in 0 until cellsArr.length()) {
                        val cellObj = cellsArr.optJSONObject(c) ?: continue
                        val bgColor = if (cellObj.has("backgroundColorArgb") && !cellObj.isNull("backgroundColorArgb")) {
                            cellObj.optLong("backgroundColorArgb")
                        } else null
                        cells.add(
                            TableCellModel(
                                id = cellObj.optString("id", UUID.randomUUID().toString()),
                                text = cellObj.optString("text", ""),
                                isBold = cellObj.optBoolean("isBold", false),
                                isItalic = cellObj.optBoolean("isItalic", false),
                                alignment = parseEnum(cellObj.optString("alignment"), TextAlignment.CENTER),
                                backgroundColorArgb = bgColor,
                                textColorArgb = cellObj.optLong("textColorArgb", 0xFF1A1C20L),
                                fontSizePt = cellObj.optDouble("fontSizePt", 12.0).toFloat(),
                                colSpan = cellObj.optInt("colSpan", 1),
                                rowSpan = cellObj.optInt("rowSpan", 1),
                                mergedIntoCellId = if (cellObj.has("mergedIntoCellId") && !cellObj.isNull("mergedIntoCellId")) {
                                    cellObj.optString("mergedIntoCellId").takeIf { it.isNotBlank() }
                                } else null
                            )
                        )
                    }
                    rows.add(
                        TableRowModel(
                            id = rowObj.optString("id", UUID.randomUUID().toString()),
                            cells = cells,
                            isHeaderRow = rowObj.optBoolean("isHeaderRow", false)
                        )
                    )
                }
                val bordersObj = obj.optJSONObject("borders")
                val borders = if (bordersObj != null) {
                    TableBorders(
                        style = parseEnum(bordersObj.optString("style"), TableBorderStyle.ALL_GRID),
                        lineType = parseEnum(bordersObj.optString("lineType"), TableBorderLineType.SOLID),
                        widthDp = bordersObj.optDouble("widthDp", 1.0).toFloat(),
                        colorArgb = bordersObj.optLong("colorArgb", 0xFF3E4551L)
                    )
                } else {
                    // Backward compatibility with legacy showBorders/borderColorArgb schema
                    val legacyShow = obj.optBoolean("showBorders", true)
                    TableBorders(
                        style = if (legacyShow) TableBorderStyle.ALL_GRID else TableBorderStyle.NONE,
                        colorArgb = obj.optLong("borderColorArgb", 0xFF3E4551L)
                    )
                }
                val weightsArr = obj.optJSONArray("columnWeights")
                val weights = mutableListOf<Float>()
                if (weightsArr != null) {
                    for (w in 0 until weightsArr.length()) {
                        weights.add(weightsArr.optDouble(w, 1.0).toFloat())
                    }
                }
                TableBlock(
                    id = id,
                    caption = obj.optString("caption", ""),
                    rows = rows,
                    borders = borders,
                    columnWeights = weights,
                    cellPadding = parseEnum(obj.optString("cellPadding"), TableCellPadding.NORMAL),
                    bandedRows = obj.optBoolean("bandedRows", false)
                )
            }
            "page_break" -> PageBreakBlock(id = id)
            "divider" -> DividerBlock(id = id)
            "image" -> ImageBlock(
                id = id,
                localFilePath = obj.optString("localFilePath", ""),
                caption = obj.optString("caption", ""),
                naturalWidthPx = obj.optInt("naturalWidthPx", 800),
                naturalHeightPx = obj.optInt("naturalHeightPx", 600),
                widthDp = obj.optDouble("widthDp", 200.0).toFloat(),
                heightDp = obj.optDouble("heightDp", 150.0).toFloat(),
                lockAspectRatio = obj.optBoolean("lockAspectRatio", true),
                wrapMode = parseEnum(obj.optString("wrapMode"), ImageWrapMode.IN_LINE),
                alignment = parseEnum(obj.optString("alignment"), TextAlignment.CENTER),
                offsetXFraction = obj.optDouble("offsetXFraction", 0.08).toFloat(),
                offsetYDp = obj.optDouble("offsetYDp", 24.0).toFloat(),
                wrapMarginDp = obj.optDouble("wrapMarginDp", 12.0).toFloat(),
                opacity = obj.optDouble("opacity", 1.0).toFloat()
            )
            "toc" -> {
                val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
                val entries = mutableListOf<TocEntry>()
                for (i in 0 until entriesArr.length()) {
                    val eObj = entriesArr.optJSONObject(i) ?: continue
                    entries.add(
                        TocEntry(
                            id = eObj.optString("id", ""),
                            title = eObj.optString("title", ""),
                            level = eObj.optInt("level", 1).coerceIn(1, 5),
                            pageNumber = eObj.optInt("pageNumber", 1).coerceAtLeast(1),
                            blockIndex = eObj.optInt("blockIndex", 0).coerceAtLeast(0)
                        )
                    )
                }
                TableOfContentsBlock(
                    id = id,
                    title = obj.optString("title", "Tabla de contenido"),
                    maxLevel = obj.optInt("maxLevel", 3).coerceIn(1, 5),
                    includeSubtitle = obj.optBoolean("includeSubtitle", false),
                    leaderStyle = parseEnum(obj.optString("leaderStyle"), TocLeaderStyle.DOTS),
                    entries = entries,
                    isOutdated = obj.optBoolean("isOutdated", false),
                    lastUpdatedAt = obj.optLong("lastUpdatedAt", System.currentTimeMillis())
                )
            }
            else -> null
        }
    }

    private fun decodeRun(obj: JSONObject): TextRun {
        val highlight = if (obj.has("highlightColorArgb") && !obj.isNull("highlightColorArgb")) {
            obj.optLong("highlightColorArgb")
        } else null
        val citationSourceId = if (obj.has("citationSourceId") && !obj.isNull("citationSourceId")) {
            obj.optString("citationSourceId").takeIf { it.isNotBlank() }
        } else null
        val citationPage = if (obj.has("citationPage") && !obj.isNull("citationPage")) {
            obj.optString("citationPage").takeIf { it.isNotBlank() }
        } else null
        return TextRun(
            text = obj.optString("text", ""),
            format = TextStyleFormat(
                fontFamily = obj.optString("fontFamily", DocumentFonts.CALIBRI),
                fontSizePt = obj.optDouble("fontSizePt", 12.0).toFloat(),
                isBold = obj.optBoolean("isBold", false),
                isItalic = obj.optBoolean("isItalic", false),
                isUnderline = obj.optBoolean("isUnderline", false),
                isStrikethrough = obj.optBoolean("isStrikethrough", false),
                script = parseEnum(obj.optString("script"), TextScript.NONE),
                letterSpacingSp = obj.optDouble("letterSpacingSp", 0.0).toFloat(),
                textColorArgb = obj.optLong("textColorArgb", 0xFF1A1C20L),
                highlightColorArgb = highlight
            ),
            citationSourceId = citationSourceId,
            citationPage = citationPage
        )
    }

    private inline fun <reified T : Enum<T>> parseEnum(value: String?, fallback: T): T {
        if (value.isNullOrBlank()) return fallback
        return enumValues<T>().firstOrNull { it.name == value } ?: fallback
    }
}
