package com.example.core.network

import com.example.core.common.AppResult
import com.squareup.moshi.Moshi
import java.io.IOException
import java.net.SocketTimeoutException
import retrofit2.HttpException
import retrofit2.Response

object ApiErrorParser {
  private val moshi = Moshi.Builder().build()
  private val adapter = moshi.adapter(ApiErrorEnvelope::class.java)

  fun parseErrorBody(rawBody: String?, httpStatus: Int?, retryAfterHeader: String? = null): AppResult.Error {
    val envelope = rawBody?.let { runCatching { adapter.fromJson(it) }.getOrNull() }
    val code = envelope?.error?.code ?: defaultCodeForStatus(httpStatus)
    val detailMsg = envelope?.error?.details?.firstOrNull()?.message
    val message = detailMsg
      ?: envelope?.error?.message
      ?: defaultMessageForStatus(httpStatus)
    val retryAfter = retryAfterHeader?.toLongOrNull()
    val retryable = envelope?.error?.retryable ?: (httpStatus == 429 || (httpStatus != null && httpStatus >= 500))
    return AppResult.Error(
      code = code,
      message = message,
      httpStatus = httpStatus,
      retryable = retryable,
      requestId = envelope?.meta?.requestId,
      retryAfterSeconds = retryAfter,
    )
  }

  private fun defaultCodeForStatus(status: Int?): String = when (status) {
    400 -> "VALIDATION_ERROR"
    401 -> "AUTH_REQUIRED"
    403 -> "PERMISSION_DENIED"
    404 -> "RESOURCE_NOT_FOUND"
    409 -> "RESOURCE_CONFLICT"
    413 -> "PAYLOAD_TOO_LARGE"
    415 -> "UNSUPPORTED_MEDIA_TYPE"
    422 -> "VALIDATION_ERROR"
    429 -> "RATE_LIMITED"
    in 500..599 -> "SERVER_ERROR"
    else -> "UNKNOWN_ERROR"
  }

  private fun defaultMessageForStatus(status: Int?): String = when (status) {
    400 -> "Invalid request. Please check your input."
    401 -> "Your session has expired. Please sign in again."
    403 -> "You do not have permission to perform this action."
    404 -> "This content is unavailable or no longer exists."
    409 -> "This state changed on the server. Refreshing latest status."
    413 -> "The selected file is too large."
    415 -> "Unsupported image format. Please choose JPEG, PNG, or WebP."
    422 -> "Please review the highlighted fields."
    429 -> "Too many requests right now. Please wait a moment and retry."
    in 500..599 -> "DevSphere servers are temporarily unavailable. Please try again shortly."
    else -> "Unable to complete request. Please try again."
  }
}

suspend fun <T> safeApiEnvelopeCall(
  call: suspend () -> Response<ApiSuccessEnvelope<T>>,
): AppResult<ApiSuccessEnvelope<T>> {
  return try {
    val response = call()
    if (response.isSuccessful) {
      val body = response.body()
      if (body != null && body.success && body.data != null) {
        AppResult.Success(
          data = body,
          requestId = body.meta?.requestId ?: response.headers()["X-Request-Id"],
        )
      } else {
        AppResult.Error(
          code = "EMPTY_RESPONSE",
          message = "Unexpected empty response from server.",
          httpStatus = response.code(),
          retryable = false,
          requestId = response.headers()["X-Request-Id"],
        )
      }
    } else {
      val raw = runCatching { response.errorBody()?.string() }.getOrNull()
      ApiErrorParser.parseErrorBody(
        rawBody = raw,
        httpStatus = response.code(),
        retryAfterHeader = response.headers()["Retry-After"],
      )
    }
  } catch (e: SocketTimeoutException) {
    AppResult.Error(
      code = "TIMEOUT",
      message = "Connection timed out. Showing saved content if available.",
      retryable = true,
    )
  } catch (e: IOException) {
    AppResult.Error(
      code = "NETWORK_UNAVAILABLE",
      message = "No internet connection. Changes will stay safely offline.",
      retryable = true,
    )
  } catch (e: HttpException) {
    val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
    ApiErrorParser.parseErrorBody(raw, e.code())
  } catch (e: kotlinx.coroutines.CancellationException) {
    throw e
  } catch (e: Exception) {
    AppResult.Error(
      code = "UNEXPECTED_ERROR",
      message = "Something went wrong while talking to DevSphere.",
      retryable = false,
    )
  }
}

suspend fun <T> safeApiCall(
  call: suspend () -> Response<ApiSuccessEnvelope<T>>,
): AppResult<T> = when (val res = safeApiEnvelopeCall(call)) {
  is AppResult.Success -> AppResult.Success(data = res.data.data!!, requestId = res.requestId)
  is AppResult.Error -> res
}
