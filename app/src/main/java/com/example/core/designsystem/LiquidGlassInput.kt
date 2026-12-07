package com.example.core.designsystem

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.RenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.media.VoiceNoteRecorder
import com.example.core.media.VoiceRecorderState
import com.example.core.network.EmojiReactionDto
import com.example.ui.theme.DevSphereTheme

val DefaultReactionEmojis = listOf("👍", "❤️", "🔥", "🚀", "😂", "💡", "👏")

/**
 * Reusable Liquid Glass floating capsule matching LiquidGlassBottomNav's material physics:
 * RenderEffect blur (Android 12+), translucent glass tint, vertical specular highlight sheen,
 * and subtle luminous border rim.
 */
@Composable
fun LiquidGlassCapsule(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 32.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val colors = DevSphereTheme.colors
  val reduceTransparency = DevSphereTheme.reduceTransparency
  val shape = RoundedCornerShape(cornerRadius)

  Box(
    modifier = modifier
      .shadow(
        elevation = if (reduceTransparency) 4.dp else 10.dp,
        shape = shape,
        ambientColor = colors.colorScrim,
        spotColor = colors.colorScrim,
      )
      .clip(shape),
  ) {
    val glassBackgroundColor = if (reduceTransparency) {
      colors.colorSurface
    } else {
      colors.colorBottomNavGlass
    }

    Box(
      modifier = Modifier
        .matchParentSize()
        .then(
          if (!reduceTransparency && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.graphicsLayer {
              renderEffect = RenderEffect.createBlurEffect(24f, 24f, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
            }
          } else {
            Modifier
          },
        )
        .background(glassBackgroundColor),
    )

    Box(
      modifier = Modifier
        .matchParentSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              if (reduceTransparency) Color.Transparent else colors.colorBottomNavGlassSheen,
              Color.Transparent,
            ),
          ),
        )
        .border(
          width = 1.dp,
          color = if (reduceTransparency) colors.colorDivider else colors.colorBottomNavGlassBorder,
          shape = shape,
        ),
    )

    content()
  }
}

/**
 * Floating Liquid Glass message/comment/assistant composer modeled directly after
 * LiquidGlassBottomNav so the input sits in a translucent floating capsule with no inner borders.
 */
@Composable
fun LiquidGlassMessageInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  onSend: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  sending: Boolean = false,
  canSendOverride: Boolean = false,
  isStreaming: Boolean = false,
  onStopStreaming: (() -> Unit)? = null,
  inputTestTag: String = "message_input",
  sendButtonTestTag: String = "send_button",
  headerContent: (@Composable () -> Unit)? = null,
  leadingContent: (@Composable RowScope.() -> Unit)? = null,
  onAudioAttached: ((uri: Uri, durationMs: Long, waveform: List<Float>, fileName: String) -> Unit)? = null,
  onAudioPermissionDenied: ((String) -> Unit)? = null,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val playbackController = LocalAudioPlaybackController.current
  val canSend = enabled && (value.isNotBlank() || canSendOverride) && !sending

  val voiceRecorder = remember(context, onAudioAttached) {
    if (onAudioAttached != null) VoiceNoteRecorder(context.applicationContext) else null
  }
  if (voiceRecorder != null) {
    DisposableEffect(voiceRecorder) {
      onDispose { voiceRecorder.release() }
    }
  }
  val recState = voiceRecorder?.state?.collectAsStateWithLifecycle()?.value ?: VoiceRecorderState.Idle
  var pendingMicAction by remember { mutableStateOf(false) }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted && pendingMicAction && voiceRecorder != null) {
      pendingMicAction = false
      playbackController?.stop()
      voiceRecorder.start(locked = true)
    } else {
      pendingMicAction = false
      if (!granted) {
        onAudioPermissionDenied?.invoke(
          "Microphone permission is required to record voice notes. Enable it in Settings or attach an audio file.",
        )
      }
    }
  }

  fun startVoiceRecording(locked: Boolean) {
    val rec = voiceRecorder ?: return
    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
    if (hasMic) {
      playbackController?.stop()
      rec.start(locked = locked)
    } else {
      pendingMicAction = true
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .imePadding()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 640.dp)
        .fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      headerContent?.invoke()

      LiquidGlassCapsule(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = if (recState is VoiceRecorderState.ReadyPreview) 22.dp else 30.dp,
      ) {
        if (voiceRecorder != null && onAudioAttached != null &&
          (recState is VoiceRecorderState.Recording || recState is VoiceRecorderState.ReadyPreview)
        ) {
          Box(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            VoiceRecorderBar(
              onAudioReadyToSend = onAudioAttached,
              onPermissionDenied = { msg -> onAudioPermissionDenied?.invoke(msg) },
              onError = { msg -> onAudioPermissionDenied?.invoke(msg) },
              allowFilePick = false,
              externalRecorder = voiceRecorder,
            )
          }
        } else {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            leadingContent?.invoke(this)

            Box(
              modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
              contentAlignment = Alignment.CenterStart,
            ) {
              if (value.isEmpty()) {
                Text(
                  text = placeholder,
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.colorTextTertiary,
                )
              }
              BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                maxLines = 4,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                  color = colors.colorTextPrimary,
                ),
                cursorBrush = SolidColor(colors.colorAccent),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag(inputTestTag),
              )
            }

            if (voiceRecorder != null) {
              Spacer(modifier = Modifier.width(4.dp))
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(colors.colorSurfaceElevated.copy(alpha = 0.5f))
                  .pointerInput(enabled) {
                    if (enabled) {
                      detectTapGestures(
                        onTap = { startVoiceRecording(locked = true) },
                        onLongPress = { startVoiceRecording(locked = false) },
                      )
                    }
                  }
                  .testTag("${inputTestTag}_mic_btn"),
              ) {
                Icon(
                  imageVector = LucideIcons.Mic,
                  contentDescription = "Record voice note",
                  tint = colors.colorAccent,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            Spacer(modifier = Modifier.width(6.dp))

            if (isStreaming && onStopStreaming != null) {
              IconButton(
                onClick = onStopStreaming,
                modifier = Modifier
                  .size(40.dp)
                  .clip(CircleShape)
                  .background(colors.colorError.copy(alpha = 0.16f))
                  .minimumInteractiveComponentSize()
                  .testTag(sendButtonTestTag),
              ) {
                Icon(
                  imageVector = LucideIcons.Square,
                  contentDescription = "Stop generating",
                  tint = colors.colorError,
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
                  .background(
                    if (canSend) colors.colorAccent else colors.colorSurfaceElevated.copy(alpha = 0.4f),
                  )
                  .minimumInteractiveComponentSize()
                  .testTag(sendButtonTestTag),
              ) {
                if (sending) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.colorAccentOn,
                  )
                } else {
                  Icon(
                    imageVector = LucideIcons.Send,
                    contentDescription = "Send",
                    tint = if (canSend) colors.colorAccentOn else colors.colorTextTertiary,
                    modifier = Modifier.size(18.dp),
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ReactionBar(
  reactions: List<EmojiReactionDto>,
  pickerVisible: Boolean,
  onTogglePicker: () -> Unit,
  onSelectEmoji: (String) -> Unit,
  modifier: Modifier = Modifier,
  showAddButton: Boolean = true,
  horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
  testTagPrefix: String = "reaction",
) {
  val colors = DevSphereTheme.colors

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    AnimatedVisibility(visible = pickerVisible) {
      LiquidGlassCapsule(
        cornerRadius = 24.dp,
        modifier = Modifier.padding(vertical = 2.dp),
      ) {
        Row(
          modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DefaultReactionEmojis.forEach { emoji ->
            val reacted = reactions.any { it.emoji == emoji && it.reactedByMe }
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (reacted) colors.colorAccentContainer else Color.Transparent)
                .clickable {
                  onSelectEmoji(emoji)
                  onTogglePicker()
                }
                .testTag("${testTagPrefix}_pick_$emoji"),
              contentAlignment = Alignment.Center,
            ) {
              Text(text = emoji, fontSize = 18.sp)
            }
          }
        }
      }
    }

    if (reactions.isNotEmpty() || showAddButton) {
      FlowRow(
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        reactions.filter { it.count > 0 }.forEach { reaction ->
          val chipShape = RoundedCornerShape(14.dp)
          Row(
            modifier = Modifier
              .padding(end = 6.dp)
              .clip(chipShape)
              .background(
                if (reaction.reactedByMe) colors.colorAccentContainer else colors.colorSurfaceElevated.copy(alpha = 0.85f),
              )
              .border(
                width = 1.dp,
                color = if (reaction.reactedByMe) colors.colorAccent.copy(alpha = 0.65f) else colors.colorDivider,
                shape = chipShape,
              )
              .clickable { onSelectEmoji(reaction.emoji) }
              .padding(horizontal = 9.dp, vertical = 4.dp)
              .testTag("${testTagPrefix}_chip_${reaction.emoji}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = reaction.emoji, fontSize = 13.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = reaction.count.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = if (reaction.reactedByMe) colors.colorAccent else colors.colorTextSecondary,
            )
          }
        }

        if (showAddButton) {
          val btnShape = RoundedCornerShape(14.dp)
          Row(
            modifier = Modifier
              .clip(btnShape)
              .background(colors.colorSurfaceElevated.copy(alpha = 0.65f))
              .border(1.dp, colors.colorDivider, btnShape)
              .clickable { onTogglePicker() }
              .padding(horizontal = 8.dp, vertical = 4.dp)
              .testTag("${testTagPrefix}_add_btn"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = LucideIcons.SmilePlus,
              contentDescription = "Add reaction",
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }
  }
}
