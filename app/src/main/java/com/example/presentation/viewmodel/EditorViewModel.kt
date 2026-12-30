package com.example.presentation.viewmodel

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.data.ai.AiWritingAssistantEngine
import com.example.data.autosave.AutosaveService
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.LibraryBackupService
import com.example.data.backup.RestoreConflictPolicy
import com.example.data.backup.StagedLibraryBackup
import com.example.data.docx.DocxService
import com.example.data.media.ImportedImageAsset
import com.example.data.storage.ExportDocumentFormat
import com.example.data.storage.FolderSaveResult
import com.example.data.storage.StorageFolderService
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.domain.command.TextNavigationEngine
import com.example.domain.engine.AcademicCitationEngine
import com.example.domain.engine.DictationTextProcessor
import com.example.domain.engine.DocumentAnalysisEngine
import com.example.domain.engine.FormattingEngine
import com.example.domain.engine.ImageLayoutEngine
import com.example.domain.engine.PaginationEngine
import com.example.domain.engine.PeruvianDocumentGenerator
import com.example.domain.engine.PeruvianFormValidator
import com.example.domain.engine.TableEngine
import com.example.domain.engine.TocService
import com.example.domain.engine.UndoRedoManager
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AcademicSource
import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiProvider
import com.example.domain.model.AiResult
import com.example.domain.model.AiRewriteMode
import com.example.domain.model.AiServiceError
import com.example.domain.model.AiToneStyle
import com.example.domain.model.ApaCoverPageData
import com.example.domain.model.DividerBlock
import com.example.domain.model.DocumentBlock
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentTemplateCatalog
import com.example.domain.model.DocumentTemplateSpec
import com.example.domain.model.DocumentThemePreset
import com.example.domain.model.ImageBlock
import com.example.domain.model.ImageWrapMode
import com.example.domain.model.ListStyleType
import com.example.domain.model.MarginPreset
import com.example.domain.model.PageBreakBlock
import com.example.domain.model.PageOrientation
import com.example.domain.model.PageSizePreset
import com.example.domain.model.ParagraphBlock
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.PeruvianFormInput
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableCellPadding
import com.example.domain.model.TableRowModel
import com.example.domain.model.TableOfContentsBlock
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextScript
import com.example.domain.model.TextStyleFormat
import com.example.domain.model.TocEntry
import com.example.domain.model.TocLeaderStyle
import com.example.domain.model.ViewLayoutMode
import com.example.domain.repository.DocumentRepository
import com.example.presentation.state.ActiveSelection
import com.example.presentation.state.AppScreen
import com.example.presentation.state.EditorDialog
import com.example.presentation.state.EditorUiState
import com.example.presentation.state.EditorWorkspaceMode
import com.example.presentation.state.ReadingNavigationMode
import com.example.presentation.state.ReadingThemePreset
import com.example.presentation.state.RibbonTab
import com.example.presentation.state.SaveStatus
import com.example.presentation.state.TabletSidePanelTab
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(
    private val repository: DocumentRepository,
    initialDarkMode: Boolean = false,
    private val onPersistDarkMode: (Boolean) -> Unit = {},
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val docxService: DocxService? = null,
    private val autosaveService: AutosaveService? = null,
    private val storageFolderService: StorageFolderService? = null,
    private val backupService: LibraryBackupService? = null,
    private val aiService: AiWritingAssistantEngine? = null,
    private val liveGrammarDebounceMs: Long = 1500L,
    private val tocAutoUpdateDebounceMs: Long = 500L,
    private val tocHighlightDurationMs: Long = 1100L
) : ViewModel(), EditorCommandDispatcher {

    private val undoRedo = UndoRedoManager()
    private var initialLoadJob: Job? = null
    private var externalDocumentImported: Boolean = false
    private var pendingStagedBackup: StagedLibraryBackup? = null
    private var autosaveJob: Job? = null
    private var aiKeyValidationJob: Job? = null
    private var activeAiActionJob: Job? = null
    private var liveGrammarJob: Job? = null
    private var tocAutoRefreshJob: Job? = null
    private var tocHighlightJob: Job? = null
    private var lastLiveCheckedText: String? = null
    private var hasPendingTypingFormat: Boolean = false
    private var copiedRichPlainText: String? = null
    private var copiedRichRuns: List<TextRun>? = null
    private val librarySearchFlow = MutableStateFlow("")
    private val activeDocumentIdFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(buildInitialUiState(initialDarkMode))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    init {
        refreshAiConfigFromVault()
        observeLibrary()
        observeActiveRevisions()
        observeStateForConfigSurvival()
        loadInitialDocument()
        refreshAndPurgeAutosaveDrafts()
        refreshSavedFolderState()
    }

    private fun buildInitialUiState(initialDarkMode: Boolean): EditorUiState {
        val restoredScreen = savedStateHandle.get<String>(KEY_SCREEN)
            ?.let { runCatching { AppScreen.valueOf(it) }.getOrNull() }
            ?: AppScreen.START_HOME
        val restoredWorkspaceMode = savedStateHandle.get<String>(KEY_WORKSPACE_MODE)
            ?.let { runCatching { EditorWorkspaceMode.valueOf(it) }.getOrNull() }
            ?: EditorWorkspaceMode.STANDARD
        val restoredViewMode = savedStateHandle.get<String>(KEY_VIEW_MODE)
            ?.let { runCatching { ViewLayoutMode.valueOf(it) }.getOrNull() }
            ?: ViewLayoutMode.PRINT_LAYOUT
        val restoredZoom = (savedStateHandle.get<Int>(KEY_ZOOM_PERCENT) ?: 100).coerceIn(60, 200)
        val restoredTab = savedStateHandle.get<String>(KEY_ACTIVE_TAB)
            ?.let { runCatching { RibbonTab.valueOf(it) }.getOrNull() }
            ?: RibbonTab.HOME
        val restoredRibbonExpanded = savedStateHandle.get<Boolean>(KEY_RIBBON_EXPANDED) ?: true
        val restoredSidePanelVisible = savedStateHandle.get<Boolean>(KEY_SIDE_PANEL_VISIBLE) ?: true
        val restoredSidePanelTab = savedStateHandle.get<String>(KEY_SIDE_PANEL_TAB)
            ?.let { runCatching { TabletSidePanelTab.valueOf(it) }.getOrNull() }
            ?: TabletSidePanelTab.OUTLINE

        return EditorUiState(
            currentScreen = restoredScreen,
            workspaceMode = restoredWorkspaceMode,
            viewMode = restoredViewMode,
            zoomPercent = restoredZoom,
            activeTab = restoredTab,
            isRibbonExpanded = restoredRibbonExpanded,
            isTabletSidePanelVisible = restoredSidePanelVisible,
            tabletSidePanelTab = restoredSidePanelTab,
            isDarkMode = initialDarkMode,
            readingTheme = if (initialDarkMode) ReadingThemePreset.NIGHT else ReadingThemePreset.PAPER
        )
    }

    private fun observeStateForConfigSurvival() {
        viewModelScope.launch {
            _uiState.collect { state ->
                if (!state.isLoading) {
                    savedStateHandle[KEY_DOC_ID] = state.document.id
                    savedStateHandle[KEY_SCREEN] = state.currentScreen.name
                    savedStateHandle[KEY_WORKSPACE_MODE] = state.workspaceMode.name
                    savedStateHandle[KEY_VIEW_MODE] = state.viewMode.name
                    savedStateHandle[KEY_ZOOM_PERCENT] = state.zoomPercent
                    savedStateHandle[KEY_ACTIVE_TAB] = state.activeTab.name
                    savedStateHandle[KEY_RIBBON_EXPANDED] = state.isRibbonExpanded
                    savedStateHandle[KEY_SIDE_PANEL_VISIBLE] = state.isTabletSidePanelVisible
                    savedStateHandle[KEY_SIDE_PANEL_TAB] = state.tabletSidePanelTab.name
                    savedStateHandle[KEY_CURRENT_PAGE] = state.currentPageNumber
                    savedStateHandle[KEY_SEL_BLOCK_ID] = state.selection.blockId
                    savedStateHandle[KEY_SEL_CELL_ID] = state.selection.cellId
                    savedStateHandle[KEY_SEL_RANGE_END_CELL_ID] = state.selection.rangeEndCellId
                    savedStateHandle[KEY_SEL_START] = state.selection.startOffset
                    savedStateHandle[KEY_SEL_END] = state.selection.endOffset
                }
            }
        }
    }

    private fun observeLibrary() {
        viewModelScope.launch {
            librarySearchFlow
                .flatMapLatest { query -> repository.searchDocumentSummaries(query) }
                .catch { e ->
                    if (e !is IllegalStateException) throw e
                }
                .collect { summaries ->
                    _uiState.update { it.copy(savedDocuments = summaries) }
                }
        }
    }

    private fun observeActiveRevisions() {
        viewModelScope.launch {
            activeDocumentIdFlow
                .filterNotNull()
                .flatMapLatest { docId -> repository.observeRevisions(docId) }
                .catch { e ->
                    if (e !is IllegalStateException) throw e
                }
                .collect { revisions ->
                    _uiState.update { it.copy(currentRevisions = revisions) }
                }
        }
    }

    private fun loadInitialDocument() {
        initialLoadJob = viewModelScope.launch {
            val savedDocId = savedStateHandle.get<String>(KEY_DOC_ID)
            val savedSelection = savedStateHandle.get<String>(KEY_SEL_BLOCK_ID)?.let { blockId ->
                ActiveSelection(
                    blockId = blockId,
                    cellId = savedStateHandle.get<String>(KEY_SEL_CELL_ID),
                    rangeEndCellId = savedStateHandle.get<String>(KEY_SEL_RANGE_END_CELL_ID),
                    startOffset = savedStateHandle.get<Int>(KEY_SEL_START) ?: 0,
                    endOffset = savedStateHandle.get<Int>(KEY_SEL_END) ?: 0
                )
            }
            val savedPage = savedStateHandle.get<Int>(KEY_CURRENT_PAGE)

            val doc = savedDocId?.let { repository.getDocumentById(it) }
                ?: repository.ensureDefaultDocument()
            if (externalDocumentImported) return@launch
            applyLoadedDocument(
                doc = doc,
                restoredSelection = savedSelection?.takeIf { savedDocId == doc.id },
                restoredPageNumber = savedPage?.takeIf { savedDocId == doc.id }
            )
        }
    }

    private fun applyLoadedDocument(
        doc: DocumentModel,
        restoredSelection: ActiveSelection? = null,
        restoredPageNumber: Int? = null
    ) {
        undoRedo.clear()
        activeDocumentIdFlow.value = doc.id
        val firstParagraph = doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
        val viewMode = _uiState.value.viewMode
        val pages = PaginationEngine.paginate(doc, viewMode)
        val stats = DocumentAnalysisEngine.computeStats(doc, viewMode)

        // Validate restored selection against loaded blocks so rotation/process-restoration preserves exact caret
        val resolvedSelection = restoredSelection?.let { sel ->
            val targetBlock = doc.blocks.firstOrNull { it.id == sel.blockId }
            when (targetBlock) {
                is ParagraphBlock -> {
                    val maxLen = targetBlock.plainText.length
                    sel.copy(
                        cellId = null,
                        rangeEndCellId = null,
                        startOffset = sel.startOffset.coerceIn(0, maxLen),
                        endOffset = sel.endOffset.coerceIn(0, maxLen)
                    )
                }
                is TableBlock -> sel
                is ImageBlock -> sel.copy(cellId = null, rangeEndCellId = null, startOffset = 0, endOffset = 0)
                else -> null
            }
        } ?: ActiveSelection(
            blockId = firstParagraph?.id,
            startOffset = 0,
            endOffset = 0
        )

        val activeParagraph = doc.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == resolvedSelection.blockId }
            ?: firstParagraph

        val resolvedFormat = activeParagraph?.let {
            FormattingEngine.extractFormatForSelection(
                paragraph = it,
                startOffset = resolvedSelection.startOffset,
                endOffset = resolvedSelection.endOffset
            )
        } ?: TextStyleFormat()
        hasPendingTypingFormat = false

        _uiState.update { state ->
            state.copy(
                isLoading = false,
                document = doc,
                pages = pages,
                stats = stats,
                currentPageNumber = (restoredPageNumber ?: 1).coerceIn(1, pages.size.coerceAtLeast(1)),
                saveStatus = SaveStatus.SAVED,
                selection = resolvedSelection,
                activeFormat = resolvedFormat,
                activeParagraphStyle = activeParagraph?.styleType ?: ParagraphStyleType.NORMAL,
                activeAlignment = activeParagraph?.alignment ?: TextAlignment.LEFT,
                activeLineSpacing = activeParagraph?.lineSpacing ?: 1.15f,
                activeListType = activeParagraph?.listType ?: ListStyleType.NONE,
                canUndo = false,
                canRedo = false,
                activeDialog = EditorDialog.None,
                importedSourceFileName = if (state.document.id == doc.id) state.importedSourceFileName else null,
                originalDocxBackupPath = if (state.document.id == doc.id) state.originalDocxBackupPath else null,
                selectionCommandEpoch = if (restoredSelection != null) state.selectionCommandEpoch + 1L else state.selectionCommandEpoch
            )
        }
    }

    // --- Navigation & Ribbon ---

    fun selectTab(tab: RibbonTab) {
        if (tab == RibbonTab.FILE) {
            openFileBackstage()
            return
        }
        _uiState.update { state ->
            state.copy(activeTab = tab, isRibbonExpanded = true)
        }
    }

    fun toggleRibbonExpanded() {
        _uiState.update { it.copy(isRibbonExpanded = !it.isRibbonExpanded) }
    }

    fun toggleTabletSidePanel() {
        _uiState.update { it.copy(isTabletSidePanelVisible = !it.isTabletSidePanelVisible) }
    }

    fun selectTabletSidePanelTab(tab: TabletSidePanelTab) {
        _uiState.update { it.copy(tabletSidePanelTab = tab, isTabletSidePanelVisible = true) }
    }

    fun jumpToBlock(blockId: String) {
        val state = _uiState.value
        val targetBlock = state.document.blocks.firstOrNull { it.id == blockId } ?: return
        val resolvedPage = state.pages
            .firstOrNull { page -> page.blocks.any { it.id == targetBlock.id } }
            ?.pageNumber
            ?: state.currentPageNumber

        when (targetBlock) {
            is ParagraphBlock -> {
                val firstFmt = FormattingEngine.extractFormatForSelection(targetBlock, 0, 0)
                val nextHighlightEpoch = state.highlightEpoch + 1L
                _uiState.update { current ->
                    current.copy(
                        currentPageNumber = resolvedPage,
                        selection = ActiveSelection(
                            blockId = targetBlock.id,
                            startOffset = 0,
                            endOffset = 0
                        ),
                        activeFormat = firstFmt,
                        activeParagraphStyle = targetBlock.styleType,
                        activeAlignment = targetBlock.alignment,
                        activeLineSpacing = targetBlock.lineSpacing,
                        activeListType = targetBlock.listType,
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L,
                        highlightedBlockId = targetBlock.id,
                        highlightEpoch = nextHighlightEpoch
                    )
                }
                tocHighlightJob?.cancel()
                tocHighlightJob = viewModelScope.launch {
                    delay(tocHighlightDurationMs)
                    _uiState.update { current ->
                        if (current.highlightEpoch == nextHighlightEpoch) {
                            current.copy(highlightedBlockId = null)
                        } else {
                            current
                        }
                    }
                }
            }
            is TableOfContentsBlock -> {
                _uiState.update { current ->
                    current.copy(
                        currentPageNumber = resolvedPage,
                        selection = ActiveSelection(blockId = targetBlock.id, startOffset = 0, endOffset = 0),
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L
                    )
                }
            }
            is TableBlock -> {
                val firstCellId = targetBlock.rows.firstOrNull()?.cells?.firstOrNull()?.id
                _uiState.update { current ->
                    current.copy(
                        currentPageNumber = resolvedPage,
                        selection = ActiveSelection(
                            blockId = targetBlock.id,
                            cellId = firstCellId,
                            rangeEndCellId = null
                        ),
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L
                    )
                }
            }
            is ImageBlock -> {
                _uiState.update { current ->
                    current.copy(
                        currentPageNumber = resolvedPage,
                        selection = ActiveSelection(blockId = targetBlock.id),
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L
                    )
                }
            }
            else -> Unit
        }
    }

    fun dismissDialog() {
        if (_uiState.value.activeDialog is EditorDialog.RestoreBackupConfirmation) {
            pendingStagedBackup = null
        }
        _uiState.update { it.copy(activeDialog = EditorDialog.None) }
    }

    fun openDialog(dialog: EditorDialog) {
        _uiState.update { it.copy(activeDialog = dialog) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(statusToast = null) }
    }

    fun showToast(message: String) {
        postToast(message)
    }

    fun toggleDarkMode() {
        val next = !_uiState.value.isDarkMode
        onPersistDarkMode(next)
        _uiState.update { state ->
            state.copy(
                isDarkMode = next,
                readingTheme = if (next) ReadingThemePreset.NIGHT else ReadingThemePreset.PAPER,
                statusToast = if (next) "Modo oscuro activado para escritura nocturna" else "Modo claro activado"
            )
        }
    }

    // --- Unified Command Pattern Dispatcher (Keyboard Shortcuts, Touch Gestures, Context Menu, Ribbon) ---

    override fun dispatch(command: EditorCommand, source: CommandSource) {
        when (command) {
            EditorCommand.ToggleBold -> toggleBold()
            EditorCommand.ToggleItalic -> toggleItalic()
            EditorCommand.ToggleUnderline -> toggleUnderline()
            EditorCommand.ToggleStrikethrough -> toggleStrikethrough()
            EditorCommand.ClearFormatting -> clearFormatting()
            is EditorCommand.StepFontSize -> stepFontSize(command.deltaPt)
            is EditorCommand.ApplyHighlight -> setHighlightColor(command.colorArgb)

            EditorCommand.Undo -> undo()
            EditorCommand.Redo -> redo()

            EditorCommand.SaveDocument -> saveNow()
            EditorCommand.OpenFind -> openFindBar(focusReplace = false)
            EditorCommand.OpenReplace -> openFindBar(focusReplace = true)
            EditorCommand.SelectAll -> selectAllInActiveParagraph()
            EditorCommand.CopySelection -> captureSelectedRichRuns()
            EditorCommand.CutSelection -> cutActiveSelection()
            is EditorCommand.PasteText -> pastePlainText(command.text)

            EditorCommand.MoveToLineStart,
            EditorCommand.MoveToLineEnd,
            EditorCommand.MoveToDocumentStart,
            EditorCommand.MoveToDocumentEnd,
            EditorCommand.JumpWordLeft,
            EditorCommand.JumpWordRight -> executeNavigationCommand(command)

            is EditorCommand.SelectWordAtOffset -> selectWordAtOffset(command.blockId, command.offset)
            is EditorCommand.SelectParagraph -> selectParagraph(command.blockId)

            is EditorCommand.StepZoom -> stepZoom(command.deltaPercent)
            is EditorCommand.SetZoom -> setZoomPercent(command.percent)
            EditorCommand.ToggleFocusMode -> toggleFocusMode()
            EditorCommand.ToggleReadingMode -> toggleReadingMode()
            EditorCommand.ToggleDarkMode -> toggleDarkMode()
            EditorCommand.ToggleVoiceDictation -> requestToggleVoiceDictation()
            EditorCommand.ShowShortcutsHelp -> openDialog(EditorDialog.ShortcutsGuide)
        }
    }

    fun setDictatingState(isListening: Boolean) {
        _uiState.update { it.copy(isDictating = isListening) }
    }

    fun requestToggleVoiceDictation() {
        _uiState.update { it.copy(toggleDictationEpoch = it.toggleDictationEpoch + 1) }
    }

    /**
     * Inserts spoken words from Android SpeechRecognizer cleanly at the active caret or table cell,
     * applying smart spacing, punctuation replacement, sentence capitalization, and paragraph splits.
     */
    fun insertDictatedText(rawTranscript: String) {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) return

        val state = _uiState.value
        val sel = state.selection

        // If a table cell is currently active, append/insert dictated words into that cell
        if (sel.blockId != null && sel.cellId != null && sel.cellId != "caption") {
            mutateTableCell(sel.blockId, sel.cellId) { cell ->
                val result = DictationTextProcessor.insertTranscript(
                    existingText = cell.text,
                    selectionStart = cell.text.length,
                    selectionEnd = cell.text.length,
                    rawTranscript = trimmed
                )
                cell.copy(text = result.updatedText)
            }
            return
        }

        val targetId = resolveActiveParagraphId() ?: run {
            appendEmptyParagraphIfNeeded()
            resolveActiveParagraphId() ?: return
        }
        val paragraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return

        val insertion = DictationTextProcessor.insertTranscript(
            existingText = paragraph.plainText,
            selectionStart = sel.startOffset,
            selectionEnd = sel.endOffset,
            rawTranscript = trimmed
        )

        if (insertion.splitIntoNewParagraph) {
            splitParagraph(targetId, insertion.newCursorOffset)
            _uiState.update { it.copy(selectionCommandEpoch = it.selectionCommandEpoch + 1) }
            return
        }

        onParagraphTextChanged(
            blockId = targetId,
            newText = insertion.updatedText,
            selection = TextRange(insertion.newCursorOffset, insertion.newCursorOffset)
        )
        _uiState.update {
            it.copy(
                selectionCommandEpoch = it.selectionCommandEpoch + 1,
                isContextMenuVisible = false
            )
        }
    }

    fun showContextMenu() {
        _uiState.update { it.copy(isContextMenuVisible = true) }
    }

    fun dismissContextMenu() {
        _uiState.update { it.copy(isContextMenuVisible = false) }
    }

    fun openFindBar(focusReplace: Boolean = false) {
        _uiState.update { state ->
            state.copy(
                isSearchBarVisible = true,
                isContextMenuVisible = false,
                focusReplaceFieldEpoch = if (focusReplace) state.focusReplaceFieldEpoch + 1 else state.focusReplaceFieldEpoch,
                searchMatches = DocumentAnalysisEngine.findMatches(state.document, state.searchQuery)
            )
        }
    }

    fun selectedPlainText(): String {
        val state = _uiState.value
        val targetId = resolveActiveParagraphId() ?: return ""
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return ""
        val text = paragraph.plainText
        val start = minOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        val end = maxOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        return if (end > start) text.substring(start, end) else text
    }

    fun selectWordAtOffset(blockId: String, offset: Int) {
        val paragraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == blockId } ?: return
        val range = TextNavigationEngine.findWordRange(paragraph.plainText, offset)
        applyProgrammaticSelection(paragraph, range.first, range.last, showContextMenu = range.last > range.first)
    }

    fun selectParagraph(blockId: String) {
        val paragraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == blockId } ?: return
        applyProgrammaticSelection(paragraph, 0, paragraph.plainText.length, showContextMenu = paragraph.plainText.isNotEmpty())
    }

    fun selectAllInActiveParagraph() {
        val targetId = resolveActiveParagraphId() ?: return
        selectParagraph(targetId)
    }

    private fun executeNavigationCommand(command: EditorCommand) {
        val paragraphs = _uiState.value.document.blocks.filterIsInstance<ParagraphBlock>()
        if (paragraphs.isEmpty()) return

        val state = _uiState.value
        val activeId = resolveActiveParagraphId()
        val activeIdx = paragraphs.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
        val activeParagraph = paragraphs[activeIdx]
        val text = activeParagraph.plainText
        val currentOffset = state.selection.endOffset.coerceIn(0, text.length)

        when (command) {
            EditorCommand.MoveToDocumentStart -> {
                val first = paragraphs.first()
                applyProgrammaticSelection(first, 0, 0, showContextMenu = false)
            }
            EditorCommand.MoveToDocumentEnd -> {
                val last = paragraphs.last()
                applyProgrammaticSelection(last, last.plainText.length, last.plainText.length, showContextMenu = false)
            }
            EditorCommand.MoveToLineStart -> {
                val pos = TextNavigationEngine.findLineStart(text, currentOffset)
                applyProgrammaticSelection(activeParagraph, pos, pos, showContextMenu = false)
            }
            EditorCommand.MoveToLineEnd -> {
                val pos = TextNavigationEngine.findLineEnd(text, currentOffset)
                applyProgrammaticSelection(activeParagraph, pos, pos, showContextMenu = false)
            }
            EditorCommand.JumpWordLeft -> {
                if (currentOffset == 0 && activeIdx > 0) {
                    val prev = paragraphs[activeIdx - 1]
                    applyProgrammaticSelection(prev, prev.plainText.length, prev.plainText.length, showContextMenu = false)
                } else {
                    val pos = TextNavigationEngine.findPreviousWordOffset(text, currentOffset)
                    applyProgrammaticSelection(activeParagraph, pos, pos, showContextMenu = false)
                }
            }
            EditorCommand.JumpWordRight -> {
                if (currentOffset >= text.length && activeIdx < paragraphs.lastIndex) {
                    val next = paragraphs[activeIdx + 1]
                    applyProgrammaticSelection(next, 0, 0, showContextMenu = false)
                } else {
                    val pos = TextNavigationEngine.findNextWordOffset(text, currentOffset)
                    applyProgrammaticSelection(activeParagraph, pos, pos, showContextMenu = false)
                }
            }
            else -> Unit
        }
    }

    private fun captureSelectedRichRuns() {
        val targetId = resolveActiveParagraphId() ?: return
        val state = _uiState.value
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return
        val text = paragraph.plainText
        val start = minOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        val end = maxOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        if (end <= start) return
        val sliced = FormattingEngine.sliceRuns(paragraph.runs, start, end)
        copiedRichPlainText = sliced.joinToString("") { it.text }
        copiedRichRuns = sliced
    }

    private fun cutActiveSelection() {
        val targetId = resolveActiveParagraphId() ?: return
        val state = _uiState.value
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return
        val text = paragraph.plainText
        val start = minOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        val end = maxOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        if (end <= start) return

        captureSelectedRichRuns()
        val nextText = text.removeRange(start, end)
        onParagraphTextChanged(targetId, nextText, TextRange(start, start))
        _uiState.update { it.copy(selectionCommandEpoch = it.selectionCommandEpoch + 1, isContextMenuVisible = false) }
    }

    private fun pastePlainText(pasted: String) {
        if (pasted.isEmpty()) return
        val targetId = resolveActiveParagraphId() ?: return
        val state = _uiState.value
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return
        val text = paragraph.plainText
        val start = minOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)
        val end = maxOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, text.length)

        // If pasting runs copied/cut internally (e.g. moving a citation), preserve citationSourceId & styles
        val richRuns = copiedRichRuns
        if (richRuns != null && pasted == copiedRichPlainText && richRuns.any { it.citationSourceId != null }) {
            val prefixRuns = FormattingEngine.sliceRuns(paragraph.runs, 0, start)
            val suffixRuns = FormattingEngine.sliceRuns(paragraph.runs, end, text.length)
            val nextRuns = FormattingEngine.normalizeRuns(prefixRuns + richRuns + suffixRuns)
            val nextCursor = start + pasted.length
            mutateDocument { doc ->
                doc.copy(blocks = doc.blocks.map { blk ->
                    if (blk is ParagraphBlock && blk.id == targetId) {
                        blk.copy(runs = nextRuns)
                    } else blk
                })
            }
            _uiState.update {
                it.copy(
                    selection = ActiveSelection(blockId = targetId, startOffset = nextCursor, endOffset = nextCursor),
                    selectionCommandEpoch = it.selectionCommandEpoch + 1,
                    isContextMenuVisible = false
                )
            }
            return
        }

        val sanitized = pasted.replace("\r\n", " ").replace('\n', ' ')
        val nextText = text.substring(0, start) + sanitized + text.substring(end)
        val nextCursor = start + sanitized.length
        onParagraphTextChanged(targetId, nextText, TextRange(nextCursor, nextCursor))
        _uiState.update { it.copy(selectionCommandEpoch = it.selectionCommandEpoch + 1, isContextMenuVisible = false) }
    }

    private fun applyProgrammaticSelection(
        paragraph: ParagraphBlock,
        startOffset: Int,
        endOffset: Int,
        showContextMenu: Boolean
    ) {
        val clampedStart = startOffset.coerceIn(0, paragraph.plainText.length)
        val clampedEnd = endOffset.coerceIn(0, paragraph.plainText.length)
        hasPendingTypingFormat = false
        val formatAtSelection = FormattingEngine.extractFormatForSelection(paragraph, clampedStart, clampedEnd)
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(
                    blockId = paragraph.id,
                    cellId = null,
                    startOffset = clampedStart,
                    endOffset = clampedEnd
                ),
                activeFormat = formatAtSelection,
                activeParagraphStyle = paragraph.styleType,
                activeAlignment = paragraph.alignment,
                activeLineSpacing = paragraph.lineSpacing,
                activeListType = paragraph.listType,
                selectionCommandEpoch = state.selectionCommandEpoch + 1,
                isContextMenuVisible = showContextMenu
            )
        }
    }

    // --- Focus Mode & Reading Mode ---

    fun setWorkspaceMode(mode: EditorWorkspaceMode) {
        _uiState.update { state ->
            state.copy(
                workspaceMode = mode,
                isSearchBarVisible = if (mode != EditorWorkspaceMode.STANDARD) false else state.isSearchBarVisible,
                statusToast = when (mode) {
                    EditorWorkspaceMode.FOCUS -> "Modo Enfoque activado"
                    EditorWorkspaceMode.READING -> "Modo Lectura: edición bloqueada"
                    EditorWorkspaceMode.STANDARD -> null
                }
            )
        }
    }

    fun toggleFocusMode() {
        val next = if (_uiState.value.workspaceMode == EditorWorkspaceMode.FOCUS) {
            EditorWorkspaceMode.STANDARD
        } else {
            EditorWorkspaceMode.FOCUS
        }
        setWorkspaceMode(next)
    }

    fun toggleReadingMode() {
        val next = if (_uiState.value.workspaceMode == EditorWorkspaceMode.READING) {
            EditorWorkspaceMode.STANDARD
        } else {
            EditorWorkspaceMode.READING
        }
        setWorkspaceMode(next)
    }

    fun setReadingNavMode(navMode: ReadingNavigationMode) {
        _uiState.update { it.copy(readingNavMode = navMode) }
    }

    fun setReadingTheme(theme: ReadingThemePreset) {
        _uiState.update { it.copy(readingTheme = theme) }
    }

    fun stepReadingTextScale(delta: Float) {
        _uiState.update { state ->
            state.copy(readingTextScale = (state.readingTextScale + delta).coerceIn(0.85f, 1.55f))
        }
    }

    fun resetReadingTextScale() {
        _uiState.update { it.copy(readingTextScale = 1.08f) }
    }

    // --- Document Lifecycle (Local Room Storage) ---

    fun navigateToStartHome() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            if (_uiState.value.saveStatus == SaveStatus.UNSAVED) {
                repository.saveDocument(_uiState.value.document)
            }
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.START_HOME,
                    saveStatus = SaveStatus.SAVED,
                    activeDialog = EditorDialog.None
                )
            }
        }
    }

    fun returnToEditor() {
        _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
    }

    fun openFileBackstage() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.FILE_BACKSTAGE,
                isContextMenuVisible = false
            )
        }
    }

    fun closeFileBackstage() {
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.EDITOR,
                activeDialog = EditorDialog.None
            )
        }
    }

    fun createDocumentFromTemplate(spec: DocumentTemplateSpec) {
        viewModelScope.launch {
            val nextNum = (_uiState.value.savedDocuments.size + 1).coerceAtLeast(2)
            val created = DocumentTemplateCatalog.materializeDocument(spec, nextNum)
            repository.saveDocument(created)
            repository.saveRevisionSnapshot(created, "Creado desde ${spec.title}")
            applyLoadedDocument(created)
            _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
            postToast("Creado: ${created.title}")
        }
    }

    fun createNewDocument() {
        viewModelScope.launch {
            val nextNum = (_uiState.value.savedDocuments.size + 1).coerceAtLeast(2)
            val newDoc = repository.createBlankDocument("Documento$nextNum.docx")
            applyLoadedDocument(newDoc)
            _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
            postToast("Nuevo documento creado: ${newDoc.title}")
        }
    }

    fun createTemplateDocument() {
        viewModelScope.launch {
            val nextNum = (_uiState.value.savedDocuments.size + 1).coerceAtLeast(2)
            val template = repository.createTemplateDocument("Informe_Ejecutivo_$nextNum.docx")
            applyLoadedDocument(template)
            _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
            postToast("Plantilla guardada en Room: ${template.title}")
        }
    }

    // --- Formatos Peruanos (Trámites) ---

    fun createPeruvianFormDocument(input: PeruvianFormInput) {
        val validation = PeruvianFormValidator.validateAll(input)
        if (!validation.isValid) {
            postToast(validation.fieldErrors.values.firstOrNull() ?: "Completa los campos obligatorios.")
            return
        }
        viewModelScope.launch {
            val generated = PeruvianDocumentGenerator.generate(input)
            repository.saveDocument(generated)
            repository.saveRevisionSnapshot(generated, "Creado desde Trámites (${input.formType.titleEs})")
            applyLoadedDocument(generated)
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.EDITOR,
                    activeDialog = EditorDialog.None
                )
            }
            postToast("Formato generado: ${input.formType.titleEs}. Verifica los requisitos de la entidad antes de presentarlo.")
        }
    }

    // --- Formatos Académicos (APA 7 & Vancouver) y Gestor de Citas ---

    fun createAcademicDocument(
        style: AcademicFormatStyle,
        title: String,
        coverPage: ApaCoverPageData,
        includeCoverPage: Boolean
    ) {
        viewModelScope.launch {
            val created = AcademicCitationEngine.createAcademicDocument(
                style = style,
                title = title,
                coverPage = coverPage,
                includeCoverPage = includeCoverPage
            )
            repository.saveDocument(created)
            repository.saveRevisionSnapshot(created, "Documento ${style.labelEs} creado")
            applyLoadedDocument(created)
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.EDITOR,
                    activeTab = RibbonTab.REFERENCES,
                    activeDialog = EditorDialog.None
                )
            }
            postToast("Documento ${style.labelEs} listo para editar")
        }
    }

    fun openAcademicSetupDialog(
        createNewDocument: Boolean = false,
        initialStyle: AcademicFormatStyle? = null
    ) {
        val resolved = initialStyle ?: _uiState.value.document.academicConfig.style
        openDialog(
            EditorDialog.AcademicSetup(
                createNewDocument = createNewDocument,
                initialStyle = resolved
            )
        )
    }

    fun configureAcademicFormat(
        style: AcademicFormatStyle,
        coverPage: ApaCoverPageData,
        includeCoverPage: Boolean
    ) {
        mutateDocument { doc ->
            AcademicCitationEngine.applyAcademicFormat(
                document = doc,
                style = style,
                coverPage = coverPage,
                includeCoverPage = includeCoverPage
            )
        }
        _uiState.update { it.copy(activeDialog = EditorDialog.None) }
        postToast("Formato académico actualizado: ${style.labelEs}")
    }

    fun switchAcademicStyleQuick(style: AcademicFormatStyle) {
        val current = _uiState.value.document.academicConfig
        mutateDocument { doc ->
            AcademicCitationEngine.applyAcademicFormat(
                document = doc,
                style = style,
                coverPage = current.coverPage,
                includeCoverPage = current.includeCoverPage
            )
        }
        postToast("Estilo actualizado a ${style.labelEs}")
    }

    fun togglePageNumbers() {
        mutateDocument { doc ->
            val nextEnabled = !doc.pageSetup.showPageNumbers
            doc.copy(pageSetup = doc.pageSetup.copy(showPageNumbers = nextEnabled))
        }
        val enabled = _uiState.value.document.pageSetup.showPageNumbers
        postToast(if (enabled) "Numeración de páginas activada" else "Numeración de páginas oculta")
    }

    fun upsertAcademicSource(source: AcademicSource) {
        val validation = AcademicCitationEngine.validateSource(source)
        if (!validation.isValid) {
            postToast(validation.fieldErrors.values.first())
            return
        }
        mutateDocument { doc ->
            val existing = doc.academicConfig.sources
            val idx = existing.indexOfFirst { it.id == source.id }
            val nextSources = if (idx >= 0) {
                existing.toMutableList().apply { set(idx, source) }
            } else {
                existing + source
            }
            val effectiveStyle = if (doc.academicConfig.style == AcademicFormatStyle.NONE) {
                AcademicFormatStyle.APA_7
            } else {
                doc.academicConfig.style
            }
            doc.copy(
                academicConfig = doc.academicConfig.copy(
                    style = effectiveStyle,
                    sources = nextSources
                )
            )
        }
        postToast("Fuente guardada: ${source.authors} (${source.year})")
    }

    fun deleteAcademicSource(sourceId: String) {
        mutateDocument { doc ->
            val nextSources = doc.academicConfig.sources.filterNot { it.id == sourceId }
            val cleanedBlocks = doc.blocks.map { block ->
                if (block is ParagraphBlock && block.runs.any { it.citationSourceId == sourceId }) {
                    val remaining = block.runs.filterNot { it.citationSourceId == sourceId }
                    val fallbackFmt = block.runs.firstOrNull()?.format ?: TextStyleFormat()
                    block.copy(runs = FormattingEngine.normalizeRuns(remaining).ifEmpty { listOf(TextRun("", fallbackFmt)) })
                } else block
            }
            doc.copy(
                blocks = cleanedBlocks,
                academicConfig = doc.academicConfig.copy(sources = nextSources)
            )
        }
        postToast("Fuente eliminada y referencias actualizadas")
    }

    fun insertCitationAtCursor(sourceId: String, pageNumber: String? = null) {
        val targetId = resolveActiveParagraphId() ?: return
        val state = _uiState.value
        val activePara = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return
        // Avoid inserting citations inside auto-generated references blocks
        val safeTargetId = if (activePara.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX)) {
            state.document.blocks
                .filterIsInstance<ParagraphBlock>()
                .lastOrNull { !it.id.startsWith(AcademicCitationEngine.AUTO_REF_PREFIX) }
                ?.id ?: return
        } else {
            targetId
        }
        val safePara = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == safeTargetId } ?: return
        val offset = if (safeTargetId == state.selection.blockId) {
            state.selection.endOffset.coerceIn(0, safePara.plainText.length)
        } else {
            safePara.plainText.length
        }

        var newCursorOffset = offset
        mutateDocument { doc ->
            val ensuredDoc = if (doc.academicConfig.style == AcademicFormatStyle.NONE) {
                doc.copy(academicConfig = doc.academicConfig.copy(style = AcademicFormatStyle.APA_7))
            } else doc
            val (nextDoc, cursorAfter) = AcademicCitationEngine.insertCitation(
                document = ensuredDoc,
                blockId = safeTargetId,
                cursorOffset = offset,
                sourceId = sourceId,
                pageNumber = pageNumber
            )
            newCursorOffset = cursorAfter
            nextDoc
        }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = safeTargetId, startOffset = newCursorOffset, endOffset = newCursorOffset),
                selectionCommandEpoch = it.selectionCommandEpoch + 1
            )
        }
        postToast("Cita insertada y referencias actualizadas")
    }

    fun removeCitationOccurrence(blockId: String, runIndex: Int) {
        mutateDocument { doc ->
            AcademicCitationEngine.removeCitationOccurrence(doc, blockId, runIndex)
        }
        postToast("Cita eliminada y numeración actualizada")
    }

    fun moveParagraphBlock(blockId: String, delta: Int) {
        mutateDocument { doc ->
            AcademicCitationEngine.moveBlockAndSynchronize(doc, blockId, delta)
        }
        postToast("Párrafo reordenado y citas sincronizadas")
    }

    fun moveActiveParagraph(delta: Int) {
        val targetId = resolveActiveParagraphId() ?: return
        moveParagraphBlock(targetId, delta)
    }

    fun updateLibrarySearch(query: String) {
        librarySearchFlow.value = query
        _uiState.update { it.copy(librarySearchQuery = query) }
    }

    fun togglePinDocument(id: String, pinned: Boolean) {
        viewModelScope.launch {
            repository.togglePin(id, pinned)
        }
    }

    fun saveVersionSnapshot(label: String) {
        viewModelScope.launch {
            val doc = _uiState.value.document
            repository.saveDocument(doc)
            repository.saveRevisionSnapshot(doc, label)
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVED) }
            postToast("Instantánea guardada en Room")
        }
    }

    fun restoreRevision(revisionId: String) {
        viewModelScope.launch {
            val restored = repository.restoreRevision(revisionId) ?: return@launch
            applyLoadedDocument(restored)
            postToast("Versión restaurada desde Room")
        }
    }

    fun openDocumentById(id: String) {
        viewModelScope.launch {
            val doc = repository.getDocumentById(id) ?: return@launch
            applyLoadedDocument(doc)
            _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
            postToast("Abierto: ${doc.title}")
        }
    }

    fun duplicateCurrentDocument() {
        viewModelScope.launch {
            val current = _uiState.value.document
            val baseName = current.title.removeSuffix(".docx")
            val copyDoc = current.copy(
                id = UUID.randomUUID().toString(),
                title = "${baseName}_copia.docx",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveDocument(copyDoc)
            applyLoadedDocument(copyDoc)
            _uiState.update { it.copy(currentScreen = AppScreen.EDITOR) }
            postToast("Documento duplicado")
        }
    }

    fun renameCurrentDocument(newTitle: String) {
        val formattedTitle = if (newTitle.endsWith(".docx", ignoreCase = true)) newTitle else "$newTitle.docx"
        mutateDocument(recordHistory = false) { it.copy(title = formattedTitle) }
        saveNow()
        dismissDialog()
    }

    fun deleteDocumentById(id: String) {
        viewModelScope.launch {
            val currentId = _uiState.value.document.id
            repository.deleteDocument(id)
            autosaveService?.deleteDraft(id)
            refreshAutosaveDraftsInternal()
            if (id == currentId) {
                val fallback = repository.ensureDefaultDocument()
                applyLoadedDocument(fallback)
            }
            postToast("Documento eliminado")
        }
    }

    fun saveNow() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVING) }
            val currentDoc = _uiState.value.document
            repository.saveDocument(currentDoc)
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVED) }
            postToast("Guardado localmente")
        }
    }

    /**
     * Silently flushes any pending edits to local Room storage AND updates the 24-hour
     * private autosave recovery draft whenever the activity pauses/backgrounds.
     */
    fun flushPendingSave() {
        val state = _uiState.value
        if (state.isLoading) return
        val hasUnsavedChanges = state.saveStatus != SaveStatus.SAVED || autosaveJob?.isActive == true
        autosaveJob?.cancel()
        val snapshot = state.document
        viewModelScope.launch {
            if (hasUnsavedChanges) {
                repository.saveDocument(snapshot)
                autosaveService?.saveDraft(snapshot)
                refreshAutosaveDraftsInternal()
                _uiState.update { current ->
                    if (current.document.id == snapshot.id) current.copy(saveStatus = SaveStatus.SAVED) else current
                }
            } else if (state.currentScreen == AppScreen.EDITOR && autosaveService != null) {
                // Keep existing draft timestamp fresh only if already tracked in recovery index
                val tracked = _uiState.value.autosaveDrafts.any { it.id == snapshot.id }
                if (tracked) {
                    autosaveService.saveDraft(snapshot)
                    refreshAutosaveDraftsInternal()
                }
            }
        }
    }

    /**
     * Synchronously (within the caller's coroutine) persists any unsaved edits of the active
     * document before switching to an externally opened or newly imported document.
     */
    private suspend fun persistPendingChangesIfNeeded() {
        val state = _uiState.value
        if (state.isLoading) return
        val hasUnsavedChanges = state.saveStatus != SaveStatus.SAVED || autosaveJob?.isActive == true
        autosaveJob?.cancel()
        if (!hasUnsavedChanges) return
        val snapshot = state.document
        runCatching {
            repository.saveDocument(snapshot)
            autosaveService?.saveDraft(snapshot)
            refreshAutosaveDraftsInternal()
        }
        _uiState.update { current ->
            if (current.document.id == snapshot.id) current.copy(saveStatus = SaveStatus.SAVED) else current
        }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(1100L)
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVING) }
            val snapshot = _uiState.value.document
            repository.saveDocument(snapshot)
            autosaveService?.saveDraft(snapshot)
            refreshAutosaveDraftsInternal()
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVED) }
        }
    }

    // --- 24h Autosave Recovery, .docx Import/Export & SAF Folder Storage ---

    fun onAppResumed() {
        refreshAndPurgeAutosaveDrafts()
        refreshSavedFolderState()
    }

    fun refreshAndPurgeAutosaveDrafts() {
        if (autosaveService == null) return
        viewModelScope.launch {
            refreshAutosaveDraftsInternal()
        }
    }

    private suspend fun refreshAutosaveDraftsInternal() {
        val service = autosaveService ?: return
        val activeDrafts = service.listActiveDrafts()
        _uiState.update { it.copy(autosaveDrafts = activeDrafts) }
    }

    fun recoverAutosaveDraft(draftId: String) {
        val service = autosaveService ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyFileOperation = true) }
            val recovered = service.loadDraftDocument(draftId)
            refreshAutosaveDraftsInternal()
            if (recovered == null) {
                _uiState.update { it.copy(isBusyFileOperation = false) }
                postToast("El borrador expiró o ya no está disponible")
                return@launch
            }
            repository.saveDocument(recovered)
            applyLoadedDocument(recovered)
            _uiState.update {
                it.copy(
                    currentScreen = AppScreen.EDITOR,
                    isBusyFileOperation = false
                )
            }
            postToast("Borrador recuperado: ${recovered.title}")
        }
    }

    fun dismissAutosaveDraft(draftId: String) {
        val service = autosaveService ?: return
        viewModelScope.launch {
            service.deleteDraft(draftId)
            refreshAutosaveDraftsInternal()
            postToast("Borrador temporal descartado")
        }
    }

    fun importDocxFromUri(uri: Uri) {
        val service = docxService ?: run {
            postToast("Servicio .docx no disponible")
            return
        }
        // Cancel any queued autosave timer immediately so we persist deterministically before replacing state.
        autosaveJob?.cancel()
        viewModelScope.launch {
            persistPendingChangesIfNeeded()
            _uiState.update { it.copy(isBusyFileOperation = true) }
            val result = service.importFromUri(uri)
            val importedDoc = result.document
            if (!result.isSuccess || importedDoc == null) {
                _uiState.update { it.copy(isBusyFileOperation = false) }
                postToast(result.errorMessage ?: "No se pudo abrir el archivo Word (.docx).")
                return@launch
            }
            externalDocumentImported = true
            initialLoadJob?.cancel()
            repository.saveDocument(importedDoc)
            applyLoadedDocument(importedDoc)
            val backupDisplayName = result.originalBackupPath?.substringAfterLast('/')
            _uiState.update { state ->
                state.copy(
                    currentScreen = AppScreen.EDITOR,
                    isBusyFileOperation = false,
                    importedSourceFileName = result.originalFileName ?: importedDoc.title,
                    originalDocxBackupPath = result.originalBackupPath,
                    activeDialog = EditorDialog.ImportWarningNotice(
                        documentTitle = importedDoc.title,
                        warnings = result.warnings,
                        backupFileName = backupDisplayName
                    )
                )
            }
            postToast(
                if (result.warnings.isNotEmpty()) {
                    "Importado con avisos (copia original respaldada)"
                } else {
                    "Importado: ${importedDoc.title} (respaldo original creado)"
                }
            )
        }
    }

    // --- Full Local Library Backup & Restore (Zero-Overwrite Without Confirmation) ---

    fun suggestedBackupFileName(): String {
        return backupService?.suggestedBackupFileName()
            ?: "WordStudio_Respaldo.zip"
    }

    fun exportLibraryBackupToUri(uri: Uri) {
        val service = backupService ?: run {
            postToast("Servicio de copia de seguridad no disponible")
            return
        }
        autosaveJob?.cancel()
        viewModelScope.launch {
            persistPendingChangesIfNeeded()
            _uiState.update { it.copy(isBusyFileOperation = true) }
            val allDocs = repository.getAllDocumentsForBackup()
            val result = service.exportBackupToUri(uri, allDocs)
            _uiState.update { it.copy(isBusyFileOperation = false) }
            if (result.isSuccess) {
                val docLabel = if (result.documentCount == 1) "1 documento" else "${result.documentCount} documentos"
                val fileSuffix = result.fileName?.let { " ($it)" }.orEmpty()
                postToast("Copia de seguridad guardada: $docLabel$fileSuffix")
            } else {
                postToast(result.errorMessage ?: "No se pudo guardar la copia de seguridad.")
            }
        }
    }

    fun inspectBackupFromUri(uri: Uri) {
        val service = backupService ?: run {
            postToast("Servicio de restauración no disponible")
            return
        }
        autosaveJob?.cancel()
        viewModelScope.launch {
            persistPendingChangesIfNeeded()
            _uiState.update { it.copy(isBusyFileOperation = true) }
            val existingDocs = repository.getAllDocumentsForBackup()
            val inspection = service.inspectBackupFromUri(uri, existingDocs)
            val staged = inspection.staged
            if (!inspection.isSuccess || staged == null) {
                _uiState.update { it.copy(isBusyFileOperation = false) }
                postToast(inspection.errorMessage ?: "No se pudo leer la copia de seguridad.")
                return@launch
            }

            if (staged.hasConflicts) {
                // Hold staged backup in memory and ask for explicit user confirmation before touching Room.
                pendingStagedBackup = staged
                _uiState.update { state ->
                    state.copy(
                        isBusyFileOperation = false,
                        activeDialog = EditorDialog.RestoreBackupConfirmation(
                            sourceLabel = staged.sourceLabel,
                            backupCreatedAt = staged.createdAt,
                            totalDocuments = staged.totalCount,
                            newDocumentCount = staged.newEntries.size,
                            conflictingTitles = staged.conflictEntries.map { it.snapshot.document.title }
                        )
                    )
                }
            } else {
                // No existing documents collide; restore new documents safely without overwriting anything.
                val restoreResult = service.commitStagedBackup(
                    staged = staged,
                    policy = RestoreConflictPolicy.SKIP_CONFLICTS,
                    existingDocuments = existingDocs,
                    repository = repository
                )
                _uiState.update { it.copy(isBusyFileOperation = false) }
                postToast(buildRestoreSummaryMessage(restoreResult))
            }
        }
    }

    fun confirmRestoreBackup(policy: RestoreConflictPolicy) {
        val service = backupService ?: run {
            dismissDialog()
            postToast("Servicio de restauración no disponible")
            return
        }
        val staged = pendingStagedBackup ?: run {
            dismissDialog()
            return
        }
        pendingStagedBackup = null
        autosaveJob?.cancel()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusyFileOperation = true,
                    activeDialog = EditorDialog.None
                )
            }
            val existingDocs = repository.getAllDocumentsForBackup()
            val activeDocId = _uiState.value.document.id
            val restoreResult = service.commitStagedBackup(
                staged = staged,
                policy = policy,
                existingDocuments = existingDocs,
                repository = repository
            )
            val replacementId = restoreResult.replacedDocumentIdMap[activeDocId]
            if (replacementId != null) {
                repository.getDocumentById(replacementId)?.let { refreshed ->
                    applyLoadedDocument(refreshed)
                }
            }
            _uiState.update { it.copy(isBusyFileOperation = false) }
            postToast(buildRestoreSummaryMessage(restoreResult))
        }
    }

    fun cancelPendingBackupRestore() {
        pendingStagedBackup = null
        _uiState.update { it.copy(activeDialog = EditorDialog.None) }
    }

    private fun buildRestoreSummaryMessage(result: BackupRestoreResult): String {
        if (result.totalWrittenCount == 0 && result.skippedCount > 0) {
            return "Restauración finalizada: se conservaron los ${result.skippedCount} documentos existentes."
        }
        val parts = mutableListOf<String>()
        if (result.restoredNewCount > 0) {
            parts.add(
                if (result.restoredNewCount == 1) "1 nuevo" else "${result.restoredNewCount} nuevos"
            )
        }
        if (result.copiedCount > 0) {
            parts.add(
                if (result.copiedCount == 1) "1 como copia" else "${result.copiedCount} como copias"
            )
        }
        if (result.overwrittenCount > 0) {
            parts.add(
                if (result.overwrittenCount == 1) "1 sobrescrito" else "${result.overwrittenCount} sobrescritos"
            )
        }
        if (result.skippedCount > 0) {
            parts.add(
                if (result.skippedCount == 1) "1 omitido" else "${result.skippedCount} omitidos"
            )
        }
        return "Copia restaurada: ${parts.joinToString(", ")}."
    }

    fun refreshSavedFolderState() {
        val service = storageFolderService ?: return
        val validFolder = service.getValidSavedFolder()
        _uiState.update { it.copy(savedFolderInfo = validFolder) }
    }

    fun onFolderSelected(treeUri: Uri) {
        val service = storageFolderService ?: return
        val info = service.persistSelectedFolder(treeUri)
        _uiState.update { it.copy(savedFolderInfo = info) }
        if (info != null) {
            postToast("Carpeta de destino: ${info.displayName}")
        }
    }

    fun openSaveDocumentDialog() {
        refreshSavedFolderState()
        openDialog(EditorDialog.SaveDocumentAs)
    }

    fun saveDocumentToSelectedFolder(
        fileNameInput: String,
        format: ExportDocumentFormat,
        onNeedFolderSelection: () -> Unit
    ) {
        val service = storageFolderService ?: run {
            postToast("Selector de carpetas no disponible")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyFileOperation = true, saveStatus = SaveStatus.SAVING) }
            val currentDoc = _uiState.value.document
            val result = service.saveDocumentToFolder(
                fileNameInput = fileNameInput,
                format = format,
                document = currentDoc
            )
            when (result) {
                is FolderSaveResult.Success -> {
                    val updatedDoc = if (format == ExportDocumentFormat.DOCX) {
                        currentDoc.copy(
                            title = result.fileName,
                            updatedAt = System.currentTimeMillis()
                        )
                    } else {
                        currentDoc.copy(updatedAt = System.currentTimeMillis())
                    }
                    repository.saveDocument(updatedDoc)
                    autosaveService?.markSavedAndRemoveDraft(updatedDoc.id)
                    refreshAutosaveDraftsInternal()
                    _uiState.update { state ->
                        state.copy(
                            document = updatedDoc,
                            isBusyFileOperation = false,
                            saveStatus = SaveStatus.SAVED,
                            activeDialog = EditorDialog.None
                        )
                    }
                    postToast(
                        if (result.backupFileName != null) {
                            "Guardado: ${result.fileName} (original respaldado como ${result.backupFileName})"
                        } else {
                            "Guardado: ${result.fileName} en ${result.folderDisplayName}"
                        }
                    )
                }
                is FolderSaveResult.NeedsFolderSelection -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusyFileOperation = false,
                            savedFolderInfo = null,
                            saveStatus = SaveStatus.UNSAVED
                        )
                    }
                    postToast(result.reason)
                    onNeedFolderSelection()
                }
                is FolderSaveResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            isBusyFileOperation = false,
                            saveStatus = SaveStatus.UNSAVED
                        )
                    }
                    postToast(result.message)
                }
            }
        }
    }

    // --- Undo / Redo ---

    fun undo() {
        val current = _uiState.value.document
        val restored = undoRedo.undo(current) ?: return
        hasPendingTypingFormat = false
        applyMutatedDocument(restored)
        syncToolbarStateFromDocument(restored)
    }

    fun redo() {
        val current = _uiState.value.document
        val restored = undoRedo.redo(current) ?: return
        hasPendingTypingFormat = false
        applyMutatedDocument(restored)
        syncToolbarStateFromDocument(restored)
    }

    // --- Paragraph Editing & Selection ---

    fun onParagraphSelectionChanged(blockId: String, selection: TextRange) {
        val state = _uiState.value
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == blockId } ?: return

        // If Format Painter is armed, apply captured format immediately to this paragraph!
        val painter = state.formatPainterFormat
        if (painter != null) {
            hasPendingTypingFormat = false
            mutateDocument { doc ->
                doc.copy(blocks = doc.blocks.map { blk ->
                    if (blk is ParagraphBlock && blk.id == blockId) {
                        FormattingEngine.applyInlineFormat(blk, selection.start, selection.end) { painter }
                    } else blk
                })
            }
            _uiState.update {
                it.copy(
                    selection = ActiveSelection(
                        blockId = blockId,
                        cellId = null,
                        startOffset = selection.start,
                        endOffset = selection.end
                    ),
                    activeFormat = painter,
                    activeParagraphStyle = paragraph.styleType,
                    activeAlignment = paragraph.alignment,
                    activeLineSpacing = paragraph.lineSpacing,
                    activeListType = paragraph.listType,
                    formatPainterFormat = null
                )
            }
            postToast("Formato aplicado")
            return
        }

        val clampedStart = selection.start.coerceIn(0, paragraph.plainText.length)
        val clampedEnd = selection.end.coerceIn(0, paragraph.plainText.length)
        val isSameCollapsedSpot = state.selection.blockId == blockId &&
            state.selection.cellId == null &&
            state.selection.startOffset == clampedStart &&
            state.selection.endOffset == clampedEnd &&
            clampedStart == clampedEnd

        // Do not overwrite an explicit user toggle (B/I/U) at the exact same collapsed caret
        // when Android IME composition or focus-regain fires a redundant selection callback.
        if (isSameCollapsedSpot && hasPendingTypingFormat) {
            return
        }

        hasPendingTypingFormat = false
        val formatAtSelection = FormattingEngine.extractFormatForSelection(
            paragraph = paragraph,
            startOffset = clampedStart,
            endOffset = clampedEnd
        )
        _uiState.update {
            it.copy(
                selection = ActiveSelection(
                    blockId = blockId,
                    cellId = null,
                    startOffset = clampedStart,
                    endOffset = clampedEnd
                ),
                activeFormat = formatAtSelection,
                activeParagraphStyle = paragraph.styleType,
                activeAlignment = paragraph.alignment,
                activeLineSpacing = paragraph.lineSpacing,
                activeListType = paragraph.listType
            )
        }
    }

    fun onParagraphTextChanged(blockId: String, newText: String, selection: TextRange) {
        val stateBefore = _uiState.value
        val activeFormat = stateBefore.activeFormat
        val previousParagraph = stateBefore.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == blockId }
        val isDeletion = previousParagraph != null && newText.length < previousParagraph.plainText.length
        val clampedStart = selection.start.coerceIn(0, newText.length)
        val clampedEnd = selection.end.coerceIn(0, newText.length)

        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == blockId) {
                    val updated = FormattingEngine.updateParagraphText(
                        paragraph = blk,
                        newText = newText,
                        activeTypingFormat = activeFormat,
                        newCursorOffset = clampedEnd
                    )
                    if (newText.isEmpty()) {
                        updated.copy(runs = listOf(TextRun("", activeFormat)))
                    } else {
                        updated
                    }
                } else blk
            })
        }

        hasPendingTypingFormat = false
        val updatedParagraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == blockId }

        // When deleting (e.g. Backspace across a bold/normal boundary), immediately resync B/I/U
        // to the run now under the caret; when typing, keep the active typing format synced.
        val resolvedFormat = when {
            updatedParagraph == null -> activeFormat
            newText.isEmpty() -> activeFormat
            isDeletion || clampedStart != clampedEnd -> FormattingEngine.extractFormatForSelection(
                paragraph = updatedParagraph,
                startOffset = clampedStart,
                endOffset = clampedEnd
            )
            else -> activeFormat
        }

        _uiState.update {
            it.copy(
                selection = ActiveSelection(
                    blockId = blockId,
                    cellId = null,
                    startOffset = clampedStart,
                    endOffset = clampedEnd
                ),
                activeFormat = resolvedFormat,
                activeParagraphStyle = updatedParagraph?.styleType ?: it.activeParagraphStyle,
                activeAlignment = updatedParagraph?.alignment ?: it.activeAlignment,
                activeLineSpacing = updatedParagraph?.lineSpacing ?: it.activeLineSpacing,
                activeListType = updatedParagraph?.listType ?: it.activeListType,
                aiState = if (it.aiState.liveGrammarResult?.sourceParagraphId == blockId &&
                    it.aiState.liveGrammarResult.sourceText != newText
                ) {
                    it.aiState.copy(liveGrammarResult = null, liveGrammarError = null)
                } else {
                    it.aiState
                }
            )
        }

        scheduleLiveGrammarCheck(blockId = blockId, text = newText)
    }

    fun splitParagraph(blockId: String, offset: Int) {
        val blocks = _uiState.value.document.blocks
        val idx = blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val paragraph = blocks[idx] as? ParagraphBlock ?: return

        // Pressing Enter on an empty bullet/numbered item exits the list gracefully
        if (paragraph.listType != ListStyleType.NONE && paragraph.plainText.isBlank()) {
            mutateDocument { doc ->
                doc.copy(blocks = doc.blocks.map { blk ->
                    if (blk.id == blockId && blk is ParagraphBlock) {
                        blk.copy(listType = ListStyleType.NONE)
                    } else blk
                })
            }
            _uiState.update { it.copy(activeListType = ListStyleType.NONE) }
            return
        }

        val currentTypingFormat = _uiState.value.activeFormat
        val (first, second) = FormattingEngine.splitParagraph(
            paragraph = paragraph,
            cursorOffset = offset,
            activeTypingFormat = currentTypingFormat
        )
        val keepTypingFormat = paragraph.styleType == second.styleType
        val nextFormat = if (keepTypingFormat) {
            currentTypingFormat
        } else {
            second.runs.firstOrNull()?.format ?: currentTypingFormat
        }
        hasPendingTypingFormat = keepTypingFormat
        mutateDocument { doc ->
            val mutable = doc.blocks.toMutableList()
            mutable[idx] = first
            mutable.add(idx + 1, second)
            doc.copy(blocks = mutable)
        }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = second.id, startOffset = 0, endOffset = 0),
                activeFormat = nextFormat,
                activeParagraphStyle = second.styleType,
                activeListType = second.listType,
                selectionCommandEpoch = it.selectionCommandEpoch + 1
            )
        }
    }

    fun mergeParagraphWithPrevious(blockId: String) {
        val blocks = _uiState.value.document.blocks
        val idx = blocks.indexOfFirst { it.id == blockId }
        if (idx <= 0) return
        val current = blocks[idx] as? ParagraphBlock ?: return
        val previous = blocks[idx - 1] as? ParagraphBlock ?: return
        hasPendingTypingFormat = false
        val (merged, joinOffset) = FormattingEngine.mergeParagraphs(previous, current)
        val formatAtJoin = FormattingEngine.extractFormatForSelection(merged, joinOffset, joinOffset)
        mutateDocument { doc ->
            val mutable = doc.blocks.toMutableList()
            mutable[idx - 1] = merged
            mutable.removeAt(idx)
            doc.copy(blocks = mutable)
        }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = merged.id, startOffset = joinOffset, endOffset = joinOffset),
                activeFormat = formatAtJoin,
                activeParagraphStyle = merged.styleType,
                activeAlignment = merged.alignment,
                activeLineSpacing = merged.lineSpacing,
                activeListType = merged.listType,
                selectionCommandEpoch = it.selectionCommandEpoch + 1
            )
        }
    }

    fun appendEmptyParagraphIfNeeded() {
        hasPendingTypingFormat = false
        val blocks = _uiState.value.document.blocks
        val last = blocks.lastOrNull()
        if (last is ParagraphBlock && last.plainText.isEmpty()) {
            val baseFormat = last.runs.firstOrNull()?.format ?: TextStyleFormat()
            _uiState.update {
                it.copy(
                    selection = ActiveSelection(blockId = last.id, startOffset = 0, endOffset = 0),
                    activeFormat = baseFormat,
                    activeParagraphStyle = last.styleType,
                    activeAlignment = last.alignment,
                    activeLineSpacing = last.lineSpacing,
                    activeListType = last.listType,
                    selectionCommandEpoch = it.selectionCommandEpoch + 1
                )
            }
            return
        }
        val normalFormat = FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
        val newParagraph = ParagraphBlock(
            runs = listOf(TextRun("", normalFormat))
        )
        mutateDocument { doc -> doc.copy(blocks = doc.blocks + newParagraph) }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = newParagraph.id, startOffset = 0, endOffset = 0),
                activeFormat = normalFormat,
                activeParagraphStyle = ParagraphStyleType.NORMAL,
                activeAlignment = newParagraph.alignment,
                activeLineSpacing = newParagraph.lineSpacing,
                activeListType = ListStyleType.NONE,
                selectionCommandEpoch = it.selectionCommandEpoch + 1
            )
        }
    }

    // --- Home Ribbon Formatting Actions ---

    fun setFontFamily(family: String) = updateInlineFormat { it.copy(fontFamily = family) }

    fun setFontSize(sizePt: Float) = updateInlineFormat { it.copy(fontSizePt = sizePt.coerceIn(8f, 42f)) }

    fun stepFontSize(deltaPt: Float) = updateInlineFormat {
        it.copy(fontSizePt = (it.fontSizePt + deltaPt).coerceIn(8f, 42f))
    }

    fun toggleBold() {
        val target = !_uiState.value.activeFormat.isBold
        updateInlineFormat { it.copy(isBold = target) }
    }

    fun toggleItalic() {
        val target = !_uiState.value.activeFormat.isItalic
        updateInlineFormat { it.copy(isItalic = target) }
    }

    fun toggleUnderline() {
        val target = !_uiState.value.activeFormat.isUnderline
        updateInlineFormat { it.copy(isUnderline = target) }
    }

    fun toggleStrikethrough() {
        val target = !_uiState.value.activeFormat.isStrikethrough
        updateInlineFormat { it.copy(isStrikethrough = target) }
    }

    fun toggleScript(script: TextScript) {
        val next = if (_uiState.value.activeFormat.script == script) TextScript.NONE else script
        updateInlineFormat { it.copy(script = next) }
    }

    fun setLetterSpacing(spacingSp: Float) = updateInlineFormat {
        it.copy(letterSpacingSp = spacingSp.coerceIn(-0.5f, 4f))
    }

    fun setTextColor(colorArgb: Long) = updateInlineFormat { it.copy(textColorArgb = colorArgb) }

    fun setHighlightColor(colorArgb: Long?) = updateInlineFormat { it.copy(highlightColorArgb = colorArgb) }

    fun transformCase() {
        val targetId = resolveActiveParagraphId() ?: return
        val sel = _uiState.value.selection
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    FormattingEngine.transformCase(blk, sel.startOffset, sel.endOffset)
                } else blk
            })
        }
    }

    fun clearFormatting() {
        val targetId = resolveActiveParagraphId() ?: return
        val sel = _uiState.value.selection
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    FormattingEngine.clearFormatting(blk, sel.startOffset, sel.endOffset)
                        .copy(leftIndentDp = 0f, firstLineIndentDp = 0f, rightIndentDp = 0f)
                } else blk
            })
        }
        _uiState.update {
            it.copy(
                activeFormat = TextStyleFormat(fontFamily = it.document.pageSetup.themePreset.fontFamily),
                activeParagraphStyle = ParagraphStyleType.NORMAL,
                activeListType = ListStyleType.NONE,
                activeLineSpacing = 1.15f
            )
        }
    }

    fun applyStylePreset(styleType: ParagraphStyleType) {
        val targetId = resolveActiveParagraphId() ?: return
        val academicStyle = _uiState.value.document.academicConfig.style
        if (academicStyle == AcademicFormatStyle.APA_7 && styleType in setOf(
                ParagraphStyleType.HEADING_1,
                ParagraphStyleType.HEADING_2,
                ParagraphStyleType.HEADING_3,
                ParagraphStyleType.HEADING_4,
                ParagraphStyleType.HEADING_5,
                ParagraphStyleType.NORMAL
            )
        ) {
            var appliedBlock: ParagraphBlock? = null
            mutateDocument { doc ->
                doc.copy(blocks = doc.blocks.map { blk ->
                    if (blk is ParagraphBlock && blk.id == targetId) {
                        AcademicCitationEngine.applyAcademicHeadingStyle(blk, styleType, academicStyle)
                            .also { appliedBlock = it }
                    } else blk
                })
            }
            val updated = appliedBlock
            if (updated != null) {
                _uiState.update {
                    it.copy(
                        activeParagraphStyle = updated.styleType,
                        activeAlignment = updated.alignment,
                        activeLineSpacing = updated.lineSpacing,
                        activeFormat = updated.runs.firstOrNull()?.format ?: it.activeFormat
                    )
                }
            }
            return
        }

        val theme = _uiState.value.document.pageSetup.themePreset
        val basePreset = FormattingEngine.stylePresetFormat(styleType)
        val themedFormat = when (styleType) {
            ParagraphStyleType.HEADING_1, ParagraphStyleType.HEADING_2, ParagraphStyleType.HEADING_3 -> basePreset.copy(
                fontFamily = theme.fontFamily,
                textColorArgb = theme.primaryHeadingArgb
            )
            else -> basePreset.copy(fontFamily = theme.fontFamily)
        }
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    val presetBlock = FormattingEngine.applyStylePreset(blk, styleType)
                    presetBlock.copy(runs = presetBlock.runs.map { run -> run.copy(format = themedFormat) })
                } else blk
            })
        }
        _uiState.update {
            it.copy(
                activeParagraphStyle = styleType,
                activeFormat = themedFormat
            )
        }
    }

    fun setAlignment(alignment: TextAlignment) {
        val sel = _uiState.value.selection
        val cellId = sel.cellId
        if (sel.blockId != null && cellId != null && cellId != "caption") {
            applyTableRangeAlignment(sel.blockId, alignment)
            return
        }
        if (sel.blockId != null && _uiState.value.document.blocks.any { it is ImageBlock && it.id == sel.blockId }) {
            updateImageAlignment(sel.blockId, alignment)
            _uiState.update { it.copy(activeAlignment = alignment) }
            return
        }
        val targetId = resolveActiveParagraphId() ?: return
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) blk.copy(alignment = alignment) else blk
            })
        }
        _uiState.update { it.copy(activeAlignment = alignment) }
    }

    fun setLineSpacing(spacing: Float) {
        val targetId = resolveActiveParagraphId() ?: return
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) blk.copy(lineSpacing = spacing) else blk
            })
        }
        _uiState.update { it.copy(activeLineSpacing = spacing) }
    }

    fun toggleListStyle(listType: ListStyleType) {
        val targetId = resolveActiveParagraphId() ?: return
        val next = if (_uiState.value.activeListType == listType) ListStyleType.NONE else listType
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) blk.copy(listType = next) else blk
            })
        }
        _uiState.update { it.copy(activeListType = next) }
    }

    fun changeIndent(delta: Int) {
        val targetId = resolveActiveParagraphId() ?: return
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    blk.copy(indentLevel = (blk.indentLevel + delta).coerceIn(0, 5))
                } else blk
            })
        }
    }

    fun toggleFirstLineIndent() {
        val targetId = resolveActiveParagraphId() ?: return
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    blk.copy(firstLineIndentDp = if (blk.firstLineIndentDp > 0f) 0f else 22f)
                } else blk
            })
        }
    }

    fun toggleFormatPainter() {
        _uiState.update { state ->
            if (state.formatPainterFormat != null) {
                state.copy(formatPainterFormat = null)
            } else {
                state.copy(
                    formatPainterFormat = state.activeFormat,
                    statusToast = "Copiar formato activo: toca otro párrafo"
                )
            }
        }
    }

    // --- Insert Ribbon Actions ---

    fun insertImage(asset: ImportedImageAsset) {
        val imageBlock = ImageBlock(
            localFilePath = asset.localFilePath,
            naturalWidthPx = asset.naturalWidthPx,
            naturalHeightPx = asset.naturalHeightPx,
            widthDp = asset.initialWidthDp,
            heightDp = asset.initialHeightDp,
            lockAspectRatio = true,
            wrapMode = ImageWrapMode.IN_LINE,
            alignment = TextAlignment.CENTER,
            offsetXFraction = 0.5f,
            offsetYDp = 64f,
            wrapMarginDp = 12f,
            opacity = 1.0f
        )
        insertBlockAfterSelection(imageBlock)
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = imageBlock.id),
                activeDialog = EditorDialog.None,
                isContextMenuVisible = false
            )
        }
        postToast("Imagen insertada")
    }

    fun selectImageBlock(blockId: String) {
        val image = _uiState.value.document.blocks
            .filterIsInstance<ImageBlock>()
            .firstOrNull { it.id == blockId } ?: return
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = blockId),
                activeAlignment = image.alignment,
                isContextMenuVisible = false
            )
        }
    }

    fun clearImageSelection() {
        val state = _uiState.value
        val isImageSelected = state.document.blocks
            .filterIsInstance<ImageBlock>()
            .any { it.id == state.selection.blockId }
        if (!isImageSelected) return
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = null),
                isContextMenuVisible = false
            )
        }
    }

    fun updateImageGeometry(
        blockId: String,
        widthDp: Float,
        heightDp: Float,
        offsetXFraction: Float,
        offsetYDp: Float
    ) {
        mutateImageBlock(blockId) { img ->
            img.copy(
                widthDp = widthDp.coerceIn(ImageLayoutEngine.MIN_WIDTH_DP, 480f),
                heightDp = heightDp.coerceIn(ImageLayoutEngine.MIN_HEIGHT_DP, ImageLayoutEngine.MAX_HEIGHT_DP),
                offsetXFraction = offsetXFraction.coerceIn(0f, 1f),
                offsetYDp = offsetYDp.coerceAtLeast(0f)
            )
        }
    }

    fun updateImageWrapMode(blockId: String, wrapMode: ImageWrapMode) {
        mutateImageBlock(blockId) { img ->
            val adjustedOpacity = when {
                wrapMode == ImageWrapMode.BEHIND && img.opacity > 0.95f -> 0.45f
                wrapMode != ImageWrapMode.BEHIND && img.opacity < 0.6f -> 1.0f
                else -> img.opacity
            }
            val initialX = if (!img.wrapMode.isFloating && wrapMode.isFloating) {
                when (img.alignment) {
                    TextAlignment.LEFT -> 0.0f
                    TextAlignment.RIGHT -> 1.0f
                    else -> 0.5f
                }
            } else {
                img.offsetXFraction
            }
            img.copy(
                wrapMode = wrapMode,
                offsetXFraction = initialX,
                opacity = adjustedOpacity
            )
        }
        postToast("Ajuste: ${wrapMode.labelEs}")
    }

    fun toggleImageAspectLock(blockId: String) {
        var lockedAfter = true
        mutateImageBlock(blockId) { img ->
            lockedAfter = !img.lockAspectRatio
            img.copy(lockAspectRatio = lockedAfter)
        }
        postToast(if (lockedAfter) "Proporción bloqueada" else "Redimensionamiento libre")
    }

    fun updateImageWrapMargin(blockId: String, marginDp: Float) {
        mutateImageBlock(blockId) { img ->
            img.copy(wrapMarginDp = marginDp.coerceIn(4f, 32f))
        }
    }

    fun updateImageAlignment(blockId: String, alignment: TextAlignment) {
        mutateImageBlock(blockId) { img ->
            val nextFraction = when (alignment) {
                TextAlignment.LEFT -> 0.0f
                TextAlignment.RIGHT -> 1.0f
                else -> 0.5f
            }
            img.copy(alignment = alignment, offsetXFraction = nextFraction)
        }
    }

    fun updateImageOpacity(blockId: String, opacity: Float) {
        mutateImageBlock(blockId) { img ->
            img.copy(opacity = opacity.coerceIn(0.15f, 1.0f))
        }
    }

    fun deleteImageBlock(blockId: String) {
        mutateDocument { doc ->
            val filtered = doc.blocks.filterNot { it.id == blockId }
            doc.copy(blocks = filtered.ifEmpty { listOf(ParagraphBlock()) })
        }
        val fallbackParagraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull()
        _uiState.update {
            it.copy(selection = ActiveSelection(blockId = fallbackParagraph?.id))
        }
        postToast("Imagen eliminada")
    }

    private fun mutateImageBlock(blockId: String, transform: (ImageBlock) -> ImageBlock) {
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ImageBlock && blk.id == blockId) transform(blk) else blk
            })
        }
    }

    fun insertTable(
        rowCount: Int,
        colCount: Int,
        caption: String,
        includeHeader: Boolean,
        bandedRows: Boolean,
        borderStyle: TableBorderStyle = TableBorderStyle.ALL_GRID
    ) {
        val newTable = TableEngine.createTable(
            rowCount = rowCount,
            colCount = colCount,
            caption = caption,
            includeHeader = includeHeader,
            bandedRows = bandedRows,
            borders = TableBorders(style = borderStyle)
        )
        insertBlockAfterSelection(newTable)
        val firstCellId = newTable.rows.firstOrNull()?.cells?.firstOrNull()?.id
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = newTable.id, cellId = firstCellId),
                activeDialog = EditorDialog.None
            )
        }
        postToast("Tabla ${rowCount}×${colCount} insertada")
    }

    fun insertPageBreak() {
        val pageBreak = PageBreakBlock()
        val normalFormat = FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)
        val trailingParagraph = ParagraphBlock(
            runs = listOf(TextRun("", normalFormat))
        )
        insertBlocksAfterSelection(listOf(pageBreak, trailingParagraph))
        val targetPage = _uiState.value.pages
            .firstOrNull { page -> page.blocks.any { it.id == trailingParagraph.id } }
            ?.pageNumber
            ?: _uiState.value.currentPageNumber
        _uiState.update { state ->
            state.copy(
                currentPageNumber = targetPage,
                selection = ActiveSelection(blockId = trailingParagraph.id, startOffset = 0, endOffset = 0),
                activeFormat = normalFormat,
                activeParagraphStyle = ParagraphStyleType.NORMAL,
                activeAlignment = TextAlignment.LEFT,
                activeListType = ListStyleType.NONE,
                selectionCommandEpoch = state.selectionCommandEpoch + 1L
            )
        }
        postToast("Salto de página insertado")
    }

    fun insertDivider() {
        insertBlockAfterSelection(DividerBlock())
    }

    fun insertQuoteBlock() {
        val quote = ParagraphBlock(
            runs = listOf(
                TextRun(
                    "“La claridad estructural potencia la legibilidad de cualquier documento técnico.”",
                    FormattingEngine.stylePresetFormat(ParagraphStyleType.QUOTE)
                )
            ),
            styleType = ParagraphStyleType.QUOTE,
            indentLevel = 1,
            spaceBeforeDp = 6f,
            spaceAfterDp = 8f
        )
        insertBlockAfterSelection(quote)
    }

    fun insertCoverHeader() {
        val theme = _uiState.value.document.pageSetup.themePreset
        val titleBlock = ParagraphBlock(
            runs = listOf(
                TextRun(
                    text = "Título del Documento",
                    format = FormattingEngine.stylePresetFormat(ParagraphStyleType.HEADING_1).copy(
                        fontFamily = theme.fontFamily,
                        fontSizePt = 24f,
                        textColorArgb = theme.primaryHeadingArgb
                    )
                )
            ),
            styleType = ParagraphStyleType.HEADING_1,
            spaceBeforeDp = 4f,
            spaceAfterDp = 4f
        )
        val subtitleBlock = ParagraphBlock(
            runs = listOf(
                TextRun(
                    text = "Subtítulo ejecutivo o resumen de portada",
                    format = FormattingEngine.stylePresetFormat(ParagraphStyleType.SUBTITLE).copy(
                        fontFamily = theme.fontFamily
                    )
                )
            ),
            styleType = ParagraphStyleType.SUBTITLE,
            spaceBeforeDp = 0f,
            spaceAfterDp = 8f
        )
        val dividerBlock = DividerBlock()
        mutateDocument { doc ->
            doc.copy(blocks = listOf(titleBlock, subtitleBlock, dividerBlock) + doc.blocks)
        }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = titleBlock.id, startOffset = 0, endOffset = 0),
                activeParagraphStyle = ParagraphStyleType.HEADING_1,
                activeFormat = titleBlock.runs.first().format
            )
        }
        postToast("Portada insertada")
    }

    fun insertMergedKpiTable() {
        val theme = _uiState.value.document.pageSetup.themePreset
        val metricCell = TableCellModel(
            text = "Indicador",
            isBold = true,
            backgroundColorArgb = theme.headerFillArgb,
            textColorArgb = theme.primaryHeadingArgb
        )
        val mergedHeaderId = UUID.randomUUID().toString()
        val mergedHeaderAnchor = TableCellModel(
            id = mergedHeaderId,
            text = "Resultados Trimestrales",
            isBold = true,
            backgroundColorArgb = theme.headerFillArgb,
            textColorArgb = theme.primaryHeadingArgb,
            colSpan = 2
        )
        val mergedHeaderContinuation = TableCellModel(
            text = "",
            isBold = true,
            backgroundColorArgb = theme.headerFillArgb,
            mergedIntoCellId = mergedHeaderId
        )
        val kpiTable = TableBlock(
            caption = "Panel de Indicadores Clave (KPI)",
            rows = listOf(
                TableRowModel(
                    cells = listOf(metricCell, mergedHeaderAnchor, mergedHeaderContinuation),
                    isHeaderRow = true
                ),
                TableRowModel(
                    cells = listOf(
                        TableCellModel(text = "Adopción", isBold = true, alignment = TextAlignment.LEFT),
                        TableCellModel(text = "Q1: 82%"),
                        TableCellModel(text = "Q2: 94%")
                    )
                ),
                TableRowModel(
                    cells = listOf(
                        TableCellModel(text = "Satisfacción", isBold = true, alignment = TextAlignment.LEFT),
                        TableCellModel(text = "4.6 / 5"),
                        TableCellModel(text = "4.9 / 5")
                    )
                )
            ),
            borders = TableBorders(
                style = TableBorderStyle.ALL_GRID,
                colorArgb = theme.accentBorderArgb
            ),
            columnWeights = listOf(1.3f, 1f, 1f),
            bandedRows = true
        )
        insertBlockAfterSelection(kpiTable)
        _uiState.update {
            it.copy(
                selection = ActiveSelection(blockId = kpiTable.id, cellId = metricCell.id),
                activeDialog = EditorDialog.None
            )
        }
        postToast("Tabla KPI insertada")
    }

    fun insertCalloutNote() {
        val theme = _uiState.value.document.pageSetup.themePreset
        val noteBlock = ParagraphBlock(
            runs = listOf(
                TextRun(
                    text = "Nota destacada: ",
                    format = TextStyleFormat(
                        fontFamily = theme.fontFamily,
                        fontSizePt = 11.5f,
                        isBold = true,
                        textColorArgb = theme.primaryHeadingArgb,
                        highlightColorArgb = theme.headerFillArgb
                    )
                ),
                TextRun(
                    text = "Incluye aquí una observación clave, decisión o recordatorio importante.",
                    format = TextStyleFormat(
                        fontFamily = theme.fontFamily,
                        fontSizePt = 11.5f,
                        highlightColorArgb = theme.headerFillArgb
                    )
                )
            ),
            styleType = ParagraphStyleType.QUOTE,
            indentLevel = 1,
            spaceBeforeDp = 6f,
            spaceAfterDp = 8f
        )
        insertBlockAfterSelection(noteBlock)
        postToast("Bloque de nota insertado")
    }

    fun insertDateStamp() {
        val dateStr = SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-ES")).format(Date())
        val theme = _uiState.value.document.pageSetup.themePreset
        val block = ParagraphBlock(
            runs = listOf(
                TextRun(
                    "Fecha: $dateStr",
                    FormattingEngine.stylePresetFormat(ParagraphStyleType.SUBTITLE).copy(fontFamily = theme.fontFamily)
                )
            ),
            styleType = ParagraphStyleType.SUBTITLE
        )
        insertBlockAfterSelection(block)
    }

    // --- Table Operations ---

    fun selectTableCell(blockId: String, cellId: String) {
        hasPendingTypingFormat = false
        val table = _uiState.value.document.blocks
            .filterIsInstance<TableBlock>()
            .firstOrNull { it.id == blockId }
        val cell = table?.rows?.flatMap { it.cells }?.firstOrNull { it.id == cellId }
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(
                    blockId = blockId,
                    cellId = cellId,
                    rangeEndCellId = null
                ),
                activeAlignment = cell?.alignment ?: state.activeAlignment,
                activeFormat = state.activeFormat.copy(
                    isBold = cell?.isBold ?: false,
                    isItalic = cell?.isItalic ?: false,
                    isUnderline = false,
                    isStrikethrough = false,
                    script = TextScript.NONE,
                    highlightColorArgb = null,
                    fontSizePt = cell?.fontSizePt ?: state.activeFormat.fontSizePt,
                    textColorArgb = cell?.textColorArgb ?: state.activeFormat.textColorArgb
                )
            )
        }
    }

    fun clearTableSelection() {
        val state = _uiState.value
        val isTableSelected = state.document.blocks
            .filterIsInstance<TableBlock>()
            .any { it.id == state.selection.blockId }
        if (!isTableSelected) return
        _uiState.update {
            it.copy(
                selection = ActiveSelection(
                    blockId = null,
                    cellId = null,
                    rangeEndCellId = null
                ),
                isContextMenuVisible = false
            )
        }
    }

    fun selectTableCellRange(blockId: String, anchorCellId: String, endCellId: String) {
        hasPendingTypingFormat = false
        val table = _uiState.value.document.blocks
            .filterIsInstance<TableBlock>()
            .firstOrNull { it.id == blockId }
        val anchorCell = table?.rows?.flatMap { it.cells }?.firstOrNull { it.id == anchorCellId }
        val effectiveEnd = if (endCellId == anchorCellId) null else endCellId
        val rangeCells = if (table != null) {
            val range = TableEngine.resolveRange(table, anchorCellId, effectiveEnd)
            val ids = range?.let { TableEngine.collectAnchorCellIdsInRange(table, it) }.orEmpty().toSet()
            table.rows.flatMap { it.cells }.filter { it.id in ids }
        } else emptyList()
        val allBold = rangeCells.isNotEmpty() && rangeCells.all { it.isBold }
        val allItalic = rangeCells.isNotEmpty() && rangeCells.all { it.isItalic }
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(
                    blockId = blockId,
                    cellId = anchorCellId,
                    rangeEndCellId = effectiveEnd
                ),
                activeAlignment = anchorCell?.alignment ?: state.activeAlignment,
                activeFormat = state.activeFormat.copy(
                    isBold = if (rangeCells.isNotEmpty()) allBold else (anchorCell?.isBold ?: false),
                    isItalic = if (rangeCells.isNotEmpty()) allItalic else (anchorCell?.isItalic ?: false),
                    isUnderline = false,
                    isStrikethrough = false,
                    script = TextScript.NONE,
                    highlightColorArgb = null,
                    fontSizePt = anchorCell?.fontSizePt ?: state.activeFormat.fontSizePt,
                    textColorArgb = anchorCell?.textColorArgb ?: state.activeFormat.textColorArgb
                )
            )
        }
    }

    fun clearTableRangeSelection(blockId: String) {
        _uiState.update { state ->
            if (state.selection.blockId == blockId) {
                state.copy(selection = state.selection.copy(rangeEndCellId = null))
            } else state
        }
    }

    fun updateTableCaption(blockId: String, newCaption: String) {
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is TableBlock && blk.id == blockId) blk.copy(caption = newCaption) else blk
            })
        }
    }

    fun updateTableCellText(blockId: String, rowId: String, cellId: String, newText: String) {
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is TableBlock && blk.id == blockId) {
                    blk.copy(rows = blk.rows.map { row ->
                        if (row.id == rowId) {
                            row.copy(cells = row.cells.map { cell ->
                                if (cell.id == cellId) cell.copy(text = newText) else cell
                            })
                        } else row
                    })
                } else blk
            })
        }
    }

    fun clearSelectedTableCells(blockId: String) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" } ?: return
        var clearedCount = 0
        mutateTableBlock(blockId) { table ->
            val range = TableEngine.resolveRange(table, anchorId, sel.rangeEndCellId) ?: return@mutateTableBlock table
            clearedCount = TableEngine.collectAnchorCellIdsInRange(table, range).size
            TableEngine.clearCellsContent(table, range)
        }
        if (clearedCount > 0) {
            postToast(
                if (clearedCount == 1) "Contenido de la celda borrado"
                else "Contenido de $clearedCount celdas borrado"
            )
        }
    }

    fun applyTableRangeAlignment(blockId: String, alignment: TextAlignment) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" } ?: return
        mutateTableBlock(blockId) { table ->
            val range = TableEngine.resolveRange(table, anchorId, sel.rangeEndCellId) ?: return@mutateTableBlock table
            TableEngine.updateRangeAlignment(table, range, alignment)
        }
        _uiState.update { it.copy(activeAlignment = alignment) }
    }

    fun applyTableRangeShading(blockId: String, colorArgb: Long?) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" } ?: return
        mutateTableBlock(blockId) { table ->
            val range = TableEngine.resolveRange(table, anchorId, sel.rangeEndCellId) ?: return@mutateTableBlock table
            TableEngine.updateRangeShading(table, range, colorArgb)
        }
        postToast(if (colorArgb == null) "Sombreado quitado" else "Sombreado aplicado a la selección")
    }

    fun insertTableRow(blockId: String, insertBelow: Boolean) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" }
        mutateTableBlock(blockId) { table ->
            val range = anchorId?.let { TableEngine.resolveRange(table, it, sel.rangeEndCellId) }
            val anchorRow = if (insertBelow) range?.endRow else range?.startRow
            TableEngine.insertRow(table, anchorRowIndex = anchorRow, insertBelow = insertBelow)
        }
    }

    fun deleteTableRow(blockId: String) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" }
        var removedCount = 0
        var survivingCellId: String? = null
        var blockedBySingleRow = false

        mutateTableBlock(blockId) { table ->
            if (table.rows.size <= 1) {
                blockedBySingleRow = true
                return@mutateTableBlock table
            }
            val range = anchorId?.let { TableEngine.resolveRange(table, it, sel.rangeEndCellId) }
            val updated = if (range != null) {
                TableEngine.deleteRowsInRange(table, range)
            } else {
                TableEngine.deleteRow(table, rowIndex = null)
            }
            removedCount = (table.rows.size - updated.rows.size).coerceAtLeast(0)
            val nextRowIdx = (range?.startRow ?: 0).coerceIn(0, updated.rows.lastIndex)
            val nextColIdx = (range?.startCol ?: 0).coerceIn(0, (updated.columnCount - 1).coerceAtLeast(0))
            survivingCellId = updated.rows.getOrNull(nextRowIdx)?.cells?.getOrNull(nextColIdx)?.let { c ->
                c.mergedIntoCellId ?: c.id
            }
            updated
        }

        if (blockedBySingleRow) {
            postToast("La tabla debe tener al menos una fila. Usa «Eliminar tabla» para quitarla.")
            return
        }
        if (removedCount > 0) {
            _uiState.update {
                it.copy(
                    selection = ActiveSelection(
                        blockId = blockId,
                        cellId = survivingCellId,
                        rangeEndCellId = null
                    )
                )
            }
            postToast(if (removedCount == 1) "Fila eliminada" else "$removedCount filas eliminadas")
        }
    }

    fun insertTableColumn(blockId: String, insertAfter: Boolean) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" }
        mutateTableBlock(blockId) { table ->
            val range = anchorId?.let { TableEngine.resolveRange(table, it, sel.rangeEndCellId) }
            val anchorCol = if (insertAfter) range?.endCol else range?.startCol
            TableEngine.insertColumn(table, anchorColIndex = anchorCol, insertAfter = insertAfter)
        }
    }

    fun deleteTableColumn(blockId: String) {
        val sel = _uiState.value.selection
        val anchorId = sel.cellId?.takeIf { it != "caption" }
        var removedCount = 0
        var survivingCellId: String? = null
        var blockedBySingleCol = false

        mutateTableBlock(blockId) { table ->
            if (table.columnCount <= 1) {
                blockedBySingleCol = true
                return@mutateTableBlock table
            }
            val range = anchorId?.let { TableEngine.resolveRange(table, it, sel.rangeEndCellId) }
            val updated = if (range != null) {
                TableEngine.deleteColumnsInRange(table, range)
            } else {
                TableEngine.deleteColumn(table, colIndex = null)
            }
            removedCount = (table.columnCount - updated.columnCount).coerceAtLeast(0)
            val nextRowIdx = (range?.startRow ?: 0).coerceIn(0, updated.rows.lastIndex)
            val nextColIdx = (range?.startCol ?: 0).coerceIn(0, (updated.columnCount - 1).coerceAtLeast(0))
            survivingCellId = updated.rows.getOrNull(nextRowIdx)?.cells?.getOrNull(nextColIdx)?.let { c ->
                c.mergedIntoCellId ?: c.id
            }
            updated
        }

        if (blockedBySingleCol) {
            postToast("La tabla debe tener al menos una columna. Usa «Eliminar tabla» para quitarla.")
            return
        }
        if (removedCount > 0) {
            _uiState.update {
                it.copy(
                    selection = ActiveSelection(
                        blockId = blockId,
                        cellId = survivingCellId,
                        rangeEndCellId = null
                    )
                )
            }
            postToast(if (removedCount == 1) "Columna eliminada" else "$removedCount columnas eliminadas")
        }
    }

    fun mergeTableCellRight(blockId: String) {
        val selCellId = _uiState.value.selection.cellId ?: return
        mutateTableBlock(blockId) { table -> TableEngine.mergeRight(table, selCellId) }
        _uiState.update { it.copy(selection = it.selection.copy(rangeEndCellId = null)) }
        postToast("Celdas fusionadas horizontalmente")
    }

    fun mergeTableCellDown(blockId: String) {
        val selCellId = _uiState.value.selection.cellId ?: return
        mutateTableBlock(blockId) { table -> TableEngine.mergeDown(table, selCellId) }
        _uiState.update { it.copy(selection = it.selection.copy(rangeEndCellId = null)) }
        postToast("Celdas fusionadas verticalmente")
    }

    fun mergeTableCellRange(blockId: String, firstCellId: String, secondCellId: String) {
        var anchorCellId = firstCellId
        mutateTableBlock(blockId) { table ->
            val merged = TableEngine.mergeRange(table, firstCellId, secondCellId)
            anchorCellId = TableEngine.locateCell(merged, firstCellId)?.cell?.id
                ?: TableEngine.locateCell(merged, secondCellId)?.cell?.id
                ?: firstCellId
            merged
        }
        _uiState.update {
            it.copy(
                selection = ActiveSelection(
                    blockId = blockId,
                    cellId = anchorCellId,
                    rangeEndCellId = null
                )
            )
        }
        postToast("Celdas combinadas")
    }

    fun mergeSelectedTableCells(blockId: String) {
        val sel = _uiState.value.selection
        val first = sel.cellId?.takeIf { it != "caption" } ?: return
        val second = sel.rangeEndCellId ?: return
        mergeTableCellRange(blockId, first, second)
    }

    fun splitTableCell(blockId: String) {
        val sel = _uiState.value.selection
        val selCellId = sel.cellId?.takeIf { it != "caption" } ?: return
        mutateTableBlock(blockId) { table ->
            val range = TableEngine.resolveRange(table, selCellId, sel.rangeEndCellId)
            if (range != null) TableEngine.splitRange(table, range)
            else TableEngine.splitCell(table, selCellId)
        }
        _uiState.update { it.copy(selection = it.selection.copy(rangeEndCellId = null)) }
        postToast("Celdas divididas")
    }

    fun updateTableDesign(
        blockId: String,
        borders: TableBorders,
        padding: TableCellPadding,
        cellShadingArgb: Long?,
        updateCellShading: Boolean
    ) {
        val sel = _uiState.value.selection
        val selCellId = sel.cellId
        mutateTableBlock(blockId) { table ->
            var updated = TableEngine.updateBorders(table, borders)
            updated = TableEngine.updateCellPadding(updated, padding)
            if (updateCellShading && selCellId != null && selCellId != "caption") {
                val range = TableEngine.resolveRange(updated, selCellId, sel.rangeEndCellId)
                updated = if (range != null) {
                    TableEngine.updateRangeShading(updated, range, cellShadingArgb)
                } else {
                    TableEngine.updateCellShading(updated, selCellId, cellShadingArgb)
                }
            }
            updated
        }
        dismissDialog()
        postToast("Bordes y sombreado actualizados")
    }

    fun adjustTableColumnWidth(blockId: String, delta: Float) {
        val selCellId = _uiState.value.selection.cellId ?: return
        mutateTableBlock(blockId) { table ->
            val colIdx = TableEngine.locateCell(table, selCellId)?.colIndex ?: 0
            TableEngine.adjustColumnWeight(table, colIdx, delta)
        }
    }

    fun distributeTableColumns(blockId: String) {
        mutateTableBlock(blockId) { table -> TableEngine.distributeColumnsEvenly(table) }
        postToast("Columnas distribuidas uniformemente")
    }

    fun toggleTableHeaderRow(blockId: String) {
        mutateTableBlock(blockId) { blk ->
            if (blk.rows.isEmpty()) return@mutateTableBlock blk
            val first = blk.rows.first()
            val nextHeader = !first.isHeaderRow
            val updatedFirst = first.copy(
                isHeaderRow = nextHeader,
                cells = first.cells.map { c ->
                    if (c.isMergedContinuation) c
                    else c.copy(
                        isBold = nextHeader,
                        backgroundColorArgb = if (nextHeader) 0xFFF2F4F8L else null
                    )
                }
            )
            blk.copy(rows = listOf(updatedFirst) + blk.rows.drop(1))
        }
    }

    fun toggleTableBandedRows(blockId: String) {
        mutateTableBlock(blockId) { blk -> blk.copy(bandedRows = !blk.bandedRows) }
    }

    fun deleteTable(blockId: String) {
        mutateDocument { doc ->
            val filtered = doc.blocks.filterNot { it.id == blockId }
            doc.copy(blocks = filtered.ifEmpty { listOf(ParagraphBlock()) })
        }
        val fallbackParagraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull()
        _uiState.update { it.copy(selection = ActiveSelection(blockId = fallbackParagraph?.id)) }
        postToast("Tabla eliminada")
    }

    private fun mutateTableBlock(blockId: String, transform: (TableBlock) -> TableBlock) {
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is TableBlock && blk.id == blockId) transform(blk) else blk
            })
        }
    }

    // --- Design, Layout, Review & View Ribbon Actions ---

    fun applyDocumentTheme(theme: DocumentThemePreset) {
        mutateDocument { doc ->
            val updatedBlocks = doc.blocks.map { block ->
                when (block) {
                    is ParagraphBlock -> {
                        val isHeading = block.styleType == ParagraphStyleType.HEADING_1 ||
                            block.styleType == ParagraphStyleType.HEADING_2
                        block.copy(
                            runs = block.runs.map { run ->
                                run.copy(
                                    format = run.format.copy(
                                        fontFamily = theme.fontFamily,
                                        textColorArgb = if (isHeading) theme.primaryHeadingArgb else run.format.textColorArgb
                                    )
                                )
                            }
                        )
                    }
                    is TableBlock -> {
                        block.copy(
                            borders = block.borders.copy(colorArgb = theme.accentBorderArgb),
                            rows = block.rows.map { row ->
                                if (row.isHeaderRow) {
                                    row.copy(
                                        cells = row.cells.map { cell ->
                                            if (cell.isMergedContinuation) cell
                                            else cell.copy(backgroundColorArgb = theme.headerFillArgb)
                                        }
                                    )
                                } else row
                            }
                        )
                    }
                    else -> block
                }
            }
            doc.copy(
                pageSetup = doc.pageSetup.copy(themePreset = theme),
                blocks = updatedBlocks
            )
        }
        _uiState.update { state ->
            val isHeading = state.activeParagraphStyle == ParagraphStyleType.HEADING_1 ||
                state.activeParagraphStyle == ParagraphStyleType.HEADING_2
            state.copy(
                activeFormat = state.activeFormat.copy(
                    fontFamily = theme.fontFamily,
                    textColorArgb = if (isHeading) theme.primaryHeadingArgb else state.activeFormat.textColorArgb
                )
            )
        }
        postToast("Tema aplicado: ${theme.labelEs}")
    }

    fun setPageBackground(colorArgb: Long) {
        mutateDocument { doc ->
            doc.copy(pageSetup = doc.pageSetup.copy(pageBackgroundArgb = colorArgb))
        }
        postToast("Color de página actualizado")
    }

    fun applyParagraphSpacing(beforeDp: Float, afterDp: Float) {
        mutateDocument { doc ->
            doc.copy(
                blocks = doc.blocks.map { block ->
                    if (block is ParagraphBlock) {
                        val isHeading = block.styleType == ParagraphStyleType.HEADING_1 ||
                            block.styleType == ParagraphStyleType.HEADING_2
                        if (isHeading) {
                            block.copy(
                                spaceBeforeDp = (beforeDp + 4f).coerceAtMost(18f),
                                spaceAfterDp = (afterDp + 2f).coerceAtMost(18f)
                            )
                        } else {
                            block.copy(spaceBeforeDp = beforeDp, spaceAfterDp = afterDp)
                        }
                    } else block
                }
            )
        }
        postToast("Espaciado de párrafos actualizado")
    }

    fun setMarginPreset(preset: MarginPreset) {
        mutateDocument { doc ->
            doc.copy(
                pageSetup = doc.pageSetup.copy(
                    marginPreset = preset,
                    leftMarginDp = null,
                    rightMarginDp = null,
                    topMarginDp = null,
                    bottomMarginDp = null
                )
            )
        }
    }

    fun updatePageMargins(
        leftDp: Float,
        rightDp: Float,
        topDp: Float,
        bottomDp: Float
    ) {
        mutateDocument { doc ->
            doc.copy(
                pageSetup = doc.pageSetup.copy(
                    leftMarginDp = leftDp.coerceIn(8f, 110f),
                    rightMarginDp = rightDp.coerceIn(8f, 110f),
                    topMarginDp = topDp.coerceIn(8f, 110f),
                    bottomMarginDp = bottomDp.coerceIn(8f, 110f)
                )
            )
        }
    }

    fun updateParagraphIndents(
        blockId: String,
        leftIndentDp: Float,
        firstLineIndentDp: Float,
        rightIndentDp: Float
    ) {
        mutateDocument { doc ->
            doc.copy(
                blocks = doc.blocks.map { blk ->
                    if (blk is ParagraphBlock && blk.id == blockId) {
                        val safeLeft = leftIndentDp.coerceIn(0f, 110f)
                        val minHanging = -((blk.indentLevel * 18f) + safeLeft).coerceAtMost(48f)
                        blk.copy(
                            leftIndentDp = safeLeft,
                            firstLineIndentDp = firstLineIndentDp.coerceIn(minHanging, 88f),
                            rightIndentDp = rightIndentDp.coerceIn(0f, 110f)
                        )
                    } else blk
                }
            )
        }
    }

    fun setOrientation(orientation: PageOrientation) {
        mutateDocument { doc -> doc.copy(pageSetup = doc.pageSetup.copy(orientation = orientation)) }
        postToast("Orientación ${orientation.labelEs} aplicada")
    }

    fun setPageSize(pageSize: PageSizePreset) {
        mutateDocument { doc ->
            val currentSetup = doc.pageSetup
            // Scale any custom ruler margins proportionally when switching paper sizes (e.g. A4 -> A5)
            val ratio = (pageSize.widthMm / currentSetup.pageSize.widthMm).coerceIn(0.65f, 1.45f)
            doc.copy(
                pageSetup = currentSetup.copy(
                    pageSize = pageSize,
                    leftMarginDp = currentSetup.leftMarginDp?.let { (it * ratio).coerceIn(8f, 110f) },
                    rightMarginDp = currentSetup.rightMarginDp?.let { (it * ratio).coerceIn(8f, 110f) },
                    topMarginDp = currentSetup.topMarginDp?.let { (it * ratio).coerceIn(8f, 110f) },
                    bottomMarginDp = currentSetup.bottomMarginDp?.let { (it * ratio).coerceIn(8f, 110f) }
                )
            )
        }
        postToast("Formato ${pageSize.labelEs} aplicado")
    }

    fun toggleRulers() {
        mutateDocument(recordHistory = false) { doc ->
            doc.copy(pageSetup = doc.pageSetup.copy(showRulers = !doc.pageSetup.showRulers))
        }
    }

    fun setViewMode(mode: ViewLayoutMode) {
        val doc = _uiState.value.document
        val pages = PaginationEngine.paginate(doc, mode)
        val stats = DocumentAnalysisEngine.computeStats(doc, mode)
        _uiState.update {
            it.copy(
                viewMode = mode,
                pages = pages,
                stats = stats,
                currentPageNumber = 1
            )
        }
    }

    fun setZoomPercent(percent: Int) {
        _uiState.update { it.copy(zoomPercent = percent.coerceIn(60, 175)) }
    }

    fun stepZoom(delta: Int) {
        setZoomPercent(_uiState.value.zoomPercent + delta)
    }

    fun onVisiblePageChanged(pageNumber: Int) {
        _uiState.update { state ->
            if (state.currentPageNumber == pageNumber) state
            else state.copy(currentPageNumber = pageNumber)
        }
    }

    fun setLanguage(language: String) {
        mutateDocument(recordHistory = false) { it.copy(language = language) }
        dismissDialog()
    }

    fun runProofing() {
        val issues = DocumentAnalysisEngine.analyzeProofing(_uiState.value.document)
        openDialog(EditorDialog.ProofingReport(issues))
    }

    fun toggleSearchBar() {
        _uiState.update { state ->
            val nextVisible = !state.isSearchBarVisible
            state.copy(
                isSearchBarVisible = nextVisible,
                searchMatches = if (nextVisible) {
                    DocumentAnalysisEngine.findMatches(state.document, state.searchQuery)
                } else emptyList()
            )
        }
    }

    fun updateSearchQuery(query: String) {
        val matches = DocumentAnalysisEngine.findMatches(_uiState.value.document, query)
        _uiState.update { it.copy(searchQuery = query, searchMatches = matches) }
    }

    fun updateReplaceQuery(query: String) {
        _uiState.update { it.copy(replaceQuery = query) }
    }

    fun replaceAllMatches() {
        val state = _uiState.value
        val (updatedDoc, count) = DocumentAnalysisEngine.replaceAll(
            state.document,
            state.searchQuery,
            state.replaceQuery
        )
        if (count > 0) {
            undoRedo.recordSnapshot(state.document)
            applyMutatedDocument(updatedDoc)
            _uiState.update {
                it.copy(
                    searchMatches = DocumentAnalysisEngine.findMatches(updatedDoc, it.searchQuery),
                    statusToast = "$count coincidencia(s) reemplazada(s)"
                )
            }
        }
    }

    // --- Internal Helpers ---

    private fun syncToolbarStateFromDocument(doc: DocumentModel) {
        val sel = _uiState.value.selection
        val targetBlock = doc.blocks.firstOrNull { it.id == sel.blockId }
            ?: doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
            ?: return

        when (targetBlock) {
            is ParagraphBlock -> {
                val maxLen = targetBlock.plainText.length
                val clampedStart = sel.startOffset.coerceIn(0, maxLen)
                val clampedEnd = sel.endOffset.coerceIn(0, maxLen)
                val format = FormattingEngine.extractFormatForSelection(targetBlock, clampedStart, clampedEnd)
                _uiState.update { state ->
                    state.copy(
                        selection = ActiveSelection(
                            blockId = targetBlock.id,
                            cellId = null,
                            startOffset = clampedStart,
                            endOffset = clampedEnd
                        ),
                        activeFormat = format,
                        activeParagraphStyle = targetBlock.styleType,
                        activeAlignment = targetBlock.alignment,
                        activeLineSpacing = targetBlock.lineSpacing,
                        activeListType = targetBlock.listType
                    )
                }
            }
            is TableBlock -> {
                val cell = sel.cellId?.let { id ->
                    targetBlock.rows.flatMap { it.cells }.firstOrNull { it.id == id }
                } ?: return
                _uiState.update { state ->
                    state.copy(
                        activeAlignment = cell.alignment,
                        activeFormat = state.activeFormat.copy(
                            isBold = cell.isBold,
                            isItalic = cell.isItalic,
                            isUnderline = false,
                            isStrikethrough = false,
                            script = TextScript.NONE,
                            highlightColorArgb = null,
                            fontSizePt = cell.fontSizePt,
                            textColorArgb = cell.textColorArgb
                        )
                    )
                }
            }
            else -> Unit
        }
    }

    private fun updateInlineFormat(transform: (TextStyleFormat) -> TextStyleFormat) {
        val state = _uiState.value
        val updatedActive = transform(state.activeFormat)
        val sel = state.selection

        // If a table cell or multi-cell range is selected, apply bold/italic/color/size across the entire selection
        if (sel.blockId != null && sel.cellId != null && sel.cellId != "caption") {
            hasPendingTypingFormat = false
            mutateTableBlock(sel.blockId) { table ->
                val range = TableEngine.resolveRange(table, sel.cellId, sel.rangeEndCellId)
                if (range != null) {
                    TableEngine.updateRangeCells(table, range) { cell ->
                        cell.copy(
                            isBold = updatedActive.isBold,
                            isItalic = updatedActive.isItalic,
                            textColorArgb = updatedActive.textColorArgb,
                            fontSizePt = updatedActive.fontSizePt
                        )
                    }
                } else table
            }
            _uiState.update { it.copy(activeFormat = updatedActive) }
            return
        }

        val targetId = resolveActiveParagraphId()
        val targetParagraph = targetId?.let { id ->
            state.document.blocks.filterIsInstance<ParagraphBlock>().firstOrNull { it.id == id }
        }

        if (targetId != null && targetParagraph != null) {
            val hasRangeSelection = sel.blockId == targetId && sel.startOffset != sel.endOffset
            if (hasRangeSelection) {
                hasPendingTypingFormat = false
                mutateDocument { doc ->
                    doc.copy(blocks = doc.blocks.map { blk ->
                        if (blk is ParagraphBlock && blk.id == targetId) {
                            FormattingEngine.applyInlineFormat(blk, sel.startOffset, sel.endOffset, transform)
                        } else blk
                    })
                }
                val refreshedParagraph = _uiState.value.document.blocks
                    .filterIsInstance<ParagraphBlock>()
                    .firstOrNull { it.id == targetId }
                val syncedFormat = refreshedParagraph?.let {
                    FormattingEngine.extractFormatForSelection(it, sel.startOffset, sel.endOffset)
                } ?: updatedActive
                _uiState.update { it.copy(activeFormat = syncedFormat) }
            } else {
                // Collapsed cursor: immediately arm/disarm active typing format without corrupting existing text.
                // If paragraph is empty, stamp the empty base run so placeholder & caret match immediately.
                hasPendingTypingFormat = true
                if (targetParagraph.plainText.isEmpty()) {
                    mutateDocument(recordHistory = false) { doc ->
                        doc.copy(blocks = doc.blocks.map { blk ->
                            if (blk is ParagraphBlock && blk.id == targetId) {
                                blk.copy(runs = listOf(TextRun("", updatedActive)))
                            } else blk
                        })
                    }
                }
                _uiState.update { current ->
                    val nextSel = if (current.selection.blockId == targetId && current.selection.cellId == null) {
                        current.selection
                    } else {
                        ActiveSelection(
                            blockId = targetId,
                            cellId = null,
                            startOffset = targetParagraph.plainText.length,
                            endOffset = targetParagraph.plainText.length
                        )
                    }
                    current.copy(
                        selection = nextSel,
                        activeFormat = updatedActive
                    )
                }
            }
        } else {
            hasPendingTypingFormat = true
            _uiState.update { it.copy(activeFormat = updatedActive) }
        }
    }

    private fun mutateTableCell(blockId: String, cellId: String, transform: (TableCellModel) -> TableCellModel) {
        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is TableBlock && blk.id == blockId) {
                    blk.copy(rows = blk.rows.map { row ->
                        row.copy(cells = row.cells.map { cell ->
                            if (cell.id == cellId) transform(cell) else cell
                        })
                    })
                } else blk
            })
        }
    }

    private fun insertBlockAfterSelection(block: DocumentBlock) {
        insertBlocksAfterSelection(listOf(block))
    }

    private fun insertBlocksAfterSelection(newBlocks: List<DocumentBlock>) {
        val selId = _uiState.value.selection.blockId
        mutateDocument { doc ->
            val mutable = doc.blocks.toMutableList()
            val idx = mutable.indexOfFirst { it.id == selId }
            if (idx >= 0) {
                mutable.addAll(idx + 1, newBlocks)
            } else {
                mutable.addAll(newBlocks)
            }
            doc.copy(blocks = mutable)
        }
    }

    private fun resolveActiveParagraphId(): String? {
        val blocks = _uiState.value.document.blocks
        val currentId = _uiState.value.selection.blockId
        val matchesParagraph = blocks.any { it is ParagraphBlock && it.id == currentId }
        if (matchesParagraph) return currentId
        return blocks.filterIsInstance<ParagraphBlock>().firstOrNull()?.id
    }

    private fun mutateDocument(
        recordHistory: Boolean = true,
        transform: (DocumentModel) -> DocumentModel
    ) {
        val current = _uiState.value.document
        val rawUpdated = transform(current)
        if (rawUpdated == current) return
        val academicSynced = if (rawUpdated.academicConfig.style != AcademicFormatStyle.NONE) {
            AcademicCitationEngine.synchronizeDocument(rawUpdated)
        } else {
            rawUpdated
        }
        val updated = TocService.evaluateOutdatedState(academicSynced)
        if (updated == current) return
        if (recordHistory) {
            undoRedo.recordSnapshot(current)
        }
        applyMutatedDocument(updated)
    }

    private fun applyMutatedDocument(updated: DocumentModel) {
        val state = _uiState.value
        val pages = PaginationEngine.paginate(updated, state.viewMode)
        val stats = DocumentAnalysisEngine.computeStats(updated, state.viewMode)
        val matches = if (state.isSearchBarVisible && state.searchQuery.isNotBlank()) {
            DocumentAnalysisEngine.findMatches(updated, state.searchQuery)
        } else emptyList()

        _uiState.update {
            it.copy(
                document = updated,
                pages = pages,
                stats = stats,
                searchMatches = matches,
                saveStatus = SaveStatus.UNSAVED,
                canUndo = undoRedo.canUndo,
                canRedo = undoRedo.canRedo
            )
        }
        scheduleAutosave()
        if (state.autoUpdateTocEnabled && updated.blocks.any { it is TableOfContentsBlock && it.isOutdated }) {
            scheduleDebouncedTocAutoRefresh()
        }
    }

    private fun postToast(message: String) {
        _uiState.update { it.copy(statusToast = message) }
    }

    // ---------------------------------------------------------------------------------------------
    // Custom API Key Management & Intelligent AI Writing Assistant (Tone, Rewrite, Live Grammar)
    // ---------------------------------------------------------------------------------------------

    private fun refreshAiConfigFromVault() {
        val service = aiService ?: return
        val snapshot = service.loadConfig()
        _uiState.update { state ->
            state.copy(aiState = state.aiState.copy(config = snapshot))
        }
    }

    fun openAiSettings() {
        refreshAiConfigFromVault()
        _uiState.update { state ->
            state.copy(
                activeDialog = EditorDialog.AiSettings,
                aiState = state.aiState.copy(
                    validationFeedback = null,
                    validationError = null
                )
            )
        }
    }

    fun clearAiValidationMessages() {
        _uiState.update { state ->
            state.copy(
                aiState = state.aiState.copy(
                    validationFeedback = null,
                    validationError = null
                )
            )
        }
    }

    fun validateAndSaveAiApiKey(
        rawApiKey: String?,
        provider: AiProvider,
        modelName: String,
        customEndpointUrl: String,
        realtimeGrammarEnabled: Boolean
    ) {
        val service = aiService ?: run {
            postToast("Servicio de IA no disponible en esta sesión")
            return
        }
        aiKeyValidationJob?.cancel()
        aiKeyValidationJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    aiState = state.aiState.copy(
                        isValidatingKey = true,
                        validationFeedback = null,
                        validationError = null
                    )
                )
            }
            when (
                val result = service.validateAndSaveApiKey(
                    rawApiKey = rawApiKey,
                    provider = provider,
                    modelName = modelName,
                    customEndpointUrl = customEndpointUrl,
                    realtimeGrammarEnabled = realtimeGrammarEnabled
                )
            ) {
                is AiResult.Success -> {
                    lastLiveCheckedText = null
                    _uiState.update { state ->
                        state.copy(
                            aiState = state.aiState.copy(
                                config = result.data,
                                isValidatingKey = false,
                                validationFeedback = "Clave validada y guardada con cifrado local AES-256.",
                                validationError = null,
                                actionError = null
                            )
                        )
                    }
                    postToast("Asistente IA activado (${result.data.provider.labelEs})")
                    val activeParagraphId = resolveActiveParagraphId()
                    val activeText = _uiState.value.document.blocks
                        .filterIsInstance<ParagraphBlock>()
                        .firstOrNull { it.id == activeParagraphId }
                        ?.plainText
                    if (activeParagraphId != null && !activeText.isNullOrBlank()) {
                        scheduleLiveGrammarCheck(activeParagraphId, activeText)
                    }
                }

                is AiResult.Failure -> {
                    val refreshed = service.loadConfig()
                    _uiState.update { state ->
                        state.copy(
                            aiState = state.aiState.copy(
                                config = refreshed,
                                isValidatingKey = false,
                                validationFeedback = null,
                                validationError = result.error.userMessageEs
                            )
                        )
                    }
                }
            }
        }
    }

    fun setAiRealtimeGrammarEnabled(enabled: Boolean) {
        val service = aiService ?: return
        val updated = service.updateRealtimeGrammarEnabled(enabled)
        if (!enabled) {
            liveGrammarJob?.cancel()
            lastLiveCheckedText = null
        }
        _uiState.update { state ->
            state.copy(
                aiState = state.aiState.copy(
                    config = updated,
                    isLiveGrammarChecking = if (enabled) state.aiState.isLiveGrammarChecking else false,
                    liveGrammarResult = if (enabled) state.aiState.liveGrammarResult else null,
                    liveGrammarError = if (enabled) state.aiState.liveGrammarError else null
                )
            )
        }
        if (enabled && updated.isAiActive) {
            val activeParagraphId = resolveActiveParagraphId()
            val activeText = _uiState.value.document.blocks
                .filterIsInstance<ParagraphBlock>()
                .firstOrNull { it.id == activeParagraphId }
                ?.plainText
            if (activeParagraphId != null && !activeText.isNullOrBlank()) {
                scheduleLiveGrammarCheck(activeParagraphId, activeText)
            }
        }
    }

    fun clearAiApiKey() {
        aiKeyValidationJob?.cancel()
        activeAiActionJob?.cancel()
        liveGrammarJob?.cancel()
        lastLiveCheckedText = null
        val cleared = aiService?.clearApiKey() ?: _uiState.value.aiState.config.copy(
            isKeyConfigured = false,
            isKeyValidated = false,
            maskedApiKey = "",
            validatedAtEpochMs = null
        )
        _uiState.update { state ->
            state.copy(
                aiState = state.aiState.copy(
                    config = cleared,
                    isValidatingKey = false,
                    validationFeedback = "Clave eliminada del almacén cifrado.",
                    validationError = null,
                    isProcessingAction = false,
                    transformResult = null,
                    grammarDialogResult = null,
                    actionError = null,
                    isLiveGrammarChecking = false,
                    liveGrammarResult = null,
                    liveGrammarError = null
                )
            )
        }
        postToast("Clave de API eliminada")
    }

    fun openAiAssistant(
        initialAction: AiAssistAction = AiAssistAction.ImproveTone(AiToneStyle.FORMAL),
        autoRun: Boolean = false
    ) {
        val config = aiService?.loadConfig() ?: _uiState.value.aiState.config
        if (!config.isAiActive) {
            _uiState.update { state ->
                state.copy(
                    activeDialog = EditorDialog.AiSettings,
                    aiState = state.aiState.copy(
                        config = config,
                        validationError = "Activa y valida tu clave de API para desbloquear el Asistente IA."
                    )
                )
            }
            return
        }

        val target = captureActiveAiTextTarget()
        _uiState.update { state ->
            state.copy(
                activeDialog = EditorDialog.AiAssistant,
                isContextMenuVisible = false,
                aiState = state.aiState.copy(
                    config = config,
                    selectedAction = initialAction,
                    sourceParagraphId = target?.paragraphId,
                    sourceRangeStart = target?.startOffset ?: 0,
                    sourceRangeEnd = target?.endOffset ?: 0,
                    sourceText = target?.text.orEmpty(),
                    transformResult = null,
                    grammarDialogResult = null,
                    actionError = null,
                    isProcessingAction = false
                )
            )
        }
        if (autoRun && !target?.text.isNullOrBlank()) {
            runAiAssistantAction(initialAction, bypassCache = false)
        }
    }

    fun runAiAssistantAction(
        action: AiAssistAction,
        bypassCache: Boolean = false
    ) {
        val service = aiService ?: return
        val currentState = _uiState.value
        val config = service.loadConfig()
        if (!config.isAiActive) {
            _uiState.update { state ->
                state.copy(
                    aiState = state.aiState.copy(
                        config = config,
                        isProcessingAction = false,
                        actionError = AiServiceError.MissingApiKey
                    )
                )
            }
            return
        }

        var sourceParagraphId = currentState.aiState.sourceParagraphId
        var sourceStart = currentState.aiState.sourceRangeStart
        var sourceEnd = currentState.aiState.sourceRangeEnd
        var sourceText = currentState.aiState.sourceText
        if (sourceText.isBlank()) {
            val freshTarget = captureActiveAiTextTarget()
            sourceParagraphId = freshTarget?.paragraphId
            sourceStart = freshTarget?.startOffset ?: 0
            sourceEnd = freshTarget?.endOffset ?: 0
            sourceText = freshTarget?.text.orEmpty()
        }

        if (sourceText.isBlank()) {
            _uiState.update { state ->
                state.copy(
                    aiState = state.aiState.copy(
                        selectedAction = action,
                        isProcessingAction = false,
                        actionError = AiServiceError.Unknown("Escribe o selecciona texto en el documento antes de ejecutar la IA.")
                    )
                )
            }
            return
        }

        val language = currentState.document.language
        activeAiActionJob?.cancel()
        activeAiActionJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    aiState = state.aiState.copy(
                        config = config,
                        selectedAction = action,
                        sourceParagraphId = sourceParagraphId,
                        sourceRangeStart = sourceStart,
                        sourceRangeEnd = sourceEnd,
                        sourceText = sourceText,
                        isProcessingAction = true,
                        actionError = null,
                        transformResult = null,
                        grammarDialogResult = null
                    )
                )
            }

            when (action) {
                is AiAssistAction.ImproveTone -> {
                    when (val res = service.improveTone(sourceText, action.tone, language, bypassCache)) {
                        is AiResult.Success -> _uiState.update { state ->
                            state.copy(
                                aiState = state.aiState.copy(
                                    isProcessingAction = false,
                                    transformResult = res.data,
                                    grammarDialogResult = null,
                                    actionError = null
                                )
                            )
                        }
                        is AiResult.Failure -> handleAiActionFailure(res.error)
                    }
                }

                is AiAssistAction.SmartRewrite -> {
                    when (val res = service.smartRewrite(sourceText, action.mode, language, bypassCache)) {
                        is AiResult.Success -> _uiState.update { state ->
                            state.copy(
                                aiState = state.aiState.copy(
                                    isProcessingAction = false,
                                    transformResult = res.data,
                                    grammarDialogResult = null,
                                    actionError = null
                                )
                            )
                        }
                        is AiResult.Failure -> handleAiActionFailure(res.error)
                    }
                }

                AiAssistAction.GrammarCheck -> {
                    val paragraphId = sourceParagraphId ?: resolveActiveParagraphId().orEmpty()
                    when (val res = service.checkGrammarAndSpelling(paragraphId, sourceText, language, bypassCache)) {
                        is AiResult.Success -> _uiState.update { state ->
                            state.copy(
                                aiState = state.aiState.copy(
                                    isProcessingAction = false,
                                    grammarDialogResult = res.data,
                                    transformResult = null,
                                    actionError = null
                                )
                            )
                        }
                        is AiResult.Failure -> handleAiActionFailure(res.error)
                    }
                }
            }
        }
    }

    private fun handleAiActionFailure(error: AiServiceError) {
        val refreshedConfig = aiService?.loadConfig() ?: _uiState.value.aiState.config
        _uiState.update { state ->
            state.copy(
                aiState = state.aiState.copy(
                    config = refreshedConfig,
                    isProcessingAction = false,
                    actionError = error
                )
            )
        }
    }

    fun cancelActiveAiRequest() {
        activeAiActionJob?.cancel()
        _uiState.update { state ->
            state.copy(aiState = state.aiState.copy(isProcessingAction = false))
        }
    }

    fun applyAiResultToDocument(insertBelow: Boolean = false) {
        val state = _uiState.value
        val ai = state.aiState
        val replacement = ai.transformResult?.resultText
            ?: ai.grammarDialogResult?.correctedText
            ?: return
        val targetId = ai.sourceParagraphId ?: resolveActiveParagraphId() ?: return
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return

        if (insertBelow) {
            val baseFormat = paragraph.runs.firstOrNull()?.format ?: state.activeFormat
            val insertedBlock = ParagraphBlock(
                styleType = ParagraphStyleType.NORMAL,
                alignment = paragraph.alignment,
                lineSpacing = paragraph.lineSpacing,
                runs = listOf(TextRun(replacement, baseFormat))
            )
            mutateDocument { doc ->
                val mutable = doc.blocks.toMutableList()
                val idx = mutable.indexOfFirst { it.id == targetId }
                if (idx >= 0) mutable.add(idx + 1, insertedBlock) else mutable.add(insertedBlock)
                doc.copy(blocks = mutable)
            }
            _uiState.update { current ->
                current.copy(
                    activeDialog = EditorDialog.None,
                    selection = ActiveSelection(
                        blockId = insertedBlock.id,
                        startOffset = replacement.length,
                        endOffset = replacement.length
                    ),
                    selectionCommandEpoch = current.selectionCommandEpoch + 1,
                    aiState = current.aiState.copy(
                        transformResult = null,
                        grammarDialogResult = null,
                        actionError = null
                    )
                )
            }
            postToast("Texto generado por IA insertado debajo")
            return
        }

        val currentText = paragraph.plainText
        val start = ai.sourceRangeStart.coerceIn(0, currentText.length)
        val end = ai.sourceRangeEnd.coerceIn(start, currentText.length)
        val newParagraphText = if (end > start && end <= currentText.length) {
            currentText.substring(0, start) + replacement + currentText.substring(end)
        } else {
            replacement
        }
        val newCursorOffset = if (end > start) start + replacement.length else newParagraphText.length
        val preserveFormat = FormattingEngine.extractFormatForSelection(paragraph, start, end.coerceAtLeast(start))

        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == targetId) {
                    FormattingEngine.updateParagraphText(
                        paragraph = blk,
                        newText = newParagraphText,
                        activeTypingFormat = preserveFormat,
                        newCursorOffset = newCursorOffset
                    )
                } else blk
            })
        }

        lastLiveCheckedText = newParagraphText
        _uiState.update { current ->
            current.copy(
                activeDialog = EditorDialog.None,
                selection = ActiveSelection(
                    blockId = targetId,
                    startOffset = newCursorOffset,
                    endOffset = newCursorOffset
                ),
                selectionCommandEpoch = current.selectionCommandEpoch + 1,
                aiState = current.aiState.copy(
                    transformResult = null,
                    grammarDialogResult = null,
                    actionError = null,
                    liveGrammarResult = if (current.aiState.liveGrammarResult?.sourceParagraphId == targetId) {
                        null
                    } else {
                        current.aiState.liveGrammarResult
                    }
                )
            )
        }
        postToast("Sugerencia de IA aplicada")
    }

    private fun scheduleLiveGrammarCheck(blockId: String, text: String) {
        val service = aiService ?: return
        val config = _uiState.value.aiState.config
        if (!config.isAiActive || !config.realtimeGrammarEnabled) return

        liveGrammarJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < 12 || trimmed == lastLiveCheckedText) {
            if (trimmed.length < 12) {
                _uiState.update { state ->
                    state.copy(
                        aiState = state.aiState.copy(
                            isLiveGrammarChecking = false,
                            liveGrammarResult = null,
                            liveGrammarError = null
                        )
                    )
                }
            }
            return
        }

        val language = _uiState.value.document.language
        liveGrammarJob = viewModelScope.launch {
            delay(liveGrammarDebounceMs)
            // Verify paragraph text hasn't changed during debounce window
            val currentText = _uiState.value.document.blocks
                .filterIsInstance<ParagraphBlock>()
                .firstOrNull { it.id == blockId }
                ?.plainText ?: return@launch
            if (currentText != text) return@launch

            _uiState.update { state ->
                state.copy(aiState = state.aiState.copy(isLiveGrammarChecking = true, liveGrammarError = null))
            }

            when (val result = service.checkGrammarAndSpelling(blockId, text, language, bypassCache = false)) {
                is AiResult.Success -> {
                    val latestText = _uiState.value.document.blocks
                        .filterIsInstance<ParagraphBlock>()
                        .firstOrNull { it.id == blockId }
                        ?.plainText
                    if (latestText != text) {
                        _uiState.update { state ->
                            state.copy(aiState = state.aiState.copy(isLiveGrammarChecking = false))
                        }
                        return@launch
                    }
                    lastLiveCheckedText = text.trim()
                    val grammarResult = result.data
                    _uiState.update { state ->
                        state.copy(
                            aiState = state.aiState.copy(
                                isLiveGrammarChecking = false,
                                liveGrammarResult = grammarResult.takeIf { it.issues.isNotEmpty() },
                                liveGrammarError = null
                            )
                        )
                    }
                }

                is AiResult.Failure -> {
                    val refreshed = service.loadConfig()
                    _uiState.update { state ->
                        state.copy(
                            aiState = state.aiState.copy(
                                config = refreshed,
                                isLiveGrammarChecking = false,
                                liveGrammarError = if (result.error.requiresKeyAttention) {
                                    result.error.userMessageEs
                                } else {
                                    null
                                }
                            )
                        )
                    }
                }
            }
        }
    }

    fun applySingleLiveGrammarIssue(issueId: String) {
        val grammar = _uiState.value.aiState.liveGrammarResult ?: return
        val issue = grammar.issues.firstOrNull { it.id == issueId } ?: return
        val paragraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == grammar.sourceParagraphId } ?: return

        val currentText = paragraph.plainText
        val idx = currentText.indexOf(issue.originalFragment)
        if (idx < 0) {
            dismissLiveGrammarIssue(issueId)
            return
        }
        val updatedText = currentText.replaceRange(idx, idx + issue.originalFragment.length, issue.suggestedReplacement)
        val cursorOffset = idx + issue.suggestedReplacement.length
        val fmt = FormattingEngine.extractFormatForSelection(paragraph, idx, idx + issue.originalFragment.length)

        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == paragraph.id) {
                    FormattingEngine.updateParagraphText(
                        paragraph = blk,
                        newText = updatedText,
                        activeTypingFormat = fmt,
                        newCursorOffset = cursorOffset
                    )
                } else blk
            })
        }

        val remainingIssues = grammar.issues.filterNot { it.id == issueId }
        lastLiveCheckedText = updatedText.trim()
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(
                    blockId = paragraph.id,
                    startOffset = cursorOffset,
                    endOffset = cursorOffset
                ),
                selectionCommandEpoch = state.selectionCommandEpoch + 1,
                aiState = state.aiState.copy(
                    liveGrammarResult = if (remainingIssues.isEmpty()) {
                        null
                    } else {
                        grammar.copy(sourceText = updatedText, issues = remainingIssues)
                    }
                )
            )
        }
        postToast("Corrección aplicada: \"${issue.suggestedReplacement}\"")
    }

    fun applyAllLiveGrammarCorrections() {
        val grammar = _uiState.value.aiState.liveGrammarResult ?: return
        val paragraph = _uiState.value.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == grammar.sourceParagraphId } ?: return
        val corrected = grammar.correctedText
        val fmt = paragraph.runs.firstOrNull()?.format ?: _uiState.value.activeFormat

        mutateDocument { doc ->
            doc.copy(blocks = doc.blocks.map { blk ->
                if (blk is ParagraphBlock && blk.id == paragraph.id) {
                    FormattingEngine.updateParagraphText(
                        paragraph = blk,
                        newText = corrected,
                        activeTypingFormat = fmt,
                        newCursorOffset = corrected.length
                    )
                } else blk
            })
        }

        lastLiveCheckedText = corrected.trim()
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(
                    blockId = paragraph.id,
                    startOffset = corrected.length,
                    endOffset = corrected.length
                ),
                selectionCommandEpoch = state.selectionCommandEpoch + 1,
                aiState = state.aiState.copy(liveGrammarResult = null, liveGrammarError = null)
            )
        }
        postToast("Se aplicaron todas las correcciones ortográficas y gramaticales")
    }

    fun dismissLiveGrammarIssue(issueId: String) {
        _uiState.update { state ->
            val current = state.aiState.liveGrammarResult ?: return@update state
            val remaining = current.issues.filterNot { it.id == issueId }
            state.copy(
                aiState = state.aiState.copy(
                    liveGrammarResult = if (remaining.isEmpty()) null else current.copy(issues = remaining)
                )
            )
        }
    }

    fun dismissLiveGrammarBanner() {
        _uiState.update { state ->
            state.copy(
                aiState = state.aiState.copy(
                    liveGrammarResult = null,
                    liveGrammarError = null
                )
            )
        }
    }

    private data class AiTextTarget(
        val paragraphId: String,
        val startOffset: Int,
        val endOffset: Int,
        val text: String
    )

    private fun captureActiveAiTextTarget(): AiTextTarget? {
        val state = _uiState.value
        val targetId = resolveActiveParagraphId() ?: return null
        val paragraph = state.document.blocks
            .filterIsInstance<ParagraphBlock>()
            .firstOrNull { it.id == targetId } ?: return null
        val fullText = paragraph.plainText
        val start = minOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, fullText.length)
        val end = maxOf(state.selection.startOffset, state.selection.endOffset).coerceIn(0, fullText.length)
        return if (end > start) {
            AiTextTarget(
                paragraphId = paragraph.id,
                startOffset = start,
                endOffset = end,
                text = fullText.substring(start, end)
            )
        } else {
            AiTextTarget(
                paragraphId = paragraph.id,
                startOffset = 0,
                endOffset = fullText.length,
                text = fullText
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Automatic Table of Contents (Tabla de contenido / Índice automático)
    // ---------------------------------------------------------------------------------------------

    fun openTocOptions() {
        _uiState.update { it.copy(activeDialog = EditorDialog.TocOptions) }
    }

    fun insertAutomaticToc(
        maxLevel: Int = 3,
        includeSubtitle: Boolean = false,
        leaderStyle: TocLeaderStyle = TocLeaderStyle.DOTS
    ) {
        val hadExisting = _uiState.value.document.blocks.any { it is TableOfContentsBlock }
        tocAutoRefreshJob?.cancel()
        mutateDocument { doc ->
            TocService.insertOrReplaceToc(
                document = doc,
                insertIndex = 0,
                maxLevel = maxLevel.coerceIn(1, 5),
                includeSubtitle = includeSubtitle,
                leaderStyle = leaderStyle
            )
        }
        val toc = TocService.findFirstTocBlock(_uiState.value.document)
        if (toc != null) {
            _uiState.update { state ->
                state.copy(
                    currentPageNumber = 1,
                    selection = ActiveSelection(blockId = toc.id, startOffset = 0, endOffset = 0),
                    selectionCommandEpoch = state.selectionCommandEpoch + 1L
                )
            }
            val count = toc.entries.size
            val msg = if (hadExisting) {
                "Tabla de contenido actualizada ($count encabezados)"
            } else {
                "Tabla de contenido insertada ($count encabezados)"
            }
            postToast(msg)
        }
    }

    fun refreshTableOfContents() {
        tocAutoRefreshJob?.cancel()
        val hadToc = _uiState.value.document.blocks.any { it is TableOfContentsBlock }
        if (!hadToc) {
            postToast("No hay ninguna tabla de contenido para actualizar")
            return
        }
        mutateDocument { doc ->
            TocService.refreshAllTocBlocks(doc)
        }
        val count = TocService.findFirstTocBlock(_uiState.value.document)?.entries?.size ?: 0
        postToast("Tabla de contenido actualizada ($count encabezados)")
    }

    fun removeTableOfContents(tocBlockId: String? = null) {
        tocAutoRefreshJob?.cancel()
        val currentDoc = _uiState.value.document
        if (currentDoc.blocks.none { it is TableOfContentsBlock }) return

        mutateDocument { doc ->
            if (tocBlockId != null) {
                TocService.removeTocBlock(doc, tocBlockId)
            } else {
                TocService.removeAllTocBlocks(doc)
            }
        }
        val nextParagraph = _uiState.value.document.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
        if (nextParagraph != null) {
            _uiState.update { state ->
                if (state.selection.blockId == tocBlockId || tocBlockId == null) {
                    state.copy(
                        selection = ActiveSelection(blockId = nextParagraph.id, startOffset = 0, endOffset = 0)
                    )
                } else state
            }
        }
        postToast("Tabla de contenido eliminada")
    }

    fun setAutoUpdateTocEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoUpdateTocEnabled = enabled) }
        if (enabled && _uiState.value.document.blocks.any { it is TableOfContentsBlock && it.isOutdated }) {
            scheduleDebouncedTocAutoRefresh()
        } else if (!enabled) {
            tocAutoRefreshJob?.cancel()
        }
    }

    fun selectTocBlock(tocBlockId: String) {
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(blockId = tocBlockId, startOffset = 0, endOffset = 0),
                isContextMenuVisible = false
            )
        }
    }

    fun clearTocSelection() {
        val selectedId = _uiState.value.selection.blockId ?: return
        val isTocSelected = _uiState.value.document.blocks
            .filterIsInstance<TableOfContentsBlock>()
            .any { it.id == selectedId }
        if (!isTocSelected) return
        _uiState.update { state ->
            state.copy(
                selection = ActiveSelection(blockId = null, startOffset = 0, endOffset = 0),
                isContextMenuVisible = false
            )
        }
    }

    fun navigateToTocEntry(entry: TocEntry) {
        val state = _uiState.value
        val blocks = state.document.blocks
        val targetBlock = blocks.firstOrNull { it.id == entry.id }
            ?: blocks.getOrNull(entry.blockIndex)
            ?: return

        val resolvedPage = state.pages
            .firstOrNull { page -> page.blocks.any { it.id == targetBlock.id } }
            ?.pageNumber
            ?: entry.pageNumber.coerceIn(1, state.pages.size.coerceAtLeast(1))

        val nextHighlightEpoch = state.highlightEpoch + 1L
        _uiState.update { current ->
            val paragraph = targetBlock as? ParagraphBlock
            val resolvedFormat = paragraph?.let { FormattingEngine.extractFormatForSelection(it, 0, 0) } ?: current.activeFormat
            current.copy(
                currentPageNumber = resolvedPage,
                selection = ActiveSelection(blockId = targetBlock.id, startOffset = 0, endOffset = 0),
                activeFormat = resolvedFormat,
                activeParagraphStyle = paragraph?.styleType ?: current.activeParagraphStyle,
                activeAlignment = paragraph?.alignment ?: current.activeAlignment,
                activeLineSpacing = paragraph?.lineSpacing ?: current.activeLineSpacing,
                activeListType = paragraph?.listType ?: current.activeListType,
                selectionCommandEpoch = current.selectionCommandEpoch + 1L,
                highlightedBlockId = targetBlock.id,
                highlightEpoch = nextHighlightEpoch,
                isContextMenuVisible = false
            )
        }

        tocHighlightJob?.cancel()
        tocHighlightJob = viewModelScope.launch {
            delay(tocHighlightDurationMs)
            _uiState.update { current ->
                if (current.highlightEpoch == nextHighlightEpoch) {
                    current.copy(highlightedBlockId = null)
                } else {
                    current
                }
            }
        }
    }

    private fun scheduleDebouncedTocAutoRefresh() {
        tocAutoRefreshJob?.cancel()
        tocAutoRefreshJob = viewModelScope.launch {
            delay(tocAutoUpdateDebounceMs)
            val currentDoc = _uiState.value.document
            if (_uiState.value.autoUpdateTocEnabled &&
                currentDoc.blocks.any { it is TableOfContentsBlock && it.isOutdated }
            ) {
                mutateDocument(recordHistory = false) { doc ->
                    TocService.refreshAllTocBlocks(doc)
                }
            }
        }
    }

    class Factory(
        private val repository: DocumentRepository,
        private val initialDarkMode: Boolean = false,
        private val onPersistDarkMode: (Boolean) -> Unit = {},
        private val docxService: DocxService? = null,
        private val autosaveService: AutosaveService? = null,
        private val storageFolderService: StorageFolderService? = null,
        private val backupService: LibraryBackupService? = null,
        private val aiService: AiWritingAssistantEngine? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            return EditorViewModel(
                repository = repository,
                initialDarkMode = initialDarkMode,
                onPersistDarkMode = onPersistDarkMode,
                savedStateHandle = extras.createSavedStateHandle(),
                docxService = docxService,
                autosaveService = autosaveService,
                storageFolderService = storageFolderService,
                backupService = backupService,
                aiService = aiService
            ) as T
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return EditorViewModel(
                repository = repository,
                initialDarkMode = initialDarkMode,
                onPersistDarkMode = onPersistDarkMode,
                docxService = docxService,
                autosaveService = autosaveService,
                storageFolderService = storageFolderService,
                backupService = backupService,
                aiService = aiService
            ) as T
        }
    }

    companion object {
        private const val KEY_DOC_ID = "state_doc_id"
        private const val KEY_SCREEN = "state_screen"
        private const val KEY_WORKSPACE_MODE = "state_workspace_mode"
        private const val KEY_VIEW_MODE = "state_view_mode"
        private const val KEY_ZOOM_PERCENT = "state_zoom_percent"
        private const val KEY_ACTIVE_TAB = "state_active_tab"
        private const val KEY_RIBBON_EXPANDED = "state_ribbon_expanded"
        private const val KEY_SIDE_PANEL_VISIBLE = "state_side_panel_visible"
        private const val KEY_SIDE_PANEL_TAB = "state_side_panel_tab"
        private const val KEY_CURRENT_PAGE = "state_current_page"
        private const val KEY_SEL_BLOCK_ID = "state_sel_block_id"
        private const val KEY_SEL_CELL_ID = "state_sel_cell_id"
        private const val KEY_SEL_RANGE_END_CELL_ID = "state_sel_range_end_cell_id"
        private const val KEY_SEL_START = "state_sel_start"
        private const val KEY_SEL_END = "state_sel_end"
    }
}
