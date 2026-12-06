package com.example.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DevSphereAvatar(
  imageUrl: String?,
  displayName: String,
  size: Dp = 40.dp,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val initials = displayName
    .split(" ")
    .filter { it.isNotBlank() }
    .take(2)
    .joinToString("") { it.first().uppercaseChar().toString() }
    .ifBlank { "D" }

  Box(
    modifier = modifier
      .size(size)
      .clip(CircleShape)
      .background(colors.colorAccentContainer),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = initials,
      style = if (size >= 56.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
      color = colors.colorAccentContainerOn,
    )
    if (!imageUrl.isNullOrBlank()) {
      AsyncImage(
        model = imageUrl,
        contentDescription = "$displayName avatar",
        contentScale = ContentScale.Crop,
        modifier = Modifier
          .size(size)
          .clip(CircleShape),
      )
    }
  }
}

@Composable
fun OfflineStatusBanner(
  visible: Boolean,
  modifier: Modifier = Modifier,
) {
  if (!visible) return
  val colors = DevSphereTheme.colors
  Row(
    modifier = modifier
      .fillMaxWidth()
      .background(colors.colorSurfaceElevated)
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag("offline_banner"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = LucideIcons.CloudOff,
      contentDescription = "Offline",
      tint = colors.colorWarning,
      modifier = Modifier.size(15.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = "Offline · showing saved content",
      style = MaterialTheme.typography.labelMedium,
      color = colors.colorTextSecondary,
    )
  }
}

@Composable
fun DevSphereCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  val colors = DevSphereTheme.colors
  val shape = RoundedCornerShape(20.dp)
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
      .border(1.dp, colors.colorDivider, shape),
    shape = shape,
    color = colors.colorSurface,
    tonalElevation = 0.dp,
    shadowElevation = 0.dp,
  ) {
    content()
  }
}

@Composable
fun DevSphereChip(
  label: String,
  selected: Boolean = false,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val shape = RoundedCornerShape(11.dp)
  val bg = if (selected) colors.colorAccentContainer else colors.colorSurfaceElevated
  val fg = if (selected) colors.colorAccent else colors.colorTextSecondary

  Box(
    modifier = modifier
      .clip(shape)
      .background(bg)
      .then(
        if (onClick != null) {
          Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
        } else {
          Modifier
        },
      )
      .padding(horizontal = 12.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun DevSphereEmptyState(
  icon: ImageVector,
  title: String,
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(colors.colorSurfaceElevated),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = colors.colorAccent,
        modifier = Modifier.size(30.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = colors.colorTextPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.colorTextSecondary,
      textAlign = TextAlign.Center,
    )
    if (actionLabel != null && onAction != null) {
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = onAction,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.colorAccent,
          contentColor = colors.colorAccentOn,
        ),
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text(text = actionLabel)
      }
    }
  }
}

@Composable
fun DevSphereInlineError(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val shape = RoundedCornerShape(16.dp)
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(colors.colorSurfaceElevated)
      .border(1.dp, colors.colorDivider, shape)
      .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = message,
      style = MaterialTheme.typography.bodySmall,
      color = colors.colorTextSecondary,
      modifier = Modifier.weight(1f),
    )
    Spacer(modifier = Modifier.width(8.dp))
    OutlinedButton(
      onClick = onRetry,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(
        imageVector = LucideIcons.RefreshCw,
        contentDescription = "Retry",
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text("Retry", style = MaterialTheme.typography.labelMedium)
    }
  }
}

@Composable
fun DevSphereSkeletonCard(modifier: Modifier = Modifier) {
  val colors = DevSphereTheme.colors
  DevSphereCard(modifier = modifier) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.colorSurfaceElevated),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier
              .fillMaxWidth(0.45f)
              .height(14.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(colors.colorSurfaceElevated),
          )
          Spacer(modifier = Modifier.height(6.dp))
          Box(
            modifier = Modifier
              .fillMaxWidth(0.28f)
              .height(10.dp)
              .clip(RoundedCornerShape(6.dp))
              .background(colors.colorSurfaceElevated),
          )
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(14.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(colors.colorSurfaceElevated),
      )
      Spacer(modifier = Modifier.height(8.dp))
      Box(
        modifier = Modifier
          .fillMaxWidth(0.75f)
          .height(14.dp)
          .clip(RoundedCornerShape(6.dp))
          .background(colors.colorSurfaceElevated),
      )
    }
  }
}

@Composable
fun CodeBlockCard(
  code: String,
  language: String = "",
  onCopied: () -> Unit = {},
  modifier: Modifier = Modifier,
  filePath: String? = null,
) {
  val colors = DevSphereTheme.colors
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val shape = RoundedCornerShape(14.dp)

  var copied by remember { mutableStateOf(false) }
  var wrapLines by remember { mutableStateOf(false) }
  val lines = remember(code) { code.split('\n') }
  var showLineNumbers by remember(lines.size) { mutableStateOf(lines.size > 1) }

  val highlightedCode = remember(code, language, colors.isDark) {
    CodeSyntaxHighlighter.highlight(code = code, language = language, isDark = colors.isDark)
  }

  val headerBg = if (colors.isDark) Color(0xFF151E31) else colors.colorSurfaceElevated
  val codeSurfaceBg = if (colors.isDark) Color(0xFF0B1020) else colors.colorCodeBackground
  val borderColor = if (colors.isDark) Color(0xFF26334D) else colors.colorDivider
  val cyanAccent = if (colors.isDark) Color(0xFF22D3EE) else colors.colorAccent

  Column(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(codeSurfaceBg)
      .border(1.dp, borderColor, shape),
  ) {
    if (!filePath.isNullOrBlank()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(headerBg)
          .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = LucideIcons.FileCode,
          contentDescription = null,
          tint = cyanAccent,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = filePath,
          style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Medium,
          ),
          color = colors.colorTextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      HorizontalDivider(thickness = 1.dp, color = borderColor.copy(alpha = 0.7f))
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(headerBg)
        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .clip(RoundedCornerShape(6.dp))
          .background(colors.colorAccent.copy(alpha = if (colors.isDark) 0.16f else 0.12f))
          .padding(horizontal = 8.dp, vertical = 3.dp),
      ) {
        Text(
          text = language.ifBlank { "code" }.lowercase(),
          style = MaterialTheme.typography.labelSmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
          ),
          color = colors.colorAccent,
          maxLines = 1,
        )
      }

      Spacer(modifier = Modifier.weight(1f))

      if (lines.size > 1) {
        IconButton(
          onClick = { showLineNumbers = !showLineNumbers },
          modifier = Modifier
            .size(40.dp)
            .minimumInteractiveComponentSize()
            .testTag("code_line_numbers_toggle"),
        ) {
          Icon(
            imageVector = LucideIcons.ListOrdered,
            contentDescription = if (showLineNumbers) "Hide line numbers" else "Show line numbers",
            tint = if (showLineNumbers && !wrapLines) colors.colorAccent else colors.colorTextTertiary,
            modifier = Modifier.size(15.dp),
          )
        }
      }

      IconButton(
        onClick = { wrapLines = !wrapLines },
        modifier = Modifier
          .size(40.dp)
          .minimumInteractiveComponentSize()
          .testTag("code_wrap_toggle"),
      ) {
        Icon(
          imageVector = LucideIcons.WrapText,
          contentDescription = if (wrapLines) "Disable line wrap" else "Wrap long lines",
          tint = if (wrapLines) colors.colorAccent else colors.colorTextTertiary,
          modifier = Modifier.size(15.dp),
        )
      }

      Row(
        modifier = Modifier
          .clip(RoundedCornerShape(8.dp))
          .clickable {
            clipboard.setText(AnnotatedString(code))
            copied = true
            onCopied()
            scope.launch {
              delay(1600)
              copied = false
            }
          }
          .padding(horizontal = 8.dp, vertical = 6.dp)
          .testTag("code_copy_button"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = if (copied) LucideIcons.Check else LucideIcons.Copy,
          contentDescription = "Copy code",
          tint = if (copied) colors.colorSuccess else colors.colorTextSecondary,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = if (copied) "Copied" else "Copy",
          style = MaterialTheme.typography.labelSmall,
          color = if (copied) colors.colorSuccess else colors.colorTextSecondary,
        )
      }
    }

    HorizontalDivider(thickness = 1.dp, color = borderColor.copy(alpha = 0.65f))

    val gutterActive = showLineNumbers && !wrapLines && lines.size > 1
    val lineNumbersText = remember(lines.size) {
      (1..lines.size).joinToString("\n")
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      if (gutterActive) {
        Text(
          text = lineNumbersText,
          style = CodeTextStyle.copy(
            fontSize = 12.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.End,
          ),
          color = colors.colorTextTertiary.copy(alpha = 0.65f),
          modifier = Modifier
            .padding(start = 10.dp, end = 8.dp),
        )
      } else {
        Spacer(modifier = Modifier.width(12.dp))
      }

      val scrollModifier = if (wrapLines) {
        Modifier.weight(1f)
      } else {
        Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState())
      }

      Box(
        modifier = scrollModifier.padding(end = 12.dp),
      ) {
        SelectionContainer {
          Text(
            text = highlightedCode,
            style = CodeTextStyle.copy(lineHeight = 20.sp),
            color = colors.colorTextPrimary,
            softWrap = wrapLines,
          )
        }
      }
    }
  }
}

@Composable
fun PrimaryActionButton(
  text: String,
  onClick: () -> Unit,
  enabled: Boolean = true,
  loading: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  Button(
    onClick = onClick,
    enabled = enabled && !loading,
    shape = RoundedCornerShape(14.dp),
    colors = ButtonDefaults.buttonColors(
      containerColor = colors.colorAccent,
      contentColor = colors.colorAccentOn,
    ),
    modifier = modifier
      .height(48.dp),
  ) {
    if (loading) {
      CircularProgressIndicator(
        modifier = Modifier.size(18.dp),
        strokeWidth = 2.dp,
        color = colors.colorAccentOn,
      )
      Spacer(modifier = Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
