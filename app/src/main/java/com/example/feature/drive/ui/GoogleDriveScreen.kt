package com.example.feature.drive.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.DriveBackupRecordEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.network.DriveFileDto
import com.example.ui.theme.DevSphereTheme

@Composable
fun GoogleDriveScreen(
  viewModel: GoogleDriveViewModel,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenIdeProject: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val driveStatus by viewModel.driveStatus.collectAsStateWithLifecycle()
  val projects by viewModel.projects.collectAsStateWithLifecycle()
  val backupPrefs by viewModel.backupPrefs.collectAsStateWithLifecycle()
  val backups by viewModel.backups.collectAsStateWithLifecycle()
  val syncBinding by viewModel.syncBinding.collectAsStateWithLifecycle()
  val projectFolders by viewModel.selectedProjectFolders.collectAsStateWithLifecycle()
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  var showCreateFolderDialog by remember { mutableStateOf(false) }
  var renamingFile by remember { mutableStateOf<DriveFileDto?>(null) }
  var movingFile by remember { mutableStateOf<DriveFileDto?>(null) }
  var deletingFile by remember { mutableStateOf<DriveFileDto?>(null) }
  var importingFile by remember { mutableStateOf<DriveFileDto?>(null) }
  var restoringBackup by remember { mutableStateOf<DriveBackupRecordEntity?>(null) }
  var pendingDownloadFile by remember { mutableStateOf<DriveFileDto?>(null) }
  var showOAuthDialog by remember { mutableStateOf(false) }

  val uploadFileLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) viewModel.uploadDeviceUri(uri)
  }

  val downloadFileLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("*/*"),
  ) { uri ->
    val target = pendingDownloadFile
    pendingDownloadFile = null
    if (uri != null && target != null) {
      viewModel.downloadFileToUri(target, uri)
    }
  }

  LaunchedEffect(state.bannerNotice) {
    state.bannerNotice?.let { msg ->
      onShowMessage(msg)
      viewModel.clearBanner()
    }
  }

  val availableFolders = remember(state.files) {
    state.files.filter { it.isFolder }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(
      title = "Google Drive & Workspace",
      onBackClick = onBack,
      actions = {
        if (driveStatus.connected) {
          IconButton(
            onClick = { viewModel.refreshAll() },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_refresh_top_btn"),
          ) {
            Icon(LucideIcons.RefreshCw, contentDescription = "Refresh Drive", tint = colors.colorTextPrimary)
          }
        }
      },
    )

    if (!isOnline) {
      Surface(color = colors.colorSurfaceElevated, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(LucideIcons.CloudOff, contentDescription = null, tint = colors.colorTextSecondary, modifier = Modifier.size(16.dp))
          Text(
            text = "Offline — cached Drive backup history & sync settings remain available.",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextSecondary,
          )
        }
      }
    }

    if (state.working || state.loadingFiles || state.oauthBusy) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.colorAccent)
    }

    state.errorMessage?.let { err ->
      Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        DevSphereInlineError(message = err, onRetry = { viewModel.clearError(); viewModel.refreshAll() })
      }
    }

    if (!driveStatus.connected || driveStatus.authExpired) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(16.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
        DevSphereCard(modifier = Modifier.widthIn(max = 600.dp)) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Icon(
                imageVector = if (driveStatus.authExpired) LucideIcons.AlertTriangle else LucideIcons.CloudUpload,
                contentDescription = null,
                tint = if (driveStatus.authExpired) colors.colorError else colors.colorAccent,
                modifier = Modifier.size(28.dp),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (driveStatus.authExpired) "Google Drive Authorization Expired" else "Connect Google Drive",
                  style = MaterialTheme.typography.titleMedium,
                  color = colors.colorTextPrimary,
                )
                Text(
                  text = if (driveStatus.authExpired) {
                    "Your Google authorization expired or was revoked. Reconnect your Google account to resume backups, sync, and Workspace documents."
                  } else {
                    "Authorize DevSphere via Google's official OAuth screen to browse Drive, create Google Docs/Sheets/Slides, back up IDE projects, and sync folders safely."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )
              }
            }

            if (!driveStatus.email.isNullOrBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .background(colors.colorSurfaceElevated, RoundedCornerShape(12.dp))
                  .padding(10.dp),
              ) {
                DevSphereAvatar(
                  displayName = driveStatus.displayName ?: driveStatus.email ?: "Google",
                  imageUrl = driveStatus.avatarUrl,
                  size = 36.dp,
                )
                Column {
                  driveStatus.displayName?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary) }
                  Text(driveStatus.email.orEmpty(), style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                }
              }
            }

            PrimaryActionButton(
              text = if (driveStatus.authExpired) "Reconnect Google Drive" else "Connect with Google OAuth",
              loading = state.oauthBusy,
              onClick = { showOAuthDialog = true },
              modifier = Modifier.fillMaxWidth().testTag("drive_screen_connect_btn"),
            )
          }
        }
      }
    } else {
      // Compact connected account bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.colorSurface)
          .padding(horizontal = 16.dp, vertical = 8.dp),
      ) {
        DevSphereAvatar(
          displayName = driveStatus.displayName ?: driveStatus.email ?: "Google Drive",
          imageUrl = driveStatus.avatarUrl,
          size = 30.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = driveStatus.displayName?.takeIf { it.isNotBlank() } ?: driveStatus.email ?: "Google Drive Linked",
            style = MaterialTheme.typography.labelLarge,
            color = colors.colorTextPrimary,
          )
          driveStatus.email?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
          }
        }
        TextButton(onClick = { viewModel.disconnectDrive() }) {
          Text("Disconnect", color = colors.colorError)
        }
      }

      val tabTitles = listOf("Browse", "Workspace", "Backups", "Sync")
      ScrollableTabRow(
        selectedTabIndex = state.activeTab.coerceIn(0, tabTitles.lastIndex),
        containerColor = colors.colorSurface,
        contentColor = colors.colorAccent,
        edgePadding = 12.dp,
      ) {
        tabTitles.forEachIndexed { idx, label ->
          Tab(
            selected = state.activeTab == idx,
            onClick = { viewModel.selectTab(idx) },
            text = { Text(label) },
            modifier = Modifier.testTag("drive_tab_$idx"),
          )
        }
      }

      when (state.activeTab) {
        0 -> DriveBrowseTab(
          state = state,
          projects = projects,
          onSearchChange = viewModel::updateSearchQuery,
          onSearchSubmit = { viewModel.loadFolder(state.currentFolderId) },
          onSelectFilter = viewModel::setBrowseFilter,
          onToggleSharedOnly = viewModel::toggleSharedOnly,
          onBreadcrumbClick = viewModel::navigateBreadcrumb,
          onOpenFolder = viewModel::openFolder,
          onPreviewFile = viewModel::openPreview,
          onUploadFileClick = { uploadFileLauncher.launch(arrayOf("*/*")) },
          onCreateFolderClick = { showCreateFolderDialog = true },
          onDownloadFileClick = { file ->
            pendingDownloadFile = file
            downloadFileLauncher.launch(file.name)
          },
          onImportToProjectClick = { importingFile = it },
          onRenameClick = { renamingFile = it },
          onMoveClick = { movingFile = it },
          onShareClick = viewModel::openPermissions,
          onDeleteClick = { deletingFile = it },
          onUseFolderForBackup = { folder ->
            viewModel.setBackupDestinationFolder(folder.id, folder.name)
            viewModel.selectTab(2)
          },
          onUseFolderForSync = { folder ->
            viewModel.bindProjectToDriveFolder(folder)
            viewModel.selectTab(3)
          },
        )
        1 -> DriveWorkspaceDocsTab(
          state = state,
          onCreateDoc = { title, kind, content -> viewModel.createWorkspaceDocument(title, kind, content) },
          onPreviewFile = viewModel::openPreview,
          onShareFile = viewModel::openPermissions,
        )
        2 -> DriveBackupsTab(
          state = state,
          projects = projects,
          backups = backups,
          backupPrefs = backupPrefs,
          availableDriveFolders = availableFolders,
          onSelectProject = { viewModel.selectProject(it) },
          onBackupNow = { name, folderId, folderName -> viewModel.requestBackup(name, folderId, folderName) },
          onSetDestinationFolder = { id, name -> viewModel.setBackupDestinationFolder(id, name) },
          onToggleScheduled = viewModel::setScheduledBackupEnabled,
          onSelectIntervalHours = viewModel::setScheduledBackupInterval,
          onRestoreBackup = { restoringBackup = it },
          onRefreshBackups = viewModel::refreshBackups,
        )
        3 -> DriveSyncTab(
          state = state,
          projects = projects,
          projectFolders = projectFolders,
          syncBinding = syncBinding,
          availableDriveFolders = availableFolders,
          onSelectProject = { viewModel.selectProject(it) },
          onBindFolder = viewModel::bindProjectToDriveFolder,
          onToggleSyncFolder = viewModel::toggleSyncFolderSelection,
          onClearSyncFolders = viewModel::clearSyncFolderSelection,
          onUnbindFolder = viewModel::unbindSyncFolder,
          onCheckChanges = viewModel::analyzeProjectSync,
          onResolveConflict = viewModel::setConflictResolution,
          onApplySync = viewModel::applyProjectSync,
        )
      }
    }
  }

  // OAuth LoginHint dialog
  if (showOAuthDialog) {
    var hint by remember { mutableStateOf(driveStatus.email.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showOAuthDialog = false },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Authorize Google Drive", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "DevSphere uses Google's official OAuth screen. Select any Google account you want to connect; access tokens stay securely on the server.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
          OutlinedTextField(
            value = hint,
            onValueChange = { hint = it },
            label = { Text("Google account email hint (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showOAuthDialog = false
            viewModel.startOAuth(hint) { url ->
              runCatching {
                context.startActivity(
                  Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
              }.onFailure {
                onShowMessage("Unable to open browser for Google sign-in.")
              }
            }
          },
        ) {
          Text("Continue to Google", color = colors.colorAccent)
        }
      },
      dismissButton = {
        TextButton(onClick = { showOAuthDialog = false }) { Text("Cancel") }
      },
    )
  }

  // Create Folder dialog
  if (showCreateFolderDialog) {
    var folderName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showCreateFolderDialog = false },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Create Drive Folder", color = colors.colorTextPrimary) },
      text = {
        OutlinedTextField(
          value = folderName,
          onValueChange = { folderName = it },
          label = { Text("Folder Name *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("drive_create_folder_input"),
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showCreateFolderDialog = false
            viewModel.createFolder(folderName)
          },
          enabled = folderName.isNotBlank(),
        ) { Text("Create", color = colors.colorAccent) }
      },
      dismissButton = {
        TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") }
      },
    )
  }

  // Preview Dialog
  state.previewFile?.let { file ->
    AlertDialog(
      onDismissRequest = viewModel::closePreview,
      containerColor = colors.colorSurfaceElevated,
      title = { Text(file.name, color = colors.colorTextPrimary) },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (state.loadingPreview) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          } else {
            val content = state.previewContent?.textContent
            if (!content.isNullOrBlank()) {
              Surface(color = colors.colorSurface, shape = RoundedCornerShape(8.dp)) {
                Text(
                  text = content,
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                  color = colors.colorTextPrimary,
                  modifier = Modifier.padding(10.dp).horizontalScroll(rememberScrollState()),
                )
              }
            } else {
              Text(
                text = "Binary or non-text Drive file (${file.mimeType}). Download to inspect or open in Google Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
              )
            }
          }
        }
      },
      confirmButton = {
        if (!file.webViewLink.isNullOrBlank()) {
          TextButton(onClick = { runCatching { uriHandler.openUri(file.webViewLink) } }) {
            Text("Open in Drive", color = colors.colorAccent)
          }
        }
        TextButton(onClick = viewModel::closePreview) { Text("Close") }
      },
    )
  }

  // Share & Permissions Dialog
  state.permissionsFile?.let { file ->
    var inviteEmail by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("reader") }
    AlertDialog(
      onDismissRequest = viewModel::closePermissions,
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Share & Permissions", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(file.name, style = MaterialTheme.typography.titleSmall, color = colors.colorAccent)
          if (state.loadingPermissions) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }
          state.permissionsList?.items?.forEach { perm ->
            Text(
              text = "• ${perm.displayName ?: perm.emailAddress ?: perm.type} (${perm.role})",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
          }
          if (file.capabilities.canShare) {
            HorizontalDivider(color = colors.colorDivider)
            OutlinedTextField(
              value = inviteEmail,
              onValueChange = { inviteEmail = it },
              label = { Text("Collaborator Email") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DevSphereChip(label = "Viewer", selected = selectedRole == "reader", onClick = { selectedRole = "reader" })
              DevSphereChip(label = "Commenter", selected = selectedRole == "commenter", onClick = { selectedRole = "commenter" })
              DevSphereChip(label = "Editor", selected = selectedRole == "writer", onClick = { selectedRole = "writer" })
            }
            OutlinedButton(
              onClick = { viewModel.shareFile(file, null, "reader", "anyone") },
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
            ) {
              Text("Allow Anyone With Link to View")
            }
          } else {
            Text(
              text = "Sharing is restricted by the file owner (${file.ownerEmail ?: "Owner"}).",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorError,
            )
          }
        }
      },
      confirmButton = {
        if (file.capabilities.canShare) {
          TextButton(
            onClick = {
              if (inviteEmail.isNotBlank()) {
                viewModel.shareFile(file, inviteEmail, selectedRole, "user")
                inviteEmail = ""
              }
            },
            enabled = inviteEmail.isNotBlank(),
          ) { Text("Share", color = colors.colorAccent) }
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::closePermissions) { Text("Close") }
      },
    )
  }

  // Rename Dialog
  renamingFile?.let { target ->
    var newName by remember(target.id) { mutableStateOf(target.name) }
    AlertDialog(
      onDismissRequest = { renamingFile = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Rename Drive Item", color = colors.colorTextPrimary) },
      text = {
        OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("New Name") }, singleLine = true)
      },
      confirmButton = {
        TextButton(
          onClick = { renamingFile = null; viewModel.renameFile(target, newName) },
          enabled = newName.isNotBlank(),
        ) { Text("Rename", color = colors.colorAccent) }
      },
      dismissButton = { TextButton(onClick = { renamingFile = null }) { Text("Cancel") } },
    )
  }

  // Move Dialog
  movingFile?.let { target ->
    AlertDialog(
      onDismissRequest = { movingFile = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Move '${target.name}'", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          val dests = availableFolders.filter { it.id != target.id }
          if (dests.isEmpty()) {
            Text("No destination folders in current directory.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
          } else {
            dests.forEach { folder ->
              TextButton(onClick = { movingFile = null; viewModel.moveFile(target, folder.id) }) {
                Text("Move into ${folder.name}")
              }
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { movingFile = null }) { Text("Close") } },
    )
  }

  // Delete Confirmation
  deletingFile?.let { target ->
    AlertDialog(
      onDismissRequest = { deletingFile = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Delete '${target.name}'?", color = colors.colorTextPrimary) },
      text = { Text("This will remove the item from Google Drive.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary) },
      confirmButton = {
        TextButton(onClick = { deletingFile = null; viewModel.deleteFile(target) }) {
          Text("Delete", color = colors.colorError)
        }
      },
      dismissButton = { TextButton(onClick = { deletingFile = null }) { Text("Cancel") } },
    )
  }

  // Import into IDE Project Dialog
  importingFile?.let { target ->
    var chosenProjectId by remember(target.id) { mutableStateOf(state.selectedProjectId ?: projects.firstOrNull()?.id.orEmpty()) }
    var subfolder by remember(target.id) { mutableStateOf(if (target.isFolder) target.name else "") }
    AlertDialog(
      onDismissRequest = { importingFile = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Import to DevSphere IDE", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Importing '${target.name}' into workspace project:", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
          projects.forEach { proj ->
            DevSphereChip(
              label = proj.name,
              selected = chosenProjectId == proj.id,
              onClick = { chosenProjectId = proj.id },
            )
          }
          OutlinedTextField(
            value = subfolder,
            onValueChange = { subfolder = it },
            label = { Text("Target Subfolder (optional)") },
            placeholder = { Text("e.g. docs or src/imported") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            importingFile = null
            if (chosenProjectId.isNotBlank()) {
              viewModel.importIntoIdeProject(target, chosenProjectId, subfolder) { pid ->
                onOpenIdeProject(pid)
              }
            }
          },
          enabled = chosenProjectId.isNotBlank(),
        ) { Text("Import & Open IDE", color = colors.colorAccent) }
      },
      dismissButton = { TextButton(onClick = { importingFile = null }) { Text("Cancel") } },
    )
  }

  // Backup Overwrite Warning Dialog (CRITICAL policy requirement)
  state.pendingBackupOverwrite?.let { pending ->
    AlertDialog(
      onDismissRequest = viewModel::dismissOverwriteWarning,
      containerColor = colors.colorSurfaceElevated,
      title = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(LucideIcons.AlertTriangle, contentDescription = null, tint = colors.colorError)
          Text("Overwrite Existing Backup?", color = colors.colorTextPrimary)
        }
      },
      text = {
        Text(
          text = "A backup named '${pending.backupName}' already exists (${pending.existingBackup.fileCount} files). Overwriting will replace that Drive backup file with your current workspace snapshot.",
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = viewModel::confirmOverwriteBackup,
          modifier = Modifier.testTag("drive_confirm_overwrite_backup_btn"),
        ) {
          Text("Overwrite Backup", color = colors.colorError)
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::dismissOverwriteWarning) { Text("Cancel") }
      },
    )
  }

  // Restore Backup Dialog
  restoringBackup?.let { backup ->
    var restoreAsNew by remember(backup.id) { mutableStateOf(true) }
    var newProjName by remember(backup.id) { mutableStateOf("${backup.projectName} (Restored)") }
    var selectedTargetId by remember(backup.id) { mutableStateOf(state.selectedProjectId ?: projects.firstOrNull()?.id) }
    AlertDialog(
      onDismissRequest = { restoringBackup = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Restore Backup '${backup.backupName}'", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Restoring ${backup.fileCount} files from Google Drive. Existing .env secrets remain untouched.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DevSphereChip(label = "Create New Project", selected = restoreAsNew, onClick = { restoreAsNew = true })
            if (projects.isNotEmpty()) {
              DevSphereChip(label = "Merge Existing", selected = !restoreAsNew, onClick = { restoreAsNew = false })
            }
          }
          if (restoreAsNew) {
            OutlinedTextField(
              value = newProjName,
              onValueChange = { newProjName = it },
              label = { Text("New Project Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            projects.forEach { proj ->
              DevSphereChip(
                label = proj.name,
                selected = selectedTargetId == proj.id,
                onClick = { selectedTargetId = proj.id },
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            restoringBackup = null
            viewModel.restoreBackup(
              backupId = backup.id,
              intoExistingProjectId = if (restoreAsNew) null else selectedTargetId,
              newProjectName = if (restoreAsNew) newProjName else null,
            ) { restoredProj ->
              onOpenIdeProject(restoredProj.id)
            }
          },
        ) {
          Text("Restore & Open", color = colors.colorAccent)
        }
      },
      dismissButton = {
        TextButton(onClick = { restoringBackup = null }) { Text("Cancel") }
      },
    )
  }
}
