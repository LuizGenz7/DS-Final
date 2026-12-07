package com.example.feature.create

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.common.AppResult
import com.example.core.designsystem.AudioWaveformPlayerCard
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.designsystem.VoiceRecorderBar
import com.example.core.media.AudioWaveformExtractor
import com.example.core.network.MediaAttachmentDto
import com.example.feature.communities.CommunityRepository
import com.example.feature.home.PendingAudioAttachment
import com.example.feature.home.SocialRepository
import com.example.feature.projects.ProjectRepository
import com.example.ui.theme.DevSphereTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateMenuSheet(
  onDismiss: () -> Unit,
  onCreatePost: () -> Unit,
  onCreateProject: () -> Unit,
  onCreateCommunity: () -> Unit,
  onOpenCodeIde: () -> Unit = {},
) {
  val colors = DevSphereTheme.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurface, // Solid non-glass surface per visual rule
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Create on DevSphere",
        style = MaterialTheme.typography.titleLarge,
        color = colors.colorTextPrimary,
      )
      Text(
        text = "Share technical notes, code in the IDE workspace, launch a project, or organize a community.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.colorTextSecondary,
      )
      Spacer(modifier = Modifier.height(4.dp))
      CreateOptionCard(
        icon = LucideIcons.Terminal,
        title = "Open Code IDE Workspace",
        subtitle = "Write, lint, preview web apps, run code, or import/export ZIP projects.",
        tag = "create_menu_code_ide",
        onClick = {
          onDismiss()
          onOpenCodeIde()
        },
      )
      CreateOptionCard(
        icon = LucideIcons.SquarePen,
        title = "Create Post",
        subtitle = "Share development progress, code learnings, and up to 4 images.",
        tag = "create_menu_post",
        onClick = {
          onDismiss()
          onCreatePost()
        },
      )
      CreateOptionCard(
        icon = LucideIcons.Rocket,
        title = "Create Project",
        subtitle = "Showcase an app or tool and open voluntary collaboration roles.",
        tag = "create_menu_project",
        onClick = {
          onDismiss()
          onCreateProject()
        },
      )
      CreateOptionCard(
        icon = LucideIcons.Users,
        title = "Create Community",
        subtitle = "Start a focused group for frameworks, stacks, or local builders.",
        tag = "create_menu_community",
        onClick = {
          onDismiss()
          onCreateCommunity()
        },
      )
      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun CreateOptionCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  DevSphereCard(onClick = onClick, modifier = Modifier.testTag(tag)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colors.colorAccentContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(icon, contentDescription = null, tint = colors.colorAccent)
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
      }
    }
  }
}

@Composable
fun CreatePostScreen(
  socialRepository: SocialRepository,
  communityId: String? = null,
  onBack: () -> Unit,
  onPublished: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var text by remember { mutableStateOf("") }
  var visibility by remember { mutableStateOf("public") }
  var selectedImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
  var selectedAudio by remember { mutableStateOf<PendingAudioAttachment?>(null) }
  var submitting by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(communityId) {
    if (communityId == null) {
      socialRepository.loadDraft()?.let { draft ->
        text = draft.text
        visibility = draft.visibility
      }
    }
  }

  LaunchedEffect(text, visibility) {
    if (communityId == null && text.isNotBlank()) {
      socialRepository.saveDraft(text, visibility)
    }
  }

  // Zero-permission Android Photo Picker (Google Play policy compliant)
  val photoPicker = rememberLauncherForActivityResult(
    ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4),
  ) { uris ->
    if (uris.isNotEmpty()) {
      selectedImages = (selectedImages + uris).distinct().take(4)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(
      title = if (communityId != null) "Community Post" else "Create Post",
      onBackClick = onBack,
      actions = {
        PrimaryActionButton(
          text = "Publish",
          loading = submitting,
          enabled = text.isNotBlank() || selectedImages.isNotEmpty() || selectedAudio != null,
          onClick = {
            if (submitting) return@PrimaryActionButton
            scope.launch {
              submitting = true
              error = null
              try {
                when (
                  val res = socialRepository.createPost(
                    text = text,
                    imageUris = selectedImages,
                    visibility = visibility,
                    communityId = communityId,
                    audioAttachment = selectedAudio,
                  )
                ) {
                  is AppResult.Success -> {
                    onPublished(
                      if (res.data) "Post published!" else "Offline · post saved to outbox and will sync automatically",
                    )
                  }
                  is AppResult.Error -> {
                    error = res.message
                  }
                }
              } catch (ce: CancellationException) {
                throw ce
              } catch (t: Throwable) {
                error = t.localizedMessage ?: "Failed to publish post. Please try again."
              } finally {
                submitting = false
              }
            }
          },
          modifier = Modifier
            .padding(end = 12.dp)
            .testTag("publish_post_button"),
        )
      },
    )

    Column(
      modifier = Modifier
        .weight(1f)
        .widthIn(max = 640.dp)
        .align(Alignment.CenterHorizontally)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
    ) {
      if (!error.isNullOrBlank()) {
        Surface(
          color = colors.colorError.copy(alpha = 0.12f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        ) {
          Text(
            text = error!!,
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorError,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (communityId == null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DevSphereChip(
            label = "Public",
            selected = visibility == "public",
            onClick = { visibility = "public" },
          )
          DevSphereChip(
            label = "Followers only",
            selected = visibility == "followers",
            onClick = { visibility = "followers" },
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
      }

      OutlinedTextField(
        value = text,
        onValueChange = { if (it.length <= 5000) text = it },
        placeholder = { Text("Share an engineering update, architecture note, #hashtag or @mention...") },
        minLines = 6,
        maxLines = 14,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("create_post_text_input"),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "${text.length}/5000",
        style = MaterialTheme.typography.labelSmall,
        color = colors.colorTextTertiary,
        modifier = Modifier.align(Alignment.End),
      )

      Spacer(modifier = Modifier.height(12.dp))

      if (selectedImages.isNotEmpty()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          selectedImages.forEach { uri ->
            Box(
              modifier = Modifier
                .size(110.dp)
                .clip(RoundedCornerShape(14.dp)),
            ) {
              AsyncImage(
                model = uri,
                contentDescription = "Selected post image",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
              IconButton(
                onClick = { selectedImages = selectedImages.filterNot { it == uri } },
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .size(28.dp)
                  .clip(CircleShape)
                  .background(colors.colorScrim),
              ) {
                Icon(
                  imageVector = LucideIcons.X,
                  contentDescription = "Remove image",
                  tint = colors.colorAccentOn,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }

      if (selectedAudio != null) {
        val pending = selectedAudio!!
        val audioDto = MediaAttachmentDto(
          id = "post_draft_audio",
          url = pending.uri.toString(),
          fileName = pending.fileName,
          mimeType = "audio/mp4",
          mediaType = "audio",
          durationMs = pending.durationMs,
          waveform = pending.waveform,
        )
        AudioWaveformPlayerCard(
          trackId = "create_post_draft_audio",
          attachment = audioDto,
          onRemove = { selectedAudio = null },
        )
        Spacer(modifier = Modifier.height(12.dp))
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        OutlinedButton(
          onClick = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          },
          enabled = selectedImages.size < 4,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .height(48.dp)
            .testTag("attach_images_button"),
        ) {
          Icon(LucideIcons.ImagePlus, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Add images (${selectedImages.size}/4)")
        }

        VoiceRecorderBar(
          onAudioReadyToSend = { uri, dur, wave, name ->
            if (dur > 0L && wave.isNotEmpty()) {
              selectedAudio = PendingAudioAttachment(uri, dur, wave, name)
            } else {
              scope.launch {
                val extracted = AudioWaveformExtractor.extract(context, uri)
                selectedAudio = PendingAudioAttachment(uri, extracted.durationMs, extracted.waveform, name)
              }
            }
          },
          onPermissionDenied = { msg -> error = msg },
          onError = { msg -> error = msg },
          allowFilePick = true,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateProjectScreen(
  projectRepository: ProjectRepository,
  onBack: () -> Unit,
  onCreated: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val scope = rememberCoroutineScope()

  var title by remember { mutableStateOf("") }
  var summary by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var categoryId by remember { mutableStateOf("mobile-apps") }
  var visibility by remember { mutableStateOf("public") }
  var status by remember { mutableStateOf("in_development") }
  var stackInput by remember { mutableStateOf("kotlin, jetpack-compose") }
  var rolesInput by remember { mutableStateOf("android, backend, ui_ux") }
  var repoUrl by remember { mutableStateOf("") }
  var demoUrl by remember { mutableStateOf("") }
  var collaborationEnabled by remember { mutableStateOf(true) }
  var coverUri by remember { mutableStateOf<Uri?>(null) }
  var loading by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    coverUri = uri
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(title = "New Project", onBackClick = onBack)

    Column(
      modifier = Modifier
        .weight(1f)
        .widthIn(max = 640.dp)
        .align(Alignment.CenterHorizontally)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!error.isNullOrBlank()) {
        Text(error!!, color = colors.colorError, style = MaterialTheme.typography.bodySmall)
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Project title") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("project_title_input"),
      )
      OutlinedTextField(
        value = summary,
        onValueChange = { summary = it },
        label = { Text("Short summary") },
        maxLines = 2,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("project_summary_input"),
      )
      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("Architecture & problem description") },
        minLines = 4,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("project_description_input"),
      )

      Text("Category", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("mobile-apps", "web-apps", "ai-ml", "devtools", "open-source").forEach { cat ->
          DevSphereChip(label = cat, selected = categoryId == cat, onClick = { categoryId = cat })
        }
      }

      Text("Visibility & Status", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DevSphereChip(label = "Public", selected = visibility == "public", onClick = { visibility = "public" })
        DevSphereChip(label = "Private", selected = visibility == "private", onClick = { visibility = "private" })
        DevSphereChip(label = "In Development", selected = status == "in_development", onClick = { status = "in_development" })
        DevSphereChip(label = "Planning", selected = status == "planning", onClick = { status = "planning" })
        DevSphereChip(label = "Completed", selected = status == "completed", onClick = { status = "completed" })
      }

      OutlinedTextField(
        value = stackInput,
        onValueChange = { stackInput = it },
        label = { Text("Technologies (comma-separated)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Open to voluntary contributors", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
          Text("Developers can apply to join this project workspace.", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
        }
        Switch(checked = collaborationEnabled, onCheckedChange = { collaborationEnabled = it })
      }

      if (collaborationEnabled) {
        OutlinedTextField(
          value = rolesInput,
          onValueChange = { rolesInput = it },
          label = { Text("Needed contributor roles (comma-separated)") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      OutlinedTextField(
        value = repoUrl,
        onValueChange = { repoUrl = it },
        label = { Text("External Repository URL (optional)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = demoUrl,
        onValueChange = { demoUrl = it },
        label = { Text("External Demo URL (optional)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.height(48.dp),
      ) {
        Icon(LucideIcons.ImagePlus, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (coverUri != null) "Cover image selected" else "Select cover image (optional)")
      }
      coverUri?.let { selected ->
        AsyncImage(
          model = selected,
          contentDescription = "Selected project cover preview",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)),
        )
      }

      PrimaryActionButton(
        text = "Create Project",
        loading = loading,
        enabled = title.isNotBlank() && summary.isNotBlank() && description.isNotBlank(),
        onClick = {
          if (loading) return@PrimaryActionButton
          scope.launch {
            loading = true
            error = null
            try {
              val techs = stackInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
              val roles = rolesInput.split(",").map { it.trim() }.filter { it.isNotBlank() }
              when (
                val res = projectRepository.createProject(
                  title = title,
                  summary = summary,
                  description = description,
                  categoryId = categoryId,
                  visibility = visibility,
                  status = status,
                  technologyIds = techs,
                  requiredRoles = roles,
                  capacity = 12,
                  collaborationEnabled = collaborationEnabled,
                  repositoryUrl = repoUrl,
                  demoUrl = demoUrl,
                  coverUri = coverUri,
                )
              ) {
                is AppResult.Success -> {
                  onCreated(res.data.id)
                }
                is AppResult.Error -> {
                  error = res.message
                }
              }
            } catch (ce: CancellationException) {
              throw ce
            } catch (t: Throwable) {
              error = t.localizedMessage ?: "Failed to create project. Please try again."
            } finally {
              loading = false
            }
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("submit_create_project_button"),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCommunityScreen(
  communityRepository: CommunityRepository,
  onBack: () -> Unit,
  onCreated: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val scope = rememberCoroutineScope()

  var name by remember { mutableStateOf("") }
  var slug by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var categoryId by remember { mutableStateOf("mobile-development") }
  var visibility by remember { mutableStateOf("public") }
  var rulesText by remember { mutableStateOf("Be respectful and constructive.\nKeep discussions technical.") }
  var imageUri by remember { mutableStateOf<Uri?>(null) }
  var loading by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    imageUri = uri
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(title = "New Community", onBackClick = onBack)

    Column(
      modifier = Modifier
        .weight(1f)
        .widthIn(max = 640.dp)
        .align(Alignment.CenterHorizontally)
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!error.isNullOrBlank()) {
        Text(error!!, color = colors.colorError, style = MaterialTheme.typography.bodySmall)
      }

      OutlinedTextField(
        value = name,
        onValueChange = {
          name = it
          if (slug.isBlank() || slug == name.dropLast(1).lowercase().replace(Regex("[^a-z0-9]+"), "-")) {
            slug = it.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
          }
        },
        label = { Text("Community name") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("community_name_input"),
      )
      OutlinedTextField(
        value = slug,
        onValueChange = { slug = it },
        label = { Text("Unique slug") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("Description") },
        minLines = 3,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("community_description_input"),
      )

      Text("Visibility", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DevSphereChip(label = "Public", selected = visibility == "public", onClick = { visibility = "public" })
        DevSphereChip(label = "Private", selected = visibility == "private", onClick = { visibility = "private" })
        DevSphereChip(label = "Hidden", selected = visibility == "hidden", onClick = { visibility = "hidden" })
      }

      Text("Category", style = MaterialTheme.typography.labelLarge, color = colors.colorTextSecondary)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("mobile-development", "web-development", "ai-ml", "cloud-devops", "design").forEach { cat ->
          DevSphereChip(label = cat, selected = categoryId == cat, onClick = { categoryId = cat })
        }
      }

      OutlinedTextField(
        value = rulesText,
        onValueChange = { rulesText = it },
        label = { Text("Community rules (one per line)") },
        minLines = 3,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedButton(
        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.height(48.dp),
      ) {
        Icon(LucideIcons.ImagePlus, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (imageUri != null) "Banner image selected" else "Select community banner (optional)")
      }
      imageUri?.let { selected ->
        AsyncImage(
          model = selected,
          contentDescription = "Selected community banner preview",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(16.dp)),
        )
      }

      PrimaryActionButton(
        text = "Create Community",
        loading = loading,
        enabled = name.isNotBlank() && slug.isNotBlank() && description.isNotBlank(),
        onClick = {
          if (loading) return@PrimaryActionButton
          scope.launch {
            loading = true
            error = null
            try {
              val rules = rulesText.lines().map { it.trim() }.filter { it.isNotBlank() }
              when (
                val res = communityRepository.createCommunity(
                  name = name,
                  slug = slug,
                  description = description,
                  categoryId = categoryId,
                  visibility = visibility,
                  rules = rules,
                  imageUri = imageUri,
                )
              ) {
                is AppResult.Success -> {
                  onCreated(res.data.id)
                }
                is AppResult.Error -> {
                  error = res.message
                }
              }
            } catch (ce: CancellationException) {
              throw ce
            } catch (t: Throwable) {
              error = t.localizedMessage ?: "Failed to create community. Please try again."
            } finally {
              loading = false
            }
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("submit_create_community_button"),
      )
    }
  }
}
