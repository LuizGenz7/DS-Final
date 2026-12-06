package com.example.feature.profiles

import android.net.Uri
import com.example.core.common.AppResult
import com.example.core.database.CatalogueAndSyncDao
import com.example.core.database.CatalogueEntity
import com.example.core.database.JsonCodec
import com.example.core.database.PostDao
import com.example.core.database.PostEntity
import com.example.core.database.ProfileDao
import com.example.core.database.ProfileEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.RelationshipEntity
import com.example.core.database.RelationshipStatus
import com.example.core.database.toEntity
import com.example.core.database.toRelationshipEntity
import com.example.core.database.withAuthorFallback
import com.example.core.network.CatalogItemDto
import com.example.core.network.CloudinaryUploader
import com.example.core.network.DevSphereApiService
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.FollowRequestDto
import com.example.core.network.LinksRequestDto
import com.example.core.network.PrivacyRequestDto
import com.example.core.network.ProfileLinksDto
import com.example.core.network.ProfilePatchRequestDto
import com.example.core.network.ProfilePrivacyDto
import com.example.core.network.ReportRequestDto
import com.example.core.network.SpecializationsRequestDto
import com.example.core.network.TechnologiesRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class ProfileRepository(
  private val api: DevSphereApiService,
  private val profileDao: ProfileDao,
  private val postDao: PostDao,
  private val tokenStorage: AuthSessionStorage,
  private val cloudinaryUploader: CloudinaryUploader,
  private val catalogueDao: CatalogueAndSyncDao? = null,
) {

  fun observeProfile(username: String): Flow<ProfileEntity?> =
    profileDao.observeProfileByUsername(username)

  fun observeProfileById(userId: String): Flow<ProfileEntity?> =
    profileDao.observeProfileById(userId)

  fun observeProfileByIdOrUsername(userId: String, username: String): Flow<ProfileEntity?> =
    profileDao.observeProfileByIdOrUsername(userId, username)

  fun observeRelationship(profileUserId: String): Flow<RelationshipEntity?> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val viewerId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      if (profileUserId.isBlank()) flowOf(null)
      else profileDao.observeRelationship(viewerId, profileUserId)
    }

  fun observeProfilePosts(username: String): Flow<List<PostEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      val accountId = meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID
      postDao.observeProfilePosts(accountId, username)
    }

  suspend fun getCatalogues(): Pair<List<CatalogItemDto>, List<CatalogItemDto>> {
    val cachedTechs = JsonCodec.decodeCatalog(catalogueDao?.getCatalogue("technologies")?.payloadJson)
    val cachedSpecs = JsonCodec.decodeCatalog(catalogueDao?.getCatalogue("specializations")?.payloadJson)

    val techs = if (cachedTechs.isNotEmpty()) {
      cachedTechs
    } else {
      when (val r = safeApiCall { api.listTechnologies(limit = 100) }) {
        is AppResult.Success -> {
          if (r.data.isNotEmpty()) {
            catalogueDao?.upsertCatalogue(CatalogueEntity("technologies", JsonCodec.encodeCatalog(r.data)))
          }
          r.data
        }
        is AppResult.Error -> emptyList()
      }
    }

    val specs = if (cachedSpecs.isNotEmpty()) {
      cachedSpecs
    } else {
      when (val r = safeApiCall { api.listSpecializations() }) {
        is AppResult.Success -> {
          if (r.data.isNotEmpty()) {
            catalogueDao?.upsertCatalogue(CatalogueEntity("specializations", JsonCodec.encodeCatalog(r.data)))
          }
          r.data
        }
        is AppResult.Error -> emptyList()
      }
    }

    return techs to specs
  }

  private fun resolveStackLabels(raw: List<String>, catalog: List<CatalogItemDto>): List<String> {
    if (raw.isEmpty()) return emptyList()
    val byId = catalog.associateBy { it.id.trim().lowercase() }
    val seen = LinkedHashSet<String>()
    val result = mutableListOf<String>()
    raw.forEach { entry ->
      val clean = entry.trim()
      if (clean.isNotBlank()) {
        val label = byId[clean.lowercase()]?.label?.takeIf { it.isNotBlank() } ?: clean
        if (seen.add(label.lowercase())) {
          result += label
        }
      }
    }
    return result
  }

  private suspend fun enrichProfileStack(
    dto: DeveloperProfileDto,
    isSelf: Boolean,
  ): DeveloperProfileDto {
    var mergedTechs = dto.technologies
    var mergedSpecs = dto.specializations
    var mergedExp = dto.experienceLevel

    if (isSelf && (mergedTechs.isEmpty() || mergedSpecs.isEmpty() || mergedExp.isNullOrBlank())) {
      val onboardingRes = safeApiCall { api.getOnboarding() }
      if (onboardingRes is AppResult.Success) {
        val answers = onboardingRes.data.answers
        if (mergedTechs.isEmpty()) {
          mergedTechs = (answers.technologyIds + answers.customTechnologies)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        }
        if (mergedSpecs.isEmpty()) {
          mergedSpecs = answers.specializationIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
        }
        if (mergedExp.isNullOrBlank()) {
          mergedExp = answers.experienceLevel?.takeIf { it.isNotBlank() }
        }
      }
    }

    val (techCatalog, specCatalog) = if (mergedTechs.isNotEmpty() || mergedSpecs.isNotEmpty()) {
      getCatalogues()
    } else {
      emptyList<CatalogItemDto>() to emptyList()
    }

    return dto.copy(
      technologies = resolveStackLabels(mergedTechs, techCatalog),
      specializations = resolveStackLabels(mergedSpecs, specCatalog),
      experienceLevel = mergedExp,
    )
  }

  suspend fun refreshMyProfile(): AppResult<ProfileEntity> {
    val viewerId = tokenStorage.getCurrentAccountId()
    val meta = tokenStorage.sessionMetadata.value
    val res = safeApiCall { api.getMyProfile() }
    return when (res) {
      is AppResult.Success -> {
        val baseDto = res.data.copy(
          id = res.data.id.ifBlank { viewerId },
          username = res.data.username.ifBlank { meta?.username.orEmpty() },
          displayName = res.data.displayName.ifBlank { meta?.displayName ?: res.data.username },
          avatarUrl = res.data.avatarUrl ?: meta?.avatarUrl,
          isSelf = true,
        )
        val dto = enrichProfileStack(baseDto, isSelf = true)
        val entity = dto.toEntity()
        profileDao.upsertProfile(entity)
        profileDao.upsertRelationship(dto.toRelationshipEntity(viewerId))
        tokenStorage.updateMetadata {
          it.copy(
            username = dto.username.ifBlank { it.username },
            displayName = dto.displayName.ifBlank { it.displayName },
            avatarUrl = dto.avatarUrl ?: it.avatarUrl,
          )
        }
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun refreshProfile(username: String): AppResult<ProfileEntity> {
    val viewerId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.getProfileByUsername(username) }
    return when (res) {
      is AppResult.Success -> {
        val isSelf = res.data.isSelf || (viewerId.isNotBlank() && res.data.id == viewerId)
        val enriched = enrichProfileStack(res.data, isSelf = isSelf)
        val entity = enriched.toEntity()
        profileDao.upsertProfile(entity)
        profileDao.upsertRelationship(enriched.toRelationshipEntity(viewerId))
        AppResult.Success(entity)
      }
      is AppResult.Error -> {
        if (res.httpStatus == 404) {
          val existing = profileDao.observeProfileByUsername(username)
          // Mark unavailable if missing/concealed
        }
        res
      }
    }
  }

  suspend fun refreshProfilePosts(username: String, cursor: String? = null): AppResult<String?> {
    val accountId = tokenStorage.getCurrentAccountId()
    val meta = tokenStorage.sessionMetadata.value
    val res = safeApiCall { api.getProfilePosts(username, cursor = cursor) }
    return when (res) {
      is AppResult.Success -> {
        if (cursor == null) {
          postDao.clearFeedMode(accountId, "profile")
        }
        val cachedProfile = profileDao.getProfileByUsername(username)
        val cachedMap = if (cachedProfile != null) {
          mapOf(cachedProfile.id to cachedProfile)
        } else {
          emptyMap()
        }
        val posts = res.data.items.mapIndexed { idx, p ->
          val base = p.toEntity(accountId, "profile", idx)
          val withCached = base.withAuthorFallback(
            meta = meta,
            cachedProfiles = cachedMap,
            assumeSelfIfAuthorIdMissing = meta?.username.equals(username, ignoreCase = true),
          )
          if (withCached.authorUsername.isBlank() && cachedProfile != null) {
            withCached.copy(
              authorId = withCached.authorId.ifBlank { cachedProfile.id },
              authorUsername = cachedProfile.username,
              authorDisplayName = withCached.authorDisplayName.ifBlank { cachedProfile.displayName },
              authorAvatarUrl = withCached.authorAvatarUrl ?: cachedProfile.avatarUrl,
            )
          } else if (withCached.authorUsername.isBlank()) {
            withCached.copy(
              authorUsername = username,
              authorDisplayName = withCached.authorDisplayName.ifBlank { username },
            )
          } else {
            withCached
          }
        }
        postDao.upsertPosts(posts)
        AppResult.Success(res.data.nextCursor)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun fetchProfileProjects(username: String, type: String = "created"): AppResult<List<ProjectEntity>> {
    val accountId = tokenStorage.getCurrentAccountId()
    return when (val res = safeApiCall { api.getProfileProjects(username, type = type) }) {
      is AppResult.Success -> AppResult.Success(res.data.items.map { it.toEntity(accountId) })
      is AppResult.Error -> res
    }
  }

  /**
   * Authoritative relationship toggle. Prevents duplicate pending follow requests and
   * automatically reconciles on 409 conflict by re-fetching the server profile.
   */
  suspend fun toggleFollow(profile: ProfileEntity, currentRel: RelationshipEntity?): AppResult<RelationshipStatus> {
    if (!tokenStorage.hasActiveSession()) {
      return AppResult.Error("AUTH_REQUIRED", "Sign in to follow developers.")
    }
    val viewerId = tokenStorage.getCurrentAccountId()
    val currentStatus = currentRel?.status ?: RelationshipStatus.NOT_FOLLOWING

    // Guard duplicate pending requests locally before hitting server
    if (currentStatus == RelationshipStatus.REQUEST_PENDING) {
      return AppResult.Success(RelationshipStatus.REQUEST_PENDING)
    }

    val shouldUnfollow = currentStatus == RelationshipStatus.FOLLOWING || currentStatus == RelationshipStatus.MUTUAL
    val res = safeApiCall {
      if (shouldUnfollow) api.unfollowUser(profile.id) else api.followUser(profile.id)
    }

    return when (res) {
      is AppResult.Success -> {
        val data = res.data
        val newStatus = when {
          data.followRequestPending || data.relationshipStatus.equals("pending", true) ||
            data.relationshipStatus.equals("REQUEST_PENDING", true) -> RelationshipStatus.REQUEST_PENDING
          data.following && (currentRel?.followedBy == true) -> RelationshipStatus.MUTUAL
          data.following -> RelationshipStatus.FOLLOWING
          currentRel?.followedBy == true -> RelationshipStatus.FOLLOWED_BY
          profile.privateAccount -> RelationshipStatus.PRIVATE_REQUIRES_APPROVAL
          else -> RelationshipStatus.NOT_FOLLOWING
        }
        val updatedRel = (currentRel ?: RelationshipEntity(viewerId, profile.id)).copy(
          following = data.following,
          followRequestPending = newStatus == RelationshipStatus.REQUEST_PENDING,
          statusName = newStatus.name,
        )
        profileDao.upsertRelationship(updatedRel)
        // Reconcile both sides: target follower count and viewer following count.
        refreshProfile(profile.username)
        refreshMyProfile()
        AppResult.Success(newStatus)
      }
      is AppResult.Error -> {
        if (res.httpStatus == 409) {
          // Conflict/duplicate: immediately reconcile authoritative relationship state from server
          refreshProfile(profile.username)
        }
        res
      }
    }
  }

  suspend fun blockUser(userId: String, username: String): AppResult<Unit> {
    val viewerId = tokenStorage.getCurrentAccountId()
    val res = safeApiCall { api.blockUser(userId) }
    return when (res) {
      is AppResult.Success -> {
        val existing = profileDao.getRelationship(viewerId, userId)
          ?: RelationshipEntity(viewerId, userId)
        profileDao.upsertRelationship(
          existing.copy(
            blockedByMe = true,
            following = false,
            followRequestPending = false,
            canMessage = false,
            statusName = RelationshipStatus.BLOCKED_BY_ME.name,
          ),
        )
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun unblockUser(userId: String, username: String): AppResult<Unit> {
    val res = safeApiCall { api.unblockUser(userId) }
    return when (res) {
      is AppResult.Success -> {
        refreshProfile(username)
        AppResult.Success(Unit)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun reportUser(userId: String, reason: String, details: String?): AppResult<Unit> =
    when (
      val res = safeApiCall {
        api.reportUser(userId, ReportRequestDto("user", userId, reason, details))
      }
    ) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun listFollowRequests(): AppResult<List<FollowRequestDto>> =
    when (val res = safeApiCall { api.listFollowRequests() }) {
      is AppResult.Success -> AppResult.Success(res.data.items)
      is AppResult.Error -> res
    }

  suspend fun acceptFollowRequest(requestId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.acceptFollowRequest(requestId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun declineFollowRequest(requestId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.declineFollowRequest(requestId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun updateProfile(
    displayName: String,
    bio: String?,
    location: String?,
    experienceLevel: String?,
    specializationIds: List<String>?,
    technologyIds: List<String>?,
    avatarUri: Uri?,
  ): AppResult<ProfileEntity> {
    var avatarAssetId: String? = null
    if (avatarUri != null) {
      when (val up = cloudinaryUploader.uploadImage(avatarUri, purpose = "avatar")) {
        is AppResult.Success -> avatarAssetId = up.data.assetId
        is AppResult.Error -> return up
      }
    }

    val (techCatalog, specCatalog) = if (technologyIds != null || specializationIds != null) {
      getCatalogues()
    } else {
      emptyList<CatalogItemDto>() to emptyList()
    }

    val cleanSpecs = specializationIds
      ?.map { it.trim() }
      ?.filter { it.isNotBlank() }
      ?.distinctBy { it.lowercase() }
    val resolvedSpecIds = cleanSpecs?.map { entry ->
      specCatalog.firstOrNull {
        it.id.equals(entry, ignoreCase = true) || it.label.equals(entry, ignoreCase = true)
      }?.id ?: entry
    }

    val cleanTechs = technologyIds
      ?.map { it.trim() }
      ?.filter { it.isNotBlank() }
      ?.distinctBy { it.lowercase() }
    val matchedTechIds = mutableListOf<String>()
    val customTechs = mutableListOf<String>()
    cleanTechs?.forEach { entry ->
      val match = techCatalog.firstOrNull {
        it.id.equals(entry, ignoreCase = true) || it.label.equals(entry, ignoreCase = true)
      }
      if (match != null) {
        matchedTechIds += match.id
      } else {
        customTechs += entry
      }
    }
    val patchTechIds = cleanTechs?.let { (matchedTechIds + customTechs).distinctBy { s -> s.lowercase() } }

    if (resolvedSpecIds != null) {
      safeApiCall { api.saveSpecializations(SpecializationsRequestDto(specializationIds = resolvedSpecIds)) }
    }
    if (cleanTechs != null) {
      safeApiCall {
        api.saveTechnologies(
          TechnologiesRequestDto(
            technologyIds = matchedTechIds.distinct(),
            customTechnologies = customTechs.distinct(),
          ),
        )
      }
    }

    val res = safeApiCall {
      api.updateMyProfile(
        ProfilePatchRequestDto(
          displayName = displayName.trim(),
          bio = bio?.trim(),
          avatarAssetId = avatarAssetId,
          location = location?.trim(),
          specializationIds = resolvedSpecIds,
          technologyIds = patchTechIds,
          experienceLevel = experienceLevel,
        ),
      )
    }

    return when (res) {
      is AppResult.Success -> {
        val patchedDto = res.data.copy(
          isSelf = true,
          technologies = res.data.technologies.ifEmpty { cleanTechs.orEmpty() },
          specializations = res.data.specializations.ifEmpty { cleanSpecs.orEmpty() },
          experienceLevel = res.data.experienceLevel ?: experienceLevel,
        )
        val enriched = enrichProfileStack(patchedDto, isSelf = true)
        val entity = enriched.toEntity()
        profileDao.upsertProfile(entity)
        tokenStorage.updateMetadata {
          it.copy(displayName = entity.displayName, avatarUrl = entity.avatarUrl ?: it.avatarUrl)
        }
        AppResult.Success(entity)
      }
      is AppResult.Error -> res
    }
  }

  suspend fun updatePrivacy(privacy: ProfilePrivacyDto): AppResult<ProfilePrivacyDto> =
    safeApiCall {
      api.updatePrivacy(
        PrivacyRequestDto(
          privateAccount = privacy.privateAccount,
          showOnlineStatus = privacy.showOnlineStatus,
          showProjects = privacy.showProjects,
          showMemberships = privacy.showMemberships,
          allowMessageRequests = privacy.allowMessageRequests,
        ),
      )
    }

  suspend fun updateLinks(links: ProfileLinksDto): AppResult<ProfileLinksDto> =
    safeApiCall {
      api.updateLinks(
        LinksRequestDto(
          githubUrl = links.githubUrl?.takeIf { it.isNotBlank() },
          linkedinUrl = links.linkedinUrl?.takeIf { it.isNotBlank() },
          portfolioUrl = links.portfolioUrl?.takeIf { it.isNotBlank() },
          otherLinks = links.otherLinks,
        ),
      )
    }
}
