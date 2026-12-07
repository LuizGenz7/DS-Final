package com.example.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.TimeUtils
import com.example.core.database.CommentEntity
import com.example.core.database.JsonCodec
import com.example.core.designsystem.AudioWaveformPlayerCard
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LiquidGlassCapsule
import com.example.core.designsystem.LiquidGlassMessageInput
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.ReactionBar
import com.example.core.network.MediaAttachmentDto
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme

@Composable
fun PostDetailScreen(
  viewModel: PostDetailViewModel,
  homeViewModel: HomeViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  dataSaver: Boolean,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val post by viewModel.post.collectAsStateWithLifecycle()
  val comments by viewModel.comments.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = androidx.compose.ui.platform.LocalContext.current
  var editingPost by remember { mutableStateOf<com.example.core.database.PostEntity?>(null) }
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = "Discussion",
      isScrolled = isScrolled,
      onBackClick = onBack,
    )
    OfflineStatusBanner(visible = !isOnline)

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
          .widthIn(max = 640.dp)
          .align(Alignment.TopCenter)
          .fillMaxSize(),
      ) {
        if (!state.errorMessage.isNullOrBlank()) {
          item {
            DevSphereInlineError(message = state.errorMessage!!, onRetry = viewModel::refresh)
          }
        }

        post?.let { currentPost ->
          val isOwner = isPostOwner(currentPost, sessionMetadata?.accountId, sessionMetadata?.username)
          item(key = "detail_post") {
            PostCard(
              post = currentPost,
              currentUserId = sessionMetadata?.accountId,
              currentUsername = sessionMetadata?.username,
              dataSaver = dataSaver,
              onPostClick = {},
              onAuthorClick = onOpenProfile,
              onHashtagClick = {},
              onImageClick = onOpenImageViewer,
              onLikeClick = { homeViewModel.toggleLike(currentPost, onRequireAuth, onShowMessage) },
              onCommentClick = {},
              onRepostClick = { homeViewModel.toggleRepost(currentPost, onRequireAuth, onShowMessage) },
              onBookmarkClick = { homeViewModel.toggleBookmark(currentPost, onRequireAuth, onShowMessage) },
              onShareExternal = { sharePostExternally(context, currentPost) },
              onEditPost = if (isOwner) {
                { editingPost = currentPost }
              } else {
                null
              },
              onDeletePost = if (isOwner) {
                { viewModel.deletePost(currentPost.id, onDeleted = onBack, onNotice = onShowMessage) }
              } else {
                null
              },
              onReportPost = { onShowMessage("Report submitted for moderation review.") },
              onReactionClick = { emoji ->
                viewModel.togglePostReaction(currentPost, emoji, onRequireAuth, onShowMessage)
              },
            )
          }
        }

        item(key = "comments_header") {
          Text(
            text = "Comments (${comments.size})",
            style = MaterialTheme.typography.titleMedium,
            color = colors.colorTextPrimary,
          )
        }

        items(comments, key = { it.localKey }) { comment ->
          CommentRow(
            comment = comment,
            onAuthorClick = onOpenProfile,
            onReplyClick = { viewModel.startReply(comment.id, comment.authorUsername) },
            onLikeClick = { viewModel.toggleCommentLike(comment, onRequireAuth, onShowMessage) },
            onReactionClick = { emoji ->
              viewModel.toggleCommentReaction(comment, emoji, onRequireAuth, onShowMessage)
            },
          )
        }
      }

      val audioCommentPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
      ) { uri ->
        if (uri != null) {
          viewModel.attachAudio(context, uri, 0L, emptyList(), uri.lastPathSegment?.substringAfterLast('/') ?: "audio_comment.m4a")
        }
      }

      LiquidGlassMessageInput(
        value = state.commentText,
        onValueChange = viewModel::updateCommentText,
        placeholder = "Add a technical comment or reply...",
        onSend = { viewModel.sendComment(onRequireAuth, onShowMessage) },
        sending = state.sendingComment,
        canSendOverride = state.pendingAudio != null,
        inputTestTag = "comment_input",
        sendButtonTestTag = "comment_send_button",
        modifier = Modifier.align(Alignment.BottomCenter),
        leadingContent = {
          IconButton(
            onClick = { audioCommentPicker.launch(arrayOf("audio/*")) },
            modifier = Modifier.size(34.dp).testTag("comment_attach_audio_btn"),
          ) {
            Icon(
              imageVector = LucideIcons.Volume2,
              contentDescription = "Attach audio comment",
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
        },
        onAudioAttached = { uri, dur, wave, name ->
          viewModel.attachAudio(context, uri, dur, wave, name)
        },
        onAudioPermissionDenied = onShowMessage,
        headerContent = if (!state.replyToAuthor.isNullOrBlank() || state.pendingAudio != null) {
          {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              state.replyToAuthor?.takeIf { it.isNotBlank() }?.let { author ->
                LiquidGlassCapsule(
                  cornerRadius = 18.dp,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 14.dp, vertical = 6.dp),
                  ) {
                    Text(
                      text = "Replying to @$author",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorAccent,
                      modifier = Modifier.weight(1f),
                    )
                    IconButton(
                      onClick = viewModel::cancelReply,
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = "Cancel reply",
                        tint = colors.colorTextSecondary,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
              state.pendingAudio?.let { pending ->
                AudioWaveformPlayerCard(
                  trackId = "comment_draft_audio",
                  attachment = MediaAttachmentDto(
                    id = "comment_draft_audio",
                    url = pending.uri.toString(),
                    fileName = pending.fileName,
                    mimeType = "audio/mp4",
                    mediaType = "audio",
                    durationMs = pending.durationMs,
                    waveform = pending.waveform,
                  ),
                  onRemove = viewModel::clearPendingAudio,
                )
              }
            }
          }
        } else null,
      )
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

@Composable
private fun CommentRow(
  comment: CommentEntity,
  onAuthorClick: (String) -> Unit,
  onReplyClick: () -> Unit,
  onLikeClick: () -> Unit,
  onReactionClick: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val replies = remember(comment.repliesJson) { JsonCodec.decodeComments(comment.repliesJson) }
  val attachments = remember(comment.attachmentsJson) { JsonCodec.decodeMedia(comment.attachmentsJson) }
  val reactions = remember(comment.reactionsJson) { JsonCodec.decodeReactions(comment.reactionsJson) }
  var showReactionPicker by remember { mutableStateOf(false) }

  val commentAuthorName = comment.authorDisplayName
    .ifBlank { comment.authorUsername }
    .ifBlank { "DevSphere Member" }
  val commentMetaLine = if (comment.authorUsername.isNotBlank()) {
    "@${comment.authorUsername} · ${TimeUtils.relativeShort(comment.createdAt)}"
  } else {
    TimeUtils.relativeShort(comment.createdAt)
  }

  DevSphereCard {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        DevSphereAvatar(
          imageUrl = comment.authorAvatarUrl,
          displayName = commentAuthorName,
          size = 32.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = commentAuthorName,
            style = MaterialTheme.typography.labelLarge,
            color = colors.colorTextPrimary,
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = commentMetaLine,
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
            )
            if (comment.pendingSync) {
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = LucideIcons.Clock,
                contentDescription = "Queued",
                tint = colors.colorWarning,
                modifier = Modifier.size(12.dp),
              )
            }
          }
        }
        IconButton(
          onClick = onLikeClick,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("like_comment_${comment.id}"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (comment.liked) LucideIcons.HeartFilled else LucideIcons.Heart,
              contentDescription = if (comment.liked) "Unlike comment" else "Like comment",
              tint = if (comment.liked) colors.colorError else colors.colorTextSecondary,
              modifier = Modifier.size(16.dp),
            )
            if (comment.likeCount > 0) {
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = TimeUtils.formatCompactNumber(comment.likeCount),
                style = MaterialTheme.typography.labelSmall,
                color = if (comment.liked) colors.colorError else colors.colorTextSecondary,
              )
            }
          }
        }
        TextButton(onClick = onReplyClick) {
          Text("Reply", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      if (comment.text.isNotBlank()) {
        Text(
          text = TimeUtils.formatMentions(comment.text),
          style = MaterialTheme.typography.bodyMedium,
          color = colors.colorTextPrimary,
        )
      }
      val audioAttachments = attachments.filter {
        it.mediaType.equals("audio", true) || it.mimeType?.startsWith("audio/", true) == true
      }
      if (audioAttachments.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          audioAttachments.forEachIndexed { idx, att ->
            AudioWaveformPlayerCard(
              trackId = "comment_${comment.id}_${att.id.ifBlank { idx }}",
              attachment = att,
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
      ReactionBar(
        reactions = reactions,
        pickerVisible = showReactionPicker,
        onTogglePicker = { showReactionPicker = !showReactionPicker },
        onSelectEmoji = onReactionClick,
        testTagPrefix = "comment_reaction_${comment.id}",
      )
      if (replies.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp)
            .background(colors.colorSurfaceElevated, RoundedCornerShape(12.dp))
            .padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          replies.take(4).forEach { reply ->
            val replyHeader = if (reply.author.username.isNotBlank()) {
              "@${reply.author.username} · ${TimeUtils.relativeShort(reply.createdAt)}"
            } else {
              val fallbackName = reply.author.displayName.ifBlank { "DevSphere Member" }
              "$fallbackName · ${TimeUtils.relativeShort(reply.createdAt)}"
            }
            Column {
              Text(
                text = replyHeader,
                style = MaterialTheme.typography.labelSmall,
                color = colors.colorAccent,
              )
              Text(
                text = TimeUtils.formatMentions(reply.text),
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextPrimary,
              )
            }
          }
        }
      }
    }
  }
}
