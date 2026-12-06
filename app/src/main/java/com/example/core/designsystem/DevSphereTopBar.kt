package com.example.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DevSphereTheme

/**
 * Non-glass edge-to-edge top app bar.
 * Transparent when at top; transitions cleanly to solid theme surface + subtle divider on scroll.
 * Never applies blur or frosted-glass effects.
 */
@Composable
fun DevSphereTopBar(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  isScrolled: Boolean = false,
  onBackClick: (() -> Unit)? = null,
  leadingContent: (@Composable () -> Unit)? = null,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = DevSphereTheme.colors
  val bgColor by animateColorAsState(
    targetValue = if (isScrolled) colors.colorSurface else Color.Transparent,
    label = "top_bar_bg",
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .background(bgColor),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .heightIn(min = 56.dp)
        .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (onBackClick != null) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("top_bar_back"),
        ) {
          Icon(
            imageVector = LucideIcons.ArrowLeft,
            contentDescription = "Back",
            tint = colors.colorTextPrimary,
          )
        }
        if (leadingContent != null) {
          leadingContent()
        }
      } else if (leadingContent != null) {
        Spacer(modifier = Modifier.width(8.dp))
        leadingContent()
      } else {
        Spacer(modifier = Modifier.width(8.dp))
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 8.dp),
      ) {
        Text(
          text = title,
          style = if (subtitle.isNullOrBlank()) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
          color = colors.colorTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
      )
    }

    if (isScrolled) {
      HorizontalDivider(thickness = 1.dp, color = colors.colorDivider)
    }
  }
}

@Composable
fun DevSphereWordmarkBadge(modifier: Modifier = Modifier) {
  val colors = DevSphereTheme.colors
  Box(
    modifier = modifier
      .size(30.dp)
      .clip(RoundedCornerShape(9.dp))
      .background(colors.colorAccent),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "</>",
      style = MaterialTheme.typography.labelMedium,
      color = colors.colorAccentOn,
    )
  }
}
