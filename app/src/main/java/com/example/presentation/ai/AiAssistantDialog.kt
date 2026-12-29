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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiRewriteMode
import com.example.domain.model.AiToneStyle
import com.example.presentation.state.AiAssistantUiState
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary

private enum class AiToolCategory(val labelEs: String) {
    TONE("Tono y estilo"),
    REWRITE("Reescritura"),
    GRAMMAR("Gramática")
}

@Composable
fun AiAssistantDialog(
    aiState: AiAssistantUiState,
    onRunAction: (AiAssistAction, Boolean) -> Unit,
    onCancelRequest: () -> Unit,
    onApplyReplace: () -> Unit,
    onApplyInsertBelow: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    var activeCategory by rememberSaveable(aiState.selectedAction) {
        mutableStateOf(
            when (aiState.selectedAction) {
                is AiAssistAction.ImproveTone -> AiToolCategory.TONE
                is AiAssistAction.SmartRewrite -> AiToolCategory.REWRITE
                AiAssistAction.GrammarCheck -> AiToolCategory.GRAMMAR
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.ribbonSurface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 640.dp)
                .heightIn(max = 780.dp)
                .testTag("ai_assistant_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WordBluePrimary)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_ai_assistant),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Asistente de Escritura IA",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${aiState.config.provider.labelEs} · ${aiState.config.modelName}",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("ai_assistant_open_settings")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.cd_ai_settings),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("ai_assistant_close")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = Color.White
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Source Text Context Preview
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.ribbonSurfaceElevated,
                        border = BorderStroke(1.dp, palette.ribbonBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val scopeLabel = if (aiState.sourceRangeEnd > aiState.sourceRangeStart) {
                                "Fragmento seleccionado (${aiState.sourceText.length} caracteres)"
                            } else {
                                "Párrafo activo (${aiState.sourceText.length} caracteres)"
                            }
                            Text(
                                text = scopeLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = WordBluePrimary
                            )
                            Text(
                                text = aiState.sourceText.ifBlank { "No hay texto en el párrafo actual." },
                                fontSize = 12.5.sp,
                                color = palette.ribbonIconDefault,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Tool Category Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiToolCategory.entries.forEach { category ->
                            val selected = activeCategory == category
                            val icon = when (category) {
                                AiToolCategory.TONE -> Icons.Filled.Tune
                                AiToolCategory.REWRITE -> Icons.Filled.AutoFixHigh
                                AiToolCategory.GRAMMAR -> Icons.Filled.Spellcheck
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) WordBluePrimary else palette.ribbonSurfaceElevated,
                                border = BorderStroke(1.dp, if (selected) WordBluePrimary else palette.ribbonBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        activeCategory = category
                                        if (category == AiToolCategory.GRAMMAR) {
                                            onRunAction(AiAssistAction.GrammarCheck, false)
                                        }
                                    }
                                    .testTag("ai_cat_${category.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else palette.ribbonIconDefault,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = category.labelEs,
                                        color = if (selected) Color.White else palette.ribbonIconDefault,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Action Chips per Category
                    when (activeCategory) {
                        AiToolCategory.TONE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiToneStyle.entries.forEach { tone ->
                                    val action = AiAssistAction.ImproveTone(tone)
                                    val isCurrent = aiState.selectedAction == action
                                    AiOptionChip(
                                        title = tone.labelEs,
                                        subtitle = tone.descriptionEs,
                                        selected = isCurrent,
                                        testTag = "ai_tone_${tone.name.lowercase()}",
                                        onClick = { onRunAction(action, false) }
                                    )
                                }
                            }
                        }

                        AiToolCategory.REWRITE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiRewriteMode.entries.forEach { mode ->
                                    val action = AiAssistAction.SmartRewrite(mode)
                                    val isCurrent = aiState.selectedAction == action
                                    AiOptionChip(
                                        title = mode.labelEs,
                                        subtitle = mode.descriptionEs,
                                        selected = isCurrent,
                                        testTag = "ai_rewrite_${mode.name.lowercase()}",
                                        onClick = { onRunAction(action, false) }
                                    )
                                }
                            }
                        }

                        AiToolCategory.GRAMMAR -> {
                            OutlinedButton(
                                onClick = { onRunAction(AiAssistAction.GrammarCheck, true) },
                                enabled = !aiState.isProcessingAction,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_run_grammar_check")
                            ) {
                                Icon(Icons.Filled.Spellcheck, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Analizar ortografía y gramática ahora")
                            }
                        }
                    }

                    HorizontalDivider(color = palette.ribbonBorder)

                    // Processing / Error / Result Area
                    when {
                        aiState.isProcessingAction -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.ribbonSurfaceElevated,
                                border = BorderStroke(1.dp, palette.ribbonBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = WordBluePrimary,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "Procesando: ${aiState.selectedAction.labelEs}…",
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = palette.ribbonIconDefault
                                    )
                                    TextButton(
                                        onClick = onCancelRequest,
                                        modifier = Modifier.testTag("ai_cancel_request")
                                    ) {
                                        Text("Cancelar solicitud")
                                    }
                                }
                            }
                        }

                        aiState.actionError != null -> {
                            val err = aiState.actionError
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_action_error_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ErrorOutline,
                                            contentDescription = null,
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = err.userMessageEs,
                                            color = Color(0xFF991B1B),
                                            fontSize = 12.5.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (err.isRetryable) {
                                            Button(
                                                onClick = { onRunAction(aiState.selectedAction, true) },
                                                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                                                modifier = Modifier.testTag("ai_error_retry_button")
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Reintentar", fontSize = 12.5.sp)
                                            }
                                        }
                                        if (err.requiresKeyAttention) {
                                            OutlinedButton(
                                                onClick = onOpenSettings,
                                                modifier = Modifier.testTag("ai_error_open_settings")
                                            ) {
                                                Text("Revisar clave API", fontSize = 12.5.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        aiState.transformResult != null -> {
                            val result = aiState.transformResult
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.ribbonSurfaceElevated,
                                border = BorderStroke(1.dp, WordBluePrimary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_transform_result_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = result.summaryNote.ifBlank { result.action.labelEs },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp,
                                            color = WordBluePrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (result.fromCache) Color(0xFFECFDF5) else palette.ribbonActiveBg
                                        ) {
                                            Text(
                                                text = if (result.fromCache) "Caché instantáneo" else "${result.latencyMs} ms",
                                                fontSize = 10.5.sp,
                                                color = if (result.fromCache) Color(0xFF065F46) else WordBluePrimary,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = result.resultText,
                                        fontSize = 13.5.sp,
                                        lineHeight = 20.sp,
                                        color = palette.ribbonIconDefault,
                                        modifier = Modifier.testTag("ai_result_preview_text")
                                    )
                                }
                            }
                        }

                        aiState.grammarDialogResult != null -> {
                            val grammar = aiState.grammarDialogResult
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.ribbonSurfaceElevated,
                                border = BorderStroke(1.dp, WordBluePrimary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_grammar_result_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (grammar.issues.isEmpty()) {
                                                "Sin errores detectados"
                                            } else {
                                                "${grammar.issues.size} sugerencia(s) detectada(s)"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (grammar.issues.isEmpty()) Color(0xFF059669) else WordBluePrimary
                                        )
                                        Text(
                                            text = if (grammar.fromCache) "Caché" else "${grammar.latencyMs} ms",
                                            fontSize = 11.sp,
                                            color = palette.ribbonIconMuted
                                        )
                                    }

                                    grammar.issues.forEach { issue ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = palette.ribbonSurface,
                                            border = BorderStroke(1.dp, palette.ribbonBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = issue.category,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = WordBluePrimary
                                                    )
                                                    Text(
                                                        text = issue.originalFragment,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFDC2626),
                                                        textDecoration = TextDecoration.LineThrough
                                                    )
                                                    Text("→", fontSize = 12.sp, color = palette.ribbonIconMuted)
                                                    Text(
                                                        text = issue.suggestedReplacement,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color(0xFF059669)
                                                    )
                                                }
                                                Text(
                                                    text = issue.explanation,
                                                    fontSize = 11.5.sp,
                                                    color = palette.ribbonIconMuted
                                                )
                                            }
                                        }
                                    }

                                    if (grammar.correctedText != grammar.sourceText) {
                                        HorizontalDivider(color = palette.ribbonBorder)
                                        Text(
                                            text = "Texto corregido:",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.ribbonIconMuted
                                        )
                                        Text(
                                            text = grammar.correctedText,
                                            fontSize = 13.sp,
                                            color = palette.ribbonIconDefault
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            Text(
                                text = "Selecciona una opción arriba para transformar o corregir el texto con tu clave de IA.",
                                fontSize = 12.5.sp,
                                color = palette.ribbonIconMuted,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }

                // Footer Apply Actions
                val hasApplicableResult = aiState.transformResult != null ||
                    (aiState.grammarDialogResult != null &&
                        aiState.grammarDialogResult.correctedText != aiState.grammarDialogResult.sourceText)

                if (hasApplicableResult && !aiState.isProcessingAction) {
                    HorizontalDivider(color = palette.ribbonBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onRunAction(aiState.selectedAction, true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_regenerate_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Regenerar", modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(
                            onClick = onApplyInsertBelow,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("ai_insert_below_button")
                        ) {
                            Text("Insertar debajo", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = onApplyReplace,
                            colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("ai_apply_replace_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reemplazar", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun AiOptionChip(
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) WordBluePrimary else palette.ribbonBorder),
        modifier = Modifier
            .widthIn(min = 128.dp, max = 188.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) WordBluePrimary else palette.ribbonIconDefault,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = palette.ribbonIconMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
