package com.example.feature.ide.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.feature.ide.CloudProvidersViewModel
import com.example.feature.ide.cloud.CloudAuthMode
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.CloudSandboxInfo
import com.example.feature.ide.cloud.DaytonaProviderClient
import com.example.feature.ide.cloud.E2BProviderClient
import com.example.feature.ide.cloud.SandboxLifecycleState
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.json.JSONObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudProvidersScreen(
  viewModel: CloudProvidersViewModel,
  onBack: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val configs by viewModel.providerConfigs.collectAsStateWithLifecycle()
  val prefs by viewModel.globalPreferences.collectAsStateWithLifecycle()
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  LaunchedEffect(state.bannerMessage) {
    state.bannerMessage?.let { msg ->
      onShowMessage(msg)
      viewModel.clearBanner()
    }
  }

  val cfgById = remember(configs) { configs.associateBy { it.providerId } }
  val context = androidx.compose.ui.platform.LocalContext.current

  Scaffold(
    containerColor = colors.colorBackground,
    topBar = {
      DevSphereTopBar(
        title = "Cloud Providers & CI/CD",
        onBackClick = onBack,
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      if (state.busyProviderId != null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.colorAccent)
      }

      LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
          .fillMaxSize()
          .navigationBarsPadding(),
      ) {
        item(key = "cloud_global_defaults") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Icon(LucideIcons.Network, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(18.dp))
                  Text("Global Cloud Development Defaults", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                }
                Text(
                  text = "Choose how workspaces connect and execute by default. Each project can also override its provider independently without migrating or losing files.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )

                Text("Default Execution Provider", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf(
                    CloudProviderId.DAYTONA.id to "Daytona Cloud",
                    CloudProviderId.E2B.id to "E2B Cloud",
                    CloudProviderId.CUSTOM_RUNNER.id to "Self-Hosted Runner",
                  ).forEach { (id, label) ->
                    DevSphereChip(
                      label = label,
                      selected = prefs.defaultCloudProvider == id,
                      onClick = { viewModel.updateGlobalCloudPrefs(defaultCloudProvider = id) },
                      modifier = Modifier.testTag("global_cloud_provider_$id"),
                    )
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Automatic Provider Selection", style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
                    Text(
                      text = "When enabled, new projects pick the first connected cloud sandbox provider automatically.",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorTextSecondary,
                    )
                  }
                  Switch(
                    checked = prefs.autoProviderSelection,
                    onCheckedChange = { viewModel.updateGlobalCloudPrefs(autoProviderSelection = it) },
                    modifier = Modifier.testTag("global_auto_provider_switch"),
                  )
                }

                Text("Default Build System", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  DevSphereChip(
                    label = "GitHub Actions CI/CD",
                    selected = prefs.defaultBuildProvider == "github_actions",
                    onClick = { viewModel.updateGlobalCloudPrefs(defaultBuildProvider = "github_actions") },
                  )
                  DevSphereChip(
                    label = "Active Cloud Runner",
                    selected = prefs.defaultBuildProvider == "cloud_runner",
                    onClick = { viewModel.updateGlobalCloudPrefs(defaultBuildProvider = "cloud_runner") },
                  )
                }

                Text("Idle Auto-Shutdown Limit", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf(15, 30, 60, 120).forEach { mins ->
                    DevSphereChip(
                      label = "${mins}m idle",
                      selected = prefs.idleShutdownMinutes == mins,
                      onClick = { viewModel.updateGlobalCloudPrefs(idleShutdownMinutes = mins) },
                    )
                  }
                }

                DevSphereCard {
                  Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(LucideIcons.Lock, contentDescription = null, tint = colors.colorSuccess, modifier = Modifier.size(16.dp))
                    Text(
                      text = "Personal API keys are encrypted on-device with Android Keystore AES-256-GCM and never written to Room, source files, or exported ZIPs.",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorTextSecondary,
                    )
                  }
                }
              }
            }
          }
        }

        // Daytona Card
        item(key = "provider_daytona") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CloudProviderCard(
              providerId = CloudProviderId.DAYTONA,
              subtitle = "Full Linux dev containers with persistent workspaces, start/stop/pause lifecycle, and Node 20+, Flutter & Android SDK images.",
              defaultBaseUrl = DaytonaProviderClient.DEFAULT_API_BASE,
              config = cfgById[CloudProviderId.DAYTONA.id],
              maskedKey = viewModel.maskedKeyHint(CloudProviderId.DAYTONA),
              busy = state.busyProviderId == CloudProviderId.DAYTONA.id,
              sandboxes = state.daytonaSandboxes,
              onConnect = { mode, base, key -> viewModel.connectProvider(CloudProviderId.DAYTONA, mode, base, key) },
              onDisconnect = { viewModel.disconnectProvider(CloudProviderId.DAYTONA) },
              onRefreshSandboxes = { viewModel.refreshSandboxes(CloudProviderId.DAYTONA) },
              onControlSandbox = { id, act -> viewModel.controlSandbox(CloudProviderId.DAYTONA, id, act) },
              modifier = Modifier.widthIn(max = 680.dp),
            )
          }
        }

        // E2B Card
        item(key = "provider_e2b") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CloudProviderCard(
              providerId = CloudProviderId.E2B,
              subtitle = "Sub-second Firecracker microVM sandboxes with live file sync, streaming process execution, pause/resume, and public port previews.",
              defaultBaseUrl = E2BProviderClient.DEFAULT_API_BASE,
              config = cfgById[CloudProviderId.E2B.id],
              maskedKey = viewModel.maskedKeyHint(CloudProviderId.E2B),
              busy = state.busyProviderId == CloudProviderId.E2B.id,
              sandboxes = state.e2bSandboxes,
              onConnect = { mode, base, key -> viewModel.connectProvider(CloudProviderId.E2B, mode, base, key) },
              onDisconnect = { viewModel.disconnectProvider(CloudProviderId.E2B) },
              onRefreshSandboxes = { viewModel.refreshSandboxes(CloudProviderId.E2B) },
              onControlSandbox = { id, act -> viewModel.controlSandbox(CloudProviderId.E2B, id, act) },
              modifier = Modifier.widthIn(max = 680.dp),
            )
          }
        }

        // GitHub OAuth & Actions Card
        item(key = "provider_github_actions") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val cfg = cfgById[CloudProviderId.GITHUB_ACTIONS.id]
            val isConnected = cfg?.connected == true
            val busy = state.busyProviderId == CloudProviderId.GITHUB_ACTIONS.id
            var showAdvancedPat by remember { mutableStateOf(false) }
            var patDraft by remember { mutableStateOf("") }
            var showKey by remember { mutableStateOf(false) }

            DevSphereCard(modifier = Modifier.widthIn(max = 680.dp).testTag("cloud_provider_card_github_actions")) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(CloudProviderId.GITHUB_ACTIONS.displayName, style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                    cfg?.accountLabel?.takeIf { it.isNotBlank() }?.let { acct ->
                      Text("Account: $acct", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                    }
                  }
                  Surface(
                    color = if (isConnected) colors.colorAccentContainer else colors.colorSurfaceElevated,
                    shape = RoundedCornerShape(8.dp),
                  ) {
                    Text(
                      text = cfg?.healthStatus ?: "Disconnected",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isConnected) colors.colorSuccess else colors.colorTextSecondary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                  }
                }

                Text(
                  text = "Sign in with your GitHub account via official browser OAuth (no manual tokens) for repositories, branches, pull requests, and CI/CD APK builds.",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  PrimaryActionButton(
                    text = if (busy) "Connecting..." else if (isConnected) "Re-authorize GitHub" else "Connect GitHub (OAuth)",
                    enabled = !busy,
                    onClick = {
                      viewModel.connectGitHubOAuth(
                        onLaunchUrl = { url ->
                          runCatching {
                            context.startActivity(
                              android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                          }.onFailure { onShowMessage("Unable to open browser for GitHub login.") }
                        },
                        onNotice = onShowMessage,
                      )
                    },
                    modifier = Modifier.weight(1f).testTag("cloud_connect_btn_github_actions"),
                  )
                  if (isConnected) {
                    OutlinedButton(
                      onClick = { viewModel.disconnectProvider(CloudProviderId.GITHUB_ACTIONS) },
                      enabled = !busy,
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_disconnect_btn_github_actions"),
                    ) {
                      Text("Disconnect", color = colors.colorError)
                    }
                  }
                }

                TextButton(
                  onClick = { showAdvancedPat = !showAdvancedPat },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text(if (showAdvancedPat) "Hide Advanced Token Option" else "Advanced: Personal Access Token")
                }

                if (showAdvancedPat) {
                  OutlinedTextField(
                    value = patDraft,
                    onValueChange = { patDraft = it },
                    label = { Text("GitHub Personal Access Token (optional fallback)") },
                    placeholder = { Text(viewModel.maskedKeyHint(CloudProviderId.GITHUB_ACTIONS)?.let { "Saved: $it" } ?: "ghp_...") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                      IconButton(onClick = { showKey = !showKey }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(if (showKey) LucideIcons.EyeOff else LucideIcons.Eye, contentDescription = "Toggle token visibility")
                      }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_key_input_github_actions"),
                  )
                  OutlinedButton(
                    onClick = {
                      viewModel.connectProvider(CloudProviderId.GITHUB_ACTIONS, CloudAuthMode.DIRECT_BYOK, "https://api.github.com", patDraft)
                      patDraft = ""
                    },
                    enabled = !busy && patDraft.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                  ) {
                    Text("Save & Verify Token")
                  }
                }

                if (isConnected) {
                  HorizontalDivider(color = colors.colorDivider)
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Repositories (${state.githubRepos.size})", style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                    TextButton(onClick = viewModel::refreshGitHubRepositories, modifier = Modifier.minimumInteractiveComponentSize()) {
                      Text("Load Repos")
                    }
                  }
                  if (state.githubRepos.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      state.githubRepos.take(10).forEach { repo ->
                        DevSphereChip(
                          label = repo.fullName,
                          selected = state.selectedRepo == repo.fullName,
                          onClick = { viewModel.inspectGitHubRepo(repo.fullName) },
                        )
                      }
                    }
                  }
                  if (state.selectedRepo != null) {
                    Text(
                      text = "${state.selectedRepo}: ${state.githubWorkflows.size} workflow(s), ${state.githubRuns.size} recent run(s). Open any project -> More -> GitHub Actions CI/CD to dispatch & download APKs.",
                      style = MaterialTheme.typography.bodySmall,
                      color = colors.colorAccent,
                    )
                  }
                }
              }
            }
          }
        }

        // Self-hosted Custom Runner Card
        item(key = "provider_custom_runner") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CloudProviderCard(
              providerId = CloudProviderId.CUSTOM_RUNNER,
              subtitle = "Connect your own DevSphere Docker/VPS runner host exposing /health, /exec, and /artifacts.",
              defaultBaseUrl = "",
              config = cfgById[CloudProviderId.CUSTOM_RUNNER.id],
              maskedKey = viewModel.maskedKeyHint(CloudProviderId.CUSTOM_RUNNER),
              busy = state.busyProviderId == CloudProviderId.CUSTOM_RUNNER.id,
              sandboxes = emptyList(),
              keyLabel = "Runner Bearer Token (optional)",
              onConnect = { mode, base, key -> viewModel.connectProvider(CloudProviderId.CUSTOM_RUNNER, mode, base, key) },
              onDisconnect = { viewModel.disconnectProvider(CloudProviderId.CUSTOM_RUNNER) },
              onRefreshSandboxes = {},
              onControlSandbox = { _, _ -> },
              modifier = Modifier.widthIn(max = 680.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudProviderCard(
  providerId: CloudProviderId,
  subtitle: String,
  defaultBaseUrl: String,
  config: CloudProviderConfigEntity?,
  maskedKey: String?,
  busy: Boolean,
  sandboxes: List<CloudSandboxInfo>,
  keyLabel: String = "${providerId.shortName} API Key",
  onConnect: (CloudAuthMode, String, String) -> Unit,
  onDisconnect: () -> Unit,
  onRefreshSandboxes: () -> Unit,
  onControlSandbox: (String, String) -> Unit,
  extraContent: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  var authMode by remember(config?.authMode) {
    mutableStateOf(
      if (providerId == CloudProviderId.CUSTOM_RUNNER) CloudAuthMode.DIRECT_BYOK else CloudAuthMode.fromId(config?.authMode),
    )
  }
  var baseUrl by remember(config?.apiBaseUrl) {
    mutableStateOf(config?.apiBaseUrl?.takeIf { it.isNotBlank() } ?: defaultBaseUrl)
  }
  var apiKeyDraft by remember { mutableStateOf("") }
  var showKey by remember { mutableStateOf(false) }

  val isConnected = config?.connected == true
  val usageObj = remember(config?.usageSummaryJson) {
    config?.usageSummaryJson?.let { runCatching { JSONObject(it) }.getOrNull() }
  }

  DevSphereCard(modifier = modifier.testTag("cloud_provider_card_${providerId.id}")) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(providerId.displayName, style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
          config?.accountLabel?.takeIf { it.isNotBlank() }?.let { acct ->
            Text("Account: $acct", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
          }
        }
        Surface(
          color = if (isConnected) colors.colorAccentContainer else colors.colorSurfaceElevated,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = config?.healthStatus ?: "Disconnected",
            style = MaterialTheme.typography.labelSmall,
            color = if (isConnected) colors.colorSuccess else colors.colorTextSecondary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)

      if (providerId != CloudProviderId.CUSTOM_RUNNER) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CloudAuthMode.entries.forEach { mode ->
            DevSphereChip(
              label = if (mode == CloudAuthMode.BACKEND_PROXY) "Backend Proxy" else "Personal Key (Vault)",
              selected = authMode == mode,
              onClick = { authMode = mode },
            )
          }
        }
      }

      if (authMode == CloudAuthMode.DIRECT_BYOK) {
        OutlinedTextField(
          value = baseUrl,
          onValueChange = { baseUrl = it },
          label = { Text("API Base URL") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_url_input_${providerId.id}"),
        )
        OutlinedTextField(
          value = apiKeyDraft,
          onValueChange = { apiKeyDraft = it },
          label = { Text(keyLabel) },
          placeholder = { Text(maskedKey?.let { "Saved: $it (enter new to replace)" } ?: "Paste secret token...") },
          singleLine = true,
          visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showKey = !showKey }, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(if (showKey) LucideIcons.EyeOff else LucideIcons.Eye, contentDescription = "Toggle token visibility")
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("cloud_key_input_${providerId.id}"),
        )
      } else {
        Text(
          text = "Routes requests through DevSphere's authenticated backend proxy so organization master keys stay on the server.",
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorTextSecondary,
        )
      }

      config?.lastError?.takeIf { it.isNotBlank() && !isConnected }?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = colors.colorError)
      }

      usageObj?.let { u ->
        val note = u.optString("billingNote")
        val count = u.optInt("activeSandboxes", 0)
        if (note.isNotBlank() || count > 0) {
          Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text("Active sandboxes reported: $count", style = MaterialTheme.typography.labelMedium, color = colors.colorTextPrimary)
              if (note.isNotBlank()) {
                Text(note, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
              }
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        PrimaryActionButton(
          text = if (busy) "Testing…" else if (isConnected) "Test & Save" else "Connect & Test",
          enabled = !busy,
          onClick = {
            onConnect(authMode, baseUrl, apiKeyDraft)
            apiKeyDraft = ""
          },
          modifier = Modifier.weight(1f).testTag("cloud_connect_btn_${providerId.id}"),
        )
        if (isConnected) {
          OutlinedButton(
            onClick = onDisconnect,
            enabled = !busy,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("cloud_disconnect_btn_${providerId.id}"),
          ) {
            Text("Disconnect", color = colors.colorError)
          }
        }
      }

      if (isConnected && (providerId == CloudProviderId.DAYTONA || providerId == CloudProviderId.E2B)) {
        HorizontalDivider(color = colors.colorDivider)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Cloud Sandboxes (${sandboxes.size})", style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
          TextButton(onClick = onRefreshSandboxes, enabled = !busy, modifier = Modifier.minimumInteractiveComponentSize()) {
            Text("Refresh")
          }
        }
        sandboxes.forEach { sb ->
          Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "${sb.sandboxId.take(14)} · ${sb.status.label}",
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = if (sb.status == SandboxLifecycleState.RUNNING) colors.colorSuccess else colors.colorTextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Text(sb.runtimeImage, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
              }
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (providerId.supportsStartStop && sb.status != SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Start", onClick = { onControlSandbox(sb.sandboxId, "start") })
                }
                if (providerId.supportsPauseResume && sb.status == SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Pause", onClick = { onControlSandbox(sb.sandboxId, "pause") })
                }
                if (providerId.supportsPauseResume && sb.status == SandboxLifecycleState.PAUSED) {
                  DevSphereChip(label = "Resume", onClick = { onControlSandbox(sb.sandboxId, "resume") })
                }
                if (providerId.supportsStartStop && sb.status == SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Stop", onClick = { onControlSandbox(sb.sandboxId, "stop") })
                }
                DevSphereChip(label = "Delete", onClick = { onControlSandbox(sb.sandboxId, "delete") })
              }
            }
          }
        }
      }

      extraContent?.invoke()
    }
  }
}
