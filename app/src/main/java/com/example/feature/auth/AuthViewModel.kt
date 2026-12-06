package com.example.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode {
  LOGIN,
  REGISTER,
  FORGOT_PASSWORD,
  VERIFY_EMAIL,
}

data class AuthUiState(
  val mode: AuthMode = AuthMode.LOGIN,
  val displayName: String = "",
  val username: String = "",
  val email: String = "",
  val password: String = "",
  val confirmPassword: String = "",
  val acceptedTerms: Boolean = false,
  val loading: Boolean = false,
  val errorMessage: String? = null,
  val infoMessage: String? = null,
  val resendCooldownSeconds: Int = 0,
)

class AuthViewModel(
  private val authRepository: AuthRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AuthUiState())
  val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

  private var cooldownJob: Job? = null

  fun switchMode(mode: AuthMode) {
    _uiState.update { it.copy(mode = mode, errorMessage = null, infoMessage = null) }
  }

  fun updateDisplayName(value: String) = _uiState.update { it.copy(displayName = value, errorMessage = null) }
  fun updateUsername(value: String) = _uiState.update { it.copy(username = value, errorMessage = null) }
  fun updateEmail(value: String) = _uiState.update { it.copy(email = value, errorMessage = null) }
  fun updatePassword(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
  fun updateConfirmPassword(value: String) = _uiState.update { it.copy(confirmPassword = value, errorMessage = null) }
  fun toggleTerms(accepted: Boolean) = _uiState.update { it.copy(acceptedTerms = accepted, errorMessage = null) }

  fun exploreAsGuest() {
    authRepository.enterGuestMode()
  }

  fun submitLogin(onAuthenticated: (Boolean) -> Unit) {
    val state = _uiState.value
    if (state.email.isBlank() || !state.email.contains("@")) {
      _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
      return
    }
    if (state.password.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Enter your password.") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null, infoMessage = null) }
      when (val res = authRepository.login(state.email, state.password)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(loading = false, password = "") }
          onAuthenticated(res.data.user.onboardingRequired)
        }
        is AppResult.Error -> {
          val nextMode = if (res.code == "EMAIL_NOT_VERIFIED") AuthMode.VERIFY_EMAIL else state.mode
          _uiState.update { it.copy(loading = false, mode = nextMode, errorMessage = res.message) }
        }
      }
    }
  }

  fun submitRegister(onAuthenticated: ((Boolean) -> Unit)? = null) {
    val state = _uiState.value
    val cleanUsername = state.username.trim()
    if (state.displayName.isBlank()) {
      _uiState.update { it.copy(errorMessage = "Enter your display name.") }
      return
    }
    if (!Regex("^[A-Za-z0-9_]{3,30}$").matches(cleanUsername)) {
      _uiState.update { it.copy(errorMessage = "Username must be 3–30 letters, numbers, or underscores.") }
      return
    }
    if (state.email.isBlank() || !state.email.contains("@")) {
      _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
      return
    }
    if (state.password.length < 10) {
      _uiState.update { it.copy(errorMessage = "Use a password of at least 10 characters.") }
      return
    }
    if (state.password != state.confirmPassword) {
      _uiState.update { it.copy(errorMessage = "Passwords do not match.") }
      return
    }
    if (!state.acceptedTerms) {
      _uiState.update { it.copy(errorMessage = "Please accept the Terms and Privacy Policy to continue.") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null, infoMessage = null) }
      when (val res = authRepository.register(state.displayName, cleanUsername, state.email, state.password)) {
        is AppResult.Success -> {
          if (!res.data.emailVerificationRequired && authRepository.hasActiveSession() && onAuthenticated != null) {
            _uiState.update { it.copy(loading = false, password = "", confirmPassword = "") }
            onAuthenticated(res.data.user?.onboardingRequired ?: true)
          } else {
            _uiState.update {
              it.copy(
                loading = false,
                password = "",
                confirmPassword = "",
                mode = if (res.data.emailVerificationRequired) AuthMode.VERIFY_EMAIL else AuthMode.LOGIN,
                infoMessage = if (res.data.emailVerificationRequired) {
                  "Account created! We sent a verification link to ${res.data.email}. Open the link in your email, then tap I've Verified."
                } else {
                  "Account created! You can now sign in."
                },
              )
            }
            if (res.data.emailVerificationRequired && res.data.verificationSent) {
              _uiState.update { it.copy(resendCooldownSeconds = 45) }
              startCooldownTimer()
            }
          }
        }
        is AppResult.Error -> _uiState.update { it.copy(loading = false, errorMessage = res.message) }
      }
    }
  }

  fun resendVerification() {
    if (_uiState.value.resendCooldownSeconds > 0) return
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null) }
      when (val res = authRepository.resendVerification()) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              loading = false,
              infoMessage = "Verification link sent. Check your inbox and spam folder.",
              resendCooldownSeconds = 45,
            )
          }
          startCooldownTimer()
        }
        is AppResult.Error -> _uiState.update { it.copy(loading = false, errorMessage = res.message) }
      }
    }
  }

  fun refreshVerificationStatus(onVerified: (Boolean) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null, infoMessage = null) }
      when (val res = authRepository.checkEmailVerification()) {
        is AppResult.Success -> {
          val verifiedUser = res.data
          if (verifiedUser != null) {
            _uiState.update {
              it.copy(
                loading = false,
                infoMessage = "Email verified!",
              )
            }
            onVerified(verifiedUser.onboardingRequired)
          } else {
            _uiState.update {
              it.copy(
                loading = false,
                infoMessage = "Email not verified yet. Open the Firebase verification link in your inbox, then tap I've Verified.",
              )
            }
          }
        }
        is AppResult.Error -> {
          _uiState.update { it.copy(loading = false, errorMessage = res.message) }
        }
      }
    }
  }

  fun submitForgotPassword() {
    val email = _uiState.value.email.trim()
    if (email.isBlank() || !email.contains("@")) {
      _uiState.update { it.copy(errorMessage = "Enter your account email address.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(loading = true, errorMessage = null, infoMessage = null) }
      when (val res = authRepository.sendPasswordResetEmail(email)) {
        is AppResult.Success -> _uiState.update {
          it.copy(
            loading = false,
            mode = AuthMode.LOGIN,
            password = "",
            infoMessage = res.data,
          )
        }
        is AppResult.Error -> _uiState.update { it.copy(loading = false, errorMessage = res.message) }
      }
    }
  }

  private fun startCooldownTimer() {
    cooldownJob?.cancel()
    cooldownJob = viewModelScope.launch {
      while (_uiState.value.resendCooldownSeconds > 0) {
        delay(1000L)
        _uiState.update { it.copy(resendCooldownSeconds = (it.resendCooldownSeconds - 1).coerceAtLeast(0)) }
      }
    }
  }
}
