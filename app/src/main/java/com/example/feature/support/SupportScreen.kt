package com.example.feature.support

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.TimeUtils
import com.example.core.designsystem.DevSphereAvatar
import com.example.core.designsystem.DevSphereCard
import com.example.core.designsystem.DevSphereChip
import com.example.core.designsystem.DevSphereEmptyState
import com.example.core.designsystem.DevSphereTopBar
import com.example.core.designsystem.LucideIcons
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.PrimaryActionButton
import com.example.core.security.AuthSessionMetadata
import com.example.ui.theme.DevSphereTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportScreen(
  viewModel: SupportViewModel,
  initialContributionId: String? = null,
  sessionMetadata: AuthSessionMetadata?,
  isOnline: Boolean,
  onBack: () -> Unit,
  onRequireAuth: () -> Unit,
  onShowMessage: (String) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val history by viewModel.history.collectAsStateWithLifecycle()
  val colors = DevSphereTheme.colors
  val uriHandler = LocalUriHandler.current
  @Suppress("DEPRECATION")
  val clipboardManager = LocalClipboardManager.current
  val appReceivingPhone = state.config.recipientPhoneNumber?.takeIf { it.isNotBlank() }
    ?: state.config.appPhoneNumber?.takeIf { it.isNotBlank() }

  LaunchedEffect(initialContributionId) {
    if (!initialContributionId.isNullOrBlank()) {
      viewModel.loadContributionById(initialContributionId)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(colors.colorBackground)
      .navigationBarsPadding()
      .imePadding(),
  ) {
    DevSphereTopBar(title = "Support DevSphere", onBackClick = onBack)
    OfflineStatusBanner(visible = !isOnline)

    if (sessionMetadata == null) {
      DevSphereEmptyState(
        icon = LucideIcons.Lock,
        title = "Voluntary App Support",
        message = "Sign in to contribute in ZMW via Lipila and view your supporter receipts.",
        actionLabel = "Sign In",
        onAction = onRequireAuth,
      )
      return
    }

    LazyColumn(
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.fillMaxSize(),
    ) {
      item {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          DevSphereCard(modifier = Modifier.widthIn(max = 620.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(LucideIcons.Heart, contentDescription = null, tint = colors.colorAccent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "Voluntary Support (ZMW)",
                  style = MaterialTheme.typography.titleLarge,
                  color = colors.colorTextPrimary,
                )
              }
              Text(
                text = state.config.disclosureText
                  ?: "Contributions help sustain DevSphere hosting and developer tooling. All contributions are voluntary and processed securely in Zambian Kwacha (ZMW) via Lipila.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.colorTextSecondary,
              )

              Text("Select Amount (ZMW)", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val presets = state.config.presetsMinor.ifEmpty {
                  listOf(1000L, 2500L, 5000L, 10000L, 25000L, 50000L)
                }
                presets.forEach { preset ->
                  DevSphereChip(
                    label = TimeUtils.formatZmwMinor(preset),
                    selected = state.customKwachaInput.isBlank() && state.selectedAmountMinor == preset,
                    onClick = { viewModel.selectPreset(preset) },
                    modifier = Modifier.testTag("support_preset_$preset"),
                  )
                }
              }

              OutlinedTextField(
                value = state.customKwachaInput,
                onValueChange = viewModel::updateCustomKwacha,
                label = { Text("Custom Amount (ZMW)") },
                placeholder = { Text("e.g. 75") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("support_custom_amount_input"),
              )

              OutlinedTextField(
                value = state.phoneNumber,
                onValueChange = viewModel::updatePhoneNumber,
                label = { Text("Your Mobile Money Number") },
                placeholder = { Text("e.g. 0977123456 or +260977123456") },
                leadingIcon = {
                  Icon(LucideIcons.Smartphone, contentDescription = null, tint = colors.colorAccent)
                },
                supportingText = {
                  Text(
                    text = "Supported: ${state.config.supportedNetworks.joinToString(", ")}. You will receive a mobile money prompt to pay DevSphere.",
                  )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("support_phone_input"),
              )

              appReceivingPhone?.let { appPhone ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.colorSurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                  Icon(LucideIcons.Smartphone, contentDescription = null, tint = colors.colorAccent, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("App Receiving Number", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                    Text(appPhone, style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  }
                  IconButton(
                    onClick = {
                      clipboardManager.setText(AnnotatedString(appPhone))
                      onShowMessage("App number copied")
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  ) {
                    Icon(LucideIcons.Copy, contentDescription = "Copy app phone number", tint = colors.colorAccent)
                  }
                }
              }

              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Contribute Anonymously", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  Text("Hide your name from public supporter acknowledgments", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                }
                Switch(checked = state.anonymous, onCheckedChange = viewModel::setAnonymous)
              }

              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Show Supporter Badge", style = MaterialTheme.typography.titleSmall, color = colors.colorTextPrimary)
                  Text("Display supporter badge on your profile when verified", style = MaterialTheme.typography.bodySmall, color = colors.colorTextSecondary)
                }
                Switch(checked = state.displaySupporterBadge, onCheckedChange = viewModel::setBadgeVisible)
              }

              state.errorMessage?.let { msg ->
                Text(text = msg, style = MaterialTheme.typography.bodySmall, color = colors.colorError)
              }

              if (!isOnline) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(LucideIcons.CloudOff, contentDescription = null, tint = colors.colorWarning, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Internet connection required to initiate a Lipila contribution.", style = MaterialTheme.typography.labelSmall, color = colors.colorWarning)
                }
              }

              PrimaryActionButton(
                text = "Send ${TimeUtils.formatZmwMinor(state.selectedAmountMinor)} via Lipila",
                loading = state.submitting,
                enabled = isOnline && state.config.enabled,
                onClick = { viewModel.submitContribution(onShowMessage) },
                modifier = Modifier.fillMaxWidth().testTag("support_submit_btn"),
              )
            }
          }
        }
      }

      state.activeContribution?.let { active ->
        item {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(modifier = Modifier.widthIn(max = 620.dp)) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = if (active.status.equals("successful", true)) LucideIcons.CheckCircle2 else LucideIcons.Receipt,
                    contentDescription = null,
                    tint = if (active.status.equals("successful", true)) colors.colorSuccess else colors.colorAccent,
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "Contribution ${active.status.replaceFirstChar { it.uppercase() }}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.colorTextPrimary,
                    modifier = Modifier.weight(1f),
                  )
                  if (state.polling) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  }
                }
                Text(
                  text = active.displayAmount ?: TimeUtils.formatZmwMinor(active.amountMinor),
                  style = MaterialTheme.typography.headlineSmall,
                  color = colors.colorAccent,
                )
                active.payerPhoneNumber?.takeIf { it.isNotBlank() }?.let { payer ->
                  Text("Your Number: $payer", style = MaterialTheme.typography.labelMedium, color = colors.colorTextSecondary)
                }
                (active.recipientPhoneNumber ?: appReceivingPhone)?.takeIf { it.isNotBlank() }?.let { appNum ->
                  Text("Pay To App Number: $appNum", style = MaterialTheme.typography.labelMedium, color = colors.colorAccent)
                }
                active.phonePrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
                  Text(prompt, style = MaterialTheme.typography.bodySmall, color = colors.colorAccent)
                }
                active.instructionsText?.takeIf { it.isNotBlank() && it != active.phonePrompt }?.let { instr ->
                  Text(instr, style = MaterialTheme.typography.bodySmall, color = colors.colorTextPrimary)
                }
                active.providerReference?.takeIf { it.isNotBlank() }?.let { ref ->
                  Text("Reference: $ref", style = MaterialTheme.typography.labelSmall, color = colors.colorTextSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  active.checkoutUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    OutlinedButton(
                      onClick = { runCatching { uriHandler.openUri(url) } },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Icon(LucideIcons.ExternalLink, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("Open Checkout")
                    }
                  }
                  OutlinedButton(
                    onClick = { viewModel.pollStatus(active.id, onShowMessage) },
                    enabled = isOnline && !state.polling,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("support_refresh_status_btn"),
                  ) {
                    Icon(LucideIcons.RefreshCw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check Status")
                  }
                  active.receiptUrl?.takeIf { it.isNotBlank() }?.let { rUrl ->
                    OutlinedButton(
                      onClick = { runCatching { uriHandler.openUri(rUrl) } },
                      modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                      Text("View Receipt")
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (history.isNotEmpty()) {
        item {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
              text = "My Contributions",
              style = MaterialTheme.typography.titleMedium,
              color = colors.colorTextPrimary,
              modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
            )
          }
        }
        items(history, key = { it.localKey }) { item ->
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(
              onClick = { viewModel.loadContributionById(item.id) },
              modifier = Modifier.widthIn(max = 620.dp),
            ) {
              Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.displayAmount ?: TimeUtils.formatZmwMinor(item.amountMinor),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.colorTextPrimary,
                  )
                  Text(
                    text = TimeUtils.relativeShort(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.colorTextSecondary,
                  )
                }
                DevSphereChip(
                  label = item.status.replaceFirstChar { it.uppercase() },
                  selected = item.status.equals("successful", true),
                )
              }
            }
          }
        }
      }

      if (state.publicSupporters.isNotEmpty()) {
        item {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DevSphereCard(modifier = Modifier.widthIn(max = 620.dp)) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Recent Supporters", style = MaterialTheme.typography.titleMedium, color = colors.colorTextPrimary)
                HorizontalDivider(color = colors.colorDivider)
                state.publicSupporters.take(10).forEach { sup ->
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    DevSphereAvatar(sup.avatarUrl, sup.displayName, size = 32.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(sup.displayName, style = MaterialTheme.typography.bodyMedium, color = colors.colorTextPrimary)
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
