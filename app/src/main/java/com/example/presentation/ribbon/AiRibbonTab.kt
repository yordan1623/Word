package com.example.presentation.ribbon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiRewriteMode
import com.example.domain.model.AiToneStyle
import com.example.presentation.state.EditorUiState
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary

@Composable
fun AiRibbonTab(
    uiState: EditorUiState,
    actions: RibbonActions
) {
    val palette = LocalWordPalette.current
    val aiConfig = uiState.aiState.config

    if (!aiConfig.isAiActive) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.ribbonSurfaceElevated,
                border = BorderStroke(1.dp, palette.ribbonBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Asistente IA desactivado",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = palette.ribbonIconDefault
                        )
                        Text(
                            text = "Activa tu clave de API para usar Tono, Reescritura inteligente y Corrección en tiempo real.",
                            fontSize = 11.sp,
                            color = palette.ribbonIconMuted
                        )
                    }
                }
            }

            Button(
                onClick = actions.onOpenAiSettings,
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("ribbon_ai_configure_key")
            ) {
                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Configurar clave API", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Group 1: Mejora de tono y estilo
        RibbonGroupSection(title = "Tono y estilo") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.Tune,
                    label = "Formal",
                    active = false,
                    testTag = "ribbon_ai_tone_formal",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.ImproveTone(AiToneStyle.FORMAL)) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.AutoAwesome,
                    label = "Claridad",
                    active = false,
                    testTag = "ribbon_ai_tone_clarity",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.ImproveTone(AiToneStyle.CLARITY)) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.AutoAwesome,
                    label = "Persuasivo",
                    active = false,
                    testTag = "ribbon_ai_tone_persuasive",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.ImproveTone(AiToneStyle.PERSUASIVE)) }
                )
            }
        }

        // Group 2: Reescritura inteligente
        RibbonGroupSection(title = "Reescritura inteligente") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.AutoFixHigh,
                    label = "Parafrasear",
                    active = false,
                    testTag = "ribbon_ai_rewrite_paraphrase",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.SmartRewrite(AiRewriteMode.PARAPHRASE)) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.AutoFixHigh,
                    label = "Fluidez",
                    active = false,
                    testTag = "ribbon_ai_rewrite_fluency",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.SmartRewrite(AiRewriteMode.FLUENCY)) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.AutoFixHigh,
                    label = "Sintetizar",
                    active = false,
                    testTag = "ribbon_ai_rewrite_concise",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.SmartRewrite(AiRewriteMode.CONCISE)) }
                )
            }
        }

        // Group 3: Corrección gramatical y ortográfica
        RibbonGroupSection(title = "Corrección IA") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.Spellcheck,
                    label = "Corregir\nahora",
                    active = false,
                    testTag = "ribbon_ai_grammar_now",
                    onClick = { actions.onLaunchAiAction(AiAssistAction.GrammarCheck) }
                )
                RibbonLargeAction(
                    icon = Icons.Filled.Spellcheck,
                    label = if (aiConfig.realtimeGrammarEnabled) "En vivo\nActivo" else "En vivo\nPausado",
                    active = aiConfig.realtimeGrammarEnabled,
                    testTag = "ribbon_ai_toggle_live_grammar",
                    onClick = { actions.onToggleAiRealtimeGrammar(!aiConfig.realtimeGrammarEnabled) }
                )
            }
        }

        // Group 4: Configuración de API
        RibbonGroupSection(title = "API Personal", showTrailingDivider = false) {
            RibbonLargeAction(
                icon = Icons.Filled.Settings,
                label = "Ajustes\nAPI",
                active = true,
                testTag = "ribbon_ai_settings",
                onClick = actions.onOpenAiSettings
            )
        }
    }
}
