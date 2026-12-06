package com.example.feature.assistant

import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.AssistantConversationEntity
import com.example.core.database.AssistantMessageEntity
import com.example.core.database.AssistantSupportDao
import com.example.core.database.toEntity
import com.example.core.network.AiChatRequestDto
import com.example.core.network.AiContextDto
import com.example.core.network.AiConversationCreateRequestDto
import com.example.core.network.AiConversationPatchRequestDto
import com.example.core.network.AiFeedbackRequestDto
import com.example.core.network.AiSuggestionDto
import com.example.core.network.AiUsageDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import org.json.JSONObject

sealed class StreamEvent {
  data class Started(val conversationId: String) : StreamEvent()
  data class Delta(val chunk: String, val fullText: String) : StreamEvent()
  data class Completed(val conversationId: String, val message: AssistantMessageEntity, val usage: AiUsageDto?) : StreamEvent()
  data class Error(
    val code: String,
    val message: String,
    val httpStatus: Int? = null,
    val localUserMessageKey: String? = null,
  ) : StreamEvent()
}

@JsonClass(generateAdapter = true)
data class SseDeltaPayloadDto(
  val conversationId: String? = null,
  val delta: String? = null,
  val text: String? = null,
  val content: String? = null,
  val messageId: String? = null,
)

class AssistantRepository(
  private val api: DevSphereApiService,
  private val dao: AssistantSupportDao,
  private val tokenStorage: AuthSessionStorage,
  private val moshi: Moshi,
) {

  fun observeConversations(): Flow<List<AssistantConversationEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeAiConversations(meta.accountId)
    }

  fun observeMessages(conversationId: String): Flow<List<AssistantMessageEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeAiMessages(meta.accountId, conversationId)
    }

  suspend fun refreshConversations(): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(Unit)
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.listAiConversations() }) {
      is AppResult.Success -> {
        dao.upsertAiConversations(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshMessages(conversationId: String): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(Unit)
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.getAiMessages(conversationId) }) {
      is AppResult.Success -> {
        dao.upsertAiMessages(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun createConversation(title: String? = null): AppResult<AssistantConversationEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.createAiConversation(AiConversationCreateRequestDto(title)) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertAiConversation(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun renameConversation(conversationId: String, title: String): AppResult<AssistantConversationEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.renameAiConversation(conversationId, AiConversationPatchRequestDto(title.trim())) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertAiConversation(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun deleteConversation(conversationId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.deleteAiConversation(conversationId) }) {
      is AppResult.Success -> {
        dao.clearAiMessagesForConversation(accountId, conversationId)
        dao.deleteAiConversation(accountId, conversationId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun removeLocalMessageByKey(localKey: String) {
    if (localKey.isNotBlank()) {
      dao.deleteAiMessageByLocalKey(localKey)
    }
  }

  fun sendChatStream(
    conversationId: String?,
    messageText: String,
    projectId: String? = null,
    selectedCode: String? = null,
    mode: AssistantMode = AssistantMode.ASK,
    templateCategory: String? = null,
  ): Flow<StreamEvent> = flow {
    val accountId = tokenStorage.getCurrentAccountId()
    val targetConvId = conversationId ?: "temp_${UUID.randomUUID()}"
    val formattedMessage = AssistantPromptFormatter.formatOutgoingPrompt(
      prompt = messageText,
      mode = mode,
      templateCategory = templateCategory,
    )

    val localUserKey = "$accountId::user_${UUID.randomUUID()}"
    val localUserMsg = AssistantMessageEntity(
      localKey = localUserKey,
      id = "user_${UUID.randomUUID()}",
      accountId = accountId,
      conversationId = targetConvId,
      role = "user",
      content = formattedMessage,
      createdAt = TimeUtils.nowIsoUtc(),
    )
    dao.upsertAiMessage(localUserMsg)

    val request = AiChatRequestDto(
      conversationId = conversationId,
      message = formattedMessage,
      responseMode = "json",
      context = if (projectId != null || !selectedCode.isNullOrBlank()) {
        AiContextDto(projectId = projectId, selectedCode = selectedCode)
      } else {
        null
      },
    )

    try {
      // Attempt SSE stream first; fall back cleanly to JSON /ai/chat
      val sseResponse = runCatching {
        api.streamAiChat(request.copy(responseMode = "stream"))
      }.getOrNull()

      val isEventStream = sseResponse?.isSuccessful == true &&
        sseResponse.headers()["Content-Type"]?.contains("text/event-stream", ignoreCase = true) == true

      if (isEventStream && sseResponse?.body() != null) {
        val builder = StringBuilder()
        var resolvedConvId = targetConvId
        var resolvedMsgId = "ast_${UUID.randomUUID()}"
        var currentEvent = ""

        sseResponse.body()!!.use { body ->
          body.byteStream().bufferedReader().use { reader ->
            while (true) {
              val line = reader.readLine() ?: break
              if (line.startsWith("event:")) {
                currentEvent = line.removePrefix("event:").trim()
              } else if (line.startsWith("data:")) {
                val rawData = line.removePrefix("data:").trim()
                if (rawData == "[DONE]" || rawData.isBlank()) continue
                val parsed = runCatching { JSONObject(rawData) }.getOrNull()
                parsed?.optString("conversationId")?.takeIf { it.isNotBlank() }?.let { resolvedConvId = it }
                parsed?.optString("messageId")?.takeIf { it.isNotBlank() }?.let { resolvedMsgId = it }

                when (currentEvent) {
                  "message.start" -> emit(StreamEvent.Started(resolvedConvId))
                  "message.delta" -> {
                    val delta = parsed?.optString("delta")
                      ?: parsed?.optString("text")
                      ?: parsed?.optString("content")
                      ?: ""
                    if (delta.isNotEmpty()) {
                      builder.append(delta)
                      emit(StreamEvent.Delta(delta, builder.toString()))
                    }
                  }
                  "error" -> {
                    val msg = parsed?.optString("message")?.ifBlank { "Assistant could not finish response." }
                      ?: "Assistant could not finish response."
                    val code = parsed?.optString("code")?.ifBlank { "AI_ERROR" } ?: "AI_ERROR"
                    dao.deleteAiMessageByLocalKey(localUserKey)
                    emit(StreamEvent.Error(code = code, message = msg, localUserMessageKey = localUserKey))
                    return@flow
                  }
                }
              }
            }
          }
        }

        val finalContent = builder.toString().trim()
        if (finalContent.isBlank()) {
          dao.deleteAiMessageByLocalKey(localUserKey)
          emit(StreamEvent.Error(code = "EMPTY_RESPONSE", message = "Empty assistant response", localUserMessageKey = localUserKey))
          return@flow
        }

        val assistantEntity = AssistantMessageEntity(
          localKey = "$accountId::$resolvedMsgId",
          id = resolvedMsgId,
          accountId = accountId,
          conversationId = resolvedConvId,
          role = "assistant",
          content = builder.toString(),
          createdAt = TimeUtils.nowIsoUtc(),
        )
        if (resolvedConvId != targetConvId) {
          dao.clearAiMessagesForConversation(accountId, targetConvId)
          dao.upsertAiMessage(localUserMsg.copy(conversationId = resolvedConvId))
        }
        dao.upsertAiMessage(assistantEntity)
        runCatching { refreshConversations() }
        emit(StreamEvent.Completed(resolvedConvId, assistantEntity, null))
      } else {
        // If SSE endpoint returned a concrete quota/auth/server failure, read error body before closing and emit immediately
        if (sseResponse != null && !sseResponse.isSuccessful && sseResponse.code() in listOf(401, 403, 429, 500, 502, 503, 504)) {
          val rawErr = runCatching { sseResponse.errorBody()?.use { it.string() } }.getOrNull()
          runCatching { sseResponse.body()?.close() }
          val parsedErr = com.example.core.network.ApiErrorParser.parseErrorBody(
            rawBody = rawErr,
            httpStatus = sseResponse.code(),
            retryAfterHeader = sseResponse.headers()["Retry-After"],
          )
          dao.deleteAiMessageByLocalKey(localUserKey)
          emit(
            StreamEvent.Error(
              code = parsedErr.code,
              message = parsedErr.message,
              httpStatus = parsedErr.httpStatus,
              localUserMessageKey = localUserKey,
            ),
          )
          return@flow
        }

        // Close non-stream response body before JSON fallback
        runCatching { sseResponse?.errorBody()?.close() }
        runCatching { sseResponse?.body()?.close() }

        // Standard JSON /ai/chat
        when (val res = safeApiCall { api.sendAiChat(request) }) {
          is AppResult.Success -> {
            if (res.data.message.content.isBlank()) {
              dao.deleteAiMessageByLocalKey(localUserKey)
              emit(StreamEvent.Error(code = "EMPTY_RESPONSE", message = "Empty assistant response", localUserMessageKey = localUserKey))
              return@flow
            }
            val convId = res.data.conversationId.ifBlank { targetConvId }
            if (convId != targetConvId) {
              dao.clearAiMessagesForConversation(accountId, targetConvId)
              dao.upsertAiMessage(localUserMsg.copy(conversationId = convId))
            }
            val assistantEntity = res.data.message.copy(conversationId = convId).toEntity(accountId)
            dao.upsertAiMessage(assistantEntity)
            runCatching { refreshConversations() }
            emit(StreamEvent.Completed(convId, assistantEntity, res.data.usage))
          }
          is AppResult.Error -> {
            dao.deleteAiMessageByLocalKey(localUserKey)
            emit(
              StreamEvent.Error(
                code = res.code,
                message = res.message,
                httpStatus = res.httpStatus,
                localUserMessageKey = localUserKey,
              ),
            )
          }
        }
      }
    } catch (ce: kotlinx.coroutines.CancellationException) {
      kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
        runCatching { dao.deleteAiMessageByLocalKey(localUserKey) }
      }
      throw ce
    } catch (e: java.net.SocketTimeoutException) {
      runCatching { dao.deleteAiMessageByLocalKey(localUserKey) }
      emit(StreamEvent.Error(code = "TIMEOUT", message = e.localizedMessage ?: "Request timed out", localUserMessageKey = localUserKey))
    } catch (e: java.io.IOException) {
      runCatching { dao.deleteAiMessageByLocalKey(localUserKey) }
      emit(StreamEvent.Error(code = "NETWORK_UNAVAILABLE", message = e.localizedMessage ?: "Network interrupted", localUserMessageKey = localUserKey))
    } catch (e: Exception) {
      runCatching { dao.deleteAiMessageByLocalKey(localUserKey) }
      emit(StreamEvent.Error(code = "AI_ERROR", message = e.localizedMessage ?: "Assistant failed to respond", localUserMessageKey = localUserKey))
    }
  }.flowOn(Dispatchers.IO)

  suspend fun regenerateMessage(messageId: String, conversationId: String): AppResult<AssistantMessageEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.regenerateAiMessage(messageId) }) {
      is AppResult.Success -> {
        val convId = res.data.conversationId.ifBlank { conversationId }
        val entity = res.data.message.copy(conversationId = convId).toEntity(accountId)
        dao.upsertAiMessage(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun submitFeedback(messageId: String, rating: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.submitAiFeedback(messageId, AiFeedbackRequestDto(rating)) }) {
      is AppResult.Success -> {
        if (accountId.isNotBlank()) {
          dao.updateAiMessageFeedback(accountId, messageId, rating)
        }
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun getUsage(): AppResult<AiUsageDto> = safeApiCall { api.getAiUsage() }

  suspend fun getSuggestions(): AppResult<List<AiSuggestionDto>> =
    when (val res = safeApiCall { api.getAiSuggestions() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }
}
