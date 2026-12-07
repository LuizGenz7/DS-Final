package com.example.feature.home

import android.net.Uri
import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.CommentEntity
import com.example.core.database.JsonCodec
import com.example.core.database.PostDao
import com.example.core.database.PostDraftEntity
import com.example.core.database.PostEntity
import com.example.core.database.ProfileDao
import com.example.core.database.ProfileEntity
import com.example.core.database.needsAuthorHydration
import com.example.core.database.toEntity
import com.example.core.database.withAuthorFallback
import com.example.core.network.AttachmentKind
import com.example.core.network.CloudinaryUploader
import com.example.core.network.CommentDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.MediaAttachmentDto
import com.example.core.network.PostCreateRequestDto
import com.example.core.network.PostDto
import com.example.core.network.ReactionToggleRequestDto
import com.example.core.network.TextRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.example.core.sync.OutboxCommentPayload
import com.example.core.sync.OutboxManager
import com.example.core.sync.OutboxPostPayload
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

data class PendingAudioAttachment(
  val uri: Uri,
  val durationMs: Long = 0L,
  val waveform: List<Float> = emptyList(),
  val fileName: String = "voice_note.m4a",
)

class SocialRepository(
  private val api: DevSphereApiService,
  private val postDao: PostDao,
  private val tokenStorage: AuthSessionStorage,
  private val outboxManager: OutboxManager,
  private val cloudinaryUploader: CloudinaryUploader,
  private val profileDao: ProfileDao? = null,
) {

  fun observeFeed(feedMode: String): Flow<List<PostEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      postDao.observeFeed(accountId, feedMode)
    }

  fun observePost(postId: String): Flow<PostEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      postDao.observePost(accountId, postId)
    }

  fun observeComments(postId: String): Flow<List<CommentEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      postDao.observeComments(accountId, postId)
    }

  suspend fun refreshFeed(
    feedMode: String,
    topic: String? = null,
    cursor: String? = null,
    limit: Int = 20,
  ): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall {
      if (feedMode == "bookmarks") {
        api.getMyBookmarks(cursor = cursor, limit = limit)
      } else {
        api.getFeed(type = feedMode, topic = topic, cursor = cursor, limit = limit)
      }
    }
    return when (res) {
      is AppResult.Success -> {
        val baseOffset = if (cursor == null) 0 else 1000
        val entities = hydratePosts(
          items = res.data.items,
          accountId = accountId,
          feedMode = feedMode,
          baseOrderIndex = baseOffset,
        )
        if (cursor == null) {
          postDao.replaceFeed(accountId, feedMode, entities)
        } else {
          postDao.upsertPosts(entities)
        }
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshPostDetail(postId: String): AppResult<PostEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.getPost(postId) }) {
      is AppResult.Success -> {
        val entity = hydratePosts(
          items = listOf(res.data),
          accountId = accountId,
          feedMode = "detail",
          baseOrderIndex = 0,
        ).first()
        postDao.upsertPost(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshComments(postId: String, cursor: String? = null): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.getPostComments(postId, cursor = cursor) }) {
      is AppResult.Success -> {
        if (cursor == null) {
          postDao.clearCommentsForPost(accountId, postId)
        }
        val comments = hydrateComments(res.data.items, accountId)
        postDao.upsertComments(comments)
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun createPost(
    text: String,
    imageUris: List<Uri>,
    visibility: String = "public",
    communityId: String? = null,
    audioAttachment: PendingAudioAttachment? = null,
  ): AppResult<Boolean> { // true = published immediately, false = queued offline
    val meta = tokenStorage.sessionMetadata.value
      ?: return AppResult.Error("AUTH_REQUIRED", "Sign in to publish posts.")
    val accountId = meta.accountId
    val uploadedAssets = mutableListOf<String>()
    val uploadedUrls = mutableListOf<MediaAttachmentDto>()
    val uploadedExtraAssetIds = mutableListOf<String>()
    val uploadedExtraDtos = mutableListOf<MediaAttachmentDto>()

    for (uri in imageUris) {
      when (val up = cloudinaryUploader.uploadImage(uri, purpose = if (communityId != null) "community" else "post")) {
        is AppResult.Success -> {
          uploadedAssets += up.data.assetId
          uploadedUrls += MediaAttachmentDto(id = up.data.assetId, url = up.data.url, mediaType = "image")
        }
        is AppResult.Error -> return up
      }
    }

    if (audioAttachment != null) {
      val purpose = if (communityId != null) "community_audio" else "post_audio"
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = audioAttachment.uri,
          purpose = purpose,
          kind = AttachmentKind.AUDIO,
        )
      ) {
        is AppResult.Success -> {
          uploadedExtraAssetIds += up.data.assetId
          uploadedExtraDtos += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            fileName = up.data.fileName ?: audioAttachment.fileName,
            mimeType = up.data.mimeType ?: "audio/mp4",
            sizeBytes = up.data.sizeBytes,
            mediaType = "audio",
            durationMs = audioAttachment.durationMs.takeIf { it > 0L },
            waveform = audioAttachment.waveform.takeIf { it.isNotEmpty() },
          )
        }
        is AppResult.Error -> return up
      }
    }

    val idempotencyKey = UUID.randomUUID().toString()
    val effectiveText = text.trim().ifBlank { if (audioAttachment != null) "Voice note" else "" }
    val request = PostCreateRequestDto(
      text = effectiveText,
      imageAssetIds = uploadedAssets,
      attachmentAssetIds = uploadedExtraAssetIds,
      attachments = uploadedExtraDtos,
      visibility = visibility,
      mentions = extractMentions(effectiveText),
    )

    val res = safeApiCall {
      if (!communityId.isNullOrBlank()) {
        api.createCommunityPost(communityId, request)
      } else {
        api.createPost(request, idempotencyKey = idempotencyKey)
      }
    }

    return when (res) {
      is AppResult.Success -> {
        val mode = if (communityId != null) "community" else "personalized"
        val mergedDto = if (res.data.attachments.isEmpty() && uploadedExtraDtos.isNotEmpty()) {
          res.data.copy(attachments = uploadedExtraDtos)
        } else {
          res.data
        }
        val entity = mergedDto.toEntity(accountId, mode, 0).withAuthorFallback(
          meta = meta,
          cachedProfiles = loadProfilesMap(listOf(res.data.author.id, accountId)),
          assumeSelfIfAuthorIdMissing = true,
        )
        postDao.upsertPost(entity)
        postDao.clearDraft(accountId)
        AppResult.Success(true)
      }
      is AppResult.Error -> {
        if (res.retryable && uploadedAssets.isEmpty() && uploadedExtraAssetIds.isEmpty()) {
          val tempId = "pending_${idempotencyKey}"
          val mode = if (communityId != null) "community" else "personalized"
          val localKey = "$accountId::$mode::$tempId"
          postDao.upsertPost(
            PostEntity(
              localKey = localKey,
              id = tempId,
              accountId = accountId,
              feedMode = mode,
              authorId = accountId,
              authorUsername = meta.username,
              authorDisplayName = meta.displayName,
              authorAvatarUrl = meta.avatarUrl,
              text = effectiveText,
              imagesJson = JsonCodec.encodeMedia(uploadedUrls + uploadedExtraDtos),
              visibility = visibility,
              communityId = communityId,
              createdAt = TimeUtils.nowIsoUtc(),
              orderIndex = -1,
              pendingSync = true,
            ),
          )
          outboxManager.enqueueCreatePost(
            OutboxPostPayload(
              localKey = localKey,
              text = effectiveText,
              imageAssetIds = uploadedAssets,
              attachmentAssetIds = uploadedExtraAssetIds,
              attachments = uploadedExtraDtos,
              visibility = visibility,
              mentions = extractMentions(effectiveText),
              communityId = communityId,
              idempotencyKey = idempotencyKey,
            ),
          )
          postDao.clearDraft(accountId)
          AppResult.Success(false)
        } else {
          res
        }
      }
    }
  }

  suspend fun addComment(
    postId: String,
    text: String,
    parentCommentId: String? = null,
    audioAttachment: PendingAudioAttachment? = null,
  ): AppResult<Boolean> {
    val meta = tokenStorage.sessionMetadata.value
      ?: return AppResult.Error("AUTH_REQUIRED", "Sign in to comment.")
    val accountId = meta.accountId
    val uploadedAssetIds = mutableListOf<String>()
    val uploadedDtos = mutableListOf<MediaAttachmentDto>()
    if (audioAttachment != null) {
      when (
        val up = cloudinaryUploader.uploadAttachment(
          uri = audioAttachment.uri,
          purpose = "comment_audio",
          kind = AttachmentKind.AUDIO,
        )
      ) {
        is AppResult.Success -> {
          uploadedAssetIds += up.data.assetId
          uploadedDtos += MediaAttachmentDto(
            id = up.data.assetId,
            url = up.data.url,
            fileName = up.data.fileName ?: audioAttachment.fileName,
            mimeType = up.data.mimeType ?: "audio/mp4",
            sizeBytes = up.data.sizeBytes,
            mediaType = "audio",
            durationMs = audioAttachment.durationMs.takeIf { it > 0L },
            waveform = audioAttachment.waveform.takeIf { it.isNotEmpty() },
          )
        }
        is AppResult.Error -> return up
      }
    }
    val effectiveText = text.trim().ifBlank { if (audioAttachment != null) "Voice comment" else "" }
    val req = TextRequestDto(
      text = effectiveText,
      mentions = extractMentions(effectiveText),
      attachmentAssetIds = uploadedAssetIds,
      attachments = uploadedDtos,
    )
    val res = safeApiCall {
      if (!parentCommentId.isNullOrBlank()) {
        api.replyComment(parentCommentId, req)
      } else {
        api.createComment(postId, req)
      }
    }

    return when (res) {
      is AppResult.Success -> {
        val mergedDto = if (res.data.attachments.isEmpty() && uploadedDtos.isNotEmpty()) {
          res.data.copy(attachments = uploadedDtos)
        } else {
          res.data
        }
        val commentEntity = mergedDto.toEntity(accountId).withAuthorFallback(
          meta = meta,
          cachedProfiles = loadProfilesMap(listOf(res.data.author.id, accountId)),
          assumeSelfIfAuthorIdMissing = true,
        )
        postDao.upsertComments(listOf(commentEntity))
        AppResult.Success(true)
      }
      is AppResult.Error -> {
        if (res.retryable && uploadedAssetIds.isEmpty()) {
          val tempId = "pending_${UUID.randomUUID()}"
          val localKey = "$accountId::$tempId"
          postDao.upsertComments(
            listOf(
              CommentEntity(
                localKey = localKey,
                id = tempId,
                accountId = accountId,
                postId = postId,
                parentCommentId = parentCommentId,
                authorId = accountId,
                authorUsername = meta.username,
                authorDisplayName = meta.displayName,
                authorAvatarUrl = meta.avatarUrl,
                text = effectiveText,
                attachmentsJson = JsonCodec.encodeMedia(uploadedDtos),
                createdAt = TimeUtils.nowIsoUtc(),
                pendingSync = true,
              ),
            ),
          )
          outboxManager.enqueueCreateComment(
            OutboxCommentPayload(
              localKey = localKey,
              postId = postId,
              parentCommentId = parentCommentId,
              text = effectiveText,
              mentions = req.mentions,
              attachmentAssetIds = uploadedAssetIds,
              attachments = uploadedDtos,
            ),
          )
          AppResult.Success(false)
        } else {
          res
        }
      }
    }
  }

  suspend fun toggleLike(post: PostEntity): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to like posts.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val nextLiked = !post.liked
    val nextCount = (post.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
    postDao.updateLikeState(accountId, post.id, nextLiked, nextCount)

    val res = safeApiCall {
      if (nextLiked) api.likePost(post.id) else api.unlikePost(post.id)
    }
    return when (res) {
      is AppResult.Success -> {
        val authoritativeLiked = res.data.liked ?: nextLiked
        val authoritativeCount = (res.data.likeCount ?: nextCount).coerceAtLeast(0)
        postDao.updateLikeState(accountId, post.id, authoritativeLiked, authoritativeCount)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          outboxManager.enqueueReactionToggle(OutboxManager.OP_TOGGLE_LIKE, post.id, nextLiked)
          AppResult.Success(Unit)
        } else {
          // Revert optimistic state on authoritative server rejection
          postDao.updateLikeState(accountId, post.id, post.liked, post.likeCount.coerceAtLeast(0))
          res
        }
      }
    }
  }

  suspend fun toggleBookmark(post: PostEntity): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to bookmark posts.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val nextBookmarked = !post.bookmarked
    postDao.updateBookmarkState(accountId, post.id, nextBookmarked)

    val res = safeApiCall {
      if (nextBookmarked) api.bookmarkPost(post.id) else api.unbookmarkPost(post.id)
    }
    return when (res) {
      is AppResult.Success -> {
        postDao.updateBookmarkState(accountId, post.id, res.data.bookmarked ?: nextBookmarked)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          outboxManager.enqueueReactionToggle(OutboxManager.OP_TOGGLE_BOOKMARK, post.id, nextBookmarked)
          AppResult.Success(Unit)
        } else {
          postDao.updateBookmarkState(accountId, post.id, post.bookmarked)
          res
        }
      }
    }
  }

  suspend fun toggleRepost(post: PostEntity): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to repost.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val nextReposted = !post.reposted
    val nextCount = (post.repostCount + if (nextReposted) 1 else -1).coerceAtLeast(0)
    postDao.updateRepostState(accountId, post.id, nextReposted, nextCount)

    val res = safeApiCall {
      if (nextReposted) api.repostPost(post.id) else api.unrepostPost(post.id)
    }
    return when (res) {
      is AppResult.Success -> {
        postDao.updateRepostState(
          accountId,
          post.id,
          res.data.reposted ?: nextReposted,
          (res.data.repostCount ?: nextCount).coerceAtLeast(0),
        )
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          outboxManager.enqueueReactionToggle(OutboxManager.OP_TOGGLE_REPOST, post.id, nextReposted)
          AppResult.Success(Unit)
        } else {
          postDao.updateRepostState(accountId, post.id, post.reposted, post.repostCount.coerceAtLeast(0))
          res
        }
      }
    }
  }

  suspend fun togglePostReaction(post: PostEntity, emoji: String): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to react to posts.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val current = JsonCodec.decodeReactions(post.reactionsJson)
    val nextJson = JsonCodec.encodeReactions(JsonCodec.toggleReaction(current, emoji))
    postDao.updatePostReactions(accountId, post.id, nextJson)

    return when (val res = safeApiCall { api.togglePostReaction(post.id, ReactionToggleRequestDto(emoji)) }) {
      is AppResult.Success -> {
        if (res.data.authoritative) {
          postDao.updatePostReactions(accountId, post.id, JsonCodec.encodeReactions(res.data.reactions))
        }
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          AppResult.Success(Unit)
        } else {
          postDao.updatePostReactions(accountId, post.id, post.reactionsJson)
          res
        }
      }
    }
  }

  suspend fun toggleCommentLike(comment: CommentEntity): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to like comments.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val nextLiked = !comment.liked
    val nextCount = (comment.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
    postDao.updateCommentLikeState(accountId, comment.id, nextLiked, nextCount)

    val res = safeApiCall {
      if (nextLiked) api.likeComment(comment.id) else api.unlikeComment(comment.id)
    }
    return when (res) {
      is AppResult.Success -> {
        postDao.updateCommentLikeState(
          accountId,
          comment.id,
          res.data.liked ?: nextLiked,
          (res.data.likeCount ?: nextCount).coerceAtLeast(0),
        )
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          AppResult.Success(Unit)
        } else {
          postDao.updateCommentLikeState(accountId, comment.id, comment.liked, comment.likeCount.coerceAtLeast(0))
          res
        }
      }
    }
  }

  suspend fun toggleCommentReaction(comment: CommentEntity, emoji: String): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to react to comments.")
    }
    val accountId = tokenStorage.getCurrentAccountId()
    val current = JsonCodec.decodeReactions(comment.reactionsJson)
    val nextJson = JsonCodec.encodeReactions(JsonCodec.toggleReaction(current, emoji))
    postDao.updateCommentReactions(accountId, comment.id, nextJson)

    return when (val res = safeApiCall { api.toggleCommentReaction(comment.id, ReactionToggleRequestDto(emoji)) }) {
      is AppResult.Success -> {
        if (res.data.authoritative) {
          postDao.updateCommentReactions(accountId, comment.id, JsonCodec.encodeReactions(res.data.reactions))
        }
        AppResult.Success(Unit)
      }
      is AppResult.Error -> {
        if (res.retryable) {
          AppResult.Success(Unit)
        } else {
          postDao.updateCommentReactions(accountId, comment.id, comment.reactionsJson)
          res
        }
      }
    }
  }

  suspend fun updatePost(postId: String, text: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    val trimmed = text.trim()
    val mentions = extractMentions(trimmed)
    val res = safeApiCall { api.updatePost(postId, TextRequestDto(text = trimmed, mentions = mentions)) }
    return when (res) {
      is AppResult.Success -> {
        val resolvedText = res.data.text.ifBlank { trimmed }
        val resolvedMentions = res.data.mentions.ifEmpty { mentions }
        postDao.updatePostContent(accountId, postId, resolvedText, JsonCodec.encodeStrings(resolvedMentions))
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun deletePost(postId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.deletePost(postId) }
    return when (res) {
      is AppResult.Success -> {
        postDao.deletePostById(accountId, postId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun loadDraft(): PostDraftEntity? = postDao.getDraft(tokenStorage.getCurrentAccountId())

  suspend fun saveDraft(text: String, visibility: String) {
    val accountId = tokenStorage.getCurrentAccountId()
    if (text.isBlank()) {
      postDao.clearDraft(accountId)
    } else {
      postDao.saveDraft(PostDraftEntity(accountId = accountId, text = text, visibility = visibility))
    }
  }

  private fun extractMentions(text: String): List<String> =
    Regex("@([A-Za-z0-9_]{3,30})").findAll(text).map { it.groupValues[1] }.distinct().toList()

  private suspend fun loadProfilesMap(userIds: List<String>): Map<String, ProfileEntity> {
    val dao = profileDao ?: return emptyMap()
    val cleanIds = userIds.filter { it.isNotBlank() }.distinct()
    if (cleanIds.isEmpty()) return emptyMap()
    return runCatching {
      dao.getProfilesByIds(cleanIds).associateBy { it.id }
    }.getOrDefault(emptyMap())
  }

  private suspend fun hydratePosts(
    items: List<PostDto>,
    accountId: String,
    feedMode: String,
    baseOrderIndex: Int,
  ): List<PostEntity> {
    val meta = tokenStorage.sessionMetadata.value
    val rawEntities = items.mapIndexed { idx, dto ->
      dto.toEntity(accountId, feedMode, baseOrderIndex + idx)
    }
    if (rawEntities.none { it.needsAuthorHydration() }) return rawEntities

    val authorIds = rawEntities.map { it.authorId }.filter { it.isNotBlank() }.distinct()
    val profilesMap = loadProfilesMap(authorIds).toMutableMap()
    var hydrated = rawEntities.map { it.withAuthorFallback(meta = meta, cachedProfiles = profilesMap) }

    val unresolvedIds = hydrated
      .filter { (it.authorUsername.isBlank() || it.authorDisplayName.isBlank()) && it.authorId.isNotBlank() }
      .map { it.authorId }
      .distinct()
    if (unresolvedIds.isNotEmpty()) {
      val discovered = runCatching { safeApiCall { api.discoverDevelopers(limit = 50) } }.getOrNull()
      if (discovered is AppResult.Success) {
        discovered.data.items.forEach { dev ->
          val profile = dev.toEntity()
          profilesMap[profile.id] = profile
          runCatching { profileDao?.upsertProfile(profile) }
        }
        hydrated = hydrated.map { it.withAuthorFallback(meta = meta, cachedProfiles = profilesMap) }
      }
    }
    return hydrated
  }

  private suspend fun hydrateComments(
    items: List<CommentDto>,
    accountId: String,
  ): List<CommentEntity> {
    val meta = tokenStorage.sessionMetadata.value
    val rawEntities = items.map { it.toEntity(accountId) }
    val authorIds = rawEntities.map { it.authorId }.filter { it.isNotBlank() }.distinct()
    val profilesMap = loadProfilesMap(authorIds)
    return rawEntities.map { it.withAuthorFallback(meta = meta, cachedProfiles = profilesMap) }
  }
}
