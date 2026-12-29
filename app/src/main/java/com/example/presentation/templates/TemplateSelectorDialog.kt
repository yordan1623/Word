package com.example.presentation.templates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.DocumentTemplateCatalog
import com.example.domain.model.DocumentTemplateSpec
import com.example.domain.model.TemplateCategory
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.presentation.start.TemplatePreviewThumbnail
import com.example.ui.theme.LocalWordPalette
import com.example.ui.theme.WordBluePrimary

/**
 * Interactive Template Selector modal allowing users to browse, filter, search, preview,
 * and instantiate pre-formatted Word layouts (Resumes, Meeting Notes, Academic Papers, etc.)
 * directly from inside the Editor or Document Library.
 */
@Composable
fun TemplateSelectorDialog(
    onSelectTemplate: (DocumentTemplateSpec) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWordPalette.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(TemplateCategory.ALL) }

    val filteredTemplates = remember(searchQuery, selectedCategory) {
        DocumentTemplateCatalog.filterTemplates(
            category = selectedCategory,
            query = searchQuery,
            includeBlankAlways = false
        )
    }

    var focusedTemplateId by rememberSaveable { mutableStateOf("tpl_resume") }
    val focusedTemplate = remember(focusedTemplateId) {
        DocumentTemplateCatalog.templates.firstOrNull { it.id == focusedTemplateId }
            ?: DocumentTemplateCatalog.templates.first()
    }

    // Keep focused template valid if filter narrows results
    val activeSelection = if (filteredTemplates.any { it.id == focusedTemplate.id }) {
        focusedTemplate
    } else {
        filteredTemplates.firstOrNull() ?: focusedTemplate
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.ribbonSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, palette.ribbonBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 980.dp)
                .fillMaxHeight(0.90f)
                .testTag("template_selector_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.ribbonSurfaceElevated)
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.ribbonActiveBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = palette.ribbonAccentText,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Selector de Plantillas",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.ribbonIconDefault
                            )
                            Text(
                                text = "Currículums, notas de reunión, artículos académicos y más",
                                fontSize = 11.5.sp,
                                color = palette.ribbonIconMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("template_selector_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = palette.ribbonIconDefault
                        )
                    }
                }

                HorizontalDivider(color = palette.ribbonBorder)

                // Search & Category Filter Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Buscar currículum, notas de reunión, académico APA...",
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = palette.ribbonAccentText,
                                modifier = Modifier.size(19.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_selector_search")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TemplateCategory.entries.forEach { category ->
                            val isSelected = selectedCategory == category
                            Surface(
                                color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { selectedCategory = category }
                                    .testTag("tpl_filter_${category.name.lowercase()}")
                            ) {
                                Text(
                                    text = category.labelEs,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // Responsive Body: Side-by-side grid + inspector on wide landscape tablets, vertical stack on compact screens
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val metrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)
                    val isSideBySide = metrics.useSideBySideTemplateDialog

                    if (isSideBySide) {
                        val columns = if (maxWidth >= 820.dp) 3 else 2
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1.35f)
                                    .fillMaxHeight()
                            ) {
                                if (filteredTemplates.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No se encontraron plantillas para \"$searchQuery\"",
                                            color = palette.ribbonIconMuted,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        contentPadding = PaddingValues(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(filteredTemplates, key = { it.id }) { spec ->
                                            val isSelected = spec.id == activeSelection.id
                                            TemplateSelectorCard(
                                                spec = spec,
                                                isSelected = isSelected,
                                                onClick = { focusedTemplateId = spec.id }
                                            )
                                        }
                                    }
                                }
                            }

                            VerticalDivider(color = palette.ribbonBorder)

                            // Dedicated Right-Side Live Preview & Details Inspector Pane
                            Column(
                                modifier = Modifier
                                    .weight(0.75f)
                                    .fillMaxHeight()
                                    .background(palette.ribbonSurfaceElevated)
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TemplatePreviewThumbnail(
                                    style = activeSelection.previewStyle,
                                    accentColor = Color(activeSelection.accentColorArgb)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = activeSelection.category.labelEs.uppercase(),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        color = Color(activeSelection.accentColorArgb)
                                    )
                                    Text(
                                        text = activeSelection.title,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.ribbonIconDefault
                                    )
                                    Text(
                                        text = activeSelection.description,
                                        fontSize = 12.sp,
                                        color = palette.ribbonIconMuted
                                    )
                                }

                                if (activeSelection.highlights.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        activeSelection.highlights.forEach { badge ->
                                            Surface(
                                                color = palette.ribbonSurface,
                                                shape = RoundedCornerShape(7.dp),
                                                border = BorderStroke(1.dp, palette.ribbonBorder),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "• $badge",
                                                    fontSize = 11.sp,
                                                    color = palette.ribbonAccentText,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Button(
                                    onClick = { onSelectTemplate(activeSelection) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WordBluePrimary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("template_selector_use_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Usar plantilla", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        val columns = if (maxWidth >= 520.dp) 3 else 2
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                if (filteredTemplates.isEmpty()) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No se encontraron plantillas para \"$searchQuery\"",
                                            color = palette.ribbonIconMuted,
                                            fontSize = 13.sp
                                        )
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(filteredTemplates, key = { it.id }) { spec ->
                                            val isSelected = spec.id == activeSelection.id
                                            TemplateSelectorCard(
                                                spec = spec,
                                                isSelected = isSelected,
                                                onClick = { focusedTemplateId = spec.id }
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = palette.ribbonBorder)

                            // Bottom Live Selected Template Inspector + Confirm CTA
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.ribbonSurfaceElevated)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeSelection.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.ribbonIconDefault,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = activeSelection.description,
                                            fontSize = 11.5.sp,
                                            color = palette.ribbonIconMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Button(
                                        onClick = { onSelectTemplate(activeSelection) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WordBluePrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.testTag("template_selector_use_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Usar plantilla", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                if (activeSelection.highlights.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        activeSelection.highlights.forEach { badge ->
                                            Surface(
                                                color = palette.ribbonSurface,
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(1.dp, palette.ribbonBorder)
                                            ) {
                                                Text(
                                                    text = badge,
                                                    fontSize = 10.5.sp,
                                                    color = palette.ribbonAccentText,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
}

@Composable
private fun TemplateSelectorCard(
    spec: DocumentTemplateSpec,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        color = if (isSelected) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) palette.ribbonActiveBorder else palette.ribbonBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("tpl_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                TemplatePreviewThumbnail(
                    style = spec.previewStyle,
                    accentColor = Color(spec.accentColorArgb)
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = WordBluePrimary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(20.dp)
                            .background(Color.White, RoundedCornerShape(10.dp))
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = spec.title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ribbonIconDefault,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.subtitle,
                    fontSize = 10.5.sp,
                    color = palette.ribbonIconMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
