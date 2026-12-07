package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.DevSphereApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DirectReplyReceiver : BroadcastReceiver() {

  private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onReceive(context: Context, intent: Intent) {
    val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID) ?: return
    val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0)
    
    val remoteInput = RemoteInput.getResultsFromIntent(intent) ?: return
    val replyText = remoteInput.getCharSequence(KEY_TEXT_REPLY)?.toString()?.trim() ?: return
    if (replyText.isBlank()) return

    val app = context.applicationContext as? DevSphereApplication ?: return
    val container = app.appContainer
    val sessionStorage = container.sessionStorage
    if (!sessionStorage.hasActiveSession()) return

    receiverScope.launch {
      val res = container.messagingRepository.sendMessage(
        conversationId = conversationId,
        text = replyText,
      )

      if (res is com.example.core.common.AppResult.Success) {
        val updatedNotification = NotificationCompat.Builder(context, NotificationChannels.MESSAGES)
          .setSmallIcon(com.example.R.drawable.ic_notification)
          .setContentTitle("Reply sent")
          .setContentText(replyText)
          .setAutoCancel(true)
          .build()

        NotificationManagerCompat.from(context).notify(notificationId, updatedNotification)
      }
    }
  }

  companion object {
    const val KEY_TEXT_REPLY = "key_text_reply"
    const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  }
}
