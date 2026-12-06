package com.example.feature.support

import com.example.core.common.AppResult
import com.example.core.database.AssistantSupportDao
import com.example.core.database.SupportContributionEntity
import com.example.core.database.toEntity
import com.example.core.network.DevSphereApiService
import com.example.core.network.SupportConfigDto
import com.example.core.network.SupportCreateRequestDto
import com.example.core.network.SupporterPreferencesDto
import com.example.core.network.SupporterPublicDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class SupportRepository(
  private val api: DevSphereApiService,
  private val dao: AssistantSupportDao,
  private val tokenStorage: AuthSessionStorage,
) {

  fun observeMyContributions(): Flow<List<SupportContributionEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      if (meta == null) flowOf(emptyList()) else dao.observeContributions(meta.accountId)
    }

  suspend fun getSupportConfig(): AppResult<SupportConfigDto> = safeApiCall { api.getSupportConfig() }

  suspend fun refreshMyContributions(): AppResult<Unit> {
    if (!tokenStorage.hasActiveSession()) return AppResult.Success(Unit)
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.getMyContributions() }) {
      is AppResult.Success -> {
        dao.upsertContributions(res.data.items.map { it.toEntity(accountId) })
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  /**
   * Creates a voluntary ZMW support contribution through the server's Lipila flow using an explicit Idempotency-Key.
   * Never marks payment successful locally.
   */
  suspend fun createContribution(
    amountMinor: Long,
    phoneNumber: String,
    anonymous: Boolean,
    displaySupporterBadge: Boolean,
    idempotencyKey: String,
  ): AppResult<SupportContributionEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall {
      api.createContribution(
        idempotencyKey = idempotencyKey,
        body = SupportCreateRequestDto(
          amountMinor = amountMinor,
          currency = "ZMW",
          phoneNumber = phoneNumber,
          anonymous = anonymous,
          displaySupporterBadge = displaySupporterBadge,
          returnContext = "android",
        ),
      )
    }
    return when (res) {
      is AppResult.Success -> {
        val rawEntity = res.data.toEntity(accountId)
        val entity = rawEntity.copy(
          payerPhoneNumber = rawEntity.payerPhoneNumber ?: phoneNumber,
        )
        dao.upsertContribution(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun pollContributionStatus(contributionId: String): AppResult<SupportContributionEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getContributionStatus(contributionId) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertContribution(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun getReceipt(contributionId: String): AppResult<SupportContributionEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getContributionReceipt(contributionId) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertContribution(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun getPublicSupporters(): AppResult<List<SupporterPublicDto>> =
    when (val res = safeApiCall { api.listSupporters() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun getSupporterPreferences(): AppResult<SupporterPreferencesDto> =
    safeApiCall { api.getMySupporterPreferences() }

  suspend fun updateSupporterPreferences(prefs: SupporterPreferencesDto): AppResult<SupporterPreferencesDto> =
    safeApiCall { api.updateMySupporterPreferences(prefs) }
}
