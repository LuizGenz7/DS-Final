package com.example.core.media

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface VoiceRecorderState {
  data object Idle : VoiceRecorderState
  data class Recording(
    val outputFile: File,
    val isLocked: Boolean,
    val isPaused: Boolean,
    val elapsedMs: Long,
    val liveWaveform: List<Float>,
  ) : VoiceRecorderState
  data class ReadyPreview(
    val file: File,
    val uri: Uri,
    val durationMs: Long,
    val waveform: List<Float>,
  ) : VoiceRecorderState
  data class Error(val message: String) : VoiceRecorderState
}

/**
 * Real MediaRecorder-backed voice note recorder with Pause/Resume (API 24+), Lock mode,
 * live maxAmplitude metering, and resampled 40-bar waveform generation.
 */
class VoiceNoteRecorder(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val _state = MutableStateFlow<VoiceRecorderState>(VoiceRecorderState.Idle)
  val state: StateFlow<VoiceRecorderState> = _state.asStateFlow()

  private var recorder: MediaRecorder? = null
  private var activeFile: File? = null
  private var meteringJob: Job? = null
  private var isLockedFlag: Boolean = false
  private var isPausedFlag: Boolean = false
  private var activeAccumulatedMs: Long = 0L
  private var segmentStartMillis: Long = 0L
  private val rawSamples = mutableListOf<Float>()

  fun start(locked: Boolean = false): Boolean {
    cleanupRecorderOnly()
    deleteActiveFileIfUnused()

    val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
    val outFile = File(dir, "voice_${System.currentTimeMillis()}.m4a")

    return runCatching {
      val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
      mr.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioSamplingRate(44_100)
        setAudioEncodingBitRate(96_000)
        setAudioChannels(1)
        setOutputFile(outFile.absolutePath)
        prepare()
        start()
      }
      recorder = mr
      activeFile = outFile
      isLockedFlag = locked
      isPausedFlag = false
      activeAccumulatedMs = 0L
      segmentStartMillis = System.currentTimeMillis()
      rawSamples.clear()
      _state.value = VoiceRecorderState.Recording(
        outputFile = outFile,
        isLocked = locked,
        isPaused = false,
        elapsedMs = 0L,
        liveWaveform = List(28) { 0.12f },
      )
      startMeteringLoop()
      true
    }.getOrElse { err ->
      runCatching { outFile.delete() }
      cleanupRecorderOnly()
      _state.value = VoiceRecorderState.Error(err.localizedMessage ?: "Unable to start microphone recording.")
      false
    }
  }

  fun lockRecording() {
    isLockedFlag = true
    val cur = _state.value
    if (cur is VoiceRecorderState.Recording && !cur.isLocked) {
      _state.value = cur.copy(isLocked = true)
    }
  }

  fun pause() {
    val mr = recorder ?: return
    if (isPausedFlag) return
    runCatching {
      mr.pause()
      activeAccumulatedMs += (System.currentTimeMillis() - segmentStartMillis).coerceAtLeast(0L)
      isPausedFlag = true
      val cur = _state.value
      if (cur is VoiceRecorderState.Recording) {
        _state.value = cur.copy(isPaused = true, elapsedMs = activeAccumulatedMs)
      }
    }
  }

  fun resume() {
    val mr = recorder ?: return
    if (!isPausedFlag) return
    runCatching {
      mr.resume()
      segmentStartMillis = System.currentTimeMillis()
      isPausedFlag = false
      val cur = _state.value
      if (cur is VoiceRecorderState.Recording) {
        _state.value = cur.copy(isPaused = false)
      }
    }
  }

  fun stopToPreview() {
    val file = activeFile ?: run {
      _state.value = VoiceRecorderState.Idle
      return
    }
    val totalMs = currentElapsedMs()
    meteringJob?.cancel()
    meteringJob = null
    runCatching { recorder?.stop() }
    cleanupRecorderOnly()

    if (totalMs < 400L || !file.exists() || file.length() < 256L) {
      runCatching { file.delete() }
      activeFile = null
      _state.value = VoiceRecorderState.Idle
      return
    }

    val finalBars = AudioWaveformExtractor.resampleAmplitudes(rawSamples, 40)
    _state.value = VoiceRecorderState.ReadyPreview(
      file = file,
      uri = Uri.fromFile(file),
      durationMs = totalMs,
      waveform = finalBars,
    )
  }

  fun cancelAndDelete() {
    meteringJob?.cancel()
    meteringJob = null
    runCatching { recorder?.stop() }
    cleanupRecorderOnly()
    deleteActiveFileIfUnused()
    rawSamples.clear()
    _state.value = VoiceRecorderState.Idle
  }

  fun clearError() {
    if (_state.value is VoiceRecorderState.Error) {
      _state.value = VoiceRecorderState.Idle
    }
  }

  fun resetAfterSend() {
    activeFile = null
    rawSamples.clear()
    _state.value = VoiceRecorderState.Idle
  }

  private fun currentElapsedMs(): Long =
    if (isPausedFlag) activeAccumulatedMs
    else activeAccumulatedMs + (System.currentTimeMillis() - segmentStartMillis).coerceAtLeast(0L)

  private fun startMeteringLoop() {
    meteringJob?.cancel()
    meteringJob = scope.launch {
      while (isActive && recorder != null) {
        val file = activeFile ?: break
        if (!isPausedFlag) {
          val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
          val normalized = sqrt((amp.coerceIn(0, 32_767)) / 32_767.0)
            .toFloat()
            .coerceIn(0.08f, 1.0f)
          rawSamples += normalized
          val tail = if (rawSamples.size >= 28) {
            rawSamples.takeLast(28)
          } else {
            List(28 - rawSamples.size) { 0.08f } + rawSamples
          }
          _state.value = VoiceRecorderState.Recording(
            outputFile = file,
            isLocked = isLockedFlag,
            isPaused = false,
            elapsedMs = currentElapsedMs(),
            liveWaveform = tail,
          )
        }
        delay(65L)
      }
    }
  }

  private fun cleanupRecorderOnly() {
    runCatching { recorder?.reset() }
    runCatching { recorder?.release() }
    recorder = null
  }

  private fun deleteActiveFileIfUnused() {
    runCatching { activeFile?.delete() }
    activeFile = null
  }

  fun release() {
    cancelAndDelete()
  }
}
