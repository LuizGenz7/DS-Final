package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

object NotificationChannels {
  const val MESSAGES = "devsphere_messages"
  const val SOCIAL_ACTIVITY = "devsphere_social_activity"
  const val PROJECTS = "devsphere_projects"
  const val COMMUNITIES = "devsphere_communities"
  const val SYSTEM_SECURITY = "devsphere_system_security"

  fun createAll(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val channels = listOf(
      NotificationChannel(
        MESSAGES,
        "Direct Messages",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "New direct messages and message requests"
      },
      NotificationChannel(
        SOCIAL_ACTIVITY,
        "Social Activity",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Followers, likes, comments, replies, and mentions"
      },
      NotificationChannel(
        PROJECTS,
        "Projects & Collaboration",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Contribution applications, invitations, discussions, and project updates"
      },
      NotificationChannel(
        COMMUNITIES,
        "Communities",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Community invitations, join approvals, and discussions"
      },
      NotificationChannel(
        SYSTEM_SECURITY,
        "Security & Account",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Security notices, support payment receipts, and platform updates"
      },
    )
    manager.createNotificationChannels(channels)
  }

  fun channelForType(type: String?): String = when (type?.lowercase()) {
    "message_received", "message_request", "message" -> MESSAGES
    "project_application", "project_application_decision", "project_invitation",
    "project_update", "project_discussion", "project_role_changed" -> PROJECTS
    "community_invitation", "community_join_request", "community_join_approved",
    "community_post", "community_activity" -> COMMUNITIES
    "security_alert", "support_payment", "system_announcement" -> SYSTEM_SECURITY
    else -> SOCIAL_ACTIVITY
  }
}
