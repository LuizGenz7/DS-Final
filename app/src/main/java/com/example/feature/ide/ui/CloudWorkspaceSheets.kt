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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.feature.ide.WorkspaceCloudUiState
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.GitHubActionRun
import com.example.feature.ide.cloud.GitHubArtifactItem
import com.example.feature.ide.cloud.GitHubWorkflowTemplate
import com.example.feature.ide.cloud.GitHubWorkflowTemplates
import com.example.feature.ide.cloud.SandboxLifecycleState
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectCloudRuntimeSheet(
  project: WorkspaceProjectEntity?,
  cloudState: WorkspaceCloudUiState,
  providerConfigs: List<CloudProviderConfigEntity>,
  dirtyFileCount: Int = 0,
  unsyncedChanges: Boolean = false,
  onOpenGlobalProviders: () -> Unit,
  onSwitchProvider: (CloudProviderId, String, Int) -> Unit,
  onCreateSandbox: (CloudProviderId, String?) -> Unit,
  onControlSandbox: (String) -> Unit,
  onSyncFiles: () -> Unit,
  onProbeSdks: () -> Unit,
  onExposePort: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  val activeProvider = cloudState.effectiveProvider
  var pendingSwitchProvider by remember { mutableStateOf<CloudProviderId?>(null) }
  var pendingCreateSandbox by remember { mutableStateOf<Pair<CloudProviderId, String?>?>(null) }
  var buildProviderDraft by remember(project?.buildProvider) { mutableStateOf(project?.buildProvider ?: "github_actions") }
  var idleMinutesDraft by remember(project?.autoShutdownMinutes) { mutableIntStateOf(project?.autoShutdownMinutes ?: 30) }
  var runtimeImageDraft by remember(project?.runtimeImage) { mutableStateOf(project?.runtimeImage ?: "node-20-flutter-android") }
  var customPortDraft by remember(project?.previewPort) { mutableStateOf((project?.previewPort ?: 3000).toString()) }

  val sandboxState = SandboxLifecycleState.fromRaw(project?.sandboxStatus)
  val hasSandbox = !project?.sandboxId.isNullOrBlank()
  val connectedMap = remember(providerConfigs) { providerConfigs.associateBy { it.providerId } }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Runtime & Sandbox Manager", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
          Text("Active Provider: ${activeProvider.displayName}", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
        }
        TextButton(onClick = {
          onDismiss()
          onOpenGlobalProviders()
        }, modifier = Modifier.minimumInteractiveComponentSize().testTag("open_global_providers_btn")) {
          Text("All Providers")
        }
      }

      if (cloudState.cloudBusy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.colorAccent)
          Text("Communicating with ${activeProvider.shortName}...", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
        }
      }

      Text("Select Project Cloud Provider", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(CloudProviderId.DAYTONA, CloudProviderId.E2B, CloudProviderId.CUSTOM_RUNNER).forEach { pid ->
          val conn = connectedMap[pid.id]?.connected == true
          DevSphereChip(
            label = if (conn) "${pid.shortName} ✓" else pid.shortName,
            selected = activeProvider == pid,
            onClick = {
              if (pid != activeProvider) {
                pendingSwitchProvider = pid
              }
            },
            modifier = Modifier.testTag("project_switch_provider_${pid.id}"),
          )
        }
      }

      Text("Build System & Idle Shutdown", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DevSphereChip(
          label = "GitHub Actions",
          selected = buildProviderDraft == "github_actions",
          onClick = {
            buildProviderDraft = "github_actions"
            onSwitchProvider(activeProvider, buildProviderDraft, idleMinutesDraft)
          },
        )
        DevSphereChip(
          label = "Cloud Runner",
          selected = buildProviderDraft == "cloud_runner",
          onClick = {
            buildProviderDraft = "cloud_runner"
            onSwitchProvider(activeProvider, buildProviderDraft, idleMinutesDraft)
          },
        )
        listOf(15, 30, 60).forEach { mins ->
          DevSphereChip(
            label = "${mins}m timeout",
            selected = idleMinutesDraft == mins,
            onClick = {
              idleMinutesDraft = mins
              onSwitchProvider(activeProvider, buildProviderDraft, idleMinutesDraft)
            },
          )
        }
      }

      if (activeProvider == CloudProviderId.DAYTONA || activeProvider == CloudProviderId.E2B) {
        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("${activeProvider.shortName} Sandbox", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary, modifier = Modifier.weight(1f))
              Surface(
                color = if (sandboxState == SandboxLifecycleState.RUNNING) colors.colorAccentContainer else colors.colorSurfaceElevated,
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = sandboxState.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (sandboxState == SandboxLifecycleState.RUNNING) colors.colorSuccess else colors.colorTextSecondary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }

            if (hasSandbox) {
              Text(
                text = "ID: ${project?.sandboxId} · dir: ${project?.sandboxWorkingDir ?: "/workspace"}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = colors.colorAccent,
              )
            }

            OutlinedTextField(
              value = runtimeImageDraft,
              onValueChange = { runtimeImageDraft = it },
              label = { Text(if (activeProvider == CloudProviderId.E2B) "E2B Template ID / Runtime" else "Container Runtime Image") },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PrimaryActionButton(
                text = if (hasSandbox) "New Sandbox" else "Create Sandbox",
                enabled = !cloudState.cloudBusy,
                onClick = { pendingCreateSandbox = activeProvider to runtimeImageDraft.ifBlank { null } },
                modifier = Modifier.weight(1f).testTag("create_sandbox_btn"),
              )
              if (hasSandbox) {
                OutlinedButton(
                  onClick = onSyncFiles,
                  enabled = !cloudState.cloudBusy,
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("sync_sandbox_btn"),
                ) {
                  Text("Sync Files")
                }
              }
            }

            if (hasSandbox) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (activeProvider.supportsStartStop && sandboxState != SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Start", onClick = { onControlSandbox("start") })
                }
                if (activeProvider.supportsPauseResume && sandboxState == SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Pause", onClick = { onControlSandbox("pause") })
                }
                if (activeProvider.supportsPauseResume && sandboxState == SandboxLifecycleState.PAUSED) {
                  DevSphereChip(label = "Resume", onClick = { onControlSandbox("resume") })
                }
                if (activeProvider.supportsStartStop && sandboxState == SandboxLifecycleState.RUNNING) {
                  DevSphereChip(label = "Stop", onClick = { onControlSandbox("stop") })
                }
                DevSphereChip(label = "Terminate", onClick = { onControlSandbox("delete") })
                DevSphereChip(label = "Verify SDKs", onClick = onProbeSdks)
              }
            }
          }
        }
      }

      if (cloudState.installedSdks.isNotEmpty()) {
        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Verified Sandbox SDKs", style = MaterialTheme.typography.titleSmall, color = colors.colorSuccess)
            cloudState.installedSdks.forEach { (sdk, ver) ->
              Text("$sdk: $ver", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary)
            }
          }
        }
      }

      if (hasSandbox) {
        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Expose Dev Server to Live Preview", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(3000 to "Next.js :3000", 5173 to "Vite :5173", 8080 to "Web/Flutter :8080", 8000 to "Server :8000").forEach { (p, lbl) ->
                DevSphereChip(label = lbl, onClick = { onExposePort(p) })
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = customPortDraft,
                onValueChange = { customPortDraft = it.filter { ch -> ch.isDigit() } },
                label = { Text("Custom Port") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = { customPortDraft.toIntOrNull()?.takeIf { it in 1..65535 }?.let(onExposePort) },
                enabled = !cloudState.cloudBusy,
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) { Text("Open Preview") }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }

  pendingSwitchProvider?.let { nextPid ->
    val hasWarn = dirtyFileCount > 0 || unsyncedChanges
    AlertDialog(
      onDismissRequest = { pendingSwitchProvider = null },
      containerColor = colors.colorSurface,
      title = { Text("Switch to ${nextPid.displayName}?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (hasWarn) {
            Text(
              text = "Warning: $dirtyFileCount unsaved file(s) or pending local edits may not yet be synced to ${activeProvider.shortName}.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorWarning,
            )
          }
          Text(
            text = "Your project files, .env variables, and build artifacts in DevSphere stay preserved. " +
              "Any currently attached ${activeProvider.shortName} sandbox handle will be detached from this project.",
          )
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (hasSandbox && hasWarn) {
            TextButton(onClick = {
              onSyncFiles()
              pendingSwitchProvider = null
              onSwitchProvider(nextPid, buildProviderDraft, idleMinutesDraft)
            }) { Text("Sync & Switch") }
          }
          TextButton(onClick = {
            pendingSwitchProvider = null
            onSwitchProvider(nextPid, buildProviderDraft, idleMinutesDraft)
          }) { Text(if (hasWarn) "Switch Anyway" else "Switch Provider") }
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingSwitchProvider = null }) { Text("Cancel") }
      },
    )
  }

  pendingCreateSandbox?.let { (prov, image) ->
    AlertDialog(
      onDismissRequest = { pendingCreateSandbox = null },
      containerColor = colors.colorSurface,
      title = { Text("Provision ${prov.shortName} Sandbox?") },
      text = {
        Text(
          "Provider: ${prov.displayName}\n" +
            "Image/Template: ${image ?: "default"}\n" +
            "Auto-shutdown idle timer: ${idleMinutesDraft}m\n\n" +
            "Starting a cloud sandbox consumes compute quota/credits on your connected ${prov.shortName} account.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          pendingCreateSandbox = null
          onCreateSandbox(prov, image)
        }) { Text("Provision Sandbox") }
      },
      dismissButton = {
        TextButton(onClick = { pendingCreateSandbox = null }) { Text("Cancel") }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GitHubActionsSheet(
  project: WorkspaceProjectEntity?,
  cloudState: WorkspaceCloudUiState,
  isGitHubConnected: Boolean,
  onOpenGlobalProviders: () -> Unit,
  onLoadRepos: () -> Unit,
  onBindRepo: (String, String?) -> Unit,
  onRefreshState: () -> Unit,
  onCommitWorkflow: (String, GitHubWorkflowTemplate) -> Unit,
  onTriggerWorkflow: (String, String, String?) -> Unit,
  onInspectRun: (Long) -> Unit,
  onControlRun: (Long, String) -> Unit,
  onDownloadArtifact: (GitHubActionRun, GitHubArtifactItem) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var manualRepoInput by remember(project?.githubRepoFullName) { mutableStateOf(project?.githubRepoFullName.orEmpty()) }
  var selectedBranch by remember(project?.githubBranch) { mutableStateOf(project?.githubBranch ?: "main") }
  var flutterTarget by remember { mutableStateOf("apk-debug") }
  var pendingDispatch by remember { mutableStateOf<Triple<String, String, String?>?>(null) }

  LaunchedEffect(isGitHubConnected, project?.githubRepoFullName) {
    if (isGitHubConnected) {
      if (cloudState.githubRepos.isEmpty()) onLoadRepos()
      if (!project?.githubRepoFullName.isNullOrBlank()) onRefreshState()
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 640.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("GitHub Actions CI/CD", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
        if (!isGitHubConnected) {
          TextButton(onClick = {
            onDismiss()
            onOpenGlobalProviders()
          }) { Text("Connect GitHub") }
        } else {
          TextButton(onClick = onRefreshState, enabled = !cloudState.actionsBusy) { Text("Refresh") }
        }
      }

      if (!isGitHubConnected) {
        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("GitHub Account Required", style = MaterialTheme.typography.titleSmall, color = colors.colorWarning)
            Text(
              text = "Connect your GitHub account with one tap via official browser OAuth under Settings -> Integrations or Cloud Providers (no manual tokens needed).",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
            PrimaryActionButton(
              text = "Connect GitHub in Cloud Providers",
              onClick = {
                onDismiss()
                onOpenGlobalProviders()
              },
              modifier = Modifier.fillMaxWidth().testTag("gh_actions_connect_btn"),
            )
          }
        }
        return@ModalBottomSheet
      }

      if (cloudState.actionsBusy) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.colorAccent)
          Text("Syncing with GitHub Actions...", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
        }
      }

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "gh_repo_selector") {
          DevSphereCard {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Connected Repository", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                  value = manualRepoInput,
                  onValueChange = { manualRepoInput = it },
                  placeholder = { Text("owner/repository") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("gh_actions_repo_input"),
                )
                TextButton(
                  onClick = { if (manualRepoInput.contains('/')) onBindRepo(manualRepoInput.trim(), selectedBranch) },
                  enabled = manualRepoInput.contains('/') && !cloudState.actionsBusy,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) { Text("Bind") }
              }
              if (cloudState.githubRepos.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  cloudState.githubRepos.take(12).forEach { repo ->
                    DevSphereChip(
                      label = repo.fullName,
                      selected = project?.githubRepoFullName == repo.fullName,
                      onClick = {
                        manualRepoInput = repo.fullName
                        onBindRepo(repo.fullName, repo.defaultBranch)
                      },
                    )
                  }
                }
              }
              if (cloudState.githubBranches.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  cloudState.githubBranches.forEach { br ->
                    DevSphereChip(
                      label = br,
                      selected = selectedBranch == br,
                      onClick = {
                        selectedBranch = br
                        project?.githubRepoFullName?.let { onBindRepo(it, br) }
                      },
                    )
                  }
                }
              }
            }
          }
        }

        if (!project?.githubRepoFullName.isNullOrBlank()) {
          item(key = "gh_workflow_templates") {
            DevSphereCard {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Provision Workflow YAML -> $selectedBranch", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  GitHubWorkflowTemplates.all.forEach { tpl ->
                    DevSphereChip(
                      label = "+ ${tpl.title}",
                      onClick = { onCommitWorkflow(selectedBranch, tpl) },
                    )
                  }
                }
              }
            }
          }

          item(key = "gh_workflows_dispatch") {
            DevSphereCard {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Workflows (${cloudState.githubWorkflows.size})", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  listOf("apk-debug", "apk-release", "appbundle", "web").forEach { tgt ->
                    DevSphereChip(label = tgt, selected = flutterTarget == tgt, onClick = { flutterTarget = tgt })
                  }
                }
                if (cloudState.githubWorkflows.isEmpty()) {
                  Text("No workflows detected yet. Provision a workflow template above.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                } else {
                  cloudState.githubWorkflows.forEach { wf ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(wf.name, style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                        Text(wf.path, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                      }
                      OutlinedButton(
                        onClick = {
                          val passTarget = if (wf.path.contains("flutter", true) || wf.name.contains("Flutter", true)) flutterTarget else null
                          pendingDispatch = Triple(wf.id.toString(), wf.name, passTarget)
                        },
                        enabled = !cloudState.actionsBusy,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("trigger_wf_${wf.id}"),
                      ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run")
                      }
                    }
                  }
                }
              }
            }
          }

          item(key = "gh_runs_header") {
            HorizontalDivider(color = colors.colorDivider)
            Text("Workflow Runs (${cloudState.githubRuns.size})", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          }

          items(cloudState.githubRuns, key = { it.id }) { run ->
            val selected = cloudState.selectedRunId == run.id
            DevSphereCard(onClick = { onInspectRun(run.id) }) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = "#${run.runNumber} · ${run.name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.colorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  val statusColor = when (run.conclusion) {
                    "success" -> colors.colorSuccess
                    "failure", "cancelled" -> colors.colorError
                    else -> colors.colorAccent
                  }
                  Text(
                    text = run.conclusion ?: run.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                  )
                }
                Text("Branch: ${run.headBranch} · Event: ${run.event}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  DevSphereChip(label = if (selected) "Selected" else "Inspect Logs & APKs", selected = selected, onClick = { onInspectRun(run.id) })
                  if (run.status != "completed") {
                    DevSphereChip(label = "Cancel", onClick = { onControlRun(run.id, "cancel") })
                  } else {
                    DevSphereChip(label = "Rerun", onClick = { onControlRun(run.id, "rerun") })
                  }
                }

                if (selected) {
                  HorizontalDivider(color = colors.colorDivider)
                  if (cloudState.selectedRunJobs.isNotEmpty()) {
                    cloudState.selectedRunJobs.forEach { job ->
                      Text("Job: ${job.name} (${job.conclusion ?: job.status})", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
                    }
                  }
                  if (cloudState.selectedRunArtifacts.isNotEmpty()) {
                    Text("Artifacts (${cloudState.selectedRunArtifacts.size})", style = MaterialTheme.typography.labelLarge, color = colors.colorSuccess)
                    cloudState.selectedRunArtifacts.forEach { art ->
                      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                          text = "${art.name} (${art.sizeInBytes / 1024} KB)",
                          style = MaterialTheme.typography.bodySmall,
                          color = colors.colorTextPrimary,
                          modifier = Modifier.weight(1f),
                        )
                        TextButton(
                          enabled = !art.expired && cloudState.downloadingArtifactId != art.id,
                          onClick = { onDownloadArtifact(run, art) },
                          modifier = Modifier.minimumInteractiveComponentSize().testTag("download_artifact_${art.id}"),
                        ) {
                          Text(if (cloudState.downloadingArtifactId == art.id) "Downloading…" else if (art.expired) "Expired" else "Download & Extract")
                        }
                      }
                    }
                  } else if (run.status == "completed") {
                    Text("No build artifacts uploaded by this run.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                  }
                  if (cloudState.selectedRunLogs.isNotBlank()) {
                    SelectionContainer {
                      Text(
                        text = cloudState.selectedRunLogs.takeLast(3500),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = colors.colorTextSecondary,
                        modifier = Modifier
                          .fillMaxWidth()
                          .background(colors.colorBackground, RoundedCornerShape(8.dp))
                          .padding(8.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }

  pendingDispatch?.let { (wfId, wfName, passTarget) ->
    AlertDialog(
      onDismissRequest = { pendingDispatch = null },
      containerColor = colors.colorSurface,
      title = { Text("Run GitHub Actions Workflow?") },
      text = {
        Text(
          "Workflow: $wfName\n" +
            "Repository: ${project?.githubRepoFullName ?: "linked repo"}@$selectedBranch\n" +
            (if (passTarget != null) "Build target: $passTarget\n" else "") +
            "\nDispatching a CI build consumes GitHub Actions runner minutes on your connected GitHub account.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          pendingDispatch = null
          onTriggerWorkflow(wfId, selectedBranch, passTarget)
        }) { Text("Run Workflow") }
      },
      dismissButton = {
        TextButton(onClick = { pendingDispatch = null }) { Text("Cancel") }
      },
    )
  }
}
