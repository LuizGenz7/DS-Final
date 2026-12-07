package com.example.feature.ide.cloud

import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.execution.CloudRunnerClient
import org.json.JSONObject

/**
 * Single orchestrator dispatching sandbox lifecycle, file synchronization, SDK verification,
 * command execution, and preview URL generation across Daytona, E2B, Custom Runner, and Next.js Backend Proxy.
 */
class UnifiedCloudRunnerService(
  val daytona: DaytonaProviderClient,
  val e2b: E2BProviderClient,
  val customRunner: CloudRunnerClient,
  val backendProxy: BackendCloudProxyClient,
  val vault: CloudCredentialsVault,
) {

  fun cancelActive() {
    daytona.cancelActive()
    e2b.cancelActive()
    customRunner.cancelActive()
    backendProxy.cancelActive()
  }

  fun redact(text: String): String = vault.redactSecrets(text)

  suspend fun testProviderConnection(
    providerId: CloudProviderId,
    authMode: CloudAuthMode,
    apiBaseUrl: String,
  ): CloudConnectionResult {
    if (providerId == CloudProviderId.CUSTOM_RUNNER) {
      val token = vault.getProviderSecret(providerId.id)
      val status = customRunner.probeToolchain(apiBaseUrl, token)
      return CloudConnectionResult(
        connected = status.connected,
        providerId = CloudProviderId.CUSTOM_RUNNER,
        authMode = authMode,
        accountLabel = status.hostOs.ifBlank { null },
        healthStatus = if (status.connected) "Connected" else "Disconnected",
        installedSdks = status.installedSdks,
        message = redact(status.message),
      )
    }

    if (authMode == CloudAuthMode.BACKEND_PROXY) {
      val res = backendProxy.testProvider(providerId)
      return res.copy(message = redact(res.message))
    }

    val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
    val res = when (providerId) {
      CloudProviderId.DAYTONA -> daytona.testConnection(apiKey, apiBaseUrl.ifBlank { DaytonaProviderClient.DEFAULT_API_BASE })
      CloudProviderId.E2B -> e2b.testConnection(apiKey, apiBaseUrl.ifBlank { E2BProviderClient.DEFAULT_API_BASE })
      else -> CloudConnectionResult(false, providerId, authMode, message = "Unsupported provider.")
    }
    return res.copy(message = redact(res.message))
  }

  suspend fun createSandbox(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    runtimeImage: String?,
    envVars: Map<String, String>,
  ): Result<CloudSandboxInfo> {
    val authMode = CloudAuthMode.fromId(config?.authMode)
    val baseUrl = config?.apiBaseUrl.orEmpty()

    if (authMode == CloudAuthMode.BACKEND_PROXY && providerId != CloudProviderId.CUSTOM_RUNNER) {
      return backendProxy.createSandbox(providerId, project.id, project.name, runtimeImage, project.autoShutdownMinutes)
    }

    val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException("Missing ${providerId.displayName} API key. Configure it under Tools -> Cloud Development -> Providers."))
    }

    return when (providerId) {
      CloudProviderId.DAYTONA -> daytona.createSandbox(
        apiKey = apiKey,
        rawBaseUrl = baseUrl.ifBlank { DaytonaProviderClient.DEFAULT_API_BASE },
        projectName = project.name,
        runtimeImage = runtimeImage,
        autoStopMinutes = project.autoShutdownMinutes,
        envVars = envVars,
      )
      CloudProviderId.E2B -> e2b.createSandbox(
        apiKey = apiKey,
        rawBaseUrl = baseUrl.ifBlank { E2BProviderClient.DEFAULT_API_BASE },
        templateId = runtimeImage?.takeIf { it.isNotBlank() && it != "default" } ?: "base",
        timeoutMinutes = project.autoShutdownMinutes,
        envVars = envVars,
      )
      else -> Result.failure(IllegalStateException("Sandbox creation is only applicable to Daytona or E2B."))
    }
  }

  suspend fun controlSandbox(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    sandboxId: String,
    action: String,
  ): Result<CloudSandboxInfo?> {
    val authMode = CloudAuthMode.fromId(config?.authMode)
    val baseUrl = config?.apiBaseUrl.orEmpty()
    if (authMode == CloudAuthMode.BACKEND_PROXY && providerId != CloudProviderId.CUSTOM_RUNNER) {
      return backendProxy.controlSandbox(providerId, project.id, sandboxId, action)
    }
    val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException("Missing ${providerId.displayName} API key."))
    }
    return when (providerId) {
      CloudProviderId.DAYTONA -> daytona.controlSandbox(apiKey, baseUrl, sandboxId, action)
      CloudProviderId.E2B -> e2b.controlSandbox(apiKey, baseUrl, sandboxId, action, project.autoShutdownMinutes)
      else -> Result.failure(IllegalStateException("Sandbox lifecycle control is only supported for Daytona and E2B."))
    }
  }

  suspend fun syncFilesToSandbox(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    sandbox: CloudSandboxInfo,
    files: List<WorkspaceFileEntity>,
  ): Result<CloudSyncResult> {
    val authMode = CloudAuthMode.fromId(config?.authMode)
    val baseUrl = config?.apiBaseUrl.orEmpty()
    if (authMode == CloudAuthMode.BACKEND_PROXY && providerId != CloudProviderId.CUSTOM_RUNNER) {
      return backendProxy.syncFiles(providerId, project.id, sandbox.sandboxId, files)
    }
    val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
    if (apiKey.isBlank()) {
      return Result.failure(IllegalStateException("Missing ${providerId.displayName} API key."))
    }
    return when (providerId) {
      CloudProviderId.DAYTONA -> daytona.uploadProjectFiles(apiKey, baseUrl, sandbox, files)
      CloudProviderId.E2B -> {
        val connected = if (sandbox.envdAccessToken.isNullOrBlank()) {
          e2b.connectSandbox(apiKey, baseUrl, sandbox.sandboxId, project.autoShutdownMinutes).getOrElse {
            return Result.failure(it)
          }
        } else sandbox
        e2b.uploadProjectFiles(baseUrl, connected, files)
      }
      else -> Result.success(CloudSyncResult(0, "/workspace", System.currentTimeMillis(), "Custom runner syncs inline during command execution."))
    }
  }

  suspend fun executeCommandInSandbox(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    sandbox: CloudSandboxInfo,
    command: String,
    cwd: String?,
    envVars: Map<String, String>,
  ): CloudExecResult {
    val authMode = CloudAuthMode.fromId(config?.authMode)
    val baseUrl = config?.apiBaseUrl.orEmpty()
    val rawResult = if (authMode == CloudAuthMode.BACKEND_PROXY && providerId != CloudProviderId.CUSTOM_RUNNER) {
      backendProxy.executeCommand(providerId, project.id, sandbox.sandboxId, command, cwd, envVars)
    } else {
      val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
      if (apiKey.isBlank()) {
        CloudExecResult(
          stdout = "",
          stderr = "Missing ${providerId.displayName} API key. Open Tools -> Cloud Development -> Providers to connect.",
          exitCode = 1,
          durationMs = 0L,
          providerId = providerId,
          sandboxId = sandbox.sandboxId,
          workingDir = cwd ?: sandbox.workingDir,
        )
      } else {
        when (providerId) {
          CloudProviderId.DAYTONA -> daytona.executeCommand(apiKey, baseUrl, sandbox, command, cwd, envVars)
          CloudProviderId.E2B -> {
            val activeSandbox = if (sandbox.envdAccessToken.isNullOrBlank()) {
              e2b.connectSandbox(apiKey, baseUrl, sandbox.sandboxId, project.autoShutdownMinutes).getOrElse { err ->
                return CloudExecResult(
                  stdout = "",
                  stderr = redact(err.message ?: "E2B sandbox reconnect failed."),
                  exitCode = 1,
                  durationMs = 0L,
                  providerId = providerId,
                  sandboxId = sandbox.sandboxId,
                  workingDir = cwd ?: sandbox.workingDir,
                  sessionExpired = err.message?.contains("404") == true || err.message?.contains("not found", true) == true,
                )
              }
            } else sandbox
            e2b.executeCommand(baseUrl, activeSandbox, command, cwd, envVars)
          }
          else -> CloudExecResult("", "Provider does not use sandbox exec.", 1, 0L, providerId, sandbox.sandboxId, "/workspace")
        }
      }
    }

    return rawResult.copy(
      stdout = redact(rawResult.stdout),
      stderr = redact(rawResult.stderr),
    )
  }

  suspend fun probeSandboxSdks(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    sandbox: CloudSandboxInfo,
  ): Result<Map<String, String>> {
    val probeCmd = """
      echo "node:${'$'}(node -v 2>/dev/null || echo missing)"
      echo "npm:${'$'}(npm -v 2>/dev/null || echo missing)"
      echo "pnpm:${'$'}(pnpm -v 2>/dev/null || echo missing)"
      echo "yarn:${'$'}(yarn -v 2>/dev/null || echo missing)"
      echo "flutter:${'$'}(flutter --version 2>/dev/null | head -n 1 || echo missing)"
      echo "dart:${'$'}(dart --version 2>/dev/null | head -n 1 || echo missing)"
      echo "java:${'$'}(java -version 2>&1 | head -n 1 || echo missing)"
      echo "kotlin:${'$'}(kotlinc -version 2>&1 | head -n 1 || echo missing)"
      echo "gradle:${'$'}(gradle --version 2>/dev/null | grep -m1 Gradle || echo missing)"
      echo "python:${'$'}(python3 --version 2>/dev/null || echo missing)"
      echo "go:${'$'}(go version 2>/dev/null || echo missing)"
      echo "rust:${'$'}(rustc --version 2>/dev/null || echo missing)"
    """.trimIndent()
    val res = executeCommandInSandbox(project, providerId, config, sandbox, probeCmd, sandbox.workingDir, emptyMap())
    if (res.exitCode != 0 && res.stdout.isBlank()) {
      return Result.failure(IllegalStateException(res.stderr.ifBlank { "SDK verification probe failed." }))
    }
    val map = linkedMapOf<String, String>()
    res.stdout.lines().forEach { line ->
      val k = line.substringBefore(':').trim()
      val v = line.substringAfter(':', "").trim()
      if (k.isNotBlank() && v.isNotBlank() && !v.equals("missing", ignoreCase = true) && !v.contains("command not found", true)) {
        map[k] = v
      }
    }
    return Result.success(map)
  }

  suspend fun getPreviewUrl(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    config: CloudProviderConfigEntity?,
    sandbox: CloudSandboxInfo,
    port: Int,
  ): Result<String> {
    val authMode = CloudAuthMode.fromId(config?.authMode)
    val baseUrl = config?.apiBaseUrl.orEmpty()
    if (authMode == CloudAuthMode.BACKEND_PROXY && providerId != CloudProviderId.CUSTOM_RUNNER) {
      return backendProxy.getPreviewUrl(providerId, project.id, sandbox.sandboxId, port)
    }
    val apiKey = vault.getProviderSecret(providerId.id).orEmpty()
    if (apiKey.isBlank()) return Result.failure(IllegalStateException("Missing ${providerId.displayName} API key."))
    return when (providerId) {
      CloudProviderId.DAYTONA -> daytona.getPreviewUrl(apiKey, baseUrl, sandbox.sandboxId, port)
      CloudProviderId.E2B -> Result.success(e2b.buildPreviewUrl(sandbox, port, baseUrl))
      else -> Result.failure(IllegalStateException("Port preview URLs are only available on Daytona/E2B sandboxes."))
    }
  }

  fun sdksJsonToMap(jsonStr: String?): Map<String, String> {
    if (jsonStr.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(jsonStr)
      val out = linkedMapOf<String, String>()
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        out[k] = obj.optString(k)
      }
      out
    }.getOrDefault(emptyMap())
  }

  fun mapToSdksJson(map: Map<String, String>): String =
    JSONObject().apply { map.forEach { (k, v) -> put(k, v) } }.toString()
}
