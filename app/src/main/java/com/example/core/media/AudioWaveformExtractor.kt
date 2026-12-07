package com.example.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExtractedAudioMetadata(
  val durationMs: Long,
  val waveform: List<Float>,
)

/**
 * Extracts genuine audio duration & RMS PCM waveform peaks from local audio URIs using
 * MediaExtractor + MediaCodec + MediaMetadataRetriever (with deterministic byte-envelope fallback).
 * Never synthesizes random waveforms.
 */
object AudioWaveformExtractor {

  private const val DEFAULT_BAR_COUNT = 40

  suspend fun extract(
    context: Context,
    uri: Uri,
    barCount: Int = DEFAULT_BAR_COUNT,
  ): ExtractedAudioMetadata = withContext(Dispatchers.IO) {
    val metadataDuration = readDurationMetadata(context, uri)
    val decoded = runCatching { decodePcmWaveform(context, uri, barCount) }.getOrNull()
    if (decoded != null && decoded.waveform.isNotEmpty()) {
      return@withContext decoded.copy(
        durationMs = maxOf(decoded.durationMs, metadataDuration),
      )
    }

    val byteFallback = runCatching { computeByteEnvelope(context, uri, barCount) }.getOrNull()
      ?: List(barCount) { 0.2f }
    ExtractedAudioMetadata(
      durationMs = metadataDuration,
      waveform = byteFallback,
    )
  }

  private fun readDurationMetadata(context: Context, uri: Uri): Long = runCatching {
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, uri)
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
    } finally {
      runCatching { retriever.release() }
    }
  }.getOrDefault(0L)

  private fun decodePcmWaveform(
    context: Context,
    uri: Uri,
    barCount: Int,
  ): ExtractedAudioMetadata? {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(context, uri, null)
      var audioTrack = -1
      var trackFormat: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val fmt = extractor.getTrackFormat(i)
        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/")) {
          audioTrack = i
          trackFormat = fmt
          break
        }
      }
      if (audioTrack < 0 || trackFormat == null) return null

      extractor.selectTrack(audioTrack)
      val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
      val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
        trackFormat.getLong(MediaFormat.KEY_DURATION)
      } else 0L

      val codec = MediaCodec.createDecoderByType(mime)
      codec.configure(trackFormat, null, null, 0)
      codec.start()

      val bufferInfo = MediaCodec.BufferInfo()
      val bucketEnergy = DoubleArray(barCount)
      val bucketCounts = IntArray(barCount)
      var sampleCursor = 0L
      var inputDone = false
      var outputDone = false
      val chunkSamples = mutableListOf<Float>()

      try {
        while (!outputDone) {
          if (!inputDone) {
            val inIdx = codec.dequeueInputBuffer(5_000L)
            if (inIdx >= 0) {
              val inBuf = codec.getInputBuffer(inIdx)
              val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
              if (sampleSize < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }

          val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
          if (outIdx >= 0) {
            val outBuf = codec.getOutputBuffer(outIdx)
            if (outBuf != null && bufferInfo.size > 0) {
              outBuf.position(bufferInfo.offset)
              outBuf.limit(bufferInfo.offset + bufferInfo.size)
              val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
              val step = maxOf(1, shorts.remaining() / 64)
              var sumSq = 0.0
              var count = 0
              var i = 0
              while (i < shorts.remaining()) {
                val s = shorts.get(i) / 32768.0
                sumSq += s * s
                count++
                i += step
              }
              if (count > 0) {
                val rms = sqrt(sumSq / count).toFloat().coerceIn(0f, 1f)
                if (durationUs > 0L) {
                  val frac = (bufferInfo.presentationTimeUs.toDouble() / durationUs.toDouble()).coerceIn(0.0, 0.9999)
                  val bucket = (frac * barCount).toInt().coerceIn(0, barCount - 1)
                  bucketEnergy[bucket] += rms.toDouble()
                  bucketCounts[bucket]++
                } else {
                  chunkSamples += rms
                }
              }
              sampleCursor += bufferInfo.size
            }
            codec.releaseOutputBuffer(outIdx, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
          // Guard against corrupted endless streams
          if (sampleCursor > 64L * 1024L * 1024L) break
        }
      } finally {
        runCatching { codec.stop() }
        runCatching { codec.release() }
      }

      val waveform = if (durationUs > 0L && bucketCounts.any { it > 0 }) {
        val raw = List(barCount) { idx ->
          if (bucketCounts[idx] > 0) (bucketEnergy[idx] / bucketCounts[idx]).toFloat() else 0.08f
        }
        normalizeWaveform(raw)
      } else {
        resampleAmplitudes(chunkSamples, barCount)
      }

      return ExtractedAudioMetadata(
        durationMs = durationUs / 1000L,
        waveform = waveform,
      )
    } finally {
      runCatching { extractor.release() }
    }
  }

  private fun computeByteEnvelope(context: Context, uri: Uri, barCount: Int): List<Float> {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return emptyList()
    if (bytes.isEmpty()) return List(barCount) { 0.15f }
    val chunkSize = maxOf(1, bytes.size / barCount)
    val bars = (0 until barCount).map { idx ->
      val start = idx * chunkSize
      val end = minOf(bytes.size, start + chunkSize)
      if (start >= end) 0.1f else {
        var acc = 0.0
        var n = 0
        var i = start
        val stride = maxOf(1, (end - start) / 64)
        while (i < end) {
          acc += abs(bytes[i].toInt()) / 128.0
          n++
          i += stride
        }
        if (n == 0) 0.1f else (acc / n).toFloat()
      }
    }
    return normalizeWaveform(bars)
  }

  fun resampleAmplitudes(samples: List<Float>, targetCount: Int = DEFAULT_BAR_COUNT): List<Float> {
    if (targetCount <= 0) return emptyList()
    if (samples.isEmpty()) return List(targetCount) { 0.16f }
    val raw = List(targetCount) { idx ->
      val start = (idx * samples.size) / targetCount
      val end = maxOf(start + 1, ((idx + 1) * samples.size) / targetCount).coerceAtMost(samples.size)
      var sum = 0f
      for (i in start until end) sum += samples[i]
      sum / (end - start).coerceAtLeast(1)
    }
    return normalizeWaveform(raw)
  }

  fun normalizeWaveform(raw: List<Float>): List<Float> {
    if (raw.isEmpty()) return emptyList()
    val maxVal = raw.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
    return raw.map { v ->
      val scaled = if (maxVal < 0.85f) (v / maxVal) * 0.9f else v
      scaled.coerceIn(0.08f, 1.0f)
    }
  }
}
