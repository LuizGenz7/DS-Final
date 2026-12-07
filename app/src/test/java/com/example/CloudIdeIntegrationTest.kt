package com.example

import android.content.Context
import android.util.Base64
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.DevSphereDatabase
import com.example.core.database.WorkspaceFileEntity
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.cloud.E2BProviderClient
import com.example.feature.ide.cloud.GitHubActionsClient
import com.example.feature.ide.cloud.GitHubWorkflowTemplates
import com.example.feature.ide.engine.DiagnosticsEngine
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.IdeTemplates
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloudIdeIntegrationTest {

  private fun fakeFile(path: String, content: String): WorkspaceFileEntity {
    val lang = IdeLanguage.detectForPath(path)
    return WorkspaceFileEntity(
      id = "id_$path",
      projectId = "proj_test",
      accountId = "acc_test",
      path = path,
      name = path.substringAfterLast('/'),
      parentPath = path.substringBeforeLast('/', ""),
      isDirectory = false,
      languageId = lang.id,
      content = content,
      savedContent = content,
    )
  }

  @Test
  fun cloudCredentialsVaultStoresMasksClearsAndRedactsSecrets() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = CloudCredentialsVault(context)

    vault.clearProviderSecret("daytona")
    vault.clearProviderSecret("e2b")
    assertFalse(vault.hasProviderSecret("daytona"))
    assertNull(vault.getProviderSecret("daytona"))

    val daytonaSecret = "dtn_secret_token_9876543210"
    val e2bSecret = "e2b_live_key_abcdef123456"
    vault.setProviderSecret("daytona", daytonaSecret)
    vault.setProviderSecret("e2b", e2bSecret)

    assertTrue(vault.hasProviderSecret("daytona"))
    assertEquals(daytonaSecret, vault.getProviderSecret("daytona"))
    assertEquals("dtn_••••3210", vault.getMaskedHint("daytona"))

    val rawLog = "Authorization: Bearer super_header_secret_xyz | X-API-Key: $e2bSecret | key=$daytonaSecret"
    val scrubbed = vault.redactSecrets(rawLog)

    assertFalse(scrubbed.contains(daytonaSecret))
    assertFalse(scrubbed.contains(e2bSecret))
    assertFalse(scrubbed.contains("super_header_secret_xyz"))
    assertTrue(scrubbed.contains("[REDACTED_DAYTONA_KEY]"))
    assertTrue(scrubbed.contains("[REDACTED]"))

    vault.clearProviderSecret("daytona")
    vault.clearProviderSecret("e2b")
    assertFalse(vault.hasProviderSecret("daytona"))
  }

  @Test
  fun e2bConnectFramesEncodeAndDecodeStdoutStderrAndExitCode() {
    val outB64 = Base64.encodeToString("Next.js 16.0.0\nready on port 3000\n".toByteArray(), Base64.NO_WRAP)
    val errB64 = Base64.encodeToString("warn: peer dependency check\n".toByteArray(), Base64.NO_WRAP)

    val frame1 = E2BProviderClient.encodeConnectFrame(
      JSONObject().apply {
        put("event", JSONObject().apply {
          put("data", JSONObject().put("stdout", outB64))
        })
      }.toString().toByteArray(Charsets.UTF_8),
    )
    val frame2 = E2BProviderClient.encodeConnectFrame(
      JSONObject().apply {
        put("event", JSONObject().apply {
          put("data", JSONObject().put("stderr", errB64))
        })
      }.toString().toByteArray(Charsets.UTF_8),
    )
    val frame3 = E2BProviderClient.encodeConnectFrame(
      JSONObject().apply {
        put("event", JSONObject().apply {
          put("end", JSONObject().put("exitCode", 0))
        })
      }.toString().toByteArray(Charsets.UTF_8),
    )

    val combined = frame1 + frame2 + frame3
    val parsed = E2BProviderClient.decodeConnectFrames(combined)

    assertEquals(0, parsed.exitCode)
    assertTrue(parsed.stdout.contains("Next.js 16.0.0"))
    assertTrue(parsed.stderr.contains("warn: peer dependency check"))
  }

  @Test
  fun githubActionsArtifactExtractorSelectsBinaryAndBlocksZipSlip() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val workDir = File(context.cacheDir, "gh_extract_test").apply {
      deleteRecursively()
      mkdirs()
    }
    val validZip = File(workDir, "valid_artifact.zip")
    val outDir = File(workDir, "extracted").apply { mkdirs() }

    // Create ZIP containing both APK and AAB with genuine PK archive header
    val dummyApkHeader = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 0x03, 0x04, 0x14, 0x00)
    val dummyAabHeader = byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 0x03, 0x04, 0x20, 0x00, 0x01)
    ZipOutputStream(FileOutputStream(validZip)).use { zos ->
      zos.putNextEntry(ZipEntry("outputs/apk/debug/app-debug.apk"))
      zos.write(dummyApkHeader)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("outputs/bundle/release/app-release.aab"))
      zos.write(dummyAabHeader)
      zos.closeEntry()
    }

    val extracted = GitHubActionsClient.extractZipArchiveSafely(validZip, outDir)
    assertEquals(2, extracted.size)

    val primary = GitHubActionsClient.selectPrimaryArtifactFile(extracted)
    assertNotNull(primary)
    assertEquals("app-release.aab", primary?.name)

    val sha = GitHubActionsClient.sha256OfFile(primary!!)
    assertEquals(64, sha.length)

    // Verify zip-slip attack is rejected
    val evilZip = File(workDir, "evil.zip")
    ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
      zos.putNextEntry(ZipEntry("../../outside_evil.apk"))
      zos.write(dummyApkHeader)
      zos.closeEntry()
    }
    var blocked = false
    try {
      GitHubActionsClient.extractZipArchiveSafely(evilZip, outDir)
    } catch (e: IllegalStateException) {
      blocked = e.message?.contains("Unsafe ZIP entry blocked") == true
    }
    assertTrue("Zip-slip traversal entry must be blocked", blocked)
    workDir.deleteRecursively()
  }

  @Test
  fun nextJs16TemplatesStackDetectionAndDiagnosticsWork() {
    val pkgNext16NoEngine = fakeFile(
      "package.json",
      """{"name":"web-app","dependencies":{"next":"^16.0.0","react":"^19.0.0","react-dom":"^19.0.0"}}""",
    )
    val pageTsx = fakeFile(
      "src/app/page.tsx",
      "export default function Home() { return <main>Hello Next.js 16</main>; }",
    )

    val detected = IdeLanguage.detectProjectStack(listOf(pkgNext16NoEngine, pageTsx))
    assertEquals("Next.js 16 (App Router)", detected.second)

    val diags = DiagnosticsEngine.analyze(pkgNext16NoEngine, emptyList())
    val nodeDiag = diags.firstOrNull { it.code == "NEXTJS16_NODE_ENGINE" }
    assertNotNull(nodeDiag)
    assertTrue(nodeDiag?.quickFix?.replacementContent?.contains(">=20.9.0") == true)

    // Verify all 8 Next.js 16 templates + Flutter + React + Kotlin/Compose exist cleanly
    val expectedTemplateIds = listOf(
      "react_jsx",
      "nextjs_app",
      "nextjs16_js",
      "nextjs16_tailwind",
      "nextjs16_fullstack",
      "nextjs16_api",
      "nextjs16_firebase",
      "nextjs16_auth",
      "nextjs16_db",
      "nextjs_pages",
      "flutter_app",
      "jetpack_compose",
      "android_kotlin",
    )
    expectedTemplateIds.forEach { id ->
      val tmpl = IdeTemplates.all.firstOrNull { it.id == id }
      assertNotNull("Missing template $id", tmpl)
      assertTrue("Template $id has no files", tmpl!!.files.isNotEmpty())
      assertTrue(
        "Template $id has blank file entries",
        tmpl.files.all { it.path.isNotBlank() && it.content.isNotBlank() },
      )
    }

    assertEquals(4, GitHubWorkflowTemplates.all.size)
    assertTrue(GitHubWorkflowTemplates.nextJs16Ci.yamlContent.contains("20.18.0"))
    assertTrue(GitHubWorkflowTemplates.flutterApkAndAab.yamlContent.contains("flutter build apk"))
  }

  @Test
  fun roomMigration6To7PreservesWorkspaceRowsAndCreatesCloudConfigsTable() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_6_7_test.db"
    context.deleteDatabase(dbName)

    val factory = FrameworkSQLiteOpenHelperFactory()
    val callback = object : SupportSQLiteOpenHelper.Callback(6) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS workspace_projects (
            id TEXT NOT NULL PRIMARY KEY,
            accountId TEXT NOT NULL,
            name TEXT NOT NULL,
            description TEXT NOT NULL,
            primaryLanguageId TEXT NOT NULL,
            framework TEXT,
            environmentType TEXT NOT NULL DEFAULT 'auto',
            packageManager TEXT,
            cloudRunnerUrl TEXT,
            lastPreviewMode TEXT,
            originType TEXT NOT NULL,
            sourceUrl TEXT,
            openTabIdsJson TEXT NOT NULL,
            activeFileId TEXT,
            createdAtMillis INTEGER NOT NULL,
            updatedAtMillis INTEGER NOT NULL
          )
          """.trimIndent(),
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS workspace_build_artifacts (
            id TEXT NOT NULL PRIMARY KEY,
            projectId TEXT NOT NULL,
            accountId TEXT NOT NULL,
            targetPlatform TEXT NOT NULL,
            buildCommand TEXT NOT NULL,
            status TEXT NOT NULL,
            artifactFileName TEXT,
            artifactLocalPath TEXT,
            artifactSizeBytes INTEGER NOT NULL DEFAULT 0,
            sha256 TEXT,
            logs TEXT NOT NULL DEFAULT '',
            createdAtMillis INTEGER NOT NULL DEFAULT 0
          )
          """.trimIndent(),
        )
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
    db.execSQL(
      """
      INSERT INTO workspace_projects (
        id, accountId, name, description, primaryLanguageId, framework,
        originType, openTabIdsJson, createdAtMillis, updatedAtMillis
      ) VALUES (
        'proj_legacy_1', 'acc_1', 'LegacyProject', 'Pre-migration project',
        'typescript', 'Next.js 16 (App Router)', 'template', '[]', 1000, 2000
      )
      """.trimIndent(),
    )
    db.execSQL(
      """
      INSERT INTO workspace_build_artifacts (
        id, projectId, accountId, targetPlatform, buildCommand, status, createdAtMillis
      ) VALUES (
        'art_legacy_1', 'proj_legacy_1', 'acc_1', 'android', 'flutter build apk', 'SUCCESS', 2000
      )
      """.trimIndent(),
    )

    // Execute MIGRATION_6_7 directly against the v6 database
    DevSphereDatabase.MIGRATION_6_7.migrate(db)

    db.query("SELECT name, cloudProvider, buildProvider, autoShutdownMinutes FROM workspace_projects WHERE id = 'proj_legacy_1'").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals("LegacyProject", cursor.getString(0))
      assertEquals("auto", cursor.getString(1))
      assertEquals("github_actions", cursor.getString(2))
      assertEquals(30, cursor.getInt(3))
    }

    db.query("SELECT provider, status FROM workspace_build_artifacts WHERE id = 'art_legacy_1'").use { cursor ->
      assertTrue(cursor.moveToFirst())
      assertEquals("cloud_runner", cursor.getString(0))
      assertEquals("SUCCESS", cursor.getString(1))
    }

    db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='cloud_provider_configs'").use { cursor ->
      assertTrue(cursor.moveToFirst())
    }

    helper.close()
    context.deleteDatabase(dbName)
  }
}
