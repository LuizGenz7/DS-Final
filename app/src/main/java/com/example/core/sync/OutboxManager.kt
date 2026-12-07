package com.example.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.core.database.CatalogueAndSyncDao
import com.example.core.database.PendingOperationEntity
import com.example.core.security.AuthSessionStorage
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

@JsonClass(generateAdapter = true)
data class OutboxPostPayload(
  val localKey: String,
  val text: String,
  val imageAssetIds: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<com.example.core.network.MediaAttachmentDto> = emptyList(),
  val visibility: String = "public",
  val mentions: List<String> = emptyList(),
  val communityId: String? = null,
  val idempotencyKey: String,
)

@JsonClass(generateAdapter = true)
data class OutboxCommentPayload(
  val localKey: String,
  val postId: String,
  val parentCommentId: String? = null,
  val text: String,
  val mentions: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<com.example.core.network.MediaAttachmentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class OutboxMessagePayload(
  val localId: String,
  val conversationId: String,
  val text: String,
  val imageAssetIds: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<com.example.core.network.MediaAttachmentDto> = emptyList(),
  val replyToMessageId: String? = null,
  val replyToSenderName: String? = null,
  val replyToText: String? = null,
  val clientMessageId: String,
)

@JsonClass(generateAdapter = true)
data class OutboxTogglePayload(
  val desiredState: Boolean,
)

class OutboxManager(
  private val context: Context?,
  private val dao: CatalogueAndSyncDao,
  private val tokenStorage: AuthSessionStorage,
  private val moshi: Moshi,
) {

  private val postPayloadAdapter = moshi.adapter(OutboxPostPayload::class.java)
  private val commentPayloadAdapter = moshi.adapter(OutboxCommentPayload::class.java)
  private val messagePayloadAdapter = moshi.adapter(OutboxMessagePayload::class.java)
  private val togglePayloadAdapter = moshi.adapter(OutboxTogglePayload::class.java)

  fun observePendingOperations(): Flow<List<PendingOperationEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observePendingOperations(meta.accountId)
    }

  fun observePendingCount(): Flow<Int> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(0) else dao.observePendingCount(meta.accountId)
    }

  suspend fun enqueueCreatePost(payload: OutboxPostPayload) {
    val accountId = tokenStorage.getCurrentAccountId()
    dao.upsertPendingOperation(
      PendingOperationEntity(
        operationId = "post_${payload.idempotencyKey}",
        accountId = accountId,
        operationType = OP_CREATE_POST,
        targetId = payload.communityId ?: "feed",
        payloadJson = postPayloadAdapter.toJson(payload),
      ),
    )
    scheduleSync()
  }

  suspend fun enqueueCreateComment(payload: OutboxCommentPayload) {
    val accountId = tokenStorage.getCurrentAccountId()
    dao.upsertPendingOperation(
      PendingOperationEntity(
        operationId = "comment_${UUID.randomUUID()}",
        accountId = accountId,
        operationType = OP_CREATE_COMMENT,
        targetId = payload.postId,
        payloadJson = commentPayloadAdapter.toJson(payload),
      ),
    )
    scheduleSync()
  }

  suspend fun enqueueSendMessage(payload: OutboxMessagePayload) {
    val accountId = tokenStorage.getCurrentAccountId()
    dao.upsertPendingOperation(
      PendingOperationEntity(
        operationId = "msg_${payload.clientMessageId}",
        accountId = accountId,
        operationType = OP_SEND_MESSAGE,
        targetId = payload.conversationId,
        payloadJson = messagePayloadAdapter.toJson(payload),
      ),
    )
    scheduleSync()
  }

  suspend fun enqueueReactionToggle(operationType: String, targetId: String, desiredState: Boolean) {
    val accountId = tokenStorage.getCurrentAccountId()
    // Coalesce repeated offline taps on the same post reaction by deterministic operationId
    val deterministicId = "${accountId}_${operationType}_${targetId}"
    dao.upsertPendingOperation(
      PendingOperationEntity(
        operationId = deterministicId,
        accountId = accountId,
        operationType = operationType,
        targetId = targetId,
        payloadJson = togglePayloadAdapter.toJson(OutboxTogglePayload(desiredState)),
      ),
    )
    scheduleSync()
  }

  suspend fun deleteOperation(operationId: String) {
    dao.deletePendingOperation(operationId)
  }

  fun scheduleSync() {
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(NetworkType.CONNECTED)
      .build()

    val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
      .setConstraints(constraints)
      .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
      .build()

    val appContext = context ?: return
    runCatching {
      WorkManager.getInstance(appContext).enqueueUniqueWork(
        UNIQUE_WORK_NAME,
        ExistingWorkPolicy.APPEND_OR_REPLACE,
        request,
      )
    }
  }

  fun cancelAllForLogout() {
    val appContext = context ?: return
    runCatching {
      WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
  }

  companion object {
    const val UNIQUE_WORK_NAME = "devsphere_outbox_sync"
    const val OP_CREATE_POST = "CREATE_POST"
    const val OP_CREATE_COMMENT = "CREATE_COMMENT"
    const val OP_SEND_MESSAGE = "SEND_MESSAGE"
    const val OP_TOGGLE_LIKE = "TOGGLE_LIKE"
    const val OP_TOGGLE_BOOKMARK = "TOGGLE_BOOKMARK"
    const val OP_TOGGLE_REPOST = "TOGGLE_REPOST"
    const val OP_TOGGLE_FOLLOW = "TOGGLE_FOLLOW"
  }
}
