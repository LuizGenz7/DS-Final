package com.example.feature.settings

import com.example.core.common.AppResult
import com.example.core.database.CloudProviderConfigEntity
import com.example.core.database.DevSphereDatabase
import com.example.core.network.AppConfigDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.GitHubIntegrationStatusDto
import com.example.core.network.GitHubOAuthCompleteRequestDto
import com.example.core.network.GitHubOAuthStartRequestDto
import com.example.core.network.GitHubOAuthStartResponseDto
import com.example.core.network.LegalDocumentDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.cloud.CloudAuthMode
import com.example.feature.ide.cloud.CloudProviderId
import com.example.notifications.DeepLinkDestination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class SettingsRepository(
  private val api: DevSphereApiService,
  private val database: DevSphereDatabase,
  private val tokenStorage: AuthSessionStorage,
  private val credentialsVault: CloudCredentialsVault? = null,
) {

  private val workspaceDao = database.workspaceDao()

  @Volatile
  private var pendingOAuthState: String? = null

  suspend fun getAppConfig(): AppResult<AppConfigDto> = safeApiCall { api.getAppConfig() }

  suspend fun getLegalDocuments(): AppResult<List<LegalDocumentDto>> = safeApiCall { api.getLegalDocuments() }

  suspend fun clearCachedContentSafely() {
    val accountId = tokenStorage.getCurrentAccountId()
    database.clearAccountScopedData(accountId)
  }

  fun observeGitHubStatus(): Flow<GitHubIntegrationStatusDto> =
    workspaceDao.observeCloudProviders().map { list ->
      val cfg = list.firstOrNull { it.providerId == CloudProviderId.GITHUB_ACTIONS.id }
      parseStatusFromEntity(cfg)
    }

  suspend fun getCachedGitHubStatus(): GitHubIntegrationStatusDto =
    parseStatusFromEntity(workspaceDao.getCloudProvider(CloudProviderId.GITHUB_ACTIONS.id))

  suspend fun startGitHubOAuth(
    returnUri: String = DEFAULT_GITHUB_CALLBACK_URI,
  ): AppResult<GitHubOAuthStartResponseDto> {
    val res = safeApiCall { api.startGitHubOAuth(GitHubOAuthStartRequestDto(returnUri = returnUri)) }
    if (res is AppResult.Success) {
      pendingOAuthState = res.data.state.takeIf { it.isNotBlank() }
    }
    return res
  }

  suspend fun refreshGitHubIntegrationStatus(): AppResult<GitHubIntegrationStatusDto> {
    val res = safeApiCall { api.getGitHubIntegrationStatus() }
    if (res is AppResult.Success) {
      persistGitHubStatus(res.data)
    }
    return res
  }

  suspend fun completeGitHubOAuth(callback: DeepLinkDestination.GitHubOAuthCallback): AppResult<GitHubIntegrationStatusDto> {
    if (!callback.error.isNullOrBlank()) {
      return AppResult.Error("GITHUB_OAUTH_ERROR", callback.error)
    }
    val expectedState = pendingOAuthState
    if (expectedState != null && !callback.state.isNullOrBlank() && callback.state != expectedState) {
      return AppResult.Error("GITHUB_OAUTH_STATE_MISMATCH", "GitHub OAuth state mismatch. Please retry authorization.")
    }
    pendingOAuthState = null

    val result = if (!callback.code.isNullOrBlank()) {
      safeApiCall {
        api.completeGitHubOAuth(
          GitHubOAuthCompleteRequestDto(
            code = callback.code,
            state = callback.state.orEmpty(),
          ),
        )
      }
    } else {
      safeApiCall { api.getGitHubIntegrationStatus() }
    }

    if (result is AppResult.Success) {
      persistGitHubStatus(result.data)
    }
    return result
  }

  suspend fun disconnectGitHubIntegration(): AppResult<Unit> {
    val res = safeApiCall { api.disconnectGitHubIntegration() }
    credentialsVault?.clearProviderSecret(CloudProviderId.GITHUB_ACTIONS.id)
    val existing = workspaceDao.getCloudProvider(CloudProviderId.GITHUB_ACTIONS.id)
    workspaceDao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = CloudProviderId.GITHUB_ACTIONS.id,
        authMode = CloudAuthMode.BACKEND_PROXY.id,
        apiBaseUrl = existing?.apiBaseUrl?.ifBlank { "https://api.github.com" } ?: "https://api.github.com",
        connected = false,
        accountLabel = null,
        healthStatus = "Disconnected",
        usageSummaryJson = null,
        runtimeAvailabilityJson = null,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = null,
      ),
    )
    return when (res) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
  }

  private suspend fun persistGitHubStatus(status: GitHubIntegrationStatusDto) {
    val cleanUser = status.username?.trim()?.removePrefix("@").orEmpty()
    val accountLabel = when {
      cleanUser.isNotBlank() && !status.displayName.isNullOrBlank() -> "@$cleanUser (${status.displayName})"
      cleanUser.isNotBlank() -> "@$cleanUser"
      !status.displayName.isNullOrBlank() -> status.displayName
      else -> null
    }
    val metaJson = if (status.connected) {
      JSONObject().apply {
        status.username?.let { put("username", it) }
        status.displayName?.let { put("displayName", it) }
        status.avatarUrl?.let { put("avatarUrl", it) }
        status.connectedAt?.let { put("connectedAt", it) }
        put("scopes", JSONArray(status.scopes))
      }.toString()
    } else {
      null
    }

    workspaceDao.upsertCloudProvider(
      CloudProviderConfigEntity(
        providerId = CloudProviderId.GITHUB_ACTIONS.id,
        authMode = CloudAuthMode.BACKEND_PROXY.id,
        apiBaseUrl = "https://api.github.com",
        connected = status.connected,
        accountLabel = if (status.connected) accountLabel else null,
        healthStatus = if (status.connected) "Connected" else "Disconnected",
        usageSummaryJson = metaJson,
        runtimeAvailabilityJson = null,
        lastCheckedAtMillis = System.currentTimeMillis(),
        lastError = null,
      ),
    )
  }

  private fun parseStatusFromEntity(cfg: CloudProviderConfigEntity?): GitHubIntegrationStatusDto {
    if (cfg == null || !cfg.connected) {
      return GitHubIntegrationStatusDto(connected = false)
    }
    val json = cfg.usageSummaryJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val usernameFromJson = json?.optString("username")?.takeIf { it.isNotBlank() }
    val usernameFromLabel = cfg.accountLabel
      ?.substringBefore(" (")
      ?.trim()
      ?.removePrefix("@")
      ?.takeIf { it.isNotBlank() }
    val displayName = json?.optString("displayName")?.takeIf { it.isNotBlank() }
    val avatarUrl = json?.optString("avatarUrl")?.takeIf { it.isNotBlank() }
    val connectedAt = json?.optString("connectedAt")?.takeIf { it.isNotBlank() }
    val scopesArray = json?.optJSONArray("scopes")
    val scopes = buildList {
      if (scopesArray != null) {
        for (i in 0 until scopesArray.length()) {
          val item = scopesArray.optString(i)
          if (item.isNotBlank()) add(item)
        }
      }
    }
    return GitHubIntegrationStatusDto(
      connected = true,
      username = usernameFromJson ?: usernameFromLabel,
      displayName = displayName,
      avatarUrl = avatarUrl,
      scopes = scopes,
      connectedAt = connectedAt,
    )
  }

  companion object {
    const val DEFAULT_GITHUB_CALLBACK_URI = "devsphere://integrations/github/callback"
  }
}
