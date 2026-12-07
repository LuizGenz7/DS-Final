package com.example.core.designsystem

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.media.AudioPlaybackController
import com.example.core.media.AudioPlaybackState
import com.example.core.media.VoiceNoteRecorder
import com.example.core.media.VoiceRecorderState
import com.example.core.network.MediaAttachmentDto
import com.example.ui.theme.DevSphereTheme
import java.util.Locale

val LocalAudioPlaybackController = staticCompositionLocalOf<AudioPlaybackController?> { null }

fun formatAudioDurationMs(durationMs: Long): String {
  val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return String.format(Locale.US, "%d:%02d", mins, secs)
}

@Composable
fun AudioWaveformPlayerCard(
  trackId: String,
  attachment: MediaAttachmentDto,
  modifier: Modifier = Modifier,
  onRemove: (() -> Unit)? = null,
  onRetryUpload: (() -> Unit)? = null,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val controller = LocalAudioPlaybackController.current ?: remember(context) {
    AudioPlaybackController(context.applicationContext)
  }
  val playback by controller.state.collectAsStateWithLifecycle(initialValue = AudioPlaybackState())

  val isThisTrack = playback.activeTrackId == trackId
  val isPlaying = isThisTrack && playback.isPlaying
  val isBuffering = isThisTrack && playback.isBuffering
  val totalMs = when {
    isThisTrack && playback.durationMs > 0L -> playback.durationMs
    (attachment.durationMs ?: 0L) > 0L -> attachment.durationMs!!
    else -> 0L
  }
  val currentMs = if (isThisTrack) playback.positionMs else 0L
  val progressFraction = if (totalMs > 0L) (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f

  val bars = remember(attachment.waveform, attachment.id) {
    val raw = attachment.waveform?.takeIf { it.isNotEmpty() }
    if (raw != null) raw.map { it.coerceIn(0.08f, 1f) }
    else List(32) { idx -> if (idx % 3 == 0) 0.55f else if (idx % 2 == 0) 0.35f else 0.22f }
  }

  Surface(
    color = colors.colorSurfaceElevated,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("audio_player_card_$trackId"),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Surface(
          color = colors.colorAccent,
          shape = CircleShape,
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .pointerInput(attachment.url, totalMs) {
              detectTapGestures {
                controller.togglePlay(trackId, attachment.url, totalMs)
              }
            }
            .testTag("audio_play_toggle_$trackId"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            if (isBuffering) {
              CircularProgressIndicator(
                color = colors.colorAccentOn,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
              )
            } else {
              Icon(
                imageVector = if (isPlaying) LucideIcons.Pause else LucideIcons.Play,
                contentDescription = if (isPlaying) "Pause audio" else "Play audio",
                tint = colors.colorAccentOn,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
          // Seekable waveform Canvas
          val activeColor = colors.colorAccent
          val inactiveColor = colors.colorTextTertiary.copy(alpha = 0.42f)
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(30.dp)
              .pointerInput(trackId, isThisTrack) {
                detectTapGestures { offset ->
                  val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  if (!isThisTrack) {
                    controller.togglePlay(trackId, attachment.url, totalMs)
                  }
                  controller.seekTo(trackId, frac)
                }
              }
              .pointerInput(trackId, isThisTrack) {
                detectHorizontalDragGestures { change, _ ->
                  change.consume()
                  val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  controller.seekTo(trackId, frac)
                }
              },
          ) {
            val count = bars.size.coerceAtLeast(1)
            val gap = 3.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
            val maxBarHeight = size.height * 0.88f
            val centerY = size.height / 2f
            for (i in 0 until count) {
              val amp = bars[i].coerceIn(0.08f, 1f)
              val barH = (amp * maxBarHeight).coerceAtLeast(4.dp.toPx())
              val x = i * (barWidth + gap)
              val barFrac = (i.toFloat() + 0.5f) / count.toFloat()
              val barColor = if (barFrac <= progressFraction && (isThisTrack && (isPlaying || currentMs > 0L))) {
                activeColor
              } else {
                inactiveColor
              }
              drawRoundRect(
                color = barColor,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            val title = attachment.fileName?.takeIf { it.isNotBlank() } ?: "Voice note"
            Text(
              text = "${formatAudioDurationMs(currentMs)} / ${formatAudioDurationMs(totalMs)} · $title",
              style = MaterialTheme.typography.labelSmall,
              color = colors.colorTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            if (isThisTrack) {
              TextButton(
                onClick = controller::cyclePlaybackSpeed,
                modifier = Modifier.height(26.dp),
              ) {
                Text(
                  text = if (playback.playbackSpeed == 1.0f) "1x" else "${playback.playbackSpeed}x",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = colors.colorAccent,
                )
              }
            }
          }
        }

        if (onRemove != null) {
          IconButton(
            onClick = {
              if (isThisTrack) controller.stop()
              onRemove()
            },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("audio_remove_btn_$trackId"),
          ) {
            Icon(LucideIcons.X, contentDescription = "Remove audio attachment", tint = colors.colorTextSecondary)
          }
        }
      }

      val uploadPct = attachment.uploadProgress
      if (uploadPct != null && uploadPct in 0f..0.99f) {
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
          progress = { uploadPct },
          modifier = Modifier.fillMaxWidth(),
          color = colors.colorAccent,
        )
      }

      if (onRetryUpload != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Audio upload failed",
            style = MaterialTheme.typography.labelSmall,
            color = colors.colorError,
          )
          TextButton(onClick = onRetryUpload, modifier = Modifier.testTag("audio_retry_btn_$trackId")) {
            Text("Retry")
          }
        }
      }

      if (isThisTrack && !playback.errorMessage.isNullOrBlank()) {
        Text(
          text = playback.errorMessage.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = colors.colorError,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
    }
  }
}

/**
 * Interactive Voice Note recorder & audio attachment control supporting:
 * - Runtime RECORD_AUDIO permission request with graceful denial feedback
 * - Press-and-hold OR tap-to-record + Lock mode
 * - Live amplitude bars + timer + Pause/Resume + Cancel + Preview before send
 * - Zero-permission OpenDocument audio file picker
 */
@Composable
fun VoiceRecorderBar(
  onAudioReadyToSend: (uri: Uri, durationMs: Long, waveform: List<Float>, fileName: String) -> Unit,
  onPermissionDenied: (String) -> Unit,
  onError: (String) -> Unit = onPermissionDenied,
  allowFilePick: Boolean = true,
  externalRecorder: VoiceNoteRecorder? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val context = LocalContext.current
  val controller = LocalAudioPlaybackController.current
  val ownedRecorder = externalRecorder == null
  val recorder = externalRecorder ?: remember(context) { VoiceNoteRecorder(context.applicationContext) }
  val recState by recorder.state.collectAsStateWithLifecycle()

  var pendingStartAction by remember { mutableStateOf(false) }

  DisposableEffect(recorder, ownedRecorder) {
    onDispose {
      if (ownedRecorder) {
        recorder.release()
      }
    }
  }

  LaunchedEffect(recState) {
    val err = recState as? VoiceRecorderState.Error ?: return@LaunchedEffect
    onError(err.message)
    recorder.clearError()
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted && pendingStartAction) {
      pendingStartAction = false
      controller?.stop()
      recorder.start(locked = true)
    } else {
      pendingStartAction = false
      if (!granted) {
        onPermissionDenied("Microphone permission is needed to record voice notes. Enable it in Settings or attach an audio file.")
      }
    }
  }

  val audioFilePicker = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      // Caller inspects AudioWaveformExtractor asynchronously or uploads immediately
      onAudioReadyToSend(uri, 0L, emptyList(), uri.lastPathSegment?.substringAfterLast('/') ?: "audio_clip.m4a")
    }
  }

  fun startWithPermissionCheck(locked: Boolean) {
    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED
    if (hasMic) {
      controller?.stop()
      recorder.start(locked = locked)
    } else {
      pendingStartAction = true
      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  when (val st = recState) {
    is VoiceRecorderState.Idle,
    is VoiceRecorderState.Error,
    -> {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
      ) {
        Surface(
          color = colors.colorSurfaceElevated,
          shape = CircleShape,
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
              detectTapGestures(
                onTap = { startWithPermissionCheck(locked = true) },
                onLongPress = { startWithPermissionCheck(locked = false) },
              )
            }
            .testTag("voice_record_mic_btn"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = LucideIcons.Mic,
              contentDescription = "Record voice note (tap or hold)",
              tint = colors.colorAccent,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        if (allowFilePick) {
          IconButton(
            onClick = { audioFilePicker.launch(arrayOf("audio/*")) },
            modifier = Modifier
              .size(44.dp)
              .testTag("attach_audio_file_btn"),
          ) {
            Icon(
              imageVector = LucideIcons.Volume2,
              contentDescription = "Attach audio file",
              tint = colors.colorTextSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    is VoiceRecorderState.Recording -> {
      Surface(
        color = colors.colorSurfaceElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier.fillMaxWidth().testTag("voice_recording_active_bar"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .size(10.dp)
              .clip(CircleShape)
              .background(if (st.isPaused) colors.colorWarning else colors.colorError),
          )
          Text(
            text = formatAudioDurationMs(st.elapsedMs),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.colorTextPrimary,
          )

          // Live waveform bars
          val accent = colors.colorAccent
          Canvas(
            modifier = Modifier
              .weight(1f)
              .height(26.dp),
          ) {
            val count = st.liveWaveform.size.coerceAtLeast(1)
            val gap = 2.dp.toPx()
            val bw = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
            val cy = size.height / 2f
            for (i in 0 until count) {
              val h = (st.liveWaveform[i] * size.height * 0.9f).coerceAtLeast(3.dp.toPx())
              drawRoundRect(
                color = accent,
                topLeft = Offset(i * (bw + gap), cy - h / 2f),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2f, bw / 2f),
              )
            }
          }

          if (!st.isLocked) {
            IconButton(
              onClick = recorder::lockRecording,
              modifier = Modifier.size(36.dp).testTag("voice_lock_btn"),
            ) {
              Icon(LucideIcons.Lock, contentDescription = "Lock recording", tint = colors.colorAccent, modifier = Modifier.size(17.dp))
            }
          }

          IconButton(
            onClick = { if (st.isPaused) recorder.resume() else recorder.pause() },
            modifier = Modifier.size(36.dp).testTag("voice_pause_resume_btn"),
          ) {
            Icon(
              imageVector = if (st.isPaused) LucideIcons.Play else LucideIcons.Pause,
              contentDescription = if (st.isPaused) "Resume recording" else "Pause recording",
              tint = colors.colorTextPrimary,
              modifier = Modifier.size(17.dp),
            )
          }

          IconButton(
            onClick = recorder::cancelAndDelete,
            modifier = Modifier.size(36.dp).testTag("voice_cancel_btn"),
          ) {
            Icon(LucideIcons.Trash2, contentDescription = "Cancel & delete voice note", tint = colors.colorError, modifier = Modifier.size(17.dp))
          }

          Surface(
            color = colors.colorAccent,
            shape = CircleShape,
            modifier = Modifier
              .size(36.dp)
              .clip(CircleShape)
              .pointerInput(Unit) { detectTapGestures { recorder.stopToPreview() } }
              .testTag("voice_stop_preview_btn"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(LucideIcons.Square, contentDescription = "Stop recording & preview", tint = colors.colorAccentOn, modifier = Modifier.size(15.dp))
            }
          }
        }
      }
    }

    is VoiceRecorderState.ReadyPreview -> {
      val previewDto = remember(st) {
        MediaAttachmentDto(
          id = "preview_${st.file.name}",
          url = st.uri.toString(),
          mediaType = "audio",
          fileName = st.file.name,
          mimeType = "audio/mp4",
          sizeBytes = st.file.length(),
          durationMs = st.durationMs,
          waveform = st.waveform,
        )
      }
      Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AudioWaveformPlayerCard(
          trackId = "recorder_preview_${st.file.name}",
          attachment = previewDto,
          onRemove = { recorder.cancelAndDelete() },
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = recorder::cancelAndDelete,
            modifier = Modifier.testTag("voice_preview_delete_btn"),
          ) {
            Text("Delete", color = colors.colorError)
          }
          Spacer(modifier = Modifier.width(8.dp))
          PrimaryActionButton(
            text = "Attach / Send Audio (${formatAudioDurationMs(st.durationMs)})",
            onClick = {
              controller?.stop()
              val uri = st.uri
              val dur = st.durationMs
              val wave = st.waveform
              val name = st.file.name
              recorder.resetAfterSend()
              onAudioReadyToSend(uri, dur, wave, name)
            },
            modifier = Modifier.testTag("voice_preview_send_btn"),
          )
        }
      }
    }
  }
}
