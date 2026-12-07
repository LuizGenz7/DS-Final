package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    WorkspaceProjectEntity::class,
    WorkspaceFileEntity::class,
    WorkspaceRunLogEntity::class,
    WorkspaceBuildArtifactEntity::class,
    CloudProviderConfigEntity::class,
    IdeApiRequestEntity::class,
    IdeCodeSnippetEntity::class,
    IdeSshProfileEntity::class,
    DriveBackupRecordEntity::class,
    DriveSyncBindingEntity::class,
    DriveSyncFileStateEntity::class,
  ],
  version = 9,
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
  abstract fun workspaceDao(): WorkspaceDao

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
    // Note: Static public `catalogues` table and local `workspace_*` projects are retained safely.
  }

  companion object {
    val MIGRATION_5_6 = object : Migration(5, 6) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN environmentType TEXT NOT NULL DEFAULT 'auto'")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN packageManager TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN cloudRunnerUrl TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN lastPreviewMode TEXT")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS workspace_build_artifacts (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            targetPlatform TEXT NOT NULL,
            buildCommand TEXT NOT NULL,
            status TEXT NOT NULL,
            artifactFileName TEXT,
            artifactLocalPath TEXT,
            artifactSizeBytes INTEGER NOT NULL DEFAULT 0,
            sha256 TEXT,
            logs TEXT NOT NULL DEFAULT '',
            createdAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_workspace_build_artifacts_accountId_projectId_createdAtMillis
          ON workspace_build_artifacts (accountId, projectId, createdAtMillis)
          """.trimIndent(),
        )
      }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN cloudProvider TEXT NOT NULL DEFAULT 'auto'")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN buildProvider TEXT NOT NULL DEFAULT 'github_actions'")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN sandboxId TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN sandboxStatus TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN sandboxWorkingDir TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN runtimeImage TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN installedSdksJson TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN previewAccessUrl TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN previewPort INTEGER")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN lastSyncedAtMillis INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN autoShutdownMinutes INTEGER NOT NULL DEFAULT 30")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN githubRepoFullName TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN githubBranch TEXT")
        db.execSQL("ALTER TABLE workspace_projects ADD COLUMN githubWorkflowId TEXT")

        db.execSQL("ALTER TABLE workspace_build_artifacts ADD COLUMN provider TEXT NOT NULL DEFAULT 'cloud_runner'")
        db.execSQL("ALTER TABLE workspace_build_artifacts ADD COLUMN workflowRunId TEXT")
        db.execSQL("ALTER TABLE workspace_build_artifacts ADD COLUMN workflowName TEXT")
        db.execSQL("ALTER TABLE workspace_build_artifacts ADD COLUMN repositoryFullName TEXT")
        db.execSQL("ALTER TABLE workspace_build_artifacts ADD COLUMN branchName TEXT")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS cloud_provider_configs (
            providerId TEXT NOT NULL PRIMARY KEY,
            authMode TEXT NOT NULL DEFAULT 'direct_byok',
            apiBaseUrl TEXT NOT NULL DEFAULT '',
            connected INTEGER NOT NULL DEFAULT 0,
            accountLabel TEXT,
            healthStatus TEXT NOT NULL DEFAULT 'Disconnected',
            usageSummaryJson TEXT,
            runtimeAvailabilityJson TEXT,
            lastCheckedAtMillis INTEGER NOT NULL DEFAULT 0,
            lastError TEXT
          )
          """.trimIndent(),
        )
      }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE comments ADD COLUMN attachmentsJson TEXT NOT NULL DEFAULT '[]'")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS ide_api_requests (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            name TEXT NOT NULL,
            method TEXT NOT NULL DEFAULT 'GET',
            url TEXT NOT NULL,
            headersJson TEXT NOT NULL DEFAULT '{}',
            authType TEXT NOT NULL DEFAULT 'none',
            body TEXT NOT NULL DEFAULT '',
            updatedAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_ide_api_requests_accountId_projectId_updatedAtMillis
          ON ide_api_requests (accountId, projectId, updatedAtMillis)
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS ide_code_snippets (
            id TEXT NOT NULL PRIMARY KEY,
            accountId TEXT NOT NULL,
            title TEXT NOT NULL,
            languageId TEXT NOT NULL,
            category TEXT NOT NULL DEFAULT 'General',
            description TEXT NOT NULL DEFAULT '',
            code TEXT NOT NULL,
            isBuiltIn INTEGER NOT NULL DEFAULT 0,
            updatedAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_ide_code_snippets_accountId_languageId_updatedAtMillis
          ON ide_code_snippets (accountId, languageId, updatedAtMillis)
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS ide_ssh_profiles (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            name TEXT NOT NULL,
            host TEXT NOT NULL,
            port INTEGER NOT NULL DEFAULT 22,
            username TEXT NOT NULL,
            authMethod TEXT NOT NULL DEFAULT 'key',
            remoteDeployPath TEXT NOT NULL DEFAULT '/var/www/app',
            lastStatusNote TEXT,
            updatedAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_ide_ssh_profiles_accountId_projectId_updatedAtMillis
          ON ide_ssh_profiles (accountId, projectId, updatedAtMillis)
          """.trimIndent(),
        )
      }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS drive_backups (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            projectName TEXT NOT NULL,
            backupName TEXT NOT NULL,
            driveFileId TEXT NOT NULL,
            driveFolderId TEXT,
            driveFolderName TEXT,
            webViewLink TEXT,
            fileCount INTEGER NOT NULL DEFAULT 0,
            totalBytes INTEGER NOT NULL DEFAULT 0,
            excludedSecretCount INTEGER NOT NULL DEFAULT 0,
            triggerType TEXT NOT NULL DEFAULT 'manual',
            status TEXT NOT NULL DEFAULT 'SUCCESS',
            createdAtIso TEXT NOT NULL DEFAULT '',
            createdAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_drive_backups_accountId_projectId_createdAtMillis
          ON drive_backups (accountId, projectId, createdAtMillis)
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS drive_sync_bindings (
            projectId TEXT NOT NULL PRIMARY KEY,
            accountId TEXT NOT NULL,
            driveFolderId TEXT NOT NULL,
            driveFolderName TEXT NOT NULL,
            selectedFoldersJson TEXT NOT NULL DEFAULT '[]',
            lastSyncedAtMillis INTEGER NOT NULL DEFAULT 0,
            lastSyncStatus TEXT NOT NULL DEFAULT 'Idle'
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_drive_sync_bindings_accountId
          ON drive_sync_bindings (accountId)
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS drive_sync_file_states (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            localPath TEXT NOT NULL,
            driveFileId TEXT NOT NULL,
            lastSyncedContentHash TEXT NOT NULL,
            lastSyncedRemoteModified TEXT,
            lastSyncedLocalUpdatedAtMillis INTEGER NOT NULL DEFAULT 0,
            lastSyncedAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE INDEX IF NOT EXISTS index_drive_sync_file_states_projectId
          ON drive_sync_file_states (projectId)
          """.trimIndent(),
        )
      }
    }

    fun build(context: Context): DevSphereDatabase =
      Room.databaseBuilder(
        context.applicationContext,
        DevSphereDatabase::class.java,
        "devsphere.db",
      )
        .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
  }
}
