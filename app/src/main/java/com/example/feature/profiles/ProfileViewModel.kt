package com.example.feature.profiles

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.PostEntity
import com.example.core.database.ProfileEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RelationshipEntity
import com.example.core.database.RelationshipStatus
import com.example.core.network.FollowRequestDto
import com.example.core.network.ProfileLinksDto
import com.example.core.network.ProfilePrivacyDto
import com.example.feature.auth.AuthRepository
import com.example.feature.messaging.MessagingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
  val selectedTab: Int = 0, // 0 Posts, 1 Projects, 2 About/Stack
  val loading: Boolean = false,
  val actionLoading: Boolean = false,
  val createdProjects: List<ProjectEntity> = emptyList(),
  val errorMessage: String? = null,
)

class ProfileViewModel(
  private val usernameArg: String?, // null = self profile
  private val profileRepository: ProfileRepository,
  private val messagingRepository: MessagingRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val resolvedUsername: String
    get() = usernameArg?.takeIf { it.isNotBlank() }
      ?: authRepository.sessionMetadata.value?.username
      ?: ""

  private val _uiState = MutableStateFlow(ProfileUiState())
  val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

  val profile: StateFlow<ProfileEntity?> =
    if (!usernameArg.isNullOrBlank()) {
      profileRepository.observeProfile(usernameArg)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    } else {
      authRepository.sessionMetadata.flatMapLatest { meta ->
        if (meta == null || (meta.accountId.isBlank() && meta.username.isBlank())) {
          flowOf(null)
        } else {
          profileRepository.observeProfileByIdOrUsername(meta.accountId, meta.username)
        }
      }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    }

  val relationship: StateFlow<RelationshipEntity?> = profile.flatMapLatest { prof ->
    if (prof == null) flowOf(null) else profileRepository.observeRelationship(prof.id)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val posts: StateFlow<List<PostEntity>> =
    if (!usernameArg.isNullOrBlank()) {
      profileRepository.observeProfilePosts(usernameArg)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
      authRepository.sessionMetadata.flatMapLatest { meta ->
        val uname = meta?.username.orEmpty()
        if (uname.isNotBlank()) {
          profileRepository.observeProfilePosts(uname)
        } else {
          flowOf(emptyList())
        }
      }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

  init {
    refresh()
  }

  fun selectTab(index: Int) = _uiState.update { it.copy(selectedTab = index) }

  fun refresh() {
    val isSelf = usernameArg.isNullOrBlank() || usernameArg == authRepository.sessionMetadata.value?.username
    if (isSelf && !authRepository.hasActiveSession()) {
      _uiState.update { it.copy(loading = false) }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val profRes = if (isSelf) {
          profileRepository.refreshMyProfile()
        } else {
          profileRepository.refreshProfile(usernameArg!!)
        }
        val targetUsername = (profRes as? AppResult.Success)?.data?.username ?: resolvedUsername
        if (targetUsername.isNotBlank()) {
          profileRepository.refreshProfilePosts(targetUsername)
          val projRes = profileRepository.fetchProfileProjects(targetUsername)
          if (projRes is AppResult.Success) {
            _uiState.update { it.copy(createdProjects = projRes.data) }
          }
        }
        _uiState.update {
          it.copy(
            loading = false,
            errorMessage = (profRes as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, errorMessage = t.localizedMessage ?: "Failed to load profile.") }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  fun onFollowAction(onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    val currentProfile = profile.value ?: return
    val currentRel = relationship.value
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        when (val res = profileRepository.toggleFollow(currentProfile, currentRel)) {
          is AppResult.Success -> {
            val msg = when (res.data) {
              RelationshipStatus.REQUEST_PENDING -> "Follow request pending approval"
              RelationshipStatus.FOLLOWING, RelationshipStatus.MUTUAL -> "Following @${currentProfile.username}"
              else -> "Unfollowed @${currentProfile.username}"
            }
            onNotice(msg)
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Could not update follow status.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun messageUser(onRequireAuth: () -> Unit, onOpenChat: (String) -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    val currentProfile = profile.value ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        when (val res = messagingRepository.startConversation(currentProfile.id, peerProfile = currentProfile)) {
          is AppResult.Success -> onOpenChat(res.data.id)
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Could not start conversation.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun blockOrUnblock(onNotice: (String) -> Unit) {
    val currentProfile = profile.value ?: return
    val blocked = relationship.value?.status == RelationshipStatus.BLOCKED_BY_ME
    viewModelScope.launch {
      val res = if (blocked) {
        profileRepository.unblockUser(currentProfile.id, currentProfile.username)
      } else {
        profileRepository.blockUser(currentProfile.id, currentProfile.username)
      }
      when (res) {
        is AppResult.Success -> onNotice(if (blocked) "User unblocked" else "User blocked")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun reportUser(reason: String, onNotice: (String) -> Unit) {
    val currentProfile = profile.value ?: return
    viewModelScope.launch {
      when (val res = profileRepository.reportUser(currentProfile.id, reason, null)) {
        is AppResult.Success -> onNotice("Profile reported")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}

class EditProfileViewModel(
  private val profileRepository: ProfileRepository,
) : ViewModel() {

  private val _saving = MutableStateFlow(false)
  val saving: StateFlow<Boolean> = _saving.asStateFlow()

  private val _techSuggestions = MutableStateFlow<List<String>>(emptyList())
  val techSuggestions: StateFlow<List<String>> = _techSuggestions.asStateFlow()

  private val _specSuggestions = MutableStateFlow<List<String>>(emptyList())
  val specSuggestions: StateFlow<List<String>> = _specSuggestions.asStateFlow()

  init {
    viewModelScope.launch {
      val (techs, specs) = profileRepository.getCatalogues()
      if (techs.isNotEmpty()) {
        _techSuggestions.value = techs.mapNotNull { it.label.takeIf(String::isNotBlank) }.distinct()
      }
      if (specs.isNotEmpty()) {
        _specSuggestions.value = specs.mapNotNull { it.label.takeIf(String::isNotBlank) }.distinct()
      }
    }
  }

  fun saveProfile(
    displayName: String,
    bio: String,
    location: String,
    experienceLevel: String?,
    technologies: List<String>? = null,
    specializations: List<String>? = null,
    githubUrl: String,
    linkedinUrl: String,
    portfolioUrl: String,
    privacy: ProfilePrivacyDto,
    avatarUri: Uri?,
    onSaved: () -> Unit,
    onError: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _saving.value = true
      try {
        val res = profileRepository.updateProfile(
          displayName = displayName,
          bio = bio,
          location = location,
          experienceLevel = experienceLevel,
          specializationIds = specializations,
          technologyIds = technologies,
          avatarUri = avatarUri,
        )
        if (res is AppResult.Error) {
          onError(res.message)
          return@launch
        }
        profileRepository.updateLinks(
          ProfileLinksDto(
            githubUrl = githubUrl.takeIf { it.isNotBlank() },
            linkedinUrl = linkedinUrl.takeIf { it.isNotBlank() },
            portfolioUrl = portfolioUrl.takeIf { it.isNotBlank() },
          ),
        )
        profileRepository.updatePrivacy(privacy)
        profileRepository.refreshMyProfile()
        onSaved()
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onError(t.localizedMessage ?: "Failed to save profile.")
      } finally {
        _saving.value = false
      }
    }
  }
}

class FollowRequestsViewModel(
  private val profileRepository: ProfileRepository,
) : ViewModel() {

  private val _loading = MutableStateFlow(true)
  val loading: StateFlow<Boolean> = _loading.asStateFlow()

  private val _requests = MutableStateFlow<List<FollowRequestDto>>(emptyList())
  val requests: StateFlow<List<FollowRequestDto>> = _requests.asStateFlow()

  private val _error = MutableStateFlow<String?>(null)
  val error: StateFlow<String?> = _error.asStateFlow()

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      _loading.value = true
      _error.value = null
      try {
        when (val res = profileRepository.listFollowRequests()) {
          is AppResult.Success -> _requests.value = res.data
          is AppResult.Error -> _error.value = res.message
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _error.value = t.localizedMessage ?: "Failed to load follow requests."
      } finally {
        _loading.value = false
      }
    }
  }

  fun accept(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = profileRepository.acceptFollowRequest(requestId)) {
        is AppResult.Success -> {
          _requests.value = _requests.value.filterNot { it.id == requestId }
          onNotice("Follow request accepted")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun decline(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = profileRepository.declineFollowRequest(requestId)) {
        is AppResult.Success -> {
          _requests.value = _requests.value.filterNot { it.id == requestId }
          onNotice("Follow request declined")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
