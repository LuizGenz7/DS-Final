package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
  @Query("SELECT * FROM profiles WHERE username = :username LIMIT 1")
  fun observeProfileByUsername(username: String): Flow<ProfileEntity?>

  @Query("SELECT * FROM profiles WHERE id = :userId LIMIT 1")
  fun observeProfileById(userId: String): Flow<ProfileEntity?>

  @Query("SELECT * FROM profiles WHERE (id = :userId AND :userId != '') OR (username = :username AND :username != '') LIMIT 1")
  fun observeProfileByIdOrUsername(userId: String, username: String): Flow<ProfileEntity?>

  @Query("SELECT * FROM profiles WHERE id = :userId LIMIT 1")
  suspend fun getProfileById(userId: String): ProfileEntity?

  @Query("SELECT * FROM profiles WHERE username = :username LIMIT 1")
  suspend fun getProfileByUsername(username: String): ProfileEntity?

  @Query("SELECT * FROM profiles WHERE id IN (:userIds)")
  suspend fun getProfilesByIds(userIds: List<String>): List<ProfileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfile(profile: ProfileEntity)

  @Query(
    """
    SELECT * FROM relationships
    WHERE viewerAccountId = :viewerAccountId AND profileUserId = :profileUserId
    LIMIT 1
    """,
  )
  fun observeRelationship(viewerAccountId: String, profileUserId: String): Flow<RelationshipEntity?>

  @Query(
    """
    SELECT * FROM relationships
    WHERE viewerAccountId = :viewerAccountId AND profileUserId = :profileUserId
    LIMIT 1
    """,
  )
  suspend fun getRelationship(viewerAccountId: String, profileUserId: String): RelationshipEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertRelationship(relationship: RelationshipEntity)

  @Query("DELETE FROM relationships WHERE viewerAccountId = :accountId")
  suspend fun clearRelationshipsForAccount(accountId: String)

  @Query("DELETE FROM profiles")
  suspend fun clearProfiles()
}

@Dao
interface PostDao {
  @Query(
    """
    SELECT * FROM posts
    WHERE accountId = :accountId AND feedMode = :feedMode
    ORDER BY pendingSync DESC, orderIndex ASC, createdAt DESC
    """,
  )
  fun observeFeed(accountId: String, feedMode: String): Flow<List<PostEntity>>

  @Query(
    """
    SELECT * FROM posts
    WHERE accountId = :accountId AND id = :postId
    LIMIT 1
    """,
  )
  fun observePost(accountId: String, postId: String): Flow<PostEntity?>

  @Query(
    """
    SELECT * FROM posts
    WHERE accountId = :accountId AND communityId = :communityId
    ORDER BY pendingSync DESC, orderIndex ASC, createdAt DESC
    """,
  )
  fun observeCommunityPosts(accountId: String, communityId: String): Flow<List<PostEntity>>

  @Query(
    """
    SELECT * FROM posts
    WHERE accountId = :accountId AND authorUsername = :username AND feedMode = 'profile'
    ORDER BY orderIndex ASC, createdAt DESC
    """,
  )
  fun observeProfilePosts(accountId: String, username: String): Flow<List<PostEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPosts(posts: List<PostEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPost(post: PostEntity)

  @Query("DELETE FROM posts WHERE accountId = :accountId AND feedMode = :feedMode AND pendingSync = 0")
  suspend fun clearFeedMode(accountId: String, feedMode: String)

  @Query("DELETE FROM posts WHERE accountId = :accountId AND communityId = :communityId")
  suspend fun clearCommunityPosts(accountId: String, communityId: String)

  @Query(
    """
    UPDATE posts
    SET liked = :liked, likeCount = :likeCount
    WHERE accountId = :accountId AND id = :postId
    """,
  )
  suspend fun updateLikeState(accountId: String, postId: String, liked: Boolean, likeCount: Int)

  @Query(
    """
    UPDATE posts
    SET bookmarked = :bookmarked
    WHERE accountId = :accountId AND id = :postId
    """,
  )
  suspend fun updateBookmarkState(accountId: String, postId: String, bookmarked: Boolean)

  @Query(
    """
    UPDATE posts
    SET reposted = :reposted, repostCount = :repostCount
    WHERE accountId = :accountId AND id = :postId
    """,
  )
  suspend fun updateRepostState(accountId: String, postId: String, reposted: Boolean, repostCount: Int)

  @Query(
    """
    UPDATE posts
    SET reactionsJson = :reactionsJson
    WHERE accountId = :accountId AND id = :postId
    """,
  )
  suspend fun updatePostReactions(accountId: String, postId: String, reactionsJson: String)

  @Query(
    """
    UPDATE posts
    SET text = :text, mentionsJson = :mentionsJson
    WHERE accountId = :accountId AND id = :postId
    """,
  )
  suspend fun updatePostContent(accountId: String, postId: String, text: String, mentionsJson: String)

  @Query("DELETE FROM posts WHERE accountId = :accountId AND id = :postId")
  suspend fun deletePostById(accountId: String, postId: String)

  @Query("DELETE FROM posts WHERE localKey = :localKey")
  suspend fun deleteByLocalKey(localKey: String)

  @Query("DELETE FROM posts WHERE accountId = :accountId")
  suspend fun clearPostsForAccount(accountId: String)

  @Transaction
  suspend fun replaceFeed(accountId: String, feedMode: String, posts: List<PostEntity>) {
    clearFeedMode(accountId, feedMode)
    upsertPosts(posts)
  }

  // Comments
  @Query(
    """
    SELECT * FROM comments
    WHERE accountId = :accountId AND postId = :postId
    ORDER BY pendingSync DESC, createdAt ASC
    """,
  )
  fun observeComments(accountId: String, postId: String): Flow<List<CommentEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertComments(comments: List<CommentEntity>)

  @Query("DELETE FROM comments WHERE accountId = :accountId AND postId = :postId AND pendingSync = 0")
  suspend fun clearCommentsForPost(accountId: String, postId: String)

  @Query("DELETE FROM comments WHERE localKey = :localKey")
  suspend fun deleteCommentByLocalKey(localKey: String)

  @Query("DELETE FROM comments WHERE accountId = :accountId")
  suspend fun clearCommentsForAccount(accountId: String)

  @Query(
    """
    UPDATE comments
    SET liked = :liked, likeCount = :likeCount
    WHERE accountId = :accountId AND id = :commentId
    """,
  )
  suspend fun updateCommentLikeState(accountId: String, commentId: String, liked: Boolean, likeCount: Int)

  @Query(
    """
    UPDATE comments
    SET reactionsJson = :reactionsJson
    WHERE accountId = :accountId AND id = :commentId
    """,
  )
  suspend fun updateCommentReactions(accountId: String, commentId: String, reactionsJson: String)

  // Drafts
  @Query("SELECT * FROM post_drafts WHERE accountId = :accountId LIMIT 1")
  suspend fun getDraft(accountId: String): PostDraftEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun saveDraft(draft: PostDraftEntity)

  @Query("DELETE FROM post_drafts WHERE accountId = :accountId")
  suspend fun clearDraft(accountId: String)
}

@Dao
interface CommunityProjectDao {
  @Query("SELECT * FROM communities WHERE accountId = :accountId ORDER BY memberCount DESC")
  fun observeCommunities(accountId: String): Flow<List<CommunityEntity>>

  @Query("SELECT * FROM communities WHERE accountId = :accountId AND id = :communityId LIMIT 1")
  fun observeCommunity(accountId: String, communityId: String): Flow<CommunityEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCommunities(items: List<CommunityEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCommunity(item: CommunityEntity)

  @Query("DELETE FROM communities WHERE accountId = :accountId AND filterBucket = :bucket")
  suspend fun clearCommunityBucket(accountId: String, bucket: String)

  @Query("DELETE FROM communities WHERE accountId = :accountId")
  suspend fun clearCommunitiesForAccount(accountId: String)

  @Query("SELECT * FROM projects WHERE accountId = :accountId ORDER BY cachedAtMillis DESC")
  fun observeProjects(accountId: String): Flow<List<ProjectEntity>>

  @Query("SELECT * FROM projects WHERE accountId = :accountId AND id = :projectId LIMIT 1")
  fun observeProject(accountId: String, projectId: String): Flow<ProjectEntity?>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProjects(items: List<ProjectEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProject(item: ProjectEntity)

  @Query("DELETE FROM projects WHERE accountId = :accountId")
  suspend fun clearProjectsForAccount(accountId: String)
}

@Dao
interface MessagingDao {
  @Query("SELECT * FROM conversations WHERE accountId = :accountId ORDER BY lastMessageAt DESC")
  fun observeConversations(accountId: String): Flow<List<ConversationEntity>>

  @Query("SELECT COALESCE(SUM(unreadCount), 0) FROM conversations WHERE accountId = :accountId AND status = 'active'")
  fun observeTotalUnreadMessages(accountId: String): Flow<Int>

  @Query("SELECT * FROM conversations WHERE accountId = :accountId AND id = :conversationId LIMIT 1")
  fun observeConversation(accountId: String, conversationId: String): Flow<ConversationEntity?>

  @Query("SELECT * FROM conversations WHERE accountId = :accountId ORDER BY lastMessageAt DESC")
  suspend fun getConversations(accountId: String): List<ConversationEntity>

  @Query("SELECT * FROM conversations WHERE accountId = :accountId AND id = :conversationId LIMIT 1")
  suspend fun getConversation(accountId: String, conversationId: String): ConversationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConversations(items: List<ConversationEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConversation(item: ConversationEntity)

  @Query("DELETE FROM conversations WHERE accountId = :accountId AND id = :conversationId")
  suspend fun deleteConversation(accountId: String, conversationId: String)

  @Query("DELETE FROM messages WHERE accountId = :accountId AND conversationId = :conversationId")
  suspend fun deleteMessagesForConversation(accountId: String, conversationId: String)

  @Query("UPDATE conversations SET unreadCount = 0 WHERE accountId = :accountId AND id = :conversationId")
  suspend fun clearUnreadCount(accountId: String, conversationId: String)

  @Query(
    """
    UPDATE conversations
    SET lastMessageText = :lastMessageText, lastMessageAt = :lastMessageAt, lastMessagePreviewHidden = 0
    WHERE accountId = :accountId AND id = :conversationId
    """,
  )
  suspend fun touchConversationLastMessage(
    accountId: String,
    conversationId: String,
    lastMessageText: String,
    lastMessageAt: String,
  )

  @Query("DELETE FROM conversations WHERE accountId = :accountId")
  suspend fun clearConversationsForAccount(accountId: String)

  @Query(
    """
    SELECT * FROM messages
    WHERE accountId = :accountId AND conversationId = :conversationId
    ORDER BY createdAt ASC
    """,
  )
  fun observeMessages(accountId: String, conversationId: String): Flow<List<MessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessages(items: List<MessageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessage(item: MessageEntity)

  @Query("DELETE FROM messages WHERE localId = :localId")
  suspend fun deleteMessageByLocalId(localId: String)

  @Query("UPDATE messages SET deliveryStatus = :status WHERE localId = :localId")
  suspend fun updateMessageStatus(localId: String, status: String)

  @Query("UPDATE messages SET reactionsJson = :reactionsJson WHERE accountId = :accountId AND (id = :messageId OR localId = :localId)")
  suspend fun updateMessageReactions(accountId: String, messageId: String, localId: String, reactionsJson: String)

  @Query("DELETE FROM messages WHERE accountId = :accountId")
  suspend fun clearMessagesForAccount(accountId: String)

  @Query("SELECT * FROM message_requests WHERE accountId = :accountId ORDER BY createdAt DESC")
  fun observeMessageRequests(accountId: String): Flow<List<MessageRequestEntity>>

  @Query("SELECT * FROM message_requests WHERE accountId = :accountId ORDER BY createdAt DESC")
  suspend fun getMessageRequests(accountId: String): List<MessageRequestEntity>

  @Query("SELECT * FROM message_requests WHERE accountId = :accountId AND conversationId = :conversationId LIMIT 1")
  fun observeMessageRequestByConversationId(accountId: String, conversationId: String): Flow<MessageRequestEntity?>

  @Query("SELECT * FROM message_requests WHERE accountId = :accountId AND conversationId = :conversationId LIMIT 1")
  suspend fun getMessageRequestByConversationId(accountId: String, conversationId: String): MessageRequestEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMessageRequests(items: List<MessageRequestEntity>)

  @Query("DELETE FROM message_requests WHERE accountId = :accountId AND id = :requestId")
  suspend fun deleteMessageRequest(accountId: String, requestId: String)

  @Query("DELETE FROM message_requests WHERE accountId = :accountId")
  suspend fun clearMessageRequestsForAccount(accountId: String)
}

@Dao
interface NotificationDao {
  @Query("SELECT * FROM notifications WHERE accountId = :accountId ORDER BY createdAt DESC")
  fun observeNotifications(accountId: String): Flow<List<NotificationEntity>>

  @Query("SELECT COUNT(*) FROM notifications WHERE accountId = :accountId AND readAt IS NULL")
  fun observeUnreadCount(accountId: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNotifications(items: List<NotificationEntity>)

  @Query("UPDATE notifications SET readAt = :readAt WHERE accountId = :accountId AND id = :notificationId")
  suspend fun markRead(accountId: String, notificationId: String, readAt: String)

  @Query("UPDATE notifications SET readAt = :readAt WHERE accountId = :accountId AND readAt IS NULL")
  suspend fun markAllRead(accountId: String, readAt: String)

  @Query("DELETE FROM notifications WHERE accountId = :accountId AND id = :notificationId")
  suspend fun deleteNotification(accountId: String, notificationId: String)

  @Query("DELETE FROM notifications WHERE accountId = :accountId")
  suspend fun clearNotificationsForAccount(accountId: String)
}

@Dao
interface AssistantSupportDao {
  @Query("SELECT * FROM ai_conversations WHERE accountId = :accountId ORDER BY updatedAt DESC")
  fun observeAiConversations(accountId: String): Flow<List<AssistantConversationEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAiConversations(items: List<AssistantConversationEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAiConversation(item: AssistantConversationEntity)

  @Query("DELETE FROM ai_conversations WHERE accountId = :accountId AND id = :conversationId")
  suspend fun deleteAiConversation(accountId: String, conversationId: String)

  @Query("DELETE FROM ai_conversations WHERE accountId = :accountId")
  suspend fun clearAiConversationsForAccount(accountId: String)

  @Query(
    """
    SELECT * FROM ai_messages
    WHERE accountId = :accountId AND conversationId = :conversationId
    ORDER BY createdAt ASC
    """,
  )
  fun observeAiMessages(accountId: String, conversationId: String): Flow<List<AssistantMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAiMessages(items: List<AssistantMessageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAiMessage(item: AssistantMessageEntity)

  @Query("UPDATE ai_messages SET feedback = :feedback WHERE accountId = :accountId AND id = :messageId")
  suspend fun updateAiMessageFeedback(accountId: String, messageId: String, feedback: String?)

  @Query("DELETE FROM ai_messages WHERE localKey = :localKey")
  suspend fun deleteAiMessageByLocalKey(localKey: String)

  @Query("DELETE FROM ai_messages WHERE accountId = :accountId AND conversationId = :conversationId")
  suspend fun clearAiMessagesForConversation(accountId: String, conversationId: String)

  @Query("DELETE FROM ai_messages WHERE accountId = :accountId")
  suspend fun clearAiMessagesForAccount(accountId: String)

  @Query("SELECT * FROM support_contributions WHERE accountId = :accountId ORDER BY createdAt DESC")
  fun observeContributions(accountId: String): Flow<List<SupportContributionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContributions(items: List<SupportContributionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertContribution(item: SupportContributionEntity)

  @Query("DELETE FROM support_contributions WHERE accountId = :accountId")
  suspend fun clearContributionsForAccount(accountId: String)
}

@Dao
interface CatalogueAndSyncDao {
  @Query("SELECT * FROM catalogues WHERE `key` = :key LIMIT 1")
  fun observeCatalogue(key: String): Flow<CatalogueEntity?>

  @Query("SELECT * FROM catalogues WHERE `key` = :key LIMIT 1")
  suspend fun getCatalogue(key: String): CatalogueEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCatalogue(entity: CatalogueEntity)

  @Query("SELECT * FROM search_history WHERE accountId = :accountId ORDER BY searchedAtMillis DESC LIMIT 12")
  fun observeSearchHistory(accountId: String): Flow<List<SearchHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSearchHistory(item: SearchHistoryEntity)

  @Query("DELETE FROM search_history WHERE accountId = :accountId")
  suspend fun clearSearchHistory(accountId: String)

  @Query("SELECT * FROM pending_operations WHERE accountId = :accountId ORDER BY createdAtMillis ASC")
  fun observePendingOperations(accountId: String): Flow<List<PendingOperationEntity>>

  @Query("SELECT COUNT(*) FROM pending_operations WHERE accountId = :accountId")
  fun observePendingCount(accountId: String): Flow<Int>

  @Query(
    """
    SELECT * FROM pending_operations
    WHERE accountId = :accountId AND status = 'PENDING'
    ORDER BY createdAtMillis ASC
    """,
  )
  suspend fun getPendingOperations(accountId: String): List<PendingOperationEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPendingOperation(op: PendingOperationEntity)

  @Query("UPDATE pending_operations SET status = :status, attempts = :attempts, lastError = :lastError WHERE operationId = :operationId")
  suspend fun updatePendingOperation(operationId: String, status: String, attempts: Int, lastError: String?)

  @Query("DELETE FROM pending_operations WHERE operationId = :operationId")
  suspend fun deletePendingOperation(operationId: String)

  @Query("DELETE FROM pending_operations WHERE accountId = :accountId")
  suspend fun clearPendingOperationsForAccount(accountId: String)

  @Query("SELECT * FROM sync_state WHERE `key` = :key LIMIT 1")
  suspend fun getSyncState(key: String): SyncStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSyncState(state: SyncStateEntity)

  @Query("DELETE FROM sync_state")
  suspend fun clearSyncState()
}
