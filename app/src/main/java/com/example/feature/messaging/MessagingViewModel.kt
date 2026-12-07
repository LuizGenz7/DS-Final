package com.example.feature.messaging

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.ConversationEntity
import com.example.core.database.JsonCodec
import com.example.core.database.MessageEntity
import com.example.core.database.MessageRequestEntity
import com.example.core.media.AudioWaveformExtractor
import com.example.core.network.AttachmentKind
import com.example.core.network.CloudinaryUploader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationsUiState(
  val selectedTab: Int = 0, // 0 Chats, 1 Message Requests
  val searchQuery: String = "",
  val refreshing: Boolean = false,
  val errorMessage: String? = null,
)

class ConversationsViewModel(
  private val repository: MessagingRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ConversationsUiState())
  val uiState: StateFlow<ConversationsUiState> = _uiState.asStateFlow()

  val conversations: StateFlow<List<ConversationEntity>> = repository.observeConversations()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val requests: StateFlow<List<MessageRequestEntity>> = repository.observeMessageRequests()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  init {
    refreshAll()
    viewModelScope.launch {
      while (true) {
        delay(15_000L)
        repository.refreshConversations()
        repository.refreshMessageRequests()
      }
    }
  }

  fun selectTab(index: Int) = _uiState.update { it.copy(selectedTab = index) }

  fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }

  fun refreshAll() {
    viewModelScope.launch {
      _uiState.update { it.copy(refreshing = true, errorMessage = null) }
      try {
        val convRes = repository.refreshConversations()
        repository.refreshMessageRequests()
        _uiState.update {
          it.copy(
            refreshing = false,
            errorMessage = (convRes as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            refreshing = false,
            errorMessage = t.localizedMessage ?: "Failed to refresh conversations.",
          )
        }
      } finally {
        _uiState.update { it.copy(refreshing = false) }
      }
    }
  }

  fun acceptRequest(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.acceptMessageRequest(requestId)) {
        is AppResult.Success -> onNotice("Request accepted")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun declineRequest(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.declineMessageRequest(requestId)) {
        is AppResult.Success -> onNotice("Request declined")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun blockRequester(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.blockMessageRequester(requestId)) {
        is AppResult.Success -> onNotice("Sender blocked")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun deleteConversation(conversationId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.deleteConversation(conversationId)) {
        is AppResult.Success -> onNotice("Conversation deleted")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}

data class ChatUiState(
  val composerText: String = "",
  val pendingAttachments: List<PendingChatAttachment> = emptyList(),
  val replyingTo: MessageEntity? = null,
  val infoMessage: MessageEntity? = null,
  val showConversationInfo: Boolean = false,
  val loading: Boolean = false,
  val sending: Boolean = false,
  val errorMessage: String? = null,
)

class ChatViewModel(
  private val conversationId: String,
  private val repository: MessagingRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ChatUiState())
  val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

  val conversation: StateFlow<ConversationEntity?> = repository.observeConversation(conversationId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val messages: StateFlow<List<MessageEntity>> = repository.observeMessages(conversationId)
    .map { list ->
      list.sortedWith(
        compareBy<MessageEntity>(
          { TimeUtils.parseIsoMillis(it.createdAt).let { ms -> if (ms == 0L) Long.MAX_VALUE else ms } },
          { it.createdAt },
          { it.id },
        ),
      )
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pendingRequest: StateFlow<MessageRequestEntity?> = repository.observeMessageRequestForConversation(conversationId)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  private var typingJob: Job? = null

  init {
    refreshAndMarkRead()
    // Keep the open thread synchronized while its ViewModel is active.
    // The API currently exposes REST rather than a socket stream; polling is bounded and cancellable.
    viewModelScope.launch {
      while (true) {
        delay(5_000L)
        repository.refreshMessages(conversationId, loadAllPages = false)
        repository.markConversationRead(conversationId)
      }
    }
  }

  fun refreshAndMarkRead() {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      try {
        val res = repository.refreshMessages(conversationId, loadAllPages = true)
        if (messages.value.isEmpty() || conversation.value?.status == "request_pending") {
          repository.refreshMessageRequests()
        }
        repository.markConversationRead(conversationId)
        _uiState.update {
          it.copy(
            loading = false,
            errorMessage = (res as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            loading = false,
            errorMessage = t.localizedMessage ?: "Failed to load messages.",
          )
        }
      } finally {
        _uiState.update { it.copy(loading = false) }
      }
    }
  }

  fun acceptPendingRequest(requestId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.acceptMessageRequest(requestId)) {
        is AppResult.Success -> {
          onNotice("Request accepted")
          refreshAndMarkRead()
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun declinePendingRequest(requestId: String, onDeclined: () -> Unit, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.declineMessageRequest(requestId)) {
        is AppResult.Success -> {
          onNotice("Request declined")
          onDeclined()
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun onComposerChange(text: String) {
    _uiState.update { it.copy(composerText = text) }
    typingJob?.cancel()
    if (text.isNotBlank()) {
      typingJob = viewModelScope.launch {
        repository.setTyping(conversationId, true)
        delay(3000L)
        repository.setTyping(conversationId, false)
      }
    }
  }

  fun startReply(message: MessageEntity) {
    _uiState.update { it.copy(replyingTo = message) }
  }

  fun cancelReply() {
    _uiState.update { it.copy(replyingTo = null) }
  }

  fun openMessageInfo(message: MessageEntity?) {
    if (message == null) {
      _uiState.update { it.copy(showConversationInfo = true, infoMessage = null) }
    } else {
      _uiState.update { it.copy(infoMessage = message, showConversationInfo = false) }
    }
  }

  fun closeMessageInfo() {
    _uiState.update { it.copy(infoMessage = null, showConversationInfo = false) }
  }

  fun addAttachment(
    context: Context,
    uri: Uri,
    kind: AttachmentKind,
    onNotice: (String) -> Unit,
  ) {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri)
    var fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
    var sizeBytes = 0L
    runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (nameIdx >= 0) {
            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { fileName = it }
          }
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
            sizeBytes = cursor.getLong(sizeIdx)
          }
        }
      }
    }

    val maxBytes = when (kind) {
      AttachmentKind.IMAGE -> CloudinaryUploader.MAX_MESSAGE_IMAGE_BYTES
      AttachmentKind.AUDIO -> CloudinaryUploader.MAX_AUDIO_BYTES
      AttachmentKind.VIDEO, AttachmentKind.DOCUMENT -> CloudinaryUploader.MAX_MEDIA_OR_DOC_BYTES
    }
    if (sizeBytes > maxBytes) {
      val maxMb = maxBytes / (1024L * 1024L)
      onNotice("$fileName exceeds the $maxMb MB limit.")
      return
    }
    if (_uiState.value.pendingAttachments.size >= 4) {
      onNotice("You can attach up to 4 files per message.")
      return
    }

    if (kind == AttachmentKind.AUDIO) {
      addAudioAttachment(
        context = context,
        uri = uri,
        durationMs = 0L,
        waveform = emptyList(),
        fileName = fileName,
        onNotice = onNotice,
      )
      return
    }

    _uiState.update {
      it.copy(
        pendingAttachments = it.pendingAttachments + PendingChatAttachment(
          uri = uri,
          kind = kind,
          fileName = fileName,
          mimeType = mimeType,
          sizeBytes = sizeBytes,
        ),
      )
    }
  }

  fun addAudioAttachment(
    context: Context,
    uri: Uri,
    durationMs: Long,
    waveform: List<Float>,
    fileName: String,
    onNotice: (String) -> Unit,
  ) {
    if (_uiState.value.pendingAttachments.size >= 4) {
      onNotice("You can attach up to 4 files per message.")
      return
    }
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri) ?: "audio/mp4"
    var resolvedName = fileName
    var sizeBytes = 0L
    runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { resolvedName = it }
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
        }
      }
    }
    if (sizeBytes == 0L && uri.scheme == "file") {
      sizeBytes = uri.path?.let { java.io.File(it).length() } ?: 0L
    }
    if (sizeBytes > CloudinaryUploader.MAX_AUDIO_BYTES) {
      onNotice("$resolvedName exceeds the 15 MB audio limit.")
      return
    }

    viewModelScope.launch {
      val extracted = if (durationMs <= 0L || waveform.isEmpty()) {
        AudioWaveformExtractor.extract(context, uri)
      } else null
      val finalDuration = if (durationMs > 0L) durationMs else extracted?.durationMs ?: 0L
      val finalWaveform = if (waveform.isNotEmpty()) waveform else extracted?.waveform.orEmpty()
      _uiState.update {
        it.copy(
          pendingAttachments = it.pendingAttachments + PendingChatAttachment(
            uri = uri,
            kind = AttachmentKind.AUDIO,
            fileName = resolvedName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            durationMs = finalDuration,
            waveform = finalWaveform,
          ),
        )
      }
    }
  }

  fun removeAttachment(localId: String) {
    _uiState.update { state ->
      state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.localId == localId })
    }
  }

  fun sendMessage(
    currentAccountId: String?,
    peerDisplayName: String,
    onNotice: (String) -> Unit,
  ) {
    val snapshot = _uiState.value
    val text = snapshot.composerText.trim()
    val attachments = snapshot.pendingAttachments
    if (text.isBlank() && attachments.isEmpty()) return

    val replyTarget = snapshot.replyingTo?.let { replyMsg ->
      val replySender = if (!currentAccountId.isNullOrBlank() && replyMsg.senderId == currentAccountId) {
        "You"
      } else {
        peerDisplayName
      }
      val replyPreview = replyMsg.text.ifBlank {
        val media = JsonCodec.decodeMedia(replyMsg.attachmentsJson)
        media.firstOrNull()?.fileName ?: if (media.isNotEmpty()) "Attachment" else "Message"
      }
      ReplyTarget(
        messageId = replyMsg.id,
        senderName = replySender,
        text = replyPreview,
      )
    }

    _uiState.update {
      it.copy(
        composerText = "",
        pendingAttachments = emptyList(),
        replyingTo = null,
        sending = true,
      )
    }
    viewModelScope.launch {
      try {
        repository.setTyping(conversationId, false)
        val res = repository.sendMessage(
          conversationId = conversationId,
          text = text,
          attachments = attachments,
          replyTo = replyTarget,
        )
        if (res is AppResult.Error) {
          onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to send message.")
      } finally {
        _uiState.update { it.copy(sending = false) }
      }
    }
  }

  fun retryFailedMessage(message: MessageEntity, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      val res = repository.sendMessage(conversationId, message.text, existingLocalMessage = message)
      if (res is AppResult.Error) onNotice(res.message)
    }
  }

  fun toggleMessageReaction(message: MessageEntity, emoji: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      val res = repository.toggleMessageReaction(message, emoji)
      if (res is AppResult.Error) onNotice(res.message)
    }
  }

  fun reportConversation(reason: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.reportConversation(conversationId, reason)) {
        is AppResult.Success -> onNotice("Conversation reported")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun deleteConversation(onDeleted: () -> Unit, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.deleteConversation(conversationId)) {
        is AppResult.Success -> {
          onNotice("Conversation deleted")
          onDeleted()
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
