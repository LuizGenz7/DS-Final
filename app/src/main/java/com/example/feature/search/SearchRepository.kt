package com.example.feature.search

import com.example.core.common.AppResult
import com.example.core.database.CatalogueAndSyncDao
import com.example.core.database.SearchHistoryEntity
import com.example.core.network.CatalogItemDto
import com.example.core.network.CommunityDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.ProjectDto
import com.example.core.network.RecommendationFeedbackRequestDto
import com.example.core.network.SearchResponseDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

class SearchRepository(
  private val api: DevSphereApiService,
  private val syncDao: CatalogueAndSyncDao,
  private val tokenStorage: AuthSessionStorage,
) {

  fun observeSearchHistory(): Flow<List<SearchHistoryEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      syncDao.observeSearchHistory(accountId)
    }

  suspend fun search(query: String, type: String? = null, cursor: String? = null): AppResult<SearchResponseDto> {
    val cleanQuery = query.trim()
    if (cleanQuery.isNotBlank()) {
      val accountId = tokenStorage.getCurrentAccountId()
      syncDao.upsertSearchHistory(
        SearchHistoryEntity(
          localKey = "$accountId::${cleanQuery.lowercase()}",
          accountId = accountId,
          query = cleanQuery,
        ),
      )
    }
    return safeApiCall { api.search(q = cleanQuery, type = type, cursor = cursor) }
  }

  suspend fun clearSearchHistory() {
    syncDao.clearSearchHistory(tokenStorage.getCurrentAccountId())
  }

  suspend fun discoverDevelopers(): AppResult<List<DeveloperProfileDto>> =
    when (val res = safeApiCall { api.discoverDevelopers() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun discoverProjects(): AppResult<List<ProjectDto>> =
    when (val res = safeApiCall { api.discoverProjects() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun discoverCommunities(): AppResult<List<CommunityDto>> =
    when (val res = safeApiCall { api.discoverCommunities() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun discoverTopics(): AppResult<List<CatalogItemDto>> =
    when (val res = safeApiCall { api.discoverTopics() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun discoverPosts(): AppResult<List<com.example.core.network.PostDto>> =
    when (val res = safeApiCall { api.getFeed(type = "latest", limit = 20) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun submitRecommendationFeedback(
    itemType: String,
    itemId: String,
    action: String,
    topicId: String? = null,
  ): AppResult<Unit> =
    when (
      val res = safeApiCall {
        api.submitRecommendationFeedback(RecommendationFeedbackRequestDto(itemType, itemId, action, topicId))
      }
    ) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun resetRecommendations(): AppResult<Unit> =
    when (val res = safeApiCall { api.resetRecommendations() }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
}
