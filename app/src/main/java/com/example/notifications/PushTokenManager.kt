package com.example.notifications

import android.content.Context
import com.example.BuildConfig
import com.example.core.network.DevSphereApiService
import com.example.core.network.PushTokenRefreshRequestDto
import com.example.core.network.PushTokenRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class PushTokenManager(
  private val context: Context?,
  private val apiService: DevSphereApiService,
  private val tokenStorage: AuthSessionStorage,
) {

  suspend fun registerCurrentTokenIfAvailable() {
    if (!tokenStorage.hasActiveSession()) return
    val fcmToken = fetchFcmTokenSafely() ?: return
    val deviceId = tokenStorage.getOrCreateDeviceId()
    safeApiCall {
      apiService.registerPushToken(
        PushTokenRequestDto(
          deviceId = deviceId,
          platform = "android",
          provider = "fcm",
          token = fcmToken,
          appVersion = BuildConfig.VERSION_NAME,
          locale = Locale.getDefault().language,
          timezone = TimeZone.getDefault().id,
        ),
      )
    }
  }

  suspend fun onTokenRefreshed(newToken: String) {
    if (!tokenStorage.hasActiveSession() || newToken.isBlank()) return
    val deviceId = tokenStorage.getOrCreateDeviceId()
    safeApiCall {
      apiService.refreshPushToken(
        PushTokenRefreshRequestDto(
          deviceId = deviceId,
          token = newToken,
        ),
      )
    }
  }

  suspend fun unregisterOnLogout() {
    val deviceId = tokenStorage.getOrCreateDeviceId()
    runCatching {
      safeApiCall { apiService.unregisterDevice(deviceId) }
    }
  }

  private suspend fun fetchFcmTokenSafely(): String? {
    val appContext = context ?: return null
    val hasFirebase = runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
    if (!hasFirebase) return null

    return suspendCancellableCoroutine { cont ->
      runCatching {
        FirebaseMessaging.getInstance().token
          .addOnCompleteListener { task ->
            if (!cont.isCompleted) {
              val token = if (task.isSuccessful) task.result else null
              cont.resume(token)
            }
          }
      }.onFailure {
        if (!cont.isCompleted) cont.resume(null)
      }
    }
  }
}
