package com.example.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.NotificationEntity
import com.example.core.network.NotificationPreferencesDto
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class NotificationsUiState(
  val refreshing: Boolean = false,
  val prefsLoading: Boolean = false,
  val prefsSaving: Boolean = false,
  val preferences: NotificationPreferencesDto = NotificationPreferencesDto(),
  val errorMessage: String? = null,
)

class NotificationsViewModel(
  private val repository: NotificationRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(NotificationsUiState())
  val uiState: StateFlow<NotificationsUiState> = _uiState.asStateFlow()

  val notifications: StateFlow<List<NotificationEntity>> = repository.observeNotifications()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val unreadCount: StateFlow<Int> = repository.observeUnreadCount()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  init {
    refresh()
    viewModelScope.launch {
      while (true) {
        delay(20_000L)
        repository.refreshNotifications()
      }
    }
  }

  fun refresh() {
    viewModelScope.launch {
      _uiState.update { it.copy(refreshing = true, errorMessage = null) }
      try {
        val res = repository.refreshNotifications()
        _uiState.update {
          it.copy(
            refreshing = false,
            errorMessage = (res as? AppResult.Error)?.message,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            refreshing = false,
            errorMessage = t.localizedMessage ?: "Failed to load notifications.",
          )
        }
      } finally {
        _uiState.update { it.copy(refreshing = false) }
      }
    }
  }

  fun openNotification(
    item: NotificationEntity,
    onNavigate: (DeepLinkDestination) -> Unit,
  ) {
    viewModelScope.launch {
      if (item.readAt.isNullOrBlank()) {
        repository.markRead(item.id)
      }
    }
    val dest = DeepLinkParser.fromTarget(item.targetType, item.targetId, item.type)
    if (dest != null) {
      onNavigate(dest)
    }
  }

  fun markAllRead(onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.markAllRead()) {
        is AppResult.Success -> onNotice("All notifications marked read")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun deleteNotification(notificationId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.deleteNotification(notificationId)) {
        is AppResult.Success -> onNotice("Notification dismissed")
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun loadPreferences() {
    viewModelScope.launch {
      _uiState.update { it.copy(prefsLoading = true) }
      try {
        when (val res = repository.getPreferences()) {
          is AppResult.Success -> _uiState.update { it.copy(prefsLoading = false, preferences = res.data) }
          is AppResult.Error -> _uiState.update { it.copy(prefsLoading = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(prefsLoading = false, errorMessage = t.localizedMessage ?: "Failed to load preferences.") }
      } finally {
        _uiState.update { it.copy(prefsLoading = false) }
      }
    }
  }

  fun updatePreferences(updated: NotificationPreferencesDto, onNotice: (String) -> Unit) {
    _uiState.update { it.copy(preferences = updated) }
    viewModelScope.launch {
      _uiState.update { it.copy(prefsSaving = true) }
      try {
        when (val res = repository.savePreferences(updated)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(prefsSaving = false, preferences = res.data) }
            onNotice("Preferences saved")
          }
          is AppResult.Error -> {
            _uiState.update { it.copy(prefsSaving = false) }
            onNotice(res.message)
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to save preferences.")
      } finally {
        _uiState.update { it.copy(prefsSaving = false) }
      }
    }
  }
}
