package com.example.feature.ide.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.feature.assistant.AssistantMode
import com.example.feature.ide.IdeAiMessage
import com.example.feature.ide.IdeBottomTab
import com.example.feature.ide.ProjectSearchHit
import com.example.feature.ide.engine.CodeDiagnostic
import com.example.feature.ide.engine.DiagnosticSeverity
import com.example.feature.ide.engine.PreviewModeKind
import com.example.feature.ide.engine.QuickFixAction
import com.example.feature.ide.engine.SymbolReference
import com.example.feature.ide.execution.WebPreviewBuilder
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

enum class ConsoleDockPreset(val label: String, val heightDp: Int) {
  COMPACT("210", 210),
  MEDIUM("280", 280),
  TALL("400", 400);

  fun next(): ConsoleDockPreset = when (this) {
    COMPACT -> MEDIUM
    MEDIUM -> TALL
    TALL -> COMPACT
  }
}

@Composable
fun IdeBottomDockPanel(
  activeTab: IdeBottomTab,
  diagnostics: List<CodeDiagnostic>,
  runLogs: List<WorkspaceRunLogEntity>,
  running: Boolean,
  activeProviderName: String = "Cloud Sandbox",
  detectedFramework: String? = null,
  stdinDraft: String,
  commandInputDraft: String,
  projectSearchQuery: String,
  projectSearchHits: List<ProjectSearchHit>,
  referencesTarget: String?,
  referencesList: List<SymbolReference>,
  aiMessages: List<IdeAiMessage>,
  aiStreamingText: String,
  aiBusy: Boolean,
  onSelectTab: (IdeBottomTab) -> Unit,
  onCollapseDock: () -> Unit,
  onJumpToLine: (Int, Int) -> Unit,
  onApplyQuickFix: (QuickFixAction) -> Unit,
  onFixWithAi: (CodeDiagnostic) -> Unit,
  onUpdateStdin: (String) -> Unit,
  onUpdateCommandInput: (String) -> Unit,
  onRunCommand: (String) -> Unit,
  onCancelCommand: () -> Unit,
  onClearLogs: () -> Unit,
  onSearchProject: (String) -> Unit,
  onJumpToSearchHit: (ProjectSearchHit) -> Unit,
  onJumpToReference: (SymbolReference) -> Unit,
  onAskAi: (String, AssistantMode) -> Unit,
  onApplyAiCode: (String) -> Unit,
  onCreateFileFromAi: (String, String) -> Unit,
  dockPreset: ConsoleDockPreset = ConsoleDockPreset.MEDIUM,
  onCycleDockPreset: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(colors.colorSurface),
  ) {
    HorizontalDivider(color = colors.colorDivider)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TabRow(
        selectedTabIndex = IdeBottomTab.entries.indexOf(activeTab).coerceAtLeast(0),
        containerColor = colors.colorSurface,
        contentColor = colors.colorAccent,
        modifier = Modifier.weight(1f),
      ) {
        IdeBottomTab.entries.forEach { tab ->
          val badge = when (tab) {
            IdeBottomTab.PROBLEMS -> if (diagnostics.isNotEmpty()) " (${diagnostics.size})" else ""
            IdeBottomTab.CONSOLE -> if (runLogs.isNotEmpty()) " (${runLogs.size})" else ""
            else -> ""
          }
          Tab(
            selected = activeTab == tab,
            onClick = { onSelectTab(tab) },
            text = {
              Text(
                text = "${tab.label}$badge",
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("ide_dock_tab_${tab.name.lowercase()}"),
          )
        }
      }
      TextButton(
        onClick = onCycleDockPreset,
        modifier = Modifier.height(36.dp).testTag("ide_dock_resize_btn"),
      ) {
        Text("${dockPreset.label}dp", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
      }
      IconButton(
        onClick = onCollapseDock,
        modifier = Modifier.size(40.dp).testTag("ide_collapse_dock_btn"),
      ) {
        Icon(LucideIcons.ChevronDown, contentDescription = "Collapse Panel", tint = colors.colorTextSecondary)
      }
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .background(colors.colorBackground),
    ) {
      when (activeTab) {
        IdeBottomTab.PROBLEMS -> ProblemsPanel(
          diagnostics = diagnostics,
          onJump = onJumpToLine,
          onQuickFix = onApplyQuickFix,
          onFixWithAi = onFixWithAi,
        )
        IdeBottomTab.CONSOLE -> ConsolePanel(
          runLogs = runLogs,
          running = running,
          activeProviderName = activeProviderName,
          detectedFramework = detectedFramework,
          stdinDraft = stdinDraft,
          commandInputDraft = commandInputDraft,
          onUpdateStdin = onUpdateStdin,
          onUpdateCommandInput = onUpdateCommandInput,
          onRunCommand = onRunCommand,
          onCancelCommand = onCancelCommand,
          onClear = onClearLogs,
        )
        IdeBottomTab.SEARCH -> ProjectSearchAndRefsPanel(
          query = projectSearchQuery,
          hits = projectSearchHits,
          referencesTarget = referencesTarget,
          referencesList = referencesList,
          onSearch = onSearchProject,
          onJumpHit = onJumpToSearchHit,
          onJumpRef = onJumpToReference,
        )
        IdeBottomTab.AI -> IdeAiPanel(
          messages = aiMessages,
          streamingText = aiStreamingText,
          busy = aiBusy,
          onAsk = onAskAi,
          onApplyCode = onApplyAiCode,
          onCreateFile = onCreateFileFromAi,
        )
      }
    }
  }
}

@Composable
private fun ProblemsPanel(
  diagnostics: List<CodeDiagnostic>,
  onJump: (Int, Int) -> Unit,
  onQuickFix: (QuickFixAction) -> Unit,
  onFixWithAi: (CodeDiagnostic) -> Unit,
) {
  val colors = DevSphereTheme.colors
  if (diagnostics.isEmpty()) {
    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(LucideIcons.CheckCircle2, contentDescription = null, tint = colors.colorSuccess)
        Text("No syntax or structural issues detected in active file.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
      }
    }
    return
  }

  LazyColumn(
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    items(diagnostics) { diag ->
      val tint = when (diag.severity) {
        DiagnosticSeverity.ERROR -> colors.colorError
        DiagnosticSeverity.WARNING -> colors.colorWarning
        DiagnosticSeverity.INFO -> colors.colorAccent
      }
      DevSphereCard(onClick = { onJump(diag.line, diag.column) }) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (diag.severity == DiagnosticSeverity.ERROR) LucideIcons.AlertCircle else LucideIcons.AlertTriangle,
              contentDescription = diag.severity.name,
              tint = tint,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Ln ${diag.line}:${diag.column} · ${diag.code}",
              style = MaterialTheme.typography.labelMedium,
              color = tint,
              modifier = Modifier.weight(1f),
            )
          }
          Text(diag.message, style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            diag.quickFix?.let { fix ->
              TextButton(onClick = { onQuickFix(fix) }) {
                Text("Quick Fix: ${fix.label}")
              }
            }
            TextButton(onClick = { onFixWithAi(diag) }) {
              Icon(LucideIcons.Sparkles, contentDescription = null, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Fix with AI")
            }
          }
        }
      }
    }
  }
}

private data class ConsoleSessionTab(
  val id: String,
  val label: String,
  val sinceMillis: Long,
)

@Composable
private fun ConsolePanel(
  runLogs: List<WorkspaceRunLogEntity>,
  running: Boolean,
  activeProviderName: String,
  detectedFramework: String?,
  stdinDraft: String,
  commandInputDraft: String,
  onUpdateStdin: (String) -> Unit,
  onUpdateCommandInput: (String) -> Unit,
  onRunCommand: (String) -> Unit,
  onCancelCommand: () -> Unit,
  onClear: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var showStdin by remember { mutableStateOf(false) }
  var sessions by remember { mutableStateOf(listOf(ConsoleSessionTab("s1", "Session 1", 0L))) }
  var activeSessionId by remember { mutableStateOf("s1") }
  var sessionCounter by remember { mutableStateOf(1) }

  val activeSession = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.first()
  val sessionLogs = remember(runLogs, activeSession) {
    if (activeSession.id == "s1") runLogs else runLogs.filter { it.createdAtMillis >= activeSession.sinceMillis }
  }
  val historyCommands = remember(runLogs) {
    runLogs.map { it.command.trim() }.filter { it.isNotBlank() }.distinct().take(8)
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      sessions.forEach { sess ->
        DevSphereChip(
          label = if (sessions.size > 1 && sess.id != "s1") "${sess.label} ×" else sess.label,
          selected = sess.id == activeSession.id,
          onClick = {
            if (sess.id == activeSession.id && sessions.size > 1 && sess.id != "s1") {
              val remaining = sessions.filterNot { it.id == sess.id }
              sessions = remaining
              activeSessionId = remaining.last().id
            } else {
              activeSessionId = sess.id
            }
          },
          modifier = Modifier.testTag("ide_console_session_${sess.id}"),
        )
      }
      DevSphereChip(
        label = "+ Session",
        selected = false,
        onClick = {
          sessionCounter += 1
          val created = ConsoleSessionTab(
            id = "s$sessionCounter",
            label = "Session $sessionCounter",
            sinceMillis = System.currentTimeMillis(),
          )
          sessions = sessions + created
          activeSessionId = created.id
        },
        modifier = Modifier.testTag("ide_console_new_session_btn"),
      )
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        color = colors.colorAccentContainer,
        shape = RoundedCornerShape(8.dp),
      ) {
        Text(
          text = activeProviderName,
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorAccent,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
      OutlinedTextField(
        value = commandInputDraft,
        onValueChange = onUpdateCommandInput,
        placeholder = { Text("Run command ($activeProviderName)...") },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .weight(1f)
          .testTag("ide_console_command_input"),
      )
      if (running) {
        IconButton(
          onClick = onCancelCommand,
          modifier = Modifier.size(44.dp).testTag("ide_console_cancel_btn"),
        ) {
          Icon(Icons.Rounded.Stop, contentDescription = "Cancel Command", tint = colors.colorError)
        }
      } else {
        IconButton(
          onClick = { onRunCommand(commandInputDraft) },
          enabled = commandInputDraft.isNotBlank(),
          modifier = Modifier.size(44.dp).testTag("ide_console_run_cmd_btn"),
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = "Execute Command", tint = colors.colorSuccess)
        }
      }
      IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) {
        Icon(LucideIcons.Eraser, contentDescription = "Clear Console", tint = colors.colorTextSecondary)
      }
    }

    val presetCommands = remember(detectedFramework) {
      val fw = detectedFramework.orEmpty()
      buildList {
        add("help")
        add("ls")
        add("env")
        when {
          fw.contains("Next.js", true) -> {
            add("node -v")
            add("npm install")
            add("npm run build")
            add("npx next info")
          }
          fw.contains("React", true) || fw.contains("Vite", true) -> {
            add("npm install")
            add("npm run build")
            add("npm test")
          }
          fw.contains("Flutter", true) -> {
            add("flutter doctor")
            add("flutter pub get")
            add("flutter analyze")
            add("flutter test")
            add("flutter build apk --debug")
          }
          fw.contains("Compose", true) || fw.contains("Android", true) || fw.contains("Kotlin", true) -> {
            add("gradle :app:testDebugUnitTest")
            add("gradle :app:assembleDebug")
          }
          else -> {
            add("flutter doctor")
            add("node -v")
            add("npm test")
            add("gradle :app:assembleDebug")
          }
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DevSphereChip(
        label = if (showStdin) "Hide stdin" else "stdin",
        selected = showStdin,
        onClick = { showStdin = !showStdin },
      )
      presetCommands.forEach { preset ->
        DevSphereChip(
          label = preset,
          selected = false,
          onClick = { onRunCommand(preset) },
        )
      }
      historyCommands.forEach { past ->
        if (past !in presetCommands) {
          DevSphereChip(
            label = "↺ $past",
            selected = false,
            onClick = { onUpdateCommandInput(past) },
          )
        }
      }
    }

    if (showStdin) {
      OutlinedTextField(
        value = stdinDraft,
        onValueChange = onUpdateStdin,
        placeholder = { Text("Standard input passed when running the active file") },
        singleLine = true,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
      )
    }

    if (sessionLogs.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(
          text = "Tap Play to run the active file or enter shell/SDK commands above (Cloud Runner required for Flutter, Node.js & Gradle).",
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
        )
      }
    } else {
      SelectionContainer {
        LazyColumn(
          contentPadding = PaddingValues(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(sessionLogs, key = { it.id }) { log ->
            val ok = log.exitCode == 0
            DevSphereCard {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = "$ ${log.command}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = colors.colorAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "${log.executionMode} · ${log.durationMs}ms · exit ${log.exitCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (ok) colors.colorSuccess else colors.colorError,
                  )
                }
                if (log.stdout.isNotBlank()) {
                  Text(
                    text = log.stdout,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = colors.colorTextPrimary,
                  )
                }
                if (log.stderr.isNotBlank()) {
                  Text(
                    text = log.stderr,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = colors.colorError,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

private enum class PreviewViewportPreset(val label: String, val widthDp: Int?, val heightDp: Int?) {
  FULL("Full", null, null),
  MOBILE("390dp Mobile", 390, 740),
  TABLET("768dp Tablet", 768, 960),
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun IdeWebPreviewPane(
  html: String,
  revision: Int,
  files: List<WorkspaceFileEntity>,
  activeFileName: String?,
  previewModeKind: PreviewModeKind,
  cloudPreviewUrl: String?,
  consoleLogsCount: Int,
  onRefresh: () -> Unit,
  onConsole: (String, String) -> Unit,
  onOpenConsole: () -> Unit,
  onClearCloudUrl: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var viewport by remember { mutableStateOf(PreviewViewportPreset.FULL) }
  var landscape by remember { mutableStateOf(false) }
  var fullscreen by remember { mutableStateOf(false) }

  val content: @Composable (Boolean) -> Unit = { isFs ->
    val colors = DevSphereTheme.colors
    Column(modifier = Modifier.fillMaxSize().background(colors.colorBackground)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.colorSurfaceElevated)
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          color = if (previewModeKind.isInteractive) colors.colorAccentContainer else colors.colorSurface,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = previewModeKind.badge,
            style = MaterialTheme.typography.labelSmall,
            color = if (previewModeKind.isInteractive) colors.colorSuccess else colors.colorWarning,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        Text(
          text = cloudPreviewUrl ?: (activeFileName?.let { "Preview · $it" } ?: previewModeKind.label),
          style = MaterialTheme.typography.labelMedium,
          color = colors.colorTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp).testTag("ide_preview_refresh_btn")) {
          Icon(LucideIcons.RefreshCw, contentDescription = "Reload Preview", tint = colors.colorTextPrimary, modifier = Modifier.size(16.dp))
        }
        IconButton(
          onClick = { fullscreen = !isFs },
          modifier = Modifier.size(36.dp).testTag("ide_preview_fullscreen_btn"),
        ) {
          Icon(
            imageVector = if (isFs) LucideIcons.X else LucideIcons.Maximize2,
            contentDescription = if (isFs) "Exit Fullscreen" else "Fullscreen Preview",
            tint = colors.colorTextPrimary,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.colorSurface)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        PreviewViewportPreset.entries.forEach { preset ->
          DevSphereChip(
            label = preset.label,
            selected = viewport == preset,
            onClick = { viewport = preset },
          )
        }
        if (viewport != PreviewViewportPreset.FULL) {
          DevSphereChip(
            label = if (landscape) "Landscape" else "Portrait",
            selected = landscape,
            onClick = { landscape = !landscape },
          )
        }
        if (!cloudPreviewUrl.isNullOrBlank()) {
          DevSphereChip(
            label = "Use Local Preview",
            selected = false,
            onClick = onClearCloudUrl,
          )
        }
        if (consoleLogsCount > 0) {
          DevSphereChip(
            label = "Console ($consoleLogsCount)",
            selected = false,
            onClick = onOpenConsole,
          )
        }
      }

      BoxWithConstraints(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .background(colors.colorBackground),
        contentAlignment = Alignment.TopCenter,
      ) {
        val targetW = if (landscape) viewport.heightDp else viewport.widthDp
        val sizeMod = if (targetW != null) {
          Modifier.widthIn(max = targetW.dp).fillMaxSize()
        } else {
          Modifier.fillMaxSize()
        }
        AndroidView(
          modifier = sizeMod.testTag("ide_web_preview"),
          factory = { ctx ->
            WebView(ctx).apply {
              layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
              settings.javaScriptEnabled = true
              settings.domStorageEnabled = true
              settings.allowFileAccess = false
              settings.allowContentAccess = false
              addJavascriptInterface(
                object {
                  @JavascriptInterface
                  fun onConsole(level: String, message: String) {
                    post { onConsole(level, message) }
                  }
                },
                "DevSpherePreview",
              )
              webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): WebResourceResponse? {
                  val url = request?.url?.toString() ?: return null
                  if (!url.startsWith(WebPreviewBuilder.PREVIEW_ORIGIN)) return null
                  val resolved = WebPreviewBuilder.resolveVirtualAsset(url, files) ?: return null
                  return WebResourceResponse(resolved.first, "UTF-8", resolved.second)
                }
              }
            }
          },
          update = { webView ->
            if (!cloudPreviewUrl.isNullOrBlank()) {
              val remoteKey = "url::$revision::$cloudPreviewUrl"
              if (webView.tag != remoteKey) {
                webView.tag = remoteKey
                webView.loadUrl(cloudPreviewUrl)
              }
            } else {
              val tagKey = "$revision::${html.hashCode()}"
              if (webView.tag != tagKey) {
                webView.tag = tagKey
                webView.loadDataWithBaseURL(WebPreviewBuilder.PREVIEW_ORIGIN, html, "text/html", "UTF-8", null)
              }
            }
          },
        )
      }
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    content(false)
  }

  if (fullscreen) {
    Dialog(
      onDismissRequest = { fullscreen = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Surface(modifier = Modifier.fillMaxSize(), color = DevSphereTheme.colors.colorBackground) {
        content(true)
      }
    }
  }
}

@Composable
private fun ProjectSearchAndRefsPanel(
  query: String,
  hits: List<ProjectSearchHit>,
  referencesTarget: String?,
  referencesList: List<SymbolReference>,
  onSearch: (String) -> Unit,
  onJumpHit: (ProjectSearchHit) -> Unit,
  onJumpRef: (SymbolReference) -> Unit,
) {
  val colors = DevSphereTheme.colors
  Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(
      value = query,
      onValueChange = onSearch,
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      placeholder = { Text("Search across all project files...") },
      leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("ide_project_search_input"),
    )

    if (!referencesTarget.isNullOrBlank()) {
      Text(
        text = "References to '$referencesTarget' (${referencesList.size})",
        style = MaterialTheme.typography.labelLarge,
        color = colors.colorAccent,
      )
      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
        items(referencesList) { ref ->
          DevSphereCard(onClick = { onJumpRef(ref) }) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("${ref.filePath}:${ref.line}:${ref.column}", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
              Text(ref.linePreview, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
        if (query.isNotBlank() && hits.isEmpty()) {
          item {
            Text("No matches found for '$query'.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
          }
        }
        items(hits) { hit ->
          DevSphereCard(onClick = { onJumpHit(hit) }) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("${hit.filePath}:${hit.line}", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
              Text(hit.preview, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun IdeAiPanel(
  messages: List<IdeAiMessage>,
  streamingText: String,
  busy: Boolean,
  onAsk: (String, AssistantMode) -> Unit,
  onApplyCode: (String) -> Unit,
  onCreateFile: (String, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var prompt by remember { mutableStateOf("") }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      DevSphereChip(label = "Explain File", onClick = { onAsk("Explain this file clearly and point out key logic.", AssistantMode.EXPLAIN) })
      DevSphereChip(label = "Fix Errors", onClick = { onAsk("Fix the bugs and diagnostics in the active file and return complete corrected code.", AssistantMode.DEBUG) })
      DevSphereChip(label = "Refactor", onClick = { onAsk("Refactor this file for clarity, edge-case handling, and clean structure.", AssistantMode.REVIEW) })
      DevSphereChip(label = "Add Tests", onClick = { onAsk("Write unit tests covering this file's behavior.", AssistantMode.CODE) })
    }

    LazyColumn(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.weight(1f),
    ) {
      if (messages.isEmpty() && streamingText.isBlank()) {
        item {
          Text(
            text = "Ask DevSphere AI with your active file and diagnostics automatically attached.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
            modifier = Modifier.padding(8.dp),
          )
        }
      }
      items(messages, key = { it.id }) { msg ->
        DevSphereCard {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = if (msg.isUser) "You" else "DevSphere AI",
              style = MaterialTheme.typography.labelSmall,
              color = if (msg.isUser) colors.colorAccent else if (msg.isError) colors.colorError else colors.colorSuccess,
            )
            Text(
              text = msg.text,
              style = MaterialTheme.typography.bodySmall,
              color = if (msg.isError) colors.colorError else colors.colorTextPrimary,
            )
            msg.codeBlocks.forEachIndexed { idx, block ->
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onApplyCode(block.code) }) {
                  Text("Apply Snippet ${idx + 1} to Active File")
                }
                TextButton(
                  onClick = {
                    val ext = block.languageHint.lowercase().ifBlank { "txt" }
                    onCreateFile("ai_generated_${idx + 1}.$ext", block.code)
                  },
                ) {
                  Text("Save as New File")
                }
              }
            }
          }
        }
      }
      if (streamingText.isNotBlank()) {
        item {
          DevSphereCard {
            Column(modifier = Modifier.padding(12.dp)) {
              Text("DevSphere AI · streaming...", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
              Spacer(modifier = Modifier.height(4.dp))
              Text(streamingText, style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(colors.colorSurface)
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = prompt,
        onValueChange = { prompt = it },
        placeholder = { Text("Ask AI to edit, explain, or debug...") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .weight(1f)
          .testTag("ide_ai_prompt_input"),
      )
      IconButton(
        enabled = prompt.isNotBlank() && !busy,
        onClick = {
          val p = prompt
          prompt = ""
          onAsk(p, AssistantMode.CODE)
        },
        modifier = Modifier.size(48.dp).testTag("ide_ai_send_btn"),
      ) {
        if (busy) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.colorAccent)
        } else {
          Icon(LucideIcons.Send, contentDescription = "Send AI prompt", tint = colors.colorAccent)
        }
      }
    }
  }
}
