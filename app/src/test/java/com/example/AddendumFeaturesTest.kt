package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.DevSphereDatabase
import com.example.core.database.WorkspaceFileEntity
import com.example.core.media.AudioWaveformExtractor
import com.example.core.security.CloudCredentialsVault
import com.example.feature.ide.io.GitHubImportManager
import com.example.feature.ide.tools.IdeApiTestingEngine
import com.example.feature.ide.tools.IdeTestAndProfilerEngine
import com.example.notifications.DeepLinkDestination
import com.example.notifications.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddendumFeaturesTest {

  @Test
  fun deepLinkParserHandlesGitHubOAuthCallbackUris() {
    val customIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse("devsphere://integrations/github/callback?code=gho_code_123&state=state_abc"),
    )
    val parsedCustom = DeepLinkParser.fromIntent(customIntent)
    assertTrue(parsedCustom is DeepLinkDestination.GitHubOAuthCallback)
    val gh = parsedCustom as DeepLinkDestination.GitHubOAuthCallback
    assertEquals("gho_code_123", gh.code)
    assertEquals("state_abc", gh.state)

    val httpsIntent = Intent(
      Intent.ACTION_VIEW,
      Uri.parse("https://devsphereio.netlify.app/integrations/github/callback?status=connected&state=ok"),
    )
    val parsedHttps = DeepLinkParser.fromIntent(httpsIntent) as DeepLinkDestination.GitHubOAuthCallback
    assertEquals("connected", parsedHttps.status)
    assertEquals("ok", parsedHttps.state)
  }

  @Test
  fun gitHubImportManagerParsesUrlsAndOwnerRepoStrings() {
    val parsedHttps = GitHubImportManager.parseGitHubInput("https://github.com/octocat/Hello-World.git")
    assertNotNull(parsedHttps)
    assertEquals("octocat", parsedHttps?.owner)
    assertEquals("Hello-World", parsedHttps?.repo)

    val parsedTree = GitHubImportManager.parseGitHubInput("https://github.com/flutter/flutter/tree/stable")
    assertNotNull(parsedTree)
    assertEquals("flutter", parsedTree?.owner)
    assertEquals("flutter", parsedTree?.repo)
    assertEquals("stable", parsedTree?.branch)

    val parsedShort = GitHubImportManager.parseGitHubInput("vercel/next.js")
    assertEquals("vercel", parsedShort?.owner)
    assertEquals("next.js", parsedShort?.repo)
  }

  @Test
  fun audioWaveformExtractorResamplesAndNormalizesDeterministically() {
    val raw = listOf(0.01f, 0.25f, 0.50f, 0.75f, 0.10f, 0.30f, 0.60f, 0.90f)
    val resampled = AudioWaveformExtractor.resampleAmplitudes(raw, targetCount = 4)
    assertEquals(4, resampled.size)
    assertTrue(resampled.all { it in 0.08f..1.0f })

    val normalizedLow = AudioWaveformExtractor.normalizeWaveform(listOf(0.0f, 0.2f, 0.4f))
    assertEquals(3, normalizedLow.size)
    assertEquals(0.08f, normalizedLow[0], 0.001f)
    assertTrue(normalizedLow[2] > 0.85f)
  }

  @Test
  fun apiTestingEngineInterpolatesEnvAndVaultRedactsExtraSecrets() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vault = CloudCredentialsVault(context)

    val interpolated = IdeApiTestingEngine.interpolateEnv(
      "https://{{HOST}}/v1/users?key={{API_KEY}}",
      mapOf("HOST" to "api.devsphere.dev", "API_KEY" to "super_secret_token_999"),
    )
    assertEquals("https://api.devsphere.dev/v1/users?key=super_secret_token_999", interpolated)

    val redacted = vault.redactSecrets(
      input = "Request to api.devsphere.dev failed with secret=super_secret_token_999",
      extraSecrets = listOf("super_secret_token_999"),
    )
    assertFalse(redacted.contains("super_secret_token_999"))
    assertTrue(redacted.contains("[REDACTED_SECRET]"))
  }

  @Test
  fun testAndProfilerEngineParsesTestRunnersAndProfilesComplexity() {
    val jestOut = "Test Suites: 2 passed, 2 total\nTests: 1 failed, 14 passed, 1 skipped, 16 total"
    val jest = IdeTestAndProfilerEngine.parseTestOutput(jestOut, "", 1)
    assertEquals("Jest / Vitest", jest.framework)
    assertEquals(14, jest.passed)
    assertEquals(1, jest.failed)
    assertEquals(1, jest.skipped)

    val pytestOut = "=== 5 passed, 2 failed, 1 skipped in 0.42s ==="
    val py = IdeTestAndProfilerEngine.parseTestOutput(pytestOut, "", 1)
    assertEquals(5, py.passed)
    assertEquals(2, py.failed)
    assertEquals(1, py.skipped)

    val complexFile = WorkspaceFileEntity(
      id = "f1",
      projectId = "p1",
      accountId = "a1",
      path = "src/logic.kt",
      name = "logic.kt",
      parentPath = "src",
      isDirectory = false,
      languageId = "kotlin",
      content = """
        // header comment
        fun check(x: Int): Int {
          if (x > 0) {
            for (i in 0..x) {
              when (i) {
                1 -> return i
              }
            }
          }
          return 0
        }
      """.trimIndent(),
    )
    val metrics = IdeTestAndProfilerEngine.profileWorkspace(listOf(complexFile))
    assertEquals(1, metrics.size)
    assertTrue(metrics.first().codeLines >= 7)
    assertTrue(metrics.first().branchPoints >= 3)
    assertTrue(metrics.first().maxNestingDepth >= 4)
  }

  @Test
  fun roomMigration7To8AddsCommentAttachmentsAndIdeToolTables() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_7_8_test.db"
    context.deleteDatabase(dbName)

    val factory = FrameworkSQLiteOpenHelperFactory()
    val callback = object : SupportSQLiteOpenHelper.Callback(7) {
      override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS comments (
            id TEXT NOT NULL PRIMARY KEY,
            postId TEXT NOT NULL,
            authorId TEXT NOT NULL,
            authorUsername TEXT NOT NULL,
            authorDisplayName TEXT NOT NULL,
            authorAvatarUrl TEXT,
            text TEXT NOT NULL,
            likeCount INTEGER NOT NULL DEFAULT 0,
            likedByMe INTEGER NOT NULL DEFAULT 0,
            createdAt TEXT NOT NULL,
            accountId TEXT NOT NULL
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
      INSERT INTO comments (id, postId, authorId, authorUsername, authorDisplayName, text, createdAt, accountId)
      VALUES ('c1', 'p1', 'u1', 'ada', 'Ada', 'Nice post', '2026-12-07T00:00:00Z', 'acc_1')
      """.trimIndent(),
    )

    DevSphereDatabase.MIGRATION_7_8.migrate(db)

    db.query("SELECT text, attachmentsJson FROM comments WHERE id = 'c1'").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("Nice post", c.getString(0))
      assertEquals("[]", c.getString(1))
    }

    db.execSQL(
      """
      INSERT INTO ide_api_requests (id, projectId, accountId, name, method, url, headersJson, authType, body, updatedAtMillis)
      VALUES ('r1', 'p1', 'acc_1', 'Ping', 'GET', 'https://example.com', '{}', 'none', '', 100)
      """.trimIndent(),
    )
    db.execSQL(
      """
      INSERT INTO ide_code_snippets (id, accountId, title, languageId, category, description, code, isBuiltIn, updatedAtMillis)
      VALUES ('s1', 'acc_1', 'Custom Log', 'kotlin', 'Custom', '', 'println("hi")', 0, 100)
      """.trimIndent(),
    )
    db.execSQL(
      """
      INSERT INTO ide_ssh_profiles (id, projectId, accountId, name, host, port, username, authMethod, remoteDeployPath, updatedAtMillis)
      VALUES ('ssh1', 'p1', 'acc_1', 'Prod', '10.0.0.1', 22, 'deploy', 'key', '/var/www', 100)
      """.trimIndent(),
    )

    db.query("SELECT COUNT(*) FROM ide_api_requests").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }
    db.query("SELECT COUNT(*) FROM ide_code_snippets").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }
    db.query("SELECT COUNT(*) FROM ide_ssh_profiles").use { c -> assertTrue(c.moveToFirst() && c.getInt(0) == 1) }

    db.close()
    context.deleteDatabase(dbName)
  }
}
