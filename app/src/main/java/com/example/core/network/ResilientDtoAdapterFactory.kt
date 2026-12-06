package com.example.core.network

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import java.lang.reflect.Type
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DevSphereJson {
  fun newMoshi(): Moshi = Moshi.Builder()
    .add(ResilientDtoAdapterFactory)
    .build()
}

/**
 * Normalizes backend variations for post/comment author metadata (nested `author`, `user`, `creator`,
 * `profile`, alternate key names such as `name`/`handle`/`photoUrl`/`uid`, and flat Firestore fields
 * such as `authorId`/`authorUsername`/`authorDisplayName`/`authorName`/`authorAvatarUrl`) without
 * altering canonical serialization contracts.
 */
object ResilientDtoAdapterFactory : JsonAdapter.Factory {

  override fun create(
    type: Type,
    annotations: Set<Annotation>,
    moshi: Moshi,
  ): JsonAdapter<*>? {
    if (annotations.isNotEmpty()) return null
    return when (type) {
      AuthorSummaryDto::class.java -> {
        val delegate = moshi.nextAdapter<AuthorSummaryDto>(this, type, annotations)
        AuthorSummaryResilientAdapter(delegate)
      }
      PostDto::class.java -> {
        val delegate = moshi.nextAdapter<PostDto>(this, type, annotations)
        PostResilientAdapter(delegate)
      }
      CommentDto::class.java -> {
        val delegate = moshi.nextAdapter<CommentDto>(this, type, annotations)
        CommentResilientAdapter(delegate)
      }
      DeveloperProfileDto::class.java -> {
        val delegate = moshi.nextAdapter<DeveloperProfileDto>(this, type, annotations)
        DeveloperProfileResilientAdapter(delegate)
      }
      ChatMessageDto::class.java -> {
        val delegate = moshi.nextAdapter<ChatMessageDto>(this, type, annotations)
        ChatMessageResilientAdapter(delegate)
      }
      MessagesListDto::class.java -> {
        val delegate = moshi.nextAdapter<MessagesListDto>(this, type, annotations)
        MessagesListResilientAdapter(delegate)
      }
      ConversationParticipantDto::class.java -> {
        val delegate = moshi.nextAdapter<ConversationParticipantDto>(this, type, annotations)
        ConversationParticipantResilientAdapter(delegate)
      }
      ConversationDto::class.java -> {
        val delegate = moshi.nextAdapter<ConversationDto>(this, type, annotations)
        ConversationResilientAdapter(delegate)
      }
      ConversationListDto::class.java -> {
        val delegate = moshi.nextAdapter<ConversationListDto>(this, type, annotations)
        ConversationListResilientAdapter(delegate)
      }
      MessageRequestDto::class.java -> {
        val delegate = moshi.nextAdapter<MessageRequestDto>(this, type, annotations)
        MessageRequestResilientAdapter(delegate)
      }
      PaginationDto::class.java -> {
        val delegate = moshi.nextAdapter<PaginationDto>(this, type, annotations)
        PaginationResilientAdapter(delegate)
      }
      MessageRequestListDto::class.java -> {
        val delegate = moshi.nextAdapter<MessageRequestListDto>(this, type, annotations)
        MessageRequestListResilientAdapter(delegate)
      }
      ReactionsSummaryDto::class.java -> {
        ReactionsSummaryResilientAdapter
      }
      else -> null
    }
  }

  private class DeveloperProfileResilientAdapter(
    private val delegate: JsonAdapter<DeveloperProfileDto>,
  ) : JsonAdapter<DeveloperProfileDto>() {
    override fun fromJson(reader: JsonReader): DeveloperProfileDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val outer = reader.readJsonValue() as? Map<String, Any?>
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      @Suppress("UNCHECKED_CAST")
      val unwrapped = ((outer["profile"] as? Map<String, Any?>)
        ?: (outer["user"] as? Map<String, Any?>)
        ?: outer).toMutableMap()

      firstNonBlankString(unwrapped, "id", "uid", "userId", "user_id", "accountId", "_id")
        ?.let { unwrapped["id"] = it }
      firstNonBlankString(unwrapped, "username", "userName", "user_name", "handle")
        ?.let { unwrapped["username"] = it }
      firstNonBlankString(unwrapped, "displayName", "display_name", "name", "fullName", "full_name")
        ?.let { unwrapped["displayName"] = it }
      firstNonBlankString(
        unwrapped,
        "avatarUrl",
        "avatar_url",
        "photoUrl",
        "photoURL",
        "photo_url",
        "avatar",
        "imageUrl",
        "image",
      )?.let { unwrapped["avatarUrl"] = it }
      firstNonBlankString(unwrapped, "coverUrl", "cover_url", "bannerUrl", "banner_url")
        ?.let { unwrapped["coverUrl"] = it }
      firstNonBlankString(unwrapped, "bio", "about", "description")
        ?.let { unwrapped["bio"] = it }
      firstNonBlankString(unwrapped, "location", "city", "region", "country")
        ?.let { unwrapped["location"] = it }
      firstNonBlankString(unwrapped, "experienceLevel", "experience_level", "level")
        ?.let { unwrapped["experienceLevel"] = it }
      firstNonBlankString(unwrapped, "roleBadge", "role_badge", "role")
        ?.let { unwrapped["roleBadge"] = it }
      firstBoolean(unwrapped, "verified", "isVerified", "is_verified")
        ?.let { unwrapped["verified"] = it }
      firstBoolean(unwrapped, "supporterBadge", "supporter_badge", "isSupporter")
        ?.let { unwrapped["supporterBadge"] = it }

      val countsRaw = (unwrapped["counts"] as? Map<*, *>)
        ?: (unwrapped["_count"] as? Map<*, *>)
        ?: (unwrapped["stats"] as? Map<*, *>)
        ?: emptyMap<Any?, Any?>()
      val mergedCounts = mapOf(
        "followers" to ((firstInt(countsRaw, "followers", "followersCount", "followerCount")
          ?: firstInt(unwrapped, "followersCount", "followerCount", "followers") ?: 0).coerceAtLeast(0)),
        "following" to ((firstInt(countsRaw, "following", "followingCount")
          ?: firstInt(unwrapped, "followingCount", "following") ?: 0).coerceAtLeast(0)),
        "projects" to ((firstInt(countsRaw, "projects", "projectsCount", "projectCount")
          ?: firstInt(unwrapped, "projectsCount", "projectCount", "projects") ?: 0).coerceAtLeast(0)),
        "posts" to ((firstInt(countsRaw, "posts", "postsCount", "postCount")
          ?: firstInt(unwrapped, "postsCount", "postCount", "posts") ?: 0).coerceAtLeast(0)),
      )
      unwrapped["counts"] = mergedCounts

      val onboardingMap = outer["onboarding"] as? Map<*, *>
      val onboardingAnswers = (onboardingMap?.get("answers") as? Map<*, *>)
        ?: (unwrapped["onboardingAnswers"] as? Map<*, *>)
        ?: (outer["answers"] as? Map<*, *>)

      if (firstNonBlankString(unwrapped, "experienceLevel").isNullOrBlank()) {
        onboardingAnswers?.let { firstNonBlankString(it, "experienceLevel", "experience_level", "level") }
          ?.let { unwrapped["experienceLevel"] = it }
      }

      val mergedSpecializations = mergeStringLists(
        extractStringList(unwrapped["specializations"]),
        extractStringList(unwrapped["specializationIds"]),
        extractStringList(unwrapped["specialization_ids"]),
        extractStringList(onboardingAnswers?.get("specializations")),
        extractStringList(onboardingAnswers?.get("specializationIds")),
        extractStringList(onboardingAnswers?.get("specialization_ids")),
      )
      if (mergedSpecializations.isNotEmpty()) {
        unwrapped["specializations"] = mergedSpecializations
      } else {
        unwrapped.remove("specializations")
      }

      val mergedTechnologies = mergeStringLists(
        extractStringList(unwrapped["technologies"]),
        extractStringList(unwrapped["technologyIds"]),
        extractStringList(unwrapped["technology_ids"]),
        extractStringList(unwrapped["customTechnologies"]),
        extractStringList(unwrapped["custom_technologies"]),
        extractStringList(unwrapped["techStack"]),
        extractStringList(unwrapped["tech_stack"]),
        extractStringList(unwrapped["skills"]),
        extractStringList(unwrapped["stack"]),
        extractStringList(onboardingAnswers?.get("technologies")),
        extractStringList(onboardingAnswers?.get("technologyIds")),
        extractStringList(onboardingAnswers?.get("technology_ids")),
        extractStringList(onboardingAnswers?.get("customTechnologies")),
        extractStringList(onboardingAnswers?.get("custom_technologies")),
      )
      if (mergedTechnologies.isNotEmpty()) {
        unwrapped["technologies"] = mergedTechnologies
      } else {
        unwrapped.remove("technologies")
      }

      val mergedInterests = mergeStringLists(
        extractStringList(unwrapped["interests"]),
        extractStringList(unwrapped["interestIds"]),
        extractStringList(unwrapped["interest_ids"]),
        extractStringList(onboardingAnswers?.get("interests")),
        extractStringList(onboardingAnswers?.get("interestIds")),
      )
      if (mergedInterests.isNotEmpty()) {
        unwrapped["interests"] = mergedInterests
      } else {
        unwrapped.remove("interests")
      }

      stripNullCollectionOrStringKeys(
        unwrapped,
        stringKeys = listOf("id", "username", "displayName"),
        listKeys = listOf("specializations", "technologies", "interests"),
      )
      return delegate.fromJsonValue(unwrapped)
    }

    override fun toJson(writer: JsonWriter, value: DeveloperProfileDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class AuthorSummaryResilientAdapter(
    private val delegate: JsonAdapter<AuthorSummaryDto>,
  ) : JsonAdapter<AuthorSummaryDto>() {
    override fun fromJson(reader: JsonReader): AuthorSummaryDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return AuthorSummaryDto()
      }
      @Suppress("UNCHECKED_CAST")
      val raw = reader.readJsonValue() as? Map<String, Any?> ?: return AuthorSummaryDto()
      return normalizeAuthorMap(raw).toAuthorDto()
    }

    override fun toJson(writer: JsonWriter, value: AuthorSummaryDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class PostResilientAdapter(
    private val delegate: JsonAdapter<PostDto>,
  ) : JsonAdapter<PostDto>() {
    override fun fromJson(reader: JsonReader): PostDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val raw = (reader.readJsonValue() as? Map<String, Any?>)?.toMutableMap()
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      raw["author"] = mergeAuthorFromContainer(raw)

      if (firstNonBlankString(raw, "id").isNullOrBlank()) {
        firstNonBlankString(raw, "postId", "_id")?.let { raw["id"] = it }
      }
      if (firstNonBlankString(raw, "text").isNullOrBlank()) {
        firstNonBlankString(raw, "content", "body")?.let { raw["text"] = it }
      }
      if (raw["images"] == null) {
        val imageUrls = raw["imageUrls"] as? List<*>
        if (imageUrls != null) {
          raw["images"] = imageUrls.mapIndexedNotNull { idx, item ->
            val url = (item as? String)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            mapOf("id" to "img_$idx", "url" to url)
          }
        } else {
          raw.remove("images")
        }
      }
      val normalizedReactions = normalizeReactionsField(raw)
      if (normalizedReactions != null) {
        raw["reactions"] = normalizedReactions
      } else {
        raw.remove("reactions")
      }
      firstInt(raw, "likeCount", "likesCount")?.let { raw["likeCount"] = it.coerceAtLeast(0) }
      firstInt(raw, "commentCount", "commentsCount")?.let { raw["commentCount"] = it.coerceAtLeast(0) }
      firstInt(raw, "repostCount", "repostsCount")?.let { raw["repostCount"] = it.coerceAtLeast(0) }
      stripNullCollectionOrStringKeys(
        raw,
        stringKeys = listOf("id", "text", "visibility", "createdAt"),
        listKeys = listOf("images", "hashtags", "mentions", "reactions"),
      )
      return delegate.fromJsonValue(raw)
    }

    override fun toJson(writer: JsonWriter, value: PostDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class CommentResilientAdapter(
    private val delegate: JsonAdapter<CommentDto>,
  ) : JsonAdapter<CommentDto>() {
    override fun fromJson(reader: JsonReader): CommentDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val raw = (reader.readJsonValue() as? Map<String, Any?>)?.toMutableMap()
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      raw["author"] = mergeAuthorFromContainer(raw)
      if (firstNonBlankString(raw, "id").isNullOrBlank()) {
        firstNonBlankString(raw, "commentId", "_id")?.let { raw["id"] = it }
      }
      if (firstNonBlankString(raw, "text").isNullOrBlank()) {
        firstNonBlankString(raw, "content", "body")?.let { raw["text"] = it }
      }
      val normalizedReactions = normalizeReactionsField(raw)
      if (normalizedReactions != null) {
        raw["reactions"] = normalizedReactions
      } else {
        raw.remove("reactions")
      }
      firstInt(raw, "likeCount", "likesCount")?.let { raw["likeCount"] = it.coerceAtLeast(0) }
      firstInt(raw, "replyCount", "repliesCount")?.let { raw["replyCount"] = it.coerceAtLeast(0) }
      stripNullCollectionOrStringKeys(
        raw,
        stringKeys = listOf("id", "postId", "text", "createdAt"),
        listKeys = listOf("mentions", "reactions", "replies"),
      )
      return delegate.fromJsonValue(raw)
    }

    override fun toJson(writer: JsonWriter, value: CommentDto?) {
      delegate.toJson(writer, value)
    }
  }

  private fun mergeAuthorFromContainer(container: Map<String, Any?>): Map<String, Any?> {
    val nested = (container["author"] as? Map<*, *>)
      ?: (container["user"] as? Map<*, *>)
      ?: (container["creator"] as? Map<*, *>)
      ?: (container["profile"] as? Map<*, *>)
      ?: (container["authorProfile"] as? Map<*, *>)
      ?: (container["authorInfo"] as? Map<*, *>)
      ?: emptyMap<Any?, Any?>()

    val normalizedNested = normalizeAuthorMap(nested)

    val id = firstNonBlankString(normalizedNested, "id")
      ?: firstNonBlankString(
        container,
        "authorId",
        "author_id",
        "userId",
        "user_id",
        "uid",
        "createdBy",
        "createdByUserId",
      ).orEmpty()

    val username = firstNonBlankString(normalizedNested, "username")
      ?: firstNonBlankString(
        container,
        "authorUsername",
        "author_username",
        "username",
        "userName",
        "user_name",
        "authorHandle",
        "handle",
      ).orEmpty()

    val displayName = firstNonBlankString(normalizedNested, "displayName")
      ?: firstNonBlankString(
        container,
        "authorDisplayName",
        "author_display_name",
        "authorName",
        "author_name",
        "displayName",
        "display_name",
        "userDisplayName",
      ).orEmpty()

    val avatarUrl = firstNonBlankString(normalizedNested, "avatarUrl")
      ?: firstNonBlankString(
        container,
        "authorAvatarUrl",
        "author_avatar_url",
        "authorAvatar",
        "authorPhotoUrl",
        "author_photo_url",
        "avatarUrl",
        "avatar_url",
        "photoUrl",
        "photoURL",
      )

    val verified = firstBoolean(nested, "verified", "isVerified", "is_verified")
      ?: firstBoolean(container, "authorVerified", "author_verified")
      ?: false

    val roleBadge = firstNonBlankString(normalizedNested, "roleBadge")
      ?: firstNonBlankString(container, "authorRoleBadge", "author_role_badge")

    val supporterBadge = firstBoolean(nested, "supporterBadge", "supporter_badge", "isSupporter")
      ?: firstBoolean(container, "authorSupporterBadge", "author_supporter_badge")
      ?: false

    val following = firstBoolean(nested, "following", "isFollowing", "is_following")
      ?: firstBoolean(container, "authorFollowing", "author_following")
      ?: false

    return buildMap {
      put("id", id)
      put("username", username)
      put("displayName", displayName)
      if (avatarUrl != null) put("avatarUrl", avatarUrl)
      put("verified", verified)
      if (roleBadge != null) put("roleBadge", roleBadge)
      put("supporterBadge", supporterBadge)
      put("following", following)
    }
  }

  private fun normalizeAuthorMap(raw: Map<*, *>): Map<String, Any?> {
    val id = firstNonBlankString(raw, "id", "uid", "userId", "user_id", "accountId", "_id").orEmpty()
    val username = firstNonBlankString(raw, "username", "userName", "user_name", "handle", "slug").orEmpty()
    val displayName = firstNonBlankString(
      raw,
      "displayName",
      "display_name",
      "name",
      "fullName",
      "full_name",
    ).orEmpty()
    val avatarUrl = firstNonBlankString(
      raw,
      "avatarUrl",
      "avatar_url",
      "photoUrl",
      "photoURL",
      "photo_url",
      "avatar",
      "imageUrl",
      "image_url",
      "image",
      "profileImageUrl",
    )
    val verified = firstBoolean(raw, "verified", "isVerified", "is_verified") ?: false
    val roleBadge = firstNonBlankString(raw, "roleBadge", "role_badge", "role")
    val supporterBadge = firstBoolean(raw, "supporterBadge", "supporter_badge", "isSupporter") ?: false
    val following = firstBoolean(raw, "following", "isFollowing", "is_following") ?: false

    return buildMap {
      put("id", id)
      put("username", username)
      put("displayName", displayName)
      if (avatarUrl != null) put("avatarUrl", avatarUrl)
      put("verified", verified)
      if (roleBadge != null) put("roleBadge", roleBadge)
      put("supporterBadge", supporterBadge)
      put("following", following)
    }
  }

  private fun Map<String, Any?>.toAuthorDto(): AuthorSummaryDto = AuthorSummaryDto(
    id = (this["id"] as? String).orEmpty(),
    username = (this["username"] as? String).orEmpty(),
    displayName = (this["displayName"] as? String).orEmpty(),
    avatarUrl = this["avatarUrl"] as? String,
    verified = (this["verified"] as? Boolean) ?: false,
    roleBadge = this["roleBadge"] as? String,
    supporterBadge = (this["supporterBadge"] as? Boolean) ?: false,
    following = (this["following"] as? Boolean) ?: false,
  )

  private class PaginationResilientAdapter(
    private val delegate: JsonAdapter<PaginationDto>,
  ) : JsonAdapter<PaginationDto>() {
    override fun fromJson(reader: JsonReader): PaginationDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return PaginationDto()
      }
      @Suppress("UNCHECKED_CAST")
      val raw = (reader.readJsonValue() as? Map<String, Any?>)?.toMutableMap() ?: return PaginationDto()
      firstNonBlankString(raw, "nextCursor", "next_cursor", "cursor")?.let { raw["nextCursor"] = it }
      if (raw["hasMore"] == null) {
        firstBoolean(raw, "has_more")?.let { raw["hasMore"] = it } ?: raw.remove("hasMore")
      }
      if (raw["limit"] == null || raw["limit"] !is Number) {
        firstInt(raw, "pageSize", "page_size")?.let { raw["limit"] = it } ?: raw.remove("limit")
      }
      return delegate.fromJsonValue(raw) ?: PaginationDto()
    }

    override fun toJson(writer: JsonWriter, value: PaginationDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class ChatMessageResilientAdapter(
    private val delegate: JsonAdapter<ChatMessageDto>,
  ) : JsonAdapter<ChatMessageDto>() {
    override fun fromJson(reader: JsonReader): ChatMessageDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val outer = reader.readJsonValue() as? Map<String, Any?>
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      val raw = unwrapObjectIfEnvelope(
        outer = outer,
        entityIndicatorKeys = setOf("id", "messageId", "message_id", "msgId", "_id", "text", "content", "body", "senderId", "sender_id"),
        "message",
        "chatMessage",
        "data",
      )

      firstNonBlankId(raw, "id", "messageId", "message_id", "msgId", "_id")
        ?.let { raw["id"] = it }
      firstNonBlankId(raw, "messageId", "message_id", "msgId")
        ?.let { raw["messageId"] = it }

      val nestedConv = raw["conversation"] as? Map<*, *>
      val resolvedConvId = firstNonBlankId(
        raw,
        "conversationId",
        "conversation_id",
        "chatId",
        "chat_id",
        "threadId",
        "thread_id",
      ) ?: nestedConv?.let { firstNonBlankId(it, "id", "conversationId", "conversation_id", "_id") }
      if (resolvedConvId != null) {
        raw["conversationId"] = resolvedConvId
      }

      val nestedSender = (raw["sender"] as? Map<*, *>)
        ?: (raw["author"] as? Map<*, *>)
        ?: (raw["user"] as? Map<*, *>)
        ?: (raw["from"] as? Map<*, *>)
        ?: (raw["senderProfile"] as? Map<*, *>)
      val resolvedSenderId = firstNonBlankId(
        raw,
        "senderId",
        "sender_id",
        "senderUid",
        "sender_uid",
        "authorId",
        "author_id",
        "userId",
        "user_id",
        "uid",
        "fromId",
        "from_id",
        "fromUserId",
        "from_user_id",
        "createdBy",
      ) ?: nestedSender?.let { firstNonBlankId(it, "id", "uid", "userId", "user_id", "accountId", "_id") }
        ?: firstNonBlankString(raw, "sender", "from")
      if (resolvedSenderId != null) {
        raw["senderId"] = resolvedSenderId
      }

      val senderDisplayName = firstNonBlankString(
        raw,
        "senderName",
        "sender_name",
        "senderDisplayName",
        "sender_display_name",
      ) ?: nestedSender?.let {
        firstNonBlankString(it, "displayName", "display_name", "name", "fullName", "full_name")
      }
      if (senderDisplayName != null) {
        raw["senderName"] = senderDisplayName
      } else {
        raw.remove("senderName")
      }

      val senderUsername = firstNonBlankString(
        raw,
        "senderUsername",
        "sender_username",
        "senderHandle",
      ) ?: nestedSender?.let {
        firstNonBlankString(it, "username", "userName", "user_name", "handle", "slug")
      }
      if (senderUsername != null) {
        raw["senderUsername"] = senderUsername
      } else {
        raw.remove("senderUsername")
      }

      val senderAvatarUrl = firstNonBlankString(
        raw,
        "senderAvatarUrl",
        "sender_avatar_url",
      ) ?: nestedSender?.let {
        firstNonBlankString(it, "avatarUrl", "avatar_url", "photoUrl", "photoURL", "avatar", "imageUrl")
      }
      if (senderAvatarUrl != null) {
        raw["senderAvatarUrl"] = senderAvatarUrl
      } else {
        raw.remove("senderAvatarUrl")
      }

      val resolvedText = firstNonBlankString(raw, "text", "content", "body", "message", "previewText")
        ?: (raw["text"] as? String)
        ?: (raw["content"] as? String)
        ?: (raw["body"] as? String)
        ?: (raw["message"] as? String)
      if (resolvedText != null) {
        raw["text"] = resolvedText
      } else {
        raw.remove("text")
      }

      val resolvedClientMsgId = firstNonBlankString(
        raw,
        "clientMessageId",
        "client_message_id",
        "localId",
        "tempId",
      )
      if (resolvedClientMsgId != null) {
        raw["clientMessageId"] = resolvedClientMsgId
      } else {
        raw.remove("clientMessageId")
      }

      val rawAttachments = (raw["attachments"] as? List<*>)
        ?: (raw["images"] as? List<*>)
        ?: (raw["media"] as? List<*>)
        ?: (raw["files"] as? List<*>)
        ?: (raw["documents"] as? List<*>)
        ?: (raw["imageUrls"] as? List<*>)
        ?: (raw["mediaUrls"] as? List<*>)
      if (rawAttachments != null) {
        raw["attachments"] = normalizeAttachmentList(rawAttachments)
      } else {
        raw.remove("attachments")
      }

      val nestedReply = (raw["replyTo"] as? Map<*, *>)
        ?: (raw["reply_to"] as? Map<*, *>)
        ?: (raw["quotedMessage"] as? Map<*, *>)
        ?: (raw["quoted_message"] as? Map<*, *>)
      val replyToId = firstNonBlankId(
        raw,
        "replyToMessageId",
        "reply_to_message_id",
        "replyToId",
        "reply_to_id",
        "quotedMessageId",
      ) ?: nestedReply?.let { firstNonBlankId(it, "id", "messageId", "message_id", "_id") }
      if (replyToId != null) {
        raw["replyToMessageId"] = replyToId
      } else {
        raw.remove("replyToMessageId")
      }

      val replySenderNested = nestedReply?.let { (it["sender"] as? Map<*, *>) ?: (it["author"] as? Map<*, *>) }
      val replyToSender = firstNonBlankString(
        raw,
        "replyToSenderName",
        "reply_to_sender_name",
        "replySenderName",
      ) ?: nestedReply?.let {
        firstNonBlankString(it, "senderName", "sender_name", "senderDisplayName", "authorName")
          ?: replySenderNested?.let { s -> firstNonBlankString(s, "displayName", "display_name", "name", "username") }
      }
      if (replyToSender != null) {
        raw["replyToSenderName"] = replyToSender
      } else {
        raw.remove("replyToSenderName")
      }

      val replyToText = firstNonBlankString(
        raw,
        "replyToText",
        "reply_to_text",
        "replyPreviewText",
      ) ?: nestedReply?.let {
        firstNonBlankString(it, "text", "content", "body", "message", "previewText")
      }
      if (replyToText != null) {
        raw["replyToText"] = replyToText
      } else {
        raw.remove("replyToText")
      }

      firstNonBlankString(raw, "deliveryStatus", "delivery_status", "status")
        ?.let { raw["deliveryStatus"] = it }

      val readByRecipient = firstBoolean(raw, "readByRecipient", "read_by_recipient", "isRead", "read", "seen")
        ?: (firstNonBlankString(raw, "readAt", "read_at") != null)
        || hasOtherReader(raw["readByUserIds"] ?: raw["read_by"] ?: raw["seenBy"], resolvedSenderId)
      raw["readByRecipient"] = readByRecipient

      val normalizedReactions = normalizeReactionsField(raw)
      if (normalizedReactions != null) {
        raw["reactions"] = normalizedReactions
      } else {
        raw.remove("reactions")
      }

      val createdAtIso = normalizeIsoTimestamp(
        raw["createdAt"] ?: raw["created_at"] ?: raw["sentAt"] ?: raw["sent_at"] ?: raw["timestamp"],
      )
      if (createdAtIso != null) {
        raw["createdAt"] = createdAtIso
      } else {
        raw.remove("createdAt")
      }

      val updatedAtIso = normalizeIsoTimestamp(raw["updatedAt"] ?: raw["updated_at"])
      if (updatedAtIso != null) {
        raw["updatedAt"] = updatedAtIso
      } else {
        raw.remove("updatedAt")
      }

      for (optStrKey in listOf(
        "messageId",
        "senderName",
        "senderUsername",
        "senderAvatarUrl",
        "replyToMessageId",
        "replyToSenderName",
        "replyToText",
        "clientMessageId",
        "updatedAt",
      )) {
        val v = raw[optStrKey]
        if (v != null && v !is String) {
          raw[optStrKey] = v.toString()
        }
      }
      for (reqStrKey in listOf("id", "conversationId", "senderId", "text", "deliveryStatus", "createdAt")) {
        val v = raw[reqStrKey]
        if (v != null && v !is String) {
          raw[reqStrKey] = v.toString()
        }
      }
      stripNullCollectionOrStringKeys(
        raw,
        stringKeys = listOf("id", "conversationId", "senderId", "text", "deliveryStatus", "createdAt"),
        listKeys = listOf("attachments", "reactions"),
      )
      return delegate.fromJsonValue(raw)
    }

    override fun toJson(writer: JsonWriter, value: ChatMessageDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class MessagesListResilientAdapter(
    private val delegate: JsonAdapter<MessagesListDto>,
  ) : JsonAdapter<MessagesListDto>() {
    override fun fromJson(reader: JsonReader): MessagesListDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return MessagesListDto()
      }
      val normalized = normalizeListContainer(
        jsonValue = reader.readJsonValue(),
        listKeys = listOf("items", "messages", "entries", "docs", "list", "results", "records", "data"),
      )
      return delegate.fromJsonValue(normalized) ?: MessagesListDto()
    }

    override fun toJson(writer: JsonWriter, value: MessagesListDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class ConversationParticipantResilientAdapter(
    private val delegate: JsonAdapter<ConversationParticipantDto>,
  ) : JsonAdapter<ConversationParticipantDto>() {
    override fun fromJson(reader: JsonReader): ConversationParticipantDto {
      return when (reader.peek()) {
        JsonReader.Token.NULL -> {
          reader.nextNull<Any?>()
          ConversationParticipantDto()
        }
        JsonReader.Token.STRING -> {
          ConversationParticipantDto(id = reader.nextString().trim())
        }
        else -> {
          @Suppress("UNCHECKED_CAST")
          val outer = reader.readJsonValue() as? Map<String, Any?> ?: return ConversationParticipantDto()
          val normalized = normalizeParticipantMap(outer)
          delegate.fromJsonValue(normalized) ?: ConversationParticipantDto()
        }
      }
    }

    override fun toJson(writer: JsonWriter, value: ConversationParticipantDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class ConversationResilientAdapter(
    private val delegate: JsonAdapter<ConversationDto>,
  ) : JsonAdapter<ConversationDto>() {
    override fun fromJson(reader: JsonReader): ConversationDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val outer = reader.readJsonValue() as? Map<String, Any?>
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      val raw = unwrapObjectIfEnvelope(
        outer = outer,
        entityIndicatorKeys = setOf("id", "conversationId", "conversation_id", "participants", "participant", "participantIds"),
        "conversation",
        "chat",
        "thread",
        "data",
      )

      firstNonBlankId(raw, "id", "conversationId", "conversation_id", "_id")
        ?.let { raw["id"] = it }
      firstNonBlankId(raw, "conversationId", "conversation_id")
        ?.let { raw["conversationId"] = it }
      firstNonBlankString(raw, "status")
        ?.let { raw["status"] = if (it.equals("request-pending", ignoreCase = true)) "request_pending" else it }

      val participantObj = (raw["participant"] as? Map<*, *>)
        ?: (raw["peer"] as? Map<*, *>)
        ?: (raw["recipient"] as? Map<*, *>)
        ?: (raw["recipientProfile"] as? Map<*, *>)
        ?: (raw["otherUser"] as? Map<*, *>)
        ?: (raw["otherParticipant"] as? Map<*, *>)
        ?: (raw["targetUser"] as? Map<*, *>)
        ?: (raw["withUser"] as? Map<*, *>)
        ?: (raw["counterpart"] as? Map<*, *>)
      if (participantObj != null) {
        raw["participant"] = normalizeParticipantMap(participantObj)
      } else {
        val flatPeerId = firstNonBlankId(raw, "peerId", "peer_id", "recipientId", "recipientUserId", "otherUserId")
        val flatPeerName = firstNonBlankString(
          raw,
          "peerDisplayName",
          "peer_display_name",
          "peerName",
          "peer_name",
          "recipientDisplayName",
          "recipientName",
          "otherDisplayName",
          "otherUserName",
          "participantName",
        )
        val flatPeerUsername = firstNonBlankString(
          raw,
          "peerUsername",
          "peer_username",
          "recipientUsername",
          "otherUsername",
        )
        val flatPeerAvatar = firstNonBlankString(
          raw,
          "peerAvatarUrl",
          "peer_avatar_url",
          "recipientAvatarUrl",
          "otherAvatarUrl",
        )
        if (flatPeerId != null || flatPeerName != null || flatPeerUsername != null) {
          raw["participant"] = buildMap {
            put("id", flatPeerId.orEmpty())
            put("username", flatPeerUsername.orEmpty())
            put("displayName", flatPeerName.orEmpty())
            if (flatPeerAvatar != null) put("avatarUrl", flatPeerAvatar)
            put("online", firstBoolean(raw, "peerOnline", "online") ?: false)
          }
        } else if (raw["participant"] !is String) {
          raw.remove("participant")
        }
      }

      val rawParticipants = (raw["participants"] as? List<*>)
        ?: (raw["participantProfiles"] as? List<*>)
        ?: (raw["memberProfiles"] as? List<*>)
        ?: (raw["members"] as? List<*>)
        ?: (raw["users"] as? List<*>)
      val profileLookupMap = (raw["participantProfiles"] as? Map<*, *>)
        ?: (raw["userProfiles"] as? Map<*, *>)
        ?: (raw["profiles"] as? Map<*, *>)

      if (rawParticipants != null) {
        raw["participants"] = rawParticipants.mapNotNull { item ->
          when (item) {
            is Map<*, *> -> {
              val mapped = normalizeParticipantMap(item)
              val uid = mapped["id"] as? String
              val extraProfile = if (!uid.isNullOrBlank()) profileLookupMap?.get(uid) as? Map<*, *> else null
              if (extraProfile != null) {
                mergeParticipantMaps(mapped, normalizeParticipantMap(extraProfile))
              } else {
                mapped
              }
            }
            is String -> item.trim().takeIf { it.isNotBlank() }?.let { uid ->
              val extraProfile = profileLookupMap?.get(uid) as? Map<*, *>
              if (extraProfile != null) {
                normalizeParticipantMap(extraProfile).toMutableMap().apply { putIfAbsent("id", uid) }
              } else {
                mapOf("id" to uid)
              }
            }
            else -> null
          }
        }
      } else {
        val participantIds = raw["participantIds"] as? List<*>
        if (participantIds != null) {
          raw["participants"] = participantIds.mapNotNull { id ->
            (id as? String)?.trim()?.takeIf { it.isNotBlank() }?.let { uid ->
              val extraProfile = profileLookupMap?.get(uid) as? Map<*, *>
              if (extraProfile != null) {
                normalizeParticipantMap(extraProfile).toMutableMap().apply {
                  if ((this["id"] as? String).isNullOrBlank()) put("id", uid)
                }
              } else {
                mapOf("id" to uid)
              }
            }
          }
        } else if (profileLookupMap != null && profileLookupMap.isNotEmpty()) {
          raw["participants"] = profileLookupMap.entries.mapNotNull { (k, v) ->
            val uid = (k as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val profMap = v as? Map<*, *> ?: return@mapNotNull mapOf("id" to uid)
            normalizeParticipantMap(profMap).toMutableMap().apply {
              if ((this["id"] as? String).isNullOrBlank()) put("id", uid)
            }
          }
        } else {
          raw.remove("participants")
        }
      }

      val nestedLastMessage = raw["lastMessage"] as? Map<*, *>
      val resolvedLastText = firstNonBlankString(
        raw,
        "lastMessageText",
        "last_message_text",
        "lastMessagePreview",
        "previewText",
      ) ?: (raw["lastMessage"] as? String)?.takeIf { it.isNotBlank() }
        ?: nestedLastMessage?.let { firstNonBlankString(it, "text", "content", "body", "message") }
      if (resolvedLastText != null) {
        raw["lastMessageText"] = resolvedLastText
      }

      val resolvedLastAt = normalizeIsoTimestamp(
        raw["lastMessageAt"]
          ?: raw["last_message_at"]
          ?: nestedLastMessage?.get("createdAt")
          ?: nestedLastMessage?.get("created_at")
          ?: nestedLastMessage?.get("sentAt")
          ?: nestedLastMessage?.get("timestamp")
          ?: raw["updatedAt"]
          ?: raw["updated_at"],
      )
      if (resolvedLastAt != null) {
        raw["lastMessageAt"] = resolvedLastAt
      }

      firstBoolean(
        raw,
        "lastMessagePreviewHidden",
        "last_message_preview_hidden",
        "previewHidden",
      )?.let { raw["lastMessagePreviewHidden"] = it } ?: run {
        if (raw.containsKey("lastMessagePreviewHidden") && raw["lastMessagePreviewHidden"] == null) {
          raw.remove("lastMessagePreviewHidden")
        }
      }

      firstInt(raw, "unreadCount", "unread_count", "unread")
        ?.let { raw["unreadCount"] = it.coerceAtLeast(0) } ?: run {
        if (raw.containsKey("unreadCount") && raw["unreadCount"] == null) {
          raw.remove("unreadCount")
        }
      }

      val createdAtIso = normalizeIsoTimestamp(raw["createdAt"] ?: raw["created_at"])
      if (createdAtIso != null) {
        raw["createdAt"] = createdAtIso
      } else {
        raw.remove("createdAt")
      }

      stripNullCollectionOrStringKeys(
        raw,
        stringKeys = listOf("id", "status"),
        listKeys = listOf("participants"),
      )
      return delegate.fromJsonValue(raw)
    }

    override fun toJson(writer: JsonWriter, value: ConversationDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class ConversationListResilientAdapter(
    private val delegate: JsonAdapter<ConversationListDto>,
  ) : JsonAdapter<ConversationListDto>() {
    override fun fromJson(reader: JsonReader): ConversationListDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return ConversationListDto()
      }
      val normalized = normalizeListContainer(
        jsonValue = reader.readJsonValue(),
        listKeys = listOf("items", "conversations", "chats", "threads", "results", "records", "data"),
      )
      return delegate.fromJsonValue(normalized) ?: ConversationListDto()
    }

    override fun toJson(writer: JsonWriter, value: ConversationListDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class MessageRequestResilientAdapter(
    private val delegate: JsonAdapter<MessageRequestDto>,
  ) : JsonAdapter<MessageRequestDto>() {
    override fun fromJson(reader: JsonReader): MessageRequestDto? {
      if (reader.peek() == JsonReader.Token.NULL) {
        return reader.nextNull()
      }
      @Suppress("UNCHECKED_CAST")
      val outer = reader.readJsonValue() as? Map<String, Any?>
        ?: return delegate.fromJsonValue(emptyMap<String, Any?>())

      val raw = unwrapObjectIfEnvelope(
        outer = outer,
        entityIndicatorKeys = setOf("id", "requestId", "request_id", "conversationId", "conversation_id", "sender"),
        "request",
        "messageRequest",
        "message_request",
        "data",
      )

      firstNonBlankId(raw, "id", "requestId", "request_id", "_id")
        ?.let { raw["id"] = it }

      val nestedConv = raw["conversation"] as? Map<*, *>
      val convId = firstNonBlankId(raw, "conversationId", "conversation_id")
        ?: nestedConv?.let { firstNonBlankId(it, "id", "conversationId", "_id") }
      if (convId != null) {
        raw["conversationId"] = convId
      }

      val senderMap = (raw["sender"] as? Map<*, *>)
        ?: (raw["from"] as? Map<*, *>)
        ?: (raw["user"] as? Map<*, *>)
        ?: (raw["requester"] as? Map<*, *>)
      if (senderMap != null) {
        raw["sender"] = normalizeParticipantMap(senderMap)
      } else if (raw["sender"] !is String) {
        raw.remove("sender")
      }

      val nestedLastMsg = raw["lastMessage"] as? Map<*, *>
      val preview = firstNonBlankString(raw, "previewText", "preview_text", "text", "message")
        ?: nestedLastMsg?.let { firstNonBlankString(it, "text", "content", "body") }
      if (preview != null) {
        raw["previewText"] = preview
      }

      firstNonBlankString(raw, "status")?.let { raw["status"] = it }

      val createdAtIso = normalizeIsoTimestamp(raw["createdAt"] ?: raw["created_at"])
      if (createdAtIso != null) {
        raw["createdAt"] = createdAtIso
      } else {
        raw.remove("createdAt")
      }

      stripNullCollectionOrStringKeys(
        raw,
        stringKeys = listOf("id", "status", "createdAt"),
        listKeys = emptyList(),
      )
      return delegate.fromJsonValue(raw)
    }

    override fun toJson(writer: JsonWriter, value: MessageRequestDto?) {
      delegate.toJson(writer, value)
    }
  }

  private class MessageRequestListResilientAdapter(
    private val delegate: JsonAdapter<MessageRequestListDto>,
  ) : JsonAdapter<MessageRequestListDto>() {
    override fun fromJson(reader: JsonReader): MessageRequestListDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return MessageRequestListDto()
      }
      val normalized = normalizeListContainer(
        jsonValue = reader.readJsonValue(),
        listKeys = listOf("items", "requests", "messageRequests", "message_requests", "results", "records", "data"),
      )
      return delegate.fromJsonValue(normalized) ?: MessageRequestListDto()
    }

    override fun toJson(writer: JsonWriter, value: MessageRequestListDto?) {
      delegate.toJson(writer, value)
    }
  }

  private fun unwrapObjectIfEnvelope(
    outer: Map<String, Any?>,
    entityIndicatorKeys: Set<String>,
    vararg wrapperKeys: String,
  ): MutableMap<String, Any?> {
    if (entityIndicatorKeys.any { key -> outer[key] != null }) {
      return outer.toMutableMap()
    }
    for (key in wrapperKeys) {
      @Suppress("UNCHECKED_CAST")
      val inner = outer[key] as? Map<String, Any?>
      if (inner != null) return inner.toMutableMap()
    }
    return outer.toMutableMap()
  }

  private fun normalizeListContainer(jsonValue: Any?, listKeys: List<String>): Map<String, Any?> {
    if (jsonValue is List<*>) {
      return mapOf("items" to jsonValue.filterIsInstance<Map<*, *>>())
    }
    val map = jsonValue as? Map<*, *> ?: return emptyMap()
    var rawItems: List<*>? = null
    for (key in listKeys) {
      val candidate = map[key]
      if (candidate is List<*>) {
        rawItems = candidate
        break
      }
      if (key == "data" && candidate is Map<*, *>) {
        for (nestedKey in listKeys) {
          val nestedList = candidate[nestedKey] as? List<*>
          if (nestedList != null) {
            rawItems = nestedList
            break
          }
        }
        if (rawItems == null) {
          rawItems = candidate.values.filterIsInstance<List<*>>().firstOrNull { list ->
            list.any { it is Map<*, *> }
          } ?: candidate.values.filterIsInstance<List<*>>().firstOrNull()
        }
        if (rawItems != null) break
      }
    }
    if (rawItems == null) {
      val convNested = map["conversation"] as? Map<*, *>
      if (convNested != null) {
        for (nestedKey in listKeys) {
          val nestedList = convNested[nestedKey] as? List<*>
          if (nestedList != null) {
            rawItems = nestedList
            break
          }
        }
      }
    }
    if (rawItems == null) {
      rawItems = map.values.filterIsInstance<List<*>>().firstOrNull { list ->
        list.any { it is Map<*, *> }
      } ?: map.values.filterIsInstance<List<*>>().firstOrNull()
    }
    val pagination = (map["pagination"] as? Map<*, *>) ?: (map["meta"] as? Map<*, *>)
    val nextCursor = firstNonBlankString(map, "nextCursor", "next_cursor", "cursor")
      ?: pagination?.let { firstNonBlankString(it, "nextCursor", "next_cursor", "cursor") }
    val hasMore = firstBoolean(map, "hasMore", "has_more")
      ?: pagination?.let { firstBoolean(it, "hasMore", "has_more") }
      ?: false
    return buildMap {
      put("items", rawItems.orEmpty().filterIsInstance<Map<*, *>>())
      if (nextCursor != null) put("nextCursor", nextCursor)
      put("hasMore", hasMore)
    }
  }

  private fun mergeParticipantMaps(base: Map<String, Any?>, fallback: Map<String, Any?>): Map<String, Any?> {
    val id = (base["id"] as? String)?.takeIf { it.isNotBlank() } ?: (fallback["id"] as? String).orEmpty()
    val username = (base["username"] as? String)?.takeIf { it.isNotBlank() } ?: (fallback["username"] as? String).orEmpty()
    val displayName = (base["displayName"] as? String)?.takeIf { it.isNotBlank() } ?: (fallback["displayName"] as? String).orEmpty()
    val avatarUrl = (base["avatarUrl"] as? String)?.takeIf { it.isNotBlank() } ?: (fallback["avatarUrl"] as? String)
    val online = (base["online"] as? Boolean) ?: (fallback["online"] as? Boolean) ?: false
    return buildMap {
      put("id", id)
      put("username", username)
      put("displayName", displayName)
      if (avatarUrl != null) put("avatarUrl", avatarUrl)
      put("online", online)
    }
  }

  private fun normalizeParticipantMap(raw: Map<*, *>): Map<String, Any?> {
    val nested = (raw["user"] as? Map<*, *>) ?: (raw["profile"] as? Map<*, *>) ?: raw
    val id = firstNonBlankId(nested, "id", "uid", "userId", "user_id", "accountId", "_id")
      ?: firstNonBlankId(raw, "id", "uid", "userId", "user_id", "accountId", "_id")
      ?: ""
    val username = firstNonBlankString(nested, "username", "userName", "user_name", "handle", "slug")
      ?: firstNonBlankString(raw, "username", "userName", "user_name", "handle")
      ?: ""
    val displayName = firstNonBlankString(nested, "displayName", "display_name", "name", "fullName", "full_name")
      ?: firstNonBlankString(raw, "displayName", "display_name", "name", "fullName", "full_name")
      ?: ""
    val avatarUrl = firstNonBlankString(
      nested,
      "avatarUrl",
      "avatar_url",
      "photoUrl",
      "photoURL",
      "photo_url",
      "avatar",
      "imageUrl",
      "image_url",
      "image",
    ) ?: firstNonBlankString(raw, "avatarUrl", "avatar_url", "photoUrl", "photoURL", "avatar")
    val online = firstBoolean(nested, "online", "isOnline", "is_online")
      ?: firstBoolean(raw, "online", "isOnline", "is_online")
      ?: false

    return buildMap {
      put("id", id)
      put("username", username)
      put("displayName", displayName)
      if (avatarUrl != null) put("avatarUrl", avatarUrl)
      put("online", online)
    }
  }

  private fun normalizeAttachmentList(rawList: List<*>): List<Map<String, Any?>> {
    return rawList.mapIndexedNotNull { idx, item ->
      when (item) {
        is String -> item.trim().takeIf { it.isNotBlank() }?.let { url ->
          mapOf("id" to "att_$idx", "url" to url, "mediaType" to inferMediaType(null, url))
        }
        is Map<*, *> -> {
          val url = firstNonBlankString(
            item,
            "url",
            "secureUrl",
            "secure_url",
            "src",
            "imageUrl",
            "image_url",
            "videoUrl",
            "video_url",
            "documentUrl",
            "document_url",
            "attachmentUrl",
            "attachment_url",
            "fileUrl",
            "file_url",
          ) ?: return@mapIndexedNotNull null
          val id = firstNonBlankString(item, "id", "assetId", "asset_id", "_id") ?: "att_$idx"
          val thumb = firstNonBlankString(item, "thumbnailUrl", "thumbnail_url", "thumbUrl")
          val width = firstInt(item, "width")
          val height = firstInt(item, "height")
          val alt = firstNonBlankString(item, "altText", "alt_text", "alt")
          val mimeType = firstNonBlankString(item, "mimeType", "mime_type", "contentType", "content_type")
          val fileName = firstNonBlankString(item, "fileName", "file_name", "originalFilename", "original_filename", "name")
          val sizeBytes = (item["sizeBytes"] as? Number)?.toLong()
            ?: (item["size_bytes"] as? Number)?.toLong()
            ?: (item["size"] as? Number)?.toLong()
          val mediaType = firstNonBlankString(item, "mediaType", "media_type", "resourceType", "resource_type", "type")
            ?: inferMediaType(mimeType, url, fileName)
          buildMap {
            put("id", id)
            put("url", url)
            if (thumb != null) put("thumbnailUrl", thumb)
            if (width != null) put("width", width)
            if (height != null) put("height", height)
            if (alt != null) put("altText", alt)
            if (mimeType != null) put("mimeType", mimeType)
            if (fileName != null) put("fileName", fileName)
            if (sizeBytes != null) put("sizeBytes", sizeBytes)
            put("mediaType", mediaType)
          }
        }
        else -> null
      }
    }
  }

  private fun inferMediaType(mimeType: String?, url: String, fileName: String? = null): String {
    val mime = mimeType?.lowercase().orEmpty()
    if (mime.startsWith("video/")) return "video"
    if (mime.startsWith("image/")) return "image"
    if (mime.isNotBlank()) return "document"
    val target = "${fileName.orEmpty()} $url".lowercase().substringBefore('?')
    return when {
      listOf(".mp4", ".mov", ".webm", ".mkv", ".m4v", "/video/upload/").any { target.contains(it) } -> "video"
      listOf(".pdf", ".txt", ".md", ".json", ".csv", ".zip", ".doc", ".docx", ".ppt", ".pptx", ".xls", ".xlsx", ".apk", "/raw/upload/")
        .any { target.contains(it) } -> "document"
      else -> "image"
    }
  }

  private fun extractStringList(raw: Any?): List<String> = when (raw) {
    is List<*> -> raw.mapNotNull { item ->
      when (item) {
        is String -> item.trim().takeIf { it.isNotBlank() }
        is Map<*, *> -> firstNonBlankString(item, "name", "label", "title", "id")
        else -> null
      }
    }
    is String -> raw.split(',').mapNotNull { part -> part.trim().takeIf { it.isNotBlank() } }
    else -> emptyList()
  }

  private fun mergeStringLists(vararg lists: List<String>): List<String> {
    val seen = LinkedHashMap<String, String>()
    for (list in lists) {
      for (item in list) {
        val trimmed = item.trim()
        if (trimmed.isNotBlank()) {
          seen.putIfAbsent(trimmed.lowercase(Locale.ROOT), trimmed)
        }
      }
    }
    return seen.values.toList()
  }

  private object ReactionsSummaryResilientAdapter : JsonAdapter<ReactionsSummaryDto>() {
    override fun fromJson(reader: JsonReader): ReactionsSummaryDto {
      if (reader.peek() == JsonReader.Token.NULL) {
        reader.nextNull<Any?>()
        return ReactionsSummaryDto(authoritative = false)
      }
      @Suppress("UNCHECKED_CAST")
      val raw = reader.readJsonValue() as? Map<String, Any?> ?: return ReactionsSummaryDto(authoritative = false)
      val candidates = buildList {
        add(raw)
        listOf("data", "post", "comment", "message", "summary", "discussion", "item").forEach { key ->
          (raw[key] as? Map<String, Any?>)?.let { add(it) }
        }
      }
      for (candidate in candidates) {
        val parsed = normalizeReactionsField(candidate)
        if (parsed != null) {
          val dtos = parsed.mapNotNull { m ->
            val emoji = (m["emoji"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val count = ((m["count"] as? Number)?.toInt() ?: 0).coerceAtLeast(0)
            val reactedByMe = (m["reactedByMe"] as? Boolean) ?: false
            EmojiReactionDto(emoji = emoji, count = count, reactedByMe = reactedByMe)
          }
          return ReactionsSummaryDto(reactions = dtos, authoritative = true)
        }
      }
      return ReactionsSummaryDto(reactions = emptyList(), authoritative = false)
    }

    override fun toJson(writer: JsonWriter, value: ReactionsSummaryDto?) {
      if (value == null) {
        writer.nullValue()
        return
      }
      writer.beginObject()
      writer.name("reactions")
      writer.beginArray()
      for (r in value.reactions) {
        writer.beginObject()
        writer.name("emoji").value(r.emoji)
        writer.name("count").value(r.count)
        writer.name("reactedByMe").value(r.reactedByMe)
        writer.endObject()
      }
      writer.endArray()
      writer.endObject()
    }
  }

  private fun normalizeReactionsField(raw: Map<String, Any?>): List<Map<String, Any?>>? {
    val rawList = raw["reactions"] as? List<*>
    if (rawList != null) {
      return rawList.mapNotNull { entry ->
        val m = entry as? Map<*, *> ?: return@mapNotNull null
        val emoji = firstNonBlankString(m, "emoji", "key", "value") ?: return@mapNotNull null
        val count = (firstInt(m, "count", "total") ?: 0).coerceAtLeast(0)
        val reactedByMe = firstBoolean(m, "reactedByMe", "reacted_by_me", "byMe") ?: false
        mapOf("emoji" to emoji, "count" to count, "reactedByMe" to reactedByMe)
      }
    }
    val countsMap = (raw["reactionCounts"] as? Map<*, *>) ?: (raw["reaction_counts"] as? Map<*, *>)
    if (countsMap != null) {
      return countsMap.entries.mapNotNull { (k, v) ->
        val emoji = (k as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val count = (v as? Number)?.toInt() ?: return@mapNotNull null
        if (count <= 0) return@mapNotNull null
        mapOf("emoji" to emoji, "count" to count, "reactedByMe" to false)
      }
    }
    return null
  }

  private fun hasOtherReader(rawReaders: Any?, senderId: String?): Boolean {
    val list = rawReaders as? List<*> ?: return false
    val cleanIds = list.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
    if (cleanIds.isEmpty()) return false
    return if (!senderId.isNullOrBlank()) {
      cleanIds.any { it != senderId }
    } else {
      cleanIds.size > 1
    }
  }

  private fun normalizeIsoTimestamp(value: Any?): String? {
    return when (value) {
      is String -> {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
          null
        } else if (trimmed.all { it.isDigit() }) {
          val num = trimmed.toLongOrNull() ?: return trimmed
          epochToIso(if (num > 1_000_000_000_000L) num else num * 1000L)
        } else {
          trimmed
        }
      }
      is Number -> {
        val num = value.toLong()
        epochToIso(if (num > 1_000_000_000_000L) num else num * 1000L)
      }
      is Map<*, *> -> {
        val seconds = ((value["_seconds"] as? Number) ?: (value["seconds"] as? Number))?.toLong()
          ?: return null
        val nanos = ((value["_nanoseconds"] as? Number) ?: (value["nanoseconds"] as? Number))?.toLong() ?: 0L
        epochToIso(seconds * 1000L + nanos / 1_000_000L)
      }
      else -> null
    }
  }

  private fun epochToIso(millis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("UTC")
    return fmt.format(Date(millis))
  }

  private fun stripNullCollectionOrStringKeys(
    raw: MutableMap<String, Any?>,
    stringKeys: List<String>,
    listKeys: List<String>,
  ) {
    for (key in stringKeys) {
      if (raw.containsKey(key) && raw[key] == null) {
        raw.remove(key)
      }
    }
    for (key in listKeys) {
      if (raw.containsKey(key) && raw[key] == null) {
        raw.remove(key)
      }
    }
  }

  private fun firstNonBlankString(map: Map<*, *>, vararg keys: String): String? {
    for (key in keys) {
      val v = map[key] as? String
      if (!v.isNullOrBlank()) return v.trim()
    }
    return null
  }

  private fun firstNonBlankId(map: Map<*, *>, vararg keys: String): String? {
    for (key in keys) {
      when (val v = map[key]) {
        is String -> if (v.isNotBlank()) return v.trim()
        is Number -> return v.toLong().toString()
      }
    }
    return null
  }

  private fun firstBoolean(map: Map<*, *>, vararg keys: String): Boolean? {
    for (key in keys) {
      val v = map[key]
      if (v is Boolean) return v
    }
    return null
  }

  private fun firstInt(map: Map<*, *>, vararg keys: String): Int? {
    for (key in keys) {
      val v = map[key]
      if (v is Number) return v.toInt()
    }
    return null
  }
}
