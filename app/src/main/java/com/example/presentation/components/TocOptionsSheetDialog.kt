package com.example.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TocLeaderStyle
import com.example.ui.theme.LocalWordPalette

@Composable
fun TocOptionsSheetDialog(
    existingToc: TableOfContentsBlock?,
    headingCount: Int,
    themePreset: DocumentThemePreset,
    autoUpdateEnabled: Boolean,
    onInsertAutomatic: (maxLevel: Int, includeSubtitle: Boolean, leaderStyle: TocLeaderStyle) -> Unit,
    onRefreshToc: () -> Unit,
    onRemoveToc: () -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    var selectedMaxLevel by remember(existingToc) { mutableIntStateOf(existingToc?.maxLevel ?: 3) }
    var selectedLeader by remember(existingToc) { mutableStateOf(existingToc?.leaderStyle ?: TocLeaderStyle.DOTS) }
    var includeSubtitle by remember(existingToc) { mutableStateOf(existingToc?.includeSubtitle ?: false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .testTag("toc_options_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Tabla de contenido",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (headingCount == 1) {
                                    "1 encabezado detectado · Tema ${themePreset.labelEs}"
                                } else {
                                    "$headingCount encabezados detectados · Tema ${themePreset.labelEs}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("toc_dialog_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog)
                        )
                    }
                }

                // Quick presets
                Text(
                    text = "Acciones rápidas",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            onInsertAutomatic(3, includeSubtitle, selectedLeader)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toc_insert_auto_1_3")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Automática (1–3)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            onInsertAutomatic(5, includeSubtitle, selectedLeader)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toc_insert_auto_1_5")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FormatListNumbered,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Completa (1–5)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (existingToc != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onRefreshToc()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toc_dialog_refresh")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (existingToc.isOutdated) "Actualizar (!)" else "Actualizar tabla",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                onRemoveToc()
                                onDismiss()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toc_dialog_remove")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Quitar tabla",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Customization section
                Text(
                    text = "Personalizar niveles y estilo",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Niveles de encabezado incluidos (Título 1 a Título $selectedMaxLevel)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..5).forEach { level ->
                            FilterChip(
                                selected = selectedMaxLevel == level,
                                onClick = { selectedMaxLevel = level },
                                label = { Text("1–$level") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("toc_level_chip_$level")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Carácter de relleno visual",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TocLeaderStyle.entries.forEach { style ->
                            FilterChip(
                                selected = selectedLeader == style,
                                onClick = { selectedLeader = style },
                                label = {
                                    Text(
                                        text = when (style) {
                                            TocLeaderStyle.DOTS -> "Puntos"
                                            TocLeaderStyle.DASHES -> "Guiones"
                                            TocLeaderStyle.NONE -> "Ninguno"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("toc_leader_${style.name.lowercase()}")
                            )
                        }
                    }
                }

                // Include Subtitle toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Incluir estilo Subtítulo",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Por defecto se ignoran Normal y Subtítulo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeSubtitle,
                        onCheckedChange = { includeSubtitle = it },
                        modifier = Modifier.testTag("toc_include_subtitle_switch")
                    )
                }

                // Auto-update toggle (500 ms debounce)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Actualización automática (500 ms)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Actualiza el índice al editar títulos o saltos de página.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = onToggleAutoUpdate,
                        modifier = Modifier.testTag("toc_auto_update_switch")
                    )
                }

                // Compact live preview
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (palette.isDark) Color(0xFF1F2631) else Color(0xFFF6F8FC),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Vista previa",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(themePreset.primaryHeadingArgb).let { base ->
                                if (palette.isDark) MaterialTheme.colorScheme.primary else base
                            }
                        )
                        val sampleRows = listOf(
                            Triple("1. Introducción", 1, 1),
                            Triple("1.1 Contexto general", 2, 1),
                            Triple("1.1.1 Objetivos clave", 3, 2),
                            Triple("1.1.1.1 Alcance técnico", 4, 2),
                            Triple("1.1.1.1.1 Detalles", 5, 3)
                        ).filter { it.second <= selectedMaxLevel }

                        sampleRows.forEach { (label, level, page) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = ((level - 1) * 12).dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    fontSize = if (level == 1) 12.sp else 11.sp,
                                    fontWeight = if (level == 1) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (selectedLeader != TocLeaderStyle.NONE) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Canvas(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(8.dp)
                                    ) {
                                        val effect = when (selectedLeader) {
                                            TocLeaderStyle.DOTS -> PathEffect.dashPathEffect(floatArrayOf(2f, 4f), 0f)
                                            TocLeaderStyle.DASHES -> PathEffect.dashPathEffect(floatArrayOf(7f, 4f), 0f)
                                            TocLeaderStyle.NONE -> null
                                        }
                                        drawLine(
                                            color = Color(0xFF8B98AB),
                                            start = Offset(0f, size.height * 0.7f),
                                            end = Offset(size.width, size.height * 0.7f),
                                            strokeWidth = 1.4f,
                                            pathEffect = effect
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                                Text(
                                    text = page.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = if (level == 1) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Primary apply button
                Button(
                    onClick = {
                        onInsertAutomatic(selectedMaxLevel, includeSubtitle, selectedLeader)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toc_apply_custom_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (existingToc == null) {
                            "Insertar tabla personalizada"
                        } else {
                            "Aplicar configuración a la tabla"
                        }
                    )
                }
            }
        }
    }
}
