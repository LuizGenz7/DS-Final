package com.example.feature.auth

import com.example.BuildConfig
import com.example.core.common.AppResult
import com.example.core.database.DevSphereDatabase
import com.example.core.network.AppBootstrapDto
import com.example.core.network.AuthUserDto
import com.example.core.network.DevSphereApiService
import com.example.core.network.LoginDeviceDto
import com.example.core.network.LoginRequestDto
import com.example.core.network.LoginResponseDto
import com.example.core.network.LogoutRequestDto
import com.example.core.network.RegisterRequestDto
import com.example.core.network.RegisterResponseDto
import com.example.core.network.SessionInfoDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionMetadata
import com.example.core.security.AuthSessionStorage
import com.example.core.security.FirebaseAuthGateway
import com.example.core.security.FirebaseAuthOpResult
import com.example.core.security.FirebaseUserSnapshot
import com.example.core.security.TokenFetchResult
import com.example.core.sync.OutboxManager
import com.example.notifications.PushTokenManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthRepository(
  private val api: DevSphereApiService,
  private val firebaseAuth: FirebaseAuthGateway,
  private val sessionStorage: AuthSessionStorage,
  private val database: DevSphereDatabase,
  private val outboxManager: OutboxManager,
  private val pushTokenManager: PushTokenManager,
  private val externalScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
  private val appVersion: String = BuildConfig.VERSION_NAME,
) {
  val sessionMetadata: StateFlow<AuthSessionMetadata?> = sessionStorage.sessionMetadata
  val guestMode: StateFlow<Boolean> = sessionStorage.guestMode
  val firebaseUserState: Flow<FirebaseUserSnapshot?> = firebaseAuth.observeAuthState()

  @Volatile
  private var suppressAuthObserverCleanup = false

  init {
    externalScope.launch {
      var sawSignedInUser = firebaseAuth.currentUser() != null
      firebaseAuth.observeAuthState().collect { user ->
        if (suppressAuthObserverCleanup) return@collect
        if (user == null) {
          if (sawSignedInUser && sessionStorage.sessionMetadata.value != null) {
            clearLocalSessionOnly()
          }
          sawSignedInUser = false
        } else {
          sawSignedInUser = true
          val current = sessionStorage.sessionMetadata.value
          if (current != null && current.accountId == user.uid && user.emailVerified && !current.emailVerified) {
            sessionStorage.updateMetadata { it.copy(emailVerified = true) }
          }
        }
      }
    }
  }

  fun hasActiveSession(): Boolean =
    firebaseAuth.currentUser() != null && sessionStorage.hasActiveSession()

  fun currentFirebaseUser(): FirebaseUserSnapshot? = firebaseAuth.currentUser()

  fun enterGuestMode() {
    sessionStorage.setGuestMode(true)
  }

  fun exitGuestMode() {
    sessionStorage.setGuestMode(false)
  }

  suspend fun register(
    displayName: String,
    username: String,
    email: String,
    password: String,
  ): AppResult<RegisterResponseDto> {
    val cleanDisplayName = displayName.trim()
    val cleanUsername = username.trim()
    val cleanEmail = email.trim()
    val previousAccountId = sessionStorage.getCurrentAccountId()

    suppressAuthObserverCleanup = true
    return try {
      val createdUser = when (
        val createRes = firebaseAuth.createUserWithEmailAndPassword(
          email = cleanEmail,
          password = password,
          displayName = cleanDisplayName,
        )
      ) {
        is FirebaseAuthOpResult.Success -> createRes.data
        is FirebaseAuthOpResult.Error -> {
          return AppResult.Error(
            code = createRes.code,
            message = createRes.message,
            retryable = createRes.retryable,
          )
        }
      }

      val verificationSent = firebaseAuth.sendEmailVerification() is FirebaseAuthOpResult.Success

      when (val tokenRes = firebaseAuth.fetchIdToken(forceRefresh = true)) {
        is TokenFetchResult.InvalidSession -> {
          firebaseAuth.deleteCurrentUserIfFresh()
          firebaseAuth.signOut()
          return AppResult.Error(tokenRes.code, tokenRes.message, httpStatus = 401)
        }
        is TokenFetchResult.RecoverableError -> {
          firebaseAuth.deleteCurrentUserIfFresh()
          firebaseAuth.signOut()
          return AppResult.Error(tokenRes.code, tokenRes.message, retryable = true)
        }
        TokenFetchResult.NoUser -> {
          return AppResult.Error("NO_SIGNED_IN_USER", "Unable to initialize Firebase session.")
        }
        is TokenFetchResult.Token -> Unit
      }

      val backendRes = safeApiCall {
        api.register(
          RegisterRequestDto(
            firebaseUid = createdUser.uid,
            displayName = cleanDisplayName,
            username = cleanUsername,
            email = createdUser.email ?: cleanEmail,
          ),
        )
      }

      when (backendRes) {
        is AppResult.Success -> {
          val data = backendRes.data
          if (!data.emailVerificationRequired) {
            val userDto = data.user
            switchAccountScopeIfNeeded(previousAccountId, createdUser.uid)
            sessionStorage.saveSessionMetadata(
              AuthSessionMetadata(
                accountId = createdUser.uid,
                username = userDto?.username?.ifBlank { cleanUsername } ?: cleanUsername,
                displayName = userDto?.displayName?.ifBlank { cleanDisplayName } ?: cleanDisplayName,
                email = userDto?.email?.ifBlank { cleanEmail } ?: (createdUser.email ?: cleanEmail),
                avatarUrl = userDto?.avatarUrl ?: createdUser.photoUrl,
                emailVerified = userDto?.emailVerified ?: createdUser.emailVerified,
                onboardingRequired = userDto?.onboardingRequired ?: true,
                accountStatus = userDto?.accountStatus ?: "active",
              ),
            )
            pushTokenManager.registerCurrentTokenIfAvailable()
          }
          AppResult.Success(
            data.copy(
              firebaseUid = createdUser.uid,
              verificationSent = verificationSent || data.verificationSent,
            ),
          )
        }
        is AppResult.Error -> {
          // Clean up freshly created Firebase account if backend rejects registration (e.g. username taken).
          if (!backendRes.retryable) {
            firebaseAuth.deleteCurrentUserIfFresh()
            firebaseAuth.signOut()
          }
          backendRes
        }
      }
    } finally {
      suppressAuthObserverCleanup = false
    }
  }

  suspend fun login(email: String, password: String): AppResult<LoginResponseDto> {
    val cleanEmail = email.trim()
    val previousAccountId = sessionStorage.getCurrentAccountId()
    val deviceId = sessionStorage.getOrCreateDeviceId()

    suppressAuthObserverCleanup = true
    return try {
      val signedInUser = when (
        val signInRes = firebaseAuth.signInWithEmailAndPassword(cleanEmail, password)
      ) {
        is FirebaseAuthOpResult.Success -> signInRes.data
        is FirebaseAuthOpResult.Error -> {
          return AppResult.Error(
            code = signInRes.code,
            message = signInRes.message,
            retryable = signInRes.retryable,
          )
        }
      }

      when (val tokenRes = firebaseAuth.fetchIdToken(forceRefresh = true)) {
        is TokenFetchResult.InvalidSession -> {
          firebaseAuth.signOut()
          return AppResult.Error(tokenRes.code, tokenRes.message, httpStatus = 401)
        }
        is TokenFetchResult.RecoverableError -> {
          firebaseAuth.signOut()
          return AppResult.Error(tokenRes.code, tokenRes.message, retryable = true)
        }
        TokenFetchResult.NoUser -> {
          return AppResult.Error("NO_SIGNED_IN_USER", "Firebase sign-in failed to establish a user session.")
        }
        is TokenFetchResult.Token -> Unit
      }

      val loginRequest = LoginRequestDto(
        firebaseUid = signedInUser.uid,
        email = signedInUser.email ?: cleanEmail,
        device = LoginDeviceDto(
          deviceId = deviceId,
          platform = "android",
          appVersion = appVersion,
        ),
      )

      var result = safeApiCall { api.login(loginRequest) }
      if (result is AppResult.Error && isTransientBackendLoginFailure(result)) {
        kotlinx.coroutines.delay(500L)
        result = safeApiCall { api.login(loginRequest) }
      }
      if (result is AppResult.Error && isTransientBackendLoginFailure(result)) {
        when (val meFallback = safeApiCall { api.getAuthMe() }) {
          is AppResult.Success -> {
            result = AppResult.Success(LoginResponseDto(user = meFallback.data.user), requestId = meFallback.requestId)
          }
          is AppResult.Error -> {
            if (
              meFallback.code == "EMAIL_NOT_VERIFIED" ||
              meFallback.code == "ACCOUNT_SUSPENDED" ||
              meFallback.httpStatus == 404 ||
              meFallback.code in BACKEND_ACCOUNT_MISSING_CODES ||
              meFallback.code in PERMANENT_INVALID_SESSION_CODES
            ) {
              result = meFallback
            }
          }
        }
      }

      when (result) {
        is AppResult.Success -> {
          val user = result.data.user
          if (user.accountStatus.equals("suspended", ignoreCase = true)) {
            firebaseAuth.signOut()
            clearLocalSessionOnly()
            return AppResult.Error(
              code = "ACCOUNT_SUSPENDED",
              message = "This DevSphere account has been suspended.",
              httpStatus = 403,
            )
          }

          val firebaseUid = signedInUser.uid
          switchAccountScopeIfNeeded(previousAccountId, firebaseUid)

          sessionStorage.saveSessionMetadata(
            AuthSessionMetadata(
              accountId = firebaseUid,
              username = user.username,
              displayName = user.displayName.ifBlank { signedInUser.displayName ?: user.username },
              email = user.email.ifBlank { signedInUser.email ?: cleanEmail },
              avatarUrl = user.avatarUrl ?: signedInUser.photoUrl,
              emailVerified = user.emailVerified || signedInUser.emailVerified,
              onboardingRequired = user.onboardingRequired,
              accountStatus = user.accountStatus,
            ),
          )
          pushTokenManager.registerCurrentTokenIfAvailable()
          AppResult.Success(result.data)
        }
        is AppResult.Error -> {
          when {
            result.code == "EMAIL_NOT_VERIFIED" -> {
              // Keep Firebase user signed in so VERIFY_EMAIL screen can resend / reload status.
            }
            result.httpStatus == 404 || result.code in BACKEND_ACCOUNT_MISSING_CODES -> {
              firebaseAuth.signOut()
              return AppResult.Error(
                code = "BACKEND_ACCOUNT_MISSING",
                message = "No DevSphere profile exists for this Firebase account yet. Create an account to finish setup.",
                httpStatus = 404,
              )
            }
            result.code == "ACCOUNT_SUSPENDED" -> {
              firebaseAuth.signOut()
            }
            result.code in PERMANENT_INVALID_SESSION_CODES -> {
              firebaseAuth.signOut()
            }
            else -> {
              // On transient backend login sync errors, clear incomplete session unless it's verification-pending.
              firebaseAuth.signOut()
            }
          }
          result
        }
      }
    } finally {
      suppressAuthObserverCleanup = false
    }
  }

  suspend fun refreshMeAndBootstrap(): AppResult<AppBootstrapDto?> {
    val firebaseUser = firebaseAuth.currentUser()
    if (firebaseUser == null) {
      if (sessionStorage.sessionMetadata.value != null) {
        clearLocalSessionOnly()
      }
      return AppResult.Success(null)
    }

    when (val tokenRes = firebaseAuth.fetchIdToken(forceRefresh = false)) {
      is TokenFetchResult.InvalidSession -> {
        firebaseAuth.signOut()
        clearLocalSessionOnly()
        return AppResult.Error(tokenRes.code, tokenRes.message, httpStatus = 401)
      }
      TokenFetchResult.NoUser -> {
        clearLocalSessionOnly()
        return AppResult.Success(null)
      }
      is TokenFetchResult.RecoverableError -> {
        // Offline or Firebase transient failure: preserve existing local session for offline reading.
        return AppResult.Success(null)
      }
      is TokenFetchResult.Token -> Unit
    }

    val meRes = safeApiCall { api.getAuthMe() }
    when (meRes) {
      is AppResult.Success -> {
        val u: AuthUserDto = meRes.data.user
        if (u.accountStatus.equals("suspended", ignoreCase = true)) {
          firebaseAuth.signOut()
          clearLocalSessionOnly()
          return AppResult.Error(
            code = "ACCOUNT_SUSPENDED",
            message = "This DevSphere account has been suspended.",
            httpStatus = 403,
          )
        }
        val uid = firebaseUser.uid
        val previous = sessionStorage.sessionMetadata.value
        if (previous != null && previous.accountId != uid) {
          switchAccountScopeIfNeeded(previous.accountId, uid)
        }
        sessionStorage.saveSessionMetadata(
          AuthSessionMetadata(
            accountId = uid,
            username = u.username.ifBlank { previous?.username ?: "" },
            displayName = u.displayName.ifBlank { firebaseUser.displayName ?: previous?.displayName ?: u.username },
            email = u.email.ifBlank { firebaseUser.email ?: previous?.email ?: "" },
            avatarUrl = u.avatarUrl ?: previous?.avatarUrl ?: firebaseUser.photoUrl,
            emailVerified = u.emailVerified || firebaseUser.emailVerified,
            onboardingRequired = u.onboardingRequired,
            accountStatus = u.accountStatus,
          ),
        )
      }
      is AppResult.Error -> {
        if (meRes.code in PERMANENT_INVALID_SESSION_CODES) {
          firebaseAuth.signOut()
          clearLocalSessionOnly()
          return meRes
        }
        if (meRes.code == "ACCOUNT_SUSPENDED") {
          firebaseAuth.signOut()
          clearLocalSessionOnly()
          return meRes
        }
        if (meRes.httpStatus == 404 || meRes.code in BACKEND_ACCOUNT_MISSING_CODES) {
          return meRes
        }
        if (meRes.httpStatus == 401 && meRes.code != "EMAIL_NOT_VERIFIED") {
          return meRes
        }
        // Network/5xx errors: fall through and allow cached local session usage.
        if (meRes.retryable) {
          return AppResult.Success(null)
        }
      }
    }

    val bootRes = safeApiCall { api.getAppBootstrap() }
    if (bootRes is AppResult.Success) {
      sessionStorage.updateMetadata {
        it.copy(onboardingRequired = bootRes.data.onboardingRequired)
      }
      return AppResult.Success(bootRes.data)
    }
    return AppResult.Success(null)
  }

  suspend fun resendVerification(): AppResult<Unit> =
    when (val res = firebaseAuth.sendEmailVerification()) {
      is FirebaseAuthOpResult.Success -> AppResult.Success(Unit)
      is FirebaseAuthOpResult.Error -> AppResult.Error(res.code, res.message, retryable = res.retryable)
    }

  suspend fun checkEmailVerification(): AppResult<AuthUserDto?> {
    val reloadRes = firebaseAuth.reloadCurrentUser()
    val reloaded = when (reloadRes) {
      is FirebaseAuthOpResult.Success -> reloadRes.data
      is FirebaseAuthOpResult.Error -> {
        return AppResult.Error(reloadRes.code, reloadRes.message, retryable = reloadRes.retryable)
      }
    } ?: return AppResult.Error("NO_SIGNED_IN_USER", "Sign in to check your email verification status.")

    if (!reloaded.emailVerified) {
      return AppResult.Success(null)
    }

    when (val tokenRes = firebaseAuth.fetchIdToken(forceRefresh = true)) {
      is TokenFetchResult.InvalidSession -> {
        firebaseAuth.signOut()
        clearLocalSessionOnly()
        return AppResult.Error(tokenRes.code, tokenRes.message, httpStatus = 401)
      }
      is TokenFetchResult.RecoverableError -> {
        return AppResult.Error(tokenRes.code, tokenRes.message, retryable = true)
      }
      TokenFetchResult.NoUser -> {
        return AppResult.Error("NO_SIGNED_IN_USER", "Sign in again to complete verification.")
      }
      is TokenFetchResult.Token -> Unit
    }

    val deviceId = sessionStorage.getOrCreateDeviceId()
    val loginRes = safeApiCall {
      api.login(
        LoginRequestDto(
          firebaseUid = reloaded.uid,
          email = reloaded.email.orEmpty(),
          device = LoginDeviceDto(
            deviceId = deviceId,
            platform = "android",
            appVersion = appVersion,
          ),
        ),
      )
    }

    return when (loginRes) {
      is AppResult.Success -> {
        val user = loginRes.data.user
        sessionStorage.saveSessionMetadata(
          AuthSessionMetadata(
            accountId = reloaded.uid,
            username = user.username,
            displayName = user.displayName.ifBlank { reloaded.displayName ?: user.username },
            email = user.email.ifBlank { reloaded.email.orEmpty() },
            avatarUrl = user.avatarUrl ?: reloaded.photoUrl,
            emailVerified = true,
            onboardingRequired = user.onboardingRequired,
            accountStatus = user.accountStatus,
          ),
        )
        pushTokenManager.registerCurrentTokenIfAvailable()
        AppResult.Success(user)
      }
      is AppResult.Error -> loginRes
    }
  }

  suspend fun sendPasswordResetEmail(email: String): AppResult<String> {
    val cleanEmail = email.trim()
    return when (val res = firebaseAuth.sendPasswordResetEmail(cleanEmail)) {
      is FirebaseAuthOpResult.Success -> AppResult.Success(
        "Password reset instructions have been sent to $cleanEmail. Follow the link in your email, then sign in with your new password.",
      )
      is FirebaseAuthOpResult.Error -> AppResult.Error(res.code, res.message, retryable = res.retryable)
    }
  }

  suspend fun listSessions(): AppResult<List<SessionInfoDto>> =
    when (val res = safeApiCall { api.listSessions() }) {
      is AppResult.Success -> AppResult.Success(res.data.sessions)
      is AppResult.Error -> res
    }

  suspend fun revokeSession(sessionId: String): AppResult<Unit> =
    when (val res = safeApiCall { api.revokeSession(sessionId) }) {
      is AppResult.Success -> AppResult.Success(Unit)
      is AppResult.Error -> res
    }

  suspend fun logout(): AppResult<Unit> {
    suppressAuthObserverCleanup = true
    return try {
      val deviceId = sessionStorage.getOrCreateDeviceId()
      pushTokenManager.unregisterOnLogout()
      if (firebaseAuth.currentUser() != null) {
        safeApiCall { api.logout(LogoutRequestDto(deviceId = deviceId)) }
      }
      firebaseAuth.signOut()
      clearLocalSessionOnly()
      AppResult.Success(Unit)
    } finally {
      suppressAuthObserverCleanup = false
    }
  }

  suspend fun logoutAll(): AppResult<Unit> {
    suppressAuthObserverCleanup = true
    return try {
      pushTokenManager.unregisterOnLogout()
      val res = if (firebaseAuth.currentUser() != null) {
        safeApiCall { api.logoutAll() }
      } else {
        AppResult.Success(Unit)
      }
      firebaseAuth.signOut()
      clearLocalSessionOnly()
      when (res) {
        is AppResult.Success -> AppResult.Success(Unit)
        is AppResult.Error -> res
      }
    } finally {
      suppressAuthObserverCleanup = false
    }
  }

  suspend fun clearLocalSessionOnly() {
    val accountId = sessionStorage.getCurrentAccountId()
    outboxManager.cancelAllForLogout()
    sessionStorage.clearSession()
    if (accountId != AuthSessionStorage.GUEST_ACCOUNT_ID) {
      database.clearAccountScopedData(accountId)
    }
  }

  private suspend fun switchAccountScopeIfNeeded(previousAccountId: String, newUid: String) {
    if (previousAccountId != newUid && previousAccountId != AuthSessionStorage.GUEST_ACCOUNT_ID) {
      outboxManager.cancelAllForLogout()
      database.clearAccountScopedData(previousAccountId)
    }
  }

  private fun isTransientBackendLoginFailure(error: AppResult.Error): Boolean {
    if (error.code == "EMAIL_NOT_VERIFIED" ||
      error.code == "ACCOUNT_SUSPENDED" ||
      error.httpStatus == 404 ||
      error.code in BACKEND_ACCOUNT_MISSING_CODES ||
      error.code in PERMANENT_INVALID_SESSION_CODES
    ) {
      return false
    }
    return error.retryable ||
      (error.httpStatus != null && error.httpStatus >= 500) ||
      error.message.contains("please retry", ignoreCase = true)
  }

  companion object {
    private val PERMANENT_INVALID_SESSION_CODES = setOf(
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

    private val BACKEND_ACCOUNT_MISSING_CODES = setOf(
      "BACKEND_ACCOUNT_MISSING",
      "ACCOUNT_NOT_FOUND",
    )
  }
}
