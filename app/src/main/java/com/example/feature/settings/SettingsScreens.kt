package com.example.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.common.ThemeMode
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereInlineError
import com.example.core.designsystem.DevSphereSkeletonCard
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme

@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  sessionMetadata: AuthSessionMetadata?,
  onBack: () -> Unit,
  onOpenNotificationsPrefs: () -> Unit,
  onOpenSessions: () -> Unit,
  onOpenSupport: () -> Unit,
  onOpenAssistant: () -> Unit,
  onOpenLegal: () -> Unit,
  onSignedOut: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val settings by viewModel.userSettings.collectAsStateWithLifecycle()
  val pendingCount by viewModel.pendingOutboxCount.collectAsStateWithLifecycle()
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  var showAboutDialog by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "Settings", onBackClick = onBack)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier = Modifier
          .widthIn(max = 640.dp)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text("Appearance & Accessibility", style = MaterialTheme.typography.titleSmall, color = colors.colorTextSecondary)
        DevSphereCard {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Theme", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(
                ThemeMode.SYSTEM to "System",
                ThemeMode.LIGHT to "Light",
                ThemeMode.DARK to "Dark",
              ).forEach { (mode, label) ->
                DevSphereChip(
                  label = label,
                  selected = settings.themeMode == mode,
                  onClick = { viewModel.setThemeMode(mode) },
                  modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}"),
                )
              }
            }
            HorizontalDivider(color = colors.colorDivider)
            SettingsSwitchRow(
              title = "Reduce Transparency",
              subtitle = "Replace Liquid Glass bottom bar translucency with solid high-contrast surfaces",
              checked = settings.reduceTransparency,
              onCheckedChange = viewModel::setReduceTransparency,
              tag = "settings_reduce_transparency_switch",
            )
            HorizontalDivider(color = colors.colorDivider)
            SettingsSwitchRow(
              title = "Reduce Motion",
              subtitle = "Minimize non-essential transitions across screens",
              checked = settings.reduceMotion,
              onCheckedChange = viewModel::setReduceMotion,
              tag = "settings_reduce_motion_switch",
            )
            HorizontalDivider(color = colors.colorDivider)
            SettingsSwitchRow(
              title = "Data Saver",
              subtitle = "Load compressed thumbnails and reduce background preloading",
              checked = settings.dataSaver,
              onCheckedChange = viewModel::setDataSaver,
              tag = "settings_data_saver_switch",
            )
          }
        }

        Text("Tools & Account", style = MaterialTheme.typography.titleSmall, color = colors.colorTextSecondary)
        DevSphereCard {
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingsNavRow(
              icon = LucideIcons.Sparkles,
              title = "DevSphere AI",
              subtitle = "Your coding and technology partner",
              onClick = onOpenAssistant,
            )
            HorizontalDivider(color = colors.colorDivider)
            SettingsNavRow(
              icon = LucideIcons.Heart,
              title = "Support the App",
              subtitle = "Voluntary ZMW contributions & receipts",
              onClick = onOpenSupport,
            )
            if (sessionMetadata != null) {
              HorizontalDivider(color = colors.colorDivider)
              SettingsNavRow(
                icon = LucideIcons.Bell,
                title = "Notification Preferences",
                subtitle = "Push categories, quiet hours & message previews",
                onClick = onOpenNotificationsPrefs,
              )
              HorizontalDivider(color = colors.colorDivider)
              SettingsNavRow(
                icon = LucideIcons.Smartphone,
                title = "Active Sessions",
                subtitle = "Inspect and revoke signed-in devices",
                onClick = onOpenSessions,
              )
            }
            HorizontalDivider(color = colors.colorDivider)
            SettingsNavRow(
              icon = LucideIcons.Scale,
              title = "Legal, Terms & Privacy",
              subtitle = "Review platform terms and privacy policies",
              onClick = onOpenLegal,
            )
            HorizontalDivider(color = colors.colorDivider)
            SettingsNavRow(
              icon = LucideIcons.Sparkles,
              title = "About DevSphere",
              subtitle = "Platform overview and product lineage",
              onClick = { showAboutDialog = true },
            )
          }
        }

  if (showAboutDialog) {
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      title = { Text("About DevSphere", color = colors.colorTextPrimary) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            text = "DevSphere is a production-grade developer social network and project workflow management platform. It empowers engineers with real-time collaboration, offline-first Room & WorkManager synchronization, smart Gemini AI code assistance, developer profiles, community discussions, and direct messaging.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.colorTextPrimary,
          )
          Text(
            text = "A Tech Generative Universe Product",
            style = MaterialTheme.typography.titleSmall,
            color = colors.colorAccent,
          )
        }
      },
      confirmButton = {
        androidx.compose.material3.TextButton(onClick = { showAboutDialog = false }) {
          Text("Close", color = colors.colorAccent)
        }
      },
      containerColor = colors.colorSurfaceElevated,
    )
  }

        Text("Offline Sync & Storage", style = MaterialTheme.typography.titleSmall, color = colors.colorTextSecondary)
        DevSphereCard {
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            SettingsNavRow(
              icon = LucideIcons.RefreshCw,
              title = "Pending Outbox Sync ($pendingCount queued)",
              subtitle = "Tap to trigger WorkManager replay when online",
              onClick = { viewModel.syncPendingNow(onShowMessage) },
            )
            HorizontalDivider(color = colors.colorDivider)
            SettingsNavRow(
              icon = LucideIcons.Eraser,
              title = "Clear Local Cache",
              subtitle = "Evict cached feeds while keeping your session",
              onClick = { viewModel.clearCachedContent(onShowMessage) },
            )
          }
        }

        if (sessionMetadata != null) {
          OutlinedButton(
            onClick = { viewModel.logout(onSignedOut) },
            enabled = !uiState.loggingOut,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("settings_logout_btn"),
          ) {
            Icon(LucideIcons.LogOut, contentDescription = null, tint = colors.colorError)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign Out", color = colors.colorError)
          }
        }

        Text(
          text = "DevSphere v${BuildConfig.VERSION_NAME} · API ${BuildConfig.API_BASE_URL}",
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorTextTertiary,
          modifier = Modifier.padding(vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  tag: String,
) {
  val colors = DevSphereTheme.colors
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
  }
}

@Composable
private fun SettingsNavRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
    }
    Icon(LucideIcons.ChevronRight, contentDescription = null, tint = colors.colorTextTertiary)
  }
}

@Composable
fun ActiveSessionsScreen(
  viewModel: SettingsViewModel,
  onBack: () -> Unit,
  onSignedOut: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  LaunchedEffect(Unit) { viewModel.loadSessions() }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "Active Sessions", onBackClick = onBack)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      state.errorMessage?.let { msg ->
        item { DevSphereInlineError(message = msg, onRetry = viewModel::loadSessions) }
      }
      if (state.loadingSessions && state.sessions.isEmpty()) {
        items(3) { DevSphereSkeletonCard() }
      } else if (state.sessions.isEmpty()) {
        item {
          DevSphereEmptyState(
            icon = LucideIcons.Smartphone,
            title = "No active sessions reported",
            message = "Signed-in devices and session timestamps appear here.",
          )
        }
      } else {
        items(state.sessions, key = { it.id }) { session ->
          DevSphereCard {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(LucideIcons.Smartphone, contentDescription = null, tint = colors.colorAccent)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = session.deviceName.ifBlank { session.platform },
                  style = MaterialTheme.typography.titleSmall,
                  color = colors.colorTextPrimary,
                )
                Text(
                  text = if (session.current) "Current session" else "Last seen ${session.lastSeenAt ?: "recently"}",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (session.current) colors.colorSuccess else colors.colorTextSecondary,
                )
              }
              if (!session.current) {
                OutlinedButton(
                  onClick = { viewModel.revokeSession(session.id, onShowMessage) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Text("Revoke", color = colors.colorError)
                }
              }
            }
          }
        }
      }

      item {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = { viewModel.logoutAll(onSignedOut, onShowMessage) },
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sessions_logout_all_btn"),
        ) {
          Text("Sign Out All Devices", color = colors.colorError)
        }
      }
    }
  }
}

@Composable
fun LegalDocumentsScreen(
  viewModel: SettingsViewModel,
  onBack: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors

  LaunchedEffect(Unit) { viewModel.loadLegalDocuments() }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding(),
  ) {
    DevSphereTopBar(title = "Legal & Policies", onBackClick = onBack)

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      state.errorMessage?.let { msg ->
        item { DevSphereInlineError(message = msg, onRetry = viewModel::loadLegalDocuments) }
      }
      if (state.loadingLegal && state.legalDocuments.isEmpty()) {
        items(2) { DevSphereSkeletonCard() }
      } else if (state.legalDocuments.isEmpty()) {
        item {
          DevSphereCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Terms of Service & Privacy Policy", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
              Text(
                text = "DevSphere authenticates accounts using Firebase Authentication and routes all API requests over HTTPS through devsphereio.netlify.app using short-lived Firebase ID tokens. Voluntary support payments are processed in ZMW by the server via Lipila.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.colorTextSecondary,
              )
            }
          }
        }
      } else {
        items(state.legalDocuments, key = { it.id.ifBlank { it.title } }) { doc ->
          DevSphereCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(doc.title, style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
              doc.version?.let {
                Text("Version $it · Updated ${doc.updatedAt ?: ""}", style = MaterialTheme.typography.labelSmall, color = colors.colorTextTertiary)
              }
              Text(doc.content, style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
            }
          }
        }
      }
    }
  }
}
