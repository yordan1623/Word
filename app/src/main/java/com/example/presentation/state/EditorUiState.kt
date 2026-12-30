package com.example.presentation.state

import com.example.data.autosave.AutosaveDraftEntry
import com.example.data.storage.SavedFolderInfo
import com.example.domain.model.AcademicFormatStyle
import com.example.domain.model.AiAssistAction
import com.example.domain.model.AiConfigSnapshot
import com.example.domain.model.AiGrammarResult
import com.example.domain.model.AiServiceError
import com.example.domain.model.AiToneStyle
import com.example.domain.model.AiTransformResult
import com.example.domain.model.DocumentModel
import com.example.domain.model.DocumentPage
import com.example.domain.model.DocumentRevisionSummary
import com.example.domain.model.DocumentStats
import com.example.domain.model.DocumentSummary
import com.example.domain.model.ListStyleType
import com.example.domain.model.ParagraphStyleType
import com.example.domain.model.PeruvianFormType
import com.example.domain.model.ProofingIssue
import com.example.domain.model.SearchMatch
import com.example.domain.model.TextAlignment
import com.example.domain.model.TextStyleFormat
import com.example.domain.model.ViewLayoutMode

enum class AppScreen {
    START_HOME,
    EDITOR,
    FILE_BACKSTAGE
}

enum class EditorWorkspaceMode(val labelEs: String) {
    STANDARD("Edición"),
    FOCUS("Modo Enfoque"),
    READING("Modo Lectura")
}

enum class ReadingThemePreset(val labelEs: String, val paperArgb: Long, val inkArgb: Long, val chromeArgb: Long) {
    PAPER("Papel", 0xFFFFFFFFL, 0xFF1A1C20L, 0xFFF3F5F8L),
    SEPIA("Sepia", 0xFFF7F0E0L, 0xFF3A2E20L, 0xFFEDE3CEL),
    NIGHT("Noche", 0xFF1C2026L, 0xFFE5EAF2L, 0xFF15181DL)
}

enum class ReadingNavigationMode(val labelEs: String) {
    PAGED("Por páginas"),
    CONTINUOUS("Continuo")
}

enum class RibbonTab(val labelEs: String, val tag: String) {
    FILE("Archivo", "tab_file"),
    HOME("Inicio", "tab_home"),
    INSERT("Insertar", "tab_insert"),
    DESIGN("Diseño", "tab_design"),
    REFERENCES("Referencias", "tab_references"),
    REVIEW("Revisar", "tab_review"),
    AI_ASSISTANT("IA", "tab_ai"),
    VIEW("Vista", "tab_view")
}

enum class SaveStatus {
    SAVED,
    SAVING,
    UNSAVED
}

data class ActiveSelection(
    val blockId: String? = null,
    val cellId: String? = null,
    val rangeEndCellId: String? = null,
    val startOffset: Int = 0,
    val endOffset: Int = 0
)

sealed interface EditorDialog {
    data object None : EditorDialog
    data object DocumentLibrary : EditorDialog
    data object RevisionHistory : EditorDialog
    data object InsertTable : EditorDialog
    data class TableBordersInspector(val blockId: String) : EditorDialog
    data object WordStats : EditorDialog
    data class ProofingReport(val issues: List<ProofingIssue>) : EditorDialog
    data object RenameDocument : EditorDialog
    data object LanguagePicker : EditorDialog
    data object PdfExportPreview : EditorDialog
    data object ShortcutsGuide : EditorDialog
    data object TemplateSelector : EditorDialog
    data object SaveDocumentAs : EditorDialog
    data class ImportWarningNotice(
        val documentTitle: String,
        val warnings: List<String>,
        val backupFileName: String? = null
    ) : EditorDialog
    data class PeruvianFormWizard(val formType: PeruvianFormType) : EditorDialog
    data class AcademicSetup(
        val createNewDocument: Boolean = false,
        val initialStyle: AcademicFormatStyle = AcademicFormatStyle.APA_7
    ) : EditorDialog
    data object CitationManager : EditorDialog
    data object AiSettings : EditorDialog
    data object AiAssistant : EditorDialog
    data object TocOptions : EditorDialog
    data class RestoreBackupConfirmation(
        val sourceLabel: String?,
        val backupCreatedAt: Long,
        val totalDocuments: Int,
        val newDocumentCount: Int,
        val conflictingTitles: List<String>
    ) : EditorDialog
}

data class AiAssistantUiState(
    val config: AiConfigSnapshot = AiConfigSnapshot(),
    val isValidatingKey: Boolean = false,
    val validationFeedback: String? = null,
    val validationError: String? = null,
    val isProcessingAction: Boolean = false,
    val selectedAction: AiAssistAction = AiAssistAction.ImproveTone(AiToneStyle.FORMAL),
    val sourceParagraphId: String? = null,
    val sourceRangeStart: Int = 0,
    val sourceRangeEnd: Int = 0,
    val sourceText: String = "",
    val transformResult: AiTransformResult? = null,
    val grammarDialogResult: AiGrammarResult? = null,
    val actionError: AiServiceError? = null,
    val isLiveGrammarChecking: Boolean = false,
    val liveGrammarResult: AiGrammarResult? = null,
    val liveGrammarError: String? = null
)

enum class TabletSidePanelTab(val labelEs: String) {
    OUTLINE("Esquema"),
    FILES("Archivos")
}

data class EditorUiState(
    val isLoading: Boolean = true,
    val isBusyFileOperation: Boolean = false,
    val currentScreen: AppScreen = AppScreen.START_HOME,
    val document: DocumentModel = DocumentModel(),
    val pages: List<DocumentPage> = emptyList(),
    val stats: DocumentStats = DocumentStats(0, 0, 0, 0, 0, 1, 0),
    val savedDocuments: List<DocumentSummary> = emptyList(),
    val autosaveDrafts: List<AutosaveDraftEntry> = emptyList(),
    val savedFolderInfo: SavedFolderInfo? = null,
    val importedSourceFileName: String? = null,
    val originalDocxBackupPath: String? = null,
    val librarySearchQuery: String = "",
    val currentRevisions: List<DocumentRevisionSummary> = emptyList(),
    val activeTab: RibbonTab = RibbonTab.HOME,
    val isRibbonExpanded: Boolean = true,
    val isTabletSidePanelVisible: Boolean = true,
    val tabletSidePanelTab: TabletSidePanelTab = TabletSidePanelTab.OUTLINE,
    val viewMode: ViewLayoutMode = ViewLayoutMode.PRINT_LAYOUT,
    val workspaceMode: EditorWorkspaceMode = EditorWorkspaceMode.STANDARD,
    val isDarkMode: Boolean = false,
    val readingNavMode: ReadingNavigationMode = ReadingNavigationMode.PAGED,
    val readingTheme: ReadingThemePreset = ReadingThemePreset.PAPER,
    val readingTextScale: Float = 1.08f,
    val zoomPercent: Int = 100,
    val currentPageNumber: Int = 1,
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val selection: ActiveSelection = ActiveSelection(),
    val activeFormat: TextStyleFormat = TextStyleFormat(),
    val activeParagraphStyle: ParagraphStyleType = ParagraphStyleType.NORMAL,
    val activeAlignment: TextAlignment = TextAlignment.LEFT,
    val activeLineSpacing: Float = 1.15f,
    val activeListType: ListStyleType = ListStyleType.NONE,
    val formatPainterFormat: TextStyleFormat? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isSearchBarVisible: Boolean = false,
    val searchQuery: String = "",
    val replaceQuery: String = "",
    val searchMatches: List<SearchMatch> = emptyList(),
    val selectionCommandEpoch: Long = 0L,
    val isContextMenuVisible: Boolean = false,
    val focusReplaceFieldEpoch: Long = 0L,
    val isDictating: Boolean = false,
    val toggleDictationEpoch: Long = 0L,
    val aiState: AiAssistantUiState = AiAssistantUiState(),
    val highlightedBlockId: String? = null,
    val highlightEpoch: Long = 0L,
    val autoUpdateTocEnabled: Boolean = false,
    val activeDialog: EditorDialog = EditorDialog.None,
    val statusToast: String? = null
)
