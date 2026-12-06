package com.example.feature.notifications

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.TimeUtils
import com.example.core.database.NotificationEntity
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.notifications.DeepLinkDestination
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
  viewModel: NotificationsViewModel,
  isOnline: Boolean,
  onBack: () -> Unit,
  onOpenPreferences: () -> Unit,
  onNavigateTarget: (DeepLinkDestination) -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val listState = rememberLazyListState()
  val isScrolled by remember {
    derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
  }

  val grouped = remember(notifications) {
    notifications.groupBy { TimeUtils.formatNotificationGroup(it.createdAt) }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(
      title = "Notifications",
      isScrolled = isScrolled,
      onBackClick = onBack,
      actions = {
        IconButton(
          onClick = { viewModel.markAllRead(onShowMessage) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("notifications_mark_all_btn"),
        ) {
          Icon(LucideIcons.CheckCheck, contentDescription = "Mark all read", tint = colors.colorTextPrimary)
        }
        IconButton(
          onClick = onOpenPreferences,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("notifications_prefs_btn"),
        ) {
          Icon(LucideIcons.SlidersHorizontal, contentDescription = "Notification preferences", tint = colors.colorTextPrimary)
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
      ) {
        state.errorMessage?.let { msg ->
          item { DevSphereInlineError(message = msg, onRetry = viewModel::refresh) }
        }

        if (state.refreshing && notifications.isEmpty()) {
          items(4) { DevSphereSkeletonCard() }
        } else if (notifications.isEmpty()) {
          item {
            DevSphereEmptyState(
              icon = LucideIcons.Bell,
              title = "All caught up",
              message = "Likes, replies, follow requests, project invites, and message alerts will show up here.",
            )
          }
        } else {
          listOf("Today", "Earlier", "Older").forEach { section ->
            val itemsInSection = grouped[section].orEmpty()
            if (itemsInSection.isNotEmpty()) {
              item(key = "header_$section") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                  Text(
                    text = section,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.colorTextSecondary,
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(vertical = 4.dp),
                  )
                }
              }
              items(itemsInSection, key = { it.localKey }) { item ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                  NotificationRowCard(
                    item = item,
                    onClick = { viewModel.openNotification(item, onNavigateTarget) },
                    onDismiss = { viewModel.deleteNotification(item.id, onShowMessage) },
                    modifier = Modifier.widthIn(max = 680.dp),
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

@Composable
private fun NotificationRowCard(
  item: NotificationEntity,
  onClick: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val unread = item.readAt.isNullOrBlank()

  DevSphereCard(
    onClick = onClick,
    modifier = modifier.testTag("notification_card_${item.id}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(if (unread) colors.colorAccentContainer.copy(alpha = 0.28f) else colors.colorSurface)
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DevSphereAvatar(
        imageUrl = item.actorAvatarUrl,
        displayName = item.actorUsername ?: item.title,
        size = 40.dp,
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (unread) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.colorAccent),
            )
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.colorTextPrimary,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = TimeUtils.relativeShort(item.createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextTertiary,
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = item.body,
          style = MaterialTheme.typography.bodySmall,
          color = colors.colorTextSecondary,
        )
      }
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = LucideIcons.Trash2,
          contentDescription = "Dismiss notification",
          tint = colors.colorTextTertiary,
        )
      }
    }
  }
}

@Composable
fun NotificationPreferencesScreen(
  viewModel: NotificationsViewModel,
  onBack: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val prefs = state.preferences

  LaunchedEffect(Unit) {
    viewModel.loadPreferences()
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "Notification Settings", onBackClick = onBack)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        DevSphereCard {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PreferenceSwitchRow(
              title = "Push Notifications",
              subtitle = "Deliver alerts through Firebase Cloud Messaging",
              checked = prefs.pushEnabled,
              onCheckedChange = { viewModel.updatePreferences(prefs.copy(pushEnabled = it), onShowMessage) },
            )
            HorizontalDivider(color = colors.colorDivider)
            PreferenceSwitchRow(
              title = "In-App Alerts",
              subtitle = "Keep activity grouped inside your Notifications inbox",
              checked = prefs.inAppEnabled,
              onCheckedChange = { viewModel.updatePreferences(prefs.copy(inAppEnabled = it), onShowMessage) },
            )
            HorizontalDivider(color = colors.colorDivider)
            PreferenceSwitchRow(
              title = "Quiet Hours (${prefs.quietHours?.start ?: "22:00"} – ${prefs.quietHours?.end ?: "07:00"})",
              subtitle = "Pause push delivery overnight",
              checked = prefs.quietHours?.enabled ?: false,
              onCheckedChange = { enabled ->
                val qh = (prefs.quietHours ?: com.example.core.network.QuietHoursDto()).copy(enabled = enabled)
                viewModel.updatePreferences(prefs.copy(quietHours = qh), onShowMessage)
              },
            )
            HorizontalDivider(color = colors.colorDivider)
            PreferenceSwitchRow(
              title = "Hide Sensitive Message Previews",
              subtitle = "Display sender name without message text in push notifications",
              checked = prefs.messagePreview == "hide",
              onCheckedChange = { hide ->
                viewModel.updatePreferences(
                  prefs.copy(messagePreview = if (hide) "hide" else "show"),
                  onShowMessage,
                )
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PreferenceSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val colors = DevSphereTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
