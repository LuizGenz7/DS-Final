package com.example.core.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.core.common.AppResult
import com.example.core.network.AppConfigDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.safeApiCall
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

enum class UpdateStateStatus {
  UP_TO_DATE,
  OPTIONAL_UPDATE_AVAILABLE,
  FORCED_UPDATE_REQUIRED,
  DOWNLOADING,
  DOWNLOADED_READY,
  DOWNLOAD_FAILED,
  CHECK_FAILED,
}

data class AppUpdateState(
  val status: UpdateStateStatus = UpdateStateStatus.UP_TO_DATE,
  val latestConfig: AppConfigDto? = null,
  val installedVersionCode: Long = 0L,
  val installedVersionName: String = "",
  val downloadProgress: Float = 0f,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val errorMessage: String? = null,
  val lastCheckedMillis: Long = 0L,
)

class AppUpdateManager(
  private val context: Context,
  private val api: DevSphereApiService,
  private val httpClient: OkHttpClient,
) {
  private val appContext = context.applicationContext
  private val _updateState = MutableStateFlow(AppUpdateState())
  val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

  init {
    val (code, name) = getInstalledVersionInfo(appContext)
    _updateState.update { it.copy(installedVersionCode = code, installedVersionName = name) }
  }

  private fun getInstalledVersionInfo(ctx: Context): Pair<Long, String> {
    return runCatching {
      val pInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)
      } else {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0)
      }
      val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pInfo.longVersionCode
      } else {
        @Suppress("DEPRECATION")
        pInfo.versionCode.toLong()
      }
      val name = pInfo.versionName.orEmpty().ifBlank { "1.0.0" }
      code to name
    }.getOrDefault(BuildConfig.VERSION_CODE.toLong() to BuildConfig.VERSION_NAME)
  }

  suspend fun checkForUpdates(forceCheck: Boolean = false): AppUpdateState = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val current = _updateState.value
    if (!forceCheck && now - current.lastCheckedMillis < 30_000L && current.status != UpdateStateStatus.CHECK_FAILED) {
      return@withContext current
    }

    val (installedCode, installedName) = getInstalledVersionInfo(appContext)
    val res = safeApiCall { api.getAppConfig() }

    when (res) {
      is AppResult.Success -> {
        val cfg = res.data
        val latestCode = cfg.latestVersionCode.toLong()
        val minCode = cfg.minimumSupportedVersionCode.toLong()

        val evaluatedStatus = when {
          installedCode < minCode || (cfg.forceUpdate && installedCode < latestCode) ->
            UpdateStateStatus.FORCED_UPDATE_REQUIRED
          installedCode < latestCode -> {
            val localApkFile = getStoredApkFile(cfg.latestVersionName)
            if (localApkFile.exists() && localApkFile.length() > 0) {
              UpdateStateStatus.DOWNLOADED_READY
            } else {
              UpdateStateStatus.OPTIONAL_UPDATE_AVAILABLE
            }
          }
          else -> UpdateStateStatus.UP_TO_DATE
        }

        _updateState.update {
          it.copy(
            status = evaluatedStatus,
            latestConfig = cfg,
            installedVersionCode = installedCode,
            installedVersionName = installedName,
            errorMessage = null,
            lastCheckedMillis = now,
          )
        }
        _updateState.value
      }
      is AppResult.Error -> {
        val existingCfg = current.latestConfig
        val fallbackStatus = if (existingCfg != null && installedCode < existingCfg.minimumSupportedVersionCode.toLong()) {
          UpdateStateStatus.FORCED_UPDATE_REQUIRED
        } else if (existingCfg != null && installedCode < existingCfg.latestVersionCode.toLong()) {
          current.status
        } else {
          UpdateStateStatus.CHECK_FAILED
        }
        _updateState.update {
          it.copy(
            status = fallbackStatus,
            installedVersionCode = installedCode,
            installedVersionName = installedName,
            errorMessage = res.message,
            lastCheckedMillis = now,
          )
        }
        _updateState.value
      }
    }
  }

  fun getStoredApkFile(versionName: String): File {
    val cleanVersion = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val dir = File(appContext.filesDir, "updates")
    if (!dir.exists()) dir.mkdirs()
    return File(dir, "devsphere-$cleanVersion.apk")
  }

  suspend fun downloadAndVerifyUpdate(onProgress: (Float, Long, Long) -> Unit = { _, _, _ -> }): Boolean = withContext(Dispatchers.IO) {
    val cfg = _updateState.value.latestConfig ?: return@withContext false
    val downloadUrl = cfg.downloadUrl.trim()
    if (!downloadUrl.startsWith("https://", ignoreCase = true)) {
      _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "Insecure download URL") }
      return@withContext false
    }

    _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOADING, downloadProgress = 0f, errorMessage = null) }
    val apkFile = getStoredApkFile(cfg.latestVersionName)

    try {
      val request = Request.Builder().url(downloadUrl).get().build()
      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "HTTP error ${response.code}") }
          return@withContext false
        }

        val body = response.body ?: run {
          _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "Empty response body") }
          return@withContext false
        }

        val contentLength = body.contentLength().takeIf { it > 0 } ?: cfg.apkSizeBytes.takeIf { it > 0 } ?: 0L

        body.byteStream().use { input ->
          apkFile.outputStream().use { output ->
            val buffer = ByteArray(8192)
            var downloaded = 0L
            while (true) {
              val read = input.read(buffer)
              if (read < 0) break
              output.write(buffer, 0, read)
              downloaded += read
              val progress = if (contentLength > 0L) {
                (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 0.99f)
              } else {
                0.5f
              }
              _updateState.update {
                it.copy(downloadProgress = progress, downloadedBytes = downloaded, totalBytes = contentLength)
              }
              onProgress(progress, downloaded, contentLength)
            }
            output.flush()
          }
        }
      }

      if (!apkFile.exists() || apkFile.length() <= 0L) {
        _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "Downloaded file is empty") }
        return@withContext false
      }

      if (cfg.apkSizeBytes > 0L && apkFile.length() < cfg.apkSizeBytes * 0.95) {
        apkFile.delete()
        _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "File size mismatch") }
        return@withContext false
      }

      if (cfg.apkSha256.isNotBlank()) {
        val calculatedSha = calculateSha256(apkFile)
        if (!calculatedSha.equals(cfg.apkSha256.trim(), ignoreCase = true)) {
          apkFile.delete()
          _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "SHA-256 checksum verification failed") }
          return@withContext false
        }
      }

      val pManager = appContext.packageManager
      val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
          pManager.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
        }.getOrNull()
      } else {
        @Suppress("DEPRECATION")
        pManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
      }

      if (archiveInfo == null || archiveInfo.packageName != appContext.packageName) {
        apkFile.delete()
        _updateState.update { it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "APK package ID does not match DevSphere") }
        return@withContext false
      }

      _updateState.update {
        it.copy(
          status = UpdateStateStatus.DOWNLOADED_READY,
          downloadProgress = 1f,
          downloadedBytes = apkFile.length(),
          totalBytes = apkFile.length(),
        )
      }
      true
    } catch (ce: kotlinx.coroutines.CancellationException) {
      apkFile.delete()
      _updateState.update {
        it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = "Download cancelled")
      }
      throw ce
    } catch (t: Throwable) {
      apkFile.delete()
      _updateState.update {
        it.copy(status = UpdateStateStatus.DOWNLOAD_FAILED, errorMessage = t.localizedMessage ?: "Download interrupted")
      }
      false
    }
  }

  private fun calculateSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(8192)
      while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  fun launchInstall(context: Context, versionName: String): Boolean {
    val apkFile = getStoredApkFile(versionName)
    if (!apkFile.exists() || apkFile.length() <= 0L) return false

    return runCatching {
      val apkUri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
      )
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(apkUri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }
}
