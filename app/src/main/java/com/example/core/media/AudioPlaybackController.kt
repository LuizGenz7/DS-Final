package com.example.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AudioPlaybackState(
  val activeTrackId: String? = null,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val playbackSpeed: Float = 1.0f,
  val errorMessage: String? = null,
)

/**
 * Shared MediaPlayer + AudioFocus playback controller ensuring only one active audio track plays
 * across feeds, comments, project discussions, 1:1 chats, and recorder previews.
 */
class AudioPlaybackController(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private val _state = MutableStateFlow(AudioPlaybackState())
  val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

  private var mediaPlayer: MediaPlayer? = null
  private var progressJob: Job? = null
  private var activeSource: String? = null
  private var audioFocusRequest: AudioFocusRequest? = null

  private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
    when (change) {
      AudioManager.AUDIOFOCUS_LOSS,
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
      -> pause()
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
        runCatching { mediaPlayer?.setVolume(0.35f, 0.35f) }
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }
      }
    }
  }

  fun togglePlay(
    trackId: String,
    sourceUrlOrUri: String,
    fallbackDurationMs: Long = 0L,
  ) {
    val cur = _state.value
    if (cur.activeTrackId == trackId && activeSource == sourceUrlOrUri && mediaPlayer != null) {
      if (cur.isPlaying) {
        pause()
      } else {
        resume()
      }
      return
    }
    playNewTrack(trackId, sourceUrlOrUri, fallbackDurationMs)
  }

  private fun playNewTrack(
    trackId: String,
    source: String,
    fallbackDurationMs: Long,
  ) {
    stop()
    activeSource = source
    _state.value = AudioPlaybackState(
      activeTrackId = trackId,
      isPlaying = false,
      isBuffering = true,
      positionMs = 0L,
      durationMs = fallbackDurationMs,
      playbackSpeed = _state.value.playbackSpeed,
    )

    if (!requestFocus()) {
      _state.update { it.copy(isBuffering = false, errorMessage = "Audio focus unavailable.") }
      return
    }

    val mp = MediaPlayer()
    mediaPlayer = mp
    runCatching {
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build(),
      )
      if (source.startsWith("content://") || source.startsWith("file://")) {
        mp.setDataSource(context, Uri.parse(source))
      } else {
        mp.setDataSource(source)
      }
      mp.setOnPreparedListener { prepared ->
        val dur = prepared.duration.toLong().takeIf { it > 0L } ?: fallbackDurationMs
        applySpeed(prepared, _state.value.playbackSpeed)
        prepared.start()
        _state.update {
          it.copy(
            isPlaying = true,
            isBuffering = false,
            durationMs = dur,
            errorMessage = null,
          )
        }
        startProgressLoop()
      }
      mp.setOnCompletionListener {
        progressJob?.cancel()
        _state.update {
          it.copy(
            isPlaying = false,
            positionMs = 0L,
          )
        }
        runCatching { mediaPlayer?.seekTo(0) }
        abandonFocus()
      }
      mp.setOnErrorListener { _, what, extra ->
        progressJob?.cancel()
        abandonFocus()
        _state.update {
          it.copy(
            isPlaying = false,
            isBuffering = false,
            errorMessage = "Audio playback failed ($what/$extra).",
          )
        }
        true
      }
      mp.prepareAsync()
    }.onFailure { err ->
      stop()
      _state.value = AudioPlaybackState(
        activeTrackId = trackId,
        errorMessage = err.localizedMessage ?: "Unable to play audio attachment.",
      )
    }
  }

  fun pause() {
    val mp = mediaPlayer ?: return
    if (runCatching { mp.isPlaying }.getOrDefault(false)) {
      runCatching { mp.pause() }
      progressJob?.cancel()
      _state.update {
        it.copy(
          isPlaying = false,
          positionMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(it.positionMs),
        )
      }
    }
  }

  private fun resume() {
    val mp = mediaPlayer ?: return
    if (!requestFocus()) return
    runCatching {
      applySpeed(mp, _state.value.playbackSpeed)
      mp.start()
      _state.update { it.copy(isPlaying = true, errorMessage = null) }
      startProgressLoop()
    }
  }

  fun seekTo(trackId: String, fraction: Float) {
    val cur = _state.value
    if (cur.activeTrackId != trackId) return
    val mp = mediaPlayer ?: return
    val total = cur.durationMs.coerceAtLeast(1L)
    val targetMs = (fraction.coerceIn(0f, 1f) * total).toInt()
    runCatching {
      mp.seekTo(targetMs)
      _state.update { it.copy(positionMs = targetMs.toLong()) }
    }
  }

  fun cyclePlaybackSpeed() {
    val next = when (_state.value.playbackSpeed) {
      1.0f -> 1.5f
      1.5f -> 2.0f
      else -> 1.0f
    }
    _state.update { it.copy(playbackSpeed = next) }
    mediaPlayer?.let { mp ->
      if (_state.value.isPlaying) applySpeed(mp, next)
    }
  }

  fun stop() {
    progressJob?.cancel()
    progressJob = null
    runCatching { mediaPlayer?.stop() }
    runCatching { mediaPlayer?.reset() }
    runCatching { mediaPlayer?.release() }
    mediaPlayer = null
    activeSource = null
    abandonFocus()
    _state.update {
      AudioPlaybackState(playbackSpeed = it.playbackSpeed)
    }
  }

  private fun applySpeed(mp: MediaPlayer, speed: Float) {
    runCatching {
      mp.playbackParams = mp.playbackParams.setSpeed(speed)
    }
  }

  private fun startProgressLoop() {
    progressJob?.cancel()
    progressJob = scope.launch {
      while (isActive && _state.value.isPlaying) {
        val pos = runCatching { mediaPlayer?.currentPosition?.toLong() }.getOrNull() ?: break
        val dur = runCatching { mediaPlayer?.duration?.toLong() }.getOrNull()?.takeIf { it > 0L }
        _state.update { st ->
          st.copy(
            positionMs = pos.coerceAtLeast(0L),
            durationMs = dur ?: st.durationMs,
          )
        }
        delay(80L)
      }
    }
  }

  private fun requestFocus(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build(),
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()
      audioFocusRequest = req
      audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      audioManager.requestAudioFocus(
        focusListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
  }

  private fun abandonFocus() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
      audioFocusRequest = null
    } else {
      @Suppress("DEPRECATION")
      runCatching { audioManager.abandonAudioFocus(focusListener) }
    }
  }
}
