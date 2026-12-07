package com.example.feature.ide

import android.content.Context
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.WorkspaceBuildArtifactEntity
import com.example.core.database.WorkspaceDao
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.datastore.CloudIdePreferences
import com.example.core.datastore.PreferencesRepository
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.cloud.BackendCloudProxyClient
import com.example.feature.ide.cloud.CloudAuthMode
import com.example.feature.ide.cloud.CloudConnectionResult
import com.example.feature.ide.cloud.CloudExecResult
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.CloudSandboxInfo
import com.example.feature.ide.cloud.CloudSyncResult
import com.example.feature.ide.cloud.DaytonaProviderClient
import com.example.feature.ide.cloud.E2BProviderClient
import com.example.feature.ide.cloud.GitCompareResult
import com.example.feature.ide.cloud.GitCommitSummary
import com.example.feature.ide.cloud.GitHubActionJob
import com.example.feature.ide.cloud.GitHubActionRun
import com.example.feature.ide.cloud.GitHubActionsClient
import com.example.feature.ide.cloud.GitHubArtifactItem
import com.example.feature.ide.cloud.GitHubGitClient
import com.example.feature.ide.cloud.GitHubRepoItem
import com.example.feature.ide.cloud.GitHubWorkflowItem
import com.example.feature.ide.cloud.GitHubWorkflowTemplate
import com.example.feature.ide.cloud.GitPullRequestFile
import com.example.feature.ide.cloud.GitPullRequestItem
import com.example.feature.ide.cloud.SandboxLifecycleState
import com.example.feature.ide.cloud.UnifiedCloudRunnerService
import com.example.feature.ide.execution.CloudRunnerClient
import com.example.feature.ide.io.ZipImportSummary
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import org.json.JSONObject

class WorkspaceCloudDelegate(
  private val context: Context,
  private val dao: WorkspaceDao,
  private val currentAccountId: () -> String,
  httpClient: OkHttpClient,
  authedHttpClient: OkHttpClient,
  private val customRunnerClient: CloudRunnerClient,
  private val preferencesRepository: PreferencesRepository?,
) {
  val vault = CloudCredentialsVault(context)
  val daytonaClient = DaytonaProviderClient(httpClient)
  val e2bClient = E2BProviderClient(httpClient)
  val backendProxyClient = BackendCloudProxyClient(authedHttpClient)
  val cloudRunnerService = UnifiedCloudRunnerService(
    daytona = daytonaClient,
    e2b = e2bClient,
    customRunner = customRunnerClient,
    backendProxy = backendProxyClient,
    vault = vault,
  )
  val gitHubActionsClient = GitHubActionsClient(httpClient, authedHttpClient)
  val gitClient = GitHubGitClient(httpClient, authedHttpClient)

  fun observeCloudProviders(): Flow<List<CloudProviderConfigEntity>> =
    dao.observeCloudProviders()

  suspend fun getGlobalPreferences(): CloudIdePreferences =
    preferencesRepository?.cloudIdePreferences?.first() ?: CloudIdePreferences()

  suspend fun updateGlobalPreferences(transform: (CloudIdePreferences) -> CloudIdePreferences) {
    preferencesRepository?.updateCloudIdePreferences(transform)
  }

  fun cancelActive() {
    cloudRunnerService.cancelActive()
  }

  suspend fun connectAndVerifyProvider(
    providerId: CloudProviderId,
    authMode: CloudAuthMode,
    apiBaseUrl: String,
    apiKeyInput: String?,
  ): CloudConnectionResult {
    if (authMode == CloudAuthMode.DIRECT_BYOK && !apiKeyInput.isNullOrBlank()) {
      vault.setProviderSecret(providerId.id, apiKeyInput)
    }

    val cleanBaseUrl = when (providerId) {
      CloudProviderId.DAYTONA -> apiBaseUrl.trim().ifBlank { DaytonaProviderClient.DEFAULT_API_BASE }
      CloudProviderId.E2B -> apiBaseUrl.trim().ifBlank { E2BProviderClient.DEFAULT_API_BASE }
      CloudProviderId.GITHUB_ACTIONS -> apiBaseUrl.trim().ifBlank { "https://api.github.com" }
      CloudProviderId.CUSTOM_RUNNER -> apiBaseUrl.trim()
    }

    val result = if (providerId == CloudProviderId.GITHUB_ACTIONS) {
      val token = vault.getProviderSecret(providerId.id).orEmpty()
      gitHubActionsClient.verifyAccount(token, useBackendProxy = authMode == CloudAuthMode.BACKEND_PROXY).fold(
        onSuccess = { acc ->
          CloudConnectionResult(
            connected = true,
            providerId = CloudProviderId.GITHUB_ACTIONS,
            authMode = authMode,
            accountLabel = acc.login + (acc.name?.let { " ($it)" } ?: ""),
            healthStatus = "Connected",
            limitationsNote = "Runs workflows on GitHub Actions Linux runners and extracts verified APK/AAB artifacts.",
            message = "GitHub connected as @${acc.login}.",
          )
        },
        onFailure = { err ->
          CloudConnectionResult(
            connected = false,
            providerId = CloudProviderId.GITHUB_ACTIONS,
            authMode = authMode,
            healthStatus = "Disconnected",
            message = vault.redactSecrets(err.localizedMessage ?: "GitHub verification failed."),
          )
        },
      )
    } else {
      cloudRunnerService.testProviderConnection(providerId, authMode, cleanBaseUrl)
    }

    val usageJson = result.usage?.let { u ->
      JSONObject().apply {
        put("activeSandboxes", u.activeSandboxes)
        u.maxSandboxes?.let { put("maxSandboxes", it) }
        u.memoryUsedMb?.let { put("memoryUsedMb", it) }
        u.billingNote?.let { put("billingNote", it) }
      }.toString()
    }
    val runtimeJson = if (result.installedSdks.isNotEmpty()) {
      cloudRunnerService.mapToSdksJson(result.installedSdks)
    } else null

    dao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = providerId.id,
        authMode = authMode.id,
        apiBaseUrl = cleanBaseUrl,
        connected = result.connected,
        accountLabel = result.accountLabel,
        healthStatus = result.healthStatus,
        usageSummaryJson = usageJson,
        runtimeAvailabilityJson = runtimeJson,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = if (result.connected) null else vault.redactSecrets(result.message),
      ),
    )

    return result
  }

  suspend fun disconnectProvider(providerId: CloudProviderId) {
    vault.clearProviderSecret(providerId.id)
    val existing = dao.getCloudProvider(providerId.id)
    dao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = providerId.id,
        authMode = existing?.authMode ?: CloudAuthMode.DIRECT_BYOK.id,
        apiBaseUrl = existing?.apiBaseUrl.orEmpty(),
        connected = false,
        accountLabel = null,
        healthStatus = "Disconnected",
        usageSummaryJson = null,
        runtimeAvailabilityJson = null,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = null,
      ),
    )
  }

  suspend fun listGlobalSandboxes(providerId: CloudProviderId): Result<List<CloudSandboxInfo>> {
    val cfg = dao.getCloudProvider(providerId.id)
    val authMode = CloudAuthMode.fromId(cfg?.authMode)
    if (authMode == CloudAuthMode.BACKEND_PROXY) {
      val res = backendProxyClient.testProvider(providerId)
      return if (res.connected) Result.success(res.sandboxes) else Result.failure(IllegalStateException(res.message))
    }
    val key = vault.getProviderSecret(providerId.id).orEmpty()
    if (key.isBlank()) return Result.failure(IllegalStateException("${providerId.displayName} is not connected."))
    val base = cfg?.apiBaseUrl.orEmpty()
    return when (providerId) {
      CloudProviderId.DAYTONA -> daytonaClient.listSandboxes(key, base)
      CloudProviderId.E2B -> e2bClient.listSandboxes(key, base)
      else -> Result.success(emptyList())
    }
  }

  suspend fun controlGlobalSandbox(
    providerId: CloudProviderId,
    sandboxId: String,
    action: String,
  ): Result<CloudSandboxInfo?> {
    val cfg = dao.getCloudProvider(providerId.id)
    val dummyProject = WorkspaceProjectEntity(id = "global", accountId = currentAccountId(), name = "Global")
    return cloudRunnerService.controlSandbox(dummyProject, providerId, cfg, sandboxId, action)
  }

  suspend fun resolveEffectiveProvider(project: WorkspaceProjectEntity?): CloudProviderId {
    val raw = project?.cloudProvider?.lowercase()?.trim().orEmpty()
    if (raw == "daytona") return CloudProviderId.DAYTONA
    if (raw == "e2b") return CloudProviderId.E2B
    if (raw == "custom_runner") return CloudProviderId.CUSTOM_RUNNER
    if (!project?.cloudRunnerUrl.isNullOrBlank()) return CloudProviderId.CUSTOM_RUNNER

    val prefs = getGlobalPreferences()
    if (prefs.autoProviderSelection) {
      val daytonaCfg = dao.getCloudProvider(CloudProviderId.DAYTONA.id)
      val e2bCfg = dao.getCloudProvider(CloudProviderId.E2B.id)
      if (daytonaCfg?.connected == true) return CloudProviderId.DAYTONA
      if (e2bCfg?.connected == true) return CloudProviderId.E2B
    }
    return CloudProviderId.fromId(prefs.defaultCloudProvider)
  }

  suspend fun createProjectSandbox(
    projectId: String,
    providerId: CloudProviderId,
    runtimeImage: String?,
    snapshotFiles: List<WorkspaceFileEntity>,
  ): Result<CloudSandboxInfo> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found."))
    val cfg = dao.getCloudProvider(providerId.id)
    val envVars = CloudRunnerClient.parseEnvFile(snapshotFiles)
    val sandbox = cloudRunnerService.createSandbox(project, providerId, cfg, runtimeImage, envVars).getOrElse {
      return Result.failure(IllegalStateException(vault.redactSecrets(it.localizedMessage ?: "Sandbox creation failed.")))
    }

    val syncRes = cloudRunnerService.syncFilesToSandbox(project, providerId, cfg, sandbox, snapshotFiles)
    val syncedAt = syncRes.getOrNull()?.syncedAtMillis ?: 0L

    dao.updateProjectProviders(projectId, providerId.id, project.buildProvider, project.autoShutdownMinutes)
    dao.updateProjectSandboxState(
      projectId = projectId,
      sandboxId = sandbox.sandboxId,
      sandboxStatus = sandbox.status.id,
      workingDir = sandbox.workingDir,
      runtimeImage = sandbox.runtimeImage,
      installedSdksJson = project.installedSdksJson,
      previewAccessUrl = project.previewAccessUrl,
      previewPort = project.previewPort,
      lastSyncedAtMillis = syncedAt,
    )
    recordAudit(projectId, "sandbox:create (${providerId.displayName})", providerId.id.uppercase(), "Created sandbox ${sandbox.sandboxId} (synced ${syncRes.getOrNull()?.uploadedCount ?: 0} files)", "", 0, 1L)
    return Result.success(sandbox)
  }

  suspend fun controlProjectSandbox(projectId: String, action: String): Result<CloudSandboxInfo?> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found."))
    val sandboxId = project.sandboxId?.takeIf { it.isNotBlank() }
      ?: return Result.failure(IllegalStateException("No sandbox assigned to this project."))
    val providerId = resolveEffectiveProvider(project)
    val cfg = dao.getCloudProvider(providerId.id)

    val result = cloudRunnerService.controlSandbox(project, providerId, cfg, sandboxId, action)
    result.fold(
      onSuccess = { updated ->
        if (action.equals("delete", true) || action.equals("terminate", true)) {
          dao.updateProjectSandboxState(projectId, null, SandboxLifecycleState.NONE.id, null, project.runtimeImage, project.installedSdksJson, null, null, project.lastSyncedAtMillis)
        } else {
          val nextStatus = updated?.status?.id ?: when (action.lowercase()) {
            "pause" -> SandboxLifecycleState.PAUSED.id
            "stop" -> SandboxLifecycleState.STOPPED.id
            "start", "resume" -> SandboxLifecycleState.RUNNING.id
            else -> project.sandboxStatus
          }
          dao.updateProjectSandboxState(
            projectId = projectId,
            sandboxId = sandboxId,
            sandboxStatus = nextStatus,
            workingDir = updated?.workingDir ?: project.sandboxWorkingDir,
            runtimeImage = updated?.runtimeImage ?: project.runtimeImage,
            installedSdksJson = project.installedSdksJson,
            previewAccessUrl = if (nextStatus == "running") project.previewAccessUrl else null,
            previewPort = if (nextStatus == "running") project.previewPort else null,
            lastSyncedAtMillis = project.lastSyncedAtMillis,
          )
        }
        recordAudit(projectId, "sandbox:$action", providerId.id.uppercase(), "Sandbox $sandboxId -> $action", "", 0, 1L)
      },
      onFailure = { err ->
        recordAudit(projectId, "sandbox:$action", providerId.id.uppercase(), "", vault.redactSecrets(err.localizedMessage ?: "Failed"), 1, 1L)
      },
    )
    return result
  }

  suspend fun syncProjectToSandbox(
    projectId: String,
    snapshotFiles: List<WorkspaceFileEntity>,
  ): Result<CloudSyncResult> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found."))
    val sandboxId = project.sandboxId?.takeIf { it.isNotBlank() }
      ?: return Result.failure(IllegalStateException("Create or attach a sandbox first."))
    val providerId = resolveEffectiveProvider(project)
    val cfg = dao.getCloudProvider(providerId.id)
    val sandbox = CloudSandboxInfo(
      sandboxId = sandboxId,
      providerId = providerId,
      status = SandboxLifecycleState.fromRaw(project.sandboxStatus),
      workingDir = project.sandboxWorkingDir ?: "/workspace",
      runtimeImage = project.runtimeImage ?: "default",
    )
    val res = cloudRunnerService.syncFilesToSandbox(project, providerId, cfg, sandbox, snapshotFiles)
    res.onSuccess { synced ->
      dao.updateProjectSandboxState(
        projectId = projectId,
        sandboxId = sandboxId,
        sandboxStatus = SandboxLifecycleState.RUNNING.id,
        workingDir = synced.workingDir,
        runtimeImage = project.runtimeImage,
        installedSdksJson = project.installedSdksJson,
        previewAccessUrl = project.previewAccessUrl,
        previewPort = project.previewPort,
        lastSyncedAtMillis = synced.syncedAtMillis,
      )
      recordAudit(projectId, "sync -> ${providerId.shortName}", providerId.id.uppercase(), synced.message, "", 0, 1L)
    }
    return res
  }

  suspend fun probeProjectSandboxSdks(projectId: String): Result<Map<String, String>> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found."))
    val sandboxId = project.sandboxId?.takeIf { it.isNotBlank() }
      ?: return Result.failure(IllegalStateException("No active sandbox for SDK verification."))
    val providerId = resolveEffectiveProvider(project)
    val cfg = dao.getCloudProvider(providerId.id)
    val sandbox = CloudSandboxInfo(
      sandboxId = sandboxId,
      providerId = providerId,
      status = SandboxLifecycleState.fromRaw(project.sandboxStatus),
      workingDir = project.sandboxWorkingDir ?: "/workspace",
    )
    val res = cloudRunnerService.probeSandboxSdks(project, providerId, cfg, sandbox)
    res.onSuccess { sdks ->
      val json = cloudRunnerService.mapToSdksJson(sdks)
      dao.updateProjectSandboxState(
        projectId = projectId,
        sandboxId = sandboxId,
        sandboxStatus = project.sandboxStatus,
        workingDir = project.sandboxWorkingDir,
        runtimeImage = project.runtimeImage,
        installedSdksJson = json,
        previewAccessUrl = project.previewAccessUrl,
        previewPort = project.previewPort,
        lastSyncedAtMillis = project.lastSyncedAtMillis,
      )
    }
    return res
  }

  suspend fun exposeSandboxPreviewPort(projectId: String, port: Int): Result<String> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found."))
    val sandboxId = project.sandboxId?.takeIf { it.isNotBlank() }
      ?: return Result.failure(IllegalStateException("No active sandbox."))
    val providerId = resolveEffectiveProvider(project)
    val cfg = dao.getCloudProvider(providerId.id)
    val sandbox = CloudSandboxInfo(
      sandboxId = sandboxId,
      providerId = providerId,
      status = SandboxLifecycleState.fromRaw(project.sandboxStatus),
      workingDir = project.sandboxWorkingDir ?: "/workspace",
    )
    val urlRes = cloudRunnerService.getPreviewUrl(project, providerId, cfg, sandbox, port)
    urlRes.onSuccess { url ->
      dao.updateProjectSandboxState(
        projectId = projectId,
        sandboxId = sandboxId,
        sandboxStatus = project.sandboxStatus,
        workingDir = project.sandboxWorkingDir,
        runtimeImage = project.runtimeImage,
        installedSdksJson = project.installedSdksJson,
        previewAccessUrl = url,
        previewPort = port,
        lastSyncedAtMillis = project.lastSyncedAtMillis,
      )
    }
    return urlRes
  }

  /**
   * Explicitly switches a project's Cloud / Build provider WITHOUT touching source files, build history, or .env.
   */
  suspend fun switchProjectProvider(
    projectId: String,
    newCloudProvider: CloudProviderId,
    newBuildProvider: String,
    autoShutdownMinutes: Int,
  ) {
    val existing = dao.getProject(projectId) ?: return
    val providerChanged = !existing.cloudProvider.equals(newCloudProvider.id, ignoreCase = true)
    dao.updateProjectProviders(
      projectId = projectId,
      cloudProvider = newCloudProvider.id,
      buildProvider = newBuildProvider,
      autoShutdownMinutes = autoShutdownMinutes.coerceIn(5, 240),
    )
    if (providerChanged) {
      // Detach old provider sandbox handle cleanly without touching local files or artifacts
      dao.updateProjectSandboxState(
        projectId = projectId,
        sandboxId = null,
        sandboxStatus = SandboxLifecycleState.NONE.id,
        workingDir = null,
        runtimeImage = existing.runtimeImage,
        installedSdksJson = null,
        previewAccessUrl = null,
        previewPort = null,
        lastSyncedAtMillis = existing.lastSyncedAtMillis,
      )
      recordAudit(
        projectId = projectId,
        command = "provider:switch -> ${newCloudProvider.displayName}",
        mode = "CLOUD_PROVIDER",
        stdout = "Switched project provider cleanly. All source files and build artifacts preserved.",
        stderr = "",
        exitCode = 0,
        durationMs = 1L,
      )
    }
  }

  suspend fun executeInCloudSandbox(
    project: WorkspaceProjectEntity,
    providerId: CloudProviderId,
    command: String,
    snapshotFiles: List<WorkspaceFileEntity>,
  ): CloudExecResult {
    val sandboxId = project.sandboxId?.takeIf { it.isNotBlank() }
    if (sandboxId == null) {
      return CloudExecResult(
        stdout = "",
        stderr = "No active ${providerId.displayName} sandbox for '${project.name}'. Open Tools -> Runtime Manager -> Create Sandbox to provision & sync files.",
        exitCode = 1,
        durationMs = 0L,
        providerId = providerId,
        sandboxId = "",
        workingDir = "/workspace",
      )
    }

    val cfg = dao.getCloudProvider(providerId.id)
    val sandbox = CloudSandboxInfo(
      sandboxId = sandboxId,
      providerId = providerId,
      status = SandboxLifecycleState.fromRaw(project.sandboxStatus),
      workingDir = project.sandboxWorkingDir ?: "/workspace",
      runtimeImage = project.runtimeImage ?: "default",
    )

    // Sync any unsaved/local changes before execution if needed
    val syncOutcome = cloudRunnerService.syncFilesToSandbox(project, providerId, cfg, sandbox, snapshotFiles)
    if (syncOutcome.isFailure) {
      val msg = vault.redactSecrets(syncOutcome.exceptionOrNull()?.localizedMessage ?: "File sync failed before execution.")
      return CloudExecResult(
        stdout = "",
        stderr = msg,
        exitCode = 1,
        durationMs = 0L,
        providerId = providerId,
        sandboxId = sandboxId,
        workingDir = sandbox.workingDir,
        sessionExpired = msg.contains("404") || msg.contains("expired", true) || msg.contains("not found", true),
      )
    }

    val envVars = CloudRunnerClient.parseEnvFile(snapshotFiles)
    val execRes = cloudRunnerService.executeCommandInSandbox(
      project = project,
      providerId = providerId,
      config = cfg,
      sandbox = sandbox,
      command = command,
      cwd = sandbox.workingDir,
      envVars = envVars,
    )

    if (execRes.sessionExpired) {
      dao.updateProjectSandboxState(
        projectId = project.id,
        sandboxId = sandboxId,
        sandboxStatus = SandboxLifecycleState.EXPIRED.id,
        workingDir = project.sandboxWorkingDir,
        runtimeImage = project.runtimeImage,
        installedSdksJson = project.installedSdksJson,
        previewAccessUrl = null,
        previewPort = null,
        lastSyncedAtMillis = project.lastSyncedAtMillis,
      )
    }
    return execRes
  }

  // --- GitHub Actions & Git Operations ---

  suspend fun githubAuth(): Pair<String, Boolean> {
    val cfg = dao.getCloudProvider(CloudProviderId.GITHUB_ACTIONS.id)
    val useProxy = CloudAuthMode.fromId(cfg?.authMode) == CloudAuthMode.BACKEND_PROXY
    val pat = vault.getProviderSecret(CloudProviderId.GITHUB_ACTIONS.id).orEmpty()
    return pat to useProxy
  }

  suspend fun createGitHubRepository(
    name: String,
    description: String,
    isPrivate: Boolean,
  ): Result<GitHubRepoItem> {
    val (pat, proxy) = githubAuth()
    return gitClient.createRepository(name, description, isPrivate, pat, proxy)
  }

  suspend fun createGitHubBranch(
    repoFullName: String,
    newBranch: String,
    fromBranch: String,
  ): Result<String> {
    val (pat, proxy) = githubAuth()
    return gitClient.createBranch(repoFullName, newBranch, fromBranch, pat, proxy)
  }

  suspend fun renameGitHubBranch(
    repoFullName: String,
    oldBranch: String,
    newBranch: String,
  ): Result<String> {
    val (pat, proxy) = githubAuth()
    return gitClient.renameBranch(repoFullName, oldBranch, newBranch, pat, proxy)
  }

  suspend fun listGitCommits(
    repoFullName: String,
    branch: String,
  ): Result<List<GitCommitSummary>> {
    val (pat, proxy) = githubAuth()
    return gitClient.listCommits(repoFullName, branch, pat, proxy)
  }

  suspend fun compareGitRefs(
    repoFullName: String,
    baseRef: String,
    headRef: String,
  ): Result<GitCompareResult> {
    val (pat, proxy) = githubAuth()
    return gitClient.compareBranchesOrCommits(repoFullName, baseRef, headRef, pat, proxy)
  }

  suspend fun commitAndPushProject(
    projectId: String,
    repoFullName: String,
    branch: String,
    message: String,
    files: List<WorkspaceFileEntity>,
  ): Result<GitCommitSummary> {
    val (pat, proxy) = githubAuth()
    val res = gitClient.commitAndPushWorkspace(repoFullName, branch, message, files, pat, proxy)
    res.onSuccess { commit ->
      dao.markAllSaved(projectId)
      recordAudit(
        projectId = projectId,
        command = "git commit & push -> $repoFullName@$branch",
        mode = "GIT_GITHUB",
        stdout = "Pushed ${commit.sha.take(7)}: ${commit.message}",
        stderr = "",
        exitCode = 0,
        durationMs = 1L,
      )
    }
    return res
  }

  suspend fun pullRepoIntoProject(
    projectId: String,
    repoFullName: String,
    branch: String,
  ): Result<ZipImportSummary> {
    val (pat, proxy) = githubAuth()
    val accountId = currentAccountId()
    val summary = gitClient.pullRepoArchive(repoFullName, branch, projectId, accountId, pat, proxy).getOrElse {
      return Result.failure(it)
    }
    val existingFiles = dao.getFiles(projectId)
    val preservedEnv = existingFiles.filter { !it.isDirectory && (it.name.equals(".env", true) || it.path.startsWith(".env.")) }
    dao.deleteFilesForProject(projectId)
    val merged = summary.files + preservedEnv.filter { env -> summary.files.none { it.path == env.path } }
    dao.upsertFiles(merged)
    val firstFile = merged.firstOrNull { !it.isDirectory && it.isOpenTab }
      ?: merged.firstOrNull { !it.isDirectory }
    dao.updateActiveFile(projectId, firstFile?.id)
    val existingProject = dao.getProject(projectId)
    dao.updateProjectGitHubBinding(projectId, repoFullName, branch, existingProject?.githubWorkflowId)
    recordAudit(
      projectId = projectId,
      command = "git pull $repoFullName@$branch",
      mode = "GIT_GITHUB",
      stdout = "Pulled ${summary.files.count { !it.isDirectory }} files from $repoFullName@$branch",
      stderr = "",
      exitCode = 0,
      durationMs = 1L,
    )
    return Result.success(summary)
  }

  suspend fun listPullRequests(
    repoFullName: String,
    state: String = "open",
  ): Result<List<GitPullRequestItem>> {
    val (pat, proxy) = githubAuth()
    return gitClient.listPullRequests(repoFullName, state, pat, proxy)
  }

  suspend fun getPullRequestFiles(
    repoFullName: String,
    prNumber: Int,
  ): Result<List<GitPullRequestFile>> {
    val (pat, proxy) = githubAuth()
    return gitClient.getPullRequestFiles(repoFullName, prNumber, pat, proxy)
  }

  suspend fun reviewPullRequest(
    projectId: String,
    repoFullName: String,
    prNumber: Int,
    event: String,
    body: String,
  ): Result<Unit> {
    val (pat, proxy) = githubAuth()
    val res = gitClient.reviewPullRequest(repoFullName, prNumber, event, body, pat, proxy)
    res.onSuccess {
      recordAudit(
        projectId = projectId,
        command = "gh pr review #$prNumber ($event)",
        mode = "GIT_GITHUB",
        stdout = "Submitted $event review on PR #$prNumber in $repoFullName",
        stderr = "",
        exitCode = 0,
        durationMs = 1L,
      )
    }
    return res
  }

  suspend fun listGitHubRepositories(): Result<List<GitHubRepoItem>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listRepositories(pat, proxy)
  }

  suspend fun listGitHubBranches(repoFullName: String): Result<List<String>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listBranches(pat, repoFullName, proxy)
  }

  suspend fun listGitHubWorkflows(repoFullName: String): Result<List<GitHubWorkflowItem>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listWorkflows(pat, repoFullName, proxy)
  }

  suspend fun bindGitHubRepo(projectId: String, repoFullName: String?, branch: String?, workflowId: String?) {
    dao.updateProjectGitHubBinding(projectId, repoFullName, branch, workflowId)
  }

  suspend fun commitWorkflowTemplate(
    projectId: String,
    repoFullName: String,
    branch: String,
    template: GitHubWorkflowTemplate,
  ): Result<String> {
    val (pat, proxy) = githubAuth()
    val res = gitHubActionsClient.upsertWorkflowTemplate(pat, repoFullName, branch, template, proxy)
    res.onSuccess {
      dao.updateProjectGitHubBinding(projectId, repoFullName, branch, it)
      recordAudit(projectId, "gh:commit-workflow $it", "GITHUB_ACTIONS", "Committed ${template.filePath} to $repoFullName@$branch", "", 0, 1L)
    }
    return res
  }

  suspend fun triggerGitHubWorkflow(
    projectId: String,
    repoFullName: String,
    workflowIdOrFile: String,
    branch: String,
    buildTargetInput: String?,
  ): Result<Unit> {
    val (pat, proxy) = githubAuth()
    val inputs = if (!buildTargetInput.isNullOrBlank()) mapOf("build_target" to buildTargetInput) else emptyMap()
    val res = gitHubActionsClient.triggerWorkflow(pat, repoFullName, workflowIdOrFile, branch, inputs, proxy)
    res.onSuccess {
      recordAudit(projectId, "gh:dispatch $workflowIdOrFile ($branch)", "GITHUB_ACTIONS", "Dispatched workflow on $repoFullName@$branch", "", 0, 1L)
    }
    return res
  }

  suspend fun listGitHubRuns(repoFullName: String): Result<List<GitHubActionRun>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listRuns(pat, repoFullName, proxy)
  }

  suspend fun listGitHubJobsAndLogs(repoFullName: String, runId: Long): Result<Pair<List<GitHubActionJob>, String>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listJobsAndLogs(pat, repoFullName, runId, proxy)
  }

  suspend fun controlGitHubRun(repoFullName: String, runId: Long, action: String): Result<Unit> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.controlRun(pat, repoFullName, runId, action, proxy)
  }

  suspend fun listGitHubArtifacts(repoFullName: String, runId: Long): Result<List<GitHubArtifactItem>> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.listArtifacts(pat, repoFullName, runId, proxy)
  }

  suspend fun downloadAndVerifyGitHubArtifact(
    projectId: String,
    repoFullName: String,
    runId: Long,
    workflowName: String?,
    branchName: String?,
    artifact: GitHubArtifactItem,
  ): Result<WorkspaceBuildArtifactEntity> {
    val (pat, proxy) = githubAuth()
    return gitHubActionsClient.downloadAndExtractArtifact(context, pat, repoFullName, artifact, proxy).map { extracted ->
      val entity = WorkspaceBuildArtifactEntity(
        id = "gh_${artifact.id}_${System.currentTimeMillis()}",
        projectId = projectId,
        accountId = currentAccountId(),
        targetPlatform = extracted.artifactType,
        buildCommand = "GitHub Actions: ${workflowName ?: artifact.name}",
        status = "SUCCESS",
        artifactFileName = extracted.fileName,
        artifactLocalPath = extracted.file.absolutePath,
        artifactSizeBytes = extracted.sizeBytes,
        sha256 = extracted.sha256,
        logs = "Verified ${extracted.artifactType} from $repoFullName run #$runId",
        provider = CloudProviderId.GITHUB_ACTIONS.id,
        workflowRunId = runId.toString(),
        workflowName = workflowName,
        repositoryFullName = repoFullName,
        branchName = branchName,
      )
      dao.upsertBuildArtifact(entity)
      entity
    }
  }

  private suspend fun recordAudit(
    projectId: String,
    command: String,
    mode: String,
    stdout: String,
    stderr: String,
    exitCode: Int,
    durationMs: Long,
  ) {
    dao.insertRunLog(
      WorkspaceRunLogEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = currentAccountId(),
        command = command,
        languageId = "bash",
        executionMode = mode,
        stdout = vault.redactSecrets(stdout),
        stderr = vault.redactSecrets(stderr),
        exitCode = exitCode,
        durationMs = durationMs,
      ),
    )
  }
}
