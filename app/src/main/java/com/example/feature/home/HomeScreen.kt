package com.example.feature.home

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  viewModel: HomeViewModel,
  sessionMetadata: AuthSessionMetadata?,
  unreadNotifications: Int,
  isOnline: Boolean,
  dataSaver: Boolean,
  bottomContentPadding: androidx.compose.ui.unit.Dp,
  listState: LazyListState = rememberLazyListState(),
  onOpenSearch: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenAssistant: () -> Unit,
  onOpenProjects: () -> Unit,
  onOpenCodeIde: () -> Unit = {},
  onOpenCreatePost: () -> Unit,
  onOpenPostDetail: (String) -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val posts by viewModel.posts.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  var editingPost by remember { androidx.compose.runtime.mutableStateOf<com.example.core.database.PostEntity?>(null) }

  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10 }
  }

  val shouldLoadMore by remember {
    derivedStateOf {
      val layoutInfo = listState.layoutInfo
      val total = layoutInfo.totalItemsCount
      val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      total > 4 && lastVisible >= total - 3
    }
  }

  LaunchedEffect(sessionMetadata?.accountId) {
    viewModel.ensureLoadedForSession(sessionMetadata != null)
  }

  LaunchedEffect(shouldLoadMore, state.nextCursor) {
    if (shouldLoadMore && state.nextCursor != null) {
      viewModel.loadMore()
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      DevSphereTopBar(
        title = "DevSphere",
        isScrolled = isScrolled,
        leadingContent = {
          Image(
            painter = painterResource(id = R.drawable.ic_devsphere_foreground_1796345110772),
            contentDescription = "DevSphere app icon",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .padding(end = 6.dp)
              .size(30.dp)
              .clip(RoundedCornerShape(9.dp))
              .testTag("home_app_icon"),
          )
        },
        actions = {
          IconButton(
            onClick = onOpenCodeIde,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("home_code_ide_button"),
          ) {
            Icon(
              imageVector = LucideIcons.Terminal,
              contentDescription = "Code IDE",
              tint = colors.colorTextPrimary,
            )
          }
          IconButton(
            onClick = onOpenProjects,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("home_projects_button"),
          ) {
            Icon(
              imageVector = LucideIcons.Rocket,
              contentDescription = "Discover Projects",
              tint = colors.colorTextPrimary,
            )
          }
          IconButton(
            onClick = onOpenSearch,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("home_search_button"),
          ) {
            Icon(
              imageVector = LucideIcons.Search,
              contentDescription = "Search",
              tint = colors.colorTextPrimary,
            )
          }
          IconButton(
            onClick = {
              if (sessionMetadata != null) onOpenNotifications() else onRequireAuth()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("home_notifications_button"),
          ) {
            BadgedBox(
              badge = {
                if (unreadNotifications > 0) {
                  Badge(containerColor = colors.colorAccent, contentColor = colors.colorAccentOn) {
                    Text(if (unreadNotifications > 99) "99+" else unreadNotifications.toString())
                  }
                }
              },
            ) {
              Icon(
                imageVector = LucideIcons.Bell,
                contentDescription = "Notifications",
                tint = colors.colorTextPrimary,
              )
            }
          }
          IconButton(
            onClick = {
              if (sessionMetadata != null) onOpenAssistant() else onRequireAuth()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("home_assistant_button"),
          ) {
            Icon(
              imageVector = LucideIcons.Sparkles,
              contentDescription = "DevSphere AI",
              tint = colors.colorAccent,
            )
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
          if (sessionMetadata != null) {
            item(key = "home_composer_prompt") {
              DevSphereCard(
                onClick = onOpenCreatePost,
                modifier = Modifier.testTag("home_composer_card"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  DevSphereAvatar(
                    imageUrl = sessionMetadata.avatarUrl,
                    displayName = sessionMetadata.displayName,
                    size = 38.dp,
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Text(
                    text = "What are you building today?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.colorTextSecondary,
                    modifier = Modifier.weight(1f),
                  )
                  Box(
                    modifier = Modifier
                      .size(34.dp)
                      .clip(CircleShape)
                      .background(colors.colorAccentContainer),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = LucideIcons.Pencil,
                      contentDescription = "Write post",
                      tint = colors.colorAccent,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }

          item(key = "feed_filter_row") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DevSphereChip(
                label = "For You",
                selected = state.feedMode == "personalized",
                onClick = {
                  if (sessionMetadata == null) onRequireAuth() else viewModel.selectFeedMode("personalized")
                },
                modifier = Modifier.testTag("feed_tab_for_you"),
              )
              DevSphereChip(
                label = "Following",
                selected = state.feedMode == "following",
                onClick = {
                  if (sessionMetadata == null) onRequireAuth() else viewModel.selectFeedMode("following")
                },
                modifier = Modifier.testTag("feed_tab_following"),
              )
              DevSphereChip(
                label = "Latest",
                selected = state.feedMode == "latest",
                onClick = { viewModel.selectFeedMode("latest") },
                modifier = Modifier.testTag("feed_tab_latest"),
              )
              DevSphereChip(
                label = "Projects",
                selected = false,
                onClick = onOpenProjects,
                modifier = Modifier.testTag("feed_projects_chip"),
              )
              DevSphereChip(
                label = "Code IDE",
                selected = false,
                onClick = onOpenCodeIde,
                modifier = Modifier.testTag("feed_code_ide_chip"),
              )
            }
          }

          item(key = "topic_chips_row") {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              viewModel.topicChips.forEach { topic ->
                DevSphereChip(
                  label = "#$topic",
                  selected = state.selectedTopic == topic,
                  onClick = { viewModel.selectTopic(topic) },
                )
              }
            }
          }

          if (!state.errorMessage.isNullOrBlank()) {
            item(key = "feed_error_banner") {
              DevSphereInlineError(
                message = state.errorMessage!!,
                onRetry = viewModel::refresh,
              )
            }
          }

          if (posts.isEmpty() && state.refreshing) {
            items(4) {
              DevSphereSkeletonCard()
            }
          } else if (posts.isEmpty()) {
            item(key = "feed_empty") {
              DevSphereEmptyState(
                icon = LucideIcons.Newspaper,
                title = if (isOnline) "No posts in this feed yet" else "Saved feed unavailable offline",
                message = if (isOnline) {
                  "Explore public developer projects, follow builders, or share your latest engineering progress."
                } else {
                  "Connect to the internet to load the latest posts from DevSphere."
                },
                actionLabel = if (isOnline) "Discover Projects" else "Retry",
                onAction = { if (isOnline) onOpenProjects() else viewModel.refresh() },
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
                onHashtagClick = { tag -> viewModel.selectTopic(tag) },
                onImageClick = onOpenImageViewer,
                onLikeClick = { viewModel.toggleLike(post, onRequireAuth, onShowMessage) },
                onCommentClick = { onOpenPostDetail(post.id) },
                onRepostClick = { viewModel.toggleRepost(post, onRequireAuth, onShowMessage) },
                onBookmarkClick = { viewModel.toggleBookmark(post, onRequireAuth, onShowMessage) },
                onShareExternal = { sharePostExternally(context, post) },
                onDeletePost = if (isOwner) {
                  { viewModel.deletePost(post.id, onShowMessage) }
                } else {
                  null
                },
                onReportPost = { onShowMessage("Report submitted for moderation review.") },
                onEditPost = if (isOwner) {
                  { editingPost = post }
                } else {
                  null
                },
                onReactionClick = { emoji ->
                  viewModel.togglePostReaction(post, emoji, onRequireAuth, onShowMessage)
                },
              )
            }

            if (state.loadingMore) {
              item(key = "feed_loading_more") {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(24.dp), color = colors.colorAccent)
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
        viewModel.updatePost(target.id, updatedText, onShowMessage)
      },
    )
  }
}
