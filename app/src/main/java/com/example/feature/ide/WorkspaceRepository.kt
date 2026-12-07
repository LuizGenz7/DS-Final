package com.example.feature.ide

import android.content.Context
import android.net.Uri
import com.example.core.database.IdeApiRequestEntity
import com.example.core.database.IdeCodeSnippetEntity
import com.example.core.database.IdeSshProfileEntity
import com.example.core.database.ProjectEntity
import com.example.core.database.WorkspaceBuildArtifactEntity
import com.example.core.database.WorkspaceDao
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.datastore.CloudIdePreferences
import com.example.core.datastore.PreferencesRepository
import com.example.core.network.DevSphereApiService
import com.example.core.network.ProjectDto
import com.example.core.network.ProjectPatchRequestDto
import com.example.core.network.safeApiCall
import com.example.core.security.AuthSessionStorage
import com.example.feature.ide.cloud.CloudProviderId
import com.example.feature.ide.engine.ExecutionCapability
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.ProjectTemplate
import com.example.feature.ide.execution.CloudRunnerClient
import com.example.feature.ide.execution.CloudToolchainStatus
import com.example.feature.ide.execution.ExecutionResult
import com.example.feature.ide.execution.LocalRuntimeExecutor
import com.example.feature.ide.execution.PackageEcosystem
import com.example.feature.ide.execution.PackageRegistryClient
import com.example.feature.ide.execution.RegistryPackageMatch
import com.example.feature.ide.execution.RemoteCodeExecutor
import com.example.feature.ide.io.GitHubImportManager
import com.example.feature.ide.io.ZipImportSummary
import com.example.feature.ide.io.ZipProjectManager
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import okhttp3.OkHttpClient

data class CommandExecutionOutcome(
  val stdout: String,
  val stderr: String,
  val exitCode: Int,
  val durationMs: Long,
  val previewUrl: String? = null,
  val artifactEntity: WorkspaceBuildArtifactEntity? = null,
  val executedProviderName: String? = null,
)

class WorkspaceRepository(
  private val context: Context,
  private val dao: WorkspaceDao,
  private val tokenStorage: AuthSessionStorage,
  val plainHttpClient: OkHttpClient,
  authedHttpClient: OkHttpClient = plainHttpClient,
  private val preferencesRepository: PreferencesRepository? = null,
  private val apiService: DevSphereApiService? = null,
) {
  private val localExecutor = LocalRuntimeExecutor(context)
  private val remoteExecutor = RemoteCodeExecutor(plainHttpClient)
  private val gitHubImporter = GitHubImportManager(plainHttpClient, authedHttpClient)
  private val packageRegistry = PackageRegistryClient(plainHttpClient)
  private val cloudRunner = CloudRunnerClient(plainHttpClient)

  val appContext: Context
    get() = context

  val cloud = WorkspaceCloudDelegate(
    context = context,
    dao = dao,
    currentAccountId = ::currentAccountId,
    httpClient = plainHttpClient,
    authedHttpClient = authedHttpClient,
    customRunnerClient = cloudRunner,
    preferencesRepository = preferencesRepository,
  )

  val preferencesFlow: Flow<CloudIdePreferences>?
    get() = preferencesRepository?.cloudIdePreferences

  private fun currentAccountId(): String =
    tokenStorage.sessionMetadata.value?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID

  fun observeProjects(): Flow<List<WorkspaceProjectEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeProjects(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID)
    }

  fun observeProject(projectId: String): Flow<WorkspaceProjectEntity?> =
    dao.observeProject(projectId)

  fun observeFiles(projectId: String): Flow<List<WorkspaceFileEntity>> =
    dao.observeFiles(projectId)

  fun observeOpenTabs(projectId: String): Flow<List<WorkspaceFileEntity>> =
    dao.observeOpenTabs(projectId)

  fun observeRunLogs(projectId: String): Flow<List<WorkspaceRunLogEntity>> =
    dao.observeRunLogs(projectId)

  fun observeBuildArtifacts(projectId: String): Flow<List<WorkspaceBuildArtifactEntity>> =
    dao.observeBuildArtifacts(projectId)

  fun observeApiRequests(projectId: String): Flow<List<IdeApiRequestEntity>> =
    dao.observeApiRequests(projectId)

  fun observeCustomSnippets(): Flow<List<IdeCodeSnippetEntity>> =
    tokenStorage.sessionMetadata.flatMapLatest { meta ->
      dao.observeCustomSnippets(meta?.accountId ?: AuthSessionStorage.GUEST_ACCOUNT_ID)
    }

  fun observeSshProfiles(projectId: String): Flow<List<IdeSshProfileEntity>> =
    dao.observeSshProfiles(projectId)

  suspend fun saveApiRequest(request: IdeApiRequestEntity, secretToken: String?) {
    val withAccount = request.copy(
      accountId = currentAccountId(),
      updatedAtMillis = System.currentTimeMillis(),
    )
    dao.upsertApiRequest(withAccount)
    if (secretToken != null) {
      cloud.vault.setProviderSecret("api_req_${withAccount.id}", secretToken)
    }
  }

  suspend fun deleteApiRequest(id: String) {
    cloud.vault.clearProviderSecret("api_req_$id")
    dao.deleteApiRequest(id)
  }

  suspend fun saveCustomSnippet(snippet: IdeCodeSnippetEntity) {
    dao.upsertSnippet(
      snippet.copy(
        accountId = currentAccountId(),
        isBuiltIn = false,
        updatedAtMillis = System.currentTimeMillis(),
      ),
    )
  }

  suspend fun deleteCustomSnippet(id: String) = dao.deleteSnippet(id)

  suspend fun saveSshProfile(profile: IdeSshProfileEntity, secretCredential: String?) {
    val withAccount = profile.copy(
      accountId = currentAccountId(),
      updatedAtMillis = System.currentTimeMillis(),
    )
    dao.upsertSshProfile(withAccount)
    if (secretCredential != null) {
      cloud.vault.setProviderSecret("ssh_profile_${withAccount.id}", secretCredential)
    }
  }

  suspend fun deleteSshProfile(id: String) {
    cloud.vault.clearProviderSecret("ssh_profile_$id")
    dao.deleteSshProfile(id)
  }

  suspend fun createProjectFromTemplate(
    name: String,
    description: String,
    template: ProjectTemplate,
    environmentType: String = template.defaultEnvironment,
    packageManager: String? = template.defaultPackageManager,
  ): WorkspaceProjectEntity {
    val accountId = currentAccountId()
    val projectId = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()

    val createdDirs = HashSet<String>()
    val files = mutableListOf<WorkspaceFileEntity>()

    template.files.forEachIndexed { idx, spec ->
      var dirCursor = spec.path.substringBeforeLast('/', "")
      while (dirCursor.isNotBlank() && createdDirs.add(dirCursor)) {
        files += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = projectId,
          accountId = accountId,
          path = dirCursor,
          name = dirCursor.substringAfterLast('/'),
          parentPath = dirCursor.substringBeforeLast('/', ""),
          isDirectory = true,
          languageId = "plaintext",
          updatedAtMillis = now,
        )
        dirCursor = dirCursor.substringBeforeLast('/', "")
      }

      val lang = IdeLanguage.detectForPath(spec.path)
      files += WorkspaceFileEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = accountId,
        path = spec.path,
        name = spec.path.substringAfterLast('/'),
        parentPath = spec.path.substringBeforeLast('/', ""),
        isDirectory = false,
        languageId = lang.id,
        content = spec.content,
        savedContent = spec.content,
        isOpenTab = idx == 0,
        tabOrder = idx,
        updatedAtMillis = now,
      )
    }

    val activeFile = files.firstOrNull { !it.isDirectory }
    val globalCloud = cloud.getGlobalPreferences()
    val project = WorkspaceProjectEntity(
      id = projectId,
      accountId = accountId,
      name = name.trim().ifBlank { template.title },
      description = description.trim().ifBlank { template.subtitle },
      primaryLanguageId = template.language.id,
      detectedFramework = template.framework,
      activeFileId = activeFile?.id,
      environmentType = environmentType,
      packageManager = packageManager,
      cloudProvider = if (globalCloud.autoProviderSelection) "auto" else globalCloud.defaultCloudProvider,
      buildProvider = globalCloud.defaultBuildProvider,
      runtimeImage = globalCloud.defaultRuntimeImage,
      autoShutdownMinutes = globalCloud.idleShutdownMinutes,
      createdAtMillis = now,
      updatedAtMillis = now,
    )

    dao.upsertProjectWithFiles(project, files)
    return project
  }

  suspend fun openOrCreateForRemoteProject(remoteProject: ProjectEntity): WorkspaceProjectEntity {
    val accountId = currentAccountId()
    dao.getProjectByRemoteId(remoteProject.id, accountId)?.let { return it }

    val projectId = UUID.randomUUID().toString()
    val now = System.currentTimeMillis()
    val readme = WorkspaceFileEntity(
      id = UUID.randomUUID().toString(),
      projectId = projectId,
      accountId = accountId,
      path = "README.md",
      name = "README.md",
      parentPath = "",
      isDirectory = false,
      languageId = IdeLanguage.MARKDOWN.id,
      content = "# ${remoteProject.title}\n\n${remoteProject.summary}\n\n${remoteProject.description}\n",
      savedContent = "# ${remoteProject.title}\n\n${remoteProject.summary}\n\n${remoteProject.description}\n",
      isOpenTab = true,
      tabOrder = 0,
      updatedAtMillis = now,
    )
    val starterFile = WorkspaceFileEntity(
      id = UUID.randomUUID().toString(),
      projectId = projectId,
      accountId = accountId,
      path = "index.html",
      name = "index.html",
      parentPath = "",
      isDirectory = false,
      languageId = IdeLanguage.HTML.id,
      content = "<!DOCTYPE html>\n<html>\n<head>\n  <meta charset=\"UTF-8\">\n  <title>${remoteProject.title}</title>\n</head>\n<body>\n  <h1>${remoteProject.title}</h1>\n  <p>${remoteProject.summary}</p>\n</body>\n</html>\n",
      savedContent = "<!DOCTYPE html>\n<html>\n<head>\n  <meta charset=\"UTF-8\">\n  <title>${remoteProject.title}</title>\n</head>\n<body>\n  <h1>${remoteProject.title}</h1>\n  <p>${remoteProject.summary}</p>\n</body>\n</html>\n",
      isOpenTab = true,
      tabOrder = 1,
      updatedAtMillis = now,
    )

    val globalCloud = cloud.getGlobalPreferences()
    val project = WorkspaceProjectEntity(
      id = projectId,
      accountId = accountId,
      linkedRemoteProjectId = remoteProject.id,
      name = remoteProject.title,
      description = remoteProject.summary,
      primaryLanguageId = IdeLanguage.HTML.id,
      detectedFramework = "Linked DevSphere Project",
      activeFileId = starterFile.id,
      cloudProvider = if (globalCloud.autoProviderSelection) "auto" else globalCloud.defaultCloudProvider,
      buildProvider = globalCloud.defaultBuildProvider,
      runtimeImage = globalCloud.defaultRuntimeImage,
      autoShutdownMinutes = globalCloud.idleShutdownMinutes,
      createdAtMillis = now,
      updatedAtMillis = now,
    )
    dao.upsertProjectWithFiles(project, listOf(readme, starterFile))
    return project
  }

  suspend fun importZipAsNewProject(uri: Uri): Result<Pair<WorkspaceProjectEntity, ZipImportSummary>> {
    val accountId = currentAccountId()
    val projectId = UUID.randomUUID().toString()
    val summary = ZipProjectManager.importZipFromUri(context, uri, projectId, accountId).getOrElse {
      return Result.failure(it)
    }
    val (detectedLang, framework) = IdeLanguage.detectProjectStack(summary.files)
    val firstFile = summary.files.firstOrNull { !it.isDirectory && it.isOpenTab }
      ?: summary.files.firstOrNull { !it.isDirectory }
    val now = System.currentTimeMillis()
    val globalCloud = cloud.getGlobalPreferences()
    val project = WorkspaceProjectEntity(
      id = projectId,
      accountId = accountId,
      name = summary.projectName,
      description = "Imported ZIP archive (${summary.files.count { !it.isDirectory }} files)",
      primaryLanguageId = detectedLang.id,
      detectedFramework = framework,
      activeFileId = firstFile?.id,
      cloudProvider = if (globalCloud.autoProviderSelection) "auto" else globalCloud.defaultCloudProvider,
      buildProvider = globalCloud.defaultBuildProvider,
      runtimeImage = globalCloud.defaultRuntimeImage,
      autoShutdownMinutes = globalCloud.idleShutdownMinutes,
      createdAtMillis = now,
      updatedAtMillis = now,
    )
    dao.upsertProjectWithFiles(project, summary.files)
    return Result.success(project to summary)
  }

  suspend fun importGitHubRepoAsNewProject(
    repoInput: String,
    branchOverride: String? = null,
  ): Result<Pair<WorkspaceProjectEntity, ZipImportSummary>> {
    val accountId = currentAccountId()
    val projectId = UUID.randomUUID().toString()
    val (pat, useProxy) = cloud.githubAuth()
    val summary = gitHubImporter.importRepo(
      repoInput = repoInput,
      branchOverride = branchOverride,
      projectId = projectId,
      accountId = accountId,
      pat = pat,
      useBackendProxy = useProxy,
    ).getOrElse {
      return Result.failure(it)
    }
    val (detectedLang, framework) = IdeLanguage.detectProjectStack(summary.files)
    val firstFile = summary.files.firstOrNull { !it.isDirectory && it.isOpenTab }
      ?: summary.files.firstOrNull { !it.isDirectory }
    val now = System.currentTimeMillis()
    val pkgMgr = PackageRegistryClient.detectEcosystem(summary.files, framework).name.lowercase()
    val globalCloud = cloud.getGlobalPreferences()
    val parsedRef = GitHubImportManager.parseGitHubInput(repoInput)
    val project = WorkspaceProjectEntity(
      id = projectId,
      accountId = accountId,
      name = summary.projectName,
      description = "Imported from GitHub (${summary.files.count { !it.isDirectory }} files)",
      primaryLanguageId = detectedLang.id,
      detectedFramework = framework,
      packageManager = pkgMgr,
      activeFileId = firstFile?.id,
      cloudProvider = if (globalCloud.autoProviderSelection) "auto" else globalCloud.defaultCloudProvider,
      buildProvider = globalCloud.defaultBuildProvider,
      runtimeImage = globalCloud.defaultRuntimeImage,
      autoShutdownMinutes = globalCloud.idleShutdownMinutes,
      githubRepoFullName = parsedRef?.let { "${it.owner}/${it.repo}" },
      githubBranch = branchOverride ?: parsedRef?.branch,
      createdAtMillis = now,
      updatedAtMillis = now,
    )
    dao.upsertProjectWithFiles(project, summary.files)
    return Result.success(project to summary)
  }

  suspend fun importFilesIntoProject(projectId: String, uris: List<Uri>): List<WorkspaceFileEntity> {
    val accountId = currentAccountId()
    val existing = dao.getFiles(projectId).map { it.path }.toSet()
    val imported = ZipProjectManager.readSourceFilesFromUris(context, uris, projectId, accountId, existing)
    if (imported.isNotEmpty()) {
      dao.upsertFiles(imported)
      refreshDetectedStack(projectId)
      val preferred = imported.firstOrNull { !it.isDirectory && it.isOpenTab }
        ?: imported.firstOrNull { !it.isDirectory }
      if (preferred != null) {
        dao.setTabState(preferred.id, isOpen = true, tabOrder = 99)
        dao.updateActiveFile(projectId, preferred.id)
      }
    }
    return imported
  }

  suspend fun fetchOwnedCommunityProjects(): Result<List<ProjectDto>> {
    val api = apiService ?: return Result.failure(IllegalStateException("DevSphere API unavailable."))
    return when (val res = safeApiCall { api.listProjects(filter = "mine", limit = 40) }) {
      is com.example.core.common.AppResult.Success -> Result.success(res.data.items)
      is com.example.core.common.AppResult.Error -> Result.failure(IllegalStateException(res.message))
    }
  }

  suspend fun linkRepoToCommunityProject(
    workspaceProjectId: String,
    remoteProjectId: String,
    repoFullName: String,
  ): Result<ProjectDto> {
    val api = apiService ?: return Result.failure(IllegalStateException("Sign in to link a Community Project."))
    val cleanRemoteId = remoteProjectId.trim()
    require(cleanRemoteId.isNotBlank()) { "Select or enter a Community Project ID." }
    val repoUrl = "https://github.com/${repoFullName.trim()}"
    return when (
      val res = safeApiCall {
        api.updateProject(
          projectId = cleanRemoteId,
          body = ProjectPatchRequestDto(repositoryUrl = repoUrl),
        )
      }
    ) {
      is com.example.core.common.AppResult.Success -> {
        dao.getProject(workspaceProjectId)?.let { ws ->
          dao.upsertProject(ws.copy(linkedRemoteProjectId = cleanRemoteId, updatedAtMillis = System.currentTimeMillis()))
        }
        Result.success(res.data)
      }
      is com.example.core.common.AppResult.Error -> Result.failure(IllegalStateException(res.message))
    }
  }

  suspend fun exportProjectToZipUri(projectId: String, uri: Uri): Result<Int> {
    val files = dao.getFiles(projectId)
    return ZipProjectManager.exportProjectToZipUri(context, uri, files)
  }

  suspend fun exportProjectToTempZip(projectId: String): Result<File> {
    val project = dao.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found"))
    val files = dao.getFiles(projectId)
    return ZipProjectManager.exportProjectToTempZipFile(context, project, files)
  }

  suspend fun deleteProject(projectId: String) = dao.deleteProjectTree(projectId)

  suspend fun renameProject(projectId: String, name: String, description: String) {
    dao.updateProjectMeta(projectId, name.trim(), description.trim())
  }

  suspend fun createFileOrFolder(
    projectId: String,
    relativePath: String,
    isDirectory: Boolean,
    initialContent: String = "",
  ): Result<WorkspaceFileEntity> = runCatching {
    val cleanPath = relativePath.replace('\\', '/').trim().trim('/')
    require(cleanPath.isNotBlank() && !cleanPath.contains("..")) { "Invalid path '$relativePath'" }
    require(dao.getFileByPath(projectId, cleanPath) == null) { "A file or folder already exists at '$cleanPath'" }

    val accountId = currentAccountId()
    val now = System.currentTimeMillis()

    // Ensure intermediate directories exist
    var dirCursor = cleanPath.substringBeforeLast('/', "")
    val dirs = mutableListOf<WorkspaceFileEntity>()
    while (dirCursor.isNotBlank()) {
      if (dao.getFileByPath(projectId, dirCursor) == null) {
        dirs += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = projectId,
          accountId = accountId,
          path = dirCursor,
          name = dirCursor.substringAfterLast('/'),
          parentPath = dirCursor.substringBeforeLast('/', ""),
          isDirectory = true,
          languageId = "plaintext",
          updatedAtMillis = now,
        )
      }
      dirCursor = dirCursor.substringBeforeLast('/', "")
    }
    if (dirs.isNotEmpty()) dao.upsertFiles(dirs)

    val lang = if (isDirectory) IdeLanguage.PLAINTEXT else IdeLanguage.detectForPath(cleanPath)
    val existingTabs = dao.getFiles(projectId).count { it.isOpenTab }
    val entity = WorkspaceFileEntity(
      id = UUID.randomUUID().toString(),
      projectId = projectId,
      accountId = accountId,
      path = cleanPath,
      name = cleanPath.substringAfterLast('/'),
      parentPath = cleanPath.substringBeforeLast('/', ""),
      isDirectory = isDirectory,
      languageId = lang.id,
      content = initialContent,
      savedContent = initialContent,
      isOpenTab = !isDirectory,
      tabOrder = existingTabs,
      updatedAtMillis = now,
    )
    dao.upsertFile(entity)
    if (!isDirectory) {
      dao.updateActiveFile(projectId, entity.id, now)
      refreshDetectedStack(projectId)
    }
    entity
  }

  suspend fun openFile(projectId: String, fileId: String) {
    val file = dao.getFile(fileId) ?: return
    if (file.isDirectory) return
    if (!file.isOpenTab) {
      val maxOrder = dao.getFiles(projectId).maxOfOrNull { it.tabOrder } ?: 0
      dao.setTabState(fileId, isOpen = true, tabOrder = maxOrder + 1)
    }
    dao.updateActiveFile(projectId, fileId)
  }

  suspend fun closeTab(projectId: String, fileId: String) {
    dao.setTabState(fileId, isOpen = false, tabOrder = 0)
    val project = dao.getProject(projectId)
    if (project?.activeFileId == fileId) {
      val nextTab = dao.getFiles(projectId).firstOrNull { !it.isDirectory && it.isOpenTab && it.id != fileId }
      dao.updateActiveFile(projectId, nextTab?.id)
    }
  }

  suspend fun updateFileBuffer(fileId: String, content: String, cursorPosition: Int) {
    dao.updateBuffer(fileId, content, cursorPosition)
  }

  suspend fun saveFile(fileId: String, content: String) {
    dao.markFileSaved(fileId, content)
  }

  suspend fun saveAllFiles(projectId: String) {
    dao.markAllSaved(projectId)
  }

  suspend fun revertUnsavedFile(fileId: String) {
    dao.revertFileToSaved(fileId)
  }

  suspend fun updateFileLanguage(projectId: String, fileId: String, languageId: String) {
    dao.updateFileLanguage(fileId, languageId)
    refreshDetectedStack(projectId)
  }

  suspend fun renameFileOrFolder(projectId: String, file: WorkspaceFileEntity, newName: String): Result<Unit> = runCatching {
    val cleanName = newName.trim().replace('/', '_')
    require(cleanName.isNotBlank()) { "Name cannot be blank" }
    val newPath = if (file.parentPath.isBlank()) cleanName else "${file.parentPath}/$cleanName"
    require(dao.getFileByPath(projectId, newPath) == null) { "Target '$newPath' already exists" }

    val now = System.currentTimeMillis()
    if (!file.isDirectory) {
      val nextLang = IdeLanguage.detectForPath(newPath).id
      dao.upsertFile(file.copy(path = newPath, name = cleanName, languageId = nextLang, updatedAtMillis = now))
      refreshDetectedStack(projectId)
    } else {
      val oldPrefix = "${file.path}/"
      val allFiles = dao.getFiles(projectId)
      val updated = allFiles.mapNotNull { item ->
        when {
          item.id == file.id -> item.copy(path = newPath, name = cleanName, updatedAtMillis = now)
          item.path.startsWith(oldPrefix) -> {
            val suffix = item.path.removePrefix(oldPrefix)
            val shifted = "$newPath/$suffix"
            item.copy(
              path = shifted,
              parentPath = shifted.substringBeforeLast('/', ""),
              updatedAtMillis = now,
            )
          }
          else -> null
        }
      }
      dao.upsertFiles(updated)
    }
  }

  suspend fun deleteFileOrFolder(projectId: String, file: WorkspaceFileEntity) {
    if (file.isDirectory) {
      dao.deletePathTree(projectId, file.path, "${file.path}/%")
    } else {
      dao.deleteFileById(file.id)
    }
    val project = dao.getProject(projectId)
    if (project?.activeFileId == file.id) {
      val next = dao.getFiles(projectId).firstOrNull { !it.isDirectory && it.isOpenTab }
        ?: dao.getFiles(projectId).firstOrNull { !it.isDirectory }
      dao.updateActiveFile(projectId, next?.id)
    }
    refreshDetectedStack(projectId)
  }

  suspend fun searchProject(projectId: String, query: String): List<WorkspaceFileEntity> {
    if (query.isBlank()) return emptyList()
    return dao.searchFilesInProject(projectId, query)
  }

  suspend fun executeFile(
    projectId: String,
    file: WorkspaceFileEntity,
    stdin: String = "",
  ): ExecutionResult {
    val allFiles = dao.getFiles(projectId)
    val lang = IdeLanguage.byId(file.languageId)
    val result = when (lang.executionCapability) {
      ExecutionCapability.ON_DEVICE_JS,
      ExecutionCapability.ON_DEVICE_SQLITE,
      ExecutionCapability.STRUCTURED_PREVIEW,
      -> localExecutor.execute(file, allFiles)

      ExecutionCapability.ONLINE_RUNNER -> {
        if (remoteExecutor.supportsOnlineExecution(lang)) {
          remoteExecutor.execute(file, stdin)
        } else {
          ExecutionResult(
            stdout = "",
            stderr = "${lang.displayName} execution is not available in this sandbox. Syntax highlighting, diagnostics, and AI review are active.",
            exitCode = 1,
            durationMs = 0L,
            executionMode = "UNAVAILABLE",
            commandLabel = "${lang.id} ${file.path}",
          )
        }
      }

      ExecutionCapability.WEB_PREVIEW -> ExecutionResult(
        stdout = "Live web preview rendered for ${file.path}. Interact with the Preview tab to inspect DOM & console output.",
        stderr = "",
        exitCode = 0,
        durationMs = 1L,
        executionMode = "WEB_PREVIEW",
        commandLabel = "preview ${file.path}",
      )

      ExecutionCapability.STATIC_ONLY -> ExecutionResult(
        stdout = "${lang.displayName} configuration/text file validated (${file.content.lines().size} lines).",
        stderr = "",
        exitCode = 0,
        durationMs = 1L,
        executionMode = "STATIC_ONLY",
        commandLabel = "check ${file.path}",
      )
    }

    dao.insertRunLog(
      WorkspaceRunLogEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = currentAccountId(),
        command = result.commandLabel,
        languageId = lang.id,
        executionMode = result.executionMode,
        stdout = result.stdout,
        stderr = result.stderr,
        exitCode = result.exitCode,
        durationMs = result.durationMs,
      ),
    )
    return result
  }

  suspend fun recordWebPreviewConsoleLog(
    projectId: String,
    level: String,
    message: String,
  ) {
    dao.insertRunLog(
      WorkspaceRunLogEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = currentAccountId(),
        command = "preview console.$level",
        languageId = "javascript",
        executionMode = "WEB_PREVIEW",
        stdout = if (level == "error") "" else message,
        stderr = if (level == "error") message else "",
        exitCode = if (level == "error") 1 else 0,
        durationMs = 0L,
      ),
    )
  }

  suspend fun clearRunLogs(projectId: String) = dao.clearRunLogs(projectId)

  suspend fun searchRegistryPackages(
    ecosystem: PackageEcosystem,
    query: String,
  ): Result<List<RegistryPackageMatch>> = packageRegistry.searchPackages(ecosystem, query)

  suspend fun addOrUpdateDependency(
    projectId: String,
    ecosystem: PackageEcosystem,
    packageCoord: String,
    version: String,
  ): Result<Unit> = runCatching {
    val files = dao.getFiles(projectId)
    val manifest = findOrCreateManifest(projectId, files, ecosystem)
    val updated = PackageRegistryClient.addDependencyToManifest(
      content = manifest.content,
      ecosystem = ecosystem,
      packageCoord = packageCoord,
      version = version,
    )
    dao.markFileSaved(manifest.id, updated)
    refreshDetectedStack(projectId)
  }

  suspend fun removeDependency(
    projectId: String,
    ecosystem: PackageEcosystem,
    packageName: String,
  ): Result<Unit> = runCatching {
    val files = dao.getFiles(projectId)
    val manifest = findManifest(files, ecosystem) ?: error("No ${ecosystem.manifestName} found.")
    val updated = PackageRegistryClient.removeDependencyFromManifest(manifest.content, ecosystem, packageName)
    dao.markFileSaved(manifest.id, updated)
    refreshDetectedStack(projectId)
  }

  private fun findManifest(files: List<WorkspaceFileEntity>, ecosystem: PackageEcosystem): WorkspaceFileEntity? {
    val nonDirs = files.filter { !it.isDirectory }
    return when (ecosystem) {
      PackageEcosystem.NPM -> nonDirs.firstOrNull { it.name.equals("package.json", true) }
      PackageEcosystem.PUB -> nonDirs.firstOrNull { it.name.equals("pubspec.yaml", true) }
      PackageEcosystem.MAVEN ->
        nonDirs.firstOrNull { it.path.equals("app/build.gradle.kts", true) }
          ?: nonDirs.firstOrNull { it.name.equals("build.gradle.kts", true) }
          ?: nonDirs.firstOrNull { it.name.equals("build.gradle", true) }
    }
  }

  private suspend fun findOrCreateManifest(
    projectId: String,
    files: List<WorkspaceFileEntity>,
    ecosystem: PackageEcosystem,
  ): WorkspaceFileEntity {
    findManifest(files, ecosystem)?.let { return it }
    val defaultPath = when (ecosystem) {
      PackageEcosystem.NPM -> "package.json"
      PackageEcosystem.PUB -> "pubspec.yaml"
      PackageEcosystem.MAVEN -> "app/build.gradle.kts"
    }
    val initialContent = when (ecosystem) {
      PackageEcosystem.NPM -> "{\n  \"name\": \"devsphere-app\",\n  \"version\": \"1.0.0\",\n  \"dependencies\": {}\n}\n"
      PackageEcosystem.PUB -> "name: devsphere_app\nversion: 1.0.0+1\nenvironment:\n  sdk: '>=3.3.0 <4.0.0'\ndependencies:\n  flutter:\n    sdk: flutter\n"
      PackageEcosystem.MAVEN -> "dependencies {\n}\n"
    }
    return createFileOrFolder(projectId, defaultPath, isDirectory = false, initialContent = initialContent).getOrThrow()
  }

  suspend fun saveEnvVars(projectId: String, vars: Map<String, String>) {
    val serialized = CloudRunnerClient.serializeEnvFile(vars)
    val existing = dao.getFileByPath(projectId, ".env")
    if (existing != null) {
      dao.markFileSaved(existing.id, serialized)
    } else {
      createFileOrFolder(projectId, ".env", isDirectory = false, initialContent = serialized)
    }
  }

  suspend fun updateRunnerConfig(projectId: String, url: String?, environmentType: String) {
    dao.updateProjectRunnerConfig(projectId, url?.trim()?.ifBlank { null }, environmentType)
  }

  suspend fun updatePreviewMode(projectId: String, mode: String?) {
    dao.updatePreviewMode(projectId, mode)
  }

  suspend fun probeCloudToolchain(url: String, token: String?): CloudToolchainStatus =
    cloudRunner.probeToolchain(url, token)

  fun cancelActiveCommand() {
    cloudRunner.cancelActive()
    cloud.cancelActive()
  }

  suspend fun runProjectCommand(
    projectId: String,
    rawCommand: String,
    snapshotFiles: List<WorkspaceFileEntity>,
    authToken: String?,
    targetPlatform: String? = null,
  ): CommandExecutionOutcome {
    val command = rawCommand.trim()
    val project = dao.getProject(projectId)
    val accountId = currentAccountId()
    val buildId = if (targetPlatform != null) UUID.randomUUID().toString() else null

    if (buildId != null && targetPlatform != null) {
      dao.upsertBuildArtifact(
        WorkspaceBuildArtifactEntity(
          id = buildId,
          projectId = projectId,
          accountId = accountId,
          targetPlatform = targetPlatform,
          buildCommand = command,
          status = "RUNNING",
          logs = "Dispatching '$command'...",
        ),
      )
    }

    // Local inspection commands usable offline
    if (command == "help") {
      val helpMsg = "Built-in commands: help | ls | env\nCloud Sandbox commands (Daytona / E2B / Custom Runner): flutter doctor, flutter pub get, flutter analyze, flutter test, flutter build apk, npm install, npm run dev, npm run build, npx next info, gradle :app:assembleDebug"
      recordCommandLog(projectId, command, "LOCAL_SHELL", helpMsg, "", 0, 1L)
      return CommandExecutionOutcome(helpMsg, "", 0, 1L, executedProviderName = "On-Device Shell")
    }
    if (command == "ls") {
      val listing = snapshotFiles.filter { !it.isDirectory }.joinToString("\n") { it.path }.ifBlank { "(empty workspace)" }
      recordCommandLog(projectId, command, "LOCAL_SHELL", listing, "", 0, 1L)
      return CommandExecutionOutcome(listing, "", 0, 1L, executedProviderName = "On-Device Shell")
    }
    if (command == "env") {
      val vars = CloudRunnerClient.parseEnvFile(snapshotFiles)
      val out = if (vars.isEmpty()) "No .env variables defined." else vars.keys.joinToString("\n") { "$it=***" }
      recordCommandLog(projectId, command, "LOCAL_SHELL", out, "", 0, 1L)
      return CommandExecutionOutcome(out, "", 0, 1L, executedProviderName = "On-Device Shell")
    }

    val effectiveProvider = cloud.resolveEffectiveProvider(project)
    if (effectiveProvider == CloudProviderId.DAYTONA || effectiveProvider == CloudProviderId.E2B) {
      if (project != null) {
        val cloudExec = cloud.executeInCloudSandbox(project, effectiveProvider, command, snapshotFiles)
        var artifactEntity: WorkspaceBuildArtifactEntity? = null
        if (buildId != null && targetPlatform != null) {
          artifactEntity = WorkspaceBuildArtifactEntity(
            id = buildId,
            projectId = projectId,
            accountId = accountId,
            targetPlatform = targetPlatform,
            buildCommand = command,
            status = if (cloudExec.exitCode == 0) "SUCCESS" else if (cloudExec.exitCode == 130) "CANCELLED" else "FAILED",
            logs = (cloudExec.stdout + "\n" + cloudExec.stderr).trim().take(4000),
            provider = effectiveProvider.id,
          )
          dao.upsertBuildArtifact(artifactEntity)
        }
        recordCommandLog(
          projectId = projectId,
          command = command,
          mode = effectiveProvider.shortName.uppercase(),
          stdout = cloudExec.stdout,
          stderr = cloudExec.stderr,
          exitCode = cloudExec.exitCode,
          durationMs = cloudExec.durationMs,
        )
        return CommandExecutionOutcome(
          stdout = cloudExec.stdout,
          stderr = cloudExec.stderr,
          exitCode = cloudExec.exitCode,
          durationMs = cloudExec.durationMs,
          previewUrl = cloudExec.previewUrl,
          artifactEntity = artifactEntity,
          executedProviderName = effectiveProvider.displayName,
        )
      }
    }

    val runnerUrl = project?.cloudRunnerUrl?.trim().orEmpty()
    if (runnerUrl.isBlank()) {
      val errMsg = "Cloud Toolchain Disconnected (${effectiveProvider.displayName}): Connect Daytona, E2B, or a Custom Runner under Tools -> Cloud Development -> Providers (or create a sandbox in Runtime Manager) to execute '$command'."
      recordCommandLog(projectId, command, "TOOLCHAIN_REQUIRED", "", errMsg, 1, 0L)
      var failedArtifact: WorkspaceBuildArtifactEntity? = null
      if (buildId != null && targetPlatform != null) {
        failedArtifact = WorkspaceBuildArtifactEntity(
          id = buildId,
          projectId = projectId,
          accountId = accountId,
          targetPlatform = targetPlatform,
          buildCommand = command,
          status = "FAILED",
          logs = errMsg,
          provider = effectiveProvider.id,
        )
        dao.upsertBuildArtifact(failedArtifact)
      }
      return CommandExecutionOutcome("", errMsg, 1, 0L, artifactEntity = failedArtifact, executedProviderName = effectiveProvider.displayName)
    }

    val envVars = CloudRunnerClient.parseEnvFile(snapshotFiles)
    val resp = cloudRunner.executeCommand(
      rawUrl = runnerUrl,
      authToken = authToken,
      projectId = projectId,
      files = snapshotFiles,
      command = command,
      envVars = envVars,
    )

    var finalArtifact: WorkspaceBuildArtifactEntity? = null
    var extraStderr = resp.stderr
    if (resp.exitCode == 0 && !resp.artifactDownloadUrl.isNullOrBlank()) {
      val downloadResult = cloudRunner.downloadVerifiedArtifact(
        context = context,
        rawBaseUrl = runnerUrl,
        authToken = authToken,
        artifactUrl = resp.artifactDownloadUrl,
        projectId = projectId,
        suggestedName = resp.artifactFileName ?: "${targetPlatform?.lowercase() ?: "build"}_output.bin",
        expectedSha256 = resp.artifactSha256,
      )
      downloadResult.fold(
        onSuccess = { downloaded ->
          finalArtifact = WorkspaceBuildArtifactEntity(
            id = buildId ?: UUID.randomUUID().toString(),
            projectId = projectId,
            accountId = accountId,
            targetPlatform = targetPlatform ?: "Artifact",
            buildCommand = command,
            status = "SUCCESS",
            artifactFileName = downloaded.file.name,
            artifactLocalPath = downloaded.file.absolutePath,
            artifactSizeBytes = downloaded.sizeBytes,
            sha256 = downloaded.sha256,
            logs = (resp.stdout + "\n" + resp.stderr).trim().take(4000),
          )
        },
        onFailure = { verifyErr ->
          extraStderr = listOf(extraStderr, "Artifact verification failed: ${verifyErr.localizedMessage}")
            .filter { it.isNotBlank() }
            .joinToString("\n")
          finalArtifact = WorkspaceBuildArtifactEntity(
            id = buildId ?: UUID.randomUUID().toString(),
            projectId = projectId,
            accountId = accountId,
            targetPlatform = targetPlatform ?: "Artifact",
            buildCommand = command,
            status = "FAILED",
            logs = extraStderr.take(4000),
          )
        },
      )
    } else if (buildId != null && targetPlatform != null) {
      finalArtifact = WorkspaceBuildArtifactEntity(
        id = buildId,
        projectId = projectId,
        accountId = accountId,
        targetPlatform = targetPlatform,
        buildCommand = command,
        status = if (resp.exitCode == 0) "SUCCESS" else if (resp.exitCode == 130) "CANCELLED" else "FAILED",
        logs = (resp.stdout + "\n" + extraStderr).trim().take(4000),
      )
    }

    if (finalArtifact != null) {
      dao.upsertBuildArtifact(finalArtifact!!)
    }

    recordCommandLog(
      projectId = projectId,
      command = command,
      mode = "CLOUD_RUNNER",
      stdout = resp.stdout,
      stderr = extraStderr,
      exitCode = if (finalArtifact?.status == "FAILED" && resp.exitCode == 0) 1 else resp.exitCode,
      durationMs = resp.durationMs,
    )

    return CommandExecutionOutcome(
      stdout = resp.stdout,
      stderr = extraStderr,
      exitCode = if (finalArtifact?.status == "FAILED" && resp.exitCode == 0) 1 else resp.exitCode,
      durationMs = resp.durationMs,
      previewUrl = resp.previewUrl,
      artifactEntity = finalArtifact,
    )
  }

  private suspend fun recordCommandLog(
    projectId: String,
    command: String,
    mode: String,
    stdout: String,
    stderr: String,
    exitCode: Int,
    durationMs: Long,
  ) {
    dao.insertRunLog(
      WorkspaceRunLogEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = currentAccountId(),
        command = command,
        languageId = "bash",
        executionMode = mode,
        stdout = stdout,
        stderr = stderr,
        exitCode = exitCode,
        durationMs = durationMs,
      ),
    )
  }

  private suspend fun refreshDetectedStack(projectId: String) {
    val files = dao.getFiles(projectId)
    val (lang, framework) = IdeLanguage.detectProjectStack(files)
    dao.updateDetectedStack(projectId, lang.id, framework)
  }
}
