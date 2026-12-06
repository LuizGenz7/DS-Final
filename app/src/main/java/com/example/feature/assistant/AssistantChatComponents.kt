package com.example.feature.assistant

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.TimeUtils
import com.example.core.database.AssistantConversationEntity
import com.example.core.database.AssistantMessageEntity
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.MarkdownAssistantContent
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AssistantMessageBubble(
  message: AssistantMessageEntity,
  palette: DevSphereAiPalette,
  isLatestAssistant: Boolean,
  isStreaming: Boolean,
  onCopyResponse: () -> Unit,
  onCopyCodeNotice: () -> Unit,
  onFeedback: (String) -> Unit,
  onRegenerate: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isUser = message.role == "user"
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  var copiedFullResponse by remember(message.id) { mutableStateOf(false) }

  if (isUser) {
    val parsedPrompt = remember(message.content) {
      AssistantPromptFormatter.parseStoredPrompt(message.content)
    }
    Column(
      modifier = modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.End,
    ) {
      Surface(
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
        color = palette.primaryAccent.copy(alpha = if (palette.isDark) 0.18f else 0.12f),
        modifier = Modifier
          .widthIn(max = 520.dp)
          .border(
            width = 1.dp,
            color = palette.primaryAccent.copy(alpha = 0.35f),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
          ),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          if (parsedPrompt.mode != null && parsedPrompt.mode != AssistantMode.ASK) {
            Row(
              modifier = Modifier
                .padding(bottom = 5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.surfaceElevated.copy(alpha = 0.75f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = parsedPrompt.mode.icon,
                contentDescription = null,
                tint = palette.primaryAccent,
                modifier = Modifier.size(11.dp),
              )
              Text(
                text = parsedPrompt.mode.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.primaryAccent,
              )
            }
          }
          SelectionContainer {
            Text(
              text = parsedPrompt.cleanText,
              style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
              color = palette.textMain,
            )
          }
          if (message.createdAt.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = TimeUtils.formatRelativeTime(message.createdAt),
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = palette.textMuted,
              modifier = Modifier.align(Alignment.End),
            )
          }
        }
      }
    }
  } else {
    val cardShape = RoundedCornerShape(18.dp)
    Surface(
      modifier = modifier
        .fillMaxWidth()
        .clip(cardShape)
        .border(1.dp, palette.border, cardShape),
      shape = cardShape,
      color = palette.surfaceElevated,
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(
              modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.primaryAccent.copy(alpha = if (palette.isDark) 0.2f else 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = LucideIcons.Terminal,
                contentDescription = null,
                tint = palette.primaryAccent,
                modifier = Modifier.size(13.dp),
              )
            }
            Text(
              text = "DevSphere AI",
              style = MaterialTheme.typography.labelLarge,
              color = palette.textMain,
            )
          }
          if (message.createdAt.isNotBlank()) {
            Text(
              text = TimeUtils.formatRelativeTime(message.createdAt),
              style = MaterialTheme.typography.labelSmall,
              color = palette.textMuted,
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        MarkdownAssistantContent(
          markdown = message.content,
          onCodeCopied = onCopyCodeNotice,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Message actions toolbar: Copy response, Helpful, Not Helpful, Regenerate
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .clickable {
                clipboard.setText(AnnotatedString(message.content))
                copiedFullResponse = true
                onCopyResponse()
                scope.launch {
                  delay(1600)
                  copiedFullResponse = false
                }
              }
              .padding(horizontal = 8.dp, vertical = 6.dp)
              .testTag("assistant_copy_msg_${message.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = if (copiedFullResponse) LucideIcons.Check else LucideIcons.Copy,
              contentDescription = "Copy response",
              tint = if (copiedFullResponse) palette.success else palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = if (copiedFullResponse) "Copied" else "Copy",
              style = MaterialTheme.typography.labelSmall,
              color = if (copiedFullResponse) palette.success else palette.textSecondary,
            )
          }

          val isHelpful = message.feedback == "helpful"
          val isNotHelpful = message.feedback == "not_helpful"

          IconButton(
            onClick = { onFeedback("helpful") },
            modifier = Modifier
              .size(38.dp)
              .minimumInteractiveComponentSize()
              .testTag("assistant_helpful_${message.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.ThumbsUp,
              contentDescription = "Helpful",
              tint = if (isHelpful) palette.success else palette.textSecondary,
              modifier = Modifier.size(16.dp),
            )
          }

          IconButton(
            onClick = { onFeedback("not_helpful") },
            modifier = Modifier
              .size(38.dp)
              .minimumInteractiveComponentSize()
              .testTag("assistant_not_helpful_${message.id}"),
          ) {
            Icon(
              imageVector = LucideIcons.ThumbsDown,
              contentDescription = "Not helpful",
              tint = if (isNotHelpful) palette.error else palette.textSecondary,
              modifier = Modifier.size(16.dp),
            )
          }

          if (isLatestAssistant && !message.id.startsWith("ast_") && !isStreaming) {
            Spacer(modifier = Modifier.weight(1f))
            Row(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRegenerate)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("assistant_regenerate_btn"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = LucideIcons.RefreshCw,
                contentDescription = "Regenerate response",
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "Regenerate",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun AssistantThinkingCard(
  palette: DevSphereAiPalette,
  streamingPreview: String,
  onCopyCodeNotice: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "thinking_pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 0.35f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 700),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pulse_alpha",
  )

  val cardShape = RoundedCornerShape(18.dp)
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(cardShape)
      .border(1.dp, palette.primaryAccent.copy(alpha = 0.35f), cardShape),
    shape = cardShape,
    color = palette.surfaceElevated,
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .size(9.dp)
              .alpha(pulseAlpha)
              .clip(CircleShape)
              .background(palette.cyanAccent),
          )
          Text(
            text = if (streamingPreview.isBlank()) "Thinking through your code…" else "Preparing an answer…",
            style = MaterialTheme.typography.labelMedium,
            color = palette.primaryAccent,
          )
        }
        TextButton(
          onClick = onStop,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        ) {
          Text("Stop", style = MaterialTheme.typography.labelSmall, color = palette.error)
        }
      }

      if (streamingPreview.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        MarkdownAssistantContent(
          markdown = streamingPreview,
          onCodeCopied = onCopyCodeNotice,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationHistorySheet(
  palette: DevSphereAiPalette,
  conversations: List<AssistantConversationEntity>,
  activeConversationId: String?,
  searchQuery: String,
  isLoading: Boolean,
  errorMessage: String?,
  onSearchChange: (String) -> Unit,
  onSelectConversation: (String) -> Unit,
  onStartNewChat: () -> Unit,
  onRequestRename: (AssistantConversationEntity) -> Unit,
  onRequestDelete: (AssistantConversationEntity) -> Unit,
  onRetryLoad: () -> Unit,
  onDismiss: () -> Unit,
) {
  val grouped = remember(conversations, searchQuery) {
    groupAndFilterConversations(conversations, searchQuery)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 280.dp, max = 560.dp)
        .padding(horizontal = 16.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Conversation History",
          style = MaterialTheme.typography.titleLarge,
          color = palette.textMain,
        )
        TextButton(
          onClick = {
            onStartNewChat()
            onDismiss()
          },
        ) {
          Icon(LucideIcons.Plus, contentDescription = null, tint = palette.primaryAccent, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("New chat", color = palette.primaryAccent)
        }
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text("Search conversations…", color = palette.textMuted) },
        leadingIcon = { Icon(LucideIcons.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp)) },
        trailingIcon = if (searchQuery.isNotEmpty()) {
          {
            IconButton(onClick = { onSearchChange("") }) {
              Icon(LucideIcons.X, contentDescription = "Clear search", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
            }
          }
        } else null,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("history_search_input"),
      )

      if (errorMessage != null) {
        DevSphereInlineError(message = errorMessage, onRetry = onRetryLoad)
      }

      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        when {
          isLoading && conversations.isEmpty() -> {
            items(3) {
              DevSphereSkeletonCard()
            }
          }
          grouped.isEmpty() -> {
            item {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 28.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = LucideIcons.Terminal,
                  contentDescription = null,
                  tint = palette.primaryAccent,
                  modifier = Modifier.size(32.dp),
                )
                Text(
                  text = if (searchQuery.isBlank()) "No conversations yet" else "No matching conversations",
                  style = MaterialTheme.typography.titleMedium,
                  color = palette.textMain,
                )
                Text(
                  text = if (searchQuery.isBlank()) {
                    "Start a coding session or pick a starter template to build with DevSphere AI."
                  } else {
                    "Try searching for a different keyword or topic."
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.textSecondary,
                )
                if (searchQuery.isBlank()) {
                  Button(
                    onClick = {
                      onStartNewChat()
                      onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                      containerColor = palette.primaryAccent,
                      contentColor = Color.White,
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Text("Start coding")
                  }
                }
              }
            }
          }
          else -> {
            grouped.forEach { group ->
              item(key = "header_${group.label}") {
                Text(
                  text = group.label,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = palette.textMuted,
                  modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
              }
              items(group.items, key = { it.id }) { conv ->
                val isActive = conv.id == activeConversationId
                val itemShape = RoundedCornerShape(14.dp)
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(itemShape)
                    .background(
                      if (isActive) palette.primaryAccent.copy(alpha = 0.14f) else palette.surfaceSecondary,
                    )
                    .border(
                      width = 1.dp,
                      color = if (isActive) palette.primaryAccent else palette.border,
                      shape = itemShape,
                    )
                    .clickable {
                      onSelectConversation(conv.id)
                      onDismiss()
                    }
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                    .testTag("history_item_${conv.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(
                        text = conv.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textMain,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                      )
                      if (conv.updatedAt.isNotBlank()) {
                        Text(
                          text = "· ${TimeUtils.formatRelativeTime(conv.updatedAt)}",
                          style = MaterialTheme.typography.labelSmall,
                          color = palette.textMuted,
                        )
                      }
                    }
                    conv.lastMessagePreview?.takeIf { it.isNotBlank() }?.let { preview ->
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = AssistantPromptFormatter.parseStoredPrompt(preview).cleanText,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  IconButton(
                    onClick = { onRequestRename(conv) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = LucideIcons.Pencil,
                      contentDescription = "Rename conversation",
                      tint = palette.textSecondary,
                      modifier = Modifier.size(16.dp),
                    )
                  }
                  IconButton(
                    onClick = { onRequestDelete(conv) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(
                      imageVector = LucideIcons.Trash2,
                      contentDescription = "Delete conversation",
                      tint = palette.textMuted,
                      modifier = Modifier.size(16.dp),
                    )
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
fun RenameConversationDialog(
  initialTitle: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var title by remember(initialTitle) { mutableStateOf(initialTitle) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Rename Conversation") },
    text = {
      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Title") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(title) },
        enabled = title.isNotBlank(),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

@Composable
fun DeleteConversationDialog(
  conversationTitle: String,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Delete Conversation?") },
    text = {
      Text("Are you sure you want to permanently delete \"$conversationTitle\"? This cannot be undone.")
    },
    confirmButton = {
      TextButton(onClick = onConfirm) {
        Text("Delete", color = MaterialTheme.colorScheme.error)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
