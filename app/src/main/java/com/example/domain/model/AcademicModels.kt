package com.example.domain.model

import java.util.UUID

enum class AcademicFormatStyle(
    val labelEs: String,
    val shortLabelEs: String,
    val descriptionEs: String
) {
    NONE(
        labelEs = "Estándar",
        shortLabelEs = "Estándar",
        descriptionEs = "Documento libre sin normas académicas automáticas"
    ),
    APA_7(
        labelEs = "APA 7.ª edición",
        shortLabelEs = "APA 7",
        descriptionEs = "Carátula de estudiante, márgenes 2,54 cm, interlineado doble, citas autor-año y referencias alfabéticas con sangría francesa"
    ),
    VANCOUVER(
        labelEs = "Vancouver",
        shortLabelEs = "Vancouver",
        descriptionEs = "Citas numéricas según orden de aparición, mismo número al repetir fuente y referencias numeradas automáticamente"
    )
}

enum class PageNumberPosition(val labelEs: String) {
    TOP_RIGHT("Superior derecha"),
    BOTTOM_RIGHT("Inferior derecha")
}

enum class AcademicSourceType(
    val labelEs: String,
    val shortLabelEs: String
) {
    BOOK("Libro", "Libro"),
    ARTICLE("Artículo de revista", "Artículo"),
    WEB_PAGE("Página web", "Web"),
    THESIS("Tesis", "Tesis")
}

data class AcademicSource(
    val id: String = UUID.randomUUID().toString(),
    val type: AcademicSourceType = AcademicSourceType.BOOK,
    /**
     * One author per line or separated by ';' in format "Apellido, Nombre" (e.g., "García, María; López, Juan").
     */
    val authors: String = "",
    val year: String = "",
    val title: String = "",
    /** Publisher (Libro), Journal Name (Artículo), Site Name (Página web), or Institution/University (Tesis). */
    val containerOrPublisher: String = "",
    /** Optional edition (Libro), volume/issue (Artículo), or degree type e.g. "Tesis de licenciatura" (Tesis). */
    val volumeOrEdition: String = "",
    /** Optional issue number (Artículo) or city (Libro/Tesis). */
    val issueOrCity: String = "",
    /** Optional page range (e.g., "45-62"). */
    val pages: String = "",
    /** Optional DOI or URL. */
    val urlOrDoi: String = "",
    /** Optional access date for Web/Vancouver (e.g., "15 de marzo de 2025"). */
    val accessDate: String = ""
)

data class ApaCoverPageData(
    val paperTitle: String = "",
    val studentName: String = "",
    val institution: String = "",
    val course: String = "",
    val instructor: String = "",
    val date: String = ""
)

data class AcademicDocumentConfig(
    val style: AcademicFormatStyle = AcademicFormatStyle.NONE,
    val coverPage: ApaCoverPageData = ApaCoverPageData(),
    val includeCoverPage: Boolean = false,
    val sources: List<AcademicSource> = emptyList()
)
