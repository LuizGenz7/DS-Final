package com.example.feature.ide.cloud

import com.example.core.database.WorkspaceFileEntity
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.nio.ByteBuffer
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
 * Genuine REST + envd Connect-JSON client for E2B Cloud (`https://api.e2b.app` + `https://49983-{id}.e2b.app`).
 * Handles Firecracker microVM pause/resume snapshots, timeout renewals, envd access tokens, and file sync.
 */
class E2BProviderClient(baseHttpClient: OkHttpClient) {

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

  private fun domainFor(baseUrl: String): String =
    runCatching {
      val host = java.net.URI(baseUrl).host.orEmpty()
      if (host.startsWith("api.")) host.removePrefix("api.") else DEFAULT_SANDBOX_DOMAIN
    }.getOrDefault(DEFAULT_SANDBOX_DOMAIN)

  private fun envdUrl(sandbox: CloudSandboxInfo, baseUrl: String, path: String): String {
    val domain = sandbox.sandboxDomain ?: domainFor(baseUrl)
    return "https://$ENVD_PORT-${sandbox.sandboxId}.$domain$path"
  }

  suspend fun testConnection(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
  ): CloudConnectionResult = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
      return@withContext CloudConnectionResult(
        connected = false,
        providerId = CloudProviderId.E2B,
        authMode = CloudAuthMode.DIRECT_BYOK,
        healthStatus = "Missing API Key",
        message = "Enter your E2B API key (`X-API-Key`) or switch to Backend Proxy mode.",
      )
    }

    val baseUrl = cleanBaseUrl(rawBaseUrl)
    try {
      val sandboxes = listSandboxesInternal(apiKey, baseUrl)
      val running = sandboxes.count { it.status == SandboxLifecycleState.RUNNING }
      val mem = sandboxes.filter { it.status == SandboxLifecycleState.RUNNING }.sumOf { it.memoryMb ?: 0 }

      CloudConnectionResult(
        connected = true,
        providerId = CloudProviderId.E2B,
        authMode = CloudAuthMode.DIRECT_BYOK,
        accountLabel = "E2B Workspace (${sandboxes.size} active/paused)",
        healthStatus = "Connected",
        sandboxes = sandboxes,
        usage = CloudUsageSummary(
          activeSandboxes = running,
          memoryUsedMb = mem.takeIf { it > 0 },
          billingNote = "E2B microVMs pause automatically at timeout. Verify credits inside E2B dashboard.",
        ),
        limitationsNote = "E2B supports create, pause, resume, timeout extension, and terminate (cold start/stop maps to resume/pause).",
        message = "E2B connected ($running running sandbox(es)).",
      )
    } catch (e: Exception) {
      CloudConnectionResult(
        connected = false,
        providerId = CloudProviderId.E2B,
        authMode = CloudAuthMode.DIRECT_BYOK,
        healthStatus = "Connection Error",
        message = e.message ?: "Unable to connect to E2B.",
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
      .url("$baseUrl/v2/sandboxes")
      .header("X-API-Key", apiKey)
      .header("Accept", "application/json")
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (resp.code == 404) {
        // Fallback to /sandboxes for compatibility across E2B API versions
        return listSandboxesV1(apiKey, baseUrl)
      }
      if (!resp.isSuccessful) error("E2B API HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
      return parseSandboxList(body, baseUrl)
    }
  }

  private fun listSandboxesV1(apiKey: String, baseUrl: String): List<CloudSandboxInfo> {
    val req = Request.Builder()
      .url("$baseUrl/sandboxes")
      .header("X-API-Key", apiKey)
      .get()
      .build()
    client.newCall(req).execute().use { resp ->
      val body = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) error("E2B API HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
      return parseSandboxList(body, baseUrl)
    }
  }

  private fun parseSandboxList(body: String, baseUrl: String): List<CloudSandboxInfo> {
    val arr = if (body.trimStart().startsWith("[")) JSONArray(body) else JSONObject(body).optJSONArray("sandboxes") ?: JSONArray()
    return (0 until arr.length()).mapNotNull { idx ->
      arr.optJSONObject(idx)?.let { parseSandboxJson(it, baseUrl) }
    }
  }

  suspend fun createSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    templateId: String = "base",
    timeoutMinutes: Int = 30,
    envVars: Map<String, String> = emptyMap(),
  ): Result<CloudSandboxInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val cleanTemplate = templateId.trim().ifBlank { "base" }
      val payload = JSONObject().apply {
        put("templateID", cleanTemplate)
        put("timeout", (timeoutMinutes.coerceIn(5, 60) * 60))
        if (envVars.isNotEmpty()) {
          put("envVars", JSONObject().apply { envVars.forEach { (k, v) -> put(k, v) } })
        }
      }
      val req = Request.Builder()
        .url("$baseUrl/sandboxes")
        .header("X-API-Key", apiKey)
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("E2B create sandbox HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        parseSandboxJson(JSONObject(body), baseUrl)
      }
    }
  }

  suspend fun connectSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandboxId: String,
    timeoutMinutes: Int = 30,
  ): Result<CloudSandboxInfo> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val payload = JSONObject().apply { put("timeout", timeoutMinutes.coerceIn(5, 60) * 60) }
      val req = Request.Builder()
        .url("$baseUrl/sandboxes/$sandboxId/connect")
        .header("X-API-Key", apiKey)
        .post(payload.toString().toRequestBody(JSON_MEDIA))
        .build()
      client.newCall(req).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("E2B connect HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
        parseSandboxJson(JSONObject(body), baseUrl)
      }
    }
  }

  suspend fun controlSandbox(
    apiKey: String,
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandboxId: String,
    action: String, // pause | resume | delete | timeout
    timeoutMinutes: Int = 30,
  ): Result<CloudSandboxInfo?> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      when (action.lowercase().trim()) {
        "delete", "terminate", "kill" -> {
          val req = Request.Builder()
            .url("$baseUrl/sandboxes/$sandboxId")
            .header("X-API-Key", apiKey)
            .delete()
            .build()
          client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code != 404) {
              error("E2B terminate HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
            }
          }
          null
        }
        "pause" -> {
          val req = Request.Builder()
            .url("$baseUrl/sandboxes/$sandboxId/pause")
            .header("X-API-Key", apiKey)
            .post("{}".toRequestBody(JSON_MEDIA))
            .build()
          client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("E2B pause HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
          }
          CloudSandboxInfo(
            sandboxId = sandboxId,
            providerId = CloudProviderId.E2B,
            status = SandboxLifecycleState.PAUSED,
            workingDir = "/home/user/workspace",
          )
        }
        "resume", "start" -> {
          val payload = JSONObject().apply { put("timeout", timeoutMinutes.coerceIn(5, 60) * 60) }
          val req = Request.Builder()
            .url("$baseUrl/sandboxes/$sandboxId/resume")
            .header("X-API-Key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
          client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("E2B resume HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
            parseSandboxJson(JSONObject(body), baseUrl)
          }
        }
        "timeout" -> {
          val payload = JSONObject().apply { put("timeout", timeoutMinutes.coerceIn(5, 60) * 60) }
          val req = Request.Builder()
            .url("$baseUrl/sandboxes/$sandboxId/timeout")
            .header("X-API-Key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()
          client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("E2B timeout update HTTP ${resp.code}: ${extractApiError(body, resp.message)}")
          }
          connectSandbox(apiKey, baseUrl, sandboxId, timeoutMinutes).getOrNull()
        }
        else -> error("E2B does not support '$action'; supported actions are pause, resume, timeout, terminate.")
      }
    }
  }

  suspend fun uploadProjectFiles(
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandbox: CloudSandboxInfo,
    files: List<WorkspaceFileEntity>,
  ): Result<CloudSyncResult> = withContext(Dispatchers.IO) {
    runCatching {
      val baseUrl = cleanBaseUrl(rawBaseUrl)
      val nonDirs = files.filter { !it.isDirectory }
      val workDir = sandbox.workingDir.trimEnd('/').ifBlank { "/home/user/workspace" }
      var uploaded = 0

      for (file in nonDirs) {
        val remotePath = "$workDir/${file.path.trimStart('/')}"
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8")
        val body = MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart(
            "file",
            file.name,
            file.content.toByteArray(Charsets.UTF_8).toRequestBody("application/octet-stream".toMediaType()),
          )
          .build()
        val reqBuilder = Request.Builder()
          .url(envdUrl(sandbox, baseUrl, "/files?path=$encodedPath&username=user"))
          .header("E2b-Sandbox-Id", sandbox.sandboxId)
          .header("E2b-Sandbox-Port", ENVD_PORT.toString())
          .post(body)
        if (!sandbox.envdAccessToken.isNullOrBlank()) {
          reqBuilder.header("X-Access-Token", sandbox.envdAccessToken)
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
          val err = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            error("E2B file upload failed for ${file.path} (HTTP ${resp.code}): ${extractApiError(err, resp.message)}")
          }
          uploaded++
        }
      }

      CloudSyncResult(
        uploadedCount = uploaded,
        workingDir = workDir,
        syncedAtMillis = System.currentTimeMillis(),
        message = "Synced $uploaded file(s) to E2B microVM ${sandbox.sandboxId.take(10)}.",
      )
    }
  }

  suspend fun executeCommand(
    rawBaseUrl: String = DEFAULT_API_BASE,
    sandbox: CloudSandboxInfo,
    command: String,
    cwd: String? = null,
    envVars: Map<String, String> = emptyMap(),
  ): CloudExecResult = withContext(Dispatchers.IO) {
    val startedAt = System.currentTimeMillis()
    val baseUrl = cleanBaseUrl(rawBaseUrl)
    val workDir = cwd?.takeIf { it.isNotBlank() } ?: sandbox.workingDir.ifBlank { "/home/user/workspace" }

    val envsJson = JSONObject().apply {
      envVars.forEach { (k, v) -> put(k, v) }
    }
    val rpcRequestJson = JSONObject().apply {
      put(
        "process",
        JSONObject().apply {
          put("cmd", "/bin/bash")
          put("args", JSONArray().apply {
            put("-lc")
            put("mkdir -p \"$workDir\" && cd \"$workDir\" && $command")
          })
          put("envs", envsJson)
          put("cwd", workDir)
        },
      )
    }

    val framedPayload = encodeConnectFrame(rpcRequestJson.toString().toByteArray(Charsets.UTF_8))
    val reqBuilder = Request.Builder()
      .url(envdUrl(sandbox, baseUrl, "/process.Process/Start"))
      .header("Content-Type", "application/connect+json")
      .header("Connect-Protocol-Version", "1")
      .header("E2b-Sandbox-Id", sandbox.sandboxId)
      .header("E2b-Sandbox-Port", ENVD_PORT.toString())
      .post(framedPayload.toRequestBody("application/connect+json".toMediaType()))
    if (!sandbox.envdAccessToken.isNullOrBlank()) {
      reqBuilder.header("X-Access-Token", sandbox.envdAccessToken)
    }

    val call = client.newCall(reqBuilder.build())
    activeCall = call
    try {
      call.execute().use { resp ->
        val rawBytes = resp.body?.bytes() ?: ByteArray(0)
        val dur = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        if (!resp.isSuccessful) {
          val msg = String(rawBytes, Charsets.UTF_8)
          val expired = resp.code == 404 || resp.code == 410 || msg.contains("not found", ignoreCase = true)
          return@withContext CloudExecResult(
            stdout = "",
            stderr = "E2B envd HTTP ${resp.code}: ${extractApiError(msg, resp.message)}",
            exitCode = if (expired) 1 else resp.code,
            durationMs = dur,
            providerId = CloudProviderId.E2B,
            sandboxId = sandbox.sandboxId,
            workingDir = workDir,
            sessionExpired = expired,
          )
        }
        val parsed = decodeConnectFrames(rawBytes)
        CloudExecResult(
          stdout = parsed.stdout,
          stderr = parsed.stderr,
          exitCode = parsed.exitCode,
          durationMs = dur,
          providerId = CloudProviderId.E2B,
          sandboxId = sandbox.sandboxId,
          workingDir = workDir,
          previewUrl = extractPreviewUrl(parsed.stdout),
        )
      }
    } catch (e: Exception) {
      CloudExecResult(
        stdout = "",
        stderr = if (call.isCanceled()) "Command cancelled by user." else (e.message ?: "E2B command execution failed."),
        exitCode = if (call.isCanceled()) 130 else 1,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        providerId = CloudProviderId.E2B,
        sandboxId = sandbox.sandboxId,
        workingDir = workDir,
      )
    } finally {
      activeCall = null
    }
  }

  fun buildPreviewUrl(
    sandbox: CloudSandboxInfo,
    port: Int,
    rawBaseUrl: String = DEFAULT_API_BASE,
  ): String {
    val domain = sandbox.sandboxDomain ?: domainFor(cleanBaseUrl(rawBaseUrl))
    return "https://$port-${sandbox.sandboxId}.$domain"
  }

  private fun parseSandboxJson(json: JSONObject, baseUrl: String): CloudSandboxInfo {
    val id = json.optString("sandboxID").ifBlank { json.optString("sandboxId") }
    val state = json.optString("state").ifBlank { "running" }
    val domain = json.optString("domain").ifBlank { domainFor(baseUrl) }
    val token = json.optString("envdAccessToken").takeIf { it.isNotBlank() }
    return CloudSandboxInfo(
      sandboxId = id,
      providerId = CloudProviderId.E2B,
      status = SandboxLifecycleState.fromRaw(state),
      workingDir = "/home/user/workspace",
      runtimeImage = json.optString("templateID").ifBlank { "base" },
      cpuCores = json.optInt("cpuCount", 0).takeIf { it > 0 },
      memoryMb = json.optInt("memoryMB", 0).takeIf { it > 0 },
      createdAt = json.optString("startedAt").takeIf { it.isNotBlank() },
      expiresAt = json.optString("endAt").takeIf { it.isNotBlank() },
      envdAccessToken = token,
      sandboxDomain = domain,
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
    const val DEFAULT_API_BASE = "https://api.e2b.app"
    const val DEFAULT_SANDBOX_DOMAIN = "e2b.app"
    const val ENVD_PORT = 49983
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    fun encodeConnectFrame(jsonBytes: ByteArray): ByteArray {
      val out = ByteArrayOutputStream(5 + jsonBytes.size)
      out.write(0) // uncompressed envelope flags
      out.write(ByteBuffer.allocate(4).putInt(jsonBytes.size).array())
      out.write(jsonBytes)
      return out.toByteArray()
    }

    data class ConnectStreamParsed(val stdout: String, val stderr: String, val exitCode: Int)

    fun decodeConnectFrames(bytes: ByteArray): ConnectStreamParsed {
      if (bytes.isEmpty()) return ConnectStreamParsed("", "", 0)
      val out = StringBuilder()
      val err = StringBuilder()
      var exitCode = 0
      var pos = 0
      while (pos + 5 <= bytes.size) {
        val len = ByteBuffer.wrap(bytes, pos + 1, 4).int
        pos += 5
        if (len < 0 || pos + len > bytes.size) break
        val chunkStr = String(bytes, pos, len, Charsets.UTF_8)
        pos += len
        runCatching {
          val obj = JSONObject(chunkStr)
          val event = obj.optJSONObject("event") ?: obj
          event.optJSONObject("data")?.let { dataObj ->
            val outRaw = dataObj.optString("stdout")
            val errRaw = dataObj.optString("stderr")
            if (outRaw.isNotEmpty()) out.append(decodeMaybeBase64(outRaw))
            if (errRaw.isNotEmpty()) err.append(decodeMaybeBase64(errRaw))
          }
          event.optJSONObject("end")?.let { endObj ->
            if (endObj.has("exitCode")) exitCode = endObj.optInt("exitCode", 0)
            val errMsg = endObj.optString("error")
            if (errMsg.isNotBlank()) {
              if (err.isNotEmpty()) err.append('\n')
              err.append(errMsg)
              if (exitCode == 0) exitCode = 1
            }
          }
          obj.optJSONObject("error")?.let { errObj ->
            val msg = errObj.optString("message").ifBlank { errObj.optString("code") }
            if (msg.isNotBlank()) {
              if (err.isNotEmpty()) err.append('\n')
              err.append(msg)
              if (exitCode == 0) exitCode = 1
            }
          }
        }
      }
      return ConnectStreamParsed(
        stdout = out.toString().trimEnd(),
        stderr = err.toString().trimEnd(),
        exitCode = exitCode,
      )
    }

    private fun decodeMaybeBase64(raw: String): String {
      // Connect JSON encodes bytes fields as standard base64
      val decoded = runCatching {
        val bytes = android.util.Base64.decode(raw, android.util.Base64.DEFAULT)
        val text = String(bytes, Charsets.UTF_8)
        if (text.all { !it.isISOControl() || it == '\n' || it == '\r' || it == '\t' }) text else raw
      }.getOrDefault(raw)
      return decoded
    }
  }
}
