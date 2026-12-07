package com.example.feature.ide.cloud

import com.example.core.database.WorkspaceFileEntity
import com.example.core.network.NetworkConfig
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

/**
 * Authenticated proxy client targeting DevSphere's Next.js backend (`/api/v1/cloud/...` and `/api/v1/github-actions/...`).
 * Master Daytona, E2B, and GitHub secrets stay strictly server-side when using Backend Proxy mode.
 */
class BackendCloudProxyClient(
  authedHttpClient: OkHttpClient,
  private val apiBaseUrl: String = NetworkConfig.baseUrl,
) {

  private val client: OkHttpClient = authedHttpClient.newBuilder()
    .connectTimeout(20, TimeUnit.SECONDS)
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

  private fun endpoint(path: String): String =
    "${apiBaseUrl.trimEnd('/')}/${path.trimStart('/')}"

  suspend fun testProvider(providerId: CloudProviderId): CloudConnectionResult = withContext(Dispatchers.IO) {
    try {
      val req = Request.Builder()
        .url(endpoint("cloud/providers/${providerId.id}/health"))
        .get()
        .build()
      client.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (resp.code == 404 || resp.code == 501) {
          return@withContext CloudConnectionResult(
            connected = false,
            providerId = providerId,
            authMode = CloudAuthMode.BACKEND_PROXY,
            healthStatus = "Backend Route Pending",
            message = "DevSphere Next.js backend does not expose /api/v1/cloud/providers/${providerId.id}/health yet (HTTP ${resp.code}). Deploy the backend proxy routes or switch this provider to Personal Key (Android Keystore Vault).",
          )
        }
        val envelope = parseDataEnvelope(raw, resp.code, resp.message)
        val sandboxesArr = envelope.optJSONArray("sandboxes") ?: JSONArray()
        val sandboxes = (0 until sandboxesArr.length()).mapNotNull { i ->
          sandboxesArr.optJSONObject(i)?.let { parseSandbox(it, providerId) }
        }
        val usageJson = envelope.optJSONObject("usage")
        val usage = usageJson?.let {
          CloudUsageSummary(
            activeSandboxes = it.optInt("activeSandboxes", sandboxes.count { s -> s.status == SandboxLifecycleState.RUNNING }),
            maxSandboxes = it.optInt("maxSandboxes", 0).takeIf { m -> m > 0 },
            cpuUsedPercent = it.optDouble("cpuUsedPercent").takeIf { d -> !d.isNaN() },
            memoryUsedMb = it.optInt("memoryUsedMb", 0).takeIf { m -> m > 0 },
            storageUsedMb = it.optInt("storageUsedMb", 0).takeIf { m -> m > 0 },
            creditsRemaining = it.optString("creditsRemaining").takeIf { s -> s.isNotBlank() },
            billingNote = it.optString("billingNote").takeIf { s -> s.isNotBlank() },
          )
        }
        CloudConnectionResult(
          connected = envelope.optBoolean("connected", true),
          providerId = providerId,
          authMode = CloudAuthMode.BACKEND_PROXY,
          accountLabel = envelope.optString("accountLabel").takeIf { it.isNotBlank() },
          healthStatus = envelope.optString("healthStatus", "Connected"),
          sandboxes = sandboxes,
          usage = usage,
          limitationsNote = envelope.optString("limitationsNote"),
          message = envelope.optString("message", "Connected via DevSphere Next.js backend."),
        )
      }
    } catch (e: Exception) {
      CloudConnectionResult(
        connected = false,
        providerId = providerId,
        authMode = CloudAuthMode.BACKEND_PROXY,
        healthStatus = "Proxy Error",
        message = e.message ?: "Unable to reach DevSphere backend cloud proxy.",
      )
    }
  }

  suspend fun createSandbox(
    providerId: CloudProviderId,
    projectId: String,
    projectName: String,
    runtimeImage: String?,
    autoStopMinutes: Int,
  ): Result<CloudSandboxInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val payload = JSONObject().apply {
        put("provider", providerId.id)
        put("projectId", projectId)
        put("projectName", projectName)
        if (!runtimeImage.isNullOrBlank()) put("runtimeImage", runtimeImage)
        put("autoStopMinutes", autoStopMinutes)
      }
      val req = Request.Builder()
        .url(endpoint("cloud/sandboxes"))
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val data = parseDataEnvelope(resp.body?.string().orEmpty(), resp.code, resp.message)
        parseSandbox(data.optJSONObject("sandbox") ?: data, providerId)
      }
    }
  }

  suspend fun controlSandbox(
    providerId: CloudProviderId,
    projectId: String,
    sandboxId: String,
    action: String,
  ): Result<CloudSandboxInfo?> = withContext(Dispatchers.IO) {
    runCatching {
      val payload = JSONObject().apply {
        put("provider", providerId.id)
        put("projectId", projectId)
        put("action", action)
      }
      val req = Request.Builder()
        .url(endpoint("cloud/sandboxes/$sandboxId/lifecycle"))
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val data = parseDataEnvelope(resp.body?.string().orEmpty(), resp.code, resp.message)
        if (action == "delete") null else parseSandbox(data.optJSONObject("sandbox") ?: data, providerId)
      }
    }
  }

  suspend fun syncFiles(
    providerId: CloudProviderId,
    projectId: String,
    sandboxId: String,
    files: List<WorkspaceFileEntity>,
  ): Result<CloudSyncResult> = withContext(Dispatchers.IO) {
    runCatching {
      val fileArray = JSONArray().apply {
        files.filter { !it.isDirectory }.take(500).forEach { f ->
          put(JSONObject().put("path", f.path).put("content", f.content))
        }
      }
      val payload = JSONObject().apply {
        put("provider", providerId.id)
        put("projectId", projectId)
        put("files", fileArray)
      }
      val req = Request.Builder()
        .url(endpoint("cloud/sandboxes/$sandboxId/files"))
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val data = parseDataEnvelope(resp.body?.string().orEmpty(), resp.code, resp.message)
        CloudSyncResult(
          uploadedCount = data.optInt("uploadedCount", fileArray.length()),
          workingDir = data.optString("workingDir", "/workspace"),
          syncedAtMillis = System.currentTimeMillis(),
          message = data.optString("message", "Synced files via backend proxy."),
        )
      }
    }
  }

  suspend fun executeCommand(
    providerId: CloudProviderId,
    projectId: String,
    sandboxId: String,
    command: String,
    cwd: String?,
    envVars: Map<String, String>,
  ): CloudExecResult = withContext(Dispatchers.IO) {
    val startedAt = System.currentTimeMillis()
    val payload = JSONObject().apply {
      put("provider", providerId.id)
      put("projectId", projectId)
      put("command", command)
      if (!cwd.isNullOrBlank()) put("cwd", cwd)
      if (envVars.isNotEmpty()) {
        put("env", JSONObject().apply { envVars.forEach { (k, v) -> put(k, v) } })
      }
    }
    val req = Request.Builder()
      .url(endpoint("cloud/sandboxes/$sandboxId/exec"))
      .post(payload.toString().toRequestBody(JSON_MEDIA))
      .build()
    val call = client.newCall(req)
    activeCall = call
    try {
      call.execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        val data = parseDataEnvelope(raw, resp.code, resp.message)
        CloudExecResult(
          stdout = data.optString("stdout"),
          stderr = data.optString("stderr"),
          exitCode = data.optInt("exitCode", 0),
          durationMs = data.optLong("durationMs", (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)),
          providerId = providerId,
          sandboxId = sandboxId,
          workingDir = data.optString("workingDir", cwd ?: "/workspace"),
          previewUrl = data.optString("previewUrl").takeIf { it.isNotBlank() },
          sessionExpired = data.optBoolean("sessionExpired", false),
        )
      }
    } catch (e: Exception) {
      CloudExecResult(
        stdout = "",
        stderr = if (call.isCanceled()) "Command cancelled." else (e.message ?: "Backend proxy execution error."),
        exitCode = if (call.isCanceled()) 130 else 1,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        providerId = providerId,
        sandboxId = sandboxId,
        workingDir = cwd ?: "/workspace",
      )
    } finally {
      activeCall = null
    }
  }

  suspend fun getPreviewUrl(
    providerId: CloudProviderId,
    projectId: String,
    sandboxId: String,
    port: Int,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val req = Request.Builder()
        .url(endpoint("cloud/sandboxes/$sandboxId/preview?provider=${providerId.id}&projectId=$projectId&port=$port"))
        .get()
        .build()
      client.newCall(req).execute().use { resp ->
        val data = parseDataEnvelope(resp.body?.string().orEmpty(), resp.code, resp.message)
        val url = data.optString("previewUrl").ifBlank { data.optString("url") }
        if (url.isBlank()) error("Backend proxy did not return a preview URL for port $port.")
        url
      }
    }
  }

  private fun parseSandbox(json: JSONObject, providerId: CloudProviderId): CloudSandboxInfo =
    CloudSandboxInfo(
      sandboxId = json.optString("sandboxId").ifBlank { json.optString("id") },
      providerId = providerId,
      status = SandboxLifecycleState.fromRaw(json.optString("status").ifBlank { json.optString("state") }),
      workingDir = json.optString("workingDir", "/workspace"),
      runtimeImage = json.optString("runtimeImage", "default"),
      cpuCores = json.optInt("cpuCores", 0).takeIf { it > 0 },
      memoryMb = json.optInt("memoryMb", 0).takeIf { it > 0 },
      diskGb = json.optInt("diskGb", 0).takeIf { it > 0 },
      expiresAt = json.optString("expiresAt").takeIf { it.isNotBlank() },
      previewUrl = json.optString("previewUrl").takeIf { it.isNotBlank() },
    )

  private fun parseDataEnvelope(raw: String, httpCode: Int, httpMessage: String): JSONObject {
    if (httpCode !in 200..299) {
      val errMsg = runCatching {
        val obj = JSONObject(raw)
        obj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { obj.optString("message") }
      }.getOrDefault("")
      error(errMsg.ifBlank { "Backend HTTP $httpCode: $httpMessage" })
    }
    val obj = JSONObject(raw)
    if (obj.has("success") && !obj.optBoolean("success", false)) {
      val msg = obj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { "Backend returned failure." }
      error(msg)
    }
    return obj.optJSONObject("data") ?: obj
  }

  companion object {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
  }
}
