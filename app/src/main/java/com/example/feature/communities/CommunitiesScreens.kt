package com.example.feature.communities

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.example.core.common.TimeUtils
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.database.CommunityEntity
import com.example.core.database.JsonCodec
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
import com.example.core.security.AuthSessionMetadata
import com.example.feature.home.EditPostDialog
import com.example.feature.home.HomeViewModel
import com.example.feature.home.PostCard
import com.example.feature.home.isPostOwner
import com.example.feature.home.sharePostExternally
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitiesScreen(
  viewModel: CommunitiesViewModel,
  isOnline: Boolean,
  bottomContentPadding: Dp,
  onOpenCommunity: (String) -> Unit,
  onCreateCommunity: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val communities by viewModel.communities.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  LaunchedEffect(Unit) {
    viewModel.ensureLoaded()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = "Communities",
      isScrolled = isScrolled,
      actions = {
        IconButton(
          onClick = onCreateCommunity,
          modifier = Modifier.testTag("create_community_action"),
        ) {
          Icon(LucideIcons.Plus, contentDescription = "Create Community", tint = colors.colorTextPrimary)
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    PullToRefreshBox(
      isRefreshing = state.refreshing,
      onRefresh = viewModel::refresh,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 8.dp,
          bottom = bottomContentPadding + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .widthIn(max = 640.dp)
          .align(Alignment.TopCenter)
          .fillMaxSize(),
      ) {
        item(key = "comm_search") {
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateQuery,
            placeholder = { Text("Search developer communities") },
            leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("communities_search_input"),
          )
        }

        item(key = "comm_filters") {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              "recommended" to "Recommended",
              "popular" to "Popular",
              "new" to "New",
              "joined" to "Joined",
            ).forEach { (key, label) ->
              DevSphereChip(
                label = label,
                selected = state.selectedSection == key,
                onClick = { viewModel.selectSection(key) },
                modifier = Modifier.testTag("community_filter_$key"),
              )
            }
          }
        }

        if (!state.errorMessage.isNullOrBlank()) {
          item {
            DevSphereInlineError(message = state.errorMessage!!, onRetry = viewModel::refresh)
          }
        }

        if (communities.isEmpty() && state.refreshing) {
          items(3) { DevSphereSkeletonCard() }
        } else if (communities.isEmpty()) {
          item {
            DevSphereEmptyState(
              icon = LucideIcons.Users,
              title = "No communities found",
              message = "Discover public developer groups or start a new community for your stack.",
              actionLabel = "Create Community",
              onAction = onCreateCommunity,
            )
          }
        } else {
          items(communities, key = { it.localKey }) { community ->
            CommunityCard(
              community = community,
              onClick = { onOpenCommunity(community.id) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CommunityCard(
  community: CommunityEntity,
  onClick: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  DevSphereCard(onClick = onClick, modifier = Modifier.testTag("community_card_${community.id}")) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!community.imageUrl.isNullOrBlank()) {
        AsyncImage(
          model = community.imageUrl,
          contentDescription = community.name,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(14.dp)),
        )
      } else {
        DevSphereAvatar(imageUrl = null, displayName = community.name, size = 52.dp)
      }
      Spacer(modifier = Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = community.name,
            style = MaterialTheme.typography.titleMedium,
            color = colors.colorTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (community.visibility != "public") {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = LucideIcons.Lock,
              contentDescription = community.visibility,
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = TimeUtils.formatMentions(community.description),
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "${TimeUtils.formatCompactNumber(community.memberCount)} members",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextTertiary,
          )
          if (community.membershipStatus in setOf("member", "moderator", "owner")) {
            DevSphereChip(label = "Joined", selected = true)
          } else if (community.membershipStatus == "pending") {
            DevSphereChip(label = "Requested", selected = false)
          }
        }
      }
    }
  }
}

@Composable
fun CommunityDetailScreen(
  viewModel: CommunityDetailViewModel,
  homeViewModel: HomeViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  dataSaver: Boolean,
  onBack: () -> Unit,
  onCreateCommunityPost: (String) -> Unit,
  onOpenPostDetail: (String) -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val community by viewModel.community.collectAsStateWithLifecycle()
  val posts by viewModel.posts.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  var editingPost by remember { mutableStateOf<com.example.core.database.PostEntity?>(null) }
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(
      title = community?.name ?: "Community",
      isScrolled = isScrolled,
      onBackClick = onBack,
      actions = {
        if (community?.visibility == "public") {
          IconButton(
            onClick = {
              val url = "https://devsphereio.netlify.app/communities/${community?.id}"
              val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Join ${community?.name} on DevSphere: $url")
              }
              context.startActivity(Intent.createChooser(intent, "Share community"))
            },
          ) {
            Icon(LucideIcons.Share2, contentDescription = "Share community", tint = colors.colorTextPrimary)
          }
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier
        .weight(1f)
        .widthIn(max = 640.dp)
        .align(Alignment.CenterHorizontally)
        .fillMaxWidth(),
    ) {
      if (!state.errorMessage.isNullOrBlank()) {
        item {
          DevSphereInlineError(message = state.errorMessage!!, onRetry = viewModel::refresh)
        }
      }

      community?.let { comm ->
        val isMember = comm.membershipStatus in setOf("member", "moderator", "owner")
        val isPending = comm.membershipStatus == "pending"

        item(key = "community_header") {
          DevSphereCard {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                DevSphereAvatar(imageUrl = comm.imageUrl, displayName = comm.name, size = 56.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(comm.name, style = MaterialTheme.typography.titleLarge, color = colors.colorTextPrimary)
                  Text(
                    text = "${comm.visibility.replaceFirstChar { it.uppercase() }} · ${TimeUtils.formatCompactNumber(comm.memberCount)} members",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.colorTextSecondary,
                  )
                }
              }
              Spacer(modifier = Modifier.height(10.dp))
              Text(TimeUtils.formatMentions(comm.description), style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
              Spacer(modifier = Modifier.height(14.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isMember) {
                  OutlinedButton(
                    onClick = { viewModel.toggleMembership(onRequireAuth, onShowMessage) },
                    enabled = !state.actionLoading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(44.dp).testTag("community_leave_button"),
                  ) {
                    Text(if (comm.membershipStatus == "owner") "Owner" else "Joined · Leave")
                  }
                  PrimaryActionButton(
                    text = "New Post",
                    onClick = { onCreateCommunityPost(comm.id) },
                    modifier = Modifier.weight(1f).testTag("community_new_post_button"),
                  )
                } else {
                  PrimaryActionButton(
                    text = when {
                      isPending -> "Requested"
                      comm.visibility == "private" -> "Request to Join"
                      else -> "Join Community"
                    },
                    enabled = !isPending && !state.actionLoading,
                    loading = state.actionLoading,
                    onClick = { viewModel.toggleMembership(onRequireAuth, onShowMessage) },
                    modifier = Modifier.fillMaxWidth().testTag("community_join_button"),
                  )
                }
              }
            }
          }
        }

        item(key = "community_tabs") {
          TabRow(
            selectedTabIndex = state.activeTab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = colors.colorAccent,
          ) {
            listOf("Posts", "About", "Members", "Rules").forEachIndexed { idx, label ->
              Tab(
                selected = state.activeTab == idx,
                onClick = { viewModel.selectTab(idx) },
                text = { Text(label) },
              )
            }
          }
        }

        when (state.activeTab) {
          0 -> {
            if (posts.isEmpty()) {
              item {
                DevSphereEmptyState(
                  icon = LucideIcons.Users,
                  title = "No posts yet",
                  message = if (isMember) "Start the conversation in ${comm.name}." else "Join to participate in community discussions.",
                )
              }
            } else {
              items(posts, key = { it.localKey }) { post ->
                val isOwner = isPostOwner(post, sessionMetadata?.accountId, sessionMetadata?.username)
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
                  onShareExternal = { sharePostExternally(context, post) },
                  onEditPost = if (isOwner) {
                    { editingPost = post }
                  } else {
                    null
                  },
                  onDeletePost = if (isOwner) {
                    { homeViewModel.deletePost(post.id, onShowMessage) }
                  } else {
                    null
                  },
                  onReportPost = { onShowMessage("Report submitted for moderation review.") },
                )
              }
            }
          }

          1 -> {
            item {
              DevSphereCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("About ${comm.name}", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                  Text(comm.description, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextSecondary)
                  Text(
                    "Category: ${comm.categoryLabel ?: comm.categoryId}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.colorAccent,
                  )
                }
              }
            }
          }

          2 -> {
            items(state.members, key = { it.userId }) { member ->
              DevSphereCard(onClick = { onOpenProfile(member.username) }) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  DevSphereAvatar(imageUrl = member.avatarUrl, displayName = member.displayName, size = 40.dp)
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(member.displayName, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                    Text("@${member.username}", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                  }
                  DevSphereChip(label = member.role.replaceFirstChar { it.uppercase() }, selected = member.role != "member")
                }
              }
            }
          }

          3 -> {
            val rules = JsonCodec.decodeStrings(comm.rulesJson)
            item {
              DevSphereCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text("Community Guidelines", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                  if (rules.isEmpty()) {
                    Text("Follow the DevSphere Code of Conduct.", style = MaterialTheme.typography.bodyMedium, color = colors.colorTextSecondary)
                  } else {
                    rules.forEachIndexed { index, rule ->
                      Text("${index + 1}. $rule", style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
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

  editingPost?.let { target ->
    EditPostDialog(
      post = target,
      onDismiss = { editingPost = null },
      onSave = { updatedText ->
        editingPost = null
        homeViewModel.updatePost(target.id, updatedText, onShowMessage)
      },
    )
  }
}
