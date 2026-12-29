package com.example.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TocEntry
import com.example.domain.model.TocLeaderStyle
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.LocalWordPalette

@Composable
fun TableOfContentsBlockWidget(
    toc: TableOfContentsBlock,
    themePreset: DocumentThemePreset,
    zoomScale: Float,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEntryClick: (TocEntry) -> Unit,
    onRefresh: () -> Unit,
    onCustomize: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    val resolvedFont = DocumentFonts.resolve(themePreset.fontFamily)

    val rawThemeAccent = Color(themePreset.primaryHeadingArgb)
    val accentColor = if (palette.isDark) {
        lerp(rawThemeAccent, Color.White, 0.52f)
    } else {
        rawThemeAccent
    }
    val containerBg = if (palette.isDark) {
        Color(0xFF232A35)
    } else {
        lerp(Color(themePreset.headerFillArgb), Color.White, 0.45f)
    }
    val borderColor = when {
        isSelected -> palette.ribbonActiveBorder
        toc.isOutdated -> if (palette.isDark) Color(0xFFE6A23C) else Color(0xFFD97706)
        else -> accentColor.copy(alpha = 0.28f)
    }
    val primaryTextColor = palette.paperInkPrimary
    val secondaryTextColor = if (palette.isDark) Color(0xFFB7C2D4) else Color(0xFF3E4B5E)
    val leaderColor = if (palette.isDark) Color(0xFF6B7B93) else Color(0xFF94A3B8)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = (6f * zoomScale).dp)
            .clip(RoundedCornerShape(8.dp))
            .background(containerBg)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onSelect)
            .padding(horizontal = (12f * zoomScale).coerceAtLeast(10f).dp, vertical = (10f * zoomScale).coerceAtLeast(8f).dp)
            .testTag("toc_block_${toc.id}")
    ) {
        // Header row: title + outdated indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = toc.title,
                fontFamily = resolvedFont,
                fontWeight = FontWeight.Bold,
                fontSize = (15f * zoomScale).coerceIn(12f, 22f).sp,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (toc.isOutdated) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(14.dp),
                    color = if (palette.isDark) Color(0xFF423115) else Color(0xFFFFF4DE),
                    border = BorderStroke(
                        1.dp,
                        if (palette.isDark) Color(0xFFE6A23C) else Color(0xFFF59E0B)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("toc_outdated_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = stringResource(R.string.cd_toc_outdated),
                            tint = if (palette.isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Desactualizada · Actualizar",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (palette.isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
                        )
                    }
                }
            }
        }

        // Discreet action bar when selected
        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TocActionChip(
                    icon = Icons.Filled.Refresh,
                    label = "Actualizar",
                    contentDescription = stringResource(R.string.cd_toc_refresh),
                    accentColor = accentColor,
                    onClick = onRefresh,
                    testTag = "toc_action_refresh"
                )
                TocActionChip(
                    icon = Icons.Filled.Tune,
                    label = "Personalizar",
                    contentDescription = stringResource(R.string.cd_toc_customize),
                    accentColor = accentColor,
                    onClick = onCustomize,
                    testTag = "toc_action_customize"
                )
                TocActionChip(
                    icon = Icons.Filled.DeleteOutline,
                    label = "Eliminar",
                    contentDescription = stringResource(R.string.cd_toc_delete),
                    accentColor = MaterialTheme.colorScheme.error,
                    onClick = onDelete,
                    testTag = "toc_action_delete"
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = (6f * zoomScale).coerceAtLeast(4f).dp),
            thickness = 1.dp,
            color = accentColor.copy(alpha = 0.25f)
        )

        if (toc.entries.isEmpty()) {
            Text(
                text = "No se encontraron encabezados (Título 1 a Título 5). Aplica estilos de título en Inicio y pulsa Actualizar.",
                fontFamily = resolvedFont,
                fontStyle = FontStyle.Italic,
                fontSize = (11.5f * zoomScale).coerceIn(10f, 16f).sp,
                color = secondaryTextColor,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .testTag("toc_empty_message")
            )
        } else {
            toc.entries.forEachIndexed { idx, entry ->
                TocEntryRow(
                    entry = entry,
                    leaderStyle = toc.leaderStyle,
                    fontFamily = resolvedFont,
                    zoomScale = zoomScale,
                    primaryColor = primaryTextColor,
                    secondaryColor = secondaryTextColor,
                    accentColor = accentColor,
                    leaderColor = leaderColor,
                    onClick = { onEntryClick(entry) },
                    testTag = "toc_entry_$idx"
                )
            }
        }
    }
}

@Composable
private fun TocActionChip(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalWordPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (palette.isDark) Color(0xFF2D3646) else Color.White,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = accentColor
            )
        }
    }
}

@Composable
private fun TocEntryRow(
    entry: TocEntry,
    leaderStyle: TocLeaderStyle,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    zoomScale: Float,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    leaderColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val indentDp = ((entry.level - 1).coerceIn(0, 4) * 16f * zoomScale).dp
    val isLevel1 = entry.level <= 1
    val fontSizeSp = when (entry.level) {
        1 -> 12.5f
        2 -> 11.8f
        3 -> 11.2f
        4 -> 10.6f
        else -> 10.2f
    } * zoomScale

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(
                start = indentDp,
                top = (3f * zoomScale).coerceAtLeast(2f).dp,
                bottom = (3f * zoomScale).coerceAtLeast(2f).dp,
                end = 2.dp
            )
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = entry.title,
            fontFamily = fontFamily,
            fontWeight = if (isLevel1) FontWeight.Bold else if (entry.level == 2) FontWeight.Medium else FontWeight.Normal,
            fontSize = fontSizeSp.coerceIn(9.5f, 20f).sp,
            color = if (isLevel1) primaryColor else secondaryColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        if (leaderStyle != TocLeaderStyle.NONE) {
            Spacer(modifier = Modifier.width(6.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
            ) {
                val y = size.height * 0.72f
                val effect = when (leaderStyle) {
                    TocLeaderStyle.DOTS -> PathEffect.dashPathEffect(floatArrayOf(2.2f, 5.2f), 0f)
                    TocLeaderStyle.DASHES -> PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f)
                    TocLeaderStyle.NONE -> null
                }
                if (size.width > 8f) {
                    drawLine(
                        color = leaderColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.6f,
                        pathEffect = effect
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier.padding(start = 4.dp)
        ) {
            Text(
                text = entry.pageNumber.toString(),
                fontFamily = fontFamily,
                fontWeight = if (isLevel1) FontWeight.Bold else FontWeight.Medium,
                fontSize = fontSizeSp.coerceIn(9.5f, 18f).sp,
                color = if (isLevel1) accentColor else secondaryColor,
                maxLines = 1
            )
        }
    }
}
