package com.example.feature.assistant

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.AssistantConversationEntity
import com.example.core.database.AssistantMessageEntity
import com.example.core.network.AiSuggestionDto
import com.example.core.network.AiUsageDto
import com.example.feature.auth.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssistantUiState(
  val activeConversationId: String? = null,
  val composerText: String = "",
  val selectedMode: AssistantMode = AssistantMode.ASK,
  val selectedCategory: TemplateCategory = TemplateCategory.ALL,
  val showAllTemplates: Boolean = false,
  val pendingTemplateCategory: String? = null,
  val attachedFile: AttachedCodeFile? = null,
  val attachmentError: String? = null,
  val streaming: Boolean = false,
  val streamingPreview: String = "",
  val usage: AiUsageDto? = null,
  val suggestions: List<AiSuggestionDto> = emptyList(),
  val conversationsLoading: Boolean = false,
  val conversationsError: String? = null,
  val historySearchQuery: String = "",
  val errorMessage: String? = null,
  val errorKind: AssistantErrorKind? = null,
  val canRetryLastPrompt: Boolean = false,
)

class AssistantViewModel(
  private val repository: AssistantRepository,
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AssistantUiState())
  val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

  val conversations: StateFlow<List<AssistantConversationEntity>> = repository.observeConversations()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val messages: StateFlow<List<AssistantMessageEntity>> = _uiState.flatMapLatest { state ->
    val convId = state.activeConversationId
    if (convId.isNullOrBlank()) flowOf(emptyList()) else repository.observeMessages(convId)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var streamJob: Job? = null
  private var activeStreamToken: Long = 0L
  private var lastFailedPromptText: String? = null
  private var lastFailedMode: AssistantMode = AssistantMode.ASK
  private var lastFailedTemplateCategory: String? = null
  private var lastFailedAttachment: AttachedCodeFile? = null

  init {
    refreshBootstrap()
  }

  fun refreshBootstrap() {
    if (!authRepository.hasActiveSession()) return
    viewModelScope.launch {
      refreshConversationsList()
      when (val usageRes = repository.getUsage()) {
        is AppResult.Success -> _uiState.update { it.copy(usage = usageRes.data) }
        is AppResult.Error -> {}
      }
      when (val sugRes = repository.getSuggestions()) {
        is AppResult.Success -> _uiState.update { it.copy(suggestions = sugRes.data) }
        is AppResult.Error -> {}
      }
    }
  }

  fun refreshConversationsList() {
    if (!authRepository.hasActiveSession()) return
    viewModelScope.launch {
      _uiState.update { it.copy(conversationsLoading = true, conversationsError = null) }
      try {
        when (val res = repository.refreshConversations()) {
          is AppResult.Success -> {
            _uiState.update { it.copy(conversationsLoading = false, conversationsError = null) }
          }
          is AppResult.Error -> {
            val classified = classifyAssistantError(res.code, res.httpStatus, res.message)
            _uiState.update {
              it.copy(
                conversationsLoading = false,
                conversationsError = classified.userMessage,
              )
            }
          }
        }
      } finally {
        _uiState.update { it.copy(conversationsLoading = false) }
      }
    }
  }

  fun selectConversation(conversationId: String) {
    activeStreamToken++
    streamJob?.cancel()
    _uiState.update {
      it.copy(
        activeConversationId = conversationId,
        streaming = false,
        streamingPreview = "",
        errorMessage = null,
        errorKind = null,
        canRetryLastPrompt = false,
      )
    }
    viewModelScope.launch {
      repository.refreshMessages(conversationId)
    }
  }

  fun startNewConversation() {
    activeStreamToken++
    streamJob?.cancel()
    _uiState.update {
      it.copy(
        activeConversationId = null,
        streaming = false,
        streamingPreview = "",
        errorMessage = null,
        errorKind = null,
        canRetryLastPrompt = false,
        pendingTemplateCategory = null,
      )
    }
  }

  fun renameConversation(conversationId: String, newTitle: String, onNotice: (String) -> Unit) {
    val cleanTitle = newTitle.trim()
    if (cleanTitle.isBlank()) return
    viewModelScope.launch {
      when (val res = repository.renameConversation(conversationId, cleanTitle)) {
        is AppResult.Success -> onNotice("Conversation renamed")
        is AppResult.Error -> onNotice(classifyAssistantError(res.code, res.httpStatus, res.message).userMessage)
      }
    }
  }

  fun deleteConversation(conversationId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.deleteConversation(conversationId)) {
        is AppResult.Success -> {
          if (_uiState.value.activeConversationId == conversationId) {
            startNewConversation()
          }
          onNotice("Conversation deleted")
        }
        is AppResult.Error -> onNotice(classifyAssistantError(res.code, res.httpStatus, res.message).userMessage)
      }
    }
  }

  fun updateHistorySearch(query: String) {
    _uiState.update { it.copy(historySearchQuery = query) }
  }

  fun selectMode(mode: AssistantMode) {
    _uiState.update { it.copy(selectedMode = mode) }
  }

  fun selectCategory(category: TemplateCategory) {
    _uiState.update { it.copy(selectedCategory = category) }
  }

  fun toggleShowAllTemplates() {
    _uiState.update { it.copy(showAllTemplates = !it.showAllTemplates) }
  }

  /**
   * Populates the composer with the template's prompt without automatically sending.
   */
  fun selectTemplate(template: StarterTemplate) {
    _uiState.update {
      it.copy(
        composerText = template.prompt,
        selectedMode = template.recommendedMode,
        pendingTemplateCategory = template.category.apiSlug,
        errorMessage = null,
        errorKind = null,
      )
    }
  }

  fun populateComposer(prompt: String, category: String? = null) {
    _uiState.update {
      it.copy(
        composerText = prompt,
        pendingTemplateCategory = category,
        errorMessage = null,
        errorKind = null,
      )
    }
  }

  fun onComposerChange(text: String) {
    _uiState.update {
      it.copy(
        composerText = text,
        pendingTemplateCategory = if (text.isBlank()) null else it.pendingTemplateCategory,
      )
    }
  }

  fun attachCodeFile(context: Context, uri: Uri) {
    when (val result = AssistantAttachmentHelper.readCodeFile(context, uri)) {
      is AttachmentLoadResult.Success -> {
        _uiState.update {
          it.copy(
            attachedFile = result.file,
            attachmentError = null,
          )
        }
      }
      is AttachmentLoadResult.Error -> {
        _uiState.update {
          it.copy(
            attachmentError = result.message,
          )
        }
      }
    }
  }

  fun clearAttachedFile() {
    _uiState.update { it.copy(attachedFile = null, attachmentError = null) }
  }

  fun clearAttachmentError() {
    _uiState.update { it.copy(attachmentError = null) }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null, errorKind = null, canRetryLastPrompt = false) }
  }

  fun sendPrompt(
    promptOverride: String? = null,
    projectId: String? = null,
    selectedCode: String? = null,
  ) {
    val snapshot = _uiState.value
    val text = (promptOverride ?: snapshot.composerText).trim()
    if (text.isBlank() || snapshot.streaming) return

    val activeMode = snapshot.selectedMode
    val templateCat = snapshot.pendingTemplateCategory
    val activeAttachment = snapshot.attachedFile
    val effectiveSelectedCode = selectedCode ?: activeAttachment?.toSelectedCodePayload()
    val currentConvId = snapshot.activeConversationId

    lastFailedPromptText = text
    lastFailedMode = activeMode
    lastFailedTemplateCategory = templateCat
    lastFailedAttachment = activeAttachment

    _uiState.update {
      it.copy(
        composerText = if (promptOverride == null) "" else it.composerText,
        attachedFile = null,
        attachmentError = null,
        pendingTemplateCategory = null,
        streaming = true,
        streamingPreview = "",
        errorMessage = null,
        errorKind = null,
        canRetryLastPrompt = false,
      )
    }

    streamJob?.cancel()
    val token = ++activeStreamToken
    streamJob = viewModelScope.launch {
      try {
        repository.sendChatStream(
          conversationId = currentConvId,
          messageText = text,
          projectId = projectId,
          selectedCode = effectiveSelectedCode,
          mode = activeMode,
          templateCategory = templateCat,
        ).collect { event ->
          if (activeStreamToken != token) return@collect
          when (event) {
            is StreamEvent.Started -> {
              _uiState.update { it.copy(activeConversationId = event.conversationId) }
            }
            is StreamEvent.Delta -> {
              _uiState.update { it.copy(streamingPreview = event.fullText) }
            }
            is StreamEvent.Completed -> {
              lastFailedPromptText = null
              lastFailedAttachment = null
              _uiState.update {
                it.copy(
                  activeConversationId = event.conversationId,
                  streaming = false,
                  streamingPreview = "",
                  usage = event.usage ?: it.usage,
                  errorMessage = null,
                  errorKind = null,
                  canRetryLastPrompt = false,
                )
              }
              refreshUsageQuietly()
            }
            is StreamEvent.Error -> {
              val classified = classifyAssistantError(event.code, event.httpStatus, event.message)
              _uiState.update { current ->
                current.copy(
                  composerText = current.composerText.ifBlank { lastFailedPromptText.orEmpty() },
                  attachedFile = current.attachedFile ?: lastFailedAttachment,
                  selectedMode = lastFailedMode,
                  pendingTemplateCategory = lastFailedTemplateCategory,
                  streaming = false,
                  streamingPreview = "",
                  errorMessage = classified.userMessage,
                  errorKind = classified.kind,
                  canRetryLastPrompt = true,
                )
              }
            }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (activeStreamToken == token) {
          val classified = classifyAssistantError("UNKNOWN", null, t.localizedMessage)
          _uiState.update { current ->
            current.copy(
              composerText = current.composerText.ifBlank { lastFailedPromptText.orEmpty() },
              attachedFile = current.attachedFile ?: lastFailedAttachment,
              selectedMode = lastFailedMode,
              pendingTemplateCategory = lastFailedTemplateCategory,
              streaming = false,
              streamingPreview = "",
              errorMessage = classified.userMessage,
              errorKind = classified.kind,
              canRetryLastPrompt = true,
            )
          }
        }
      } finally {
        if (activeStreamToken == token) {
          _uiState.update { it.copy(streaming = false, streamingPreview = "") }
        }
      }
    }
  }

  fun retryLastPrompt() {
    val text = _uiState.value.composerText.ifBlank { lastFailedPromptText.orEmpty() }.trim()
    if (text.isBlank()) {
      refreshBootstrap()
      return
    }
    sendPrompt()
  }

  fun stopStreaming() {
    activeStreamToken++
    streamJob?.cancel()
    _uiState.update { it.copy(streaming = false, streamingPreview = "") }
  }

  fun regenerate(messageId: String, onNotice: (String) -> Unit) {
    val convId = _uiState.value.activeConversationId ?: return
    if (_uiState.value.streaming) return
    streamJob?.cancel()
    val token = ++activeStreamToken
    streamJob = viewModelScope.launch {
      _uiState.update { it.copy(streaming = true, errorMessage = null, errorKind = null) }
      try {
        when (val res = repository.regenerateMessage(messageId, convId)) {
          is AppResult.Success -> {
            if (activeStreamToken == token) {
              _uiState.update { it.copy(streaming = false) }
            }
          }
          is AppResult.Error -> {
            if (activeStreamToken == token) {
              val classified = classifyAssistantError(res.code, res.httpStatus, res.message)
              _uiState.update {
                it.copy(
                  streaming = false,
                  errorMessage = classified.userMessage,
                  errorKind = classified.kind,
                )
              }
              onNotice(classified.userMessage)
            }
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        if (activeStreamToken == token) {
          val classified = classifyAssistantError("UNKNOWN", null, t.localizedMessage)
          _uiState.update {
            it.copy(
              streaming = false,
              errorMessage = classified.userMessage,
              errorKind = classified.kind,
            )
          }
          onNotice(classified.userMessage)
        }
      } finally {
        if (activeStreamToken == token) {
          _uiState.update { it.copy(streaming = false, streamingPreview = "") }
        }
      }
    }
  }

  fun submitFeedback(messageId: String, rating: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.submitFeedback(messageId, rating)) {
        is AppResult.Success -> onNotice(if (rating == "helpful") "Marked helpful" else "Feedback sent")
        is AppResult.Error -> onNotice(classifyAssistantError(res.code, res.httpStatus, res.message).userMessage)
      }
    }
  }

  private fun refreshUsageQuietly() {
    viewModelScope.launch {
      (repository.getUsage() as? AppResult.Success)?.let { res ->
        _uiState.update { it.copy(usage = res.data) }
      }
    }
  }
}
