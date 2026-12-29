package com.example.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderLineType
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellPadding
import com.example.ui.theme.RibbonActiveBg
import com.example.ui.theme.RibbonActiveBorder
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonIconDefault
import com.example.ui.theme.RibbonIconMuted
import com.example.ui.theme.WordBluePrimary

@Composable
fun TableBordersAndShadingDialog(
    table: TableBlock,
    selectedCellBgArgb: Long?,
    hasSelectedCell: Boolean,
    selectedCellCount: Int = 1,
    onApply: (borders: TableBorders, padding: TableCellPadding, cellShadingArgb: Long?, updateCellShading: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var borderStyle by remember(table.id) { mutableStateOf(table.borders.style) }
    var lineType by remember(table.id) { mutableStateOf(table.borders.lineType) }
    var widthDp by remember(table.id) { mutableFloatStateOf(table.borders.widthDp) }
    var colorArgb by remember(table.id) { mutableLongStateOf(table.borders.colorArgb) }
    var paddingPreset by remember(table.id) { mutableStateOf(table.cellPadding) }
    var shadingArgb by remember(table.id, selectedCellBgArgb) { mutableStateOf(selectedCellBgArgb) }
    var shadingChanged by remember { mutableStateOf(false) }

    val borderColors = listOf(
        0xFF3E4551L to "Carbón",
        0xFF1F497DL to "Azul Word",
        0xFF1A1C20L to "Negro",
        0xFF788496L to "Pizarra",
        0xFFC62828L to "Carmesí",
        0xFF2E7D32L to "Bosque",
        0xFFD97706L to "Ámbar"
    )
    val shadingColors = listOf(
        null to "Sin fondo",
        0xFFF2F4F8L to "Gris",
        0xFFE3EDF9L to "Azul",
        0xFFE6F4EAL to "Menta",
        0xFFFFF8E1L to "Arena",
        0xFFFCE8E6L to "Rosa"
    )
    val widths = listOf(0.5f, 1.0f, 1.5f, 2.5f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bordes y sombreado", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Border Preview Card
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, RibbonBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TableBorderPreviewCanvas(
                            borders = TableBorders(borderStyle, lineType, widthDp, colorArgb),
                            shadingColor = shadingArgb?.let { Color(it) }
                        )
                    }
                }

                // 1. Border Preset Style
                InspectorSectionLabel("Estilo de borde")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TableBorderStyle.entries.forEach { preset ->
                        InspectorSelectChip(
                            label = preset.labelEs,
                            selected = borderStyle == preset,
                            tag = "border_style_${preset.name.lowercase()}",
                            onClick = { borderStyle = preset }
                        )
                    }
                }

                // 2. Line Type
                InspectorSectionLabel("Tipo de línea")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TableBorderLineType.entries.forEach { type ->
                        InspectorSelectChip(
                            label = type.labelEs,
                            selected = lineType == type,
                            tag = "border_line_${type.name.lowercase()}",
                            onClick = { lineType = type }
                        )
                    }
                }

                // 3. Thickness
                InspectorSectionLabel("Grosor de línea")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    widths.forEach { w ->
                        InspectorSelectChip(
                            label = "${w} pt",
                            selected = widthDp == w,
                            tag = "border_width_$w",
                            onClick = { widthDp = w }
                        )
                    }
                }

                // 4. Border Color
                InspectorSectionLabel("Color del borde")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    borderColors.forEach { (argb, label) ->
                        val selected = colorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { colorArgb = argb }
                                .padding(4.dp)
                                .testTag("border_color_$label"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) WordBluePrimary else RibbonBorder,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = label,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Active Cell or Range Shading
                if (hasSelectedCell) {
                    InspectorSectionLabel(
                        if (selectedCellCount > 1) {
                            "Sombreado de rango seleccionado ($selectedCellCount celdas)"
                        } else {
                            "Sombreado de celda activa"
                        }
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        shadingColors.forEach { (argb, label) ->
                            val selected = shadingArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable {
                                        shadingArgb = argb
                                        shadingChanged = true
                                    }
                                    .padding(4.dp)
                                    .testTag("cell_shading_$label"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(argb?.let { Color(it) } ?: Color.White)
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) WordBluePrimary else RibbonBorder,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = label,
                                            tint = WordBluePrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Cell Padding
                InspectorSectionLabel("Márgenes internos de celda")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TableCellPadding.entries.forEach { preset ->
                        InspectorSelectChip(
                            label = preset.labelEs,
                            selected = paddingPreset == preset,
                            tag = "cell_padding_${preset.name.lowercase()}",
                            onClick = { paddingPreset = preset }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        TableBorders(borderStyle, lineType, widthDp, colorArgb),
                        paddingPreset,
                        shadingArgb,
                        shadingChanged
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                modifier = Modifier.testTag("apply_table_borders")
            ) {
                Text("Aplicar")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun TableBorderPreviewCanvas(
    borders: TableBorders,
    shadingColor: Color?
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
    ) {
        val w = size.width
        val h = size.height
        val colW = w / 3f
        val rowH = h / 2f
        val color = Color(borders.colorArgb)
        val strokePx = borders.widthDp.dp.toPx().coerceAtLeast(1f)
        val pathEffect = if (borders.lineType == TableBorderLineType.DASHED) {
            PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f)
        } else null

        if (shadingColor != null) {
            drawRect(color = shadingColor, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(colW, rowH))
        }

        fun drawPreviewLine(a: Offset, b: Offset) {
            if (borders.lineType == TableBorderLineType.DOUBLE) {
                val horiz = a.y == b.y
                val thin = (strokePx * 0.65f).coerceAtLeast(0.8f)
                val gap = (strokePx * 0.9f).coerceAtLeast(1.6f)
                if (horiz) {
                    drawLine(color, Offset(a.x, a.y - gap), Offset(b.x, b.y - gap), thin)
                    drawLine(color, Offset(a.x, a.y + gap), Offset(b.x, b.y + gap), thin)
                } else {
                    drawLine(color, Offset(a.x - gap, a.y), Offset(b.x - gap, b.y), thin)
                    drawLine(color, Offset(a.x + gap, a.y), Offset(b.x + gap, b.y), thin)
                }
            } else {
                drawLine(color, a, b, strokePx, pathEffect = pathEffect)
            }
        }

        when (borders.style) {
            TableBorderStyle.ALL_GRID -> {
                for (r in 0..2) drawPreviewLine(Offset(0f, r * rowH), Offset(w, r * rowH))
                for (c in 0..3) drawPreviewLine(Offset(c * colW, 0f), Offset(c * colW, h))
            }
            TableBorderStyle.OUTSIDE_ONLY -> {
                drawPreviewLine(Offset(0f, 0f), Offset(w, 0f))
                drawPreviewLine(Offset(0f, h), Offset(w, h))
                drawPreviewLine(Offset(0f, 0f), Offset(0f, h))
                drawPreviewLine(Offset(w, 0f), Offset(w, h))
            }
            TableBorderStyle.HORIZONTAL_ONLY -> {
                for (r in 0..2) drawPreviewLine(Offset(0f, r * rowH), Offset(w, r * rowH))
            }
            TableBorderStyle.NONE -> {
                val guide = Color(0xFFBDC5D1)
                val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
                for (r in 0..2) drawLine(guide, Offset(0f, r * rowH), Offset(w, r * rowH), 1f, pathEffect = dash)
                for (c in 0..3) drawLine(guide, Offset(c * colW, 0f), Offset(c * colW, h), 1f, pathEffect = dash)
            }
        }
    }
}

@Composable
private fun InspectorSectionLabel(text: String) {
    Text(
        text = text,
        color = RibbonIconMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun InspectorSelectChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) RibbonActiveBg else Color.White,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) RibbonActiveBorder else RibbonBorder
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) WordBluePrimary else RibbonIconDefault,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
