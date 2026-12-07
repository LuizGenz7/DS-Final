package com.example.core.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface DevSphereApiService {

  // ==================== SYSTEM & CATALOGUES ====================

  @GET("health")
  suspend fun getHealth(): Response<ApiSuccessEnvelope<HealthDto>>

  @GET("app/config")
  suspend fun getAppConfig(): Response<ApiSuccessEnvelope<AppConfigDto>>

  @GET("app/bootstrap")
  suspend fun getAppBootstrap(): Response<ApiSuccessEnvelope<AppBootstrapDto>>

  @GET("catalog/specializations")
  suspend fun listSpecializations(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/technologies")
  suspend fun listTechnologies(
    @Query("specializationId") specializationId: String? = null,
    @Query("q") q: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 50,
  ): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/interests")
  suspend fun listInterests(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/experience-levels")
  suspend fun listExperienceLevels(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/project-categories")
  suspend fun listProjectCategories(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/contributor-roles")
  suspend fun listContributorRoles(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("catalog/achievement-definitions")
  suspend fun listAchievementDefinitions(): Response<ApiSuccessEnvelope<List<CatalogItemDto>>>

  @GET("legal/documents")
  suspend fun getLegalDocuments(): Response<ApiSuccessEnvelope<List<LegalDocumentDto>>>

  // ==================== AUTHENTICATION ====================

  @POST("auth/register")
  suspend fun register(@Body body: RegisterRequestDto): Response<ApiSuccessEnvelope<RegisterResponseDto>>

  @POST("auth/login")
  suspend fun login(@Body body: LoginRequestDto): Response<ApiSuccessEnvelope<LoginResponseDto>>

  @POST("auth/logout")
  suspend fun logout(@Body body: LogoutRequestDto): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("auth/logout-all")
  suspend fun logoutAll(): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("auth/sessions")
  suspend fun listSessions(): Response<ApiSuccessEnvelope<SessionsResponseDto>>

  @DELETE("auth/sessions/{sessionId}")
  suspend fun revokeSession(@Path("sessionId") sessionId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("auth/me")
  suspend fun getAuthMe(): Response<ApiSuccessEnvelope<MeResponseDto>>

  // ==================== ONBOARDING ====================

  @GET("onboarding")
  suspend fun getOnboarding(): Response<ApiSuccessEnvelope<OnboardingStateDto>>

  @PUT("onboarding/specializations")
  suspend fun saveSpecializations(@Body body: SpecializationsRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @PUT("onboarding/technologies")
  suspend fun saveTechnologies(@Body body: TechnologiesRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @PUT("onboarding/experience")
  suspend fun saveExperience(@Body body: ExperienceRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @PUT("onboarding/interests")
  suspend fun saveInterests(@Body body: InterestsRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @PUT("onboarding/goals")
  suspend fun saveGoals(@Body body: GoalsRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @PUT("onboarding/identity")
  suspend fun saveIdentity(@Body body: IdentityRequestDto): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  @POST("onboarding/complete")
  suspend fun completeOnboarding(): Response<ApiSuccessEnvelope<OnboardingStepResponseDto>>

  // ==================== PROFILES & RELATIONSHIPS ====================

  @GET("profiles/me")
  suspend fun getMyProfile(): Response<ApiSuccessEnvelope<DeveloperProfileDto>>

  @GET("profiles/{username}")
  suspend fun getProfileByUsername(@Path("username") username: String): Response<ApiSuccessEnvelope<DeveloperProfileDto>>

  @PATCH("profiles/me")
  suspend fun updateMyProfile(@Body body: ProfilePatchRequestDto): Response<ApiSuccessEnvelope<DeveloperProfileDto>>

  @PUT("profiles/me/privacy")
  suspend fun updatePrivacy(@Body body: PrivacyRequestDto): Response<ApiSuccessEnvelope<ProfilePrivacyDto>>

  @PUT("profiles/me/links")
  suspend fun updateLinks(@Body body: LinksRequestDto): Response<ApiSuccessEnvelope<ProfileLinksDto>>

  @GET("profiles/{username}/posts")
  suspend fun getProfilePosts(
    @Path("username") username: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FeedResponseDto>>

  @GET("profiles/{username}/projects")
  suspend fun getProfileProjects(
    @Path("username") username: String,
    @Query("type") type: String = "created",
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectListDto>>

  @GET("profiles/{username}/followers")
  suspend fun getProfileFollowers(
    @Path("username") username: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProfileSummaryListDto>>

  @GET("profiles/{username}/following")
  suspend fun getProfileFollowing(
    @Path("username") username: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProfileSummaryListDto>>

  @POST("profiles/{userId}/follow")
  suspend fun followUser(@Path("userId") userId: String): Response<ApiSuccessEnvelope<FollowActionResponseDto>>

  @DELETE("profiles/{userId}/follow")
  suspend fun unfollowUser(@Path("userId") userId: String): Response<ApiSuccessEnvelope<FollowActionResponseDto>>

  @GET("profiles/me/follow-requests")
  suspend fun listFollowRequests(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FollowRequestsListDto>>

  @POST("profiles/me/follow-requests/{requestId}/accept")
  suspend fun acceptFollowRequest(@Path("requestId") requestId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("profiles/me/follow-requests/{requestId}/decline")
  suspend fun declineFollowRequest(@Path("requestId") requestId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("users/{userId}/block")
  suspend fun blockUser(@Path("userId") userId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("users/{userId}/block")
  suspend fun unblockUser(@Path("userId") userId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("users/{userId}/report")
  suspend fun reportUser(
    @Path("userId") userId: String,
    @Body body: ReportRequestDto,
  ): Response<ApiSuccessEnvelope<ReportResponseDto>>

  // ==================== SOCIAL FEED, POSTS & COMMENTS ====================

  @GET("feed")
  suspend fun getFeed(
    @Query("type") type: String = "personalized",
    @Query("topic") topic: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FeedResponseDto>>

  @GET("posts/{postId}")
  suspend fun getPost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<PostDto>>

  @POST("posts")
  suspend fun createPost(
    @Body body: PostCreateRequestDto,
    @Header("Idempotency-Key") idempotencyKey: String? = null,
  ): Response<ApiSuccessEnvelope<PostDto>>

  @PATCH("posts/{postId}")
  suspend fun updatePost(
    @Path("postId") postId: String,
    @Body body: TextRequestDto,
  ): Response<ApiSuccessEnvelope<PostDto>>

  @DELETE("posts/{postId}")
  suspend fun deletePost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("posts/{postId}/like")
  suspend fun likePost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @DELETE("posts/{postId}/like")
  suspend fun unlikePost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @POST("posts/{postId}/bookmark")
  suspend fun bookmarkPost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @DELETE("posts/{postId}/bookmark")
  suspend fun unbookmarkPost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @POST("posts/{postId}/repost")
  suspend fun repostPost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @DELETE("posts/{postId}/repost")
  suspend fun unrepostPost(@Path("postId") postId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @POST("posts/{postId}/reactions")
  suspend fun togglePostReaction(
    @Path("postId") postId: String,
    @Body body: ReactionToggleRequestDto,
  ): Response<ApiSuccessEnvelope<ReactionsSummaryDto>>

  @GET("posts/{postId}/comments")
  suspend fun getPostComments(
    @Path("postId") postId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<CommentsListDto>>

  @POST("posts/{postId}/comments")
  suspend fun createComment(
    @Path("postId") postId: String,
    @Body body: TextRequestDto,
  ): Response<ApiSuccessEnvelope<CommentDto>>

  @PATCH("comments/{commentId}")
  suspend fun updateComment(
    @Path("commentId") commentId: String,
    @Body body: TextRequestDto,
  ): Response<ApiSuccessEnvelope<CommentDto>>

  @DELETE("comments/{commentId}")
  suspend fun deleteComment(@Path("commentId") commentId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("comments/{commentId}/replies")
  suspend fun replyComment(
    @Path("commentId") commentId: String,
    @Body body: TextRequestDto,
  ): Response<ApiSuccessEnvelope<CommentDto>>

  @POST("comments/{commentId}/like")
  suspend fun likeComment(@Path("commentId") commentId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @DELETE("comments/{commentId}/like")
  suspend fun unlikeComment(@Path("commentId") commentId: String): Response<ApiSuccessEnvelope<ReactionResultDto>>

  @POST("comments/{commentId}/reactions")
  suspend fun toggleCommentReaction(
    @Path("commentId") commentId: String,
    @Body body: ReactionToggleRequestDto,
  ): Response<ApiSuccessEnvelope<ReactionsSummaryDto>>

  @GET("posts/me/bookmarks")
  suspend fun getMyBookmarks(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FeedResponseDto>>

  @GET("posts/me/reposts")
  suspend fun getMyReposts(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FeedResponseDto>>

  // ==================== UPLOADS ====================

  @POST("uploads/images/sign")
  suspend fun signImageUpload(@Body body: ImageSignRequestDto): Response<ApiSuccessEnvelope<ImageSignResponseDto>>

  @POST("uploads/images/complete")
  suspend fun completeImageUpload(@Body body: ImageCompleteRequestDto): Response<ApiSuccessEnvelope<ImageCompleteResponseDto>>

  @POST("uploads/media/sign")
  suspend fun signMediaUpload(@Body body: ImageSignRequestDto): Response<ApiSuccessEnvelope<ImageSignResponseDto>>

  @POST("uploads/media/complete")
  suspend fun completeMediaUpload(@Body body: ImageCompleteRequestDto): Response<ApiSuccessEnvelope<ImageCompleteResponseDto>>

  @DELETE("uploads/images/{assetId}")
  suspend fun deleteUploadedImage(@Path("assetId") assetId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  // ==================== COMMUNITIES ====================

  @GET("communities")
  suspend fun listCommunities(
    @Query("filter") filter: String? = null,
    @Query("query") query: String? = null,
    @Query("category") category: String? = null,
    @Query("visibility") visibility: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<CommunityListDto>>

  @GET("communities/{communityId}")
  suspend fun getCommunity(@Path("communityId") communityId: String): Response<ApiSuccessEnvelope<CommunityDto>>

  @GET("communities/{communityId}/members")
  suspend fun getCommunityMembers(
    @Path("communityId") communityId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<CommunityMembersListDto>>

  @GET("communities/{communityId}/posts")
  suspend fun getCommunityPosts(
    @Path("communityId") communityId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<FeedResponseDto>>

  @POST("communities")
  suspend fun createCommunity(@Body body: CommunityCreateRequestDto): Response<ApiSuccessEnvelope<CommunityDto>>

  @PATCH("communities/{communityId}")
  suspend fun updateCommunity(
    @Path("communityId") communityId: String,
    @Body body: CommunityPatchRequestDto,
  ): Response<ApiSuccessEnvelope<CommunityDto>>

  @DELETE("communities/{communityId}")
  suspend fun deleteCommunity(@Path("communityId") communityId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("communities/{communityId}/join")
  suspend fun joinCommunity(@Path("communityId") communityId: String): Response<ApiSuccessEnvelope<CommunityMembershipResponseDto>>

  @DELETE("communities/{communityId}/membership")
  suspend fun leaveCommunity(@Path("communityId") communityId: String): Response<ApiSuccessEnvelope<CommunityMembershipResponseDto>>

  @POST("communities/{communityId}/join-requests/{requestId}/approve")
  suspend fun approveCommunityJoinRequest(
    @Path("communityId") communityId: String,
    @Path("requestId") requestId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("communities/{communityId}/join-requests/{requestId}/decline")
  suspend fun declineCommunityJoinRequest(
    @Path("communityId") communityId: String,
    @Path("requestId") requestId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("communities/{communityId}/posts")
  suspend fun createCommunityPost(
    @Path("communityId") communityId: String,
    @Body body: PostCreateRequestDto,
  ): Response<ApiSuccessEnvelope<PostDto>>

  @DELETE("communities/{communityId}/posts/{postId}")
  suspend fun deleteCommunityPost(
    @Path("communityId") communityId: String,
    @Path("postId") postId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("communities/{communityId}/members/{userId}/role")
  suspend fun updateCommunityMemberRole(
    @Path("communityId") communityId: String,
    @Path("userId") userId: String,
    @Body body: RoleRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("communities/{communityId}/members/{userId}")
  suspend fun removeCommunityMember(
    @Path("communityId") communityId: String,
    @Path("userId") userId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("communities/{communityId}/report")
  suspend fun reportCommunity(
    @Path("communityId") communityId: String,
    @Body body: ReportRequestDto,
  ): Response<ApiSuccessEnvelope<ReportResponseDto>>

  // ==================== PROJECTS & COLLABORATION ====================

  @GET("projects")
  suspend fun listProjects(
    @Query("query") query: String? = null,
    @Query("category") category: String? = null,
    @Query("technology") technology: String? = null,
    @Query("openToContributors") openToContributors: Boolean? = null,
    @Query("status") status: String? = null,
    @Query("filter") filter: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectListDto>>

  @GET("projects/{projectId}")
  suspend fun getProject(@Path("projectId") projectId: String): Response<ApiSuccessEnvelope<ProjectDto>>

  @GET("projects/{projectId}/activity")
  suspend fun getProjectActivity(
    @Path("projectId") projectId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectDiscussionListDto>>

  @GET("projects/{projectId}/discussions")
  suspend fun getProjectDiscussions(
    @Path("projectId") projectId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectDiscussionListDto>>

  @GET("projects/{projectId}/members")
  suspend fun getProjectMembers(
    @Path("projectId") projectId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectMembersListDto>>

  @POST("projects")
  suspend fun createProject(@Body body: ProjectCreateRequestDto): Response<ApiSuccessEnvelope<ProjectDto>>

  @PATCH("projects/{projectId}")
  suspend fun updateProject(
    @Path("projectId") projectId: String,
    @Body body: ProjectPatchRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectDto>>

  @DELETE("projects/{projectId}")
  suspend fun deleteProject(@Path("projectId") projectId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("projects/{projectId}/follow")
  suspend fun followProject(@Path("projectId") projectId: String): Response<ApiSuccessEnvelope<FollowActionResponseDto>>

  @DELETE("projects/{projectId}/follow")
  suspend fun unfollowProject(@Path("projectId") projectId: String): Response<ApiSuccessEnvelope<FollowActionResponseDto>>

  @POST("projects/{projectId}/applications")
  suspend fun applyToProject(
    @Path("projectId") projectId: String,
    @Body body: ApplicationCreateRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectApplicationDto>>

  @GET("projects/{projectId}/applications")
  suspend fun getProjectApplications(
    @Path("projectId") projectId: String,
    @Query("status") status: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectApplicationsListDto>>

  @GET("project-applications/me")
  suspend fun getMyProjectApplications(
    @Query("status") status: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectApplicationsListDto>>

  @POST("project-applications/{applicationId}/decision")
  suspend fun decideProjectApplication(
    @Path("applicationId") applicationId: String,
    @Body body: ApplicationDecisionRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectApplicationDto>>

  @DELETE("project-applications/{applicationId}")
  suspend fun withdrawProjectApplication(
    @Path("applicationId") applicationId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("projects/{projectId}/invitations")
  suspend fun inviteToProject(
    @Path("projectId") projectId: String,
    @Body body: ProjectInvitationRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("project-invitations/{invitationId}/accept")
  suspend fun acceptProjectInvitation(@Path("invitationId") invitationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("project-invitations/{invitationId}/decline")
  suspend fun declineProjectInvitation(@Path("invitationId") invitationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @PATCH("projects/{projectId}/members/{userId}/role")
  suspend fun updateProjectMemberRole(
    @Path("projectId") projectId: String,
    @Path("userId") userId: String,
    @Body body: RoleRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("projects/{projectId}/members/{userId}")
  suspend fun removeProjectMember(
    @Path("projectId") projectId: String,
    @Path("userId") userId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("projects/{projectId}/leave")
  suspend fun leaveProject(@Path("projectId") projectId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("projects/{projectId}/transfer-ownership")
  suspend fun transferProjectOwnership(
    @Path("projectId") projectId: String,
    @Body body: TransferOwnershipRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("projects/{projectId}/discussions")
  suspend fun createProjectDiscussion(
    @Path("projectId") projectId: String,
    @Body body: ProjectDiscussionRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectDiscussionItemDto>>

  @POST("projects/{projectId}/discussions/{discussionId}/comments")
  suspend fun commentOnProjectDiscussion(
    @Path("projectId") projectId: String,
    @Path("discussionId") discussionId: String,
    @Body body: TextRequestDto,
  ): Response<ApiSuccessEnvelope<CommentDto>>

  @POST("projects/{projectId}/discussions/{discussionId}/reactions")
  suspend fun toggleProjectDiscussionReaction(
    @Path("projectId") projectId: String,
    @Path("discussionId") discussionId: String,
    @Body body: ReactionToggleRequestDto,
  ): Response<ApiSuccessEnvelope<ReactionsSummaryDto>>

  @POST("projects/{projectId}/updates")
  suspend fun createProjectUpdate(
    @Path("projectId") projectId: String,
    @Body body: ProjectDiscussionRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectDiscussionItemDto>>

  @POST("projects/{projectId}/resources")
  suspend fun addProjectResource(
    @Path("projectId") projectId: String,
    @Body body: ProjectResourceRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectResourceDto>>

  @DELETE("project-resources/{resourceId}")
  suspend fun deleteProjectResource(@Path("resourceId") resourceId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @PATCH("projects/{projectId}/settings")
  suspend fun updateProjectSettings(
    @Path("projectId") projectId: String,
    @Body body: ProjectSettingsRequestDto,
  ): Response<ApiSuccessEnvelope<ProjectDto>>

  // ==================== MESSAGING ====================

  @GET("conversations")
  suspend fun listConversations(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ConversationListDto>>

  @POST("conversations")
  suspend fun createConversation(@Body body: ConversationCreateRequestDto): Response<ApiSuccessEnvelope<ConversationDto>>

  @GET("conversations/{conversationId}")
  suspend fun getConversation(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<ConversationDto>>

  @GET("conversations/{conversationId}/messages")
  suspend fun getMessages(
    @Path("conversationId") conversationId: String,
    @Query("before") before: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 30,
  ): Response<ApiSuccessEnvelope<MessagesListDto>>

  @POST("conversations/{conversationId}/messages")
  suspend fun sendMessage(
    @Path("conversationId") conversationId: String,
    @Body body: MessageCreateRequestDto,
  ): Response<ApiSuccessEnvelope<ChatMessageDto>>

  @DELETE("messages/{messageId}")
  suspend fun deleteMessage(@Path("messageId") messageId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("messages/{messageId}/reactions")
  suspend fun toggleMessageReaction(
    @Path("messageId") messageId: String,
    @Body body: ReactionToggleRequestDto,
  ): Response<ApiSuccessEnvelope<ReactionsSummaryDto>>

  @POST("conversations/{conversationId}/read")
  suspend fun markConversationRead(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("conversations/{conversationId}/typing")
  suspend fun setTyping(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("conversations/{conversationId}/typing")
  suspend fun clearTyping(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("conversations/{conversationId}")
  suspend fun deleteConversation(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("conversations/{conversationId}")
  suspend fun hideConversation(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("conversations/{conversationId}/report")
  suspend fun reportConversation(
    @Path("conversationId") conversationId: String,
    @Body body: ReportRequestDto,
  ): Response<ApiSuccessEnvelope<ReportResponseDto>>

  @GET("message-requests")
  suspend fun listMessageRequests(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<MessageRequestListDto>>

  @POST("message-requests/{requestId}/accept")
  suspend fun acceptMessageRequest(@Path("requestId") requestId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("message-requests/{requestId}/decline")
  suspend fun declineMessageRequest(@Path("requestId") requestId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("message-requests/{requestId}/block")
  suspend fun blockMessageRequester(@Path("requestId") requestId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  // ==================== NOTIFICATIONS & DEVICES ====================

  @GET("notifications")
  suspend fun listNotifications(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
    @Query("unreadOnly") unreadOnly: Boolean? = null,
  ): Response<ApiSuccessEnvelope<NotificationsListDto>>

  @GET("notifications/unread-count")
  suspend fun getUnreadNotificationCount(): Response<ApiSuccessEnvelope<UnreadCountDto>>

  @POST("notifications/{notificationId}/read")
  suspend fun markNotificationRead(@Path("notificationId") notificationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("notifications/read-all")
  suspend fun markAllNotificationsRead(): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("notifications/{notificationId}")
  suspend fun deleteNotification(@Path("notificationId") notificationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("notification-preferences")
  suspend fun getNotificationPreferences(): Response<ApiSuccessEnvelope<NotificationPreferencesDto>>

  @PUT("notification-preferences")
  suspend fun updateNotificationPreferences(
    @Body body: NotificationPreferencesDto,
  ): Response<ApiSuccessEnvelope<NotificationPreferencesDto>>

  @POST("devices/push-tokens")
  suspend fun registerPushToken(@Body body: PushTokenRequestDto): Response<ApiSuccessEnvelope<PushTokenResponseDto>>

  @PATCH("devices/{deviceId}")
  suspend fun patchDevice(
    @Path("deviceId") deviceId: String,
    @Body body: PushTokenPatchRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @DELETE("devices/{deviceId}")
  suspend fun unregisterDevice(@Path("deviceId") deviceId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("devices/push-token/refresh")
  suspend fun refreshPushToken(@Body body: PushTokenRefreshRequestDto): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  // ==================== SEARCH & DISCOVERY ====================

  @GET("search")
  suspend fun search(
    @Query("q") q: String,
    @Query("type") type: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<SearchResponseDto>>

  @GET("discover/developers")
  suspend fun discoverDevelopers(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProfileSummaryListDto>>

  @GET("discover/projects")
  suspend fun discoverProjects(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<ProjectListDto>>

  @GET("discover/communities")
  suspend fun discoverCommunities(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<CommunityListDto>>

  @GET("discover/topics")
  suspend fun discoverTopics(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<CatalogListWrapperDto>>

  @GET("recommendations")
  suspend fun getRecommendations(
    @Query("type") type: String = "feed",
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<SearchResponseDto>>

  @POST("recommendations/feedback")
  suspend fun submitRecommendationFeedback(
    @Body body: RecommendationFeedbackRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("recommendations/reset")
  suspend fun resetRecommendations(): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  // ==================== GEMINI DEV ASSISTANT ====================

  @POST("ai/conversations")
  suspend fun createAiConversation(
    @Body body: AiConversationCreateRequestDto,
  ): Response<ApiSuccessEnvelope<AiConversationDto>>

  @GET("ai/conversations")
  suspend fun listAiConversations(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<AiConversationsListDto>>

  @GET("ai/conversations/{conversationId}")
  suspend fun getAiConversation(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<AiConversationDto>>

  @PATCH("ai/conversations/{conversationId}")
  suspend fun renameAiConversation(
    @Path("conversationId") conversationId: String,
    @Body body: AiConversationPatchRequestDto,
  ): Response<ApiSuccessEnvelope<AiConversationDto>>

  @DELETE("ai/conversations/{conversationId}")
  suspend fun deleteAiConversation(@Path("conversationId") conversationId: String): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("ai/conversations/{conversationId}/messages")
  suspend fun getAiMessages(
    @Path("conversationId") conversationId: String,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 50,
  ): Response<ApiSuccessEnvelope<AiMessagesListDto>>

  @POST("ai/chat")
  suspend fun sendAiChat(@Body body: AiChatRequestDto): Response<ApiSuccessEnvelope<AiChatResponseDto>>

  @Streaming
  @POST("ai/chat")
  suspend fun streamAiChat(@Body body: AiChatRequestDto): Response<ResponseBody>

  @POST("ai/messages/{messageId}/feedback")
  suspend fun submitAiFeedback(
    @Path("messageId") messageId: String,
    @Body body: AiFeedbackRequestDto,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @POST("ai/messages/{messageId}/regenerate")
  suspend fun regenerateAiMessage(@Path("messageId") messageId: String): Response<ApiSuccessEnvelope<AiChatResponseDto>>

  @GET("ai/usage")
  suspend fun getAiUsage(): Response<ApiSuccessEnvelope<AiUsageDto>>

  @GET("ai/suggestions")
  suspend fun getAiSuggestions(): Response<ApiSuccessEnvelope<AiSuggestionsListDto>>

  // ==================== SUPPORT / LIPILA ====================

  @GET("support")
  suspend fun getSupportConfig(): Response<ApiSuccessEnvelope<SupportConfigDto>>

  @GET("support/contributions/me")
  suspend fun getMyContributions(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<SupportContributionsListDto>>

  @POST("support/contributions")
  suspend fun createContribution(
    @Header("Idempotency-Key") idempotencyKey: String,
    @Body body: SupportCreateRequestDto,
  ): Response<ApiSuccessEnvelope<SupportContributionDto>>

  @GET("support/contributions/{contributionId}")
  suspend fun getContribution(@Path("contributionId") contributionId: String): Response<ApiSuccessEnvelope<SupportContributionDto>>

  @GET("support/contributions/{contributionId}/status")
  suspend fun getContributionStatus(@Path("contributionId") contributionId: String): Response<ApiSuccessEnvelope<SupportContributionDto>>

  @GET("support/receipts/{contributionId}")
  suspend fun getContributionReceipt(@Path("contributionId") contributionId: String): Response<ApiSuccessEnvelope<SupportContributionDto>>

  @GET("supporters")
  suspend fun listSupporters(
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 20,
  ): Response<ApiSuccessEnvelope<SupportersListDto>>

  @GET("supporters/me")
  suspend fun getMySupporterPreferences(): Response<ApiSuccessEnvelope<SupporterPreferencesDto>>

  @PUT("supporters/me/preferences")
  suspend fun updateMySupporterPreferences(
    @Body body: SupporterPreferencesDto,
  ): Response<ApiSuccessEnvelope<SupporterPreferencesDto>>

  // ==================== INTEGRATIONS (GITHUB OAUTH) ====================

  @POST("integrations/github/start")
  suspend fun startGitHubOAuth(
    @Body body: GitHubOAuthStartRequestDto = GitHubOAuthStartRequestDto(),
  ): Response<ApiSuccessEnvelope<GitHubOAuthStartResponseDto>>

  @POST("integrations/github/complete")
  suspend fun completeGitHubOAuth(
    @Body body: GitHubOAuthCompleteRequestDto,
  ): Response<ApiSuccessEnvelope<GitHubIntegrationStatusDto>>

  @GET("integrations/github/status")
  suspend fun getGitHubIntegrationStatus(): Response<ApiSuccessEnvelope<GitHubIntegrationStatusDto>>

  @DELETE("integrations/github")
  suspend fun disconnectGitHubIntegration(): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  // ==================== INTEGRATIONS (GOOGLE DRIVE & WORKSPACE) ====================

  @POST("integrations/google-drive/start")
  suspend fun startGoogleDriveOAuth(
    @Body body: GoogleDriveOAuthStartRequestDto = GoogleDriveOAuthStartRequestDto(),
  ): Response<ApiSuccessEnvelope<GoogleDriveOAuthStartResponseDto>>

  @POST("integrations/google-drive/complete")
  suspend fun completeGoogleDriveOAuth(
    @Body body: GoogleDriveOAuthCompleteRequestDto,
  ): Response<ApiSuccessEnvelope<GoogleDriveIntegrationStatusDto>>

  @GET("integrations/google-drive/status")
  suspend fun getGoogleDriveIntegrationStatus(): Response<ApiSuccessEnvelope<GoogleDriveIntegrationStatusDto>>

  @DELETE("integrations/google-drive")
  suspend fun disconnectGoogleDriveIntegration(): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("integrations/google-drive/files")
  suspend fun listGoogleDriveFiles(
    @Query("folderId") folderId: String? = null,
    @Query("q") q: String? = null,
    @Query("mimeType") mimeType: String? = null,
    @Query("cursor") cursor: String? = null,
    @Query("limit") limit: Int = 50,
  ): Response<ApiSuccessEnvelope<DriveFilesListDto>>

  @GET("integrations/google-drive/files/{fileId}")
  suspend fun getGoogleDriveFile(
    @Path("fileId") fileId: String,
  ): Response<ApiSuccessEnvelope<DriveFileDto>>

  @GET("integrations/google-drive/files/{fileId}/content")
  suspend fun getGoogleDriveFileContent(
    @Path("fileId") fileId: String,
    @Query("exportMimeType") exportMimeType: String? = null,
  ): Response<ApiSuccessEnvelope<DriveFileContentDto>>

  @POST("integrations/google-drive/files")
  suspend fun createGoogleDriveItem(
    @Body body: DriveCreateItemRequestDto,
  ): Response<ApiSuccessEnvelope<DriveFileDto>>

  @POST("integrations/google-drive/files/upload")
  suspend fun uploadGoogleDriveFile(
    @Body body: DriveUploadFileRequestDto,
  ): Response<ApiSuccessEnvelope<DriveFileDto>>

  @PATCH("integrations/google-drive/files/{fileId}")
  suspend fun updateGoogleDriveFile(
    @Path("fileId") fileId: String,
    @Body body: DriveUpdateItemRequestDto,
  ): Response<ApiSuccessEnvelope<DriveFileDto>>

  @DELETE("integrations/google-drive/files/{fileId}")
  suspend fun deleteGoogleDriveFile(
    @Path("fileId") fileId: String,
  ): Response<ApiSuccessEnvelope<GenericStatusResponseDto>>

  @GET("integrations/google-drive/files/{fileId}/permissions")
  suspend fun getGoogleDriveFilePermissions(
    @Path("fileId") fileId: String,
  ): Response<ApiSuccessEnvelope<DrivePermissionsListDto>>

  @POST("integrations/google-drive/files/{fileId}/permissions")
  suspend fun shareGoogleDriveFile(
    @Path("fileId") fileId: String,
    @Body body: DriveSharePermissionRequestDto,
  ): Response<ApiSuccessEnvelope<DrivePermissionsListDto>>

  @GET("integrations/google-drive/backups")
  suspend fun listGoogleDriveBackups(
    @Query("projectId") projectId: String? = null,
    @Query("folderId") folderId: String? = null,
  ): Response<ApiSuccessEnvelope<DriveBackupsListDto>>

  @POST("integrations/google-drive/backups")
  suspend fun createGoogleDriveBackup(
    @Body body: DriveBackupUploadRequestDto,
  ): Response<ApiSuccessEnvelope<DriveBackupSummaryDto>>

  @GET("integrations/google-drive/backups/{backupId}")
  suspend fun restoreGoogleDriveBackup(
    @Path("backupId") backupId: String,
  ): Response<ApiSuccessEnvelope<DriveBackupRestoreDto>>
}
