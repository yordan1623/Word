package com.example.data.docx

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.example.domain.engine.ParagraphLayoutEngine
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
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
import com.example.domain.model.TocLeaderStyle
import com.example.ui.theme.DocumentFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Result of importing an external OOXML (.docx) file.
 * Always fails gracefully without crashing, preserves an intact byte-for-byte backup
 * of the original file, and reports any skipped or sensitive advanced elements as [warnings].
 */
data class DocxImportResult(
    val document: DocumentModel?,
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null,
    val originalBackupPath: String? = null,
    val originalFileName: String? = null
) {
    val isSuccess: Boolean get() = document != null && errorMessage == null
}

/**
 * Modular OOXML (.docx) import and export service compatible with Microsoft Word and Google Docs.
 *
 * - Import: unzips OOXML packages safely (word/document.xml, word/styles.xml, word/numbering.xml,
 *   word/_rels/document.xml.rels, word/media/) and reconstructs paragraphs, inline formatting,
 *   alignment, lists, basic/merged tables, embedded images, and page setup.
 * - Export: generates valid OOXML ZIP archives preserving paper preset, orientation, margins,
 *   character & paragraph styles, lists, tables, and embedded images.
 */
class DocxService(private val context: Context) {

    companion object {
        const val DOCX_MIME_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        private const val MAX_UNZIPPED_BYTES = 24L * 1024L * 1024L // 24 MB zip-bomb safety cap
        private const val TWIPS_PER_PT = 20f
        private const val TWIPS_PER_CM = 566.9291f
        private const val EMUS_PER_DP = 12700L
        private const val NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private const val NS_WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
        private const val NS_A = "http://schemas.openxmlformats.org/drawingml/2006/main"
        private const val NS_PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture"
    }

    // -------------------------------------------------------------------------
    // EXPORT (.docx)
    // -------------------------------------------------------------------------

    suspend fun exportToBytes(document: DocumentModel): ByteArray = withContext(Dispatchers.IO) {
        val baos = ByteArrayOutputStream()
        exportToOutputStream(document, baos)
        baos.toByteArray()
    }

    suspend fun exportToOutputStream(
        document: DocumentModel,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val mediaEntries = mutableListOf<EmbeddedMediaEntry>()
        val imageRelMap = mutableMapOf<String, EmbeddedMediaEntry>()
        var nextRelId = 3 // rId1 = styles.xml, rId2 = numbering.xml

        // Collect all valid embedded images first so rels & Content_Types are complete
        document.blocks.filterIsInstance<ImageBlock>().forEach { img ->
            val file = File(img.localFilePath)
            if (file.exists() && file.canRead() && file.length() > 0L) {
                val rawExt = file.extension.lowercase(Locale.ROOT)
                val ext = when (rawExt) {
                    "png" -> "png"
                    "webp" -> "webp"
                    "gif" -> "gif"
                    "bmp" -> "bmp"
                    "jpeg" -> "jpeg"
                    else -> "jpg"
                }
                val relId = "rId${nextRelId++}"
                val targetName = "image${mediaEntries.size + 1}.$ext"
                val entry = EmbeddedMediaEntry(
                    relId = relId,
                    zipPath = "word/media/$targetName",
                    relTarget = "media/$targetName",
                    extension = ext,
                    sourceFile = file
                )
                mediaEntries.add(entry)
                imageRelMap[img.id] = entry
            }
        }

        val hasPageNumbers = document.pageSetup.showPageNumbers
        val pageNumTopRight = hasPageNumbers && document.pageSetup.pageNumberPosition == PageNumberPosition.TOP_RIGHT
        val pageNumBottomRight = hasPageNumbers && document.pageSetup.pageNumberPosition == PageNumberPosition.BOTTOM_RIGHT
        val pageNumRelId = if (hasPageNumbers) "rId${nextRelId++}" else null

        ZipOutputStream(outputStream).use { zip ->
            writeZipTextEntry(
                zip,
                "[Content_Types].xml",
                buildContentTypesXml(mediaEntries, hasHeaderPageNum = pageNumTopRight, hasFooterPageNum = pageNumBottomRight)
            )
            writeZipTextEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipTextEntry(
                zip,
                "word/_rels/document.xml.rels",
                buildDocumentRelsXml(
                    mediaEntries = mediaEntries,
                    pageNumRelId = pageNumRelId,
                    isHeaderPageNum = pageNumTopRight
                )
            )
            writeZipTextEntry(zip, "word/styles.xml", buildStylesXml(document))
            writeZipTextEntry(zip, "word/numbering.xml", buildNumberingXml())
            if (pageNumTopRight) {
                writeZipTextEntry(zip, "word/header1.xml", buildPageNumberHeaderXml(document))
            } else if (pageNumBottomRight) {
                writeZipTextEntry(zip, "word/footer1.xml", buildPageNumberFooterXml(document))
            }
            writeZipTextEntry(
                zip,
                "word/document.xml",
                buildDocumentXml(
                    document = document,
                    imageRelMap = imageRelMap,
                    pageNumRelId = pageNumRelId,
                    isHeaderPageNum = pageNumTopRight
                )
            )

            mediaEntries.forEach { media ->
                zip.putNextEntry(ZipEntry(media.zipPath))
                media.sourceFile.inputStream().use { input ->
                    input.copyTo(zip)
                }
                zip.closeEntry()
            }
        }
    }

    private data class EmbeddedMediaEntry(
        val relId: String,
        val zipPath: String,
        val relTarget: String,
        val extension: String,
        val sourceFile: File
    )

    private fun writeZipTextEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildContentTypesXml(
        mediaEntries: List<EmbeddedMediaEntry>,
        hasHeaderPageNum: Boolean = false,
        hasFooterPageNum: Boolean = false
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        val usedExts = mediaEntries.map { it.extension }.toSet()
        if ("png" in usedExts) {
            sb.append("""<Default Extension="png" ContentType="image/png"/>""")
        }
        if ("jpg" in usedExts) {
            sb.append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        }
        if ("jpeg" in usedExts) {
            sb.append("""<Default Extension="jpeg" ContentType="image/jpeg"/>""")
        }
        if ("webp" in usedExts) {
            sb.append("""<Default Extension="webp" ContentType="image/webp"/>""")
        }
        if ("gif" in usedExts) {
            sb.append("""<Default Extension="gif" ContentType="image/gif"/>""")
        }
        if ("bmp" in usedExts) {
            sb.append("""<Default Extension="bmp" ContentType="image/bmp"/>""")
        }
        sb.append("""<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""")
        sb.append("""<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""")
        sb.append("""<Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/>""")
        if (hasHeaderPageNum) {
            sb.append("""<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>""")
        }
        if (hasFooterPageNum) {
            sb.append("""<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>""")
        }
        sb.append("</Types>")
        return sb.toString()
    }

    private fun buildRootRelsXml(): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""")
        append("</Relationships>")
    }

    private fun buildDocumentRelsXml(
        mediaEntries: List<EmbeddedMediaEntry>,
        pageNumRelId: String? = null,
        isHeaderPageNum: Boolean = true
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering" Target="numbering.xml"/>""")
        mediaEntries.forEach { entry ->
            append("""<Relationship Id="${entry.relId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="${entry.relTarget}"/>""")
        }
        if (pageNumRelId != null) {
            if (isHeaderPageNum) {
                append("""<Relationship Id="$pageNumRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>""")
            } else {
                append("""<Relationship Id="$pageNumRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>""")
            }
        }
        append("</Relationships>")
    }

    private fun buildPageNumberHeaderXml(document: DocumentModel): String {
        val font = escapeXml(document.pageSetup.themePreset.fontFamily)
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:hdr xmlns:w="$NS_W">""")
            append("""<w:p><w:pPr><w:jc w:val="right"/></w:pPr>""")
            append("""<w:fldSimple w:instr=" PAGE "><w:r><w:rPr><w:rFonts w:ascii="$font" w:hAnsi="$font"/><w:sz w:val="24"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
            append("""</w:p></w:hdr>""")
        }
    }

    private fun buildPageNumberFooterXml(document: DocumentModel): String {
        val font = escapeXml(document.pageSetup.themePreset.fontFamily)
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:ftr xmlns:w="$NS_W">""")
            append("""<w:p><w:pPr><w:jc w:val="right"/></w:pPr>""")
            append("""<w:fldSimple w:instr=" PAGE "><w:r><w:rPr><w:rFonts w:ascii="$font" w:hAnsi="$font"/><w:sz w:val="20"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
            append("""</w:p></w:ftr>""")
        }
    }

    private fun buildStylesXml(document: DocumentModel): String {
        val headingHex = argbToHex(document.pageSetup.themePreset.primaryHeadingArgb)
        val bodyFont = escapeXml(document.pageSetup.themePreset.fontFamily)
        val headingFont = escapeXml(document.pageSetup.themePreset.fontFamily)
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:styles xmlns:w="$NS_W">""")
            append("""<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="$bodyFont" w:hAnsi="$bodyFont"/><w:sz w:val="24"/><w:szCs w:val="24"/><w:color w:val="1A1C20"/></w:rPr></w:rPrDefault></w:docDefaults>""")
            append("""<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:spacing w:before="240" w:after="120"/></w:pPr><w:rPr><w:rFonts w:ascii="$headingFont" w:hAnsi="$headingFont"/><w:b/><w:color w:val="$headingHex"/><w:sz w:val="40"/><w:szCs w:val="40"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:spacing w:before="200" w:after="100"/></w:pPr><w:rPr><w:rFonts w:ascii="$headingFont" w:hAnsi="$headingFont"/><w:b/><w:color w:val="$headingHex"/><w:sz w:val="32"/><w:szCs w:val="32"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:basedOn w:val="Normal"/><w:qFormat/><w:rPr><w:rFonts w:ascii="$headingFont" w:hAnsi="$headingFont"/><w:b/><w:i/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Heading4"><w:name w:val="heading 4"/><w:basedOn w:val="Normal"/><w:qFormat/><w:rPr><w:rFonts w:ascii="$headingFont" w:hAnsi="$headingFont"/><w:b/><w:sz w:val="24"/><w:szCs w:val="24"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Heading5"><w:name w:val="heading 5"/><w:basedOn w:val="Normal"/><w:qFormat/><w:rPr><w:rFonts w:ascii="$headingFont" w:hAnsi="$headingFont"/><w:b/><w:i/><w:sz w:val="24"/><w:szCs w:val="24"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Subtitle"><w:name w:val="Subtitle"/><w:basedOn w:val="Normal"/><w:qFormat/><w:rPr><w:i/><w:color w:val="5B6574"/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr></w:style>""")
            append("""<w:style w:type="paragraph" w:styleId="Quote"><w:name w:val="Quote"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr><w:ind w:left="480"/><w:pBdr><w:left w:val="single" w:sz="12" w:space="8" w:color="$headingHex"/></w:pBdr></w:pPr><w:rPr><w:i/><w:color w:val="3F4B5B"/></w:rPr></w:style>""")
            append("</w:styles>")
        }
    }

    private fun buildNumberingXml(): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:numbering xmlns:w="$NS_W">""")
        // Abstract 0: Bullet list
        append("""<w:abstractNum w:abstractNumId="0">""")
        for (lvl in 0..4) {
            val leftTwips = 720 * (lvl + 1)
            append("""<w:lvl w:ilvl="$lvl"><w:start w:val="1"/><w:numFmt w:val="bullet"/><w:lvlText w:val="•"/><w:lvlJc w:val="left"/><w:pPr><w:ind w:left="$leftTwips" w:hanging="360"/></w:pPr></w:lvl>""")
        }
        append("</w:abstractNum>")
        // Abstract 1: Numbered list
        append("""<w:abstractNum w:abstractNumId="1">""")
        for (lvl in 0..4) {
            val leftTwips = 720 * (lvl + 1)
            append("""<w:lvl w:ilvl="$lvl"><w:start w:val="1"/><w:numFmt w:val="decimal"/><w:lvlText w:val="%${lvl + 1}."/><w:lvlJc w:val="left"/><w:pPr><w:ind w:left="$leftTwips" w:hanging="360"/></w:pPr></w:lvl>""")
        }
        append("</w:abstractNum>")
        append("""<w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>""")
        append("""<w:num w:numId="2"><w:abstractNumId w:val="1"/></w:num>""")
        append("</w:numbering>")
    }

    private fun buildDocumentXml(
        document: DocumentModel,
        imageRelMap: Map<String, EmbeddedMediaEntry>,
        pageNumRelId: String? = null,
        isHeaderPageNum: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<w:document xmlns:w="$NS_W" xmlns:r="$NS_R" xmlns:wp="$NS_WP" xmlns:a="$NS_A" xmlns:pic="$NS_PIC">""")
        sb.append("<w:body>")

        var drawingIdCounter = 1
        document.blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> appendParagraphXml(sb, block)
                is TableBlock -> appendTableXml(sb, block)
                is ImageBlock -> {
                    val media = imageRelMap[block.id]
                    if (media != null) {
                        appendImageParagraphXml(sb, block, media, drawingIdCounter++, document.pageSetup)
                    }
                }
                is DividerBlock -> {
                    sb.append("""<w:p><w:pPr><w:pBdr><w:bottom w:val="single" w:sz="6" w:space="1" w:color="B0BEC5"/></w:pBdr></w:pPr></w:p>""")
                }
                is PageBreakBlock -> {
                    sb.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                }
                is TableOfContentsBlock -> {
                    appendTocXml(sb, block, document.pageSetup.themePreset.primaryHeadingArgb)
                }
            }
        }

        appendSectionPropertiesXml(sb, document.pageSetup, pageNumRelId, isHeaderPageNum)
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun appendTocXml(
        sb: StringBuilder,
        toc: TableOfContentsBlock,
        headingArgb: Long
    ) {
        val hexColor = String.format("%06X", headingArgb and 0xFFFFFFL)
        sb.append("""<w:p><w:pPr><w:spacing w:before="120" w:after="140"/><w:pBdr><w:bottom w:val="single" w:sz="6" w:space="4" w:color="$hexColor"/></w:pBdr></w:pPr>""")
        sb.append("""<w:r><w:rPr><w:b/><w:color w:val="$hexColor"/><w:sz w:val="28"/></w:rPr><w:t>${escapeXml(toc.title)}</w:t></w:r></w:p>""")

        val leaderAttr = when (toc.leaderStyle) {
            TocLeaderStyle.DOTS -> """w:leader="dot""""
            TocLeaderStyle.DASHES -> """w:leader="hyphen""""
            TocLeaderStyle.NONE -> """w:leader="none""""
        }
        toc.entries.forEach { entry ->
            val indentTwips = ((entry.level - 1).coerceAtLeast(0)) * 320
            val szHalfPt = when (entry.level) {
                1 -> 24
                2 -> 22
                else -> 20
            }
            val boldTag = if (entry.level == 1) "<w:b/>" else ""
            sb.append("""<w:p><w:pPr><w:ind w:left="$indentTwips"/><w:spacing w:after="60"/><w:tabs><w:tab w:val="right" $leaderAttr w:pos="9000"/></w:tabs></w:pPr>""")
            sb.append("""<w:r><w:rPr>$boldTag<w:sz w:val="$szHalfPt"/></w:rPr><w:t xml:space="preserve">${escapeXml(entry.title)}</w:t></w:r>""")
            sb.append("""<w:r><w:tab/></w:r>""")
            sb.append("""<w:r><w:rPr>$boldTag<w:sz w:val="$szHalfPt"/></w:rPr><w:t>${entry.pageNumber}</w:t></w:r></w:p>""")
        }
    }

    private fun appendParagraphXml(sb: StringBuilder, paragraph: ParagraphBlock) {
        sb.append("<w:p><w:pPr>")
        val styleId = when (paragraph.styleType) {
            ParagraphStyleType.HEADING_1 -> "Heading1"
            ParagraphStyleType.HEADING_2 -> "Heading2"
            ParagraphStyleType.HEADING_3 -> "Heading3"
            ParagraphStyleType.HEADING_4 -> "Heading4"
            ParagraphStyleType.HEADING_5 -> "Heading5"
            ParagraphStyleType.SUBTITLE -> "Subtitle"
            ParagraphStyleType.QUOTE -> "Quote"
            ParagraphStyleType.NORMAL -> null
        }
        if (styleId != null) {
            sb.append("""<w:pStyle w:val="$styleId"/>""")
        }
        if (paragraph.listType != ListStyleType.NONE) {
            val numId = if (paragraph.listType == ListStyleType.BULLET) 1 else 2
            val ilvl = paragraph.indentLevel.coerceIn(0, 4)
            sb.append("""<w:numPr><w:ilvl w:val="$ilvl"/><w:numId w:val="$numId"/></w:numPr>""")
        }
        val jc = when (paragraph.alignment) {
            TextAlignment.LEFT -> "left"
            TextAlignment.CENTER -> "center"
            TextAlignment.RIGHT -> "right"
            TextAlignment.JUSTIFY -> "both"
        }
        sb.append("""<w:jc w:val="$jc"/>""")
        val beforeTwips = (paragraph.spaceBeforeDp * TWIPS_PER_PT).roundToInt().coerceAtLeast(0)
        val afterTwips = (paragraph.spaceAfterDp * TWIPS_PER_PT).roundToInt().coerceAtLeast(0)
        val lineVal = (paragraph.lineSpacing * 240f).roundToInt().coerceIn(200, 720)
        sb.append("""<w:spacing w:before="$beforeTwips" w:after="$afterTwips" w:line="$lineVal" w:lineRule="auto"/>""")

        // For list items, Word applies level indentation via numbering.xml (<w:numPr>),
        // so only emit extra manual leftIndentDp to avoid doubling indentation on round-trip.
        val effectiveLeftDp = if (paragraph.listType != ListStyleType.NONE) {
            paragraph.leftIndentDp
        } else {
            paragraph.indentLevel * 18f + paragraph.leftIndentDp
        }
        val leftTwips = (effectiveLeftDp * TWIPS_PER_PT).roundToInt().coerceAtLeast(0)
        val rightTwips = (paragraph.rightIndentDp * TWIPS_PER_PT).roundToInt().coerceAtLeast(0)
        val firstLineTwips = (paragraph.firstLineIndentDp * TWIPS_PER_PT).roundToInt()
        if (leftTwips > 0 || rightTwips > 0 || firstLineTwips != 0) {
            sb.append("<w:ind")
            if (leftTwips > 0) sb.append(""" w:left="$leftTwips"""")
            if (rightTwips > 0) sb.append(""" w:right="$rightTwips"""")
            if (firstLineTwips > 0) sb.append(""" w:firstLine="$firstLineTwips"""")
            if (firstLineTwips < 0) sb.append(""" w:hanging="${abs(firstLineTwips)}"""")
            sb.append("/>")
        }
        sb.append("</w:pPr>")

        paragraph.runs.forEach { run ->
            if (run.text.isNotEmpty()) {
                appendRunXml(sb, run)
            }
        }
        sb.append("</w:p>")
    }

    private fun appendRunXml(sb: StringBuilder, run: TextRun) {
        val fmt = run.format
        val font = escapeXml(fmt.fontFamily)
        val halfPt = (fmt.fontSizePt * 2f).roundToInt().coerceIn(14, 144)
        val colorHex = argbToHex(fmt.textColorArgb)
        sb.append("<w:r><w:rPr>")
        sb.append("""<w:rFonts w:ascii="$font" w:hAnsi="$font" w:cs="$font"/>""")
        if (fmt.isBold) sb.append("<w:b/>")
        if (fmt.isItalic) sb.append("<w:i/>")
        if (fmt.isUnderline) sb.append("""<w:u w:val="single"/>""")
        if (fmt.isStrikethrough) sb.append("<w:strike/>")
        sb.append("""<w:color w:val="$colorHex"/>""")
        sb.append("""<w:sz w:val="$halfPt"/><w:szCs w:val="$halfPt"/>""")
        if (fmt.letterSpacingSp != 0f) {
            val spTwips = (fmt.letterSpacingSp * TWIPS_PER_PT).roundToInt()
            sb.append("""<w:spacing w:val="$spTwips"/>""")
        }
        when (fmt.script) {
            TextScript.SUPERSCRIPT -> sb.append("""<w:vertAlign w:val="superscript"/>""")
            TextScript.SUBSCRIPT -> sb.append("""<w:vertAlign w:val="subscript"/>""")
            TextScript.NONE -> Unit
        }
        fmt.highlightColorArgb?.let { hl ->
            val hlName = argbToWordHighlightName(hl)
            if (hlName != null) {
                sb.append("""<w:highlight w:val="$hlName"/>""")
            } else {
                sb.append("""<w:shd w:val="clear" w:color="auto" w:fill="${argbToHex(hl)}"/>""")
            }
        }
        sb.append("</w:rPr>")
        sb.append("""<w:t xml:space="preserve">${escapeXml(run.text)}</w:t>""")
        sb.append("</w:r>")
    }

    private fun appendTableXml(sb: StringBuilder, table: TableBlock) {
        if (table.caption.isNotBlank()) {
            sb.append("""<w:p><w:pPr><w:jc w:val="center"/><w:spacing w:before="120" w:after="60"/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val="22"/></w:rPr><w:t xml:space="preserve">${escapeXml(table.caption)}</w:t></w:r></w:p>""")
        }

        val colCount = table.columnCount.coerceAtLeast(1)
        val totalTableTwips = 9000
        val weights = table.resolvedColumnWeights
        val sumW = weights.sum().coerceAtLeast(1f)
        val colTwips = weights.map { ((it / sumW) * totalTableTwips).roundToInt().coerceAtLeast(600) }
        val borderHex = argbToHex(table.borders.colorArgb)
        val borderSz = (table.borders.widthDp * 6f).roundToInt().coerceIn(4, 24)
        val outerBorderVal = if (table.borders.style == TableBorderStyle.NONE) "none" else "single"
        val innerHVal = when (table.borders.style) {
            TableBorderStyle.ALL_GRID, TableBorderStyle.HORIZONTAL_ONLY -> "single"
            else -> "none"
        }
        val innerVVal = if (table.borders.style == TableBorderStyle.ALL_GRID) "single" else "none"
        val padH = (table.cellPadding.horizontalDp * TWIPS_PER_PT).roundToInt()
        val padV = (table.cellPadding.verticalDp * TWIPS_PER_PT).roundToInt()

        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$totalTableTwips" w:type="dxa"/>""")
        sb.append("<w:tblBorders>")
        sb.append("""<w:top w:val="$outerBorderVal" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("""<w:bottom w:val="$outerBorderVal" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("""<w:left w:val="${if (table.borders.style == TableBorderStyle.HORIZONTAL_ONLY) "none" else outerBorderVal}" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("""<w:right w:val="${if (table.borders.style == TableBorderStyle.HORIZONTAL_ONLY) "none" else outerBorderVal}" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("""<w:insideH w:val="$innerHVal" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("""<w:insideV w:val="$innerVVal" w:sz="$borderSz" w:space="0" w:color="$borderHex"/>""")
        sb.append("</w:tblBorders>")
        sb.append("""<w:tblCellMar><w:top w:w="$padV" w:type="dxa"/><w:bottom w:w="$padV" w:type="dxa"/><w:left w:w="$padH" w:type="dxa"/><w:right w:w="$padH" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr><w:tblGrid>")
        colTwips.forEach { w -> sb.append("""<w:gridCol w:w="$w"/>""") }
        sb.append("</w:tblGrid>")

        table.rows.forEachIndexed { rIdx, row ->
            sb.append("<w:tr>")
            if (row.isHeaderRow) {
                sb.append("<w:trPr><w:tblHeader/></w:trPr>")
            }
            var cIdx = 0
            while (cIdx < row.cells.size && cIdx < colCount) {
                val cell = row.cells[cIdx]
                if (cell.isMergedContinuation) {
                    // Emit matching <w:vMerge/> (with anchor's gridSpan if 2D merged) when vertically merged
                    val verticalAnchor = findVerticalMergeAnchor(table, rIdx, cIdx, cell.mergedIntoCellId)
                    if (verticalAnchor != null) {
                        val anchorSpan = verticalAnchor.colSpan.coerceIn(1, colCount - cIdx)
                        val width = (cIdx until (cIdx + anchorSpan)).sumOf { colTwips.getOrElse(it) { 1500 } }
                        sb.append("<w:tc><w:tcPr>")
                        sb.append("""<w:tcW w:w="$width" w:type="dxa"/>""")
                        if (anchorSpan > 1) {
                            sb.append("""<w:gridSpan w:val="$anchorSpan"/>""")
                        }
                        sb.append("<w:vMerge/></w:tcPr><w:p/></w:tc>")
                        cIdx += anchorSpan
                    } else {
                        cIdx++
                    }
                    continue
                }
                val spanCols = cell.colSpan.coerceIn(1, colCount - cIdx)
                val cellWidth = (cIdx until (cIdx + spanCols)).sumOf { colTwips.getOrElse(it) { 1500 } }
                sb.append("<w:tc><w:tcPr>")
                sb.append("""<w:tcW w:w="$cellWidth" w:type="dxa"/>""")
                if (spanCols > 1) {
                    sb.append("""<w:gridSpan w:val="$spanCols"/>""")
                }
                if (cell.rowSpan > 1) {
                    sb.append("""<w:vMerge w:val="restart"/>""")
                }
                val fillArgb = cell.backgroundColorArgb
                    ?: if (row.isHeaderRow) 0xFFEAF0F8L else if (table.bandedRows && rIdx % 2 == 1) 0xFFF7F9FCL else null
                if (fillArgb != null) {
                    sb.append("""<w:shd w:val="clear" w:color="auto" w:fill="${argbToHex(fillArgb)}"/>""")
                }
                sb.append("</w:tcPr>")

                val jc = when (cell.alignment) {
                    TextAlignment.LEFT -> "left"
                    TextAlignment.CENTER -> "center"
                    TextAlignment.RIGHT -> "right"
                    TextAlignment.JUSTIFY -> "both"
                }
                val halfPt = (cell.fontSizePt * 2f).roundToInt().coerceIn(14, 72)
                val colorHex = argbToHex(cell.textColorArgb)
                val cellLines = cell.text.split('\n')
                cellLines.forEach { line ->
                    sb.append("""<w:p><w:pPr><w:jc w:val="$jc"/></w:pPr>""")
                    if (line.isNotEmpty()) {
                        sb.append("<w:r><w:rPr>")
                        if (cell.isBold || row.isHeaderRow) sb.append("<w:b/>")
                        if (cell.isItalic) sb.append("<w:i/>")
                        sb.append("""<w:color w:val="$colorHex"/><w:sz w:val="$halfPt"/><w:szCs w:val="$halfPt"/>""")
                        sb.append("""</w:rPr><w:t xml:space="preserve">${escapeXml(line)}</w:t></w:r>""")
                    }
                    sb.append("</w:p>")
                }
                sb.append("</w:tc>")
                cIdx += spanCols
            }
            sb.append("</w:tr>")
        }

        sb.append("</w:tbl>")
    }

    private fun findVerticalMergeAnchor(
        table: TableBlock,
        rowIndex: Int,
        colIndex: Int,
        anchorCellId: String?
    ): TableCellModel? {
        if (anchorCellId == null || rowIndex <= 0) return null
        for (r in 0 until rowIndex) {
            val above = table.rows.getOrNull(r)?.cells?.getOrNull(colIndex)
            if (above?.id == anchorCellId) return above
        }
        return null
    }

    private fun appendImageParagraphXml(
        sb: StringBuilder,
        image: ImageBlock,
        media: EmbeddedMediaEntry,
        drawingId: Int,
        pageSetup: PageSetup
    ) {
        val cx = (image.widthDp * EMUS_PER_DP).toLong().coerceAtLeast(304800L)
        val cy = (image.heightDp * EMUS_PER_DP).toLong().coerceAtLeast(254000L)
        val jc = when (image.alignment) {
            TextAlignment.LEFT -> "left"
            TextAlignment.RIGHT -> "right"
            else -> "center"
        }
        val blipXml = if (image.opacity < 0.99f) {
            val amt = (image.opacity.coerceIn(0.08f, 1.0f) * 100000f).roundToInt()
            """<a:blip r:embed="${media.relId}"><a:alphaModFix amt="$amt"/></a:blip>"""
        } else {
            """<a:blip r:embed="${media.relId}"/>"""
        }
        val picXml = buildString {
            append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
            append("""<pic:pic>""")
            append("""<pic:nvPicPr><pic:cNvPr id="$drawingId" name="Image$drawingId"/><pic:cNvPicPr/></pic:nvPicPr>""")
            append("""<pic:blipFill>$blipXml<a:stretch><a:fillRect/></a:stretch></pic:blipFill>""")
            append("""<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>""")
            append("</pic:pic></a:graphicData></a:graphic>")
        }

        sb.append("""<w:p><w:pPr><w:jc w:val="$jc"/></w:pPr><w:r><w:drawing>""")
        if (image.wrapMode == ImageWrapMode.IN_LINE) {
            sb.append("""<wp:inline distT="0" distB="0" distL="0" distR="0">""")
            sb.append("""<wp:extent cx="$cx" cy="$cy"/>""")
            sb.append("""<wp:docPr id="$drawingId" name="Picture $drawingId"/>""")
            sb.append(picXml)
            sb.append("</wp:inline>")
        } else {
            val behindDoc = if (image.wrapMode == ImageWrapMode.BEHIND) "1" else "0"
            val dist = (image.wrapMarginDp * EMUS_PER_DP).toLong().coerceAtLeast(0L)
            val wrapElement = when (image.wrapMode) {
                ImageWrapMode.SQUARE -> """<wp:wrapSquare wrapText="bothSides"/>"""
                ImageWrapMode.TIGHT -> """<wp:wrapTight wrapText="bothSides"><wp:wrapPolygon edited="0"><wp:start x="0" y="0"/><wp:lineTo x="0" y="21600"/><wp:lineTo x="21600" y="21600"/><wp:lineTo x="21600" y="0"/><wp:lineTo x="0" y="0"/></wp:wrapPolygon></wp:wrapTight>"""
                ImageWrapMode.IN_FRONT, ImageWrapMode.BEHIND, ImageWrapMode.IN_LINE -> "<wp:wrapNone/>"
            }
            val usableWidthPt = pageSetup.usableWidthPt.coerceAtLeast(180f)
            val pageWidthPt = pageSetup.effectiveWidthPt.coerceAtLeast(300f)
            val isPageWideBehind = image.wrapMode == ImageWrapMode.BEHIND && image.widthDp >= usableWidthPt
            val relH = if (isPageWideBehind) "page" else "margin"
            val slackH = if (isPageWideBehind) {
                (pageWidthPt - image.widthDp).coerceAtLeast(0f)
            } else {
                (usableWidthPt - image.widthDp).coerceAtLeast(0f)
            }
            val posX = (image.offsetXFraction.coerceIn(0f, 1f) * slackH * EMUS_PER_DP).toLong()
            val relV = if (image.wrapMode == ImageWrapMode.BEHIND && image.offsetYDp < 0f) "page" else "margin"
            val posY = if (relV == "page") {
                ((image.offsetYDp + pageSetup.resolvedTopMarginPt) * EMUS_PER_DP).toLong().coerceAtLeast(0L)
            } else {
                (image.offsetYDp * EMUS_PER_DP).toLong().coerceAtLeast(0L)
            }
            sb.append("""<wp:anchor distT="$dist" distB="$dist" distL="$dist" distR="$dist" simplePos="0" relativeHeight="${251658240 + drawingId}" behindDoc="$behindDoc" locked="0" layoutInCell="1" allowOverlap="1">""")
            sb.append("""<wp:simplePos x="0" y="0"/>""")
            sb.append("""<wp:positionH relativeFrom="$relH"><wp:posOffset>$posX</wp:posOffset></wp:positionH>""")
            sb.append("""<wp:positionV relativeFrom="$relV"><wp:posOffset>$posY</wp:posOffset></wp:positionV>""")
            sb.append("""<wp:extent cx="$cx" cy="$cy"/>""")
            sb.append(wrapElement)
            sb.append("""<wp:docPr id="$drawingId" name="Picture $drawingId"/>""")
            sb.append(picXml)
            sb.append("</wp:anchor>")
        }
        sb.append("</w:drawing></w:r></w:p>")
    }

    private fun appendSectionPropertiesXml(
        sb: StringBuilder,
        setup: PageSetup,
        pageNumRelId: String? = null,
        isHeaderPageNum: Boolean = true
    ) {
        val widthTwips = (setup.pageSize.effectiveWidthPt(setup.orientation) * TWIPS_PER_PT).roundToInt()
        val heightTwips = (setup.pageSize.effectiveHeightPt(setup.orientation) * TWIPS_PER_PT).roundToInt()
        val orientAttr = if (setup.orientation == PageOrientation.LANDSCAPE) """ w:orient="landscape"""" else ""
        val topTwips = (setup.resolvedTopMarginCm * TWIPS_PER_CM).roundToInt().coerceAtLeast(360)
        val bottomTwips = (setup.resolvedBottomMarginCm * TWIPS_PER_CM).roundToInt().coerceAtLeast(360)
        val leftTwips = (setup.resolvedLeftMarginCm * TWIPS_PER_CM).roundToInt().coerceAtLeast(360)
        val rightTwips = (setup.resolvedRightMarginCm * TWIPS_PER_CM).roundToInt().coerceAtLeast(360)

        sb.append("<w:sectPr>")
        if (pageNumRelId != null) {
            if (isHeaderPageNum) {
                sb.append("""<w:headerReference w:type="default" r:id="$pageNumRelId"/>""")
            } else {
                sb.append("""<w:footerReference w:type="default" r:id="$pageNumRelId"/>""")
            }
        }
        sb.append("""<w:pgSz w:w="$widthTwips" w:h="$heightTwips"$orientAttr/>""")
        sb.append("""<w:pgMar w:top="$topTwips" w:right="$rightTwips" w:bottom="$bottomTwips" w:left="$leftTwips" w:header="708" w:footer="708" w:gutter="0"/>""")
        sb.append("</w:sectPr>")
    }

    // -------------------------------------------------------------------------
    // IMPORT (.docx)
    // -------------------------------------------------------------------------

    suspend fun importFromUri(uri: Uri): DocxImportResult = withContext(Dispatchers.IO) {
        val displayTitle = resolveDisplayNameFromUri(uri) ?: "Documento_Importado.docx"
        var openError: Throwable? = null
        val stream: InputStream? = try {
            context.contentResolver.openInputStream(uri)
        } catch (ex: Throwable) {
            openError = ex
            null
        } ?: if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                try {
                    File(path).inputStream()
                } catch (ex: Throwable) {
                    openError = ex
                    null
                }
            } else {
                null
            }
        } else {
            null
        }

        if (stream == null) {
            val friendlyMessage = when (openError) {
                is SecurityException ->
                    "No se pudo abrir el archivo Word: permiso de lectura denegado."
                is FileNotFoundException ->
                    "No se pudo abrir el archivo Word: el archivo no existe o ya no está disponible."
                else ->
                    "No se pudo abrir el archivo seleccionado. Verifica que exista y tenga permisos de lectura."
            }
            return@withContext DocxImportResult(
                document = null,
                errorMessage = friendlyMessage,
                originalFileName = displayTitle
            )
        }

        val rawBytes = runCatching {
            stream.use { input -> input.readBytes() }
        }.getOrElse {
            return@withContext DocxImportResult(
                document = null,
                errorMessage = "No se pudo leer el archivo Word seleccionado.",
                originalFileName = displayTitle
            )
        }
        if (rawBytes.isEmpty()) {
            return@withContext DocxImportResult(
                document = null,
                errorMessage = "No se pudo abrir el archivo Word: el archivo está vacío.",
                originalFileName = displayTitle
            )
        }
        // Mandatory original backup: store an intact byte-for-byte copy before parsing or editing.
        // The external source URI is read-only and never overwritten.
        val backupFile = createOriginalBackup(rawBytes, displayTitle)
        val result = importFromInputStream(ByteArrayInputStream(rawBytes), displayTitle)
        result.copy(
            originalBackupPath = backupFile?.absolutePath,
            originalFileName = displayTitle
        )
    }

    /**
     * Persists a byte-for-byte intact copy of an opened `.docx` file inside internal backup storage
     * so the user's original document is never lost even if subsequent edits/exports simplify complex Word features.
     */
    fun createOriginalBackup(rawBytes: ByteArray, originalFileName: String): File? {
        if (rawBytes.isEmpty()) return null
        return runCatching {
            val backupDir = File(context.filesDir, "docx_backups").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
            val safeBase = originalFileName
                .replace(Regex("[/\\\\:*?\"<>|]"), "_")
                .removeSuffix(".docx")
                .removeSuffix(".DOCX")
                .trim()
                .ifBlank { "Documento" }
            val dest = File(backupDir, "${safeBase}_original_${timestamp}.docx")
            FileOutputStream(dest).use { out ->
                out.write(rawBytes)
                out.flush()
            }
            // Keep backup storage clean (retain the 25 most recent intact originals)
            val existing = backupDir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            existing.drop(25).forEach { runCatching { it.delete() } }
            dest
        }.getOrNull()
    }

    suspend fun importFromInputStream(
        inputStream: InputStream,
        fileTitle: String = "Documento_Importado.docx"
    ): DocxImportResult = withContext(Dispatchers.IO) {
        val warnings = mutableListOf<String>()
        try {
            val zipEntries = mutableMapOf<String, ByteArray>()
            var totalBytes = 0L

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (zis.read(buffer).also { read = it } != -1) {
                            totalBytes += read
                            if (totalBytes > MAX_UNZIPPED_BYTES) {
                                return@withContext DocxImportResult(
                                    document = null,
                                    errorMessage = "El archivo .docx excede el límite seguro de 24 MB."
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        zipEntries[normalizedName] = out.toByteArray()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val documentXmlBytes = zipEntries["word/document.xml"]
                ?: return@withContext DocxImportResult(
                    document = null,
                    errorMessage = "El archivo no es un documento .docx válido (falta word/document.xml)."
                )

            // Detect complex OOXML parts at archive level for clear preventive warnings
            val entryKeys = zipEntries.keys
            if (entryKeys.any { it.startsWith("word/charts/", ignoreCase = true) }) {
                warnings.add("Se detectaron gráficos de Word; no se editan en esta vista y podrían perderse al exportar.")
            }
            if (entryKeys.any { it.startsWith("word/diagrams/", ignoreCase = true) }) {
                warnings.add("Se detectaron diagramas SmartArt; podrían no conservarse al re-exportar.")
            }
            if (entryKeys.any { it.equals("word/footnotes.xml", ignoreCase = true) || it.equals("word/endnotes.xml", ignoreCase = true) }) {
                warnings.add("Se detectaron notas al pie o notas al final; podrían omitirse al guardar una nueva copia.")
            }
            if (entryKeys.any { it.equals("word/comments.xml", ignoreCase = true) }) {
                warnings.add("Se detectaron comentarios de revisión; no se incluyen al exportar.")
            }
            if (entryKeys.any { it.startsWith("word/embeddings/", ignoreCase = true) || it.equals("word/vbaProject.bin", ignoreCase = true) }) {
                warnings.add("Se detectaron objetos incrustados o macros; se omitieron por seguridad.")
            }

            val relsMap = findZipEntryBytes(zipEntries, "word/_rels/document.xml.rels")
                ?.let { parseRelationshipsXml(it) }
                .orEmpty()
            val numberingMap = findZipEntryBytes(zipEntries, "word/numbering.xml")
                ?.let { parseNumberingXml(it) }
                .orEmpty()
            val themeFonts = findZipEntryBytes(zipEntries, "word/theme/theme1.xml")
                ?.let { DocxFontMapper.parseThemeFontsXml(it) }
                ?: DocxThemeFonts()
            val stylesCatalog = findZipEntryBytes(zipEntries, "word/styles.xml")
                ?.let { parseStylesXml(it, themeFonts) }
                ?: DocxStylesCatalog()

            val imagesDir = File(context.filesDir, "document_images").apply { mkdirs() }
            val extractedMediaPaths = extractMediaFromRels(relsMap, zipEntries, imagesDir, warnings)

            // Pre-scan <w:sectPr> so page size & margins are known before resolving floating/behind-text drawings
            val sectionMeta = extractSectionProperties(documentXmlBytes)

            // Extract behind-text watermark/letterhead images anchored in the default header (if any)
            val headerBehindImages = extractDefaultHeaderBehindImages(
                defaultHeaderRelId = sectionMeta.defaultHeaderRelId,
                docRelsMap = relsMap,
                zipEntries = zipEntries,
                imagesDir = imagesDir,
                pageSetup = sectionMeta.pageSetup,
                warnings = warnings
            )

            val parsed = parseDocumentXml(
                xmlBytes = documentXmlBytes,
                initialPageSetup = sectionMeta.pageSetup,
                numberingMap = numberingMap,
                stylesCatalog = stylesCatalog,
                themeFonts = themeFonts,
                extractedMediaPaths = extractedMediaPaths,
                warnings = warnings
            )

            val combinedBlocks = buildList {
                addAll(headerBehindImages)
                addAll(parsed.blocks)
            }
            val safeBlocks = combinedBlocks.ifEmpty {
                listOf(ParagraphBlock(runs = listOf(TextRun("", TextStyleFormat()))))
            }
            val cleanTitle = if (fileTitle.endsWith(".docx", ignoreCase = true)) {
                fileTitle
            } else {
                "$fileTitle.docx"
            }

            val now = System.currentTimeMillis()
            val doc = DocumentModel(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                language = "Español (España)",
                pageSetup = parsed.pageSetup,
                blocks = safeBlocks,
                createdAt = now,
                updatedAt = now
            )

            DocxImportResult(
                document = doc,
                warnings = warnings.distinct(),
                errorMessage = null,
                originalFileName = cleanTitle
            )
        } catch (ex: Exception) {
            DocxImportResult(
                document = null,
                warnings = warnings.distinct(),
                errorMessage = "El archivo .docx está dañado o tiene un formato XML inválido (${ex.localizedMessage ?: "error de lectura"})."
            )
        }
    }

    private data class ParsedDocxBody(
        val blocks: List<DocumentBlock>,
        val pageSetup: PageSetup
    )

    private fun parseRelationshipsXml(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        runCatching {
            val parser = newPullParser(bytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        result[id] = target
                    }
                }
                event = parser.next()
            }
        }
        return result
    }

    /** Maps `(numId, ilvl)` -> [ListStyleType] (BULLET vs NUMBERED) via word/numbering.xml. */
    private fun parseNumberingXml(bytes: ByteArray): Map<Pair<String, Int>, ListStyleType> {
        val abstractLevelFmt = mutableMapOf<Pair<String, Int>, ListStyleType>()
        val abstractDefaultFmt = mutableMapOf<String, ListStyleType>()
        val numToAbstract = mutableMapOf<String, String>()
        runCatching {
            val parser = newPullParser(bytes)
            var currentAbstractId: String? = null
            var currentIlvl = 0
            var currentNumId: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (localName(parser.name)) {
                        "abstractNum" -> currentAbstractId = getWordAttr(parser, "abstractNumId")
                        "lvl" -> currentIlvl = getWordAttr(parser, "ilvl")?.toIntOrNull()?.coerceIn(0, 8) ?: 0
                        "numFmt" -> {
                            val fmtVal = getWordAttr(parser, "val").orEmpty().lowercase(Locale.ROOT)
                            val absId = currentAbstractId
                            if (absId != null) {
                                val resolved = if (fmtVal == "bullet" || fmtVal == "none") {
                                    ListStyleType.BULLET
                                } else {
                                    ListStyleType.NUMBERED
                                }
                                abstractLevelFmt[absId to currentIlvl] = resolved
                                if (!abstractDefaultFmt.containsKey(absId)) {
                                    abstractDefaultFmt[absId] = resolved
                                }
                            }
                        }
                        "num" -> currentNumId = getWordAttr(parser, "numId")
                        "abstractNumId" -> {
                            val absVal = getWordAttr(parser, "val")
                            val nId = currentNumId
                            if (nId != null && absVal != null) {
                                numToAbstract[nId] = absVal
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (localName(parser.name)) {
                        "abstractNum" -> currentAbstractId = null
                        "num" -> currentNumId = null
                    }
                }
                event = parser.next()
            }
        }
        return buildMap {
            numToAbstract.forEach { (numId, absId) ->
                val defaultFmt = abstractDefaultFmt[absId] ?: ListStyleType.BULLET
                for (lvl in 0..8) {
                    put(numId to lvl, abstractLevelFmt[absId to lvl] ?: defaultFmt)
                }
            }
        }
    }

    private data class ParsedSectionProperties(
        val pageSetup: PageSetup = PageSetup(),
        val defaultHeaderRelId: String? = null
    )

    private fun findZipEntryBytes(zipEntries: Map<String, ByteArray>, path: String): ByteArray? {
        return zipEntries[path]
            ?: zipEntries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value
    }

    private fun extractMediaFromRels(
        relsMap: Map<String, String>,
        zipEntries: Map<String, ByteArray>,
        imagesDir: File,
        warnings: MutableList<String>
    ): Map<String, String> {
        val extractedMediaPaths = mutableMapOf<String, String>()
        relsMap.forEach { (relId, target) ->
            val cleanTarget = target
                .replace('\\', '/')
                .trimStart('/')
                .removePrefix("../")
            val zipMediaKey = if (cleanTarget.startsWith("word/", ignoreCase = true)) {
                cleanTarget
            } else {
                "word/$cleanTarget"
            }
            val mediaBytes = findZipEntryBytes(zipEntries, zipMediaKey)
            if (mediaBytes != null && mediaBytes.isNotEmpty() && cleanTarget.contains("media/", ignoreCase = true)) {
                val ext = cleanTarget.substringAfterLast('.', "png").lowercase(Locale.ROOT)
                if (ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")) {
                    val dest = File(imagesDir, "docx_${UUID.randomUUID()}.$ext")
                    runCatching {
                        FileOutputStream(dest).use { it.write(mediaBytes) }
                        extractedMediaPaths[relId] = dest.absolutePath
                    }.onFailure {
                        warnings.add("Una imagen embebida no pudo extraerse correctamente.")
                    }
                } else {
                    warnings.add("Se omitió una imagen en formato no compatible (.$ext).")
                }
            }
        }
        return extractedMediaPaths
    }

    private fun extractSectionProperties(documentXmlBytes: ByteArray): ParsedSectionProperties {
        var result = ParsedSectionProperties()
        runCatching {
            val parser = newPullParser(documentXmlBytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localName(parser.name) == "sectPr") {
                    result = parseSectionPropertiesElement(parser)
                }
                event = parser.next()
            }
        }
        return result
    }

    private fun extractDefaultHeaderBehindImages(
        defaultHeaderRelId: String?,
        docRelsMap: Map<String, String>,
        zipEntries: Map<String, ByteArray>,
        imagesDir: File,
        pageSetup: PageSetup,
        warnings: MutableList<String>
    ): List<ImageBlock> {
        if (defaultHeaderRelId.isNullOrBlank()) return emptyList()
        val headerTarget = docRelsMap[defaultHeaderRelId] ?: return emptyList()
        val cleanHeaderTarget = headerTarget.replace('\\', '/').trimStart('/').removePrefix("../")
        val headerZipPath = if (cleanHeaderTarget.startsWith("word/", ignoreCase = true)) {
            cleanHeaderTarget
        } else {
            "word/$cleanHeaderTarget"
        }
        val headerBytes = findZipEntryBytes(zipEntries, headerZipPath) ?: return emptyList()
        val headerFileName = headerZipPath.substringAfterLast('/')
        val headerRelsPath = "word/_rels/$headerFileName.rels"
        val headerRelsMap = findZipEntryBytes(zipEntries, headerRelsPath)
            ?.let { parseRelationshipsXml(it) }
            .orEmpty()
        if (headerRelsMap.isEmpty()) return emptyList()

        val headerMedia = extractMediaFromRels(headerRelsMap, zipEntries, imagesDir, warnings)
        if (headerMedia.isEmpty()) return emptyList()

        val behindImages = mutableListOf<ImageBlock>()
        runCatching {
            val parser = newPullParser(headerBytes)
            var event = parser.eventType
            var mcFallbackDepth = 0
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = localName(parser.name)
                    if (tag == "Fallback") {
                        mcFallbackDepth++
                    } else if (mcFallbackDepth == 0 && tag == "drawing") {
                        val anchor = parseDrawingElement(
                            parser = parser,
                            extractedMediaPaths = headerMedia,
                            paragraphAlignment = TextAlignment.CENTER,
                            anchorParagraphYOnPagePt = 0f
                        )
                        if (anchor != null && anchor.wrapMode == ImageWrapMode.BEHIND) {
                            behindImages.add(buildImportedImageBlock(anchor, pageSetup))
                        }
                    }
                } else if (event == XmlPullParser.END_TAG && localName(parser.name) == "Fallback" && mcFallbackDepth > 0) {
                    mcFallbackDepth--
                }
                event = parser.next()
            }
        }
        return behindImages
    }

    /**
     * Parses `word/styles.xml` including `<w:docDefaults>`, `<w:basedOn>` inheritance,
     * paragraph properties (alignment, spacing, indents, numbering), and run properties
     * (fonts including theme references, size, bold/italic/underline/strike, color).
     */
    private fun parseStylesXml(bytes: ByteArray, themeFonts: DocxThemeFonts): DocxStylesCatalog {
        var docDefaultPPr = PartialParagraphStyle()
        var docDefaultRPr = PartialRunStyle()
        val stylesMap = mutableMapOf<String, DocxStyleDefinition>()
        var defaultParagraphStyleId: String? = null

        runCatching {
            val parser = newPullParser(bytes)
            var inDocDefaults = false
            var inPPrDefault = false
            var inRPrDefault = false

            var currentStyleId: String? = null
            var currentStyleType: String? = null
            var currentStyleDefault = false
            var currentBasedOn: String? = null
            var currentPPr = PartialParagraphStyle()
            var currentRPr = PartialRunStyle()

            var inPPr = false
            var inNumPr = false
            var inRPr = false

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (localName(parser.name)) {
                        "docDefaults" -> inDocDefaults = true
                        "pPrDefault" -> if (inDocDefaults) inPPrDefault = true
                        "rPrDefault" -> if (inDocDefaults) inRPrDefault = true
                        "style" -> {
                            currentStyleId = getWordAttr(parser, "styleId")
                            currentStyleType = getWordAttr(parser, "type")
                            val defAttr = getWordAttr(parser, "default")
                            currentStyleDefault = defAttr == "1" || defAttr.equals("true", ignoreCase = true)
                            currentBasedOn = null
                            currentPPr = PartialParagraphStyle()
                            currentRPr = PartialRunStyle()
                        }
                        "basedOn" -> if (currentStyleId != null && !inPPr && !inRPr) {
                            currentBasedOn = getWordAttr(parser, "val")
                        }
                        "pPr" -> if (inPPrDefault || currentStyleId != null) inPPr = true
                        "numPr" -> if (inPPr) inNumPr = true
                        "rPr" -> if (inRPrDefault || (currentStyleId != null && !inPPr)) inRPr = true
                        "jc" -> if (inPPr) {
                            val align = parseWordAlignment(getWordAttr(parser, "val"))
                            if (align != null) {
                                if (inPPrDefault) docDefaultPPr = docDefaultPPr.copy(alignment = align)
                                else if (currentStyleId != null) currentPPr = currentPPr.copy(alignment = align)
                            }
                        }
                        "spacing" -> if (inPPr && !inRPr) {
                            if (inPPrDefault) {
                                docDefaultPPr = applyWordSpacingAttrs(parser, docDefaultPPr)
                            } else if (currentStyleId != null) {
                                currentPPr = applyWordSpacingAttrs(parser, currentPPr)
                            }
                        }
                        "ind" -> if (inPPr) {
                            if (inPPrDefault) {
                                docDefaultPPr = applyWordIndentAttrs(parser, docDefaultPPr)
                            } else if (currentStyleId != null) {
                                currentPPr = applyWordIndentAttrs(parser, currentPPr)
                            }
                        }
                        "ilvl" -> if (inNumPr) {
                            val ilvl = getWordAttr(parser, "val")?.toIntOrNull()?.coerceIn(0, 4)
                            if (ilvl != null && currentStyleId != null) {
                                currentPPr = currentPPr.copy(ilvl = ilvl)
                            }
                        }
                        "numId" -> if (inNumPr) {
                            val numId = getWordAttr(parser, "val")
                            if (numId != null && currentStyleId != null) {
                                currentPPr = currentPPr.copy(numId = numId)
                            }
                        }
                        "rFonts" -> if (inRPr) {
                            val mapped = resolveWordRunFont(parser, themeFonts)
                            if (mapped != null) {
                                if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(fontFamily = mapped)
                                else if (currentStyleId != null) currentRPr = currentRPr.copy(fontFamily = mapped)
                            }
                        }
                        "b" -> if (inRPr) {
                            val v = getWordAttr(parser, "val")
                            val bold = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(isBold = bold)
                            else if (currentStyleId != null) currentRPr = currentRPr.copy(isBold = bold)
                        }
                        "i" -> if (inRPr) {
                            val v = getWordAttr(parser, "val")
                            val italic = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(isItalic = italic)
                            else if (currentStyleId != null) currentRPr = currentRPr.copy(isItalic = italic)
                        }
                        "u" -> if (inRPr) {
                            val v = getWordAttr(parser, "val")
                            val underline = v != "none"
                            if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(isUnderline = underline)
                            else if (currentStyleId != null) currentRPr = currentRPr.copy(isUnderline = underline)
                        }
                        "strike", "dstrike" -> if (inRPr) {
                            val v = getWordAttr(parser, "val")
                            val strike = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(isStrikethrough = strike)
                            else if (currentStyleId != null) currentRPr = currentRPr.copy(isStrikethrough = strike)
                        }
                        "sz" -> if (inRPr) {
                            getWordAttr(parser, "val")?.toFloatOrNull()?.let { halfPt ->
                                val sizePt = (halfPt / 2f).coerceIn(6f, 72f)
                                if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(fontSizePt = sizePt)
                                else if (currentStyleId != null) currentRPr = currentRPr.copy(fontSizePt = sizePt)
                            }
                        }
                        "color" -> if (inRPr) {
                            parseHexColor(getWordAttr(parser, "val"))?.let { colorArgb ->
                                if (inRPrDefault) docDefaultRPr = docDefaultRPr.copy(textColorArgb = colorArgb)
                                else if (currentStyleId != null) currentRPr = currentRPr.copy(textColorArgb = colorArgb)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (localName(parser.name)) {
                        "docDefaults" -> {
                            inDocDefaults = false
                            inPPrDefault = false
                            inRPrDefault = false
                        }
                        "pPrDefault" -> inPPrDefault = false
                        "rPrDefault" -> inRPrDefault = false
                        "numPr" -> inNumPr = false
                        "pPr" -> inPPr = false
                        "rPr" -> inRPr = false
                        "style" -> {
                            val sId = currentStyleId
                            if (!sId.isNullOrBlank()) {
                                stylesMap[sId] = DocxStyleDefinition(
                                    styleId = sId,
                                    type = currentStyleType,
                                    isDefault = currentStyleDefault,
                                    basedOn = currentBasedOn,
                                    paragraphStyle = currentPPr,
                                    runStyle = currentRPr
                                )
                                if (currentStyleDefault &&
                                    (currentStyleType == null || currentStyleType.equals("paragraph", ignoreCase = true))
                                ) {
                                    defaultParagraphStyleId = sId
                                }
                            }
                            currentStyleId = null
                            currentStyleType = null
                            currentStyleDefault = false
                            currentBasedOn = null
                        }
                    }
                }
                event = parser.next()
            }
        }

        if (defaultParagraphStyleId == null) {
            defaultParagraphStyleId = stylesMap.keys.firstOrNull { it.equals("Normal", ignoreCase = true) }
        }
        return DocxStylesCatalog(
            docDefaultParagraph = docDefaultPPr,
            docDefaultRun = docDefaultRPr,
            defaultParagraphStyleId = defaultParagraphStyleId,
            styles = stylesMap
        )
    }

    private fun parseWordAlignment(raw: String?): TextAlignment? = when (raw?.lowercase(Locale.ROOT)?.trim()) {
        "left", "start" -> TextAlignment.LEFT
        "center" -> TextAlignment.CENTER
        "right", "end" -> TextAlignment.RIGHT
        "both", "distribute" -> TextAlignment.JUSTIFY
        else -> null
    }

    private fun applyWordSpacingAttrs(
        parser: XmlPullParser,
        base: PartialParagraphStyle
    ): PartialParagraphStyle {
        var result = base
        getWordAttr(parser, "before")?.toFloatOrNull()?.let {
            result = result.copy(spaceBeforeDp = (it / TWIPS_PER_PT).coerceIn(0f, 120f))
        } ?: getWordAttr(parser, "beforeLines")?.toFloatOrNull()?.let {
            result = result.copy(spaceBeforeDp = ((it / 100f) * 14f).coerceIn(0f, 120f))
        } ?: getWordAttr(parser, "beforeAutospacing")?.let { autoVal ->
            if (autoVal == "1" || autoVal.equals("true", ignoreCase = true)) {
                result = result.copy(spaceBeforeDp = 6f)
            } else if (autoVal == "0" || autoVal.equals("false", ignoreCase = true)) {
                result = result.copy(spaceBeforeDp = 0f)
            }
        }

        getWordAttr(parser, "after")?.toFloatOrNull()?.let {
            result = result.copy(spaceAfterDp = (it / TWIPS_PER_PT).coerceIn(0f, 120f))
        } ?: getWordAttr(parser, "afterLines")?.toFloatOrNull()?.let {
            result = result.copy(spaceAfterDp = ((it / 100f) * 14f).coerceIn(0f, 120f))
        } ?: getWordAttr(parser, "afterAutospacing")?.let { autoVal ->
            if (autoVal == "1" || autoVal.equals("true", ignoreCase = true)) {
                result = result.copy(spaceAfterDp = 6f)
            } else if (autoVal == "0" || autoVal.equals("false", ignoreCase = true)) {
                result = result.copy(spaceAfterDp = 0f)
            }
        }

        val lineVal = getWordAttr(parser, "line")?.toFloatOrNull()
        val lineRule = getWordAttr(parser, "lineRule")?.lowercase(Locale.ROOT)
        if (lineVal != null && lineVal > 0f) {
            if (lineRule == "exact" || lineRule == "atleast") {
                result = result.copy(
                    lineSpacing = null,
                    lineSpacingExactPt = (lineVal / TWIPS_PER_PT).coerceIn(8f, 72f)
                )
            } else {
                result = result.copy(
                    lineSpacing = (lineVal / 240f).coerceIn(0.85f, 3.0f),
                    lineSpacingExactPt = null
                )
            }
        }
        return result
    }

    private fun applyWordIndentAttrs(
        parser: XmlPullParser,
        base: PartialParagraphStyle
    ): PartialParagraphStyle {
        var result = base
        val leftTwips = getWordAttr(parser, "left")?.toFloatOrNull()
            ?: getWordAttr(parser, "start")?.toFloatOrNull()
        if (leftTwips != null) {
            result = result.copy(leftIndentDp = (leftTwips / TWIPS_PER_PT).coerceIn(0f, 240f))
        } else {
            val leftChars = getWordAttr(parser, "leftChars")?.toFloatOrNull()
                ?: getWordAttr(parser, "startChars")?.toFloatOrNull()
            if (leftChars != null) {
                result = result.copy(leftIndentDp = ((leftChars / 100f) * 6f).coerceIn(0f, 240f))
            }
        }

        val rightTwips = getWordAttr(parser, "right")?.toFloatOrNull()
            ?: getWordAttr(parser, "end")?.toFloatOrNull()
        if (rightTwips != null) {
            result = result.copy(rightIndentDp = (rightTwips / TWIPS_PER_PT).coerceIn(0f, 240f))
        } else {
            val rightChars = getWordAttr(parser, "rightChars")?.toFloatOrNull()
                ?: getWordAttr(parser, "endChars")?.toFloatOrNull()
            if (rightChars != null) {
                result = result.copy(rightIndentDp = ((rightChars / 100f) * 6f).coerceIn(0f, 240f))
            }
        }

        val firstLineTwips = getWordAttr(parser, "firstLine")?.toFloatOrNull()
        val hangingTwips = getWordAttr(parser, "hanging")?.toFloatOrNull()
        when {
            hangingTwips != null -> {
                result = result.copy(firstLineIndentDp = -(hangingTwips / TWIPS_PER_PT).coerceIn(0f, 120f))
            }
            firstLineTwips != null -> {
                result = result.copy(firstLineIndentDp = (firstLineTwips / TWIPS_PER_PT).coerceIn(-120f, 140f))
            }
            else -> {
                val hangingChars = getWordAttr(parser, "hangingChars")?.toFloatOrNull()
                val firstLineChars = getWordAttr(parser, "firstLineChars")?.toFloatOrNull()
                if (hangingChars != null) {
                    result = result.copy(firstLineIndentDp = -((hangingChars / 100f) * 6f).coerceIn(0f, 120f))
                } else if (firstLineChars != null) {
                    result = result.copy(firstLineIndentDp = ((firstLineChars / 100f) * 6f).coerceIn(-120f, 140f))
                }
            }
        }
        return result
    }

    private fun resolveWordRunFont(parser: XmlPullParser, themeFonts: DocxThemeFonts): String? {
        return DocxFontMapper.resolveImportedFont(
            ascii = getWordAttr(parser, "ascii"),
            hAnsi = getWordAttr(parser, "hAnsi"),
            cs = getWordAttr(parser, "cs"),
            eastAsia = getWordAttr(parser, "eastAsia"),
            asciiTheme = getWordAttr(parser, "asciiTheme"),
            hAnsiTheme = getWordAttr(parser, "hAnsiTheme"),
            themeFonts = themeFonts
        )
    }

    private fun parseDocumentXml(
        xmlBytes: ByteArray,
        initialPageSetup: PageSetup,
        numberingMap: Map<Pair<String, Int>, ListStyleType>,
        stylesCatalog: DocxStylesCatalog,
        themeFonts: DocxThemeFonts,
        extractedMediaPaths: Map<String, String>,
        warnings: MutableList<String>
    ): ParsedDocxBody {
        val blocks = mutableListOf<DocumentBlock>()
        var pageSetup = initialPageSetup
        var runningPageYDp = 0f
        val pageUsableHeightPt = pageSetup.usableHeightPt.coerceAtLeast(220f)
        val parser = newPullParser(xmlBytes)

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localName(parser.name) == "body") {
                var bodyEvent = parser.next()
                while (bodyEvent != XmlPullParser.END_DOCUMENT) {
                    if (bodyEvent == XmlPullParser.END_TAG && localName(parser.name) == "body") break
                    if (bodyEvent == XmlPullParser.START_TAG) {
                        when (localName(parser.name)) {
                            "p" -> {
                                val parsedBlocks = parseParagraphElement(
                                    parser = parser,
                                    pageSetup = pageSetup,
                                    anchorParagraphYOnPagePt = runningPageYDp,
                                    numberingMap = numberingMap,
                                    stylesCatalog = stylesCatalog,
                                    themeFonts = themeFonts,
                                    extractedMediaPaths = extractedMediaPaths,
                                    warnings = warnings
                                )
                                parsedBlocks.forEach { blk ->
                                    blocks.add(blk)
                                    when (blk) {
                                        is ParagraphBlock -> {
                                            val metrics = ParagraphLayoutEngine.resolveLayout(
                                                paragraph = blk,
                                                pageWidth = pageSetup.effectiveWidthPt,
                                                leftMargin = pageSetup.resolvedLeftMarginPt,
                                                rightMargin = pageSetup.resolvedRightMarginPt
                                            )
                                            runningPageYDp += ParagraphLayoutEngine.estimateParagraphHeightDp(blk, metrics)
                                            if (runningPageYDp > pageUsableHeightPt) {
                                                runningPageYDp %= pageUsableHeightPt
                                            }
                                        }
                                        is ImageBlock -> if (!blk.wrapMode.isFloating) {
                                            runningPageYDp += blk.heightDp + 16f
                                            if (runningPageYDp > pageUsableHeightPt) {
                                                runningPageYDp %= pageUsableHeightPt
                                            }
                                        }
                                        is DividerBlock -> runningPageYDp += 22f
                                        is PageBreakBlock -> runningPageYDp = 0f
                                        else -> Unit
                                    }
                                }
                            }
                            "tbl" -> {
                                parseTableElement(parser, warnings)?.let { table ->
                                    blocks.add(table)
                                    runningPageYDp += (table.rows.size * 34f) + 28f
                                    if (runningPageYDp > pageUsableHeightPt) {
                                        runningPageYDp %= pageUsableHeightPt
                                    }
                                }
                            }
                            "sectPr" -> {
                                pageSetup = parseSectionPropertiesElement(parser).pageSetup
                            }
                            "sdt" -> {
                                warnings.add("Algunos bloques avanzados (controles de contenido) se cargaron en modo simplificado.")
                            }
                        }
                    }
                    bodyEvent = parser.next()
                }
            }
            event = parser.next()
        }

        return ParsedDocxBody(blocks = blocks, pageSetup = pageSetup)
    }

    private fun parseDrawingElement(
        parser: XmlPullParser,
        extractedMediaPaths: Map<String, String>,
        paragraphAlignment: TextAlignment,
        anchorParagraphYOnPagePt: Float
    ): PendingDrawingAnchor? {
        var embedRelId: String? = null
        var cxEmu = 0L
        var cyEmu = 0L
        var wrapMode = ImageWrapMode.IN_LINE
        var behindDoc = false
        var wrapMarginDp = 12f
        var opacity = 1.0f

        var relativeFromH = "margin"
        var posOffsetHEmu: Long? = null
        var alignH: String? = null
        var pctPosHThousandths: Int? = null

        var relativeFromV = "paragraph"
        var posOffsetVEmu: Long? = null
        var alignV: String? = null
        var pctPosVThousandths: Int? = null

        var simplePos = false
        var simplePosXEmu: Long? = null
        var simplePosYEmu: Long? = null

        var inPositionH = false
        var inPositionV = false
        var inBlip = false

        val startDepth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "drawing" && parser.depth == startDepth) {
                break
            }
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    "inline" -> {
                        wrapMode = ImageWrapMode.IN_LINE
                        behindDoc = false
                    }
                    "anchor" -> {
                        val behindAttr = parser.getAttributeValue(null, "behindDoc")
                        behindDoc = behindAttr == "1" || behindAttr.equals("true", ignoreCase = true)
                        wrapMode = if (behindDoc) ImageWrapMode.BEHIND else ImageWrapMode.IN_FRONT
                        val simpleAttr = parser.getAttributeValue(null, "simplePos")
                        simplePos = simpleAttr == "1" || simpleAttr.equals("true", ignoreCase = true)
                        val distEmu = parser.getAttributeValue(null, "distT")?.toLongOrNull()
                            ?: parser.getAttributeValue(null, "distL")?.toLongOrNull()
                            ?: parser.getAttributeValue(null, "distR")?.toLongOrNull()
                            ?: parser.getAttributeValue(null, "distB")?.toLongOrNull()
                        if (distEmu != null) {
                            wrapMarginDp = (distEmu.toFloat() / EMUS_PER_DP.toFloat()).coerceIn(0f, 36f)
                        }
                    }
                    "simplePos" -> {
                        simplePosXEmu = parser.getAttributeValue(null, "x")?.toLongOrNull()
                        simplePosYEmu = parser.getAttributeValue(null, "y")?.toLongOrNull()
                    }
                    "positionH" -> {
                        inPositionH = true
                        parser.getAttributeValue(null, "relativeFrom")?.takeIf { it.isNotBlank() }?.let {
                            relativeFromH = it
                        }
                    }
                    "positionV" -> {
                        inPositionV = true
                        parser.getAttributeValue(null, "relativeFrom")?.takeIf { it.isNotBlank() }?.let {
                            relativeFromV = it
                        }
                    }
                    "posOffset" -> {
                        val rawOffset = runCatching { parser.nextText().trim().toLongOrNull() }.getOrNull()
                        if (rawOffset != null) {
                            if (inPositionH) posOffsetHEmu = rawOffset
                            else if (inPositionV) posOffsetVEmu = rawOffset
                        }
                    }
                    "align" -> {
                        val rawAlign = runCatching { parser.nextText().trim() }.getOrNull()?.takeIf { it.isNotBlank() }
                        if (rawAlign != null) {
                            if (inPositionH) alignH = rawAlign
                            else if (inPositionV) alignV = rawAlign
                        }
                    }
                    "pctPosHOffset" -> {
                        pctPosHThousandths = runCatching { parser.nextText().trim().toIntOrNull() }.getOrNull()
                    }
                    "pctPosVOffset" -> {
                        pctPosVThousandths = runCatching { parser.nextText().trim().toIntOrNull() }.getOrNull()
                    }
                    "wrapSquare", "wrapTopAndBottom" -> {
                        wrapMode = if (behindDoc) ImageWrapMode.BEHIND else ImageWrapMode.SQUARE
                    }
                    "wrapTight", "wrapThrough" -> {
                        wrapMode = if (behindDoc) ImageWrapMode.BEHIND else ImageWrapMode.TIGHT
                    }
                    "wrapNone" -> {
                        wrapMode = if (behindDoc) ImageWrapMode.BEHIND else ImageWrapMode.IN_FRONT
                    }
                    "extent" -> if (cxEmu == 0L) {
                        cxEmu = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: 0L
                        cyEmu = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: 0L
                    }
                    "ext" -> if (cxEmu == 0L) {
                        cxEmu = parser.getAttributeValue(null, "cx")?.toLongOrNull() ?: 0L
                        cyEmu = parser.getAttributeValue(null, "cy")?.toLongOrNull() ?: 0L
                    }
                    "blip" -> {
                        inBlip = true
                        embedRelId = parser.getAttributeValue(NS_R, "embed")
                            ?: parser.getAttributeValue(null, "r:embed")
                            ?: (0 until parser.attributeCount).firstOrNull {
                                localName(parser.getAttributeName(it)) == "embed"
                            }?.let { parser.getAttributeValue(it) }
                    }
                    "alphaModFix" -> if (inBlip) {
                        val amt = parser.getAttributeValue(null, "amt")?.toFloatOrNull()
                        if (amt != null && amt > 0f) {
                            opacity = (amt / 100000f).coerceIn(0.08f, 1.0f)
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (localName(parser.name)) {
                    "positionH" -> inPositionH = false
                    "positionV" -> inPositionV = false
                    "blip" -> inBlip = false
                }
            }
            event = parser.next()
        }

        val localPath = embedRelId?.let { extractedMediaPaths[it] } ?: return null
        return PendingDrawingAnchor(
            localPath = localPath,
            cxEmu = cxEmu,
            cyEmu = cyEmu,
            wrapMode = wrapMode,
            behindDoc = behindDoc,
            wrapMarginDp = wrapMarginDp,
            opacity = opacity,
            paragraphAlignment = paragraphAlignment,
            relativeFromH = relativeFromH,
            posOffsetHEmu = posOffsetHEmu,
            alignH = alignH,
            pctPosHThousandths = pctPosHThousandths,
            relativeFromV = relativeFromV,
            posOffsetVEmu = posOffsetVEmu,
            alignV = alignV,
            pctPosVThousandths = pctPosVThousandths,
            simplePos = simplePos,
            simplePosXEmu = simplePosXEmu,
            simplePosYEmu = simplePosYEmu,
            anchorParagraphYOnPagePt = anchorParagraphYOnPagePt
        )
    }

    private fun parseParagraphElement(
        parser: XmlPullParser,
        pageSetup: PageSetup,
        anchorParagraphYOnPagePt: Float,
        numberingMap: Map<Pair<String, Int>, ListStyleType>,
        stylesCatalog: DocxStylesCatalog,
        themeFonts: DocxThemeFonts,
        extractedMediaPaths: Map<String, String>,
        warnings: MutableList<String>
    ): List<DocumentBlock> {
        val outputBlocks = mutableListOf<DocumentBlock>()
        val runs = mutableListOf<TextRun>()
        var styleType = ParagraphStyleType.NORMAL
        var styleId: String? = null
        var directPPr = PartialParagraphStyle()
        var paragraphMarkRunStyle = PartialRunStyle()
        var isDivider = false
        var hasPageBreak = false

        var inPPr = false
        var inPBdr = false
        var inNumPr = false
        var inPPrRPr = false
        var inRun = false
        var inRunRPr = false
        var mcFallbackDepth = 0
        var baseRunFormatCache: TextStyleFormat? = null
        var currentRunFmt = TextStyleFormat()
        val currentRunText = StringBuilder()

        fun resolveBaseRunFormat(): TextStyleFormat {
            baseRunFormatCache?.let { return it }
            val inheritedRun = stylesCatalog.resolveRunStyle(styleId)
            val resolved = paragraphMarkRunStyle.applyTo(defaultFormatForStyle(styleType, inheritedRun))
            baseRunFormatCache = resolved
            return resolved
        }

        fun resolveCurrentAlignment(): TextAlignment {
            val inherited = stylesCatalog.resolveParagraphStyle(styleId)
            return directPPr.alignment ?: inherited.alignment ?: TextAlignment.LEFT
        }

        val startDepth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "p" && parser.depth == startDepth) {
                break
            }
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = localName(parser.name)
                    if (tag == "Fallback") {
                        mcFallbackDepth++
                        event = parser.next()
                        continue
                    }
                    if (mcFallbackDepth > 0) {
                        event = parser.next()
                        continue
                    }
                    when (tag) {
                        "pPr" -> inPPr = true
                        "pBdr" -> if (inPPr) inPBdr = true
                        "numPr" -> if (inPPr) inNumPr = true
                        "pStyle" -> if (inPPr) {
                            val raw = getWordAttr(parser, "val").orEmpty()
                            styleId = raw
                            styleType = mapWordStyleId(raw)
                            baseRunFormatCache = null
                        }
                        "jc" -> if (inPPr) {
                            parseWordAlignment(getWordAttr(parser, "val"))?.let { align ->
                                directPPr = directPPr.copy(alignment = align)
                            }
                        }
                        "ilvl" -> if (inNumPr) {
                            val ilvl = getWordAttr(parser, "val")?.toIntOrNull()?.coerceIn(0, 4) ?: 0
                            directPPr = directPPr.copy(ilvl = ilvl)
                        }
                        "numId" -> if (inNumPr) {
                            getWordAttr(parser, "val")?.let { nId ->
                                directPPr = directPPr.copy(numId = nId)
                            }
                        }
                        "spacing" -> if (inPPr && !inPPrRPr && !inRunRPr) {
                            directPPr = applyWordSpacingAttrs(parser, directPPr)
                        } else if (inRunRPr) {
                            getWordAttr(parser, "val")?.toFloatOrNull()?.let {
                                currentRunFmt = currentRunFmt.copy(letterSpacingSp = (it / TWIPS_PER_PT).coerceIn(-1f, 4f))
                            }
                        }
                        "ind" -> if (inPPr) {
                            directPPr = applyWordIndentAttrs(parser, directPPr)
                        }
                        "bottom" -> if (inPPr && inPBdr) {
                            val v = getWordAttr(parser, "val")?.lowercase(Locale.ROOT)
                            if (!v.isNullOrBlank() && v != "none" && v != "nil") {
                                isDivider = true
                            }
                        }
                        "r" -> {
                            inRun = true
                            inRunRPr = false
                            currentRunText.clear()
                            currentRunFmt = resolveBaseRunFormat()
                        }
                        "rPr" -> {
                            if (inRun) inRunRPr = true
                            else if (inPPr) inPPrRPr = true
                        }
                        "b" -> {
                            val v = getWordAttr(parser, "val")
                            val bold = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRunRPr) currentRunFmt = currentRunFmt.copy(isBold = bold)
                            else if (inPPrRPr) {
                                paragraphMarkRunStyle = paragraphMarkRunStyle.copy(isBold = bold)
                                baseRunFormatCache = null
                            }
                        }
                        "i" -> {
                            val v = getWordAttr(parser, "val")
                            val italic = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRunRPr) currentRunFmt = currentRunFmt.copy(isItalic = italic)
                            else if (inPPrRPr) {
                                paragraphMarkRunStyle = paragraphMarkRunStyle.copy(isItalic = italic)
                                baseRunFormatCache = null
                            }
                        }
                        "u" -> {
                            val v = getWordAttr(parser, "val")
                            val underline = v != "none"
                            if (inRunRPr) currentRunFmt = currentRunFmt.copy(isUnderline = underline)
                            else if (inPPrRPr) {
                                paragraphMarkRunStyle = paragraphMarkRunStyle.copy(isUnderline = underline)
                                baseRunFormatCache = null
                            }
                        }
                        "strike", "dstrike" -> {
                            val v = getWordAttr(parser, "val")
                            val strike = v != "0" && !v.equals("false", ignoreCase = true)
                            if (inRunRPr) currentRunFmt = currentRunFmt.copy(isStrikethrough = strike)
                            else if (inPPrRPr) {
                                paragraphMarkRunStyle = paragraphMarkRunStyle.copy(isStrikethrough = strike)
                                baseRunFormatCache = null
                            }
                        }
                        "sz" -> {
                            getWordAttr(parser, "val")?.toFloatOrNull()?.let { halfPt ->
                                val szPt = (halfPt / 2f).coerceIn(6f, 72f)
                                if (inRunRPr) currentRunFmt = currentRunFmt.copy(fontSizePt = szPt)
                                else if (inPPrRPr) {
                                    paragraphMarkRunStyle = paragraphMarkRunStyle.copy(fontSizePt = szPt)
                                    baseRunFormatCache = null
                                }
                            }
                        }
                        "rFonts" -> {
                            val mapped = resolveWordRunFont(parser, themeFonts)
                            if (mapped != null) {
                                if (inRunRPr) currentRunFmt = currentRunFmt.copy(fontFamily = mapped)
                                else if (inPPrRPr) {
                                    paragraphMarkRunStyle = paragraphMarkRunStyle.copy(fontFamily = mapped)
                                    baseRunFormatCache = null
                                }
                            }
                        }
                        "color" -> {
                            parseHexColor(getWordAttr(parser, "val"))?.let { colorArgb ->
                                if (inRunRPr) currentRunFmt = currentRunFmt.copy(textColorArgb = colorArgb)
                                else if (inPPrRPr) {
                                    paragraphMarkRunStyle = paragraphMarkRunStyle.copy(textColorArgb = colorArgb)
                                    baseRunFormatCache = null
                                }
                            }
                        }
                        "highlight" -> if (inRunRPr) {
                            wordHighlightNameToArgb(getWordAttr(parser, "val"))?.let {
                                currentRunFmt = currentRunFmt.copy(highlightColorArgb = it)
                            }
                        }
                        "shd" -> if (inRunRPr) {
                            parseHexColor(getWordAttr(parser, "fill"))?.let {
                                currentRunFmt = currentRunFmt.copy(highlightColorArgb = it)
                            }
                        }
                        "vertAlign" -> if (inRunRPr) {
                            when (getWordAttr(parser, "val")?.lowercase(Locale.ROOT)) {
                                "superscript" -> currentRunFmt = currentRunFmt.copy(script = TextScript.SUPERSCRIPT)
                                "subscript" -> currentRunFmt = currentRunFmt.copy(script = TextScript.SUBSCRIPT)
                            }
                        }
                        "t" -> if (inRun) {
                            val text = runCatching { parser.nextText() }.getOrDefault("")
                            currentRunText.append(text)
                        }
                        "tab" -> if (inRun) currentRunText.append("    ")
                        "br" -> if (inRun) {
                            if (getWordAttr(parser, "type") == "page") {
                                hasPageBreak = true
                            } else {
                                currentRunText.append("\n")
                            }
                        }
                        "drawing" -> if (inRun) {
                            val anchor = parseDrawingElement(
                                parser = parser,
                                extractedMediaPaths = extractedMediaPaths,
                                paragraphAlignment = resolveCurrentAlignment(),
                                anchorParagraphYOnPagePt = anchorParagraphYOnPagePt
                            )
                            if (anchor != null) {
                                outputBlocks.add(buildImportedImageBlock(anchor, pageSetup))
                            }
                        }
                        "chart", "relIds", "oleObject", "oMath", "oMathPara", "footnoteReference", "endnoteReference", "txbxContent" -> {
                            warnings.add("El documento contiene elementos avanzados de Word (gráficos, ecuaciones, cuadros de texto o notas al pie) que podrían perderse o simplificarse al exportar.")
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = localName(parser.name)
                    if (tag == "Fallback" && mcFallbackDepth > 0) {
                        mcFallbackDepth--
                        event = parser.next()
                        continue
                    }
                    if (mcFallbackDepth > 0) {
                        event = parser.next()
                        continue
                    }
                    when (tag) {
                        "pPr" -> {
                            inPPr = false
                            inPBdr = false
                            inPPrRPr = false
                            inNumPr = false
                        }
                        "pBdr" -> inPBdr = false
                        "numPr" -> inNumPr = false
                        "rPr" -> {
                            if (inRunRPr) inRunRPr = false
                            if (inPPrRPr) inPPrRPr = false
                        }
                        "r" -> {
                            if (currentRunText.isNotEmpty()) {
                                runs.add(TextRun(text = currentRunText.toString(), format = currentRunFmt))
                            }
                            inRun = false
                            inRunRPr = false
                        }
                    }
                }
            }
            event = parser.next()
        }

        if (isDivider && runs.isEmpty() && outputBlocks.isEmpty()) {
            return listOf(DividerBlock())
        }
        if (hasPageBreak && runs.isEmpty() && outputBlocks.isEmpty()) {
            return listOf(PageBreakBlock())
        }

        val inheritedPPr = stylesCatalog.resolveParagraphStyle(styleId)
        val effectivePPr = directPPr.mergeOver(inheritedPPr)
        val alignment = effectivePPr.alignment ?: TextAlignment.LEFT
        val indentLevel = (effectivePPr.ilvl ?: 0).coerceIn(0, 4)
        val resolvedNumId = effectivePPr.numId?.takeIf { it != "0" }
        val listType = if (resolvedNumId != null) {
            numberingMap[resolvedNumId to indentLevel]
                ?: numberingMap[resolvedNumId to 0]
                ?: ListStyleType.BULLET
        } else {
            ListStyleType.NONE
        }
        val baseFmt = resolveBaseRunFormat()
        val primaryFontSizePt = runs.firstOrNull()?.format?.fontSizePt ?: baseFmt.fontSizePt
        val spaceBeforeDp = effectivePPr.spaceBeforeDp ?: 0f
        val spaceAfterDp = effectivePPr.spaceAfterDp ?: 0f
        val lineSpacing = effectivePPr.resolveLineSpacing(fontSizePt = primaryFontSizePt, fallback = 1.15f)
        val leftIndentDp = effectivePPr.leftIndentDp ?: 0f
        val rightIndentDp = effectivePPr.rightIndentDp ?: 0f
        val firstLineIndentDp = effectivePPr.firstLineIndentDp ?: 0f

        val finalBlocks = mutableListOf<DocumentBlock>()
        if (runs.isNotEmpty() || outputBlocks.isEmpty()) {
            val safeRuns = runs.ifEmpty {
                listOf(TextRun("", baseFmt))
            }
            val isStandardWordListHanging = listType != ListStyleType.NONE &&
                firstLineIndentDp < 0f &&
                leftIndentDp <= (indentLevel + 1) * 38f
            val normalizedLeftIndentDp = if (isStandardWordListHanging) 0f else leftIndentDp
            val normalizedFirstLineIndentDp = if (listType != ListStyleType.NONE && firstLineIndentDp < 0f) {
                0f
            } else {
                firstLineIndentDp
            }
            finalBlocks.add(
                ParagraphBlock(
                    runs = safeRuns,
                    styleType = styleType,
                    alignment = alignment,
                    lineSpacing = lineSpacing,
                    spaceBeforeDp = spaceBeforeDp,
                    spaceAfterDp = spaceAfterDp,
                    listType = listType,
                    indentLevel = indentLevel,
                    leftIndentDp = normalizedLeftIndentDp,
                    rightIndentDp = rightIndentDp,
                    firstLineIndentDp = normalizedFirstLineIndentDp
                )
            )
        }
        finalBlocks.addAll(outputBlocks)
        if (hasPageBreak) {
            finalBlocks.add(PageBreakBlock())
        }
        return finalBlocks
    }

    private fun parseTableElement(
        parser: XmlPullParser,
        warnings: MutableList<String>
    ): TableBlock? {
        val rawRows = mutableListOf<Pair<Boolean, List<ParsedCell>>>()
        val gridColTwips = mutableListOf<Float>()
        var inTblBorders = false
        var hasOuterBorder = true
        var hasInsideH = true
        var hasInsideV = true
        var hasLeftRightBorder = true
        var borderColorArgb = 0xFF3E4551L
        var borderWidthDp = 1f

        val startDepth = parser.depth
        var event = parser.next()

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "tbl" && parser.depth == startDepth) {
                break
            }
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    "tblBorders" -> inTblBorders = true
                    "top", "bottom" -> if (inTblBorders) {
                        val v = getWordAttr(parser, "val")?.lowercase(Locale.ROOT)
                        if (v == "none" || v == "nil") hasOuterBorder = false
                        parseHexColor(getWordAttr(parser, "color"))?.let { borderColorArgb = it }
                        getWordAttr(parser, "sz")?.toFloatOrNull()?.let { sz ->
                            borderWidthDp = (sz / 6f).coerceIn(0.5f, 3f)
                        }
                    }
                    "left", "right" -> if (inTblBorders) {
                        val v = getWordAttr(parser, "val")?.lowercase(Locale.ROOT)
                        if (v == "none" || v == "nil") hasLeftRightBorder = false
                    }
                    "insideH" -> if (inTblBorders) {
                        val v = getWordAttr(parser, "val")?.lowercase(Locale.ROOT)
                        if (v == "none" || v == "nil") hasInsideH = false
                    }
                    "insideV" -> if (inTblBorders) {
                        val v = getWordAttr(parser, "val")?.lowercase(Locale.ROOT)
                        if (v == "none" || v == "nil") hasInsideV = false
                    }
                    "gridCol" -> {
                        getWordAttr(parser, "w")?.toFloatOrNull()?.takeIf { it > 0f }?.let {
                            gridColTwips.add(it)
                        }
                    }
                    "tr" -> rawRows.add(parseTableRowElement(parser, warnings))
                }
                XmlPullParser.END_TAG -> {
                    if (localName(parser.name) == "tblBorders") inTblBorders = false
                }
            }
            event = parser.next()
        }

        if (rawRows.isEmpty()) return null

        val maxCols = rawRows.maxOfOrNull { (_, cells) ->
            cells.sumOf { it.colSpan.coerceAtLeast(1) }
        }?.coerceIn(1, 10) ?: 1

        val normalizedRows = mutableListOf<TableRowModel>()
        // Track active vertical merge anchor IDs per column
        val activeVMergeAnchor = arrayOfNulls<Pair<Int, String>>(maxCols) // (anchorRowIdx, anchorCellId)

        rawRows.forEachIndexed { rIdx, (isHeader, parsedCells) ->
            val rowCells = mutableListOf<TableCellModel>()
            var colCursor = 0
            for (pc in parsedCells) {
                if (colCursor >= maxCols) break
                val span = pc.colSpan.coerceIn(1, maxCols - colCursor)
                val cellId = UUID.randomUUID().toString()

                if (pc.vMergeContinuation && activeVMergeAnchor[colCursor] != null) {
                    val (anchorRowIdx, anchorId) = activeVMergeAnchor[colCursor]!!
                    // Increment rowSpan on anchor cell in earlier row
                    val anchorRow = normalizedRows[anchorRowIdx]
                    val updatedAnchorRow = anchorRow.copy(
                        cells = anchorRow.cells.map { c ->
                            if (c.id == anchorId) c.copy(rowSpan = c.rowSpan + 1) else c
                        }
                    )
                    normalizedRows[anchorRowIdx] = updatedAnchorRow

                    repeat(span) {
                        rowCells.add(
                            TableCellModel(
                                id = UUID.randomUUID().toString(),
                                text = "",
                                mergedIntoCellId = anchorId
                            )
                        )
                    }
                } else {
                    if (pc.vMergeRestart) {
                        for (c in colCursor until (colCursor + span)) {
                            activeVMergeAnchor[c] = rIdx to cellId
                        }
                    } else {
                        for (c in colCursor until (colCursor + span)) {
                            activeVMergeAnchor[c] = null
                        }
                    }

                    rowCells.add(
                        TableCellModel(
                            id = cellId,
                            text = pc.text.trimEnd('\n'),
                            isBold = pc.isBold || isHeader,
                            isItalic = pc.isItalic,
                            alignment = pc.alignment,
                            backgroundColorArgb = pc.fillArgb,
                            textColorArgb = pc.textColorArgb,
                            fontSizePt = pc.fontSizePt,
                            colSpan = span,
                            rowSpan = 1
                        )
                    )
                    // Insert horizontal merge continuation placeholders
                    repeat(span - 1) {
                        rowCells.add(
                            TableCellModel(
                                id = UUID.randomUUID().toString(),
                                text = "",
                                mergedIntoCellId = cellId
                            )
                        )
                    }
                }
                colCursor += span
            }
            while (rowCells.size < maxCols) {
                rowCells.add(TableCellModel(text = ""))
            }
            normalizedRows.add(
                TableRowModel(
                    cells = rowCells.take(maxCols),
                    isHeaderRow = isHeader
                )
            )
        }

        val resolvedWeights = if (gridColTwips.size >= maxCols) {
            val slice = gridColTwips.take(maxCols)
            val minW = slice.minOrNull()?.coerceAtLeast(100f) ?: 1000f
            slice.map { (it / minW).coerceIn(0.4f, 4.0f) }
        } else {
            List(maxCols) { 1f }
        }

        val resolvedBorderStyle = when {
            !hasOuterBorder && !hasInsideH && !hasInsideV -> TableBorderStyle.NONE
            hasOuterBorder && !hasLeftRightBorder && hasInsideH && !hasInsideV -> TableBorderStyle.HORIZONTAL_ONLY
            hasOuterBorder && !hasInsideH && !hasInsideV -> TableBorderStyle.OUTSIDE_ONLY
            else -> TableBorderStyle.ALL_GRID
        }

        return TableBlock(
            rows = normalizedRows,
            borders = TableBorders(
                style = resolvedBorderStyle,
                lineType = TableBorderLineType.SOLID,
                widthDp = borderWidthDp,
                colorArgb = borderColorArgb
            ),
            bandedRows = normalizedRows.size > 2,
            columnWeights = resolvedWeights,
            cellPadding = TableCellPadding.NORMAL
        )
    }

    private data class ParsedCell(
        val text: String,
        val colSpan: Int,
        val vMergeRestart: Boolean,
        val vMergeContinuation: Boolean,
        val isBold: Boolean,
        val isItalic: Boolean,
        val alignment: TextAlignment,
        val fillArgb: Long?,
        val textColorArgb: Long,
        val fontSizePt: Float
    )

    private fun parseTableRowElement(
        parser: XmlPullParser,
        warnings: MutableList<String>
    ): Pair<Boolean, List<ParsedCell>> {
        val cells = mutableListOf<ParsedCell>()
        var isHeader = false
        val startDepth = parser.depth
        var event = parser.next()

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "tr" && parser.depth == startDepth) {
                break
            }
            if (event == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                    "tblHeader" -> isHeader = true
                    "tc" -> cells.add(parseTableCellElement(parser, warnings))
                }
            }
            event = parser.next()
        }
        return isHeader to cells
    }

    private fun parseTableCellElement(
        parser: XmlPullParser,
        warnings: MutableList<String>
    ): ParsedCell {
        val textSb = StringBuilder()
        var colSpan = 1
        var vMergeRestart = false
        var vMergeContinuation = false
        var isBold = false
        var isItalic = false
        var alignment = TextAlignment.LEFT
        var fillArgb: Long? = null
        var textColorArgb = 0xFF1A1C20L
        var fontSizePt = 12f
        var inTcPr = false
        var inRPr = false
        var paragraphCount = 0

        val startDepth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "tc" && parser.depth == startDepth) {
                break
            }
            when (event) {
                XmlPullParser.START_TAG -> when (localName(parser.name)) {
                    "tcPr" -> inTcPr = true
                    "rPr" -> inRPr = true
                    "gridSpan" -> if (inTcPr) {
                        colSpan = getWordAttr(parser, "val")?.toIntOrNull()?.coerceIn(1, 10) ?: 1
                    }
                    "vMerge" -> if (inTcPr) {
                        val v = getWordAttr(parser, "val")
                        if (v == "restart") vMergeRestart = true else vMergeContinuation = true
                    }
                    "shd" -> if (inTcPr) {
                        fillArgb = parseHexColor(getWordAttr(parser, "fill"))
                    }
                    "p" -> {
                        if (paragraphCount > 0) textSb.append("\n")
                        paragraphCount++
                    }
                    "jc" -> {
                        alignment = when (getWordAttr(parser, "val")?.lowercase(Locale.ROOT)) {
                            "center" -> TextAlignment.CENTER
                            "right", "end" -> TextAlignment.RIGHT
                            "both" -> TextAlignment.JUSTIFY
                            else -> TextAlignment.LEFT
                        }
                    }
                    "b" -> if (getWordAttr(parser, "val") != "0" && getWordAttr(parser, "val") != "false") isBold = true
                    "i" -> if (getWordAttr(parser, "val") != "0" && getWordAttr(parser, "val") != "false") isItalic = true
                    "color" -> if (inRPr) {
                        parseHexColor(getWordAttr(parser, "val"))?.let { textColorArgb = it }
                    }
                    "sz" -> if (inRPr) {
                        getWordAttr(parser, "val")?.toFloatOrNull()?.let { halfPt ->
                            fontSizePt = (halfPt / 2f).coerceIn(8f, 36f)
                        }
                    }
                    "t" -> textSb.append(runCatching { parser.nextText() }.getOrDefault(""))
                    "tbl" -> warnings.add("Se detectó una tabla anidada; su texto fue aplanado dentro de la celda.")
                }
                XmlPullParser.END_TAG -> when (localName(parser.name)) {
                    "tcPr" -> inTcPr = false
                    "rPr" -> inRPr = false
                }
            }
            event = parser.next()
        }

        return ParsedCell(
            text = textSb.toString(),
            colSpan = colSpan,
            vMergeRestart = vMergeRestart,
            vMergeContinuation = vMergeContinuation,
            isBold = isBold,
            isItalic = isItalic,
            alignment = alignment,
            fillArgb = fillArgb,
            textColorArgb = textColorArgb,
            fontSizePt = fontSizePt
        )
    }

    private fun parseSectionPropertiesElement(parser: XmlPullParser): ParsedSectionProperties {
        var pageSize = PageSizePreset.A4
        var orientation = PageOrientation.PORTRAIT
        var marginPreset = MarginPreset.NORMAL
        var leftCm: Float? = null
        var rightCm: Float? = null
        var topCm: Float? = null
        var bottomCm: Float? = null
        var defaultHeaderRelId: String? = null
        var firstHeaderRelId: String? = null

        val startDepth = parser.depth
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.END_TAG && localName(parser.name) == "sectPr" && parser.depth == startDepth) {
                break
            }
            if (event == XmlPullParser.START_TAG) {
                when (localName(parser.name)) {
                    "headerReference" -> {
                        val hType = getWordAttr(parser, "type")?.lowercase(Locale.ROOT)
                        val relId = parser.getAttributeValue(NS_R, "id")
                            ?: parser.getAttributeValue(null, "r:id")
                            ?: (0 until parser.attributeCount).firstOrNull {
                                localName(parser.getAttributeName(it)) == "id"
                            }?.let { parser.getAttributeValue(it) }
                        if (!relId.isNullOrBlank()) {
                            if (firstHeaderRelId == null) firstHeaderRelId = relId
                            if (hType == null || hType == "default") {
                                defaultHeaderRelId = relId
                            }
                        }
                    }
                    "pgSz" -> {
                        val wPt = (getWordAttr(parser, "w")?.toFloatOrNull() ?: 11906f) / TWIPS_PER_PT
                        val hPt = (getWordAttr(parser, "h")?.toFloatOrNull() ?: 16838f) / TWIPS_PER_PT
                        val orient = getWordAttr(parser, "orient")
                        orientation = if (orient.equals("landscape", ignoreCase = true) || wPt > hPt) {
                            PageOrientation.LANDSCAPE
                        } else {
                            PageOrientation.PORTRAIT
                        }
                        val shortPt = minOf(wPt, hPt)
                        val longPt = maxOf(wPt, hPt)
                        pageSize = PageSizePreset.entries.minByOrNull { preset ->
                            abs(preset.widthPt - shortPt) + abs(preset.heightPt - longPt)
                        } ?: PageSizePreset.A4
                    }
                    "pgMar" -> {
                        leftCm = getWordAttr(parser, "left")?.toFloatOrNull()?.div(TWIPS_PER_CM)
                        rightCm = getWordAttr(parser, "right")?.toFloatOrNull()?.div(TWIPS_PER_CM)
                        topCm = getWordAttr(parser, "top")?.toFloatOrNull()?.div(TWIPS_PER_CM)
                        bottomCm = getWordAttr(parser, "bottom")?.toFloatOrNull()?.div(TWIPS_PER_CM)
                    }
                }
            }
            event = parser.next()
        }

        if (leftCm != null && topCm != null) {
            marginPreset = when {
                leftCm <= 1.6f && topCm <= 1.6f -> MarginPreset.NARROW
                abs(leftCm - 2.54f) <= 0.25f && abs(topCm - 2.54f) <= 0.25f -> MarginPreset.APA_ONE_INCH
                leftCm >= 4.2f -> MarginPreset.WIDE
                else -> MarginPreset.NORMAL
            }
        }

        val pageWidthCm = pageSize.effectiveWidthCm(orientation).coerceAtLeast(10f)
        val presetScale = if (marginPreset == MarginPreset.APA_ONE_INCH) 1.0f else pageSize.marginScaleFactor
        val expectedH = marginPreset.horizontalCm * presetScale
        val expectedV = marginPreset.verticalCm * presetScale
        val hasCustomMargins = (leftCm != null && abs(leftCm - expectedH) > 0.15f) ||
            (rightCm != null && abs(rightCm - expectedH) > 0.15f) ||
            (topCm != null && abs(topCm - expectedV) > 0.15f) ||
            (bottomCm != null && abs(bottomCm - expectedV) > 0.15f)

        val setup = PageSetup(
            pageSize = pageSize,
            orientation = orientation,
            marginPreset = marginPreset,
            leftMarginDp = if (hasCustomMargins) leftCm?.let { ((it / pageWidthCm) * 360f).coerceIn(8f, 110f) } else null,
            rightMarginDp = if (hasCustomMargins) rightCm?.let { ((it / pageWidthCm) * 360f).coerceIn(8f, 110f) } else null,
            topMarginDp = if (hasCustomMargins) topCm?.let { ((it / pageWidthCm) * 360f).coerceIn(8f, 110f) } else null,
            bottomMarginDp = if (hasCustomMargins) bottomCm?.let { ((it / pageWidthCm) * 360f).coerceIn(8f, 110f) } else null
        )

        return ParsedSectionProperties(
            pageSetup = setup,
            defaultHeaderRelId = defaultHeaderRelId ?: firstHeaderRelId
        )
    }

    private fun buildImportedImageBlock(
        anchor: PendingDrawingAnchor,
        pageSetup: PageSetup
    ): ImageBlock {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(anchor.localPath, bounds)
        val natW = bounds.outWidth.takeIf { it > 0 } ?: 800
        val natH = bounds.outHeight.takeIf { it > 0 } ?: 600

        val geometry = DocxAnchorPositionResolver.resolveGeometry(
            anchor = anchor,
            pageSetup = pageSetup,
            naturalWidthPx = natW,
            naturalHeightPx = natH
        )

        return ImageBlock(
            localFilePath = anchor.localPath,
            naturalWidthPx = natW,
            naturalHeightPx = natH,
            widthDp = geometry.widthDp,
            heightDp = geometry.heightDp,
            lockAspectRatio = true,
            wrapMode = anchor.wrapMode,
            alignment = geometry.alignment,
            offsetXFraction = geometry.offsetXFraction,
            offsetYDp = geometry.offsetYDp,
            wrapMarginDp = anchor.wrapMarginDp.coerceIn(0f, 36f),
            opacity = anchor.opacity.coerceIn(0.08f, 1.0f)
        )
    }

    private fun resolveDisplayNameFromUri(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val queried = cursor.getString(idx)
                            ?.substringAfterLast('/')
                            ?.substringAfterLast('\\')
                            ?.trim()
                        if (!queried.isNullOrBlank()) return queried
                    }
                }
            }
        }
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val fileName = uri.path?.let { File(it).name }?.trim()
            if (!fileName.isNullOrBlank()) return fileName
        }
        return uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun newPullParser(bytes: ByteArray): XmlPullParser {
        return Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
    }

    private fun localName(rawName: String?): String {
        if (rawName == null) return ""
        return rawName.substringAfter(':')
    }

    private fun getWordAttr(parser: XmlPullParser, attrLocalName: String): String? {
        return parser.getAttributeValue(NS_W, attrLocalName)
            ?: parser.getAttributeValue(null, attrLocalName)
            ?: parser.getAttributeValue(null, "w:$attrLocalName")
    }

    private fun mapWordStyleId(rawStyleId: String): ParagraphStyleType {
        val norm = rawStyleId.lowercase(Locale.ROOT)
        return when {
            norm.contains("heading1") || norm.contains("ttulo1") || norm.contains("titulo1") || norm == "title" -> ParagraphStyleType.HEADING_1
            norm.contains("heading2") || norm.contains("ttulo2") || norm.contains("titulo2") -> ParagraphStyleType.HEADING_2
            norm.contains("heading3") || norm.contains("ttulo3") || norm.contains("titulo3") -> ParagraphStyleType.HEADING_3
            norm.contains("heading4") || norm.contains("ttulo4") || norm.contains("titulo4") -> ParagraphStyleType.HEADING_4
            norm.contains("heading5") || norm.contains("ttulo5") || norm.contains("titulo5") -> ParagraphStyleType.HEADING_5
            norm.contains("subtitle") || norm.contains("subttulo") || norm.contains("subtitulo") -> ParagraphStyleType.SUBTITLE
            norm.contains("quote") || norm.contains("cita") -> ParagraphStyleType.QUOTE
            else -> ParagraphStyleType.NORMAL
        }
    }

    private fun defaultFormatForStyle(
        styleType: ParagraphStyleType,
        inheritedRunStyle: PartialRunStyle
    ): TextStyleFormat {
        val base = when (styleType) {
            ParagraphStyleType.HEADING_1 -> TextStyleFormat(fontSizePt = 19f, isBold = true, textColorArgb = 0xFF1F497DL)
            ParagraphStyleType.HEADING_2 -> TextStyleFormat(fontSizePt = 15.5f, isBold = true, textColorArgb = 0xFF2B579AL)
            ParagraphStyleType.HEADING_3 -> TextStyleFormat(fontSizePt = 13.5f, isBold = true, isItalic = true, textColorArgb = 0xFF2B579AL)
            ParagraphStyleType.HEADING_4 -> TextStyleFormat(fontSizePt = 12f, isBold = true, textColorArgb = 0xFF1A1C20L)
            ParagraphStyleType.HEADING_5 -> TextStyleFormat(fontSizePt = 12f, isBold = true, isItalic = true, textColorArgb = 0xFF1A1C20L)
            ParagraphStyleType.SUBTITLE -> TextStyleFormat(fontSizePt = 13f, isItalic = true, textColorArgb = 0xFF5B6574L)
            ParagraphStyleType.QUOTE -> TextStyleFormat(fontSizePt = 12f, isItalic = true, textColorArgb = 0xFF3F4B5BL)
            ParagraphStyleType.NORMAL -> TextStyleFormat()
        }
        return inheritedRunStyle.applyTo(base)
    }

    private fun mapImportedFontFamily(rawFont: String): String =
        DocxFontMapper.mapImportedFontFamily(rawFont)

    private fun parseHexColor(raw: String?): Long? {
        if (raw.isNullOrBlank() || raw.equals("auto", ignoreCase = true)) return null
        val clean = raw.removePrefix("#").trim()
        if (clean.length != 6) return null
        return runCatching { 0xFF000000L or clean.toLong(16) }.getOrNull()
    }

    private fun argbToHex(argb: Long): String {
        return String.format(Locale.ROOT, "%06X", argb and 0xFFFFFFL)
    }

    private fun argbToWordHighlightName(argb: Long): String? = when (argb and 0xFFFFFFL) {
        0xFFF176L, 0xFFFF00L -> "yellow"
        0xB9F6CAL, 0x00FF00L -> "green"
        0x80D8FFL, 0x00FFFFL -> "cyan"
        0xFFCDD2L, 0xFF00FFL -> "magenta"
        else -> null
    }

    private fun wordHighlightNameToArgb(name: String?): Long? = when (name?.lowercase(Locale.ROOT)) {
        "yellow" -> 0xFFFFF176L
        "green", "darkgreen" -> 0xFFB9F6CAL
        "cyan", "darkcyan" -> 0xFF80D8FFL
        "magenta", "red", "pink" -> 0xFFFFCDD2L
        "lightgray", "darkgray" -> 0xFFE0E0E0L
        else -> null
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }
}
