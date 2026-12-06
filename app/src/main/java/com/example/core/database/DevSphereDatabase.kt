package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    ProfileEntity::class,
    RelationshipEntity::class,
    PostEntity::class,
    CommentEntity::class,
    CommunityEntity::class,
    ProjectEntity::class,
    ConversationEntity::class,
    MessageEntity::class,
    MessageRequestEntity::class,
    NotificationEntity::class,
    AssistantConversationEntity::class,
    AssistantMessageEntity::class,
    SupportContributionEntity::class,
    CatalogueEntity::class,
    SearchHistoryEntity::class,
    PostDraftEntity::class,
    PendingOperationEntity::class,
    SyncStateEntity::class,
  ],
  version = 4,
  exportSchema = false,
)
abstract class DevSphereDatabase : RoomDatabase() {
  abstract fun profileDao(): ProfileDao
  abstract fun postDao(): PostDao
  abstract fun communityProjectDao(): CommunityProjectDao
  abstract fun messagingDao(): MessagingDao
  abstract fun notificationDao(): NotificationDao
  abstract fun assistantSupportDao(): AssistantSupportDao
  abstract fun catalogueAndSyncDao(): CatalogueAndSyncDao

  suspend fun clearAccountScopedData(accountId: String) {
    profileDao().clearRelationshipsForAccount(accountId)
    profileDao().clearProfiles()
    postDao().clearPostsForAccount(accountId)
    postDao().clearCommentsForAccount(accountId)
    postDao().clearDraft(accountId)
    communityProjectDao().clearCommunitiesForAccount(accountId)
    communityProjectDao().clearProjectsForAccount(accountId)
    messagingDao().clearConversationsForAccount(accountId)
    messagingDao().clearMessagesForAccount(accountId)
    messagingDao().clearMessageRequestsForAccount(accountId)
    notificationDao().clearNotificationsForAccount(accountId)
    assistantSupportDao().clearAiConversationsForAccount(accountId)
    assistantSupportDao().clearAiMessagesForAccount(accountId)
    assistantSupportDao().clearContributionsForAccount(accountId)
    catalogueAndSyncDao().clearSearchHistory(accountId)
    catalogueAndSyncDao().clearPendingOperationsForAccount(accountId)
    catalogueAndSyncDao().clearSyncState()
    // Note: Static public `catalogues` table intentionally retained across logout
  }

  companion object {
    fun build(context: Context): DevSphereDatabase =
      Room.databaseBuilder(
        context.applicationContext,
        DevSphereDatabase::class.java,
        "devsphere.db",
      )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
  }
}
