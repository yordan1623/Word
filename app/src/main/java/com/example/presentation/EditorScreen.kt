package com.example.presentation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.backup.LibraryBackupService
import com.example.data.docx.DocxService
import com.example.data.media.DocumentImageStorage
import com.example.data.storage.ExportDocumentFormat
import com.example.domain.engine.TableEngine
import com.example.domain.engine.TocService
import com.example.domain.model.ImageBlock
import com.example.domain.model.TableBlock
import com.example.domain.model.TableOfContentsBlock
import com.example.presentation.components.DocumentCanvas
import com.example.presentation.components.DocumentCanvasCallbacks
import com.example.presentation.components.DocumentLibraryDialog
import com.example.presentation.components.DocxImportNoticeDialog
import com.example.presentation.components.FindReplaceBar
import com.example.presentation.components.ImageEditorCallbacks
import com.example.presentation.components.ImagePropertiesPanel
import com.example.presentation.components.InsertTableDialog
import com.example.presentation.components.LanguagePickerDialog
import com.example.presentation.components.ProofingReportDialog
import com.example.presentation.components.RenameDocumentDialog
import com.example.presentation.components.RestoreBackupConfirmationDialog
import com.example.presentation.components.RevisionHistoryDialog
import com.example.presentation.components.SaveDocumentDialog
import com.example.presentation.components.TableBordersAndShadingDialog
import com.example.presentation.components.TableEditorCallbacks
import com.example.presentation.components.TocBlockCallbacks
import com.example.presentation.components.TocOptionsSheetDialog
import com.example.presentation.components.TopTitleBar
import com.example.presentation.components.WordStatsDialog
import com.example.presentation.components.WordStatusBar
import com.example.presentation.file.FileBackstageActions
import com.example.presentation.file.FileBackstageScreen
import com.example.presentation.input.EditorKeyboardShortcutScope
import com.example.presentation.input.FloatingContextActionMenu
import com.example.presentation.input.GestureFeedbackPill
import com.example.presentation.input.ShortcutRegistry
import com.example.presentation.input.ShortcutsAndGesturesDialog
import com.example.presentation.input.rememberDocumentCursorScrollController
import com.example.presentation.pdf.PdfExportPreviewDialog
import com.example.presentation.reading.FocusModeFloatingBar
import com.example.presentation.reading.ReadingModeView
import com.example.presentation.responsive.ResponsiveLayoutMetrics
import com.example.presentation.responsive.TabletWorkspaceSidePanel
import com.example.presentation.academic.AcademicSetupDialog
import com.example.presentation.academic.CitationManagerDialog
import com.example.presentation.ai.AiAssistantDialog
import com.example.presentation.ai.AiSettingsDialog
import com.example.presentation.ai.LiveAiGrammarBar
import com.example.presentation.ribbon.RibbonActions
import com.example.presentation.ribbon.WordRibbonBar
import com.example.presentation.start.WordStartScreen
import com.example.presentation.state.AppScreen
import com.example.presentation.state.EditorDialog
import com.example.presentation.state.EditorWorkspaceMode
import com.example.presentation.templates.TemplateSelectorDialog
import com.example.presentation.tramites.PeruvianFormWizardDialog
import com.example.presentation.viewmodel.EditorViewModel
import com.example.presentation.voice.VoiceDictationHud
import com.example.presentation.voice.rememberVoiceDictationSession
import com.example.ui.theme.LocalWordPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val shortcutRegistry = remember { ShortcutRegistry() }
    var isFindBarFocused by remember { mutableStateOf(false) }
    var gestureFeedback by remember { mutableStateOf<String?>(null) }
    var pendingSaveAfterFolderPick by remember { mutableStateOf<Pair<String, ExportDocumentFormat>?>(null) }

    // Hoisted canvas scroll states persist smoothly across orientation changes and Reading/Focus transitions
    val canvasListState = rememberLazyListState()
    val canvasHScrollState = rememberScrollState()
    val cursorScrollController = rememberDocumentCursorScrollController(
        listState = canvasListState,
        horizontalScrollState = canvasHScrollState
    )

    // Zero-permission Android Photo Picker (PNG, JPG, WebP) — Google Play Policy compliant
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val imported = DocumentImageStorage.importFromUri(context, uri)
                if (imported != null) {
                    viewModel.insertImage(imported)
                } else {
                    viewModel.showToast("No se pudo importar la imagen seleccionada")
                }
            }
        }
    }

    // Zero-permission SAF .docx Document Picker
    val docxImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importDocxFromUri(uri)
        }
    }

    val launchDocxImport: () -> Unit = {
        docxImportLauncher.launch(
            arrayOf(
                DocxService.DOCX_MIME_TYPE,
                "application/octet-stream"
            )
        )
    }

    // Zero-permission SAF Full Library Backup (.zip) Export & Restore Launchers
    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(LibraryBackupService.BACKUP_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            viewModel.exportLibraryBackupToUri(uri)
        }
    }

    val launchBackupExport: () -> Unit = {
        backupExportLauncher.launch(viewModel.suggestedBackupFileName())
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupFromUri(uri)
        }
    }

    val launchBackupRestore: () -> Unit = {
        backupRestoreLauncher.launch(
            arrayOf(
                LibraryBackupService.BACKUP_MIME_TYPE,
                "application/octet-stream",
                "*/*"
            )
        )
    }

    // Zero-permission SAF Folder Picker (ACTION_OPEN_DOCUMENT_TREE) with persistable grants
    lateinit var launchFolderPicker: () -> Unit
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val pending = pendingSaveAfterFolderPick
        pendingSaveAfterFolderPick = null
        if (treeUri != null) {
            viewModel.onFolderSelected(treeUri)
            if (pending != null) {
                viewModel.saveDocumentToSelectedFolder(
                    fileNameInput = pending.first,
                    format = pending.second,
                    onNeedFolderSelection = {
                        pendingSaveAfterFolderPick = pending
                        launchFolderPicker()
                    }
                )
            }
        }
    }
    launchFolderPicker = {
        folderPickerLauncher.launch(null)
    }

    val dictationSession = rememberVoiceDictationSession(
        documentLanguage = uiState.document.language,
        onInsertTranscript = { spoken ->
            viewModel.insertDictatedText(spoken)
        },
        onStatusMessage = viewModel::showToast
    )

    LaunchedEffect(dictationSession.state.isListening) {
        viewModel.setDictatingState(dictationSession.state.isListening)
    }

    LaunchedEffect(uiState.toggleDictationEpoch) {
        if (uiState.toggleDictationEpoch > 0L) {
            dictationSession.toggleDictation()
        }
    }

    // Stop active microphone cleanly when leaving the editor or entering read-only Reading Mode
    LaunchedEffect(uiState.currentScreen, uiState.workspaceMode) {
        if (uiState.currentScreen != AppScreen.EDITOR || uiState.workspaceMode == EditorWorkspaceMode.READING) {
            dictationSession.stopDictation()
        }
    }

    LaunchedEffect(uiState.statusToast) {
        val msg = uiState.statusToast ?: return@LaunchedEffect
        val isError = msg.startsWith("No se pudo", ignoreCase = true) ||
            msg.contains("dañado", ignoreCase = true) ||
            msg.contains("inválido", ignoreCase = true) ||
            msg.contains("error", ignoreCase = true)
        snackbarHostState.showSnackbar(
            message = msg,
            duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short
        )
        viewModel.consumeToast()
    }

    LaunchedEffect(gestureFeedback) {
        if (gestureFeedback != null) {
            delay(1350L)
            gestureFeedback = null
        }
    }

    val hasSelectedImage = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<ImageBlock>()
            .any { it.id == uiState.selection.blockId }
    }
    val hasSelectedTable = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<TableBlock>()
            .any { it.id == uiState.selection.blockId }
    }
    val hasSelectedToc = remember(uiState.document.blocks, uiState.selection.blockId) {
        uiState.document.blocks
            .filterIsInstance<TableOfContentsBlock>()
            .any { it.id == uiState.selection.blockId }
    }

    // Intercept system back button cleanly across dialogs, dictation, File Backstage, selected floating elements, context menu, search bar, Focus/Reading modes, and Editor -> Start Screen
    BackHandler(
        enabled = uiState.activeDialog != EditorDialog.None ||
            dictationSession.state.isListening ||
            uiState.currentScreen == AppScreen.FILE_BACKSTAGE ||
            hasSelectedImage ||
            hasSelectedTable ||
            hasSelectedToc ||
            uiState.isContextMenuVisible ||
            uiState.isSearchBarVisible ||
            uiState.workspaceMode != EditorWorkspaceMode.STANDARD ||
            uiState.currentScreen == AppScreen.EDITOR
    ) {
        when {
            uiState.activeDialog != EditorDialog.None -> viewModel.dismissDialog()
            dictationSession.state.isListening -> dictationSession.stopDictation()
            uiState.currentScreen == AppScreen.FILE_BACKSTAGE -> viewModel.closeFileBackstage()
            hasSelectedImage -> viewModel.clearImageSelection()
            hasSelectedTable -> viewModel.clearTableSelection()
            hasSelectedToc -> viewModel.clearTocSelection()
            uiState.isContextMenuVisible -> viewModel.dismissContextMenu()
            uiState.isSearchBarVisible -> viewModel.toggleSearchBar()
            uiState.workspaceMode != EditorWorkspaceMode.STANDARD -> viewModel.setWorkspaceMode(EditorWorkspaceMode.STANDARD)
            uiState.currentScreen == AppScreen.EDITOR -> viewModel.navigateToStartHome()
        }
    }

    val fileBackstageActions = remember(viewModel) {
        FileBackstageActions(
            onReturnToEditor = viewModel::closeFileBackstage,
            onOpenStartHome = viewModel::navigateToStartHome,
            onNewDocument = viewModel::createNewDocument,
            onNewFromTemplate = { viewModel.openDialog(EditorDialog.TemplateSelector) },
            onImportDocx = launchDocxImport,
            onOpenLibrary = { viewModel.openDialog(EditorDialog.DocumentLibrary) },
            onSaveLocalNow = viewModel::saveNow,
            onOpenSaveAsDialog = viewModel::openSaveDocumentDialog,
            onExportPdf = { viewModel.openDialog(EditorDialog.PdfExportPreview) },
            onOpenRevisionHistory = { viewModel.openDialog(EditorDialog.RevisionHistory) },
            onRenameDocument = { viewModel.openDialog(EditorDialog.RenameDocument) },
            onDuplicateDocument = viewModel::duplicateCurrentDocument,
            onOpenWordStats = { viewModel.openDialog(EditorDialog.WordStats) },
            onBackupLibrary = launchBackupExport,
            onRestoreLibrary = launchBackupRestore,
            onOpenLanguagePicker = { viewModel.openDialog(EditorDialog.LanguagePicker) },
            onOpenShortcutsGuide = { viewModel.openDialog(EditorDialog.ShortcutsGuide) },
            onOpenAiAssistant = { viewModel.openAiAssistant(autoRun = false) },
            onOpenAiSettings = viewModel::openAiSettings,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onToggleDarkMode = viewModel::toggleDarkMode
        )
    }

    val ribbonActions = remember(viewModel) {
        RibbonActions(
            onSelectTab = viewModel::selectTab,
            onToggleRibbonExpanded = viewModel::toggleRibbonExpanded,
            onSelectFontFamily = viewModel::setFontFamily,
            onSelectFontSize = viewModel::setFontSize,
            onStepFontSize = viewModel::stepFontSize,
            onToggleBold = viewModel::toggleBold,
            onToggleItalic = viewModel::toggleItalic,
            onToggleUnderline = viewModel::toggleUnderline,
            onToggleStrikethrough = viewModel::toggleStrikethrough,
            onToggleScript = viewModel::toggleScript,
            onSelectLetterSpacing = viewModel::setLetterSpacing,
            onTransformCase = viewModel::transformCase,
            onSelectHighlight = viewModel::setHighlightColor,
            onSelectTextColor = viewModel::setTextColor,
            onClearFormatting = viewModel::clearFormatting,
            onApplyStylePreset = viewModel::applyStylePreset,
            onSelectAlignment = viewModel::setAlignment,
            onSelectLineSpacing = viewModel::setLineSpacing,
            onToggleList = viewModel::toggleListStyle,
            onChangeIndent = viewModel::changeIndent,
            onToggleFormatPainter = viewModel::toggleFormatPainter,
            onToggleVoiceDictation = viewModel::requestToggleVoiceDictation,
            onOpenStartHome = viewModel::navigateToStartHome,
            onNewDocument = viewModel::createNewDocument,
            onNewFromTemplate = { viewModel.openDialog(EditorDialog.TemplateSelector) },
            onImportDocx = launchDocxImport,
            onOpenLibrary = { viewModel.openDialog(EditorDialog.DocumentLibrary) },
            onSaveDocument = viewModel::openSaveDocumentDialog,
            onOpenSaveAsDialog = viewModel::openSaveDocumentDialog,
            onOpenRevisionHistory = { viewModel.openDialog(EditorDialog.RevisionHistory) },
            onRenameDocument = { viewModel.openDialog(EditorDialog.RenameDocument) },
            onDuplicateDocument = viewModel::duplicateCurrentDocument,
            onExportPdf = { viewModel.openDialog(EditorDialog.PdfExportPreview) },
            onBackupLibrary = launchBackupExport,
            onRestoreLibrary = launchBackupRestore,
            onInsertImage = {
                imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onInsertCoverHeader = viewModel::insertCoverHeader,
            onOpenTableDialog = { viewModel.openDialog(EditorDialog.InsertTable) },
            onQuickInsertTable = { viewModel.insertTable(2, 3, "Nueva Tabla", true, false) },
            onInsertMergedKpiTable = viewModel::insertMergedKpiTable,
            onInsertPageBreak = viewModel::insertPageBreak,
            onInsertDivider = viewModel::insertDivider,
            onInsertQuoteBlock = viewModel::insertQuoteBlock,
            onInsertCalloutNote = viewModel::insertCalloutNote,
            onInsertDateStamp = viewModel::insertDateStamp,
            onApplyDocumentTheme = viewModel::applyDocumentTheme,
            onSelectPageBackground = viewModel::setPageBackground,
            onApplyParagraphSpacing = viewModel::applyParagraphSpacing,
            onSelectMarginPreset = viewModel::setMarginPreset,
            onSelectOrientation = viewModel::setOrientation,
            onSelectPageSize = viewModel::setPageSize,
            onToggleFirstLineIndent = viewModel::toggleFirstLineIndent,
            onOpenWordStats = { viewModel.openDialog(EditorDialog.WordStats) },
            onToggleSearchBar = viewModel::toggleSearchBar,
            onRunProofing = viewModel::runProofing,
            onOpenLanguagePicker = { viewModel.openDialog(EditorDialog.LanguagePicker) },
            onOpenTocOptions = viewModel::openTocOptions,
            onOpenAcademicSetup = {
                viewModel.openAcademicSetupDialog(createNewDocument = false)
            },
            onOpenCitationManager = { viewModel.openDialog(EditorDialog.CitationManager) },
            onInsertQuickCitation = { sourceId -> viewModel.insertCitationAtCursor(sourceId) },
            onMoveActiveParagraph = viewModel::moveActiveParagraph,
            onTogglePageNumbers = viewModel::togglePageNumbers,
            onOpenAiSettings = viewModel::openAiSettings,
            onLaunchAiAction = { action ->
                viewModel.openAiAssistant(initialAction = action, autoRun = true)
            },
            onToggleAiRealtimeGrammar = viewModel::setAiRealtimeGrammarEnabled,
            onSelectViewMode = viewModel::setViewMode,
            onToggleRulers = viewModel::toggleRulers,
            onToggleReadingMode = viewModel::toggleReadingMode,
            onToggleFocusMode = viewModel::toggleFocusMode,
            onToggleDarkMode = viewModel::toggleDarkMode,
            onOpenShortcutsGuide = { viewModel.openDialog(EditorDialog.ShortcutsGuide) },
            onSetZoom = viewModel::setZoomPercent
        )
    }

    val canvasCallbacks = remember(viewModel) {
        DocumentCanvasCallbacks(
            onParagraphTextChanged = viewModel::onParagraphTextChanged,
            onParagraphSelectionChanged = viewModel::onParagraphSelectionChanged,
            onSplitParagraph = viewModel::splitParagraph,
            onMergeWithPrevious = viewModel::mergeParagraphWithPrevious,
            onAppendEmptyParagraph = viewModel::appendEmptyParagraphIfNeeded,
            onVisiblePageChanged = viewModel::onVisiblePageChanged,
            onUpdatePageMargins = viewModel::updatePageMargins,
            onUpdateParagraphIndents = viewModel::updateParagraphIndents,
            commandDispatcher = viewModel,
            onGestureFeedback = { gestureFeedback = it },
            onOpenContextMenu = viewModel::showContextMenu,
            tableCallbacks = TableEditorCallbacks(
                onSelectCell = viewModel::selectTableCell,
                onSelectCellRange = viewModel::selectTableCellRange,
                onClearRangeSelection = viewModel::clearTableRangeSelection,
                onCaptionChange = viewModel::updateTableCaption,
                onCellTextChange = viewModel::updateTableCellText,
                onClearCellsContent = viewModel::clearSelectedTableCells,
                onInsertRowAbove = { id -> viewModel.insertTableRow(id, insertBelow = false) },
                onInsertRowBelow = { id -> viewModel.insertTableRow(id, insertBelow = true) },
                onDeleteRow = viewModel::deleteTableRow,
                onInsertColumnLeft = { id -> viewModel.insertTableColumn(id, insertAfter = false) },
                onInsertColumnRight = { id -> viewModel.insertTableColumn(id, insertAfter = true) },
                onDeleteColumn = viewModel::deleteTableColumn,
                onMergeRight = viewModel::mergeTableCellRight,
                onMergeDown = viewModel::mergeTableCellDown,
                onMergeRange = viewModel::mergeTableCellRange,
                onMergeSelectedRange = viewModel::mergeSelectedTableCells,
                onSplitCell = viewModel::splitTableCell,
                onApplyRangeAlignment = viewModel::applyTableRangeAlignment,
                onOpenBordersDialog = { id -> viewModel.openDialog(EditorDialog.TableBordersInspector(id)) },
                onToggleHeaderRow = viewModel::toggleTableHeaderRow,
                onToggleBandedRows = viewModel::toggleTableBandedRows,
                onAdjustColumnWidth = viewModel::adjustTableColumnWidth,
                onDistributeColumns = viewModel::distributeTableColumns,
                onDeleteTable = viewModel::deleteTable,
                onDeselectTable = viewModel::clearTableSelection
            ),
            imageCallbacks = ImageEditorCallbacks(
                onSelectImage = viewModel::selectImageBlock,
                onDeselectImage = viewModel::clearImageSelection,
                onCommitGeometry = viewModel::updateImageGeometry,
                onChangeWrapMode = viewModel::updateImageWrapMode,
                onToggleAspectLock = viewModel::toggleImageAspectLock,
                onChangeWrapMargin = viewModel::updateImageWrapMargin,
                onChangeAlignment = viewModel::updateImageAlignment,
                onChangeOpacity = viewModel::updateImageOpacity,
                onDeleteImage = viewModel::deleteImageBlock
            ),
            tocCallbacks = TocBlockCallbacks(
                onSelectToc = viewModel::selectTocBlock,
                onDeselectToc = viewModel::clearTocSelection,
                onEntryClick = viewModel::navigateToTocEntry,
                onRefreshToc = viewModel::refreshTableOfContents,
                onCustomizeToc = viewModel::openTocOptions,
                onDeleteToc = { tocId -> viewModel.removeTableOfContents(tocId) }
            )
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = uiState.currentScreen,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "app_screen_transition",
            modifier = Modifier.fillMaxSize()
        ) { screen ->
            when (screen) {
                AppScreen.START_HOME -> {
                    WordStartScreen(
                        recentDocuments = uiState.savedDocuments,
                        autosaveDrafts = uiState.autosaveDrafts,
                        searchQuery = uiState.librarySearchQuery,
                        hasActiveDocument = !uiState.isLoading && uiState.document.blocks.isNotEmpty(),
                        onSearchQueryChange = viewModel::updateLibrarySearch,
                        onCreateFromTemplate = viewModel::createDocumentFromTemplate,
                        onOpenPeruvianForm = { formType ->
                            viewModel.openDialog(EditorDialog.PeruvianFormWizard(formType))
                        },
                        onCreateAcademicDocument = { style ->
                            viewModel.openDialog(
                                EditorDialog.AcademicSetup(
                                    createNewDocument = true,
                                    initialStyle = style
                                )
                            )
                        },
                        onImportDocx = launchDocxImport,
                        onBackupLibrary = launchBackupExport,
                        onRestoreLibrary = launchBackupRestore,
                        onRecoverDraft = viewModel::recoverAutosaveDraft,
                        onDismissDraft = viewModel::dismissAutosaveDraft,
                        onOpenDocument = viewModel::openDocumentById,
                        onTogglePin = viewModel::togglePinDocument,
                        onDeleteDocument = viewModel::deleteDocumentById,
                        onReturnToEditor = viewModel::returnToEditor,
                        aiState = uiState.aiState,
                        onValidateAndSaveAiKey = viewModel::validateAndSaveAiApiKey,
                        onToggleAiRealtimeGrammar = viewModel::setAiRealtimeGrammarEnabled,
                        onClearAiApiKey = viewModel::clearAiApiKey
                    )
                }

                AppScreen.EDITOR -> {
                    AnimatedContent(
                        targetState = uiState.workspaceMode == EditorWorkspaceMode.READING,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                        label = "reading_mode_transition",
                        modifier = Modifier.fillMaxSize()
                    ) { isReading ->
                        if (isReading) {
                            ReadingModeView(
                                uiState = uiState,
                                onSelectNavMode = viewModel::setReadingNavMode,
                                onSelectTheme = viewModel::setReadingTheme,
                                onStepTextScale = viewModel::stepReadingTextScale,
                                onResetTextScale = viewModel::resetReadingTextScale,
                                onExportPdf = { viewModel.openDialog(EditorDialog.PdfExportPreview) },
                                onExitReadingMode = { viewModel.setWorkspaceMode(EditorWorkspaceMode.STANDARD) }
                            )
                        } else {
                            val palette = LocalWordPalette.current
                            val isFocusMode = uiState.workspaceMode == EditorWorkspaceMode.FOCUS
                            val isShortcutScopeEnabled = uiState.activeDialog == EditorDialog.None && !isFindBarFocused

                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(palette.workspaceCanvas)
                            ) {
                                val metrics = ResponsiveLayoutMetrics.compute(maxWidth.value, maxHeight.value)
                                val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                                EditorKeyboardShortcutScope(
                                    enabled = isShortcutScopeEnabled,
                                    registry = shortcutRegistry,
                                    dispatcher = viewModel,
                                    onEscape = {
                                        when {
                                            dictationSession.state.isListening -> dictationSession.stopDictation()
                                            uiState.isContextMenuVisible -> viewModel.dismissContextMenu()
                                            uiState.isSearchBarVisible -> viewModel.toggleSearchBar()
                                        }
                                    },
                                    onShortcutTriggered = { feedback -> gestureFeedback = feedback },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(palette.workspaceCanvas)
                                        .imePadding()
                                ) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        AnimatedVisibility(
                                            visible = !isFocusMode,
                                            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                            exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                                        ) {
                                            Column {
                                                TopTitleBar(
                                                    documentTitle = uiState.document.title,
                                                    saveStatus = uiState.saveStatus,
                                                    canUndo = uiState.canUndo,
                                                    canRedo = uiState.canRedo,
                                                    isDarkMode = uiState.isDarkMode,
                                                    isDictating = dictationSession.state.isListening,
                                                    onNewDocument = viewModel::createNewDocument,
                                                    onSaveDocument = viewModel::openSaveDocumentDialog,
                                                    onUndo = viewModel::undo,
                                                    onRedo = viewModel::redo,
                                                    onToggleDictation = dictationSession.toggleDictation,
                                                    onToggleDarkMode = viewModel::toggleDarkMode,
                                                    onTitleClick = { viewModel.openDialog(EditorDialog.RenameDocument) },
                                                    onOpenLibrary = viewModel::navigateToStartHome,
                                                    showSidePanelToggle = metrics.showEditorSidePanelCapable,
                                                    isSidePanelOpen = uiState.isTabletSidePanelVisible,
                                                    isCompactLandscape = metrics.useCompactRibbonChrome,
                                                    onToggleSidePanel = viewModel::toggleTabletSidePanel,
                                                    isAiActive = uiState.aiState.config.isAiActive,
                                                    onOpenAi = { viewModel.openAiAssistant(autoRun = false) }
                                                )

                                                WordRibbonBar(
                                                    uiState = uiState,
                                                    actions = ribbonActions,
                                                    isCompactLandscape = metrics.useSingleRowCompactRibbon,
                                                    isWideTablet = metrics.useWideRibbonLayout
                                                )

                                                FindReplaceBar(
                                                    visible = uiState.isSearchBarVisible,
                                                    searchQuery = uiState.searchQuery,
                                                    replaceQuery = uiState.replaceQuery,
                                                    matchCount = uiState.searchMatches.size,
                                                    focusReplaceEpoch = uiState.focusReplaceFieldEpoch,
                                                    onFocusStateChanged = { isFindBarFocused = it },
                                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                                    onReplaceQueryChange = viewModel::updateReplaceQuery,
                                                    onReplaceAll = viewModel::replaceAllMatches,
                                                    onClose = viewModel::toggleSearchBar
                                                )
                                            }
                                        }

                                        // Adaptive Editor Body: Collapsible Tablet Side Panel + Document Canvas
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                        ) {
                                            AnimatedVisibility(
                                                visible = metrics.showEditorSidePanelCapable &&
                                                    uiState.isTabletSidePanelVisible &&
                                                    !isFocusMode,
                                                enter = expandHorizontally(tween(220)) + fadeIn(tween(180)),
                                                exit = shrinkHorizontally(tween(180)) + fadeOut(tween(140))
                                            ) {
                                                TabletWorkspaceSidePanel(
                                                    widthDp = metrics.editorSidePanelWidthDp,
                                                    activeTab = uiState.tabletSidePanelTab,
                                                    document = uiState.document,
                                                    pages = uiState.pages,
                                                    stats = uiState.stats,
                                                    currentPageNumber = uiState.currentPageNumber,
                                                    activeBlockId = uiState.selection.blockId,
                                                    recentDocuments = uiState.savedDocuments,
                                                    onSelectTab = viewModel::selectTabletSidePanelTab,
                                                    onJumpToBlock = viewModel::jumpToBlock,
                                                    onJumpToPage = { pageNum ->
                                                        coroutineScope.launch {
                                                            val idx = (pageNum - 1).coerceIn(0, (uiState.pages.size - 1).coerceAtLeast(0))
                                                            canvasListState.animateScrollToItem(idx)
                                                        }
                                                    },
                                                    onOpenDocument = viewModel::openDocumentById,
                                                    onNewDocument = viewModel::createNewDocument,
                                                    onClosePanel = viewModel::toggleTabletSidePanel
                                                )
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                            ) {
                                                if (uiState.isLoading) {
                                                    Box(
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        CircularProgressIndicator(color = palette.ribbonAccentText)
                                                    }
                                                } else {
                                                    DocumentCanvas(
                                                        uiState = uiState,
                                                        callbacks = canvasCallbacks,
                                                        forceHideRulers = isFocusMode || (metrics.isPhoneLandscape && isImeVisible),
                                                        cursorController = cursorScrollController
                                                    )
                                                }

                                                // Contextual Image Properties & Text Wrapping Toolbar when an image is selected
                                                val selectedImage = remember(uiState.document.blocks, uiState.selection.blockId) {
                                                    uiState.document.blocks
                                                        .filterIsInstance<ImageBlock>()
                                                        .firstOrNull { it.id == uiState.selection.blockId }
                                                }
                                                ImagePropertiesPanel(
                                                    selectedImage = selectedImage,
                                                    callbacks = canvasCallbacks.imageCallbacks,
                                                    modifier = Modifier.align(Alignment.TopCenter)
                                                )

                                                // Floating Contextual Action Menu (Long Press / Double Tap / Triple Tap)
                                                FloatingContextActionMenu(
                                                    visible = uiState.isContextMenuVisible && selectedImage == null,
                                                    selectedText = viewModel.selectedPlainText(),
                                                    activeFormat = uiState.activeFormat,
                                                    dispatcher = viewModel,
                                                    onDismiss = viewModel::dismissContextMenu,
                                                    onFeedback = { gestureFeedback = it },
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .padding(top = 6.dp)
                                                )

                                                // Live Voice-to-Text Dictation HUD (waveform + interim words + stop)
                                                VoiceDictationHud(
                                                    state = dictationSession.state,
                                                    onStop = dictationSession.stopDictation,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 8.dp)
                                                )

                                                // Transient Visual HUD Pill for Keyboard Shortcuts & Multi-Touch Gestures
                                                GestureFeedbackPill(
                                                    label = if (dictationSession.state.isListening) null else gestureFeedback,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 12.dp)
                                                )
                                            }
                                        }

                                        if (!isFocusMode) {
                                            LiveAiGrammarBar(
                                                aiState = uiState.aiState,
                                                onApplyIssue = viewModel::applySingleLiveGrammarIssue,
                                                onDismissIssue = viewModel::dismissLiveGrammarIssue,
                                                onApplyAll = viewModel::applyAllLiveGrammarCorrections,
                                                onDismissBanner = viewModel::dismissLiveGrammarBanner,
                                                onOpenSettings = viewModel::openAiSettings
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = !isFocusMode && !(metrics.isPhoneLandscape && isImeVisible),
                                            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                            exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                                        ) {
                                            val trackedCursor = cursorScrollController.activeCursor
                                            WordStatusBar(
                                                currentPage = uiState.currentPageNumber,
                                                totalPages = uiState.pages.size.coerceAtLeast(1),
                                                cursorLine = trackedCursor?.documentLineNumber ?: 1,
                                                cursorColumn = trackedCursor?.columnNumber ?: 1,
                                                wordCount = uiState.stats.wordCount,
                                                language = uiState.document.language,
                                                zoomPercent = uiState.zoomPercent,
                                                onCursorPositionClick = {
                                                    cursorScrollController.scrollToActiveCursor()
                                                },
                                                onWordCountClick = { viewModel.openDialog(EditorDialog.WordStats) },
                                                onLanguageClick = { viewModel.openDialog(EditorDialog.LanguagePicker) },
                                                onToggleReadingMode = viewModel::toggleReadingMode,
                                                onToggleFocusMode = viewModel::toggleFocusMode,
                                                onSearchClick = viewModel::toggleSearchBar,
                                                onZoomOut = { viewModel.stepZoom(-10) },
                                                onZoomIn = { viewModel.stepZoom(10) },
                                                onResetZoom = { viewModel.setZoomPercent(100) },
                                                isCompactLandscape = metrics.isPhoneLandscape
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isFocusMode,
                                        enter = fadeIn(tween(220)),
                                        exit = fadeOut(tween(160)),
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        FocusModeFloatingBar(
                                            documentTitle = uiState.document.title,
                                            wordCount = uiState.stats.wordCount,
                                            isDarkMode = uiState.isDarkMode,
                                            isDictating = dictationSession.state.isListening,
                                            onToggleDictation = dictationSession.toggleDictation,
                                            onToggleDarkMode = viewModel::toggleDarkMode,
                                            onExitFocusMode = { viewModel.setWorkspaceMode(EditorWorkspaceMode.STANDARD) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AppScreen.FILE_BACKSTAGE -> {
                    FileBackstageScreen(
                        uiState = uiState,
                        actions = fileBackstageActions
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
        )
    }

    // Active Modal Dialogs
    when (val dialog = uiState.activeDialog) {
        EditorDialog.None -> Unit
        EditorDialog.DocumentLibrary -> DocumentLibraryDialog(
            documents = uiState.savedDocuments,
            currentDocumentId = uiState.document.id,
            searchQuery = uiState.librarySearchQuery,
            onSearchQueryChange = viewModel::updateLibrarySearch,
            onOpenDocument = viewModel::openDocumentById,
            onTogglePin = viewModel::togglePinDocument,
            onDeleteDocument = viewModel::deleteDocumentById,
            onCreateNew = viewModel::createNewDocument,
            onCreateTemplate = { viewModel.openDialog(EditorDialog.TemplateSelector) },
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.RevisionHistory -> RevisionHistoryDialog(
            documentTitle = uiState.document.title,
            revisions = uiState.currentRevisions,
            onSaveCheckpoint = viewModel::saveVersionSnapshot,
            onRestoreRevision = viewModel::restoreRevision,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.InsertTable -> InsertTableDialog(
            onConfirm = viewModel::insertTable,
            onDismiss = viewModel::dismissDialog
        )
        is EditorDialog.TableBordersInspector -> {
            val targetTable = uiState.document.blocks
                .filterIsInstance<TableBlock>()
                .firstOrNull { it.id == dialog.blockId }
            if (targetTable != null) {
                val activeCellId = uiState.selection.cellId?.takeIf { it != "caption" }
                val activeCell = activeCellId?.let { TableEngine.locateCell(targetTable, it)?.cell }
                val activeRange = activeCellId?.let {
                    TableEngine.resolveRange(targetTable, it, uiState.selection.rangeEndCellId)
                }
                val selectedCount = activeRange?.let {
                    TableEngine.collectAnchorCellIdsInRange(targetTable, it).size
                } ?: if (activeCell != null) 1 else 0
                TableBordersAndShadingDialog(
                    table = targetTable,
                    selectedCellBgArgb = activeCell?.backgroundColorArgb,
                    hasSelectedCell = activeCell != null,
                    selectedCellCount = selectedCount,
                    onApply = { borders, padding, shading, shadingChanged ->
                        viewModel.updateTableDesign(
                            blockId = targetTable.id,
                            borders = borders,
                            padding = padding,
                            cellShadingArgb = shading,
                            updateCellShading = shadingChanged
                        )
                    },
                    onDismiss = viewModel::dismissDialog
                )
            }
        }
        EditorDialog.WordStats -> WordStatsDialog(
            stats = uiState.stats,
            onDismiss = viewModel::dismissDialog
        )
        is EditorDialog.ProofingReport -> ProofingReportDialog(
            issues = dialog.issues,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.RenameDocument -> RenameDocumentDialog(
            currentTitle = uiState.document.title,
            onConfirm = viewModel::renameCurrentDocument,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.LanguagePicker -> LanguagePickerDialog(
            currentLanguage = uiState.document.language,
            onSelect = viewModel::setLanguage,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.PdfExportPreview -> PdfExportPreviewDialog(
            document = uiState.document,
            onSelectPageSize = viewModel::setPageSize,
            onSelectOrientation = viewModel::setOrientation,
            onExportMessage = viewModel::showToast,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.ShortcutsGuide -> ShortcutsAndGesturesDialog(
            registry = shortcutRegistry,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.TemplateSelector -> TemplateSelectorDialog(
            onSelectTemplate = { spec ->
                viewModel.dismissDialog()
                viewModel.createDocumentFromTemplate(spec)
            },
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.SaveDocumentAs -> SaveDocumentDialog(
            initialDocumentTitle = uiState.document.title,
            savedFolder = uiState.savedFolderInfo,
            isSaving = uiState.isBusyFileOperation,
            isImportedDocx = uiState.importedSourceFileName != null,
            originalBackupFileName = uiState.originalDocxBackupPath?.substringAfterLast('/'),
            onChangeFolder = {
                pendingSaveAfterFolderPick = null
                launchFolderPicker()
            },
            onSave = { fileName, format ->
                viewModel.saveDocumentToSelectedFolder(
                    fileNameInput = fileName,
                    format = format,
                    onNeedFolderSelection = {
                        pendingSaveAfterFolderPick = fileName to format
                        launchFolderPicker()
                    }
                )
            },
            onDismiss = viewModel::dismissDialog
        )
        is EditorDialog.ImportWarningNotice -> DocxImportNoticeDialog(
            documentTitle = dialog.documentTitle,
            warnings = dialog.warnings,
            backupFileName = dialog.backupFileName,
            onDismiss = viewModel::dismissDialog
        )
        is EditorDialog.PeruvianFormWizard -> PeruvianFormWizardDialog(
            formType = dialog.formType,
            onGenerateDocument = viewModel::createPeruvianFormDocument,
            onDismiss = viewModel::dismissDialog
        )
        is EditorDialog.AcademicSetup -> AcademicSetupDialog(
            createNewDocument = dialog.createNewDocument,
            initialStyle = dialog.initialStyle,
            currentDocumentTitle = uiState.document.title,
            initialCoverPage = uiState.document.academicConfig.coverPage,
            initialIncludeCoverPage = uiState.document.academicConfig.includeCoverPage,
            onConfirm = { style, title, coverPage, includeCover ->
                if (dialog.createNewDocument) {
                    viewModel.createAcademicDocument(style, title, coverPage, includeCover)
                } else {
                    viewModel.configureAcademicFormat(style, coverPage, includeCover)
                }
            },
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.CitationManager -> CitationManagerDialog(
            document = uiState.document,
            onChangeAcademicStyle = viewModel::switchAcademicStyleQuick,
            onSaveSource = viewModel::upsertAcademicSource,
            onDeleteSource = viewModel::deleteAcademicSource,
            onInsertCitation = viewModel::insertCitationAtCursor,
            onRemoveCitationOccurrence = viewModel::removeCitationOccurrence,
            onMoveParagraphBlock = viewModel::moveParagraphBlock,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.AiSettings -> AiSettingsDialog(
            aiState = uiState.aiState,
            onValidateAndSave = viewModel::validateAndSaveAiApiKey,
            onToggleRealtimeGrammar = viewModel::setAiRealtimeGrammarEnabled,
            onClearApiKey = viewModel::clearAiApiKey,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.AiAssistant -> AiAssistantDialog(
            aiState = uiState.aiState,
            onRunAction = viewModel::runAiAssistantAction,
            onCancelRequest = viewModel::cancelActiveAiRequest,
            onApplyReplace = { viewModel.applyAiResultToDocument(insertBelow = false) },
            onApplyInsertBelow = { viewModel.applyAiResultToDocument(insertBelow = true) },
            onOpenSettings = viewModel::openAiSettings,
            onDismiss = viewModel::dismissDialog
        )
        EditorDialog.TocOptions -> {
            val existingToc = TocService.findFirstTocBlock(uiState.document)
            val headingCount = TocService.extractEntries(
                document = uiState.document,
                maxLevel = 5,
                includeSubtitle = existingToc?.includeSubtitle ?: false
            ).size
            TocOptionsSheetDialog(
                existingToc = existingToc,
                headingCount = headingCount,
                themePreset = uiState.document.pageSetup.themePreset,
                autoUpdateEnabled = uiState.autoUpdateTocEnabled,
                onInsertAutomatic = { maxLvl, includeSub, leader ->
                    viewModel.insertAutomaticToc(
                        maxLevel = maxLvl,
                        includeSubtitle = includeSub,
                        leaderStyle = leader
                    )
                },
                onRefreshToc = viewModel::refreshTableOfContents,
                onRemoveToc = { viewModel.removeTableOfContents() },
                onToggleAutoUpdate = viewModel::setAutoUpdateTocEnabled,
                onDismiss = viewModel::dismissDialog
            )
        }
        is EditorDialog.RestoreBackupConfirmation -> RestoreBackupConfirmationDialog(
            sourceLabel = dialog.sourceLabel,
            backupCreatedAt = dialog.backupCreatedAt,
            totalDocuments = dialog.totalDocuments,
            newDocumentCount = dialog.newDocumentCount,
            conflictingTitles = dialog.conflictingTitles,
            onConfirmPolicy = viewModel::confirmRestoreBackup,
            onDismiss = viewModel::cancelPendingBackupRestore
        )
    }
}
