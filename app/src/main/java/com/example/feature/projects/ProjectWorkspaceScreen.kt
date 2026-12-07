package com.example.feature.projects

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.common.TimeUtils
import com.example.core.database.JsonCodec
import com.example.core.database.ProjectMembershipStatus
import com.example.core.designsystem.AudioWaveformPlayerCard
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LiquidGlassCapsule
import com.example.core.designsystem.LiquidGlassMessageInput
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.designsystem.ReactionBar
import com.example.core.media.AudioWaveformExtractor
import com.example.core.network.CloudinaryUploader
import com.example.core.network.MediaAttachmentDto
import com.example.core.security.AuthSessionMetadata
import com.example.feature.drive.GoogleDriveRepository
import com.example.feature.drive.ui.DriveAttachmentPickerDialog
import com.example.feature.home.PendingAudioAttachment
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.launch

@Composable
fun ProjectWorkspaceScreen(
  viewModel: ProjectWorkspaceViewModel,
  googleDriveRepository: GoogleDriveRepository? = null,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenCodeIde: (com.example.core.database.ProjectEntity) -> Unit = {},
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val project by viewModel.project.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  var showAddResourceDialog by remember { mutableStateOf(false) }
  var showDriveResourcePicker by remember { mutableStateOf(false) }
  var pendingDocumentUri by remember { mutableStateOf<Uri?>(null) }
  var pendingDocumentName by remember { mutableStateOf("") }

  val resourceDocPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      val (name, size) = queryDocumentMeta(context, uri)
      if (size > CloudinaryUploader.MAX_MEDIA_OR_DOC_BYTES) {
        onShowMessage("Document exceeds the 15 MB upload limit.")
      } else {
        pendingDocumentName = name.ifBlank { "Project Document" }
        pendingDocumentUri = uri
      }
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = project?.title?.let { "$it · Workspace" } ?: "Workspace",
      isScrolled = true,
      onBackClick = onBack,
      actions = {
        project?.takeIf { it.membershipStatus.isMember() }?.let { activeProj ->
          IconButton(
            onClick = { onOpenCodeIde(activeProj) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("workspace_open_code_ide_btn"),
          ) {
            Icon(LucideIcons.Terminal, contentDescription = "Open in Code IDE", tint = colors.colorAccent)
          }
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    val p = project
    if (p == null && state.loading) {
      Column(
        modifier = Modifier
          .navigationBarsPadding()
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        DevSphereSkeletonCard()
        DevSphereSkeletonCard()
      }
      return
    }

    if (p == null || !p.membershipStatus.isMember()) {
      DevSphereEmptyState(
        icon = LucideIcons.Lock,
        title = "Workspace Access Required",
        message = "Only active team members (Owner, Admin, or accepted Contributors) can access this workspace.",
        actionLabel = "Go Back",
        onAction = onBack,
        modifier = Modifier.navigationBarsPadding(),
      )
      return
    }

    val isAdminOrOwner = p.membershipStatus.isAdminOrOwner()
    val tabs = buildList {
      add("Updates")
      add("Discussions")
      add("Team (${state.members.size})")
      add("Resources")
      if (isAdminOrOwner) {
        add("Applications (${state.applications.size})")
        add("Settings")
      }
    }

    val safeTab = state.activeTab.coerceIn(0, tabs.lastIndex)

    ScrollableTabRow(
      selectedTabIndex = safeTab,
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      contentColor = colors.colorAccent,
      edgePadding = 12.dp,
    ) {
      tabs.forEachIndexed { index, label ->
        Tab(
          selected = safeTab == index,
          onClick = { viewModel.selectTab(index) },
          text = { Text(label, style = MaterialTheme.typography.labelLarge) },
          modifier = Modifier.testTag("workspace_tab_$index"),
        )
      }
    }

    state.errorMessage?.let { msg ->
      Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        DevSphereInlineError(message = msg, onRetry = viewModel::refreshAll)
      }
    }

    when (safeTab) {
      0 -> {
        WorkspacePostTab(
          items = state.updates,
          placeholder = "Share a milestone, voice note, or document...",
          buttonTag = "workspace_post_update_btn",
          submitting = state.submitting,
          emptyTitle = "No project updates yet",
          emptyMessage = "Post milestones, voice updates, release notes, or Drive documents so contributors stay aligned.",
          googleDriveRepository = googleDriveRepository,
          onSubmit = { text, docUri, audioAtt, driveAtt ->
            viewModel.publishUpdateOrDiscussion(text, "progress", true, docUri, audioAtt, driveAtt, onShowMessage)
          },
          onToggleReaction = { id, emoji -> viewModel.toggleDiscussionReaction(id, emoji, onShowMessage) },
          onOpenProfile = onOpenProfile,
          onShowMessage = onShowMessage,
        )
      }
      1 -> {
        WorkspacePostTab(
          items = state.discussions,
          placeholder = "Start a technical discussion, voice note, or attach a document...",
          buttonTag = "workspace_post_discussion_btn",
          submitting = state.submitting,
          emptyTitle = "No team discussions yet",
          emptyMessage = "Kick off implementation decisions, voice notes, task coordination, or Drive design docs.",
          googleDriveRepository = googleDriveRepository,
          onSubmit = { text, docUri, audioAtt, driveAtt ->
            viewModel.publishUpdateOrDiscussion(text, "architecture", false, docUri, audioAtt, driveAtt, onShowMessage)
          },
          onToggleReaction = { id, emoji -> viewModel.toggleDiscussionReaction(id, emoji, onShowMessage) },
          onOpenProfile = onOpenProfile,
          onShowMessage = onShowMessage,
        )
      }
      2 -> {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        ) {
          items(state.members, key = { it.userId }) { member ->
            var roleMenuExpanded by remember { mutableStateOf(false) }
            val isSelf = member.userId == sessionMetadata?.accountId
            DevSphereCard {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onOpenProfile(member.username) }
                  .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                DevSphereAvatar(member.avatarUrl, member.displayName.ifBlank { member.username }, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = member.displayName.ifBlank { member.username },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.colorTextPrimary,
                  )
                  Text(
                    text = "@${member.username}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextSecondary,
                  )
                }
                Box {
                  DevSphereChip(
                    label = member.role.replaceFirstChar { it.uppercase() },
                    selected = member.role.equals("owner", true) || member.role.equals("admin", true),
                    onClick = if (isAdminOrOwner && !member.role.equals("owner", true)) {
                      { roleMenuExpanded = true }
                    } else null,
                  )
                  DropdownMenu(
                    expanded = roleMenuExpanded,
                    onDismissRequest = { roleMenuExpanded = false },
                    modifier = Modifier.background(colors.colorSurfaceElevated),
                  ) {
                    listOf("admin", "contributor", "viewer").forEach { role ->
                      DropdownMenuItem(
                        text = { Text("Set as ${role.replaceFirstChar { it.uppercase() }}") },
                        onClick = {
                          roleMenuExpanded = false
                          viewModel.updateMemberRole(member.userId, role, onShowMessage)
                        },
                      )
                    }
                    if (!isSelf) {
                      DropdownMenuItem(
                        text = { Text("Remove from project", color = colors.colorError) },
                        onClick = {
                          roleMenuExpanded = false
                          viewModel.removeMember(member.userId, onShowMessage)
                        },
                      )
                    }
                  }
                }
              }
            }
          }

          if (p.membershipStatus != ProjectMembershipStatus.OWNER) {
            item {
              Spacer(modifier = Modifier.height(6.dp))
              OutlinedButton(
                onClick = { viewModel.leaveProject(onBack, onShowMessage) },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Text("Leave Project Workspace", color = colors.colorError)
              }
            }
          }
        }
      }
      3 -> {
        val resources = remember(p.resourcesJson) { JsonCodec.decodeResources(p.resourcesJson) }
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        ) {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { showAddResourceDialog = true },
                modifier = Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("workspace_add_resource_btn"),
              ) {
                Icon(LucideIcons.Plus, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Documentation or Design Link")
              }
              OutlinedButton(
                onClick = { resourceDocPicker.launch(arrayOf("*/*")) },
                enabled = !state.submitting,
                modifier = Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("workspace_upload_document_btn"),
              ) {
                Icon(LucideIcons.FileText, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload Document (max 15 MB)")
              }
              if (googleDriveRepository != null) {
                OutlinedButton(
                  onClick = { showDriveResourcePicker = true },
                  enabled = !state.submitting,
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("workspace_attach_drive_resource_btn"),
                ) {
                  Icon(LucideIcons.CloudUpload, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Attach Google Drive / Workspace Doc")
                }
              }
            }
          }
          if (resources.isEmpty()) {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.Link,
                title = "No pinned resources",
                message = "Attach architecture docs, PDFs, Figma links, or issue trackers for your team.",
              )
            }
          } else {
            items(resources, key = { it.id.ifBlank { it.url } }) { res ->
              val isDoc = res.type.equals("document", true) ||
                !res.fileName.isNullOrBlank() ||
                !res.mimeType.isNullOrBlank()
              DevSphereCard(onClick = { runCatching { uriHandler.openUri(res.url) } }) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = if (isDoc) LucideIcons.FileText else LucideIcons.Link,
                    contentDescription = if (isDoc) "Document resource" else "Link resource",
                    tint = colors.colorAccent,
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(res.title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    val subtitleLine = if (isDoc) {
                      listOfNotNull(
                        res.fileName?.takeIf { it.isNotBlank() },
                        res.sizeBytes?.let(::formatDocumentSize),
                      ).joinToString(" · ").ifBlank { res.url }
                    } else {
                      res.url
                    }
                    Text(
                      text = subtitleLine,
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorAccent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    res.description?.let {
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(it, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                    }
                  }
                }
              }
            }
          }
        }
      }
      4 -> {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        ) {
          if (state.applications.isEmpty()) {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.Users,
                title = "No pending contributor applications",
                message = "New contributor applications will appear here for your review.",
              )
            }
          } else {
            items(state.applications, key = { it.id.ifBlank { it.applicationId ?: it.role } }) { app ->
              val appId = app.id.ifBlank { app.applicationId.orEmpty() }
              DevSphereCard {
                Column(modifier = Modifier.padding(16.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    DevSphereAvatar(
                      imageUrl = app.applicant?.avatarUrl,
                      displayName = app.applicant?.displayName ?: "Developer",
                      size = 38.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = app.applicant?.displayName ?: "@${app.applicant?.username ?: "applicant"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.colorTextPrimary,
                      )
                      Text(
                        text = "Applying for ${app.role} · ${app.availability}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.colorAccent,
                      )
                    }
                    DevSphereChip(label = app.status.replaceFirstChar { it.uppercase() })
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(app.introduction, style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Plan: ${app.contributionPlan}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.colorTextSecondary,
                  )
                  if (app.status.equals("pending", true) && appId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                      PrimaryActionButton(
                        text = "Accept",
                        loading = state.submitting,
                        onClick = { viewModel.decideApplication(appId, true, onShowMessage) },
                        modifier = Modifier.weight(1f).testTag("accept_app_$appId"),
                      )
                      OutlinedButton(
                        onClick = { viewModel.decideApplication(appId, false, onShowMessage) },
                        enabled = !state.submitting,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("decline_app_$appId"),
                      ) {
                        Text("Decline")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
      else -> {
        var visibility by remember(p.visibility) { mutableStateOf(p.visibility) }
        var collabEnabled by remember(p.collaborationEnabled) { mutableStateOf(p.collaborationEnabled) }
        var appsOpen by remember(p.applicationsOpen) { mutableStateOf(p.applicationsOpen) }

        Column(
          modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          DevSphereCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text("Visibility", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("public", "private").forEach { v ->
                  DevSphereChip(
                    label = v.replaceFirstChar { it.uppercase() },
                    selected = visibility == v,
                    onClick = { visibility = v },
                  )
                }
              }
              HorizontalDivider(color = colors.colorDivider)
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Collaboration Enabled", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  Text("Allow contributor workspace features", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                }
                Switch(checked = collabEnabled, onCheckedChange = { collabEnabled = it })
              }
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Applications Open", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  Text("Accept new contributor applications", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                }
                Switch(checked = appsOpen, onCheckedChange = { appsOpen = it })
              }
              PrimaryActionButton(
                text = "Save Workspace Settings",
                loading = state.submitting,
                onClick = { viewModel.updateSettings(visibility, collabEnabled, appsOpen, onShowMessage) },
                modifier = Modifier.fillMaxWidth().testTag("workspace_save_settings_btn"),
              )
            }
          }
        }
      }
    }
  }

  if (showAddResourceDialog) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAddResourceDialog = false },
      containerColor = colors.colorSurface,
      title = { Text("Add Project Resource") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true)
          OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS URL *") }, singleLine = true)
          OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Notes (optional)") })
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (title.isNotBlank() && url.isNotBlank()) {
              showAddResourceDialog = false
              viewModel.addResource(title, url, description, "docs", onNotice = onShowMessage)
            }
          },
        ) {
          Text("Add")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddResourceDialog = false }) { Text("Cancel") }
      },
    )
  }

  pendingDocumentUri?.let { docUri ->
    var docTitle by remember(docUri) { mutableStateOf(pendingDocumentName) }
    var docNotes by remember(docUri) { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { pendingDocumentUri = null },
      containerColor = colors.colorSurface,
      title = { Text("Post Project Document") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = docTitle,
            onValueChange = { docTitle = it },
            label = { Text("Document Title *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("workspace_doc_title_input"),
          )
          OutlinedTextField(
            value = docNotes,
            onValueChange = { docNotes = it },
            label = { Text("Notes (optional)") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val targetUri = docUri
            pendingDocumentUri = null
            viewModel.uploadDocumentResource(docTitle, docNotes, targetUri, onShowMessage)
          },
          enabled = docTitle.isNotBlank(),
          modifier = Modifier.testTag("workspace_doc_upload_confirm_btn"),
        ) {
          Text("Upload")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDocumentUri = null }) { Text("Cancel") }
      },
    )
  }

  if (showDriveResourcePicker && googleDriveRepository != null) {
    DriveAttachmentPickerDialog(
      driveRepository = googleDriveRepository,
      title = "Attach Google Drive Resource",
      onDismiss = { showDriveResourcePicker = false },
      onSelected = { driveFile, shareUrl ->
        showDriveResourcePicker = false
        viewModel.addResource(
          title = driveFile.name,
          url = shareUrl,
          description = "Google Drive (${driveFile.workspaceType ?: driveFile.mimeType.substringAfterLast('/')})",
          type = "google_drive",
          fileName = driveFile.name,
          mimeType = driveFile.mimeType,
          sizeBytes = driveFile.sizeBytes,
          onNotice = onShowMessage,
        )
      },
      onShowMessage = onShowMessage,
    )
  }
}

@Composable
private fun WorkspacePostTab(
  items: List<com.example.core.network.ProjectDiscussionItemDto>,
  placeholder: String,
  buttonTag: String,
  submitting: Boolean,
  emptyTitle: String,
  emptyMessage: String,
  googleDriveRepository: GoogleDriveRepository?,
  onSubmit: (String, Uri?, PendingAudioAttachment?, MediaAttachmentDto?) -> Unit,
  onToggleReaction: (String, String) -> Unit,
  onOpenProfile: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val scope = rememberCoroutineScope()
  var draftText by remember { mutableStateOf("") }
  var attachedDocUri by remember { mutableStateOf<Uri?>(null) }
  var attachedDocName by remember { mutableStateOf<String?>(null) }
  var attachedAudio by remember { mutableStateOf<PendingAudioAttachment?>(null) }
  var attachedDriveDoc by remember { mutableStateOf<MediaAttachmentDto?>(null) }
  var showDrivePicker by remember { mutableStateOf(false) }

  val docPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      val (name, size) = queryDocumentMeta(context, uri)
      if (size > CloudinaryUploader.MAX_MEDIA_OR_DOC_BYTES) {
        onShowMessage("Document exceeds the 15 MB limit.")
      } else {
        attachedDocName = name.ifBlank { "Document" }
        attachedDocUri = uri
      }
    }
  }

  val audioPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      val (name, size) = queryDocumentMeta(context, uri)
      if (size > CloudinaryUploader.MAX_AUDIO_BYTES) {
        onShowMessage("Audio file exceeds the 15 MB limit.")
      } else {
        scope.launch {
          val meta = AudioWaveformExtractor.extract(context, uri)
          attachedAudio = PendingAudioAttachment(
            uri = uri,
            durationMs = meta.durationMs,
            waveform = meta.waveform,
            fileName = name.ifBlank { "audio_clip.m4a" },
          )
        }
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      if (items.isEmpty()) {
        item {
          DevSphereEmptyState(
            icon = LucideIcons.MessagesSquare,
            title = emptyTitle,
            message = emptyMessage,
          )
        }
      } else {
        items(items, key = { it.id }) { item ->
          var showReactionPicker by remember { mutableStateOf(false) }
          val combinedMedia = (item.attachments + item.images).distinctBy { it.url.ifBlank { it.id } }
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.clickable { onOpenProfile(item.author.username) },
                ) {
                  DevSphereAvatar(item.author.avatarUrl, item.author.displayName, size = 32.dp)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = item.author.displayName.ifBlank { "@${item.author.username}" },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.colorTextPrimary,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = TimeUtils.relativeShort(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextTertiary,
                  )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(item.text, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
                if (combinedMedia.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(8.dp))
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    combinedMedia.forEach { att ->
                      val isImage = att.mediaType.equals("image", true) || att.mimeType?.startsWith("image/", true) == true
                      val isAudio = att.mediaType.equals("audio", true) || att.mimeType?.startsWith("audio/", true) == true
                      if (isImage) {
                        AsyncImage(
                          model = att.url,
                          contentDescription = att.fileName ?: "Attached image",
                          contentScale = ContentScale.Crop,
                          modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { runCatching { uriHandler.openUri(att.url) } },
                        )
                      } else if (isAudio) {
                        AudioWaveformPlayerCard(
                          trackId = "ws_${item.id}_${att.id.ifBlank { att.url.hashCode().toString() }}",
                          attachment = att,
                        )
                      } else {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.colorSurfaceElevated)
                            .clickable { runCatching { uriHandler.openUri(att.url) } }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                          Icon(LucideIcons.FileText, contentDescription = "Document", tint = colors.colorAccent, modifier = Modifier.size(18.dp))
                          Spacer(modifier = Modifier.width(10.dp))
                          Column(modifier = Modifier.weight(1f)) {
                            Text(
                              text = att.fileName ?: "Attached Document",
                              style = MaterialTheme.typography.labelLarge,
                              color = colors.colorTextPrimary,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                            )
                            att.sizeBytes?.let { bytes ->
                              Text(
                                text = formatDocumentSize(bytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.colorTextSecondary,
                              )
                            }
                          }
                          Icon(LucideIcons.ExternalLink, contentDescription = "Open document", tint = colors.colorTextSecondary, modifier = Modifier.size(16.dp))
                        }
                      }
                    }
                  }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ReactionBar(
                  reactions = item.reactions,
                  pickerVisible = showReactionPicker,
                  onTogglePicker = { showReactionPicker = !showReactionPicker },
                  onSelectEmoji = { emoji -> onToggleReaction(item.id, emoji) },
                  testTagPrefix = "ws_reaction_${item.id}",
                )
              }
            }
          }
        }
      }
    }

    LiquidGlassMessageInput(
      value = draftText,
      onValueChange = { draftText = it },
      placeholder = placeholder,
      canSendOverride = attachedDocUri != null || attachedAudio != null || attachedDriveDoc != null,
      onSend = {
        if ((draftText.isNotBlank() || attachedDocUri != null || attachedAudio != null || attachedDriveDoc != null) && !submitting) {
          val payloadText = draftText
          val payloadDoc = attachedDocUri
          val payloadAudio = attachedAudio
          val payloadDrive = attachedDriveDoc
          draftText = ""
          attachedDocUri = null
          attachedDocName = null
          attachedAudio = null
          attachedDriveDoc = null
          onSubmit(payloadText, payloadDoc, payloadAudio, payloadDrive)
        }
      },
      sending = submitting,
      sendButtonTestTag = buttonTag,
      modifier = Modifier.align(Alignment.BottomCenter),
      onAudioAttached = { uri, dur, wave, name ->
        if (dur > 0L && wave.isNotEmpty()) {
          attachedAudio = PendingAudioAttachment(uri, dur, wave, name)
        } else {
          scope.launch {
            val meta = AudioWaveformExtractor.extract(context, uri)
            attachedAudio = PendingAudioAttachment(
              uri = uri,
              durationMs = if (dur > 0L) dur else meta.durationMs,
              waveform = if (wave.isNotEmpty()) wave else meta.waveform,
              fileName = name,
            )
          }
        }
      },
      onAudioPermissionDenied = onShowMessage,
      leadingContent = {
        IconButton(
          onClick = { docPicker.launch(arrayOf("*/*")) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("workspace_attach_doc_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.Paperclip,
            contentDescription = "Attach document (max 15 MB)",
            tint = colors.colorTextSecondary,
          )
        }
        if (googleDriveRepository != null) {
          IconButton(
            onClick = { showDrivePicker = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("workspace_attach_drive_doc_btn"),
          ) {
            Icon(
              imageVector = LucideIcons.CloudUpload,
              contentDescription = "Attach Google Drive document",
              tint = colors.colorAccent,
            )
          }
        }
        IconButton(
          onClick = { audioPicker.launch(arrayOf("audio/*")) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("workspace_attach_audio_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.Volume2,
            contentDescription = "Attach audio file (max 15 MB)",
            tint = colors.colorTextSecondary,
          )
        }
      },
      headerContent = if (attachedDocUri != null || attachedAudio != null || attachedDriveDoc != null) {
        {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            attachedDriveDoc?.let { driveDoc ->
              LiquidGlassCapsule(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                  Icon(LucideIcons.CloudUpload, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = driveDoc.fileName ?: "Google Drive Document",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.colorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = { attachedDriveDoc = null },
                    modifier = Modifier.size(28.dp),
                  ) {
                    Icon(LucideIcons.X, contentDescription = "Remove Drive attachment", tint = colors.colorTextSecondary, modifier = Modifier.size(16.dp))
                  }
                }
              }
            }
            attachedDocUri?.let {
              LiquidGlassCapsule(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                  Icon(LucideIcons.FileText, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = attachedDocName ?: "Attached document",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.colorTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  IconButton(
                    onClick = {
                      attachedDocUri = null
                      attachedDocName = null
                    },
                    modifier = Modifier.size(28.dp),
                  ) {
                    Icon(LucideIcons.X, contentDescription = "Remove attachment", tint = colors.colorTextSecondary, modifier = Modifier.size(16.dp))
                  }
                }
              }
            }
            attachedAudio?.let { audio ->
              AudioWaveformPlayerCard(
                trackId = "ws_draft_audio_${audio.fileName}",
                attachment = MediaAttachmentDto(
                  id = "ws_draft_audio",
                  url = audio.uri.toString(),
                  mediaType = "audio",
                  mimeType = "audio/mp4",
                  fileName = audio.fileName,
                  durationMs = audio.durationMs,
                  waveform = audio.waveform,
                ),
                onRemove = { attachedAudio = null },
              )
            }
          }
        }
      } else null,
    )
  }

  if (showDrivePicker && googleDriveRepository != null) {
    DriveAttachmentPickerDialog(
      driveRepository = googleDriveRepository,
      title = "Attach Google Drive Document",
      onDismiss = { showDrivePicker = false },
      onSelected = { driveFile, shareUrl ->
        showDrivePicker = false
        attachedDriveDoc = MediaAttachmentDto(
          id = driveFile.id,
          url = shareUrl,
          mimeType = driveFile.mimeType,
          fileName = driveFile.name,
          sizeBytes = driveFile.sizeBytes,
          mediaType = "google_drive",
        )
      },
      onShowMessage = onShowMessage,
    )
  }
}

private fun queryDocumentMeta(context: android.content.Context, uri: Uri): Pair<String, Long> {
  var name = ""
  var size = 0L
  runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
      }
    }
  }
  return name to size
}

private fun formatDocumentSize(bytes: Long): String {
  if (bytes <= 0L) return ""
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  return if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%.0f KB", kb.coerceAtLeast(1.0))
}
