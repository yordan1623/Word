package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.test.core.app.ApplicationProvider
import com.example.data.docx.DocxService
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextStyleFormat
import com.example.ui.theme.DocumentFonts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocxFidelityAndPlaceholderTest {

    private lateinit var context: Context
    private lateinit var docxService: DocxService

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        docxService = DocxService(context)
    }

    @Test
    fun docxImport_respectsStylesIndentsAlignmentSpacingEmptyParagraphsAndBundledFonts() = runBlocking {
        val themeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:themeElements>
                <a:fontScheme name="Office">
                  <a:majorFont><a:latin typeface="Georgia"/></a:majorFont>
                  <a:minorFont><a:latin typeface="Times New Roman"/></a:minorFont>
                </a:fontScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent()

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:docDefaults>
                <w:rPrDefault>
                  <w:rPr>
                    <w:rFonts w:asciiTheme="minorHAnsi" w:hAnsiTheme="minorHAnsi"/>
                    <w:sz w:val="24"/>
                  </w:rPr>
                </w:rPrDefault>
                <w:pPrDefault>
                  <w:pPr>
                    <w:spacing w:before="0" w:after="160" w:line="276" w:lineRule="auto"/>
                  </w:pPr>
                </w:pPrDefault>
              </w:docDefaults>
              <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
                <w:name w:val="Normal"/>
              </w:style>
              <w:style w:type="paragraph" w:styleId="CitaInd">
                <w:name w:val="CitaInd"/>
                <w:basedOn w:val="Normal"/>
                <w:pPr>
                  <w:jc w:val="both"/>
                  <w:ind w:left="720" w:right="360" w:firstLine="480"/>
                  <w:spacing w:before="200" w:after="120" w:line="360" w:lineRule="auto"/>
                </w:pPr>
                <w:rPr>
                  <w:rFonts w:ascii="Arial" w:hAnsi="Arial"/>
                </w:rPr>
              </w:style>
              <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="heading 1"/>
                <w:basedOn w:val="Normal"/>
                <w:pPr><w:jc w:val="center"/></w:pPr>
                <w:rPr><w:rFonts w:asciiTheme="majorHAnsi"/></w:rPr>
              </w:style>
            </w:styles>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Título en Georgia</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr>
                    <w:spacing w:before="0" w:after="0"/>
                    <w:rPr><w:rFonts w:ascii="Times New Roman"/><w:sz w:val="28"/></w:rPr>
                    <w:pBdr><w:bottom w:val="nil"/></w:pBdr>
                  </w:pPr>
                </w:p>
                <w:p>
                  <w:pPr><w:pStyle w:val="CitaInd"/></w:pPr>
                  <w:r><w:t>Párrafo con sangría y Arial heredada</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr>
                    <w:jc w:val="right"/>
                    <w:ind w:start="400" w:end="200" w:hanging="240"/>
                    <w:spacing w:before="0" w:after="0" w:line="480" w:lineRule="auto"/>
                  </w:pPr>
                  <w:r><w:t>Alineado a la derecha en Times</w:t></w:r>
                </w:p>
                <w:p/>
                <w:sectPr>
                  <w:pgSz w:w="11906" w:h="16838"/>
                  <w:pgMar w:top="1417" w:right="1701" w:bottom="1417" w:left="1701"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val bytes = buildZipDocx(
            mapOf(
                "word/theme/theme1.xml" to themeXml.toByteArray(Charsets.UTF_8),
                "word/styles.xml" to stylesXml.toByteArray(Charsets.UTF_8),
                "word/document.xml" to documentXml.toByteArray(Charsets.UTF_8)
            )
        )

        val result = docxService.importFromInputStream(ByteArrayInputStream(bytes), "Oficio.docx")
        assertTrue(result.errorMessage ?: "", result.isSuccess)
        val doc = result.document!!
        assertTrue(doc.blocks.none { it is DividerBlock })

        val paragraphs = doc.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(5, paragraphs.size)

        // 0: Heading1 inherits Georgia from majorFont theme + centered alignment
        assertEquals("Título en Georgia", paragraphs[0].plainText)
        assertEquals(TextAlignment.CENTER, paragraphs[0].alignment)
        assertEquals(DocumentFonts.MERRIWEATHER, paragraphs[0].runs.first().format.fontFamily)

        // 1: Empty spacer paragraph preserves 14pt font size, Times mapping, and 0/0 spacing
        assertEquals("", paragraphs[1].plainText)
        assertEquals(14f, paragraphs[1].runs.first().format.fontSizePt, 0.1f)
        assertEquals(DocumentFonts.TIMES, paragraphs[1].runs.first().format.fontFamily)
        assertEquals(0f, paragraphs[1].spaceBeforeDp, 0.1f)
        assertEquals(0f, paragraphs[1].spaceAfterDp, 0.1f)

        // 2: CitaInd style inherits Arial mapping, indents, alignment, spacing
        assertEquals("Párrafo con sangría y Arial heredada", paragraphs[2].plainText)
        assertEquals(TextAlignment.JUSTIFY, paragraphs[2].alignment)
        assertEquals(DocumentFonts.ARIAL, paragraphs[2].runs.first().format.fontFamily)
        assertEquals(36f, paragraphs[2].leftIndentDp, 0.2f)
        assertEquals(18f, paragraphs[2].rightIndentDp, 0.2f)
        assertEquals(24f, paragraphs[2].firstLineIndentDp, 0.2f)
        assertEquals(10f, paragraphs[2].spaceBeforeDp, 0.2f)
        assertEquals(6f, paragraphs[2].spaceAfterDp, 0.2f)
        assertEquals(1.5f, paragraphs[2].lineSpacing, 0.05f)

        // 3: Direct start/end/hanging indents + right alignment + Times New Roman via docDefaults minorFont
        assertEquals(TextAlignment.RIGHT, paragraphs[3].alignment)
        assertEquals(20f, paragraphs[3].leftIndentDp, 0.2f)
        assertEquals(10f, paragraphs[3].rightIndentDp, 0.2f)
        assertEquals(-12f, paragraphs[3].firstLineIndentDp, 0.2f)
        assertEquals(0f, paragraphs[3].spaceBeforeDp, 0.1f)
        assertEquals(0f, paragraphs[3].spaceAfterDp, 0.1f)
        assertEquals(2.0f, paragraphs[3].lineSpacing, 0.05f)
        assertEquals(DocumentFonts.TIMES, paragraphs[3].runs.first().format.fontFamily)

        // 4: Trailing empty <w:p/> preserved with inherited docDefaults spacing (8pt after)
        assertEquals("", paragraphs[4].plainText)
        assertEquals(8f, paragraphs[4].spaceAfterDp, 0.2f)

        // Verify all 6 custom font rules resolve in exact priority order before general serif/sans
        assertEquals(DocumentFonts.CAMBRIA_SANS, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Cambria Sans"))
        assertEquals(DocumentFonts.DUNE_RISE, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Dune Rise"))
        assertEquals(DocumentFonts.TIMES, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Times New Roman"))
        assertEquals(DocumentFonts.ARIAL_NARROW, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Arial Narrow"))
        assertEquals(DocumentFonts.ARIAL_BLACK, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Arial Black"))
        assertEquals(DocumentFonts.ARIAL, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Arial"))
        assertEquals(DocumentFonts.LORA, com.example.data.docx.DocxFontMapper.mapImportedFontFamily("Cambria"))
    }

    @Test
    fun docxImport_preservesBehindTextImagePositionsOpacityHeaderAndDeduplicatesFallback() = runBlocking {
        val samplePng = createPngBytes(400, 200, AndroidColor.BLUE)

        val docRelsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdImg1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/bg_full.png"/>
              <Relationship Id="rIdImg2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/watermark.png"/>
              <Relationship Id="rIdHdr1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>
            </Relationships>
        """.trimIndent()

        val headerRelsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdHdrImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/header_bg.png"/>
            </Relationships>
        """.trimIndent()

        val headerXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                   xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                   xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                   xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
              <w:p>
                <w:r>
                  <w:drawing>
                    <wp:anchor behindDoc="1" simplePos="0" distT="0" distB="0" distL="0" distR="0">
                      <wp:simplePos x="0" y="0"/>
                      <wp:positionH relativeFrom="page"><wp:posOffset>0</wp:posOffset></wp:positionH>
                      <wp:positionV relativeFrom="page"><wp:posOffset>0</wp:posOffset></wp:positionV>
                      <wp:extent cx="7559040" cy="1524000"/>
                      <wp:wrapNone/>
                      <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                        <pic:pic><pic:blipFill><a:blip r:embed="rIdHdrImg"/></pic:blipFill></pic:pic>
                      </a:graphicData></a:graphic>
                    </wp:anchor>
                  </w:drawing>
                </w:r>
              </w:p>
            </w:hdr>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                        xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                        xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                        xmlns:mc="http://schemas.openxmlformats.org/markup-compatibility/2006">
              <w:body>
                <w:p>
                  <w:r>
                    <mc:AlternateContent>
                      <mc:Choice Requires="wps">
                        <w:drawing>
                          <wp:anchor behindDoc="true" simplePos="0" distT="0" distB="0" distL="0" distR="0">
                            <wp:simplePos x="0" y="0"/>
                            <wp:positionH relativeFrom="margin"><wp:align>center</wp:align></wp:positionH>
                            <wp:positionV relativeFrom="margin"><wp:posOffset>2540000</wp:posOffset></wp:positionV>
                            <wp:extent cx="2540000" cy="1270000"/>
                            <wp:wrapNone/>
                            <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                              <pic:pic><pic:blipFill>
                                <a:blip r:embed="rIdImg2"><a:alphaModFix amt="35000"/></a:blip>
                              </pic:blipFill></pic:pic>
                            </a:graphicData></a:graphic>
                          </wp:anchor>
                        </w:drawing>
                      </mc:Choice>
                      <mc:Fallback>
                        <w:drawing>
                          <wp:anchor behindDoc="1" simplePos="0">
                            <wp:positionH relativeFrom="margin"><wp:posOffset>0</wp:posOffset></wp:positionH>
                            <wp:positionV relativeFrom="margin"><wp:posOffset>0</wp:posOffset></wp:positionV>
                            <wp:extent cx="2540000" cy="1270000"/>
                            <wp:wrapNone/>
                            <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                              <pic:pic><pic:blipFill><a:blip r:embed="rIdImg2"/></pic:blipFill></pic:pic>
                            </a:graphicData></a:graphic>
                          </wp:anchor>
                        </w:drawing>
                      </mc:Fallback>
                    </mc:AlternateContent>
                    <w:t>Texto principal sobre el fondo</w:t>
                  </w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:spacing w:before="200" w:after="200"/></w:pPr>
                  <w:r><w:t>Segundo párrafo para desplazar Y</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r>
                    <w:drawing>
                      <wp:anchor behindDoc="1" simplePos="0" distT="0" distB="0" distL="0" distR="0">
                        <wp:simplePos x="0" y="0"/>
                        <wp:positionH relativeFrom="margin"><wp:align>right</wp:align></wp:positionH>
                        <wp:positionV relativeFrom="paragraph"><wp:posOffset>254000</wp:posOffset></wp:positionV>
                        <wp:extent cx="1905000" cy="952500"/>
                        <wp:wrapNone/>
                        <a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">
                          <pic:pic><pic:blipFill><a:blip r:embed="rIdImg1"/></pic:blipFill></pic:pic>
                        </a:graphicData></a:graphic>
                      </wp:anchor>
                    </w:drawing>
                    <w:t>Tercer párrafo con sello detrás</w:t>
                  </w:r>
                </w:p>
                <w:sectPr>
                  <w:headerReference w:type="default" r:id="rIdHdr1"/>
                  <w:pgSz w:w="11906" w:h="16838"/>
                  <w:pgMar w:top="1417" w:right="1701" w:bottom="1417" w:left="1701"/>
                </w:sectPr>
              </w:body>
            </w:document>
        """.trimIndent()

        val bytes = buildZipDocx(
            mapOf(
                "word/_rels/document.xml.rels" to docRelsXml.toByteArray(Charsets.UTF_8),
                "word/_rels/header1.xml.rels" to headerRelsXml.toByteArray(Charsets.UTF_8),
                "word/header1.xml" to headerXml.toByteArray(Charsets.UTF_8),
                "word/document.xml" to documentXml.toByteArray(Charsets.UTF_8),
                "word/media/bg_full.png" to samplePng,
                "word/media/watermark.png" to samplePng,
                "word/media/header_bg.png" to samplePng
            )
        )

        val result = docxService.importFromInputStream(ByteArrayInputStream(bytes), "Membrete.docx")
        assertTrue(result.errorMessage ?: "", result.isSuccess)
        val doc = result.document!!
        val images = doc.blocks.filterIsInstance<ImageBlock>()

        // Exactly 3 images (header banner + watermark + paragraph-relative stamp), NOT 4 (Fallback skipped)
        assertEquals(3, images.size)
        assertTrue(images.all { it.wrapMode == ImageWrapMode.BEHIND })

        // 0: Header full-width banner anchored at page (0,0) -> negative topMargin offset & full opacity 1.0
        val headerBanner = images[0]
        assertTrue("Header full-page banner should preserve width > 500pt, was ${headerBanner.widthDp}", headerBanner.widthDp > 500f)
        assertTrue("Page-top behind image should have negative offsetYDp, was ${headerBanner.offsetYDp}", headerBanner.offsetYDp < -40f)
        assertEquals(1.0f, headerBanner.opacity, 0.02f)

        // 1: Centered watermark with alphaModFix 35% at 200pt down from margin
        val watermark = images[1]
        assertEquals(0.5f, watermark.offsetXFraction, 0.02f)
        assertEquals(200f, watermark.offsetYDp, 2f)
        assertEquals(0.35f, watermark.opacity, 0.02f)
        assertEquals(200f, watermark.widthDp, 2f)
        assertEquals(100f, watermark.heightDp, 2f)

        // 2: Right-aligned paragraph-relative behind image -> Y accumulates prior paragraphs + 20pt offset
        val stamp = images[2]
        assertEquals(1.0f, stamp.offsetXFraction, 0.02f)
        assertTrue("Paragraph-relative behind image Y should include preceding paragraphs (> 45pt), was ${stamp.offsetYDp}", stamp.offsetYDp > 45f)
        assertEquals(1.0f, stamp.opacity, 0.02f)
    }

    @Test
    fun documentHasAnyContent_distinguishesBlankVsPopulatedDocuments() {
        val blankDoc = DocumentModel(
            blocks = listOf(ParagraphBlock(runs = listOf(TextRun(""))))
        )
        assertFalse(blankDoc.hasAnyContent())

        val onlyWhitespaceDoc = DocumentModel(
            blocks = listOf(
                ParagraphBlock(runs = listOf(TextRun("   "))),
                ParagraphBlock(runs = listOf(TextRun("")))
            )
        )
        assertFalse(onlyWhitespaceDoc.hasAnyContent())

        val docWithTextAndEmptySpacer = DocumentModel(
            blocks = listOf(
                ParagraphBlock(runs = listOf(TextRun("Contenido real", TextStyleFormat()))),
                ParagraphBlock(runs = listOf(TextRun("")))
            )
        )
        assertTrue(docWithTextAndEmptySpacer.hasAnyContent())

        val docWithImageOnly = DocumentModel(
            blocks = listOf(
                ParagraphBlock(runs = listOf(TextRun(""))),
                ImageBlock(localFilePath = "/tmp/bg.png", wrapMode = ImageWrapMode.BEHIND)
            )
        )
        assertTrue(docWithImageOnly.hasAnyContent())
    }

    private fun buildZipDocx(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            entries.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun createPngBytes(width: Int, height: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        return baos.toByteArray()
    }
}
