package com.example.core.database

import com.example.core.network.AiConversationDto
import com.example.core.network.AiMessageDto
import com.example.core.network.CatalogItemDto
import com.example.core.network.ChatMessageDto
import com.example.core.network.CommentDto
import com.example.core.network.CommunityDto
import com.example.core.network.ConversationDto
import com.example.core.network.DevSphereJson
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.EmojiReactionDto
import com.example.core.network.ExternalLinkDto
import com.example.core.network.MediaAttachmentDto
import com.example.core.network.MessageRequestDto
import com.example.core.network.NotificationDto
import com.example.core.network.PostDto
import com.example.core.network.ProfileLinksDto
import com.example.core.network.ProfilePrivacyDto
import com.example.core.network.ProjectDto
import com.example.core.network.ProjectResourceDto
import com.example.core.network.SupportContributionDto
import com.example.core.network.ViewerRelationshipDto
import com.example.core.security.AuthSessionMetadata
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

object JsonCodec {
  val moshi: Moshi = DevSphereJson.newMoshi()

  private val stringListType = Types.newParameterizedType(List::class.java, String::class.java)
  private val stringListAdapter = moshi.adapter<List<String>>(stringListType)

  private val mediaListType = Types.newParameterizedType(List::class.java, MediaAttachmentDto::class.java)
  private val mediaListAdapter = moshi.adapter<List<MediaAttachmentDto>>(mediaListType)

  private val commentListType = Types.newParameterizedType(List::class.java, CommentDto::class.java)
  private val commentListAdapter = moshi.adapter<List<CommentDto>>(commentListType)

  private val resourceListType = Types.newParameterizedType(List::class.java, ProjectResourceDto::class.java)
  private val resourceListAdapter = moshi.adapter<List<ProjectResourceDto>>(resourceListType)

  private val catalogListType = Types.newParameterizedType(List::class.java, CatalogItemDto::class.java)
  private val catalogListAdapter = moshi.adapter<List<CatalogItemDto>>(catalogListType)

  private val reactionListType = Types.newParameterizedType(List::class.java, EmojiReactionDto::class.java)
  private val reactionListAdapter = moshi.adapter<List<EmojiReactionDto>>(reactionListType)

  private val linksAdapter = moshi.adapter(ProfileLinksDto::class.java)
  private val privacyAdapter = moshi.adapter(ProfilePrivacyDto::class.java)

  fun encodeStrings(list: List<String>): String = runCatching { stringListAdapter.toJson(list) }.getOrDefault("[]")
  fun decodeStrings(json: String?): List<String> =
    if (json.isNullOrBlank()) emptyList() else runCatching { stringListAdapter.fromJson(json) }.getOrNull().orEmpty()

  fun encodeMedia(list: List<MediaAttachmentDto>): String = runCatching { mediaListAdapter.toJson(list) }.getOrDefault("[]")
  fun decodeMedia(json: String?): List<MediaAttachmentDto> =
    if (json.isNullOrBlank()) emptyList() else runCatching { mediaListAdapter.fromJson(json) }.getOrNull().orEmpty()

  fun encodeComments(list: List<CommentDto>): String = runCatching { commentListAdapter.toJson(list) }.getOrDefault("[]")
  fun decodeComments(json: String?): List<CommentDto> =
    if (json.isNullOrBlank()) emptyList() else runCatching { commentListAdapter.fromJson(json) }.getOrNull().orEmpty()

  fun encodeResources(list: List<ProjectResourceDto>): String = runCatching { resourceListAdapter.toJson(list) }.getOrDefault("[]")
  fun decodeResources(json: String?): List<ProjectResourceDto> =
    if (json.isNullOrBlank()) emptyList() else runCatching { resourceListAdapter.fromJson(json) }.getOrNull().orEmpty()

  fun encodeCatalog(list: List<CatalogItemDto>): String = runCatching { catalogListAdapter.toJson(list) }.getOrDefault("[]")
  fun decodeCatalog(json: String?): List<CatalogItemDto> =
    if (json.isNullOrBlank()) emptyList() else runCatching { catalogListAdapter.fromJson(json) }.getOrNull().orEmpty()

  fun encodeReactions(list: List<EmojiReactionDto>): String =
    runCatching { reactionListAdapter.toJson(list.map { it.copy(count = it.count.coerceAtLeast(0)) }) }.getOrDefault("[]")
  fun decodeReactions(json: String?): List<EmojiReactionDto> =
    if (json.isNullOrBlank()) emptyList()
    else runCatching { reactionListAdapter.fromJson(json) }.getOrNull().orEmpty()
      .map { it.copy(count = it.count.coerceAtLeast(0)) }

  fun toggleReaction(current: List<EmojiReactionDto>, emoji: String): List<EmojiReactionDto> {
    // Check if user already reacted with THIS exact emoji
    val existingSame = current.firstOrNull { it.emoji == emoji }
    if (existingSame != null && existingSame.reactedByMe) {
      // Toggle off
      val nextCount = (existingSame.count - 1).coerceAtLeast(0)
      return if (nextCount == 0) {
        current.filterNot { it.emoji == emoji }
      } else {
        current.map { if (it.emoji == emoji) it.copy(count = nextCount, reactedByMe = false) else it }
      }
    }

    // User is reacting with a NEW emoji. First, decrement or remove any previous reaction by me.
    val cleaned = current.mapNotNull { rx ->
      if (rx.reactedByMe) {
        val nextC = (rx.count - 1).coerceAtLeast(0)
        if (nextC == 0) null else rx.copy(count = nextC, reactedByMe = false)
      } else {
        rx
      }
    }

    // Now add or increment the new emoji reaction
    val targetExisting = cleaned.firstOrNull { it.emoji == emoji }
    return if (targetExisting == null) {
      cleaned + EmojiReactionDto(emoji = emoji, count = 1, reactedByMe = true)
    } else {
      cleaned.map { if (it.emoji == emoji) it.copy(count = it.count + 1, reactedByMe = true) else it }
    }
  }

  fun encodeLinks(links: ProfileLinksDto?): String? = links?.let { runCatching { linksAdapter.toJson(it) }.getOrNull() }
  fun decodeLinks(json: String?): ProfileLinksDto? =
    if (json.isNullOrBlank()) null else runCatching { linksAdapter.fromJson(json) }.getOrNull()

  fun encodePrivacy(privacy: ProfilePrivacyDto?): String? = privacy?.let { runCatching { privacyAdapter.toJson(it) }.getOrNull() }
  fun decodePrivacy(json: String?): ProfilePrivacyDto? =
    if (json.isNullOrBlank()) null else runCatching { privacyAdapter.fromJson(json) }.getOrNull()
}

fun resolveRelationshipStatus(
  isSelf: Boolean,
  unavailable: Boolean,
  rel: ViewerRelationshipDto?,
): RelationshipStatus {
  if (isSelf) return RelationshipStatus.SELF
  if (unavailable) return RelationshipStatus.UNAVAILABLE
  if (rel == null) return RelationshipStatus.NOT_FOLLOWING

  if (rel.blockedByMe) return RelationshipStatus.BLOCKED_BY_ME
  if (rel.blockedByThem) return RelationshipStatus.BLOCKED_BY_THEM

  when (rel.relationshipStatus?.uppercase()) {
    "SELF" -> return RelationshipStatus.SELF
    "UNAVAILABLE" -> return RelationshipStatus.UNAVAILABLE
    "BLOCKED_BY_ME" -> return RelationshipStatus.BLOCKED_BY_ME
    "BLOCKED_BY_THEM" -> return RelationshipStatus.BLOCKED_BY_THEM
    "REQUEST_PENDING", "PENDING" -> return RelationshipStatus.REQUEST_PENDING
    "MUTUAL" -> return RelationshipStatus.MUTUAL
    "FOLLOWING" -> return if (rel.followedBy) RelationshipStatus.MUTUAL else RelationshipStatus.FOLLOWING
    "FOLLOWED_BY" -> return RelationshipStatus.FOLLOWED_BY
    "PRIVATE_REQUIRES_APPROVAL" -> return RelationshipStatus.PRIVATE_REQUIRES_APPROVAL
  }

  return when {
    rel.blocked -> RelationshipStatus.BLOCKED_BY_ME
    rel.followRequestPending -> RelationshipStatus.REQUEST_PENDING
    rel.following && rel.followedBy -> RelationshipStatus.MUTUAL
    rel.following -> RelationshipStatus.FOLLOWING
    rel.followedBy -> RelationshipStatus.FOLLOWED_BY
    rel.privateAccount -> RelationshipStatus.PRIVATE_REQUIRES_APPROVAL
    else -> RelationshipStatus.NOT_FOLLOWING
  }
}

fun resolveProjectMembershipStatus(dto: ProjectDto): ProjectMembershipStatus {
  val raw = dto.viewerMembershipState?.trim()?.uppercase()
  if (!raw.isNullOrBlank()) {
    runCatching { ProjectMembershipStatus.valueOf(raw) }.getOrNull()?.let { return it }
  }
  val roleRaw = dto.viewerRole?.trim()?.uppercase()
  if (!roleRaw.isNullOrBlank()) {
    when (roleRaw) {
      "OWNER" -> return ProjectMembershipStatus.OWNER
      "ADMIN" -> return ProjectMembershipStatus.ADMIN
      "CONTRIBUTOR" -> return ProjectMembershipStatus.CONTRIBUTOR
      "VIEWER" -> return ProjectMembershipStatus.VIEWER
    }
  }
  if (!dto.viewerInvitationId.isNullOrBlank()) return ProjectMembershipStatus.INVITED
  if (!dto.viewerApplicationId.isNullOrBlank()) return ProjectMembershipStatus.APPLICATION_PENDING
  if (!dto.collaborationEnabled || !dto.applicationsOpen) return ProjectMembershipStatus.COLLABORATION_CLOSED
  return ProjectMembershipStatus.NOT_MEMBER
}

fun DeveloperProfileDto.toEntity(): ProfileEntity = ProfileEntity(
  id = id,
  username = username,
  displayName = displayName.ifBlank { username },
  avatarUrl = avatarUrl,
  coverUrl = coverUrl,
  bio = bio,
  publicLocation = location,
  specializationsJson = JsonCodec.encodeStrings(specializations),
  technologiesJson = JsonCodec.encodeStrings(technologies),
  interestsJson = JsonCodec.encodeStrings(interests),
  experienceLevel = experienceLevel,
  supporterBadge = supporterBadge,
  verified = verified,
  roleBadge = roleBadge,
  linksJson = JsonCodec.encodeLinks(links),
  followersCount = counts.followers.coerceAtLeast(0),
  followingCount = counts.following.coerceAtLeast(0),
  projectsCount = counts.projects.coerceAtLeast(0),
  postsCount = counts.posts.coerceAtLeast(0),
  privateAccount = privacy?.privateAccount ?: (relationship?.privateAccount ?: viewerRelationship?.privateAccount ?: false),
  privacyJson = JsonCodec.encodePrivacy(privacy),
  unavailable = unavailable,
)

fun DeveloperProfileDto.toRelationshipEntity(viewerAccountId: String): RelationshipEntity {
  val rel = relationship ?: viewerRelationship
  val selfCheck = isSelf || (viewerAccountId.isNotBlank() && viewerAccountId == id)
  val status = resolveRelationshipStatus(selfCheck, unavailable, rel)
  return RelationshipEntity(
    viewerAccountId = viewerAccountId,
    profileUserId = id,
    following = rel?.following ?: false,
    followedBy = rel?.followedBy ?: false,
    followRequestPending = rel?.followRequestPending ?: false,
    privateAccount = rel?.privateAccount ?: (privacy?.privateAccount ?: false),
    blockedByMe = rel?.blockedByMe ?: false,
    blockedByThem = rel?.blockedByThem ?: false,
    canMessage = rel?.canMessage ?: (!selfCheck && !unavailable),
    statusName = status.name,
    updatedAtIso = rel?.relationshipUpdatedAt,
  )
}

fun PostDto.toEntity(accountId: String, feedMode: String, orderIndex: Int): PostEntity = PostEntity(
  localKey = "$accountId::$feedMode::$id",
  id = id,
  accountId = accountId,
  feedMode = feedMode,
  authorId = author.id,
  authorUsername = author.username,
  authorDisplayName = author.displayName.ifBlank { author.username },
  authorAvatarUrl = author.avatarUrl,
  authorVerified = author.verified,
  authorRoleBadge = author.roleBadge,
  authorSupporterBadge = author.supporterBadge,
  authorFollowing = author.following,
  text = text,
  imagesJson = JsonCodec.encodeMedia((images + attachments).distinctBy { it.url.ifBlank { it.id } }),
  hashtagsJson = JsonCodec.encodeStrings(hashtags),
  mentionsJson = JsonCodec.encodeStrings(mentions),
  visibility = visibility,
  communityId = communityId,
  communityName = communityName,
  likeCount = likeCount.coerceAtLeast(0),
  commentCount = commentCount.coerceAtLeast(0),
  repostCount = repostCount.coerceAtLeast(0),
  liked = liked,
  bookmarked = bookmarked,
  reposted = reposted,
  reactionsJson = JsonCodec.encodeReactions(reactions),
  createdAt = createdAt,
  orderIndex = orderIndex,
)

fun CommentDto.toEntity(accountId: String): CommentEntity = CommentEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  postId = postId,
  parentCommentId = parentCommentId,
  authorId = author.id,
  authorUsername = author.username,
  authorDisplayName = author.displayName.ifBlank { author.username },
  authorAvatarUrl = author.avatarUrl,
  text = text,
  likeCount = likeCount.coerceAtLeast(0),
  replyCount = replyCount.coerceAtLeast(0),
  liked = liked,
  attachmentsJson = JsonCodec.encodeMedia(attachments),
  reactionsJson = JsonCodec.encodeReactions(reactions),
  repliesJson = JsonCodec.encodeComments(replies),
  createdAt = createdAt,
)

fun PostEntity.needsAuthorHydration(): Boolean =
  authorUsername.isBlank() || authorDisplayName.isBlank() || authorAvatarUrl.isNullOrBlank()

fun PostEntity.withAuthorFallback(
  meta: AuthSessionMetadata?,
  cachedProfiles: Map<String, ProfileEntity>,
  assumeSelfIfAuthorIdMissing: Boolean = false,
): PostEntity {
  val isSelf = (authorId.isNotBlank() && authorId == meta?.accountId) ||
    (assumeSelfIfAuthorIdMissing && authorId.isBlank() && meta != null)
  val profile = if (authorId.isNotBlank()) cachedProfiles[authorId] else null

  val resolvedId = authorId.ifBlank { if (isSelf) meta?.accountId.orEmpty() else profile?.id.orEmpty() }
  val resolvedUsername = authorUsername.ifBlank {
    profile?.username?.takeIf { it.isNotBlank() }
      ?: if (isSelf) meta?.username.orEmpty() else ""
  }
  val resolvedDisplayName = authorDisplayName.ifBlank {
    profile?.displayName?.takeIf { it.isNotBlank() }
      ?: if (isSelf) meta?.displayName?.ifBlank { meta.username }.orEmpty() else resolvedUsername
  }
  val resolvedAvatar = authorAvatarUrl?.takeIf { it.isNotBlank() }
    ?: profile?.avatarUrl?.takeIf { it.isNotBlank() }
    ?: if (isSelf) meta?.avatarUrl?.takeIf { it.isNotBlank() } else null

  return copy(
    authorId = resolvedId,
    authorUsername = resolvedUsername,
    authorDisplayName = resolvedDisplayName,
    authorAvatarUrl = resolvedAvatar,
    authorVerified = authorVerified || (profile?.verified == true),
    authorRoleBadge = authorRoleBadge ?: profile?.roleBadge,
    authorSupporterBadge = authorSupporterBadge || (profile?.supporterBadge == true),
  )
}

fun CommentEntity.withAuthorFallback(
  meta: AuthSessionMetadata?,
  cachedProfiles: Map<String, ProfileEntity>,
  assumeSelfIfAuthorIdMissing: Boolean = false,
): CommentEntity {
  val isSelf = (authorId.isNotBlank() && authorId == meta?.accountId) ||
    (assumeSelfIfAuthorIdMissing && authorId.isBlank() && meta != null)
  val profile = if (authorId.isNotBlank()) cachedProfiles[authorId] else null

  val resolvedId = authorId.ifBlank { if (isSelf) meta?.accountId.orEmpty() else profile?.id.orEmpty() }
  val resolvedUsername = authorUsername.ifBlank {
    profile?.username?.takeIf { it.isNotBlank() }
      ?: if (isSelf) meta?.username.orEmpty() else ""
  }
  val resolvedDisplayName = authorDisplayName.ifBlank {
    profile?.displayName?.takeIf { it.isNotBlank() }
      ?: if (isSelf) meta?.displayName?.ifBlank { meta.username }.orEmpty() else resolvedUsername
  }
  val resolvedAvatar = authorAvatarUrl?.takeIf { it.isNotBlank() }
    ?: profile?.avatarUrl?.takeIf { it.isNotBlank() }
    ?: if (isSelf) meta?.avatarUrl?.takeIf { it.isNotBlank() } else null

  return copy(
    authorId = resolvedId,
    authorUsername = resolvedUsername,
    authorDisplayName = resolvedDisplayName,
    authorAvatarUrl = resolvedAvatar,
  )
}

fun CommunityDto.toEntity(accountId: String, filterBucket: String = "discover"): CommunityEntity = CommunityEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  name = name,
  slug = slug,
  description = description,
  categoryId = categoryId,
  categoryLabel = categoryLabel,
  visibility = visibility,
  coverUrl = coverUrl,
  imageUrl = imageUrl,
  memberCount = memberCount.coerceAtLeast(0),
  postCount = postCount.coerceAtLeast(0),
  rulesJson = JsonCodec.encodeStrings(rules),
  tagsJson = JsonCodec.encodeStrings(tags),
  membershipStatus = membershipStatus,
  viewerRole = viewerRole,
  filterBucket = filterBucket,
  recentActivityAt = recentActivityAt,
)

fun ProjectDto.toEntity(accountId: String): ProjectEntity {
  val status = resolveProjectMembershipStatus(this)
  return ProjectEntity(
    localKey = "$accountId::$id",
    id = id,
    accountId = accountId,
    title = title,
    summary = summary,
    description = description,
    categoryId = categoryId,
    categoryLabel = categoryLabel,
    visibility = visibility,
    status = this.status,
    technologiesJson = JsonCodec.encodeStrings(technologies),
    coverUrl = coverUrl,
    logoUrl = logoUrl,
    repositoryUrl = repositoryUrl,
    demoUrl = demoUrl,
    documentationUrl = documentationUrl,
    ownerId = owner.id,
    ownerUsername = owner.username,
    ownerDisplayName = owner.displayName.ifBlank { owner.username },
    ownerAvatarUrl = owner.avatarUrl,
    collaborationEnabled = collaborationEnabled,
    applicationsOpen = applicationsOpen,
    requiredRolesJson = JsonCodec.encodeStrings(requiredRoles),
    contributorCount = contributorCount.coerceAtLeast(0),
    capacity = capacity,
    followerCount = followerCount.coerceAtLeast(0),
    following = following,
    viewerMembershipState = status.name,
    viewerRole = viewerRole,
    viewerApplicationId = viewerApplicationId,
    viewerInvitationId = viewerInvitationId,
    resourcesJson = JsonCodec.encodeResources(resources),
    createdAt = createdAt,
  )
}

fun ConversationDto.toEntity(
  accountId: String,
  fallbackId: String = "",
  selfUsername: String? = null,
): ConversationEntity {
  val resolvedId = id.ifBlank { conversationId.orEmpty() }.ifBlank { fallbackId }
  val normalizedSelfUsername = selfUsername?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
  fun isSelfParticipant(p: com.example.core.network.ConversationParticipantDto): Boolean {
    if (accountId.isNotBlank() && p.id.isNotBlank() && p.id == accountId) return true
    if (normalizedSelfUsername != null && p.username.isNotBlank() && p.username.trim().lowercase() == normalizedSelfUsername) return true
    return false
  }
  val peer = participant?.takeUnless { isSelfParticipant(it) && participants.any { p -> !isSelfParticipant(p) } }
    ?: participants.firstOrNull { !isSelfParticipant(it) }
    ?: participant
    ?: participants.firstOrNull()
  val cleanUsername = peer?.username.orEmpty().trim()
  val cleanDisplayName = peer?.displayName.orEmpty().trim()
    .ifBlank { cleanUsername }
    .ifBlank { "Developer" }
  return ConversationEntity(
    localKey = "$accountId::$resolvedId",
    id = resolvedId,
    accountId = accountId,
    status = status,
    peerId = peer?.id.orEmpty(),
    peerUsername = cleanUsername,
    peerDisplayName = cleanDisplayName,
    peerAvatarUrl = peer?.avatarUrl,
    peerOnline = peer?.online ?: false,
    lastMessageText = lastMessageText,
    lastMessagePreviewHidden = lastMessagePreviewHidden,
    lastMessageAt = lastMessageAt ?: createdAt.orEmpty(),
    unreadCount = unreadCount.coerceAtLeast(0),
  )
}

fun ChatMessageDto.toEntity(
  accountId: String,
  fallbackConversationId: String = "",
  fallbackSenderId: String = "",
  fallbackClientMessageId: String? = null,
  fallbackOrderIndex: Int? = null,
  forceConversationId: Boolean = false,
): MessageEntity {
  val resolvedId = id.ifBlank { messageId.orEmpty() }
  val resolvedClientMessageId = clientMessageId?.takeIf { it.isNotBlank() }
    ?: fallbackClientMessageId?.takeIf { it.isNotBlank() }
  val resolvedConversationId = if (forceConversationId && fallbackConversationId.isNotBlank()) {
    fallbackConversationId
  } else {
    conversationId.ifBlank { fallbackConversationId }
  }
  val resolvedSenderId = senderId.ifBlank { fallbackSenderId }
  val orderSuffix = fallbackOrderIndex?.let { "_$it" }.orEmpty()
  val stableKey = resolvedClientMessageId
    ?: resolvedId.takeIf { it.isNotBlank() }
    ?: "${resolvedConversationId}_${resolvedSenderId}_${createdAt}_${text.hashCode()}$orderSuffix"
  return MessageEntity(
    localId = "$accountId::$stableKey",
    id = resolvedId.ifBlank { stableKey },
    accountId = accountId,
    conversationId = resolvedConversationId,
    senderId = resolvedSenderId,
    text = text,
    attachmentsJson = JsonCodec.encodeMedia(attachments),
    replyToMessageId = replyToMessageId,
    replyToSenderName = replyToSenderName,
    replyToText = replyToText,
    clientMessageId = resolvedClientMessageId,
    deliveryStatus = deliveryStatus.ifBlank { "sent" },
    readByRecipient = readByRecipient,
    reactionsJson = JsonCodec.encodeReactions(reactions),
    createdAt = createdAt,
  )
}

fun MessageRequestDto.toEntity(accountId: String): MessageRequestEntity = MessageRequestEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  conversationId = conversationId,
  senderId = sender.id,
  senderUsername = sender.username,
  senderDisplayName = sender.displayName.ifBlank { sender.username }.ifBlank { "Developer" },
  senderAvatarUrl = sender.avatarUrl,
  previewText = previewText,
  status = status,
  createdAt = createdAt,
)

fun NotificationDto.toEntity(accountId: String): NotificationEntity = NotificationEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  type = type,
  title = title,
  body = body,
  actorId = actor?.id,
  actorUsername = actor?.username,
  actorAvatarUrl = actor?.avatarUrl,
  targetType = target?.type,
  targetId = target?.id,
  readAt = readAt,
  createdAt = createdAt,
)

fun AiConversationDto.toEntity(accountId: String): AssistantConversationEntity = AssistantConversationEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  title = title.ifBlank { "DevSphere AI Chat" },
  messageCount = messageCount.coerceAtLeast(0),
  lastMessagePreview = lastMessagePreview,
  updatedAt = updatedAt ?: createdAt.orEmpty(),
)

fun AiMessageDto.toEntity(accountId: String): AssistantMessageEntity = AssistantMessageEntity(
  localKey = "$accountId::$id",
  id = id,
  accountId = accountId,
  conversationId = conversationId,
  role = role,
  content = content,
  feedback = feedback,
  createdAt = createdAt,
)

fun SupportContributionDto.toEntity(accountId: String): SupportContributionEntity {
  val resolvedId = id.ifBlank { contributionId.orEmpty() }
  return SupportContributionEntity(
    localKey = "$accountId::$resolvedId",
    id = resolvedId,
    accountId = accountId,
    status = status,
    amountMinor = amountMinor,
    currency = currency,
    displayAmount = displayAmount,
    payerPhoneNumber = phoneNumber ?: paymentInstructions?.payerPhoneNumber,
    recipientPhoneNumber = recipientPhoneNumber ?: paymentInstructions?.recipientPhoneNumber,
    anonymous = anonymous,
    displaySupporterBadge = displaySupporterBadge,
    providerReference = providerReference ?: paymentInstructions?.reference,
    receiptUrl = receiptUrl,
    instructionsText = paymentInstructions?.instructionsText ?: paymentInstructions?.phonePrompt,
    phonePrompt = paymentInstructions?.phonePrompt,
    checkoutUrl = paymentInstructions?.checkoutUrl,
    createdAt = createdAt.orEmpty(),
  )
}
