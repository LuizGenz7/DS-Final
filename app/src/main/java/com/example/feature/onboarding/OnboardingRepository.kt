package com.example.feature.onboarding

import com.example.core.common.AppResult
import com.example.core.database.CatalogueAndSyncDao
import com.example.core.database.CatalogueEntity
import com.example.core.database.JsonCodec
import com.example.core.network.CatalogItemDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.ExperienceRequestDto
import com.example.core.network.GoalsRequestDto
import com.example.core.network.IdentityRequestDto
import com.example.core.network.InterestsRequestDto
import com.example.core.network.OnboardingStateDto
import com.example.core.network.OnboardingStepResponseDto
import com.example.core.network.SpecializationsRequestDto
import com.example.core.network.TechnologiesRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage

class OnboardingRepository(
  private val api: DevSphereApiService,
  private val catalogueDao: CatalogueAndSyncDao,
  private val tokenStorage: AuthSessionStorage,
) {

  suspend fun getCachedCatalogue(key: String): List<CatalogItemDto> {
    val cached = catalogueDao.getCatalogue(key) ?: return emptyList()
    return JsonCodec.decodeCatalog(cached.payloadJson)
  }

  suspend fun getSpecializations(): AppResult<List<CatalogItemDto>> {
    val res = safeApiCall { api.listSpecializations() }
    return when (res) {
      is AppResult.Success -> {
        catalogueDao.upsertCatalogue(CatalogueEntity(KEY_SPECIALIZATIONS, JsonCodec.encodeCatalog(res.data)))
        res
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_SPECIALIZATIONS)
        if (cached.isNotEmpty()) AppResult.Success(cached) else res
      }
    }
  }

  suspend fun getTechnologies(specializationIds: List<String>, query: String? = null): AppResult<List<CatalogItemDto>> {
    val specParam = specializationIds.firstOrNull()?.takeIf { specializationIds.size == 1 }
    val res = safeApiCall {
      api.listTechnologies(
        specializationId = specParam,
        q = query?.takeIf { it.isNotBlank() },
        limit = 100,
      )
    }
    return when (res) {
      is AppResult.Success -> {
        if (query.isNullOrBlank() && specParam == null) {
          catalogueDao.upsertCatalogue(CatalogueEntity(KEY_TECHNOLOGIES, JsonCodec.encodeCatalog(res.data)))
        }
        val filtered = if (specializationIds.isEmpty()) {
          res.data
        } else {
          res.data.filter { item ->
            val specs = (item.compatibleSpecializationIds + item.specializationIds).toSet()
            specs.isEmpty() || specs.any { it in specializationIds }
          }
        }
        AppResult.Success(filtered)
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_TECHNOLOGIES)
        if (cached.isNotEmpty()) {
          val filtered = cached.filter { item ->
            val matchesSpec = specializationIds.isEmpty() ||
              (item.compatibleSpecializationIds + item.specializationIds).let { s ->
                s.isEmpty() || s.any { it in specializationIds }
              }
            val matchesQ = query.isNullOrBlank() || item.label.contains(query, ignoreCase = true)
            matchesSpec && matchesQ
          }
          AppResult.Success(filtered)
        } else {
          res
        }
      }
    }
  }

  suspend fun getInterests(): AppResult<List<CatalogItemDto>> {
    val res = safeApiCall { api.listInterests() }
    return when (res) {
      is AppResult.Success -> {
        catalogueDao.upsertCatalogue(CatalogueEntity(KEY_INTERESTS, JsonCodec.encodeCatalog(res.data)))
        res
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_INTERESTS)
        if (cached.isNotEmpty()) AppResult.Success(cached) else res
      }
    }
  }

  suspend fun getExperienceLevels(): AppResult<List<CatalogItemDto>> {
    val res = safeApiCall { api.listExperienceLevels() }
    return when (res) {
      is AppResult.Success -> {
        catalogueDao.upsertCatalogue(CatalogueEntity(KEY_EXPERIENCE, JsonCodec.encodeCatalog(res.data)))
        res
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_EXPERIENCE)
        if (cached.isNotEmpty()) AppResult.Success(cached) else res
      }
    }
  }

  suspend fun getProjectCategories(): AppResult<List<CatalogItemDto>> {
    val res = safeApiCall { api.listProjectCategories() }
    return when (res) {
      is AppResult.Success -> {
        catalogueDao.upsertCatalogue(CatalogueEntity(KEY_PROJECT_CATEGORIES, JsonCodec.encodeCatalog(res.data)))
        res
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_PROJECT_CATEGORIES)
        if (cached.isNotEmpty()) AppResult.Success(cached) else res
      }
    }
  }

  suspend fun getContributorRoles(): AppResult<List<CatalogItemDto>> {
    val res = safeApiCall { api.listContributorRoles() }
    return when (res) {
      is AppResult.Success -> {
        catalogueDao.upsertCatalogue(CatalogueEntity(KEY_CONTRIBUTOR_ROLES, JsonCodec.encodeCatalog(res.data)))
        res
      }
      is AppResult.Error -> {
        val cached = getCachedCatalogue(KEY_CONTRIBUTOR_ROLES)
        if (cached.isNotEmpty()) AppResult.Success(cached) else res
      }
    }
  }

  suspend fun getOnboardingState(): AppResult<OnboardingStateDto> = safeApiCall { api.getOnboarding() }

  suspend fun saveSpecializations(ids: List<String>): AppResult<OnboardingStepResponseDto> =
    safeApiCall { api.saveSpecializations(SpecializationsRequestDto(ids)) }

  suspend fun saveTechnologies(ids: List<String>, custom: List<String>): AppResult<OnboardingStepResponseDto> =
    safeApiCall { api.saveTechnologies(TechnologiesRequestDto(ids, custom)) }

  suspend fun saveExperience(level: String): AppResult<OnboardingStepResponseDto> =
    safeApiCall { api.saveExperience(ExperienceRequestDto(level)) }

  suspend fun saveInterests(ids: List<String>): AppResult<OnboardingStepResponseDto> =
    safeApiCall { api.saveInterests(InterestsRequestDto(ids)) }

  suspend fun saveGoals(ids: List<String>): AppResult<OnboardingStepResponseDto> =
    safeApiCall { api.saveGoals(GoalsRequestDto(ids)) }

  suspend fun saveIdentity(
    bio: String?,
    countryCode: String?,
    city: String?,
    githubUrl: String?,
    portfolioUrl: String?,
  ): AppResult<OnboardingStepResponseDto> = safeApiCall {
    api.saveIdentity(
      IdentityRequestDto(
        bio = bio?.takeIf { it.isNotBlank() },
        countryCode = countryCode?.takeIf { it.length == 2 }?.uppercase(),
        city = city?.takeIf { it.isNotBlank() },
        githubUrl = githubUrl?.takeIf { it.isNotBlank() },
        portfolioUrl = portfolioUrl?.takeIf { it.isNotBlank() },
      ),
    )
  }

  suspend fun completeOnboarding(): AppResult<OnboardingStepResponseDto> {
    val res = safeApiCall { api.completeOnboarding() }
    if (res is AppResult.Success) {
      tokenStorage.updateMetadata { it.copy(onboardingRequired = false) }
    }
    return res
  }

  companion object {
    const val KEY_SPECIALIZATIONS = "specializations"
    const val KEY_TECHNOLOGIES = "technologies"
    const val KEY_INTERESTS = "interests"
    const val KEY_EXPERIENCE = "experience"
    const val KEY_PROJECT_CATEGORIES = "project_categories"
    const val KEY_CONTRIBUTOR_ROLES = "contributor_roles"
  }
}
