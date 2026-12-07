package com.example.feature.drive

import com.example.core.common.AppResult
import com.example.core.database.DriveSyncFileStateEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.network.DriveFileDto
import java.security.MessageDigest
import java.time.Instant

enum class SyncActionType {
  IN_SYNC,
  UPLOAD_NEW,
  UPLOAD_LOCAL_MODIFIED,
  DOWNLOAD_NEW,
  DOWNLOAD_REMOTE_MODIFIED,
  CONFLICT,
}

enum class ConflictResolution {
  KEEP_LOCAL,
  KEEP_REMOTE,
  KEEP_BOTH,
}

enum class DriveMutationAction {
  EDIT,
  RENAME,
  MOVE,
  DELETE,
  SHARE,
  DOWNLOAD,
}

data class SyncPlanItem(
  val localPath: String,
  val localFileId: String?,
  val driveFileId: String?,
  val driveFileName: String?,
  val action: SyncActionType,
  val localContentHash: String?,
  val localUpdatedAtMillis: Long?,
  val remoteModifiedTime: String?,
  val remoteModifiedAtMillis: Long?,
  val remoteChecksum: String?,
  val remoteMimeType: String?,
  val remoteWebViewLink: String?,
  val reason: String,
)

data class SyncPlanSummary(
  val projectId: String,
  val items: List<SyncPlanItem>,
  val excludedSecretPaths: List<String>,
  val excludedBuildPaths: List<String>,
) {
  val uploadCount: Int
    get() = items.count { it.action == SyncActionType.UPLOAD_NEW || it.action == SyncActionType.UPLOAD_LOCAL_MODIFIED }

  val downloadCount: Int
    get() = items.count { it.action == SyncActionType.DOWNLOAD_NEW || it.action == SyncActionType.DOWNLOAD_REMOTE_MODIFIED }

  val conflictCount: Int
    get() = items.count { it.action == SyncActionType.CONFLICT }

  val inSyncCount: Int
    get() = items.count { it.action == SyncActionType.IN_SYNC }

  val actionableItems: List<SyncPlanItem>
    get() = items.filter { it.action != SyncActionType.IN_SYNC }

  val hasChanges: Boolean
    get() = actionableItems.isNotEmpty()
}

data class SyncExecutionResult(
  val uploadedCount: Int,
  val downloadedCount: Int,
  val conflictsResolvedCount: Int,
  val conflictsSkippedCount: Int,
  val failedPaths: List<String>,
)

object GoogleDriveSyncEngine {

  fun sha256Hex(content: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun parseIsoEpochMillis(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    return runCatching { Instant.parse(iso.trim()).toEpochMilli() }.getOrNull()
  }

  fun validateFileCapability(file: DriveFileDto, action: DriveMutationAction): AppResult<Unit> {
    val caps = file.capabilities
    val allowed = when (action) {
      DriveMutationAction.EDIT -> caps.canEdit
      DriveMutationAction.RENAME -> caps.canRename
      DriveMutationAction.MOVE -> caps.canMove
      DriveMutationAction.DELETE -> caps.canDelete
      DriveMutationAction.SHARE -> caps.canShare
      DriveMutationAction.DOWNLOAD -> caps.canDownload
    }
    return if (allowed) {
      AppResult.Success(Unit)
    } else {
      val verb = when (action) {
        DriveMutationAction.EDIT -> "edit"
        DriveMutationAction.RENAME -> "rename"
        DriveMutationAction.MOVE -> "move"
        DriveMutationAction.DELETE -> "delete"
        DriveMutationAction.SHARE -> "share"
        DriveMutationAction.DOWNLOAD -> "download"
      }
      val ownerNote = file.ownerName ?: file.ownerEmail ?: "the file owner"
      AppResult.Error(
        code = "DRIVE_PERMISSION_DENIED",
        message = "You do not have permission to $verb '${file.name}'. Sharing permissions are restricted by $ownerNote.",
      )
    }
  }

  fun buildConflictCopyPath(originalPath: String, timestampMillis: Long = System.currentTimeMillis()): String {
    val clean = originalPath.replace('\\', '/').trimStart('/')
    val parent = clean.substringBeforeLast('/', "")
    val fileName = clean.substringAfterLast('/')
    val dotIndex = fileName.lastIndexOf('.')
    val taggedName = if (dotIndex > 0) {
      "${fileName.substring(0, dotIndex)}_conflict_${timestampMillis}${fileName.substring(dotIndex)}"
    } else {
      "${fileName}_conflict_${timestampMillis}"
    }
    return if (parent.isBlank()) taggedName else "$parent/$taggedName"
  }

  fun computeSyncPlan(
    projectId: String,
    localFiles: List<WorkspaceFileEntity>,
    remoteFiles: List<DriveFileDto>,
    previousStates: List<DriveSyncFileStateEntity>,
    selectedFolders: Set<String> = emptySet(),
  ): SyncPlanSummary {
    val filteredLocal = DriveSecurityFilter.filterProjectFiles(localFiles, selectedFolders)
    val stateByPath = previousStates.associateBy { normalizePath(it.localPath) }
    val stateByDriveId = previousStates.associateBy { it.driveFileId }

    val safeRemoteFiles = remoteFiles.filter { remote ->
      !remote.isFolder &&
        !DriveSecurityFilter.isSensitiveFilePath(remote.name) &&
        !DriveSecurityFilter.isBuildOrVendorPath(remote.name)
    }

    val normalizedSelected = selectedFolders
      .map { it.replace('\\', '/').trim().trim('/') }
      .filter { it.isNotBlank() }
      .toSet()

    val localByPath = filteredLocal.includedFiles.associateBy { normalizePath(it.path) }
    val remoteByDriveId = safeRemoteFiles.associateBy { it.id }
    val remoteByName = safeRemoteFiles.associateBy { normalizePath(it.name) }

    val matchedRemoteIds = HashSet<String>()
    val planItems = mutableListOf<SyncPlanItem>()

    for ((localPath, localFile) in localByPath) {
      val prevState = stateByPath[localPath]
      val remoteFile = prevState?.driveFileId?.let { remoteByDriveId[it] }
        ?: remoteByName[localPath]
        ?: remoteByName[normalizePath(localFile.name)]

      if (remoteFile != null) {
        matchedRemoteIds += remoteFile.id
      }

      val localHash = sha256Hex(localFile.content)
      val remoteEpoch = parseIsoEpochMillis(remoteFile?.modifiedTime)

      if (prevState != null) {
        val localChanged = localHash != prevState.lastSyncedContentHash
        val remoteChanged = if (remoteFile == null) {
          false
        } else {
          hasRemoteChanged(remoteFile, prevState)
        }

        val action: SyncActionType
        val reason: String
        when {
          remoteFile == null -> {
            if (localChanged) {
              action = SyncActionType.CONFLICT
              reason = "Modified locally, but missing from Google Drive since last sync."
            } else {
              action = SyncActionType.UPLOAD_NEW
              reason = "Missing in bound Google Drive folder; ready to re-upload."
            }
          }
          !localChanged && !remoteChanged -> {
            action = SyncActionType.IN_SYNC
            reason = "Matches last synced state."
          }
          localChanged && !remoteChanged -> {
            action = SyncActionType.UPLOAD_LOCAL_MODIFIED
            reason = "Edited locally since last sync."
          }
          !localChanged && remoteChanged -> {
            action = SyncActionType.DOWNLOAD_REMOTE_MODIFIED
            reason = "Updated in Google Drive since last sync."
          }
          else -> {
            action = SyncActionType.CONFLICT
            reason = "Both local workspace and Google Drive changed since last sync."
          }
        }

        planItems += SyncPlanItem(
          localPath = localPath,
          localFileId = localFile.id,
          driveFileId = remoteFile?.id ?: prevState.driveFileId,
          driveFileName = remoteFile?.name ?: localFile.name,
          action = action,
          localContentHash = localHash,
          localUpdatedAtMillis = localFile.updatedAtMillis,
          remoteModifiedTime = remoteFile?.modifiedTime,
          remoteModifiedAtMillis = remoteEpoch,
          remoteChecksum = remoteFile?.checksum,
          remoteMimeType = remoteFile?.mimeType,
          remoteWebViewLink = remoteFile?.webViewLink,
          reason = reason,
        )
      } else {
        // Never synced before
        val action: SyncActionType
        val reason: String
        if (remoteFile == null) {
          action = SyncActionType.UPLOAD_NEW
          reason = "New local file not yet on Google Drive."
        } else if (!remoteFile.checksum.isNullOrBlank() && remoteFile.checksum.equals(localHash, ignoreCase = true)) {
          action = SyncActionType.IN_SYNC
          reason = "Content checksum matches Google Drive."
        } else {
          // Never silently overwrite newer files when no prior sync baseline exists
          val newerSideHint = when {
            remoteEpoch != null && remoteEpoch > localFile.updatedAtMillis ->
              "Google Drive file appears newer and differs from local workspace."
            remoteEpoch != null && localFile.updatedAtMillis > remoteEpoch ->
              "Local file appears newer and differs from Google Drive."
            else ->
              "File exists both locally and on Google Drive with no shared sync baseline."
          }
          action = SyncActionType.CONFLICT
          reason = newerSideHint
        }

        planItems += SyncPlanItem(
          localPath = localPath,
          localFileId = localFile.id,
          driveFileId = remoteFile?.id,
          driveFileName = remoteFile?.name ?: localFile.name,
          action = action,
          localContentHash = localHash,
          localUpdatedAtMillis = localFile.updatedAtMillis,
          remoteModifiedTime = remoteFile?.modifiedTime,
          remoteModifiedAtMillis = remoteEpoch,
          remoteChecksum = remoteFile?.checksum,
          remoteMimeType = remoteFile?.mimeType,
          remoteWebViewLink = remoteFile?.webViewLink,
          reason = reason,
        )
      }
    }

    // Check remaining unmatched remote files in the Drive folder
    for (remoteFile in safeRemoteFiles) {
      if (remoteFile.id in matchedRemoteIds) continue
      val prevState = stateByDriveId[remoteFile.id]
      val candidateLocalPath = normalizePath(prevState?.localPath ?: remoteFile.name)

      if (normalizedSelected.isNotEmpty()) {
        val matchesFolder = normalizedSelected.any { folder ->
          candidateLocalPath == folder || candidateLocalPath.startsWith("$folder/")
        }
        if (!matchesFolder) continue
      }

      planItems += SyncPlanItem(
        localPath = candidateLocalPath,
        localFileId = null,
        driveFileId = remoteFile.id,
        driveFileName = remoteFile.name,
        action = SyncActionType.DOWNLOAD_NEW,
        localContentHash = null,
        localUpdatedAtMillis = null,
        remoteModifiedTime = remoteFile.modifiedTime,
        remoteModifiedAtMillis = parseIsoEpochMillis(remoteFile.modifiedTime),
        remoteChecksum = remoteFile.checksum,
        remoteMimeType = remoteFile.mimeType,
        remoteWebViewLink = remoteFile.webViewLink,
        reason = "New file on Google Drive ready to download.",
      )
    }

    return SyncPlanSummary(
      projectId = projectId,
      items = planItems.sortedWith(compareBy<SyncPlanItem> { it.action != SyncActionType.CONFLICT }.thenBy { it.localPath }),
      excludedSecretPaths = filteredLocal.excludedSecretPaths,
      excludedBuildPaths = filteredLocal.excludedBuildPaths,
    )
  }

  private fun hasRemoteChanged(remote: DriveFileDto, prevState: DriveSyncFileStateEntity): Boolean {
    val prevMod = prevState.lastSyncedRemoteModified
    val remoteMod = remote.modifiedTime
    if (!remoteMod.isNullOrBlank() && !prevMod.isNullOrBlank() && remoteMod != prevMod) {
      return true
    }
    if (!remote.checksum.isNullOrBlank() && !remote.checksum.equals(prevState.lastSyncedContentHash, ignoreCase = true)) {
      return true
    }
    return false
  }

  private fun normalizePath(raw: String): String =
    raw.replace('\\', '/').trim().trimStart('/')
}
