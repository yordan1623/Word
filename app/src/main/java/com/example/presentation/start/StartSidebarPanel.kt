package com.example.presentation.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DocumentSummary
import com.example.ui.theme.WordBlueDark
import com.example.ui.theme.WordBlueLight
import com.example.ui.theme.WordBlueOnPrimary
import com.example.ui.theme.WordBluePrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StartNavSection(val labelEs: String, val icon: ImageVector, val tag: String) {
    HOME("Inicio", Icons.Filled.Home, "start_nav_home"),
    TRAMITES("Trámites", Icons.AutoMirrored.Filled.Assignment, "start_nav_tramites"),
    NEW("Nuevo", Icons.Filled.AddCircleOutline, "start_nav_new"),
    OPEN("Abrir", Icons.Filled.FolderOpen, "start_nav_open"),
    AI_SETTINGS("Ajustes IA", Icons.Filled.AutoAwesome, "start_nav_ai_settings")
}

/**
 * Classic Microsoft Word Desktop Royal Blue Left Column (Backstage Sidebar).
 * Adapts smoothly between a full 248.dp desktop sidebar (with inline Recent Files list)
 * and a crisp 74.dp vertical Navigation Rail on compact mobile screens.
 */
@Composable
fun StartSidebarPanel(
    isExpandedLayout: Boolean,
    activeSection: StartNavSection,
    recentDocuments: List<DocumentSummary>,
    hasActiveDocument: Boolean,
    onSelectSection: (StartNavSection) -> Unit,
    onOpenDocument: (String) -> Unit,
    onOpenFullExplorer: () -> Unit,
    onReturnToEditor: () -> Unit,
    expandedWidthDp: Dp = 248.dp,
    modifier: Modifier = Modifier
) {
    val sidebarBrush = Brush.verticalGradient(
        colors = listOf(WordBlueDark, WordBluePrimary, Color(0xFF1A4378))
    )

    if (isExpandedLayout) {
        ExpandedDesktopSidebar(
            brush = sidebarBrush,
            widthDp = expandedWidthDp,
            activeSection = activeSection,
            recentDocuments = recentDocuments,
            hasActiveDocument = hasActiveDocument,
            onSelectSection = onSelectSection,
            onOpenDocument = onOpenDocument,
            onOpenFullExplorer = onOpenFullExplorer,
            onReturnToEditor = onReturnToEditor,
            modifier = modifier
        )
    } else {
        CompactMobileRail(
            brush = sidebarBrush,
            activeSection = activeSection,
            hasActiveDocument = hasActiveDocument,
            onSelectSection = onSelectSection,
            onOpenFullExplorer = onOpenFullExplorer,
            onReturnToEditor = onReturnToEditor,
            modifier = modifier
        )
    }
}

@Composable
private fun ExpandedDesktopSidebar(
    brush: Brush,
    widthDp: Dp,
    activeSection: StartNavSection,
    recentDocuments: List<DocumentSummary>,
    hasActiveDocument: Boolean,
    onSelectSection: (StartNavSection) -> Unit,
    onOpenDocument: (String) -> Unit,
    onOpenFullExplorer: () -> Unit,
    onReturnToEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }

    Column(
        modifier = modifier
            .width(widthDp)
            .fillMaxHeight()
            .background(brush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
            .padding(vertical = 12.dp)
    ) {
        // User & App Identity Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "W",
                    color = WordBlueOnPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WordStudio",
                    color = WordBlueOnPrimary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    text = "Espacio local · Room",
                    color = WordBlueOnPrimary.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        if (hasActiveDocument) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable(onClick = onReturnToEditor)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("start_return_editor_sidebar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver al editor",
                    tint = WordBlueOnPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Volver al documento",
                    color = WordBlueOnPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Primary Backstage Navigation (Inicio, Nuevo, Abrir)
        StartNavSection.entries.forEach { section ->
            val selected = activeSection == section
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelectSection(section) }
                    .padding(vertical = 10.dp, horizontal = 14.dp)
                    .testTag(section.tag),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) Color.White else Color.Transparent)
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = section.icon,
                    contentDescription = section.labelEs,
                    tint = WordBlueOnPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = section.labelEs,
                    color = WordBlueOnPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            color = Color.White.copy(alpha = 0.16f)
        )

        // Scrollable Recent Files List right inside Left Sidebar
        Text(
            text = "RECIENTES",
            color = WordBlueOnPrimary.copy(alpha = 0.65f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(recentDocuments.take(8), key = { it.id }) { doc ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenDocument(doc.id) }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                        .testTag("sidebar_recent_${doc.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Description,
                        contentDescription = null,
                        tint = WordBlueOnPrimary.copy(alpha = 0.88f),
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.title,
                            color = WordBlueOnPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dateFormat.format(Date(doc.updatedAt))} · ${doc.wordCount} pal.",
                            color = WordBlueOnPrimary.copy(alpha = 0.65f),
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    }
                    if (doc.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Fijado",
                            tint = Color(0xFF90CAF9),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Bottom Full Local Storage Explorer Trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .background(WordBlueLight.copy(alpha = 0.35f))
                .clickable(onClick = onOpenFullExplorer)
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("sidebar_full_explorer"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Storage,
                contentDescription = "Explorar archivos",
                tint = WordBlueOnPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Explorar archivos",
                color = WordBlueOnPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CompactMobileRail(
    brush: Brush,
    activeSection: StartNavSection,
    hasActiveDocument: Boolean,
    onSelectSection: (StartNavSection) -> Unit,
    onOpenFullExplorer: () -> Unit,
    onReturnToEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(brush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
            .width(72.dp)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Brand / User Avatar Emblem
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "W",
                color = WordBlueOnPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 19.sp
            )
        }

        Spacer(Modifier.height(10.dp))

        if (hasActiveDocument) {
            CompactRailItem(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = "Editor",
                selected = false,
                testTag = "start_return_editor_rail",
                onClick = onReturnToEditor
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                color = Color.White.copy(alpha = 0.18f)
            )
        }

        StartNavSection.entries.forEach { section ->
            CompactRailItem(
                icon = section.icon,
                label = section.labelEs,
                selected = activeSection == section,
                testTag = section.tag,
                onClick = { onSelectSection(section) }
            )
            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(12.dp))

        CompactRailItem(
            icon = Icons.Filled.Storage,
            label = "Local",
            selected = false,
            testTag = "rail_full_explorer",
            onClick = onOpenFullExplorer
        )
    }
}

@Composable
private fun CompactRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                    .background(Color.White)
            )
        }
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = WordBlueOnPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = WordBlueOnPrimary,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}
