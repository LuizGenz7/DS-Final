package com.example.notifications

import android.content.Intent
import android.net.Uri

sealed class DeepLinkDestination {
  data class Post(val postId: String) : DeepLinkDestination()
  data class Profile(val username: String) : DeepLinkDestination()
  data class Project(val projectId: String) : DeepLinkDestination()
  data class Community(val communityId: String) : DeepLinkDestination()
  data class Conversation(val conversationId: String) : DeepLinkDestination()
  data class SupportReceipt(val contributionId: String) : DeepLinkDestination()
  data class GitHubOAuthCallback(
    val code: String? = null,
    val state: String? = null,
    val status: String? = null,
    val error: String? = null,
  ) : DeepLinkDestination()
  data class GoogleDriveOAuthCallback(
    val code: String? = null,
    val state: String? = null,
    val status: String? = null,
    val error: String? = null,
  ) : DeepLinkDestination()
  data object Notifications : DeepLinkDestination()
  data object FollowRequests : DeepLinkDestination()
}

object DeepLinkParser {

  private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_.-]{1,128}$")

  fun fromTarget(
    targetType: String?,
    targetId: String?,
    notificationType: String? = null,
    conversationId: String? = null,
  ): DeepLinkDestination? {
    val cleanId = targetId?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
    val cleanConvId = conversationId?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
    val normalizedType = targetType?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val normalizedNotif = notificationType?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    if (normalizedNotif == "follow_request") {
      return DeepLinkDestination.FollowRequests
    }

    val effectiveType = normalizedType ?: normalizedNotif
    return when (effectiveType) {
      "post", "posts", "comment", "like" -> cleanId?.let { DeepLinkDestination.Post(it) }
      "profile", "profiles", "user", "developer" -> cleanId?.let { DeepLinkDestination.Profile(it) }
      "project", "projects", "project_discussion", "project_application", "project_invitation" ->
        cleanId?.let { DeepLinkDestination.Project(it) }
      "community", "communities" -> cleanId?.let { DeepLinkDestination.Community(it) }
      "conversation",
      "conversations",
      "message",
      "messages",
      "message_received",
      "message_request",
      "chat",
      "dm",
      "direct_message",
      -> (cleanConvId ?: cleanId)?.let { DeepLinkDestination.Conversation(it) } ?: DeepLinkDestination.Notifications
      "support", "contribution", "receipt" ->
        cleanId?.let { DeepLinkDestination.SupportReceipt(it) }
      "follow_request" -> DeepLinkDestination.FollowRequests
      else -> cleanConvId?.let { DeepLinkDestination.Conversation(it) } ?: DeepLinkDestination.Notifications
    }
  }

  fun fromIntent(intent: Intent?): DeepLinkDestination? {
    if (intent == null) return null

    val targetType = intent.firstNonBlankExtra(EXTRA_TARGET_TYPE, "targetType", "target_type")
    val targetId = intent.firstNonBlankExtra(EXTRA_TARGET_ID, "targetId", "target_id")
    val notifType = intent.firstNonBlankExtra(EXTRA_NOTIFICATION_TYPE, "type", "notificationType", "notification_type")
    val convId = intent.firstNonBlankExtra(EXTRA_CONVERSATION_ID, "conversationId", "conversation_id")

    if (targetType != null || targetId != null || notifType != null || convId != null) {
      return fromTarget(
        targetType = targetType,
        targetId = targetId,
        notificationType = notifType,
        conversationId = convId,
      )
    }

    val routeHint = intent.firstNonBlankExtra(EXTRA_ROUTE_HINT, "routeHint", "route_hint", "link", "url")
    if (routeHint != null) {
      fromUri(Uri.parse(routeHint))?.let { return it }
    }

    val uri: Uri = intent.data ?: return null
    return fromUri(uri)
  }

  internal fun fromUri(uri: Uri): DeepLinkDestination? {
    val rawSegments = uri.pathSegments.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
    val hostLower = uri.host?.trim()?.lowercase().orEmpty()
    val schemeLower = uri.scheme?.trim()?.lowercase().orEmpty()

    // Support devsphere://posts/<id> in addition to devsphere://app/posts/<id> and https://devsphereio.netlify.app/posts/<id>
    val segments = if (schemeLower == "devsphere" && hostLower.isNotBlank() && hostLower != "app") {
      listOf(hostLower) + rawSegments
    } else {
      rawSegments
    }

    val normalizedSegments = when {
      segments.firstOrNull()?.equals("app", ignoreCase = true) == true -> segments.drop(1)
      segments.firstOrNull()?.equals("share", ignoreCase = true) == true -> segments.drop(1)
      else -> segments
    }

    val rawFirst = normalizedSegments.firstOrNull()
    if (rawFirst != null) {
      if (rawFirst.startsWith("@") && rawFirst.length > 1) {
        val username = rawFirst.removePrefix("@").takeIf { SAFE_ID_REGEX.matches(it) }
        return username?.let { DeepLinkDestination.Profile(it) }
      }

      val resource = rawFirst.lowercase()
      if (resource == "integrations" &&
        normalizedSegments.getOrNull(1)?.equals("github", ignoreCase = true) == true &&
        normalizedSegments.getOrNull(2)?.equals("callback", ignoreCase = true) == true
      ) {
        return DeepLinkDestination.GitHubOAuthCallback(
          code = uri.getQueryParameter("code")?.trim()?.takeIf { it.isNotBlank() },
          state = uri.getQueryParameter("state")?.trim()?.takeIf { it.isNotBlank() },
          status = uri.getQueryParameter("status")?.trim()?.takeIf { it.isNotBlank() },
          error = uri.getQueryParameter("error")?.trim()?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("error_description")?.trim()?.takeIf { it.isNotBlank() },
        )
      }
      if (resource == "integrations" &&
        normalizedSegments.getOrNull(1)?.let { it.equals("google-drive", true) || it.equals("google_drive", true) } == true &&
        normalizedSegments.getOrNull(2)?.equals("callback", ignoreCase = true) == true
      ) {
        return DeepLinkDestination.GoogleDriveOAuthCallback(
          code = uri.getQueryParameter("code")?.trim()?.takeIf { it.isNotBlank() },
          state = uri.getQueryParameter("state")?.trim()?.takeIf { it.isNotBlank() },
          status = uri.getQueryParameter("status")?.trim()?.takeIf { it.isNotBlank() },
          error = uri.getQueryParameter("error")?.trim()?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("error_description")?.trim()?.takeIf { it.isNotBlank() },
        )
      }

      val rawId = normalizedSegments.getOrNull(1)?.removePrefix("@")
      val id = rawId?.takeIf { SAFE_ID_REGEX.matches(it) }
        ?: uri.getQueryParameter("id")?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }

      val resolved = when (resource) {
        "posts", "post", "p" -> id?.let { DeepLinkDestination.Post(it) }
        "profiles", "profile", "u", "user", "users", "developer", "developers" -> id?.let { DeepLinkDestination.Profile(it) }
        "projects", "project" -> id?.let { DeepLinkDestination.Project(it) }
        "communities", "community", "c" -> id?.let { DeepLinkDestination.Community(it) }
        "conversations", "conversation", "messages", "message", "chat", "dm" ->
          id?.let { DeepLinkDestination.Conversation(it) }
        "support", "receipts" -> id?.let { DeepLinkDestination.SupportReceipt(it) }
        "notifications" -> DeepLinkDestination.Notifications
        "follow-requests", "follow_requests" -> DeepLinkDestination.FollowRequests
        else -> null
      }
      if (resolved != null) return resolved
    }

    uri.getQueryParameter("postId")?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
      ?.let { return DeepLinkDestination.Post(it) }
    uri.getQueryParameter("username")?.trim()?.removePrefix("@")?.takeIf { SAFE_ID_REGEX.matches(it) }
      ?.let { return DeepLinkDestination.Profile(it) }
    uri.getQueryParameter("projectId")?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
      ?.let { return DeepLinkDestination.Project(it) }
    uri.getQueryParameter("communityId")?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
      ?.let { return DeepLinkDestination.Community(it) }
    uri.getQueryParameter("conversationId")?.trim()?.takeIf { SAFE_ID_REGEX.matches(it) }
      ?.let { return DeepLinkDestination.Conversation(it) }

    return null
  }

  private fun Intent.firstNonBlankExtra(vararg keys: String): String? {
    for (key in keys) {
      val value = getStringExtra(key)?.trim()
      if (!value.isNullOrBlank()) return value
    }
    return null
  }

  const val EXTRA_NOTIFICATION_ID = "devsphere_notification_id"
  const val EXTRA_NOTIFICATION_TYPE = "devsphere_notification_type"
  const val EXTRA_TARGET_TYPE = "devsphere_target_type"
  const val EXTRA_TARGET_ID = "devsphere_target_id"
  const val EXTRA_CONVERSATION_ID = "devsphere_conversation_id"
  const val EXTRA_ROUTE_HINT = "devsphere_route_hint"
}
