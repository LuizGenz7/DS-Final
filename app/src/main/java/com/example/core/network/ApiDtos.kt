package com.example.core.network

import com.squareup.moshi.JsonClass

// ==================== ENVELOPES ====================

@JsonClass(generateAdapter = true)
data class PaginationDto(
  val nextCursor: String? = null,
  val hasMore: Boolean = false,
  val limit: Int = 20,
)

@JsonClass(generateAdapter = true)
data class MetaDto(
  val requestId: String? = null,
  val timestamp: String? = null,
  val pagination: PaginationDto? = null,
)

@JsonClass(generateAdapter = true)
data class ApiSuccessEnvelope<T>(
  val success: Boolean = true,
  val data: T? = null,
  val meta: MetaDto? = null,
)

@JsonClass(generateAdapter = true)
data class ApiErrorDetailDto(
  val field: String? = null,
  val code: String? = null,
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class ApiErrorBodyDto(
  val code: String? = null,
  val message: String? = null,
  val retryable: Boolean = false,
  val details: List<ApiErrorDetailDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ApiErrorEnvelope(
  val success: Boolean = false,
  val error: ApiErrorBodyDto? = null,
  val meta: MetaDto? = null,
)

// ==================== SYSTEM & CATALOGUES ====================

@JsonClass(generateAdapter = true)
data class HealthDto(
  val status: String = "ok",
  val service: String? = null,
  val version: String? = null,
)

@JsonClass(generateAdapter = true)
data class FeatureFlagsDto(
  val messaging: Boolean = true,
  val push: Boolean = true,
  val projects: Boolean = true,
  val aiAssistant: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class AppConfigDto(
  val latestVersionName: String = "",
  val latestVersionCode: Int = 0,
  val minimumSupportedVersionCode: Int = 0,
  val forceUpdate: Boolean = false,
  val updateAvailable: Boolean = false,
  val downloadUrl: String = "",
  val releaseNotes: String = "",
  val apkSha256: String = "",
  val apkSizeBytes: Long = 0L,
  val publishedAt: String? = null,
  val updateMessage: String? = null,
  val minimumAppVersion: String? = null,
  val latestAppVersion: String? = null,
  val maintenanceMode: Boolean = false,
  val supportEmail: String? = null,
  val features: FeatureFlagsDto? = null,
  val legalVersion: String? = null,
)

@JsonClass(generateAdapter = true)
data class AppBootstrapDto(
  val serverTime: String? = null,
  val catalogueVersion: String? = null,
  val unreadNotificationCount: Int = 0,
  val unreadMessageCount: Int = 0,
  val onboardingRequired: Boolean = false,
  val featureFlags: Map<String, Boolean> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class CatalogItemDto(
  val id: String = "",
  val label: String = "",
  val category: String? = null,
  val compatibleSpecializationIds: List<String> = emptyList(),
  val specializationIds: List<String> = emptyList(),
  val description: String? = null,
  val active: Boolean = true,
  val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CatalogListWrapperDto(
  val items: List<CatalogItemDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class LegalDocumentDto(
  val id: String = "",
  val title: String = "",
  val version: String? = null,
  val summary: String? = null,
  val content: String = "",
  val updatedAt: String? = null,
)

// ==================== AUTH ====================

@JsonClass(generateAdapter = true)
data class RegisterRequestDto(
  val firebaseUid: String,
  val displayName: String,
  val username: String,
  val email: String,
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
  val id: String = "",
  val firebaseUid: String? = null,
  val username: String = "",
  val displayName: String = "",
  val email: String = "",
  val avatarUrl: String? = null,
  val emailVerified: Boolean = false,
  val accountStatus: String = "active",
  val onboardingRequired: Boolean = false,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class RegisterResponseDto(
  val userId: String = "",
  val firebaseUid: String? = null,
  val email: String = "",
  val username: String = "",
  val emailVerificationRequired: Boolean = true,
  val verificationSent: Boolean = true,
  val user: AuthUserDto? = null,
)

@JsonClass(generateAdapter = true)
data class LoginDeviceDto(
  val deviceId: String,
  val platform: String = "android",
  val appVersion: String,
)

@JsonClass(generateAdapter = true)
data class LoginRequestDto(
  val firebaseUid: String,
  val email: String,
  val device: LoginDeviceDto? = null,
)

@JsonClass(generateAdapter = true)
data class LoginResponseDto(
  val user: AuthUserDto = AuthUserDto(),
)

@JsonClass(generateAdapter = true)
data class LogoutRequestDto(
  val deviceId: String? = null,
)

@JsonClass(generateAdapter = true)
data class MeResponseDto(
  val user: AuthUserDto = AuthUserDto(),
)

@JsonClass(generateAdapter = true)
data class SessionInfoDto(
  val id: String = "",
  val deviceName: String = "Android device",
  val platform: String = "android",
  val lastSeenAt: String? = null,
  val current: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class SessionsResponseDto(
  val sessions: List<SessionInfoDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GenericStatusResponseDto(
  val ok: Boolean = true,
  val loggedOut: Boolean? = null,
  val revoked: Boolean? = null,
  val revokedSessions: Int? = null,
  val sent: Boolean? = null,
  val verified: Boolean? = null,
  val accepted: Boolean? = null,
  val passwordUpdated: Boolean? = null,
  val updated: Boolean? = null,
  val deleted: Boolean? = null,
  val recorded: Boolean? = null,
  val reset: Boolean? = null,
  val read: Boolean? = null,
  val updatedCount: Int? = null,
  val unregistered: Boolean? = null,
  val message: String? = null,
  val status: String? = null,
  val expiresAt: String? = null,
)

// ==================== ONBOARDING ====================

@JsonClass(generateAdapter = true)
data class OnboardingAnswersDto(
  val specializationIds: List<String> = emptyList(),
  val technologyIds: List<String> = emptyList(),
  val customTechnologies: List<String> = emptyList(),
  val experienceLevel: String? = null,
  val interestIds: List<String> = emptyList(),
  val goalIds: List<String> = emptyList(),
  val bio: String? = null,
  val countryCode: String? = null,
  val city: String? = null,
  val githubUrl: String? = null,
  val portfolioUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class OnboardingStateDto(
  val completed: Boolean = false,
  val currentStep: String = "specializations",
  val answers: OnboardingAnswersDto = OnboardingAnswersDto(),
  val availableSteps: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SpecializationsRequestDto(val specializationIds: List<String>)

@JsonClass(generateAdapter = true)
data class TechnologiesRequestDto(
  val technologyIds: List<String>,
  val customTechnologies: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ExperienceRequestDto(val experienceLevel: String)

@JsonClass(generateAdapter = true)
data class InterestsRequestDto(val interestIds: List<String>)

@JsonClass(generateAdapter = true)
data class GoalsRequestDto(val goalIds: List<String>)

@JsonClass(generateAdapter = true)
data class IdentityRequestDto(
  val bio: String? = null,
  val countryCode: String? = null,
  val city: String? = null,
  val githubUrl: String? = null,
  val portfolioUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class OnboardingStepResponseDto(
  val nextStep: String? = null,
  val completed: Boolean = false,
  val completedAt: String? = null,
  val profileCompletion: Int? = null,
)

// ==================== PROFILES & RELATIONSHIPS ====================

@JsonClass(generateAdapter = true)
data class ProfileCountsDto(
  val followers: Int = 0,
  val following: Int = 0,
  val projects: Int = 0,
  val posts: Int = 0,
)

@JsonClass(generateAdapter = true)
data class ViewerRelationshipDto(
  val following: Boolean = false,
  val followedBy: Boolean = false,
  val followRequestPending: Boolean = false,
  val privateAccount: Boolean = false,
  val blockedByMe: Boolean = false,
  val blockedByThem: Boolean = false,
  val blocked: Boolean = false,
  val canMessage: Boolean = true,
  val relationshipStatus: String? = null,
  val relationshipUpdatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ExternalLinkDto(
  val label: String = "",
  val url: String = "",
)

@JsonClass(generateAdapter = true)
data class ProfileLinksDto(
  val githubUrl: String? = null,
  val linkedinUrl: String? = null,
  val portfolioUrl: String? = null,
  val otherLinks: List<ExternalLinkDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ProfilePrivacyDto(
  val privateAccount: Boolean = false,
  val showOnlineStatus: Boolean = true,
  val showProjects: Boolean = true,
  val showMemberships: Boolean = true,
  val allowMessageRequests: String = "everyone",
)

@JsonClass(generateAdapter = true)
data class DeveloperProfileDto(
  val id: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val coverUrl: String? = null,
  val bio: String? = null,
  val location: String? = null,
  val specializations: List<String> = emptyList(),
  val technologies: List<String> = emptyList(),
  val interests: List<String> = emptyList(),
  val experienceLevel: String? = null,
  val supporterBadge: Boolean = false,
  val verified: Boolean = false,
  val roleBadge: String? = null,
  val links: ProfileLinksDto? = null,
  val counts: ProfileCountsDto = ProfileCountsDto(),
  val relationship: ViewerRelationshipDto? = null,
  val viewerRelationship: ViewerRelationshipDto? = null,
  val privacy: ProfilePrivacyDto? = null,
  val isSelf: Boolean = false,
  val unavailable: Boolean = false,
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProfilePatchRequestDto(
  val displayName: String? = null,
  val bio: String? = null,
  val avatarAssetId: String? = null,
  val coverAssetId: String? = null,
  val location: String? = null,
  val specializationIds: List<String>? = null,
  val technologyIds: List<String>? = null,
  val experienceLevel: String? = null,
)

@JsonClass(generateAdapter = true)
data class PrivacyRequestDto(
  val privateAccount: Boolean? = null,
  val showOnlineStatus: Boolean? = null,
  val showProjects: Boolean? = null,
  val showMemberships: Boolean? = null,
  val allowMessageRequests: String? = null,
)

@JsonClass(generateAdapter = true)
data class LinksRequestDto(
  val githubUrl: String? = null,
  val linkedinUrl: String? = null,
  val portfolioUrl: String? = null,
  val otherLinks: List<ExternalLinkDto>? = null,
)

@JsonClass(generateAdapter = true)
data class FollowActionResponseDto(
  val following: Boolean = false,
  val relationshipStatus: String? = null,
  val followRequestPending: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class FollowRequestDto(
  val id: String = "",
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val bio: String? = null,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProfileSummaryListDto(
  val items: List<DeveloperProfileDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class FollowRequestsListDto(
  val items: List<FollowRequestDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ReportRequestDto(
  val targetType: String,
  val targetId: String,
  val reason: String,
  val details: String? = null,
)

@JsonClass(generateAdapter = true)
data class ReportResponseDto(
  val reportId: String = "",
  val status: String = "received",
)

// ==================== SOCIAL POSTS & COMMENTS ====================

@JsonClass(generateAdapter = true)
data class AuthorSummaryDto(
  val id: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val verified: Boolean = false,
  val roleBadge: String? = null,
  val supporterBadge: Boolean = false,
  val following: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class MediaAttachmentDto(
  val id: String = "",
  val url: String = "",
  val thumbnailUrl: String? = null,
  val width: Int? = null,
  val height: Int? = null,
  val altText: String? = null,
  val mimeType: String? = null,
  val fileName: String? = null,
  val sizeBytes: Long? = null,
  val mediaType: String? = null,
  val durationMs: Long? = null,
  val waveform: List<Float>? = null,
  val uploadProgress: Float? = null,
)

@JsonClass(generateAdapter = true)
data class EmojiReactionDto(
  val emoji: String = "",
  val count: Int = 0,
  val reactedByMe: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ReactionToggleRequestDto(
  val emoji: String,
)

@JsonClass(generateAdapter = true)
data class ReactionsSummaryDto(
  val reactions: List<EmojiReactionDto> = emptyList(),
  @Transient val authoritative: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class PostDto(
  val id: String = "",
  val author: AuthorSummaryDto = AuthorSummaryDto(),
  val text: String = "",
  val images: List<MediaAttachmentDto> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val hashtags: List<String> = emptyList(),
  val mentions: List<String> = emptyList(),
  val visibility: String = "public",
  val communityId: String? = null,
  val communityName: String? = null,
  val likeCount: Int = 0,
  val commentCount: Int = 0,
  val repostCount: Int = 0,
  val liked: Boolean = false,
  val bookmarked: Boolean = false,
  val reposted: Boolean = false,
  val reactions: List<EmojiReactionDto> = emptyList(),
  val createdAt: String = "",
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class FeedResponseDto(
  val items: List<PostDto> = emptyList(),
  val feedMode: String? = null,
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class PostCreateRequestDto(
  val text: String,
  val imageAssetIds: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val visibility: String = "public",
  val mentions: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class TextRequestDto(
  val text: String,
  val mentions: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ReactionResultDto(
  val liked: Boolean? = null,
  val likeCount: Int? = null,
  val bookmarked: Boolean? = null,
  val reposted: Boolean? = null,
  val repostCount: Int? = null,
)

@JsonClass(generateAdapter = true)
data class CommentDto(
  val id: String = "",
  val postId: String = "",
  val parentCommentId: String? = null,
  val author: AuthorSummaryDto = AuthorSummaryDto(),
  val text: String = "",
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val mentions: List<String> = emptyList(),
  val likeCount: Int = 0,
  val replyCount: Int = 0,
  val liked: Boolean = false,
  val reactions: List<EmojiReactionDto> = emptyList(),
  val replies: List<CommentDto> = emptyList(),
  val createdAt: String = "",
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommentsListDto(
  val items: List<CommentDto> = emptyList(),
  val nextCursor: String? = null,
)

// ==================== IMAGE UPLOADS (CLOUDINARY SIGNED) ====================

@JsonClass(generateAdapter = true)
data class ImageSignRequestDto(
  val purpose: String,
  val contentType: String,
  val sizeBytes: Long,
  val checksum: String? = null,
  val fileName: String? = null,
  val resourceType: String? = null,
)

@JsonClass(generateAdapter = true)
data class ImageSignResponseDto(
  val assetId: String = "",
  val uploadUrl: String = "",
  val uploadFields: Map<String, String> = emptyMap(),
  val publicDeliveryUrl: String? = null,
  val expiresAt: String? = null,
  val maxBytes: Long = 10_485_760L,
)

@JsonClass(generateAdapter = true)
data class ImageCompleteRequestDto(
  val assetId: String,
  val providerAssetId: String,
  val secureUrl: String,
)

@JsonClass(generateAdapter = true)
data class ImageCompleteResponseDto(
  val assetId: String = "",
  val status: String = "ready",
  val url: String = "",
)

// ==================== COMMUNITIES ====================

@JsonClass(generateAdapter = true)
data class CommunityMemberDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val role: String = "member",
  val joinedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityDto(
  val id: String = "",
  val name: String = "",
  val slug: String = "",
  val description: String = "",
  val categoryId: String = "",
  val categoryLabel: String? = null,
  val visibility: String = "public",
  val coverUrl: String? = null,
  val imageUrl: String? = null,
  val memberCount: Int = 0,
  val postCount: Int = 0,
  val rules: List<String> = emptyList(),
  val tags: List<String> = emptyList(),
  val membershipStatus: String = "not_member", // owner|moderator|member|pending|not_member
  val viewerRole: String? = null,
  val recentActivityAt: String? = null,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityListDto(
  val items: List<CommunityDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityMembersListDto(
  val items: List<CommunityMemberDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityCreateRequestDto(
  val name: String,
  val slug: String,
  val description: String,
  val categoryId: String,
  val visibility: String = "public",
  val rules: List<String> = emptyList(),
  val imageAssetId: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityPatchRequestDto(
  val name: String? = null,
  val description: String? = null,
  val categoryId: String? = null,
  val visibility: String? = null,
  val rules: List<String>? = null,
  val imageAssetId: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommunityMembershipResponseDto(
  val membershipStatus: String = "not_member",
  val memberCount: Int? = null,
)

// ==================== PROJECTS & COLLABORATION ====================

@JsonClass(generateAdapter = true)
data class ProjectMemberDto(
  val userId: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val role: String = "contributor",
  val joinedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectResourceDto(
  val id: String = "",
  val title: String = "",
  val url: String = "",
  val description: String? = null,
  val type: String = "other",
  val fileName: String? = null,
  val mimeType: String? = null,
  val sizeBytes: Long? = null,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectDiscussionItemDto(
  val id: String = "",
  val projectId: String = "",
  val author: AuthorSummaryDto = AuthorSummaryDto(),
  val text: String = "",
  val type: String = "progress",
  val images: List<MediaAttachmentDto> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val commentCount: Int = 0,
  val reactions: List<EmojiReactionDto> = emptyList(),
  val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class ProjectApplicationDto(
  val id: String = "",
  val applicationId: String? = null,
  val projectId: String = "",
  val projectTitle: String? = null,
  val applicant: AuthorSummaryDto? = null,
  val role: String = "",
  val introduction: String = "",
  val contributionPlan: String = "",
  val skills: List<String> = emptyList(),
  val previousProjects: List<String> = emptyList(),
  val portfolioUrl: String? = null,
  val githubUrl: String? = null,
  val availability: String = "flexible",
  val message: String? = null,
  val status: String = "pending",
  val workspaceAccessGranted: Boolean = false,
  val submittedAt: String? = null,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectDto(
  val id: String = "",
  val title: String = "",
  val summary: String = "",
  val description: String = "",
  val categoryId: String = "",
  val categoryLabel: String? = null,
  val visibility: String = "public",
  val status: String = "in_development",
  val technologies: List<String> = emptyList(),
  val coverUrl: String? = null,
  val logoUrl: String? = null,
  val repositoryUrl: String? = null,
  val demoUrl: String? = null,
  val documentationUrl: String? = null,
  val owner: AuthorSummaryDto = AuthorSummaryDto(),
  val collaborationEnabled: Boolean = true,
  val applicationsOpen: Boolean = true,
  val requiredRoles: List<String> = emptyList(),
  val contributorCount: Int = 0,
  val capacity: Int? = null,
  val followerCount: Int = 0,
  val following: Boolean = false,
  val viewerMembershipState: String? = null,
  val viewerRole: String? = null,
  val viewerApplicationId: String? = null,
  val viewerInvitationId: String? = null,
  val resources: List<ProjectResourceDto> = emptyList(),
  val createdAt: String? = null,
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectListDto(
  val items: List<ProjectDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectMembersListDto(
  val items: List<ProjectMemberDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectDiscussionListDto(
  val items: List<ProjectDiscussionItemDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectApplicationsListDto(
  val items: List<ProjectApplicationDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectCreateRequestDto(
  val title: String,
  val summary: String,
  val description: String,
  val categoryId: String,
  val visibility: String = "public",
  val status: String = "in_development",
  val technologyIds: List<String> = emptyList(),
  val coverAssetId: String? = null,
  val logoAssetId: String? = null,
  val repositoryUrl: String? = null,
  val demoUrl: String? = null,
  val collaborationEnabled: Boolean = true,
  val requiredRoles: List<String> = emptyList(),
  val capacity: Int? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectPatchRequestDto(
  val title: String? = null,
  val summary: String? = null,
  val description: String? = null,
  val visibility: String? = null,
  val status: String? = null,
  val technologyIds: List<String>? = null,
  val repositoryUrl: String? = null,
  val demoUrl: String? = null,
  val coverAssetId: String? = null,
  val logoAssetId: String? = null,
)

@JsonClass(generateAdapter = true)
data class ApplicationCreateRequestDto(
  val role: String,
  val introduction: String,
  val contributionPlan: String,
  val skills: List<String>,
  val previousProjects: List<String> = emptyList(),
  val portfolioUrl: String? = null,
  val githubUrl: String? = null,
  val availability: String,
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class ApplicationDecisionRequestDto(
  val decision: String, // accepted|declined
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectInvitationRequestDto(
  val userId: String,
  val role: String = "contributor",
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class RoleRequestDto(val role: String)

@JsonClass(generateAdapter = true)
data class ProjectDiscussionRequestDto(
  val text: String,
  val imageAssetIds: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val type: String = "progress",
)

@JsonClass(generateAdapter = true)
data class ProjectResourceRequestDto(
  val title: String,
  val url: String,
  val description: String? = null,
  val type: String = "other",
  val attachmentAssetId: String? = null,
  val fileName: String? = null,
  val mimeType: String? = null,
  val sizeBytes: Long? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectSettingsRequestDto(
  val visibility: String? = null,
  val collaborationEnabled: Boolean? = null,
  val capacity: Int? = null,
  val allowedRoles: List<String>? = null,
  val applicationsOpen: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class TransferOwnershipRequestDto(val newOwnerId: String)

// ==================== MESSAGING ====================

@JsonClass(generateAdapter = true)
data class ConversationParticipantDto(
  val id: String = "",
  val username: String = "",
  val displayName: String = "",
  val avatarUrl: String? = null,
  val online: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ConversationDto(
  val id: String = "",
  val conversationId: String? = null,
  val status: String = "active", // active|request_pending
  val participant: ConversationParticipantDto? = null,
  val participants: List<ConversationParticipantDto> = emptyList(),
  val lastMessageText: String? = null,
  val lastMessagePreviewHidden: Boolean = false,
  val lastMessageAt: String? = null,
  val unreadCount: Int = 0,
  val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class ConversationListDto(
  val items: List<ConversationDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class ConversationCreateRequestDto(
  val recipientUserId: String,
  val initialMessage: String? = null,
)

@JsonClass(generateAdapter = true)
data class ChatMessageDto(
  val id: String = "",
  val messageId: String? = null,
  val conversationId: String = "",
  val senderId: String = "",
  val senderName: String? = null,
  val senderUsername: String? = null,
  val senderAvatarUrl: String? = null,
  val text: String = "",
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val replyToMessageId: String? = null,
  val replyToSenderName: String? = null,
  val replyToText: String? = null,
  val clientMessageId: String? = null,
  val deliveryStatus: String = "sent", // accepted|sent|read
  val readByRecipient: Boolean = false,
  val reactions: List<EmojiReactionDto> = emptyList(),
  val createdAt: String = "",
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class MessagesListDto(
  val items: List<ChatMessageDto> = emptyList(),
  val nextCursor: String? = null,
  val hasMore: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class MessageCreateRequestDto(
  val text: String,
  val imageAssetIds: List<String> = emptyList(),
  val attachmentAssetIds: List<String> = emptyList(),
  val attachments: List<MediaAttachmentDto> = emptyList(),
  val replyToMessageId: String? = null,
  val replyToSenderName: String? = null,
  val replyToText: String? = null,
  val clientMessageId: String,
)

@JsonClass(generateAdapter = true)
data class MessageRequestDto(
  val id: String = "",
  val conversationId: String? = null,
  val sender: ConversationParticipantDto = ConversationParticipantDto(),
  val previewText: String? = null,
  val status: String = "pending",
  val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class MessageRequestListDto(
  val items: List<MessageRequestDto> = emptyList(),
  val nextCursor: String? = null,
)

// ==================== NOTIFICATIONS & DEVICES ====================

@JsonClass(generateAdapter = true)
data class NotificationTargetDto(
  val type: String = "",
  val id: String = "",
  val routeHint: String? = null,
)

@JsonClass(generateAdapter = true)
data class NotificationDto(
  val id: String = "",
  val type: String = "",
  val title: String = "",
  val body: String = "",
  val actor: AuthorSummaryDto? = null,
  val target: NotificationTargetDto? = null,
  val readAt: String? = null,
  val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class NotificationsListDto(
  val items: List<NotificationDto> = emptyList(),
  val unreadCount: Int = 0,
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class UnreadCountDto(
  val unreadCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class QuietHoursDto(
  val enabled: Boolean = false,
  val start: String = "22:00",
  val end: String = "07:00",
  val timezone: String = "UTC",
)

@JsonClass(generateAdapter = true)
data class NotificationPreferencesDto(
  val pushEnabled: Boolean = true,
  val inAppEnabled: Boolean = true,
  val emailEnabled: Boolean = false,
  val categories: Map<String, Boolean> = emptyMap(),
  val quietHours: QuietHoursDto? = QuietHoursDto(),
  val messagePreview: String = "hide",
)

@JsonClass(generateAdapter = true)
data class PushTokenRequestDto(
  val deviceId: String,
  val platform: String = "android",
  val provider: String = "fcm",
  val token: String,
  val appVersion: String,
  val locale: String? = null,
  val timezone: String? = null,
)

@JsonClass(generateAdapter = true)
data class PushTokenPatchRequestDto(
  val token: String? = null,
  val appVersion: String? = null,
  val active: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class PushTokenRefreshRequestDto(
  val deviceId: String,
  val token: String,
)

@JsonClass(generateAdapter = true)
data class PushTokenResponseDto(
  val deviceId: String = "",
  val registered: Boolean = true,
  val lastSeenAt: String? = null,
)

// ==================== SEARCH & DISCOVERY ====================

@JsonClass(generateAdapter = true)
data class SearchResultItemDto(
  val id: String = "",
  val type: String = "", // developer|post|project|community|technology
  val title: String = "",
  val subtitle: String? = null,
  val avatarUrl: String? = null,
  val metadata: Map<String, String> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class SearchResponseDto(
  val results: List<SearchResultItemDto> = emptyList(),
  val items: List<SearchResultItemDto> = emptyList(),
  val developers: List<DeveloperProfileDto> = emptyList(),
  val posts: List<PostDto> = emptyList(),
  val projects: List<ProjectDto> = emptyList(),
  val communities: List<CommunityDto> = emptyList(),
  val technologies: List<CatalogItemDto> = emptyList(),
  val query: String = "",
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class RecommendationFeedbackRequestDto(
  val itemType: String,
  val itemId: String,
  val action: String, // not_interested|show_more|hide_topic
  val topicId: String? = null,
)

// ==================== GEMINI DEV ASSISTANT (/ai/*) ====================

@JsonClass(generateAdapter = true)
data class AiConversationDto(
  val id: String = "",
  val title: String = "New conversation",
  val messageCount: Int = 0,
  val lastMessagePreview: String? = null,
  val createdAt: String? = null,
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiConversationsListDto(
  val items: List<AiConversationDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiConversationCreateRequestDto(val title: String? = null)

@JsonClass(generateAdapter = true)
data class AiConversationPatchRequestDto(val title: String)

@JsonClass(generateAdapter = true)
data class AiMessageDto(
  val id: String = "",
  val conversationId: String = "",
  val role: String = "assistant", // user|assistant
  val content: String = "",
  val feedback: String? = null,
  val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class AiMessagesListDto(
  val items: List<AiMessageDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiContextDto(
  val projectId: String? = null,
  val selectedCode: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiChatRequestDto(
  val conversationId: String? = null,
  val message: String,
  val responseMode: String = "json", // json|stream
  val context: AiContextDto? = null,
)

@JsonClass(generateAdapter = true)
data class AiUsageDto(
  val usedRequests: Int = 0,
  val dailyLimit: Int = 0,
  val remaining: Int = 0,
  val inputTokens: Int = 0,
  val outputTokens: Int = 0,
  val resetAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiChatResponseDto(
  val conversationId: String = "",
  val message: AiMessageDto = AiMessageDto(),
  val usage: AiUsageDto? = null,
)

@JsonClass(generateAdapter = true)
data class AiFeedbackRequestDto(
  val rating: String, // helpful|not_helpful
  val reason: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiSuggestionDto(
  val id: String = "",
  val title: String = "",
  val prompt: String = "",
  val category: String? = null,
)

@JsonClass(generateAdapter = true)
data class AiSuggestionsListDto(
  val items: List<AiSuggestionDto> = emptyList(),
)

// ==================== SUPPORT / LIPILA PAYMENTS ====================

@JsonClass(generateAdapter = true)
data class SupportConfigDto(
  val enabled: Boolean = true,
  val currency: String = "ZMW",
  val presetsMinor: List<Long> = listOf(1000L, 2500L, 5000L, 10000L, 25000L, 50000L),
  val minAmountMinor: Long = 500L,
  val maxAmountMinor: Long = 1_000_000L,
  val disclosureText: String? = null,
  val recipientPhoneNumber: String? = null,
  val appPhoneNumber: String? = null,
  val supportedNetworks: List<String> = listOf("MTN", "Airtel", "Zamtel"),
)

@JsonClass(generateAdapter = true)
data class SupportCreateRequestDto(
  val amountMinor: Long,
  val currency: String = "ZMW",
  val phoneNumber: String? = null,
  val anonymous: Boolean = false,
  val displaySupporterBadge: Boolean = false,
  val returnContext: String = "android",
)

@JsonClass(generateAdapter = true)
data class PaymentInstructionsDto(
  val provider: String = "lipila",
  val checkoutUrl: String? = null,
  val reference: String? = null,
  val instructionsText: String? = null,
  val phonePrompt: String? = null,
  val recipientPhoneNumber: String? = null,
  val payerPhoneNumber: String? = null,
)

@JsonClass(generateAdapter = true)
data class SupportContributionDto(
  val id: String = "",
  val contributionId: String? = null,
  val status: String = "pending", // pending|processing|successful|failed|cancelled|refunded
  val amountMinor: Long = 0L,
  val currency: String = "ZMW",
  val displayAmount: String? = null,
  val phoneNumber: String? = null,
  val recipientPhoneNumber: String? = null,
  val anonymous: Boolean = false,
  val displaySupporterBadge: Boolean = false,
  val providerReference: String? = null,
  val receiptUrl: String? = null,
  val paymentInstructions: PaymentInstructionsDto? = null,
  val expiresAt: String? = null,
  val createdAt: String? = null,
  val updatedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class SupportContributionsListDto(
  val items: List<SupportContributionDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class SupporterPublicDto(
  val displayName: String = "",
  val username: String? = null,
  val avatarUrl: String? = null,
  val supporterSince: String? = null,
)

@JsonClass(generateAdapter = true)
data class SupportersListDto(
  val items: List<SupporterPublicDto> = emptyList(),
  val nextCursor: String? = null,
)

@JsonClass(generateAdapter = true)
data class SupporterPreferencesDto(
  val publicName: String? = null,
  val anonymous: Boolean = false,
  val displaySupporterBadge: Boolean = false,
)

// ==================== INTEGRATIONS (GITHUB OAUTH) ====================

@JsonClass(generateAdapter = true)
data class GitHubOAuthStartRequestDto(
  val returnUri: String = "devsphere://integrations/github/callback",
)

@JsonClass(generateAdapter = true)
data class GitHubOAuthStartResponseDto(
  val authorizeUrl: String = "",
  val state: String = "",
  val scopes: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GitHubOAuthCompleteRequestDto(
  val code: String = "",
  val state: String = "",
)

@JsonClass(generateAdapter = true)
data class GitHubIntegrationStatusDto(
  val connected: Boolean = false,
  val username: String? = null,
  val displayName: String? = null,
  val avatarUrl: String? = null,
  val scopes: List<String> = emptyList(),
  val connectedAt: String? = null,
)

// ==================== INTEGRATIONS (GOOGLE DRIVE & WORKSPACE) ====================

@JsonClass(generateAdapter = true)
data class GoogleDriveOAuthStartRequestDto(
  val returnUri: String = "devsphere://integrations/google-drive/callback",
  val loginHint: String? = null,
)

@JsonClass(generateAdapter = true)
data class GoogleDriveOAuthStartResponseDto(
  val authorizeUrl: String = "",
  val state: String = "",
  val scopes: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class GoogleDriveOAuthCompleteRequestDto(
  val code: String = "",
  val state: String = "",
)

@JsonClass(generateAdapter = true)
data class GoogleDriveIntegrationStatusDto(
  val connected: Boolean = false,
  val email: String? = null,
  val displayName: String? = null,
  val avatarUrl: String? = null,
  val scopes: List<String> = emptyList(),
  val connectedAt: String? = null,
  val authExpired: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DriveCapabilitiesDto(
  val canEdit: Boolean = true,
  val canRename: Boolean = true,
  val canMove: Boolean = true,
  val canDelete: Boolean = true,
  val canShare: Boolean = true,
  val canDownload: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class DriveBreadcrumbDto(
  val id: String = "",
  val name: String = "",
)

@JsonClass(generateAdapter = true)
data class DriveFileDto(
  val id: String = "",
  val name: String = "",
  val mimeType: String = "",
  val isFolder: Boolean = false,
  val workspaceType: String? = null, // docs | sheets | slides | folder | file
  val parentIds: List<String> = emptyList(),
  val sizeBytes: Long? = null,
  val modifiedTime: String? = null,
  val webViewLink: String? = null,
  val iconLink: String? = null,
  val shared: Boolean = false,
  val ownedByMe: Boolean = true,
  val ownerName: String? = null,
  val ownerEmail: String? = null,
  val checksum: String? = null,
  val capabilities: DriveCapabilitiesDto = DriveCapabilitiesDto(),
)

@JsonClass(generateAdapter = true)
data class DriveFilesListDto(
  val items: List<DriveFileDto> = emptyList(),
  val nextCursor: String? = null,
  val currentFolderId: String? = null,
  val breadcrumbs: List<DriveBreadcrumbDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DriveFileContentDto(
  val id: String = "",
  val name: String = "",
  val mimeType: String = "",
  val textContent: String? = null,
  val downloadUrl: String? = null,
  val webViewLink: String? = null,
  val previewTruncated: Boolean = false,
  val modifiedTime: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveCreateItemRequestDto(
  val name: String,
  val mimeType: String,
  val parentFolderId: String? = null,
  val initialContent: String? = null,
  val workspaceKind: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveUpdateItemRequestDto(
  val name: String? = null,
  val addParentId: String? = null,
  val removeParentId: String? = null,
)

@JsonClass(generateAdapter = true)
data class DriveUploadFileRequestDto(
  val name: String,
  val mimeType: String = "text/plain",
  val parentFolderId: String? = null,
  val textContent: String? = null,
  val contentBase64: String? = null,
  val overwriteExistingId: String? = null,
)

@JsonClass(generateAdapter = true)
data class DrivePermissionItemDto(
  val id: String = "",
  val role: String = "reader",
  val type: String = "user",
  val emailAddress: String? = null,
  val displayName: String? = null,
)

@JsonClass(generateAdapter = true)
data class DrivePermissionsListDto(
  val items: List<DrivePermissionItemDto> = emptyList(),
  val webViewLink: String? = null,
  val shared: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class DriveSharePermissionRequestDto(
  val emailAddress: String? = null,
  val role: String = "reader",
  val type: String = "user",
)

@JsonClass(generateAdapter = true)
data class DriveBackupFileEntryDto(
  val path: String = "",
  val content: String = "",
  val languageId: String = "plaintext",
  val updatedAtMillis: Long = 0L,
)

@JsonClass(generateAdapter = true)
data class DriveBackupUploadRequestDto(
  val projectId: String,
  val projectName: String,
  val folderId: String? = null,
  val backupName: String,
  val overwriteBackupId: String? = null,
  val triggerType: String = "manual",
  val fileCount: Int = 0,
  val excludedSecretCount: Int = 0,
  val files: List<DriveBackupFileEntryDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DriveBackupSummaryDto(
  val id: String = "",
  val projectId: String = "",
  val projectName: String = "",
  val backupName: String = "",
  val driveFileId: String = "",
  val driveFolderId: String? = null,
  val driveFolderName: String? = null,
  val webViewLink: String? = null,
  val fileCount: Int = 0,
  val totalBytes: Long = 0L,
  val excludedSecretCount: Int = 0,
  val triggerType: String = "manual",
  val createdAt: String = "",
)

@JsonClass(generateAdapter = true)
data class DriveBackupsListDto(
  val items: List<DriveBackupSummaryDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DriveBackupRestoreDto(
  val backup: DriveBackupSummaryDto = DriveBackupSummaryDto(),
  val files: List<DriveBackupFileEntryDto> = emptyList(),
)
