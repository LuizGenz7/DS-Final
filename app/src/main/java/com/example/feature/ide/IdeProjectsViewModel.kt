package com.example.feature.ide

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.database.ProjectEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.cloud.GitHubRepoItem
import com.example.feature.ide.engine.IdeTemplates
import com.example.feature.ide.engine.ProjectTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IdeProjectsUiState(
  val working: Boolean = false,
  val loadingRepos: Boolean = false,
  val githubRepos: List<GitHubRepoItem> = emptyList(),
  val statusMessage: String? = null,
  val errorMessage: String? = null,
  val searchQuery: String = "",
)

class IdeProjectsViewModel(
  private val repository: WorkspaceRepository,
) : ViewModel() {

  val projects: StateFlow<List<WorkspaceProjectEntity>> = repository.observeProjects()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val githubConnected: StateFlow<Boolean> = repository.cloud.observeCloudProviders()
    .map { list -> list.any { it.providerId == CloudProviderId.GITHUB_ACTIONS.id && it.connected } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  val githubAccountLabel: StateFlow<String?> = repository.cloud.observeCloudProviders()
    .map { list -> list.firstOrNull { it.providerId == CloudProviderId.GITHUB_ACTIONS.id && it.connected }?.accountLabel }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  private val _uiState = MutableStateFlow(IdeProjectsUiState())
  val uiState: StateFlow<IdeProjectsUiState> = _uiState.asStateFlow()

  val templates: List<ProjectTemplate> = IdeTemplates.all

  fun updateSearch(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun loadGitHubRepos() {
    viewModelScope.launch {
      _uiState.update { it.copy(loadingRepos = true) }
      repository.cloud.listGitHubRepositories().fold(
        onSuccess = { repos ->
          _uiState.update { it.copy(loadingRepos = false, githubRepos = repos) }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              loadingRepos = false,
              errorMessage = err.localizedMessage ?: "Could not load GitHub repositories.",
            )
          }
        },
      )
    }
  }

  fun createAndOpenGitHubRepo(
    name: String,
    description: String,
    isPrivate: Boolean,
    onImported: (String, String) -> Unit,
  ) {
    if (_uiState.value.working) return
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, statusMessage = null) }
      repository.cloud.createGitHubRepository(name, description, isPrivate).fold(
        onSuccess = { created ->
          repository.importGitHubRepoAsNewProject(created.fullName, created.defaultBranch).fold(
            onSuccess = { (project, _) ->
              _uiState.update { it.copy(working = false) }
              onImported(project.id, "Created GitHub repository '${created.fullName}' and cloned into DevSphere.")
            },
            onFailure = { cloneErr ->
              _uiState.update {
                it.copy(
                  working = false,
                  errorMessage = cloneErr.localizedMessage ?: "Created repo '${created.fullName}', but failed to clone it.",
                )
              }
            },
          )
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              working = false,
              errorMessage = err.localizedMessage ?: "Failed to create GitHub repository.",
            )
          }
        },
      )
    }
  }

  fun createFromTemplate(
    name: String,
    description: String,
    template: ProjectTemplate,
    environmentType: String = template.defaultEnvironment,
    packageManager: String? = template.defaultPackageManager,
    onCreated: (String) -> Unit,
  ) {
    if (_uiState.value.working) return
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, statusMessage = null) }
      try {
        val created = repository.createProjectFromTemplate(
          name = name,
          description = description,
          template = template,
          environmentType = environmentType,
          packageManager = packageManager,
        )
        _uiState.update { it.copy(working = false) }
        onCreated(created.id)
      } catch (t: Throwable) {
        _uiState.update {
          it.copy(
            working = false,
            errorMessage = t.localizedMessage ?: "Failed to create workspace project.",
          )
        }
      }
    }
  }

  fun importGitHub(
    repoInput: String,
    branchOverride: String?,
    onImported: (String, String) -> Unit,
  ) {
    if (_uiState.value.working) return
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, statusMessage = null) }
      repository.importGitHubRepoAsNewProject(repoInput, branchOverride).fold(
        onSuccess = { (project, summary) ->
          _uiState.update { it.copy(working = false) }
          val fileCount = summary.files.count { !it.isDirectory }
          val skippedNote = if (summary.skippedCount > 0) " (${summary.skippedCount} binary/vendor skipped)" else ""
          onImported(project.id, "Cloned $fileCount files from GitHub into '${project.name}'$skippedNote.")
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              working = false,
              errorMessage = err.localizedMessage ?: "Failed to import GitHub repository.",
            )
          }
        },
      )
    }
  }

  fun importZip(
    uri: Uri,
    onImported: (String, String) -> Unit,
  ) {
    if (_uiState.value.working) return
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null, statusMessage = null) }
      repository.importZipAsNewProject(uri).fold(
        onSuccess = { (project, summary) ->
          _uiState.update { it.copy(working = false) }
          val fileCount = summary.files.count { !it.isDirectory }
          val skippedNote = if (summary.skippedCount > 0) " (${summary.skippedCount} binary/vendor skipped)" else ""
          onImported(project.id, "Imported $fileCount files into '${project.name}'$skippedNote.")
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              working = false,
              errorMessage = err.localizedMessage ?: "Unable to read ZIP archive.",
            )
          }
        },
      )
    }
  }

  fun exportZip(
    projectId: String,
    targetUri: Uri,
    onDone: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(working = true, errorMessage = null) }
      repository.exportProjectToZipUri(projectId, targetUri).fold(
        onSuccess = { count ->
          _uiState.update { it.copy(working = false) }
          onDone("Exported $count files to ZIP archive.")
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(working = false, errorMessage = err.localizedMessage ?: "Failed to export ZIP.")
          }
        },
      )
    }
  }

  fun renameProject(projectId: String, name: String, description: String) {
    if (name.isBlank()) return
    viewModelScope.launch {
      repository.renameProject(projectId, name, description)
    }
  }

  fun deleteProject(projectId: String) {
    viewModelScope.launch {
      repository.deleteProject(projectId)
    }
  }

  fun openOrCreateForRemote(
    remoteProject: ProjectEntity,
    onReady: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val ws = repository.openOrCreateForRemoteProject(remoteProject)
      onReady(ws.id)
    }
  }
}
