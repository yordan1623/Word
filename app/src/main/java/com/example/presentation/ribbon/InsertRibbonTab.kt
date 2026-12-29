package com.example.presentation.ribbon

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertPageBreak
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Insertar (Insert) Ribbon Tab — Pages, Complex Tables, and Rich Structural Elements.
 */
@Composable
fun InsertRibbonTab(actions: RibbonActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 28.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RibbonGroupSection(title = "Páginas") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.AutoMirrored.Filled.Article,
                    label = "Portada",
                    active = false,
                    testTag = "insert_cover_header",
                    onClick = actions.onInsertCoverHeader
                )
                RibbonLargeAction(
                    icon = Icons.Filled.InsertPageBreak,
                    label = "Salto pág.",
                    active = false,
                    testTag = "insert_page_break",
                    onClick = actions.onInsertPageBreak
                )
            }
        }

        RibbonGroupSection(title = "Ilustraciones") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.Image,
                    label = "Imagen",
                    active = false,
                    testTag = "insert_image",
                    onClick = actions.onInsertImage
                )
            }
        }

        RibbonGroupSection(title = "Tablas") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.TableChart,
                    label = "Tabla...",
                    active = false,
                    testTag = "insert_table_custom",
                    onClick = actions.onOpenTableDialog
                )
                RibbonLargeAction(
                    icon = Icons.Filled.GridOn,
                    label = "Tabla 3×2",
                    active = false,
                    testTag = "insert_table_quick",
                    onClick = actions.onQuickInsertTable
                )
                RibbonLargeAction(
                    icon = Icons.Filled.ViewModule,
                    label = "Tabla KPI",
                    active = false,
                    testTag = "insert_table_kpi",
                    onClick = actions.onInsertMergedKpiTable
                )
            }
        }

        RibbonGroupSection(title = "Bloques y Texto", showTrailingDivider = false) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RibbonLargeAction(
                    icon = Icons.Filled.HorizontalRule,
                    label = "Divisor",
                    active = false,
                    testTag = "insert_divider",
                    onClick = actions.onInsertDivider
                )
                RibbonLargeAction(
                    icon = Icons.Filled.FormatQuote,
                    label = "Cita",
                    active = false,
                    testTag = "insert_quote",
                    onClick = actions.onInsertQuoteBlock
                )
                RibbonLargeAction(
                    icon = Icons.Filled.Info,
                    label = "Nota",
                    active = false,
                    testTag = "insert_callout",
                    onClick = actions.onInsertCalloutNote
                )
                RibbonLargeAction(
                    icon = Icons.Filled.CalendarToday,
                    label = "Fecha",
                    active = false,
                    testTag = "insert_date",
                    onClick = actions.onInsertDateStamp
                )
            }
        }
    }
}
