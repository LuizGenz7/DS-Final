package com.example.core.network

import com.example.core.common.TimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Interceptor
import okhttp3.Response

data class MessagingApiTraceEntry(
  val timestampIso: String,
  val method: String,
  val url: String,
  val httpStatus: Int,
  val responseBody: String,
)

class MessagingApiTraceStore {
  private val _entries = MutableStateFlow<List<MessagingApiTraceEntry>>(emptyList())
  val entries: StateFlow<List<MessagingApiTraceEntry>> = _entries.asStateFlow()

  fun record(entry: MessagingApiTraceEntry) {
    _entries.update { current ->
      (listOf(entry) + current).take(20)
    }
  }
}

class MessagingApiTraceInterceptor(
  private val traceStore: MessagingApiTraceStore,
) : Interceptor {
  override fun intercept(chain: Interceptor.Chain): Response {
    val request = chain.request()
    val response = chain.proceed(request)
    val path = request.url.encodedPath
    if (path.contains("/conversations") || path.contains("/messages") || path.contains("/message-requests")) {
      val bodyPreview = runCatching {
        response.peekBody(256L * 1024L).string()
      }.getOrElse { err -> "<unable to peek body: ${err.message}>" }
      traceStore.record(
        MessagingApiTraceEntry(
          timestampIso = TimeUtils.nowIsoUtc(),
          method = request.method,
          url = request.url.toString(),
          httpStatus = response.code,
          responseBody = bodyPreview,
        ),
      )
    }
    return response
  }
}
