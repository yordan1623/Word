package com.example.presentation.start

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.lazy.items as lazyListItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.autosave.AutosaveDraftEntry
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AiProvider
import com.example.domain.model.DocumentSummary
import com.example.domain.model.DocumentTemplateCatalog
import com.example.domain.model.DocumentTemplateSpec
import com.example.domain.model.PeruvianFormType
import com.example.domain.model.TemplateCategory
import com.example.domain.model.TemplatePreviewStyle
import com.example.presentation.ai.AiSettingsPanelContent
import com.example.presentation.components.ConfirmDeleteDocumentDialog
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.presentation.state.AiAssistantUiState
import com.example.presentation.tramites.PeruvianFormsSection
import com.example.ui.theme.RibbonActiveBg
import com.example.ui.theme.RibbonActiveBorder
import com.example.ui.theme.RibbonBorder
import com.example.ui.theme.RibbonIconDefault
import com.example.ui.theme.RibbonIconMuted
import com.example.ui.theme.RibbonSurface
import com.example.ui.theme.RibbonSurfaceElevated
import com.example.ui.theme.WordBluePrimary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RecentFilterTab(val labelEs: String) {
    RECENT("Recientes"),
    PINNED("Anclados")
}

@Composable
fun WordStartScreen(
    recentDocuments: List<DocumentSummary>,
    autosaveDrafts: List<AutosaveDraftEntry> = emptyList(),
    searchQuery: String,
    hasActiveDocument: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCreateFromTemplate: (DocumentTemplateSpec) -> Unit,
    onOpenPeruvianForm: (PeruvianFormType) -> Unit = {},
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit = {},
    onImportDocx: () -> Unit = {},
    onBackupLibrary: () -> Unit = {},
    onRestoreLibrary: () -> Unit = {},
    onRecoverDraft: (String) -> Unit = {},
    onDismissDraft: (String) -> Unit = {},
    onOpenDocument: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onReturnToEditor: () -> Unit,
    aiState: AiAssistantUiState = AiAssistantUiState(),
    onValidateAndSaveAiKey: (String?, AiProvider, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onToggleAiRealtimeGrammar: (Boolean) -> Unit = {},
    onClearAiApiKey: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeSection by rememberSaveable { mutableStateOf(StartNavSection.HOME) }
    var selectedCategory by rememberSaveable { mutableStateOf(TemplateCategory.ALL) }
    var recentFilter by rememberSaveable { mutableStateOf(RecentFilterTab.RECENT) }
    var pendingDeleteDocId by rememberSaveable { mutableStateOf<String?>(null) }

    val pendingDeleteDoc = remember(pendingDeleteDocId, recentDocuments) {
        pendingDeleteDocId?.let { targetId -> recentDocuments.firstOrNull { it.id == targetId } }
    }
    val requestDeleteDocument: (String) -> Unit = { docId ->
        pendingDeleteDocId = docId
    }

    val filteredTemplates = remember(searchQuery, selectedCategory) {
        DocumentTemplateCatalog.filterTemplates(
            category = selectedCategory,
            query = searchQuery,
            includeBlankAlways = true
        )
    }

    val displayedRecents = remember(recentDocuments, recentFilter) {
        when (recentFilter) {
            RecentFilterTab.RECENT -> recentDocuments
            RecentFilterTab.PINNED -> recentDocuments.filter { it.isPinned }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(RibbonSurface)
    ) {
        val metrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)

        Row(modifier = Modifier.fillMaxSize()) {
            // LEFT COLUMN: Classic Microsoft Word Royal Blue Sidebar / Navigation Rail
            StartSidebarPanel(
                isExpandedLayout = metrics.useExpandedStartSidebar,
                expandedWidthDp = metrics.startSidebarWidthDp,
                activeSection = activeSection,
                recentDocuments = recentDocuments,
                hasActiveDocument = hasActiveDocument,
                onSelectSection = { activeSection = it },
                onOpenDocument = onOpenDocument,
                onOpenFullExplorer = { activeSection = StartNavSection.OPEN },
                onReturnToEditor = onReturnToEditor
            )

            // RIGHT / CENTRAL AREA: Search Bar, Featured Blank Doc, Template Grid & Recent Files
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(RibbonSurface)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
            ) {
                // Top Classic Office Search & Greeting Header (inline row on landscape/tablets)
                StartTopHeader(
                    activeSection = activeSection,
                    searchQuery = searchQuery,
                    isCompactHorizontal = metrics.isLandscapeViewport || metrics.useExpandedStartSidebar,
                    onSearchQueryChange = onSearchQueryChange
                )

                AnimatedContent(
                    targetState = activeSection,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "start_section_transition",
                    modifier = Modifier.weight(1f)
                ) { section ->
                    when (section) {
                        StartNavSection.HOME -> {
                            if (metrics.showTwoPaneStartDashboard) {
                                TwoPaneTabletHomeDashboard(
                                    gridColumns = metrics.startTemplateColumns,
                                    templates = filteredTemplates,
                                    selectedCategory = selectedCategory,
                                    onSelectCategory = { selectedCategory = it },
                                    autosaveDrafts = autosaveDrafts,
                                    recentDocuments = displayedRecents,
                                    recentFilter = recentFilter,
                                    onSelectRecentFilter = { recentFilter = it },
                                    onCreateFromTemplate = onCreateFromTemplate,
                                    onOpenTramites = { activeSection = StartNavSection.TRAMITES },
                                    onCreateAcademicDocument = onCreateAcademicDocument,
                                    onImportDocx = onImportDocx,
                                    onBackupLibrary = onBackupLibrary,
                                    onRestoreLibrary = onRestoreLibrary,
                                    onRecoverDraft = onRecoverDraft,
                                    onDismissDraft = onDismissDraft,
                                    onOpenDocument = onOpenDocument,
                                    onTogglePin = onTogglePin,
                                    onDeleteDocument = requestDeleteDocument,
                                    onOpenFullExplorer = { activeSection = StartNavSection.OPEN }
                                )
                            } else {
                                HomeDashboardContent(
                                    gridColumns = metrics.startTemplateColumns,
                                    templates = filteredTemplates,
                                    selectedCategory = selectedCategory,
                                    onSelectCategory = { selectedCategory = it },
                                    autosaveDrafts = autosaveDrafts,
                                    recentDocuments = displayedRecents,
                                    recentFilter = recentFilter,
                                    onSelectRecentFilter = { recentFilter = it },
                                    onCreateFromTemplate = onCreateFromTemplate,
                                    onOpenTramites = { activeSection = StartNavSection.TRAMITES },
                                    onCreateAcademicDocument = onCreateAcademicDocument,
                                    onImportDocx = onImportDocx,
                                    onBackupLibrary = onBackupLibrary,
                                    onRestoreLibrary = onRestoreLibrary,
                                    onRecoverDraft = onRecoverDraft,
                                    onDismissDraft = onDismissDraft,
                                    onOpenDocument = onOpenDocument,
                                    onTogglePin = onTogglePin,
                                    onDeleteDocument = requestDeleteDocument,
                                    onOpenFullExplorer = { activeSection = StartNavSection.OPEN }
                                )
                            }
                        }

                        StartNavSection.TRAMITES -> PeruvianFormsSection(
                            columns = if (metrics.widthDp >= 640f) 2 else 1,
                            onSelectForm = onOpenPeruvianForm
                        )

                        StartNavSection.NEW -> NewTemplateGalleryContent(
                            gridColumns = metrics.startTemplateColumns,
                            templates = filteredTemplates,
                            selectedCategory = selectedCategory,
                            onSelectCategory = { selectedCategory = it },
                            onCreateFromTemplate = onCreateFromTemplate,
                            onCreateAcademicDocument = onCreateAcademicDocument
                        )

                        StartNavSection.OPEN -> OpenExplorerContent(
                            columns = if (metrics.widthDp >= 680f) 2 else 1,
                            autosaveDrafts = autosaveDrafts,
                            documents = displayedRecents,
                            recentFilter = recentFilter,
                            onSelectRecentFilter = { recentFilter = it },
                            onImportDocx = onImportDocx,
                            onBackupLibrary = onBackupLibrary,
                            onRestoreLibrary = onRestoreLibrary,
                            onRecoverDraft = onRecoverDraft,
                            onDismissDraft = onDismissDraft,
                            onOpenDocument = onOpenDocument,
                            onTogglePin = onTogglePin,
                            onDeleteDocument = requestDeleteDocument,
                            onCreateBlank = {
                                onCreateFromTemplate(DocumentTemplateCatalog.templates.first())
                            }
                        )

                        StartNavSection.AI_SETTINGS -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            AiSettingsPanelContent(
                                aiState = aiState,
                                onValidateAndSave = onValidateAndSaveAiKey,
                                onToggleRealtimeGrammar = onToggleAiRealtimeGrammar,
                                onClearApiKey = onClearAiApiKey
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDeleteDoc != null) {
        ConfirmDeleteDocumentDialog(
            documentTitle = pendingDeleteDoc.title,
            onConfirm = {
                val idToDelete = pendingDeleteDoc.id
                pendingDeleteDocId = null
                onDeleteDocument(idToDelete)
            },
            onDismiss = { pendingDeleteDocId = null }
        )
    }
}

@Composable
private fun StartTopHeader(
    activeSection: StartNavSection,
    searchQuery: String,
    isCompactHorizontal: Boolean,
    onSearchQueryChange: (String) -> Unit
) {
    val heading = when (activeSection) {
        StartNavSection.HOME -> "Inicio"
        StartNavSection.TRAMITES -> "Trámites"
        StartNavSection.NEW -> "Nuevo documento"
        StartNavSection.OPEN -> "Abrir desde almacenamiento local"
        StartNavSection.AI_SETTINGS -> "Ajustes de API de IA"
    }

    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = "Buscar plantillas o documentos locales...",
                    fontSize = 13.sp,
                    color = RibbonIconMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Buscar",
                    tint = WordBluePrimary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Limpiar búsqueda",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = WordBluePrimary,
                unfocusedBorderColor = RibbonBorder,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = RibbonSurface
            ),
            modifier = fieldModifier.testTag("start_search_input")
        )
    }

    if (isCompactHorizontal) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(RibbonSurfaceElevated)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                ),
                color = RibbonIconDefault,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.55f, fill = false)
            )
            searchField(Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(RibbonSurfaceElevated)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                ),
                color = RibbonIconDefault
            )
            searchField(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TwoPaneTabletHomeDashboard(
    gridColumns: Int,
    templates: List<DocumentTemplateSpec>,
    selectedCategory: TemplateCategory,
    onSelectCategory: (TemplateCategory) -> Unit,
    autosaveDrafts: List<AutosaveDraftEntry>,
    recentDocuments: List<DocumentSummary>,
    recentFilter: RecentFilterTab,
    onSelectRecentFilter: (RecentFilterTab) -> Unit,
    onCreateFromTemplate: (DocumentTemplateSpec) -> Unit,
    onOpenTramites: () -> Unit,
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit,
    onImportDocx: () -> Unit,
    onBackupLibrary: () -> Unit,
    onRestoreLibrary: () -> Unit,
    onRecoverDraft: (String) -> Unit,
    onDismissDraft: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onOpenFullExplorer: () -> Unit
) {
    val blankSpec = DocumentTemplateCatalog.templates.first()

    Row(
        modifier = Modifier
            .fillMaxSize()
            .testTag("start_two_pane_tablet_dashboard")
    ) {
        // Left Pane: Blank Document CTA + Import .docx + Multi-column Template Gallery
        LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(gridColumns) }) {
                FeaturedQuickActionsRow(
                    onCreateBlank = { onCreateFromTemplate(blankSpec) },
                    onOpenTramites = onOpenTramites,
                    onCreateAcademicDocument = onCreateAcademicDocument,
                    onImportDocx = onImportDocx,
                    onBackupLibrary = onBackupLibrary,
                    onRestoreLibrary = onRestoreLibrary
                )
            }
            item(span = { GridItemSpan(gridColumns) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Plantillas profesionales",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = RibbonIconDefault
                    )
                    CategoryChipRow(
                        selectedCategory = selectedCategory,
                        onSelectCategory = onSelectCategory
                    )
                }
            }
            items(templates, key = { "tablet_tpl_${it.id}" }) { spec ->
                TemplateCardItem(
                    spec = spec,
                    onClick = { onCreateFromTemplate(spec) }
                )
            }
        }

        VerticalDivider(thickness = 1.dp, color = RibbonBorder)

        // Right Pane: Recovery Drafts (24h) + Recent & Pinned Files Panel always visible in Tablet Landscape
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .background(RibbonSurfaceElevated)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    RecentFilterTab.entries.forEach { tab ->
                        val selected = recentFilter == tab
                        Column(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onSelectRecentFilter(tab) }
                                .padding(vertical = 4.dp)
                                .testTag("recent_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.labelEs,
                                color = if (selected) WordBluePrimary else RibbonIconMuted,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 36.dp else 0.dp)
                                    .height(2.5.dp)
                                    .background(WordBluePrimary, RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onOpenFullExplorer,
                    modifier = Modifier.testTag("home_open_all_files")
                ) {
                    Text("Ver todos", color = WordBluePrimary, fontSize = 12.5.sp)
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (autosaveDrafts.isNotEmpty()) {
                    item(key = "tablet_recovery_header") {
                        AutosaveRecoverySectionHeader(count = autosaveDrafts.size)
                    }
                    lazyListItems(autosaveDrafts, key = { "tablet_draft_${it.id}" }) { draft ->
                        AutosaveDraftCard(
                            draft = draft,
                            onRecover = { onRecoverDraft(draft.id) },
                            onDismiss = { onDismissDraft(draft.id) }
                        )
                    }
                }

                if (recentDocuments.isEmpty()) {
                    item(key = "tablet_empty_recent") {
                        EmptyRecentFilesCard(isPinnedFilter = recentFilter == RecentFilterTab.PINNED)
                    }
                } else {
                    lazyListItems(recentDocuments, key = { "tablet_recent_${it.id}" }) { doc ->
                        RecentDocumentRowCard(
                            doc = doc,
                            canDelete = recentDocuments.size > 1,
                            onOpen = { onOpenDocument(doc.id) },
                            onTogglePin = { onTogglePin(doc.id, !doc.isPinned) },
                            onDelete = { onDeleteDocument(doc.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeDashboardContent(
    gridColumns: Int,
    templates: List<DocumentTemplateSpec>,
    selectedCategory: TemplateCategory,
    onSelectCategory: (TemplateCategory) -> Unit,
    autosaveDrafts: List<AutosaveDraftEntry>,
    recentDocuments: List<DocumentSummary>,
    recentFilter: RecentFilterTab,
    onSelectRecentFilter: (RecentFilterTab) -> Unit,
    onCreateFromTemplate: (DocumentTemplateSpec) -> Unit,
    onOpenTramites: () -> Unit,
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit,
    onImportDocx: () -> Unit,
    onBackupLibrary: () -> Unit,
    onRestoreLibrary: () -> Unit,
    onRecoverDraft: (String) -> Unit,
    onDismissDraft: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onOpenFullExplorer: () -> Unit
) {
    val blankSpec = DocumentTemplateCatalog.templates.first()

    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Featured Blank Document + Import .docx + Trámites & Academic Quick Actions
        item(span = { GridItemSpan(gridColumns) }) {
            FeaturedQuickActionsRow(
                onCreateBlank = { onCreateFromTemplate(blankSpec) },
                onOpenTramites = onOpenTramites,
                onCreateAcademicDocument = onCreateAcademicDocument,
                onImportDocx = onImportDocx,
                onBackupLibrary = onBackupLibrary,
                onRestoreLibrary = onRestoreLibrary
            )
        }

        // 24h Autosave Recovery Drafts Section (shown immediately when unsaved drafts exist)
        if (autosaveDrafts.isNotEmpty()) {
            item(span = { GridItemSpan(gridColumns) }) {
                AutosaveRecoverySectionHeader(count = autosaveDrafts.size)
            }
            items(
                items = autosaveDrafts,
                key = { "home_draft_${it.id}" },
                span = { GridItemSpan(gridColumns) }
            ) { draft ->
                AutosaveDraftCard(
                    draft = draft,
                    onRecover = { onRecoverDraft(draft.id) },
                    onDismiss = { onDismissDraft(draft.id) }
                )
            }
        }

        // Template Gallery Header & Category Filter Strip
        item(span = { GridItemSpan(gridColumns) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Plantillas profesionales",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RibbonIconDefault
                )
                CategoryChipRow(
                    selectedCategory = selectedCategory,
                    onSelectCategory = onSelectCategory
                )
            }
        }

        // Interactive Template Grid with Canvas Mini Previews
        items(templates, key = { it.id }) { spec ->
            TemplateCardItem(
                spec = spec,
                onClick = { onCreateFromTemplate(spec) }
            )
        }

        // Recent & Pinned Files Section Header
        item(span = { GridItemSpan(gridColumns) }) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RecentFilterTab.entries.forEach { tab ->
                            val selected = recentFilter == tab
                            Column(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectRecentFilter(tab) }
                                    .padding(vertical = 4.dp)
                                    .testTag("recent_tab_${tab.name.lowercase()}")
                            ) {
                                Text(
                                    text = tab.labelEs,
                                    color = if (selected) WordBluePrimary else RibbonIconMuted,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (selected) 36.dp else 0.dp)
                                        .height(2.5.dp)
                                        .background(WordBluePrimary, RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = onOpenFullExplorer,
                        modifier = Modifier.testTag("home_open_all_files")
                    ) {
                        Text("Ver todos", color = WordBluePrimary, fontSize = 12.5.sp)
                    }
                }
            }
        }

        if (recentDocuments.isEmpty()) {
            item(span = { GridItemSpan(gridColumns) }) {
                EmptyRecentFilesCard(isPinnedFilter = recentFilter == RecentFilterTab.PINNED)
            }
        } else {
            items(
                items = recentDocuments,
                key = { "recent_card_${it.id}" },
                span = { GridItemSpan(gridColumns) }
            ) { doc ->
                RecentDocumentRowCard(
                    doc = doc,
                    canDelete = recentDocuments.size > 1,
                    onOpen = { onOpenDocument(doc.id) },
                    onTogglePin = { onTogglePin(doc.id, !doc.isPinned) },
                    onDelete = { onDeleteDocument(doc.id) }
                )
            }
        }
    }
}

@Composable
private fun NewTemplateGalleryContent(
    gridColumns: Int,
    templates: List<DocumentTemplateSpec>,
    selectedCategory: TemplateCategory,
    onSelectCategory: (TemplateCategory) -> Unit,
    onCreateFromTemplate: (DocumentTemplateSpec) -> Unit,
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(gridColumns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(gridColumns) }) {
            AcademicQuickStartStrip(onCreateAcademicDocument = onCreateAcademicDocument)
        }
        item(span = { GridItemSpan(gridColumns) }) {
            CategoryChipRow(
                selectedCategory = selectedCategory,
                onSelectCategory = onSelectCategory
            )
        }
        items(templates, key = { "new_grid_${it.id}" }) { spec ->
            TemplateCardItem(
                spec = spec,
                onClick = { onCreateFromTemplate(spec) }
            )
        }
    }
}

@Composable
private fun OpenExplorerContent(
    columns: Int,
    autosaveDrafts: List<AutosaveDraftEntry>,
    documents: List<DocumentSummary>,
    recentFilter: RecentFilterTab,
    onSelectRecentFilter: (RecentFilterTab) -> Unit,
    onImportDocx: () -> Unit,
    onBackupLibrary: () -> Unit,
    onRestoreLibrary: () -> Unit,
    onRecoverDraft: (String) -> Unit,
    onDismissDraft: (String) -> Unit,
    onOpenDocument: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onCreateBlank: () -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { GridItemSpan(columns) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecentFilterTab.entries.forEach { tab ->
                            val selected = recentFilter == tab
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) RibbonActiveBg else Color.White,
                                border = BorderStroke(1.dp, if (selected) RibbonActiveBorder else RibbonBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectRecentFilter(tab) }
                            ) {
                                Text(
                                    text = tab.labelEs,
                                    color = if (selected) WordBluePrimary else RibbonIconDefault,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = onImportDocx,
                            modifier = Modifier.testTag("explorer_import_docx")
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Importar .docx", fontSize = 12.sp)
                        }
                        TextButton(onClick = onCreateBlank) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nuevo")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onBackupLibrary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("explorer_backup_library")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copia de seguridad", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onRestoreLibrary,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("explorer_restore_library")
                    ) {
                        Icon(Icons.Filled.SettingsBackupRestore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restaurar", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (autosaveDrafts.isNotEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                AutosaveRecoverySectionHeader(count = autosaveDrafts.size)
            }
            items(
                items = autosaveDrafts,
                key = { "explorer_draft_${it.id}" },
                span = { GridItemSpan(columns) }
            ) { draft ->
                AutosaveDraftCard(
                    draft = draft,
                    onRecover = { onRecoverDraft(draft.id) },
                    onDismiss = { onDismissDraft(draft.id) }
                )
            }
        }

        if (documents.isEmpty()) {
            item(span = { GridItemSpan(columns) }) {
                EmptyRecentFilesCard(isPinnedFilter = recentFilter == RecentFilterTab.PINNED)
            }
        } else {
            items(documents, key = { "explorer_${it.id}" }) { doc ->
                RecentDocumentRowCard(
                    doc = doc,
                    canDelete = documents.size > 1,
                    onOpen = { onOpenDocument(doc.id) },
                    onTogglePin = { onTogglePin(doc.id, !doc.isPinned) },
                    onDelete = { onDeleteDocument(doc.id) }
                )
            }
        }
    }
}

@Composable
private fun FeaturedQuickActionsRow(
    onCreateBlank: () -> Unit,
    onOpenTramites: () -> Unit,
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit,
    onImportDocx: () -> Unit,
    onBackupLibrary: () -> Unit,
    onRestoreLibrary: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FeaturedBlankBanner(onClick = onCreateBlank)

        // Quick-access Academic Formats (APA 7 & Vancouver) + Peruvian Trámites
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickFeatureMiniCard(
                title = "Trámites",
                subtitle = "Solicitud, Poder, DJ, CV",
                icon = Icons.AutoMirrored.Filled.Assignment,
                accentColor = Color(0xFF0F766E),
                testTag = "start_quick_tramites",
                onClick = onOpenTramites,
                modifier = Modifier.weight(1f)
            )
            QuickFeatureMiniCard(
                title = "APA 7",
                subtitle = "Carátula, 2,54 cm, citas",
                icon = Icons.Filled.School,
                accentColor = Color(0xFF1F497D),
                testTag = "start_quick_apa7",
                onClick = { onCreateAcademicDocument(AcademicFormatStyle.APA_7) },
                modifier = Modifier.weight(1f)
            )
            QuickFeatureMiniCard(
                title = "Vancouver",
                subtitle = "Citas (1), referencias",
                icon = Icons.Filled.School,
                accentColor = Color(0xFF7C3AED),
                testTag = "start_quick_vancouver",
                onClick = { onCreateAcademicDocument(AcademicFormatStyle.VANCOUVER) },
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color.White,
            border = BorderStroke(1.dp, RibbonBorder),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(onClick = onImportDocx)
                .testTag("start_import_docx_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(WordBluePrimary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.UploadFile,
                        contentDescription = "Importar archivo .docx",
                        tint = WordBluePrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Abrir / Importar archivo .docx",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = RibbonIconDefault
                    )
                    Text(
                        text = "Abre documentos de Microsoft Word o Google Docs desde tu dispositivo",
                        color = RibbonIconMuted,
                        fontSize = 11.5.sp,
                        maxLines = 2
                    )
                }
            }
        }

        // Offline Library Backup & Restore Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickFeatureMiniCard(
                title = "Copia de seguridad",
                subtitle = "Guardar todos tus docs",
                icon = Icons.Filled.Backup,
                accentColor = Color(0xFF1E6B52),
                testTag = "start_backup_library_button",
                onClick = onBackupLibrary,
                modifier = Modifier.weight(1f)
            )
            QuickFeatureMiniCard(
                title = "Restaurar",
                subtitle = "Recuperar sin sobrescribir",
                icon = Icons.Filled.SettingsBackupRestore,
                accentColor = Color(0xFF2B579A),
                testTag = "start_restore_library_button",
                onClick = onRestoreLibrary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AcademicQuickStartStrip(
    onCreateAcademicDocument: (AcademicFormatStyle) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickFeatureMiniCard(
            title = "Nuevo documento APA 7",
            subtitle = "Carátula, 2,54 cm, interlineado doble y referencias",
            icon = Icons.Filled.School,
            accentColor = Color(0xFF1F497D),
            testTag = "new_quick_apa7",
            onClick = { onCreateAcademicDocument(AcademicFormatStyle.APA_7) },
            modifier = Modifier.weight(1f)
        )
        QuickFeatureMiniCard(
            title = "Nuevo documento Vancouver",
            subtitle = "Citas numéricas en orden de aparición",
            icon = Icons.Filled.School,
            accentColor = Color(0xFF7C3AED),
            testTag = "new_quick_vancouver",
            onClick = { onCreateAcademicDocument(AcademicFormatStyle.VANCOUVER) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickFeatureMiniCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    color = accentColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = subtitle,
                color = RibbonIconMuted,
                fontSize = 10.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AutosaveRecoverySectionHeader(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Restore,
            contentDescription = "Recuperación automática",
            tint = Color(0xFFB45309),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Recuperación automática ($count)",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = RibbonIconDefault
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFFEF3C7)
        ) {
            Text(
                text = "Vigencia 24 h",
                color = Color(0xFF92400E),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun AutosaveDraftCard(
    draft: AutosaveDraftEntry,
    onRecover: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRecover)
            .testTag("recovery_draft_card_${draft.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFFEF3C7)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Borrador temporal",
                    tint = Color(0xFFB45309),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.title,
                    color = RibbonIconDefault,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (draft.previewSnippet.isNotBlank()) {
                    Text(
                        text = draft.previewSnippet,
                        color = RibbonIconMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "Autoguardado: ${draft.savedTimeLabelEs()} · ${draft.remainingLabelEs()}",
                    color = Color(0xFF92400E),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onRecover,
                colors = ButtonDefaults.buttonColors(containerColor = WordBluePrimary),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("recover_draft_${draft.id}")
            ) {
                Text("Recuperar", fontSize = 11.5.sp)
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_draft_${draft.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Descartar borrador temporal",
                    tint = RibbonIconMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FeaturedBlankBanner(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, WordBluePrimary.copy(alpha = 0.35f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("featured_blank_document")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(WordBluePrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Documento en blanco",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Documento en blanco",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = WordBluePrimary
                )
                Text(
                    text = "Crea una hoja nueva con cinta completa, reglas y tablas",
                    color = RibbonIconMuted,
                    fontSize = 12.sp,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun CategoryChipRow(
    selectedCategory: TemplateCategory,
    onSelectCategory: (TemplateCategory) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TemplateCategory.entries.forEach { category ->
            val selected = selectedCategory == category
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) WordBluePrimary else Color.White,
                border = BorderStroke(1.dp, if (selected) WordBluePrimary else RibbonBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onSelectCategory(category) }
                    .testTag("template_cat_${category.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = category.labelEs,
                        color = if (selected) Color.White else RibbonIconDefault,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun TemplateCardItem(
    spec: DocumentTemplateSpec,
    onClick: () -> Unit
) {
    val accent = Color(spec.accentColorArgb)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("template_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TemplatePreviewThumbnail(
                style = spec.previewStyle,
                accentColor = accent
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = spec.title,
                    color = RibbonIconDefault,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = spec.category.labelEs,
                    color = accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RecentDocumentRowCard(
    doc: DocumentSummary,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("start_recent_doc_${doc.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(WordBluePrimary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = WordBluePrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = doc.title,
                        color = RibbonIconDefault,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (doc.academicFormat != AcademicFormatStyle.NONE) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (doc.academicFormat == AcademicFormatStyle.APA_7) Color(0xFFE0ECFF) else Color(0xFFF3E8FF)
                        ) {
                            Text(
                                text = doc.academicFormat.labelEs,
                                color = if (doc.academicFormat == AcademicFormatStyle.APA_7) Color(0xFF1F497D) else Color(0xFF7C3AED),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = doc.previewSnippet,
                    color = RibbonIconMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dateFormat.format(Date(doc.updatedAt))} · ${doc.pageCount} pág · ${doc.tableCount} tab · ${doc.wordCount} pal.",
                    color = RibbonIconMuted.copy(alpha = 0.85f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.testTag("start_pin_${doc.id}")
            ) {
                Icon(
                    imageVector = if (doc.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (doc.isPinned) "Desfijar documento" else "Fijar documento",
                    tint = if (doc.isPinned) WordBluePrimary else RibbonIconMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("start_delete_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Eliminar documento",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRecentFilesCard(isPinnedFilter: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, RibbonBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = RibbonIconMuted,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = if (isPinnedFilter) "No tienes documentos anclados aún" else "No se encontraron archivos locales",
                color = RibbonIconDefault,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
            Text(
                text = if (isPinnedFilter) "Toca el icono de chincheta en cualquier documento para fijarlo." else "Selecciona una plantilla arriba para comenzar.",
                color = RibbonIconMuted,
                fontSize = 11.5.sp
            )
        }
    }
}
