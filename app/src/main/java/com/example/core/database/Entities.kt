package com.example.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RelationshipStatus {
  SELF,
  NOT_FOLLOWING,
  FOLLOWING,
  REQUEST_PENDING,
  FOLLOWED_BY,
  MUTUAL,
  BLOCKED_BY_ME,
  BLOCKED_BY_THEM,
  PRIVATE_REQUIRES_APPROVAL,
  UNAVAILABLE,
}

enum class ProjectMembershipStatus {
  OWNER,
  ADMIN,
  CONTRIBUTOR,
  VIEWER,
  APPLICATION_PENDING,
  APPLICATION_DECLINED,
  INVITED,
  NOT_MEMBER,
  COLLABORATION_CLOSED,
  PROJECT_PRIVATE_OR_UNAVAILABLE;

  fun isMember(): Boolean =
    this == OWNER || this == ADMIN || this == CONTRIBUTOR || this == VIEWER

  fun isAdminOrOwner(): Boolean = this == OWNER || this == ADMIN
}

@Entity(tableName = "profiles")
data class ProfileEntity(
  @PrimaryKey val id: String,
  val username: String,
  val displayName: String,
  val avatarUrl: String? = null,
  val coverUrl: String? = null,
  val bio: String? = null,
  val publicLocation: String? = null,
  val specializationsJson: String = "[]",
  val technologiesJson: String = "[]",
  val interestsJson: String = "[]",
  val experienceLevel: String? = null,
  val supporterBadge: Boolean = false,
  val verified: Boolean = false,
  val roleBadge: String? = null,
  val linksJson: String? = null,
  val followersCount: Int = 0,
  val followingCount: Int = 0,
  val projectsCount: Int = 0,
  val postsCount: Int = 0,
  val privateAccount: Boolean = false,
  val privacyJson: String? = null,
  val unavailable: Boolean = false,
  val cachedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Viewer-specific relationship cache keyed strictly by (viewerAccountId, profileUserId)
 * so account switches never leak follow/block state from a previous account.
 */
@Entity(
  tableName = "relationships",
  primaryKeys = ["viewerAccountId", "profileUserId"],
)
data class RelationshipEntity(
  val viewerAccountId: String,
  val profileUserId: String,
  val following: Boolean = false,
  val followedBy: Boolean = false,
  val followRequestPending: Boolean = false,
  val privateAccount: Boolean = false,
  val blockedByMe: Boolean = false,
  val blockedByThem: Boolean = false,
  val canMessage: Boolean = true,
  val statusName: String = RelationshipStatus.NOT_FOLLOWING.name,
  val updatedAtIso: String? = null,
  val cachedAtMillis: Long = System.currentTimeMillis(),
) {
  val status: RelationshipStatus
    get() = runCatching { RelationshipStatus.valueOf(statusName) }.getOrDefault(RelationshipStatus.NOT_FOLLOWING)
}

@Entity(
  tableName = "posts",
  indices = [
    Index(value = ["accountId", "feedMode", "orderIndex"]),
    Index(value = ["accountId", "authorUsername"]),
    Index(value = ["accountId", "communityId"]),
  ],
)
data class PostEntity(
  @PrimaryKey val localKey: String, // "$accountId::$feedMode::$id"
  val id: String,
  val accountId: String,
  val feedMode: String, // personalized|following|latest|community|profile|bookmarks
  val authorId: String,
  val authorUsername: String,
  val authorDisplayName: String,
  val authorAvatarUrl: String?,
  val authorVerified: Boolean = false,
  val authorRoleBadge: String? = null,
  val authorSupporterBadge: Boolean = false,
  val authorFollowing: Boolean = false,
  val text: String,
  val imagesJson: String = "[]",
  val hashtagsJson: String = "[]",
  val mentionsJson: String = "[]",
  val visibility: String = "public",
  val communityId: String? = null,
  val communityName: String? = null,
  val likeCount: Int = 0,
  val commentCount: Int = 0,
  val repostCount: Int = 0,
  val liked: Boolean = false,
  val bookmarked: Boolean = false,
  val reposted: Boolean = false,
  val reactionsJson: String = "[]",
  val createdAt: String = "",
  val orderIndex: Int = 0,
  val pendingSync: Boolean = false,
  val syncFailed: Boolean = false,
  val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "comments",
  indices = [Index(value = ["accountId", "postId"])],
)
data class CommentEntity(
  @PrimaryKey val localKey: String, // "$accountId::$id"
  val id: String,
  val accountId: String,
  val postId: String,
  val parentCommentId: String? = null,
  val authorId: String,
  val authorUsername: String,
  val authorDisplayName: String,
  val authorAvatarUrl: String?,
  val text: String,
  val likeCount: Int = 0,
  val replyCount: Int = 0,
  val liked: Boolean = false,
  val attachmentsJson: String = "[]",
  val reactionsJson: String = "[]",
  val repliesJson: String = "[]",
  val createdAt: String = "",
  val pendingSync: Boolean = false,
)

@Entity(
  tableName = "communities",
  indices = [Index(value = ["accountId"])],
)
data class CommunityEntity(
  @PrimaryKey val localKey: String, // "$accountId::$id"
  val id: String,
  val accountId: String,
  val name: String,
  val slug: String,
  val description: String,
  val categoryId: String,
  val categoryLabel: String? = null,
  val visibility: String = "public",
  val coverUrl: String? = null,
  val imageUrl: String? = null,
  val memberCount: Int = 0,
  val postCount: Int = 0,
  val rulesJson: String = "[]",
  val tagsJson: String = "[]",
  val membershipStatus: String = "not_member",
  val viewerRole: String? = null,
  val filterBucket: String = "discover", // discover|recommended|popular|new|joined
  val recentActivityAt: String? = null,
  val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "projects",
  indices = [Index(value = ["accountId"])],
)
data class ProjectEntity(
  @PrimaryKey val localKey: String, // "$accountId::$id"
  val id: String,
  val accountId: String,
  val title: String,
  val summary: String,
  val description: String,
  val categoryId: String,
  val categoryLabel: String? = null,
  val visibility: String = "public",
  val status: String = "in_development",
  val technologiesJson: String = "[]",
  val coverUrl: String? = null,
  val logoUrl: String? = null,
  val repositoryUrl: String? = null,
  val demoUrl: String? = null,
  val documentationUrl: String? = null,
  val ownerId: String = "",
  val ownerUsername: String = "",
  val ownerDisplayName: String = "",
  val ownerAvatarUrl: String? = null,
  val collaborationEnabled: Boolean = true,
  val applicationsOpen: Boolean = true,
  val requiredRolesJson: String = "[]",
  val contributorCount: Int = 0,
  val capacity: Int? = null,
  val followerCount: Int = 0,
  val following: Boolean = false,
  val viewerMembershipState: String = ProjectMembershipStatus.NOT_MEMBER.name,
  val viewerRole: String? = null,
  val viewerApplicationId: String? = null,
  val viewerInvitationId: String? = null,
  val resourcesJson: String = "[]",
  val createdAt: String? = null,
  val cachedAtMillis: Long = System.currentTimeMillis(),
) {
  val membershipStatus: ProjectMembershipStatus
    get() = runCatching { ProjectMembershipStatus.valueOf(viewerMembershipState) }
      .getOrDefault(ProjectMembershipStatus.NOT_MEMBER)
}

@Entity(
  tableName = "conversations",
  indices = [Index(value = ["accountId", "lastMessageAt"])],
)
data class ConversationEntity(
  @PrimaryKey val localKey: String, // "$accountId::$id"
  val id: String,
  val accountId: String,
  val status: String = "active",
  val peerId: String = "",
  val peerUsername: String = "",
  val peerDisplayName: String = "",
  val peerAvatarUrl: String? = null,
  val peerOnline: Boolean = false,
  val lastMessageText: String? = null,
  val lastMessagePreviewHidden: Boolean = false,
  val lastMessageAt: String = "",
  val unreadCount: Int = 0,
  val cachedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "messages",
  indices = [Index(value = ["accountId", "conversationId", "createdAt"])],
)
data class MessageEntity(
  @PrimaryKey val localId: String, // "$accountId::$clientOrServerId"
  val id: String,
  val accountId: String,
  val conversationId: String,
  val senderId: String,
  val text: String,
  val attachmentsJson: String = "[]",
  val replyToMessageId: String? = null,
  val replyToSenderName: String? = null,
  val replyToText: String? = null,
  val clientMessageId: String? = null,
  val deliveryStatus: String = "sent", // sending|sent|read|failed
  val readByRecipient: Boolean = false,
  val reactionsJson: String = "[]",
  val createdAt: String = "",
)

@Entity(
  tableName = "message_requests",
  indices = [Index(value = ["accountId"])],
)
data class MessageRequestEntity(
  @PrimaryKey val localKey: String,
  val id: String,
  val accountId: String,
  val conversationId: String? = null,
  val senderId: String,
  val senderUsername: String,
  val senderDisplayName: String,
  val senderAvatarUrl: String? = null,
  val previewText: String? = null,
  val status: String = "pending",
  val createdAt: String = "",
)

@Entity(
  tableName = "notifications",
  indices = [Index(value = ["accountId", "createdAt"])],
)
data class NotificationEntity(
  @PrimaryKey val localKey: String,
  val id: String,
  val accountId: String,
  val type: String,
  val title: String,
  val body: String,
  val actorId: String? = null,
  val actorUsername: String? = null,
  val actorAvatarUrl: String? = null,
  val targetType: String? = null,
  val targetId: String? = null,
  val readAt: String? = null,
  val createdAt: String = "",
)

@Entity(
  tableName = "ai_conversations",
  indices = [Index(value = ["accountId", "updatedAt"])],
)
data class AssistantConversationEntity(
  @PrimaryKey val localKey: String,
  val id: String,
  val accountId: String,
  val title: String,
  val messageCount: Int = 0,
  val lastMessagePreview: String? = null,
  val updatedAt: String = "",
)

@Entity(
  tableName = "ai_messages",
  indices = [Index(value = ["accountId", "conversationId", "createdAt"])],
)
data class AssistantMessageEntity(
  @PrimaryKey val localKey: String,
  val id: String,
  val accountId: String,
  val conversationId: String,
  val role: String, // user|assistant
  val content: String,
  val feedback: String? = null,
  val createdAt: String = "",
)

@Entity(
  tableName = "support_contributions",
  indices = [Index(value = ["accountId", "createdAt"])],
)
data class SupportContributionEntity(
  @PrimaryKey val localKey: String,
  val id: String,
  val accountId: String,
  val status: String,
  val amountMinor: Long,
  val currency: String = "ZMW",
  val displayAmount: String? = null,
  val payerPhoneNumber: String? = null,
  val recipientPhoneNumber: String? = null,
  val anonymous: Boolean = false,
  val displaySupporterBadge: Boolean = false,
  val providerReference: String? = null,
  val receiptUrl: String? = null,
  val instructionsText: String? = null,
  val phonePrompt: String? = null,
  val checkoutUrl: String? = null,
  val createdAt: String = "",
)

@Entity(tableName = "catalogues")
data class CatalogueEntity(
  @PrimaryKey val key: String, // specializations|technologies|interests|experience|project_categories|contributor_roles
  val payloadJson: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "search_history",
  indices = [Index(value = ["accountId", "searchedAtMillis"])],
)
data class SearchHistoryEntity(
  @PrimaryKey val localKey: String,
  val accountId: String,
  val query: String,
  val searchedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "post_drafts")
data class PostDraftEntity(
  @PrimaryKey val accountId: String,
  val text: String,
  val visibility: String = "public",
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "pending_operations",
  indices = [Index(value = ["accountId", "createdAtMillis"])],
)
data class PendingOperationEntity(
  @PrimaryKey val operationId: String,
  val accountId: String,
  val operationType: String, // CREATE_POST|CREATE_COMMENT|SEND_MESSAGE|TOGGLE_LIKE|TOGGLE_BOOKMARK|TOGGLE_REPOST|TOGGLE_FOLLOW
  val targetId: String,
  val payloadJson: String,
  val status: String = "PENDING", // PENDING|IN_FLIGHT|FAILED
  val attempts: Int = 0,
  val lastError: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
  @PrimaryKey val key: String,
  val nextCursor: String? = null,
  val hasMore: Boolean = false,
  val lastSyncedAtMillis: Long = 0L,
)

@Entity(
  tableName = "workspace_projects",
  indices = [
    Index(value = ["accountId", "updatedAtMillis"]),
    Index(value = ["linkedRemoteProjectId"]),
  ],
)
data class WorkspaceProjectEntity(
  @PrimaryKey val id: String,
  val accountId: String,
  val linkedRemoteProjectId: String? = null,
  val name: String,
  val description: String = "",
  val primaryLanguageId: String = "html",
  val detectedFramework: String? = null,
  val activeFileId: String? = null,
  val environmentType: String = "auto",
  val packageManager: String? = null,
  val cloudRunnerUrl: String? = null,
  val lastPreviewMode: String? = null,
  val cloudProvider: String = "auto", // auto | daytona | e2b | custom_runner
  val buildProvider: String = "github_actions", // github_actions | cloud_runner
  val sandboxId: String? = null,
  val sandboxStatus: String? = null, // running | stopped | paused | expired | error
  val sandboxWorkingDir: String? = null,
  val runtimeImage: String? = null,
  val installedSdksJson: String? = null,
  val previewAccessUrl: String? = null,
  val previewPort: Int? = null,
  val lastSyncedAtMillis: Long = 0L,
  val autoShutdownMinutes: Int = 30,
  val githubRepoFullName: String? = null,
  val githubBranch: String? = null,
  val githubWorkflowId: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "workspace_files",
  indices = [
    Index(value = ["accountId", "projectId"]),
    Index(value = ["projectId", "path"], unique = true),
  ],
)
data class WorkspaceFileEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val path: String,
  val name: String,
  val parentPath: String = "",
  val isDirectory: Boolean = false,
  val languageId: String = "plaintext",
  val content: String = "",
  val savedContent: String = "",
  val cursorPosition: Int = 0,
  val isOpenTab: Boolean = false,
  val tabOrder: Int = 0,
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  val isDirty: Boolean
    get() = !isDirectory && content != savedContent
}

@Entity(
  tableName = "workspace_run_logs",
  indices = [Index(value = ["accountId", "projectId", "createdAtMillis"])],
)
data class WorkspaceRunLogEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val command: String,
  val languageId: String,
  val executionMode: String,
  val stdout: String = "",
  val stderr: String = "",
  val exitCode: Int = 0,
  val durationMs: Long = 0L,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "workspace_build_artifacts",
  indices = [Index(value = ["accountId", "projectId", "createdAtMillis"])],
)
data class WorkspaceBuildArtifactEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val targetPlatform: String,
  val buildCommand: String,
  val status: String, // RUNNING | SUCCESS | FAILED | CANCELLED
  val artifactFileName: String? = null,
  val artifactLocalPath: String? = null,
  val artifactSizeBytes: Long = 0L,
  val sha256: String? = null,
  val logs: String = "",
  val provider: String = "cloud_runner", // github_actions | daytona | e2b | custom_runner
  val workflowRunId: String? = null,
  val workflowName: String? = null,
  val repositoryFullName: String? = null,
  val branchName: String? = null,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cloud_provider_configs")
data class CloudProviderConfigEntity(
  @PrimaryKey val providerId: String, // daytona | e2b | github_actions | custom_runner
  val authMode: String = "direct_byok", // backend_proxy | direct_byok
  val apiBaseUrl: String = "",
  val connected: Boolean = false,
  val accountLabel: String? = null,
  val healthStatus: String = "Disconnected",
  val usageSummaryJson: String? = null,
  val runtimeAvailabilityJson: String? = null,
  val lastCheckedAtMillis: Long = 0L,
  val lastError: String? = null,
)

@Entity(
  tableName = "ide_api_requests",
  indices = [Index(value = ["accountId", "projectId", "updatedAtMillis"])],
)
data class IdeApiRequestEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val name: String,
  val method: String = "GET",
  val url: String,
  val headersJson: String = "{}",
  val authType: String = "none", // none | bearer | api_key | basic (secrets live ONLY in CloudCredentialsVault)
  val body: String = "",
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "ide_code_snippets",
  indices = [Index(value = ["accountId", "languageId", "updatedAtMillis"])],
)
data class IdeCodeSnippetEntity(
  @PrimaryKey val id: String,
  val accountId: String,
  val title: String,
  val languageId: String,
  val category: String = "General",
  val description: String = "",
  val code: String,
  val isBuiltIn: Boolean = false,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "ide_ssh_profiles",
  indices = [Index(value = ["accountId", "projectId", "updatedAtMillis"])],
)
data class IdeSshProfileEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val name: String,
  val host: String,
  val port: Int = 22,
  val username: String,
  val authMethod: String = "key", // key | password | agent_via_sandbox (secrets live ONLY in CloudCredentialsVault)
  val remoteDeployPath: String = "/var/www/app",
  val lastStatusNote: String? = null,
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "drive_backups",
  indices = [Index(value = ["accountId", "projectId", "createdAtMillis"])],
)
data class DriveBackupRecordEntity(
  @PrimaryKey val id: String,
  val projectId: String,
  val accountId: String,
  val projectName: String,
  val backupName: String,
  val driveFileId: String,
  val driveFolderId: String? = null,
  val driveFolderName: String? = null,
  val webViewLink: String? = null,
  val fileCount: Int = 0,
  val totalBytes: Long = 0L,
  val excludedSecretCount: Int = 0,
  val triggerType: String = "manual", // manual | scheduled
  val status: String = "SUCCESS",
  val createdAtIso: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "drive_sync_bindings",
  indices = [Index(value = ["accountId"])],
)
data class DriveSyncBindingEntity(
  @PrimaryKey val projectId: String,
  val accountId: String,
  val driveFolderId: String,
  val driveFolderName: String,
  val selectedFoldersJson: String = "[]",
  val lastSyncedAtMillis: Long = 0L,
  val lastSyncStatus: String = "Idle",
)

@Entity(
  tableName = "drive_sync_file_states",
  indices = [Index(value = ["projectId"])],
)
data class DriveSyncFileStateEntity(
  @PrimaryKey val id: String, // "$projectId::$localPath"
  val projectId: String,
  val accountId: String,
  val localPath: String,
  val driveFileId: String,
  val lastSyncedContentHash: String,
  val lastSyncedRemoteModified: String? = null,
  val lastSyncedLocalUpdatedAtMillis: Long = 0L,
  val lastSyncedAtMillis: Long = System.currentTimeMillis(),
)




