package com.example.feature.home

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.core.database.JsonCodec
import com.example.core.database.PostEntity
import com.example.core.designsystem.AudioWaveformPlayerCard
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.PostImageGallery
import com.example.core.designsystem.ReactionBar
import com.example.ui.theme.DevSphereTheme

@Composable
fun PostCard(
  post: PostEntity,
  currentUserId: String?,
  dataSaver: Boolean,
  onPostClick: () -> Unit,
  onAuthorClick: (String) -> Unit,
  onHashtagClick: (String) -> Unit,
  onImageClick: (List<String>, Int) -> Unit,
  onLikeClick: () -> Unit,
  onCommentClick: () -> Unit,
  onRepostClick: () -> Unit,
  onBookmarkClick: () -> Unit,
  onShareExternal: () -> Unit,
  currentUsername: String? = null,
  onEditPost: (() -> Unit)? = null,
  onDeletePost: (() -> Unit)? = null,
  onReportPost: (() -> Unit)? = null,
  onReactionClick: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  var menuExpanded by remember { mutableStateOf(false) }
  var showReactionPicker by remember { mutableStateOf(false) }
  val allMedia = remember(post.imagesJson) { JsonCodec.decodeMedia(post.imagesJson) }
  val audioMedia = remember(allMedia) {
    allMedia.filter {
      it.mediaType.equals("audio", true) || it.mimeType?.startsWith("audio/", true) == true
    }
  }
  val images = remember(allMedia, audioMedia) {
    val audioKeys = audioMedia.map { it.url.ifBlank { it.id } }.toSet()
    allMedia.filterNot { it.url.ifBlank { it.id } in audioKeys }
  }
  val reactions = remember(post.reactionsJson) { JsonCodec.decodeReactions(post.reactionsJson) }
  val likeScale by animateFloatAsState(targetValue = if (post.liked) 1.12f else 1f, label = "like_scale")
  val isOwner = isPostOwner(post = post, currentUserId = currentUserId, currentUsername = currentUsername)

  DevSphereCard(
    onClick = onPostClick,
    modifier = modifier.testTag("post_card_${post.id}"),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      val displayAuthorName = post.authorDisplayName
        .ifBlank { post.authorUsername }
        .ifBlank { "DevSphere Member" }
      val metaTime = TimeUtils.relativeShort(post.createdAt)
      val authorMetaLine = if (post.authorUsername.isNotBlank()) {
        "@${post.authorUsername} · $metaTime"
      } else {
        metaTime
      }
      val hasAuthorProfile = post.authorUsername.isNotBlank()

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        DevSphereAvatar(
          imageUrl = post.authorAvatarUrl,
          displayName = displayAuthorName,
          size = 42.dp,
          modifier = if (hasAuthorProfile) {
            Modifier.clickable { onAuthorClick(post.authorUsername) }
          } else {
            Modifier
          },
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
          modifier = Modifier
            .weight(1f)
            .let { mod ->
              if (hasAuthorProfile) mod.clickable { onAuthorClick(post.authorUsername) } else mod
            },
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = displayAuthorName,
              style = MaterialTheme.typography.titleSmall,
              color = colors.colorTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (post.authorVerified) {
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = LucideIcons.BadgeCheck,
                contentDescription = "Verified account",
                tint = colors.colorAccent,
                modifier = Modifier.size(15.dp),
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = authorMetaLine,
              style = MaterialTheme.typography.bodySmall,
              color = colors.colorTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (post.pendingSync) {
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = LucideIcons.RefreshCw,
                contentDescription = "Pending sync",
                tint = colors.colorWarning,
                modifier = Modifier.size(13.dp),
              )
              Spacer(modifier = Modifier.width(3.dp))
              Text(
                text = "Queued",
                style = MaterialTheme.typography.labelSmall,
                color = colors.colorWarning,
              )
            }
          }
        }

        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("post_options_${post.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.MoreHorizontal,
              contentDescription = "Post options",
              tint = colors.colorTextSecondary,
            )
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(colors.colorSurfaceElevated),
          ) {
            DropdownMenuItem(
              text = { Text("Share link", color = colors.colorTextPrimary) },
              onClick = {
                menuExpanded = false
                onShareExternal()
              },
              modifier = Modifier.testTag("share_post_menu_item"),
            )
            if (isOwner) {
              if (onEditPost != null) {
                DropdownMenuItem(
                  text = { Text("Edit post", color = colors.colorTextPrimary) },
                  onClick = {
                    menuExpanded = false
                    onEditPost()
                  },
                  modifier = Modifier.testTag("edit_post_menu_item"),
                )
              }
              if (onDeletePost != null) {
                DropdownMenuItem(
                  text = { Text("Delete post", color = colors.colorError) },
                  onClick = {
                    menuExpanded = false
                    onDeletePost()
                  },
                  modifier = Modifier.testTag("delete_post_menu_item"),
                )
              }
            } else if (onReportPost != null) {
              DropdownMenuItem(
                text = { Text("Report post", color = colors.colorError) },
                onClick = {
                  menuExpanded = false
                  onReportPost()
                },
                modifier = Modifier.testTag("report_post_menu_item"),
              )
            }
          }
        }
      }

      if (!post.communityName.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "in ${post.communityName}",
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorAccent,
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.colorAccentContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      val formattedText = remember(post.text) { TimeUtils.formatMentions(post.text) }
      val annotated = remember(formattedText, colors.colorAccent) {
        buildAnnotatedString {
          append(formattedText)
          val tokenRegex = Regex("(#[A-Za-z0-9_]+|@[A-Za-z0-9_]{3,30})")
          tokenRegex.findAll(formattedText).forEach { match ->
            val token = match.value
            val tagType = if (token.startsWith("#")) "HASHTAG" else "MENTION"
            addStyle(
              SpanStyle(color = colors.colorAccent, fontWeight = FontWeight.Medium),
              match.range.first,
              match.range.last + 1,
            )
            addStringAnnotation(
              tag = tagType,
              annotation = token.drop(1),
              start = match.range.first,
              end = match.range.last + 1,
            )
          }
        }
      }

      @Suppress("DEPRECATION")
      ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(color = colors.colorTextPrimary),
        onClick = { offset ->
          val hashtag = annotated.getStringAnnotations("HASHTAG", offset, offset).firstOrNull()
          val mention = annotated.getStringAnnotations("MENTION", offset, offset).firstOrNull()
          when {
            hashtag != null -> onHashtagClick(hashtag.item)
            mention != null -> onAuthorClick(mention.item)
            else -> onPostClick()
          }
        },
      )

      if (images.isNotEmpty()) {
        Spacer(modifier = Modifier.height(12.dp))
        PostImageGallery(
          images = images,
          dataSaver = dataSaver,
          onImageClick = { idx ->
            onImageClick(images.map { it.url }, idx)
          },
        )
      }
      if (audioMedia.isNotEmpty()) {
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          audioMedia.forEachIndexed { idx, att ->
            AudioWaveformPlayerCard(
              trackId = "post_${post.id}_${att.id.ifBlank { idx }}",
              attachment = att,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onLikeClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("like_post_${post.id}"),
          ) {
            Icon(
              imageVector = if (post.liked) LucideIcons.HeartFilled else LucideIcons.Heart,
              contentDescription = if (post.liked) "Unlike post" else "Like post",
              tint = if (post.liked) colors.colorError else colors.colorTextSecondary,
              modifier = Modifier
                .size(20.dp)
                .scale(likeScale),
            )
          }
          if (post.likeCount > 0) {
            Text(
              text = TimeUtils.formatCompactNumber(post.likeCount),
              style = MaterialTheme.typography.labelMedium,
              color = if (post.liked) colors.colorError else colors.colorTextSecondary,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onCommentClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("comment_post_${post.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.MessageCircle,
              contentDescription = "Comments",
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(19.dp),
            )
          }
          if (post.commentCount > 0) {
            Text(
              text = TimeUtils.formatCompactNumber(post.commentCount),
              style = MaterialTheme.typography.labelMedium,
              color = colors.colorTextSecondary,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onRepostClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("repost_post_${post.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.Repeat2,
              contentDescription = if (post.reposted) "Undo repost" else "Repost",
              tint = if (post.reposted) colors.colorSuccess else colors.colorTextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          if (post.repostCount > 0) {
            Text(
              text = TimeUtils.formatCompactNumber(post.repostCount),
              style = MaterialTheme.typography.labelMedium,
              color = if (post.reposted) colors.colorSuccess else colors.colorTextSecondary,
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onBookmarkClick,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("bookmark_post_${post.id}"),
          ) {
            Icon(
              imageVector = if (post.bookmarked) LucideIcons.BookmarkFilled else LucideIcons.Bookmark,
              contentDescription = if (post.bookmarked) "Remove bookmark" else "Bookmark post",
              tint = if (post.bookmarked) colors.colorAccent else colors.colorTextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(
            onClick = onShareExternal,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("share_post_${post.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.Share2,
              contentDescription = "Share externally",
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }

      if (reactions.isNotEmpty() || onReactionClick != null) {
        Spacer(modifier = Modifier.height(6.dp))
        ReactionBar(
          reactions = reactions,
          pickerVisible = showReactionPicker,
          onTogglePicker = { showReactionPicker = !showReactionPicker },
          onSelectEmoji = { emoji -> onReactionClick?.invoke(emoji) },
          showAddButton = onReactionClick != null,
          testTagPrefix = "post_reaction_${post.id}",
        )
      }
    }
  }
}

fun isPostOwner(post: PostEntity, currentUserId: String?, currentUsername: String?): Boolean {
  val matchById = !currentUserId.isNullOrBlank() && currentUserId == post.authorId
  val matchByUsername = !currentUsername.isNullOrBlank() && currentUsername.equals(post.authorUsername, ignoreCase = true)
  return matchById || matchByUsername
}

fun sharePostExternally(context: Context, post: PostEntity) {
  val shareUrl = "https://devsphereio.netlify.app/posts/${post.id}"
  val authorLabel = post.authorDisplayName.ifBlank { post.authorUsername }.ifBlank { "DevSphere" }
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "$authorLabel on DevSphere")
    putExtra(Intent.EXTRA_TEXT, "$authorLabel shared a post on DevSphere\n$shareUrl")
  }
  context.startActivity(Intent.createChooser(intent, "Share post"))
}

@Composable
fun EditPostDialog(
  post: PostEntity,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  var editText by remember(post.id, post.text) { mutableStateOf(post.text) }
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.colorSurfaceElevated,
    title = { Text("Edit Post", color = colors.colorTextPrimary) },
    text = {
      OutlinedTextField(
        value = editText,
        onValueChange = { editText = it },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("edit_post_input"),
        shape = RoundedCornerShape(12.dp),
        placeholder = { Text("What's on your mind?") },
        minLines = 3,
        maxLines = 8,
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(editText.trim()) },
        enabled = editText.isNotBlank(),
        modifier = Modifier.testTag("edit_post_save_button"),
      ) {
        Text("Save", color = colors.colorAccent)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

