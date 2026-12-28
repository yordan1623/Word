package com.example.presentation.ribbon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DocumentFonts
import com.example.ui.theme.FontCategory
import com.example.ui.theme.LocalWordPalette

/**
 * Categorized Ribbon Font Family Picker allowing quick switching between
 * Sans-serif, Serif, and Monospace typefaces with live font previews.
 */
@Composable
fun FontFamilyPickerControl(
    selectedFontFamily: String,
    onSelectFontFamily: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalWordPalette.current
    var expanded by remember { mutableStateOf(false) }
    val activeSpec = remember(selectedFontFamily) { DocumentFonts.specOf(selectedFontFamily) }
    val groupedCatalog = remember { DocumentFonts.catalog.groupBy { it.category } }
    val pickerCd = stringResource(R.string.cd_font_family_picker)
    val selectedCd = stringResource(R.string.cd_font_selected)

    Box(modifier = modifier.semantics { contentDescription = pickerCd }) {
        RibbonDropdownField(
            text = activeSpec.displayName,
            widthDp = 122,
            testTag = "ribbon_font_family",
            fontFamily = DocumentFonts.resolve(activeSpec.id),
            badgeText = activeSpec.category.shortLabel,
            onClick = { expanded = true }
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = palette.ribbonSurfaceElevated,
            modifier = Modifier.width(284.dp)
        ) {
            // Header + Quick Category Switcher (Sans-serif / Serif / Monospace)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Familia tipográfica",
                    color = palette.ribbonIconMuted,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FontCategory.entries.forEach { category ->
                        val isCategoryActive = activeSpec.category == category
                        val previewFont = DocumentFonts.resolve(DocumentFonts.defaultFontFor(category))
                        val catTag = when (category) {
                            FontCategory.SANS_SERIF -> "font_cat_sans_serif"
                            FontCategory.SERIF -> "font_cat_serif"
                            FontCategory.MONOSPACE -> "font_cat_monospace"
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isCategoryActive) palette.ribbonActiveBg else palette.ribbonSurface,
                            border = BorderStroke(
                                width = if (isCategoryActive) 1.5.dp else 1.dp,
                                color = if (isCategoryActive) palette.ribbonActiveBorder else palette.ribbonBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    expanded = false
                                    onSelectFontFamily(DocumentFonts.defaultFontFor(category))
                                }
                                .testTag(catTag)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Ag",
                                    fontFamily = previewFont,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCategoryActive) palette.ribbonAccentText else palette.ribbonIconDefault
                                )
                                Text(
                                    text = category.label,
                                    fontSize = 10.sp,
                                    fontWeight = if (isCategoryActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isCategoryActive) palette.ribbonAccentText else palette.ribbonIconMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.ribbonBorder, thickness = 1.dp)

            // Categorized Font Families with Live Specimen Previews
            FontCategory.entries.forEachIndexed { categoryIndex, category ->
                if (categoryIndex > 0) {
                    HorizontalDivider(
                        color = palette.ribbonBorder.copy(alpha = 0.6f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }

                Text(
                    text = category.label.uppercase(),
                    color = palette.ribbonIconMuted,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp)
                )

                groupedCatalog[category].orEmpty().forEach { spec ->
                    val isSelected = spec.id.equals(activeSpec.id, ignoreCase = true)
                    val resolvedFamily = DocumentFonts.resolve(spec.id)
                    val optionTag = "font_option_${spec.id.lowercase().replace(' ', '_')}"

                    DropdownMenuItem(
                        modifier = Modifier
                            .background(if (isSelected) palette.ribbonActiveBg.copy(alpha = 0.55f) else Color.Transparent)
                            .testTag(optionTag),
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = spec.displayName,
                                    fontFamily = resolvedFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) palette.ribbonAccentText else palette.ribbonIconDefault,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = spec.sampleText,
                                    fontFamily = resolvedFamily,
                                    fontSize = 11.5.sp,
                                    color = palette.ribbonIconMuted,
                                    maxLines = 1
                                )
                            }
                        },
                        trailingIcon = {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = selectedCd,
                                    tint = palette.ribbonAccentText,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Spacer(Modifier.size(16.dp))
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelectFontFamily(spec.id)
                        }
                    )
                }
            }
        }
    }
}
