package com.example.feature.drive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.network.DriveFileDto
import com.example.feature.drive.GoogleDriveRepository
import com.example.ui.theme.DevSphereTheme

@Composable
fun DriveBrowseTab(
  state: GoogleDriveUiState,
  projects: List<WorkspaceProjectEntity>,
  onSearchChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  onSelectFilter: (DriveBrowseFilter) -> Unit,
  onToggleSharedOnly: () -> Unit,
  onBreadcrumbClick: (com.example.core.network.DriveBreadcrumbDto) -> Unit,
  onOpenFolder: (DriveFileDto) -> Unit,
  onPreviewFile: (DriveFileDto) -> Unit,
  onUploadFileClick: () -> Unit,
  onCreateFolderClick: () -> Unit,
  onDownloadFileClick: (DriveFileDto) -> Unit,
  onImportToProjectClick: (DriveFileDto) -> Unit,
  onRenameClick: (DriveFileDto) -> Unit,
  onMoveClick: (DriveFileDto) -> Unit,
  onShareClick: (DriveFileDto) -> Unit,
  onDeleteClick: (DriveFileDto) -> Unit,
  onUseFolderForBackup: (DriveFileDto) -> Unit,
  onUseFolderForSync: (DriveFileDto) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val visibleFiles = remember(state.files, state.sharedOnly) {
    if (state.sharedOnly) state.files.filter { it.shared || !it.ownedByMe } else state.files
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item(key = "drive_browse_controls") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
          modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = onSearchChange,
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              placeholder = { Text("Search Google Drive files & docs...") },
              leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
              modifier = Modifier.weight(1f).testTag("drive_search_input"),
            )
            OutlinedButton(
              onClick = onSearchSubmit,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_search_btn"),
            ) {
              Text("Find")
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
          ) {
            DriveBrowseFilter.entries.forEach { filter ->
              DevSphereChip(
                label = filter.label,
                selected = state.browseFilter == filter,
                onClick = { onSelectFilter(filter) },
              )
            }
            DevSphereChip(
              label = "Shared",
              selected = state.sharedOnly,
              onClick = onToggleSharedOnly,
            )
          }

          // Breadcrumbs
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
          ) {
            state.breadcrumbs.forEachIndexed { idx, crumb ->
              if (idx > 0) {
                Icon(
                  LucideIcons.ChevronRight,
                  contentDescription = null,
                  tint = colors.colorTextTertiary,
                  modifier = Modifier.size(16.dp),
                )
              }
              TextButton(
                onClick = { onBreadcrumbClick(crumb) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Text(
                  text = crumb.name.ifBlank { "My Drive" },
                  color = if (idx == state.breadcrumbs.lastIndex) colors.colorAccent else colors.colorTextSecondary,
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
              onClick = onUploadFileClick,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("drive_upload_file_btn"),
            ) {
              Icon(LucideIcons.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Upload File")
            }
            OutlinedButton(
              onClick = onCreateFolderClick,
              modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("drive_new_folder_btn"),
            ) {
              Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("New Folder")
            }
          }
        }
      }
    }

    if (state.loadingFiles && state.files.isEmpty()) {
      items(4) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DevSphereSkeletonCard(modifier = Modifier.widthIn(max = 680.dp))
        }
      }
    } else if (visibleFiles.isEmpty()) {
      item(key = "drive_empty") {
        DevSphereEmptyState(
          icon = Icons.Rounded.FolderOpen,
          title = "No matching Drive items",
          message = "Upload workspace files, create folders, or start a Google Doc, Sheet, or Slide.",
        )
      }
    } else {
      items(visibleFiles, key = { it.id }) { file ->
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DriveFileItemCard(
            file = file,
            hasProjects = projects.isNotEmpty(),
            onPrimaryClick = {
              if (file.isFolder) onOpenFolder(file) else onPreviewFile(file)
            },
            onDownload = { onDownloadFileClick(file) },
            onImportToProject = { onImportToProjectClick(file) },
            onRename = { onRenameClick(file) },
            onMove = { onMoveClick(file) },
            onShare = { onShareClick(file) },
            onDelete = { onDeleteClick(file) },
            onUseFolderForBackup = { onUseFolderForBackup(file) },
            onUseFolderForSync = { onUseFolderForSync(file) },
            modifier = Modifier.widthIn(max = 680.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun DriveFileItemCard(
  file: DriveFileDto,
  hasProjects: Boolean,
  onPrimaryClick: () -> Unit,
  onDownload: () -> Unit,
  onImportToProject: () -> Unit,
  onRename: () -> Unit,
  onMove: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
  onUseFolderForBackup: () -> Unit,
  onUseFolderForSync: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val uriHandler = LocalUriHandler.current
  var menuExpanded by remember { mutableStateOf(false) }

  val kindBadge = when {
    file.isFolder -> "Folder"
    file.mimeType == GoogleDriveRepository.MIME_GOOGLE_DOC -> "Google Doc"
    file.mimeType == GoogleDriveRepository.MIME_GOOGLE_SHEET -> "Google Sheet"
    file.mimeType == GoogleDriveRepository.MIME_GOOGLE_SLIDE -> "Google Slides"
    else -> file.mimeType.substringAfterLast('/').uppercase().take(12).ifBlank { "File" }
  }

  val itemIcon = when {
    file.isFolder -> Icons.Rounded.FolderOpen
    file.mimeType.startsWith("application/vnd.google-apps.") -> LucideIcons.FileText
    else -> LucideIcons.FileCode
  }

  DevSphereCard(
    modifier = modifier.testTag("drive_item_${file.id}"),
    onClick = onPrimaryClick,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = itemIcon,
        contentDescription = kindBadge,
        tint = if (file.isFolder) colors.colorAccent else colors.colorTextPrimary,
        modifier = Modifier.size(22.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = file.name,
          style = MaterialTheme.typography.titleSmall,
          color = colors.colorTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(color = colors.colorSurfaceElevated, shape = RoundedCornerShape(6.dp)) {
            Text(
              text = kindBadge,
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorAccent,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          if (file.shared || !file.ownedByMe) {
            Surface(color = colors.colorAccentContainer, shape = RoundedCornerShape(6.dp)) {
              Text(
                text = if (file.ownedByMe) "Shared" else "Shared with me",
                style = MaterialTheme.typography.labelSmall,
                color = colors.colorSuccess,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          if (!file.capabilities.canEdit && !file.isFolder) {
            Text(
              text = "Read-only",
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorTextTertiary,
            )
          }
        }
        file.sizeBytes?.takeIf { it > 0L && !file.isFolder }?.let { bytes ->
          val kb = (bytes / 1024L).coerceAtLeast(1L)
          Text(
            text = "${kb} KB · ${file.modifiedTime?.take(10).orEmpty()}".trim().trimEnd('·').trim(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextTertiary,
          )
        }
      }

      if (!file.webViewLink.isNullOrBlank()) {
        IconButton(
          onClick = { runCatching { uriHandler.openUri(file.webViewLink) } },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            LucideIcons.ExternalLink,
            contentDescription = "Open in Google Drive",
            tint = colors.colorTextSecondary,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Box {
        IconButton(
          onClick = { menuExpanded = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_item_menu_${file.id}"),
        ) {
          Icon(LucideIcons.MoreVertical, contentDescription = "File actions", tint = colors.colorTextPrimary)
        }
        DropdownMenu(
          expanded = menuExpanded,
          onDismissRequest = { menuExpanded = false },
          modifier = Modifier.background(colors.colorSurfaceElevated),
        ) {
          if (!file.isFolder) {
            DropdownMenuItem(
              text = { Text("Preview / Export Text") },
              leadingIcon = { Icon(LucideIcons.Eye, contentDescription = null) },
              onClick = { menuExpanded = false; onPrimaryClick() },
            )
            if (file.capabilities.canDownload) {
              DropdownMenuItem(
                text = { Text("Download to Device") },
                leadingIcon = { Icon(LucideIcons.Download, contentDescription = null) },
                onClick = { menuExpanded = false; onDownload() },
              )
            }
          }
          if (hasProjects) {
            DropdownMenuItem(
              text = { Text(if (file.isFolder) "Import Folder into IDE Project" else "Import into IDE Project") },
              leadingIcon = { Icon(LucideIcons.Code2, contentDescription = null) },
              onClick = { menuExpanded = false; onImportToProject() },
            )
          }
          if (file.isFolder) {
            DropdownMenuItem(
              text = { Text("Use as Backup Folder") },
              leadingIcon = { Icon(LucideIcons.CloudUpload, contentDescription = null) },
              onClick = { menuExpanded = false; onUseFolderForBackup() },
            )
            DropdownMenuItem(
              text = { Text("Bind to Project Sync") },
              leadingIcon = { Icon(LucideIcons.RefreshCw, contentDescription = null) },
              onClick = { menuExpanded = false; onUseFolderForSync() },
            )
          }
          DropdownMenuItem(
            text = { Text(if (file.capabilities.canShare) "Share & Permissions" else "View Permissions (Restricted)") },
            leadingIcon = { Icon(LucideIcons.Share2, contentDescription = null) },
            onClick = { menuExpanded = false; onShare() },
          )
          if (file.capabilities.canRename) {
            DropdownMenuItem(
              text = { Text("Rename") },
              leadingIcon = { Icon(LucideIcons.Pencil, contentDescription = null) },
              onClick = { menuExpanded = false; onRename() },
            )
          }
          if (file.capabilities.canMove) {
            DropdownMenuItem(
              text = { Text("Move to Folder") },
              leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
              onClick = { menuExpanded = false; onMove() },
            )
          }
          if (file.capabilities.canDelete) {
            DropdownMenuItem(
              text = { Text("Delete", color = colors.colorError) },
              leadingIcon = { Icon(LucideIcons.Trash2, contentDescription = null, tint = colors.colorError) },
              onClick = { menuExpanded = false; onDelete() },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriveWorkspaceDocsTab(
  state: GoogleDriveUiState,
  onCreateDoc: (title: String, kind: String, initialContent: String?) -> Unit,
  onPreviewFile: (DriveFileDto) -> Unit,
  onShareFile: (DriveFileDto) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val uriHandler = LocalUriHandler.current
  var showCreateKind by remember { mutableStateOf<String?>(null) }

  val workspaceDocs = remember(state.files) {
    state.files.filter {
      it.mimeType == GoogleDriveRepository.MIME_GOOGLE_DOC ||
        it.mimeType == GoogleDriveRepository.MIME_GOOGLE_SHEET ||
        it.mimeType == GoogleDriveRepository.MIME_GOOGLE_SLIDE
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    item(key = "workspace_creators") {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Create Google Workspace Document", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            Text(
              text = "Draft technical specs, sprint trackers, or pitch decks directly in Google Docs, Sheets, or Slides and attach them to community projects.",
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              PrimaryActionButton(
                text = "New Google Doc",
                onClick = { showCreateKind = "docs" },
                modifier = Modifier.testTag("drive_create_doc_btn"),
              )
              OutlinedButton(
                onClick = { showCreateKind = "sheets" },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_create_sheet_btn"),
              ) {
                Text("New Google Sheet")
              }
              OutlinedButton(
                onClick = { showCreateKind = "slides" },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("drive_create_slides_btn"),
              ) {
                Text("New Google Slides")
              }
            }
          }
        }
      }
    }

    if (workspaceDocs.isEmpty()) {
      item(key = "workspace_docs_empty") {
        DevSphereEmptyState(
          icon = LucideIcons.FileText,
          title = "No Google Docs, Sheets, or Slides in current folder",
          message = "Create a new Workspace document above or browse a different Drive folder.",
        )
      }
    } else {
      items(workspaceDocs, key = { it.id }) { doc ->
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DevSphereCard(modifier = Modifier.widthIn(max = 680.dp), onClick = { onPreviewFile(doc) }) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(LucideIcons.FileText, contentDescription = null, tint = colors.colorAccent)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(doc.name, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                val label = when (doc.mimeType) {
                  GoogleDriveRepository.MIME_GOOGLE_DOC -> "Google Docs"
                  GoogleDriveRepository.MIME_GOOGLE_SHEET -> "Google Sheets"
                  GoogleDriveRepository.MIME_GOOGLE_SLIDE -> "Google Slides"
                  else -> "Workspace"
                }
                Text(
                  text = "$label · ${if (doc.shared) "Shared" else "Private"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.colorTextSecondary,
                )
              }
              IconButton(
                onClick = { onShareFile(doc) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              ) {
                Icon(LucideIcons.Share2, contentDescription = "Share document", tint = colors.colorAccent)
              }
              if (!doc.webViewLink.isNullOrBlank()) {
                IconButton(
                  onClick = { runCatching { uriHandler.openUri(doc.webViewLink) } },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(LucideIcons.ExternalLink, contentDescription = "Open in Google Workspace", tint = colors.colorTextPrimary)
                }
              }
            }
          }
        }
      }
    }
  }

  showCreateKind?.let { kind ->
    var title by remember(kind) { mutableStateOf("") }
    var notes by remember(kind) { mutableStateOf("") }
    val kindName = when (kind) {
      "sheets" -> "Google Sheet"
      "slides" -> "Google Slides"
      else -> "Google Doc"
    }
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showCreateKind = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Create $kindName", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Document Title *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("workspace_doc_name_input"),
          )
          OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Initial starter text / outline (optional)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (title.isNotBlank()) {
              showCreateKind = null
              onCreateDoc(title, kind, notes)
            }
          },
          enabled = title.isNotBlank(),
          modifier = Modifier.testTag("workspace_doc_create_confirm_btn"),
        ) {
          Text("Create", color = colors.colorAccent)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateKind = null }) { Text("Cancel") }
      },
    )
  }
}
