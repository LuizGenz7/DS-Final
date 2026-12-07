package com.example.feature.drive

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.core.common.AppResult
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.DriveBackupRecordEntity
import com.example.core.database.DriveSyncBindingEntity
import com.example.core.database.DriveSyncFileStateEntity
import com.example.core.database.WorkspaceDao
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.datastore.DriveBackupPreferences
import com.example.core.datastore.PreferencesRepository
import com.example.core.network.DevSphereApiService
import com.example.core.network.DriveBackupFileEntryDto
import com.example.core.network.DriveBackupRestoreDto
import com.example.core.network.DriveBackupSummaryDto
import com.example.core.network.DriveBackupUploadRequestDto
import com.example.core.network.DriveCreateItemRequestDto
import com.example.core.network.DriveFileContentDto
import com.example.core.network.DriveFileDto
import com.example.core.network.DriveFilesListDto
import com.example.core.network.DrivePermissionsListDto
import com.example.core.network.DriveSharePermissionRequestDto
import com.example.core.network.DriveUpdateItemRequestDto
import com.example.core.network.DriveUploadFileRequestDto
import com.example.core.network.GoogleDriveIntegrationStatusDto
import com.example.core.network.GoogleDriveOAuthCompleteRequestDto
import com.example.core.network.GoogleDriveOAuthStartRequestDto
import com.example.core.network.GoogleDriveOAuthStartResponseDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.cloud.CloudAuthMode
import com.example.feature.ide.engine.IdeLanguage
import com.example.notifications.DeepLinkDestination
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class GoogleDriveRepository(
  private val context: Context,
  private val api: DevSphereApiService,
  private val workspaceDao: WorkspaceDao,
  private val tokenStorage: AuthSessionStorage,
  private val preferencesRepository: PreferencesRepository,
  private val credentialsVault: CloudCredentialsVault,
  private val plainHttpClient: OkHttpClient,
) {

  @Volatile
  private var pendingOAuthState: String? = null

  private fun currentAccountId(): String =
    tokenStorage.sessionMetadata.value?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID

  // ==================== OAUTH & CONNECTION ====================

  fun observeDriveStatus(): Flow<GoogleDriveIntegrationStatusDto> =
    workspaceDao.observeCloudProviders().map { list ->
      val cfg = list.firstOrNull { it.providerId == PROVIDER_ID }
      parseStatusFromEntity(cfg)
    }

  suspend fun getCachedDriveStatus(): GoogleDriveIntegrationStatusDto =
    parseStatusFromEntity(workspaceDao.getCloudProvider(PROVIDER_ID))

  suspend fun startGoogleDriveOAuth(
    loginHint: String? = null,
    returnUri: String = DEFAULT_CALLBACK_URI,
  ): AppResult<GoogleDriveOAuthStartResponseDto> {
    val res = safeApiCall {
      api.startGoogleDriveOAuth(
        GoogleDriveOAuthStartRequestDto(
          returnUri = returnUri,
          loginHint = loginHint?.trim()?.takeIf { it.isNotBlank() },
        ),
      )
    }
    if (res is AppResult.Success) {
      pendingOAuthState = res.data.state.takeIf { it.isNotBlank() }
    }
    return res
  }

  suspend fun refreshDriveStatus(): AppResult<GoogleDriveIntegrationStatusDto> {
    val res = safeApiCall { api.getGoogleDriveIntegrationStatus() }
    when (res) {
      is AppResult.Success -> persistDriveStatus(res.data)
      is AppResult.Error -> checkAndFlagExpiredAuth(res)
    }
    return res
  }

  suspend fun completeGoogleDriveOAuth(
    callback: DeepLinkDestination.GoogleDriveOAuthCallback,
  ): AppResult<GoogleDriveIntegrationStatusDto> {
    if (!callback.error.isNullOrBlank()) {
      return AppResult.Error("GOOGLE_DRIVE_OAUTH_ERROR", callback.error)
    }
    val expectedState = pendingOAuthState
    if (expectedState != null && !callback.state.isNullOrBlank() && callback.state != expectedState) {
      return AppResult.Error(
        "GOOGLE_DRIVE_OAUTH_STATE_MISMATCH",
        "Google Drive OAuth state mismatch. Please retry authorization.",
      )
    }
    pendingOAuthState = null

    val result = if (!callback.code.isNullOrBlank()) {
      safeApiCall {
        api.completeGoogleDriveOAuth(
          GoogleDriveOAuthCompleteRequestDto(
            code = callback.code,
            state = callback.state.orEmpty(),
          ),
        )
      }
    } else {
      safeApiCall { api.getGoogleDriveIntegrationStatus() }
    }

    when (result) {
      is AppResult.Success -> persistDriveStatus(result.data)
      is AppResult.Error -> checkAndFlagExpiredAuth(result)
    }
    return result
  }

  suspend fun disconnectGoogleDrive(): AppResult<Unit> {
    val res = safeApiCall { api.disconnectGoogleDriveIntegration() }
    // Ensure no legacy local secret ever lingers
    credentialsVault.clearProviderSecret(PROVIDER_ID)
    workspaceDao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = PROVIDER_ID,
        authMode = CloudAuthMode.BACKEND_PROXY.id,
        apiBaseUrl = GOOGLE_DRIVE_API_BASE,
        connected = false,
        accountLabel = null,
        healthStatus = "Disconnected",
        usageSummaryJson = null,
        runtimeAvailabilityJson = null,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = null,
      ),
    )
    return when (res) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
  }

  private suspend fun persistDriveStatus(status: GoogleDriveIntegrationStatusDto) {
    val label = when {
      !status.displayName.isNullOrBlank() && !status.email.isNullOrBlank() ->
        "${status.displayName} (${status.email})"
      !status.email.isNullOrBlank() -> status.email
      !status.displayName.isNullOrBlank() -> status.displayName
      else -> null
    }
    val metaJson = if (status.connected || status.authExpired) {
      JSONObject().apply {
        status.email?.let { put("email", it) }
        status.displayName?.let { put("displayName", it) }
        status.avatarUrl?.let { put("avatarUrl", it) }
        status.connectedAt?.let { put("connectedAt", it) }
        put("authExpired", status.authExpired)
        put("scopes", JSONArray(status.scopes))
      }.toString()
    } else {
      null
    }

    val health = when {
      status.authExpired -> "Authorization Expired"
      status.connected -> "Connected"
      else -> "Disconnected"
    }

    workspaceDao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = PROVIDER_ID,
        authMode = CloudAuthMode.BACKEND_PROXY.id,
        apiBaseUrl = GOOGLE_DRIVE_API_BASE,
        connected = status.connected && !status.authExpired,
        accountLabel = if (status.connected || status.authExpired) label else null,
        healthStatus = health,
        usageSummaryJson = metaJson,
        runtimeAvailabilityJson = null,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = if (status.authExpired) "Google Drive authorization expired or was revoked. Reconnect to continue." else null,
      ),
    )
  }

  private fun parseStatusFromEntity(cfg: CloudProviderConfigEntity?): GoogleDriveIntegrationStatusDto {
    if (cfg == null) return GoogleDriveIntegrationStatusDto(connected = false)
    val json = cfg.usageSummaryJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val email = json?.optString("email")?.takeIf { it.isNotBlank() }
    val displayName = json?.optString("displayName")?.takeIf { it.isNotBlank() }
    val avatarUrl = json?.optString("avatarUrl")?.takeIf { it.isNotBlank() }
    val connectedAt = json?.optString("connectedAt")?.takeIf { it.isNotBlank() }
    val authExpired = json?.optBoolean("authExpired", false) ?: (cfg.healthStatus == "Authorization Expired")
    val scopesArray = json?.optJSONArray("scopes")
    val scopes = buildList {
      if (scopesArray != null) {
        for (i in 0 until scopesArray.length()) {
          val s = scopesArray.optString(i)
          if (s.isNotBlank()) add(s)
        }
      }
    }
    return GoogleDriveIntegrationStatusDto(
      connected = cfg.connected && !authExpired,
      email = email ?: cfg.accountLabel,
      displayName = displayName,
      avatarUrl = avatarUrl,
      scopes = scopes,
      connectedAt = connectedAt,
      authExpired = authExpired,
    )
  }

  private suspend fun checkAndFlagExpiredAuth(error: AppResult.Error) {
    val codeUpper = error.code.uppercase()
    val msgLower = error.message.lowercase()
    val looksExpired = error.httpStatus == 401 ||
      codeUpper in setOf("AUTH_EXPIRED", "GOOGLE_DRIVE_AUTH_EXPIRED", "OAUTH_REVOKED", "INVALID_GRANT", "UNAUTHENTICATED") ||
      msgLower.contains("expired") ||
      msgLower.contains("revoked") ||
      msgLower.contains("invalid_grant")
    if (looksExpired) {
      val existing = parseStatusFromEntity(workspaceDao.getCloudProvider(PROVIDER_ID))
      if (existing.connected || !existing.email.isNullOrBlank()) {
        persistDriveStatus(existing.copy(connected = false, authExpired = true))
      }
    }
  }

  private suspend fun <T> guardedDriveCall(block: suspend () -> retrofit2.Response<com.example.core.network.ApiSuccessEnvelope<T>>): AppResult<T> {
    val res = safeApiCall(block)
    if (res is AppResult.Error) {
      checkAndFlagExpiredAuth(res)
    }
    return res
  }

  // ==================== FILE BROWSING & SEARCH ====================

  suspend fun listFiles(
    folderId: String? = null,
    query: String? = null,
    mimeType: String? = null,
    cursor: String? = null,
    limit: Int = 50,
  ): AppResult<DriveFilesListDto> = guardedDriveCall {
    api.listGoogleDriveFiles(
      folderId = folderId?.takeIf { it.isNotBlank() },
      q = query?.trim()?.takeIf { it.isNotBlank() },
      mimeType = mimeType?.takeIf { it.isNotBlank() },
      cursor = cursor,
      limit = limit,
    )
  }

  suspend fun getFile(fileId: String): AppResult<DriveFileDto> = guardedDriveCall {
    api.getGoogleDriveFile(fileId)
  }

  suspend fun getFileContent(
    fileId: String,
    exportMimeType: String? = null,
  ): AppResult<DriveFileContentDto> = guardedDriveCall {
    api.getGoogleDriveFileContent(fileId = fileId, exportMimeType = exportMimeType)
  }

  suspend fun createFolder(
    name: String,
    parentFolderId: String? = null,
  ): AppResult<DriveFileDto> {
    val cleanName = name.trim()
    if (cleanName.isBlank()) return AppResult.Error("INVALID_NAME", "Folder name cannot be blank.")
    return guardedDriveCall {
      api.createGoogleDriveItem(
        DriveCreateItemRequestDto(
          name = cleanName,
          mimeType = MIME_FOLDER,
          parentFolderId = parentFolderId?.takeIf { it.isNotBlank() },
          workspaceKind = "folder",
        ),
      )
    }
  }

  suspend fun createWorkspaceDocument(
    name: String,
    workspaceKind: String, // docs | sheets | slides
    parentFolderId: String? = null,
    initialContent: String? = null,
  ): AppResult<DriveFileDto> {
    val cleanName = name.trim()
    if (cleanName.isBlank()) return AppResult.Error("INVALID_NAME", "Document title cannot be blank.")
    val mime = when (workspaceKind.lowercase()) {
      "sheets" -> MIME_GOOGLE_SHEET
      "slides" -> MIME_GOOGLE_SLIDE
      else -> MIME_GOOGLE_DOC
    }
    return guardedDriveCall {
      api.createGoogleDriveItem(
        DriveCreateItemRequestDto(
          name = cleanName,
          mimeType = mime,
          parentFolderId = parentFolderId?.takeIf { it.isNotBlank() },
          initialContent = initialContent?.takeIf { it.isNotBlank() },
          workspaceKind = workspaceKind.lowercase(),
        ),
      )
    }
  }

  suspend fun renameFile(file: DriveFileDto, newName: String): AppResult<DriveFileDto> {
    val perm = GoogleDriveSyncEngine.validateFileCapability(file, DriveMutationAction.RENAME)
    if (perm is AppResult.Error) return perm
    val cleanName = newName.trim()
    if (cleanName.isBlank()) return AppResult.Error("INVALID_NAME", "New file name cannot be blank.")
    return guardedDriveCall {
      api.updateGoogleDriveFile(
        fileId = file.id,
        body = DriveUpdateItemRequestDto(name = cleanName),
      )
    }
  }

  suspend fun moveFile(
    file: DriveFileDto,
    targetFolderId: String,
    currentFolderId: String? = null,
  ): AppResult<DriveFileDto> {
    val perm = GoogleDriveSyncEngine.validateFileCapability(file, DriveMutationAction.MOVE)
    if (perm is AppResult.Error) return perm
    return guardedDriveCall {
      api.updateGoogleDriveFile(
        fileId = file.id,
        body = DriveUpdateItemRequestDto(
          addParentId = targetFolderId,
          removeParentId = currentFolderId ?: file.parentIds.firstOrNull(),
        ),
      )
    }
  }

  suspend fun deleteFile(file: DriveFileDto): AppResult<Unit> {
    val perm = GoogleDriveSyncEngine.validateFileCapability(file, DriveMutationAction.DELETE)
    if (perm is AppResult.Error) return perm
    return when (val res = guardedDriveCall { api.deleteGoogleDriveFile(file.id) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
  }

  suspend fun getFilePermissions(fileId: String): AppResult<DrivePermissionsListDto> = guardedDriveCall {
    api.getGoogleDriveFilePermissions(fileId)
  }

  suspend fun shareFile(
    file: DriveFileDto,
    emailAddress: String?,
    role: String,
    type: String,
  ): AppResult<DrivePermissionsListDto> {
    val perm = GoogleDriveSyncEngine.validateFileCapability(file, DriveMutationAction.SHARE)
    if (perm is AppResult.Error) return perm
    if (type == "user" && emailAddress.isNullOrBlank()) {
      return AppResult.Error("EMAIL_REQUIRED", "Enter an email address to share directly with a collaborator.")
    }
    return guardedDriveCall {
      api.shareGoogleDriveFile(
        fileId = file.id,
        body = DriveSharePermissionRequestDto(
          emailAddress = emailAddress?.trim()?.takeIf { it.isNotBlank() },
          role = role,
          type = type,
        ),
      )
    }
  }

  // ==================== DEVICE & WORKSPACE UPLOAD / DOWNLOAD / IMPORT ====================

  suspend fun uploadDeviceUriToDrive(
    uri: Uri,
    parentFolderId: String? = null,
  ): AppResult<DriveFileDto> {
    val readResult = withContext(Dispatchers.IO) {
      runCatching {
        val resolver = context.contentResolver
        val fileName = resolveDisplayName(uri) ?: "upload_${System.currentTimeMillis()}.txt"
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        if (DriveSecurityFilter.isSensitiveFilePath(fileName)) {
          return@runCatching AppResult.Error(
            "SECURITY_BLOCKED",
            "'$fileName' was blocked because .env, keystores, and credentials must not be uploaded to Google Drive.",
          )
        }
        val bytes = resolver.openInputStream(uri)?.use { input ->
          val data = input.readBytes()
          if (data.size > MAX_UPLOAD_BYTES) {
            return@runCatching AppResult.Error(
              "FILE_TOO_LARGE",
              "File exceeds the 10 MB upload limit.",
            )
          }
          data
        } ?: return@runCatching AppResult.Error("READ_FAILED", "Could not read selected file.")

        val looksText = mimeType.startsWith("text/") ||
          mimeType.contains("json") ||
          mimeType.contains("xml") ||
          mimeType.contains("javascript") ||
          isLikelyText(bytes)

        if (looksText) {
          val text = bytes.toString(Charsets.UTF_8)
          if (DriveSecurityFilter.containsSensitiveKeyMaterial(text)) {
            return@runCatching AppResult.Error(
              "SECURITY_BLOCKED",
              "'$fileName' contains a private key and was blocked from uploading to Google Drive.",
            )
          }
          AppResult.Success(
            DriveUploadFileRequestDto(
              name = fileName,
              mimeType = mimeType,
              parentFolderId = parentFolderId?.takeIf { it.isNotBlank() },
              textContent = text,
            ),
          )
        } else {
          AppResult.Success(
            DriveUploadFileRequestDto(
              name = fileName,
              mimeType = mimeType,
              parentFolderId = parentFolderId?.takeIf { it.isNotBlank() },
              contentBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            ),
          )
        }
      }.getOrElse { err ->
        AppResult.Error("READ_ERROR", err.localizedMessage ?: "Failed to read file.")
      }
    }

    val payload = when (readResult) {
      is AppResult.Success -> readResult.data
      is AppResult.Error -> return readResult
    }

    return guardedDriveCall { api.uploadGoogleDriveFile(payload) }
  }

  suspend fun uploadWorkspaceFileToDrive(
    file: WorkspaceFileEntity,
    parentFolderId: String? = null,
    overwriteExistingId: String? = null,
  ): AppResult<DriveFileDto> {
    if (DriveSecurityFilter.isSensitiveFilePath(file.path) || DriveSecurityFilter.containsSensitiveKeyMaterial(file.content)) {
      return AppResult.Error(
        "SECURITY_BLOCKED",
        "'${file.path}' contains sensitive secrets or credentials and cannot be uploaded to Google Drive.",
      )
    }
    return guardedDriveCall {
      api.uploadGoogleDriveFile(
        DriveUploadFileRequestDto(
          name = file.name,
          mimeType = "text/plain",
          parentFolderId = parentFolderId?.takeIf { it.isNotBlank() },
          textContent = file.content,
          overwriteExistingId = overwriteExistingId,
        ),
      )
    }
  }

  suspend fun downloadDriveFileToUri(
    file: DriveFileDto,
    targetUri: Uri,
  ): AppResult<Unit> {
    val perm = GoogleDriveSyncEngine.validateFileCapability(file, DriveMutationAction.DOWNLOAD)
    if (perm is AppResult.Error) return perm

    val exportMime = defaultExportMimeFor(file)
    val contentRes = getFileContent(file.id, exportMime)
    if (contentRes is AppResult.Error) return contentRes
    val contentDto = (contentRes as AppResult.Success).data

    return withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
          val text = contentDto.textContent
          if (text != null) {
            out.write(text.toByteArray(Charsets.UTF_8))
          } else if (!contentDto.downloadUrl.isNullOrBlank()) {
            val req = Request.Builder().url(contentDto.downloadUrl).get().build()
            plainHttpClient.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
              val bytes = resp.body?.bytes() ?: ByteArray(0)
              out.write(bytes)
            }
          } else {
            error("No downloadable content returned for '${file.name}'.")
          }
        } ?: error("Unable to open destination file.")
        AppResult.Success(Unit)
      }.getOrElse { err ->
        AppResult.Error("DOWNLOAD_WRITE_FAILED", err.localizedMessage ?: "Failed to save downloaded file.")
      }
    }
  }

  suspend fun importDriveFileIntoProject(
    file: DriveFileDto,
    projectId: String,
    targetSubfolder: String = "",
  ): AppResult<WorkspaceFileEntity> {
    if (file.isFolder) {
      return AppResult.Error("IS_FOLDER", "Use folder import for Drive folders.")
    }
    if (DriveSecurityFilter.isSensitiveFilePath(file.name)) {
      return AppResult.Error("SECURITY_BLOCKED", "'${file.name}' is blocked by security policy.")
    }
    val exportMime = defaultExportMimeFor(file)
    val contentRes = getFileContent(file.id, exportMime)
    if (contentRes is AppResult.Error) return contentRes
    val text = (contentRes as AppResult.Success).data.textContent
      ?: return AppResult.Error("BINARY_NOT_SUPPORTED", "'${file.name}' has no editable text preview to import into the IDE.")

    val normalizedName = normalizedImportedFileName(file)
    val prefix = targetSubfolder.replace('\\', '/').trim().trim('/')
    val fullPath = if (prefix.isBlank()) normalizedName else "$prefix/$normalizedName"

    val saved = upsertProjectTextFile(projectId, fullPath, text)
    refreshDetectedStack(projectId)
    return AppResult.Success(saved)
  }

  suspend fun importDriveFolderIntoProject(
    folder: DriveFileDto,
    projectId: String,
    targetSubfolder: String = folder.name,
  ): AppResult<Int> {
    val listRes = listFiles(folderId = folder.id, limit = 50)
    if (listRes is AppResult.Error) return listRes
    val children = (listRes as AppResult.Success).data.items
    var importedCount = 0
    val folderPrefix = targetSubfolder.replace('\\', '/').trim().trim('/')

    for (child in children) {
      if (child.isFolder) continue
      if (DriveSecurityFilter.isSensitiveFilePath(child.name) || DriveSecurityFilter.isBuildOrVendorPath(child.name)) continue
      val exportMime = defaultExportMimeFor(child)
      val contentRes = getFileContent(child.id, exportMime)
      if (contentRes is AppResult.Success) {
        val text = contentRes.data.textContent ?: continue
        val fileName = normalizedImportedFileName(child)
        val path = if (folderPrefix.isBlank()) fileName else "$folderPrefix/$fileName"
        upsertProjectTextFile(projectId, path, text)
        importedCount++
      }
    }
    if (importedCount > 0) {
      refreshDetectedStack(projectId)
    }
    return AppResult.Success(importedCount)
  }

  // ==================== PROJECT BACKUP & RESTORE ====================

  fun observeBackups(projectId: String? = null): Flow<List<DriveBackupRecordEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      if (projectId.isNullOrBlank()) {
        workspaceDao.observeDriveBackups(accountId)
      } else {
        workspaceDao.observeDriveBackupsForProject(accountId, projectId)
      }
    }

  suspend fun refreshBackups(projectId: String? = null): AppResult<List<DriveBackupSummaryDto>> {
    return when (
      val res = guardedDriveCall {
        api.listGoogleDriveBackups(projectId = projectId?.takeIf { it.isNotBlank() })
      }
    ) {
      is AppResult.Success -> {
        val accountId = currentAccountId()
        val entities = res.data.items.map { it.toEntity(accountId) }
        if (entities.isNotEmpty()) {
          workspaceDao.upsertDriveBackups(entities)
        }
        AppResult.Success(res.data.items)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun findExistingBackupCollision(
    projectId: String,
    backupName: String,
    folderId: String?,
  ): DriveBackupRecordEntity? {
    val cleanName = backupName.trim()
    val accountId = currentAccountId()
    val localBackups = workspaceDao.getDriveBackupsForProject(accountId, projectId)
    return localBackups.firstOrNull { existing ->
      existing.backupName.equals(cleanName, ignoreCase = true) &&
        (existing.driveFolderId.orEmpty() == folderId.orEmpty())
    }
  }

  suspend fun backupProjectToDrive(
    projectId: String,
    folderId: String?,
    folderName: String?,
    backupName: String,
    overwriteBackupId: String? = null,
    triggerType: String = "manual",
  ): AppResult<DriveBackupRecordEntity> {
    val project = workspaceDao.getProject(projectId)
      ?: return AppResult.Error("PROJECT_NOT_FOUND", "Workspace project could not be found.")
    val allFiles = workspaceDao.getFiles(projectId)
    val filtered = DriveSecurityFilter.filterProjectFiles(allFiles)
    if (filtered.includedFiles.isEmpty()) {
      return AppResult.Error(
        "NO_BACKUP_FILES",
        "No non-secret project files available to back up.",
      )
    }

    val payloadFiles = filtered.includedFiles.map { file ->
      DriveBackupFileEntryDto(
        path = file.path,
        content = file.content,
        languageId = file.languageId,
        updatedAtMillis = file.updatedAtMillis,
      )
    }

    val cleanBackupName = backupName.trim().ifBlank { "${project.name}_backup" }
    val res = guardedDriveCall {
      api.createGoogleDriveBackup(
        DriveBackupUploadRequestDto(
          projectId = project.id,
          projectName = project.name,
          folderId = folderId?.takeIf { it.isNotBlank() },
          backupName = cleanBackupName,
          overwriteBackupId = overwriteBackupId,
          triggerType = triggerType,
          fileCount = payloadFiles.size,
          excludedSecretCount = filtered.excludedSecretPaths.size,
          files = payloadFiles,
        ),
      )
    }

    return when (res) {
      is AppResult.Success -> {
        val accountId = currentAccountId()
        val entity = res.data.toEntity(accountId).let { base ->
          if (base.driveFolderName.isNullOrBlank() && !folderName.isNullOrBlank()) {
            base.copy(driveFolderName = folderName)
          } else {
            base
          }
        }
        workspaceDao.upsertDriveBackup(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun restoreBackup(
    backupId: String,
    targetProjectId: String?,
    newProjectName: String? = null,
  ): AppResult<Pair<WorkspaceProjectEntity, Int>> {
    val res = guardedDriveCall { api.restoreGoogleDriveBackup(backupId) }
    if (res is AppResult.Error) return res
    val restoreDto: DriveBackupRestoreDto = (res as AppResult.Success).data

    val accountId = currentAccountId()
    val now = System.currentTimeMillis()
    val safeEntries = restoreDto.files.filter { entry ->
      !DriveSecurityFilter.isSensitiveFilePath(entry.path) &&
        !DriveSecurityFilter.containsSensitiveKeyMaterial(entry.content) &&
        !DriveSecurityFilter.isBuildOrVendorPath(entry.path)
    }

    val resolvedProject: WorkspaceProjectEntity
    if (!targetProjectId.isNullOrBlank()) {
      val existing = workspaceDao.getProject(targetProjectId)
        ?: return AppResult.Error("PROJECT_NOT_FOUND", "Target IDE project no longer exists.")
      for (entry in safeEntries) {
        upsertProjectTextFile(existing.id, entry.path, entry.content, entry.languageId)
      }
      refreshDetectedStack(existing.id)
      resolvedProject = workspaceDao.getProject(existing.id) ?: existing
    } else {
      val newProjectId = UUID.randomUUID().toString()
      val projectTitle = newProjectName?.trim()?.ifBlank { null }
        ?: "${restoreDto.backup.projectName.ifBlank { "Restored Project" }} (Restored)"
      val createdDirs = HashSet<String>()
      val entities = mutableListOf<WorkspaceFileEntity>()

      safeEntries.forEachIndexed { idx, entry ->
        val cleanPath = entry.path.replace('\\', '/').trim().trim('/')
        if (cleanPath.isBlank() || cleanPath.contains("..")) return@forEachIndexed
        var dirCursor = cleanPath.substringBeforeLast('/', "")
        while (dirCursor.isNotBlank() && createdDirs.add(dirCursor)) {
          entities += WorkspaceFileEntity(
            id = UUID.randomUUID().toString(),
            projectId = newProjectId,
            accountId = accountId,
            path = dirCursor,
            name = dirCursor.substringAfterLast('/'),
            parentPath = dirCursor.substringBeforeLast('/', ""),
            isDirectory = true,
            languageId = "plaintext",
            updatedAtMillis = now,
          )
          dirCursor = dirCursor.substringBeforeLast('/', "")
        }
        val lang = IdeLanguage.detectForPath(cleanPath)
        entities += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = newProjectId,
          accountId = accountId,
          path = cleanPath,
          name = cleanPath.substringAfterLast('/'),
          parentPath = cleanPath.substringBeforeLast('/', ""),
          isDirectory = false,
          languageId = lang.id,
          content = entry.content,
          savedContent = entry.content,
          isOpenTab = idx == 0,
          tabOrder = idx,
          updatedAtMillis = now,
        )
      }

      val firstFile = entities.firstOrNull { !it.isDirectory }
      val (detectedLang, framework) = IdeLanguage.detectProjectStack(entities)
      val project = WorkspaceProjectEntity(
        id = newProjectId,
        accountId = accountId,
        name = projectTitle,
        description = "Restored from Google Drive backup '${restoreDto.backup.backupName}' (${safeEntries.size} files)",
        primaryLanguageId = detectedLang.id,
        detectedFramework = framework,
        activeFileId = firstFile?.id,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
      workspaceDao.upsertProjectWithFiles(project, entities)
      resolvedProject = project
    }

    return AppResult.Success(resolvedProject to safeEntries.size)
  }

  // ==================== PROJECT SYNCHRONIZATION & CONFLICT RESOLUTION ====================

  fun observeSyncBinding(projectId: String): Flow<DriveSyncBindingEntity?> =
    workspaceDao.observeDriveSyncBinding(projectId)

  suspend fun getSyncBinding(projectId: String): DriveSyncBindingEntity? =
    workspaceDao.getDriveSyncBinding(projectId)

  suspend fun bindProjectFolder(
    projectId: String,
    driveFolderId: String,
    driveFolderName: String,
    selectedFolders: List<String>,
  ): DriveSyncBindingEntity {
    val existing = workspaceDao.getDriveSyncBinding(projectId)
    val folderChanged = existing != null && existing.driveFolderId != driveFolderId
    if (folderChanged) {
      workspaceDao.deleteDriveSyncFileStates(projectId)
    }
    val entity = DriveSyncBindingEntity(
      projectId = projectId,
      accountId = currentAccountId(),
      driveFolderId = driveFolderId,
      driveFolderName = driveFolderName,
      selectedFoldersJson = JSONArray(selectedFolders).toString(),
      lastSyncedAtMillis = if (folderChanged) 0L else (existing?.lastSyncedAtMillis ?: 0L),
      lastSyncStatus = if (folderChanged) "Folder changed — check sync" else (existing?.lastSyncStatus ?: "Bound"),
    )
    workspaceDao.upsertDriveSyncBinding(entity)
    return entity
  }

  suspend fun updateSelectedSyncFolders(
    projectId: String,
    selectedFolders: List<String>,
  ) {
    val existing = workspaceDao.getDriveSyncBinding(projectId) ?: return
    workspaceDao.upsertDriveSyncBinding(
      existing.copy(selectedFoldersJson = JSONArray(selectedFolders).toString()),
    )
  }

  suspend fun unbindProjectFolder(projectId: String) {
    workspaceDao.deleteDriveSyncBinding(projectId)
    workspaceDao.deleteDriveSyncFileStates(projectId)
  }

  suspend fun analyzeProjectSync(projectId: String): AppResult<SyncPlanSummary> {
    val binding = workspaceDao.getDriveSyncBinding(projectId)
      ?: return AppResult.Error("SYNC_NOT_BOUND", "Select a Google Drive folder for this project first.")
    val remoteRes = listFiles(folderId = binding.driveFolderId, limit = 100)
    if (remoteRes is AppResult.Error) return remoteRes
    val remoteFiles = (remoteRes as AppResult.Success).data.items
    val localFiles = workspaceDao.getFiles(projectId)
    val states = workspaceDao.getDriveSyncFileStates(projectId)
    val selectedFolders = parseFolderList(binding.selectedFoldersJson)

    val plan = GoogleDriveSyncEngine.computeSyncPlan(
      projectId = projectId,
      localFiles = localFiles,
      remoteFiles = remoteFiles,
      previousStates = states,
      selectedFolders = selectedFolders,
    )
    return AppResult.Success(plan)
  }

  suspend fun executeProjectSync(
    projectId: String,
    plan: SyncPlanSummary,
    resolutions: Map<String, ConflictResolution>,
    onProgress: (completed: Int, total: Int, currentLabel: String) -> Unit = { _, _, _ -> },
  ): AppResult<SyncExecutionResult> {
    val binding = workspaceDao.getDriveSyncBinding(projectId)
      ?: return AppResult.Error("SYNC_NOT_BOUND", "No Google Drive sync folder bound to this project.")
    val accountId = currentAccountId()
    val actionable = plan.actionableItems
    val total = actionable.size

    var uploaded = 0
    var downloaded = 0
    var resolvedConflicts = 0
    var skippedConflicts = 0
    val failedPaths = mutableListOf<String>()

    actionable.forEachIndexed { idx, item ->
      onProgress(idx, total, item.localPath)
      when (item.action) {
        SyncActionType.UPLOAD_NEW,
        SyncActionType.UPLOAD_LOCAL_MODIFIED,
        -> {
          val localFile = item.localFileId?.let { workspaceDao.getFile(it) }
            ?: workspaceDao.getFileByPath(projectId, item.localPath)
          if (localFile == null) {
            failedPaths += item.localPath
            return@forEachIndexed
          }
          val uploadRes = uploadWorkspaceFileToDrive(
            file = localFile,
            parentFolderId = binding.driveFolderId,
            overwriteExistingId = item.driveFileId,
          )
          when (uploadRes) {
            is AppResult.Success -> {
              uploaded++
              saveSyncState(projectId, accountId, localFile, uploadRes.data)
            }
            is AppResult.Error -> failedPaths += item.localPath
          }
        }

        SyncActionType.DOWNLOAD_NEW,
        SyncActionType.DOWNLOAD_REMOTE_MODIFIED,
        -> {
          val remoteId = item.driveFileId
          if (remoteId.isNullOrBlank()) {
            failedPaths += item.localPath
            return@forEachIndexed
          }
          val contentRes = getFileContent(remoteId)
          if (contentRes is AppResult.Success && contentRes.data.textContent != null) {
            val savedFile = upsertProjectTextFile(projectId, item.localPath, contentRes.data.textContent!!)
            val driveStub = DriveFileDto(
              id = remoteId,
              name = item.driveFileName ?: savedFile.name,
              modifiedTime = contentRes.data.modifiedTime ?: item.remoteModifiedTime,
            )
            saveSyncState(projectId, accountId, savedFile, driveStub)
            downloaded++
          } else {
            failedPaths += item.localPath
          }
        }

        SyncActionType.CONFLICT -> {
          when (resolutions[item.localPath]) {
            null -> {
              // Never silently overwrite conflicting newer files!
              skippedConflicts++
            }
            ConflictResolution.KEEP_LOCAL -> {
              val localFile = item.localFileId?.let { workspaceDao.getFile(it) }
                ?: workspaceDao.getFileByPath(projectId, item.localPath)
              if (localFile == null) {
                failedPaths += item.localPath
              } else {
                val uploadRes = uploadWorkspaceFileToDrive(
                  file = localFile,
                  parentFolderId = binding.driveFolderId,
                  overwriteExistingId = item.driveFileId,
                )
                if (uploadRes is AppResult.Success) {
                  resolvedConflicts++
                  uploaded++
                  saveSyncState(projectId, accountId, localFile, uploadRes.data)
                } else {
                  failedPaths += item.localPath
                }
              }
            }
            ConflictResolution.KEEP_REMOTE -> {
              val remoteId = item.driveFileId
              if (remoteId.isNullOrBlank()) {
                failedPaths += item.localPath
              } else {
                val contentRes = getFileContent(remoteId)
                if (contentRes is AppResult.Success && contentRes.data.textContent != null) {
                  val savedFile = upsertProjectTextFile(projectId, item.localPath, contentRes.data.textContent!!)
                  saveSyncState(
                    projectId,
                    accountId,
                    savedFile,
                    DriveFileDto(
                      id = remoteId,
                      name = item.driveFileName ?: savedFile.name,
                      modifiedTime = contentRes.data.modifiedTime ?: item.remoteModifiedTime,
                    ),
                  )
                  resolvedConflicts++
                  downloaded++
                } else {
                  failedPaths += item.localPath
                }
              }
            }
            ConflictResolution.KEEP_BOTH -> {
              val localFile = item.localFileId?.let { workspaceDao.getFile(it) }
                ?: workspaceDao.getFileByPath(projectId, item.localPath)
              val remoteId = item.driveFileId
              if (remoteId.isNullOrBlank()) {
                failedPaths += item.localPath
              } else {
                val contentRes = getFileContent(remoteId)
                if (contentRes is AppResult.Success && contentRes.data.textContent != null) {
                  if (localFile != null) {
                    val copyPath = GoogleDriveSyncEngine.buildConflictCopyPath(item.localPath)
                    upsertProjectTextFile(projectId, copyPath, localFile.content, localFile.languageId)
                  }
                  val savedFile = upsertProjectTextFile(projectId, item.localPath, contentRes.data.textContent!!)
                  saveSyncState(
                    projectId,
                    accountId,
                    savedFile,
                    DriveFileDto(
                      id = remoteId,
                      name = item.driveFileName ?: savedFile.name,
                      modifiedTime = contentRes.data.modifiedTime ?: item.remoteModifiedTime,
                    ),
                  )
                  resolvedConflicts++
                  downloaded++
                } else {
                  failedPaths += item.localPath
                }
              }
            }
          }
        }

        SyncActionType.IN_SYNC -> Unit
      }
    }

    onProgress(total, total, "Sync complete")
    if (downloaded > 0 || resolvedConflicts > 0) {
      refreshDetectedStack(projectId)
    }

    val statusLabel = buildString {
      append("Synced: $uploaded up, $downloaded down")
      if (resolvedConflicts > 0) append(", $resolvedConflicts resolved")
      if (skippedConflicts > 0) append(", $skippedConflicts conflict(s) pending")
      if (failedPaths.isNotEmpty()) append(", ${failedPaths.size} error(s)")
    }
    workspaceDao.upsertDriveSyncBinding(
      binding.copy(
        lastSyncedAtMillis = System.currentTimeMillis(),
        lastSyncStatus = statusLabel,
      ),
    )

    return AppResult.Success(
      SyncExecutionResult(
        uploadedCount = uploaded,
        downloadedCount = downloaded,
        conflictsResolvedCount = resolvedConflicts,
        conflictsSkippedCount = skippedConflicts,
        failedPaths = failedPaths,
      ),
    )
  }

  private suspend fun saveSyncState(
    projectId: String,
    accountId: String,
    localFile: WorkspaceFileEntity,
    driveFile: DriveFileDto,
  ) {
    val now = System.currentTimeMillis()
    workspaceDao.upsertDriveSyncFileState(
      DriveSyncFileStateEntity(
        id = "$projectId::${localFile.path}",
        projectId = projectId,
        accountId = accountId,
        localPath = localFile.path,
        driveFileId = driveFile.id,
        lastSyncedContentHash = GoogleDriveSyncEngine.sha256Hex(localFile.content),
        lastSyncedRemoteModified = driveFile.modifiedTime,
        lastSyncedLocalUpdatedAtMillis = localFile.updatedAtMillis,
        lastSyncedAtMillis = now,
      ),
    )
  }

  // ==================== SCHEDULED BACKUP PREFERENCES ====================

  fun observeBackupPreferences(): Flow<DriveBackupPreferences> =
    preferencesRepository.driveBackupPreferences

  suspend fun updateBackupPreferences(
    transform: (DriveBackupPreferences) -> DriveBackupPreferences,
  ): DriveBackupPreferences = preferencesRepository.updateDriveBackupPreferences(transform)

  // ==================== INTERNAL HELPERS ====================

  private suspend fun upsertProjectTextFile(
    projectId: String,
    relativePath: String,
    content: String,
    languageIdOverride: String? = null,
  ): WorkspaceFileEntity {
    val cleanPath = relativePath.replace('\\', '/').trim().trim('/')
    val now = System.currentTimeMillis()
    val accountId = currentAccountId()

    var dirCursor = cleanPath.substringBeforeLast('/', "")
    val dirs = mutableListOf<WorkspaceFileEntity>()
    while (dirCursor.isNotBlank()) {
      if (workspaceDao.getFileByPath(projectId, dirCursor) == null) {
        dirs += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = projectId,
          accountId = accountId,
          path = dirCursor,
          name = dirCursor.substringAfterLast('/'),
          parentPath = dirCursor.substringBeforeLast('/', ""),
          isDirectory = true,
          languageId = "plaintext",
          updatedAtMillis = now,
        )
      }
      dirCursor = dirCursor.substringBeforeLast('/', "")
    }
    if (dirs.isNotEmpty()) workspaceDao.upsertFiles(dirs)

    val existing = workspaceDao.getFileByPath(projectId, cleanPath)
    val lang = languageIdOverride?.takeIf { it.isNotBlank() } ?: IdeLanguage.detectForPath(cleanPath).id
    val entity = if (existing != null) {
      existing.copy(
        languageId = lang,
        content = content,
        savedContent = content,
        isDirectory = false,
        updatedAtMillis = now,
      )
    } else {
      val openCount = workspaceDao.getFiles(projectId).count { it.isOpenTab }
      WorkspaceFileEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = accountId,
        path = cleanPath,
        name = cleanPath.substringAfterLast('/'),
        parentPath = cleanPath.substringBeforeLast('/', ""),
        isDirectory = false,
        languageId = lang,
        content = content,
        savedContent = content,
        isOpenTab = openCount < 6,
        tabOrder = openCount,
        updatedAtMillis = now,
      )
    }
    workspaceDao.upsertFile(entity)
    workspaceDao.updateActiveFile(projectId, entity.id, now)
    return entity
  }

  private suspend fun refreshDetectedStack(projectId: String) {
    val files = workspaceDao.getFiles(projectId)
    val (lang, framework) = IdeLanguage.detectProjectStack(files)
    workspaceDao.updateDetectedStack(projectId, lang.id, framework)
  }

  private fun resolveDisplayName(uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) return cursor.getString(idx)
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
  }

  private fun isLikelyText(bytes: ByteArray): Boolean {
    if (bytes.isEmpty()) return true
    val sampleSize = minOf(bytes.size, 1024)
    for (i in 0 until sampleSize) {
      if (bytes[i] == 0.toByte()) return false
    }
    return true
  }

  private fun defaultExportMimeFor(file: DriveFileDto): String? = when (file.mimeType) {
    MIME_GOOGLE_DOC -> "text/markdown"
    MIME_GOOGLE_SHEET -> "text/csv"
    MIME_GOOGLE_SLIDE -> "text/plain"
    else -> null
  }

  private fun normalizedImportedFileName(file: DriveFileDto): String = when (file.mimeType) {
    MIME_GOOGLE_DOC -> if (file.name.contains('.')) file.name else "${file.name}.md"
    MIME_GOOGLE_SHEET -> if (file.name.contains('.')) file.name else "${file.name}.csv"
    MIME_GOOGLE_SLIDE -> if (file.name.contains('.')) file.name else "${file.name}.txt"
    else -> file.name
  }

  private fun DriveBackupSummaryDto.toEntity(accountId: String): DriveBackupRecordEntity =
    DriveBackupRecordEntity(
      id = id.ifBlank { UUID.randomUUID().toString() },
      projectId = projectId,
      accountId = accountId,
      projectName = projectName,
      backupName = backupName,
      driveFileId = driveFileId,
      driveFolderId = driveFolderId,
      driveFolderName = driveFolderName,
      webViewLink = webViewLink,
      fileCount = fileCount,
      totalBytes = totalBytes,
      excludedSecretCount = excludedSecretCount,
      triggerType = triggerType,
      status = "SUCCESS",
      createdAtIso = createdAt,
      createdAtMillis = GoogleDriveSyncEngine.parseIsoEpochMillis(createdAt) ?: System.currentTimeMillis(),
    )

  companion object {
    const val PROVIDER_ID = "google_drive"
    const val GOOGLE_DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
    const val DEFAULT_CALLBACK_URI = "devsphere://integrations/google-drive/callback"

    const val MIME_FOLDER = "application/vnd.google-apps.folder"
    const val MIME_GOOGLE_DOC = "application/vnd.google-apps.document"
    const val MIME_GOOGLE_SHEET = "application/vnd.google-apps.spreadsheet"
    const val MIME_GOOGLE_SLIDE = "application/vnd.google-apps.presentation"

    private const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024 // 10 MB

    fun parseFolderList(rawJson: String): Set<String> {
      if (rawJson.isBlank()) return emptySet()
      return runCatching {
        val arr = JSONArray(rawJson)
        buildSet {
          for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotBlank()) add(s)
          }
        }
      }.getOrDefault(emptySet())
    }
  }
}
