package com.example.core.security

import android.content.Context
import android.os.Looper
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine

data class FirebaseUserSnapshot(
  val uid: String,
  val email: String?,
  val displayName: String?,
  val photoUrl: String?,
  val emailVerified: Boolean,
)

sealed class TokenFetchResult {
  data class Token(val value: String) : TokenFetchResult()
  data object NoUser : TokenFetchResult()
  data class RecoverableError(val code: String, val message: String) : TokenFetchResult()
  data class InvalidSession(val code: String, val message: String) : TokenFetchResult()
}

sealed class FirebaseAuthOpResult<out T> {
  data class Success<T>(val data: T) : FirebaseAuthOpResult<T>()
  data class Error(
    val code: String,
    val message: String,
    val retryable: Boolean = false,
  ) : FirebaseAuthOpResult<Nothing>()
}

interface FirebaseAuthGateway {
  fun isConfigured(): Boolean
  fun currentUser(): FirebaseUserSnapshot?
  fun observeAuthState(): Flow<FirebaseUserSnapshot?>

  /**
   * Firebase Authentication owns the persistent sign-in credential and refresh-token lifecycle.
   * Do not add an app-side 60-day expiry timer: normal sessions should survive app/process/device
   * restarts and continue until Firebase invalidates them or the user explicitly signs out.
   * ID tokens remain short-lived; getIdToken(false) returns a cached valid token or transparently
   * refreshes it when needed. The 60-day product target is a minimum persistence goal, not a
   * custom token lifetime.
   *
   * Synchronously resolves a Firebase ID token on a background thread (e.g. OkHttp Interceptor).
   * Must not be called on the Android main thread.
   */
  fun fetchIdTokenBlocking(forceRefresh: Boolean = false): TokenFetchResult

  suspend fun fetchIdToken(forceRefresh: Boolean = false): TokenFetchResult
  suspend fun createUserWithEmailAndPassword(
    email: String,
    password: String,
    displayName: String,
  ): FirebaseAuthOpResult<FirebaseUserSnapshot>

  suspend fun signInWithEmailAndPassword(
    email: String,
    password: String,
  ): FirebaseAuthOpResult<FirebaseUserSnapshot>

  suspend fun sendEmailVerification(): FirebaseAuthOpResult<Unit>
  suspend fun reloadCurrentUser(): FirebaseAuthOpResult<FirebaseUserSnapshot?>
  suspend fun sendPasswordResetEmail(email: String): FirebaseAuthOpResult<Unit>
  suspend fun deleteCurrentUserIfFresh(): Boolean
  fun signOut()
}

class FirebaseAuthGatewayImpl(
  private val context: Context,
) : FirebaseAuthGateway {

  override fun isConfigured(): Boolean =
    runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

  private fun authOrNull(): FirebaseAuth? =
    if (isConfigured()) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

  override fun currentUser(): FirebaseUserSnapshot? =
    authOrNull()?.currentUser?.toSnapshot()

  override fun observeAuthState(): Flow<FirebaseUserSnapshot?> {
    val auth = authOrNull() ?: return flowOf(null)
    return callbackFlow {
      trySend(auth.currentUser?.toSnapshot())
      val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser?.toSnapshot())
      }
      auth.addAuthStateListener(authListener)
      awaitClose { auth.removeAuthStateListener(authListener) }
    }
  }

  override fun fetchIdTokenBlocking(forceRefresh: Boolean): TokenFetchResult {
    if (Looper.myLooper() != null && Looper.myLooper() == Looper.getMainLooper()) {
      return TokenFetchResult.RecoverableError(
        code = "MAIN_THREAD_BLOCKED",
        message = "Token retrieval must not run on the main thread.",
      )
    }
    val auth = authOrNull()
      ?: return TokenFetchResult.NoUser
    val user = auth.currentUser ?: return TokenFetchResult.NoUser

    return try {
      val result = com.google.android.gms.tasks.Tasks.await(
        user.getIdToken(forceRefresh),
        TOKEN_TIMEOUT_SECONDS,
        TimeUnit.SECONDS,
      )
      val token = result.token
      if (token.isNullOrBlank()) {
        TokenFetchResult.RecoverableError(
          code = "EMPTY_ID_TOKEN",
          message = "Unable to retrieve a valid authentication token.",
        )
      } else {
        TokenFetchResult.Token(token)
      }
    } catch (e: ExecutionException) {
      mapTokenFailure(e.cause ?: e)
    } catch (e: InterruptedException) {
      Thread.currentThread().interrupt()
      TokenFetchResult.RecoverableError(
        code = "TOKEN_INTERRUPTED",
        message = "Authentication token request was interrupted.",
      )
    } catch (e: TimeoutException) {
      TokenFetchResult.RecoverableError(
        code = "NETWORK_TIMEOUT",
        message = "Authentication service timed out. Please retry.",
      )
    } catch (e: Exception) {
      mapTokenFailure(e)
    }
  }

  override suspend fun fetchIdToken(forceRefresh: Boolean): TokenFetchResult {
    val auth = authOrNull() ?: return TokenFetchResult.NoUser
    val user = auth.currentUser ?: return TokenFetchResult.NoUser
    return try {
      val res = user.getIdToken(forceRefresh).awaitTask()
      val token = res.token
      if (token.isNullOrBlank()) {
        TokenFetchResult.RecoverableError("EMPTY_ID_TOKEN", "Unable to retrieve a valid authentication token.")
      } else {
        TokenFetchResult.Token(token)
      }
    } catch (e: Exception) {
      mapTokenFailure(e)
    }
  }

  override suspend fun createUserWithEmailAndPassword(
    email: String,
    password: String,
    displayName: String,
  ): FirebaseAuthOpResult<FirebaseUserSnapshot> {
    val auth = authOrNull()
      ?: return FirebaseAuthOpResult.Error(
        code = "FIREBASE_NOT_CONFIGURED",
        message = "Firebase Authentication is not configured in this build.",
      )
    return try {
      val result = auth.createUserWithEmailAndPassword(email, password).awaitTask()
      val user = result.user
        ?: return FirebaseAuthOpResult.Error("FIREBASE_AUTH_ERROR", "Account creation failed.")
      if (displayName.isNotBlank()) {
        runCatching {
          val profileUpdates = UserProfileChangeRequest.Builder()
            .setDisplayName(displayName.trim())
            .build()
          user.updateProfile(profileUpdates).awaitTask()
        }
      }
      FirebaseAuthOpResult.Success(user.toSnapshot())
    } catch (e: Exception) {
      mapOpException(e, fallback = "Unable to create your account. Please try again.")
    }
  }

  override suspend fun signInWithEmailAndPassword(
    email: String,
    password: String,
  ): FirebaseAuthOpResult<FirebaseUserSnapshot> {
    val auth = authOrNull()
      ?: return FirebaseAuthOpResult.Error(
        code = "FIREBASE_NOT_CONFIGURED",
        message = "Firebase Authentication is not configured in this build.",
      )
    return try {
      val result = auth.signInWithEmailAndPassword(email, password).awaitTask()
      val user = result.user
        ?: return FirebaseAuthOpResult.Error("FIREBASE_AUTH_ERROR", "Sign-in did not return a user.")
      FirebaseAuthOpResult.Success(user.toSnapshot())
    } catch (e: Exception) {
      mapOpException(e, fallback = "Unable to sign in. Please check your credentials.")
    }
  }

  override suspend fun sendEmailVerification(): FirebaseAuthOpResult<Unit> {
    val user = authOrNull()?.currentUser
      ?: return FirebaseAuthOpResult.Error("NO_SIGNED_IN_USER", "Sign in to request email verification.")
    return try {
      user.sendEmailVerification().awaitTask()
      FirebaseAuthOpResult.Success(Unit)
    } catch (e: Exception) {
      mapOpException(e, fallback = "Could not send verification email right now.")
    }
  }

  override suspend fun reloadCurrentUser(): FirebaseAuthOpResult<FirebaseUserSnapshot?> {
    val auth = authOrNull()
      ?: return FirebaseAuthOpResult.Error("FIREBASE_NOT_CONFIGURED", "Firebase Authentication is not configured.")
    val user = auth.currentUser ?: return FirebaseAuthOpResult.Success(null)
    return try {
      user.reload().awaitTask()
      FirebaseAuthOpResult.Success(auth.currentUser?.toSnapshot())
    } catch (e: Exception) {
      mapOpException(e, fallback = "Could not refresh authentication status.")
    }
  }

  override suspend fun sendPasswordResetEmail(email: String): FirebaseAuthOpResult<Unit> {
    val auth = authOrNull()
      ?: return FirebaseAuthOpResult.Error(
        code = "FIREBASE_NOT_CONFIGURED",
        message = "Firebase Authentication is not configured in this build.",
      )
    return try {
      auth.sendPasswordResetEmail(email).awaitTask()
      FirebaseAuthOpResult.Success(Unit)
    } catch (e: Exception) {
      mapOpException(e, fallback = "Unable to send password reset instructions.")
    }
  }

  override suspend fun deleteCurrentUserIfFresh(): Boolean {
    val user = authOrNull()?.currentUser ?: return false
    return runCatching {
      user.delete().awaitTask()
      true
    }.getOrDefault(false)
  }

  override fun signOut() {
    runCatching { authOrNull()?.signOut() }
  }

  private fun mapTokenFailure(t: Throwable): TokenFetchResult {
    return when (t) {
      is FirebaseAuthInvalidUserException -> {
        val msg = when (t.errorCode) {
          "ERROR_USER_DISABLED" -> "Your account has been disabled."
          "ERROR_USER_NOT_FOUND" -> "This account no longer exists. Please sign in again."
          else -> "Your authentication session expired or was revoked. Please sign in again."
        }
        TokenFetchResult.InvalidSession(code = t.errorCode, message = msg)
      }
      is FirebaseAuthException -> {
        when (t.errorCode) {
          "ERROR_USER_DISABLED",
          "ERROR_USER_NOT_FOUND",
          "ERROR_USER_TOKEN_EXPIRED",
          "ERROR_INVALID_USER_TOKEN",
          -> TokenFetchResult.InvalidSession(t.errorCode, "Your session is no longer valid. Please sign in again.")
          else -> TokenFetchResult.RecoverableError(
            code = t.errorCode,
            message = t.localizedMessage ?: "Authentication service temporarily unavailable.",
          )
        }
      }
      is FirebaseNetworkException -> TokenFetchResult.RecoverableError(
        code = "NETWORK_UNAVAILABLE",
        message = "No internet connection while verifying session.",
      )
      is FirebaseTooManyRequestsException -> TokenFetchResult.RecoverableError(
        code = "RATE_LIMITED",
        message = "Too many authentication requests. Please wait a moment and retry.",
      )
      else -> {
        val msg = t.message.orEmpty()
        if (msg.contains("no current user", ignoreCase = true)) {
          TokenFetchResult.NoUser
        } else {
          TokenFetchResult.RecoverableError(
            code = "FIREBASE_UNAVAILABLE",
            message = "Unable to verify authentication session right now.",
          )
        }
      }
    }
  }

  private fun mapOpException(e: Exception, fallback: String): FirebaseAuthOpResult.Error {
    return when (e) {
      is FirebaseAuthWeakPasswordException -> FirebaseAuthOpResult.Error(
        code = "WEAK_PASSWORD",
        message = e.reason ?: "Password is too weak. Use at least 10 characters.",
      )
      is FirebaseAuthInvalidCredentialsException -> {
        val msg = when (e.errorCode) {
          "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
          "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> "Incorrect email or password."
          else -> e.localizedMessage ?: "Invalid credentials."
        }
        FirebaseAuthOpResult.Error(code = e.errorCode, message = msg)
      }
      is FirebaseAuthUserCollisionException -> FirebaseAuthOpResult.Error(
        code = "EMAIL_ALREADY_IN_USE",
        message = "An account with this email already exists. Try signing in instead.",
      )
      is FirebaseAuthInvalidUserException -> {
        val msg = when (e.errorCode) {
          "ERROR_USER_DISABLED" -> "This account has been disabled."
          "ERROR_USER_NOT_FOUND" -> "No account exists with this email address."
          "ERROR_USER_TOKEN_EXPIRED" -> "Your session has expired. Please sign in again."
          else -> e.localizedMessage ?: fallback
        }
        FirebaseAuthOpResult.Error(code = e.errorCode, message = msg)
      }
      is FirebaseNetworkException -> FirebaseAuthOpResult.Error(
        code = "NETWORK_UNAVAILABLE",
        message = "No internet connection. Check your network and try again.",
        retryable = true,
      )
      is FirebaseTooManyRequestsException -> FirebaseAuthOpResult.Error(
        code = "RATE_LIMITED",
        message = "Too many attempts. Please wait a moment and try again.",
        retryable = true,
      )
      is FirebaseAuthException -> FirebaseAuthOpResult.Error(
        code = e.errorCode,
        message = e.localizedMessage ?: fallback,
      )
      else -> FirebaseAuthOpResult.Error(
        code = "FIREBASE_AUTH_ERROR",
        message = e.localizedMessage ?: fallback,
      )
    }
  }

  private fun FirebaseUser.toSnapshot(): FirebaseUserSnapshot = FirebaseUserSnapshot(
    uid = uid,
    email = email,
    displayName = displayName,
    photoUrl = photoUrl?.toString(),
    emailVerified = isEmailVerified,
  )

  private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
      if (!cont.isCompleted) {
        if (task.isSuccessful) {
          @Suppress("UNCHECKED_CAST")
          cont.resumeWith(Result.success(task.result as T))
        } else {
          cont.resumeWith(Result.failure(task.exception ?: IllegalStateException("Task failed")))
        }
      }
    }
  }

  companion object {
    private const val TOKEN_TIMEOUT_SECONDS = 15L
  }
}
