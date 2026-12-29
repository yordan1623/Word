package com.example.domain.engine

import com.example.domain.model.PeruvianFormFieldKeys
import com.example.domain.model.PeruvianFormInput
import com.example.domain.model.PeruvianFormType
import com.example.domain.model.PeruvianFormValidationResult

/**
 * Pure domain validator for Peruvian administrative & CV forms (Trámites).
 * Enforces mandatory fields per step and strict 8-digit numeric DNI validation offline.
 */
object PeruvianFormValidator {

    private val DNI_REGEX = Regex("^\\d{8}$")

    fun isValidDni(raw: String): Boolean = DNI_REGEX.matches(raw.trim())

    fun validateDniField(raw: String, fieldLabel: String = "El DNI"): String? {
        val cleaned = raw.trim()
        return when {
            cleaned.isEmpty() -> "$fieldLabel es obligatorio."
            !cleaned.all { it.isDigit() } -> "$fieldLabel debe contener solo números."
            cleaned.length != 8 -> "$fieldLabel debe tener exactamente 8 dígitos."
            else -> null
        }
    }

    /**
     * Validates a specific wizard step (0, 1, or 2) for the chosen form type.
     */
    fun validateStep(input: PeruvianFormInput, stepIndex: Int): PeruvianFormValidationResult {
        val errors = linkedMapOf<String, String>()
        when (stepIndex) {
            0 -> validateStepOne(input, errors)
            1 -> validateStepTwo(input, errors)
            2 -> validateStepThree(input, errors)
        }
        return PeruvianFormValidationResult(errors)
    }

    /**
     * Validates all required fields across all 3 steps before generating the editable document.
     */
    fun validateAll(input: PeruvianFormInput): PeruvianFormValidationResult {
        val errors = linkedMapOf<String, String>()
        validateStepOne(input, errors)
        validateStepTwo(input, errors)
        validateStepThree(input, errors)
        return PeruvianFormValidationResult(errors)
    }

    private fun validateStepOne(input: PeruvianFormInput, errors: MutableMap<String, String>) {
        if (input.fullName.trim().isEmpty()) {
            errors[PeruvianFormFieldKeys.FULL_NAME] = "Ingresa tus nombres y apellidos completos."
        }
        validateDniField(input.dni)?.let { errors[PeruvianFormFieldKeys.DNI] = it }
        if (input.address.trim().isEmpty()) {
            errors[PeruvianFormFieldKeys.ADDRESS] = "Ingresa tu domicilio actual."
        }
        if (input.formType == PeruvianFormType.CURRICULUM) {
            if (input.city.trim().isEmpty()) {
                errors[PeruvianFormFieldKeys.CITY] = "Ingresa tu ciudad."
            }
            if (input.phone.trim().isEmpty()) {
                errors[PeruvianFormFieldKeys.PHONE] = "Ingresa un teléfono de contacto."
            }
            if (input.email.trim().isEmpty()) {
                errors[PeruvianFormFieldKeys.EMAIL] = "Ingresa un correo electrónico."
            }
        }
    }

    private fun validateStepTwo(input: PeruvianFormInput, errors: MutableMap<String, String>) {
        when (input.formType) {
            PeruvianFormType.SOLICITUD -> {
                if (input.recipientNameOrRole.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.RECIPIENT] = "Indica el destinatario o cargo."
                }
                if (input.entityName.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.ENTITY] = "Indica la entidad o institución."
                }
                if (input.subjectOrSumilla.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.SUBJECT] = "Ingresa la sumilla o asunto de la solicitud."
                }
            }
            PeruvianFormType.CARTA_PODER -> {
                if (input.proxyFullName.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.PROXY_FULL_NAME] = "Ingresa los nombres y apellidos del apoderado."
                }
                validateDniField(input.proxyDni, "El DNI del apoderado")?.let {
                    errors[PeruvianFormFieldKeys.PROXY_DNI] = it
                }
                if (
                    isValidDni(input.dni) &&
                    isValidDni(input.proxyDni) &&
                    input.dni.trim() == input.proxyDni.trim()
                ) {
                    errors[PeruvianFormFieldKeys.PROXY_DNI] = "El DNI del apoderado no puede ser igual al del poderdante."
                }
            }
            PeruvianFormType.DECLARACION_JURADA -> {
                if (input.entityName.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.ENTITY] = "Indica el destinatario o entidad."
                }
                if (input.subjectOrSumilla.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.SUBJECT] = "Indica el asunto o motivo de la declaración."
                }
                if (input.reasonOrBody.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.REASON_BODY] = "Describe lo que declaras bajo juramento."
                }
            }
            PeruvianFormType.CURRICULUM -> {
                if (input.professionalProfile.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.PROFILE] = "Agrega un breve perfil u objetivo profesional."
                }
                if (input.education.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.EDUCATION] = "Ingresa tu formación académica."
                }
            }
        }
    }

    private fun validateStepThree(input: PeruvianFormInput, errors: MutableMap<String, String>) {
        when (input.formType) {
            PeruvianFormType.SOLICITUD -> {
                if (input.reasonOrBody.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.REASON_BODY] = "Describe el motivo o pedido de la solicitud."
                }
                if (input.city.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.CITY] = "Ingresa la ciudad."
                }
                if (input.dateText.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.DATE] = "Ingresa la fecha."
                }
            }
            PeruvianFormType.CARTA_PODER -> {
                if (input.entityName.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.ENTITY] = "Indica el destinatario o entidad donde se presentará."
                }
                if (input.reasonOrBody.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.REASON_BODY] = "Indica el trámite o motivo del poder."
                }
                if (input.city.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.CITY] = "Ingresa la ciudad."
                }
                if (input.dateText.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.DATE] = "Ingresa la fecha."
                }
            }
            PeruvianFormType.DECLARACION_JURADA -> {
                if (input.city.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.CITY] = "Ingresa la ciudad."
                }
                if (input.dateText.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.DATE] = "Ingresa la fecha."
                }
            }
            PeruvianFormType.CURRICULUM -> {
                if (input.workExperience.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.EXPERIENCE] = "Ingresa tu experiencia laboral o prácticas."
                }
                if (input.dateText.trim().isEmpty()) {
                    errors[PeruvianFormFieldKeys.DATE] = "Ingresa la fecha de actualización."
                }
            }
        }
    }
}
