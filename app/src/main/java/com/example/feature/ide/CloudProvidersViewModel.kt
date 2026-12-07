package com.example.feature.ide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.datastore.CloudIdePreferences
import com.example.feature.ide.cloud.CloudAuthMode
import com.example.feature.ide.cloud.CloudConnectionResult
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.CloudSandboxInfo
import com.example.feature.ide.cloud.GitHubActionRun
import com.example.feature.ide.cloud.GitHubRepoItem
import com.example.feature.ide.cloud.GitHubWorkflowItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CloudProvidersUiState(
  val busyProviderId: String? = null,
  val daytonaSandboxes: List<CloudSandboxInfo> = emptyList(),
  val e2bSandboxes: List<CloudSandboxInfo> = emptyList(),
  val lastConnectionResults: Map<String, CloudConnectionResult> = emptyMap(),
  val githubRepos: List<GitHubRepoItem> = emptyList(),
  val selectedRepo: String? = null,
  val githubWorkflows: List<GitHubWorkflowItem> = emptyList(),
  val githubRuns: List<GitHubActionRun> = emptyList(),
  val bannerMessage: String? = null,
)

class CloudProvidersViewModel(
  private val workspaceRepository: WorkspaceRepository,
  private val settingsRepository: com.example.feature.settings.SettingsRepository? = null,
) : ViewModel() {

  private val cloud = workspaceRepository.cloud

  val providerConfigs: StateFlow<List<CloudProviderConfigEntity>> = cloud.observeCloudProviders()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val globalPreferences: StateFlow<CloudIdePreferences> =
    (workspaceRepository.preferencesFlow ?: MutableStateFlow(CloudIdePreferences()))
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CloudIdePreferences())

  private val _uiState = MutableStateFlow(CloudProvidersUiState())
  val uiState: StateFlow<CloudProvidersUiState> = _uiState.asStateFlow()

  fun clearBanner() {
    _uiState.update { it.copy(bannerMessage = null) }
  }

  fun maskedKeyHint(providerId: CloudProviderId): String? =
    cloud.vault.getMaskedHint(providerId.id)

  fun connectGitHubOAuth(
    onLaunchUrl: (String) -> Unit,
    onNotice: (String) -> Unit,
  ) {
    val repo = settingsRepository
    if (repo == null) {
      onNotice("Open Settings -> Integrations to authorize GitHub.")
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = CloudProviderId.GITHUB_ACTIONS.id, bannerMessage = null) }
      when (val res = repo.startGitHubOAuth()) {
        is com.example.core.common.AppResult.Success -> {
          _uiState.update { it.copy(busyProviderId = null) }
          val url = res.data.authorizeUrl.trim()
          if (url.startsWith("https://") || url.startsWith("http://")) {
            onLaunchUrl(url)
          } else {
            onNotice("GitHub authorization URL was not returned by server.")
          }
        }
        is com.example.core.common.AppResult.Error -> {
          _uiState.update { it.copy(busyProviderId = null, bannerMessage = res.message) }
        }
      }
    }
  }

  fun connectProvider(
    providerId: CloudProviderId,
    authMode: CloudAuthMode,
    apiBaseUrl: String,
    apiKeyInput: String,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = providerId.id, bannerMessage = null) }
      val result = cloud.connectAndVerifyProvider(providerId, authMode, apiBaseUrl, apiKeyInput)
      _uiState.update { st ->
        val updatedResults = st.lastConnectionResults.toMutableMap().apply { put(providerId.id, result) }
        st.copy(
          busyProviderId = null,
          lastConnectionResults = updatedResults,
          daytonaSandboxes = if (providerId == CloudProviderId.DAYTONA) result.sandboxes else st.daytonaSandboxes,
          e2bSandboxes = if (providerId == CloudProviderId.E2B) result.sandboxes else st.e2bSandboxes,
          bannerMessage = result.message,
        )
      }
      if (result.connected && providerId == CloudProviderId.GITHUB_ACTIONS) {
        refreshGitHubRepositories()
      }
    }
  }

  fun disconnectProvider(providerId: CloudProviderId) {
    viewModelScope.launch {
      if (providerId == CloudProviderId.GITHUB_ACTIONS) {
        settingsRepository?.disconnectGitHubIntegration()
      }
      cloud.disconnectProvider(providerId)
      _uiState.update { st ->
        st.copy(
          daytonaSandboxes = if (providerId == CloudProviderId.DAYTONA) emptyList() else st.daytonaSandboxes,
          e2bSandboxes = if (providerId == CloudProviderId.E2B) emptyList() else st.e2bSandboxes,
          githubRepos = if (providerId == CloudProviderId.GITHUB_ACTIONS) emptyList() else st.githubRepos,
          bannerMessage = "${providerId.displayName} disconnected and local encrypted key cleared.",
        )
      }
    }
  }

  fun refreshSandboxes(providerId: CloudProviderId) {
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = providerId.id) }
      cloud.listGlobalSandboxes(providerId).fold(
        onSuccess = { list ->
          _uiState.update { st ->
            st.copy(
              busyProviderId = null,
              daytonaSandboxes = if (providerId == CloudProviderId.DAYTONA) list else st.daytonaSandboxes,
              e2bSandboxes = if (providerId == CloudProviderId.E2B) list else st.e2bSandboxes,
              bannerMessage = "Loaded ${list.size} sandbox(es) from ${providerId.displayName}.",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              busyProviderId = null,
              bannerMessage = err.localizedMessage ?: "Failed to load sandboxes.",
            )
          }
        },
      )
    }
  }

  fun controlSandbox(providerId: CloudProviderId, sandboxId: String, action: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = providerId.id) }
      cloud.controlGlobalSandbox(providerId, sandboxId, action).fold(
        onSuccess = {
          refreshSandboxes(providerId)
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              busyProviderId = null,
              bannerMessage = err.localizedMessage ?: "Sandbox action '$action' failed.",
            )
          }
        },
      )
    }
  }

  fun refreshGitHubRepositories() {
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = CloudProviderId.GITHUB_ACTIONS.id) }
      cloud.listGitHubRepositories().fold(
        onSuccess = { repos ->
          _uiState.update {
            it.copy(
              busyProviderId = null,
              githubRepos = repos,
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              busyProviderId = null,
              bannerMessage = err.localizedMessage ?: "Failed to load GitHub repositories.",
            )
          }
        },
      )
    }
  }

  fun inspectGitHubRepo(repoFullName: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(busyProviderId = CloudProviderId.GITHUB_ACTIONS.id, selectedRepo = repoFullName) }
      val wf = cloud.listGitHubWorkflows(repoFullName).getOrDefault(emptyList())
      val runs = cloud.listGitHubRuns(repoFullName).getOrDefault(emptyList())
      _uiState.update {
        it.copy(
          busyProviderId = null,
          githubWorkflows = wf,
          githubRuns = runs,
        )
      }
    }
  }

  fun updateGlobalCloudPrefs(
    defaultCloudProvider: String? = null,
    autoProviderSelection: Boolean? = null,
    defaultBuildProvider: String? = null,
    defaultRuntimeImage: String? = null,
    idleShutdownMinutes: Int? = null,
    cloudAuthMode: String? = null,
  ) {
    viewModelScope.launch {
      cloud.updateGlobalPreferences { cur ->
        cur.copy(
          defaultCloudProvider = defaultCloudProvider ?: cur.defaultCloudProvider,
          autoProviderSelection = autoProviderSelection ?: cur.autoProviderSelection,
          defaultBuildProvider = defaultBuildProvider ?: cur.defaultBuildProvider,
          defaultRuntimeImage = defaultRuntimeImage ?: cur.defaultRuntimeImage,
          idleShutdownMinutes = idleShutdownMinutes ?: cur.idleShutdownMinutes,
          cloudAuthMode = cloudAuthMode ?: cur.cloudAuthMode,
        )
      }
    }
  }
}
