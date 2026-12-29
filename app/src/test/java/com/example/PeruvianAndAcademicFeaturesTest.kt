package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.docx.DocxService
import com.example.data.local.WordDatabase
import com.example.data.pdf.DocumentPdfExporter
import com.example.data.pdf.PdfMarginOption
import com.example.data.repository.LocalDocumentRepository
import com.example.data.serializer.DocumentJsonMapper
import com.example.domain.engine.AcademicCitationEngine
import com.example.domain.engine.PeruvianDocumentGenerator
import com.example.domain.engine.PeruvianFormValidator
import com.example.domain.model.AcademicDocumentConfig
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AcademicSource
import com.example.domain.model.AcademicSourceType
import com.example.domain.model.ApaCoverPageData
import com.example.domain.model.DocumentModel
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageNumberPosition
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.PERUVIAN_FORM_NOTICE
import com.example.domain.model.PeruvianFormFieldKeys
import com.example.domain.model.PeruvianFormInput
import com.example.domain.model.PeruvianFormType
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PeruvianAndAcademicFeaturesTest {

    // =========================================================================
    // 1. VALIDACIONES DE FORMATOS PERUANOS (DNI 8 DÍGITOS Y CAMPOS OBLIGATORIOS)
    // =========================================================================

    @Test
    fun peruvianValidatorEnforcesExactly8DigitDniAndMandatoryFields() {
        assertTrue(PeruvianFormValidator.isValidDni("45678912"))
        assertFalse(PeruvianFormValidator.isValidDni("1234567"))
        assertFalse(PeruvianFormValidator.isValidDni("123456789"))
        assertFalse(PeruvianFormValidator.isValidDni("4567891A"))
        assertFalse(PeruvianFormValidator.isValidDni(""))

        val emptySolicitud = PeruvianFormInput(formType = PeruvianFormType.SOLICITUD, city = "")
        val result = PeruvianFormValidator.validateAll(emptySolicitud)
        assertFalse(result.isValid)
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.FULL_NAME))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.DNI))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.ADDRESS))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.RECIPIENT))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.ENTITY))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.SUBJECT))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.REASON_BODY))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.CITY))
        assertTrue(result.fieldErrors.containsKey(PeruvianFormFieldKeys.DATE))
    }

    @Test
    fun cartaPoderValidatorRejectsInvalidOrDuplicateProxyDni() {
        val duplicateDniInput = PeruvianFormInput(
            formType = PeruvianFormType.CARTA_PODER,
            fullName = "Juan Pérez Ramos",
            dni = "12345678",
            address = "Jr. Unión 210, Lima",
            proxyFullName = "Ana Torres Gómez",
            proxyDni = "12345678",
            entityName = "Oficina Administrativa",
            reasonOrBody = "Recoger constancia de estudios",
            city = "Lima",
            dateText = "15 de mayo de 2025"
        )
        val dupResult = PeruvianFormValidator.validateAll(duplicateDniInput)
        assertFalse(dupResult.isValid)
        assertTrue(dupResult.fieldErrors.containsKey(PeruvianFormFieldKeys.PROXY_DNI))

        val validResult = PeruvianFormValidator.validateAll(duplicateDniInput.copy(proxyDni = "87654321"))
        assertTrue(validResult.isValid)
    }

    @Test
    fun peruvianDocumentGeneratorCreatesEditableSignatureDocsWithoutInventedLawsAndExportsDocxPdf() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val docxService = DocxService(context)

        val inputs = listOf(
            PeruvianFormInput(
                formType = PeruvianFormType.SOLICITUD,
                fullName = "María Elena Quispe Torres",
                dni = "45678912",
                address = "Av. Arequipa 1240, Lince, Lima",
                recipientNameOrRole = "Director de Trámite Documentario",
                entityName = "Instituto Superior",
                subjectOrSumilla = "Solicito constancia de estudios",
                reasonOrBody = "Requiero constancia del ciclo cursado para fines académicos.",
                city = "Lima",
                dateText = "15 de mayo de 2025"
            ),
            PeruvianFormInput(
                formType = PeruvianFormType.CARTA_PODER,
                fullName = "Carlos Mendoza Silva",
                dni = "40123456",
                address = "Calle Mercaderes 312, Arequipa",
                proxyFullName = "Lucía Mendoza Silva",
                proxyDni = "41234567",
                entityName = "Oficina Administrativa",
                reasonOrBody = "Presentar documentos y recoger constancia.",
                city = "Arequipa",
                dateText = "15 de mayo de 2025"
            ),
            PeruvianFormInput(
                formType = PeruvianFormType.DECLARACION_JURADA,
                fullName = "Pedro Castro Vega",
                dni = "70891234",
                address = "Av. España 500, Trujillo",
                entityName = "Oficina de Recursos Humanos",
                subjectOrSumilla = "Declaración jurada de domicilio",
                reasonOrBody = "Declaro residir actualmente en la dirección indicada.",
                city = "Trujillo",
                dateText = "15 de mayo de 2025"
            ),
            PeruvianFormInput(
                formType = PeruvianFormType.CURRICULUM,
                fullName = "Sofía Paredes León",
                dni = "71234568",
                address = "Av. El Sol 890, Cusco",
                phone = "984112233",
                email = "sofia.paredes@ejemplo.pe",
                professionalProfile = "Bachiller en Administración con experiencia en atención al público.",
                education = "Bachiller en Administración - UNSAAC, 2023",
                workExperience = "Asistente Administrativa - Empresa Andina, 2023-2025",
                skillsAndLanguages = "Excel avanzado, gestión documental",
                city = "Cusco",
                dateText = "15 de mayo de 2025"
            )
        )

        inputs.forEach { input ->
            val validation = PeruvianFormValidator.validateAll(input)
            assertTrue("Expected valid input for ${input.formType}, errors=${validation.fieldErrors}", validation.isValid)
            val doc = PeruvianDocumentGenerator.generate(input)
            val fullText = doc.blocks.filterIsInstance<ParagraphBlock>().joinToString("\n") { it.plainText }

            assertTrue("Must contain applicant name", fullText.contains(input.fullName))
            assertTrue("Must contain DNI", fullText.contains(input.dni))
            assertTrue("Must contain signature line", fullText.contains("_____"))
            assertTrue("Must contain mandatory entity notice", fullText.contains(PERUVIAN_FORM_NOTICE))
            // Verify NO invented law numbers
            assertFalse("Must not invent laws (Ley 27444)", fullText.contains("27444", ignoreCase = true))
            assertFalse("Must not invent Decreto Supremo", fullText.contains("Decreto Supremo", ignoreCase = true))

            // Verify export to .docx and .pdf works offline
            val docxBytes = docxService.exportToBytes(doc)
            assertTrue("DOCX bytes non-empty for ${input.formType}", docxBytes.isNotEmpty())
            val zipEntries = readZipEntries(docxBytes)
            assertTrue(zipEntries.containsKey("word/document.xml"))
            assertTrue(zipEntries["word/document.xml"]!!.contains(input.dni))

            // Verify PDF layout dimensions & margins resolve cleanly offline (A4 = 595x842 pt)
            val (pdfW, pdfH) = DocumentPdfExporter.resolvePdfPageSizePt(doc.pageSetup.pageSize, doc.pageSetup.orientation)
            val pdfMargins = DocumentPdfExporter.resolveMarginsPt(doc, PdfMarginOption.DOCUMENT)
            assertEquals("A4 PDF width is 595 pt", 595, pdfW)
            assertEquals("A4 PDF height is 842 pt", 842, pdfH)
            assertTrue("Positive PDF margins", pdfMargins.left > 0f && pdfMargins.top > 0f)
        }
    }

    // =========================================================================
    // 2. APA 7: CARÁTULA, 2.54 CM, INTERLINEADO DOBLE, TÍTULOS 1-5, CITAS Y REFERENCIAS
    // =========================================================================

    @Test
    fun apa7ConfiguresMarginsSpacingCoverPageHeadingLevelsAndAlphabeticalReferences() = runTest {
        val cover = ApaCoverPageData(
            paperTitle = "Impacto de la Lectura Digital en Universitarios",
            studentName = "Valeria Campos Ruiz",
            institution = "Universidad Nacional Mayor de San Marcos, Facultad de Educación",
            course = "Metodología de la Investigación",
            instructor = "Dr. Jorge Salazar",
            date = "15 de mayo de 2025"
        )
        var doc = AcademicCitationEngine.createAcademicDocument(
            style = AcademicFormatStyle.APA_7,
            title = "Ensayo_APA7.docx",
            coverPage = cover,
            includeCoverPage = true
        )

        // Verify 2.54 cm margins, double line spacing, and top-right page numbers
        assertEquals(AcademicFormatStyle.APA_7, doc.academicConfig.style)
        assertEquals(MarginPreset.APA_ONE_INCH, doc.pageSetup.marginPreset)
        assertEquals(2.54f, doc.pageSetup.resolvedTopMarginCm, 0.001f)
        assertEquals(2.54f, doc.pageSetup.resolvedLeftMarginCm, 0.001f)
        assertTrue(doc.pageSetup.showPageNumbers)
        assertEquals(PageNumberPosition.TOP_RIGHT, doc.pageSetup.pageNumberPosition)

        // Verify APA 7 cover page blocks
        val coverBlocks = doc.blocks.filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.APA_COVER_PREFIX) }
        assertTrue(coverBlocks.any { it.plainText == cover.paperTitle && it.runs.first().format.isBold && it.alignment == TextAlignment.CENTER })
        assertTrue(coverBlocks.any { it.plainText == cover.studentName })

        // Verify APA 7 Heading Levels 1..5 formatting
        val samplePara = ParagraphBlock(id = "h_test", runs = listOf(TextRun("Sección")))
        val h1 = AcademicCitationEngine.applyAcademicHeadingStyle(samplePara, ParagraphStyleType.HEADING_1, AcademicFormatStyle.APA_7)
        val h2 = AcademicCitationEngine.applyAcademicHeadingStyle(samplePara, ParagraphStyleType.HEADING_2, AcademicFormatStyle.APA_7)
        val h3 = AcademicCitationEngine.applyAcademicHeadingStyle(samplePara, ParagraphStyleType.HEADING_3, AcademicFormatStyle.APA_7)
        val h4 = AcademicCitationEngine.applyAcademicHeadingStyle(samplePara, ParagraphStyleType.HEADING_4, AcademicFormatStyle.APA_7)
        val h5 = AcademicCitationEngine.applyAcademicHeadingStyle(samplePara, ParagraphStyleType.HEADING_5, AcademicFormatStyle.APA_7)

        assertEquals(TextAlignment.CENTER, h1.alignment)
        assertTrue(h1.runs.first().format.isBold && !h1.runs.first().format.isItalic)
        assertEquals(TextAlignment.LEFT, h2.alignment)
        assertTrue(h2.runs.first().format.isBold && !h2.runs.first().format.isItalic)
        assertTrue(h3.runs.first().format.isBold && h3.runs.first().format.isItalic)
        assertEquals(36f, h4.firstLineIndentDp, 0.01f)
        assertTrue(h4.runs.first().format.isBold && !h4.runs.first().format.isItalic)
        assertEquals(36f, h5.firstLineIndentDp, 0.01f)
        assertTrue(h5.runs.first().format.isBold && h5.runs.first().format.isItalic)

        // Register 3 sources out of alphabetical order
        val sourceZ = AcademicSource(
            id = "src-z",
            type = AcademicSourceType.BOOK,
            authors = "Zapata, R.",
            year = "2023",
            title = "Fundamentos de pedagogía moderna",
            containerOrPublisher = "Editorial Andina"
        )
        val sourceA1 = AcademicSource(
            id = "src-a1",
            type = AcademicSourceType.ARTICLE,
            authors = "Álvarez, M.; Benítez, C.",
            year = "2024",
            title = "Comprensión lectora en pantallas",
            containerOrPublisher = "Revista Peruana de Educación",
            volumeOrEdition = "18",
            issueOrCity = "2",
            pages = "45-62",
            urlOrDoi = "https://doi.org/10.1234/rpe.2024.18"
        )
        val sourceC = AcademicSource(
            id = "src-c",
            type = AcademicSourceType.THESIS,
            authors = "Castro, L.; Díaz, P.; Flores, E.",
            year = "2022",
            title = "Hábitos de estudio en posgrado",
            containerOrPublisher = "Pontificia Universidad Católica del Perú",
            volumeOrEdition = "Tesis de maestría"
        )

        doc = doc.copy(academicConfig = doc.academicConfig.copy(sources = listOf(sourceZ, sourceA1, sourceC)))

        val bodyPara = doc.blocks.filterIsInstance<ParagraphBlock>()
            .first { !it.id.startsWith(AcademicCitationEngine.APA_COVER_PREFIX) && it.styleType == ParagraphStyleType.NORMAL }

        // Insert citations for Zapata, Álvarez & Benítez (with page), and Castro et al.
        doc = AcademicCitationEngine.insertCitation(doc, bodyPara.id, bodyPara.plainText.length, sourceZ.id).first
        var currentPara = doc.blocks.filterIsInstance<ParagraphBlock>().first { it.id == bodyPara.id }
        doc = AcademicCitationEngine.insertCitation(doc, currentPara.id, currentPara.plainText.length, sourceA1.id, pageNumber = "48").first
        currentPara = doc.blocks.filterIsInstance<ParagraphBlock>().first { it.id == bodyPara.id }
        doc = AcademicCitationEngine.insertCitation(doc, currentPara.id, currentPara.plainText.length, sourceC.id).first

        val updatedBodyText = doc.blocks.filterIsInstance<ParagraphBlock>().first { it.id == bodyPara.id }.plainText
        assertTrue("1-author APA citation", updatedBodyText.contains("(Zapata, 2023)"))
        assertTrue("2-author APA citation with page", updatedBodyText.contains("(Álvarez y Benítez, 2024, p. 48)"))
        assertTrue("3+ author APA citation", updatedBodyText.contains("(Castro et al., 2022)"))

        // Verify References are alphabetically sorted with hanging indent & double spacing
        val refBlocks = doc.blocks.filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) && it.id != AcademicCitationEngine.AUTO_REF_HEADING_ID }
        assertEquals(3, refBlocks.size)
        assertTrue("First reference alphabetically must be Álvarez", refBlocks[0].plainText.startsWith("Álvarez"))
        assertTrue("Second reference alphabetically must be Castro", refBlocks[1].plainText.startsWith("Castro"))
        assertTrue("Third reference alphabetically must be Zapata", refBlocks[2].plainText.startsWith("Zapata"))

        refBlocks.forEach { ref ->
            assertEquals("APA hanging indent leftIndentDp = 36dp", 36f, ref.leftIndentDp, 0.01f)
            assertEquals("APA hanging indent firstLineIndentDp = -36dp", -36f, ref.firstLineIndentDp, 0.01f)
            assertEquals("APA double spacing", 2.0f, ref.lineSpacing, 0.01f)
            assertTrue("APA reference must include italic run", ref.runs.any { it.format.isItalic })
        }

        // Verify APA 7 formatting preserved in Word (.docx) export: 2.54 cm (1440 twips), double spacing (480), hanging indent (720), top-right page number header
        val context = ApplicationProvider.getApplicationContext<Context>()
        val docxBytes = DocxService(context).exportToBytes(doc)
        val entries = readZipEntries(docxBytes)
        val docXml = entries["word/document.xml"]!!
        assertTrue("DOCX must preserve 2.54 cm margins (1440 twips)", docXml.contains("""w:top="1440"""") && docXml.contains("""w:left="1440""""))
        assertTrue("DOCX must preserve double line spacing (480)", docXml.contains("""w:line="480""""))
        assertTrue("DOCX must preserve APA hanging indent (720 twips)", docXml.contains("""w:left="720" w:hanging="720""""))
        assertTrue("DOCX must export top-right page number header", entries.containsKey("word/header1.xml"))
        assertTrue("DOCX header1.xml must include PAGE field", entries["word/header1.xml"]!!.contains("PAGE"))

        // Verify PDF export preserves exact APA 7 2.54 cm (72 pt) margins and A4 page dimensions
        val apaPdfMargins = DocumentPdfExporter.resolveMarginsPt(doc, PdfMarginOption.DOCUMENT)
        assertEquals("APA 7 PDF top margin must be 72 pt (2.54 cm)", 72f, apaPdfMargins.top, 0.25f)
        assertEquals("APA 7 PDF bottom margin must be 72 pt (2.54 cm)", 72f, apaPdfMargins.bottom, 0.25f)
        assertEquals("APA 7 PDF left margin must be 72 pt (2.54 cm)", 72f, apaPdfMargins.left, 0.25f)
        assertEquals("APA 7 PDF right margin must be 72 pt (2.54 cm)", 72f, apaPdfMargins.right, 0.25f)
    }

    // =========================================================================
    // 3. VANCOUVER: ORDEN DE APARICIÓN, REPETICIÓN, REORDENAMIENTO Y BORRADO
    // =========================================================================

    @Test
    fun vancouverRenumbersDynamicallyOnRepeatMoveAndDeleteAndSyncsReferences() {
        val srcAlpha = AcademicSource(
            id = "v-alpha",
            type = AcademicSourceType.ARTICLE,
            authors = "Pérez, J.; Morales, K.",
            year = "2024",
            title = "Terapia respiratoria en altura",
            containerOrPublisher = "Rev Peru Med Exp Salud Publica",
            volumeOrEdition = "41",
            issueOrCity = "1",
            pages = "10-18"
        )
        val srcBeta = AcademicSource(
            id = "v-beta",
            type = AcademicSourceType.WEB_PAGE,
            authors = "Ministerio de Salud",
            year = "2025",
            title = "Guía técnica de atención primaria",
            containerOrPublisher = "MINSA",
            urlOrDoi = "https://www.gob.pe/minsa",
            accessDate = "10 de mayo de 2025"
        )

        var doc = DocumentModel(
            id = "vancouver-test",
            title = "Estudio_Vancouver.docx",
            blocks = listOf(
                ParagraphBlock(id = "p1", runs = listOf(TextRun("Primer hallazgo clínico"))),
                ParagraphBlock(id = "p2", runs = listOf(TextRun("Segundo hallazgo epidemiológico"))),
                ParagraphBlock(id = "p3", runs = listOf(TextRun("Confirmación del primer estudio")))
            ),
            academicConfig = AcademicDocumentConfig(
                style = AcademicFormatStyle.VANCOUVER,
                sources = listOf(srcAlpha, srcBeta)
            )
        )

        // Insert srcAlpha in p1 -> (1), srcBeta in p2 -> (2), repeat srcAlpha in p3 -> stays (1)!
        doc = AcademicCitationEngine.insertCitation(doc, "p1", 23, srcAlpha.id).first
        doc = AcademicCitationEngine.insertCitation(doc, "p2", 31, srcBeta.id).first
        doc = AcademicCitationEngine.insertCitation(doc, "p3", 31, srcAlpha.id).first

        fun textOf(id: String): String =
            doc.blocks.filterIsInstance<ParagraphBlock>().first { it.id == id }.plainText

        assertTrue("First citation is (1)", textOf("p1").endsWith("(1)"))
        assertTrue("Second distinct source is (2)", textOf("p2").endsWith("(2)"))
        assertTrue("Repeated first source reuses (1)", textOf("p3").endsWith("(1)"))

        var refs = doc.blocks.filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) && it.id != AcademicCitationEngine.AUTO_REF_HEADING_ID }
        assertEquals(2, refs.size)
        assertTrue(refs[0].plainText.startsWith("1. ") && refs[0].plainText.contains("Terapia respiratoria"))
        assertTrue(refs[1].plainText.startsWith("2. ") && refs[1].plainText.contains("Guía técnica"))

        // MOVE p2 ABOVE p1 -> srcBeta now appears first => p2 becomes (1), p1 becomes (2), p3 becomes (2), and References reorder!
        doc = AcademicCitationEngine.moveBlockAndSynchronize(doc, "p2", -1)
        assertTrue("Moved paragraph p2 now becomes (1)", textOf("p2").endsWith("(1)"))
        assertTrue("Shifted paragraph p1 now becomes (2)", textOf("p1").endsWith("(2)"))
        assertTrue("Repeated srcAlpha in p3 now becomes (2)", textOf("p3").endsWith("(2)"))

        refs = doc.blocks.filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) && it.id != AcademicCitationEngine.AUTO_REF_HEADING_ID }
        assertEquals(2, refs.size)
        assertTrue("Ref 1 is now Guía técnica", refs[0].plainText.startsWith("1. ") && refs[0].plainText.contains("Guía técnica"))
        assertTrue("Ref 2 is now Terapia respiratoria", refs[1].plainText.startsWith("2. ") && refs[1].plainText.contains("Terapia respiratoria"))

        // DELETE citation from p2 -> srcBeta is no longer cited, so srcAlpha renumbers back to (1) and References shrinks to 1 item!
        val p2Occ = AcademicCitationEngine.listCitationOccurrences(doc).first { it.blockId == "p2" }
        doc = AcademicCitationEngine.removeCitationOccurrence(doc, p2Occ.blockId, p2Occ.runIndex)
        assertFalse("p2 no longer has citation", textOf("p2").contains("(1)"))
        assertTrue("p1 renumbers to (1)", textOf("p1").endsWith("(1)"))
        assertTrue("p3 renumbers to (1)", textOf("p3").endsWith("(1)"))

        refs = doc.blocks.filterIsInstance<ParagraphBlock>()
            .filter { it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) && it.id != AcademicCitationEngine.AUTO_REF_HEADING_ID }
        assertEquals(1, refs.size)
        assertTrue("Only remaining reference is 1. Terapia respiratoria", refs[0].plainText.startsWith("1. ") && refs[0].plainText.contains("Terapia respiratoria"))
    }

    @Test
    fun academicSourceValidatorRejectsIncompleteSources() {
        val invalidWeb = AcademicSource(
            type = AcademicSourceType.WEB_PAGE,
            authors = "",
            year = "abc",
            title = "",
            urlOrDoi = ""
        )
        val validation = AcademicCitationEngine.validateSource(invalidWeb)
        assertFalse(validation.isValid)
        assertTrue(validation.fieldErrors.containsKey("authors"))
        assertTrue(validation.fieldErrors.containsKey("year"))
        assertTrue(validation.fieldErrors.containsKey("title"))
        assertTrue(validation.fieldErrors.containsKey("urlOrDoi"))

        val validBook = AcademicSource(
            type = AcademicSourceType.BOOK,
            authors = "Sánchez, H.",
            year = "s. f.",
            title = "Metodología y diseños",
            containerOrPublisher = "Visión Universitaria"
        )
        assertTrue(AcademicCitationEngine.validateSource(validBook).isValid)
    }

    // =========================================================================
    // 4. MIGRACIÓN NO DESTRUCTIVA DE ROOM (v2 -> v3) SIN BORRAR DATOS EXISTENTES
    // =========================================================================

    @Test
    fun roomMigration2To3PreservesExistingUserDocumentsAndRevisions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v2_to_v3.db"
        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) dbFile.delete()

        val legacyDoc = DocumentModel(
            id = "legacy-doc-42",
            title = "Tesis_Antigua.docx",
            blocks = listOf(ParagraphBlock(id = "lp1", runs = listOf(TextRun("Contenido previo que NO debe perderse."))))
        )
        val legacyJson = DocumentJsonMapper.toJson(legacyDoc)

        // 1. Create a genuine SQLite v2 database matching schema v2 (WITHOUT academicFormat column)
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `documents` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                `previewSnippet` TEXT NOT NULL,
                `wordCount` INTEGER NOT NULL,
                `pageCount` INTEGER NOT NULL,
                `tableCount` INTEGER NOT NULL,
                `isPinned` INTEGER NOT NULL,
                `schemaVersion` INTEGER NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_isPinned_updatedAt` ON `documents` (`isPinned`, `updatedAt`)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_documents_title` ON `documents` (`title`)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `document_revisions` (
                `id` TEXT NOT NULL,
                `documentId` TEXT NOT NULL,
                `label` TEXT NOT NULL,
                `wordCount` INTEGER NOT NULL,
                `payloadJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_document_revisions_documentId_createdAt` ON `document_revisions` (`documentId`, `createdAt`)")
        sqlite.execSQL(
            "INSERT INTO documents (id, title, language, previewSnippet, wordCount, pageCount, tableCount, isPinned, schemaVersion, payloadJson, createdAt, updatedAt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any>("legacy-doc-42", "Tesis_Antigua.docx", "Español (Perú)", "Contenido previo...", 6, 1, 0, 1, 2, legacyJson, 1700000000000L, 1700000005000L)
        )
        sqlite.execSQL(
            "INSERT INTO document_revisions (id, documentId, label, wordCount, payloadJson, createdAt) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any>("rev-legacy-1", "legacy-doc-42", "Versión previa", 6, legacyJson, 1700000001000L)
        )
        sqlite.version = 2
        sqlite.close()

        // 2. Open with Room v3 + MIGRATION_2_3 (NO destructive fallback!)
        val migratedDb = Room.databaseBuilder(context, WordDatabase::class.java, dbName)
            .addMigrations(WordDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = LocalDocumentRepository(migratedDb.documentDao(), migratedDb.revisionDao())
            val summaries = repo.observeDocumentSummaries().first()
            assertEquals(1, summaries.size)
            assertEquals("legacy-doc-42", summaries.first().id)
            assertEquals("Tesis_Antigua.docx", summaries.first().title)
            assertEquals(AcademicFormatStyle.NONE, summaries.first().academicFormat)

            val loaded = repo.getDocumentById("legacy-doc-42")
            assertNotNull(loaded)
            assertEquals(
                "Contenido previo que NO debe perderse.",
                (loaded!!.blocks.first() as ParagraphBlock).plainText
            )

            val revisions = repo.observeRevisions("legacy-doc-42").first()
            assertEquals(1, revisions.size)
            assertEquals("Versión previa", revisions.first().label)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }
}
