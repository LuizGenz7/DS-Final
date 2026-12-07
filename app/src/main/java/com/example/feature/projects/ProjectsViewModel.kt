package com.example.feature.projects

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.JsonCodec
import com.example.core.database.ProjectEntity
import com.example.core.database.ProjectMembershipStatus
import com.example.core.network.MediaAttachmentDto
import com.example.core.network.ProjectApplicationDto
import com.example.core.network.ProjectDiscussionItemDto
import com.example.core.network.ProjectMemberDto
import com.example.feature.auth.AuthRepository
import com.example.feature.home.PendingAudioAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProjectsDiscoveryUiState(
  val searchQuery: String = "",
  val selectedFilter: String = "recommended", // recommended|recent|open|followed
  val selectedCategory: String? = null,
  val refreshing: Boolean = false,
  val errorMessage: String? = null,
)

class ProjectsViewModel(
  private val repository: ProjectRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProjectsDiscoveryUiState())
  val uiState: StateFlow<ProjectsDiscoveryUiState> = _uiState.asStateFlow()

  val projects: StateFlow<List<ProjectEntity>> = combine(
    repository.observeProjects(),
    _uiState,
  ) { list, state ->
    val filtered = list.filter { item ->
      val q = state.searchQuery
      val matchesQuery = q.isBlank() ||
        item.title.contains(q, ignoreCase = true) ||
        item.summary.contains(q, ignoreCase = true) ||
        JsonCodec.decodeStrings(item.technologiesJson).any { it.contains(q, ignoreCase = true) }
      val matchesCat = matchesProjectCategory(
        categoryId = item.categoryId,
        categoryLabel = item.categoryLabel,
        selectedCategory = state.selectedCategory,
      )
      val matchesFilter = when (state.selectedFilter) {
        "open" -> item.collaborationEnabled && item.applicationsOpen
        "followed" -> item.following || item.membershipStatus.isMember()
        else -> true
      }
      matchesQuery && matchesCat && matchesFilter
    }
    if (state.selectedFilter == "recent") {
      filtered.sortedByDescending { it.createdAt }
    } else {
      filtered
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var refreshJob: Job? = null
  private var refreshToken = 0L

  init {
    refresh()
  }

  fun updateQuery(q: String) = _uiState.update { it.copy(searchQuery = q) }

  fun selectFilter(filter: String) {
    _uiState.update { it.copy(selectedFilter = filter) }
    refresh()
  }

  fun selectCategory(cat: String?) {
    val next = if (_uiState.value.selectedCategory == cat) null else cat
    _uiState.update { it.copy(selectedCategory = next) }
    refresh()
  }

  fun refresh() {
    val state = _uiState.value
    refreshJob?.cancel()
    val token = ++refreshToken
    refreshJob = viewModelScope.launch {
      _uiState.update { it.copy(refreshing = true, errorMessage = null) }
      try {
        val apiCategory = toApiProjectCategorySlug(state.selectedCategory)
        val res = repository.refreshProjects(
          query = state.searchQuery,
          category = apiCategory,
          openToContributors = if (state.selectedFilter == "open") true else null,
          filter = state.selectedFilter,
        )
        // Fallback: if narrowed server category returns an empty list, fetch broad list and filter canonically.
        if (res is AppResult.Success && state.selectedCategory != null) {
          repository.refreshProjects(
            query = state.searchQuery,
            category = null,
            openToContributors = if (state.selectedFilter == "open") true else null,
            filter = state.selectedFilter,
          )
        }
        if (refreshToken == token) {
          when (res) {
            is AppResult.Success -> _uiState.update { it.copy(refreshing = false) }
            is AppResult.Error -> _uiState.update { it.copy(refreshing = false, errorMessage = res.message) }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false, errorMessage = t.localizedMessage ?: "Failed to load projects.") }
        }
      } finally {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false) }
        }
      }
    }
  }
}

private fun normalizeProjectCategoryToken(raw: String?): String =
  raw.orEmpty().trim().lowercase().replace(Regex("[^a-z0-9]"), "")

fun toApiProjectCategorySlug(selectedCategory: String?): String? {
  return when (normalizeProjectCategoryToken(selectedCategory)) {
    "" -> null
    "mobile", "mobileapps", "mobiledevelopment" -> "mobile-apps"
    "web", "webapps", "webdevelopment" -> "web-apps"
    "aiml", "ai", "ml" -> "ai-ml"
    "backend", "clouddevops", "cloud", "devops" -> "cloud-devops"
    "devtools", "developertools" -> "devtools"
    "opensource", "oss" -> "open-source"
    else -> selectedCategory
  }
}

fun matchesProjectCategory(
  categoryId: String,
  categoryLabel: String?,
  selectedCategory: String?,
): Boolean {
  val selectedToken = normalizeProjectCategoryToken(selectedCategory)
  if (selectedToken.isBlank()) return true
  val idToken = normalizeProjectCategoryToken(categoryId)
  val labelToken = normalizeProjectCategoryToken(categoryLabel)
  if (idToken == selectedToken || labelToken == selectedToken) return true
  val aliases: Set<String> = when (selectedToken) {
    "mobile", "mobileapps", "mobiledevelopment" -> setOf("mobile", "mobileapps", "mobileapp", "mobiledev", "mobiledevelopment", "android", "ios")
    "web", "webapps", "webdevelopment" -> setOf("web", "webapps", "webapp", "webdev", "webdevelopment", "frontend", "fullstack")
    "aiml", "ai", "ml" -> setOf("aiml", "ai", "ml", "machinelearning", "artificialintelligence")
    "backend", "clouddevops" -> setOf("backend", "clouddevops", "cloud", "devops", "api", "systems", "infrastructure")
    "devtools", "developertools" -> setOf("devtools", "developertools", "tooling", "cli", "sdk")
    "opensource", "oss" -> setOf("opensource", "oss")
    else -> setOf(selectedToken)
  }
  return idToken in aliases || labelToken in aliases || aliases.any { idToken.contains(it) || labelToken.contains(it) }
}

data class ProjectDetailUiState(
  val loading: Boolean = false,
  val actionLoading: Boolean = false,
  val members: List<ProjectMemberDto> = emptyList(),
  val activity: List<ProjectDiscussionItemDto> = emptyList(),
  val errorMessage: String? = null,
)

class ProjectDetailViewModel(
  private val projectId: String,
  private val repository: ProjectRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProjectDetailUiState())
  val uiState: StateFlow<ProjectDetailUiState> = _uiState.asStateFlow()

  val project: StateFlow<ProjectEntity?> = repository.observeProject(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val detail = repository.refreshProjectDetail(projectId)
        val members = repository.getMembers(projectId)
        val activity = repository.getActivity(projectId)
        _uiState.update {
          it.copy(
            loading = false,
            members = (members as? AppResult.Success)?.data ?: it.members,
            activity = (activity as? AppResult.Success)?.data ?: it.activity,
            errorMessage = (detail as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, errorMessage = t.localizedMessage ?: "Failed to load project.") }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  fun toggleFollow(onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    val current = project.value ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        when (val res = repository.toggleFollowProject(projectId, current.following)) {
          is AppResult.Success -> onNotice(if (res.data) "Following project updates" else "Unfollowed project")
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to update follow status.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun acceptInvitation(invitationId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        when (val res = repository.acceptInvitation(invitationId, projectId)) {
          is AppResult.Success -> onNotice("Invitation accepted! Workspace unlocked.")
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to accept invitation.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun declineInvitation(invitationId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        when (val res = repository.declineInvitation(invitationId, projectId)) {
          is AppResult.Success -> onNotice("Invitation declined")
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to decline invitation.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun toggleActivityReaction(discussionId: String, emoji: String, onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    val previous = _uiState.value.activity
    _uiState.update { state ->
      state.copy(
        activity = state.activity.map { item ->
          if (item.id == discussionId) item.copy(reactions = JsonCodec.toggleReaction(item.reactions, emoji)) else item
        },
      )
    }
    viewModelScope.launch {
      when (val res = repository.toggleDiscussionReaction(projectId, discussionId, emoji)) {
        is AppResult.Success -> {
          _uiState.update { state ->
            state.copy(
              activity = state.activity.map { item ->
                if (item.id == discussionId) item.copy(reactions = res.data) else item
              },
            )
          }
        }
        is AppResult.Error -> {
          if (!res.retryable) {
            _uiState.update { it.copy(activity = previous) }
            onNotice(res.message)
          }
        }
      }
    }
  }
}

data class ProjectWorkspaceUiState(
  val activeTab: Int = 0, // 0 Overview/Activity, 1 Discussions, 2 Team, 3 Resources, 4 Applications (admin), 5 Settings (admin)
  val loading: Boolean = false,
  val submitting: Boolean = false,
  val members: List<ProjectMemberDto> = emptyList(),
  val discussions: List<ProjectDiscussionItemDto> = emptyList(),
  val updates: List<ProjectDiscussionItemDto> = emptyList(),
  val applications: List<ProjectApplicationDto> = emptyList(),
  val errorMessage: String? = null,
)

class ProjectWorkspaceViewModel(
  private val projectId: String,
  private val repository: ProjectRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProjectWorkspaceUiState())
  val uiState: StateFlow<ProjectWorkspaceUiState> = _uiState.asStateFlow()

  val project: StateFlow<ProjectEntity?> = repository.observeProject(projectId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  init {
    refreshAll()
  }

  fun selectTab(index: Int) = _uiState.update { it.copy(activeTab = index) }

  fun refreshAll() {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val projRes = repository.refreshProjectDetail(projectId)
        val membersRes = repository.getMembers(projectId)
        val discRes = repository.getDiscussions(projectId)
        val actRes = repository.getActivity(projectId)
        val isAdmin = (projRes as? AppResult.Success)?.data?.membershipStatus?.isAdminOrOwner() == true
        val appsRes = if (isAdmin) repository.getProjectApplications(projectId) else null

        _uiState.update {
          it.copy(
            loading = false,
            members = (membersRes as? AppResult.Success)?.data ?: it.members,
            discussions = (discRes as? AppResult.Success)?.data ?: it.discussions,
            updates = (actRes as? AppResult.Success)?.data ?: it.updates,
            applications = (appsRes as? AppResult.Success)?.data ?: it.applications,
            errorMessage = (projRes as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, errorMessage = t.localizedMessage ?: "Failed to load workspace.") }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  fun publishUpdateOrDiscussion(
    text: String,
    type: String,
    isUpdate: Boolean,
    documentUri: Uri? = null,
    audioAttachment: PendingAudioAttachment? = null,
    driveAttachment: MediaAttachmentDto? = null,
    onNotice: (String) -> Unit,
  ) {
    if (text.isBlank() && documentUri == null && audioAttachment == null && driveAttachment == null) return
    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true) }
      try {
        val effectiveText = text.trim().ifBlank {
          when {
            audioAttachment != null -> "Shared a voice note"
            driveAttachment != null -> "Shared Google Drive document: ${driveAttachment.fileName ?: "Document"}"
            else -> "Shared a project document"
          }
        }
        val extra = listOfNotNull(driveAttachment)
        val res = if (isUpdate) {
          repository.createUpdate(projectId, effectiveText, type, documentUri, audioAttachment, extra)
        } else {
          repository.createDiscussion(projectId, effectiveText, type, documentUri, audioAttachment, extra)
        }
        when (res) {
          is AppResult.Success -> {
            _uiState.update { state ->
              if (isUpdate) {
                state.copy(updates = (listOf(res.data) + state.updates).distinctBy { it.id })
              } else {
                state.copy(discussions = (listOf(res.data) + state.discussions).distinctBy { it.id })
              }
            }
            refreshAll()
            onNotice(if (isUpdate) "Update posted" else "Discussion started")
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to publish post.")
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  fun toggleDiscussionReaction(discussionId: String, emoji: String, onNotice: (String) -> Unit) {
    val prevDiscussions = _uiState.value.discussions
    val prevUpdates = _uiState.value.updates
    _uiState.update { state ->
      state.copy(
        discussions = state.discussions.map { item ->
          if (item.id == discussionId) item.copy(reactions = JsonCodec.toggleReaction(item.reactions, emoji)) else item
        },
        updates = state.updates.map { item ->
          if (item.id == discussionId) item.copy(reactions = JsonCodec.toggleReaction(item.reactions, emoji)) else item
        },
      )
    }
    viewModelScope.launch {
      when (val res = repository.toggleDiscussionReaction(projectId, discussionId, emoji)) {
        is AppResult.Success -> {
          _uiState.update { state ->
            state.copy(
              discussions = state.discussions.map { item ->
                if (item.id == discussionId) item.copy(reactions = res.data) else item
              },
              updates = state.updates.map { item ->
                if (item.id == discussionId) item.copy(reactions = res.data) else item
              },
            )
          }
        }
        is AppResult.Error -> {
          if (!res.retryable) {
            _uiState.update { it.copy(discussions = prevDiscussions, updates = prevUpdates) }
            onNotice(res.message)
          }
        }
      }
    }
  }

  fun addResource(
    title: String,
    url: String,
    description: String,
    type: String,
    fileName: String? = null,
    mimeType: String? = null,
    sizeBytes: Long? = null,
    onNotice: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true) }
      try {
        when (val res = repository.addResource(projectId, title, url, description, type, fileName, mimeType, sizeBytes)) {
          is AppResult.Success -> {
            refreshAll()
            onNotice("Resource added")
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to add resource.")
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  fun uploadDocumentResource(title: String, description: String, uri: Uri, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true) }
      try {
        when (val res = repository.uploadDocumentResource(projectId, title, description, uri)) {
          is AppResult.Success -> {
            refreshAll()
            onNotice("Document uploaded to project resources")
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to upload document.")
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  fun decideApplication(applicationId: String, accept: Boolean, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true) }
      try {
        val decision = if (accept) "accepted" else "declined"
        when (val res = repository.decideApplication(applicationId, projectId, decision)) {
          is AppResult.Success -> {
            refreshAll()
            onNotice(if (accept) "Contributor accepted!" else "Application declined")
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to process application.")
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  fun updateMemberRole(userId: String, role: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.updateMemberRole(projectId, userId, role)) {
        is AppResult.Success -> {
          refreshAll()
          onNotice("Role updated")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun removeMember(userId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.removeMember(projectId, userId)) {
        is AppResult.Success -> {
          refreshAll()
          onNotice("Member removed")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun updateSettings(visibility: String, collaborationEnabled: Boolean, applicationsOpen: Boolean, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true) }
      try {
        when (val res = repository.updateProjectSettings(projectId, visibility, collaborationEnabled, applicationsOpen, null)) {
          is AppResult.Success -> onNotice("Project settings updated")
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to update project settings.")
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  fun leaveProject(onLeft: () -> Unit, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.leaveProject(projectId)) {
        is AppResult.Success -> {
          onNotice("Left project workspace")
          onLeft()
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
