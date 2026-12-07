package com.example.navigation

import kotlinx.serialization.Serializable

sealed interface DevSphereRoute {
  @Serializable data object AuthRoute : DevSphereRoute
  @Serializable data object OnboardingRoute : DevSphereRoute

  // Primary Bottom-Nav Top-Level Tabs
  @Serializable data object HomeRoute : DevSphereRoute
  @Serializable data object CommunitiesRoute : DevSphereRoute
  @Serializable data object MessagesRoute : DevSphereRoute
  @Serializable data object MyProfileRoute : DevSphereRoute

  // Creation Flows
  @Serializable data class CreatePostRoute(val communityId: String? = null) : DevSphereRoute
  @Serializable data object CreateProjectRoute : DevSphereRoute
  @Serializable data object CreateCommunityRoute : DevSphereRoute

  // Social & Communities
  @Serializable data class PostDetailRoute(val postId: String) : DevSphereRoute
  @Serializable data class CommunityDetailRoute(val communityId: String) : DevSphereRoute
  @Serializable data object BookmarksRoute : DevSphereRoute

  // Projects & Collaboration
  @Serializable data object ProjectsRoute : DevSphereRoute
  @Serializable data class ProjectDetailRoute(val projectId: String) : DevSphereRoute
  @Serializable data class ProjectApplicationRoute(val projectId: String) : DevSphereRoute
  @Serializable data object MyApplicationsRoute : DevSphereRoute
  @Serializable data class ProjectWorkspaceRoute(val projectId: String) : DevSphereRoute

  // Code Workspace IDE
  @Serializable data object IdeProjectsRoute : DevSphereRoute
  @Serializable data class IdeWorkspaceRoute(val projectId: String) : DevSphereRoute
  @Serializable data object CloudProvidersRoute : DevSphereRoute
  @Serializable data class GoogleDriveRoute(val projectId: String? = null, val initialTab: Int = 0) : DevSphereRoute

  // Messaging
  @Serializable data class ChatRoute(val conversationId: String) : DevSphereRoute

  // Profiles & Relationships
  @Serializable data class UserProfileRoute(val username: String) : DevSphereRoute
  @Serializable data object EditProfileRoute : DevSphereRoute
  @Serializable data object FollowRequestsRoute : DevSphereRoute

  // Notifications
  @Serializable data object NotificationsRoute : DevSphereRoute
  @Serializable data object NotificationPreferencesRoute : DevSphereRoute

  // Assistant, Support, Search, Settings
  @Serializable data object AssistantRoute : DevSphereRoute
  @Serializable data class SupportRoute(val contributionId: String? = null) : DevSphereRoute
  @Serializable data class SearchRoute(val initialQuery: String = "") : DevSphereRoute
  @Serializable data object SettingsRoute : DevSphereRoute
  @Serializable data object ActiveSessionsRoute : DevSphereRoute
  @Serializable data object LegalDocumentsRoute : DevSphereRoute
}
