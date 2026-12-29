package com.example.presentation.viewmodel

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.data.autosave.AutosaveService
import com.example.data.docx.DocxService
import com.example.data.media.ImportedImageAsset
import com.example.data.storage.ExportDocumentFormat
import com.example.data.storage.FolderSaveResult
import com.example.data.storage.StorageFolderService
import com.example.domain.command.CommandSource
import com.example.domain.command.EditorCommand
import com.example.domain.command.EditorCommandDispatcher
import com.example.domain.command.TextNavigationEngine
import com.example.domain.engine.DictationTextProcessor
import com.example.domain.engine.DocumentAnalysisEngine
import com.example.domain.engine.FormattingEngine
import com.example.domain.engine.ImageLayoutEngine
import com.example.domain.engine.PaginationEngine
import com.example.domain.engine.TableEngine
import com.example.domain.engine.UndoRedoManager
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
import com.example.domain.model.TableBlock
import com.example.domain.model.TableBorderStyle
import com.example.domain.model.TableBorders
import com.example.domain.model.TableCellModel
import com.example.domain.model.TableCellPadding
import com.example.domain.model.TableRowModel
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextRun
import com.example.domain.model.TextScript
import com.example.domain.model.TextStyleFormat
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
    private val storageFolderService: StorageFolderService? = null
) : ViewModel(), EditorCommandDispatcher {

    private val undoRedo = UndoRedoManager()
    private var autosaveJob: Job? = null
    private var hasPendingTypingFormat: Boolean = false
    private val librarySearchFlow = MutableStateFlow("")
    private val activeDocumentIdFlow = MutableStateFlow<String?>(null)

    private val _uiState = MutableStateFlow(buildInitialUiState(initialDarkMode))
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    init {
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
                .collect { revisions ->
                    _uiState.update { it.copy(currentRevisions = revisions) }
                }
        }
    }

    private fun loadInitialDocument() {
        viewModelScope.launch {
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
        _uiState.update { state ->
            val shouldExpand = if (state.activeTab == tab && state.isRibbonExpanded) {
                true // Keep expanded on re-tap; use chevron to collapse cleanly
            } else {
                true
            }
            state.copy(activeTab = tab, isRibbonExpanded = shouldExpand)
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
        when (targetBlock) {
            is ParagraphBlock -> {
                val firstFmt = targetBlock.runs.firstOrNull()?.format ?: state.activeFormat
                _uiState.update { current ->
                    current.copy(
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
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L
                    )
                }
            }
            is TableBlock -> {
                val firstCellId = targetBlock.rows.firstOrNull()?.cells?.firstOrNull()?.id
                _uiState.update { current ->
                    current.copy(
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
                        selection = ActiveSelection(blockId = targetBlock.id),
                        selectionCommandEpoch = current.selectionCommandEpoch + 1L
                    )
                }
            }
            else -> Unit
        }
    }

    fun dismissDialog() {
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
            EditorCommand.CopySelection -> Unit // Clipboard write handled at UI boundary via selectedPlainText()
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
        val hasUnsavedChanges = state.saveStatus != SaveStatus.SAVED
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
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyFileOperation = true) }
            val result = service.importFromUri(uri)
            val importedDoc = result.document
            if (!result.isSuccess || importedDoc == null) {
                _uiState.update { it.copy(isBusyFileOperation = false) }
                postToast(result.errorMessage ?: "No se pudo importar el archivo .docx")
                return@launch
            }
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
                activeListType = updatedParagraph?.listType ?: it.activeListType
            )
        }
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
        val theme = _uiState.value.document.pageSetup.themePreset
        val basePreset = FormattingEngine.stylePresetFormat(styleType)
        val themedFormat = when (styleType) {
            ParagraphStyleType.HEADING_1, ParagraphStyleType.HEADING_2 -> basePreset.copy(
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
        val trailingParagraph = ParagraphBlock(
            runs = listOf(TextRun("", FormattingEngine.stylePresetFormat(ParagraphStyleType.NORMAL)))
        )
        insertBlocksAfterSelection(listOf(pageBreak, trailingParagraph))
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
        val updated = transform(current)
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
    }

    private fun postToast(message: String) {
        _uiState.update { it.copy(statusToast = message) }
    }

    class Factory(
        private val repository: DocumentRepository,
        private val initialDarkMode: Boolean = false,
        private val onPersistDarkMode: (Boolean) -> Unit = {},
        private val docxService: DocxService? = null,
        private val autosaveService: AutosaveService? = null,
        private val storageFolderService: StorageFolderService? = null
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
                storageFolderService = storageFolderService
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
                storageFolderService = storageFolderService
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
