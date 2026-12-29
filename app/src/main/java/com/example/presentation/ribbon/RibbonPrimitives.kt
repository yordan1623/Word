package com.example.presentation.ribbon

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalWordPalette

/**
 * Desktop Microsoft Word Ribbon group container with centered bottom caption
 * (e.g., "Fuente", "Estilos", "Párrafo", "Tablas", "Temas") and trailing vertical hairline.
 */
@Composable
fun RibbonGroupSection(
    title: String,
    showTrailingDivider: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalWordPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                content = content
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = title,
                color = palette.ribbonIconMuted,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        if (showTrailingDivider) {
            VerticalDivider(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .height(98.dp),
                thickness = 1.dp,
                color = palette.ribbonBorder
            )
        }
    }
}

@Composable
fun RibbonDropdownField(
    text: String,
    widthDp: Int,
    testTag: String,
    onClick: () -> Unit,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    badgeText: String? = null
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = palette.ribbonSurfaceElevated,
        border = BorderStroke(1.dp, palette.ribbonBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .width(widthDp.dp)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = text,
                color = palette.ribbonIconDefault,
                fontFamily = fontFamily,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeText != null) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = palette.ribbonActiveBg
                ) {
                    Text(
                        text = badgeText,
                        color = palette.ribbonAccentText,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = palette.ribbonIconMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun RibbonIconToggle(
    icon: ImageVector,
    active: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.ribbonActiveBg else Color.Transparent)
            .then(
                if (active) Modifier.border(1.5.dp, palette.ribbonActiveBorder, RoundedCornerShape(6.dp))
                else Modifier
            )
            .semantics { selected = active }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) palette.ribbonAccentText else palette.ribbonIconDefault,
                modifier = Modifier.size(18.dp)
            )
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (active) palette.ribbonActiveBorder else Color.Transparent)
            )
        }
    }
}

@Composable
fun RibbonTextToggle(
    label: String,
    active: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.ribbonActiveBg else Color.Transparent)
            .then(
                if (active) Modifier.border(1.5.dp, palette.ribbonActiveBorder, RoundedCornerShape(6.dp))
                else Modifier
            )
            .semantics { selected = active }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = if (active) palette.ribbonAccentText else palette.ribbonIconDefault,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (active) palette.ribbonActiveBorder else Color.Transparent)
            )
        }
    }
}

@Composable
fun RibbonColorSwatchButton(
    label: String,
    indicatorColor: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = palette.ribbonIconDefault,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(3.dp)
                    .background(indicatorColor, RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
fun RibbonLargeAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalWordPalette.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) palette.ribbonActiveBg else palette.ribbonSurfaceElevated,
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) palette.ribbonActiveBorder else palette.ribbonBorder
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) palette.ribbonAccentText else palette.ribbonIconDefault,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (active) palette.ribbonAccentText else palette.ribbonIconDefault,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                lineHeight = 13.sp
            )
        }
    }
}
