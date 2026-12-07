package com.example.feature.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.IdeApiRequestEntity
import com.example.core.database.IdeCodeSnippetEntity
import com.example.core.database.IdeSshProfileEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.DevToolsUiState
import com.example.feature.ide.tools.IdeCodeSnippetsCatalog
import com.example.feature.ide.tools.IdeStructuredLogHelper
import com.example.feature.ide.tools.LogSeverityFilter
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import java.util.UUID

private enum class DevToolsHubTab(val label: String) {
  API("API Studio"),
  SQLITE("SQLite DB"),
  SNIPPETS("Snippets"),
  TESTS_PROFILER("Tests & Profiler"),
  LOGS("Logs"),
  SSH("SSH Deploy"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperToolsHubSheet(
  projectId: String,
  activeLanguageId: String,
  suggestedTestCommand: String,
  state: DevToolsUiState,
  savedApiRequests: List<IdeApiRequestEntity>,
  customSnippets: List<IdeCodeSnippetEntity>,
  sshProfiles: List<IdeSshProfileEntity>,
  runLogs: List<WorkspaceRunLogEntity>,
  vault: CloudCredentialsVault,
  onSaveApiRequest: (IdeApiRequestEntity, String?) -> Unit,
  onDeleteApiRequest: (String) -> Unit,
  onExecuteApiRequest: (IdeApiRequestEntity, String?) -> Unit,
  onDiscoverDatabases: () -> Unit,
  onSelectDatabase: (File) -> Unit,
  onSelectTable: (File, String) -> Unit,
  onRunSqlQuery: (File, String) -> Unit,
  onInsertSnippet: (String) -> Unit,
  onSaveCustomSnippet: (IdeCodeSnippetEntity) -> Unit,
  onDeleteCustomSnippet: (String) -> Unit,
  onRefreshProfiler: () -> Unit,
  onRunTests: (String) -> Unit,
  onSaveSshProfile: (IdeSshProfileEntity, String?) -> Unit,
  onDeleteSshProfile: (String) -> Unit,
  onProbeSshProfile: (IdeSshProfileEntity) -> Unit,
  onDeploySshInSandbox: (IdeSshProfileEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var selectedTab by remember { mutableStateOf(DevToolsHubTab.API) }

  LaunchedEffect(selectedTab) {
    when (selectedTab) {
      DevToolsHubTab.SQLITE -> if (state.sqliteDatabases.isEmpty()) onDiscoverDatabases()
      DevToolsHubTab.TESTS_PROFILER -> onRefreshProfiler()
      else -> Unit
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 660.dp)
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("IDE Developer Tools", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
        IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(LucideIcons.X, contentDescription = "Close Developer Tools", tint = colors.colorTextSecondary)
        }
      }

      ScrollableTabRow(
        selectedTabIndex = DevToolsHubTab.entries.indexOf(selectedTab),
        containerColor = colors.colorSurface,
        contentColor = colors.colorAccent,
        edgePadding = 0.dp,
      ) {
        DevToolsHubTab.entries.forEach { tab ->
          Tab(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            text = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("devtools_tab_${tab.name.lowercase()}"),
          )
        }
      }

      when (selectedTab) {
        DevToolsHubTab.API -> ApiStudioTabContent(
          projectId = projectId,
          state = state,
          savedRequests = savedApiRequests,
          onSave = onSaveApiRequest,
          onDelete = onDeleteApiRequest,
          onSend = onExecuteApiRequest,
        )
        DevToolsHubTab.SQLITE -> SqliteExplorerTabContent(
          state = state,
          onDiscover = onDiscoverDatabases,
          onSelectDb = onSelectDatabase,
          onSelectTable = onSelectTable,
          onRunSql = onRunSqlQuery,
        )
        DevToolsHubTab.SNIPPETS -> SnippetsLibraryTabContent(
          activeLanguageId = activeLanguageId,
          customSnippets = customSnippets,
          onInsert = { code ->
            onInsertSnippet(code)
            onDismiss()
          },
          onSaveCustom = onSaveCustomSnippet,
          onDeleteCustom = onDeleteCustomSnippet,
        )
        DevToolsHubTab.TESTS_PROFILER -> TestsAndProfilerTabContent(
          suggestedTestCommand = suggestedTestCommand,
          state = state,
          onRunTests = onRunTests,
          onRefreshProfiler = onRefreshProfiler,
        )
        DevToolsHubTab.LOGS -> StructuredLogsTabContent(runLogs = runLogs, vault = vault)
        DevToolsHubTab.SSH -> SshDeploymentTabContent(
          projectId = projectId,
          state = state,
          profiles = sshProfiles,
          onSave = onSaveSshProfile,
          onDelete = onDeleteSshProfile,
          onProbe = onProbeSshProfile,
          onDeploy = { prof ->
            onDeploySshInSandbox(prof)
            onDismiss()
          },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApiStudioTabContent(
  projectId: String,
  state: DevToolsUiState,
  savedRequests: List<IdeApiRequestEntity>,
  onSave: (IdeApiRequestEntity, String?) -> Unit,
  onDelete: (String) -> Unit,
  onSend: (IdeApiRequestEntity, String?) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var editingId by remember { mutableStateOf(UUID.randomUUID().toString()) }
  var name by remember { mutableStateOf("Health Check") }
  var method by remember { mutableStateOf("GET") }
  var url by remember { mutableStateOf("https://httpbin.org/get") }
  var headersJson by remember { mutableStateOf("{\"Accept\":\"application/json\"}") }
  var authType by remember { mutableStateOf("none") }
  var secretDraft by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }

  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    if (savedRequests.isNotEmpty()) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          savedRequests.forEach { req ->
            DevSphereChip(
              label = "${req.method} ${req.name}",
              selected = editingId == req.id,
              onClick = {
                editingId = req.id
                name = req.name
                method = req.method
                url = req.url
                headersJson = req.headersJson
                authType = req.authType
                body = req.body
                secretDraft = ""
              },
            )
          }
        }
      }
    }
    item {
      DevSphereCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("GET", "POST", "PUT", "PATCH", "DELETE").forEach { m ->
              DevSphereChip(label = m, selected = method == m, onClick = { method = m })
            }
          }
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Request Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL (supports {{ENV_VAR}})") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("devtools_api_url_input"))
          OutlinedTextField(value = headersJson, onValueChange = { headersJson = it }, label = { Text("Headers JSON") }, modifier = Modifier.fillMaxWidth())
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("none", "bearer", "api_key", "basic").forEach { a ->
              DevSphereChip(label = "Auth: $a", selected = authType == a, onClick = { authType = a })
            }
          }
          if (authType != "none") {
            OutlinedTextField(
              value = secretDraft,
              onValueChange = { secretDraft = it },
              label = { Text("Token / Credential (stored in encrypted vault)") },
              visualTransformation = PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          if (method != "GET") {
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Request Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                onSave(
                  IdeApiRequestEntity(editingId, projectId, "", name.ifBlank { url.take(24) }, method, url, headersJson, body, authType),
                  secretDraft.takeIf { it.isNotBlank() },
                )
              },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) { Text("Save") }
            if (savedRequests.any { it.id == editingId }) {
              OutlinedButton(
                onClick = {
                  onDelete(editingId)
                  editingId = UUID.randomUUID().toString()
                },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) { Text("Delete") }
            }
            PrimaryActionButton(
              text = if (state.apiBusy) "Sending…" else "Send",
              enabled = !state.apiBusy && url.isNotBlank(),
              onClick = {
                onSend(
                  IdeApiRequestEntity(editingId, projectId, "", name, method, url, headersJson, body, authType),
                  secretDraft.takeIf { it.isNotBlank() },
                )
              },
              modifier = Modifier.weight(1f).testTag("devtools_api_send_btn"),
            )
          }
        }
      }
    }
    state.apiResult?.let { res ->
      item {
        DevSphereCard {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val statusColor = if (res.ok) colors.colorSuccess else colors.colorError
            Text(
              text = "${if (res.statusCode > 0) "HTTP ${res.statusCode}" else "ERR"} ${res.statusMessage} · ${res.latencyMs}ms · ${res.responseSizeBytes} B",
              style = MaterialTheme.typography.titleSmall,
              color = statusColor,
            )
            res.errorMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.colorError) }
            if (res.responseBody.isNotBlank()) {
              SelectionContainer {
                Text(
                  text = res.responseBody.take(5000),
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = colors.colorTextPrimary,
                  modifier = Modifier.fillMaxWidth().background(colors.colorBackground, RoundedCornerShape(8.dp)).padding(8.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SqliteExplorerTabContent(
  state: DevToolsUiState,
  onDiscover: () -> Unit,
  onSelectDb: (File) -> Unit,
  onSelectTable: (File, String) -> Unit,
  onRunSql: (File, String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var sqlDraft by remember { mutableStateOf("SELECT name, type FROM sqlite_master ORDER BY name;") }
  val selectedDb = state.sqliteDatabases.firstOrNull { it.absolutePath == state.selectedDbPath }

  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onDiscover, enabled = !state.sqliteBusy, modifier = Modifier.minimumInteractiveComponentSize()) {
          Text("Discover DBs (${state.sqliteDatabases.size})")
        }
        if (state.sqliteBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
      }
    }
    if (state.sqliteDatabases.isNotEmpty()) {
      item {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          state.sqliteDatabases.forEach { file ->
            DevSphereChip(label = file.name, selected = file.absolutePath == state.selectedDbPath, onClick = { onSelectDb(file) })
          }
        }
      }
    }
    if (selectedDb != null && state.sqliteTables.isNotEmpty()) {
      item {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          state.sqliteTables.forEach { table ->
            DevSphereChip(
              label = table,
              selected = table == state.selectedTableName,
              onClick = {
                onSelectTable(selectedDb, table)
                sqlDraft = "SELECT * FROM \"$table\" LIMIT 50;"
              },
            )
          }
        }
      }
    }
    if (state.sqliteColumns.isNotEmpty()) {
      item {
        Text(
          text = "Schema (${state.selectedTableName}): " + state.sqliteColumns.joinToString(", ") { "${it.name}:${it.type.ifBlank { "ANY" }}" },
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
          color = colors.colorAccent,
        )
      }
    }
    item {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
          value = sqlDraft,
          onValueChange = { sqlDraft = it },
          label = { Text("Read-only SQL (SELECT / PRAGMA / WITH / EXPLAIN)") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        PrimaryActionButton(
          text = "Execute SQL",
          enabled = selectedDb != null && !state.sqliteBusy,
          onClick = { if (selectedDb != null) onRunSql(selectedDb, sqlDraft) },
          modifier = Modifier.fillMaxWidth().testTag("devtools_sql_run_btn"),
        )
      }
    }
    state.sqliteError?.let { err ->
      item { Text(err, style = MaterialTheme.typography.bodySmall, color = colors.colorError) }
    }
    state.sqliteQueryResult?.let { qr ->
      item {
        DevSphereCard {
          Column(modifier = Modifier.padding(10.dp).horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = qr.columns.joinToString(" | "),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = colors.colorAccent,
            )
            HorizontalDivider(color = colors.colorDivider)
            qr.rows.forEach { row ->
              Text(
                text = row.joinToString(" | "),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = colors.colorTextPrimary,
              )
            }
            if (qr.truncated) {
              Text("Showing first ${qr.rows.size} rows.", style = MaterialTheme.typography.labelSmall, color = colors.colorWarning)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SnippetsLibraryTabContent(
  activeLanguageId: String,
  customSnippets: List<IdeCodeSnippetEntity>,
  onInsert: (String) -> Unit,
  onSaveCustom: (IdeCodeSnippetEntity) -> Unit,
  onDeleteCustom: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var title by remember { mutableStateOf("") }
  var code by remember { mutableStateOf("") }
  val allSnippets = remember(customSnippets) { customSnippets + IdeCodeSnippetsCatalog.builtInSnippets }

  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    item {
      DevSphereCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Create Custom Snippet ($activeLanguageId)", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Snippet Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, minLines = 3, modifier = Modifier.fillMaxWidth())
          OutlinedButton(
            enabled = title.isNotBlank() && code.isNotBlank(),
            onClick = {
              onSaveCustom(
                IdeCodeSnippetEntity(
                  id = UUID.randomUUID().toString(),
                  accountId = "",
                  title = title.trim(),
                  languageId = activeLanguageId,
                  category = "Custom",
                  code = code,
                  isBuiltIn = false,
                ),
              )
              title = ""
              code = ""
            },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) { Text("Save Custom Snippet") }
        }
      }
    }
    items(allSnippets, key = { it.id }) { snip ->
      DevSphereCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(snip.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
              Text("${snip.category} · ${snip.languageId}", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
            }
            if (!snip.isBuiltIn) {
              TextButton(onClick = { onDeleteCustom(snip.id) }) { Text("Delete") }
            }
            TextButton(
              onClick = { onInsert(snip.code) },
              modifier = Modifier.testTag("devtools_snippet_insert_${snip.id}"),
            ) { Text("Insert") }
          }
          Text(
            text = snip.code.lines().take(5).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = colors.colorTextSecondary,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun TestsAndProfilerTabContent(
  suggestedTestCommand: String,
  state: DevToolsUiState,
  onRunTests: (String) -> Unit,
  onRefreshProfiler: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var cmdDraft by remember(suggestedTestCommand) { mutableStateOf(suggestedTestCommand) }

  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    item {
      DevSphereCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Test Runner", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          OutlinedTextField(value = cmdDraft, onValueChange = { cmdDraft = it }, label = { Text("Test Command") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          PrimaryActionButton(
            text = if (state.testRunning) "Running Tests…" else "Run Test Suite",
            enabled = !state.testRunning && cmdDraft.isNotBlank(),
            onClick = { onRunTests(cmdDraft) },
            modifier = Modifier.fillMaxWidth().testTag("devtools_run_tests_btn"),
          )
          state.lastTestSummary?.let { s ->
            Text(
              text = "${s.framework}: ${s.passed} passed · ${s.failed} failed · ${s.skipped} skipped",
              style = MaterialTheme.typography.labelLarge,
              color = if (s.failed == 0) colors.colorSuccess else colors.colorError,
            )
            Text(s.rawHeadline, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
          }
        }
      }
    }
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Static Complexity & Size Profiler", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        TextButton(onClick = onRefreshProfiler) { Text("Recalculate") }
      }
    }
    items(state.profilerMetrics, key = { it.path }) { metric ->
      DevSphereCard {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(metric.path, style = MaterialTheme.typography.labelMedium, color = colors.colorTextPrimary)
            Text(
              "${metric.codeLines} LOC · ${metric.branchPoints} branches · depth ${metric.maxNestingDepth} · ${metric.sizeBytes} B",
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorTextSecondary,
            )
          }
          Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(8.dp)) {
            Text(
              text = metric.complexityRating,
              style = MaterialTheme.typography.labelSmall,
              color = if (metric.complexityRating == "Clean") colors.colorSuccess else colors.colorWarning,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StructuredLogsTabContent(
  runLogs: List<WorkspaceRunLogEntity>,
  vault: CloudCredentialsVault,
) {
  val colors = DevSphereTheme.colors
  var filter by remember { mutableStateOf(LogSeverityFilter.ALL) }
  var query by remember { mutableStateOf("") }
  val filtered = remember(runLogs, filter, query) { IdeStructuredLogHelper.filter(runLogs, filter, query, vault) }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = { Text("Filter logs (secrets auto-redacted)...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      LogSeverityFilter.entries.forEach { sev ->
        DevSphereChip(label = sev.label, selected = filter == sev, onClick = { filter = sev })
      }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
      items(filtered, key = { it.id }) { log ->
        DevSphereCard {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("$ ${log.command} (exit ${log.exitCode})", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorAccent)
            if (log.stdout.isNotBlank()) Text(log.stdout.take(400), style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
            if (log.stderr.isNotBlank()) Text(log.stderr.take(400), style = MaterialTheme.typography.bodySmall, color = colors.colorError)
          }
        }
      }
    }
  }
}

@Composable
private fun SshDeploymentTabContent(
  projectId: String,
  state: DevToolsUiState,
  profiles: List<IdeSshProfileEntity>,
  onSave: (IdeSshProfileEntity, String?) -> Unit,
  onDelete: (String) -> Unit,
  onProbe: (IdeSshProfileEntity) -> Unit,
  onDeploy: (IdeSshProfileEntity) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var editId by remember { mutableStateOf(UUID.randomUUID().toString()) }
  var name by remember { mutableStateOf("Production Server") }
  var host by remember { mutableStateOf("") }
  var portText by remember { mutableStateOf("22") }
  var username by remember { mutableStateOf("deploy") }
  var remotePath by remember { mutableStateOf("/var/www/app") }
  var secretCred by remember { mutableStateOf("") }

  fun buildEntity() = IdeSshProfileEntity(
    id = editId,
    projectId = projectId,
    accountId = "",
    name = name.ifBlank { host },
    host = host.trim(),
    port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 22,
    username = username.trim().ifBlank { "deploy" },
    authMethod = "key",
    remoteDeployPath = remotePath.trim().ifBlank { "/var/www/app" },
  )

  LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    if (profiles.isNotEmpty()) {
      item {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          profiles.forEach { p ->
            DevSphereChip(
              label = "${p.name} (${p.host}:${p.port})",
              selected = editId == p.id,
              onClick = {
                editId = p.id
                name = p.name
                host = p.host
                portText = p.port.toString()
                username = p.username
                remotePath = p.remoteDeployPath
                secretCred = ""
              },
            )
          }
        }
      }
    }
    item {
      DevSphereCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Profile Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = portText, onValueChange = { portText = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(88.dp))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = remotePath, onValueChange = { remotePath = it }, label = { Text("Deploy Path") }, singleLine = true, modifier = Modifier.weight(1f))
          }
          OutlinedTextField(
            value = secretCred,
            onValueChange = { secretCred = it },
            label = { Text("Private Key / Passphrase (vault-only, optional)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              enabled = host.isNotBlank(),
              onClick = { onSave(buildEntity(), secretCred.takeIf { it.isNotBlank() }) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) { Text("Save Profile") }
            if (profiles.any { it.id == editId }) {
              OutlinedButton(onClick = { onDelete(editId); editId = UUID.randomUUID().toString() }) { Text("Delete") }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              enabled = host.isNotBlank() && !state.sshBusy,
              onClick = { onProbe(buildEntity()) },
              modifier = Modifier.weight(1f).testTag("devtools_ssh_probe_btn"),
            ) { Text(if (state.sshBusy) "Probing…" else "Test TCP Reachability") }
            PrimaryActionButton(
              text = "Deploy via Sandbox",
              enabled = host.isNotBlank(),
              onClick = { onDeploy(buildEntity()) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
    state.sshProbeResult?.let { probe ->
      item {
        Text(
          text = probe.message,
          style = MaterialTheme.typography.bodySmall,
          color = if (probe.reachable) colors.colorSuccess else colors.colorError,
        )
      }
    }
    state.sshDeployCommandPreview?.let { cmd ->
      item {
        SelectionContainer {
          Text(
            text = cmd,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = colors.colorTextSecondary,
            modifier = Modifier.fillMaxWidth().background(colors.colorBackground, RoundedCornerShape(8.dp)).padding(8.dp),
          )
        }
      }
    }
  }
}
