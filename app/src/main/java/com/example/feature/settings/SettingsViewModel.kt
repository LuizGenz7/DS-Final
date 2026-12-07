package com.example.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.common.ThemeMode
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.datastore.DriveBackupPreferences
import com.example.core.datastore.PreferencesRepository
import com.example.core.datastore.UserSettings
import com.example.core.network.GitHubIntegrationStatusDto
import com.example.core.network.GoogleDriveIntegrationStatusDto
import com.example.core.network.LegalDocumentDto
import com.example.core.network.SessionInfoDto
import com.example.core.sync.OutboxManager
import com.example.feature.auth.AuthRepository
import com.example.feature.drive.DriveBackupScheduler
import com.example.feature.drive.GoogleDriveRepository
import com.example.feature.ide.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
  val loadingSessions: Boolean = false,
  val sessions: List<SessionInfoDto> = emptyList(),
  val loadingLegal: Boolean = false,
  val legalDocuments: List<LegalDocumentDto> = emptyList(),
  val loggingOut: Boolean = false,
  val githubBusy: Boolean = false,
  val driveBusy: Boolean = false,
  val errorMessage: String? = null,
)

class SettingsViewModel(
  private val settingsRepository: SettingsRepository,
  private val preferencesRepository: PreferencesRepository,
  private val authRepository: AuthRepository,
  private val outboxManager: OutboxManager,
  private val googleDriveRepository: GoogleDriveRepository? = null,
  private val workspaceRepository: WorkspaceRepository? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SettingsUiState())
  val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

  val userSettings: StateFlow<UserSettings> = preferencesRepository.settings
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

  val pendingOutboxCount: StateFlow<Int> = outboxManager.observePendingCount()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val gitHubStatus: StateFlow<GitHubIntegrationStatusDto> = settingsRepository.observeGitHubStatus()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GitHubIntegrationStatusDto(connected = false))

  val driveStatus: StateFlow<GoogleDriveIntegrationStatusDto> = (
    googleDriveRepository?.observeDriveStatus()
      ?: kotlinx.coroutines.flow.flowOf(GoogleDriveIntegrationStatusDto(connected = false))
    )
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoogleDriveIntegrationStatusDto(connected = false))

  val driveBackupPrefs: StateFlow<DriveBackupPreferences> = preferencesRepository.driveBackupPreferences
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DriveBackupPreferences())

  val driveProjects: StateFlow<List<WorkspaceProjectEntity>> = (
    workspaceRepository?.observeProjects()
      ?: kotlinx.coroutines.flow.flowOf(emptyList())
    )
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  fun refreshGitHubStatus() {
    if (!authRepository.hasActiveSession()) return
    viewModelScope.launch {
      _uiState.update { it.copy(githubBusy = true) }
      try {
        settingsRepository.refreshGitHubIntegrationStatus()
      } finally {
        _uiState.update { it.copy(githubBusy = false) }
      }
    }
  }

  fun connectGitHubOAuth(
    onLaunchUrl: (String) -> Unit,
    onNotice: (String) -> Unit,
  ) {
    if (!authRepository.hasActiveSession()) {
      onNotice("Sign in to your DevSphere account to link GitHub.")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(githubBusy = true, errorMessage = null) }
      try {
        when (val res = settingsRepository.startGitHubOAuth()) {
          is AppResult.Success -> {
            val url = res.data.authorizeUrl.trim()
            if (url.startsWith("https://") || url.startsWith("http://")) {
              onLaunchUrl(url)
            } else {
              onNotice("GitHub authorization URL was not returned by server.")
            }
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to start GitHub authorization.")
      } finally {
        _uiState.update { it.copy(githubBusy = false) }
      }
    }
  }

  fun disconnectGitHub(onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(githubBusy = true) }
      try {
        when (val res = settingsRepository.disconnectGitHubIntegration()) {
          is AppResult.Success -> onNotice("GitHub account disconnected.")
          is AppResult.Error -> onNotice("Disconnected locally (${res.message}).")
        }
      } finally {
        _uiState.update { it.copy(githubBusy = false) }
      }
    }
  }

  fun refreshDriveStatus() {
    val repo = googleDriveRepository ?: return
    if (!authRepository.hasActiveSession()) return
    viewModelScope.launch {
      _uiState.update { it.copy(driveBusy = true) }
      try {
        repo.refreshDriveStatus()
      } finally {
        _uiState.update { it.copy(driveBusy = false) }
      }
    }
  }

  fun connectGoogleDriveOAuth(
    loginHint: String? = null,
    onLaunchUrl: (String) -> Unit,
    onNotice: (String) -> Unit,
  ) {
    val repo = googleDriveRepository ?: return
    if (!authRepository.hasActiveSession()) {
      onNotice("Sign in to your DevSphere account to link Google Drive.")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(driveBusy = true, errorMessage = null) }
      try {
        when (val res = repo.startGoogleDriveOAuth(loginHint = loginHint)) {
          is AppResult.Success -> {
            val url = res.data.authorizeUrl.trim()
            if (url.startsWith("https://") || url.startsWith("http://")) {
              onLaunchUrl(url)
            } else {
              onNotice("Google Drive authorization URL was not returned by server.")
            }
          }
          is AppResult.Error -> onNotice(res.message)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Failed to start Google Drive authorization.")
      } finally {
        _uiState.update { it.copy(driveBusy = false) }
      }
    }
  }

  fun disconnectGoogleDrive(context: Context, onNotice: (String) -> Unit) {
    val repo = googleDriveRepository ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(driveBusy = true) }
      try {
        val updatedPrefs = preferencesRepository.updateDriveBackupPreferences {
          it.copy(autoBackupEnabled = false)
        }
        DriveBackupScheduler.scheduleOrCancel(context, updatedPrefs)
        when (val res = repo.disconnectGoogleDrive()) {
          is AppResult.Success -> onNotice("Google Drive account disconnected and access revoked.")
          is AppResult.Error -> onNotice("Disconnected locally (${res.message}).")
        }
      } finally {
        _uiState.update { it.copy(driveBusy = false) }
      }
    }
  }

  fun setDriveAutoBackup(enabled: Boolean, context: Context, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      val updated = preferencesRepository.updateDriveBackupPreferences {
        it.copy(autoBackupEnabled = enabled)
      }
      DriveBackupScheduler.scheduleOrCancel(context, updated)
      onNotice(
        if (enabled) "Scheduled Google Drive backups enabled (every ${updated.backupIntervalHours}h)."
        else "Scheduled Google Drive backups paused.",
      )
    }
  }

  fun setDriveBackupInterval(hours: Int, context: Context) {
    viewModelScope.launch {
      val updated = preferencesRepository.updateDriveBackupPreferences {
        it.copy(backupIntervalHours = hours)
      }
      DriveBackupScheduler.scheduleOrCancel(context, updated)
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun setReduceTransparency(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setReduceTransparency(enabled) }
  }

  fun setReduceMotion(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setReduceMotion(enabled) }
  }

  fun setDataSaver(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setDataSaver(enabled) }
  }

  fun syncPendingNow(onNotice: (String) -> Unit) {
    outboxManager.scheduleSync()
    onNotice("Background sync triggered")
  }

  fun clearCachedContent(onNotice: (String) -> Unit) {
    viewModelScope.launch {
      settingsRepository.clearCachedContentSafely()
      onNotice("Cached feeds & media cleared safely")
    }
  }

  fun loadSessions() {
    if (!authRepository.hasActiveSession()) {
      _uiState.update { it.copy(loadingSessions = false) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(loadingSessions = true, errorMessage = null) }
      try {
        when (val res = authRepository.listSessions()) {
          is AppResult.Success -> _uiState.update { it.copy(loadingSessions = false, sessions = res.data) }
          is AppResult.Error -> _uiState.update { it.copy(loadingSessions = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loadingSessions = false, errorMessage = t.localizedMessage ?: "Failed to load sessions.") }
      } finally {
        _uiState.update { it.copy(loadingSessions = false) }
      }
    }
  }

  fun revokeSession(sessionId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = authRepository.revokeSession(sessionId)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(sessions = it.sessions.filterNot { s -> s.id == sessionId }) }
          onNotice("Session revoked")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun logout(onSignedOut: () -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(loggingOut = true) }
      try {
        authRepository.logout()
        onSignedOut()
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
        onSignedOut()
      } finally {
        _uiState.update { it.copy(loggingOut = false) }
      }
    }
  }

  fun logoutAll(onSignedOut: () -> Unit, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(loggingOut = true) }
      try {
        val res = authRepository.logoutAll()
        if (res is AppResult.Error) onNotice(res.message)
        onSignedOut()
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        onNotice(t.localizedMessage ?: "Sign out completed locally.")
        onSignedOut()
      } finally {
        _uiState.update { it.copy(loggingOut = false) }
      }
    }
  }

  fun loadLegalDocuments() {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingLegal = true, errorMessage = null) }
      try {
        when (val res = settingsRepository.getLegalDocuments()) {
          is AppResult.Success -> _uiState.update { it.copy(loadingLegal = false, legalDocuments = res.data) }
          is AppResult.Error -> _uiState.update { it.copy(loadingLegal = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loadingLegal = false, errorMessage = t.localizedMessage ?: "Failed to load legal documents.") }
      } finally {
        _uiState.update { it.copy(loadingLegal = false) }
      }
    }
  }
}
