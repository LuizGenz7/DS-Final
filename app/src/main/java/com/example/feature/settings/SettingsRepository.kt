package com.example.feature.settings

import com.example.core.common.AppResult
import com.example.core.database.DevSphereDatabase
import com.example.core.network.AppConfigDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.LegalDocumentDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage

class SettingsRepository(
  private val api: DevSphereApiService,
  private val database: DevSphereDatabase,
  private val tokenStorage: AuthSessionStorage,
) {

  suspend fun getAppConfig(): AppResult<AppConfigDto> = safeApiCall { api.getAppConfig() }

  suspend fun getLegalDocuments(): AppResult<List<LegalDocumentDto>> = safeApiCall { api.getLegalDocuments() }

  suspend fun clearCachedContentSafely() {
    val accountId = tokenStorage.getCurrentAccountId()
    database.clearAccountScopedData(accountId)
  }
}
