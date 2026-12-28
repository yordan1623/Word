package com.example.domain.model

import com.example.domain.engine.FormattingEngine
import com.example.ui.theme.DocumentFonts
import java.util.UUID

enum class TemplateCategory(val labelEs: String) {
    ALL("Todas"),
    RESUMES("Currículum"),
    MEETINGS("Reuniones"),
    ACADEMIC("Académico"),
    BUSINESS("Negocios"),
    PERSONAL("General")
}

enum class TemplatePreviewStyle {
    BLANK,
    MODERN_RESUME,
    MEETING_MINUTES,
    ACADEMIC_PAPER,
    RESEARCH_REPORT,
    EXECUTIVE_KPI,
    COVER_LETTER,
    BUDGET_INVOICE
}

data class DocumentTemplateSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val category: TemplateCategory,
    val previewStyle: TemplatePreviewStyle,
    val accentColorArgb: Long,
    val defaultFilePrefix: String,
    val highlights: List<String> = emptyList(),
    val keywords: List<String> = emptyList()
)

/**
 * Pure domain catalog of professional Word templates that materialize into full rich DocumentModels
 * with tailored typography, margins, headings, tables, lists, and indentation rules.
 */
object DocumentTemplateCatalog {

    val templates: List<DocumentTemplateSpec> = listOf(
        DocumentTemplateSpec(
            id = "tpl_blank",
            title = "Documento en blanco",
            subtitle = "Empieza desde cero",
            description = "Página limpia lista para escribir con configuración estándar de Word.",
            category = TemplateCategory.PERSONAL,
            previewStyle = TemplatePreviewStyle.BLANK,
            accentColorArgb = 0xFF1F4E8CL,
            defaultFilePrefix = "Documento",
            highlights = listOf("Márgenes normales", "Calibri 12pt"),
            keywords = listOf("blank", "vacio", "nuevo")
        ),
        DocumentTemplateSpec(
            id = "tpl_resume",
            title = "Currículum Profesional",
            subtitle = "Perfil, experiencia y aptitudes",
            description = "Diseño compacto de alto impacto con cabecera de contacto, logros cuantificables y tabla de competencias y formación.",
            category = TemplateCategory.RESUMES,
            previewStyle = TemplatePreviewStyle.MODERN_RESUME,
            accentColorArgb = 0xFF2E5B88L,
            defaultFilePrefix = "Curriculum_Vitae",
            highlights = listOf("Márgenes estrechos", "Tabla de aptitudes", "Listas de logros"),
            keywords = listOf("resume", "cv", "curriculum", "trabajo", "empleo")
        ),
        DocumentTemplateSpec(
            id = "tpl_meeting",
            title = "Notas de Reunión",
            subtitle = "Asistentes, agenda y acuerdos",
            description = "Estructura práctica para documentar reuniones con tabla de participantes, puntos tratados, decisiones clave y matriz de responsables.",
            category = TemplateCategory.MEETINGS,
            previewStyle = TemplatePreviewStyle.MEETING_MINUTES,
            accentColorArgb = 0xFF00695CL,
            defaultFilePrefix = "Notas_Reunion",
            highlights = listOf("Tabla de asistentes", "Matriz de acciones", "Agenda numerada"),
            keywords = listOf("meeting", "notes", "acta", "reunion", "minuta")
        ),
        DocumentTemplateSpec(
            id = "tpl_academic_paper",
            title = "Artículo Académico (APA)",
            subtitle = "Resumen, secciones y referencias",
            description = "Formato universitario formal con título centrado, resumen ejecutivo, sangría de primera línea, interlineado 1.5, tabla de resultados y bibliografía con sangría francesa.",
            category = TemplateCategory.ACADEMIC,
            previewStyle = TemplatePreviewStyle.ACADEMIC_PAPER,
            accentColorArgb = 0xFF7B1F32L,
            defaultFilePrefix = "Articulo_Academico",
            highlights = listOf("Interlineado 1.5", "Sangría francesa APA", "Tipografía Serif"),
            keywords = listOf("academic", "paper", "ensayo", "tesis", "apa", "universidad")
        ),
        DocumentTemplateSpec(
            id = "tpl_research",
            title = "Proyecto de Investigación",
            subtitle = "Objetivos y resultados Q1–Q3",
            description = "Esquema técnico con planteamiento inicial, objetivos con viñetas y tabla comparativa de avances trimestrales.",
            category = TemplateCategory.ACADEMIC,
            previewStyle = TemplatePreviewStyle.RESEARCH_REPORT,
            accentColorArgb = 0xFF1F497DL,
            defaultFilePrefix = "Proyecto_Investigacion",
            highlights = listOf("Objetivos en lista", "Tabla trimestral", "Azul Word"),
            keywords = listOf("research", "investigacion", "proyecto", "estudio")
        ),
        DocumentTemplateSpec(
            id = "tpl_executive_kpi",
            title = "Informe Ejecutivo KPI",
            subtitle = "Métricas y celdas combinadas",
            description = "Reporte gerencial con subtítulo directivo y tablero de indicadores clave usando encabezados combinados y filas alternas.",
            category = TemplateCategory.BUSINESS,
            previewStyle = TemplatePreviewStyle.EXECUTIVE_KPI,
            accentColorArgb = 0xFF1565C0L,
            defaultFilePrefix = "Informe_Ejecutivo",
            highlights = listOf("Tabla KPI combinada", "Filas con bandas", "Estilo ejecutivo"),
            keywords = listOf("executive", "kpi", "report", "informe", "negocios")
        ),
        DocumentTemplateSpec(
            id = "tpl_cover_letter",
            title = "Carta de Presentación",
            subtitle = "Postulación formal estructurada",
            description = "Carta profesional lista para acompañar tu currículum, con bloque de destinatario, propuesta de valor y cierre cordial.",
            category = TemplateCategory.RESUMES,
            previewStyle = TemplatePreviewStyle.COVER_LETTER,
            accentColorArgb = 0xFF3949ABL,
            defaultFilePrefix = "Carta_Presentacion",
            highlights = listOf("Formato carta formal", "Párrafos balanceados", "Firma lista"),
            keywords = listOf("cover", "letter", "carta", "presentacion", "postulacion")
        ),
        DocumentTemplateSpec(
            id = "tpl_budget",
            title = "Presupuesto Detallado",
            subtitle = "Partidas y total estimado",
            description = "Plantilla financiera con desglose de horas, tarifas por fase y fila de total resaltada con celdas fusionadas.",
            category = TemplateCategory.BUSINESS,
            previewStyle = TemplatePreviewStyle.BUDGET_INVOICE,
            accentColorArgb = 0xFF37474FL,
            defaultFilePrefix = "Presupuesto",
            highlights = listOf("Tabla financiera", "Total fusionado", "Bordes definidos"),
            keywords = listOf("budget", "invoice", "presupuesto", "cotizacion", "finanzas")
        )
    )

    fun filterTemplates(
        category: TemplateCategory,
        query: String,
        includeBlankAlways: Boolean = false
    ): List<DocumentTemplateSpec> {
        val q = query.trim()
        return templates.filter { tpl ->
            val matchesCategory = category == TemplateCategory.ALL ||
                tpl.category == category ||
                (includeBlankAlways && tpl.previewStyle == TemplatePreviewStyle.BLANK)
            val matchesQuery = q.isEmpty() ||
                tpl.title.contains(q, ignoreCase = true) ||
                tpl.subtitle.contains(q, ignoreCase = true) ||
                tpl.description.contains(q, ignoreCase = true) ||
                tpl.category.labelEs.contains(q, ignoreCase = true) ||
                tpl.highlights.any { it.contains(q, ignoreCase = true) } ||
                tpl.keywords.any { it.contains(q, ignoreCase = true) }
            matchesCategory && matchesQuery
        }
    }

    fun materializeDocument(spec: DocumentTemplateSpec, sequenceNumber: Int): DocumentModel {
        val now = System.currentTimeMillis()
        val fileName = "${spec.defaultFilePrefix}$sequenceNumber.docx"
        val h1 = FormattingEngine.stylePresetFormat(ParagraphStyleType.HEADING_1)
        val h2 = FormattingEngine.stylePresetFormat(ParagraphStyleType.HEADING_2)
        val sub = FormattingEngine.stylePresetFormat(ParagraphStyleType.SUBTITLE)
        val quote = FormattingEngine.stylePresetFormat(ParagraphStyleType.QUOTE)
        val body = FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
        val headerBg = 0xFFF2F4F8L
        val accentTint = 0xFFE3EDF9L

        var customPageSetup = PageSetup()

        val blocks: List<DocumentBlock> = when (spec.previewStyle) {
            TemplatePreviewStyle.BLANK -> listOf(
                ParagraphBlock(runs = listOf(TextRun("", body)))
            )

            TemplatePreviewStyle.MODERN_RESUME -> {
                customPageSetup = PageSetup(
                    marginPreset = MarginPreset.NARROW,
                    themePreset = DocumentThemePreset.OFFICE_CLASSIC
                )
                val resumeFont = DocumentFonts.INTER
                val rH1 = h1.copy(fontFamily = resumeFont, fontSizePt = 21f, textColorArgb = 0xFF1F497DL)
                val rH2 = h2.copy(fontFamily = resumeFont, fontSizePt = 13f, textColorArgb = 0xFF2E5B88L)
                val rSub = sub.copy(fontFamily = resumeFont, fontSizePt = 10.5f)
                val rBody = body.copy(fontFamily = resumeFont, fontSizePt = 11f)
                listOf(
                    ParagraphBlock(
                        runs = listOf(TextRun("Elena Morales Vega", rH1)),
                        styleType = ParagraphStyleType.HEADING_1,
                        alignment = TextAlignment.LEFT,
                        spaceAfterDp = 2f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Arquitecta de Software Móvil · Madrid, España · elena.morales@correo.com · +34 600 123 456", rSub)),
                        styleType = ParagraphStyleType.SUBTITLE,
                        spaceAfterDp = 6f
                    ),
                    DividerBlock(),
                    ParagraphBlock(
                        runs = listOf(TextRun("PERFIL PROFESIONAL", rH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceBeforeDp = 6f,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Ingeniera con más de 8 años diseñando aplicaciones móviles de alto rendimiento, arquitectura limpia y experiencias de productividad a 120 FPS.", rBody)
                        ),
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("EXPERIENCIA PROFESIONAL", rH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Líder Técnica Móvil — NovaTech Labs (2023 – Actualidad)", rBody.copy(isBold = true))
                        ),
                        spaceAfterDp = 2f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Dirigí la arquitectura multiplataforma reduciendo el tiempo de inicio en un 42%.", rBody)),
                        listType = ListStyleType.BULLET
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Implementé un motor de edición offline-first con sincronización incremental.", rBody)),
                        listType = ListStyleType.BULLET,
                        spaceAfterDp = 8f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Ingeniera Senior Android — StudioCloud (2020 – 2023)", rBody.copy(isBold = true))
                        ),
                        spaceAfterDp = 2f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Optimicé la persistencia local con Room y pruebas automatizadas de regresión.", rBody)),
                        listType = ListStyleType.BULLET,
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("FORMACIÓN Y APTITUDES CLAVE", rH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceAfterDp = 6f
                    ),
                    TableBlock(
                        caption = "",
                        rows = listOf(
                            TableRowModel(
                                isHeaderRow = true,
                                cells = listOf(
                                    TableCellModel(text = "Educación", isBold = true, backgroundColorArgb = headerBg, alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Habilidades Técnicas", isBold = true, backgroundColorArgb = headerBg, alignment = TextAlignment.LEFT)
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Grado en Ingeniería Informática\nUniversidad Politécnica (2015–2019)", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Kotlin · Jetpack Compose · Arquitectura Limpia · SQLite/Room · CI/CD", alignment = TextAlignment.LEFT)
                                )
                            )
                        ),
                        borders = TableBorders(style = TableBorderStyle.HORIZONTAL_ONLY, colorArgb = 0xFF2E5B88L),
                        columnWeights = listOf(1.0f, 1.2f)
                    )
                )
            }

            TemplatePreviewStyle.MEETING_MINUTES -> {
                customPageSetup = PageSetup(
                    marginPreset = MarginPreset.NORMAL,
                    themePreset = DocumentThemePreset.MODERN_TEAL
                )
                val teal = 0xFF00695CL
                val tealSoft = 0xFFE0F2F1L
                listOf(
                    ParagraphBlock(
                        runs = listOf(TextRun("Notas de Reunión — Planificación Semanal", h1.copy(textColorArgb = teal))),
                        styleType = ParagraphStyleType.HEADING_1,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Seguimiento de hitos, decisiones del equipo y próximos entregables", sub)),
                        styleType = ParagraphStyleType.SUBTITLE,
                        spaceAfterDp = 10f
                    ),
                    TableBlock(
                        caption = "Información de la Sesión",
                        rows = listOf(
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Fecha y Hora", isBold = true, backgroundColorArgb = tealSoft, alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Lunes · 10:00 – 11:00 h", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Moderador", isBold = true, backgroundColorArgb = tealSoft, alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Carlos Méndez", alignment = TextAlignment.LEFT)
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Asistentes", isBold = true, backgroundColorArgb = tealSoft, alignment = TextAlignment.LEFT),
                                    TableCellModel(
                                        id = "mn-att",
                                        text = "Ana Ruiz, Carlos Méndez, Sofía Torres, Diego Pardo",
                                        colSpan = 3,
                                        alignment = TextAlignment.LEFT
                                    ),
                                    TableCellModel(id = "mn-att-c1", text = "", mergedIntoCellId = "mn-att"),
                                    TableCellModel(id = "mn-att-c2", text = "", mergedIntoCellId = "mn-att")
                                )
                            )
                        ),
                        borders = TableBorders(style = TableBorderStyle.ALL_GRID, colorArgb = teal),
                        columnWeights = listOf(0.85f, 1.15f, 0.85f, 1.15f)
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Agenda y Puntos Tratados", h2.copy(textColorArgb = teal))),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceBeforeDp = 12f,
                        spaceAfterDp = 6f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Revisión del progreso del sprint actual y métricas de estabilidad.", body)),
                        listType = ListStyleType.NUMBERED
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Priorización de plantillas de documentos y dictado por voz.", body)),
                        listType = ListStyleType.NUMBERED
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Definición de fecha de lanzamiento beta interna.", body)),
                        listType = ListStyleType.NUMBERED,
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Decisión clave: Se aprueba congelar cambios de alcance el jueves a las 17:00 para iniciar QA completo.", quote)),
                        styleType = ParagraphStyleType.QUOTE,
                        spaceAfterDp = 10f
                    ),
                    TableBlock(
                        caption = "Matriz de Compromisos y Acciones",
                        rows = listOf(
                            TableRowModel(
                                isHeaderRow = true,
                                cells = listOf(
                                    TableCellModel(text = "Acción", isBold = true, backgroundColorArgb = tealSoft, alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Responsable", isBold = true, backgroundColorArgb = tealSoft),
                                    TableCellModel(text = "Fecha límite", isBold = true, backgroundColorArgb = tealSoft),
                                    TableCellModel(text = "Estado", isBold = true, backgroundColorArgb = tealSoft)
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Validar pruebas en dispositivos móviles", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Ana Ruiz"),
                                    TableCellModel(text = "Miércoles"),
                                    TableCellModel(text = "En curso", textColorArgb = teal)
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Enviar guía de notas de versión", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "Diego Pardo"),
                                    TableCellModel(text = "Viernes"),
                                    TableCellModel(text = "Pendiente")
                                )
                            )
                        ),
                        borders = TableBorders(style = TableBorderStyle.ALL_GRID, colorArgb = teal),
                        columnWeights = listOf(1.6f, 0.9f, 0.8f, 0.7f),
                        bandedRows = true
                    )
                )
            }

            TemplatePreviewStyle.ACADEMIC_PAPER -> {
                customPageSetup = PageSetup(
                    marginPreset = MarginPreset.NORMAL,
                    themePreset = DocumentThemePreset.ACADEMIC_SERIF
                )
                val serif = DocumentFonts.MERRIWEATHER
                val burgundy = 0xFF7B1F32L
                val aTitle = h1.copy(fontFamily = serif, fontSizePt = 18f, textColorArgb = 0xFF1A1C20L)
                val aH2 = h2.copy(fontFamily = serif, fontSizePt = 13.5f, textColorArgb = burgundy)
                val aSub = sub.copy(fontFamily = serif, fontSizePt = 11f)
                val aBody = body.copy(fontFamily = serif, fontSizePt = 11.5f)
                val aQuote = quote.copy(fontFamily = serif, fontSizePt = 11f)
                listOf(
                    ParagraphBlock(
                        runs = listOf(TextRun("Impacto de las Interfaces Móviles Adaptativas en la Productividad Académica", aTitle)),
                        styleType = ParagraphStyleType.HEADING_1,
                        alignment = TextAlignment.CENTER,
                        lineSpacing = 1.3f,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("María Fernanda López¹ · Dr. Javier Castillo²\n¹Facultad de Ingeniería de Sistemas · Universidad Nacional", aSub)),
                        styleType = ParagraphStyleType.SUBTITLE,
                        alignment = TextAlignment.CENTER,
                        lineSpacing = 1.3f,
                        spaceAfterDp = 12f
                    ),
                    DividerBlock(),
                    ParagraphBlock(
                        runs = listOf(TextRun("Resumen", aH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        alignment = TextAlignment.CENTER,
                        spaceBeforeDp = 8f,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Este artículo analiza cómo la integración de herramientas tipográficas avanzadas, navegación estructurada y entrada multimodal en dispositivos móviles influye en la calidad y velocidad de redacción universitaria. Palabras clave: ", aQuote),
                            TextRun("edición móvil, tipografía digital, ergonomía cognitiva.", aQuote.copy(isBold = true))
                        ),
                        styleType = ParagraphStyleType.QUOTE,
                        alignment = TextAlignment.JUSTIFY,
                        lineSpacing = 1.4f,
                        spaceAfterDp = 12f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("1. Introducción", aH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceAfterDp = 4f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("La transición hacia entornos de escritura portátiles plantea nuevos desafíos en la estructuración de textos extensos. Diversos estudios recientes señalan que la claridad visual del documento y la disponibilidad de reglas de diseño consistentes reducen significativamente la carga cognitiva durante la redacción científica (Castillo & Gómez, 2025).", aBody)
                        ),
                        alignment = TextAlignment.JUSTIFY,
                        lineSpacing = 1.5f,
                        firstLineIndentDp = 22f,
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("2. Metodología y Resultados", aH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceAfterDp = 6f
                    ),
                    TableBlock(
                        caption = "Tabla 1. Comparativa de desempeño por grupo experimental",
                        rows = listOf(
                            TableRowModel(
                                isHeaderRow = true,
                                cells = listOf(
                                    TableCellModel(text = "Grupo", isBold = true, backgroundColorArgb = headerBg, alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "n", isBold = true, backgroundColorArgb = headerBg),
                                    TableCellModel(text = "Palabras / min", isBold = true, backgroundColorArgb = headerBg),
                                    TableCellModel(text = "Precisión (%)", isBold = true, backgroundColorArgb = headerBg)
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Control (Editor básico)", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "45"),
                                    TableCellModel(text = "31.4"),
                                    TableCellModel(text = "91.2%")
                                )
                            ),
                            TableRowModel(
                                cells = listOf(
                                    TableCellModel(text = "Experimental (Plantillas + Voz)", alignment = TextAlignment.LEFT),
                                    TableCellModel(text = "45"),
                                    TableCellModel(text = "48.7", isBold = true),
                                    TableCellModel(text = "96.8%", isBold = true)
                                )
                            )
                        ),
                        borders = TableBorders(style = TableBorderStyle.HORIZONTAL_ONLY, colorArgb = 0xFF1A1C20L),
                        columnWeights = listOf(1.8f, 0.45f, 0.9f, 0.85f)
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("3. Referencias", aH2)),
                        styleType = ParagraphStyleType.HEADING_2,
                        spaceBeforeDp = 12f,
                        spaceAfterDp = 6f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Castillo, J., & Gómez, L. (2025). ", aBody),
                            TextRun("Diseño de procesadores de texto responsivos en educación superior. ", aBody.copy(isItalic = true)),
                            TextRun("Revista Iberoamericana de Informática Educativa, 18(2), 45–62.", aBody)
                        ),
                        lineSpacing = 1.5f,
                        leftIndentDp = 18f,
                        firstLineIndentDp = -18f,
                        spaceAfterDp = 6f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("López, M. F. (2026). ", aBody),
                            TextRun("Flujos multimodales de dictado y edición académica. ", aBody.copy(isItalic = true)),
                            TextRun("Editorial Universitaria.", aBody)
                        ),
                        lineSpacing = 1.5f,
                        leftIndentDp = 18f,
                        firstLineIndentDp = -18f,
                        spaceAfterDp = 6f
                    )
                )
            }

            TemplatePreviewStyle.RESEARCH_REPORT -> listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("Información del Proyecto", h1)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceAfterDp = 8f
                ),
                ParagraphBlock(
                    runs = listOf(
                        TextRun("Este documento describe el alcance, metodología y resultados clave de la investigación aplicada.", body)
                    ),
                    spaceAfterDp = 12f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Objetivos Principales:", h2)),
                    styleType = ParagraphStyleType.HEADING_2,
                    spaceAfterDp = 6f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Evaluar tendencias actuales del mercado local.", body)),
                    listType = ListStyleType.BULLET
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Definir indicadores medibles por trimestre.", body)),
                    listType = ListStyleType.BULLET,
                    spaceAfterDp = 12f
                ),
                TableBlock(
                    caption = "Resultados Trimestrales",
                    rows = listOf(
                        TableRowModel(
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(text = "Q1", isBold = true, backgroundColorArgb = headerBg),
                                TableCellModel(text = "Q2", isBold = true, backgroundColorArgb = headerBg),
                                TableCellModel(text = "Q3", isBold = true, backgroundColorArgb = headerBg)
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Ene-Mar"),
                                TableCellModel(text = "Abr-Jun"),
                                TableCellModel(text = "Jul-Sep")
                            )
                        )
                    ),
                    borders = TableBorders(style = TableBorderStyle.ALL_GRID, colorArgb = 0xFF3E4551L)
                )
            )

            TemplatePreviewStyle.EXECUTIVE_KPI -> listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("Informe Ejecutivo Trimestral", h1)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Dirección General · Indicadores Clave de Desempeño", sub)),
                    styleType = ParagraphStyleType.SUBTITLE,
                    spaceAfterDp = 12f
                ),
                ParagraphBlock(
                    runs = listOf(
                        TextRun("Resumen consolidado de cumplimiento operativo y financiero correspondiente al periodo vigente.", body)
                    ),
                    spaceAfterDp = 12f
                ),
                TableBlock(
                    caption = "Tablero de Indicadores (KPI)",
                    rows = listOf(
                        TableRowModel(
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(id = "ek-0", text = "Unidad", isBold = true, backgroundColorArgb = headerBg),
                                TableCellModel(
                                    id = "ek-1",
                                    text = "Desempeño 2026",
                                    isBold = true,
                                    colSpan = 2,
                                    backgroundColorArgb = accentTint,
                                    textColorArgb = 0xFF1F497DL
                                ),
                                TableCellModel(id = "ek-2", text = "", mergedIntoCellId = "ek-1")
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Producto", isBold = true),
                                TableCellModel(text = "96%"),
                                TableCellModel(text = "Óptimo", textColorArgb = 0xFF2E7D32L)
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Crecimiento", isBold = true),
                                TableCellModel(text = "+24%"),
                                TableCellModel(text = "En meta", textColorArgb = 0xFF1F497DL)
                            )
                        )
                    ),
                    borders = TableBorders(style = TableBorderStyle.ALL_GRID, colorArgb = 0xFF1F497DL),
                    bandedRows = true
                )
            )

            TemplatePreviewStyle.COVER_LETTER -> {
                customPageSetup = PageSetup(
                    marginPreset = MarginPreset.NORMAL,
                    themePreset = DocumentThemePreset.OFFICE_CLASSIC
                )
                listOf(
                    ParagraphBlock(
                        runs = listOf(TextRun("Elena Morales Vega", h1.copy(fontSizePt = 18f, textColorArgb = 0xFF3949ABL))),
                        styleType = ParagraphStyleType.HEADING_1,
                        spaceAfterDp = 2f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Madrid, España · elena.morales@correo.com · linkedin.com/in/elenamorales", sub)),
                        styleType = ParagraphStyleType.SUBTITLE,
                        spaceAfterDp = 12f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("28 de diciembre de 2026", body.copy(textColorArgb = 0xFF535D6BL))),
                        alignment = TextAlignment.RIGHT,
                        spaceAfterDp = 12f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Estimado equipo de Selección:", body.copy(isBold = true))),
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Me dirijo a ustedes con gran entusiasmo para presentar mi candidatura al puesto de Arquitecta de Software Móvil. Sigo de cerca la evolución de sus herramientas de productividad y admiro el enfoque en rendimiento y diseño limpio.", body)
                        ),
                        lineSpacing = 1.3f,
                        spaceAfterDp = 10f
                    ),
                    ParagraphBlock(
                        runs = listOf(
                            TextRun("Durante los últimos años he liderado la migración de aplicaciones críticas a arquitecturas modulares en Kotlin, logrando mejoras medibles en fluidez, mantenibilidad y satisfacción de usuarios finales.", body)
                        ),
                        lineSpacing = 1.3f,
                        spaceAfterDp = 14f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Atentamente,", body)),
                        spaceAfterDp = 18f
                    ),
                    ParagraphBlock(
                        runs = listOf(TextRun("Elena Morales Vega", body.copy(isBold = true, textColorArgb = 0xFF3949ABL)))
                    )
                )
            }

            TemplatePreviewStyle.BUDGET_INVOICE -> listOf(
                ParagraphBlock(
                    runs = listOf(TextRun("Presupuesto de Proyecto", h1)),
                    styleType = ParagraphStyleType.HEADING_1,
                    spaceAfterDp = 4f
                ),
                ParagraphBlock(
                    runs = listOf(TextRun("Desglose estimado de partidas y costes por fase", sub)),
                    styleType = ParagraphStyleType.SUBTITLE,
                    spaceAfterDp = 12f
                ),
                TableBlock(
                    caption = "Resumen Financiero",
                    rows = listOf(
                        TableRowModel(
                            isHeaderRow = true,
                            cells = listOf(
                                TableCellModel(text = "Concepto", isBold = true, backgroundColorArgb = accentTint, alignment = TextAlignment.LEFT),
                                TableCellModel(text = "Horas", isBold = true, backgroundColorArgb = accentTint),
                                TableCellModel(text = "Importe", isBold = true, backgroundColorArgb = accentTint)
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Diseño UX/UI", alignment = TextAlignment.LEFT),
                                TableCellModel(text = "40 h"),
                                TableCellModel(text = "2.400 €")
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(text = "Desarrollo Móvil", alignment = TextAlignment.LEFT),
                                TableCellModel(text = "85 h"),
                                TableCellModel(text = "5.950 €")
                            )
                        ),
                        TableRowModel(
                            cells = listOf(
                                TableCellModel(
                                    id = "bf-tot-label",
                                    text = "Total Estimado",
                                    isBold = true,
                                    colSpan = 2,
                                    alignment = TextAlignment.RIGHT,
                                    backgroundColorArgb = headerBg
                                ),
                                TableCellModel(id = "bf-tot-cont", text = "", mergedIntoCellId = "bf-tot-label"),
                                TableCellModel(
                                    text = "8.350 €",
                                    isBold = true,
                                    textColorArgb = 0xFF1F497DL,
                                    backgroundColorArgb = headerBg
                                )
                            )
                        )
                    ),
                    borders = TableBorders(
                        style = TableBorderStyle.ALL_GRID,
                        lineType = TableBorderLineType.SOLID,
                        widthDp = 1f,
                        colorArgb = 0xFF37474FL
                    ),
                    columnWeights = listOf(1.6f, 0.7f, 0.9f),
                    bandedRows = true
                )
            )
        }

        return DocumentModel(
            id = UUID.randomUUID().toString(),
            title = fileName,
            language = "Español (España)",
            pageSetup = customPageSetup,
            blocks = blocks,
            createdAt = now,
            updatedAt = now
        )
    }
}
