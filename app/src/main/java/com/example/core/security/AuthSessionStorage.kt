package com.example.core.security

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuthSessionMetadata(
  val accountId: String, // Firebase UID (permanent authenticated user identifier)
  val username: String,
  val displayName: String,
  val email: String,
  val avatarUrl: String?,
  val emailVerified: Boolean,
  val onboardingRequired: Boolean,
  val accountStatus: String = "active",
)

/**
 * Stores non-secret synced account metadata, device identifier, and guest browsing state.
 * Authentication tokens are managed exclusively by the Firebase Authentication SDK and are
 * never persisted in SharedPreferences or DataStore.
 */
class AuthSessionStorage(
  private val prefs: SharedPreferences,
  private val isFirebaseSignedIn: () -> Boolean = { true },
) {

  constructor(
    context: Context,
    isFirebaseSignedIn: () -> Boolean = { true },
  ) : this(
    prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    isFirebaseSignedIn = isFirebaseSignedIn,
  )

  init {
    // Scrub any legacy custom JWT/refresh token keys left over from pre-Firebase builds.
    if (
      prefs.contains(LEGACY_KEY_ACCESS_TOKEN) ||
      prefs.contains(LEGACY_KEY_REFRESH_TOKEN) ||
      prefs.contains(LEGACY_KEY_ACCESS_EXPIRES_AT) ||
      prefs.contains(LEGACY_KEY_REFRESH_EXPIRES_AT)
    ) {
      prefs.edit()
        .remove(LEGACY_KEY_ACCESS_TOKEN)
        .remove(LEGACY_KEY_REFRESH_TOKEN)
        .remove(LEGACY_KEY_ACCESS_EXPIRES_AT)
        .remove(LEGACY_KEY_REFRESH_EXPIRES_AT)
        .apply()
    }
  }

  private val _sessionMetadata = MutableStateFlow(readMetadataFromPrefs())
  val sessionMetadata: StateFlow<AuthSessionMetadata?> = _sessionMetadata.asStateFlow()

  private val _guestMode = MutableStateFlow(prefs.getBoolean(KEY_GUEST_MODE, false))
  val guestMode: StateFlow<Boolean> = _guestMode.asStateFlow()

  fun getOrCreateDeviceId(): String {
    val existing = prefs.getString(KEY_DEVICE_ID, null)
    if (!existing.isNullOrBlank()) return existing
    val created = "and_${UUID.randomUUID()}"
    prefs.edit().putString(KEY_DEVICE_ID, created).apply()
    return created
  }

  fun saveSessionMetadata(metadata: AuthSessionMetadata) {
    prefs.edit()
      .putString(KEY_ACCOUNT_ID, metadata.accountId)
      .putString(KEY_USERNAME, metadata.username)
      .putString(KEY_DISPLAY_NAME, metadata.displayName)
      .putString(KEY_EMAIL, metadata.email)
      .putString(KEY_AVATAR_URL, metadata.avatarUrl)
      .putBoolean(KEY_EMAIL_VERIFIED, metadata.emailVerified)
      .putBoolean(KEY_ONBOARDING_REQUIRED, metadata.onboardingRequired)
      .putString(KEY_ACCOUNT_STATUS, metadata.accountStatus)
      .putBoolean(KEY_GUEST_MODE, false)
      .apply()
    _guestMode.value = false
    _sessionMetadata.value = metadata
  }

  fun updateMetadata(transform: (AuthSessionMetadata) -> AuthSessionMetadata) {
    val current = _sessionMetadata.value ?: return
    val updated = transform(current)
    prefs.edit()
      .putString(KEY_ACCOUNT_ID, updated.accountId)
      .putString(KEY_USERNAME, updated.username)
      .putString(KEY_DISPLAY_NAME, updated.displayName)
      .putString(KEY_EMAIL, updated.email)
      .putString(KEY_AVATAR_URL, updated.avatarUrl)
      .putBoolean(KEY_EMAIL_VERIFIED, updated.emailVerified)
      .putBoolean(KEY_ONBOARDING_REQUIRED, updated.onboardingRequired)
      .putString(KEY_ACCOUNT_STATUS, updated.accountStatus)
      .apply()
    _sessionMetadata.value = updated
  }

  fun setGuestMode(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_GUEST_MODE, enabled).apply()
    _guestMode.value = enabled
  }

  fun getCurrentAccountId(): String = _sessionMetadata.value?.accountId ?: GUEST_ACCOUNT_ID

  fun hasActiveSession(): Boolean =
    _sessionMetadata.value != null && isFirebaseSignedIn()

  fun clearSession() {
    val deviceId = getOrCreateDeviceId()
    prefs.edit()
      .clear()
      .putString(KEY_DEVICE_ID, deviceId)
      .apply()
    _guestMode.value = false
    _sessionMetadata.value = null
  }

  private fun readMetadataFromPrefs(): AuthSessionMetadata? {
    val accountId = prefs.getString(KEY_ACCOUNT_ID, null) ?: return null
    val username = prefs.getString(KEY_USERNAME, null) ?: return null
    val displayName = prefs.getString(KEY_DISPLAY_NAME, null) ?: username
    val email = prefs.getString(KEY_EMAIL, null) ?: ""
    return AuthSessionMetadata(
      accountId = accountId,
      username = username,
      displayName = displayName,
      email = email,
      avatarUrl = prefs.getString(KEY_AVATAR_URL, null),
      emailVerified = prefs.getBoolean(KEY_EMAIL_VERIFIED, false),
      onboardingRequired = prefs.getBoolean(KEY_ONBOARDING_REQUIRED, false),
      accountStatus = prefs.getString(KEY_ACCOUNT_STATUS, "active") ?: "active",
    )
  }

  companion object {
    const val PREFS_NAME = "devsphere_secure_prefs"
    const val GUEST_ACCOUNT_ID = "guest"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_ACCOUNT_ID = "account_id"
    private const val KEY_USERNAME = "username"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_EMAIL = "email"
    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_EMAIL_VERIFIED = "email_verified"
    private const val KEY_ONBOARDING_REQUIRED = "onboarding_required"
    private const val KEY_ACCOUNT_STATUS = "account_status"
    private const val KEY_GUEST_MODE = "guest_mode"

    private const val LEGACY_KEY_ACCESS_TOKEN = "access_token"
    private const val LEGACY_KEY_REFRESH_TOKEN = "refresh_token"
    private const val LEGACY_KEY_ACCESS_EXPIRES_AT = "access_expires_at"
    private const val LEGACY_KEY_REFRESH_EXPIRES_AT = "refresh_expires_at"
  }
}
