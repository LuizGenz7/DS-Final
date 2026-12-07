package com.example.feature.home

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.CommentEntity
import com.example.core.database.PostEntity
import com.example.core.media.AudioWaveformExtractor
import com.example.feature.auth.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PostDetailUiState(
  val loading: Boolean = false,
  val sendingComment: Boolean = false,
  val commentText: String = "",
  val pendingAudio: PendingAudioAttachment? = null,
  val replyToCommentId: String? = null,
  val replyToAuthor: String? = null,
  val errorMessage: String? = null,
)

class PostDetailViewModel(
  private val postId: String,
  private val socialRepository: SocialRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PostDetailUiState())
  val uiState: StateFlow<PostDetailUiState> = _uiState.asStateFlow()

  val post: StateFlow<PostEntity?> = socialRepository.observePost(postId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val comments: StateFlow<List<CommentEntity>> = socialRepository.observeComments(postId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val postRes = socialRepository.refreshPostDetail(postId)
        val commentsRes = socialRepository.refreshComments(postId)
        val err = (postRes as? AppResult.Error)?.message ?: (commentsRes as? AppResult.Error)?.message
        _uiState.update { it.copy(loading = false, errorMessage = err) }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loading = false, errorMessage = t.localizedMessage ?: "Failed to load post.") }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  fun updateCommentText(text: String) = _uiState.update { it.copy(commentText = text) }

  fun attachAudio(
    context: Context,
    uri: Uri,
    durationMs: Long,
    waveform: List<Float>,
    fileName: String,
  ) {
    if (durationMs > 0L && waveform.isNotEmpty()) {
      _uiState.update { it.copy(pendingAudio = PendingAudioAttachment(uri, durationMs, waveform, fileName)) }
    } else {
      viewModelScope.launch {
        val extracted = AudioWaveformExtractor.extract(context, uri)
        _uiState.update {
          it.copy(pendingAudio = PendingAudioAttachment(uri, extracted.durationMs, extracted.waveform, fileName))
        }
      }
    }
  }

  fun clearPendingAudio() = _uiState.update { it.copy(pendingAudio = null) }

  fun startReply(commentId: String, authorUsername: String) {
    _uiState.update { it.copy(replyToCommentId = commentId, replyToAuthor = authorUsername) }
  }

  fun cancelReply() {
    _uiState.update { it.copy(replyToCommentId = null, replyToAuthor = null) }
  }

  fun sendComment(onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    val text = _uiState.value.commentText.trim()
    val audio = _uiState.value.pendingAudio
    if (text.isBlank() && audio == null) return
    val parentId = _uiState.value.replyToCommentId

    viewModelScope.launch {
      _uiState.update { it.copy(sendingComment = true, errorMessage = null) }
      try {
        when (val res = socialRepository.addComment(postId, text, parentId, audio)) {
          is AppResult.Success -> {
            _uiState.update {
              it.copy(
                sendingComment = false,
                commentText = "",
                pendingAudio = null,
                replyToCommentId = null,
                replyToAuthor = null,
              )
            }
            onNotice(if (res.data) "Comment posted" else "Offline · comment queued to sync")
          }
          is AppResult.Error -> _uiState.update {
            it.copy(sendingComment = false, errorMessage = res.message)
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(sendingComment = false, errorMessage = t.localizedMessage ?: "Failed to post comment.")
        }
      } finally {
        _uiState.update { it.copy(sendingComment = false) }
      }
    }
  }

  fun togglePostReaction(post: PostEntity, emoji: String, onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.togglePostReaction(post, emoji)
      if (res is AppResult.Error) onNotice(res.message)
    }
  }

  fun toggleCommentLike(comment: CommentEntity, onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.toggleCommentLike(comment)
      if (res is AppResult.Error) onNotice(res.message)
    }
  }

  fun toggleCommentReaction(comment: CommentEntity, emoji: String, onRequireAuth: () -> Unit, onNotice: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      onRequireAuth()
      return
    }
    viewModelScope.launch {
      val res = socialRepository.toggleCommentReaction(comment, emoji)
      if (res is AppResult.Error) onNotice(res.message)
    }
  }

  fun updatePost(postId: String, text: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = socialRepository.updatePost(postId, text)) {
        is AppResult.Success -> onNotice("Post updated")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun deletePost(postId: String, onDeleted: () -> Unit, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = socialRepository.deletePost(postId)) {
        is AppResult.Success -> {
          onNotice("Post deleted")
          onDeleted()
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
