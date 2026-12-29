package com.example.domain.model

const val PERUVIAN_FORM_NOTICE = "Verifica los requisitos de la entidad antes de presentarlo"

enum class PeruvianFormType(
    val titleEs: String,
    val subtitleEs: String,
    val defaultFilePrefix: String,
    val accentArgb: Long
) {
    SOLICITUD(
        titleEs = "Solicitud",
        subtitleEs = "Pedido formal dirigido a una entidad o autoridad con sumilla y firma",
        defaultFilePrefix = "Solicitud",
        accentArgb = 0xFF1F497DL
    ),
    CARTA_PODER(
        titleEs = "Carta poder",
        subtitleEs = "Autorización simple para que un apoderado realice un trámite",
        defaultFilePrefix = "Carta_Poder",
        accentArgb = 0xFF0F6B5BL
    ),
    DECLARACION_JURADA(
        titleEs = "Declaración jurada",
        subtitleEs = "Manifestación escrita bajo juramento de datos o hechos personales",
        defaultFilePrefix = "Declaracion_Jurada",
        accentArgb = 0xFF8C2D3BL
    ),
    CURRICULUM(
        titleEs = "Currículum",
        subtitleEs = "Hoja de vida editable con datos personales, formación y experiencia",
        defaultFilePrefix = "Curriculum_Vitae",
        accentArgb = 0xFF3E4C63L
    )
}

data class PeruvianFormInput(
    val formType: PeruvianFormType,
    // Step 1 — Datos del titular / solicitante / poderdante / declarante
    val fullName: String = "",
    val dni: String = "",
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    // Step 2 — Destinatario / Apoderado / Perfil
    val recipientNameOrRole: String = "",
    val entityName: String = "",
    val subjectOrSumilla: String = "",
    val proxyFullName: String = "",
    val proxyDni: String = "",
    val proxyAddress: String = "",
    val professionalProfile: String = "",
    val education: String = "",
    // Step 3 — Motivo / Declaración / Experiencia / Lugar y fecha
    val reasonOrBody: String = "",
    val workExperience: String = "",
    val skillsAndLanguages: String = "",
    val city: String = "Lima",
    val dateText: String = ""
)

data class PeruvianFormValidationResult(
    val fieldErrors: Map<String, String> = emptyMap()
) {
    val isValid: Boolean
        get() = fieldErrors.isEmpty()

    fun errorFor(fieldKey: String): String? = fieldErrors[fieldKey]
}

object PeruvianFormFieldKeys {
    const val FULL_NAME = "fullName"
    const val DNI = "dni"
    const val ADDRESS = "address"
    const val PHONE = "phone"
    const val EMAIL = "email"
    const val RECIPIENT = "recipientNameOrRole"
    const val ENTITY = "entityName"
    const val SUBJECT = "subjectOrSumilla"
    const val PROXY_FULL_NAME = "proxyFullName"
    const val PROXY_DNI = "proxyDni"
    const val PROFILE = "professionalProfile"
    const val EDUCATION = "education"
    const val REASON_BODY = "reasonOrBody"
    const val EXPERIENCE = "workExperience"
    const val CITY = "city"
    const val DATE = "dateText"
}
