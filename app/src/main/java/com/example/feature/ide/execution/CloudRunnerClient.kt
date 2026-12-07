package com.example.feature.ide.execution

import android.content.Context
import com.example.core.database.WorkspaceFileEntity
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class CloudToolchainStatus(
  val connected: Boolean,
  val endpointUrl: String,
  val hostOs: String = "",
  val installedSdks: Map<String, String> = emptyMap(),
  val supportsRemoteEmulator: Boolean = false,
  val message: String = "",
)

data class CloudCommandResponse(
  val stdout: String,
  val stderr: String,
  val exitCode: Int,
  val durationMs: Long,
  val previewUrl: String? = null,
  val artifactDownloadUrl: String? = null,
  val artifactFileName: String? = null,
  val artifactSha256: String? = null,
)

data class DownloadedArtifact(
  val file: File,
  val sizeBytes: Long,
  val sha256: String,
)

class CloudRunnerClient(baseHttpClient: OkHttpClient) {

  private val runnerClient: OkHttpClient = baseHttpClient.newBuilder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(120, TimeUnit.SECONDS)
    .writeTimeout(60, TimeUnit.SECONDS)
    .callTimeout(180, TimeUnit.SECONDS)
    .build()

  @Volatile
  private var activeCall: Call? = null

  fun cancelActive() {
    activeCall?.cancel()
    activeCall = null
  }

  suspend fun probeToolchain(
    rawUrl: String,
    authToken: String? = null,
  ): CloudToolchainStatus = withContext(Dispatchers.IO) {
    val baseUrl = normalizeBaseUrl(rawUrl)
      ?: return@withContext CloudToolchainStatus(
        connected = false,
        endpointUrl = rawUrl,
        message = "Invalid runner URL. Provide an http:// or https:// DevSphere Cloud Runner endpoint.",
      )

    val reqBuilder = Request.Builder()
      .url("$baseUrl/health")
      .get()
    if (!authToken.isNullOrBlank()) {
      reqBuilder.header("Authorization", "Bearer ${authToken.trim()}")
    }

    try {
      runnerClient.newCall(reqBuilder.build()).execute().use { resp ->
        val rawBody = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          return@withContext CloudToolchainStatus(
            connected = false,
            endpointUrl = baseUrl,
            message = "Runner responded HTTP ${resp.code}: ${rawBody.take(160).ifBlank { resp.message }}",
          )
        }
        val json = JSONObject(rawBody)
        val sdksJson = json.optJSONObject("sdks") ?: json.optJSONObject("toolchains")
        val sdkMap = mutableMapOf<String, String>()
        if (sdksJson != null) {
          val keys = sdksJson.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            val v = sdksJson.optString(k)
            if (v.isNotBlank()) sdkMap[k] = v
          }
        }
        CloudToolchainStatus(
          connected = true,
          endpointUrl = baseUrl,
          hostOs = json.optString("os", json.optString("platform", "Linux Container")),
          installedSdks = sdkMap,
          supportsRemoteEmulator = json.optBoolean("emulatorSupported", false),
          message = "Connected to DevSphere Cloud Runner (${sdkMap.size} verified toolchains)",
        )
      }
    } catch (e: Exception) {
      CloudToolchainStatus(
        connected = false,
        endpointUrl = baseUrl,
        message = "Unable to reach runner (${e.localizedMessage ?: "network error"}).",
      )
    }
  }

  suspend fun executeCommand(
    rawUrl: String,
    authToken: String?,
    projectId: String,
    files: List<WorkspaceFileEntity>,
    command: String,
    envVars: Map<String, String>,
    timeoutSec: Int = 120,
  ): CloudCommandResponse = withContext(Dispatchers.IO) {
    val baseUrl = normalizeBaseUrl(rawUrl)
      ?: return@withContext CloudCommandResponse(
        stdout = "",
        stderr = "Invalid Cloud Runner URL '$rawUrl'. Configure a valid http(s):// runner in Environment Settings.",
        exitCode = 1,
        durationMs = 0L,
      )

    val startedAt = System.currentTimeMillis()
    val fileArray = JSONArray().apply {
      files.filter { !it.isDirectory }.take(400).forEach { f ->
        put(
          JSONObject().apply {
            put("path", f.path)
            put("content", f.content)
          },
        )
      }
    }
    val envJson = JSONObject().apply {
      envVars.forEach { (k, v) -> put(k, v) }
    }
    val payload = JSONObject().apply {
      put("projectId", projectId)
      put("command", command)
      put("timeoutSec", timeoutSec)
      put("env", envJson)
      put("files", fileArray)
    }

    val reqBuilder = Request.Builder()
      .url("$baseUrl/exec")
      .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
    if (!authToken.isNullOrBlank()) {
      reqBuilder.header("Authorization", "Bearer ${authToken.trim()}")
    }

    val call = runnerClient.newCall(reqBuilder.build())
    activeCall = call
    try {
      call.execute().use { resp ->
        val rawBody = resp.body?.string().orEmpty()
        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        if (!resp.isSuccessful) {
          return@withContext CloudCommandResponse(
            stdout = "",
            stderr = "Cloud Runner HTTP ${resp.code}: ${rawBody.take(300).ifBlank { resp.message }}",
            exitCode = 1,
            durationMs = elapsed,
          )
        }
        val json = JSONObject(rawBody)
        val artifactObj = json.optJSONObject("artifact")
        CloudCommandResponse(
          stdout = json.optString("stdout"),
          stderr = json.optString("stderr"),
          exitCode = json.optInt("exitCode", 0),
          durationMs = json.optLong("durationMs", elapsed),
          previewUrl = json.optString("previewUrl").ifBlank { null },
          artifactDownloadUrl = artifactObj?.optString("downloadUrl")?.ifBlank { null },
          artifactFileName = artifactObj?.optString("fileName")?.ifBlank { null },
          artifactSha256 = artifactObj?.optString("sha256")?.ifBlank { null },
        )
      }
    } catch (e: Exception) {
      val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
      val cancelled = call.isCanceled()
      CloudCommandResponse(
        stdout = "",
        stderr = if (cancelled) "Execution cancelled by user." else "Cloud Runner request failed: ${e.localizedMessage ?: "network error"}",
        exitCode = if (cancelled) 130 else 1,
        durationMs = elapsed,
      )
    } finally {
      activeCall = null
    }
  }

  suspend fun downloadVerifiedArtifact(
    context: Context,
    rawBaseUrl: String,
    authToken: String?,
    artifactUrl: String,
    projectId: String,
    suggestedName: String,
    expectedSha256: String?,
  ): Result<DownloadedArtifact> = withContext(Dispatchers.IO) {
    runCatching {
      val resolvedUrl = if (artifactUrl.startsWith("http://") || artifactUrl.startsWith("https://")) {
        artifactUrl
      } else {
        val base = normalizeBaseUrl(rawBaseUrl) ?: error("Invalid Cloud Runner URL")
        "$base/${artifactUrl.trimStart('/')}"
      }
      val reqBuilder = Request.Builder().url(resolvedUrl).get()
      if (!authToken.isNullOrBlank()) {
        reqBuilder.header("Authorization", "Bearer ${authToken.trim()}")
      }
      val artifactDir = File(context.filesDir, "ide_artifacts/$projectId").apply { mkdirs() }
      val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "artifact.bin" }
      val destFile = File(artifactDir, safeName)

      runnerClient.newCall(reqBuilder.build()).execute().use { resp ->
        if (!resp.isSuccessful) error("Artifact download HTTP ${resp.code}")
        val bodyStream = resp.body?.byteStream() ?: error("Empty artifact response")
        destFile.outputStream().use { out ->
          bodyStream.copyTo(out)
        }
      }
      if (!destFile.exists() || destFile.length() == 0L) {
        destFile.delete()
        error("Downloaded artifact is empty.")
      }
      val actualSha = computeSha256(destFile)
      if (!expectedSha256.isNullOrBlank() && !actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
        destFile.delete()
        error("Artifact checksum verification failed (expected $expectedSha256, got $actualSha).")
      }
      DownloadedArtifact(destFile, destFile.length(), actualSha)
    }
  }

  companion object {
    fun normalizeBaseUrl(raw: String): String? {
      val trimmed = raw.trim().trimEnd('/')
      if (trimmed.isBlank()) return null
      if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
      return trimmed
    }

    fun computeSha256(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().use { input ->
        val buf = ByteArray(8192)
        var read = input.read(buf)
        while (read > 0) {
          digest.update(buf, 0, read)
          read = input.read(buf)
        }
      }
      return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun parseEnvFile(files: List<WorkspaceFileEntity>): Map<String, String> {
      val envFile = files.firstOrNull { !it.isDirectory && it.name == ".env" } ?: return emptyMap()
      val map = linkedMapOf<String, String>()
      envFile.content.lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains('=')) {
          val key = trimmed.substringBefore('=').trim()
          val value = trimmed.substringAfter('=').trim().removeSurrounding("\"").removeSurrounding("'")
          if (key.isNotBlank()) map[key] = value
        }
      }
      return map
    }

    fun serializeEnvFile(vars: Map<String, String>): String =
      vars.entries.joinToString("\n") { (k, v) -> "$k=$v" } + if (vars.isNotEmpty()) "\n" else ""
  }
}
