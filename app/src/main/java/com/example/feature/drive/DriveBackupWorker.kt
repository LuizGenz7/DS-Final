package com.example.feature.drive

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.DevSphereApplication
import com.example.core.common.AppResult
import com.example.core.datastore.DriveBackupPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

class DriveBackupWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val container = (applicationContext as? DevSphereApplication)?.appContainer ?: return Result.failure()
    if (!container.sessionStorage.hasActiveSession()) {
      return Result.success()
    }

    val prefs = container.preferencesRepository.driveBackupPreferences.first()
    if (!prefs.autoBackupEnabled) {
      return Result.success()
    }

    val driveRepo = container.googleDriveRepository
    val driveStatus = driveRepo.getCachedDriveStatus()
    if (!driveStatus.connected || driveStatus.authExpired) {
      val reason = if (driveStatus.authExpired) {
        "Skipped: Google Drive authorization expired"
      } else {
        "Skipped: Google Drive not connected"
      }
      container.preferencesRepository.updateDriveBackupPreferences {
        it.copy(
          lastScheduledBackupAtMillis = System.currentTimeMillis(),
          lastScheduledBackupStatus = reason,
        )
      }
      return Result.success()
    }

    val accountId = container.sessionStorage.getCurrentAccountId()
    val workspaceDao = container.database.workspaceDao()
    val targetProject = prefs.defaultBackupProjectId?.let { workspaceDao.getProject(it) }
      ?: workspaceDao.observeProjects(accountId).first().firstOrNull()

    if (targetProject == null) {
      container.preferencesRepository.updateDriveBackupPreferences {
        it.copy(
          lastScheduledBackupAtMillis = System.currentTimeMillis(),
          lastScheduledBackupStatus = "Skipped: No IDE projects to back up",
        )
      }
      return Result.success()
    }

    val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    val backupName = "${targetProject.name.trim().replace(' ', '_')}_auto_$dateTag"

    return when (
      val res = driveRepo.backupProjectToDrive(
        projectId = targetProject.id,
        folderId = prefs.defaultBackupFolderId,
        folderName = prefs.defaultBackupFolderName,
        backupName = backupName,
        overwriteBackupId = null,
        triggerType = "scheduled",
      )
    ) {
      is AppResult.Success -> {
        container.preferencesRepository.updateDriveBackupPreferences {
          it.copy(
            lastScheduledBackupAtMillis = System.currentTimeMillis(),
            lastScheduledBackupStatus = "Backed up '${targetProject.name}' (${res.data.fileCount} files)",
          )
        }
        Result.success()
      }
      is AppResult.Error -> {
        container.preferencesRepository.updateDriveBackupPreferences {
          it.copy(
            lastScheduledBackupAtMillis = System.currentTimeMillis(),
            lastScheduledBackupStatus = "Failed: ${res.message}",
          )
        }
        if (res.retryable) Result.retry() else Result.success()
      }
    }
  }
}

object DriveBackupScheduler {
  private const val UNIQUE_WORK_NAME = "devsphere_drive_auto_backup"

  fun scheduleOrCancel(context: Context, prefs: DriveBackupPreferences) {
    val wm = WorkManager.getInstance(context.applicationContext)
    if (!prefs.autoBackupEnabled) {
      wm.cancelUniqueWork(UNIQUE_WORK_NAME)
      return
    }
    val intervalHours = prefs.backupIntervalHours.coerceAtLeast(6).toLong()
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(NetworkType.CONNECTED)
      .setRequiresBatteryNotLow(true)
      .build()

    val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(intervalHours, TimeUnit.HOURS)
      .setConstraints(constraints)
      .build()

    wm.enqueueUniquePeriodicWork(
      UNIQUE_WORK_NAME,
      ExistingPeriodicWorkPolicy.UPDATE,
      request,
    )
  }
}
