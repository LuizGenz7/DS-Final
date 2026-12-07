package com.example.feature.ide.cloud

enum class CloudProviderId(
  val id: String,
  val displayName: String,
  val shortName: String,
  val supportsStartStop: Boolean,
  val supportsPauseResume: Boolean,
) {
  DAYTONA("daytona", "Daytona Cloud", "Daytona", supportsStartStop = true, supportsPauseResume = true),
  E2B("e2b", "E2B Cloud", "E2B", supportsStartStop = false, supportsPauseResume = true),
  CUSTOM_RUNNER("custom_runner", "Self-Hosted Runner", "Runner", supportsStartStop = false, supportsPauseResume = false),
  GITHUB_ACTIONS("github_actions", "GitHub Actions", "Actions", supportsStartStop = false, supportsPauseResume = false),
  ;

  companion object {
    fun fromId(raw: String?): CloudProviderId =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DAYTONA
  }
}

enum class CloudAuthMode(val id: String, val label: String) {
  BACKEND_PROXY("backend_proxy", "DevSphere Next.js Backend (Server Keys)"),
  DIRECT_BYOK("direct_byok", "Personal Key (Android Keystore Vault)"),
  ;

  companion object {
    fun fromId(raw: String?): CloudAuthMode =
      entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: DIRECT_BYOK
  }
}

enum class SandboxLifecycleState(val id: String, val label: String) {
  NONE("none", "No Sandbox"),
  STARTING("starting", "Starting"),
  RUNNING("running", "Running"),
  PAUSED("paused", "Paused"),
  STOPPED("stopped", "Stopped"),
  EXPIRED("expired", "Expired"),
  ERROR("error", "Error"),
  ;

  companion object {
    fun fromRaw(raw: String?): SandboxLifecycleState = when (raw?.lowercase()?.trim()) {
      "running", "started", "active", "ready" -> RUNNING
      "paused", "hibernated", "suspended" -> PAUSED
      "stopped", "archived", "terminated" -> STOPPED
      "starting", "creating", "pending", "resuming" -> STARTING
      "expired", "timeout", "timed_out" -> EXPIRED
      "error", "failed" -> ERROR
      else -> NONE
    }
  }
}

data class CloudSandboxInfo(
  val sandboxId: String,
  val providerId: CloudProviderId,
  val status: SandboxLifecycleState,
  val workingDir: String = "/workspace",
  val runtimeImage: String = "default",
  val cpuCores: Int? = null,
  val memoryMb: Int? = null,
  val diskGb: Int? = null,
  val createdAt: String? = null,
  val expiresAt: String? = null,
  val previewUrl: String? = null,
  val envdAccessToken: String? = null,
  val toolboxBaseUrl: String? = null,
  val sandboxDomain: String? = null,
)

data class CloudUsageSummary(
  val activeSandboxes: Int = 0,
  val maxSandboxes: Int? = null,
  val cpuUsedPercent: Double? = null,
  val memoryUsedMb: Int? = null,
  val storageUsedMb: Int? = null,
  val creditsRemaining: String? = null,
  val billingNote: String? = null,
  val sessionDurationMinutes: Int? = null,
)

data class CloudConnectionResult(
  val connected: Boolean,
  val providerId: CloudProviderId,
  val authMode: CloudAuthMode,
  val accountLabel: String? = null,
  val healthStatus: String = "Disconnected",
  val sandboxes: List<CloudSandboxInfo> = emptyList(),
  val usage: CloudUsageSummary? = null,
  val installedSdks: Map<String, String> = emptyMap(),
  val limitationsNote: String = "",
  val message: String = "",
)

data class CloudExecResult(
  val stdout: String,
  val stderr: String,
  val exitCode: Int,
  val durationMs: Long,
  val providerId: CloudProviderId,
  val sandboxId: String,
  val workingDir: String,
  val previewUrl: String? = null,
  val timedOut: Boolean = false,
  val sessionExpired: Boolean = false,
)

data class CloudSyncResult(
  val uploadedCount: Int,
  val workingDir: String,
  val syncedAtMillis: Long,
  val message: String,
)
