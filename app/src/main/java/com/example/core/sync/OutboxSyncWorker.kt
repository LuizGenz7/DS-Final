package com.example.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.DevSphereApplication
import com.example.core.common.AppResult
import com.example.core.database.toEntity
import com.example.core.network.MessageCreateRequestDto
import com.example.core.network.PostCreateRequestDto
import com.example.core.network.TextRequestDto
import com.example.core.network.safeApiCall

class OutboxSyncWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val container = (applicationContext as? DevSphereApplication)?.appContainer ?: return Result.failure()
    val sessionStorage = container.sessionStorage
    if (!sessionStorage.hasActiveSession()) {
      return Result.success()
    }

    val accountId = sessionStorage.getCurrentAccountId()
    val syncDao = container.database.catalogueAndSyncDao()
    val postDao = container.database.postDao()
    val messagingDao = container.database.messagingDao()
    val api = container.apiService
    val moshi = container.moshi

    val pendingOps = syncDao.getPendingOperations(accountId)
    if (pendingOps.isEmpty()) return Result.success()

    var needsRetry = false

    for (op in pendingOps) {
      if (op.attempts >= 5) {
        syncDao.updatePendingOperation(op.operationId, "FAILED", op.attempts, op.lastError ?: "Retry limit reached. Please retry this action.")
        continue
      }

      val attempt = op.attempts + 1
      syncDao.updatePendingOperation(op.operationId, "IN_FLIGHT", attempt, null)

      val outcome: AppResult<Unit> = when (op.operationType) {
        OutboxManager.OP_CREATE_POST -> {
          val payload = runCatching {
            moshi.adapter(OutboxPostPayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          if (payload == null) {
            AppResult.Error("MALFORMED_PAYLOAD", "Invalid queued post payload.")
          } else {
            val req = PostCreateRequestDto(
              text = payload.text,
              imageAssetIds = payload.imageAssetIds,
              attachmentAssetIds = payload.attachmentAssetIds,
              attachments = payload.attachments,
              visibility = payload.visibility,
              mentions = payload.mentions,
            )
            val res = safeApiCall {
              if (!payload.communityId.isNullOrBlank()) {
                api.createCommunityPost(payload.communityId, req)
              } else {
                api.createPost(req, idempotencyKey = payload.idempotencyKey)
              }
            }
            when (res) {
              is AppResult.Success -> {
                postDao.deleteByLocalKey(payload.localKey)
                val mode = if (!payload.communityId.isNullOrBlank()) "community" else "personalized"
                val mergedDto = if (res.data.attachments.isEmpty() && payload.attachments.isNotEmpty()) {
                  res.data.copy(attachments = payload.attachments)
                } else {
                  res.data
                }
                postDao.upsertPost(mergedDto.toEntity(accountId, mode, 0))
                AppResult.Success(Unit)
              }
              is AppResult.Error -> res
            }
          }
        }

        OutboxManager.OP_CREATE_COMMENT -> {
          val payload = runCatching {
            moshi.adapter(OutboxCommentPayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          if (payload == null) {
            AppResult.Error("MALFORMED_PAYLOAD", "Invalid queued comment payload.")
          } else {
            val req = TextRequestDto(
              text = payload.text,
              mentions = payload.mentions,
              attachmentAssetIds = payload.attachmentAssetIds,
              attachments = payload.attachments,
            )
            val res = safeApiCall {
              if (!payload.parentCommentId.isNullOrBlank()) {
                api.replyComment(payload.parentCommentId, req)
              } else {
                api.createComment(payload.postId, req)
              }
            }
            when (res) {
              is AppResult.Success -> {
                postDao.deleteCommentByLocalKey(payload.localKey)
                val mergedDto = if (res.data.attachments.isEmpty() && payload.attachments.isNotEmpty()) {
                  res.data.copy(attachments = payload.attachments)
                } else {
                  res.data
                }
                postDao.upsertComments(listOf(mergedDto.toEntity(accountId)))
                AppResult.Success(Unit)
              }
              is AppResult.Error -> res
            }
          }
        }

        OutboxManager.OP_SEND_MESSAGE -> {
          val payload = runCatching {
            moshi.adapter(OutboxMessagePayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          if (payload == null) {
            AppResult.Error("MALFORMED_PAYLOAD", "Invalid queued message payload.")
          } else {
            val res = safeApiCall {
              api.sendMessage(
                conversationId = payload.conversationId,
                body = MessageCreateRequestDto(
                  text = payload.text,
                  imageAssetIds = payload.imageAssetIds,
                  attachmentAssetIds = payload.attachmentAssetIds,
                  attachments = payload.attachments,
                  replyToMessageId = payload.replyToMessageId,
                  replyToSenderName = payload.replyToSenderName,
                  replyToText = payload.replyToText,
                  clientMessageId = payload.clientMessageId,
                ),
              )
            }
            when (res) {
              is AppResult.Success -> {
                val hasServerId = res.data.id.isNotBlank() || !res.data.messageId.isNullOrBlank()
                val mapped = if (res.data.clientMessageId.isNullOrBlank() && hasServerId) {
                  messagingDao.deleteMessageByLocalId(payload.localId)
                  res.data.toEntity(
                    accountId = accountId,
                    fallbackConversationId = payload.conversationId,
                    fallbackSenderId = accountId,
                  )
                } else {
                  res.data.toEntity(
                    accountId = accountId,
                    fallbackConversationId = payload.conversationId,
                    fallbackSenderId = accountId,
                    fallbackClientMessageId = payload.clientMessageId,
                  )
                }
                val persisted = mapped.copy(
                  attachmentsJson = if (res.data.attachments.isNotEmpty()) mapped.attachmentsJson else com.example.core.database.JsonCodec.encodeMedia(payload.attachments),
                  replyToMessageId = mapped.replyToMessageId ?: payload.replyToMessageId,
                  replyToSenderName = mapped.replyToSenderName ?: payload.replyToSenderName,
                  replyToText = mapped.replyToText ?: payload.replyToText,
                )
                messagingDao.upsertMessage(persisted)
                if (persisted.createdAt.isNotBlank()) {
                  messagingDao.touchConversationLastMessage(
                    accountId = accountId,
                    conversationId = payload.conversationId,
                    lastMessageText = persisted.text.ifBlank { payload.text },
                    lastMessageAt = persisted.createdAt,
                  )
                }
                AppResult.Success(Unit)
              }
              is AppResult.Error -> {
                if (!res.retryable) {
                  messagingDao.updateMessageStatus(payload.localId, "failed")
                }
                res
              }
            }
          }
        }

        OutboxManager.OP_TOGGLE_LIKE -> {
          val payload = runCatching {
            moshi.adapter(OutboxTogglePayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          val desired = payload?.desiredState ?: true
          val res = safeApiCall {
            if (desired) api.likePost(op.targetId) else api.unlikePost(op.targetId)
          }
          when (res) {
            is AppResult.Success -> {
              val liked = res.data.liked ?: desired
              res.data.likeCount?.let { count ->
                postDao.updateLikeState(accountId, op.targetId, liked, count.coerceAtLeast(0))
              }
              AppResult.Success(Unit)
            }
            is AppResult.Error -> res
          }
        }

        OutboxManager.OP_TOGGLE_BOOKMARK -> {
          val payload = runCatching {
            moshi.adapter(OutboxTogglePayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          val desired = payload?.desiredState ?: true
          val res = safeApiCall {
            if (desired) api.bookmarkPost(op.targetId) else api.unbookmarkPost(op.targetId)
          }
          when (res) {
            is AppResult.Success -> {
              postDao.updateBookmarkState(accountId, op.targetId, res.data.bookmarked ?: desired)
              AppResult.Success(Unit)
            }
            is AppResult.Error -> res
          }
        }

        OutboxManager.OP_TOGGLE_REPOST -> {
          val payload = runCatching {
            moshi.adapter(OutboxTogglePayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          val desired = payload?.desiredState ?: true
          val res = safeApiCall {
            if (desired) api.repostPost(op.targetId) else api.unrepostPost(op.targetId)
          }
          when (res) {
            is AppResult.Success -> {
              val reposted = res.data.reposted ?: desired
              res.data.repostCount?.let { count ->
                postDao.updateRepostState(accountId, op.targetId, reposted, count.coerceAtLeast(0))
              }
              AppResult.Success(Unit)
            }
            is AppResult.Error -> res
          }
        }

        OutboxManager.OP_TOGGLE_FOLLOW -> {
          val payload = runCatching {
            moshi.adapter(OutboxTogglePayload::class.java).fromJson(op.payloadJson)
          }.getOrNull()
          val desired = payload?.desiredState ?: true
          val res = safeApiCall {
            if (desired) api.followUser(op.targetId) else api.unfollowUser(op.targetId)
          }
          when (res) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> if (res.httpStatus == 409) AppResult.Success(Unit) else res
          }
        }

        else -> AppResult.Error("UNSUPPORTED_OPERATION", "This queued action is not supported by this app version.")
      }

      when (outcome) {
        is AppResult.Success -> syncDao.deletePendingOperation(op.operationId)
        is AppResult.Error -> {
          if (outcome.httpStatus == 401) {
            syncDao.updatePendingOperation(op.operationId, "PENDING", attempt, outcome.message)
            return Result.failure()
          } else if (outcome.retryable || outcome.httpStatus == 429 || (outcome.httpStatus ?: 0) >= 500) {
            if (attempt >= 5) {
              syncDao.updatePendingOperation(op.operationId, "FAILED", attempt, outcome.message)
              if (op.operationType == OutboxManager.OP_SEND_MESSAGE) {
                runCatching {
                  val payload = moshi.adapter(OutboxMessagePayload::class.java).fromJson(op.payloadJson)
                  payload?.let { messagingDao.updateMessageStatus(it.localId, "failed") }
                }
              }
            } else {
              syncDao.updatePendingOperation(op.operationId, "PENDING", attempt, outcome.message)
              needsRetry = true
            }
          } else {
            syncDao.updatePendingOperation(op.operationId, "FAILED", op.attempts + 1, outcome.message)
          }
        }
      }
    }

    return if (needsRetry) Result.retry() else Result.success()
  }
}
