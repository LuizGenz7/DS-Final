package com.example.feature.notifications

import com.example.core.common.AppResult
import com.example.core.common.TimeUtils
import com.example.core.database.NotificationDao
import com.example.core.database.NotificationEntity
import com.example.core.database.toEntity
import com.example.core.network.DevSphereApiService
import com.example.core.network.NotificationPreferencesDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class NotificationRepository(
  private val api: DevSphereApiService,
  private val dao: NotificationDao,
  private val tokenStorage: AuthSessionStorage,
) {

  fun observeNotifications(): Flow<List<NotificationEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeNotifications(meta.accountId)
    }

  fun observeUnreadCount(): Flow<Int> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(0) else dao.observeUnreadCount(meta.accountId)
    }

  suspend fun refreshNotifications(cursor: String? = null): AppResult<String?> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(null)
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.listNotifications(cursor = cursor) }
    return when (res) {
      is AppResult.Success -> {
        if (cursor == null) {
          dao.clearNotificationsForAccount(accountId)
        }
        dao.upsertNotifications(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshUnreadCount(): AppResult<Int> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(0)
    return when (val res = safeApiCall { api.getUnreadNotificationCount() }) {
      is AppResult.Success -> AppResult.Success(res.data.unreadCount)
      is AppResult.Error -> res
    }
  }

  suspend fun markRead(notificationId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    dao.markRead(accountId, notificationId, TimeUtils.nowIsoUtc())
    return when (val res = safeApiCall { api.markNotificationRead(notificationId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
  }

  suspend fun markAllRead(): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    dao.markAllRead(accountId, TimeUtils.nowIsoUtc())
    return when (val res = safeApiCall { api.markAllNotificationsRead() }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
  }

  suspend fun deleteNotification(notificationId: String): AppResult<Unit> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.deleteNotification(notificationId) }
    return when (res) {
      is AppResult.Success -> {
        dao.deleteNotification(accountId, notificationId)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun getPreferences(): AppResult<NotificationPreferencesDto> =
    safeApiCall { api.getNotificationPreferences() }

  suspend fun savePreferences(prefs: NotificationPreferencesDto): AppResult<NotificationPreferencesDto> =
    safeApiCall { api.updateNotificationPreferences(prefs) }
}
