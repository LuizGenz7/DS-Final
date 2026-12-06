package com.example.feature.communities

import android.net.Uri
import com.example.core.common.AppResult
import com.example.core.database.CommunityEntity
import com.example.core.database.CommunityProjectDao
import com.example.core.database.PostDao
import com.example.core.database.PostEntity
import com.example.core.database.ProfileDao
import com.example.core.database.toEntity
import com.example.core.database.withAuthorFallback
import com.example.core.network.CloudinaryUploader
import com.example.core.network.CommunityCreateRequestDto
import com.example.core.network.CommunityMemberDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.ReportRequestDto
import com.example.core.network.RoleRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

class CommunityRepository(
  private val api: DevSphereApiService,
  private val dao: CommunityProjectDao,
  private val postDao: PostDao,
  private val tokenStorage: AuthSessionStorage,
  private val cloudinaryUploader: CloudinaryUploader,
  private val profileDao: ProfileDao? = null,
) {

  fun observeCommunities(): Flow<List<CommunityEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeCommunities(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID)
    }

  fun observeCommunity(communityId: String): Flow<CommunityEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeCommunity(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID, communityId)
    }

  fun observeCommunityPosts(communityId: String): Flow<List<PostEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      postDao.observeCommunityPosts(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID, communityId)
    }

  suspend fun refreshCommunities(
    filter: String? = null,
    query: String? = null,
    category: String? = null,
    cursor: String? = null,
  ): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    val bucket = filter ?: "discover"
    val res = safeApiCall {
      api.listCommunities(
        filter = filter,
        query = query?.takeIf { it.isNotBlank() },
        category = category?.takeIf { it.isNotBlank() },
        cursor = cursor,
      )
    }
    return when (res) {
      is AppResult.Success -> {
        if (cursor == null && query.isNullOrBlank()) {
          dao.clearCommunityBucket(accountId, bucket)
        }
        dao.upsertCommunities(res.data.items.map { it.toEntity(accountId, bucket) })
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshCommunityDetail(communityId: String): AppResult<CommunityEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getCommunity(communityId) }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId)
        dao.upsertCommunity(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> {
        if (res.httpStatus == 403 || res.httpStatus == 404) {
          // Immediately invalidate cached posts for private/revoked communities
          postDao.clearCommunityPosts(accountId, communityId)
        }
        res
      }
    }
  }

  suspend fun refreshCommunityPosts(communityId: String, cursor: String? = null): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getCommunityPosts(communityId, cursor = cursor) }
    return when (res) {
      is AppResult.Success -> {
        if (cursor == null) {
          postDao.clearCommunityPosts(accountId, communityId)
        }
        val meta = tokenStorage.sessionMetadata.value
        val authorIds = res.data.items.map { it.author.id }.filter { it.isNotBlank() }.distinct()
        val cachedProfiles = if (profileDao != null && authorIds.isNotEmpty()) {
          profileDao.getProfilesByIds(authorIds).associateBy { it.id }
        } else {
          emptyMap()
        }
        val posts = res.data.items.mapIndexed { idx, p ->
          p.toEntity(accountId, "community", idx).withAuthorFallback(
            meta = meta,
            cachedProfiles = cachedProfiles,
          )
        }
        postDao.upsertPosts(posts)
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> {
        if (res.httpStatus == 403 || res.httpStatus == 404) {
          postDao.clearCommunityPosts(accountId, communityId)
        }
        res
      }
    }
  }

  suspend fun getMembers(communityId: String): AppResult<List<CommunityMemberDto>> =
    when (val res = safeApiCall { api.getCommunityMembers(communityId) }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun joinCommunity(communityId: String): AppResult<String> {
    val res = safeApiCall { api.joinCommunity(communityId) }
    return when (res) {
      is AppResult.Success -> {
        refreshCommunityDetail(communityId)
        AppResult.Success(res.data.membershipStatus)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun leaveCommunity(communityId: String, isPrivate: Boolean): AppResult<String> {
    val accountId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.leaveCommunity(communityId) }
    return when (res) {
      is AppResult.Success -> {
        if (isPrivate) {
          postDao.clearCommunityPosts(accountId, communityId)
        }
        refreshCommunityDetail(communityId)
        AppResult.Success(res.data.membershipStatus)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun createCommunity(
    name: String,
    slug: String,
    description: String,
    categoryId: String,
    visibility: String,
    rules: List<String>,
    imageUri: Uri?,
  ): AppResult<CommunityEntity> {
    val accountId = tokenStorage.getCurrentAccountId()
    var assetId: String? = null
    if (imageUri != null) {
      when (val up = cloudinaryUploader.uploadImage(imageUri, purpose = "community")) {
        is AppResult.Success -> assetId = up.data.assetId
        is AppResult.Error -> return up
      }
    }

    val res = safeApiCall {
      api.createCommunity(
        CommunityCreateRequestDto(
          name = name.trim(),
          slug = slug.trim().lowercase(),
          description = description.trim(),
          categoryId = categoryId,
          visibility = visibility,
          rules = rules.filter { it.isNotBlank() },
          imageAssetId = assetId,
        ),
      )
    }
    return when (res) {
      is AppResult.Success -> {
        val entity = res.data.toEntity(accountId, "joined")
        dao.upsertCommunity(entity)
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun updateMemberRole(communityId: String, userId: String, role: String): AppResult<Unit> =
    when (val res = safeApiCall { api.updateCommunityMemberRole(communityId, userId, RoleRequestDto(role)) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun removeMember(communityId: String, userId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.removeCommunityMember(communityId, userId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun reportCommunity(communityId: String, reason: String): AppResult<Unit> =
    when (
      val res = safeApiCall {
        api.reportCommunity(communityId, ReportRequestDto("community", communityId, reason))
      }
    ) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }
}
