package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.DevSphereApplication
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DevSphereMessagingService : FirebaseMessagingService() {

  private val serviceScope = CoroutineScope(Dispatchers.IO)

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    val app = applicationContext as? DevSphereApplication ?: return
    serviceScope.launch {
      app.appContainer.pushTokenManager.onTokenRefreshed(token)
    }
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)
    val app = applicationContext as? DevSphereApplication ?: return
    val sessionStorage = app.appContainer.sessionStorage
    if (!sessionStorage.hasActiveSession()) return

    val data = message.data
    val targetAccountId = data["recipientUserId"]
    if (!targetAccountId.isNullOrBlank() && targetAccountId != sessionStorage.getCurrentAccountId()) {
      // Ignore notifications intended for a different logged-out account
      return
    }

    val notificationId = data["notificationId"] ?: message.messageId ?: UUID.randomUUID().toString()
    val type = data["type"] ?: data["notificationType"] ?: "activity"
    val rawTargetType = data["targetType"] ?: data["target_type"]
    val rawTargetId = data["targetId"] ?: data["target_id"] ?: ""
    val explicitConvId = data["conversationId"] ?: data["conversation_id"] ?: ""

    val isMessagingPush = explicitConvId.isNotBlank() ||
      type.lowercase() in MESSAGING_TYPES ||
      rawTargetType?.lowercase() in MESSAGING_TYPES
    val resolvedConvId = explicitConvId.ifBlank { if (isMessagingPush) rawTargetId else "" }

    if (isMessagingPush) {
      serviceScope.launch {
        app.appContainer.messagingRepository.refreshConversations()
        if (resolvedConvId.isNotBlank()) {
          app.appContainer.messagingRepository.refreshMessages(resolvedConvId)
        }
        if (type.equals("message_request", ignoreCase = true) ||
          rawTargetType.equals("message_request", ignoreCase = true)
        ) {
          app.appContainer.messagingRepository.refreshMessageRequests()
        }
      }
    }

    val targetType = if (isMessagingPush && resolvedConvId.isNotBlank()) {
      "conversation"
    } else {
      rawTargetType ?: type
    }
    val targetId = if (isMessagingPush && resolvedConvId.isNotBlank()) {
      resolvedConvId
    } else {
      rawTargetId
    }

    val title = data["title"] ?: message.notification?.title ?: getString(R.string.app_name)
    // Safe fallback text: do not display sensitive raw DM text if omitted by privacy policy
    val body = data["body"] ?: message.notification?.body ?: "You have a new update in DevSphere."

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }

    NotificationChannels.createAll(this)
    val channelId = NotificationChannels.channelForType(type)

    val intent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(DeepLinkParser.EXTRA_NOTIFICATION_ID, notificationId)
      putExtra(DeepLinkParser.EXTRA_NOTIFICATION_TYPE, type)
      putExtra(DeepLinkParser.EXTRA_TARGET_TYPE, targetType)
      putExtra(DeepLinkParser.EXTRA_TARGET_ID, targetId)
      if (resolvedConvId.isNotBlank()) {
        putExtra(DeepLinkParser.EXTRA_CONVERSATION_ID, resolvedConvId)
      }
    }

    val pendingIntent = PendingIntent.getActivity(
      this,
      notificationId.hashCode(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notificationBuilder = NotificationCompat.Builder(this, channelId)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(title)
      .setContentText(body)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setCategory(NotificationCompat.CATEGORY_MESSAGE)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setDefaults(NotificationCompat.DEFAULT_ALL)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)

    if (isMessagingPush && resolvedConvId.isNotBlank()) {
      val replyIntent = Intent(this, DirectReplyReceiver::class.java).apply {
        putExtra(DirectReplyReceiver.EXTRA_CONVERSATION_ID, resolvedConvId)
        putExtra(DirectReplyReceiver.EXTRA_NOTIFICATION_ID, notificationId.hashCode())
      }
      val replyPendingIntent = PendingIntent.getBroadcast(
        this,
        notificationId.hashCode() + 1,
        replyIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
      )

      val remoteInput = androidx.core.app.RemoteInput.Builder(DirectReplyReceiver.KEY_TEXT_REPLY)
        .setLabel("Reply...")
        .build()

      val replyAction = NotificationCompat.Action.Builder(
        R.drawable.ic_notification,
        "Reply",
        replyPendingIntent,
      )
        .addRemoteInput(remoteInput)
        .setAllowGeneratedReplies(true)
        .build()

      notificationBuilder.addAction(replyAction)
    }

    val notification = notificationBuilder.build()

    NotificationManagerCompat.from(this).notify(notificationId.hashCode(), notification)
  }

  private companion object {
    val MESSAGING_TYPES = setOf(
      "conversation",
      "conversations",
      "message",
      "messages",
      "message_received",
      "message_request",
      "chat",
      "dm",
      "direct_message",
    )
  }
}
