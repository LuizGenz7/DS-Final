package com.example.feature.communities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.CommunityEntity
import com.example.core.database.PostEntity
import com.example.core.network.CommunityMemberDto
import com.example.feature.auth.AuthRepository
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

data class CommunitiesUiState(
  val selectedSection: String = "recommended", // recommended|popular|new|joined
  val selectedCategory: String? = null,
  val searchQuery: String = "",
  val refreshing: Boolean = false,
  val errorMessage: String? = null,
)

class CommunitiesViewModel(
  private val repository: CommunityRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CommunitiesUiState())
  val uiState: StateFlow<CommunitiesUiState> = _uiState.asStateFlow()

  val communities: StateFlow<List<CommunityEntity>> = combine(
    repository.observeCommunities(),
    _uiState,
  ) { all, state ->
    all.filter { item ->
      val matchesSection = when (state.selectedSection) {
        "joined" -> item.membershipStatus in setOf("member", "moderator", "owner")
        else -> true
      }
      val matchesCategory = state.selectedCategory.isNullOrBlank() || item.categoryId == state.selectedCategory
      val matchesQuery = state.searchQuery.isBlank() ||
        item.name.contains(state.searchQuery, ignoreCase = true) ||
        item.description.contains(state.searchQuery, ignoreCase = true)
      matchesSection && matchesCategory && matchesQuery
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var hasTriggeredInitialLoad = false
  private var refreshJob: Job? = null
  private var refreshToken = 0L

  fun ensureLoaded() {
    if (!hasTriggeredInitialLoad) {
      hasTriggeredInitialLoad = true
      refresh()
    }
  }

  fun selectSection(section: String) {
    if (section == "joined" && !authRepository.hasActiveSession()) {
      _uiState.update { it.copy(errorMessage = "Sign in to view your joined communities.") }
      return
    }
    _uiState.update { it.copy(selectedSection = section, errorMessage = null) }
    refresh()
  }

  fun selectCategory(category: String?) {
    val next = if (_uiState.value.selectedCategory == category) null else category
    _uiState.update { it.copy(selectedCategory = next) }
    refresh()
  }

  fun updateQuery(q: String) {
    _uiState.update { it.copy(searchQuery = q) }
  }

  fun refresh() {
    val state = _uiState.value
    refreshJob?.cancel()
    val token = ++refreshToken
    refreshJob = viewModelScope.launch {
      _uiState.update { it.copy(refreshing = true, errorMessage = null) }
      try {
        when (
          val res = repository.refreshCommunities(
            filter = state.selectedSection,
            query = state.searchQuery,
            category = state.selectedCategory,
          )
        ) {
          is AppResult.Success -> if (refreshToken == token) _uiState.update { it.copy(refreshing = false) }
          is AppResult.Error -> if (refreshToken == token) _uiState.update { it.copy(refreshing = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false, errorMessage = t.localizedMessage ?: "Failed to load communities.") }
        }
      } finally {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false) }
        }
      }
    }
  }
}

data class CommunityDetailUiState(
  val activeTab: Int = 0, // 0 Posts, 1 About, 2 Members, 3 Rules
  val loading: Boolean = false,
  val actionLoading: Boolean = false,
  val members: List<CommunityMemberDto> = emptyList(),
  val errorMessage: String? = null,
)

class CommunityDetailViewModel(
  private val communityId: String,
  private val repository: CommunityRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CommunityDetailUiState())
  val uiState: StateFlow<CommunityDetailUiState> = _uiState.asStateFlow()

  val community: StateFlow<CommunityEntity?> = repository.observeCommunity(communityId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val posts: StateFlow<List<PostEntity>> = repository.observeCommunityPosts(communityId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  init {
    refresh()
  }

  fun selectTab(index: Int) {
    _uiState.update { it.copy(activeTab = index) }
    if (index == 2 && _uiState.value.members.isEmpty()) {
      loadMembers()
    }
  }

  fun refresh() {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val detailRes = repository.refreshCommunityDetail(communityId)
        val postsRes = repository.refreshCommunityPosts(communityId)
        val err = (detailRes as? AppResult.Error)?.message ?: (postsRes as? AppResult.Error)?.message
        _uiState.update { it.copy(loading = false, errorMessage = err) }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, errorMessage = t.localizedMessage ?: "Failed to load community.") }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  private fun loadMembers() {
    viewModelScope.launch {
      when (val res = repository.getMembers(communityId)) {
        is AppResult.Success -> _uiState.update { it.copy(members = res.data) }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun toggleMembership(onAuthRequired: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onAuthRequired()
      return
    }
    val current = community.value ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(actionLoading = true) }
      try {
        val isMember = current.membershipStatus in setOf("member", "moderator", "owner")
        val res = if (isMember) {
          repository.leaveCommunity(communityId, current.visibility == "private")
        } else {
          repository.joinCommunity(communityId)
        }
        when (res) {
          is AppResult.Success -> onNotice(
            when (res.data) {
              "pending" -> "Join request sent"
              "member" -> "Joined ${current.name}"
              "left", "not_member" -> "Left ${current.name}"
              else -> "Membership updated"
            },
          )
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Could not update membership.")
      } finally {
        _uiState.update { it.copy(actionLoading = false) }
      }
    }
  }

  fun reportCommunity(reason: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.reportCommunity(communityId, reason)) {
        is AppResult.Success -> onNotice("Report received")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
