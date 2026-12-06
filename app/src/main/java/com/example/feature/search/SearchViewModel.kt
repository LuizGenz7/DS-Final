package com.example.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.AppResult
import com.example.core.database.SearchHistoryEntity
import com.example.core.network.CatalogItemDto
import com.example.core.network.CommunityDto
import com.example.core.network.DeveloperProfileDto
import com.example.core.network.PostDto
import com.example.core.network.ProjectDto
import com.example.core.network.SearchResponseDto
import com.example.core.network.SearchResultItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
  val query: String = "",
  val selectedType: String? = null, // null=all | developer | project | community | post
  val searching: Boolean = false,
  val discovering: Boolean = false,
  val searchResponse: SearchResponseDto? = null,
  val discoverDevelopers: List<DeveloperProfileDto> = emptyList(),
  val discoverProjects: List<ProjectDto> = emptyList(),
  val discoverCommunities: List<CommunityDto> = emptyList(),
  val discoverPosts: List<PostDto> = emptyList(),
  val discoverTopics: List<CatalogItemDto> = emptyList(),
  val errorMessage: String? = null,
)

data class FilteredSearchResults(
  val developers: List<DeveloperProfileDto> = emptyList(),
  val projects: List<ProjectDto> = emptyList(),
  val communities: List<CommunityDto> = emptyList(),
  val posts: List<PostDto> = emptyList(),
  val unified: List<SearchResultItemDto> = emptyList(),
) {
  val hasAny: Boolean
    get() = developers.isNotEmpty() ||
      projects.isNotEmpty() ||
      communities.isNotEmpty() ||
      posts.isNotEmpty() ||
      unified.isNotEmpty()
}

fun normalizeSearchFilterType(rawType: String?): String {
  return when (rawType?.trim()?.lowercase()) {
    "developer", "developers", "user", "users", "profile", "profiles" -> "developer"
    "project", "projects" -> "project"
    "community", "communities", "group", "groups" -> "community"
    "post", "posts" -> "post"
    else -> rawType?.trim()?.lowercase().orEmpty()
  }
}

fun filterSearchResponseByType(
  response: SearchResponseDto?,
  selectedType: String?,
): FilteredSearchResults {
  if (response == null) return FilteredSearchResults()
  val normalizedFilter = selectedType?.let(::normalizeSearchFilterType)?.takeIf { it.isNotBlank() }
  val devs = if (normalizedFilter == null || normalizedFilter == "developer") {
    response.developers
  } else {
    emptyList()
  }
  val projs = if (normalizedFilter == null || normalizedFilter == "project") {
    response.projects
  } else {
    emptyList()
  }
  val comms = if (normalizedFilter == null || normalizedFilter == "community") {
    response.communities
  } else {
    emptyList()
  }
  val posts = if (normalizedFilter == null || normalizedFilter == "post") {
    response.posts
  } else {
    emptyList()
  }
  val unified = (response.results + response.items)
    .distinctBy { "${normalizeSearchFilterType(it.type)}:${it.id}" }
    .filter { item ->
      normalizedFilter == null || normalizeSearchFilterType(item.type) == normalizedFilter
    }
  return FilteredSearchResults(
    developers = devs,
    projects = projs,
    communities = comms,
    posts = posts,
    unified = unified,
  )
}

class SearchViewModel(
  private val repository: SearchRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SearchUiState())
  val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

  val history: StateFlow<List<SearchHistoryEntity>> = repository.observeSearchHistory()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var searchJob: Job? = null
  private var activeSearchToken: Long = 0L

  init {
    loadDiscovery()
  }

  fun loadDiscovery() {
    viewModelScope.launch {
      _uiState.update { it.copy(discovering = true) }
      try {
        val devs = (repository.discoverDevelopers() as? AppResult.Success)?.data.orEmpty()
        val projs = (repository.discoverProjects() as? AppResult.Success)?.data.orEmpty()
        val comms = (repository.discoverCommunities() as? AppResult.Success)?.data.orEmpty()
        val posts = (repository.discoverPosts() as? AppResult.Success)?.data.orEmpty()
        val topics = (repository.discoverTopics() as? AppResult.Success)?.data.orEmpty()
        _uiState.update {
          it.copy(
            discovering = false,
            discoverDevelopers = devs,
            discoverProjects = projs,
            discoverCommunities = comms,
            discoverPosts = posts,
            discoverTopics = topics,
          )
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (_: Throwable) {
        _uiState.update { it.copy(discovering = false) }
      } finally {
        _uiState.update { it.copy(discovering = false) }
      }
    }
  }

  fun onQueryChange(newQuery: String) {
    _uiState.update { it.copy(query = newQuery, errorMessage = null) }
    activeSearchToken++
    searchJob?.cancel()
    if (newQuery.isBlank()) {
      _uiState.update { it.copy(searching = false, searchResponse = null) }
      return
    }
    searchJob = viewModelScope.launch {
      delay(350L)
      executeSearch(newQuery, _uiState.value.selectedType)
    }
  }

  fun selectType(type: String?) {
    val next = if (type == null || _uiState.value.selectedType == type) null else type
    _uiState.update { it.copy(selectedType = next, errorMessage = null) }
    val q = _uiState.value.query
    activeSearchToken++
    searchJob?.cancel()
    if (q.isBlank()) {
      _uiState.update { it.copy(searching = false, searchResponse = null) }
      val needsDiscoveryRefresh = when (next) {
        "developer" -> _uiState.value.discoverDevelopers.isEmpty()
        "project" -> _uiState.value.discoverProjects.isEmpty()
        "community" -> _uiState.value.discoverCommunities.isEmpty()
        "post" -> _uiState.value.discoverPosts.isEmpty()
        else -> false
      }
      if (needsDiscoveryRefresh) {
        loadDiscovery()
      }
      return
    }
    searchJob = viewModelScope.launch {
      executeSearch(q, next)
    }
  }

  fun submitImmediateSearch(query: String = _uiState.value.query) {
    _uiState.update { it.copy(query = query) }
    activeSearchToken++
    searchJob?.cancel()
    if (query.isBlank()) {
      _uiState.update { it.copy(searching = false, searchResponse = null) }
      return
    }
    searchJob = viewModelScope.launch {
      executeSearch(query, _uiState.value.selectedType)
    }
  }

  private suspend fun executeSearch(query: String, type: String?) {
    val token = ++activeSearchToken
    _uiState.update { it.copy(searching = true, errorMessage = null) }
    try {
      when (val res = repository.search(query, type)) {
        is AppResult.Success -> if (activeSearchToken == token) {
          _uiState.update { it.copy(searching = false, searchResponse = res.data) }
        }
        is AppResult.Error -> if (activeSearchToken == token) {
          _uiState.update { it.copy(searching = false, errorMessage = res.message) }
        }
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      if (activeSearchToken == token) {
        _uiState.update { it.copy(searching = false, errorMessage = t.localizedMessage ?: "Search failed.") }
      }
    } finally {
      if (activeSearchToken == token) {
        _uiState.update { it.copy(searching = false) }
      }
    }
  }

  fun clearHistory() {
    viewModelScope.launch { repository.clearSearchHistory() }
  }

  fun resetRecommendations(onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.resetRecommendations()) {
        is AppResult.Success -> {
          loadDiscovery()
          onNotice("Discovery feed reset")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }

  fun hideRecommendation(itemType: String, itemId: String, onNotice: (String) -> Unit) {
    viewModelScope.launch {
      when (val res = repository.submitRecommendationFeedback(itemType, itemId, "not_interested")) {
        is AppResult.Success -> {
          _uiState.update { state ->
            state.copy(
              discoverDevelopers = if (itemType == "developer") state.discoverDevelopers.filterNot { it.id == itemId } else state.discoverDevelopers,
              discoverProjects = if (itemType == "project") state.discoverProjects.filterNot { it.id == itemId } else state.discoverProjects,
              discoverCommunities = if (itemType == "community") state.discoverCommunities.filterNot { it.id == itemId } else state.discoverCommunities,
            )
          }
          onNotice("Preference updated")
        }
        is AppResult.Error -> onNotice(res.message)
      }
    }
  }
}
