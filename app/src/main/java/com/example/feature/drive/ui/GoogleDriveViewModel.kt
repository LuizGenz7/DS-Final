package com.example.feature.drive.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.DriveBackupRecordEntity
import com.example.core.database.DriveSyncBindingEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.datastore.DriveBackupPreferences
import com.example.core.network.DriveBreadcrumbDto
import com.example.core.network.DriveFileContentDto
import com.example.core.network.DriveFileDto
import com.example.core.network.DrivePermissionsListDto
import com.example.core.network.GoogleDriveIntegrationStatusDto
import com.example.feature.auth.AuthRepository
import com.example.feature.drive.ConflictResolution
import com.example.feature.drive.DriveBackupScheduler
import com.example.feature.drive.DriveSecurityFilter
import com.example.feature.drive.GoogleDriveRepository
import com.example.feature.drive.SyncPlanSummary
import com.example.feature.ide.WorkspaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DriveBrowseFilter(val label: String, val mimeType: String?) {
  ALL("All", null),
  FOLDERS("Folders", GoogleDriveRepository.MIME_FOLDER),
  DOCS("Docs", GoogleDriveRepository.MIME_GOOGLE_DOC),
  SHEETS("Sheets", GoogleDriveRepository.MIME_GOOGLE_SHEET),
  SLIDES("Slides", GoogleDriveRepository.MIME_GOOGLE_SLIDE),
}

data class PendingBackupConfirmation(
  val backupName: String,
  val folderId: String?,
  val folderName: String?,
  val existingBackup: DriveBackupRecordEntity,
)

data class GoogleDriveUiState(
  val activeTab: Int = 0, // 0 Browse, 1 Workspace Docs, 2 Backups, 3 Sync
  val currentFolderId: String? = null,
  val breadcrumbs: List<DriveBreadcrumbDto> = listOf(DriveBreadcrumbDto(id = "", name = "My Drive")),
  val files: List<DriveFileDto> = emptyList(),
  val searchQuery: String = "",
  val browseFilter: DriveBrowseFilter = DriveBrowseFilter.ALL,
  val sharedOnly: Boolean = false,
  val selectedProjectId: String? = null,
  val loadingFiles: Boolean = false,
  val loadingBackups: Boolean = false,
  val working: Boolean = false,
  val oauthBusy: Boolean = false,
  val previewFile: DriveFileDto? = null,
  val previewContent: DriveFileContentDto? = null,
  val loadingPreview: Boolean = false,
  val permissionsFile: DriveFileDto? = null,
  val permissionsList: DrivePermissionsListDto? = null,
  val loadingPermissions: Boolean = false,
  val pendingBackupOverwrite: PendingBackupConfirmation? = null,
  val syncPlan: SyncPlanSummary? = null,
  val conflictResolutions: Map<String, ConflictResolution> = emptyMap(),
  val syncProgressText: String? = null,
  val syncProgressFraction: Float = 0f,
  val bannerNotice: String? = null,
  val errorMessage: String? = null,
)

class GoogleDriveViewModel(
  initialProjectId: String?,
  initialTab: Int,
  private val driveRepository: GoogleDriveRepository,
  private val workspaceRepository: WorkspaceRepository,
  private val authRepository: AuthRepository,
  private val appContext: Context,
) : ViewModel() {

  private val _uiState = MutableStateFlow(
    GoogleDriveUiState(
      activeTab = initialTab.coerceIn(0, 3),
      selectedProjectId = initialProjectId?.takeIf { it.isNotBlank() },
    ),
  )
  val uiState: StateFlow<GoogleDriveUiState> = _uiState.asStateFlow()

  private val selectedProjectFlow = MutableStateFlow(initialProjectId?.takeIf { it.isNotBlank() })

  val driveStatus: StateFlow<GoogleDriveIntegrationStatusDto> = driveRepository.observeDriveStatus()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoogleDriveIntegrationStatusDto(connected = false))

  val projects: StateFlow<List<WorkspaceProjectEntity>> = workspaceRepository.observeProjects()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val backupPrefs: StateFlow<DriveBackupPreferences> = driveRepository.observeBackupPreferences()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DriveBackupPreferences())

  val backups: StateFlow<List<DriveBackupRecordEntity>> = selectedProjectFlow
    .flatMapLatest { projectId -> driveRepository.observeBackups(projectId) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val syncBinding: StateFlow<DriveSyncBindingEntity?> = selectedProjectFlow
    .flatMapLatest { projectId ->
      if (projectId.isNullOrBlank()) flowOf(null) else driveRepository.observeSyncBinding(projectId)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val selectedProjectFiles: StateFlow<List<WorkspaceFileEntity>> = selectedProjectFlow
    .flatMapLatest { projectId ->
      if (projectId.isNullOrBlank()) flowOf(emptyList()) else workspaceRepository.observeFiles(projectId)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val selectedProjectFolders: StateFlow<List<String>> = selectedProjectFiles
    .map { files ->
      val explicitDirs = files
        .filter { it.isDirectory && !DriveSecurityFilter.isBuildOrVendorPath(it.path) }
        .map { it.path.trim().trim('/') }
      val parentDirs = files
        .filter { !it.isDirectory && !DriveSecurityFilter.isSensitiveFilePath(it.path) && !DriveSecurityFilter.isBuildOrVendorPath(it.path) }
        .mapNotNull { it.parentPath.trim().trim('/').takeIf(String::isNotBlank) }
      (explicitDirs + parentDirs).distinct().sorted()
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  init {
    viewModelScope.launch {
      workspaceRepository.observeProjects().collect { list ->
        val current = _uiState.value.selectedProjectId
        if (current.isNullOrBlank() && list.isNotEmpty()) {
          selectProject(list.first().id)
        }
      }
    }
    refreshAll()
  }

  fun selectTab(index: Int) {
    _uiState.update { it.copy(activeTab = index.coerceIn(0, 3)) }
    if (index == 1 && _uiState.value.files.isEmpty()) {
      loadFolder(null)
    }
    if (index == 2) {
      refreshBackups()
    }
  }

  fun selectProject(projectId: String?) {
    val clean = projectId?.takeIf { it.isNotBlank() }
    selectedProjectFlow.value = clean
    _uiState.update {
      it.copy(
        selectedProjectId = clean,
        syncPlan = null,
        conflictResolutions = emptyMap(),
      )
    }
    refreshBackups()
  }

  fun clearBanner() = _uiState.update { it.copy(bannerNotice = null) }
  fun clearError() = _uiState.update { it.copy(errorMessage = null) }

  fun refreshAll() {
    viewModelScope.launch {
      if (authRepository.hasActiveSession()) {
        val statusRes = driveRepository.refreshDriveStatus()
        if (statusRes is AppResult.Success && statusRes.data.connected && !statusRes.data.authExpired) {
          loadFolder(_uiState.value.currentFolderId)
          refreshBackups()
        }
      }
    }
  }

  // ==================== OAUTH ====================

  fun startOAuth(loginHint: String?, onLaunchUrl: (String) -> Unit) {
    if (!authRepository.hasActiveSession()) {
      _uiState.update { it.copy(bannerNotice = "Sign in to DevSphere before connecting Google Drive.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(oauthBusy = true, errorMessage = null) }
      try {
        when (val res = driveRepository.startGoogleDriveOAuth(loginHint = loginHint)) {
          is AppResult.Success -> {
            val url = res.data.authorizeUrl.trim()
            if (url.startsWith("https://") || url.startsWith("http://")) {
              onLaunchUrl(url)
            } else {
              _uiState.update { it.copy(errorMessage = "Google OAuth URL was not provided by the server.") }
            }
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(errorMessage = t.localizedMessage ?: "Failed to start Google Drive authorization.") }
      } finally {
        _uiState.update { it.copy(oauthBusy = false) }
      }
    }
  }

  fun disconnectDrive() {
    viewModelScope.launch {
      _uiState.update { it.copy(oauthBusy = true) }
      try {
        val updated = driveRepository.updateBackupPreferences { it.copy(autoBackupEnabled = false) }
        DriveBackupScheduler.scheduleOrCancel(appContext, updated)
        when (val res = driveRepository.disconnectGoogleDrive()) {
          is AppResult.Success -> _uiState.update {
            it.copy(
              files = emptyList(),
              syncPlan = null,
              bannerNotice = "Google Drive disconnected and authorization revoked.",
            )
          }
          is AppResult.Error -> _uiState.update { it.copy(bannerNotice = "Disconnected locally (${res.message}).") }
        }
      } finally {
        _uiState.update { it.copy(oauthBusy = false) }
      }
    }
  }

  // ==================== FILE BROWSING & WORKSPACE ====================

  fun updateSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun setBrowseFilter(filter: DriveBrowseFilter) {
    _uiState.update { it.copy(browseFilter = filter) }
    loadFolder(_uiState.value.currentFolderId)
  }

  fun toggleSharedOnly() {
    _uiState.update { it.copy(sharedOnly = !it.sharedOnly) }
  }

  fun loadFolder(folderId: String? = _uiState.value.currentFolderId) {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingFiles = true, errorMessage = null, currentFolderId = folderId) }
      try {
        val st = _uiState.value
        val res = driveRepository.listFiles(
          folderId = folderId,
          query = st.searchQuery,
          mimeType = st.browseFilter.mimeType,
        )
        when (res) {
          is AppResult.Success -> {
            val crumbs = res.data.breadcrumbs.ifEmpty {
              if (folderId.isNullOrBlank()) listOf(DriveBreadcrumbDto(id = "", name = "My Drive")) else _uiState.value.breadcrumbs
            }
            _uiState.update {
              it.copy(
                loadingFiles = false,
                files = res.data.items,
                breadcrumbs = crumbs,
                currentFolderId = res.data.currentFolderId ?: folderId,
              )
            }
          }
          is AppResult.Error -> _uiState.update { it.copy(loadingFiles = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(loadingFiles = false, errorMessage = t.localizedMessage ?: "Failed to load Drive files.") }
      }
    }
  }

  fun openFolder(folder: DriveFileDto) {
    val existingCrumbs = _uiState.value.breadcrumbs
    val updated = if (existingCrumbs.any { it.id == folder.id }) {
      existingCrumbs.takeWhile { it.id != folder.id } + DriveBreadcrumbDto(folder.id, folder.name)
    } else {
      existingCrumbs + DriveBreadcrumbDto(folder.id, folder.name)
    }
    _uiState.update { it.copy(breadcrumbs = updated, searchQuery = "") }
    loadFolder(folder.id)
  }

  fun navigateBreadcrumb(crumb: DriveBreadcrumbDto) {
    val updated = if (crumb.id.isBlank()) {
      listOf(DriveBreadcrumbDto("", "My Drive"))
    } else {
      val idx = _uiState.value.breadcrumbs.indexOfFirst { it.id == crumb.id }
      if (idx >= 0) _uiState.value.breadcrumbs.take(idx + 1) else _uiState.value.breadcrumbs
    }
    _uiState.update { it.copy(breadcrumbs = updated, searchQuery = "") }
    loadFolder(crumb.id.takeIf { it.isNotBlank() })
  }

  fun openPreview(file: DriveFileDto) {
    viewModelScope.launch {
      _uiState.update { it.copy(previewFile = file, previewContent = null, loadingPreview = true) }
      val exportMime = when (file.mimeType) {
        GoogleDriveRepository.MIME_GOOGLE_DOC -> "text/markdown"
        GoogleDriveRepository.MIME_GOOGLE_SHEET -> "text/csv"
        GoogleDriveRepository.MIME_GOOGLE_SLIDE -> "text/plain"
        else -> null
      }
      when (val res = driveRepository.getFileContent(file.id, exportMime)) {
        is AppResult.Success -> _uiState.update { it.copy(loadingPreview = false, previewContent = res.data) }
        is AppResult.Error -> _uiState.update {
          it.copy(loadingPreview = false, previewFile = null, bannerNotice = res.message)
        }
      }
    }
  }

  fun closePreview() = _uiState.update { it.copy(previewFile = null, previewContent = null) }

  fun createFolder(name: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (val res = driveRepository.createFolder(name, _uiState.value.currentFolderId)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(bannerNotice = "Created folder '${res.data.name}'.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun createWorkspaceDocument(title: String, workspaceKind: String, initialContent: String? = null) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (
          val res = driveRepository.createWorkspaceDocument(
            name = title,
            workspaceKind = workspaceKind,
            parentFolderId = _uiState.value.currentFolderId,
            initialContent = initialContent,
          )
        ) {
          is AppResult.Success -> {
            val kindLabel = when (workspaceKind.lowercase()) {
              "sheets" -> "Google Sheet"
              "slides" -> "Google Slides"
              else -> "Google Doc"
            }
            _uiState.update { it.copy(bannerNotice = "Created $kindLabel '${res.data.name}'.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun uploadDeviceUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null) }
      try {
        when (val res = driveRepository.uploadDeviceUriToDrive(uri, _uiState.value.currentFolderId)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(bannerNotice = "Uploaded '${res.data.name}' to Google Drive.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun downloadFileToUri(file: DriveFileDto, targetUri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (val res = driveRepository.downloadDriveFileToUri(file, targetUri)) {
          is AppResult.Success -> _uiState.update { it.copy(bannerNotice = "Downloaded '${file.name}'.") }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun importIntoIdeProject(
    file: DriveFileDto,
    targetProjectId: String,
    subfolder: String,
    onImported: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null) }
      try {
        if (file.isFolder) {
          when (val res = driveRepository.importDriveFolderIntoProject(file, targetProjectId, subfolder.ifBlank { file.name })) {
            is AppResult.Success -> {
              _uiState.update { it.copy(bannerNotice = "Imported ${res.data} files from '${file.name}' into IDE project.") }
              onImported(targetProjectId)
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
          }
        } else {
          when (val res = driveRepository.importDriveFileIntoProject(file, targetProjectId, subfolder)) {
            is AppResult.Success -> {
              _uiState.update { it.copy(bannerNotice = "Imported '${res.data.path}' into IDE project.") }
              onImported(targetProjectId)
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
          }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun renameFile(file: DriveFileDto, newName: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (val res = driveRepository.renameFile(file, newName)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(bannerNotice = "Renamed to '${res.data.name}'.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun moveFile(file: DriveFileDto, targetFolderId: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (val res = driveRepository.moveFile(file, targetFolderId, _uiState.value.currentFolderId)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(bannerNotice = "Moved '${res.data.name}'.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun deleteFile(file: DriveFileDto) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true) }
      try {
        when (val res = driveRepository.deleteFile(file)) {
          is AppResult.Success -> {
            _uiState.update { it.copy(bannerNotice = "Deleted '${file.name}'.") }
            loadFolder(_uiState.value.currentFolderId)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun openPermissions(file: DriveFileDto) {
    viewModelScope.launch {
      _uiState.update { it.copy(permissionsFile = file, permissionsList = null, loadingPermissions = true) }
      when (val res = driveRepository.getFilePermissions(file.id)) {
        is AppResult.Success -> _uiState.update { it.copy(loadingPermissions = false, permissionsList = res.data) }
        is AppResult.Error -> _uiState.update { it.copy(loadingPermissions = false, bannerNotice = res.message) }
      }
    }
  }

  fun closePermissions() = _uiState.update { it.copy(permissionsFile = null, permissionsList = null) }

  fun shareFile(file: DriveFileDto, emailAddress: String?, role: String, type: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingPermissions = true) }
      when (val res = driveRepository.shareFile(file, emailAddress, role, type)) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              loadingPermissions = false,
              permissionsList = res.data,
              bannerNotice = if (type == "anyone") "Anyone-with-link sharing enabled." else "Updated sharing for $emailAddress.",
            )
          }
          loadFolder(_uiState.value.currentFolderId)
        }
        is AppResult.Error -> _uiState.update { it.copy(loadingPermissions = false, errorMessage = res.message) }
      }
    }
  }

  // ==================== BACKUPS & RESTORE ====================

  fun refreshBackups() {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingBackups = true) }
      try {
        driveRepository.refreshBackups(_uiState.value.selectedProjectId)
      } finally {
        _uiState.update { it.copy(loadingBackups = false) }
      }
    }
  }

  fun requestBackup(
    backupName: String,
    folderId: String? = backupPrefs.value.defaultBackupFolderId,
    folderName: String? = backupPrefs.value.defaultBackupFolderName,
  ) {
    val projectId = _uiState.value.selectedProjectId
    if (projectId.isNullOrBlank()) {
      _uiState.update { it.copy(errorMessage = "Select an IDE project to back up.") }
      return
    }
    viewModelScope.launch {
      val cleanName = backupName.trim().ifBlank { "backup" }
      val collision = driveRepository.findExistingBackupCollision(projectId, cleanName, folderId)
      if (collision != null) {
        _uiState.update {
          it.copy(
            pendingBackupOverwrite = PendingBackupConfirmation(
              backupName = cleanName,
              folderId = folderId,
              folderName = folderName,
              existingBackup = collision,
            ),
          )
        }
      } else {
        executeBackup(projectId, folderId, folderName, cleanName, overwriteBackupId = null)
      }
    }
  }

  fun confirmOverwriteBackup() {
    val pending = _uiState.value.pendingBackupOverwrite ?: return
    val projectId = _uiState.value.selectedProjectId ?: return
    _uiState.update { it.copy(pendingBackupOverwrite = null) }
    viewModelScope.launch {
      executeBackup(
        projectId = projectId,
        folderId = pending.folderId,
        folderName = pending.folderName,
        backupName = pending.backupName,
        overwriteBackupId = pending.existingBackup.id,
      )
    }
  }

  fun dismissOverwriteWarning() = _uiState.update { it.copy(pendingBackupOverwrite = null) }

  private suspend fun executeBackup(
    projectId: String,
    folderId: String?,
    folderName: String?,
    backupName: String,
    overwriteBackupId: String?,
  ) {
    _uiState.update { it.copy(working = true, errorMessage = null) }
    try {
      when (
        val res = driveRepository.backupProjectToDrive(
          projectId = projectId,
          folderId = folderId,
          folderName = folderName,
          backupName = backupName,
          overwriteBackupId = overwriteBackupId,
          triggerType = "manual",
        )
      ) {
        is AppResult.Success -> {
          val excluded = res.data.excludedSecretCount
          val suffix = if (excluded > 0) " ($excluded secret/.env files safely excluded)" else ""
          _uiState.update {
            it.copy(bannerNotice = "Backed up ${res.data.fileCount} files as '${res.data.backupName}'$suffix.")
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    } finally {
      _uiState.update { it.copy(working = false) }
    }
  }

  fun restoreBackup(
    backupId: String,
    intoExistingProjectId: String?,
    newProjectName: String?,
    onRestored: (WorkspaceProjectEntity) -> Unit = {},
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null) }
      try {
        when (val res = driveRepository.restoreBackup(backupId, intoExistingProjectId, newProjectName)) {
          is AppResult.Success -> {
            val (project, count) = res.data
            _uiState.update {
              it.copy(bannerNotice = "Restored $count files into '${project.name}'.")
            }
            onRestored(project)
          }
          is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun setBackupDestinationFolder(folderId: String?, folderName: String?) {
    viewModelScope.launch {
      driveRepository.updateBackupPreferences {
        it.copy(
          defaultBackupFolderId = folderId?.takeIf { id -> id.isNotBlank() },
          defaultBackupFolderName = folderName?.takeIf { n -> n.isNotBlank() } ?: "My Drive",
        )
      }
      _uiState.update {
        it.copy(bannerNotice = "Backup folder set to '${folderName ?: "My Drive"}'.")
      }
    }
  }

  fun setScheduledBackupEnabled(enabled: Boolean) {
    viewModelScope.launch {
      val updated = driveRepository.updateBackupPreferences { prefs ->
        prefs.copy(
          autoBackupEnabled = enabled,
          defaultBackupProjectId = prefs.defaultBackupProjectId ?: _uiState.value.selectedProjectId,
        )
      }
      DriveBackupScheduler.scheduleOrCancel(appContext, updated)
      _uiState.update {
        it.copy(
          bannerNotice = if (enabled) {
            "Scheduled auto-backup enabled (every ${updated.backupIntervalHours}h)."
          } else {
            "Scheduled auto-backup disabled."
          },
        )
      }
    }
  }

  fun setScheduledBackupInterval(hours: Int) {
    viewModelScope.launch {
      val updated = driveRepository.updateBackupPreferences { it.copy(backupIntervalHours = hours) }
      DriveBackupScheduler.scheduleOrCancel(appContext, updated)
    }
  }

  // ==================== PROJECT SYNCHRONIZATION ====================

  fun bindProjectToDriveFolder(folder: DriveFileDto) {
    val projectId = _uiState.value.selectedProjectId ?: return
    viewModelScope.launch {
      val existing = syncBinding.value
      val folders = existing?.let { GoogleDriveRepository.parseFolderList(it.selectedFoldersJson).toList() } ?: emptyList()
      driveRepository.bindProjectFolder(projectId, folder.id, folder.name, folders)
      _uiState.update {
        it.copy(
          syncPlan = null,
          conflictResolutions = emptyMap(),
          bannerNotice = "Project bound to Drive folder '${folder.name}'.",
        )
      }
      analyzeProjectSync()
    }
  }

  fun toggleSyncFolderSelection(folderPath: String) {
    val projectId = _uiState.value.selectedProjectId ?: return
    viewModelScope.launch {
      val current = syncBinding.value?.let { GoogleDriveRepository.parseFolderList(it.selectedFoldersJson) } ?: emptySet()
      val next = if (folderPath in current) current - folderPath else current + folderPath
      driveRepository.updateSelectedSyncFolders(projectId, next.sorted())
      _uiState.update { it.copy(syncPlan = null, conflictResolutions = emptyMap()) }
    }
  }

  fun clearSyncFolderSelection() {
    val projectId = _uiState.value.selectedProjectId ?: return
    viewModelScope.launch {
      driveRepository.updateSelectedSyncFolders(projectId, emptyList())
      _uiState.update { it.copy(syncPlan = null, conflictResolutions = emptyMap()) }
    }
  }

  fun unbindSyncFolder() {
    val projectId = _uiState.value.selectedProjectId ?: return
    viewModelScope.launch {
      driveRepository.unbindProjectFolder(projectId)
      _uiState.update {
        it.copy(
          syncPlan = null,
          conflictResolutions = emptyMap(),
          bannerNotice = "Unbound Google Drive sync folder.",
        )
      }
    }
  }

  fun analyzeProjectSync() {
    val projectId = _uiState.value.selectedProjectId ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, syncProgressText = "Checking local & Drive changes...") }
      try {
        when (val res = driveRepository.analyzeProjectSync(projectId)) {
          is AppResult.Success -> _uiState.update {
            it.copy(
              syncPlan = res.data,
              conflictResolutions = emptyMap(),
              syncProgressText = null,
            )
          }
          is AppResult.Error -> _uiState.update {
            it.copy(errorMessage = res.message, syncProgressText = null)
          }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }

  fun setConflictResolution(localPath: String, resolution: ConflictResolution) {
    _uiState.update {
      it.copy(conflictResolutions = it.conflictResolutions + (localPath to resolution))
    }
  }

  fun applyProjectSync() {
    val projectId = _uiState.value.selectedProjectId ?: return
    val plan = _uiState.value.syncPlan ?: return
    val resolutions = _uiState.value.conflictResolutions
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, syncProgressFraction = 0f) }
      try {
        val res = driveRepository.executeProjectSync(
          projectId = projectId,
          plan = plan,
          resolutions = resolutions,
        ) { done, total, label ->
          val frac = if (total > 0) done.toFloat() / total.toFloat() else 1f
          _uiState.update { it.copy(syncProgressFraction = frac, syncProgressText = "Syncing $label ($done/$total)...") }
        }
        when (res) {
          is AppResult.Success -> {
            val outcome = res.data
            val summaryMsg = buildString {
              append("Sync finished: ${outcome.uploadedCount} uploaded, ${outcome.downloadedCount} downloaded")
              if (outcome.conflictsResolvedCount > 0) append(", ${outcome.conflictsResolvedCount} conflict(s) resolved")
              if (outcome.conflictsSkippedCount > 0) append(". ${outcome.conflictsSkippedCount} unresolved conflict(s) kept untouched")
              if (outcome.failedPaths.isNotEmpty()) append(". Failed: ${outcome.failedPaths.joinToString(", ")}")
            }
            _uiState.update {
              it.copy(
                syncProgressText = null,
                syncProgressFraction = 1f,
                bannerNotice = summaryMsg,
              )
            }
            analyzeProjectSync()
          }
          is AppResult.Error -> _uiState.update {
            it.copy(errorMessage = res.message, syncProgressText = null)
          }
        }
      } finally {
        _uiState.update { it.copy(working = false) }
      }
    }
  }
}
