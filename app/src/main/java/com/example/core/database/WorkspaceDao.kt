package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
  @Query(
    """
    SELECT * FROM workspace_projects
    WHERE accountId = :accountId
    ORDER BY updatedAtMillis DESC
    """,
  )
  fun observeProjects(accountId: String): Flow<List<WorkspaceProjectEntity>>

  @Query("SELECT * FROM workspace_projects WHERE id = :projectId LIMIT 1")
  fun observeProject(projectId: String): Flow<WorkspaceProjectEntity?>

  @Query("SELECT * FROM workspace_projects WHERE id = :projectId LIMIT 1")
  suspend fun getProject(projectId: String): WorkspaceProjectEntity?

  @Query("SELECT * FROM workspace_projects WHERE linkedRemoteProjectId = :remoteId AND accountId = :accountId LIMIT 1")
  suspend fun getProjectByRemoteId(remoteId: String, accountId: String): WorkspaceProjectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProject(project: WorkspaceProjectEntity)

  @Query("UPDATE workspace_projects SET activeFileId = :fileId, updatedAtMillis = :updatedAt WHERE id = :projectId")
  suspend fun updateActiveFile(projectId: String, fileId: String?, updatedAt: Long = System.currentTimeMillis())

  @Query(
    """
    UPDATE workspace_projects
    SET primaryLanguageId = :languageId, detectedFramework = :framework, updatedAtMillis = :updatedAt
    WHERE id = :projectId
    """,
  )
  suspend fun updateDetectedStack(
    projectId: String,
    languageId: String,
    framework: String?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE workspace_projects SET name = :name, description = :description, updatedAtMillis = :updatedAt WHERE id = :projectId")
  suspend fun updateProjectMeta(
    projectId: String,
    name: String,
    description: String,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM workspace_projects WHERE id = :projectId")
  suspend fun deleteProjectById(projectId: String)

  @Query(
    """
    SELECT * FROM workspace_files
    WHERE projectId = :projectId
    ORDER BY isDirectory DESC, path ASC
    """,
  )
  fun observeFiles(projectId: String): Flow<List<WorkspaceFileEntity>>

  @Query(
    """
    SELECT * FROM workspace_files
    WHERE projectId = :projectId
    ORDER BY isDirectory DESC, path ASC
    """,
  )
  suspend fun getFiles(projectId: String): List<WorkspaceFileEntity>

  @Query(
    """
    SELECT * FROM workspace_files
    WHERE projectId = :projectId AND isOpenTab = 1 AND isDirectory = 0
    ORDER BY tabOrder ASC, updatedAtMillis ASC
    """,
  )
  fun observeOpenTabs(projectId: String): Flow<List<WorkspaceFileEntity>>

  @Query("SELECT * FROM workspace_files WHERE id = :fileId LIMIT 1")
  suspend fun getFile(fileId: String): WorkspaceFileEntity?

  @Query("SELECT * FROM workspace_files WHERE projectId = :projectId AND path = :path LIMIT 1")
  suspend fun getFileByPath(projectId: String, path: String): WorkspaceFileEntity?

  @Query(
    """
    SELECT * FROM workspace_files
    WHERE projectId = :projectId AND isDirectory = 0
      AND (content LIKE '%' || :query || '%' OR path LIKE '%' || :query || '%')
    ORDER BY path ASC
    """,
  )
  suspend fun searchFilesInProject(projectId: String, query: String): List<WorkspaceFileEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFile(file: WorkspaceFileEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertFiles(files: List<WorkspaceFileEntity>)

  @Query(
    """
    UPDATE workspace_files
    SET content = :content, cursorPosition = :cursorPosition, updatedAtMillis = :updatedAt
    WHERE id = :fileId
    """,
  )
  suspend fun updateBuffer(
    fileId: String,
    content: String,
    cursorPosition: Int,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE workspace_files
    SET content = :content, savedContent = :content, updatedAtMillis = :updatedAt
    WHERE id = :fileId
    """,
  )
  suspend fun markFileSaved(
    fileId: String,
    content: String,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE workspace_files SET content = savedContent, updatedAtMillis = :updatedAt WHERE id = :fileId")
  suspend fun revertFileToSaved(fileId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("UPDATE workspace_files SET savedContent = content, updatedAtMillis = :updatedAt WHERE projectId = :projectId AND isDirectory = 0")
  suspend fun markAllSaved(projectId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("UPDATE workspace_files SET isOpenTab = :isOpen, tabOrder = :tabOrder WHERE id = :fileId")
  suspend fun setTabState(fileId: String, isOpen: Boolean, tabOrder: Int)

  @Query("UPDATE workspace_files SET languageId = :languageId, updatedAtMillis = :updatedAt WHERE id = :fileId")
  suspend fun updateFileLanguage(fileId: String, languageId: String, updatedAt: Long = System.currentTimeMillis())

  @Query("DELETE FROM workspace_files WHERE id = :fileId")
  suspend fun deleteFileById(fileId: String)

  @Query("DELETE FROM workspace_files WHERE projectId = :projectId AND (path = :path OR path LIKE :pathPrefix)")
  suspend fun deletePathTree(projectId: String, path: String, pathPrefix: String)

  @Query("DELETE FROM workspace_files WHERE projectId = :projectId")
  suspend fun deleteFilesForProject(projectId: String)

  @Query(
    """
    SELECT * FROM workspace_run_logs
    WHERE projectId = :projectId
    ORDER BY createdAtMillis DESC
    LIMIT 40
    """,
  )
  fun observeRunLogs(projectId: String): Flow<List<WorkspaceRunLogEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRunLog(log: WorkspaceRunLogEntity)

  @Query("DELETE FROM workspace_run_logs WHERE projectId = :projectId")
  suspend fun clearRunLogs(projectId: String)

  @Query("UPDATE workspace_projects SET cloudRunnerUrl = :url, environmentType = :environmentType, updatedAtMillis = :updatedAt WHERE id = :projectId")
  suspend fun updateProjectRunnerConfig(
    projectId: String,
    url: String?,
    environmentType: String,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("UPDATE workspace_projects SET lastPreviewMode = :mode, updatedAtMillis = :updatedAt WHERE id = :projectId")
  suspend fun updatePreviewMode(
    projectId: String,
    mode: String?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    SELECT * FROM workspace_build_artifacts
    WHERE projectId = :projectId
    ORDER BY createdAtMillis DESC
    LIMIT 30
    """,
  )
  fun observeBuildArtifacts(projectId: String): Flow<List<WorkspaceBuildArtifactEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertBuildArtifact(artifact: WorkspaceBuildArtifactEntity)

  @Query("DELETE FROM workspace_build_artifacts WHERE projectId = :projectId")
  suspend fun clearBuildArtifacts(projectId: String)

  @Query(
    """
    UPDATE workspace_projects
    SET cloudProvider = :cloudProvider, buildProvider = :buildProvider, autoShutdownMinutes = :autoShutdownMinutes, updatedAtMillis = :updatedAt
    WHERE id = :projectId
    """,
  )
  suspend fun updateProjectProviders(
    projectId: String,
    cloudProvider: String,
    buildProvider: String,
    autoShutdownMinutes: Int,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE workspace_projects
    SET sandboxId = :sandboxId,
        sandboxStatus = :sandboxStatus,
        sandboxWorkingDir = :workingDir,
        runtimeImage = :runtimeImage,
        installedSdksJson = :installedSdksJson,
        previewAccessUrl = :previewAccessUrl,
        previewPort = :previewPort,
        lastSyncedAtMillis = :lastSyncedAtMillis,
        updatedAtMillis = :updatedAt
    WHERE id = :projectId
    """,
  )
  suspend fun updateProjectSandboxState(
    projectId: String,
    sandboxId: String?,
    sandboxStatus: String?,
    workingDir: String?,
    runtimeImage: String?,
    installedSdksJson: String?,
    previewAccessUrl: String?,
    previewPort: Int?,
    lastSyncedAtMillis: Long,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query(
    """
    UPDATE workspace_projects
    SET githubRepoFullName = :repoFullName,
        githubBranch = :branch,
        githubWorkflowId = :workflowId,
        updatedAtMillis = :updatedAt
    WHERE id = :projectId
    """,
  )
  suspend fun updateProjectGitHubBinding(
    projectId: String,
    repoFullName: String?,
    branch: String?,
    workflowId: String?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("SELECT * FROM cloud_provider_configs ORDER BY providerId ASC")
  fun observeCloudProviders(): Flow<List<CloudProviderConfigEntity>>

  @Query("SELECT * FROM cloud_provider_configs WHERE providerId = :providerId LIMIT 1")
  suspend fun getCloudProvider(providerId: String): CloudProviderConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCloudProvider(config: CloudProviderConfigEntity)

  @Query("SELECT * FROM ide_api_requests WHERE projectId = :projectId ORDER BY updatedAtMillis DESC")
  fun observeApiRequests(projectId: String): Flow<List<IdeApiRequestEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertApiRequest(request: IdeApiRequestEntity)

  @Query("DELETE FROM ide_api_requests WHERE id = :id")
  suspend fun deleteApiRequest(id: String)

  @Query("DELETE FROM ide_api_requests WHERE projectId = :projectId")
  suspend fun deleteApiRequestsForProject(projectId: String)

  @Query("SELECT * FROM ide_code_snippets WHERE accountId = :accountId ORDER BY updatedAtMillis DESC")
  fun observeCustomSnippets(accountId: String): Flow<List<IdeCodeSnippetEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSnippet(snippet: IdeCodeSnippetEntity)

  @Query("DELETE FROM ide_code_snippets WHERE id = :id")
  suspend fun deleteSnippet(id: String)

  @Query("SELECT * FROM ide_ssh_profiles WHERE projectId = :projectId ORDER BY updatedAtMillis DESC")
  fun observeSshProfiles(projectId: String): Flow<List<IdeSshProfileEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSshProfile(profile: IdeSshProfileEntity)

  @Query("DELETE FROM ide_ssh_profiles WHERE id = :id")
  suspend fun deleteSshProfile(id: String)

  @Query("DELETE FROM ide_ssh_profiles WHERE projectId = :projectId")
  suspend fun deleteSshProfilesForProject(projectId: String)

  @Query("SELECT * FROM drive_backups WHERE accountId = :accountId ORDER BY createdAtMillis DESC")
  fun observeDriveBackups(accountId: String): Flow<List<DriveBackupRecordEntity>>

  @Query("SELECT * FROM drive_backups WHERE accountId = :accountId AND projectId = :projectId ORDER BY createdAtMillis DESC")
  fun observeDriveBackupsForProject(accountId: String, projectId: String): Flow<List<DriveBackupRecordEntity>>

  @Query("SELECT * FROM drive_backups WHERE accountId = :accountId AND projectId = :projectId ORDER BY createdAtMillis DESC")
  suspend fun getDriveBackupsForProject(accountId: String, projectId: String): List<DriveBackupRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDriveBackup(backup: DriveBackupRecordEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDriveBackups(backups: List<DriveBackupRecordEntity>)

  @Query("DELETE FROM drive_backups WHERE projectId = :projectId")
  suspend fun deleteDriveBackupsForProject(projectId: String)

  @Query("SELECT * FROM drive_sync_bindings WHERE projectId = :projectId LIMIT 1")
  fun observeDriveSyncBinding(projectId: String): Flow<DriveSyncBindingEntity?>

  @Query("SELECT * FROM drive_sync_bindings WHERE projectId = :projectId LIMIT 1")
  suspend fun getDriveSyncBinding(projectId: String): DriveSyncBindingEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDriveSyncBinding(binding: DriveSyncBindingEntity)

  @Query("DELETE FROM drive_sync_bindings WHERE projectId = :projectId")
  suspend fun deleteDriveSyncBinding(projectId: String)

  @Query("SELECT * FROM drive_sync_file_states WHERE projectId = :projectId")
  suspend fun getDriveSyncFileStates(projectId: String): List<DriveSyncFileStateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDriveSyncFileState(state: DriveSyncFileStateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertDriveSyncFileStates(states: List<DriveSyncFileStateEntity>)

  @Query("DELETE FROM drive_sync_file_states WHERE projectId = :projectId")
  suspend fun deleteDriveSyncFileStates(projectId: String)

  @Transaction
  suspend fun upsertProjectWithFiles(project: WorkspaceProjectEntity, files: List<WorkspaceFileEntity>) {
    upsertProject(project)
    upsertFiles(files)
  }

  @Transaction
  suspend fun deleteProjectTree(projectId: String) {
    deleteFilesForProject(projectId)
    clearRunLogs(projectId)
    clearBuildArtifacts(projectId)
    deleteApiRequestsForProject(projectId)
    deleteSshProfilesForProject(projectId)
    deleteDriveBackupsForProject(projectId)
    deleteDriveSyncBinding(projectId)
    deleteDriveSyncFileStates(projectId)
    deleteProjectById(projectId)
  }
}
