package com.example.feature.profiles

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.common.TimeUtils
import com.example.core.database.JsonCodec
import com.example.core.database.PostEntity
import com.example.core.database.RelationshipStatus
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.network.ProfilePrivacyDto
import com.example.core.security.AuthSessionMetadata
import com.example.feature.home.EditPostDialog
import com.example.feature.home.HomeViewModel
import com.example.feature.home.PostCard
import com.example.feature.home.sharePostExternally
import com.example.feature.projects.ProjectCard
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
  viewModel: ProfileViewModel,
  homeViewModel: HomeViewModel,
  isSelfTab: Boolean,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  dataSaver: Boolean,
  bottomContentPadding: Dp,
  onBack: (() -> Unit)? = null,
  onOpenSettings: () -> Unit,
  onOpenEditProfile: () -> Unit,
  onOpenFollowRequests: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenSupport: () -> Unit,
  onOpenMyApplications: () -> Unit,
  onOpenPostDetail: (String) -> Unit,
  onOpenProjectDetail: (String) -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenChat: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val profile by viewModel.profile.collectAsStateWithLifecycle()
  val relationship by viewModel.relationship.collectAsStateWithLifecycle()
  val posts by viewModel.posts.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }
  var moreMenuOpen by remember { mutableStateOf(false) }
  var editingPost by remember { mutableStateOf<PostEntity?>(null) }

  editingPost?.let { target ->
    EditPostDialog(
      post = target,
      onDismiss = { editingPost = null },
      onSave = { newText ->
        editingPost = null
        homeViewModel.updatePost(target.id, newText, onShowMessage)
      },
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = profile?.let { "@${it.username}" } ?: "Profile",
      isScrolled = isScrolled,
      onBackClick = onBack,
      actions = {
        if (isSelfTab) {
          if (sessionMetadata != null) {
            IconButton(
              onClick = onOpenFollowRequests,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_follow_requests_btn"),
            ) {
              Icon(LucideIcons.UserPlus, contentDescription = "Follow requests", tint = colors.colorTextPrimary)
            }
          }
          IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_settings_btn"),
          ) {
            Icon(LucideIcons.Settings, contentDescription = "Settings", tint = colors.colorTextPrimary)
          }
        } else if (profile != null && relationship?.status != RelationshipStatus.SELF) {
          Box {
            IconButton(onClick = { moreMenuOpen = true }, modifier = Modifier.minimumInteractiveComponentSize()) {
              Icon(LucideIcons.MoreVertical, contentDescription = "Profile options", tint = colors.colorTextPrimary)
            }
            DropdownMenu(
              expanded = moreMenuOpen,
              onDismissRequest = { moreMenuOpen = false },
              modifier = Modifier.background(colors.colorSurfaceElevated),
            ) {
              DropdownMenuItem(
                text = {
                  val blocked = relationship?.status == RelationshipStatus.BLOCKED_BY_ME
                  Text(if (blocked) "Unblock user" else "Block user", color = colors.colorError)
                },
                onClick = {
                  moreMenuOpen = false
                  viewModel.blockOrUnblock(onShowMessage)
                },
              )
              DropdownMenuItem(
                text = { Text("Report user", color = colors.colorError) },
                onClick = {
                  moreMenuOpen = false
                  viewModel.reportUser("abuse_or_spam", onShowMessage)
                },
              )
            }
          }
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    if (isSelfTab && sessionMetadata == null) {
      DevSphereEmptyState(
        icon = LucideIcons.Lock,
        title = "Developer Identity",
        message = "Sign in to build your developer profile, manage projects, and follow contributors.",
        actionLabel = "Sign In",
        onAction = onRequireAuth,
      )
      return
    }

    PullToRefreshBox(
      isRefreshing = state.loading,
      onRefresh = viewModel::refresh,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      val prof = profile
      if (prof == null && state.loading) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          items(3) { DevSphereSkeletonCard() }
        }
      } else if (prof == null || prof.unavailable || relationship?.status == RelationshipStatus.BLOCKED_BY_THEM) {
        DevSphereEmptyState(
          icon = LucideIcons.Ban,
          title = "Profile Unavailable",
          message = state.errorMessage ?: "This developer profile cannot be viewed.",
          actionLabel = "Retry",
          onAction = viewModel::refresh,
        )
      } else {
        val relStatus = if (isSelfTab || prof.id == sessionMetadata?.accountId) {
          RelationshipStatus.SELF
        } else {
          relationship?.status ?: RelationshipStatus.NOT_FOLLOWING
        }
        val techs = remember(prof.technologiesJson) { JsonCodec.decodeStrings(prof.technologiesJson) }
        val specs = remember(prof.specializationsJson) { JsonCodec.decodeStrings(prof.specializationsJson) }
        val links = remember(prof.linksJson) { JsonCodec.decodeLinks(prof.linksJson) }

        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding + 20.dp,
          ),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    DevSphereAvatar(prof.avatarUrl, prof.displayName, size = 68.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                          text = prof.displayName,
                          style = MaterialTheme.typography.titleLarge,
                          color = colors.colorTextPrimary,
                        )
                        if (prof.verified) {
                          Spacer(modifier = Modifier.width(4.dp))
                          Icon(
                            imageVector = LucideIcons.BadgeCheck,
                            contentDescription = "Verified",
                            tint = colors.colorAccent,
                            modifier = Modifier.size(18.dp),
                          )
                        }
                      }
                      Text(
                        text = "@${prof.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.colorTextSecondary,
                      )
                      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        prof.roleBadge?.takeIf { it.isNotBlank() }?.let { DevSphereChip(label = it, selected = true) }
                        prof.experienceLevel?.takeIf { it.isNotBlank() }?.let { DevSphereChip(label = it) }
                        if (prof.supporterBadge) DevSphereChip(label = "Supporter", selected = true)
                        if (prof.privateAccount) DevSphereChip(label = "Private")
                      }
                    }
                  }

                  prof.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(TimeUtils.formatMentions(bio), style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
                  }

                  prof.publicLocation?.takeIf { it.isNotBlank() }?.let { loc ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(
                        imageVector = LucideIcons.Compass,
                        contentDescription = "Location",
                        tint = colors.colorTextSecondary,
                        modifier = Modifier.size(14.dp),
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(loc, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                    }
                  }

                  val effectiveProjectsCount = maxOf(prof.projectsCount, state.createdProjects.size)
                  val effectivePostsCount = maxOf(prof.postsCount, posts.size)

                  Spacer(modifier = Modifier.height(12.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    ProfileStat("Followers", prof.followersCount)
                    ProfileStat("Following", prof.followingCount)
                    ProfileStat("Projects", effectiveProjectsCount)
                    ProfileStat("Posts", effectivePostsCount)
                  }

                  Spacer(modifier = Modifier.height(14.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    when (relStatus) {
                      RelationshipStatus.SELF -> {
                        PrimaryActionButton(
                          text = "Edit Profile",
                          onClick = onOpenEditProfile,
                          modifier = Modifier.weight(1f).testTag("profile_edit_btn"),
                        )
                        OutlinedButton(
                          onClick = onOpenSupport,
                          shape = RoundedCornerShape(14.dp),
                          modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_support_btn"),
                        ) {
                          Icon(LucideIcons.Heart, contentDescription = null, modifier = Modifier.size(16.dp))
                          Spacer(modifier = Modifier.width(6.dp))
                          Text("Support")
                        }
                      }
                      RelationshipStatus.BLOCKED_BY_ME -> {
                        OutlinedButton(
                          onClick = { viewModel.blockOrUnblock(onShowMessage) },
                          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("profile_unblock_btn"),
                        ) {
                          Text("Blocked · Unblock", color = colors.colorError)
                        }
                      }
                      RelationshipStatus.REQUEST_PENDING -> {
                        OutlinedButton(
                          onClick = {},
                          enabled = false,
                          shape = RoundedCornerShape(14.dp),
                          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("profile_requested_btn"),
                        ) {
                          Text("Requested")
                        }
                      }
                      RelationshipStatus.FOLLOWING, RelationshipStatus.MUTUAL -> {
                        OutlinedButton(
                          onClick = { viewModel.onFollowAction(onRequireAuth, onShowMessage) },
                          enabled = !state.actionLoading,
                          shape = RoundedCornerShape(14.dp),
                          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("profile_following_btn"),
                        ) {
                          Text(if (relStatus == RelationshipStatus.MUTUAL) "Mutual · Following" else "Following")
                        }
                      }
                      RelationshipStatus.FOLLOWED_BY -> {
                        PrimaryActionButton(
                          text = "Follow Back",
                          loading = state.actionLoading,
                          onClick = { viewModel.onFollowAction(onRequireAuth, onShowMessage) },
                          modifier = Modifier.weight(1f).testTag("profile_follow_back_btn"),
                        )
                      }
                      RelationshipStatus.PRIVATE_REQUIRES_APPROVAL, RelationshipStatus.NOT_FOLLOWING -> {
                        PrimaryActionButton(
                          text = if (prof.privateAccount) "Request to Follow" else "Follow",
                          loading = state.actionLoading,
                          onClick = { viewModel.onFollowAction(onRequireAuth, onShowMessage) },
                          modifier = Modifier.weight(1f).testTag("profile_follow_btn"),
                        )
                      }
                      else -> {}
                    }

                    if (relStatus != RelationshipStatus.SELF && relStatus != RelationshipStatus.BLOCKED_BY_ME && relationship?.canMessage != false) {
                      OutlinedButton(
                        onClick = { viewModel.messageUser(onRequireAuth, onOpenChat, onShowMessage) },
                        enabled = !state.actionLoading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_message_btn"),
                      ) {
                        Text("Message")
                      }
                    }
                  }

                  if (relStatus == RelationshipStatus.SELF) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      OutlinedButton(
                        onClick = onOpenBookmarks,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                      ) {
                        Icon(LucideIcons.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Bookmarks")
                      }
                      OutlinedButton(
                        onClick = onOpenMyApplications,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                      ) {
                        Icon(LucideIcons.Rocket, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Applications")
                      }
                    }
                  }
                }
              }
            }
          }

          if (prof.privateAccount && relStatus != RelationshipStatus.SELF &&
            relStatus != RelationshipStatus.FOLLOWING && relStatus != RelationshipStatus.MUTUAL
          ) {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.Lock,
                title = "Private Developer Profile",
                message = "Send a follow request to view @${prof.username}'s posts and collaborative projects.",
              )
            }
          } else {
            item {
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TabRow(
                  selectedTabIndex = state.selectedTab,
                  containerColor = androidx.compose.ui.graphics.Color.Transparent,
                  contentColor = colors.colorAccent,
                  modifier = Modifier.widthIn(max = 680.dp).clip(RoundedCornerShape(14.dp)),
                ) {
                  Tab(selected = state.selectedTab == 0, onClick = { viewModel.selectTab(0) }, text = { Text("Posts") })
                  Tab(selected = state.selectedTab == 1, onClick = { viewModel.selectTab(1) }, text = { Text("Projects") })
                  Tab(selected = state.selectedTab == 2, onClick = { viewModel.selectTab(2) }, text = { Text("Stack") })
                }
              }
            }

            when (state.selectedTab) {
              0 -> {
                if (posts.isEmpty()) {
                  item {
                    DevSphereEmptyState(
                      icon = LucideIcons.Code2,
                      title = "No posts yet",
                      message = "Published technical notes and updates appear here.",
                    )
                  }
                } else {
                  items(posts, key = { it.localKey }) { post ->
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                      PostCard(
                        post = post,
                        currentUserId = sessionMetadata?.accountId,
                        currentUsername = sessionMetadata?.username,
                        dataSaver = dataSaver,
                        onPostClick = { onOpenPostDetail(post.id) },
                        onAuthorClick = onOpenProfile,
                        onHashtagClick = {},
                        onImageClick = onOpenImageViewer,
                        onLikeClick = { homeViewModel.toggleLike(post, onRequireAuth, onShowMessage) },
                        onCommentClick = { onOpenPostDetail(post.id) },
                        onRepostClick = { homeViewModel.toggleRepost(post, onRequireAuth, onShowMessage) },
                        onBookmarkClick = { homeViewModel.toggleBookmark(post, onRequireAuth, onShowMessage) },
                        onReactionClick = { emoji -> homeViewModel.togglePostReaction(post, emoji, onRequireAuth, onShowMessage) },
                        onEditPost = { editingPost = post },
                        onDeletePost = { homeViewModel.deletePost(post.id, onShowMessage) },
                        onReportPost = { onShowMessage("Report submitted for moderation review.") },
                        onShareExternal = { sharePostExternally(context, post) },
                        modifier = Modifier.widthIn(max = 680.dp),
                      )
                    }
                  }
                }
              }
              1 -> {
                if (state.createdProjects.isEmpty()) {
                  item {
                    DevSphereEmptyState(
                      icon = LucideIcons.Rocket,
                      title = "No public projects yet",
                      message = "Created and collaborated software projects appear here.",
                    )
                  }
                } else {
                  items(state.createdProjects, key = { it.localKey }) { project ->
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                      ProjectCard(
                        project = project,
                        onClick = { onOpenProjectDetail(project.id) },
                        modifier = Modifier.widthIn(max = 680.dp),
                      )
                    }
                  }
                }
              }
              else -> {
                val hasLinks = links != null && (
                  !links.githubUrl.isNullOrBlank() ||
                    !links.portfolioUrl.isNullOrBlank() ||
                    !links.linkedinUrl.isNullOrBlank()
                  )
                val hasStackInfo = specs.isNotEmpty() || techs.isNotEmpty() || hasLinks ||
                  !prof.experienceLevel.isNullOrBlank() || !prof.publicLocation.isNullOrBlank()
                if (!hasStackInfo) {
                  item {
                    DevSphereEmptyState(
                      icon = LucideIcons.Code2,
                      title = "No stack details yet",
                      message = if (relStatus == RelationshipStatus.SELF) {
                        "Add your technologies, specializations, and links from Edit Profile."
                      } else {
                        "@${prof.username} has not added stack details or developer links yet."
                      },
                      actionLabel = if (relStatus == RelationshipStatus.SELF) "Edit Profile" else null,
                      onAction = if (relStatus == RelationshipStatus.SELF) onOpenEditProfile else null,
                    )
                  }
                } else {
                  item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                      DevSphereCard(modifier = Modifier.widthIn(max = 680.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                          if (techs.isNotEmpty()) {
                            Text("Technologies", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                            FlowRow(
                              horizontalArrangement = Arrangement.spacedBy(6.dp),
                              verticalArrangement = Arrangement.spacedBy(6.dp),
                              modifier = Modifier.testTag("profile_stack_technologies"),
                            ) {
                              techs.forEach { DevSphereChip(label = it, selected = true) }
                            }
                          } else if (relStatus == RelationshipStatus.SELF) {
                            Text("Technologies", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                            OutlinedButton(
                              onClick = onOpenEditProfile,
                              shape = RoundedCornerShape(12.dp),
                              modifier = Modifier.minimumInteractiveComponentSize().testTag("profile_add_tech_btn"),
                            ) {
                              Icon(LucideIcons.Code2, contentDescription = null, modifier = Modifier.size(16.dp))
                              Spacer(modifier = Modifier.width(6.dp))
                              Text("Add Stack Technologies")
                            }
                          }
                          if (specs.isNotEmpty()) {
                            Text("Specializations", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                              specs.forEach { DevSphereChip(label = it) }
                            }
                          }
                          if (!prof.experienceLevel.isNullOrBlank() || !prof.publicLocation.isNullOrBlank()) {
                            Text("Overview", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                              prof.experienceLevel?.takeIf { it.isNotBlank() }?.let { DevSphereChip(label = "Level: $it") }
                              prof.publicLocation?.takeIf { it.isNotBlank() }?.let { DevSphereChip(label = it) }
                            }
                          }
                          links?.let { l ->
                            if (!l.githubUrl.isNullOrBlank() || !l.portfolioUrl.isNullOrBlank() || !l.linkedinUrl.isNullOrBlank()) {
                              Text("Developer Links", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                              l.githubUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                LinkRow("GitHub", url) { runCatching { uriHandler.openUri(url) } }
                              }
                              l.portfolioUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                LinkRow("Portfolio", url) { runCatching { uriHandler.openUri(url) } }
                              }
                              l.linkedinUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                LinkRow("LinkedIn", url) { runCatching { uriHandler.openUri(url) } }
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileStat(label: String, count: Int) {
  val colors = DevSphereTheme.colors
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(TimeUtils.formatCompactNumber(count), style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
    Text(label, style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
  }
}

@Composable
private fun LinkRow(label: String, url: String, onClick: () -> Unit) {
  val colors = DevSphereTheme.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(LucideIcons.Link, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.width(8.dp))
    Text("$label · $url", style = MaterialTheme.typography.bodySmall, color = colors.colorAccent)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
  profileRepository: ProfileRepository,
  editViewModel: EditProfileViewModel,
  sessionMetadata: AuthSessionMetadata?,
  onBack: () -> Unit,
  onSaved: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val existingProfile by remember(sessionMetadata?.accountId, sessionMetadata?.username) {
    val uid = sessionMetadata?.accountId.orEmpty()
    if (uid.isNotBlank()) profileRepository.observeProfileById(uid)
    else profileRepository.observeProfile(sessionMetadata?.username.orEmpty())
  }.collectAsStateWithLifecycle(initialValue = null)
  val saving by editViewModel.saving.collectAsStateWithLifecycle()
  val catalogTechs by editViewModel.techSuggestions.collectAsStateWithLifecycle()
  val catalogSpecs by editViewModel.specSuggestions.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  LaunchedEffect(Unit) {
    profileRepository.refreshMyProfile()
  }

  val existingLinks = remember(existingProfile?.linksJson) { JsonCodec.decodeLinks(existingProfile?.linksJson) }
  val existingPrivacy = remember(existingProfile?.privacyJson) { JsonCodec.decodePrivacy(existingProfile?.privacyJson) }
  val existingTechs = remember(existingProfile?.technologiesJson) { JsonCodec.decodeStrings(existingProfile?.technologiesJson) }
  val existingSpecs = remember(existingProfile?.specializationsJson) { JsonCodec.decodeStrings(existingProfile?.specializationsJson) }

  var displayName by remember(existingProfile) { mutableStateOf(existingProfile?.displayName ?: sessionMetadata?.displayName.orEmpty()) }
  var bio by remember(existingProfile) { mutableStateOf(existingProfile?.bio.orEmpty()) }
  var location by remember(existingProfile) { mutableStateOf(existingProfile?.publicLocation.orEmpty()) }
  var experienceLevel by remember(existingProfile) { mutableStateOf(existingProfile?.experienceLevel) }
  var technologiesText by remember(existingTechs) { mutableStateOf(existingTechs.joinToString(", ")) }
  var specializationsText by remember(existingSpecs) { mutableStateOf(existingSpecs.joinToString(", ")) }
  var githubUrl by remember(existingLinks) { mutableStateOf(existingLinks?.githubUrl.orEmpty()) }
  var linkedinUrl by remember(existingLinks) { mutableStateOf(existingLinks?.linkedinUrl.orEmpty()) }
  var portfolioUrl by remember(existingLinks) { mutableStateOf(existingLinks?.portfolioUrl.orEmpty()) }
  var privateAccount by remember(existingPrivacy, existingProfile) {
    mutableStateOf(existingPrivacy?.privateAccount ?: existingProfile?.privateAccount ?: false)
  }
  var showOnlineStatus by remember(existingPrivacy) { mutableStateOf(existingPrivacy?.showOnlineStatus ?: true) }
  var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) selectedAvatarUri = uri
  }

  val parsedTechs = remember(technologiesText) {
    technologiesText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
  }
  val parsedSpecs = remember(specializationsText) {
    specializationsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
  }
  val techChipChoices = remember(catalogTechs) {
    (catalogTechs.ifEmpty {
      listOf("Kotlin", "Jetpack Compose", "TypeScript", "Node.js", "Python", "React", "Firebase", "PostgreSQL", "Docker")
    }).take(14)
  }
  val specChipChoices = remember(catalogSpecs) {
    (catalogSpecs.ifEmpty {
      listOf("Mobile", "Frontend", "Backend", "Full-Stack", "AI / ML", "DevOps")
    }).take(10)
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(title = "Edit Profile", onBackClick = onBack)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (selectedAvatarUri != null) {
            AsyncImage(
              model = selectedAvatarUri,
              contentDescription = "Selected avatar",
              contentScale = ContentScale.Crop,
              modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(32.dp)),
            )
          } else {
            DevSphereAvatar(existingProfile?.avatarUrl ?: sessionMetadata?.avatarUrl, displayName, size = 64.dp)
          }
          Spacer(modifier = Modifier.width(12.dp))
          OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_profile_photo_btn"),
          ) {
            Icon(LucideIcons.ImagePlus, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Change Avatar")
          }
        }

        OutlinedTextField(
          value = displayName,
          onValueChange = { displayName = it },
          label = { Text("Display Name") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input"),
        )
        OutlinedTextField(
          value = bio,
          onValueChange = { bio = it },
          label = { Text("Developer Bio") },
          minLines = 3,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().testTag("edit_profile_bio_input"),
        )
        OutlinedTextField(
          value = location,
          onValueChange = { location = it },
          label = { Text("City / Region") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Technologies (Stack)", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            OutlinedTextField(
              value = technologiesText,
              onValueChange = { technologiesText = it },
              label = { Text("Technologies (comma separated)") },
              placeholder = { Text("Kotlin, Jetpack Compose, TypeScript, Docker") },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("edit_profile_technologies_input"),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              techChipChoices.forEach { tech ->
                val isSelected = parsedTechs.any { it.equals(tech, ignoreCase = true) }
                DevSphereChip(
                  label = tech,
                  selected = isSelected,
                  onClick = {
                    val updated = if (isSelected) {
                      parsedTechs.filterNot { it.equals(tech, ignoreCase = true) }
                    } else {
                      parsedTechs + tech
                    }
                    technologiesText = updated.joinToString(", ")
                  },
                )
              }
            }

            HorizontalDivider(color = colors.colorDivider)
            Text("Specializations", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            OutlinedTextField(
              value = specializationsText,
              onValueChange = { specializationsText = it },
              label = { Text("Specializations (comma separated)") },
              placeholder = { Text("Mobile, Backend, AI / ML") },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("edit_profile_specializations_input"),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              specChipChoices.forEach { spec ->
                val isSelected = parsedSpecs.any { it.equals(spec, ignoreCase = true) }
                DevSphereChip(
                  label = spec,
                  selected = isSelected,
                  onClick = {
                    val updated = if (isSelected) {
                      parsedSpecs.filterNot { it.equals(spec, ignoreCase = true) }
                    } else {
                      parsedSpecs + spec
                    }
                    specializationsText = updated.joinToString(", ")
                  },
                )
              }
            }

            HorizontalDivider(color = colors.colorDivider)
            Text("Experience Level", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf("Junior", "Mid-Level", "Senior", "Lead", "Principal").forEach { lvl ->
                val selected = experienceLevel.equals(lvl, ignoreCase = true)
                DevSphereChip(
                  label = lvl,
                  selected = selected,
                  onClick = { experienceLevel = if (selected) null else lvl },
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = githubUrl,
          onValueChange = { githubUrl = it },
          label = { Text("GitHub URL") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = linkedinUrl,
          onValueChange = { linkedinUrl = it },
          label = { Text("LinkedIn URL") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = portfolioUrl,
          onValueChange = { portfolioUrl = it },
          label = { Text("Portfolio URL") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )

        DevSphereCard {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Private Account", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Text("Approve followers before sharing posts", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
              }
              Switch(checked = privateAccount, onCheckedChange = { privateAccount = it })
            }
            HorizontalDivider(color = colors.colorDivider)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Show Online Status", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Text("Display active indicator in direct messages", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
              }
              Switch(checked = showOnlineStatus, onCheckedChange = { showOnlineStatus = it })
            }
          }
        }

        PrimaryActionButton(
          text = "Save Changes",
          loading = saving,
          enabled = displayName.isNotBlank(),
          onClick = {
            editViewModel.saveProfile(
              displayName = displayName,
              bio = bio,
              location = location,
              experienceLevel = experienceLevel,
              technologies = parsedTechs,
              specializations = parsedSpecs,
              githubUrl = githubUrl,
              linkedinUrl = linkedinUrl,
              portfolioUrl = portfolioUrl,
              privacy = (existingPrivacy ?: ProfilePrivacyDto()).copy(
                privateAccount = privateAccount,
                showOnlineStatus = showOnlineStatus,
              ),
              avatarUri = selectedAvatarUri,
              onSaved = {
                onShowMessage("Profile updated")
                onSaved()
              },
              onError = onShowMessage,
            )
          },
          modifier = Modifier.fillMaxWidth().testTag("edit_profile_save_btn"),
        )
      }
    }
  }
}

@Composable
fun FollowRequestsScreen(
  viewModel: FollowRequestsViewModel,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val loading by viewModel.loading.collectAsStateWithLifecycle()
  val requests by viewModel.requests.collectAsStateWithLifecycle()
  val error by viewModel.error.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "Follow Requests", onBackClick = onBack)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      error?.let { msg ->
        item { DevSphereInlineError(message = msg, onRetry = viewModel::refresh) }
      }
      if (loading && requests.isEmpty()) {
        items(3) { DevSphereSkeletonCard() }
      } else if (requests.isEmpty()) {
        item {
          DevSphereEmptyState(
            icon = LucideIcons.UserPlus,
            title = "No pending follow requests",
            message = "Requests to follow your private developer account appear here.",
          )
        }
      } else {
        items(requests, key = { it.id }) { req ->
          DevSphereCard(onClick = { onOpenProfile(req.username) }) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              DevSphereAvatar(req.avatarUrl, req.displayName.ifBlank { req.username }, size = 42.dp)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(req.displayName.ifBlank { req.username }, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                Text("@${req.username}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
              }
              PrimaryActionButton(
                text = "Accept",
                onClick = { viewModel.accept(req.id, onShowMessage) },
                modifier = Modifier.testTag("accept_follow_req_${req.id}"),
              )
              Spacer(modifier = Modifier.width(6.dp))
              OutlinedButton(
                onClick = { viewModel.decline(req.id, onShowMessage) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("decline_follow_req_${req.id}"),
              ) {
                Text("Decline")
              }
            }
          }
        }
      }
    }
  }
}
