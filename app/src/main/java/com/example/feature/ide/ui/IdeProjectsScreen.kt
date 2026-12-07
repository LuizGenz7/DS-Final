package com.example.feature.ide.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.TimeUtils
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import com.example.feature.ide.IdeProjectsViewModel
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.ProjectTemplate
import com.example.feature.ide.engine.TemplateCategory
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IdeProjectsScreen(
  viewModel: IdeProjectsViewModel,
  onBack: () -> Unit,
  onOpenProject: (String) -> Unit,
  onOpenCloudProviders: () -> Unit = {},
  onOpenGoogleDrive: () -> Unit = {},
  onShowMessage: (String) -> Unit,
) {
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val githubConnected by viewModel.githubConnected.collectAsStateWithLifecycle()
  val githubAccountLabel by viewModel.githubAccountLabel.collectAsStateWithLifecycle()
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  var showTemplateSheet by remember { mutableStateOf(false) }
  var showGitHubDialog by remember { mutableStateOf(false) }
  var renamingProject by remember { mutableStateOf<WorkspaceProjectEntity?>(null) }
  var deletingProject by remember { mutableStateOf<WorkspaceProjectEntity?>(null) }
  var exportingProjectId by remember { mutableStateOf<String?>(null) }

  val zipImportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.importZip(uri) { projectId, msg ->
        onShowMessage(msg)
        onOpenProject(projectId)
      }
    }
  }

  val zipExportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/zip"),
  ) { uri ->
    val targetId = exportingProjectId
    exportingProjectId = null
    if (uri != null && targetId != null) {
      viewModel.exportZip(targetId, uri, onShowMessage)
    }
  }

  val filteredProjects = remember(projects, state.searchQuery) {
    val q = state.searchQuery.trim()
    if (q.isEmpty()) projects else projects.filter {
      it.name.contains(q, ignoreCase = true) ||
        (it.detectedFramework?.contains(q, ignoreCase = true) == true) ||
        it.description.contains(q, ignoreCase = true)
    }
  }

  Scaffold(
    containerColor = colors.colorBackground,
    topBar = {
      DevSphereTopBar(
        title = "Code Workspaces",
        onBackClick = onBack,
        actions = {
          IconButton(
            onClick = onOpenGoogleDrive,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ide_google_drive_btn"),
          ) {
            Icon(LucideIcons.CloudUpload, contentDescription = "Google Drive Backups & Sync", tint = colors.colorAccent)
          }
          IconButton(
            onClick = onOpenCloudProviders,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ide_cloud_providers_btn"),
          ) {
            Icon(LucideIcons.Network, contentDescription = "Cloud Development Providers", tint = colors.colorAccent)
          }
          IconButton(
            onClick = {
              zipImportLauncher.launch(arrayOf("*/*"))
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ide_import_zip_btn"),
          ) {
            Icon(Icons.Rounded.FolderZip, contentDescription = "Import ZIP project", tint = colors.colorTextPrimary)
          }
          IconButton(
            onClick = { showTemplateSheet = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("ide_new_workspace_btn"),
          ) {
            Icon(LucideIcons.Plus, contentDescription = "New Code Workspace", tint = colors.colorAccent)
          }
        },
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { showTemplateSheet = true },
        containerColor = colors.colorAccent,
        contentColor = colors.colorAccentOn,
        modifier = Modifier
          .navigationBarsPadding()
          .testTag("ide_fab_new_project"),
      ) {
        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("New Project")
      }
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      if (state.working) {
        LinearProgressIndicator(
          modifier = Modifier.fillMaxWidth(),
          color = colors.colorAccent,
        )
      }

      state.errorMessage?.let { err ->
        DevSphereCard(
          modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(LucideIcons.AlertCircle, contentDescription = null, tint = colors.colorError)
            Spacer(modifier = Modifier.width(8.dp))
            Text(err, color = colors.colorError, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::clearMessages) { Text("Dismiss") }
          }
        }
      }

      LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        item(key = "ide_projects_header") {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search code workspaces, languages, frameworks...") },
                leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("ide_projects_search"),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { showTemplateSheet = true },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ide_quick_template_btn"),
                ) {
                  Icon(LucideIcons.Code2, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("New Stack", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { showGitHubDialog = true },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ide_quick_github_btn"),
                ) {
                  Icon(LucideIcons.GitBranch, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("GitHub", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = {
                    zipImportLauncher.launch(arrayOf("*/*"))
                  },
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ide_quick_zip_btn"),
                ) {
                  Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = onOpenGoogleDrive,
                  modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ide_quick_drive_btn"),
                ) {
                  Icon(LucideIcons.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }

        if (filteredProjects.isEmpty()) {
          item(key = "ide_projects_empty") {
            DevSphereEmptyState(
              icon = LucideIcons.Code2,
              title = "No Code Workspaces Yet",
              message = "Create a multi-file project from a starter template or import an existing ZIP codebase to edit, run, preview, and analyze code.",
              actionLabel = "Create from Template",
              onAction = { showTemplateSheet = true },
            )
          }
        } else {
          items(filteredProjects, key = { it.id }) { proj ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              WorkspaceProjectCard(
                project = proj,
                onOpen = { onOpenProject(proj.id) },
                onExportZip = {
                  exportingProjectId = proj.id
                  val safeName = proj.name.lowercase().replace(Regex("[^a-z0-9_-]+"), "_").ifBlank { "project" }
                  zipExportLauncher.launch("$safeName.zip")
                },
                onRename = { renamingProject = proj },
                onDelete = { deletingProject = proj },
                modifier = Modifier.widthIn(max = 680.dp),
              )
            }
          }
        }
      }
    }
  }

  if (showTemplateSheet) {
    NewWorkspaceTemplateSheet(
      templates = viewModel.templates,
      onDismiss = { showTemplateSheet = false },
      onCreate = { name, desc, template, envType, pkgMgr ->
        showTemplateSheet = false
        viewModel.createFromTemplate(
          name = name,
          description = desc,
          template = template,
          environmentType = envType,
          packageManager = pkgMgr,
          onCreated = onOpenProject,
        )
      },
    )
  }

  if (showGitHubDialog) {
    androidx.compose.runtime.LaunchedEffect(githubConnected) {
      if (githubConnected && state.githubRepos.isEmpty()) {
        viewModel.loadGitHubRepos()
      }
    }
    GitHubImportDialog(
      githubConnected = githubConnected,
      accountLabel = githubAccountLabel,
      repos = state.githubRepos,
      loadingRepos = state.loadingRepos,
      onRefreshRepos = viewModel::loadGitHubRepos,
      onOpenConnect = {
        showGitHubDialog = false
        onOpenCloudProviders()
      },
      onDismiss = { showGitHubDialog = false },
      onImport = { repoUrl, branch ->
        showGitHubDialog = false
        viewModel.importGitHub(repoUrl, branch) { projectId, msg ->
          onShowMessage(msg)
          onOpenProject(projectId)
        }
      },
      onCreateRepo = { name, desc, isPrivate ->
        showGitHubDialog = false
        viewModel.createAndOpenGitHubRepo(name, desc, isPrivate) { projectId, msg ->
          onShowMessage(msg)
          onOpenProject(projectId)
        }
      },
    )
  }

  renamingProject?.let { target ->
    var name by remember(target.id) { mutableStateOf(target.name) }
    var desc by remember(target.id) { mutableStateOf(target.description) }
    AlertDialog(
      onDismissRequest = { renamingProject = null },
      containerColor = colors.colorSurface,
      title = { Text("Edit Workspace Info") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Workspace Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = desc,
            onValueChange = { desc = it },
            label = { Text("Description") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.renameProject(target.id, name, desc)
            renamingProject = null
          },
          enabled = name.isNotBlank(),
        ) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { renamingProject = null }) { Text("Cancel") }
      },
    )
  }

  deletingProject?.let { target ->
    AlertDialog(
      onDismissRequest = { deletingProject = null },
      containerColor = colors.colorSurface,
      title = { Text("Delete Workspace?") },
      text = { Text("Delete '${target.name}' and all its local files and run logs? Export a ZIP first if you want a backup.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.deleteProject(target.id)
            deletingProject = null
          },
        ) { Text("Delete", color = colors.colorError) }
      },
      dismissButton = {
        TextButton(onClick = { deletingProject = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun WorkspaceProjectCard(
  project: WorkspaceProjectEntity,
  onOpen: () -> Unit,
  onExportZip: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  var menuOpen by remember { mutableStateOf(false) }
  val lang = IdeLanguage.byId(project.primaryLanguageId)

  DevSphereCard(
    onClick = onOpen,
    modifier = modifier.testTag("workspace_project_card_${project.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.colorAccentContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(LucideIcons.FileCode, contentDescription = null, tint = colors.colorAccent)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = project.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.colorTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${project.detectedFramework?.ifBlank { lang.displayName } ?: lang.displayName} · ${project.cloudProvider.uppercase()}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorAccent,
          )
        }
        DevSphereChip(label = lang.displayName, selected = true)
        Box {
          IconButton(
            onClick = { menuOpen = true },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(LucideIcons.MoreVertical, contentDescription = "Workspace options", tint = colors.colorTextSecondary)
          }
          DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            modifier = Modifier.background(colors.colorSurfaceElevated),
          ) {
            DropdownMenuItem(
              text = { Text("Open in Code IDE") },
              leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
              onClick = {
                menuOpen = false
                onOpen()
              },
            )
            DropdownMenuItem(
              text = { Text("Export ZIP") },
              leadingIcon = { Icon(LucideIcons.Download, contentDescription = null) },
              onClick = {
                menuOpen = false
                onExportZip()
              },
            )
            DropdownMenuItem(
              text = { Text("Rename") },
              leadingIcon = { Icon(LucideIcons.Pencil, contentDescription = null) },
              onClick = {
                menuOpen = false
                onRename()
              },
            )
            DropdownMenuItem(
              text = { Text("Delete", color = colors.colorError) },
              leadingIcon = { Icon(LucideIcons.Trash2, contentDescription = null, tint = colors.colorError) },
              onClick = {
                menuOpen = false
                onDelete()
              },
            )
          }
        }
      }
      if (project.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = project.description,
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = "Updated ${TimeUtils.relativeShort(java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).format(java.util.Date(project.updatedAtMillis)))}",
        style = MaterialTheme.typography.labelSmall,
        color = colors.colorTextTertiary,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NewWorkspaceTemplateSheet(
  templates: List<ProjectTemplate>,
  onDismiss: () -> Unit,
  onCreate: (String, String, ProjectTemplate, String, String?) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var selectedCategory by remember { mutableStateOf<TemplateCategory?>(null) }
  val visibleTemplates = remember(templates, selectedCategory) {
    selectedCategory?.let { cat -> templates.filter { it.category == cat } } ?: templates
  }
  var selected by remember { mutableStateOf(templates.first()) }
  var projectName by remember { mutableStateOf("") }
  var projectDesc by remember { mutableStateOf("") }
  var selectedEnv by remember(selected.id) { mutableStateOf(selected.defaultEnvironment) }
  var selectedPkgMgr by remember(selected.id) { mutableStateOf(selected.defaultPackageManager) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Create Code Workspace", style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
      OutlinedTextField(
        value = projectName,
        onValueChange = { projectName = it },
        label = { Text("Project Name (optional)") },
        placeholder = { Text(selected.title) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("new_workspace_name_input"),
      )
      OutlinedTextField(
        value = projectDesc,
        onValueChange = { projectDesc = it },
        label = { Text("Description (optional)") },
        placeholder = { Text(selected.subtitle) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      Text("Category", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      val categories = listOf<TemplateCategory?>(null) + TemplateCategory.entries
      ScrollableTabRow(
        selectedTabIndex = categories.indexOf(selectedCategory).coerceAtLeast(0),
        containerColor = colors.colorSurface,
        contentColor = colors.colorAccent,
        edgePadding = 0.dp,
      ) {
        categories.forEach { cat ->
          Tab(
            selected = selectedCategory == cat,
            onClick = {
              selectedCategory = cat
              val nextList = cat?.let { c -> templates.filter { it.category == c } } ?: templates
              if (nextList.isNotEmpty() && selected !in nextList) selected = nextList.first()
            },
            text = { Text(cat?.label ?: "All (${templates.size})") },
          )
        }
      }

      Text("Stack / Framework Template", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        visibleTemplates.forEach { tpl ->
          DevSphereChip(
            label = tpl.framework,
            selected = selected.id == tpl.id,
            onClick = { selected = tpl },
            modifier = Modifier.testTag("template_chip_${tpl.id}"),
          )
        }
      }

      Text("Execution Environment", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("auto" to "Auto Detect", "local" to "On-Device / Browser", "cloud_runner" to "Cloud Runner SDK")
          .forEach { (envId, label) ->
            DevSphereChip(
              label = label,
              selected = selectedEnv == envId,
              onClick = { selectedEnv = envId },
            )
          }
      }

      val pkgOptions = when {
        selected.category == TemplateCategory.WEB -> listOf("npm", "pnpm", "yarn")
        selected.framework.contains("Flutter", true) || selected.language == IdeLanguage.DART -> listOf("pub")
        selected.language == IdeLanguage.KOTLIN || selected.language == IdeLanguage.JAVA -> listOf("gradle", "maven")
        else -> listOfNotNull(selected.defaultPackageManager)
      }
      if (pkgOptions.isNotEmpty()) {
        Text("Package Manager", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          pkgOptions.forEach { mgr ->
            DevSphereChip(
              label = mgr,
              selected = selectedPkgMgr == mgr,
              onClick = { selectedPkgMgr = mgr },
            )
          }
        }
      }

      DevSphereCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(selected.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          Text(selected.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
          Text(
            text = "Starter files: ${selected.files.joinToString(", ") { it.path }}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorAccent,
          )
        }
      }

      PrimaryActionButton(
        text = "Create & Open IDE",
        onClick = {
          onCreate(
            projectName.ifBlank { selected.title },
            projectDesc.ifBlank { selected.subtitle },
            selected,
            selectedEnv,
            selectedPkgMgr,
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("create_workspace_confirm_btn"),
      )
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GitHubImportDialog(
  githubConnected: Boolean,
  accountLabel: String?,
  repos: List<com.example.feature.ide.cloud.GitHubRepoItem>,
  loadingRepos: Boolean,
  onRefreshRepos: () -> Unit,
  onOpenConnect: () -> Unit,
  onDismiss: () -> Unit,
  onImport: (String, String?) -> Unit,
  onCreateRepo: (String, String, Boolean) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var createMode by remember { mutableStateOf(false) }
  var repoInput by remember { mutableStateOf("") }
  var branchInput by remember { mutableStateOf("") }
  var filterQuery by remember { mutableStateOf("") }
  var newRepoName by remember { mutableStateOf("") }
  var newRepoDesc by remember { mutableStateOf("") }
  var newRepoPrivate by remember { mutableStateOf(false) }

  val filteredRepos = remember(repos, filterQuery) {
    val q = filterQuery.trim()
    if (q.isBlank()) repos.take(12)
    else repos.filter { it.fullName.contains(q, ignoreCase = true) }.take(12)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface,
    title = { Text(if (createMode) "Create GitHub Repository" else "Clone / Import from GitHub") },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        if (githubConnected) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            DevSphereChip(label = "Connected: ${accountLabel ?: "GitHub"}", selected = true)
            TextButton(onClick = onRefreshRepos, enabled = !loadingRepos) {
              Text(if (loadingRepos) "Loading..." else "Refresh")
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevSphereChip(
              label = "Clone Repo",
              selected = !createMode,
              onClick = { createMode = false },
              modifier = Modifier.testTag("github_mode_clone_chip"),
            )
            DevSphereChip(
              label = "Create New Repo",
              selected = createMode,
              onClick = { createMode = true },
              modifier = Modifier.testTag("github_mode_create_chip"),
            )
          }
        } else {
          Text(
            text = "Clone any public repo below, or connect your GitHub account (OAuth, no manual tokens) to access private repos & create repositories.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
          OutlinedButton(
            onClick = onOpenConnect,
            modifier = Modifier.fillMaxWidth().testTag("github_dialog_connect_btn"),
          ) {
            Icon(LucideIcons.GitBranch, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Connect GitHub Account")
          }
        }

        if (!createMode) {
          if (githubConnected && repos.isNotEmpty()) {
            OutlinedTextField(
              value = filterQuery,
              onValueChange = { filterQuery = it },
              label = { Text("Filter your repositories") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("github_repo_filter_input"),
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              filteredRepos.forEach { r ->
                DevSphereChip(
                  label = if (r.privateRepo) "${r.fullName} (private)" else r.fullName,
                  selected = repoInput == r.fullName,
                  onClick = {
                    repoInput = r.fullName
                    branchInput = r.defaultBranch
                  },
                )
              }
            }
          }
          OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text("Repository URL or owner/repo *") },
            placeholder = { Text("owner/repo or https://github.com/...") },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("github_repo_input"),
          )
          OutlinedTextField(
            value = branchInput,
            onValueChange = { branchInput = it },
            label = { Text("Branch (optional)") },
            placeholder = { Text("main") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          OutlinedTextField(
            value = newRepoName,
            onValueChange = { newRepoName = it },
            label = { Text("New Repository Name *") },
            placeholder = { Text("devsphere-app") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("github_new_repo_name_input"),
          )
          OutlinedTextField(
            value = newRepoDesc,
            onValueChange = { newRepoDesc = it },
            label = { Text("Description (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevSphereChip(
              label = "Public",
              selected = !newRepoPrivate,
              onClick = { newRepoPrivate = false },
            )
            DevSphereChip(
              label = "Private",
              selected = newRepoPrivate,
              onClick = { newRepoPrivate = true },
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (createMode) {
            onCreateRepo(newRepoName, newRepoDesc, newRepoPrivate)
          } else {
            onImport(repoInput, branchInput.ifBlank { null })
          }
        },
        enabled = if (createMode) newRepoName.isNotBlank() else repoInput.isNotBlank(),
        modifier = Modifier.testTag("github_import_confirm_btn"),
      ) {
        Text(if (createMode) "Create & Clone" else "Clone Repo")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

