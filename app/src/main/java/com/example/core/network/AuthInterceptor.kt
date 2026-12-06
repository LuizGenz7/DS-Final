package com.example.core.network

import com.example.BuildConfig
import com.example.core.security.FirebaseAuthGateway
import com.example.core.security.TokenFetchResult
import com.squareup.moshi.Moshi
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

data class AuthSessionInvalidatedEvent(
  val code: String,
  val message: String,
)

class AuthInterceptor(
  private val firebaseAuthGateway: FirebaseAuthGateway,
  private val moshi: Moshi = Moshi.Builder().build(),
  private val appVersion: String = BuildConfig.VERSION_NAME,
) : Interceptor {

  private val errorAdapter = moshi.adapter(ApiErrorEnvelope::class.java)
  private val refreshLock = Any()
  private val eventScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _sessionInvalidatedEvents = MutableSharedFlow<AuthSessionInvalidatedEvent>(extraBufferCapacity = 1)
  val sessionInvalidatedEvents: SharedFlow<AuthSessionInvalidatedEvent> = _sessionInvalidatedEvents.asSharedFlow()

  override fun intercept(chain: Interceptor.Chain): Response {
    val original = chain.request()
    val requestId = "and_${UUID.randomUUID()}"
    val guestAllowed = isGuestAllowedRoute(original)

    val baseBuilder = original.newBuilder()
      .header("Accept", "application/json")
      .header("X-Client-Platform", "android")
      .header("X-App-Version", appVersion)
      .header("X-Request-Id", requestId)

    val initialTokenResult = firebaseAuthGateway.fetchIdTokenBlocking(forceRefresh = false)
    val usedToken: String? = when (initialTokenResult) {
      is TokenFetchResult.Token -> {
        baseBuilder.header("Authorization", "${NetworkConfig.AUTH_HEADER_PREFIX}${initialTokenResult.value}")
        initialTokenResult.value
      }
      TokenFetchResult.NoUser -> {
        if (!guestAllowed) {
          return syntheticErrorResponse(
            request = baseBuilder.build(),
            httpCode = 401,
            code = "NO_SIGNED_IN_USER",
            message = "Please sign in to continue.",
            retryable = false,
            requestId = requestId,
          )
        }
        null
      }
      is TokenFetchResult.InvalidSession -> {
        invalidateFirebaseSession(initialTokenResult.code, initialTokenResult.message)
        return syntheticErrorResponse(
          request = baseBuilder.build(),
          httpCode = 401,
          code = initialTokenResult.code,
          message = initialTokenResult.message,
          retryable = false,
          requestId = requestId,
        )
      }
      is TokenFetchResult.RecoverableError -> {
        if (guestAllowed) {
          null
        } else if (initialTokenResult.code == "NETWORK_UNAVAILABLE") {
          throw IOException(initialTokenResult.message)
        } else {
          return syntheticErrorResponse(
            request = baseBuilder.build(),
            httpCode = 503,
            code = initialTokenResult.code,
            message = initialTokenResult.message,
            retryable = true,
            requestId = requestId,
          )
        }
      }
    }

    val firstResponse = chain.proceed(baseBuilder.build())
    if (firstResponse.code != 401 || usedToken == null) {
      return firstResponse
    }

    // Inspect backend 401 reason before deciding whether Firebase ID token refresh is warranted.
    val errorBody = parsePeekedError(firstResponse)
    val backendCode = errorBody?.error?.code?.uppercase().orEmpty()
    val backendMessage = errorBody?.error?.message

    if (backendCode in PERMANENT_SESSION_INVALIDATION_CODES) {
      invalidateFirebaseSession(
        code = backendCode,
        message = backendMessage ?: "Your session is no longer valid. Please sign in again.",
      )
      return firstResponse
    }

    if (backendCode in NON_TOKEN_401_CODES) {
      // e.g. ACCOUNT_SUSPENDED, EMAIL_NOT_VERIFIED, BACKEND_ACCOUNT_MISSING -> do NOT loop or wipe Firebase session blindly.
      return firstResponse
    }

    // Single synchronized force-refresh attempt on a token-related/unspecified 401.
    // Firebase SDK retains the long-lived refresh credential; this only renews the short-lived ID token.
    val refreshResult = synchronized(refreshLock) {
      val currentCached = firebaseAuthGateway.fetchIdTokenBlocking(forceRefresh = false)
      if (currentCached is TokenFetchResult.Token && currentCached.value != usedToken) {
        currentCached
      } else {
        firebaseAuthGateway.fetchIdTokenBlocking(forceRefresh = true)
      }
    }

    return when (refreshResult) {
      is TokenFetchResult.Token -> {
        firstResponse.close()
        val retryRequest = original.newBuilder()
          .header("Accept", "application/json")
          .header("X-Client-Platform", "android")
          .header("X-App-Version", appVersion)
          .header("X-Request-Id", "and_${UUID.randomUUID()}")
          .header("Authorization", "${NetworkConfig.AUTH_HEADER_PREFIX}${refreshResult.value}")
          .build()

        val retryResponse = chain.proceed(retryRequest)
        if (retryResponse.code == 401) {
          val retryError = parsePeekedError(retryResponse)
          val retryCode = retryError?.error?.code?.uppercase().orEmpty()
          if (retryCode in PERMANENT_SESSION_INVALIDATION_CODES) {
            invalidateFirebaseSession(
              code = retryCode,
              message = retryError?.error?.message ?: "Your authentication session expired or was revoked. Please sign in again.",
            )
          }
        }
        retryResponse
      }
      is TokenFetchResult.InvalidSession -> {
        firstResponse.close()
        invalidateFirebaseSession(refreshResult.code, refreshResult.message)
        syntheticErrorResponse(
          request = original,
          httpCode = 401,
          code = refreshResult.code,
          message = refreshResult.message,
          retryable = false,
          requestId = requestId,
        )
      }
      TokenFetchResult.NoUser -> {
        invalidateFirebaseSession("NO_SIGNED_IN_USER", "Your session ended. Please sign in again.")
        firstResponse
      }
      is TokenFetchResult.RecoverableError -> {
        // Network/Firebase transient issue during refresh: do not sign user out.
        firstResponse
      }
    }
  }

  private fun parsePeekedError(response: Response): ApiErrorEnvelope? = runCatching {
    val raw = response.peekBody(4096).string()
    if (raw.isBlank()) null else errorAdapter.fromJson(raw)
  }.getOrNull()

  private fun invalidateFirebaseSession(code: String, message: String) {
    firebaseAuthGateway.signOut()
    eventScope.launch {
      _sessionInvalidatedEvents.emit(AuthSessionInvalidatedEvent(code = code, message = message))
    }
  }

  private fun syntheticErrorResponse(
    request: Request,
    httpCode: Int,
    code: String,
    message: String,
    retryable: Boolean,
    requestId: String,
  ): Response {
    val envelope = ApiErrorEnvelope(
      success = false,
      error = ApiErrorBodyDto(
        code = code,
        message = message,
        retryable = retryable,
      ),
      meta = MetaDto(requestId = requestId),
    )
    val json = errorAdapter.toJson(envelope)
    return Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(httpCode)
      .message(message)
      .body(json.toResponseBody("application/json; charset=utf-8".toMediaType()))
      .build()
  }

  private fun isGuestAllowedRoute(request: Request): Boolean {
    if (!request.method.equals("GET", ignoreCase = true)) return false
    val path = request.url.encodedPath
    return path.endsWith("/health") ||
      path.endsWith("/app/config") ||
      path.endsWith("/legal/documents") ||
      path.contains("/catalog/") ||
      path.endsWith("/feed") ||
      (path.contains("/posts/") && !path.contains("/posts/me")) ||
      (path.contains("/profiles/") && !path.contains("/profiles/me")) ||
      path.endsWith("/communities") ||
      path.contains("/communities/") ||
      path.endsWith("/projects") ||
      path.contains("/projects/") ||
      path.endsWith("/search") ||
      path.contains("/discover/") ||
      path.endsWith("/recommendations") ||
      path.endsWith("/support") ||
      path.endsWith("/supporters")
  }

  companion object {
    private val PERMANENT_SESSION_INVALIDATION_CODES = setOf(
      "TOKEN_REVOKED",
      "ID_TOKEN_REVOKED",
      "SESSION_REVOKED",
      "USER_DISABLED",
      "ACCOUNT_DISABLED",
      "AUTH_USER_DISABLED",
      "AUTH_TOKEN_REVOKED",
      "INVALID_SESSION",
      "ERROR_USER_DISABLED",
      "ERROR_USER_NOT_FOUND",
      "ERROR_USER_TOKEN_EXPIRED",
    )

    private val NON_TOKEN_401_CODES = setOf(
      "EMAIL_NOT_VERIFIED",
      "ACCOUNT_SUSPENDED",
      "BACKEND_ACCOUNT_MISSING",
      "ACCOUNT_NOT_FOUND",
    )
  }
}
