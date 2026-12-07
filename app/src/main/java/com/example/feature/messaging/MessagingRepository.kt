package com.example.feature.messaging

import android.net.Uri
import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.ConversationEntity
import com.example.core.database.JsonCodec
import com.example.core.database.MessageEntity
import com.example.core.database.MessageRequestEntity
import com.example.core.database.MessagingDao
import com.example.core.database.ProfileDao
import com.example.core.database.ProfileEntity
import com.example.core.database.toEntity
import com.example.core.network.AttachmentKind
import com.example.core.network.ChatMessageDto
import com.example.core.network.CloudinaryUploader
import com.example.core.network.ConversationCreateRequestDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.MediaAttachmentDto
import com.example.core.network.MessageCreateRequestDto
import com.example.core.network.MessagesListDto
import com.example.core.network.MessagingApiTraceEntry
import com.example.core.network.MessagingApiTraceStore
import com.example.core.network.ReactionToggleRequestDto
import com.example.core.network.ReportRequestDto
import com.example.core.network.safeApiCall
import com.example.core.network.safeApiEnvelopeCall
import com.example.core.security.AuthSessionMetadata
import com.example.core.security.AuthSessionStorage
import com.example.core.sync.OutboxManager
import com.example.core.sync.OutboxMessagePayload
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

data class PendingChatAttachment(
  val localId: String = UUID.randomUUID().toString(),
  val uri: Uri,
  val kind: AttachmentKind,
  val fileName: String,
  val mimeType: String? = null,
  val sizeBytes: Long = 0L,
  val durationMs: Long? = null,
  val waveform: List<Float>? = null,
)

data class ReplyTarget(
  val messageId: String,
  val senderName: String,
  val text: String,
)

class MessagingRepository(
  private val api: DevSphereApiService,
  private val dao: MessagingDao,
  private val tokenStorage: AuthSessionStorage,
  private val outboxManager: OutboxManager,
  private val profileDao: ProfileDao? = null,
  private val apiTraceStore: MessagingApiTraceStore? = null,
  private val cloudinaryUploader: CloudinaryUploader? = null,
) {

  val apiTraces: StateFlow<List<MessagingApiTraceEntry>> =
    apiTraceStore?.entries ?: MutableStateFlow<List<MessagingApiTraceEntry>>(emptyList()).asStateFlow()

  fun observeConversations(): Flow<List<ConversationEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeConversations(meta.accountId)
    }

  fun observeTotalUnreadCount(): Flow<Int> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(0) else dao.observeTotalUnreadMessages(meta.accountId)
    }

  fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(null) else dao.observeConversation(meta.accountId, conversationId)
    }

  fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeMessages(meta.accountId, conversationId)
    }

  fun observeMessageRequests(): Flow<List<MessageRequestEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeMessageRequests(meta.accountId)
    }

  fun observeMessageRequestForConversation(conversationId: String): Flow<MessageRequestEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(null) else dao.observeMessageRequestByConversationId(meta.accountId, conversationId)
    }

  suspend fun refreshConversations(cursor: String? = null): AppResult<String?> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(null)
    val meta = tokenStorage.sessionMetadata.value
    val accountId = meta?.accountId ?: tokenStorage.getCurrentAccountId()
    val res = safeApiEnvelopeCall { api.listConversations(cursor = cursor, limit = 50) }
    return when (res) {
      is AppResult.Success -> {
        val listDto = res.data.data
        val rawEntities = listDto?.items.orEmpty().map {
          it.toEntity(accountId = accountId, selfUsername = meta?.username)
        }
        val hydrated = hydrateConversations(accountId, rawEntities)
        dao.upsertConversations(hydrated)
        val next = listDto?.nextCursor?.takeIf { it.isNotBlank() }
          ?: res.data.meta?.pagination?.nextCursor?.takeIf { it.isNotBlank() }
        AppResult.Success(next)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshMessageRequests(cursor: String? = null): AppResult<String?> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(null)
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.listMessageRequests(cursor = cursor) }
    return when (res) {
      is AppResult.Success -> {
        dao.upsertMessageRequests(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun startConversation(
    recipientUserId: String,
    initialMessage: String? = null,
    peerProfile: ProfileEntity? = null,
  ): AppResult<ConversationEntity> {
    val meta = tokenStorage.sessionMetadata.value
    val accountId = meta?.accountId ?: tokenStorage.getCurrentAccountId()
    val res = safeApiCall {
      api.createConversation(
        ConversationCreateRequestDto(
          recipientUserId = recipientUserId,
          initialMessage = initialMessage?.takeIf { it.isNotBlank() },
        ),
      )
    }
    return when (res) {
      is AppResult.Success -> {
        val raw = res.data.toEntity(accountId = accountId, selfUsername = meta?.username)
        val hydrated = hydrateConversations(
          accountId = accountId,
          items = listOf(raw),
          fallbackProfile = peerProfile,
        ).firstOrNull() ?: raw
        dao.upsertConversation(hydrated)
        AppResult.Success(hydrated)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshMessages(
    conversationId: String,
    before: String? = null,
    loadAllPages: Boolean = true,
  ): AppResult<String?> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(null)
    val meta = tokenStorage.sessionMetadata.value
    val accountId = meta?.accountId ?: tokenStorage.getCurrentAccountId()
    val convRes = safeApiCall { api.getConversation(conversationId) }

    var currentBefore = before
    var currentCursor: String? = null
    var pageIndex = 0
    val maxPages = 20
    val seenMessageKeys = mutableSetOf<String>()
    val seenCursors = mutableSetOf<String>()
    val seenBeforeIds = mutableSetOf<String>()
    val allDtos = mutableListOf<ChatMessageDto>()
    val allEntities = mutableListOf<MessageEntity>()
    var lastNextCursor: String? = null

    while (pageIndex < maxPages) {
      val envRes = safeApiEnvelopeCall {
        api.getMessages(
          conversationId = conversationId,
          before = currentBefore,
          cursor = currentCursor,
          limit = 100,
        )
      }
      if (envRes is AppResult.Error) {
        if (pageIndex == 0) {
          val baseConv = (convRes as? AppResult.Success)?.data?.toEntity(
            accountId = accountId,
            fallbackId = conversationId,
            selfUsername = meta?.username,
          )
          if (baseConv != null) {
            dao.upsertConversations(hydrateConversations(accountId, listOf(baseConv)))
          }
          return envRes
        }
        break
      }

      val body = (envRes as AppResult.Success).data
      val listDto = body.data ?: MessagesListDto()
      val pageDtos = listDto.items
      val mapped = pageDtos.mapIndexed { idx, dto ->
        dto.toEntity(
          accountId = accountId,
          fallbackConversationId = conversationId,
          fallbackOrderIndex = pageIndex * 1000 + idx,
          forceConversationId = true,
        )
      }

      var newOnPage = 0
      pageDtos.zip(mapped).forEach { (dto, entity) ->
        if (seenMessageKeys.add(entity.localId)) {
          allDtos.add(dto)
          allEntities.add(entity)
          newOnPage++
        }
      }

      val metaNext = body.meta?.pagination?.nextCursor?.takeIf { it.isNotBlank() }
      val pageNext = listDto.nextCursor?.takeIf { it.isNotBlank() } ?: metaNext
      lastNextCursor = pageNext
      val hasMore = listDto.hasMore || (body.meta?.pagination?.hasMore == true)

      val looksAscending = pageDtos.size >= 2 &&
        TimeUtils.parseIsoMillis(pageDtos.first().createdAt) < TimeUtils.parseIsoMillis(pageDtos.last().createdAt)
      val shouldContinue = loadAllPages || looksAscending

      if (!shouldContinue || pageDtos.isEmpty() || (pageIndex > 0 && newOnPage == 0)) {
        break
      }

      if (pageNext != null && seenCursors.add(pageNext)) {
        currentCursor = pageNext
        currentBefore = null
      } else if (hasMore || pageDtos.size >= 100) {
        val oldestDto = pageDtos.minByOrNull { TimeUtils.parseIsoMillis(it.createdAt) }
        val candidateBefore = oldestDto?.let { it.id.ifBlank { it.messageId.orEmpty() } }?.takeIf { it.isNotBlank() }
        if (candidateBefore != null && seenBeforeIds.add(candidateBefore)) {
          currentBefore = candidateBefore
          currentCursor = null
        } else {
          break
        }
      } else {
        break
      }
      pageIndex++
    }

    if (allEntities.isNotEmpty()) {
      dao.upsertMessages(allEntities)
    }

    val existingConv = runCatching { dao.getConversation(accountId, conversationId) }.getOrNull()
    val fetchedConv = (convRes as? AppResult.Success)?.data?.toEntity(
      accountId = accountId,
      fallbackId = conversationId,
      selfUsername = meta?.username,
    )
    val latestMsg = allEntities.maxByOrNull { TimeUtils.parseIsoMillis(it.createdAt) }
    val latestPreview = latestMsg?.let { latest ->
      latest.text.ifBlank {
        if (JsonCodec.decodeMedia(latest.attachmentsJson).isNotEmpty()) "Sent an attachment" else ""
      }
    }

    val baseConv = (fetchedConv ?: existingConv ?: ConversationEntity(
      localKey = "$accountId::$conversationId",
      id = conversationId,
      accountId = accountId,
      peerDisplayName = "Developer",
    )).let { conv ->
      if (latestMsg != null && (!latestPreview.isNullOrBlank() || latestMsg.createdAt.isNotBlank())) {
        conv.copy(
          lastMessageText = latestPreview?.takeIf { it.isNotBlank() } ?: conv.lastMessageText,
          lastMessagePreviewHidden = if (!latestPreview.isNullOrBlank()) false else conv.lastMessagePreviewHidden,
          lastMessageAt = latestMsg.createdAt.ifBlank { conv.lastMessageAt },
        )
      } else {
        conv
      }
    }

    val peerMsg = allDtos.lastOrNull { dto ->
      !isSelfSender(dto, meta) && (
        dto.senderId.isNotBlank() ||
          hasValidDisplayName(dto.senderName) ||
          !dto.senderUsername.isNullOrBlank()
        )
    }
    val hydrated = hydrateConversations(
      accountId = accountId,
      items = listOf(baseConv),
      messageSenders = if (peerMsg != null) mapOf(conversationId to peerMsg) else emptyMap(),
    )
    dao.upsertConversations(hydrated)

    return AppResult.Success(lastNextCursor)
  }

  private fun isSelfSender(dto: ChatMessageDto, meta: AuthSessionMetadata?): Boolean {
    if (meta == null) return false
    if (dto.senderId.isNotBlank() && dto.senderId == meta.accountId) return true
    if (!dto.senderUsername.isNullOrBlank() && meta.username.isNotBlank() &&
      dto.senderUsername.equals(meta.username, ignoreCase = true)
    ) return true
    return false
  }

  private fun isSelfPeerEntity(conv: ConversationEntity, meta: AuthSessionMetadata?): Boolean {
    if (meta == null) return false
    if (conv.peerId.isNotBlank() && conv.peerId == meta.accountId) return true
    if (conv.peerUsername.isNotBlank() && meta.username.isNotBlank() &&
      conv.peerUsername.equals(meta.username, ignoreCase = true)
    ) return true
    return false
  }

  private fun hasValidDisplayName(name: String?): Boolean =
    !name.isNullOrBlank() && !name.equals("Developer", ignoreCase = true)

  private fun needsPeerHydration(conv: ConversationEntity): Boolean =
    !hasValidDisplayName(conv.peerDisplayName) || conv.peerUsername.isBlank() || conv.peerAvatarUrl.isNullOrBlank()

  private fun mergeConversationPeer(
    conv: ConversationEntity,
    existing: ConversationEntity?,
    request: MessageRequestEntity?,
    senderMsg: ChatMessageDto?,
    profile: ProfileEntity?,
    meta: AuthSessionMetadata? = null,
  ): ConversationEntity {
    val cleanConv = if (isSelfPeerEntity(conv, meta)) {
      conv.copy(peerId = "", peerUsername = "", peerDisplayName = "Developer", peerAvatarUrl = null)
    } else {
      conv
    }
    val cleanExisting = existing?.takeUnless { isSelfPeerEntity(it, meta) }
    val cleanSenderMsg = senderMsg?.takeUnless { isSelfSender(it, meta) }
    val cleanProfile = profile?.takeUnless {
      meta != null && (it.id == meta.accountId || it.username.equals(meta.username, ignoreCase = true))
    }

    val resolvedPeerId = cleanConv.peerId
      .ifBlank { cleanExisting?.peerId.orEmpty() }
      .ifBlank { request?.senderId.orEmpty() }
      .ifBlank { cleanSenderMsg?.senderId.orEmpty() }
      .ifBlank { cleanProfile?.id.orEmpty() }

    val resolvedUsername = cleanConv.peerUsername
      .ifBlank { cleanExisting?.peerUsername.orEmpty() }
      .ifBlank { request?.senderUsername.orEmpty() }
      .ifBlank { cleanSenderMsg?.senderUsername.orEmpty() }
      .ifBlank { cleanProfile?.username.orEmpty() }

    val resolvedDisplayName = when {
      hasValidDisplayName(cleanConv.peerDisplayName) -> cleanConv.peerDisplayName
      hasValidDisplayName(cleanProfile?.displayName) -> cleanProfile!!.displayName
      hasValidDisplayName(cleanExisting?.peerDisplayName) -> cleanExisting!!.peerDisplayName
      hasValidDisplayName(request?.senderDisplayName) -> request!!.senderDisplayName
      hasValidDisplayName(cleanSenderMsg?.senderName) -> cleanSenderMsg!!.senderName!!
      resolvedUsername.isNotBlank() -> resolvedUsername
      else -> cleanConv.peerDisplayName.ifBlank { "Developer" }
    }

    val resolvedAvatar = cleanConv.peerAvatarUrl?.takeIf { it.isNotBlank() }
      ?: cleanProfile?.avatarUrl?.takeIf { it.isNotBlank() }
      ?: cleanExisting?.peerAvatarUrl?.takeIf { it.isNotBlank() }
      ?: request?.senderAvatarUrl?.takeIf { it.isNotBlank() }
      ?: cleanSenderMsg?.senderAvatarUrl?.takeIf { it.isNotBlank() }

    return cleanConv.copy(
      peerId = resolvedPeerId,
      peerUsername = resolvedUsername,
      peerDisplayName = resolvedDisplayName,
      peerAvatarUrl = resolvedAvatar,
    )
  }

  private suspend fun hydrateConversations(
    accountId: String,
    items: List<ConversationEntity>,
    messageSenders: Map<String, ChatMessageDto> = emptyMap(),
    fallbackProfile: ProfileEntity? = null,
  ): List<ConversationEntity> {
    if (items.isEmpty()) return items

    val meta = tokenStorage.sessionMetadata.value
    val existingMap = runCatching { dao.getConversations(accountId).associateBy { it.id } }.getOrDefault(emptyMap())
    val requestsMap = runCatching {
      dao.getMessageRequests(accountId).mapNotNull { req -> req.conversationId?.let { it to req } }.toMap()
    }.getOrDefault(emptyMap())

    var current = items.map { conv ->
      val matchingFallback = fallbackProfile?.takeIf {
        conv.peerId.isBlank() || it.id == conv.peerId || (conv.peerUsername.isNotBlank() && it.username.equals(conv.peerUsername, ignoreCase = true))
      }
      mergeConversationPeer(
        conv = conv,
        existing = existingMap[conv.id],
        request = requestsMap[conv.id],
        senderMsg = messageSenders[conv.id],
        profile = matchingFallback,
        meta = meta,
      )
    }

    if (current.none { needsPeerHydration(it) }) return current

    val pDao = profileDao
    val peerIds = current.map { it.peerId }.filter { it.isNotBlank() }.distinct()
    val profilesById = if (peerIds.isNotEmpty() && pDao != null) {
      runCatching { pDao.getProfilesByIds(peerIds).associateBy { it.id } }.getOrDefault(emptyMap()).toMutableMap()
    } else {
      mutableMapOf()
    }
    val profilesByUsername = mutableMapOf<String, ProfileEntity>()
    if (pDao != null) {
      current.map { it.peerUsername }.filter { it.isNotBlank() }.distinct().forEach { uname ->
        runCatching { pDao.getProfileByUsername(uname) }.getOrNull()?.let { prof ->
          profilesById[prof.id] = prof
          profilesByUsername[prof.username.lowercase()] = prof
        }
      }
    }

    current = current.map { conv ->
      val prof = profilesById[conv.peerId] ?: profilesByUsername[conv.peerUsername.lowercase()]
      if (prof != null) mergeConversationPeer(conv, null, null, null, prof, meta) else conv
    }

    val stillUnresolved = current.filter { needsPeerHydration(it) }
    if (stillUnresolved.any { it.peerId.isNotBlank() }) {
      val discovered = runCatching { safeApiCall { api.discoverDevelopers(limit = 50) } }.getOrNull()
      if (discovered is AppResult.Success) {
        discovered.data.items.forEach { dev ->
          val profile = dev.toEntity()
          profilesById[profile.id] = profile
          if (profile.username.isNotBlank()) profilesByUsername[profile.username.lowercase()] = profile
          runCatching { profileDao?.upsertProfile(profile) }
        }
        current = current.map { conv ->
          val prof = profilesById[conv.peerId] ?: profilesByUsername[conv.peerUsername.lowercase()]
          if (prof != null) mergeConversationPeer(conv, null, null, null, prof, meta) else conv
        }
      }
    }

    val usernamesToFetch = current
      .filter { (!hasValidDisplayName(it.peerDisplayName) || it.peerAvatarUrl.isNullOrBlank()) && it.peerUsername.isNotBlank() }
      .map { it.peerUsername }
      .distinct()
      .take(5)
    if (usernamesToFetch.isNotEmpty()) {
      usernamesToFetch.forEach { uname ->
        val profRes = runCatching { safeApiCall { api.getProfileByUsername(uname) } }.getOrNull()
        if (profRes is AppResult.Success) {
          val profile = profRes.data.toEntity()
          profilesById[profile.id] = profile
          if (profile.username.isNotBlank()) profilesByUsername[profile.username.lowercase()] = profile
          runCatching { profileDao?.upsertProfile(profile) }
        }
      }
      current = current.map { conv ->
        val prof = profilesById[conv.peerId] ?: profilesByUsername[conv.peerUsername.lowercase()]
        if (prof != null) mergeConversationPeer(conv, null, null, null, prof, meta) else conv
      }
    }

    return current
  }

  /**
   * Sends a direct message with a stable clientMessageId, optional attachments (images max 8 MB,
   * videos & documents max 15 MB), and optional quoted reply target.
   */
  suspend fun sendMessage(
    conversationId: String,
    text: String,
    attachments: List<PendingChatAttachment> = emptyList(),
    replyTo: ReplyTarget? = null,
    existingLocalMessage: MessageEntity? = null,
  ): AppResult<Unit> {
    val meta = tokenStorage.sessionMetadata.value
      ?: return AppResult.Error("AUTH_REQUIRED", "Sign in to send messages.")
    val accountId = meta.accountId
    val clientMsgId = existingLocalMessage?.clientMessageId ?: UUID.randomUUID().toString()
    val localId = existingLocalMessage?.localId ?: "$accountId::$clientMsgId"
    val cleanText = text.trim()

    val initialMedia = if (existingLocalMessage != null) {
      JsonCodec.decodeMedia(existingLocalMessage.attachmentsJson)
    } else {
      attachments.map { att ->
        MediaAttachmentDto(
          id = att.localId,
          url = att.uri.toString(),
          fileName = att.fileName,
          mimeType = att.mimeType,
          sizeBytes = att.sizeBytes,
          mediaType = when (att.kind) {
            AttachmentKind.IMAGE -> "image"
            AttachmentKind.VIDEO -> "video"
            AttachmentKind.AUDIO -> "audio"
            AttachmentKind.DOCUMENT -> "document"
          },
          durationMs = att.durationMs,
          waveform = att.waveform,
          uploadProgress = 0.05f,
        )
      }
    }

    val optimistic = MessageEntity(
      localId = localId,
      id = existingLocalMessage?.id ?: clientMsgId,
      accountId = accountId,
      conversationId = conversationId,
      senderId = accountId,
      text = cleanText,
      attachmentsJson = JsonCodec.encodeMedia(initialMedia),
      replyToMessageId = replyTo?.messageId ?: existingLocalMessage?.replyToMessageId,
      replyToSenderName = replyTo?.senderName ?: existingLocalMessage?.replyToSenderName,
      replyToText = replyTo?.text ?: existingLocalMessage?.replyToText,
      clientMessageId = clientMsgId,
      deliveryStatus = "sending",
      createdAt = existingLocalMessage?.createdAt ?: TimeUtils.nowIsoUtc(),
    )
    dao.upsertMessage(optimistic)

    val effectiveAttachments = if (attachments.isNotEmpty()) {
      attachments
    } else if (existingLocalMessage != null) {
      initialMedia.filter { !it.url.startsWith("http", ignoreCase = true) && it.url.isNotBlank() }.map { dto ->
        val kind = when (dto.mediaType?.lowercase()) {
          "audio" -> AttachmentKind.AUDIO
          "video" -> AttachmentKind.VIDEO
          "document" -> AttachmentKind.DOCUMENT
          else -> AttachmentKind.IMAGE
        }
        PendingChatAttachment(
          localId = dto.id.ifBlank { UUID.randomUUID().toString() },
          uri = Uri.parse(dto.url),
          kind = kind,
          fileName = dto.fileName ?: "attachment",
          mimeType = dto.mimeType,
          sizeBytes = dto.sizeBytes ?: 0L,
          durationMs = dto.durationMs,
          waveform = dto.waveform,
        )
      }
    } else {
      emptyList()
    }

    val uploadedDtos = mutableListOf<MediaAttachmentDto>()
    val uploadedImageAssetIds = mutableListOf<String>()
    val uploadedAttachmentAssetIds = mutableListOf<String>()

    if (existingLocalMessage != null && attachments.isEmpty()) {
      initialMedia.filter { it.url.startsWith("http", ignoreCase = true) }.forEach { dto ->
        uploadedDtos.add(dto)
        if (dto.id.isNotBlank()) {
          uploadedAttachmentAssetIds.add(dto.id)
          if (dto.mediaType == null || dto.mediaType == "image") {
            uploadedImageAssetIds.add(dto.id)
          }
        }
      }
    }

    if (effectiveAttachments.isNotEmpty()) {
      val uploader = cloudinaryUploader
        ?: return AppResult.Error("UPLOAD_UNAVAILABLE", "Media uploader is unavailable.")
      val mutableProgressMedia = initialMedia.toMutableList()
      for ((idx, att) in effectiveAttachments.withIndex()) {
        val purpose = when (att.kind) {
          AttachmentKind.IMAGE -> "chat_image"
          AttachmentKind.VIDEO -> "chat_video"
          AttachmentKind.AUDIO -> "chat_audio"
          AttachmentKind.DOCUMENT -> "chat_document"
        }
        var lastReported = 0f
        val up = kotlinx.coroutines.coroutineScope {
          uploader.uploadAttachment(
            uri = att.uri,
            purpose = purpose,
            kind = att.kind,
            onProgress = { pct ->
              if (pct - lastReported >= 0.15f || pct >= 0.99f) {
                lastReported = pct
                val targetIndex = mutableProgressMedia.indexOfFirst { it.id == att.localId }.takeIf { it >= 0 } ?: idx
                if (targetIndex in mutableProgressMedia.indices) {
                  mutableProgressMedia[targetIndex] = mutableProgressMedia[targetIndex].copy(uploadProgress = pct)
                  val encoded = JsonCodec.encodeMedia(mutableProgressMedia)
                  launch(kotlinx.coroutines.Dispatchers.IO) {
                    dao.upsertMessage(optimistic.copy(attachmentsJson = encoded))
                  }
                }
              }
            },
          )
        }
        when (up) {
          is AppResult.Error -> {
            dao.updateMessageStatus(localId, "failed")
            return up
          }
          is AppResult.Success -> {
            uploadedAttachmentAssetIds.add(up.data.assetId)
            if (att.kind == AttachmentKind.IMAGE) {
              uploadedImageAssetIds.add(up.data.assetId)
            }
            val uploadedDto = MediaAttachmentDto(
              id = up.data.assetId,
              url = up.data.url,
              fileName = up.data.fileName ?: att.fileName,
              mimeType = up.data.mimeType ?: att.mimeType,
              sizeBytes = up.data.sizeBytes ?: att.sizeBytes,
              mediaType = up.data.mediaType,
              durationMs = att.durationMs,
              waveform = att.waveform,
              uploadProgress = null,
            )
            uploadedDtos.add(uploadedDto)
          }
        }
      }
      dao.upsertMessage(optimistic.copy(attachmentsJson = JsonCodec.encodeMedia(uploadedDtos)))
    }

    val effReplyId = optimistic.replyToMessageId
    val effReplySender = optimistic.replyToSenderName
    val effReplyText = optimistic.replyToText

    val res = safeApiCall {
      api.sendMessage(
        conversationId = conversationId,
        body = MessageCreateRequestDto(
          text = cleanText,
          imageAssetIds = uploadedImageAssetIds,
          attachmentAssetIds = uploadedAttachmentAssetIds,
          attachments = uploadedDtos,
          replyToMessageId = effReplyId,
          replyToSenderName = effReplySender,
          replyToText = effReplyText,
          clientMessageId = clientMsgId,
        ),
      )
    }

    return when (res) {
      is AppResult.Success -> {
        val hasServerId = res.data.id.isNotBlank() || !res.data.messageId.isNullOrBlank()
        val mapped = if (res.data.clientMessageId.isNullOrBlank() && hasServerId) {
          dao.deleteMessageByLocalId(localId)
          res.data.toEntity(
            accountId = accountId,
            fallbackConversationId = conversationId,
            fallbackSenderId = accountId,
          )
        } else {
          res.data.toEntity(
            accountId = accountId,
            fallbackConversationId = conversationId,
            fallbackSenderId = accountId,
            fallbackClientMessageId = clientMsgId,
          )
        }
        val mergedAttachments = if (res.data.attachments.isNotEmpty()) {
          res.data.attachments.mapIndexed { idx, srv ->
            val local = uploadedDtos.firstOrNull { it.id == srv.id || it.url == srv.url } ?: uploadedDtos.getOrNull(idx)
            srv.copy(
              durationMs = srv.durationMs ?: local?.durationMs,
              waveform = srv.waveform?.takeIf { it.isNotEmpty() } ?: local?.waveform,
            )
          }
        } else {
          uploadedDtos.ifEmpty { initialMedia }
        }
        val persisted = mapped.copy(
          attachmentsJson = JsonCodec.encodeMedia(mergedAttachments),
          replyToMessageId = mapped.replyToMessageId ?: effReplyId,
          replyToSenderName = mapped.replyToSenderName ?: effReplySender,
          replyToText = mapped.replyToText ?: effReplyText,
        )
        dao.upsertMessage(persisted)
        val preview = persisted.text.ifBlank {
          cleanText.ifBlank {
            when (mergedAttachments.firstOrNull()?.mediaType) {
              "audio" -> "Sent a voice note"
              "video" -> "Sent a video"
              "document" -> "Sent a document"
              else -> "Sent an image"
            }
          }
        }
        dao.touchConversationLastMessage(
          accountId = accountId,
          conversationId = conversationId,
          lastMessageText = preview,
          lastMessageAt = persisted.createdAt.ifBlank { optimistic.createdAt },
        )
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          outboxManager.enqueueSendMessage(
            OutboxMessagePayload(
              localId = localId,
              conversationId = conversationId,
              text = cleanText,
              imageAssetIds = uploadedImageAssetIds,
              attachmentAssetIds = uploadedAttachmentAssetIds,
              attachments = uploadedDtos,
              replyToMessageId = effReplyId,
              replyToSenderName = effReplySender,
              replyToText = effReplyText,
              clientMessageId = clientMsgId,
            ),
          )
          AppResult.Success(Unit)
        } else {
          dao.updateMessageStatus(localId, "failed")
          res
        }
      }
    }
  }

  suspend fun markConversationRead(conversationId: String) {
    if (!tokenStorage.hasActiveSession()) return
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.markConversationRead(conversationId) }
    if (res is AppResult.Success) {
      dao.clearUnreadCount(accountId, conversationId)
    }
  }

  suspend fun setTyping(conversationId: String, typing: Boolean) {
    if (!tokenStorage.hasActiveSession()) return
    runCatching {
      if (typing) api.setTyping(conversationId) else api.clearTyping(conversationId)
    }
  }

  suspend fun deleteConversation(conversationId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.deleteConversation(conversationId) }) {
      is AppResult.Success -> {
        dao.deleteMessagesForConversation(accountId, conversationId)
        dao.deleteConversation(accountId, conversationId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.httpStatus == 404) {
          dao.deleteMessagesForConversation(accountId, conversationId)
          dao.deleteConversation(accountId, conversationId)
          AppResult.Success(Unit)
        } else {
          res
        }
      }
    }
  }

  suspend fun hideConversation(conversationId: String): AppResult<Unit> = deleteConversation(conversationId)

  suspend fun reportConversation(conversationId: String, reason: String): AppResult<Unit> =
    when (
      val res = safeApiCall {
        api.reportConversation(conversationId, ReportRequestDto("conversation", conversationId, reason))
      }
    ) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun acceptMessageRequest(requestId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.acceptMessageRequest(requestId) }) {
      is AppResult.Success -> {
        dao.deleteMessageRequest(accountId, requestId)
        refreshConversations()
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun declineMessageRequest(requestId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.declineMessageRequest(requestId) }) {
      is AppResult.Success -> {
        dao.deleteMessageRequest(accountId, requestId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun blockMessageRequester(requestId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.blockMessageRequester(requestId) }) {
      is AppResult.Success -> {
        dao.deleteMessageRequest(accountId, requestId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun toggleMessageReaction(message: MessageEntity, emoji: String): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to react to messages.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val current = JsonCodec.decodeReactions(message.reactionsJson)
    val nextJson = JsonCodec.encodeReactions(JsonCodec.toggleReaction(current, emoji))
    dao.updateMessageReactions(accountId, message.id, message.localId, nextJson)

    return when (val res = safeApiCall { api.toggleMessageReaction(message.id, ReactionToggleRequestDto(emoji)) }) {
      is AppResult.Success -> {
        if (res.data.authoritative) {
          dao.updateMessageReactions(accountId, message.id, message.localId, JsonCodec.encodeReactions(res.data.reactions))
        }
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          AppResult.Success(Unit)
        } else {
          dao.updateMessageReactions(accountId, message.id, message.localId, message.reactionsJson)
          res
        }
      }
    }
  }
}
