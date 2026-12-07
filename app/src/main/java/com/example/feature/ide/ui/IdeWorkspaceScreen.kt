package com.example.feature.ide.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.WorkspaceFileEntity
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.LucideIcons
import com.example.feature.assistant.AssistantMode
import com.example.feature.ide.IdeBottomTab
import com.example.feature.ide.IdeWorkspaceTab
import com.example.feature.ide.IdeWorkspaceViewModel
import com.example.feature.ide.engine.EditorThemePalette
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.SymbolIndexer
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.launch

@Composable
fun IdeWorkspaceScreen(
  viewModel: IdeWorkspaceViewModel,
  isAppDarkTheme: Boolean,
  onBack: () -> Unit,
  onOpenCloudProviders: () -> Unit = {},
  onOpenGoogleDrive: () -> Unit = {},
  onShowMessage: (String) -> Unit,
) {
  val project by viewModel.project.collectAsStateWithLifecycle()
  val files by viewModel.files.collectAsStateWithLifecycle()
  val openTabs by viewModel.openTabs.collectAsStateWithLifecycle()
  val runLogs by viewModel.runLogs.collectAsStateWithLifecycle()
  val buildArtifacts by viewModel.buildArtifacts.collectAsStateWithLifecycle()
  val cloudProviders by viewModel.cloudProviders.collectAsStateWithLifecycle()
  val ideSettings by viewModel.ideSettings.collectAsStateWithLifecycle()
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val devToolsState by viewModel.devToolsState.collectAsStateWithLifecycle()
  val savedApiRequests by viewModel.apiRequests.collectAsStateWithLifecycle()
  val customSnippets by viewModel.customSnippets.collectAsStateWithLifecycle()
  val sshProfiles by viewModel.sshProfiles.collectAsStateWithLifecycle()

  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val palette = remember(ideSettings.editorTheme, isAppDarkTheme) {
    EditorThemePalette.resolve(ideSettings.editorTheme, isAppDarkTheme)
  }

  val activeFile = remember(files, state.activeFileId) {
    files.firstOrNull { it.id == state.activeFileId }
  }
  val activeLang = remember(activeFile) {
    activeFile?.let { IdeLanguage.byId(it.languageId) } ?: IdeLanguage.PLAINTEXT
  }

  var showMenu by remember { mutableStateOf(false) }
  var createFileDialog by remember { mutableStateOf<Boolean?>(null) } // true=dir, false=file
  var renamingFile by remember { mutableStateOf<WorkspaceFileEntity?>(null) }
  var showGoToLine by remember { mutableStateOf(false) }
  var showSymbolsSheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showLanguageSheet by remember { mutableStateOf(false) }
  var showPackagesSheet by remember { mutableStateOf(false) }
  var showToolchainSheet by remember { mutableStateOf(false) }
  var showBuildsSheet by remember { mutableStateOf(false) }
  var showRuntimeSheet by remember { mutableStateOf(false) }
  var showGitHubActionsSheet by remember { mutableStateOf(false) }
  var showGitSheet by remember { mutableStateOf(false) }
  var showInspectorSheet by remember { mutableStateOf(false) }
  var showDiffSheet by remember { mutableStateOf(false) }
  var showDevToolsSheet by remember { mutableStateOf(false) }
  var dockPreset by remember { mutableStateOf(ConsoleDockPreset.MEDIUM) }
  var renameSymbolTarget by remember { mutableStateOf<String?>(null) }

  val importFilesLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenMultipleDocuments(),
  ) { uris ->
    if (uris.isNotEmpty()) viewModel.importFiles(uris)
  }

  val exportZipLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    if (uri != null) viewModel.exportZipToUri(uri)
  }

  LaunchedEffect(state.bannerNotice) {
    state.bannerNotice?.let { msg ->
      onShowMessage(msg)
      viewModel.clearBanner()
    }
  }

  val drawerState = rememberDrawerState(DrawerValue.Closed)
  BackHandler(enabled = drawerState.isOpen) {
    scope.launch { drawerState.close() }
  }
  DisposableEffect(Unit) {
    onDispose {
      viewModel.flushPendingSave()
    }
  }

  Surface(
    color = colors.colorBackground,
    modifier = Modifier.fillMaxSize(),
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .background(colors.colorBackground)
        .statusBarsPadding()
        .navigationBarsPadding()
        .imePadding(),
    ) {
      val isWideScreen = maxWidth >= 840.dp

      val workspaceBody: @Composable (Boolean) -> Unit = { showDrawerToggle ->
        Column(modifier = Modifier.fillMaxSize()) {
          // IDE Top Toolbar
          Surface(
            color = colors.colorSurface,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  viewModel.flushPendingSave()
                  onBack()
                },
                modifier = Modifier.size(44.dp).testTag("ide_back_btn"),
              ) {
                Icon(LucideIcons.ArrowLeft, contentDescription = "Back", tint = colors.colorTextPrimary)
              }
              if (showDrawerToggle) {
                IconButton(
                  onClick = { scope.launch { drawerState.open() } },
                  modifier = Modifier.size(44.dp).testTag("ide_open_explorer_btn"),
                ) {
                  Icon(Icons.Rounded.FolderOpen, contentDescription = "File Explorer", tint = colors.colorTextPrimary)
                }
              }
              Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                  text = project?.name ?: "Code Workspace",
                  style = MaterialTheme.typography.titleSmall,
                  color = colors.colorTextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                val subtitle = buildString {
                  append(project?.detectedFramework?.ifBlank { activeLang.displayName } ?: activeLang.displayName)
                  append(" · ${state.cloudState.effectiveProvider.shortName}")
                  if (ideSettings.autoSave) {
                    append(if (state.savingInBackground) " · Saving…" else " · Auto-save")
                  }
                }
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.colorAccent,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = viewModel::runActiveFile,
                enabled = activeFile != null && !state.running,
                modifier = Modifier.size(44.dp).testTag("ide_run_btn"),
              ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run or Preview", tint = colors.colorSuccess)
              }
              IconButton(
                onClick = { viewModel.selectBottomTab(IdeBottomTab.AI) },
                modifier = Modifier.size(44.dp).testTag("ide_ai_btn"),
              ) {
                Icon(LucideIcons.Sparkles, contentDescription = "AI Code Assistant", tint = colors.colorAccent)
              }
              Box {
                IconButton(
                  onClick = { showMenu = true },
                  modifier = Modifier.size(44.dp).testTag("ide_more_menu_btn"),
                ) {
                  Icon(LucideIcons.MoreVertical, contentDescription = "IDE Menu", tint = colors.colorTextPrimary)
                }
                DropdownMenu(
                  expanded = showMenu,
                  onDismissRequest = { showMenu = false },
                  modifier = Modifier.background(colors.colorSurfaceElevated),
                ) {
                  DropdownMenuItem(
                    text = { Text("Language Mode (${activeLang.displayName})") },
                    leadingIcon = { Icon(LucideIcons.Code2, contentDescription = null) },
                    onClick = { showMenu = false; showLanguageSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Package Manager (npm/pub/gradle)") },
                    leadingIcon = { Icon(LucideIcons.Layers, contentDescription = null) },
                    onClick = { showMenu = false; showPackagesSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Runtime & Cloud Sandboxes (${state.cloudState.effectiveProvider.shortName})") },
                    leadingIcon = { Icon(LucideIcons.Terminal, contentDescription = null) },
                    onClick = { showMenu = false; showRuntimeSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Git & GitHub (Push / PRs / Branches)") },
                    leadingIcon = { Icon(LucideIcons.FolderGit2, contentDescription = null) },
                    onClick = { showMenu = false; showGitSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("GitHub Actions CI/CD") },
                    leadingIcon = { Icon(LucideIcons.GitBranch, contentDescription = null) },
                    onClick = { showMenu = false; showGitHubActionsSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Tools → Cloud Development → Providers") },
                    leadingIcon = { Icon(LucideIcons.Network, contentDescription = null) },
                    onClick = { showMenu = false; onOpenCloudProviders() },
                  )
                  DropdownMenuItem(
                    text = { Text("Google Drive (Backup · Sync · Import)") },
                    leadingIcon = { Icon(LucideIcons.CloudUpload, contentDescription = null) },
                    onClick = { showMenu = false; onOpenGoogleDrive() },
                    modifier = Modifier.testTag("ide_menu_google_drive"),
                  )
                  DropdownMenuItem(
                    text = { Text("Builds & Artifacts") },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    onClick = { showMenu = false; showBuildsSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Toolchain & .env") },
                    leadingIcon = { Icon(LucideIcons.SlidersHorizontal, contentDescription = null) },
                    onClick = { showMenu = false; showToolchainSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("UI / Widget Inspector") },
                    leadingIcon = { Icon(LucideIcons.Eye, contentDescription = null) },
                    onClick = { showMenu = false; showInspectorSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Diff Viewer") },
                    leadingIcon = { Icon(LucideIcons.GitBranch, contentDescription = null) },
                    onClick = { showMenu = false; showDiffSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Developer Tools (API · DB · Snippets · SSH)") },
                    leadingIcon = { Icon(LucideIcons.Database, contentDescription = null) },
                    onClick = { showMenu = false; showDevToolsSheet = true },
                    modifier = Modifier.testTag("ide_menu_devtools"),
                  )
                  DropdownMenuItem(
                    text = { Text("Find & Replace") },
                    leadingIcon = { Icon(Icons.Rounded.FindReplace, contentDescription = null) },
                    onClick = { showMenu = false; viewModel.toggleFindInFile() },
                  )
                  DropdownMenuItem(
                    text = { Text("Go to Line") },
                    leadingIcon = { Icon(LucideIcons.ListOrdered, contentDescription = null) },
                    onClick = { showMenu = false; showGoToLine = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Workspace Symbols") },
                    leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
                    onClick = { showMenu = false; showSymbolsSheet = true },
                  )
                  DropdownMenuItem(
                    text = { Text("Rename Symbol") },
                    leadingIcon = { Icon(LucideIcons.Pencil, contentDescription = null) },
                    onClick = {
                      showMenu = false
                      renameSymbolTarget = SymbolIndexer.wordAtOffset(
                        state.editorValue.text,
                        state.editorValue.selection.start,
                      ).orEmpty()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Import Files or ZIP") },
                    leadingIcon = { Icon(LucideIcons.Paperclip, contentDescription = null) },
                    onClick = { showMenu = false; importFilesLauncher.launch(arrayOf("*/*")) },
                  )
                  DropdownMenuItem(
                    text = { Text("Save All Files") },
                    leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                    onClick = { showMenu = false; viewModel.saveAllFiles() },
                  )
                  DropdownMenuItem(
                    text = { Text("Export Project ZIP") },
                    leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                    onClick = {
                      showMenu = false
                      val safeName = project?.name?.lowercase()?.replace(Regex("[^a-z0-9_-]+"), "_")?.ifBlank { "workspace" } ?: "workspace"
                      exportZipLauncher.launch("$safeName.zip")
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Share ZIP Archive") },
                    leadingIcon = { Icon(LucideIcons.Share2, contentDescription = null) },
                    onClick = {
                      showMenu = false
                      viewModel.createShareableZip { zipFile ->
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                          type = "application/zip"
                          putExtra(Intent.EXTRA_STREAM, uri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share ${project?.name ?: "Project"} ZIP"))
                      }
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Editor Settings") },
                    leadingIcon = { Icon(LucideIcons.SlidersHorizontal, contentDescription = null) },
                    onClick = { showMenu = false; showSettingsSheet = true },
                  )
                }
              }
            }
          }

          // Primary Workspace Switcher: Code | Preview (plus Split on tablets)
          val visiblePrimaryTabs = if (isWideScreen) {
            IdeWorkspaceTab.entries
          } else {
            listOf(IdeWorkspaceTab.CODE, IdeWorkspaceTab.PREVIEW)
          }
          val resolvedTab = if (state.primaryTab in visiblePrimaryTabs) state.primaryTab else IdeWorkspaceTab.CODE
          TabRow(
            selectedTabIndex = visiblePrimaryTabs.indexOf(resolvedTab).coerceAtLeast(0),
            containerColor = colors.colorSurface,
            contentColor = colors.colorAccent,
            modifier = Modifier.fillMaxWidth(),
          ) {
            visiblePrimaryTabs.forEach { tab ->
              val selected = resolvedTab == tab
              Tab(
                selected = selected,
                onClick = { viewModel.selectPrimaryTab(tab) },
                text = {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = when (tab) {
                        IdeWorkspaceTab.CODE -> LucideIcons.Code2
                        IdeWorkspaceTab.PREVIEW -> LucideIcons.Eye
                        IdeWorkspaceTab.SPLIT -> LucideIcons.Layers
                      },
                      contentDescription = null,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = tab.label,
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }
                },
                modifier = Modifier.testTag("ide_primary_tab_${tab.name.lowercase()}"),
              )
            }
          }

          Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isWideScreen) {
              IdeFileExplorerPane(
                files = files,
                activeFileId = activeFile?.id,
                onOpenFile = viewModel::openFile,
                onNewFile = { createFileDialog = false },
                onNewFolder = { createFileDialog = true },
                onImportFiles = { importFilesLauncher.launch(arrayOf("*/*")) },
                onRenameFile = { renamingFile = it },
                onDeleteFile = viewModel::deleteFileOrFolder,
                modifier = Modifier.width(240.dp),
              )
              Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.colorDivider))
            }

            if (resolvedTab == IdeWorkspaceTab.PREVIEW) {
              IdeWebPreviewPane(
                html = state.previewHtml,
                revision = state.previewRevision,
                files = viewModel.currentFilesWithActiveEdits(),
                activeFileName = activeFile?.name,
                previewModeKind = state.previewModeKind,
                cloudPreviewUrl = state.cloudPreviewUrl,
                consoleLogsCount = runLogs.size,
                onRefresh = viewModel::refreshPreview,
                onConsole = viewModel::recordPreviewConsole,
                onOpenConsole = { viewModel.selectBottomTab(IdeBottomTab.CONSOLE) },
                onClearCloudUrl = viewModel::clearCloudPreviewUrl,
                modifier = Modifier.weight(1f).fillMaxHeight(),
              )
            } else {
              Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Open File Tabs Strip
                if (openTabs.isNotEmpty()) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .background(colors.colorSurface)
                      .horizontalScroll(rememberScrollState())
                      .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    openTabs.forEach { tab ->
                      val isSelected = tab.id == activeFile?.id
                      val showUnsavedDot = !ideSettings.autoSave && tab.isDirty
                      Surface(
                        color = if (isSelected) colors.colorAccentContainer else colors.colorSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                          .clip(RoundedCornerShape(10.dp))
                          .clickable { viewModel.openFile(tab.id) }
                          .testTag("ide_tab_${tab.name}"),
                      ) {
                        Row(
                          modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          Text(
                            text = if (showUnsavedDot) "${tab.name} •" else tab.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) colors.colorAccentContainerOn else colors.colorTextPrimary,
                            maxLines = 1,
                          )
                          IconButton(
                            onClick = { viewModel.closeTab(tab.id) },
                            modifier = Modifier.size(22.dp),
                          ) {
                            Icon(LucideIcons.X, contentDescription = "Close ${tab.name}", tint = colors.colorTextSecondary, modifier = Modifier.size(13.dp))
                          }
                        }
                      }
                    }
                  }
                  HorizontalDivider(color = colors.colorDivider)
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                  when {
                    state.isLoading -> {
                      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.colorAccent)
                      }
                    }
                    activeFile == null -> {
                      DevSphereEmptyState(
                        icon = LucideIcons.FileCode,
                        title = "No File Open",
                        message = "Open a file from the Explorer, create a new file, or import source/ZIP files.",
                        actionLabel = "New File",
                        onAction = { createFileDialog = false },
                      )
                    }
                    else -> {
                      IdeCodeEditorSurface(
                        editorValue = state.editorValue,
                        language = activeLang,
                        palette = palette,
                        settings = ideSettings,
                        diagnostics = state.diagnostics,
                        foldableBlocks = state.foldableBlocks,
                        collapsedStartLines = state.collapsedStartLines,
                        completions = state.completions,
                        signatureHelp = state.signatureHelp,
                        hoverInfoText = state.hoverInfoText,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        findVisible = state.findInFileVisible,
                        findQuery = state.findQuery,
                        replaceQuery = state.replaceQuery,
                        onValueChange = viewModel::onEditorValueChange,
                        onToggleFold = viewModel::toggleFoldBlock,
                        onApplyCompletion = viewModel::applyCompletion,
                        onInsertSymbol = viewModel::insertSymbolText,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onFormatDocument = viewModel::formatDocument,
                        onToggleComment = viewModel::toggleComment,
                        onGoToDefinition = viewModel::goToDefinitionAtCursor,
                        onFindReferences = viewModel::findReferencesAtCursor,
                        onShowHover = viewModel::showHoverInfoAtCursor,
                        onUpdateFindReplace = viewModel::updateFindReplace,
                        onFindNext = viewModel::findNextInFile,
                        onReplaceAll = viewModel::replaceAllInFile,
                        onCloseFind = { viewModel.toggleFindInFile(false) },
                        onOpenLanguagePicker = { showLanguageSheet = true },
                      )
                    }
                  }
                }

                if (state.bottomDockExpanded) {
                  IdeBottomDockPanel(
                    activeTab = state.activeTab,
                    diagnostics = state.diagnostics,
                    runLogs = runLogs,
                    running = state.running,
                    activeProviderName = state.cloudState.effectiveProvider.displayName,
                    detectedFramework = project?.detectedFramework,
                    stdinDraft = state.stdinDraft,
                    commandInputDraft = state.commandInputDraft,
                    projectSearchQuery = state.projectSearchQuery,
                    projectSearchHits = state.projectSearchHits,
                    referencesTarget = state.referencesTarget,
                    referencesList = state.referencesList,
                    aiMessages = state.aiMessages,
                    aiStreamingText = state.aiStreamingText,
                    aiBusy = state.aiBusy,
                    onSelectTab = viewModel::selectBottomTab,
                    onCollapseDock = { viewModel.toggleBottomDock(false) },
                    onJumpToLine = viewModel::jumpToLine,
                    onApplyQuickFix = viewModel::applyQuickFix,
                    onFixWithAi = { diag ->
                      viewModel.askAi(
                        "Fix diagnostic at line ${diag.line} (${diag.code}): ${diag.message}. Return the complete corrected file.",
                        AssistantMode.DEBUG,
                      )
                    },
                    onUpdateStdin = viewModel::updateStdin,
                    onUpdateCommandInput = viewModel::updateCommandInput,
                    onRunCommand = { cmd -> viewModel.runTerminalCommand(cmd) },
                    onCancelCommand = viewModel::cancelRunningCommand,
                    onClearLogs = viewModel::clearRunLogs,
                    onSearchProject = viewModel::searchInProject,
                    onJumpToSearchHit = viewModel::jumpToSearchHit,
                    onJumpToReference = viewModel::jumpToReference,
                    onAskAi = viewModel::askAi,
                    onApplyAiCode = viewModel::applyAiCodeToActiveFile,
                    onCreateFileFromAi = viewModel::createFileFromAiCode,
                    dockPreset = dockPreset,
                    onCycleDockPreset = { dockPreset = dockPreset.next() },
                    modifier = Modifier.height(dockPreset.heightDp.dp),
                  )
                } else {
                  // Compact Tool Launcher Strip (Problems, Console, Search, AI, DevTools)
                  HorizontalDivider(color = colors.colorDivider)
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .background(colors.colorSurface)
                      .horizontalScroll(rememberScrollState())
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    IdeBottomTab.entries.forEach { tab ->
                      val count = when (tab) {
                        IdeBottomTab.PROBLEMS -> state.diagnostics.size
                        IdeBottomTab.CONSOLE -> runLogs.size
                        else -> 0
                      }
                      Surface(
                        color = colors.colorSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                          .clip(RoundedCornerShape(8.dp))
                          .clickable { viewModel.selectBottomTab(tab) }
                          .testTag("ide_open_dock_${tab.name.lowercase()}"),
                      ) {
                        Text(
                          text = if (count > 0) "${tab.label} ($count)" else tab.label,
                          style = MaterialTheme.typography.labelSmall,
                          color = if (tab == IdeBottomTab.PROBLEMS && state.diagnostics.isNotEmpty()) colors.colorWarning else colors.colorTextPrimary,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                      }
                    }
                    Surface(
                      color = colors.colorAccentContainer,
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showDevToolsSheet = true }
                        .testTag("ide_open_devtools_chip"),
                    ) {
                      Text(
                        text = "DevTools",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.colorAccentContainerOn,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                      )
                    }
                  }
                }
              }
              if (resolvedTab == IdeWorkspaceTab.SPLIT) {
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.colorDivider))
                IdeWebPreviewPane(
                  html = state.previewHtml,
                  revision = state.previewRevision,
                  files = viewModel.currentFilesWithActiveEdits(),
                  activeFileName = activeFile?.name,
                  previewModeKind = state.previewModeKind,
                  cloudPreviewUrl = state.cloudPreviewUrl,
                  consoleLogsCount = runLogs.size,
                  onRefresh = viewModel::refreshPreview,
                  onConsole = viewModel::recordPreviewConsole,
                  onOpenConsole = { viewModel.selectBottomTab(IdeBottomTab.CONSOLE) },
                  onClearCloudUrl = viewModel::clearCloudPreviewUrl,
                  modifier = Modifier.weight(0.95f).fillMaxHeight(),
                )
              }
            }
          }
        }
      }

      if (isWideScreen) {
        workspaceBody(false)
      } else {
        ModalNavigationDrawer(
          drawerState = drawerState,
          gesturesEnabled = drawerState.isOpen,
          drawerContent = {
            ModalDrawerSheet(drawerContainerColor = colors.colorSurface) {
              IdeFileExplorerPane(
                files = files,
                activeFileId = activeFile?.id,
                onOpenFile = { id ->
                  viewModel.openFile(id)
                  viewModel.selectPrimaryTab(IdeWorkspaceTab.CODE)
                  scope.launch { drawerState.close() }
                },
                onNewFile = { createFileDialog = false },
                onNewFolder = { createFileDialog = true },
                onImportFiles = { importFilesLauncher.launch(arrayOf("*/*")) },
                onRenameFile = { renamingFile = it },
                onDeleteFile = viewModel::deleteFileOrFolder,
                modifier = Modifier.width(285.dp),
              )
            }
          },
        ) {
          workspaceBody(true)
        }
      }
    }
  }

  createFileDialog?.let { isDir ->
    CreatePathDialog(
      isDirectory = isDir,
      onDismiss = { createFileDialog = null },
      onConfirm = { path ->
        createFileDialog = null
        viewModel.createFileOrFolder(path, isDir)
      },
    )
  }

  renamingFile?.let { file ->
    var newName by remember(file.id) { mutableStateOf(file.name) }
    AlertDialog(
      onDismissRequest = { renamingFile = null },
      containerColor = colors.colorSurface,
      title = { Text("Rename ${file.name}") },
      text = {
        OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.renameFileOrFolder(file, newName)
            renamingFile = null
          },
          enabled = newName.isNotBlank(),
        ) { Text("Rename") }
      },
      dismissButton = { TextButton(onClick = { renamingFile = null }) { Text("Cancel") } },
    )
  }

  if (showGoToLine) {
    GoToLineDialog(onDismiss = { showGoToLine = false }, onGo = { viewModel.jumpToLine(it) })
  }

  if (showSymbolsSheet) {
    WorkspaceSymbolsSheet(
      symbols = state.projectSymbols,
      onDismiss = { showSymbolsSheet = false },
      onSelectSymbol = viewModel::jumpToSymbol,
    )
  }

  if (showLanguageSheet) {
    LanguagePickerSheet(
      currentLanguage = activeLang,
      onDismiss = { showLanguageSheet = false },
      onSelectLanguage = viewModel::changeActiveFileLanguage,
    )
  }

  if (showSettingsSheet) {
    IdeSettingsSheet(
      settings = ideSettings,
      onDismiss = { showSettingsSheet = false },
      onUpdate = viewModel::updateSettings,
      onOrganizeImports = viewModel::organizeImports,
      onRemoveUnusedImports = viewModel::removeUnusedImports,
      onFormatSelection = viewModel::formatSelection,
    )
  }

  renameSymbolTarget?.let { target ->
    RenameSymbolDialog(
      initialSymbol = target,
      onDismiss = { renameSymbolTarget = null },
      onRename = viewModel::renameSymbolAcrossProject,
    )
  }

  if (showPackagesSheet) {
    PackageManagerSheet(
      ecosystem = state.packageEcosystem,
      installedDependencies = state.installedDependencies,
      searchQuery = state.packageSearchQuery,
      searchResults = state.packageSearchResults,
      busy = state.packageBusy,
      onSelectEcosystem = viewModel::selectPackageEcosystem,
      onQueryChange = viewModel::updatePackageSearchQuery,
      onSearch = viewModel::searchRegistryPackages,
      onInstall = viewModel::installRegistryPackage,
      onRemove = viewModel::removeDependency,
      onDismiss = { showPackagesSheet = false },
    )
  }

  if (showToolchainSheet) {
    ToolchainAndEnvSheet(
      project = project,
      toolchainStatus = state.cloudToolchainStatus,
      cloudToken = state.cloudRunnerToken,
      probing = state.toolchainProbing,
      envVars = state.envVars,
      onProbeAndSave = viewModel::saveAndProbeCloudRunner,
      onSaveEnvVars = viewModel::saveEnvVars,
      onDismiss = { showToolchainSheet = false },
    )
  }

  if (showBuildsSheet) {
    BuildsAndArtifactsSheet(
      project = project,
      artifacts = buildArtifacts,
      running = state.running,
      activeCloudProviderName = state.cloudState.effectiveProvider.displayName,
      onOpenGitHubActions = {
        showBuildsSheet = false
        showGitHubActionsSheet = true
      },
      onTriggerBuild = { platform, cmd ->
        showBuildsSheet = false
        viewModel.runTerminalCommand(cmd, targetPlatform = platform)
      },
      onExportZip = {
        showBuildsSheet = false
        val safeName = project?.name?.lowercase()?.replace(Regex("[^a-z0-9_-]+"), "_")?.ifBlank { "workspace" } ?: "workspace"
        exportZipLauncher.launch("$safeName.zip")
      },
      onDismiss = { showBuildsSheet = false },
    )
  }

  if (showRuntimeSheet) {
    val dirtyFilesCount = remember(files, activeFile, state.editorValue.text) {
      files.count { !it.isDirectory && (it.isDirty || (it.id == activeFile?.id && state.editorValue.text != it.savedContent)) }
    }
    ProjectCloudRuntimeSheet(
      project = project,
      cloudState = state.cloudState,
      providerConfigs = cloudProviders,
      dirtyFileCount = dirtyFilesCount,
      unsyncedChanges = state.savingInBackground || dirtyFilesCount > 0,
      onOpenGlobalProviders = onOpenCloudProviders,
      onSwitchProvider = viewModel::switchProjectCloudProvider,
      onCreateSandbox = viewModel::createProjectSandbox,
      onControlSandbox = viewModel::controlProjectSandbox,
      onSyncFiles = viewModel::syncFilesToSandbox,
      onProbeSdks = viewModel::probeSandboxSdks,
      onExposePort = viewModel::exposeSandboxPort,
      onDismiss = { showRuntimeSheet = false },
    )
  }

  if (showGitHubActionsSheet) {
    val ghConnected = cloudProviders.any { it.providerId == "github_actions" && it.connected }
    GitHubActionsSheet(
      project = project,
      cloudState = state.cloudState,
      isGitHubConnected = ghConnected,
      onOpenGlobalProviders = onOpenCloudProviders,
      onLoadRepos = viewModel::loadGitHubRepositories,
      onBindRepo = viewModel::bindGitHubRepository,
      onRefreshState = viewModel::refreshGitHubActionsState,
      onCommitWorkflow = viewModel::commitGitHubWorkflowTemplate,
      onTriggerWorkflow = viewModel::triggerGitHubWorkflow,
      onInspectRun = viewModel::inspectGitHubRun,
      onControlRun = viewModel::controlGitHubRun,
      onDownloadArtifact = viewModel::downloadGitHubArtifact,
      onDismiss = { showGitHubActionsSheet = false },
    )
  }

  if (showInspectorSheet) {
    UiInspectorSheet(
      nodes = state.uiStructureNodes,
      onJumpToNode = { node ->
        if (node.fileId != state.activeFileId) {
          viewModel.openFile(node.fileId)
        }
        viewModel.jumpToLine(node.line, 1)
      },
      onDismiss = { showInspectorSheet = false },
    )
  }

  if (showGitSheet) {
    val ghConnected = cloudProviders.any { it.providerId == "github_actions" && it.connected }
    GitManagerSheet(
      project = project,
      files = files,
      cloudState = state.cloudState,
      isGitHubConnected = ghConnected,
      onOpenConnectGitHub = onOpenCloudProviders,
      onLoadRepos = viewModel::loadGitHubRepositories,
      onBindRepo = viewModel::bindGitHubRepository,
      onCreateRepo = viewModel::createAndBindGitHubRepo,
      onSwitchBranch = viewModel::switchGitBranch,
      onCreateBranch = viewModel::createGitBranch,
      onRenameBranch = viewModel::renameGitBranch,
      onCommitAndPush = viewModel::commitAndPushToGitHub,
      onPullRepo = viewModel::pullFromGitHub,
      onLoadCommits = viewModel::loadGitCommits,
      onCompareRefs = viewModel::compareGitRefs,
      onLoadPullRequests = viewModel::loadGitPullRequests,
      onInspectPullRequest = viewModel::inspectPullRequest,
      onReviewPullRequest = viewModel::reviewPullRequest,
      onLoadCommunityProjects = viewModel::loadOwnedCommunityProjects,
      onLinkCommunityProject = viewModel::linkRepositoryToCommunityProject,
      onDismiss = { showGitSheet = false },
    )
  }

  if (showDiffSheet) {
    DiffViewerSheet(
      fileName = activeFile?.name,
      diffLines = state.diffLines,
      onSaveNow = viewModel::saveCurrentFile,
      onRevert = viewModel::revertUnsavedChanges,
      onDismiss = { showDiffSheet = false },
    )
  }

  if (showDevToolsSheet) {
    val suggestedTestCmd = remember(files, project?.detectedFramework) {
      com.example.feature.ide.tools.IdeTestAndProfilerEngine.suggestDefaultTestCommand(
        files,
        project?.detectedFramework,
      )
    }
    DeveloperToolsHubSheet(
      projectId = project?.id.orEmpty(),
      activeLanguageId = activeLang.id,
      suggestedTestCommand = suggestedTestCmd,
      state = devToolsState,
      savedApiRequests = savedApiRequests,
      customSnippets = customSnippets,
      sshProfiles = sshProfiles,
      runLogs = runLogs,
      vault = viewModel.credentialsVault,
      onSaveApiRequest = viewModel::saveApiRequest,
      onDeleteApiRequest = viewModel::deleteApiRequest,
      onExecuteApiRequest = viewModel::executeApiRequest,
      onDiscoverDatabases = viewModel::discoverWorkspaceDatabases,
      onSelectDatabase = viewModel::selectSqliteDatabase,
      onSelectTable = viewModel::selectSqliteTable,
      onRunSqlQuery = viewModel::runSqliteQuery,
      onInsertSnippet = viewModel::insertSnippetAtCursor,
      onSaveCustomSnippet = viewModel::saveCustomSnippet,
      onDeleteCustomSnippet = viewModel::deleteCustomSnippet,
      onRefreshProfiler = viewModel::refreshCodeProfiler,
      onRunTests = viewModel::runProjectTestSuite,
      onSaveSshProfile = viewModel::saveSshProfile,
      onDeleteSshProfile = viewModel::deleteSshProfile,
      onProbeSshProfile = viewModel::probeSshProfile,
      onDeploySshInSandbox = viewModel::runSshDeployInSandbox,
      onDismiss = { showDevToolsSheet = false },
    )
  }
}
