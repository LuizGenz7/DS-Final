package com.example.feature.projects

import android.net.Uri
import com.example.core.common.AppResult
import com.example.core.database.CommunityProjectDao
import com.example.core.database.ProjectEntity
import com.example.core.database.toEntity
import com.example.core.network.ApplicationCreateRequestDto
import com.example.core.network.ApplicationDecisionRequestDto
import com.example.core.network.AttachmentKind
import com.example.core.network.CloudinaryUploader
import com.example.core.network.DevSphereApiService
import com.example.core.network.EmojiReactionDto
import com.example.core.network.MediaAttachmentDto
import com.example.core.network.ProjectApplicationDto
import com.example.core.network.ProjectCreateRequestDto
import com.example.core.network.ProjectDiscussionItemDto
import com.example.core.network.ProjectDiscussionRequestDto
import com.example.core.network.ProjectInvitationRequestDto
import com.example.core.network.ProjectMemberDto
import com.example.core.network.ProjectResourceDto
import com.example.core.network.ProjectResourceRequestDto
import com.example.core.network.ProjectSettingsRequestDto
import com.example.core.network.ReactionToggleRequestDto
import com.example.core.network.RoleRequestDto
import com.example.core.network.TextRequestDto
import com.example.core.network.TransferOwnershipRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.example.feature.home.PendingAudioAttachment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

class ProjectRepository(
  private val api: DevSphereApiService,
  private val dao: CommunityProjectDao,
  private val tokenStorage: AuthSessionStorage,
  private val cloudinaryUploader: CloudinaryUploader,
) {

  fun observeProjects(): Flow<List<ProjectEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeProjects(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID)
    }

  fun observeProject(projectId: String): Flow<ProjectEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeProject(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID, projectId)
    }

  suspend fun refreshProjects(
    query: String? = null,
    category: String? = null,
    technology: String? = null,
    openToContributors: Boolean? = null,
    status: String? = null,
    filter: String? = null,
    cursor: String? = null,
  ): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall {
      api.listProjects(
        query = query?.takeIf { it.isNotBlank() },
        category = category?.takeIf { it.isNotBlank() },
        technology = technology?.takeIf { it.isNotBlank() },
        openToContributors = openToContributors,
        status = status?.takeIf { it.isNotBlank() },
        filter = filter,
        cursor = cursor,
      )
    }
    return when (res) {
      is AppResult.Success -> {
        if (cursor == null && query.isNullOrBlank() && category.isNullOrBlank() && openToContributors == null && status.isNullOrBlank() && filter == "recommended") {
          dao.clearProjectsForAccount(accountId)
        }
        dao.upsertProjects(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshProjectDetail(projectId: String): AppResult<ProjectEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getProject(projectId) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertProject(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun createProject(
    title: String,
    summary: String,
    description: String,
    categoryId: String,
    visibility: String,
    status: String,
    technologyIds: List<String>,
    requiredRoles: List<String>,
    capacity: Int?,
    collaborationEnabled: Boolean,
    repositoryUrl: String?,
    demoUrl: String?,
    coverUri: Uri?,
  ): AppResult<ProjectEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    var coverAssetId: String? = null
    if (coverUri != null) {
      when (val up = cloudinaryUploader.uploadImage(coverUri, purpose = "project")) {
        is AppResult.Success -> coverAssetId = up.data.assetId
        is AppResult.Error -> return up
      }
    }
    val res = safeApiCall {
      api.createProject(
        ProjectCreateRequestDto(
          title = title.trim(),
          summary = summary.trim(),
          description = description.trim(),
          categoryId = categoryId,
          visibility = visibility,
          status = status,
          technologyIds = technologyIds,
          coverAssetId = coverAssetId,
          repositoryUrl = repositoryUrl?.takeIf { it.isNotBlank() },
          demoUrl = demoUrl?.takeIf { it.isNotBlank() },
          collaborationEnabled = collaborationEnabled,
          requiredRoles = requiredRoles,
          capacity = capacity,
        ),
      )
    }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertProject(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun toggleFollowProject(projectId: String, currentlyFollowing: Boolean): AppResult<Boolean> {
    val res = safeApiCall {
      if (currentlyFollowing) api.unfollowProject(projectId) else api.followProject(projectId)
    }
    return when (res) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(res.data.following)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun applyToProject(
    projectId: String,
    role: String,
    introduction: String,
    contributionPlan: String,
    skills: List<String>,
    availability: String,
    githubUrl: String?,
    portfolioUrl: String?,
    message: String?,
  ): AppResult<ProjectApplicationDto> {
    val res = safeApiCall {
      api.applyToProject(
        projectId = projectId,
        body = ApplicationCreateRequestDto(
          role = role,
          introduction = introduction.trim(),
          contributionPlan = contributionPlan.trim(),
          skills = skills,
          availability = availability,
          githubUrl = githubUrl?.takeIf { it.isNotBlank() },
          portfolioUrl = portfolioUrl?.takeIf { it.isNotBlank() },
          message = message?.takeIf { it.isNotBlank() },
        ),
      )
    }
    if (res is AppResult.Success || (res is AppResult.Error && res.httpStatus == 409)) {
      refreshProjectDetail(projectId)
    }
    return res
  }

  suspend fun getMyApplications(): AppResult<List<ProjectApplicationDto>> =
    when (val res = safeApiCall { api.getMyProjectApplications() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun withdrawApplication(applicationId: String, projectId: String? = null): AppResult<Unit> =
    when (val res = safeApiCall { api.withdrawProjectApplication(applicationId) }) {
      is AppResult.Success -> {
        projectId?.let { refreshProjectDetail(it) }
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }

  suspend fun getProjectApplications(projectId: String): AppResult<List<ProjectApplicationDto>> =
    when (val res = safeApiCall { api.getProjectApplications(projectId) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun decideApplication(
    applicationId: String,
    projectId: String,
    decision: String, // accepted|declined
    message: String? = null,
  ): AppResult<ProjectApplicationDto> {
    val res = safeApiCall {
      api.decideProjectApplication(
        applicationId = applicationId,
        body = ApplicationDecisionRequestDto(decision = decision, message = message),
      )
    }
    if (res is AppResult.Success) {
      refreshProjectDetail(projectId)
    }
    return res
  }

  suspend fun acceptInvitation(invitationId: String, projectId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.acceptProjectInvitation(invitationId) }) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }

  suspend fun declineInvitation(invitationId: String, projectId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.declineProjectInvitation(invitationId) }) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }

  suspend fun getMembers(projectId: String): AppResult<List<ProjectMemberDto>> =
    when (val res = safeApiCall { api.getProjectMembers(projectId) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun getActivity(projectId: String): AppResult<List<ProjectDiscussionItemDto>> =
    when (val res = safeApiCall { api.getProjectActivity(projectId) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun getDiscussions(projectId: String): AppResult<List<ProjectDiscussionItemDto>> =
    when (val res = safeApiCall { api.getProjectDiscussions(projectId) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun createDiscussion(
    projectId: String,
    text: String,
    type: String = "question",
    documentUri: Uri? = null,
    audioAttachment: PendingAudioAttachment? = null,
    extraAttachments: List<MediaAttachmentDto> = emptyList(),
  ): AppResult<ProjectDiscussionItemDto> {
    val uploadedAttachments = mutableListOf<MediaAttachmentDto>()
    uploadedAttachments += extraAttachments
    if (documentUri != null) {
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = documentUri,
          purpose = "project_document",
          kind = AttachmentKind.DOCUMENT,
        )
      ) {
        is AppResult.Success -> {
          uploadedAttachments += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            mimeType = up.data.mimeType,
            fileName = up.data.fileName,
            sizeBytes = up.data.sizeBytes,
            mediaType = up.data.mediaType,
          )
        }
        is AppResult.Error -> return up
      }
    }
    if (audioAttachment != null) {
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = audioAttachment.uri,
          purpose = "project_discussion_audio",
          kind = AttachmentKind.AUDIO,
        )
      ) {
        is AppResult.Success -> {
          uploadedAttachments += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            mimeType = up.data.mimeType ?: "audio/mp4",
            fileName = up.data.fileName ?: audioAttachment.fileName,
            sizeBytes = up.data.sizeBytes,
            mediaType = "audio",
            durationMs = audioAttachment.durationMs.takeIf { it > 0L },
            waveform = audioAttachment.waveform.takeIf { it.isNotEmpty() },
          )
        }
        is AppResult.Error -> return up
      }
    }
    val res = safeApiCall {
      api.createProjectDiscussion(
        projectId,
        ProjectDiscussionRequestDto(
          text = text.trim(),
          attachmentAssetIds = uploadedAttachments.map { it.id },
          attachments = uploadedAttachments,
          type = type,
        ),
      )
    }
    return if (res is AppResult.Success && uploadedAttachments.isNotEmpty()) {
      val serverItems = res.data.attachments
      val merged = if (serverItems.isEmpty()) {
        uploadedAttachments
      } else {
        serverItems.map { srv ->
          val local = uploadedAttachments.firstOrNull { it.id == srv.id || it.url == srv.url }
          if (local != null) {
            srv.copy(
              mediaType = srv.mediaType ?: local.mediaType,
              durationMs = srv.durationMs ?: local.durationMs,
              waveform = srv.waveform ?: local.waveform,
            )
          } else {
            srv
          }
        }
      }
      AppResult.Success(res.data.copy(attachments = merged))
    } else {
      res
    }
  }

  suspend fun createUpdate(
    projectId: String,
    text: String,
    type: String = "progress",
    documentUri: Uri? = null,
    audioAttachment: PendingAudioAttachment? = null,
    extraAttachments: List<MediaAttachmentDto> = emptyList(),
  ): AppResult<ProjectDiscussionItemDto> {
    val uploadedAttachments = mutableListOf<MediaAttachmentDto>()
    uploadedAttachments += extraAttachments
    if (documentUri != null) {
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = documentUri,
          purpose = "project_document",
          kind = AttachmentKind.DOCUMENT,
        )
      ) {
        is AppResult.Success -> {
          uploadedAttachments += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            mimeType = up.data.mimeType,
            fileName = up.data.fileName,
            sizeBytes = up.data.sizeBytes,
            mediaType = up.data.mediaType,
          )
        }
        is AppResult.Error -> return up
      }
    }
    if (audioAttachment != null) {
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = audioAttachment.uri,
          purpose = "project_update_audio",
          kind = AttachmentKind.AUDIO,
        )
      ) {
        is AppResult.Success -> {
          uploadedAttachments += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            mimeType = up.data.mimeType ?: "audio/mp4",
            fileName = up.data.fileName ?: audioAttachment.fileName,
            sizeBytes = up.data.sizeBytes,
            mediaType = "audio",
            durationMs = audioAttachment.durationMs.takeIf { it > 0L },
            waveform = audioAttachment.waveform.takeIf { it.isNotEmpty() },
          )
        }
        is AppResult.Error -> return up
      }
    }
    val res = safeApiCall {
      api.createProjectUpdate(
        projectId,
        ProjectDiscussionRequestDto(
          text = text.trim(),
          attachmentAssetIds = uploadedAttachments.map { it.id },
          attachments = uploadedAttachments,
          type = type,
        ),
      )
    }
    return if (res is AppResult.Success && uploadedAttachments.isNotEmpty()) {
      val serverItems = res.data.attachments
      val merged = if (serverItems.isEmpty()) {
        uploadedAttachments
      } else {
        serverItems.map { srv ->
          val local = uploadedAttachments.firstOrNull { it.id == srv.id || it.url == srv.url }
          if (local != null) {
            srv.copy(
              mediaType = srv.mediaType ?: local.mediaType,
              durationMs = srv.durationMs ?: local.durationMs,
              waveform = srv.waveform ?: local.waveform,
            )
          } else {
            srv
          }
        }
      }
      AppResult.Success(res.data.copy(attachments = merged))
    } else {
      res
    }
  }

  suspend fun commentOnDiscussion(projectId: String, discussionId: String, text: String): AppResult<Unit> =
    when (val res = safeApiCall { api.commentOnProjectDiscussion(projectId, discussionId, TextRequestDto(text.trim())) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun toggleDiscussionReaction(
    projectId: String,
    discussionId: String,
    emoji: String,
  ): AppResult<List<EmojiReactionDto>> =
    when (
      val res = safeApiCall {
        api.toggleProjectDiscussionReaction(projectId, discussionId, ReactionToggleRequestDto(emoji))
      }
    ) {
      is AppResult.Success -> AppResult.Success(res.data.reactions)
      is AppResult.Error -> res
    }

  suspend fun addResource(
    projectId: String,
    title: String,
    url: String,
    description: String?,
    type: String,
    fileName: String? = null,
    mimeType: String? = null,
    sizeBytes: Long? = null,
  ): AppResult<ProjectResourceDto> {
    val res = safeApiCall {
      api.addProjectResource(
        projectId,
        ProjectResourceRequestDto(
          title = title.trim(),
          url = url.trim(),
          description = description?.trim()?.takeIf { it.isNotBlank() },
          type = type,
          fileName = fileName,
          mimeType = mimeType,
          sizeBytes = sizeBytes,
        ),
      )
    }
    if (res is AppResult.Success) {
      refreshProjectDetail(projectId)
    }
    return res
  }

  suspend fun uploadDocumentResource(
    projectId: String,
    title: String,
    description: String?,
    documentUri: Uri,
  ): AppResult<ProjectResourceDto> {
    val uploaded = when (
      val up = cloudinaryUploader.uploadAttachment(
        uri = documentUri,
        purpose = "project_document",
        kind = AttachmentKind.DOCUMENT,
      )
    ) {
      is AppResult.Success -> up.data
      is AppResult.Error -> return up
    }
    val resolvedTitle = title.trim().ifBlank { uploaded.fileName.orEmpty().ifBlank { "Project Document" } }
    val res = safeApiCall {
      api.addProjectResource(
        projectId,
        ProjectResourceRequestDto(
          title = resolvedTitle,
          url = uploaded.url,
          description = description?.trim()?.takeIf { it.isNotBlank() },
          type = "document",
          attachmentAssetId = uploaded.assetId,
          fileName = uploaded.fileName,
          mimeType = uploaded.mimeType,
          sizeBytes = uploaded.sizeBytes,
        ),
      )
    }
    if (res is AppResult.Success) {
      refreshProjectDetail(projectId)
    }
    return res
  }

  suspend fun deleteResource(resourceId: String, projectId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.deleteProjectResource(resourceId) }) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }

  suspend fun inviteMember(projectId: String, userId: String, role: String, message: String?): AppResult<Unit> =
    when (val res = safeApiCall { api.inviteToProject(projectId, ProjectInvitationRequestDto(userId, role, message)) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun updateMemberRole(projectId: String, userId: String, role: String): AppResult<Unit> =
    when (val res = safeApiCall { api.updateProjectMemberRole(projectId, userId, RoleRequestDto(role)) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun removeMember(projectId: String, userId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.removeProjectMember(projectId, userId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun leaveProject(projectId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.leaveProject(projectId) }) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }

  suspend fun updateProjectSettings(
    projectId: String,
    visibility: String?,
    collaborationEnabled: Boolean?,
    applicationsOpen: Boolean?,
    capacity: Int?,
  ): AppResult<ProjectEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall {
      api.updateProjectSettings(
        projectId,
        ProjectSettingsRequestDto(
          visibility = visibility,
          collaborationEnabled = collaborationEnabled,
          applicationsOpen = applicationsOpen,
          capacity = capacity,
        ),
      )
    }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertProject(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun transferOwnership(projectId: String, newOwnerId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.transferProjectOwnership(projectId, TransferOwnershipRequestDto(newOwnerId)) }) {
      is AppResult.Success -> {
        refreshProjectDetail(projectId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
}
