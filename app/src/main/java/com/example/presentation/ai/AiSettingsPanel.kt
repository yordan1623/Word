package com.example.presentation.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.AiProvider
import com.example.presentation.state.AiAssistantUiState
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiSettingsDialog(
    aiState: AiAssistantUiState,
    onValidateAndSave: (
        rawApiKey: String?,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        realtimeGrammarEnabled: Boolean
    ) -> Unit,
    onToggleRealtimeGrammar: (Boolean) -> Unit,
    onClearApiKey: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.ribbonSurface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp)
                .heightIn(max = 760.dp)
                .testTag("ai_settings_dialog")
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = stringResource(R.string.cd_ai_settings),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Ajustes de API de IA",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Configuración segura y cifrada localmente",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("ai_settings_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = Color.White
                        )
                    }
                }

                AiSettingsPanelContent(
                    aiState = aiState,
                    onValidateAndSave = onValidateAndSave,
                    onToggleRealtimeGrammar = onToggleRealtimeGrammar,
                    onClearApiKey = onClearApiKey,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                )
            }
        }
    }
}

/**
 * Exclusive AI API Settings Panel shared cleanly between the Start Screen sidebar
 * ("Ajustes IA") and the in-editor modal settings dialog.
 */
@Composable
fun AiSettingsPanelContent(
    aiState: AiAssistantUiState,
    onValidateAndSave: (
        rawApiKey: String?,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        realtimeGrammarEnabled: Boolean
    ) -> Unit,
    onToggleRealtimeGrammar: (Boolean) -> Unit,
    onClearApiKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val config = aiState.config

    var selectedProvider by rememberSaveable { mutableStateOf(config.provider) }
    var modelName by rememberSaveable { mutableStateOf(config.modelName) }
    var customEndpointUrl by rememberSaveable { mutableStateOf(config.customEndpointUrl) }
    // Keep plaintext key input only in transient composition memory (never persisted in SavedStateHandle!)
    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    // Clear plaintext field immediately once validation succeeds so it doesn't linger in UI memory
    LaunchedEffect(aiState.validationFeedback) {
        if (!aiState.validationFeedback.isNullOrBlank() && config.isAiActive) {
            apiKeyInput = ""
            showApiKey = false
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .testTag("ai_settings_panel"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Activation Status Card
        val isActive = config.isAiActive
        val statusBg = if (isActive) Color(0xFFECFDF5) else Color(0xFFFFFBEB)
        val statusBorder = if (isActive) Color(0xFF10B981) else Color(0xFFF59E0B)
        val statusInk = if (isActive) Color(0xFF065F46) else Color(0xFF92400E)

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = statusBg,
            border = BorderStroke(1.dp, statusBorder.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_status_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Filled.CheckCircle else Icons.Filled.Key,
                    contentDescription = null,
                    tint = statusBorder,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isActive) "Asistente IA activo y validado" else "Asistente IA inactivo",
                        color = statusInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (isActive) {
                        val validatedStr = config.validatedAtEpochMs?.let {
                            " · Validada ${dateFormat.format(Date(it))}"
                        }.orEmpty()
                        Text(
                            text = "${config.provider.labelEs} (${config.modelName}) · Clave ${config.maskedApiKey}$validatedStr",
                            color = statusInk.copy(alpha = 0.9f),
                            fontSize = 11.5.sp
                        )
                    } else {
                        Text(
                            text = "Introduce y valida tu propia clave de API para habilitar mejora de tono, reescritura inteligente y corrección gramatical en tiempo real.",
                            color = statusInk.copy(alpha = 0.9f),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }

        // 2. Provider Selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Proveedor de IA",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ribbonIconDefault
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = selectedProvider == provider
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) WordBluePrimary else palette.ribbonSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) WordBluePrimary else palette.ribbonBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                selectedProvider = provider
                                modelName = provider.defaultModel
                                if (!provider.requiresCustomUrl) {
                                    customEndpointUrl = ""
                                }
                            }
                            .testTag("ai_provider_${provider.name.lowercase()}")
                    ) {
                        Text(
                            text = provider.labelEs,
                            color = if (selected) Color.White else palette.ribbonIconDefault,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // 3. API Key Input (Masked + Visibility toggle)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Clave de API personal",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.ribbonIconDefault
            )
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = {
                    Text(
                        if (config.isKeyConfigured) {
                            "Nueva clave (deja vacío para conservar ${config.maskedApiKey})"
                        } else {
                            selectedProvider.keyPlaceholder
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { showApiKey = !showApiKey },
                        modifier = Modifier.testTag("ai_toggle_key_visibility")
                    ) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(R.string.cd_ai_toggle_key_visibility),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_api_key_input")
            )
        }

        // 4. Model & Optional Custom HTTPS Endpoint
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Modelo optimizado de baja latencia") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_model_input")
            )

            val suggestedModels = when (selectedProvider) {
                AiProvider.GEMINI -> listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro")
                AiProvider.OPENAI -> listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o")
                AiProvider.CUSTOM_OPENAI_COMPATIBLE -> listOf("gpt-4o-mini", "llama-3.3-70b-versatile")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestedModels.forEach { preset ->
                    val activePreset = modelName.trim() == preset
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (activePreset) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                        border = BorderStroke(1.dp, if (activePreset) palette.ribbonActiveBorder else palette.ribbonBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { modelName = preset }
                    ) {
                        Text(
                            text = preset,
                            fontSize = 11.5.sp,
                            color = if (activePreset) WordBluePrimary else palette.ribbonIconDefault,
                            fontWeight = if (activePreset) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (selectedProvider.requiresCustomUrl) {
                OutlinedTextField(
                    value = customEndpointUrl,
                    onValueChange = { customEndpointUrl = it },
                    label = { Text("URL HTTPS de Chat Completions (ej. https://api.tu-proveedor.com/v1/chat/completions)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_custom_endpoint_input")
                )
            }
        }

        // 5. Real-time Grammar Detection Switch
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.ribbonSurfaceElevated,
            border = BorderStroke(1.dp, palette.ribbonBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Corrección ortográfica y gramatical en tiempo real",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = palette.ribbonIconDefault
                    )
                    Text(
                        text = "Analiza pausas de escritura (1,5 s) con caché inteligente para evitar llamadas redundantes.",
                        fontSize = 11.sp,
                        color = palette.ribbonIconMuted
                    )
                }
                Switch(
                    checked = config.realtimeGrammarEnabled,
                    onCheckedChange = onToggleRealtimeGrammar,
                    modifier = Modifier.testTag("ai_realtime_grammar_switch")
                )
            }
        }

        // 6. Inline Feedback & Error Notices
        if (!aiState.validationError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFEF2F2),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_validation_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = aiState.validationError,
                        color = Color(0xFF991B1B),
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (!aiState.validationFeedback.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFECFDF5),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_validation_success_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = aiState.validationFeedback,
                        color = Color(0xFF065F46),
                        fontSize = 12.sp
                    )
                }
            }
        }

        // 7. Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    onValidateAndSave(
                        apiKeyInput.takeIf { it.isNotBlank() },
                        selectedProvider,
                        modelName,
                        customEndpointUrl,
                        config.realtimeGrammarEnabled
                    )
                },
                enabled = !aiState.isValidatingKey && (apiKeyInput.isNotBlank() || config.isKeyConfigured),
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_validate_save_button")
            ) {
                if (aiState.isValidatingKey) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Validando clave…", fontSize = 13.sp)
                } else {
                    Text(
                        text = if (config.isKeyConfigured && apiKeyInput.isBlank()) {
                            "Revalidar configuración"
                        } else {
                            "Validar y guardar clave"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (config.isKeyConfigured) {
                OutlinedButton(
                    onClick = {
                        apiKeyInput = ""
                        onClearApiKey()
                    },
                    enabled = !aiState.isValidatingKey,
                    border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.6f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_clear_key_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Eliminar clave de API",
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Eliminar", color = Color(0xFFDC2626), fontSize = 12.5.sp)
                }
            }
        }

        HorizontalDivider(color = palette.ribbonBorder)

        // 8. Security & Privacy Architecture Card
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.ribbonSurfaceElevated,
            border = BorderStroke(1.dp, palette.ribbonBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = WordBluePrimary,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Seguridad y privacidad de tu clave",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.ribbonIconDefault
                    )
                    Text(
                        text = "• Tu clave se cifra localmente con AES-256-GCM en Android Keystore y queda excluida de copias en la nube.\n• Nunca se guarda en texto plano ni se expone en logs ni en URLs.\n• Se envía únicamente en encabezados HTTPS cifrados al proveedor elegido.",
                        fontSize = 11.sp,
                        color = palette.ribbonIconMuted,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}
