package com.example.presentation.tramites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.engine.PeruvianDocumentGenerator
import com.example.domain.engine.PeruvianFormValidator
import com.example.domain.model.PERUVIAN_FORM_NOTICE
import com.example.domain.model.PeruvianFormFieldKeys
import com.example.domain.model.PeruvianFormInput
import com.example.domain.model.PeruvianFormType
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonIconDefault
import com.example.ui.theme.RibbonIconMuted
import com.example.ui.theme.WordBluePrimary

@Composable
fun PeruvianFormsSection(
    columns: Int,
    onSelectForm: (PeruvianFormType) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceIn(1, 2)),
        modifier = modifier
            .fillMaxSize()
            .testTag("tramites_section_grid"),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(columns.coerceIn(1, 2)) }) {
            PeruvianNoticeBanner()
        }

        item(span = { GridItemSpan(columns.coerceIn(1, 2)) }) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Formatos peruanos sin internet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = RibbonIconDefault
                )
                Text(
                    text = "Completa el formulario paso a paso para generar un documento editable con espacio para firma, exportable a Word (.docx) y PDF.",
                    fontSize = 12.5.sp,
                    color = RibbonIconMuted
                )
            }
        }

        items(PeruvianFormType.entries, key = { it.name }) { formType ->
            PeruvianFormCard(
                formType = formType,
                onClick = { onSelectForm(formType) }
            )
        }
    }
}

@Composable
fun PeruvianNoticeBanner(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tramites_notice_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = "Aviso importante",
                tint = Color(0xFFB45309),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = PERUVIAN_FORM_NOTICE,
                color = Color(0xFF92400E),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PeruvianFormCard(
    formType: PeruvianFormType,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (formType) {
        PeruvianFormType.SOLICITUD -> Icons.AutoMirrored.Filled.Assignment
        PeruvianFormType.CARTA_PODER -> Icons.Filled.Gavel
        PeruvianFormType.DECLARACION_JURADA -> Icons.Filled.VerifiedUser
        PeruvianFormType.CURRICULUM -> Icons.Filled.Badge
    }
    val accent = when (formType) {
        PeruvianFormType.SOLICITUD -> Color(0xFF1F497D)
        PeruvianFormType.CARTA_PODER -> Color(0xFF7C3AED)
        PeruvianFormType.DECLARACION_JURADA -> Color(0xFF0F766E)
        PeruvianFormType.CURRICULUM -> Color(0xFFB45309)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("tramite_card_${formType.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = formType.titleEs,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formType.titleEs,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = RibbonIconDefault
                    )
                    Text(
                        text = "3 pasos · Validación DNI · Word y PDF",
                        fontSize = 11.sp,
                        color = accent,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Text(
                text = formType.subtitleEs,
                fontSize = 12.sp,
                color = RibbonIconMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Crear formato",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PeruvianFormWizardDialog(
    formType: PeruvianFormType,
    onGenerateDocument: (PeruvianFormInput) -> Unit,
    onDismiss: () -> Unit
) {
    var step by remember(formType) { mutableIntStateOf(1) }
    var input by remember(formType) {
        mutableStateOf(
            PeruvianFormInput(
                formType = formType,
                city = "Lima",
                dateText = PeruvianDocumentGenerator.defaultTodaySpanish()
            )
        )
    }
    var fieldErrors by remember(formType) { mutableStateOf<Map<String, String>>(emptyMap()) }

    val stepTitles = remember(formType) {
        when (formType) {
            PeruvianFormType.SOLICITUD -> listOf("Datos del solicitante", "Destinatario y motivo", "Lugar y fecha")
            PeruvianFormType.CARTA_PODER -> listOf("Datos del poderdante", "Apoderado y facultades", "Lugar y fecha")
            PeruvianFormType.DECLARACION_JURADA -> listOf("Datos del declarante", "Contenido declarado", "Lugar y fecha")
            PeruvianFormType.CURRICULUM -> listOf("Datos personales", "Perfil y formación", "Experiencia y cierre")
        }
    }

    BackHandler(enabled = true) {
        if (step > 1) {
            step -= 1
            fieldErrors = emptyMap()
        } else {
            onDismiss()
        }
    }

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
                .testTag("peruvian_wizard_dialog")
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
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = formType.titleEs,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Paso $step de 3 · ${stepTitles[step - 1]}",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("wizard_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cerrar formulario",
                            tint = Color.White
                        )
                    }
                }

                // Visual 3-Step Progress Indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF3F6FA))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    stepTitles.forEachIndexed { idx, label ->
                        val stepNumber = idx + 1
                        val isActive = step == stepNumber
                        val isCompleted = step > stepNumber
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isCompleted -> Color(0xFF15803D)
                                            isActive -> WordBluePrimary
                                            else -> Color(0xFFD1D5DB)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isCompleted) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Paso completado",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text(
                                        text = "$stepNumber",
                                        color = if (isActive) Color.White else Color(0xFF4B5563),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) WordBluePrimary else RibbonIconMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = RibbonBorder)

                // Scrollable Form Fields
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PeruvianNoticeBanner()

                    when (step) {
                        1 -> WizardStepOneFields(
                            input = input,
                            errors = fieldErrors,
                            onUpdate = { updated, clearedKey ->
                                input = updated
                                if (clearedKey != null) {
                                    fieldErrors = fieldErrors - clearedKey
                                }
                            }
                        )

                        2 -> WizardStepTwoFields(
                            input = input,
                            errors = fieldErrors,
                            onUpdate = { updated, clearedKey ->
                                input = updated
                                if (clearedKey != null) {
                                    fieldErrors = fieldErrors - clearedKey
                                }
                            }
                        )

                        3 -> WizardStepThreeFields(
                            input = input,
                            errors = fieldErrors,
                            onUpdate = { updated, clearedKey ->
                                input = updated
                                if (clearedKey != null) {
                                    fieldErrors = fieldErrors - clearedKey
                                }
                            }
                        )
                    }
                }

                HorizontalDivider(color = RibbonBorder)

                // Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 1) {
                        OutlinedButton(
                            onClick = {
                                step -= 1
                                fieldErrors = emptyMap()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wizard_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Anterior")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wizard_cancel_button")
                        ) {
                            Text("Cancelar")
                        }
                    }

                    if (step < 3) {
                        Button(
                            onClick = {
                                val validation = PeruvianFormValidator.validateStep(input, step)
                                if (validation.isValid) {
                                    fieldErrors = emptyMap()
                                    step += 1
                                } else {
                                    fieldErrors = validation.fieldErrors
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wizard_next_button")
                        ) {
                            Text("Siguiente")
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                val validation = PeruvianFormValidator.validateAll(input)
                                if (validation.isValid) {
                                    fieldErrors = emptyMap()
                                    onGenerateDocument(input)
                                } else {
                                    fieldErrors = validation.fieldErrors
                                    // Jump back to the first step that contains an error
                                    step = when {
                                        PeruvianFormValidator.validateStep(input, 1).isValid.not() -> 1
                                        PeruvianFormValidator.validateStep(input, 2).isValid.not() -> 2
                                        else -> 3
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("wizard_generate_button")
                        ) {
                            Text("Generar documento")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardStepOneFields(
    input: PeruvianFormInput,
    errors: Map<String, String>,
    onUpdate: (PeruvianFormInput, String?) -> Unit
) {
    ValidatedField(
        value = input.fullName,
        onValueChange = { onUpdate(input.copy(fullName = it), PeruvianFormFieldKeys.FULL_NAME) },
        label = "Nombres y apellidos completos *",
        placeholder = "Ej.: María Elena Quispe Torres",
        error = errors[PeruvianFormFieldKeys.FULL_NAME],
        testTag = "wizard_field_full_name"
    )
    DniField(
        value = input.dni,
        onValueChange = { onUpdate(input.copy(dni = it), PeruvianFormFieldKeys.DNI) },
        label = "Número de DNI (8 dígitos) *",
        error = errors[PeruvianFormFieldKeys.DNI],
        testTag = "wizard_field_dni"
    )
    ValidatedField(
        value = input.address,
        onValueChange = { onUpdate(input.copy(address = it), PeruvianFormFieldKeys.ADDRESS) },
        label = "Domicilio actual *",
        placeholder = "Ej.: Av. Arequipa 1240, Lince, Lima",
        error = errors[PeruvianFormFieldKeys.ADDRESS],
        testTag = "wizard_field_address"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ValidatedField(
            value = input.phone,
            onValueChange = { onUpdate(input.copy(phone = it), PeruvianFormFieldKeys.PHONE) },
            label = if (input.formType == PeruvianFormType.CURRICULUM) "Teléfono *" else "Teléfono (opcional)",
            placeholder = "999 888 777",
            error = errors[PeruvianFormFieldKeys.PHONE],
            keyboardType = KeyboardType.Phone,
            testTag = "wizard_field_phone",
            modifier = Modifier.weight(1f)
        )
        ValidatedField(
            value = input.email,
            onValueChange = { onUpdate(input.copy(email = it), PeruvianFormFieldKeys.EMAIL) },
            label = if (input.formType == PeruvianFormType.CURRICULUM) "Correo *" else "Correo (opcional)",
            placeholder = "correo@ejemplo.pe",
            error = errors[PeruvianFormFieldKeys.EMAIL],
            keyboardType = KeyboardType.Email,
            testTag = "wizard_field_email",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun WizardStepTwoFields(
    input: PeruvianFormInput,
    errors: Map<String, String>,
    onUpdate: (PeruvianFormInput, String?) -> Unit
) {
    when (input.formType) {
        PeruvianFormType.SOLICITUD -> {
            ValidatedField(
                value = input.recipientNameOrRole,
                onValueChange = { onUpdate(input.copy(recipientNameOrRole = it), PeruvianFormFieldKeys.RECIPIENT) },
                label = "Destinatario / Autoridad *",
                placeholder = "Ej.: Director de la Oficina de Trámite Documentario",
                error = errors[PeruvianFormFieldKeys.RECIPIENT],
                testTag = "wizard_field_recipient_name"
            )
            ValidatedField(
                value = input.entityName,
                onValueChange = { onUpdate(input.copy(entityName = it), PeruvianFormFieldKeys.ENTITY) },
                label = "Entidad o institución *",
                placeholder = "Ej.: Municipalidad / Universidad / Empresa",
                error = errors[PeruvianFormFieldKeys.ENTITY],
                testTag = "wizard_field_recipient_entity"
            )
            ValidatedField(
                value = input.subjectOrSumilla,
                onValueChange = { onUpdate(input.copy(subjectOrSumilla = it), PeruvianFormFieldKeys.SUBJECT) },
                label = "Sumilla / Asunto *",
                placeholder = "Ej.: Solicito constancia de estudios",
                error = errors[PeruvianFormFieldKeys.SUBJECT],
                testTag = "wizard_field_subject"
            )
        }

        PeruvianFormType.CARTA_PODER -> {
            ValidatedField(
                value = input.proxyFullName,
                onValueChange = { onUpdate(input.copy(proxyFullName = it), PeruvianFormFieldKeys.PROXY_FULL_NAME) },
                label = "Nombres y apellidos del apoderado *",
                placeholder = "Ej.: Carlos Alberto Rojas Díaz",
                error = errors[PeruvianFormFieldKeys.PROXY_FULL_NAME],
                testTag = "wizard_field_proxy_name"
            )
            DniField(
                value = input.proxyDni,
                onValueChange = { onUpdate(input.copy(proxyDni = it), PeruvianFormFieldKeys.PROXY_DNI) },
                label = "DNI del apoderado (8 dígitos) *",
                error = errors[PeruvianFormFieldKeys.PROXY_DNI],
                testTag = "wizard_field_proxy_dni"
            )
            ValidatedField(
                value = input.entityName,
                onValueChange = { onUpdate(input.copy(entityName = it), PeruvianFormFieldKeys.ENTITY) },
                label = "Entidad donde se realiza el trámite *",
                placeholder = "Ej.: Banco / Institución educativa / Oficina administrativa",
                error = errors[PeruvianFormFieldKeys.ENTITY],
                testTag = "wizard_field_proxy_entity"
            )
            ValidatedField(
                value = input.proxyAddress,
                onValueChange = { onUpdate(input.copy(proxyAddress = it), null) },
                label = "Domicilio del apoderado (opcional)",
                placeholder = "Ej.: Jr. Los Álamos 120, Miraflores",
                testTag = "wizard_field_proxy_address"
            )
        }

        PeruvianFormType.DECLARACION_JURADA -> {
            ValidatedField(
                value = input.entityName,
                onValueChange = { onUpdate(input.copy(entityName = it), PeruvianFormFieldKeys.ENTITY) },
                label = "Entidad o destinatario (opcional)",
                placeholder = "Ej.: Oficina de Recursos Humanos",
                error = errors[PeruvianFormFieldKeys.ENTITY],
                testTag = "wizard_field_recipient_entity"
            )
            ValidatedField(
                value = input.subjectOrSumilla,
                onValueChange = { onUpdate(input.copy(subjectOrSumilla = it), PeruvianFormFieldKeys.SUBJECT) },
                label = "Asunto de la declaración *",
                placeholder = "Ej.: Declaración jurada de domicilio",
                error = errors[PeruvianFormFieldKeys.SUBJECT],
                testTag = "wizard_field_subject"
            )
        }

        PeruvianFormType.CURRICULUM -> {
            ValidatedField(
                value = input.professionalProfile,
                onValueChange = { onUpdate(input.copy(professionalProfile = it), PeruvianFormFieldKeys.PROFILE) },
                label = "Perfil profesional *",
                placeholder = "Resume tu especialidad, experiencia clave y objetivo laboral...",
                error = errors[PeruvianFormFieldKeys.PROFILE],
                minLines = 3,
                testTag = "wizard_field_profile"
            )
            ValidatedField(
                value = input.education,
                onValueChange = { onUpdate(input.copy(education = it), PeruvianFormFieldKeys.EDUCATION) },
                label = "Formación académica *",
                placeholder = "Una línea por grado o institución (Ej.: Bachiller en Ingeniería - UNMSM, 2023)",
                error = errors[PeruvianFormFieldKeys.EDUCATION],
                minLines = 3,
                testTag = "wizard_field_education"
            )
        }
    }
}

@Composable
private fun WizardStepThreeFields(
    input: PeruvianFormInput,
    errors: Map<String, String>,
    onUpdate: (PeruvianFormInput, String?) -> Unit
) {
    if (input.formType == PeruvianFormType.CURRICULUM) {
        ValidatedField(
            value = input.workExperience,
            onValueChange = { onUpdate(input.copy(workExperience = it), PeruvianFormFieldKeys.EXPERIENCE) },
            label = "Experiencia laboral *",
            placeholder = "Una línea por puesto (Ej.: Analista Administrativo - Empresa XYZ, 2022-2025)",
            error = errors[PeruvianFormFieldKeys.EXPERIENCE],
            minLines = 3,
            testTag = "wizard_field_experience"
        )
        ValidatedField(
            value = input.skillsAndLanguages,
            onValueChange = { onUpdate(input.copy(skillsAndLanguages = it), null) },
            label = "Habilidades e idiomas (opcional)",
            placeholder = "Ej.: Excel avanzado, atención al cliente, inglés intermedio",
            minLines = 2,
            testTag = "wizard_field_skills"
        )
    } else {
        val bodyLabel = when (input.formType) {
            PeruvianFormType.SOLICITUD -> "Motivo / Detalle del pedido *"
            PeruvianFormType.CARTA_PODER -> "Trámite o facultades que se otorgan *"
            PeruvianFormType.DECLARACION_JURADA -> "Hechos que declara bajo juramento *"
            PeruvianFormType.CURRICULUM -> "Detalle *"
        }
        ValidatedField(
            value = input.reasonOrBody,
            onValueChange = { onUpdate(input.copy(reasonOrBody = it), PeruvianFormFieldKeys.REASON_BODY) },
            label = bodyLabel,
            placeholder = "Describe claramente el motivo o alcance del trámite...",
            error = errors[PeruvianFormFieldKeys.REASON_BODY],
            minLines = 4,
            testTag = "wizard_field_reason"
        )
    }

    ValidatedField(
        value = input.city,
        onValueChange = { onUpdate(input.copy(city = it), PeruvianFormFieldKeys.CITY) },
        label = "Ciudad *",
        placeholder = "Ej.: Lima, Arequipa, Trujillo, Cusco",
        error = errors[PeruvianFormFieldKeys.CITY],
        testTag = "wizard_field_city"
    )
    ValidatedField(
        value = input.dateText,
        onValueChange = { onUpdate(input.copy(dateText = it), PeruvianFormFieldKeys.DATE) },
        label = "Fecha *",
        placeholder = "Ej.: 15 de mayo de 2025",
        error = errors[PeruvianFormFieldKeys.DATE],
        testTag = "wizard_field_date"
    )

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
                text = "Se incluirá automáticamente:",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = RibbonIconDefault
            )
            Text(
                text = "• Documento completamente editable en WordStudio\n• Bloque de firma con nombre completo y DNI\n• Listo para exportar a Word (.docx) y PDF sin internet",
                fontSize = 11.5.sp,
                color = RibbonIconMuted
            )
        }
    }
}

@Composable
private fun DniField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val digitsCount = value.filter { it.isDigit() }.length
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val filtered = raw.filter { it.isDigit() }.take(8)
            onValueChange(filtered)
        },
        label = { Text(label) },
        placeholder = { Text("Ej.: 45678912") },
        isError = error != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = error ?: "Debe contener exactamente 8 dígitos numéricos",
                    color = if (error != null) MaterialTheme.colorScheme.error else RibbonIconMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = "$digitsCount/8",
                    color = if (digitsCount == 8) Color(0xFF15803D) else RibbonIconMuted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun ValidatedField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    error: String? = null,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    testTag: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, fontSize = 12.5.sp) },
        isError = error != null,
        singleLine = minLines == 1,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        supportingText = if (error != null) {
            {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 11.sp
                )
            }
        } else null,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
