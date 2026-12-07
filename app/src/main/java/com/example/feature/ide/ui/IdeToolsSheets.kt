package com.example.feature.ide.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.core.database.WorkspaceBuildArtifactEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.feature.ide.engine.DiffKind
import com.example.feature.ide.engine.DiffLine
import com.example.feature.ide.engine.UiHierarchyNode
import com.example.feature.ide.execution.CloudToolchainStatus
import com.example.feature.ide.execution.InstalledDependency
import com.example.feature.ide.execution.PackageEcosystem
import com.example.feature.ide.execution.RegistryPackageMatch
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageManagerSheet(
  ecosystem: PackageEcosystem,
  installedDependencies: List<InstalledDependency>,
  searchQuery: String,
  searchResults: List<RegistryPackageMatch>,
  busy: Boolean,
  onSelectEcosystem: (PackageEcosystem) -> Unit,
  onQueryChange: (String) -> Unit,
  onSearch: () -> Unit,
  onInstall: (RegistryPackageMatch) -> Unit,
  onRemove: (InstalledDependency) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 580.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Package Manager", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PackageEcosystem.entries.forEach { eco ->
          DevSphereChip(
            label = eco.label,
            selected = eco == ecosystem,
            onClick = { onSelectEcosystem(eco) },
            modifier = Modifier.testTag("pkg_eco_${eco.name.lowercase()}"),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onQueryChange,
          placeholder = { Text("Search ${ecosystem.name} packages...") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("pkg_search_input"),
        )
        PrimaryActionButton(
          text = if (busy) "…" else "Search",
          enabled = !busy && searchQuery.isNotBlank(),
          onClick = onSearch,
          modifier = Modifier.testTag("pkg_search_btn"),
        )
      }

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (searchResults.isNotEmpty()) {
          item {
            Text("Registry Matches (${searchResults.size})", style = MaterialTheme.typography.labelLarge, color = colors.colorAccent)
          }
          items(searchResults, key = { "${it.ecosystem.name}:${it.coordinate}" }) { match ->
            DevSphereCard {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text("${match.coordinate} · v${match.latestVersion}", style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                  if (match.description.isNotBlank()) {
                    Text(match.description, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                  onClick = { onInstall(match) },
                  enabled = !busy,
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text("Add")
                }
              }
            }
          }
        }

        item {
          HorizontalDivider(color = colors.colorDivider)
          Text(
            text = "Manifest Dependencies (${installedDependencies.size})",
            style = MaterialTheme.typography.labelLarge,
            color = colors.colorTextSecondary,
          )
        }
        if (installedDependencies.isEmpty()) {
          item {
            Text(
              text = "No dependencies found in ${ecosystem.manifestName} yet.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextTertiary,
            )
          }
        } else {
          items(installedDependencies, key = { "${it.ecosystem.name}:${it.name}:${it.scope}" }) { dep ->
            DevSphereCard {
              Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(dep.name, style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                  Text("${dep.version} · ${dep.scope} (${dep.ecosystem.manifestName})", style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                }
                IconButton(onClick = { onRemove(dep) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                  Icon(LucideIcons.Trash2, contentDescription = "Remove ${dep.name}", tint = colors.colorError, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolchainAndEnvSheet(
  project: WorkspaceProjectEntity?,
  toolchainStatus: CloudToolchainStatus?,
  cloudToken: String,
  probing: Boolean,
  envVars: Map<String, String>,
  onProbeAndSave: (url: String, envType: String, token: String) -> Unit,
  onSaveEnvVars: (Map<String, String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var url by remember(project?.id, project?.cloudRunnerUrl) { mutableStateOf(project?.cloudRunnerUrl.orEmpty()) }
  var envType by remember(project?.id, project?.environmentType) { mutableStateOf(project?.environmentType ?: "auto") }
  var token by remember(cloudToken) { mutableStateOf(cloudToken) }

  val rows = remember(envVars) {
    mutableStateListOf<Pair<String, String>>().apply {
      envVars.entries.forEach { add(it.key to it.value) }
    }
  }
  var newKey by remember { mutableStateOf("") }
  var newVal by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Toolchain & Environment (.env)", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)

      DevSphereCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("DevSphere Cloud Runner", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          Text(
            text = "Connect an external DevSphere Cloud Runner host for real Flutter, Node.js/Next.js, and Android Gradle compilation.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
          OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Cloud Runner URL") },
            placeholder = { Text("https://runner.yourdomain.dev") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("cloud_runner_url_input"),
          )
          OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text("Runner Auth Token (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("auto" to "Auto", "local" to "Local", "cloud_runner" to "Cloud Runner").forEach { (id, label) ->
              DevSphereChip(label = label, selected = envType == id, onClick = { envType = id })
            }
          }
          PrimaryActionButton(
            text = if (probing) "Probing Toolchain…" else "Save & Verify SDKs",
            enabled = !probing,
            onClick = { onProbeAndSave(url, envType, token) },
            modifier = Modifier.fillMaxWidth().testTag("probe_cloud_runner_btn"),
          )

          toolchainStatus?.let { status ->
            Surface(
              color = colors.colorSurfaceElevated,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = status.message,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (status.connected) colors.colorSuccess else colors.colorError,
                )
                if (status.installedSdks.isNotEmpty()) {
                  status.installedSdks.forEach { (sdk, ver) ->
                    Text("$sdk: $ver", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary)
                  }
                }
              }
            }
          }
        }
      }

      HorizontalDivider(color = colors.colorDivider)
      Text(".env Variables (${rows.size})", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)

      rows.forEachIndexed { idx, (k, v) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("$k = $v", style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextPrimary, modifier = Modifier.weight(1f))
          IconButton(onClick = { rows.removeAt(idx) }, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(LucideIcons.Trash2, contentDescription = "Remove $k", tint = colors.colorError, modifier = Modifier.size(16.dp))
          }
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = newKey,
          onValueChange = { newKey = it.uppercase().replace(" ", "_") },
          label = { Text("KEY") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = newVal,
          onValueChange = { newVal = it },
          label = { Text("VALUE") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = {
            if (newKey.isNotBlank()) {
              rows.removeAll { it.first == newKey.trim() }
              rows.add(newKey.trim() to newVal)
              newKey = ""
              newVal = ""
            }
          },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) { Text("Add") }
      }

      OutlinedButton(
        onClick = {
          val map = linkedMapOf<String, String>()
          rows.forEach { (k, v) -> if (k.isNotBlank()) map[k] = v }
          onSaveEnvVars(map)
        },
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_env_btn"),
      ) {
        Text("Save .env File")
      }
      Spacer(modifier = Modifier.height(10.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BuildsAndArtifactsSheet(
  project: WorkspaceProjectEntity?,
  artifacts: List<WorkspaceBuildArtifactEntity>,
  running: Boolean,
  activeCloudProviderName: String = "Cloud Sandbox",
  onOpenGitHubActions: () -> Unit = {},
  onTriggerBuild: (targetPlatform: String, buildCommand: String) -> Unit,
  onExportZip: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  var savingArtifactFile by remember { mutableStateOf<File?>(null) }
  var saveNotice by remember { mutableStateOf<String?>(null) }

  val saveArtifactLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("*/*"),
  ) { uri ->
    val src = savingArtifactFile
    savingArtifactFile = null
    if (uri != null && src != null && src.exists()) {
      val ok = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          src.inputStream().use { inp -> inp.copyTo(out) }
        }
        true
      }.getOrDefault(false)
      saveNotice = if (ok) "Saved ${src.name} to device storage" else "Could not write ${src.name}"
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 620.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text("Builds & Verified Artifacts", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
        TextButton(onClick = onOpenGitHubActions, modifier = Modifier.minimumInteractiveComponentSize()) {
          Text("GitHub Actions")
        }
      }
      Text(
        text = "Execution provider: $activeCloudProviderName · Build targets run only against real connected cloud containers or GitHub Actions runners and verify SHA-256 outputs.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.colorTextSecondary,
      )
      saveNotice?.let { msg ->
        Text(msg, style = MaterialTheme.typography.labelMedium, color = colors.colorSuccess)
      }

      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val buildTargets = listOf(
          Triple("Android APK", "flutter build apk --debug", "Flutter APK"),
          Triple("Android AAB", "flutter build appbundle", "Flutter AAB"),
          Triple("Flutter Web", "flutter build web", "Flutter Web"),
          Triple("Gradle Debug APK", "gradle :app:assembleDebug", "Gradle APK"),
          Triple("Next.js Build", "npx next build", "Next.js 16 Prod"),
          Triple("Vite Build", "npm run build", "Vite Dist"),
        )
        buildTargets.forEach { (platform, cmd, label) ->
          DevSphereChip(
            label = label,
            selected = false,
            onClick = { if (!running) onTriggerBuild(platform, cmd) },
          )
        }
        DevSphereChip(label = "Export Source ZIP", selected = true, onClick = onExportZip)
      }

      if (running) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.colorAccent)
          Text("Build running...", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
        }
      }

      HorizontalDivider(color = colors.colorDivider)

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (artifacts.isEmpty()) {
          item {
            Text("No build records yet for this workspace.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextTertiary)
          }
        } else {
          items(artifacts, key = { it.id }) { item ->
            val fileExists = item.artifactLocalPath?.let { File(it).exists() } == true
            DevSphereCard {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("${item.targetPlatform} · ${item.status} (${item.provider})", style = MaterialTheme.typography.labelLarge, color = when (item.status) {
                    "SUCCESS" -> colors.colorSuccess
                    "FAILED" -> colors.colorError
                    else -> colors.colorAccent
                  }, modifier = Modifier.weight(1f))
                  if (item.artifactSizeBytes > 0L) {
                    Text("${item.artifactSizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                  }
                }
                Text("$ ${item.buildCommand}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorTextSecondary)
                if (!item.repositoryFullName.isNullOrBlank()) {
                  Text(
                    text = "Repo: ${item.repositoryFullName}${item.branchName?.let { "@$it" }.orEmpty()}${item.workflowRunId?.let { " · Run #$it" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextSecondary,
                  )
                }
                item.sha256?.let { sha ->
                  Text("SHA-256: ${sha.take(24)}…", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = colors.colorAccent)
                }
                if (item.logs.isNotBlank()) {
                  Text(item.logs.take(360), style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
                }
                if (fileExists) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                      onClick = {
                        val f = File(item.artifactLocalPath!!)
                        savingArtifactFile = f
                        saveArtifactLauncher.launch(f.name)
                      },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Text("Save to Device")
                    }
                    TextButton(
                      onClick = {
                        val f = File(item.artifactLocalPath!!)
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                        val share = Intent(Intent.ACTION_SEND).apply {
                          type = "*/*"
                          putExtra(Intent.EXTRA_STREAM, uri)
                          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(share, "Share ${f.name}"))
                      },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Text("Share")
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UiInspectorSheet(
  nodes: List<UiHierarchyNode>,
  onJumpToNode: (UiHierarchyNode) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 540.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("UI / Widget / Route Inspector (${nodes.size})", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
      if (nodes.isEmpty()) {
        Text(
          text = "Open a Dart/Flutter, Jetpack Compose, React, or Next.js file to inspect widget/composable/route structure.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
        )
      } else {
        LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items(nodes) { node ->
            DevSphereCard(onClick = {
              onJumpToNode(node)
              onDismiss()
            }) {
              Row(
                modifier = Modifier.padding(start = (12 + node.depth * 14).dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(node.name, style = MaterialTheme.typography.labelLarge, color = colors.colorAccent)
                  Text("${node.category} · ${node.filePath}:${node.line}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                }
                Icon(LucideIcons.ChevronRight, contentDescription = "Go to line", tint = colors.colorTextTertiary, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerSheet(
  fileName: String?,
  diffLines: List<DiffLine>,
  onSaveNow: () -> Unit,
  onRevert: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.colorSurface) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 560.dp)
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text("Diff Viewer · ${fileName ?: "No File"}", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
      if (diffLines.isEmpty()) {
        Text("No unsaved differences against last saved version.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PrimaryActionButton(text = "Commit Save", onClick = {
            onSaveNow()
            onDismiss()
          })
          OutlinedButton(onClick = {
            onRevert()
            onDismiss()
          }, modifier = Modifier.minimumInteractiveComponentSize()) {
            Text("Revert to Saved", color = colors.colorError)
          }
        }
        LazyColumn(
          modifier = Modifier.weight(1f, fill = false).background(colors.colorBackground, RoundedCornerShape(10.dp)).padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          items(diffLines) { line ->
            val prefix = when (line.kind) {
              DiffKind.ADDED -> "+"
              DiffKind.REMOVED -> "-"
              DiffKind.CONTEXT -> " "
            }
            val color = when (line.kind) {
              DiffKind.ADDED -> colors.colorSuccess
              DiffKind.REMOVED -> colors.colorError
              DiffKind.CONTEXT -> colors.colorTextSecondary
            }
            Text(
              text = "$prefix ${line.newLineNumber ?: line.oldLineNumber ?: ""} | ${line.text}",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = color,
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}
