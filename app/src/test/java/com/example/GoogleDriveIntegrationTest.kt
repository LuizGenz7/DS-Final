package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.AppResult
import com.example.core.database.DevSphereDatabase
import com.example.core.database.DriveSyncFileStateEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.network.DriveCapabilitiesDto
import com.example.core.network.DriveFileDto
import com.example.core.security.CloudCredentialsVault
import com.example.feature.drive.DriveMutationAction
import com.example.feature.drive.DriveSecurityFilter
import com.example.feature.drive.GoogleDriveSyncEngine
import com.example.feature.drive.SyncActionType
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GoogleDriveIntegrationTest {

  @Test
  fun deepLinkParserHandlesGoogleDriveOAuthCallbackUris() {
    val customIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse("devsphere://integrations/google-drive/callback?code=gd_code_456&state=drive_state_1"),
    )
    val parsedCustom = DeepLinkParser.fromIntent(customIntent)
    assertTrue(parsedCustom is DeepLinkDestination.GoogleDriveOAuthCallback)
    val gd = parsedCustom as DeepLinkDestination.GoogleDriveOAuthCallback
    assertEquals("gd_code_456", gd.code)
    assertEquals("drive_state_1", gd.state)

    val httpsIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse("https://devsphereio.netlify.app/integrations/google-drive/callback?error=access_denied"),
    )
    val parsedHttps = DeepLinkParser.fromIntent(httpsIntent) as DeepLinkDestination.GoogleDriveOAuthCallback
    assertEquals("access_denied", parsedHttps.error)
  }

  @Test
  fun roomMigration8To9CreatesDriveTablesCleanly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_8_9_test.db"
    context.deleteDatabase(dbName)

    val factory = FrameworkSQLiteOpenHelperFactory()
    val callback = object : SupportSQLiteOpenHelper.Callback(8) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS dummy_v8 (id TEXT NOT NULL PRIMARY KEY)")
      }

      override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }

    val helper = factory.create(
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbName)
        .callback(callback)
        .build(),
    )

    val db = helper.writableDatabase
    DevSphereDatabase.MIGRATION_8_9.migrate(db)

    db.execSQL(
      """
      INSERT INTO drive_backups (id, projectId, accountId, projectName, backupName, driveFileId, fileCount, totalBytes, excludedSecretCount, triggerType, status, createdAtIso, createdAtMillis)
      VALUES ('bk1', 'p1', 'acc_1', 'MyApp', 'MyApp_backup.zip', 'gd_1', 12, 4096, 2, 'manual', 'SUCCESS', '2026-12-07T00:00:00Z', 1000)
      """.trimIndent(),
    )
    db.execSQL(
      """
      INSERT INTO drive_sync_bindings (projectId, accountId, driveFolderId, driveFolderName, selectedFoldersJson, lastSyncedAtMillis, lastSyncStatus)
      VALUES ('p1', 'acc_1', 'folder_1', 'DevSphere Sync', '["src"]', 1000, 'Synced')
      """.trimIndent(),
    )
    db.execSQL(
      """
      INSERT INTO drive_sync_file_states (id, projectId, accountId, localPath, driveFileId, lastSyncedContentHash, lastSyncedRemoteModified, lastSyncedLocalUpdatedAtMillis, lastSyncedAtMillis)
      VALUES ('p1::src/Main.kt', 'p1', 'acc_1', 'src/Main.kt', 'gd_file_1', 'abc123', '2026-12-07T00:00:00Z', 900, 1000)
      """.trimIndent(),
    )

    db.query("SELECT COUNT(*) FROM drive_backups").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }
    db.query("SELECT COUNT(*) FROM drive_sync_bindings").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }
    db.query("SELECT COUNT(*) FROM drive_sync_file_states").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }

    db.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun driveSecurityFilterExcludesEnvKeysKeystoresAndBuildDirs() {
    val files = listOf(
      workspaceFile("src/Main.kt", "fun main() = println(\"ok\")"),
      workspaceFile(".env.example", "API_URL=https://example.com"),
      workspaceFile(".env", "SECRET_KEY=topsecret"),
      workspaceFile(".env.production", "DB_PASS=prod123"),
      workspaceFile("app/debug.keystore", "binary"),
      workspaceFile("signing/release.jks", "binary"),
      workspaceFile("app/google-services.json", "{}"),
      workspaceFile("certs/private.pem", "-----BEGIN PRIVATE KEY-----\nMIIE\n-----END PRIVATE KEY-----"),
      workspaceFile("node_modules/pkg/index.js", "module.exports = {}"),
      workspaceFile(".git/HEAD", "ref: refs/heads/main"),
      workspaceFile("README.md", "# Project"),
    )

    val allFiltered = DriveSecurityFilter.filterProjectFiles(files)
    val includedPaths = allFiltered.includedFiles.map { it.path }.toSet()
    assertEquals(setOf("src/Main.kt", ".env.example", "README.md"), includedPaths)
    assertTrue(allFiltered.excludedSecretPaths.containsAll(listOf(".env", ".env.production", "app/debug.keystore", "signing/release.jks", "app/google-services.json", "certs/private.pem")))
    assertTrue(allFiltered.excludedBuildPaths.containsAll(listOf("node_modules/pkg/index.js", ".git/HEAD")))

    val srcOnly = DriveSecurityFilter.filterProjectFiles(files, selectedFolders = setOf("src"))
    assertEquals(listOf("src/Main.kt"), srcOnly.includedFiles.map { it.path })
  }

  @Test
  fun syncEngineDetectsConflictsAndNeverSilentlyOverwritesNewerFiles() {
    val hashV1 = GoogleDriveSyncEngine.sha256Hex("v1")
    val hashLocalEdit = GoogleDriveSyncEngine.sha256Hex("v2-local")

    val localFiles = listOf(
      workspaceFile("src/Unchanged.kt", "v1", updatedAtMillis = 1000L),
      workspaceFile("src/LocalEdited.kt", "v2-local", updatedAtMillis = 2000L),
      workspaceFile("src/RemoteEdited.kt", "v1", updatedAtMillis = 1000L),
      workspaceFile("src/BothEdited.kt", "v2-local", updatedAtMillis = 3000L),
      workspaceFile("src/NewBothNoBaseline.kt", "local-draft", updatedAtMillis = 1500L),
    )

    val remoteFiles = listOf(
      DriveFileDto(id = "d1", name = "src/Unchanged.kt", modifiedTime = "2026-12-07T00:00:00Z", checksum = hashV1),
      DriveFileDto(id = "d2", name = "src/LocalEdited.kt", modifiedTime = "2026-12-07T00:00:00Z", checksum = hashV1),
      DriveFileDto(id = "d3", name = "src/RemoteEdited.kt", modifiedTime = "2026-12-07T01:00:00Z", checksum = "remote_hash_v2"),
      DriveFileDto(id = "d4", name = "src/BothEdited.kt", modifiedTime = "2026-12-07T02:00:00Z", checksum = "remote_hash_v2"),
      DriveFileDto(id = "d5", name = "src/NewBothNoBaseline.kt", modifiedTime = "2026-12-07T03:00:00Z", checksum = "different_hash"),
    )

    val prevStates = listOf(
      DriveSyncFileStateEntity("p1::src/Unchanged.kt", "p1", "a1", "src/Unchanged.kt", "d1", hashV1, "2026-12-07T00:00:00Z", 1000L),
      DriveSyncFileStateEntity("p1::src/LocalEdited.kt", "p1", "a1", "src/LocalEdited.kt", "d2", hashV1, "2026-12-07T00:00:00Z", 1000L),
      DriveSyncFileStateEntity("p1::src/RemoteEdited.kt", "p1", "a1", "src/RemoteEdited.kt", "d3", hashV1, "2026-12-07T00:00:00Z", 1000L),
      DriveSyncFileStateEntity("p1::src/BothEdited.kt", "p1", "a1", "src/BothEdited.kt", "d4", hashV1, "2026-12-07T00:00:00Z", 1000L),
    )

    val plan = GoogleDriveSyncEngine.computeSyncPlan(
      projectId = "p1",
      localFiles = localFiles,
      remoteFiles = remoteFiles,
      previousStates = prevStates,
    )

    val actions = plan.items.associate { it.localPath to it.action }
    assertEquals(SyncActionType.IN_SYNC, actions["src/Unchanged.kt"])
    assertEquals(SyncActionType.UPLOAD_LOCAL_MODIFIED, actions["src/LocalEdited.kt"])
    assertEquals(SyncActionType.DOWNLOAD_REMOTE_MODIFIED, actions["src/RemoteEdited.kt"])
    assertEquals(SyncActionType.CONFLICT, actions["src/BothEdited.kt"])
    assertEquals(SyncActionType.CONFLICT, actions["src/NewBothNoBaseline.kt"])
    assertEquals(hashLocalEdit, plan.items.first { it.localPath == "src/LocalEdited.kt" }.localContentHash)

    val conflictCopy = GoogleDriveSyncEngine.buildConflictCopyPath("src/BothEdited.kt", timestampMillis = 999L)
    assertEquals("src/BothEdited_conflict_999.kt", conflictCopy)
  }

  @Test
  fun credentialsVaultRedactsGoogleOAuthAccessTokens() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = CloudCredentialsVault(context)
    val redacted = vault.redactSecrets("Auth failed with token ya29.a0AfB_byC1234567890SecretValue")
    assertFalse(redacted.contains("ya29.a0AfB_byC1234567890SecretValue"))
    assertTrue(redacted.contains("[REDACTED_GOOGLE_TOKEN]"))
  }

  @Test
  fun googleDriveCapabilitiesBlockUnauthorizedMutations() {
    val readOnlySharedFile = DriveFileDto(
      id = "shared_1",
      name = "Architecture Spec.gdoc",
      ownerName = "Alice",
      capabilities = DriveCapabilitiesDto(
        canEdit = false,
        canRename = false,
        canMove = false,
        canDelete = false,
        canShare = false,
        canDownload = true,
      ),
    )

    assertTrue(GoogleDriveSyncEngine.validateFileCapability(readOnlySharedFile, DriveMutationAction.DOWNLOAD) is AppResult.Success)
    assertTrue(GoogleDriveSyncEngine.validateFileCapability(readOnlySharedFile, DriveMutationAction.RENAME) is AppResult.Error)
    assertTrue(GoogleDriveSyncEngine.validateFileCapability(readOnlySharedFile, DriveMutationAction.MOVE) is AppResult.Error)
    assertTrue(GoogleDriveSyncEngine.validateFileCapability(readOnlySharedFile, DriveMutationAction.DELETE) is AppResult.Error)
    assertTrue(GoogleDriveSyncEngine.validateFileCapability(readOnlySharedFile, DriveMutationAction.SHARE) is AppResult.Error)
  }

  private fun workspaceFile(
    path: String,
    content: String,
    updatedAtMillis: Long = 1000L,
  ): WorkspaceFileEntity {
    val clean = path.trimStart('/')
    val parent = clean.substringBeforeLast('/', "")
    val name = clean.substringAfterLast('/')
    return WorkspaceFileEntity(
      id = "file_$clean",
      projectId = "p1",
      accountId = "a1",
      path = clean,
      name = name,
      parentPath = parent,
      isDirectory = false,
      languageId = "kotlin",
      content = content,
      savedContent = content,
      updatedAtMillis = updatedAtMillis,
    )
  }
}
