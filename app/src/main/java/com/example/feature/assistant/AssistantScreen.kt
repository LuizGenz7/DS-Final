package com.example.feature.assistant

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.database.AssistantConversationEntity
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.security.AuthSessionMetadata
import kotlinx.coroutines.launch

@Composable
fun AssistantScreen(
  viewModel: AssistantViewModel,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  onBack: () -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val conversations by viewModel.conversations.collectAsStateWithLifecycle()
  val messages by viewModel.messages.collectAsStateWithLifecycle()
  val palette = rememberDevSphereAiPalette()
  val context = LocalContext.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  var historyOpen by remember { mutableStateOf(false) }
  var modeSheetOpen by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<AssistantConversationEntity?>(null) }
  var deleteTarget by remember { mutableStateOf<AssistantConversationEntity?>(null) }

  val attachmentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      viewModel.attachCodeFile(context, uri)
    }
  }

  val activeConversation = remember(conversations, state.activeConversationId) {
    conversations.firstOrNull { it.id == state.activeConversationId }
  }
  val hasActiveConversation = messages.isNotEmpty() || state.activeConversationId != null
  val canManageActiveConversation = state.activeConversationId?.let { !it.startsWith("temp_") } == true &&
    activeConversation != null

  val latestAssistantId = remember(messages) {
    messages.lastOrNull { it.role != "user" }?.id
  }

  val isNearBottom by remember {
    derivedStateOf {
      val layoutInfo = listState.layoutInfo
      val totalItems = layoutInfo.totalItemsCount
      if (totalItems == 0) {
        true
      } else {
        val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        lastVisible >= totalItems - 2
      }
    }
  }

  // Always jump to bottom when the user starts a new turn; stay anchored only when already near bottom.
  val lastMsg = messages.lastOrNull()
  LaunchedEffect(state.activeConversationId, messages.size) {
    if (messages.isNotEmpty() && (lastMsg?.role == "user" || isNearBottom)) {
      val targetIndex = messages.lastIndex + if (state.streaming) 1 else 0
      listState.animateScrollToItem(targetIndex.coerceAtLeast(0))
    }
  }

  LaunchedEffect(state.streaming, state.streamingPreview.length) {
    if (state.streaming && isNearBottom) {
      val targetIndex = messages.size
      listState.scrollToItem(targetIndex.coerceAtLeast(0))
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(palette.background),
  ) {
    DevSphereAiTopBar(
      palette = palette,
      activeConversationTitle = activeConversation?.title,
      hasActiveConversation = hasActiveConversation,
      canManageActiveConversation = canManageActiveConversation,
      isAuthenticated = sessionMetadata != null,
      onBack = onBack,
      onOpenHistory = {
        viewModel.refreshConversationsList()
        historyOpen = true
      },
      onNewChat = viewModel::startNewConversation,
      onRenameConversation = { activeConversation?.let { renameTarget = it } },
      onDeleteConversation = { activeConversation?.let { deleteTarget = it } },
    )

    OfflineStatusBanner(visible = !isOnline)

    if (sessionMetadata == null) {
      Box(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
      ) {
        DevSphereEmptyState(
          icon = LucideIcons.Terminal,
          title = "DevSphere AI",
          message = "Your coding and technology partner. Sign in to write code, debug errors, design systems, and analyze snippets.",
          actionLabel = "Sign In",
          onAction = onRequireAuth,
        )
      }
      return
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
          .fillMaxSize()
          .testTag("assistant_message_list"),
      ) {
        if (messages.isEmpty() && !state.streaming) {
          item(key = "ai_home_hero") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              DevSphereAiHero(
                palette = palette,
                usage = state.usage,
                modifier = Modifier.widthIn(max = 700.dp),
              )
            }
          }
          item(key = "ai_home_templates") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              StarterTemplatesSection(
                palette = palette,
                selectedCategory = state.selectedCategory,
                showAllTemplates = state.showAllTemplates,
                serverSuggestions = state.suggestions,
                onSelectCategory = viewModel::selectCategory,
                onToggleShowAll = viewModel::toggleShowAllTemplates,
                onSelectTemplate = viewModel::selectTemplate,
                onSelectServerSuggestion = { sug ->
                  viewModel.populateComposer(sug.prompt)
                },
                modifier = Modifier.widthIn(max = 700.dp),
              )
            }
          }
          item(key = "ai_home_bottom_spacer") {
            Spacer(modifier = Modifier.height(8.dp))
          }
        } else {
          items(messages, key = { it.localKey }) { msg ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              AssistantMessageBubble(
                message = msg,
                palette = palette,
                isLatestAssistant = msg.id == latestAssistantId,
                isStreaming = state.streaming,
                onCopyResponse = { onShowMessage("Response copied") },
                onCopyCodeNotice = { onShowMessage("Code copied to clipboard") },
                onFeedback = { rating -> viewModel.submitFeedback(msg.id, rating, onShowMessage) },
                onRegenerate = { viewModel.regenerate(msg.id, onShowMessage) },
                modifier = Modifier.widthIn(max = 700.dp),
              )
            }
          }

          if (state.streaming) {
            item(key = "streaming_thinking_card") {
              Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AssistantThinkingCard(
                  palette = palette,
                  streamingPreview = state.streamingPreview,
                  onCopyCodeNotice = { onShowMessage("Code copied to clipboard") },
                  onStop = viewModel::stopStreaming,
                  modifier = Modifier.widthIn(max = 700.dp),
                )
              }
            }
          }
        }
      }

      // Floating scroll-to-bottom affordance when user scrolls up in a long thread
      Box(
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 16.dp, bottom = 12.dp),
      ) {
        androidx.compose.animation.AnimatedVisibility(
          visible = messages.isNotEmpty() && !isNearBottom,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
        IconButton(
          onClick = {
            scope.launch {
              val targetIndex = messages.lastIndex + if (state.streaming) 1 else 0
              if (targetIndex >= 0) {
                listState.animateScrollToItem(targetIndex)
              }
            }
          },
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, CircleShape)
            .minimumInteractiveComponentSize()
            .testTag("assistant_scroll_bottom_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.ChevronDown,
            contentDescription = "Scroll to latest message",
            tint = palette.textMain,
            modifier = Modifier.size(18.dp),
          )
        }
        }
      }
    }

    state.errorMessage?.let { msg ->
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        AssistantErrorBanner(
          palette = palette,
          errorKind = state.errorKind,
          message = msg,
          usage = state.usage,
          canRetry = state.canRetryLastPrompt,
          onRetry = viewModel::retryLastPrompt,
          onDismiss = viewModel::dismissError,
          modifier = Modifier.widthIn(max = 700.dp),
        )
      }
    }

    AssistantComposer(
      palette = palette,
      value = state.composerText,
      selectedMode = state.selectedMode,
      attachedFile = state.attachedFile,
      attachmentError = state.attachmentError,
      isOnline = isOnline,
      isStreaming = state.streaming,
      onValueChange = viewModel::onComposerChange,
      onOpenModeSelector = { modeSheetOpen = true },
      onPickAttachment = { attachmentLauncher.launch(arrayOf("*/*")) },
      onClearAttachment = viewModel::clearAttachedFile,
      onDismissAttachmentError = viewModel::clearAttachmentError,
      onSend = { viewModel.sendPrompt() },
      onStopStreaming = viewModel::stopStreaming,
    )
  }

  if (modeSheetOpen) {
    AssistantModeSelectorSheet(
      palette = palette,
      selectedMode = state.selectedMode,
      onSelectMode = viewModel::selectMode,
      onDismiss = { modeSheetOpen = false },
    )
  }

  if (historyOpen) {
    ConversationHistorySheet(
      palette = palette,
      conversations = conversations,
      activeConversationId = state.activeConversationId,
      searchQuery = state.historySearchQuery,
      isLoading = state.conversationsLoading,
      errorMessage = state.conversationsError,
      onSearchChange = viewModel::updateHistorySearch,
      onSelectConversation = viewModel::selectConversation,
      onStartNewChat = viewModel::startNewConversation,
      onRequestRename = { conv -> renameTarget = conv },
      onRequestDelete = { conv -> deleteTarget = conv },
      onRetryLoad = viewModel::refreshConversationsList,
      onDismiss = { historyOpen = false },
    )
  }

  renameTarget?.let { target ->
    RenameConversationDialog(
      initialTitle = target.title,
      onDismiss = { renameTarget = null },
      onConfirm = { newTitle ->
        renameTarget = null
        viewModel.renameConversation(target.id, newTitle, onShowMessage)
      },
    )
  }

  deleteTarget?.let { target ->
    DeleteConversationDialog(
      conversationTitle = target.title,
      onDismiss = { deleteTarget = null },
      onConfirm = {
        deleteTarget = null
        viewModel.deleteConversation(target.id, onShowMessage)
      },
    )
  }
}
