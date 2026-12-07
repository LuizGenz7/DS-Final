package com.example.feature.drive.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.core.database.DriveBackupRecordEntity
import com.example.core.database.DriveSyncBindingEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.datastore.DriveBackupPreferences
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.network.DriveFileDto
import com.example.feature.drive.ConflictResolution
import com.example.feature.drive.GoogleDriveRepository
import com.example.feature.drive.SyncActionType
import com.example.feature.drive.SyncPlanItem
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveBackupsTab(
  state: GoogleDriveUiState,
  projects: List<WorkspaceProjectEntity>,
  backups: List<DriveBackupRecordEntity>,
  backupPrefs: DriveBackupPreferences,
  availableDriveFolders: List<DriveFileDto>,
  onSelectProject: (String) -> Unit,
  onBackupNow: (backupName: String, folderId: String?, folderName: String?) -> Unit,
  onSetDestinationFolder: (folderId: String?, folderName: String?) -> Unit,
  onToggleScheduled: (Boolean) -> Unit,
  onSelectIntervalHours: (Int) -> Unit,
  onRestoreBackup: (DriveBackupRecordEntity) -> Unit,
  onRefreshBackups: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  val activeProject = remember(projects, state.selectedProjectId) {
    projects.firstOrNull { it.id == state.selectedProjectId }
  }
  var backupName by remember(activeProject?.id) {
    mutableStateOf(activeProject?.let { "${it.name.trim().replace(' ', '_')}_backup" }.orEmpty())
  }
  var showFolderPicker by remember { mutableStateOf(false) }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item(key = "backup_project_selector") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("IDE Project to Back Up", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            if (projects.isEmpty()) {
              Text(
                text = "Create or import an IDE project under Code Workspaces first, or restore a previous backup below.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
              )
            } else {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                projects.forEach { proj ->
                  DevSphereChip(
                    label = proj.name,
                    selected = proj.id == activeProject?.id,
                    onClick = { onSelectProject(proj.id) },
                  )
                }
              }

              OutlinedTextField(
                value = backupName,
                onValueChange = { backupName = it },
                label = { Text("Backup Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("drive_backup_name_input"),
              )

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Target Drive Folder", style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                  Text(
                    text = backupPrefs.defaultBackupFolderName ?: "My Drive (root)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.colorAccent,
                  )
                }
                OutlinedButton(
                  onClick = { showFolderPicker = true },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text("Choose Folder")
                }
              }

              Surface(
                color = colors.colorSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(10.dp),
                ) {
                  Icon(LucideIcons.ShieldCheck, contentDescription = null, tint = colors.colorSuccess, modifier = Modifier.size(18.dp))
                  Text(
                    text = "Security policy active: .env files, signing keys, keystores, and build directories are automatically excluded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextSecondary,
                  )
                }
              }

              PrimaryActionButton(
                text = if (state.working) "Backing Up..." else "Back Up Project to Drive",
                loading = state.working,
                enabled = activeProject != null && !state.working && backupName.isNotBlank(),
                onClick = {
                  onBackupNow(
                    backupName,
                    backupPrefs.defaultBackupFolderId,
                    backupPrefs.defaultBackupFolderName,
                  )
                },
                modifier = Modifier.fillMaxWidth().testTag("drive_backup_now_btn"),
              )
            }
          }
        }
      }
    }

    item(key = "backup_schedule_card") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Scheduled Automatic Backups", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Text(
                  text = "Runs periodically via WorkManager when online",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )
              }
              Switch(
                checked = backupPrefs.autoBackupEnabled,
                onCheckedChange = onToggleScheduled,
                modifier = Modifier.testTag("drive_tab_autobackup_switch"),
              )
            }
            if (backupPrefs.autoBackupEnabled) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(6 to "Every 6h", 12 to "Every 12h", 24 to "Daily", 168 to "Weekly").forEach { (h, label) ->
                  DevSphereChip(
                    label = label,
                    selected = backupPrefs.backupIntervalHours == h,
                    onClick = { onSelectIntervalHours(h) },
                  )
                }
              }
              backupPrefs.lastScheduledBackupStatus?.let { status ->
                Text("Status: $status", style = MaterialTheme.typography.labelSmall, color = colors.colorTextTertiary)
              }
            }
          }
        }
      }
    }

    item(key = "backup_history_header") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Backup History", style = MaterialTheme.typography.titleSmall, color = colors.colorTextSecondary)
          TextButton(onClick = onRefreshBackups) {
            Icon(LucideIcons.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Refresh")
          }
        }
      }
    }

    if (backups.isEmpty()) {
      item(key = "backups_empty") {
        DevSphereEmptyState(
          icon = LucideIcons.History,
          title = "No Google Drive backups yet",
          message = "Create a manual or scheduled backup to safeguard your IDE project history.",
        )
      }
    } else {
      items(backups, key = { it.id }) { backup ->
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(LucideIcons.History, contentDescription = null, tint = colors.colorAccent)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(backup.backupName, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Text(
                  text = "${backup.projectName} · ${backup.fileCount} files · ${backup.triggerType.replaceFirstChar { it.uppercase() }}",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )
                Text(
                  text = buildString {
                    append(if (backup.createdAtIso.isNotBlank()) TimeUtils.relativeShort(backup.createdAtIso) else "Saved locally")
                    if (!backup.driveFolderName.isNullOrBlank()) append(" · Folder: ${backup.driveFolderName}")
                    if (backup.excludedSecretCount > 0) append(" · ${backup.excludedSecretCount} secrets excluded")
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.colorTextTertiary,
                )
              }
              OutlinedButton(
                onClick = { onRestoreBackup(backup) },
                enabled = !state.working,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_restore_btn_${backup.id}"),
              ) {
                Text("Restore")
              }
            }
          }
        }
      }
    }
  }

  if (showFolderPicker) {
    AlertDialog(
      onDismissRequest = { showFolderPicker = false },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Choose Backup Folder", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          TextButton(
            onClick = {
              showFolderPicker = false
              onSetDestinationFolder(null, "My Drive (root)")
            },
          ) {
            Text("My Drive (root)")
          }
          availableDriveFolders.forEach { folder ->
            TextButton(
              onClick = {
                showFolderPicker = false
                onSetDestinationFolder(folder.id, folder.name)
              },
            ) {
              Text(folder.name)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showFolderPicker = false }) { Text("Close") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveSyncTab(
  state: GoogleDriveUiState,
  projects: List<WorkspaceProjectEntity>,
  projectFolders: List<String>,
  syncBinding: DriveSyncBindingEntity?,
  availableDriveFolders: List<DriveFileDto>,
  onSelectProject: (String) -> Unit,
  onBindFolder: (DriveFileDto) -> Unit,
  onToggleSyncFolder: (String) -> Unit,
  onClearSyncFolders: () -> Unit,
  onUnbindFolder: () -> Unit,
  onCheckChanges: () -> Unit,
  onResolveConflict: (String, ConflictResolution) -> Unit,
  onApplySync: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var showBindFolderDialog by remember { mutableStateOf(false) }

  val selectedFolders = remember(syncBinding?.selectedFoldersJson) {
    syncBinding?.let { GoogleDriveRepository.parseFolderList(it.selectedFoldersJson) } ?: emptySet()
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item(key = "sync_header_card") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Two-Way Project Folder Synchronization", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            Text(
              text = "Sync selected project folders with Google Drive while preserving Git/Daytona/E2B workflows. Newer files are never silently overwritten.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )

            if (projects.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                projects.forEach { proj ->
                  DevSphereChip(
                    label = proj.name,
                    selected = proj.id == state.selectedProjectId,
                    onClick = { onSelectProject(proj.id) },
                  )
                }
              }
            }

            HorizontalDivider(color = colors.colorDivider)

            if (syncBinding == null) {
              PrimaryActionButton(
                text = "Bind Drive Folder for Sync",
                enabled = state.selectedProjectId != null,
                onClick = { showBindFolderDialog = true },
                modifier = Modifier.fillMaxWidth().testTag("drive_sync_bind_btn"),
              )
            } else {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Bound Folder: ${syncBinding.driveFolderName}", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  Text(syncBinding.lastSyncStatus, style = MaterialTheme.typography.labelSmall, color = colors.colorAccent)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  OutlinedButton(onClick = { showBindFolderDialog = true }) { Text("Change") }
                  OutlinedButton(onClick = onUnbindFolder) { Text("Unbind", color = colors.colorError) }
                }
              }

              if (projectFolders.isNotEmpty()) {
                Text("Project Folders to Synchronize", style = MaterialTheme.typography.labelLarge, color = colors.colorTextPrimary)
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  DevSphereChip(
                    label = "Entire Project",
                    selected = selectedFolders.isEmpty(),
                    onClick = onClearSyncFolders,
                  )
                  projectFolders.forEach { folderPath ->
                    DevSphereChip(
                      label = folderPath,
                      selected = folderPath in selectedFolders,
                      onClick = { onToggleSyncFolder(folderPath) },
                    )
                  }
                }
              }

              if (state.working && state.syncProgressText != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  LinearProgressIndicator(
                    progress = { state.syncProgressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.colorAccent,
                  )
                  Text(state.syncProgressText, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                }
              }

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                  onClick = onCheckChanges,
                  enabled = !state.working,
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("drive_sync_check_btn"),
                ) {
                  Text("Check Changes")
                }
                PrimaryActionButton(
                  text = "Apply Sync",
                  loading = state.working,
                  enabled = !state.working && state.syncPlan?.hasChanges == true,
                  onClick = onApplySync,
                  modifier = Modifier.weight(1f).testTag("drive_sync_apply_btn"),
                )
              }
            }
          }
        }
      }
    }

    val plan = state.syncPlan
    if (plan != null) {
      item(key = "sync_summary_banner") {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Sync Plan: ${plan.uploadCount} upload · ${plan.downloadCount} download · ${plan.conflictCount} conflict(s) · ${plan.inSyncCount} up to date",
                style = MaterialTheme.typography.titleSmall,
                color = colors.colorTextPrimary,
              )
              if (plan.excludedSecretPaths.isNotEmpty() || plan.excludedBuildPaths.isNotEmpty()) {
                Text(
                  text = "Excluded ${plan.excludedSecretPaths.size} secret/.env files & ${plan.excludedBuildPaths.size} build artifacts.",
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.colorSuccess,
                )
              }
              if (plan.conflictCount > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Icon(LucideIcons.AlertTriangle, contentDescription = null, tint = colors.colorError, modifier = Modifier.size(16.dp))
                  Text(
                    text = "Choose how to resolve each conflict below. Unresolved conflicts will NOT be overwritten.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorError,
                  )
                }
              }
            }
          }
        }
      }

      val actionable = plan.actionableItems
      if (actionable.isEmpty()) {
        item(key = "sync_all_clean") {
          DevSphereEmptyState(
            icon = LucideIcons.CheckCircle2,
            title = "Workspace & Google Drive are in sync",
            message = "No local or remote edits detected in the selected folders.",
          )
        }
      } else {
        items(actionable, key = { it.localPath }) { item ->
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SyncPlanItemCard(
              item = item,
              chosenResolution = state.conflictResolutions[item.localPath],
              onResolveConflict = { res -> onResolveConflict(item.localPath, res) },
              modifier = Modifier.widthIn(max = 680.dp),
            )
          }
        }
      }
    }
  }

  if (showBindFolderDialog) {
    AlertDialog(
      onDismissRequest = { showBindFolderDialog = false },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Select Google Drive Folder", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          if (availableDriveFolders.isEmpty()) {
            Text(
              text = "No folders loaded yet. Create or browse a folder in the Browse tab first.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
          } else {
            availableDriveFolders.forEach { folder ->
              TextButton(
                onClick = {
                  showBindFolderDialog = false
                  onBindFolder(folder)
                },
              ) {
                Text(folder.name)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showBindFolderDialog = false }) { Text("Close") }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncPlanItemCard(
  item: SyncPlanItem,
  chosenResolution: ConflictResolution?,
  onResolveConflict: (ConflictResolution) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val isConflict = item.action == SyncActionType.CONFLICT
  val badge = when (item.action) {
    SyncActionType.UPLOAD_NEW -> "Upload New"
    SyncActionType.UPLOAD_LOCAL_MODIFIED -> "Upload Local Edit"
    SyncActionType.DOWNLOAD_NEW -> "Download New"
    SyncActionType.DOWNLOAD_REMOTE_MODIFIED -> "Download Drive Edit"
    SyncActionType.CONFLICT -> "Conflict"
    SyncActionType.IN_SYNC -> "In Sync"
  }

  DevSphereCard(modifier = modifier.testTag("drive_sync_item_${item.localPath}")) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = item.localPath,
          style = MaterialTheme.typography.titleSmall,
          color = colors.colorTextPrimary,
          modifier = Modifier.weight(1f),
        )
        Surface(
          color = if (isConflict) colors.colorError.copy(alpha = 0.14f) else colors.colorAccentContainer,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = if (isConflict) colors.colorError else colors.colorAccent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
      Text(item.reason, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)

      if (isConflict) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          DevSphereChip(
            label = "Keep Local & Upload",
            selected = chosenResolution == ConflictResolution.KEEP_LOCAL,
            onClick = { onResolveConflict(ConflictResolution.KEEP_LOCAL) },
            modifier = Modifier.testTag("conflict_keep_local_${item.localPath}"),
          )
          DevSphereChip(
            label = "Keep Drive & Download",
            selected = chosenResolution == ConflictResolution.KEEP_REMOTE,
            onClick = { onResolveConflict(ConflictResolution.KEEP_REMOTE) },
            modifier = Modifier.testTag("conflict_keep_remote_${item.localPath}"),
          )
          DevSphereChip(
            label = "Keep Both (Rename Local)",
            selected = chosenResolution == ConflictResolution.KEEP_BOTH,
            onClick = { onResolveConflict(ConflictResolution.KEEP_BOTH) },
            modifier = Modifier.testTag("conflict_keep_both_${item.localPath}"),
          )
        }
      }
    }
  }
}
