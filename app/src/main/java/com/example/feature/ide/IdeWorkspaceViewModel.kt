package com.example.feature.ide

import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.IdeApiRequestEntity
import com.example.core.database.IdeCodeSnippetEntity
import com.example.core.database.IdeSshProfileEntity
import com.example.core.database.WorkspaceBuildArtifactEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.datastore.IdeEditorSettings
import com.example.core.datastore.PreferencesRepository
import com.example.core.security.CloudCredentialsVault
import com.example.feature.assistant.AssistantMode
import com.example.feature.assistant.AssistantRepository
import com.example.feature.assistant.StreamEvent
import com.example.core.network.ProjectDto
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.GitCommitSummary
import com.example.feature.ide.cloud.GitCompareResult
import com.example.feature.ide.cloud.GitHubActionJob
import com.example.feature.ide.cloud.GitHubActionRun
import com.example.feature.ide.cloud.GitHubArtifactItem
import com.example.feature.ide.cloud.GitHubRepoItem
import com.example.feature.ide.cloud.GitHubWorkflowItem
import com.example.feature.ide.cloud.GitHubWorkflowTemplate
import com.example.feature.ide.cloud.GitPullRequestFile
import com.example.feature.ide.cloud.GitPullRequestItem
import com.example.feature.ide.engine.AutocompleteEngine
import com.example.feature.ide.engine.CodeDiagnostic
import com.example.feature.ide.engine.CodeIntelligenceTools
import com.example.feature.ide.engine.CodeSymbol
import com.example.feature.ide.engine.CompletionSuggestion
import com.example.feature.ide.engine.DiagnosticsEngine
import com.example.feature.ide.engine.DiffLine
import com.example.feature.ide.engine.FoldableBlock
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.PreviewModeKind
import com.example.feature.ide.engine.QuickFixAction
import com.example.feature.ide.engine.SignatureHelp
import com.example.feature.ide.engine.SymbolIndexer
import com.example.feature.ide.engine.SymbolReference
import com.example.feature.ide.engine.UiHierarchyNode
import com.example.feature.ide.engine.UiStructureInspector
import com.example.feature.ide.execution.CloudRunnerClient
import com.example.feature.ide.execution.CloudToolchainStatus
import com.example.feature.ide.execution.InstalledDependency
import com.example.feature.ide.execution.PackageEcosystem
import com.example.feature.ide.execution.PackageRegistryClient
import com.example.feature.ide.execution.RegistryPackageMatch
import com.example.feature.ide.execution.WebPreviewBuilder
import com.example.feature.ide.tools.ApiExecutionResult
import com.example.feature.ide.tools.FileComplexityMetric
import com.example.feature.ide.tools.IdeApiTestingEngine
import com.example.feature.ide.tools.IdeSshDeploymentEngine
import com.example.feature.ide.tools.IdeSqliteExplorerEngine
import com.example.feature.ide.tools.IdeTestAndProfilerEngine
import com.example.feature.ide.tools.ParsedTestSummary
import com.example.feature.ide.tools.SqliteColumnInfo
import com.example.feature.ide.tools.SqliteQueryResult
import com.example.feature.ide.tools.SshTcpProbeResult
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class IdeWorkspaceTab(val label: String) {
  CODE("Code"),
  PREVIEW("Preview"),
  SPLIT("Split"),
}

enum class IdeBottomTab(val label: String) {
  PROBLEMS("Problems"),
  CONSOLE("Console"),
  SEARCH("Search"),
  AI("AI"),
}

data class IdeAiMessage(
  val id: String,
  val isUser: Boolean,
  val text: String,
  val codeBlocks: List<IdeExtractedCodeBlock> = emptyList(),
  val isError: Boolean = false,
)

data class IdeExtractedCodeBlock(
  val languageHint: String,
  val code: String,
)

data class ProjectSearchHit(
  val fileId: String,
  val filePath: String,
  val line: Int,
  val preview: String,
)

data class WorkspaceCloudUiState(
  val effectiveProvider: CloudProviderId = CloudProviderId.DAYTONA,
  val installedSdks: Map<String, String> = emptyMap(),
  val cloudBusy: Boolean = false,
  val actionsBusy: Boolean = false,
  val gitBusy: Boolean = false,
  val githubRepos: List<GitHubRepoItem> = emptyList(),
  val githubBranches: List<String> = emptyList(),
  val githubWorkflows: List<GitHubWorkflowItem> = emptyList(),
  val githubRuns: List<GitHubActionRun> = emptyList(),
  val selectedRunId: Long? = null,
  val selectedRunJobs: List<GitHubActionJob> = emptyList(),
  val selectedRunLogs: String = "",
  val selectedRunArtifacts: List<GitHubArtifactItem> = emptyList(),
  val downloadingArtifactId: Long? = null,
  val gitCommits: List<GitCommitSummary> = emptyList(),
  val gitCompareResult: GitCompareResult? = null,
  val gitPullRequests: List<GitPullRequestItem> = emptyList(),
  val selectedPrNumber: Int? = null,
  val selectedPrFiles: List<GitPullRequestFile> = emptyList(),
  val communityProjects: List<ProjectDto> = emptyList(),
)

data class DevToolsUiState(
  val apiBusy: Boolean = false,
  val apiResult: ApiExecutionResult? = null,
  val sqliteDatabases: List<File> = emptyList(),
  val selectedDbPath: String? = null,
  val sqliteTables: List<String> = emptyList(),
  val selectedTableName: String? = null,
  val sqliteColumns: List<SqliteColumnInfo> = emptyList(),
  val sqliteQueryResult: SqliteQueryResult? = null,
  val sqliteBusy: Boolean = false,
  val sqliteError: String? = null,
  val testRunning: Boolean = false,
  val lastTestSummary: ParsedTestSummary? = null,
  val profilerMetrics: List<FileComplexityMetric> = emptyList(),
  val sshBusy: Boolean = false,
  val sshProbeResult: SshTcpProbeResult? = null,
  val sshDeployCommandPreview: String? = null,
)

data class IdeWorkspaceUiState(
  val isLoading: Boolean = true,
  val primaryTab: IdeWorkspaceTab = IdeWorkspaceTab.CODE,
  val activeFileId: String? = null,
  val editorValue: TextFieldValue = TextFieldValue(""),
  val canUndo: Boolean = false,
  val canRedo: Boolean = false,
  val savingInBackground: Boolean = false,
  val diagnostics: List<CodeDiagnostic> = emptyList(),
  val projectSymbols: List<CodeSymbol> = emptyList(),
  val completions: List<CompletionSuggestion> = emptyList(),
  val signatureHelp: SignatureHelp? = null,
  val foldableBlocks: List<FoldableBlock> = emptyList(),
  val collapsedStartLines: Set<Int> = emptySet(),
  val activeTab: IdeBottomTab = IdeBottomTab.PROBLEMS,
  val bottomDockExpanded: Boolean = false,
  val running: Boolean = false,
  val previewHtml: String = "",
  val previewRevision: Int = 0,
  val findInFileVisible: Boolean = false,
  val findQuery: String = "",
  val replaceQuery: String = "",
  val projectSearchQuery: String = "",
  val projectSearchHits: List<ProjectSearchHit> = emptyList(),
  val referencesTarget: String? = null,
  val referencesList: List<SymbolReference> = emptyList(),
  val hoverInfoText: String? = null,
  val aiMessages: List<IdeAiMessage> = emptyList(),
  val aiStreamingText: String = "",
  val aiBusy: Boolean = false,
  val aiConversationId: String? = null,
  val stdinDraft: String = "",
  val commandInputDraft: String = "",
  val previewModeKind: PreviewModeKind = PreviewModeKind.BROWSER_INTERACTIVE,
  val cloudPreviewUrl: String? = null,
  val cloudToolchainStatus: CloudToolchainStatus? = null,
  val cloudRunnerToken: String = "",
  val toolchainProbing: Boolean = false,
  val envVars: Map<String, String> = emptyMap(),
  val packageEcosystem: PackageEcosystem = PackageEcosystem.NPM,
  val installedDependencies: List<InstalledDependency> = emptyList(),
  val packageSearchQuery: String = "",
  val packageSearchResults: List<RegistryPackageMatch> = emptyList(),
  val packageBusy: Boolean = false,
  val uiStructureNodes: List<UiHierarchyNode> = emptyList(),
  val diffLines: List<DiffLine> = emptyList(),
  val cloudState: WorkspaceCloudUiState = WorkspaceCloudUiState(),
  val bannerNotice: String? = null,
)

class IdeWorkspaceViewModel(
  private val projectId: String,
  private val workspaceRepository: WorkspaceRepository,
  private val preferencesRepository: PreferencesRepository,
  private val assistantRepository: AssistantRepository,
  private val isAuthenticated: () -> Boolean,
) : ViewModel() {

  val project: StateFlow<WorkspaceProjectEntity?> = workspaceRepository.observeProject(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val files: StateFlow<List<WorkspaceFileEntity>> = workspaceRepository.observeFiles(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val openTabs: StateFlow<List<WorkspaceFileEntity>> = workspaceRepository.observeOpenTabs(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val runLogs: StateFlow<List<WorkspaceRunLogEntity>> = workspaceRepository.observeRunLogs(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val buildArtifacts: StateFlow<List<WorkspaceBuildArtifactEntity>> = workspaceRepository.observeBuildArtifacts(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val cloudProviders: StateFlow<List<CloudProviderConfigEntity>> = workspaceRepository.cloud.observeCloudProviders()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val ideSettings: StateFlow<IdeEditorSettings> = preferencesRepository.ideSettings
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), IdeEditorSettings())

  val apiRequests: StateFlow<List<IdeApiRequestEntity>> = workspaceRepository.observeApiRequests(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val customSnippets: StateFlow<List<IdeCodeSnippetEntity>> = workspaceRepository.observeCustomSnippets()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val sshProfiles: StateFlow<List<IdeSshProfileEntity>> = workspaceRepository.observeSshProfiles(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val credentialsVault: CloudCredentialsVault
    get() = workspaceRepository.cloud.vault

  private val _devToolsState = MutableStateFlow(DevToolsUiState())
  val devToolsState: StateFlow<DevToolsUiState> = _devToolsState.asStateFlow()

  private val _uiState = MutableStateFlow(IdeWorkspaceUiState())
  val uiState: StateFlow<IdeWorkspaceUiState> = _uiState.asStateFlow()

  private val undoStacks = mutableMapOf<String, ArrayDeque<TextFieldValue>>()
  private val redoStacks = mutableMapOf<String, ArrayDeque<TextFieldValue>>()
  private var bufferSyncJob: Job? = null
  private var analysisJob: Job? = null
  private var aiJob: Job? = null

  init {
    viewModelScope.launch {
      combine(project, files) { proj, allFiles -> proj to allFiles }
        .collect { (proj, allFiles) ->
          if (proj == null && allFiles.isEmpty()) {
            return@collect
          }

          val targetFile = proj?.activeFileId?.let { id -> allFiles.firstOrNull { it.id == id && !it.isDirectory } }
            ?: allFiles.firstOrNull { !it.isDirectory && it.isOpenTab }
            ?: allFiles.firstOrNull { !it.isDirectory }

          val symbols = SymbolIndexer.indexProject(allFiles)
          val envMap = CloudRunnerClient.parseEnvFile(allFiles)
          val ecosystem = PackageRegistryClient.detectEcosystem(allFiles, proj?.detectedFramework)
          val installedDeps = PackageRegistryClient.parseInstalledDependencies(allFiles)
          val uiNodes = UiStructureInspector.inspectProjectUi(allFiles, targetFile)
          val prevFileId = _uiState.value.activeFileId
          val switchedFile = targetFile != null && targetFile.id != prevFileId
          val effectiveProvider = workspaceRepository.cloud.resolveEffectiveProvider(proj)
          val parsedSdks = workspaceRepository.cloud.cloudRunnerService.sdksJsonToMap(proj?.installedSdksJson)
          val effectivePreviewUrl = _uiState.value.cloudPreviewUrl ?: proj?.previewAccessUrl
          val previewMode = WebPreviewBuilder.resolvePreviewMode(
            activeFile = targetFile,
            allFiles = allFiles,
            cloudPreviewUrl = effectivePreviewUrl,
            detectedFramework = proj?.detectedFramework,
          )

          if (targetFile == null) {
            _uiState.update {
              it.copy(
                isLoading = false,
                activeFileId = null,
                editorValue = TextFieldValue(""),
                projectSymbols = symbols,
                diagnostics = emptyList(),
                completions = emptyList(),
                signatureHelp = null,
                foldableBlocks = emptyList(),
                envVars = envMap,
                packageEcosystem = ecosystem,
                installedDependencies = installedDeps,
                uiStructureNodes = uiNodes,
                diffLines = emptyList(),
                cloudPreviewUrl = effectivePreviewUrl,
                previewModeKind = previewMode,
                previewHtml = WebPreviewBuilder.buildEntryHtml(null, allFiles, envMap),
                cloudState = it.cloudState.copy(effectiveProvider = effectiveProvider, installedSdks = parsedSdks),
              )
            }
          } else if (switchedFile) {
            val safeCursor = targetFile.cursorPosition.coerceIn(0, targetFile.content.length)
            val initialValue = TextFieldValue(targetFile.content, TextRange(safeCursor))
            val blocks = CodeIntelligenceTools.computeFoldableRegions(targetFile.content)
            val diags = if (ideSettings.value.liveDiagnostics) {
              DiagnosticsEngine.analyze(targetFile, symbols)
            } else {
              emptyList()
            }
            val preview = WebPreviewBuilder.buildEntryHtml(targetFile, allFiles, envMap)
            val diff = UiStructureInspector.computeUnifiedDiff(targetFile.savedContent, targetFile.content)
            _uiState.update {
              it.copy(
                isLoading = false,
                activeFileId = targetFile.id,
                editorValue = initialValue,
                canUndo = undoStacks[targetFile.id]?.isNotEmpty() == true,
                canRedo = redoStacks[targetFile.id]?.isNotEmpty() == true,
                projectSymbols = symbols,
                diagnostics = diags,
                completions = emptyList(),
                signatureHelp = null,
                foldableBlocks = blocks,
                collapsedStartLines = emptySet(),
                envVars = envMap,
                packageEcosystem = ecosystem,
                installedDependencies = installedDeps,
                uiStructureNodes = uiNodes,
                diffLines = diff,
                cloudPreviewUrl = effectivePreviewUrl,
                previewModeKind = previewMode,
                previewHtml = preview,
                previewRevision = it.previewRevision + 1,
                cloudState = it.cloudState.copy(effectiveProvider = effectiveProvider, installedSdks = parsedSdks),
              )
            }
          } else {
            val activeWithDraft = targetFile.copy(content = _uiState.value.editorValue.text)
            val snapshotFiles = allFiles.map { if (it.id == targetFile.id) activeWithDraft else it }
            val updatedPreview = if (_uiState.value.primaryTab != IdeWorkspaceTab.CODE) {
              WebPreviewBuilder.buildEntryHtml(activeWithDraft, snapshotFiles, envMap)
            } else {
              _uiState.value.previewHtml
            }
            _uiState.update {
              it.copy(
                isLoading = false,
                projectSymbols = symbols,
                envVars = envMap,
                packageEcosystem = ecosystem,
                installedDependencies = installedDeps,
                uiStructureNodes = UiStructureInspector.inspectProjectUi(snapshotFiles, activeWithDraft),
                diffLines = UiStructureInspector.computeUnifiedDiff(targetFile.savedContent, _uiState.value.editorValue.text),
                cloudPreviewUrl = effectivePreviewUrl,
                previewModeKind = WebPreviewBuilder.resolvePreviewMode(
                  activeFile = activeWithDraft,
                  allFiles = snapshotFiles,
                  cloudPreviewUrl = effectivePreviewUrl,
                  detectedFramework = proj?.detectedFramework,
                ),
                previewHtml = updatedPreview,
                cloudState = it.cloudState.copy(effectiveProvider = effectiveProvider, installedSdks = parsedSdks),
              )
            }
          }
        }
    }
  }

  fun activeFileEntity(): WorkspaceFileEntity? {
    val activeId = _uiState.value.activeFileId ?: return null
    return files.value.firstOrNull { it.id == activeId }
  }

  fun onEditorValueChange(rawIncoming: TextFieldValue) {
    val file = activeFileEntity() ?: return
    val prev = _uiState.value.editorValue
    val settings = ideSettings.value
    val lang = IdeLanguage.byId(file.languageId)

    val textChanged = rawIncoming.text != prev.text
    val finalValue = if (textChanged) {
      CodeIntelligenceTools.applySmartEdit(prev, rawIncoming, lang, settings)
    } else {
      rawIncoming
    }

    if (textChanged) {
      val undo = undoStacks.getOrPut(file.id) { ArrayDeque() }
      if (undo.lastOrNull()?.text != prev.text) {
        undo.addLast(prev)
        if (undo.size > 60) undo.removeFirst()
      }
      redoStacks[file.id]?.clear()
    }

    _uiState.update {
      it.copy(
        editorValue = finalValue,
        canUndo = undoStacks[file.id]?.isNotEmpty() == true,
        canRedo = redoStacks[file.id]?.isNotEmpty() == true,
        hoverInfoText = null,
      )
    }

    scheduleAnalysis(file.copy(content = finalValue.text), finalValue.selection.start, textChanged)
    if (textChanged) {
      scheduleBufferSave(file.id, finalValue.text, finalValue.selection.start)
    }
  }

  private fun scheduleAnalysis(
    snapshotFile: WorkspaceFileEntity,
    cursor: Int,
    textChanged: Boolean,
  ) {
    analysisJob?.cancel()
    analysisJob = viewModelScope.launch {
      if (textChanged) delay(90)
      val settings = ideSettings.value
      val allFiles = files.value.map { if (it.id == snapshotFile.id) snapshotFile else it }
      val symbols = SymbolIndexer.indexProject(allFiles)
      val diags = if (settings.liveDiagnostics) {
        DiagnosticsEngine.analyze(snapshotFile, symbols)
      } else {
        emptyList()
      }
      val completions = if (settings.autocompleteEnabled) {
        AutocompleteEngine.suggest(
          content = snapshotFile.content,
          cursorPosition = cursor,
          activeFile = snapshotFile,
          projectFiles = allFiles,
          projectSymbols = symbols,
        )
      } else {
        emptyList()
      }
      val sigHelp = SymbolIndexer.findSignatureHelp(snapshotFile.content, cursor, symbols)
      val blocks = if (textChanged) {
        CodeIntelligenceTools.computeFoldableRegions(snapshotFile.content)
      } else {
        _uiState.value.foldableBlocks
      }
      val envVars = CloudRunnerClient.parseEnvFile(allFiles)
      val showPreview = _uiState.value.primaryTab != IdeWorkspaceTab.CODE
      val preview = if (textChanged && showPreview) {
        WebPreviewBuilder.buildEntryHtml(snapshotFile, allFiles, envVars)
      } else {
        _uiState.value.previewHtml
      }
      val uiNodes = if (textChanged) {
        UiStructureInspector.inspectProjectUi(allFiles, snapshotFile)
      } else {
        _uiState.value.uiStructureNodes
      }
      val diffLines = if (textChanged) {
        UiStructureInspector.computeUnifiedDiff(snapshotFile.savedContent, snapshotFile.content)
      } else {
        _uiState.value.diffLines
      }

      _uiState.update {
        it.copy(
          projectSymbols = symbols,
          diagnostics = diags,
          completions = completions,
          signatureHelp = sigHelp,
          foldableBlocks = blocks,
          uiStructureNodes = uiNodes,
          diffLines = diffLines,
          previewHtml = preview,
          previewRevision = if (textChanged && showPreview) {
            it.previewRevision + 1
          } else {
            it.previewRevision
          },
        )
      }
    }
  }

  private fun scheduleBufferSave(fileId: String, content: String, cursor: Int) {
    bufferSyncJob?.cancel()
    bufferSyncJob = viewModelScope.launch {
      if (ideSettings.value.autoSave) {
        _uiState.update { it.copy(savingInBackground = true) }
        delay(350)
        try {
          workspaceRepository.saveFile(fileId, content)
          workspaceRepository.updateFileBuffer(fileId, content, cursor)
        } finally {
          _uiState.update { it.copy(savingInBackground = false) }
        }
      } else {
        delay(220)
        workspaceRepository.updateFileBuffer(fileId, content, cursor)
      }
    }
  }

  fun insertSymbolText(snippet: String, cursorBackOffset: Int = 0) {
    val current = _uiState.value.editorValue
    val min = current.selection.min.coerceIn(0, current.text.length)
    val max = current.selection.max.coerceIn(min, current.text.length)
    val updated = current.text.substring(0, min) + snippet + current.text.substring(max)
    val nextCursor = (min + snippet.length - cursorBackOffset).coerceIn(0, updated.length)
    applyProgrammaticTextEdit(updated, TextRange(nextCursor))
  }

  fun applyCompletion(suggestion: CompletionSuggestion) {
    val file = activeFileEntity() ?: return
    val current = _uiState.value.editorValue
    val cursor = current.selection.start.coerceIn(0, current.text.length)
    val replaceStart = (cursor - suggestion.replacePrefixLength).coerceAtLeast(0)
    var updated = current.text.substring(0, replaceStart) + suggestion.insertText + current.text.substring(cursor)
    var nextCursor = replaceStart + suggestion.insertText.length

    if (suggestion.insertText.endsWith("()")) {
      nextCursor -= 1
    } else if (suggestion.insertText.endsWith("\"\"") || suggestion.insertText.endsWith("{}")) {
      nextCursor -= 1
    } else if (suggestion.insertText.contains("></")) {
      nextCursor = replaceStart + suggestion.insertText.indexOf("></") + 1
    }

    val importLine = suggestion.autoImportLine
    if (!importLine.isNullOrBlank() && !updated.contains(importLine)) {
      updated = "$importLine\n$updated"
      nextCursor += importLine.length + 1
    }

    applyProgrammaticTextEdit(updated, TextRange(nextCursor.coerceIn(0, updated.length)), file)
  }

  private fun applyProgrammaticTextEdit(
    newText: String,
    newSelection: TextRange,
    targetFile: WorkspaceFileEntity? = activeFileEntity(),
  ) {
    val file = targetFile ?: return
    val prev = _uiState.value.editorValue
    if (prev.text != newText) {
      val undo = undoStacks.getOrPut(file.id) { ArrayDeque() }
      undo.addLast(prev)
      if (undo.size > 60) undo.removeFirst()
      redoStacks[file.id]?.clear()
    }
    val next = TextFieldValue(newText, newSelection)
    _uiState.update {
      it.copy(
        editorValue = next,
        canUndo = undoStacks[file.id]?.isNotEmpty() == true,
        canRedo = redoStacks[file.id]?.isNotEmpty() == true,
      )
    }
    scheduleAnalysis(file.copy(content = newText), newSelection.start, textChanged = true)
    scheduleBufferSave(file.id, newText, newSelection.start)
  }

  fun undo() {
    val file = activeFileEntity() ?: return
    val undo = undoStacks[file.id] ?: return
    if (undo.isEmpty()) return
    val current = _uiState.value.editorValue
    val redo = redoStacks.getOrPut(file.id) { ArrayDeque() }
    redo.addLast(current)
    val restored = undo.removeLast()
    _uiState.update {
      it.copy(
        editorValue = restored,
        canUndo = undo.isNotEmpty(),
        canRedo = redo.isNotEmpty(),
      )
    }
    scheduleAnalysis(file.copy(content = restored.text), restored.selection.start, textChanged = true)
    scheduleBufferSave(file.id, restored.text, restored.selection.start)
  }

  fun redo() {
    val file = activeFileEntity() ?: return
    val redo = redoStacks[file.id] ?: return
    if (redo.isEmpty()) return
    val current = _uiState.value.editorValue
    val undo = undoStacks.getOrPut(file.id) { ArrayDeque() }
    undo.addLast(current)
    val restored = redo.removeLast()
    _uiState.update {
      it.copy(
        editorValue = restored,
        canUndo = undo.isNotEmpty(),
        canRedo = redo.isNotEmpty(),
      )
    }
    scheduleAnalysis(file.copy(content = restored.text), restored.selection.start, textChanged = true)
    scheduleBufferSave(file.id, restored.text, restored.selection.start)
  }

  fun saveCurrentFile() {
    val file = activeFileEntity() ?: return
    val content = _uiState.value.editorValue.text
    viewModelScope.launch {
      workspaceRepository.saveFile(file.id, content)
    }
  }

  fun saveAllFiles() {
    val file = activeFileEntity()
    val content = _uiState.value.editorValue.text
    viewModelScope.launch {
      if (file != null) {
        workspaceRepository.saveFile(file.id, content)
      }
      workspaceRepository.saveAllFiles(projectId)
    }
  }

  fun revertUnsavedChanges() {
    val file = activeFileEntity() ?: return
    viewModelScope.launch {
      workspaceRepository.revertUnsavedFile(file.id)
      val restored = TextFieldValue(file.savedContent, TextRange(0))
      _uiState.update { it.copy(editorValue = restored) }
      scheduleAnalysis(file.copy(content = file.savedContent), 0, textChanged = true)
    }
  }

  fun flushPendingSave() {
    val file = activeFileEntity() ?: return
    val text = _uiState.value.editorValue.text
    val cursor = _uiState.value.editorValue.selection.start
    val shouldAutoSave = ideSettings.value.autoSave
    bufferSyncJob?.cancel()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      withContext(NonCancellable) {
        if (shouldAutoSave) {
          workspaceRepository.saveFile(file.id, text)
        }
        workspaceRepository.updateFileBuffer(file.id, text, cursor)
      }
    }
  }

  override fun onCleared() {
    flushPendingSave()
    super.onCleared()
  }

  fun openFile(fileId: String) {
    viewModelScope.launch {
      activeFileEntity()?.let { current ->
        val text = _uiState.value.editorValue.text
        val cursor = _uiState.value.editorValue.selection.start
        if (ideSettings.value.autoSave) {
          workspaceRepository.saveFile(current.id, text)
        }
        workspaceRepository.updateFileBuffer(current.id, text, cursor)
      }
      workspaceRepository.openFile(projectId, fileId)
    }
  }

  fun closeTab(fileId: String) {
    viewModelScope.launch {
      if (_uiState.value.activeFileId == fileId) {
        workspaceRepository.updateFileBuffer(
          fileId,
          _uiState.value.editorValue.text,
          _uiState.value.editorValue.selection.start,
        )
      }
      workspaceRepository.closeTab(projectId, fileId)
    }
  }

  fun formatDocument() {
    val file = activeFileEntity() ?: return
    val formatted = CodeIntelligenceTools.formatDocument(
      content = _uiState.value.editorValue.text,
      language = IdeLanguage.byId(file.languageId),
      tabSize = ideSettings.value.tabSize,
    )
    applyProgrammaticTextEdit(formatted, TextRange(_uiState.value.editorValue.selection.start.coerceAtMost(formatted.length)))
    setBanner("Formatted ${file.name}")
  }

  fun formatSelection() {
    val file = activeFileEntity() ?: return
    val sel = _uiState.value.editorValue.selection
    val formatted = CodeIntelligenceTools.formatSelection(
      content = _uiState.value.editorValue.text,
      start = sel.min,
      end = sel.max,
      language = IdeLanguage.byId(file.languageId),
      tabSize = ideSettings.value.tabSize,
    )
    applyProgrammaticTextEdit(formatted, TextRange(sel.min.coerceAtMost(formatted.length)))
  }

  fun toggleComment() {
    val file = activeFileEntity() ?: return
    val current = _uiState.value.editorValue
    val (updated, nextRange) = CodeIntelligenceTools.toggleComment(
      content = current.text,
      selection = current.selection,
      language = IdeLanguage.byId(file.languageId),
    )
    applyProgrammaticTextEdit(updated, nextRange)
  }

  fun organizeImports() {
    val file = activeFileEntity() ?: return
    val updated = CodeIntelligenceTools.organizeImports(_uiState.value.editorValue.text, IdeLanguage.byId(file.languageId))
    applyProgrammaticTextEdit(updated, TextRange(0))
    setBanner("Imports organized")
  }

  fun removeUnusedImports() {
    val file = activeFileEntity() ?: return
    val updated = CodeIntelligenceTools.removeUnusedImports(_uiState.value.editorValue.text, IdeLanguage.byId(file.languageId))
    applyProgrammaticTextEdit(updated, TextRange(0))
    setBanner("Removed unused imports")
  }

  fun applyQuickFix(fix: QuickFixAction) {
    applyProgrammaticTextEdit(fix.replacementContent, TextRange(0))
  }

  fun toggleFoldBlock(startLine: Int) {
    _uiState.update {
      val next = if (startLine in it.collapsedStartLines) {
        it.collapsedStartLines - startLine
      } else {
        it.collapsedStartLines + startLine
      }
      it.copy(collapsedStartLines = next)
    }
  }

  fun jumpToLine(line: Int, column: Int = 1) {
    val text = _uiState.value.editorValue.text
    val lines = text.lines()
    val targetLine = line.coerceIn(1, lines.size.coerceAtLeast(1))
    var offset = 0
    for (i in 0 until targetLine - 1) {
      offset += lines[i].length + 1
    }
    offset += (column - 1).coerceAtLeast(0).coerceAtMost(lines[targetLine - 1].length)
    val safeOffset = offset.coerceIn(0, text.length)
    _uiState.update {
      it.copy(editorValue = it.editorValue.copy(selection = TextRange(safeOffset)))
    }
  }

  fun jumpToSymbol(symbol: CodeSymbol) {
    viewModelScope.launch {
      if (symbol.fileId != _uiState.value.activeFileId) {
        workspaceRepository.openFile(projectId, symbol.fileId)
        delay(80)
      }
      jumpToLine(symbol.line, symbol.column)
    }
  }

  fun goToDefinitionAtCursor() {
    val file = activeFileEntity() ?: return
    val text = _uiState.value.editorValue.text
    val word = SymbolIndexer.wordAtOffset(text, _uiState.value.editorValue.selection.start)
    if (word.isNullOrBlank()) {
      setBanner("Place cursor on an identifier first")
      return
    }
    val def = SymbolIndexer.findDefinition(word, file.id, _uiState.value.projectSymbols)
    if (def != null) {
      jumpToSymbol(def)
    } else {
      val lang = IdeLanguage.byId(file.languageId)
      if (word in lang.builtins || word in lang.keywords) {
        _uiState.update { it.copy(hoverInfoText = "$word — ${lang.displayName} standard symbol") }
      } else {
        setBanner("No definition found for '$word'")
      }
    }
  }

  fun showHoverInfoAtCursor() {
    val file = activeFileEntity() ?: return
    val text = _uiState.value.editorValue.text
    val word = SymbolIndexer.wordAtOffset(text, _uiState.value.editorValue.selection.start)
    if (word.isNullOrBlank()) {
      setBanner("Place cursor on a symbol to inspect")
      return
    }
    val sym = SymbolIndexer.findDefinition(word, file.id, _uiState.value.projectSymbols)
    val info = when {
      sym != null -> buildString {
        append("${sym.kind.shortLabel.uppercase()} ${sym.signature} (${sym.filePath}:${sym.line})")
        if (!sym.docComment.isNullOrBlank()) append("\n${sym.docComment}")
      }
      word in IdeLanguage.byId(file.languageId).builtins -> "$word — Standard ${IdeLanguage.byId(file.languageId).displayName} API"
      word in IdeLanguage.byId(file.languageId).keywords -> "$word — ${IdeLanguage.byId(file.languageId).displayName} keyword"
      else -> "Identifier '$word'"
    }
    _uiState.update { it.copy(hoverInfoText = info) }
  }

  fun findReferencesAtCursor() {
    val text = _uiState.value.editorValue.text
    val word = SymbolIndexer.wordAtOffset(text, _uiState.value.editorValue.selection.start)
    if (word.isNullOrBlank()) {
      setBanner("Place cursor on a symbol to find references")
      return
    }
    val snapshotFiles = currentFilesWithActiveEdits()
    val refs = SymbolIndexer.findReferences(snapshotFiles, word)
    _uiState.update {
      it.copy(
        referencesTarget = word,
        referencesList = refs,
        activeTab = IdeBottomTab.SEARCH,
        bottomDockExpanded = true,
      )
    }
  }

  fun jumpToReference(ref: SymbolReference) {
    viewModelScope.launch {
      if (ref.fileId != _uiState.value.activeFileId) {
        workspaceRepository.openFile(projectId, ref.fileId)
        delay(80)
      }
      jumpToLine(ref.line, ref.column)
    }
  }

  fun renameSymbolAcrossProject(oldName: String, newName: String) {
    if (oldName.isBlank() || newName.isBlank() || oldName == newName) return
    viewModelScope.launch {
      val snapshotFiles = currentFilesWithActiveEdits()
      val updates = SymbolIndexer.renameSymbolInFiles(snapshotFiles, oldName, newName)
      updates.forEach { (file, updatedText) ->
        workspaceRepository.saveFile(file.id, updatedText)
        if (file.id == _uiState.value.activeFileId) {
          applyProgrammaticTextEdit(updatedText, TextRange(0), file)
        }
      }
      setBanner("Renamed '$oldName' to '$newName' across ${updates.size} file(s)")
    }
  }

  fun toggleFindInFile(visible: Boolean? = null) {
    _uiState.update { it.copy(findInFileVisible = visible ?: !it.findInFileVisible) }
  }

  fun updateFindReplace(find: String = _uiState.value.findQuery, replace: String = _uiState.value.replaceQuery) {
    _uiState.update { it.copy(findQuery = find, replaceQuery = replace) }
  }

  fun findNextInFile() {
    val query = _uiState.value.findQuery
    if (query.isBlank()) return
    val text = _uiState.value.editorValue.text
    val start = (_uiState.value.editorValue.selection.max).coerceIn(0, text.length)
    val idx = text.indexOf(query, startIndex = start, ignoreCase = true)
      .let { if (it < 0) text.indexOf(query, startIndex = 0, ignoreCase = true) else it }
    if (idx >= 0) {
      _uiState.update {
        it.copy(editorValue = it.editorValue.copy(selection = TextRange(idx, idx + query.length)))
      }
    } else {
      setBanner("No match for '$query'")
    }
  }

  fun replaceAllInFile() {
    val query = _uiState.value.findQuery
    if (query.isBlank()) return
    val replace = _uiState.value.replaceQuery
    val current = _uiState.value.editorValue.text
    val updated = current.replace(query, replace, ignoreCase = false)
    if (updated != current) {
      applyProgrammaticTextEdit(updated, TextRange(0))
      setBanner("Replaced matches in active file")
    }
  }

  fun searchInProject(query: String) {
    _uiState.update { it.copy(projectSearchQuery = query, referencesTarget = null) }
    if (query.isBlank()) {
      _uiState.update { it.copy(projectSearchHits = emptyList()) }
      return
    }
    val hits = mutableListOf<ProjectSearchHit>()
    for (file in currentFilesWithActiveEdits()) {
      if (file.isDirectory) continue
      file.content.lines().forEachIndexed { idx, lineText ->
        if (lineText.contains(query, ignoreCase = true)) {
          hits += ProjectSearchHit(
            fileId = file.id,
            filePath = file.path,
            line = idx + 1,
            preview = lineText.trim().take(120),
          )
        }
      }
    }
    _uiState.update { it.copy(projectSearchHits = hits.take(120)) }
  }

  fun jumpToSearchHit(hit: ProjectSearchHit) {
    viewModelScope.launch {
      if (hit.fileId != _uiState.value.activeFileId) {
        workspaceRepository.openFile(projectId, hit.fileId)
        delay(80)
      }
      jumpToLine(hit.line, 1)
    }
  }

  fun selectPrimaryTab(tab: IdeWorkspaceTab) {
    if (tab != IdeWorkspaceTab.CODE) {
      val active = activeFileEntity()?.let { it.copy(content = _uiState.value.editorValue.text) }
      if (active != null && ideSettings.value.autoSave) {
        viewModelScope.launch { workspaceRepository.saveFile(active.id, active.content) }
      }
      val snapshot = currentFilesWithActiveEdits()
      val envVars = CloudRunnerClient.parseEnvFile(snapshot)
      val preview = WebPreviewBuilder.buildEntryHtml(active, snapshot, envVars)
      val mode = WebPreviewBuilder.resolvePreviewMode(
        activeFile = active,
        allFiles = snapshot,
        cloudPreviewUrl = _uiState.value.cloudPreviewUrl,
        detectedFramework = project.value?.detectedFramework,
      )
      viewModelScope.launch { workspaceRepository.updatePreviewMode(projectId, mode.name) }
      _uiState.update {
        it.copy(
          primaryTab = tab,
          previewModeKind = mode,
          previewHtml = preview,
          previewRevision = it.previewRevision + 1,
        )
      }
    } else {
      _uiState.update { it.copy(primaryTab = IdeWorkspaceTab.CODE) }
    }
  }

  fun selectBottomTab(tab: IdeBottomTab) {
    _uiState.update {
      val nextPrimary = if (it.primaryTab == IdeWorkspaceTab.PREVIEW) IdeWorkspaceTab.CODE else it.primaryTab
      it.copy(
        primaryTab = nextPrimary,
        activeTab = tab,
        bottomDockExpanded = true,
      )
    }
  }

  fun toggleBottomDock(expanded: Boolean? = null) {
    _uiState.update { it.copy(bottomDockExpanded = expanded ?: !it.bottomDockExpanded) }
  }

  fun refreshPreview() {
    val active = activeFileEntity()?.let { it.copy(content = _uiState.value.editorValue.text) }
    val snapshot = currentFilesWithActiveEdits()
    val envVars = CloudRunnerClient.parseEnvFile(snapshot)
    val html = WebPreviewBuilder.buildEntryHtml(active, snapshot, envVars)
    val mode = WebPreviewBuilder.resolvePreviewMode(
      activeFile = active,
      allFiles = snapshot,
      cloudPreviewUrl = _uiState.value.cloudPreviewUrl,
      detectedFramework = project.value?.detectedFramework,
    )
    _uiState.update {
      it.copy(
        previewModeKind = mode,
        previewHtml = html,
        previewRevision = it.previewRevision + 1,
      )
    }
  }

  fun changeActiveFileLanguage(language: IdeLanguage) {
    val active = activeFileEntity() ?: return
    viewModelScope.launch {
      workspaceRepository.updateFileLanguage(projectId, active.id, language.id)
      val updatedFile = active.copy(languageId = language.id, content = _uiState.value.editorValue.text)
      scheduleAnalysis(updatedFile, _uiState.value.editorValue.selection.start, textChanged = true)
    }
  }

  fun updateStdin(text: String) {
    _uiState.update { it.copy(stdinDraft = text) }
  }

  fun updateCommandInput(text: String) {
    _uiState.update { it.copy(commandInputDraft = text) }
  }

  fun updatePackageSearchQuery(query: String) {
    _uiState.update { it.copy(packageSearchQuery = query) }
  }

  fun selectPackageEcosystem(ecosystem: PackageEcosystem) {
    _uiState.update { it.copy(packageEcosystem = ecosystem, packageSearchResults = emptyList()) }
  }

  fun searchRegistryPackages() {
    val query = _uiState.value.packageSearchQuery.trim()
    if (query.isBlank()) return
    val ecosystem = _uiState.value.packageEcosystem
    viewModelScope.launch {
      _uiState.update { it.copy(packageBusy = true) }
      workspaceRepository.searchRegistryPackages(ecosystem, query).fold(
        onSuccess = { matches ->
          _uiState.update { it.copy(packageBusy = false, packageSearchResults = matches) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(packageBusy = false) }
          setBanner(err.localizedMessage ?: "Package registry lookup failed")
        },
      )
    }
  }

  fun installRegistryPackage(pkg: RegistryPackageMatch) {
    viewModelScope.launch {
      _uiState.update { it.copy(packageBusy = true) }
      workspaceRepository.addOrUpdateDependency(projectId, pkg.ecosystem, pkg.coordinate, pkg.latestVersion).fold(
        onSuccess = {
          _uiState.update { it.copy(packageBusy = false) }
          setBanner("Added ${pkg.coordinate}@${pkg.latestVersion} to ${pkg.ecosystem.manifestName}")
        },
        onFailure = { err ->
          _uiState.update { it.copy(packageBusy = false) }
          setBanner(err.localizedMessage ?: "Failed to update manifest")
        },
      )
    }
  }

  fun removeDependency(dep: InstalledDependency) {
    viewModelScope.launch {
      workspaceRepository.removeDependency(projectId, dep.ecosystem, dep.name).fold(
        onSuccess = { setBanner("Removed ${dep.name} from ${dep.ecosystem.manifestName}") },
        onFailure = { err -> setBanner(err.localizedMessage ?: "Failed to remove dependency") },
      )
    }
  }

  fun saveEnvVars(vars: Map<String, String>) {
    viewModelScope.launch {
      workspaceRepository.saveEnvVars(projectId, vars)
      setBanner("Saved ${vars.size} .env variable(s)")
    }
  }

  fun updateCloudRunnerToken(token: String) {
    _uiState.update { it.copy(cloudRunnerToken = token) }
  }

  fun saveAndProbeCloudRunner(url: String, environmentType: String, token: String) {
    _uiState.update { it.copy(toolchainProbing = true, cloudRunnerToken = token) }
    viewModelScope.launch {
      workspaceRepository.updateRunnerConfig(projectId, url, environmentType)
      val status = workspaceRepository.probeCloudToolchain(url, token.ifBlank { null })
      _uiState.update {
        it.copy(
          toolchainProbing = false,
          cloudToolchainStatus = status,
        )
      }
      setBanner(status.message)
    }
  }

  fun runTerminalCommand(rawCommand: String, targetPlatform: String? = null) {
    val cmd = rawCommand.trim()
    if (cmd.isBlank() || _uiState.value.running) return
    viewModelScope.launch {
      saveCurrentFileSync()
      _uiState.update {
        it.copy(
          running = true,
          commandInputDraft = "",
          activeTab = IdeBottomTab.CONSOLE,
          bottomDockExpanded = true,
        )
      }
      try {
        val outcome = workspaceRepository.runProjectCommand(
          projectId = projectId,
          rawCommand = cmd,
          snapshotFiles = currentFilesWithActiveEdits(),
          authToken = _uiState.value.cloudRunnerToken.ifBlank { null },
          targetPlatform = targetPlatform,
        )
        if (!outcome.previewUrl.isNullOrBlank()) {
          val mode = WebPreviewBuilder.resolvePreviewMode(
            activeFile = activeFileEntity(),
            allFiles = currentFilesWithActiveEdits(),
            cloudPreviewUrl = outcome.previewUrl,
            detectedFramework = project.value?.detectedFramework,
          )
          _uiState.update {
            it.copy(
              cloudPreviewUrl = outcome.previewUrl,
              previewModeKind = mode,
              previewRevision = it.previewRevision + 1,
            )
          }
          setBanner("Live preview stream ready at ${outcome.previewUrl}")
        } else if (outcome.artifactEntity != null) {
          setBanner(
            if (outcome.artifactEntity.status == "SUCCESS") {
              "Verified build artifact: ${outcome.artifactEntity.artifactFileName ?: outcome.artifactEntity.targetPlatform}"
            } else {
              "Build failed — see Console / Build Logs"
            },
          )
        }
      } finally {
        _uiState.update { it.copy(running = false) }
      }
    }
  }

  fun cancelRunningCommand() {
    workspaceRepository.cancelActiveCommand()
    _uiState.update { it.copy(running = false) }
  }

  fun clearCloudPreviewUrl() {
    val mode = WebPreviewBuilder.resolvePreviewMode(
      activeFile = activeFileEntity(),
      allFiles = currentFilesWithActiveEdits(),
      cloudPreviewUrl = null,
      detectedFramework = project.value?.detectedFramework,
    )
    _uiState.update {
      it.copy(
        cloudPreviewUrl = null,
        previewModeKind = mode,
        previewRevision = it.previewRevision + 1,
      )
    }
  }

  fun runActiveFile() {
    val rawFile = activeFileEntity() ?: return
    val currentText = _uiState.value.editorValue.text
    val snapshotFile = rawFile.copy(content = currentText)
    val lang = IdeLanguage.byId(snapshotFile.languageId)

    viewModelScope.launch {
      workspaceRepository.saveFile(snapshotFile.id, currentText)

      val isPreviewTarget = lang in setOf(
        IdeLanguage.HTML, IdeLanguage.CSS, IdeLanguage.SCSS, IdeLanguage.SASS, IdeLanguage.LESS,
        IdeLanguage.JSX, IdeLanguage.TSX, IdeLanguage.VUE, IdeLanguage.SVELTE,
        IdeLanguage.MARKDOWN, IdeLanguage.MDX,
      ) || (lang == IdeLanguage.XML && snapshotFile.name.endsWith(".svg", true))

      if (isPreviewTarget) {
        val html = WebPreviewBuilder.buildEntryHtml(snapshotFile, currentFilesWithActiveEdits())
        workspaceRepository.executeFile(projectId, snapshotFile, _uiState.value.stdinDraft)
        _uiState.update {
          it.copy(
            previewHtml = html,
            previewRevision = it.previewRevision + 1,
            primaryTab = IdeWorkspaceTab.PREVIEW,
          )
        }
        return@launch
      }

      _uiState.update {
        it.copy(
          running = true,
          primaryTab = IdeWorkspaceTab.CODE,
          activeTab = IdeBottomTab.CONSOLE,
          bottomDockExpanded = true,
        )
      }
      try {
        workspaceRepository.executeFile(projectId, snapshotFile, _uiState.value.stdinDraft)
      } finally {
        _uiState.update { it.copy(running = false) }
      }
    }
  }

  fun recordPreviewConsole(level: String, message: String) {
    viewModelScope.launch {
      workspaceRepository.recordWebPreviewConsoleLog(projectId, level, message)
    }
  }

  fun clearRunLogs() {
    viewModelScope.launch {
      workspaceRepository.clearRunLogs(projectId)
    }
  }

  fun createFileOrFolder(path: String, isDirectory: Boolean) {
    viewModelScope.launch {
      workspaceRepository.createFileOrFolder(projectId, path, isDirectory).fold(
        onSuccess = {
          _uiState.update { st -> st.copy(primaryTab = IdeWorkspaceTab.CODE) }
          setBanner(if (isDirectory) "Created folder $path" else "Created $path")
        },
        onFailure = { setBanner(it.localizedMessage ?: "Failed to create item") },
      )
    }
  }

  fun renameFileOrFolder(file: WorkspaceFileEntity, newName: String) {
    viewModelScope.launch {
      workspaceRepository.renameFileOrFolder(projectId, file, newName).fold(
        onSuccess = { setBanner("Renamed to $newName") },
        onFailure = { setBanner(it.localizedMessage ?: "Rename failed") },
      )
    }
  }

  fun deleteFileOrFolder(file: WorkspaceFileEntity) {
    viewModelScope.launch {
      workspaceRepository.deleteFileOrFolder(projectId, file)
      setBanner("Deleted ${file.name}")
    }
  }

  fun importFiles(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      val added = workspaceRepository.importFilesIntoProject(projectId, uris)
      val fileCount = added.count { !it.isDirectory }
      setBanner(
        if (fileCount > 0) "Imported $fileCount file(s)" else "No readable source files selected",
      )
    }
  }

  fun exportZipToUri(uri: Uri) {
    viewModelScope.launch {
      saveCurrentFileSync()
      workspaceRepository.exportProjectToZipUri(projectId, uri).fold(
        onSuccess = { count -> setBanner("Exported $count files to ZIP") },
        onFailure = { err -> setBanner(err.localizedMessage ?: "Export failed") },
      )
    }
  }

  fun createShareableZip(onReady: (File) -> Unit) {
    viewModelScope.launch {
      saveCurrentFileSync()
      workspaceRepository.exportProjectToTempZip(projectId).fold(
        onSuccess = onReady,
        onFailure = { setBanner(it.localizedMessage ?: "Could not prepare ZIP") },
      )
    }
  }

  private suspend fun saveCurrentFileSync() {
    activeFileEntity()?.let { file ->
      workspaceRepository.saveFile(file.id, _uiState.value.editorValue.text)
    }
  }

  fun updateSettings(transform: (IdeEditorSettings) -> IdeEditorSettings) {
    viewModelScope.launch {
      preferencesRepository.updateIdeSettings(transform)
    }
  }

  fun askAi(prompt: String, mode: AssistantMode = AssistantMode.CODE) {
    val cleanPrompt = prompt.trim()
    if (cleanPrompt.isBlank() || _uiState.value.aiBusy) return

    if (!isAuthenticated()) {
      _uiState.update {
        it.copy(
          activeTab = IdeBottomTab.AI,
          bottomDockExpanded = true,
          aiMessages = it.aiMessages + IdeAiMessage(
            id = "err_${System.currentTimeMillis()}",
            isUser = false,
            text = "Sign in to your DevSphere account to use cloud AI code generation and error fixing.",
            isError = true,
          ),
        )
      }
      return
    }

    val active = activeFileEntity()
    val codeText = _uiState.value.editorValue.text
    val diagSummary = _uiState.value.diagnostics.take(8).joinToString("\n") {
      "Line ${it.line} [${it.severity}]: ${it.message}"
    }
    val fileNames = files.value.filter { !it.isDirectory }.joinToString(", ") { it.path }
    val selectedContext = buildString {
      if (active != null) {
        append("// Active file: ${active.path} (${IdeLanguage.byId(active.languageId).displayName})\n")
        append(codeText.take(12_000))
      }
      if (diagSummary.isNotBlank()) {
        append("\n\n// Live Diagnostics:\n$diagSummary")
      }
      if (fileNames.isNotBlank()) {
        append("\n\n// Project files: $fileNames")
      }
    }

    val userBubble = IdeAiMessage(
      id = "u_${System.currentTimeMillis()}",
      isUser = true,
      text = cleanPrompt,
    )

    _uiState.update {
      it.copy(
        activeTab = IdeBottomTab.AI,
        bottomDockExpanded = true,
        aiBusy = true,
        aiStreamingText = "",
        aiMessages = it.aiMessages + userBubble,
      )
    }

    aiJob?.cancel()
    aiJob = viewModelScope.launch {
      assistantRepository.sendChatStream(
        conversationId = _uiState.value.aiConversationId,
        messageText = cleanPrompt,
        projectId = project.value?.linkedRemoteProjectId,
        selectedCode = selectedContext.ifBlank { null },
        mode = mode,
      ).collect { event ->
        when (event) {
          is StreamEvent.Started -> {
            _uiState.update { it.copy(aiConversationId = event.conversationId) }
          }
          is StreamEvent.Delta -> {
            _uiState.update { it.copy(aiStreamingText = event.fullText) }
          }
          is StreamEvent.Completed -> {
            val content = event.message.content
            val blocks = extractCodeBlocks(content)
            _uiState.update {
              it.copy(
                aiBusy = false,
                aiStreamingText = "",
                aiConversationId = event.conversationId,
                aiMessages = it.aiMessages + IdeAiMessage(
                  id = event.message.id,
                  isUser = false,
                  text = content,
                  codeBlocks = blocks,
                ),
              )
            }
          }
          is StreamEvent.Error -> {
            _uiState.update {
              it.copy(
                aiBusy = false,
                aiStreamingText = "",
                aiMessages = it.aiMessages + IdeAiMessage(
                  id = "err_${System.currentTimeMillis()}",
                  isUser = false,
                  text = event.message,
                  isError = true,
                ),
              )
            }
          }
        }
      }
    }
  }

  fun applyAiCodeToActiveFile(code: String) {
    applyProgrammaticTextEdit(code, TextRange(0))
    setBanner("Applied AI code to active file")
  }

  fun createFileFromAiCode(suggestedName: String, code: String) {
    viewModelScope.launch {
      workspaceRepository.createFileOrFolder(projectId, suggestedName, isDirectory = false, initialContent = code)
        .fold(
          onSuccess = { setBanner("Created ${it.path} from AI suggestion") },
          onFailure = { setBanner(it.localizedMessage ?: "Failed to create file") },
        )
    }
  }

  fun currentFilesWithActiveEdits(): List<WorkspaceFileEntity> {
    val activeId = _uiState.value.activeFileId
    val currentText = _uiState.value.editorValue.text
    return files.value.map { if (it.id == activeId) it.copy(content = currentText) else it }
  }

  // --- Multi-Provider Cloud Sandbox & GitHub Actions ---

  fun createProjectSandbox(providerId: CloudProviderId, runtimeImage: String?) {
    viewModelScope.launch {
      saveCurrentFileSync()
      _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = true)) }
      workspaceRepository.cloud.createProjectSandbox(
        projectId = projectId,
        providerId = providerId,
        runtimeImage = runtimeImage,
        snapshotFiles = currentFilesWithActiveEdits(),
      ).fold(
        onSuccess = { sb ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner("${providerId.shortName} sandbox ready (${sb.sandboxId.take(10)})")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to create sandbox")
        },
      )
    }
  }

  fun controlProjectSandbox(action: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = true)) }
      workspaceRepository.cloud.controlProjectSandbox(projectId, action).fold(
        onSuccess = {
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner("Sandbox action '$action' completed")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(err.localizedMessage ?: "Sandbox action '$action' failed")
        },
      )
    }
  }

  fun syncFilesToSandbox() {
    viewModelScope.launch {
      saveCurrentFileSync()
      _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = true)) }
      workspaceRepository.cloud.syncProjectToSandbox(projectId, currentFilesWithActiveEdits()).fold(
        onSuccess = { res ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(res.message)
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(err.localizedMessage ?: "Sync failed")
        },
      )
    }
  }

  fun probeSandboxSdks() {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = true)) }
      workspaceRepository.cloud.probeProjectSandboxSdks(projectId).fold(
        onSuccess = { sdks ->
          _uiState.update { st ->
            st.copy(cloudState = st.cloudState.copy(cloudBusy = false, installedSdks = sdks))
          }
          setBanner("Verified ${sdks.size} SDK toolchain(s) in sandbox")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(err.localizedMessage ?: "SDK verification failed")
        },
      )
    }
  }

  fun exposeSandboxPort(port: Int) {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = true)) }
      workspaceRepository.cloud.exposeSandboxPreviewPort(projectId, port).fold(
        onSuccess = { url ->
          val mode = WebPreviewBuilder.resolvePreviewMode(
            activeFile = activeFileEntity(),
            allFiles = currentFilesWithActiveEdits(),
            cloudPreviewUrl = url,
            detectedFramework = project.value?.detectedFramework,
          )
          _uiState.update { st ->
            st.copy(
              cloudPreviewUrl = url,
              previewModeKind = mode,
              previewRevision = st.previewRevision + 1,
              primaryTab = IdeWorkspaceTab.PREVIEW,
              cloudState = st.cloudState.copy(cloudBusy = false),
            )
          }
          setBanner("Port $port exposed at $url")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(cloudBusy = false)) }
          setBanner(err.localizedMessage ?: "Could not expose port $port")
        },
      )
    }
  }

  fun switchProjectCloudProvider(
    newCloudProvider: CloudProviderId,
    newBuildProvider: String,
    autoShutdownMinutes: Int,
  ) {
    viewModelScope.launch {
      workspaceRepository.cloud.switchProjectProvider(
        projectId = projectId,
        newCloudProvider = newCloudProvider,
        newBuildProvider = newBuildProvider,
        autoShutdownMinutes = autoShutdownMinutes,
      )
      _uiState.update { st ->
        st.copy(
          cloudPreviewUrl = null,
          cloudState = st.cloudState.copy(effectiveProvider = newCloudProvider, installedSdks = emptyMap()),
        )
      }
      setBanner("Switched project provider to ${newCloudProvider.displayName}. Files and build history preserved.")
    }
  }

  fun loadGitHubRepositories() {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true)) }
      workspaceRepository.cloud.listGitHubRepositories().fold(
        onSuccess = { repos ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = false, githubRepos = repos)) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to load GitHub repositories")
        },
      )
    }
  }

  fun bindGitHubRepository(repoFullName: String, branchOverride: String? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true)) }
      val branches = workspaceRepository.cloud.listGitHubBranches(repoFullName).getOrDefault(listOf("main"))
      val activeBranch = branchOverride?.takeIf { it.isNotBlank() }
        ?: branches.firstOrNull { it == "main" || it == "master" }
        ?: branches.firstOrNull()
        ?: "main"
      val workflows = workspaceRepository.cloud.listGitHubWorkflows(repoFullName).getOrDefault(emptyList())
      val runs = workspaceRepository.cloud.listGitHubRuns(repoFullName).getOrDefault(emptyList())
      workspaceRepository.cloud.bindGitHubRepo(
        projectId = projectId,
        repoFullName = repoFullName,
        branch = activeBranch,
        workflowId = workflows.firstOrNull()?.path?.substringAfterLast('/'),
      )
      _uiState.update {
        it.copy(
          cloudState = it.cloudState.copy(
            actionsBusy = false,
            githubBranches = branches,
            githubWorkflows = workflows,
            githubRuns = runs,
          ),
        )
      }
    }
  }

  fun refreshGitHubActionsState() {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true)) }
      val wf = workspaceRepository.cloud.listGitHubWorkflows(repo).getOrDefault(_uiState.value.cloudState.githubWorkflows)
      val runs = workspaceRepository.cloud.listGitHubRuns(repo).getOrDefault(emptyList())
      _uiState.update {
        it.copy(
          cloudState = it.cloudState.copy(
            actionsBusy = false,
            githubWorkflows = wf,
            githubRuns = runs,
          ),
        )
      }
    }
  }

  fun commitGitHubWorkflowTemplate(branch: String, template: GitHubWorkflowTemplate) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true)) }
      workspaceRepository.cloud.commitWorkflowTemplate(projectId, repo, branch, template).fold(
        onSuccess = { fileName ->
          setBanner("Committed ${template.filePath} ($fileName) to $repo@$branch")
          refreshGitHubActionsState()
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to commit workflow YAML")
        },
      )
    }
  }

  fun triggerGitHubWorkflow(workflowIdOrFile: String, branch: String, buildTarget: String? = null) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true)) }
      workspaceRepository.cloud.triggerGitHubWorkflow(projectId, repo, workflowIdOrFile, branch, buildTarget).fold(
        onSuccess = {
          setBanner("Dispatched $workflowIdOrFile on $branch")
          delay(1200)
          refreshGitHubActionsState()
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = false)) }
          setBanner(err.localizedMessage ?: "Workflow dispatch failed")
        },
      )
    }
  }

  fun inspectGitHubRun(runId: Long) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(actionsBusy = true, selectedRunId = runId)) }
      val jobsAndLogs = workspaceRepository.cloud.listGitHubJobsAndLogs(repo, runId).getOrDefault(emptyList<GitHubActionJob>() to "")
      val artifacts = workspaceRepository.cloud.listGitHubArtifacts(repo, runId).getOrDefault(emptyList())
      _uiState.update {
        it.copy(
          cloudState = it.cloudState.copy(
            actionsBusy = false,
            selectedRunId = runId,
            selectedRunJobs = jobsAndLogs.first,
            selectedRunLogs = jobsAndLogs.second,
            selectedRunArtifacts = artifacts,
          ),
        )
      }
    }
  }

  fun controlGitHubRun(runId: Long, action: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      workspaceRepository.cloud.controlGitHubRun(repo, runId, action).fold(
        onSuccess = {
          setBanner("Run #$runId: $action requested")
          refreshGitHubActionsState()
        },
        onFailure = { err -> setBanner(err.localizedMessage ?: "Action '$action' failed") },
      )
    }
  }

  fun downloadGitHubArtifact(run: GitHubActionRun, artifact: GitHubArtifactItem) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(downloadingArtifactId = artifact.id)) }
      workspaceRepository.cloud.downloadAndVerifyGitHubArtifact(
        projectId = projectId,
        repoFullName = repo,
        runId = run.id,
        workflowName = run.name,
        branchName = run.headBranch,
        artifact = artifact,
      ).fold(
        onSuccess = { entity ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(downloadingArtifactId = null)) }
          setBanner("Downloaded & verified ${entity.artifactFileName ?: artifact.name}")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(downloadingArtifactId = null)) }
          setBanner(err.localizedMessage ?: "Artifact download failed")
        },
      )
    }
  }

  // --- Full Git & GitHub Workflow Operations ---

  fun createAndBindGitHubRepo(name: String, description: String, isPrivate: Boolean) {
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.createGitHubRepository(name, description, isPrivate).fold(
        onSuccess = { repo ->
          workspaceRepository.cloud.bindGitHubRepo(projectId, repo.fullName, repo.defaultBranch, null)
          val branches = workspaceRepository.cloud.listGitHubBranches(repo.fullName).getOrDefault(listOf(repo.defaultBranch))
          _uiState.update {
            it.copy(
              cloudState = it.cloudState.copy(
                gitBusy = false,
                githubRepos = listOf(repo) + it.cloudState.githubRepos.filterNot { r -> r.fullName == repo.fullName },
                githubBranches = branches,
              ),
            )
          }
          setBanner("Created and linked ${repo.fullName}")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Could not create repository")
        },
      )
    }
  }

  fun switchGitBranch(branch: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    val clean = branch.trim()
    if (clean.isBlank()) return
    viewModelScope.launch {
      workspaceRepository.cloud.bindGitHubRepo(projectId, repo, clean, project.value?.githubWorkflowId)
      setBanner("Switched active branch to $clean")
      loadGitCommits(clean)
    }
  }

  fun createGitBranch(newBranch: String, fromBranch: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.createGitHubBranch(repo, newBranch, fromBranch).fold(
        onSuccess = { created ->
          val branches = workspaceRepository.cloud.listGitHubBranches(repo).getOrDefault(listOf(created))
          workspaceRepository.cloud.bindGitHubRepo(projectId, repo, created, project.value?.githubWorkflowId)
          _uiState.update {
            it.copy(cloudState = it.cloudState.copy(gitBusy = false, githubBranches = branches))
          }
          setBanner("Created and switched to branch '$created'")
          loadGitCommits(created)
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to create branch")
        },
      )
    }
  }

  fun renameGitBranch(oldBranch: String, newBranch: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.renameGitHubBranch(repo, oldBranch, newBranch).fold(
        onSuccess = { renamed ->
          val branches = workspaceRepository.cloud.listGitHubBranches(repo).getOrDefault(listOf(renamed))
          if (project.value?.githubBranch == oldBranch) {
            workspaceRepository.cloud.bindGitHubRepo(projectId, repo, renamed, project.value?.githubWorkflowId)
          }
          _uiState.update {
            it.copy(cloudState = it.cloudState.copy(gitBusy = false, githubBranches = branches))
          }
          setBanner("Renamed '$oldBranch' -> '$renamed'")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to rename branch")
        },
      )
    }
  }

  fun commitAndPushToGitHub(branch: String, message: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      saveCurrentFileSync()
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.commitAndPushProject(
        projectId = projectId,
        repoFullName = repo,
        branch = branch,
        message = message,
        files = currentFilesWithActiveEdits(),
      ).fold(
        onSuccess = { commit ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner("Pushed ${commit.sha.take(7)} to $repo@$branch")
          loadGitCommits(branch)
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Push failed")
        },
      )
    }
  }

  fun pullFromGitHub(branch: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.pullRepoIntoProject(projectId, repo, branch).fold(
        onSuccess = { summary ->
          undoStacks.clear()
          redoStacks.clear()
          _uiState.update {
            it.copy(
              activeFileId = null,
              cloudState = it.cloudState.copy(gitBusy = false),
            )
          }
          val count = summary.files.count { !it.isDirectory }
          setBanner("Pulled $count files from $repo@$branch")
          loadGitCommits(branch)
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Pull failed")
        },
      )
    }
  }

  fun loadGitCommits(branchOverride: String? = null) {
    val proj = project.value ?: return
    val repo = proj.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    val branch = branchOverride?.takeIf { it.isNotBlank() } ?: proj.githubBranch ?: "main"
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.listGitCommits(repo, branch).fold(
        onSuccess = { commits ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false, gitCommits = commits)) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Could not fetch commit history")
        },
      )
    }
  }

  fun compareGitRefs(baseRef: String, headRef: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.compareGitRefs(repo, baseRef, headRef).fold(
        onSuccess = { cmp ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false, gitCompareResult = cmp)) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Compare failed")
        },
      )
    }
  }

  fun loadGitPullRequests(stateFilter: String = "open") {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.listPullRequests(repo, stateFilter).fold(
        onSuccess = { prs ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false, gitPullRequests = prs)) }
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Could not load pull requests")
        },
      )
    }
  }

  fun inspectPullRequest(prNumber: Int) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true, selectedPrNumber = prNumber)) }
      workspaceRepository.cloud.getPullRequestFiles(repo, prNumber).fold(
        onSuccess = { files ->
          _uiState.update {
            it.copy(cloudState = it.cloudState.copy(gitBusy = false, selectedPrNumber = prNumber, selectedPrFiles = files))
          }
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Could not load PR #$prNumber files")
        },
      )
    }
  }

  fun reviewPullRequest(prNumber: Int, event: String, comment: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() } ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.cloud.reviewPullRequest(projectId, repo, prNumber, event, comment).fold(
        onSuccess = {
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner("PR #$prNumber review ($event) submitted")
          loadGitPullRequests()
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "PR review failed")
        },
      )
    }
  }

  fun loadOwnedCommunityProjects() {
    viewModelScope.launch {
      workspaceRepository.fetchOwnedCommunityProjects().fold(
        onSuccess = { items ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(communityProjects = items)) }
        },
        onFailure = { /* User may be guest or offline; manual Project ID still works */ },
      )
    }
  }

  fun linkRepositoryToCommunityProject(remoteProjectId: String) {
    val repo = project.value?.githubRepoFullName?.takeIf { it.isNotBlank() }
    if (repo == null) {
      setBanner("Bind a GitHub repository first")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = true)) }
      workspaceRepository.linkRepoToCommunityProject(projectId, remoteProjectId, repo).fold(
        onSuccess = { updated ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner("Linked $repo to Community Project '${updated.title}'")
        },
        onFailure = { err ->
          _uiState.update { it.copy(cloudState = it.cloudState.copy(gitBusy = false)) }
          setBanner(err.localizedMessage ?: "Failed to link Community Project")
        },
      )
    }
  }

  // --- §27 Advanced IDE Developer Tools ---

  fun insertSnippetAtCursor(code: String) {
    if (activeFileEntity() == null) {
      setBanner("Open a file in the editor before inserting a snippet.")
      return
    }
    insertSymbolText(code, 0)
    setBanner("Inserted snippet at cursor")
  }

  fun saveApiRequest(request: IdeApiRequestEntity, secretToken: String?) {
    viewModelScope.launch {
      workspaceRepository.saveApiRequest(request.copy(projectId = projectId), secretToken)
      setBanner("Saved API request '${request.name}'")
    }
  }

  fun deleteApiRequest(id: String) {
    viewModelScope.launch {
      workspaceRepository.deleteApiRequest(id)
      setBanner("Deleted saved API request")
    }
  }

  fun executeApiRequest(request: IdeApiRequestEntity, transientSecret: String? = null) {
    viewModelScope.launch {
      _devToolsState.update { it.copy(apiBusy = true) }
      if (transientSecret != null) {
        workspaceRepository.saveApiRequest(request.copy(projectId = projectId), transientSecret)
      }
      val res = IdeApiTestingEngine.executeRequest(
        httpClient = workspaceRepository.plainHttpClient,
        vault = workspaceRepository.cloud.vault,
        requestEntity = request,
        envVars = _uiState.value.envVars,
      )
      _devToolsState.update { it.copy(apiBusy = false, apiResult = res) }
    }
  }

  fun saveCustomSnippet(snippet: IdeCodeSnippetEntity) {
    viewModelScope.launch {
      workspaceRepository.saveCustomSnippet(snippet)
      setBanner("Saved custom snippet '${snippet.title}'")
    }
  }

  fun deleteCustomSnippet(id: String) {
    viewModelScope.launch {
      workspaceRepository.deleteCustomSnippet(id)
    }
  }

  fun discoverWorkspaceDatabases() {
    viewModelScope.launch {
      _devToolsState.update { it.copy(sqliteBusy = true, sqliteError = null) }
      val dbs = withContext(Dispatchers.IO) {
        IdeSqliteExplorerEngine.discoverDatabases(workspaceRepository.appContext)
      }
      _devToolsState.update {
        it.copy(
          sqliteBusy = false,
          sqliteDatabases = dbs,
          selectedDbPath = it.selectedDbPath?.takeIf { p -> dbs.any { f -> f.absolutePath == p } } ?: dbs.firstOrNull()?.absolutePath,
        )
      }
      val first = dbs.firstOrNull { it.absolutePath == _devToolsState.value.selectedDbPath } ?: dbs.firstOrNull()
      if (first != null) selectSqliteDatabase(first)
    }
  }

  fun selectSqliteDatabase(dbFile: File) {
    viewModelScope.launch {
      _devToolsState.update {
        it.copy(
          sqliteBusy = true,
          sqliteError = null,
          selectedDbPath = dbFile.absolutePath,
          selectedTableName = null,
          sqliteColumns = emptyList(),
          sqliteQueryResult = null,
        )
      }
      val tablesRes = withContext(Dispatchers.IO) { IdeSqliteExplorerEngine.listTables(dbFile) }
      tablesRes.fold(
        onSuccess = { tables ->
          _devToolsState.update { it.copy(sqliteBusy = false, sqliteTables = tables) }
          tables.firstOrNull()?.let { selectSqliteTable(dbFile, it) }
        },
        onFailure = { err ->
          _devToolsState.update {
            it.copy(sqliteBusy = false, sqliteTables = emptyList(), sqliteError = err.localizedMessage ?: "Unable to read database")
          }
        },
      )
    }
  }

  fun selectSqliteTable(dbFile: File, tableName: String) {
    viewModelScope.launch {
      _devToolsState.update { it.copy(sqliteBusy = true, sqliteError = null, selectedTableName = tableName) }
      val cols = withContext(Dispatchers.IO) { IdeSqliteExplorerEngine.describeTable(dbFile, tableName) }.getOrDefault(emptyList())
      val safeTable = tableName.replace("\"", "\"\"")
      val preview = withContext(Dispatchers.IO) {
        IdeSqliteExplorerEngine.executeReadQuery(dbFile, "SELECT * FROM \"$safeTable\" LIMIT 50")
      }
      preview.fold(
        onSuccess = { qr ->
          _devToolsState.update { it.copy(sqliteBusy = false, sqliteColumns = cols, sqliteQueryResult = qr) }
        },
        onFailure = { err ->
          _devToolsState.update { it.copy(sqliteBusy = false, sqliteColumns = cols, sqliteError = err.localizedMessage) }
        },
      )
    }
  }

  fun runSqliteQuery(dbFile: File, sql: String) {
    viewModelScope.launch {
      _devToolsState.update { it.copy(sqliteBusy = true, sqliteError = null) }
      val res = withContext(Dispatchers.IO) { IdeSqliteExplorerEngine.executeReadQuery(dbFile, sql) }
      res.fold(
        onSuccess = { qr -> _devToolsState.update { it.copy(sqliteBusy = false, sqliteQueryResult = qr) } },
        onFailure = { err -> _devToolsState.update { it.copy(sqliteBusy = false, sqliteError = err.localizedMessage ?: "Query failed") } },
      )
    }
  }

  fun refreshCodeProfiler() {
    val metrics = IdeTestAndProfilerEngine.profileWorkspace(currentFilesWithActiveEdits())
    _devToolsState.update { it.copy(profilerMetrics = metrics) }
  }

  fun runProjectTestSuite(customCommand: String? = null) {
    val snapshot = currentFilesWithActiveEdits()
    val cmd = customCommand?.trim()?.ifBlank { null }
      ?: IdeTestAndProfilerEngine.suggestDefaultTestCommand(snapshot, project.value?.detectedFramework)
    viewModelScope.launch {
      saveCurrentFileSync()
      _devToolsState.update { it.copy(testRunning = true) }
      try {
        val outcome = workspaceRepository.runProjectCommand(
          projectId = projectId,
          rawCommand = cmd,
          snapshotFiles = snapshot,
          authToken = _uiState.value.cloudRunnerToken.ifBlank { null },
        )
        val parsed = IdeTestAndProfilerEngine.parseTestOutput(outcome.stdout, outcome.stderr, outcome.exitCode)
        _devToolsState.update { it.copy(testRunning = false, lastTestSummary = parsed) }
      } catch (err: Exception) {
        _devToolsState.update {
          it.copy(
            testRunning = false,
            lastTestSummary = ParsedTestSummary(
              framework = "Test Runner",
              passed = 0,
              failed = 1,
              skipped = 0,
              rawHeadline = err.localizedMessage ?: "Test execution failed",
              failingLines = listOfNotNull(err.localizedMessage),
            ),
          )
        }
      }
    }
  }

  fun saveSshProfile(profile: IdeSshProfileEntity, secretCredential: String?) {
    viewModelScope.launch {
      workspaceRepository.saveSshProfile(profile.copy(projectId = projectId), secretCredential)
      setBanner("Saved SSH profile '${profile.name}'")
    }
  }

  fun deleteSshProfile(id: String) {
    viewModelScope.launch {
      workspaceRepository.deleteSshProfile(id)
      setBanner("Deleted SSH profile")
    }
  }

  fun probeSshProfile(profile: IdeSshProfileEntity) {
    viewModelScope.launch {
      _devToolsState.update {
        it.copy(
          sshBusy = true,
          sshDeployCommandPreview = IdeSshDeploymentEngine.buildSandboxDeployCommand(profile),
        )
      }
      val probe = IdeSshDeploymentEngine.probeTcpPort(profile.host, profile.port)
      _devToolsState.update { it.copy(sshBusy = false, sshProbeResult = probe) }
    }
  }

  fun runSshDeployInSandbox(profile: IdeSshProfileEntity) {
    val cmd = IdeSshDeploymentEngine.buildSandboxDeployCommand(profile)
    _devToolsState.update { it.copy(sshDeployCommandPreview = cmd) }
    if (project.value?.sandboxId.isNullOrBlank() && _uiState.value.cloudState.effectiveProvider != CloudProviderId.CUSTOM_RUNNER) {
      setBanner("Attach a Cloud Sandbox first (or copy the generated rsync command to your shell).")
      return
    }
    runTerminalCommand(cmd)
  }

  fun clearBanner() {
    _uiState.update { it.copy(bannerNotice = null) }
  }

  private fun setBanner(message: String) {
    _uiState.update { it.copy(bannerNotice = message) }
  }

  private fun extractCodeBlocks(markdown: String): List<IdeExtractedCodeBlock> {
    val regex = Regex("""```([A-Za-z0-9_+-]*)\n([\s\S]*?)```""")
    return regex.findAll(markdown).mapNotNull { m ->
      val code = m.groupValues[2].trimEnd()
      if (code.isBlank()) null else IdeExtractedCodeBlock(m.groupValues[1].ifBlank { "txt" }, code)
    }.toList()
  }
}
