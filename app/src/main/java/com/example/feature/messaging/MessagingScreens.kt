package com.example.feature.messaging

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.common.TimeUtils
import com.example.core.database.ConversationEntity
import com.example.core.database.JsonCodec
import com.example.core.database.MessageEntity
import com.example.core.database.MessageRequestEntity
import com.example.core.designsystem.AudioWaveformPlayerCard
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LiquidGlassCapsule
import com.example.core.designsystem.LiquidGlassMessageInput
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.designsystem.ReactionBar
import com.example.core.designsystem.formatAudioDurationMs
import com.example.core.network.AttachmentKind
import com.example.core.network.MediaAttachmentDto
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(
  viewModel: ConversationsViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  bottomContentPadding: Dp,
  onOpenChat: (String) -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val conversations by viewModel.conversations.collectAsStateWithLifecycle()
  val requests by viewModel.requests.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val listState = rememberLazyListState()
  var pendingDeleteConversation by remember { mutableStateOf<ConversationEntity?>(null) }
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  LaunchedEffect(sessionMetadata?.accountId) {
    if (sessionMetadata != null) {
      viewModel.refreshAll()
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = "Messages",
      isScrolled = isScrolled,
    )
    OfflineStatusBanner(visible = !isOnline)

    if (sessionMetadata == null) {
      DevSphereEmptyState(
        icon = LucideIcons.Lock,
        title = "Direct Messaging",
        message = "Sign in to chat with collaborators, inspect message requests, and sync messages across devices.",
        actionLabel = "Sign In",
        onAction = onRequireAuth,
      )
      return
    }

    TabRow(
      selectedTabIndex = state.selectedTab,
      containerColor = androidx.compose.ui.graphics.Color.Transparent,
      contentColor = colors.colorAccent,
    ) {
      Tab(
        selected = state.selectedTab == 0,
        onClick = { viewModel.selectTab(0) },
        text = { Text("Chats (${conversations.size})") },
        modifier = Modifier.testTag("messages_tab_chats"),
      )
      Tab(
        selected = state.selectedTab == 1,
        onClick = { viewModel.selectTab(1) },
        text = { Text("Requests (${requests.size})") },
        modifier = Modifier.testTag("messages_tab_requests"),
      )
    }

    PullToRefreshBox(
      isRefreshing = state.refreshing,
      onRefresh = viewModel::refreshAll,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      val filteredConvs = remember(conversations, state.searchQuery) {
        if (state.searchQuery.isBlank()) conversations
        else conversations.filter {
          it.peerDisplayName.contains(state.searchQuery, true) ||
            it.peerUsername.contains(state.searchQuery, true)
        }
      }

      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
          start = 16.dp,
          end = 16.dp,
          top = 12.dp,
          bottom = bottomContentPadding + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        state.errorMessage?.let { msg ->
          item { DevSphereInlineError(message = msg, onRetry = viewModel::refreshAll) }
        }

        if (state.selectedTab == 0) {
          item {
            OutlinedTextField(
              value = state.searchQuery,
              onValueChange = viewModel::updateSearch,
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              placeholder = { Text("Filter conversations") },
              leadingIcon = { Icon(LucideIcons.Search, contentDescription = null) },
              modifier = Modifier.fillMaxWidth().testTag("messages_search_input"),
            )
          }

          if (state.refreshing && conversations.isEmpty()) {
            items(4) { DevSphereSkeletonCard() }
          } else if (filteredConvs.isEmpty()) {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.MessageCircle,
                title = "No conversations yet",
                message = "Open any developer's profile and tap Message to start a 1-on-1 conversation.",
              )
            }
          } else {
            items(filteredConvs, key = { it.localKey }) { conv ->
              ConversationRowCard(
                conversation = conv,
                onClick = { onOpenChat(conv.id) },
                onDelete = { pendingDeleteConversation = conv },
              )
            }
          }
        } else {
          if (requests.isEmpty()) {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.MessageSquareDot,
                title = "No message requests",
                message = "Requests from developers outside your network appear here for approval.",
              )
            }
          } else {
            items(requests, key = { it.localKey }) { req ->
              DevSphereCard {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    DevSphereAvatar(req.senderAvatarUrl, req.senderDisplayName, size = 40.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(req.senderDisplayName, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                      Text("@${req.senderUsername}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                    }
                    Text(TimeUtils.relativeShort(req.createdAt), style = MaterialTheme.typography.labelSmall, color = colors.colorTextTertiary)
                  }
                  req.previewText?.takeIf { it.isNotBlank() }?.let { preview ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(preview, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextSecondary)
                  }
                  Spacer(modifier = Modifier.height(10.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryActionButton(
                      text = "Accept",
                      onClick = { viewModel.acceptRequest(req.id, onShowMessage) },
                      modifier = Modifier.weight(1f).testTag("accept_msg_req_${req.id}"),
                    )
                    OutlinedButton(
                      onClick = { viewModel.declineRequest(req.id, onShowMessage) },
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("decline_msg_req_${req.id}"),
                    ) {
                      Text("Decline")
                    }
                    OutlinedButton(
                      onClick = { viewModel.blockRequester(req.id, onShowMessage) },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Text("Block", color = colors.colorError)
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

  pendingDeleteConversation?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteConversation = null },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Delete conversation?", color = colors.colorTextPrimary) },
      text = {
        Text(
          "This removes the conversation with ${resolvePeerDisplayName(target)} from your inbox.",
          color = colors.colorTextSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            pendingDeleteConversation = null
            viewModel.deleteConversation(target.id, onShowMessage)
          },
          modifier = Modifier.testTag("confirm_delete_conversation_btn"),
        ) {
          Text("Delete", color = colors.colorError)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteConversation = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun ConversationRowCard(
  conversation: ConversationEntity,
  onClick: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  var menuOpen by remember { mutableStateOf(false) }
  val displayName = resolvePeerDisplayName(conversation)
  val usernameHandle = conversation.peerUsername.takeIf { it.isNotBlank() }?.let { "@$it" }

  DevSphereCard(
    onClick = onClick,
    modifier = Modifier.testTag("conversation_row_${conversation.id}"),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.BottomEnd) {
        DevSphereAvatar(conversation.peerAvatarUrl, displayName, size = 44.dp)
        if (conversation.peerOnline) {
          Box(
            modifier = Modifier
              .size(12.dp)
              .clip(CircleShape)
              .background(colors.colorSuccess),
          )
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = displayName,
              style = MaterialTheme.typography.titleSmall,
              color = colors.colorTextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (usernameHandle != null && !displayName.equals(usernameHandle, ignoreCase = true)) {
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = usernameHandle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.colorTextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = TimeUtils.relativeShort(conversation.lastMessageAt),
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextTertiary,
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          val preview = if (conversation.lastMessagePreviewHidden) {
            "New message"
          } else {
            conversation.lastMessageText ?: "Start chatting"
          }
          Text(
            text = preview,
            style = MaterialTheme.typography.bodySmall,
            color = if (conversation.unreadCount > 0) colors.colorTextPrimary else colors.colorTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (conversation.unreadCount > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
              modifier = Modifier
                .clip(CircleShape)
                .background(colors.colorAccent)
                .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Text(
                text = TimeUtils.formatCompactNumber(conversation.unreadCount),
                style = MaterialTheme.typography.labelSmall,
                color = colors.colorAccentOn,
              )
            }
          }
        }
      }

      Box {
        IconButton(onClick = { menuOpen = true }, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(LucideIcons.MoreVertical, contentDescription = "Conversation actions", tint = colors.colorTextSecondary)
        }
        DropdownMenu(
          expanded = menuOpen,
          onDismissRequest = { menuOpen = false },
          modifier = Modifier.background(colors.colorSurfaceElevated),
        ) {
          DropdownMenuItem(
            text = { Text("Delete conversation", color = colors.colorError) },
            onClick = {
              menuOpen = false
              onDelete()
            },
            modifier = Modifier.testTag("delete_conversation_${conversation.id}"),
          )
        }
      }
    }
  }
}

@Composable
fun ChatScreen(
  viewModel: ChatViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit = { _, _ -> },
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val conversation by viewModel.conversation.collectAsStateWithLifecycle()
  val messages by viewModel.messages.collectAsStateWithLifecycle()
  val pendingRequest by viewModel.pendingRequest.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val listState = rememberLazyListState()
  var menuExpanded by remember { mutableStateOf(false) }
  var attachMenuExpanded by remember { mutableStateOf(false) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }

  val imagePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.addAttachment(context, uri, AttachmentKind.IMAGE, onShowMessage)
    }
  }
  val videoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.addAttachment(context, uri, AttachmentKind.VIDEO, onShowMessage)
    }
  }
  val documentPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.addAttachment(context, uri, AttachmentKind.DOCUMENT, onShowMessage)
    }
  }
  val audioPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.addAttachment(context, uri, AttachmentKind.AUDIO, onShowMessage)
    }
  }

  val lastMessageKey = messages.lastOrNull()?.localId
  LaunchedEffect(messages.size, lastMessageKey, pendingRequest != null) {
    if (messages.isNotEmpty()) {
      val targetIndex = if (pendingRequest != null) messages.size else messages.lastIndex
      listState.animateScrollToItem(targetIndex)
    }
  }

  val isSelfMatchedPeer = sessionMetadata != null && (
    (conversation?.peerId?.isNotBlank() == true && conversation?.peerId == sessionMetadata.accountId) ||
      (conversation?.peerUsername?.isNotBlank() == true &&
        conversation?.peerUsername.equals(sessionMetadata.username, ignoreCase = true))
    )
  val peerTitle = if (isSelfMatchedPeer) {
    resolvePeerDisplayName(null, pendingRequest)
  } else {
    resolvePeerDisplayName(conversation, pendingRequest)
  }
  val peerSubtitle = if (isSelfMatchedPeer) {
    resolvePeerSubtitle(null, pendingRequest)
  } else {
    resolvePeerSubtitle(conversation, pendingRequest)
  }
  val peerUsername = (if (isSelfMatchedPeer) null else conversation?.peerUsername?.takeIf { it.isNotBlank() })
    ?: pendingRequest?.senderUsername?.takeIf { it.isNotBlank() }
  val rawPeerAvatar = (if (isSelfMatchedPeer) null else conversation?.peerAvatarUrl?.takeIf { it.isNotBlank() })
    ?: pendingRequest?.senderAvatarUrl?.takeIf { it.isNotBlank() }
  val peerAvatarUrl = rawPeerAvatar?.takeUnless {
    sessionMetadata != null && it == sessionMetadata.avatarUrl &&
      (peerUsername == null || peerUsername.equals(sessionMetadata.username, ignoreCase = true))
  }

  val messagesById = remember(messages) {
    messages.associateBy { it.id }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground),
  ) {
    DevSphereTopBar(
      title = peerTitle,
      subtitle = peerSubtitle,
      isScrolled = true,
      onBackClick = onBack,
      leadingContent = {
        Box(
          modifier = Modifier
            .clip(CircleShape)
            .clickable { viewModel.openMessageInfo(messages.lastOrNull()) },
        ) {
          DevSphereAvatar(
            imageUrl = peerAvatarUrl,
            displayName = peerTitle,
            size = 34.dp,
          )
        }
      },
      actions = {
        Box {
          IconButton(onClick = { menuExpanded = true }, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(LucideIcons.MoreVertical, contentDescription = "Chat options", tint = colors.colorTextPrimary)
          }
          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier.background(colors.colorSurfaceElevated),
          ) {
            DropdownMenuItem(
              text = { Text("Message info") },
              onClick = {
                menuExpanded = false
                viewModel.openMessageInfo(messages.lastOrNull())
              },
            )
            peerUsername?.let { uname ->
              DropdownMenuItem(
                text = { Text("View profile") },
                onClick = {
                  menuExpanded = false
                  onOpenProfile(uname)
                },
              )
            }
            DropdownMenuItem(
              text = { Text("Delete conversation", color = colors.colorError) },
              onClick = {
                menuExpanded = false
                showDeleteConfirmDialog = true
              },
              modifier = Modifier.testTag("chat_delete_conversation_menu"),
            )
            DropdownMenuItem(
              text = { Text("Report conversation", color = colors.colorError) },
              onClick = {
                menuExpanded = false
                viewModel.reportConversation("spam_or_abuse", onShowMessage)
              },
            )
          }
        }
      },
    )
    OfflineStatusBanner(visible = !isOnline)

    state.errorMessage?.let { msg ->
      Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        DevSphereInlineError(message = msg, onRetry = viewModel::refreshAndMarkRead)
      }
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      val bottomComposerPadding = when {
        state.replyingTo != null && state.pendingAttachments.isNotEmpty() -> 180.dp
        state.replyingTo != null || state.pendingAttachments.isNotEmpty() -> 142.dp
        else -> 104.dp
      }
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomComposerPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        pendingRequest?.let { req ->
          item(key = "pending_request_${req.id}") {
            DevSphereCard {
              Column(modifier = Modifier.padding(14.dp)) {
                Text(
                  text = "Message request from ${req.senderDisplayName}",
                  style = MaterialTheme.typography.titleSmall,
                  color = colors.colorTextPrimary,
                )
                req.previewText?.takeIf { it.isNotBlank() }?.let { preview ->
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = TimeUtils.formatMentions(preview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.colorTextSecondary,
                  )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  PrimaryActionButton(
                    text = "Accept",
                    onClick = { viewModel.acceptPendingRequest(req.id, onShowMessage) },
                    modifier = Modifier.weight(1f).testTag("chat_accept_request_btn"),
                  )
                  OutlinedButton(
                    onClick = { viewModel.declinePendingRequest(req.id, onBack, onShowMessage) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("chat_decline_request_btn"),
                  ) {
                    Text("Decline")
                  }
                }
              }
            }
          }
        }

        if (messages.isEmpty() && state.loading) {
          item {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = colors.colorAccent)
            }
          }
        } else if (messages.isEmpty() && pendingRequest == null) {
          val fallbackPreview = conversation?.lastMessageText?.takeIf {
            it.isNotBlank() && conversation?.lastMessagePreviewHidden != true
          }
          if (fallbackPreview != null) {
            item {
              DevSphereCard {
                Column(modifier = Modifier.padding(14.dp)) {
                  Text(
                    text = peerTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.colorTextSecondary,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = TimeUtils.formatMentions(fallbackPreview),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.colorTextPrimary,
                  )
                }
              }
            }
          } else {
            item {
              DevSphereEmptyState(
                icon = LucideIcons.MessageCircle,
                title = "Start the conversation",
                message = "Messages are queued automatically when offline and synced securely.",
              )
            }
          }
        } else {
          itemsIndexed(messages, key = { _, msg -> msg.localId }) { index, msg ->
            val isMine = msg.senderId == sessionMetadata?.accountId
            val prevMsg = messages.getOrNull(index - 1)
            val showSenderLabel = !isMine && (prevMsg == null || prevMsg.senderId != msg.senderId)
            val quotedSource = msg.replyToMessageId?.let { messagesById[it] }
            MessageBubble(
              message = msg,
              isMine = isMine,
              peerTitle = peerTitle,
              senderLabel = if (showSenderLabel) peerTitle else null,
              quotedSource = quotedSource,
              onReply = { viewModel.startReply(msg) },
              onOpenInfo = { viewModel.openMessageInfo(msg) },
              onOpenImageViewer = onOpenImageViewer,
              onOpenAttachment = { url ->
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                  onShowMessage("No app available to open this file.")
                }
              },
              onRetryFailed = { viewModel.retryFailedMessage(msg, onShowMessage) },
              onToggleReaction = { emoji -> viewModel.toggleMessageReaction(msg, emoji, onShowMessage) },
            )
          }
        }
      }

      LiquidGlassMessageInput(
        value = state.composerText,
        onValueChange = viewModel::onComposerChange,
        placeholder = "Write a message...",
        onSend = {
          viewModel.sendMessage(
            currentAccountId = sessionMetadata?.accountId,
            peerDisplayName = peerTitle,
            onNotice = onShowMessage,
          )
        },
        sending = state.sending,
        canSendOverride = state.pendingAttachments.isNotEmpty(),
        inputTestTag = "chat_composer_input",
        sendButtonTestTag = "chat_send_btn",
        modifier = Modifier.align(Alignment.BottomCenter),
        headerContent = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.replyingTo?.let { replyMsg ->
              val replySender = if (replyMsg.senderId == sessionMetadata?.accountId) "You" else peerTitle
              val replyPreview = replyMsg.text.ifBlank {
                JsonCodec.decodeMedia(replyMsg.attachmentsJson).firstOrNull()?.fileName ?: "Attachment"
              }
              LiquidGlassCapsule(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth().testTag("chat_reply_preview"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .width(3.dp)
                      .height(28.dp)
                      .clip(RoundedCornerShape(2.dp))
                      .background(colors.colorAccent),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "Replying to $replySender",
                      style = MaterialTheme.typography.labelSmall,
                      color = colors.colorAccent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = replyPreview,
                      style = MaterialTheme.typography.bodySmall,
                      color = colors.colorTextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconButton(
                    onClick = viewModel::cancelReply,
                    modifier = Modifier.size(32.dp).testTag("chat_cancel_reply_btn"),
                  ) {
                    Icon(
                      imageVector = LucideIcons.X,
                      contentDescription = "Cancel reply",
                      tint = colors.colorTextSecondary,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
              }
            }

            if (state.pendingAttachments.isNotEmpty()) {
              LiquidGlassCapsule(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth().testTag("chat_pending_attachments"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  state.pendingAttachments.forEach { att ->
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.colorSurfaceElevated)
                        .border(1.dp, colors.colorDivider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                      if (att.kind == AttachmentKind.IMAGE) {
                        AsyncImage(
                          model = att.uri,
                          contentDescription = att.fileName,
                          contentScale = ContentScale.Crop,
                          modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
                        )
                      } else {
                        Icon(
                          imageVector = when (att.kind) {
                            AttachmentKind.AUDIO -> LucideIcons.Volume2
                            AttachmentKind.VIDEO -> LucideIcons.Film
                            else -> LucideIcons.FileText
                          },
                          contentDescription = att.fileName,
                          tint = colors.colorAccent,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                      Spacer(modifier = Modifier.width(6.dp))
                      Column {
                        Text(
                          text = att.fileName,
                          style = MaterialTheme.typography.labelSmall,
                          color = colors.colorTextPrimary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.widthIn(max = 120.dp),
                        )
                        val metaSub = buildString {
                          if (att.kind == AttachmentKind.AUDIO && (att.durationMs ?: 0L) > 0L) {
                            append(formatAudioDurationMs(att.durationMs!!))
                            if (att.sizeBytes > 0) append(" • ")
                          }
                          if (att.sizeBytes > 0) {
                            append(formatFileSize(att.sizeBytes))
                          }
                        }
                        if (metaSub.isNotBlank()) {
                          Text(
                            text = metaSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.colorTextTertiary,
                          )
                        }
                      }
                      Spacer(modifier = Modifier.width(4.dp))
                      IconButton(
                        onClick = { viewModel.removeAttachment(att.localId) },
                        modifier = Modifier.size(22.dp),
                      ) {
                        Icon(
                          imageVector = LucideIcons.X,
                          contentDescription = "Remove attachment",
                          tint = colors.colorTextSecondary,
                          modifier = Modifier.size(13.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        },
        leadingContent = {
          Box {
            IconButton(
              onClick = { attachMenuExpanded = true },
              modifier = Modifier.size(36.dp).testTag("chat_attach_btn"),
            ) {
              Icon(
                imageVector = LucideIcons.Paperclip,
                contentDescription = "Attach image, video, audio or document",
                tint = colors.colorTextSecondary,
                modifier = Modifier.size(19.dp),
              )
            }
            DropdownMenu(
              expanded = attachMenuExpanded,
              onDismissRequest = { attachMenuExpanded = false },
              modifier = Modifier.background(colors.colorSurfaceElevated),
            ) {
              DropdownMenuItem(
                leadingIcon = { Icon(LucideIcons.ImagePlus, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Image (max 8 MB)") },
                onClick = {
                  attachMenuExpanded = false
                  imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.testTag("chat_attach_image"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(LucideIcons.Film, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Video (max 15 MB)") },
                onClick = {
                  attachMenuExpanded = false
                  videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                modifier = Modifier.testTag("chat_attach_video"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(LucideIcons.Volume2, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Audio file (max 15 MB)") },
                onClick = {
                  attachMenuExpanded = false
                  audioPicker.launch(arrayOf("audio/*"))
                },
                modifier = Modifier.testTag("chat_attach_audio"),
              )
              DropdownMenuItem(
                leadingIcon = { Icon(LucideIcons.FileText, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Document / File (max 15 MB)") },
                onClick = {
                  attachMenuExpanded = false
                  documentPicker.launch(arrayOf("*/*"))
                },
                modifier = Modifier.testTag("chat_attach_document"),
              )
            }
          }
          Spacer(modifier = Modifier.width(4.dp))
        },
        onAudioAttached = { uri, durationMs, waveform, fileName ->
          viewModel.addAudioAttachment(context, uri, durationMs, waveform, fileName, onShowMessage)
        },
        onAudioPermissionDenied = onShowMessage,
      )
    }
  }

  if (state.infoMessage != null || state.showConversationInfo) {
    val msg = state.infoMessage
    val msgIsMine = msg != null && msg.senderId == sessionMetadata?.accountId
    val msgAttachments = remember(msg?.attachmentsJson) {
      if (msg != null) JsonCodec.decodeMedia(msg.attachmentsJson) else emptyList()
    }
    AlertDialog(
      onDismissRequest = viewModel::closeMessageInfo,
      containerColor = colors.colorSurfaceElevated,
      title = {
        Text(
          text = if (msg != null) "Message Info" else "Conversation Info",
          style = MaterialTheme.typography.titleMedium,
          color = colors.colorTextPrimary,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(colors.colorSurface)
              .padding(12.dp)
              .let { base ->
                if (peerUsername != null) {
                  base.clickable {
                    viewModel.closeMessageInfo()
                    onOpenProfile(peerUsername)
                  }
                } else {
                  base
                }
              },
          ) {
            DevSphereAvatar(
              imageUrl = peerAvatarUrl,
              displayName = peerTitle,
              size = 48.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = peerTitle,
                style = MaterialTheme.typography.titleSmall,
                color = colors.colorTextPrimary,
              )
              peerUsername?.let { uname ->
                Text(
                  text = "@$uname",
                  style = MaterialTheme.typography.bodySmall,
                  color = colors.colorTextSecondary,
                )
              }
              Text(
                text = if (conversation?.peerOnline == true) "Online now" else "Direct chat recipient",
                style = MaterialTheme.typography.labelSmall,
                color = if (conversation?.peerOnline == true) colors.colorSuccess else colors.colorTextTertiary,
              )
            }
          }

          if (msg != null) {
            HorizontalDivider(color = colors.colorDivider)
            InfoKeyValueRow(
              label = "From",
              value = if (msgIsMine) "You" else peerTitle,
            )
            InfoKeyValueRow(
              label = "Status",
              value = when {
                msg.deliveryStatus == "sending" -> "Sending"
                msg.deliveryStatus == "failed" -> "Failed to send"
                msg.readByRecipient -> "Read by $peerTitle"
                else -> "Delivered"
              },
            )
            if (msg.createdAt.isNotBlank()) {
              InfoKeyValueRow(
                label = "Sent",
                value = TimeUtils.relativeShort(msg.createdAt),
              )
            }
            if (!msg.replyToText.isNullOrBlank()) {
              InfoKeyValueRow(
                label = "Replied to",
                value = "${msg.replyToSenderName ?: peerTitle}: ${msg.replyToText}",
              )
            }
            if (msgAttachments.isNotEmpty()) {
              InfoKeyValueRow(
                label = "Attachments",
                value = msgAttachments.joinToString { it.fileName ?: it.mediaType ?: "File" },
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = viewModel::closeMessageInfo) {
          Text("Close", color = colors.colorAccent)
        }
      },
      dismissButton = {
        peerUsername?.let { uname ->
          TextButton(
            onClick = {
              viewModel.closeMessageInfo()
              onOpenProfile(uname)
            },
          ) {
            Text("View Profile")
          }
        }
      },
    )
  }

  if (showDeleteConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirmDialog = false },
      containerColor = colors.colorSurfaceElevated,
      title = { Text("Delete conversation?", color = colors.colorTextPrimary) },
      text = {
        Text(
          "This deletes this conversation with $peerTitle from your messages.",
          color = colors.colorTextSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteConfirmDialog = false
            viewModel.deleteConversation(onDeleted = onBack, onNotice = onShowMessage)
          },
          modifier = Modifier.testTag("confirm_chat_delete_conversation_btn"),
        ) {
          Text("Delete", color = colors.colorError)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteConfirmDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
  val colors = DevSphereTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = colors.colorTextSecondary,
      modifier = Modifier.width(96.dp),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = colors.colorTextPrimary,
      modifier = Modifier.weight(1f),
    )
  }
}

private fun resolvePeerDisplayName(
  conversation: ConversationEntity?,
  pendingRequest: MessageRequestEntity? = null,
): String {
  val convName = conversation?.peerDisplayName?.takeIf {
    it.isNotBlank() && !it.equals("Developer", ignoreCase = true)
  }
  if (convName != null) return convName
  val convUsername = conversation?.peerUsername?.takeIf { it.isNotBlank() }
  if (convUsername != null) return "@$convUsername"
  val reqName = pendingRequest?.senderDisplayName?.takeIf {
    it.isNotBlank() && !it.equals("Developer", ignoreCase = true)
  }
  if (reqName != null) return reqName
  val reqUsername = pendingRequest?.senderUsername?.takeIf { it.isNotBlank() }
  if (reqUsername != null) return "@$reqUsername"
  return if (pendingRequest == null) "Conversation" else "Chat"
}

private fun resolvePeerSubtitle(
  conversation: ConversationEntity?,
  pendingRequest: MessageRequestEntity? = null,
): String? {
  val username = conversation?.peerUsername?.takeIf { it.isNotBlank() }
    ?: pendingRequest?.senderUsername?.takeIf { it.isNotBlank() }
  val onlineText = if (conversation?.peerOnline == true) "Online" else null
  return listOfNotNull(username?.let { "@$it" }, onlineText)
    .joinToString(" • ")
    .takeIf { it.isNotBlank() }
}

private fun formatFileSize(bytes: Long): String = when {
  bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
  bytes >= 1024L -> "${bytes / 1024L} KB"
  else -> "$bytes B"
}

private fun resolveAttachmentKindLabel(att: MediaAttachmentDto): String {
  att.mediaType?.lowercase()?.let {
    if (it == "audio" || it == "video" || it == "document" || it == "image") return it
  }
  val mime = att.mimeType?.lowercase().orEmpty()
  if (mime.startsWith("audio/")) return "audio"
  if (mime.startsWith("video/")) return "video"
  if (mime.startsWith("image/")) return "image"
  if (mime.isNotBlank()) return "document"
  val probe = "${att.fileName.orEmpty()} ${att.url}".lowercase().substringBefore('?')
  return when {
    listOf(".m4a", ".mp3", ".wav", ".ogg", ".aac", ".opus", ".flac").any { probe.endsWith(it) || probe.contains("$it?") } -> "audio"
    listOf(".mp4", ".mov", ".webm", ".mkv", "/video/upload/").any { probe.contains(it) } -> "video"
    listOf(".pdf", ".txt", ".md", ".json", ".csv", ".zip", ".doc", ".docx", ".ppt", ".pptx", ".xls", ".xlsx", ".apk", "/raw/upload/")
      .any { probe.contains(it) } -> "document"
    else -> "image"
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
  message: MessageEntity,
  isMine: Boolean,
  peerTitle: String,
  senderLabel: String? = null,
  quotedSource: MessageEntity? = null,
  onReply: () -> Unit,
  onOpenInfo: () -> Unit,
  onOpenImageViewer: (List<String>, Int) -> Unit,
  onOpenAttachment: (String) -> Unit,
  onRetryFailed: () -> Unit,
  onToggleReaction: (String) -> Unit,
) {
  val colors = DevSphereTheme.colors
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val swipeOffset = remember { Animatable(0f) }
  val swipeThresholdPx = with(density) { 56.dp.toPx() }
  val maxDragPx = with(density) { 78.dp.toPx() }
  var thresholdTriggered by remember { mutableStateOf(false) }

  val bubbleBg = if (isMine) colors.colorAccent else colors.colorSurfaceElevated
  val textColor = if (isMine) colors.colorAccentOn else colors.colorTextPrimary
  val shape = RoundedCornerShape(
    topStart = 18.dp,
    topEnd = 18.dp,
    bottomStart = if (isMine) 18.dp else 4.dp,
    bottomEnd = if (isMine) 4.dp else 18.dp,
  )
  val reactions = remember(message.reactionsJson) { JsonCodec.decodeReactions(message.reactionsJson) }
  val attachments = remember(message.attachmentsJson) { JsonCodec.decodeMedia(message.attachmentsJson) }
  val imageUrls = remember(attachments) {
    attachments.filter { resolveAttachmentKindLabel(it) == "image" }.map { it.url }
  }
  var showReactionPicker by remember { mutableStateOf(false) }
  var bubbleMenuExpanded by remember { mutableStateOf(false) }

  val resolvedReplyText = message.replyToText?.takeIf { it.isNotBlank() }
    ?: quotedSource?.text?.takeIf { it.isNotBlank() }
    ?: quotedSource?.let {
      JsonCodec.decodeMedia(it.attachmentsJson).firstOrNull()?.fileName ?: "Attachment"
    }
    ?: if (!message.replyToMessageId.isNullOrBlank()) "Replied message" else null

  val resolvedReplySender = message.replyToSenderName?.takeIf { it.isNotBlank() }
    ?: quotedSource?.let { if (it.senderId == message.accountId) "You" else peerTitle }
    ?: "Reply"

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .draggable(
        orientation = Orientation.Horizontal,
        state = rememberDraggableState { delta ->
          val next = if (isMine) {
            (swipeOffset.value + delta).coerceIn(-maxDragPx, 0f)
          } else {
            (swipeOffset.value + delta).coerceIn(0f, maxDragPx)
          }
          scope.launch { swipeOffset.snapTo(next) }
          if (!thresholdTriggered && abs(next) >= swipeThresholdPx) {
            thresholdTriggered = true
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          }
        },
        onDragStopped = {
          val triggered = abs(swipeOffset.value) >= swipeThresholdPx || thresholdTriggered
          thresholdTriggered = false
          scope.launch {
            swipeOffset.animateTo(0f, animationSpec = spring())
          }
          if (triggered) {
            onReply()
          }
        },
      ),
    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
  ) {
    if (!isMine && !senderLabel.isNullOrBlank()) {
      Text(
        text = senderLabel,
        style = MaterialTheme.typography.labelSmall,
        color = colors.colorTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 6.dp, bottom = 3.dp),
      )
    }

    Box(modifier = Modifier.fillMaxWidth()) {
      val revealProgress = (abs(swipeOffset.value) / swipeThresholdPx).coerceIn(0f, 1f)
      if (revealProgress > 0.05f) {
        Box(
          modifier = Modifier
            .align(if (isMine) Alignment.CenterEnd else Alignment.CenterStart)
            .padding(horizontal = 8.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(colors.colorAccentContainer)
            .alpha(revealProgress),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = LucideIcons.CornerUpLeft,
            contentDescription = "Reply",
            tint = colors.colorAccent,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        modifier = Modifier
          .fillMaxWidth()
          .offset { IntOffset(swipeOffset.value.roundToInt(), 0) },
      ) {
        if (isMine) {
          IconButton(
            onClick = { showReactionPicker = !showReactionPicker },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = LucideIcons.SmilePlus,
              contentDescription = "React to message",
              tint = colors.colorTextTertiary,
              modifier = Modifier.size(15.dp),
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
        }

        Box {
          Surface(
            shape = shape,
            color = bubbleBg,
            modifier = Modifier
              .widthIn(max = 290.dp)
              .clip(shape)
              .combinedClickable(
                onClick = {
                  if (message.deliveryStatus == "failed") onRetryFailed() else bubbleMenuExpanded = true
                },
                onLongClick = { bubbleMenuExpanded = true },
              ),
          ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
              if (!resolvedReplyText.isNullOrBlank()) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                      if (isMine) colors.colorAccentOn.copy(alpha = 0.14f) else colors.colorSurface.copy(alpha = 0.9f),
                    )
                    .padding(horizontal = 9.dp, vertical = 6.dp)
                    .testTag("message_reply_quote_${message.localId}"),
                ) {
                  Box(
                    modifier = Modifier
                      .width(3.dp)
                      .height(28.dp)
                      .clip(RoundedCornerShape(2.dp))
                      .background(if (isMine) colors.colorAccentOn else colors.colorAccent),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = resolvedReplySender,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = if (isMine) textColor else colors.colorAccent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = resolvedReplyText,
                      style = MaterialTheme.typography.bodySmall,
                      color = textColor.copy(alpha = 0.85f),
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
              }

              attachments.forEachIndexed { index, attachment ->
                when (resolveAttachmentKindLabel(attachment)) {
                  "image" -> {
                    val imgIdx = imageUrls.indexOf(attachment.url).coerceAtLeast(0)
                    AsyncImage(
                      model = attachment.thumbnailUrl?.takeIf { it.isNotBlank() } ?: attachment.url,
                      contentDescription = attachment.altText ?: attachment.fileName ?: "Image attachment",
                      contentScale = ContentScale.Crop,
                      modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.colorSurface)
                        .clickable { onOpenImageViewer(imageUrls, imgIdx) },
                    )
                  }
                  "audio" -> {
                    AudioWaveformPlayerCard(
                      trackId = "msg_${message.localId}_${attachment.id.ifBlank { index }}",
                      attachment = attachment,
                      onRetryUpload = if (isMine && message.deliveryStatus == "failed") onRetryFailed else null,
                    )
                  }
                  "video" -> {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                          if (isMine) colors.colorAccentOn.copy(alpha = 0.14f) else colors.colorSurface,
                        )
                        .clickable { onOpenAttachment(attachment.url) }
                        .padding(10.dp),
                    ) {
                      Icon(
                        imageVector = LucideIcons.Film,
                        contentDescription = "Video attachment",
                        tint = if (isMine) textColor else colors.colorAccent,
                        modifier = Modifier.size(22.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = attachment.fileName?.takeIf { it.isNotBlank() } ?: "Video clip",
                          style = MaterialTheme.typography.labelMedium,
                          color = textColor,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = buildString {
                            append("Tap to play video")
                            attachment.sizeBytes?.takeIf { it > 0 }?.let {
                              append(" • ")
                              append(formatFileSize(it))
                            }
                          },
                          style = MaterialTheme.typography.labelSmall,
                          color = textColor.copy(alpha = 0.78f),
                        )
                      }
                    }
                  }
                  else -> {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                          if (isMine) colors.colorAccentOn.copy(alpha = 0.14f) else colors.colorSurface,
                        )
                        .clickable { onOpenAttachment(attachment.url) }
                        .padding(10.dp),
                    ) {
                      Icon(
                        imageVector = LucideIcons.FileText,
                        contentDescription = "Document attachment",
                        tint = if (isMine) textColor else colors.colorAccent,
                        modifier = Modifier.size(22.dp),
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = attachment.fileName?.takeIf { it.isNotBlank() } ?: "Document",
                          style = MaterialTheme.typography.labelMedium,
                          color = textColor,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = buildString {
                            append("Tap to open")
                            attachment.sizeBytes?.takeIf { it > 0 }?.let {
                              append(" • ")
                              append(formatFileSize(it))
                            }
                          },
                          style = MaterialTheme.typography.labelSmall,
                          color = textColor.copy(alpha = 0.78f),
                        )
                      }
                      Icon(
                        imageVector = LucideIcons.Download,
                        contentDescription = "Open document",
                        tint = textColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
                if (index < attachments.lastIndex || message.text.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                }
              }

              if (message.text.isNotBlank() || attachments.isEmpty()) {
                Text(
                  text = TimeUtils.formatMentions(message.text),
                  style = MaterialTheme.typography.bodyMedium,
                  color = textColor,
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
              ) {
                Text(
                  text = TimeUtils.relativeShort(message.createdAt),
                  style = MaterialTheme.typography.labelSmall,
                  color = if (isMine) textColor.copy(alpha = 0.78f) else colors.colorTextTertiary,
                )
                if (isMine) {
                  Spacer(modifier = Modifier.width(4.dp))
                  when (message.deliveryStatus) {
                    "sending" -> Icon(
                      imageVector = LucideIcons.Clock,
                      contentDescription = "Sending",
                      tint = textColor.copy(alpha = 0.8f),
                      modifier = Modifier.size(13.dp),
                    )
                    "failed" -> {
                      Icon(
                        imageVector = LucideIcons.AlertCircle,
                        contentDescription = "Failed, tap to retry",
                        tint = colors.colorWarning,
                        modifier = Modifier.size(14.dp),
                      )
                      Spacer(modifier = Modifier.width(3.dp))
                      Text("Retry", style = MaterialTheme.typography.labelSmall, color = colors.colorWarning)
                    }
                    else -> Icon(
                      imageVector = LucideIcons.CheckCheck,
                      contentDescription = if (message.readByRecipient) "Read" else "Sent",
                      tint = if (message.readByRecipient) textColor else textColor.copy(alpha = 0.75f),
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
              }
            }
          }

          DropdownMenu(
            expanded = bubbleMenuExpanded,
            onDismissRequest = { bubbleMenuExpanded = false },
            modifier = Modifier.background(colors.colorSurfaceElevated),
          ) {
            DropdownMenuItem(
              leadingIcon = { Icon(LucideIcons.CornerUpLeft, contentDescription = null, modifier = Modifier.size(16.dp)) },
              text = { Text("Reply") },
              onClick = {
                bubbleMenuExpanded = false
                onReply()
              },
            )
            DropdownMenuItem(
              leadingIcon = { Icon(LucideIcons.SmilePlus, contentDescription = null, modifier = Modifier.size(16.dp)) },
              text = { Text("React") },
              onClick = {
                bubbleMenuExpanded = false
                showReactionPicker = true
              },
            )
            DropdownMenuItem(
              leadingIcon = { Icon(LucideIcons.Info, contentDescription = null, modifier = Modifier.size(16.dp)) },
              text = { Text("Message info") },
              onClick = {
                bubbleMenuExpanded = false
                onOpenInfo()
              },
            )
          }
        }

        if (!isMine) {
          Spacer(modifier = Modifier.width(4.dp))
          IconButton(
            onClick = { showReactionPicker = !showReactionPicker },
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = LucideIcons.SmilePlus,
              contentDescription = "React to message",
              tint = colors.colorTextTertiary,
              modifier = Modifier.size(15.dp),
            )
          }
        }
      }
    }

    if (reactions.isNotEmpty() || showReactionPicker) {
      Spacer(modifier = Modifier.height(4.dp))
      ReactionBar(
        reactions = reactions,
        pickerVisible = showReactionPicker,
        onTogglePicker = { showReactionPicker = !showReactionPicker },
        onSelectEmoji = onToggleReaction,
        showAddButton = reactions.isNotEmpty(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        testTagPrefix = "msg_reaction_${message.localId}",
      )
    }
  }
}
