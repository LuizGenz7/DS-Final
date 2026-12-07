package com.example.core.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.core.common.AppResult
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

enum class AttachmentKind {
  IMAGE,
  VIDEO,
  AUDIO,
  DOCUMENT,
}

@JsonClass(generateAdapter = true)
data class CloudinaryUploadResultDto(
  @Json(name = "public_id") val publicId: String = "",
  @Json(name = "secure_url") val secureUrl: String = "",
)

data class UploadedAsset(
  val assetId: String,
  val url: String,
  val fileName: String? = null,
  val mimeType: String? = null,
  val sizeBytes: Long? = null,
  val mediaType: String? = null,
)

class CloudinaryUploader(
  private val context: Context,
  private val apiService: DevSphereApiService,
  private val plainHttpClient: OkHttpClient,
  private val moshi: Moshi,
) {
  companion object {
    const val MAX_IMAGE_BYTES = 10_485_760L // 10 MB general images
    const val MAX_MESSAGE_IMAGE_BYTES = 8_388_608L // 8 MB messaging images
    const val MAX_MEDIA_OR_DOC_BYTES = 15_728_640L // 15 MB video, audio & documents
    const val MAX_AUDIO_BYTES = 15_728_640L // 15 MB audio & voice notes
  }

  private val cloudinaryAdapter = moshi.adapter(CloudinaryUploadResultDto::class.java)

  suspend fun uploadImage(
    uri: Uri,
    purpose: String, // avatar|cover|post|project|community
  ): AppResult<UploadedAsset> = uploadAttachment(
    uri = uri,
    purpose = purpose,
    kind = AttachmentKind.IMAGE,
    maxBytesOverride = MAX_IMAGE_BYTES,
  )

  suspend fun uploadAttachment(
    uri: Uri,
    purpose: String,
    kind: AttachmentKind,
    maxBytesOverride: Long? = null,
    onProgress: ((Float) -> Unit)? = null,
  ): AppResult<UploadedAsset> = withContext(Dispatchers.IO) {
    try {
      onProgress?.invoke(0.05f)
      val resolver = context.contentResolver
      val displayName = queryDisplayName(uri)
      val rawMime = runCatching { resolver.getType(uri) }.getOrNull()
        ?.lowercase(Locale.ROOT)?.substringBefore(';')
        ?.takeIf { it != "application/octet-stream" }
        ?: inferMimeFromName(displayName)

      val maxBytes = maxBytesOverride ?: when (kind) {
        AttachmentKind.IMAGE -> if (purpose.startsWith("chat") || purpose.startsWith("message")) {
          MAX_MESSAGE_IMAGE_BYTES
        } else {
          MAX_IMAGE_BYTES
        }
        AttachmentKind.AUDIO -> MAX_AUDIO_BYTES
        AttachmentKind.VIDEO, AttachmentKind.DOCUMENT -> MAX_MEDIA_OR_DOC_BYTES
      }
      val maxMbLabel = (maxBytes / (1024L * 1024L)).coerceAtLeast(1L)

      val normalizedMime = when (kind) {
        AttachmentKind.IMAGE -> when (rawMime) {
          "image/jpeg", "image/jpg" -> "image/jpeg"
          "image/png" -> "image/png"
          "image/webp" -> "image/webp"
          "image/gif" -> "image/gif"
          else -> return@withContext AppResult.Error(
            code = "UNSUPPORTED_IMAGE_FORMAT",
            message = "Please choose a JPG, PNG, WEBP, or GIF image.",
          )
        }
        AttachmentKind.VIDEO -> when {
          rawMime?.startsWith("video/") == true -> rawMime
          else -> return@withContext AppResult.Error(
            code = "UNSUPPORTED_VIDEO_FORMAT",
            message = "Please select a supported video file (MP4, MOV, WEBM, MKV).",
          )
        }
        AttachmentKind.AUDIO -> when {
          rawMime?.startsWith("audio/") == true -> rawMime
          rawMime in setOf("video/mp4", "application/ogg") -> when {
            displayName?.endsWith(".ogg", true) == true -> "audio/ogg"
            else -> "audio/mp4"
          }
          else -> return@withContext AppResult.Error(
            code = "UNSUPPORTED_AUDIO_FORMAT",
            message = "Please select a supported audio file (M4A, AAC, MP3, WAV, or OGG).",
          )
        }
        AttachmentKind.DOCUMENT -> rawMime?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
      }

      val declaredSize = queryDeclaredSize(uri)
      if (declaredSize != null && declaredSize > maxBytes) {
        return@withContext AppResult.Error(
          code = "PAYLOAD_TOO_LARGE",
          message = "Selected file exceeds the $maxMbLabel MB limit.",
        )
      }

      val bytes = runCatching {
        resolver.openInputStream(uri)?.use { input ->
          val output = java.io.ByteArrayOutputStream()
          val buffer = ByteArray(8192)
          var total = 0L
          while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw IllegalArgumentException("File exceeds $maxMbLabel MB")
            output.write(buffer, 0, count)
          }
          output.toByteArray()
        }
      }.getOrNull() ?: return@withContext AppResult.Error(
        code = "FILE_READ_FAILED",
        message = "Could not read selected file, or it exceeds the $maxMbLabel MB limit.",
      )

      if (bytes.isEmpty() || bytes.size > maxBytes) {
        return@withContext AppResult.Error(
          code = "PAYLOAD_TOO_LARGE",
          message = "File must be between 1 byte and $maxMbLabel MB.",
        )
      }

      onProgress?.invoke(0.15f)
      val resourceType = when (kind) {
        AttachmentKind.IMAGE -> "image"
        AttachmentKind.VIDEO, AttachmentKind.AUDIO -> "video"
        AttachmentKind.DOCUMENT -> "raw"
      }
      val checksum = sha256Hex(bytes)
      val signRequest = ImageSignRequestDto(
        purpose = purpose,
        contentType = normalizedMime,
        sizeBytes = bytes.size.toLong(),
        checksum = checksum,
        fileName = displayName,
        resourceType = resourceType,
      )

      var usedMediaEndpoint = kind != AttachmentKind.IMAGE
      val signResult = if (usedMediaEndpoint) {
        val mediaSign = safeApiCall { apiService.signMediaUpload(signRequest) }
        if (mediaSign is AppResult.Error && mediaSign.httpStatus in listOf(404, 405, 501)) {
          usedMediaEndpoint = false
          safeApiCall { apiService.signImageUpload(signRequest) }
        } else {
          mediaSign
        }
      } else {
        safeApiCall { apiService.signImageUpload(signRequest) }
      }

      val signData = when (signResult) {
        is AppResult.Error -> return@withContext signResult
        is AppResult.Success -> signResult.data
      }

      val multipartBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
      signData.uploadFields.forEach { (k, v) ->
        multipartBuilder.addFormDataPart(k, v)
      }
      val fallbackExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(normalizedMime)
        ?: when (normalizedMime) {
          "image/png" -> "png"
          "image/webp" -> "webp"
          "image/gif" -> "gif"
          "image/jpeg" -> "jpg"
          "video/mp4" -> "mp4"
          "audio/mp4", "audio/m4a" -> "m4a"
          "audio/aac" -> "aac"
          "audio/mpeg" -> "mp3"
          "audio/wav", "audio/x-wav" -> "wav"
          "audio/ogg" -> "ogg"
          "application/pdf" -> "pdf"
          else -> "bin"
        }
      val uploadFilename = displayName?.takeIf { it.isNotBlank() } ?: "upload.$fallbackExt"
      val partBody = ProgressByteRequestBody(
        bytes = bytes,
        contentType = normalizedMime.toMediaTypeOrNull(),
        onProgress = { fraction -> onProgress?.invoke(0.20f + fraction * 0.70f) },
      )
      multipartBuilder.addFormDataPart(
        name = "file",
        filename = uploadFilename,
        body = partBody,
      )

      val uploadRequest = Request.Builder()
        .url(signData.uploadUrl)
        .post(multipartBuilder.build())
        .build()

      val providerResponse = runCatching {
        plainHttpClient.newCall(uploadRequest).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          resp.isSuccessful to raw
        }
      }.getOrElse {
        return@withContext AppResult.Error(
          code = "UPLOAD_FAILED",
          message = "Could not upload attachment. Check your connection and retry.",
          retryable = true,
        )
      }

      if (!providerResponse.first) {
        return@withContext AppResult.Error(
          code = "UPLOAD_FAILED",
          message = "Storage provider rejected the upload. Please try another file.",
          retryable = true,
        )
      }

      onProgress?.invoke(0.92f)
      val parsedProvider = runCatching { cloudinaryAdapter.fromJson(providerResponse.second) }.getOrNull()
      val providerAssetId = parsedProvider?.publicId?.takeIf { it.isNotBlank() } ?: signData.assetId
      val secureUrl = parsedProvider?.secureUrl?.takeIf { it.isNotBlank() }
        ?: signData.publicDeliveryUrl
        ?: ""

      val completeReq = ImageCompleteRequestDto(
        assetId = signData.assetId,
        providerAssetId = providerAssetId,
        secureUrl = secureUrl,
      )
      val completeResult = if (usedMediaEndpoint) {
        val res = safeApiCall { apiService.completeMediaUpload(completeReq) }
        if (res is AppResult.Error && res.httpStatus in listOf(404, 405, 501)) {
          safeApiCall { apiService.completeImageUpload(completeReq) }
        } else {
          res
        }
      } else {
        safeApiCall { apiService.completeImageUpload(completeReq) }
      }

      val mediaTypeLabel = when (kind) {
        AttachmentKind.IMAGE -> "image"
        AttachmentKind.VIDEO -> "video"
        AttachmentKind.AUDIO -> "audio"
        AttachmentKind.DOCUMENT -> "document"
      }
      when (completeResult) {
        is AppResult.Error -> completeResult
        is AppResult.Success -> {
          onProgress?.invoke(1.0f)
          AppResult.Success(
            UploadedAsset(
              assetId = completeResult.data.assetId.ifBlank { signData.assetId },
              url = completeResult.data.url.ifBlank { secureUrl },
              fileName = uploadFilename,
              mimeType = normalizedMime,
              sizeBytes = bytes.size.toLong(),
              mediaType = mediaTypeLabel,
            ),
          )
        }
      }
    } catch (ce: kotlinx.coroutines.CancellationException) {
      throw ce
    } catch (_: OutOfMemoryError) {
      AppResult.Error(
        code = "PAYLOAD_TOO_LARGE",
        message = "Selected file is too large to process. Please choose a smaller file.",
      )
    } catch (t: Throwable) {
      AppResult.Error(
        code = "UPLOAD_FAILED",
        message = t.localizedMessage ?: "Failed to upload selected file. Please try again.",
        retryable = true,
      )
    }
  }

  private fun queryDisplayName(uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) cursor.getString(idx) else null
      } else {
        null
      }
    }
  }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

  private fun queryDeclaredSize(uri: Uri): Long? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
      } else {
        null
      }
    }
  }.getOrNull()

  private fun inferMimeFromName(fileName: String?): String? {
    val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
      ?: return null
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
      "md" -> "text/markdown"
      "json" -> "application/json"
      "csv" -> "text/csv"
      "pdf" -> "application/pdf"
      "mp4" -> "video/mp4"
      "mov" -> "video/quicktime"
      "webm" -> "video/webm"
      "mkv" -> "video/x-matroska"
      "m4a" -> "audio/mp4"
      "aac" -> "audio/aac"
      "mp3" -> "audio/mpeg"
      "wav" -> "audio/wav"
      "ogg", "opus" -> "audio/ogg"
      else -> null
    }
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
  }
}

private class ProgressByteRequestBody(
  private val bytes: ByteArray,
  private val contentType: MediaType?,
  private val onProgress: (Float) -> Unit,
) : RequestBody() {
  override fun contentType(): MediaType? = contentType
  override fun contentLength(): Long = bytes.size.toLong()
  override fun writeTo(sink: BufferedSink) {
    val chunkSize = 16 * 1024
    var offset = 0
    val total = bytes.size.coerceAtLeast(1)
    while (offset < bytes.size) {
      val toWrite = minOf(chunkSize, bytes.size - offset)
      sink.write(bytes, offset, toWrite)
      offset += toWrite
      onProgress((offset.toFloat() / total.toFloat()).coerceIn(0f, 1f))
    }
  }
}
