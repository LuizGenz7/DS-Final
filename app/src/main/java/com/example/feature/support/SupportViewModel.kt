package com.example.feature.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.SupportContributionEntity
import com.example.core.network.SupportConfigDto
import com.example.core.network.SupporterPreferencesDto
import com.example.core.network.SupporterPublicDto
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SupportUiState(
  val config: SupportConfigDto = SupportConfigDto(),
  val selectedAmountMinor: Long = 2500L, // K25 default
  val customKwachaInput: String = "",
  val phoneNumber: String = "",
  val anonymous: Boolean = false,
  val displaySupporterBadge: Boolean = true,
  val publicSupporters: List<SupporterPublicDto> = emptyList(),
  val supporterPrefs: SupporterPreferencesDto = SupporterPreferencesDto(),
  val activeContribution: SupportContributionEntity? = null,
  val submitting: Boolean = false,
  val polling: Boolean = false,
  val errorMessage: String? = null,
)

class SupportViewModel(
  private val repository: SupportRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SupportUiState())
  val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

  val history: StateFlow<List<SupportContributionEntity>> = repository.observeMyContributions()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var currentIdempotencyKey: String = UUID.randomUUID().toString()

  init {
    refreshAll()
  }

  fun refreshAll() {
    viewModelScope.launch {
      when (val cfg = repository.getSupportConfig()) {
        is AppResult.Success -> _uiState.update { it.copy(config = cfg.data) }
        is AppResult.Error -> {}
      }
      repository.refreshMyContributions()
      when (val sup = repository.getPublicSupporters()) {
        is AppResult.Success -> _uiState.update { it.copy(publicSupporters = sup.data) }
        is AppResult.Error -> {}
      }
      when (val prefs = repository.getSupporterPreferences()) {
        is AppResult.Success -> _uiState.update {
          it.copy(
            supporterPrefs = prefs.data,
            anonymous = prefs.data.anonymous,
            displaySupporterBadge = prefs.data.displaySupporterBadge,
          )
        }
        is AppResult.Error -> {}
      }
    }
  }

  fun selectPreset(amountMinor: Long) {
    currentIdempotencyKey = UUID.randomUUID().toString()
    _uiState.update {
      it.copy(selectedAmountMinor = amountMinor, customKwachaInput = "", errorMessage = null)
    }
  }

  fun updateCustomKwacha(input: String) {
    val clean = input.filter { it.isDigit() || it == '.' }
    val parsedMinor = ((clean.toDoubleOrNull() ?: 0.0) * 100.0).toLong()
    currentIdempotencyKey = UUID.randomUUID().toString()
    _uiState.update {
      it.copy(
        customKwachaInput = clean,
        selectedAmountMinor = if (parsedMinor > 0L) parsedMinor else it.selectedAmountMinor,
        errorMessage = null,
      )
    }
  }

  fun updatePhoneNumber(input: String) {
    val clean = input.filterIndexed { idx, ch ->
      ch.isDigit() || (idx == 0 && ch == '+')
    }.take(16)
    currentIdempotencyKey = UUID.randomUUID().toString()
    _uiState.update { it.copy(phoneNumber = clean, errorMessage = null) }
  }

  fun setAnonymous(anon: Boolean) = _uiState.update { it.copy(anonymous = anon) }

  fun setBadgeVisible(visible: Boolean) = _uiState.update { it.copy(displaySupporterBadge = visible) }

  fun submitContribution(onNotice: (String) -> Unit) {
    val state = _uiState.value
    val amountMinor = state.selectedAmountMinor
    if (amountMinor < state.config.minAmountMinor || amountMinor > state.config.maxAmountMinor) {
      _uiState.update {
        it.copy(errorMessage = "Please enter an amount between K${state.config.minAmountMinor / 100} and K${state.config.maxAmountMinor / 100}.")
      }
      return
    }
    val normalizedPhone = normalizeMobileNumber(state.phoneNumber)
    if (normalizedPhone == null) {
      _uiState.update {
        it.copy(errorMessage = "Enter a valid mobile money number (e.g. 0977123456 or +260977123456).")
      }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(submitting = true, errorMessage = null) }
      try {
        when (
          val res = repository.createContribution(
            amountMinor = amountMinor,
            phoneNumber = normalizedPhone,
            anonymous = state.anonymous,
            displaySupporterBadge = state.displaySupporterBadge,
            idempotencyKey = currentIdempotencyKey,
          )
        ) {
          is AppResult.Success -> {
            currentIdempotencyKey = UUID.randomUUID().toString()
            _uiState.update { it.copy(submitting = false, activeContribution = res.data) }
            pollStatus(res.data.id, onNotice)
          }
          is AppResult.Error -> {
            _uiState.update { it.copy(submitting = false, errorMessage = res.message) }
            onNotice(res.message)
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        val msg = t.localizedMessage ?: "Contribution request failed."
        _uiState.update { it.copy(submitting = false, errorMessage = msg) }
        onNotice(msg)
      } finally {
        _uiState.update { it.copy(submitting = false) }
      }
    }
  }

  companion object {
    fun normalizeMobileNumber(raw: String): String? {
      val digits = raw.filter { it.isDigit() }
      if (digits.length < 9 || digits.length > 15) return null
      return when {
        digits.startsWith("0") && digits.length == 10 -> "260${digits.drop(1)}"
        (digits.startsWith("9") || digits.startsWith("7")) && digits.length == 9 -> "260$digits"
        else -> digits
      }
    }
  }

  fun pollStatus(contributionId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(polling = true) }
      try {
        repeat(5) {
          when (val res = repository.pollContributionStatus(contributionId)) {
            is AppResult.Success -> {
              _uiState.update { it.copy(activeContribution = res.data) }
              val status = res.data.status.lowercase()
              if (status == "successful" || status == "failed" || status == "cancelled") {
                _uiState.update { it.copy(polling = false) }
                if (status == "successful") {
                  repository.getReceipt(contributionId)
                  repository.refreshMyContributions()
                  onNotice("Thank you for supporting DevSphere!")
                }
                return@launch
              }
            }
            is AppResult.Error -> {}
          }
          delay(3000L)
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
      } finally {
        _uiState.update { it.copy(polling = false) }
      }
    }
  }

  fun loadContributionById(contributionId: String) {
    viewModelScope.launch {
      when (val res = repository.getReceipt(contributionId)) {
        is AppResult.Success -> _uiState.update { it.copy(activeContribution = res.data) }
        is AppResult.Error -> {
          (repository.pollContributionStatus(contributionId) as? AppResult.Success)?.let { poll ->
            _uiState.update { it.copy(activeContribution = poll.data) }
          }
        }
      }
    }
  }
}
