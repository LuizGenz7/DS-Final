package com.example.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.network.CatalogItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
  val currentStepIndex: Int = 0, // 0..6
  val specializationsCatalog: List<CatalogItemDto> = emptyList(),
  val technologiesCatalog: List<CatalogItemDto> = emptyList(),
  val interestsCatalog: List<CatalogItemDto> = emptyList(),
  val experienceCatalog: List<CatalogItemDto> = emptyList(),
  val selectedSpecializations: Set<String> = emptySet(),
  val selectedTechnologies: Set<String> = emptySet(),
  val customTechnologyInput: String = "",
  val customTechnologies: List<String> = emptyList(),
  val technologyQuery: String = "",
  val experienceLevel: String = "intermediate",
  val selectedInterests: Set<String> = emptySet(),
  val selectedGoals: Set<String> = emptySet(),
  val bio: String = "",
  val countryCode: String = "",
  val city: String = "",
  val githubUrl: String = "",
  val portfolioUrl: String = "",
  val loadingCatalog: Boolean = true,
  val saving: Boolean = false,
  val errorMessage: String? = null,
)

class OnboardingViewModel(
  private val repository: OnboardingRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(OnboardingUiState())
  val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

  val goalOptions = listOf(
    "share-journey" to "Share development journey",
    "discover-developers" to "Discover developers",
    "showcase-projects" to "Showcase projects",
    "join-projects" to "Join collaborative projects",
    "join-communities" to "Join communities",
    "learn-others" to "Learn from others",
    "share-knowledge" to "Share technical knowledge",
  )

  init {
    loadInitialData()
  }

  private fun loadInitialData() {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingCatalog = true, errorMessage = null) }
      try {
        val specsRes = repository.getSpecializations()
        val expRes = repository.getExperienceLevels()
        val intRes = repository.getInterests()
        val stateRes = repository.getOnboardingState()

        val specs = (specsRes as? AppResult.Success)?.data ?: defaultSpecializationsFallback()
        val exp = (expRes as? AppResult.Success)?.data ?: defaultExperienceFallback()
        val ints = (intRes as? AppResult.Success)?.data ?: defaultInterestsFallback()
        val saved = (stateRes as? AppResult.Success)?.data?.answers

        val savedSpecs = saved?.specializationIds?.toSet().orEmpty()
        val techRes = repository.getTechnologies(savedSpecs.toList())
        val techs = (techRes as? AppResult.Success)?.data ?: emptyList()

        _uiState.update {
          it.copy(
            specializationsCatalog = specs,
            experienceCatalog = exp,
            interestsCatalog = ints,
            technologiesCatalog = techs,
            selectedSpecializations = savedSpecs,
            selectedTechnologies = saved?.technologyIds?.toSet().orEmpty(),
            customTechnologies = saved?.customTechnologies.orEmpty(),
            experienceLevel = saved?.experienceLevel ?: "intermediate",
            selectedInterests = saved?.interestIds?.toSet().orEmpty(),
            selectedGoals = saved?.goalIds?.toSet().orEmpty(),
            bio = saved?.bio.orEmpty(),
            countryCode = saved?.countryCode.orEmpty(),
            city = saved?.city.orEmpty(),
            githubUrl = saved?.githubUrl.orEmpty(),
            portfolioUrl = saved?.portfolioUrl.orEmpty(),
            loadingCatalog = false,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
        _uiState.update {
          it.copy(
            specializationsCatalog = it.specializationsCatalog.ifEmpty { defaultSpecializationsFallback() },
            experienceCatalog = it.experienceCatalog.ifEmpty { defaultExperienceFallback() },
            interestsCatalog = it.interestsCatalog.ifEmpty { defaultInterestsFallback() },
            loadingCatalog = false,
          )
        }
      } finally {
        _uiState.update { it.copy(loadingCatalog = false) }
      }
    }
  }

  fun toggleSpecialization(id: String) {
    _uiState.update { state ->
      val next = state.selectedSpecializations.toMutableSet().apply {
        if (contains(id)) remove(id) else add(id)
      }
      state.copy(selectedSpecializations = next, errorMessage = null)
    }
  }

  fun loadTechnologiesForSelected() {
    val specs = _uiState.value.selectedSpecializations.toList()
    val query = _uiState.value.technologyQuery
    viewModelScope.launch {
      when (val res = repository.getTechnologies(specs, query)) {
        is AppResult.Success -> _uiState.update { it.copy(technologiesCatalog = res.data) }
        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
      }
    }
  }

  fun updateTechnologyQuery(q: String) {
    _uiState.update { it.copy(technologyQuery = q) }
    loadTechnologiesForSelected()
  }

  fun toggleTechnology(id: String) {
    _uiState.update { state ->
      val next = state.selectedTechnologies.toMutableSet().apply {
        if (contains(id)) remove(id) else add(id)
      }
      state.copy(selectedTechnologies = next, errorMessage = null)
    }
  }

  fun updateCustomTechnologyInput(value: String) = _uiState.update { it.copy(customTechnologyInput = value) }

  fun addCustomTechnology() {
    val trimmed = _uiState.value.customTechnologyInput.trim()
    if (trimmed.isBlank()) return
    _uiState.update { state ->
      state.copy(
        customTechnologies = (state.customTechnologies + trimmed).distinct(),
        customTechnologyInput = "",
      )
    }
  }

  fun setExperienceLevel(id: String) = _uiState.update { it.copy(experienceLevel = id) }

  fun toggleInterest(id: String) {
    _uiState.update { state ->
      val next = state.selectedInterests.toMutableSet().apply {
        if (contains(id)) remove(id) else add(id)
      }
      state.copy(selectedInterests = next)
    }
  }

  fun toggleGoal(id: String) {
    _uiState.update { state ->
      val next = state.selectedGoals.toMutableSet().apply {
        if (contains(id)) remove(id) else add(id)
      }
      state.copy(selectedGoals = next)
    }
  }

  fun updateBio(value: String) = _uiState.update { it.copy(bio = value.take(300)) }
  fun updateCountryCode(value: String) = _uiState.update { it.copy(countryCode = value.take(2)) }
  fun updateCity(value: String) = _uiState.update { it.copy(city = value) }
  fun updateGithub(value: String) = _uiState.update { it.copy(githubUrl = value) }
  fun updatePortfolio(value: String) = _uiState.update { it.copy(portfolioUrl = value) }

  fun previousStep() {
    _uiState.update { it.copy(currentStepIndex = (it.currentStepIndex - 1).coerceAtLeast(0), errorMessage = null) }
  }

  fun skipStep(onCompleted: () -> Unit) {
    val idx = _uiState.value.currentStepIndex
    if (idx < 6) {
      val next = idx + 1
      _uiState.update { it.copy(currentStepIndex = next, errorMessage = null) }
      if (next == 1) loadTechnologiesForSelected()
    } else {
      complete(onCompleted)
    }
  }

  fun saveAndNext(onCompleted: () -> Unit) {
    val state = _uiState.value
    if (state.currentStepIndex >= 6) {
      complete(onCompleted)
      return
    }
    if (state.currentStepIndex == 0 && state.selectedSpecializations.isEmpty()) {
      _uiState.update { it.copy(saving = false, errorMessage = "Select at least one specialization.") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(saving = true, errorMessage = null) }
      try {
        val result: AppResult<*> = when (state.currentStepIndex) {
          0 -> repository.saveSpecializations(state.selectedSpecializations.toList())
          1 -> repository.saveTechnologies(state.selectedTechnologies.toList(), state.customTechnologies)
          2 -> repository.saveExperience(state.experienceLevel)
          3 -> repository.saveInterests(state.selectedInterests.toList())
          4 -> repository.saveGoals(state.selectedGoals.toList())
          else -> repository.saveIdentity(state.bio, state.countryCode, state.city, state.githubUrl, state.portfolioUrl)
        }

        when (result) {
          is AppResult.Success -> {
            val next = (state.currentStepIndex + 1).coerceAtMost(6)
            _uiState.update { it.copy(saving = false, currentStepIndex = next) }
            if (next == 1) loadTechnologiesForSelected()
          }
          is AppResult.Error -> _uiState.update { it.copy(saving = false, errorMessage = result.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(saving = false, errorMessage = t.localizedMessage ?: "Failed to save step.") }
      } finally {
        _uiState.update { it.copy(saving = false) }
      }
    }
  }

  fun complete(onCompleted: () -> Unit) {
    viewModelScope.launch {
      _uiState.update { it.copy(saving = true, errorMessage = null) }
      try {
        when (val res = repository.completeOnboarding()) {
          is AppResult.Success -> {
            _uiState.update { it.copy(saving = false) }
            onCompleted()
          }
          is AppResult.Error -> _uiState.update { it.copy(saving = false, errorMessage = res.message) }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        _uiState.update { it.copy(saving = false, errorMessage = t.localizedMessage ?: "Failed to complete onboarding.") }
      } finally {
        _uiState.update { it.copy(saving = false) }
      }
    }
  }

  private fun defaultSpecializationsFallback(): List<CatalogItemDto> = listOf(
    CatalogItemDto("web-development", "Web Development"),
    CatalogItemDto("mobile-development", "Mobile Development"),
    CatalogItemDto("backend-development", "Backend Development"),
    CatalogItemDto("full-stack", "Full-stack Development"),
    CatalogItemDto("ai-ml", "AI & Machine Learning"),
    CatalogItemDto("ui-ux-design", "UI/UX Design"),
    CatalogItemDto("game-development", "Game Development"),
    CatalogItemDto("cybersecurity", "Cybersecurity"),
    CatalogItemDto("cloud-devops", "Cloud & DevOps"),
    CatalogItemDto("data-engineering", "Data Engineering"),
    CatalogItemDto("embedded-systems", "Embedded Systems"),
    CatalogItemDto("other", "Other"),
  )

  private fun defaultExperienceFallback(): List<CatalogItemDto> = listOf(
    CatalogItemDto("beginner", "Beginner"),
    CatalogItemDto("intermediate", "Intermediate"),
    CatalogItemDto("advanced", "Advanced"),
    CatalogItemDto("professional", "Professional"),
  )

  private fun defaultInterestsFallback(): List<CatalogItemDto> = listOf(
    CatalogItemDto("open-source", "Open source"),
    CatalogItemDto("startups", "Building startups"),
    CatalogItemDto("ai", "AI"),
    CatalogItemDto("learning", "Learning technologies"),
    CatalogItemDto("communities", "Developer communities"),
    CatalogItemDto("architecture", "Software architecture"),
    CatalogItemDto("mobile-apps", "Mobile apps"),
    CatalogItemDto("web-apps", "Web apps"),
    CatalogItemDto("ui-ux", "UI/UX"),
    CatalogItemDto("cloud", "Cloud"),
    CatalogItemDto("cybersecurity", "Cybersecurity"),
    CatalogItemDto("tutorials", "Programming tutorials"),
  )
}
