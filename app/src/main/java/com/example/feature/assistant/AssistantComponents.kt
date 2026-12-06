package com.example.feature.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.TimeUtils
import com.example.core.designsystem.LucideIcons
import com.example.core.network.AiSuggestionDto
import com.example.core.network.AiUsageDto
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Immutable
data class DevSphereAiPalette(
  val isDark: Boolean,
  val background: Color,
  val surfaceElevated: Color,
  val surfaceSecondary: Color,
  val primaryAccent: Color,
  val secondaryAccent: Color,
  val cyanAccent: Color,
  val textMain: Color,
  val textSecondary: Color,
  val textMuted: Color,
  val success: Color,
  val warning: Color,
  val error: Color,
  val border: Color,
)

@Composable
fun rememberDevSphereAiPalette(): DevSphereAiPalette {
  val themeColors = DevSphereTheme.colors
  return remember(themeColors.isDark) {
    if (themeColors.isDark) {
      DevSphereAiPalette(
        isDark = true,
        background = Color(0xFF0B1020),
        surfaceElevated = Color(0xFF121A2B),
        surfaceSecondary = Color(0xFF192438),
        primaryAccent = Color(0xFF4F8CFF),
        secondaryAccent = Color(0xFF8B5CF6),
        cyanAccent = Color(0xFF22D3EE),
        textMain = Color(0xFFF4F7FB),
        textSecondary = Color(0xFFA8B3C7),
        textMuted = Color(0xFF73819A),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFEF4444),
        border = Color(0xFF23304A),
      )
    } else {
      DevSphereAiPalette(
        isDark = false,
        background = themeColors.colorBackground,
        surfaceElevated = themeColors.colorSurface,
        surfaceSecondary = themeColors.colorSurfaceElevated,
        primaryAccent = Color(0xFF3B5BDB),
        secondaryAccent = Color(0xFF7C3AED),
        cyanAccent = Color(0xFF0891B2),
        textMain = themeColors.colorTextPrimary,
        textSecondary = themeColors.colorTextSecondary,
        textMuted = themeColors.colorTextTertiary,
        success = themeColors.colorSuccess,
        warning = themeColors.colorWarning,
        error = themeColors.colorError,
        border = themeColors.colorDivider,
      )
    }
  }
}

@Composable
fun DevSphereAiTopBar(
  palette: DevSphereAiPalette,
  activeConversationTitle: String?,
  hasActiveConversation: Boolean,
  canManageActiveConversation: Boolean,
  isAuthenticated: Boolean,
  onBack: () -> Unit,
  onOpenHistory: () -> Unit,
  onNewChat: () -> Unit,
  onRenameConversation: () -> Unit,
  onDeleteConversation: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(palette.surfaceElevated),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .heightIn(min = 58.dp)
        .padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onBack,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("top_bar_back"),
      ) {
        Icon(
          imageVector = LucideIcons.ArrowLeft,
          contentDescription = "Back",
          tint = palette.textMain,
        )
      }

      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(palette.primaryAccent, palette.secondaryAccent),
            ),
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = LucideIcons.Terminal,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
      }

      Spacer(modifier = Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = if (hasActiveConversation && !activeConversationTitle.isNullOrBlank()) {
              activeConversationTitle
            } else {
              "DevSphere AI"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textMain,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(palette.primaryAccent.copy(alpha = if (palette.isDark) 0.18f else 0.12f))
              .border(1.dp, palette.primaryAccent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = "Gemini",
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
              ),
              color = palette.primaryAccent,
            )
          }
        }
        Text(
          text = if (hasActiveConversation) "DevSphere AI Workspace" else "Your coding and technology partner",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (isAuthenticated) {
        IconButton(
          onClick = onOpenHistory,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("assistant_history_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.History,
            contentDescription = "Conversation history",
            tint = palette.textMain,
          )
        }
        IconButton(
          onClick = onNewChat,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("assistant_new_btn"),
        ) {
          Icon(
            imageVector = LucideIcons.MessageSquarePlus,
            contentDescription = "New chat",
            tint = palette.textMain,
          )
        }

        if (canManageActiveConversation) {
          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("assistant_more_btn"),
            ) {
              Icon(
                imageVector = LucideIcons.MoreVertical,
                contentDescription = "Conversation options",
                tint = palette.textMain,
              )
            }
            DropdownMenu(
              expanded = menuExpanded,
              onDismissRequest = { menuExpanded = false },
              containerColor = palette.surfaceElevated,
            ) {
              DropdownMenuItem(
                text = { Text("Rename conversation", color = palette.textMain) },
                leadingIcon = { Icon(LucideIcons.Pencil, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
                onClick = {
                  menuExpanded = false
                  onRenameConversation()
                },
              )
              DropdownMenuItem(
                text = { Text("New chat", color = palette.textMain) },
                leadingIcon = { Icon(LucideIcons.Plus, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp)) },
                onClick = {
                  menuExpanded = false
                  onNewChat()
                },
              )
              DropdownMenuItem(
                text = { Text("Delete conversation", color = palette.error) },
                leadingIcon = { Icon(LucideIcons.Trash2, contentDescription = null, tint = palette.error, modifier = Modifier.size(16.dp)) },
                onClick = {
                  menuExpanded = false
                  onDeleteConversation()
                },
              )
            }
          }
        }
      }
    }
    HorizontalDivider(thickness = 1.dp, color = palette.border)
  }
}

@Composable
fun DevSphereAiHero(
  palette: DevSphereAiPalette,
  usage: AiUsageDto?,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 6.dp, bottom = 4.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Subtle compact native developer visual: connected terminal & spark badge
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(palette.surfaceElevated)
          .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.size(36.dp)) {
          val w = size.width
          val h = size.height
          drawLine(
            color = palette.cyanAccent.copy(alpha = 0.45f),
            start = Offset(w * 0.2f, h * 0.78f),
            end = Offset(w * 0.8f, h * 0.22f),
            strokeWidth = 2f,
            cap = StrokeCap.Round,
          )
          drawCircle(
            color = palette.primaryAccent,
            radius = 4f,
            center = Offset(w * 0.22f, h * 0.78f),
          )
          drawCircle(
            color = palette.secondaryAccent,
            radius = 4.5f,
            center = Offset(w * 0.78f, h * 0.22f),
          )
        }
        Text(
          text = "{ }",
          style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
          ),
          color = palette.textMain,
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "What are we building today?",
          style = MaterialTheme.typography.headlineMedium,
          color = palette.textMain,
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Text(
      text = "Write code, solve bugs, design systems, and explore technology with your AI development partner.",
      style = MaterialTheme.typography.bodyMedium,
      color = palette.textSecondary,
    )

    if (usage != null && usage.dailyLimit > 0) {
      Spacer(modifier = Modifier.height(10.dp))
      val nearLimit = usage.remaining <= (usage.dailyLimit / 5).coerceAtLeast(2)
      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(10.dp))
          .background(palette.surfaceElevated)
          .border(1.dp, palette.border, RoundedCornerShape(10.dp))
          .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(if (usage.remaining <= 0) palette.error else if (nearLimit) palette.warning else palette.success),
        )
        Text(
          text = "${usage.remaining}/${usage.dailyLimit} daily prompts remaining",
          style = MaterialTheme.typography.labelSmall,
          color = palette.textSecondary,
        )
        usage.resetAt?.takeIf { it.isNotBlank() }?.let { resetIso ->
          Text(
            text = "· resets ${TimeUtils.formatRelativeTime(resetIso)}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
          )
        }
      }
    }
  }
}

@Composable
fun StarterTemplatesSection(
  palette: DevSphereAiPalette,
  selectedCategory: TemplateCategory,
  showAllTemplates: Boolean,
  serverSuggestions: List<AiSuggestionDto>,
  onSelectCategory: (TemplateCategory) -> Unit,
  onToggleShowAll: () -> Unit,
  onSelectTemplate: (StarterTemplate) -> Unit,
  onSelectServerSuggestion: (AiSuggestionDto) -> Unit,
  modifier: Modifier = Modifier,
) {
  val filtered = remember(selectedCategory) {
    if (selectedCategory == TemplateCategory.ALL) {
      DevSphereStarterTemplates
    } else {
      DevSphereStarterTemplates.filter { it.category == selectedCategory }
    }
  }

  val visibleTemplates = remember(filtered, selectedCategory, showAllTemplates) {
    if (showAllTemplates || selectedCategory != TemplateCategory.ALL) {
      filtered
    } else {
      filtered.take(6)
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Start with a template",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = palette.textMain,
      )
      if (selectedCategory == TemplateCategory.ALL) {
        TextButton(
          onClick = onToggleShowAll,
          modifier = Modifier.testTag("toggle_all_templates_btn"),
        ) {
          Text(
            text = if (showAllTemplates) "Show curated" else "View all templates (${DevSphereStarterTemplates.size})",
            style = MaterialTheme.typography.labelMedium,
            color = palette.primaryAccent,
          )
        }
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TemplateCategory.entries.forEach { category ->
        val selected = category == selectedCategory
        val chipShape = RoundedCornerShape(10.dp)
        Box(
          modifier = Modifier
            .clip(chipShape)
            .background(
              if (selected) palette.primaryAccent.copy(alpha = if (palette.isDark) 0.2f else 0.14f) else palette.surfaceElevated,
            )
            .border(
              width = 1.dp,
              color = if (selected) palette.primaryAccent else palette.border,
              shape = chipShape,
            )
            .minimumInteractiveComponentSize()
            .clickable { onSelectCategory(category) }
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("template_cat_${category.name.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = category.label,
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) palette.primaryAccent else palette.textSecondary,
            maxLines = 1,
          )
        }
      }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val columns = if (maxWidth >= 560.dp) 2 else 1
      val rows = visibleTemplates.chunked(columns)
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { template ->
              StarterTemplateCard(
                template = template,
                palette = palette,
                onClick = { onSelectTemplate(template) },
                modifier = Modifier.weight(1f),
              )
            }
            if (columns == 2 && rowItems.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }

    if (serverSuggestions.isNotEmpty()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Suggested topics",
        style = MaterialTheme.typography.labelMedium,
        color = palette.textMuted,
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        serverSuggestions.forEach { sug ->
          val chipShape = RoundedCornerShape(10.dp)
          Row(
            modifier = Modifier
              .clip(chipShape)
              .background(palette.surfaceElevated)
              .border(1.dp, palette.border, chipShape)
              .minimumInteractiveComponentSize()
              .clickable { onSelectServerSuggestion(sug) }
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = LucideIcons.Sparkles,
              contentDescription = null,
              tint = palette.cyanAccent,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = sug.title,
              style = MaterialTheme.typography.labelMedium,
              color = palette.textMain,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StarterTemplateCard(
  template: StarterTemplate,
  palette: DevSphereAiPalette,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(16.dp)
  val iconTint = when (template.category) {
    TemplateCategory.BUILD -> palette.primaryAccent
    TemplateCategory.DEBUG -> palette.warning
    TemplateCategory.REVIEW -> palette.success
    TemplateCategory.ARCHITECTURE -> palette.secondaryAccent
    TemplateCategory.LEARN -> palette.cyanAccent
    TemplateCategory.ALL -> palette.primaryAccent
  }

  Surface(
    modifier = modifier
      .clip(shape)
      .border(1.dp, palette.border, shape)
      .clickable(onClick = onClick)
      .testTag("starter_template_${template.id}"),
    shape = shape,
    color = palette.surfaceElevated,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(iconTint.copy(alpha = if (palette.isDark) 0.16f else 0.12f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = template.icon,
          contentDescription = null,
          tint = iconTint,
          modifier = Modifier.size(19.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = template.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textMain,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = template.category.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = palette.textMuted,
          )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
          text = template.description,
          style = MaterialTheme.typography.bodySmall,
          color = palette.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
fun AssistantComposer(
  palette: DevSphereAiPalette,
  value: String,
  selectedMode: AssistantMode,
  attachedFile: AttachedCodeFile?,
  attachmentError: String?,
  isOnline: Boolean,
  isStreaming: Boolean,
  onValueChange: (String) -> Unit,
  onOpenModeSelector: () -> Unit,
  onPickAttachment: () -> Unit,
  onClearAttachment: () -> Unit,
  onDismissAttachmentError: () -> Unit,
  onSend: () -> Unit,
  onStopStreaming: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val canSend = isOnline && value.isNotBlank() && !isStreaming

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(palette.surfaceElevated)
      .border(width = 1.dp, color = palette.border)
      .navigationBarsPadding()
      .imePadding()
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 700.dp)
        .fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AnimatedVisibility(visible = attachmentError != null) {
        attachmentError?.let { err ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(palette.error.copy(alpha = 0.14f))
              .border(1.dp, palette.error.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = LucideIcons.AlertCircle,
              contentDescription = null,
              tint = palette.error,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = err,
              style = MaterialTheme.typography.bodySmall,
              color = palette.textMain,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = onDismissAttachmentError,
              modifier = Modifier.size(32.dp),
            ) {
              Icon(LucideIcons.X, contentDescription = "Dismiss attachment error", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
            }
          }
        }
      }

      AnimatedVisibility(visible = attachedFile != null) {
        attachedFile?.let { file ->
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(palette.surfaceSecondary)
              .border(1.dp, palette.cyanAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
              .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
              .testTag("attached_file_chip"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = LucideIcons.FileCode,
              contentDescription = null,
              tint = palette.cyanAccent,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "${file.fileName} (${AssistantAttachmentHelper.formatBytes(file.sizeBytes)})",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = palette.textMain,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(
              onClick = onClearAttachment,
              modifier = Modifier
                .size(32.dp)
                .testTag("remove_attachment_btn"),
            ) {
              Icon(
                imageVector = LucideIcons.X,
                contentDescription = "Remove attached file",
                tint = palette.textSecondary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }

      // Main input card
      val boxShape = RoundedCornerShape(18.dp)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(boxShape)
          .background(palette.surfaceSecondary)
          .border(1.dp, palette.border, boxShape)
          .padding(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 36.dp, max = 148.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
          contentAlignment = Alignment.TopStart,
        ) {
          if (value.isEmpty()) {
            Text(
              text = if (isOnline) "Ask a coding or technology question…" else "Connect to the internet to ask DevSphere AI",
              style = MaterialTheme.typography.bodyMedium,
              color = palette.textMuted,
            )
          }
          BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = isOnline && !isStreaming,
            maxLines = 6,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
              color = palette.textMain,
              lineHeight = 20.sp,
            ),
            cursorBrush = SolidColor(palette.primaryAccent),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("assistant_composer_input"),
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Mode selector chip
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(10.dp))
              .background(palette.surfaceElevated)
              .border(1.dp, palette.border, RoundedCornerShape(10.dp))
              .minimumInteractiveComponentSize()
              .clickable(enabled = !isStreaming) { onOpenModeSelector() }
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("assistant_mode_selector"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = selectedMode.icon,
              contentDescription = null,
              tint = palette.primaryAccent,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = selectedMode.label,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = palette.textMain,
            )
            Icon(
              imageVector = LucideIcons.ChevronDown,
              contentDescription = "Select assistant mode",
              tint = palette.textSecondary,
              modifier = Modifier.size(14.dp),
            )
          }

          Spacer(modifier = Modifier.width(6.dp))

          // Attach code file button
          IconButton(
            onClick = onPickAttachment,
            enabled = !isStreaming,
            modifier = Modifier
              .size(40.dp)
              .minimumInteractiveComponentSize()
              .testTag("assistant_attach_btn"),
          ) {
            Icon(
              imageVector = LucideIcons.Paperclip,
              contentDescription = "Attach code or text file",
              tint = if (attachedFile != null) palette.cyanAccent else palette.textSecondary,
              modifier = Modifier.size(18.dp),
            )
          }

          Spacer(modifier = Modifier.weight(1f))

          if (isStreaming) {
            IconButton(
              onClick = onStopStreaming,
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.error.copy(alpha = 0.16f))
                .minimumInteractiveComponentSize()
                .testTag("assistant_stop_btn"),
            ) {
              Icon(
                imageVector = LucideIcons.Square,
                contentDescription = "Stop generating",
                tint = palette.error,
                modifier = Modifier.size(16.dp),
              )
            }
          } else {
            IconButton(
              onClick = onSend,
              enabled = canSend,
              modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (canSend) palette.primaryAccent else palette.surfaceElevated)
                .minimumInteractiveComponentSize()
                .testTag("assistant_send_btn"),
            ) {
              Icon(
                imageVector = LucideIcons.Send,
                contentDescription = "Send prompt",
                tint = if (canSend) Color.White else palette.textMuted,
                modifier = Modifier.size(17.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantModeSelectorSheet(
  palette: DevSphereAiPalette,
  selectedMode: AssistantMode,
  onSelectMode: (AssistantMode) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = palette.surfaceElevated,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Assistant Mode",
        style = MaterialTheme.typography.titleLarge,
        color = palette.textMain,
      )
      Text(
        text = "Tailor how DevSphere AI approaches your prompt.",
        style = MaterialTheme.typography.bodySmall,
        color = palette.textSecondary,
      )
      Spacer(modifier = Modifier.height(4.dp))

      AssistantMode.entries.forEach { mode ->
        val selected = mode == selectedMode
        val shape = RoundedCornerShape(14.dp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) palette.primaryAccent.copy(alpha = 0.14f) else palette.surfaceSecondary)
            .border(1.dp, if (selected) palette.primaryAccent else palette.border, shape)
            .clickable {
              onSelectMode(mode)
              onDismiss()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("mode_option_${mode.apiValue}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (selected) palette.primaryAccent else palette.surfaceElevated),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = mode.icon,
              contentDescription = null,
              tint = if (selected) Color.White else palette.primaryAccent,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = mode.label,
              style = MaterialTheme.typography.titleSmall,
              color = palette.textMain,
            )
            Text(
              text = mode.description,
              style = MaterialTheme.typography.bodySmall,
              color = palette.textSecondary,
            )
          }
          if (selected) {
            Icon(
              imageVector = LucideIcons.CheckCircle2,
              contentDescription = "Selected",
              tint = palette.primaryAccent,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@Composable
fun AssistantErrorBanner(
  palette: DevSphereAiPalette,
  errorKind: AssistantErrorKind?,
  message: String,
  usage: AiUsageDto?,
  canRetry: Boolean,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isQuota = errorKind == AssistantErrorKind.QUOTA_REACHED
  val accent = if (isQuota) palette.warning else palette.error
  val shape = RoundedCornerShape(14.dp)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(accent.copy(alpha = if (palette.isDark) 0.14f else 0.08f))
      .border(1.dp, accent.copy(alpha = 0.4f), shape)
      .padding(12.dp)
      .testTag(if (isQuota) "assistant_quota_banner" else "assistant_error_banner"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = if (isQuota) LucideIcons.AlertTriangle else LucideIcons.AlertCircle,
        contentDescription = null,
        tint = accent,
        modifier = Modifier
          .padding(top = 2.dp)
          .size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (isQuota) "Daily AI Limit Reached" else "Unable to Complete Request",
          style = MaterialTheme.typography.titleSmall,
          color = palette.textMain,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = palette.textSecondary,
        )
        if (isQuota && !usage?.resetAt.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(3.dp))
          Text(
            text = "Quota resets ${TimeUtils.formatRelativeTime(usage?.resetAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.warning,
          )
        }
      }
      IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
        Icon(LucideIcons.X, contentDescription = "Dismiss", tint = palette.textSecondary, modifier = Modifier.size(15.dp))
      }
    }

    if (canRetry && !isQuota) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        OutlinedButton(
          onClick = onRetry,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(LucideIcons.RefreshCw, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Retry", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}
