package com.example.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.PostEntity
import com.example.core.datastore.PreferencesRepository
import com.example.feature.auth.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
  val feedMode: String = "personalized", // personalized|following|latest
  val selectedTopic: String? = null,
  val refreshing: Boolean = false,
  val loadingMore: Boolean = false,
  val nextCursor: String? = null,
  val errorMessage: String? = null,
)

class HomeViewModel(
  private val socialRepository: SocialRepository,
  private val preferencesRepository: PreferencesRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val posts: StateFlow<List<PostEntity>> = _uiState
    .flatMapLatest { state -> socialRepository.observeFeed(state.feedMode) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val topicChips = listOf("kotlin", "compose", "ai", "nextjs", "architecture", "opensource")

  private var hasTriggeredInitialLoad = false
  private var refreshJob: Job? = null
  private var loadMoreJob: Job? = null
  private var refreshToken = 0L
  private var loadMoreToken = 0L

  init {
    val initialMode = if (authRepository.hasActiveSession()) "personalized" else "latest"
    _uiState.update { it.copy(feedMode = initialMode) }
  }

  fun ensureLoadedForSession(isSignedIn: Boolean) {
    val currentMode = _uiState.value.feedMode
    if (isSignedIn && currentMode == "latest" && !hasTriggeredInitialLoad) {
      _uiState.update { it.copy(feedMode = "personalized") }
    } else if (!isSignedIn && currentMode != "latest") {
      _uiState.update { it.copy(feedMode = "latest") }
    }
    if (!hasTriggeredInitialLoad) {
      hasTriggeredInitialLoad = true
      refresh()
    }
  }

  fun selectFeedMode(mode: String) {
    if (!authRepository.hasActiveSession() && mode != "latest") {
      _uiState.update { it.copy(errorMessage = "Sign in to view your personalized or following feeds.") }
      return
    }
    _uiState.update { it.copy(feedMode = mode, errorMessage = null, nextCursor = null) }
    viewModelScope.launch {
      preferencesRepository.setPreferredFeedMode(mode)
      refresh()
    }
  }

  fun selectTopic(topic: String?) {
    val next = if (_uiState.value.selectedTopic == topic) null else topic
    _uiState.update { it.copy(selectedTopic = next, nextCursor = null) }
    refresh()
  }

  fun refresh() {
    val state = _uiState.value
    refreshJob?.cancel()
    loadMoreJob?.cancel()
    loadMoreToken++
    val token = ++refreshToken
    refreshJob = viewModelScope.launch {
      _uiState.update { it.copy(refreshing = true, loadingMore = false, errorMessage = null) }
      try {
        when (val res = socialRepository.refreshFeed(state.feedMode, topic = state.selectedTopic, cursor = null)) {
          is AppResult.Success -> if (refreshToken == token) {
            _uiState.update { it.copy(refreshing = false, nextCursor = res.data, errorMessage = null) }
          }
          is AppResult.Error -> if (refreshToken == token) {
            _uiState.update { it.copy(refreshing = false, errorMessage = res.message) }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false, errorMessage = t.localizedMessage ?: "Failed to refresh feed.") }
        }
      } finally {
        if (refreshToken == token) {
          _uiState.update { it.copy(refreshing = false) }
        }
      }
    }
  }

  fun loadMore() {
    val state = _uiState.value
    val cursor = state.nextCursor ?: return
    if (state.loadingMore || state.refreshing) return
    val token = ++loadMoreToken
    loadMoreJob = viewModelScope.launch {
      _uiState.update { it.copy(loadingMore = true) }
      try {
        when (val res = socialRepository.refreshFeed(state.feedMode, topic = state.selectedTopic, cursor = cursor)) {
          is AppResult.Success -> if (loadMoreToken == token) {
            _uiState.update { it.copy(loadingMore = false, nextCursor = res.data) }
          }
          is AppResult.Error -> if (loadMoreToken == token) {
            _uiState.update { it.copy(loadingMore = false, errorMessage = res.message) }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (loadMoreToken == token) {
          _uiState.update { it.copy(loadingMore = false, errorMessage = t.localizedMessage ?: "Failed to load more posts.") }
        }
      } finally {
        if (loadMoreToken == token) {
          _uiState.update { it.copy(loadingMore = false) }
        }
      }
    }
  }

  fun toggleLike(post: PostEntity, onAuthRequired: () -> Unit, onMessage: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onAuthRequired()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.toggleLike(post)
      if (res is AppResult.Error) onMessage(res.message)
    }
  }

  fun toggleBookmark(post: PostEntity, onAuthRequired: () -> Unit, onMessage: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onAuthRequired()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.toggleBookmark(post)
      if (res is AppResult.Success) onMessage(if (post.bookmarked) "Removed bookmark" else "Saved to bookmarks")
      else if (res is AppResult.Error) onMessage(res.message)
    }
  }

  fun toggleRepost(post: PostEntity, onAuthRequired: () -> Unit, onMessage: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onAuthRequired()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.toggleRepost(post)
      if (res is AppResult.Success) onMessage(if (post.reposted) "Removed repost" else "Reposted")
      else if (res is AppResult.Error) onMessage(res.message)
    }
  }

  fun togglePostReaction(post: PostEntity, emoji: String, onAuthRequired: () -> Unit, onMessage: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onAuthRequired()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.togglePostReaction(post, emoji)
      if (res is AppResult.Error) onMessage(res.message)
    }
  }

  fun updatePost(postId: String, text: String, onMessage: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = socialRepository.updatePost(postId, text)) {
        is AppResult.Success -> onMessage("Post updated")
        is AppResult.Error -> onMessage(res.message)
      }
    }
  }

  fun deletePost(postId: String, onMessage: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = socialRepository.deletePost(postId)) {
        is AppResult.Success -> onMessage("Post deleted")
        is AppResult.Error -> onMessage(res.message)
      }
    }
  }
}
