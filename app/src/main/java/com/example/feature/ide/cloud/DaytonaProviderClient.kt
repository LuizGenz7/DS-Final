package com.example.feature.ide.cloud

import com.example.core.database.WorkspaceFileEntity
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Genuine REST client for Daytona Cloud (`https://app.daytona.io/api` + Toolbox proxy).
 * Zero mock outputs: all lifecycle calls, file uploads, and process executions run against live Daytona APIs.
 */
class DaytonaProviderClient(baseHttpClient: OkHttpClient) {

  private val client: OkHttpClient = baseHttpClient.newBuilder()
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

  private fun cleanBaseUrl(rawUrl: String): String =
    rawUrl.trim().ifBlank { DEFAULT_API_BASE }.trimEnd('/')

  private fun toolboxUrlFor(sandbox: CloudSandboxInfo, baseUrl: String): String {
    val explicit = sandbox.toolboxBaseUrl?.trimEnd('/')
    if (!explicit.isNullOrBlank()) return explicit
    return if (baseUrl.contains("app.daytona.io")) {
      "$DEFAULT_TOOLBOX_BASE/${sandbox.sandboxId}"
    } else {
      "$baseUrl/toolbox/${sandbox.sandboxId}"
    }
  }

  suspend fun testConnection(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
  ): CloudConnectionResult = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
      return@withContext CloudConnectionResult(
        connected = false,
        providerId = CloudProviderId.DAYTONA,
        authMode = CloudAuthMode.DIRECT_BYOK,
        healthStatus = "Missing API Key",
        message = "Enter your Daytona API key or switch to Backend Proxy mode.",
      )
    }

    val baseUrl = cleanBaseUrl(rawBaseUrl)
    try {
      val sandboxes = listSandboxesInternal(apiKey, baseUrl)
      val accountInfo = fetchAccountLabelInternal(apiKey, baseUrl)
      val activeCount = sandboxes.count { it.status == SandboxLifecycleState.RUNNING }
      val totalCpu = sandboxes.filter { it.status == SandboxLifecycleState.RUNNING }.sumOf { it.cpuCores ?: 0 }
      val totalMem = sandboxes.filter { it.status == SandboxLifecycleState.RUNNING }.sumOf { it.memoryMb ?: 0 }

      CloudConnectionResult(
        connected = true,
        providerId = CloudProviderId.DAYTONA,
        authMode = CloudAuthMode.DIRECT_BYOK,
        accountLabel = accountInfo ?: "Daytona Account (${sandboxes.size} sandboxes)",
        healthStatus = "Connected",
        sandboxes = sandboxes,
        usage = CloudUsageSummary(
          activeSandboxes = activeCount,
          memoryUsedMb = totalMem.takeIf { it > 0 },
          billingNote = if (totalCpu > 0) "Running $activeCount sandbox(es), ${totalCpu} vCPU allocated. Billing follows your Daytona plan." else "Connected to Daytona Cloud.",
        ),
        limitationsNote = "Supports start, stop, pause/archive, resume, terminal execution, and signed port previews.",
        message = "Daytona connected ($activeCount active / ${sandboxes.size} total sandboxes).",
      )
    } catch (e: Exception) {
      CloudConnectionResult(
        connected = false,
        providerId = CloudProviderId.DAYTONA,
        authMode = CloudAuthMode.DIRECT_BYOK,
        healthStatus = "Connection Error",
        message = e.message ?: "Unable to connect to Daytona.",
      )
    }
  }

  suspend fun listSandboxes(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
  ): Result<List<CloudSandboxInfo>> = withContext(Dispatchers.IO) {
    runCatching { listSandboxesInternal(apiKey, cleanBaseUrl(rawBaseUrl)) }
  }

  private fun listSandboxesInternal(apiKey: String, baseUrl: String): List<CloudSandboxInfo> {
    val req = Request.Builder()
      .url("$baseUrl/sandbox")
      .header("Authorization", "Bearer $apiKey")
      .header("Accept", "application/json")
      .get()
      .build()
    return client.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        error("Daytona API HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
      }
      val arr = if (body.trimStart().startsWith("[")) {
        JSONArray(body)
      } else {
        val obj = JSONObject(body)
        obj.optJSONArray("items") ?: obj.optJSONArray("sandboxes") ?: obj.optJSONArray("data") ?: JSONArray()
      }
      (0 until arr.length()).mapNotNull { i ->
        arr.optJSONObject(i)?.let { parseSandboxJson(it, baseUrl) }
      }
    }
  }

  private fun fetchAccountLabelInternal(apiKey: String, baseUrl: String): String? = runCatching {
    val req = Request.Builder()
      .url("$baseUrl/user")
      .header("Authorization", "Bearer $apiKey")
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@use null
      val json = JSONObject(resp.body?.string().orEmpty())
      json.optString("email").ifBlank { json.optString("name").ifBlank { json.optString("id") } }
        .takeIf { it.isNotBlank() }
    }
  }.getOrNull()

  suspend fun createSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    projectName: String,
    runtimeImage: String?,
    autoStopMinutes: Int,
    envVars: Map<String, String>,
  ): Result<CloudSandboxInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val cleanName = projectName.lowercase().replace(Regex("[^a-z0-9-]"), "-").take(28).trim('-')
        .ifBlank { "devsphere" }
      val payload = JSONObject().apply {
        put("name", "$cleanName-${System.currentTimeMillis() % 10000}")
        if (!runtimeImage.isNullOrBlank() && runtimeImage != "default") {
          put("snapshot", runtimeImage)
        }
        put("autoStopInterval", autoStopMinutes.coerceIn(5, 240))
        if (envVars.isNotEmpty()) {
          put("env", JSONObject().apply { envVars.forEach { (k, v) -> put(k, v) } })
        }
      }
      val req = Request.Builder()
        .url("$baseUrl/sandbox")
        .header("Authorization", "Bearer $apiKey")
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Daytona create sandbox HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        parseSandboxJson(JSONObject(body), baseUrl)
      }
    }
  }

  suspend fun getSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandboxId: String,
  ): Result<CloudSandboxInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val req = Request.Builder()
        .url("$baseUrl/sandbox/$sandboxId")
        .header("Authorization", "Bearer $apiKey")
        .get()
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Daytona status HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        parseSandboxJson(JSONObject(body), baseUrl)
      }
    }
  }

  suspend fun controlSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandboxId: String,
    action: String, // start | stop | pause | resume | delete
  ): Result<CloudSandboxInfo?> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val cleanAction = action.lowercase().trim()
      if (cleanAction == "delete") {
        val req = Request.Builder()
          .url("$baseUrl/sandbox/$sandboxId")
          .header("Authorization", "Bearer $apiKey")
          .delete()
          .build()
        client.newCall(req).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) error("Daytona delete HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        }
        return@runCatching null
      }

      val endpointAction = if (cleanAction == "resume") "start" else cleanAction
      val req = Request.Builder()
        .url("$baseUrl/sandbox/$sandboxId/$endpointAction")
        .header("Authorization", "Bearer $apiKey")
        .post("{}".toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Daytona $cleanAction HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        if (body.trimStart().startsWith("{")) parseSandboxJson(JSONObject(body), baseUrl) else {
          getSandbox(apiKey, baseUrl, sandboxId).getOrNull()
        }
      }
    }
  }

  suspend fun uploadProjectFiles(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandbox: CloudSandboxInfo,
    files: List<WorkspaceFileEntity>,
  ): Result<CloudSyncResult> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val toolboxBase = toolboxUrlFor(sandbox, baseUrl)
      val nonDirs = files.filter { !it.isDirectory }
      val workDir = sandbox.workingDir.trimEnd('/').ifBlank { "/home/daytona" }
      var uploaded = 0

      for (file in nonDirs) {
        val remotePath = "$workDir/${file.path.trimStart('/')}"
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8")
        val multipartBody = MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart(
            "file",
            file.name,
            file.content.toByteArray(Charsets.UTF_8).toRequestBody("application/octet-stream".toMediaType()),
          )
          .build()
        val req = Request.Builder()
          .url("$toolboxBase/files/upload-v2?path=$encodedPath")
          .header("Authorization", "Bearer $apiKey")
          .post(multipartBody)
          .build()
        var ok = client.newCall(req).execute().use { resp -> resp.isSuccessful }
        if (!ok) {
          // Fallback for toolbox versions serving /files/upload
          val fallbackReq = Request.Builder()
            .url("$toolboxBase/files/upload?path=$encodedPath")
            .header("Authorization", "Bearer $apiKey")
            .post(multipartBody)
            .build()
          client.newCall(fallbackReq).execute().use { resp ->
            val err = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Upload failed for ${file.path} (HTTP ${resp.code}): ${extractApiError(err, resp.message)}")
            ok = true
          }
        }
        if (ok) uploaded++
      }

      CloudSyncResult(
        uploadedCount = uploaded,
        workingDir = workDir,
        syncedAtMillis = System.currentTimeMillis(),
        message = "Synced $uploaded file(s) to Daytona sandbox ${sandbox.sandboxId.take(10)}.",
      )
    }
  }

  suspend fun executeCommand(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandbox: CloudSandboxInfo,
    command: String,
    cwd: String? = null,
    envVars: Map<String, String> = emptyMap(),
    timeoutSec: Int = 120,
  ): CloudExecResult = withContext(Dispatchers.IO) {
    val startedAt = System.currentTimeMillis()
    val baseUrl = cleanBaseUrl(rawBaseUrl)
    val toolboxBase = toolboxUrlFor(sandbox, baseUrl)
    val workDir = cwd?.takeIf { it.isNotBlank() } ?: sandbox.workingDir

    val payload = JSONObject().apply {
      put("command", command)
      put("cwd", workDir)
      put("timeout", timeoutSec.coerceIn(5, 600))
      if (envVars.isNotEmpty()) {
        put("env", JSONObject().apply { envVars.forEach { (k, v) -> put(k, v) } })
      }
    }

    val req = Request.Builder()
      .url("$toolboxBase/process/execute")
      .header("Authorization", "Bearer $apiKey")
      .post(payload.toString().toRequestBody(JSON_MEDIA))
      .build()

    val call = client.newCall(req)
    activeCall = call
    try {
      call.execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        if (!resp.isSuccessful) {
          return@withContext CloudExecResult(
            stdout = "",
            stderr = "Daytona exec HTTP ${resp.code}: ${extractApiError(raw, resp.message)}",
            exitCode = if (resp.code == 404 || resp.code == 410) 1 else resp.code,
            durationMs = dur,
            providerId = CloudProviderId.DAYTONA,
            sandboxId = sandbox.sandboxId,
            workingDir = workDir,
            sessionExpired = resp.code == 404 || resp.code == 410,
          )
        }
        val json = JSONObject(raw)
        val stdout = json.optString("result").ifBlank { json.optString("stdout") }
        val stderr = json.optString("stderr")
        val exitCode = json.optInt("exitCode", 0)
        CloudExecResult(
          stdout = stdout,
          stderr = stderr,
          exitCode = exitCode,
          durationMs = dur,
          providerId = CloudProviderId.DAYTONA,
          sandboxId = sandbox.sandboxId,
          workingDir = workDir,
          previewUrl = extractPreviewUrl(stdout),
        )
      }
    } catch (e: Exception) {
      CloudExecResult(
        stdout = "",
        stderr = if (call.isCanceled()) "Command cancelled by user." else (e.message ?: "Daytona execution failed."),
        exitCode = if (call.isCanceled()) 130 else 1,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        providerId = CloudProviderId.DAYTONA,
        sandboxId = sandbox.sandboxId,
        workingDir = workDir,
      )
    } finally {
      activeCall = null
    }
  }

  suspend fun getPreviewUrl(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandboxId: String,
    port: Int,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val req = Request.Builder()
        .url("$baseUrl/sandbox/$sandboxId/ports/$port/preview-url")
        .header("Authorization", "Bearer $apiKey")
        .get()
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Daytona preview URL HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        val json = JSONObject(body)
        val url = json.optString("url").ifBlank { json.optString("previewUrl") }
        val token = json.optString("token")
        if (url.isBlank()) error("Daytona did not return a preview URL for port $port.")
        if (token.isNotBlank() && !url.contains("token=")) {
          val sep = if (url.contains('?')) '&' else '?'
          "$url${sep}token=$token"
        } else {
          url
        }
      }
    }
  }

  private fun parseSandboxJson(json: JSONObject, baseUrl: String): CloudSandboxInfo {
    val id = json.optString("id").ifBlank { json.optString("sandboxId").ifBlank { json.optString("name") } }
    val stateStr = json.optString("state").ifBlank { json.optString("status") }
    val toolbox = json.optString("toolboxProxyUrl").ifBlank {
      if (baseUrl.contains("app.daytona.io")) "$DEFAULT_TOOLBOX_BASE/$id" else "$baseUrl/toolbox/$id"
    }
    return CloudSandboxInfo(
      sandboxId = id,
      providerId = CloudProviderId.DAYTONA,
      status = SandboxLifecycleState.fromRaw(stateStr),
      workingDir = json.optString("workDir").ifBlank { "/home/daytona/workspace" },
      runtimeImage = json.optString("snapshot").ifBlank { json.optString("image").ifBlank { "default" } },
      cpuCores = json.optInt("cpu", 0).takeIf { it > 0 },
      memoryMb = json.optInt("memory", 0).takeIf { it > 0 }?.let { if (it < 64) it * 1024 else it },
      diskGb = json.optInt("disk", 0).takeIf { it > 0 },
      createdAt = json.optString("createdAt").takeIf { it.isNotBlank() },
      toolboxBaseUrl = toolbox,
    )
  }

  private fun extractApiError(body: String, fallback: String): String =
    runCatching {
      val obj = JSONObject(body)
      obj.optString("message").ifBlank { obj.optString("error").ifBlank { body.take(200) } }
    }.getOrDefault(body.take(200).ifBlank { fallback })

  private fun extractPreviewUrl(text: String): String? =
    Regex("""https?://[^\s"'<>]+""").find(text)?.value

  companion object {
    const val DEFAULT_API_BASE = "https://app.daytona.io/api"
    const val DEFAULT_TOOLBOX_BASE = "https://proxy.app.daytona.io/toolbox"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
  }
}
