package com.example.presentation.ai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.presentation.state.AiAssistantUiState
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary

/**
 * Non-intrusive real-time AI grammar and spelling suggestion strip docked above the status bar.
 */
@Composable
fun LiveAiGrammarBar(
    aiState: AiAssistantUiState,
    onApplyIssue: (String) -> Unit,
    onDismissIssue: (String) -> Unit,
    onApplyAll: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val hasIssues = aiState.liveGrammarResult != null && aiState.liveGrammarResult.issues.isNotEmpty()
    val hasError = !aiState.liveGrammarError.isNullOrBlank()
    val visible = aiState.isLiveGrammarChecking || hasIssues || hasError

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier.fillMaxWidth()
    ) {
        Surface(
            color = palette.ribbonSurface,
            border = BorderStroke(1.dp, palette.ribbonBorder),
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("live_ai_grammar_bar")
        ) {
            when {
                aiState.isLiveGrammarChecking && !hasIssues -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = WordBluePrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Revisando ortografía y gramática con IA…",
                            fontSize = 11.5.sp,
                            color = palette.ribbonIconMuted
                        )
                    }
                }

                hasError -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = aiState.liveGrammarError.orEmpty(),
                                fontSize = 11.5.sp,
                                color = Color(0xFF991B1B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("Ajustes IA", fontSize = 11.5.sp)
                        }
                        IconButton(onClick = onDismissBanner) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                hasIssues -> {
                    val grammar = aiState.liveGrammarResult!!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Spellcheck,
                                    contentDescription = stringResource(R.string.cd_ai_live_grammar),
                                    tint = WordBluePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Corrección en tiempo real (${grammar.issues.size})",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = palette.ribbonIconDefault
                                )
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFF7C3AED),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = onApplyAll,
                                    colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                                    modifier = Modifier.testTag("live_grammar_apply_all")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Corregir todo", fontSize = 11.5.sp)
                                }
                                IconButton(
                                    onClick = onDismissBanner,
                                    modifier = Modifier.testTag("live_grammar_dismiss_all")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                        tint = palette.ribbonIconMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            grammar.issues.forEach { issue ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.ribbonSurfaceElevated,
                                    border = BorderStroke(1.dp, palette.ribbonBorder),
                                    modifier = Modifier.testTag("live_grammar_issue_${issue.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = issue.originalFragment,
                                                    fontSize = 11.5.sp,
                                                    color = Color(0xFFDC2626),
                                                    textDecoration = TextDecoration.LineThrough,
                                                    maxLines = 1
                                                )
                                                Text("→", fontSize = 11.sp, color = palette.ribbonIconMuted)
                                                Text(
                                                    text = issue.suggestedReplacement,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF059669),
                                                    maxLines = 1
                                                )
                                            }
                                            Text(
                                                text = "${issue.category}: ${issue.explanation}",
                                                fontSize = 10.sp,
                                                color = palette.ribbonIconMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TextButton(
                                            onClick = { onApplyIssue(issue.id) },
                                            modifier = Modifier.testTag("live_grammar_apply_${issue.id}")
                                        ) {
                                            Text("Aplicar", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        IconButton(onClick = { onDismissIssue(issue.id) }) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Ignorar sugerencia",
                                                tint = palette.ribbonIconMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
