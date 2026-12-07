package com.example.feature.ide.cloud

import android.content.Context
import android.util.Base64
import com.example.core.network.NetworkConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Genuine GitHub Actions REST API & artifact extractor.
 * Supports both Direct GitHub PAT (stored in Android Keystore vault) and DevSphere Next.js Backend Proxy.
 * Never fabricates artifacts: every APK/AAB is downloaded, extracted from its ZIP archive, size-checked, and SHA-256 hashed.
 */
class GitHubActionsClient(
  baseHttpClient: OkHttpClient,
  authedBackendHttpClient: OkHttpClient? = null,
  private val backendBaseUrl: String = NetworkConfig.baseUrl,
) {

  private val githubHttp: OkHttpClient = baseHttpClient.newBuilder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(120, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private val backendHttp: OkHttpClient = (authedBackendHttpClient ?: baseHttpClient).newBuilder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(120, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private fun ghRequest(path: String, pat: String): Request.Builder =
    Request.Builder()
      .url("${GITHUB_API.trimEnd('/')}/${path.trimStart('/')}")
      .header("Accept", "application/vnd.github+json")
      .header("X-GitHub-Api-Version", "2022-11-28")
      .header("User-Agent", "DevSphere-Android-IDE")
      .apply {
        if (pat.isNotBlank()) header("Authorization", "Bearer ${pat.trim()}")
      }

  suspend fun verifyAccount(
    pat: String,
    useBackendProxy: Boolean = false,
  ): Result<GitHubAccountInfo> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/account")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          GitHubAccountInfo(
            login = data.optString("login"),
            name = data.optString("name").takeIf { it.isNotBlank() },
            avatarUrl = data.optString("avatarUrl").takeIf { it.isNotBlank() },
            scopes = data.optString("scopes"),
          )
        }
      }
      if (pat.isBlank()) error("Enter a GitHub Personal Access Token (repo + workflow scopes) or enable Backend Proxy.")
      githubHttp.newCall(ghRequest("user", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("GitHub auth HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val json = JSONObject(raw)
        GitHubAccountInfo(
          login = json.optString("login"),
          name = json.optString("name").takeIf { it.isNotBlank() },
          avatarUrl = json.optString("avatar_url").takeIf { it.isNotBlank() },
          scopes = resp.header("X-OAuth-Scopes").orEmpty(),
        )
      }
    }
  }

  suspend fun listRepositories(
    pat: String,
    useBackendProxy: Boolean = false,
  ): Result<List<GitHubRepoItem>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("repos") ?: JSONArray()
          (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseRepoJson) }
        }
      }
      if (pat.isBlank()) error("GitHub token is required.")
      githubHttp.newCall(
        ghRequest("user/repos?sort=updated&per_page=30&affiliation=owner,collaborator,organization_member", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("GitHub repos HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseRepoJson) }
      }
    }
  }

  suspend fun listBranches(
    pat: String,
    repoFullName: String,
    useBackendProxy: Boolean = false,
  ): Result<List<String>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/branches")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("branches") ?: JSONArray()
          (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }
      }
      githubHttp.newCall(ghRequest("repos/$repoFullName/branches?per_page=30", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Branches HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() } }
      }
    }
  }

  suspend fun listWorkflows(
    pat: String,
    repoFullName: String,
    useBackendProxy: Boolean = false,
  ): Result<List<GitHubWorkflowItem>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/workflows")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("workflows") ?: JSONArray()
          (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseWorkflowJson) }
        }
      }
      githubHttp.newCall(ghRequest("repos/$repoFullName/actions/workflows", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Workflows HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONObject(raw).optJSONArray("workflows") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseWorkflowJson) }
      }
    }
  }

  suspend fun upsertWorkflowTemplate(
    pat: String,
    repoFullName: String,
    branch: String,
    template: GitHubWorkflowTemplate,
    useBackendProxy: Boolean = false,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val payload = JSONObject().apply {
          put("repoFullName", repoFullName)
          put("branch", branch)
          put("path", template.filePath)
          put("yamlContent", template.yamlContent)
          put("message", "Add ${template.title} workflow via DevSphere")
        }
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/workflows/commit")
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          template.filePath
        }
      }

      // Check existing SHA so update works idempotently
      var existingSha: String? = null
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/contents/${template.filePath}?ref=$branch", pat).get().build(),
      ).execute().use { resp ->
        if (resp.isSuccessful) {
          existingSha = JSONObject(resp.body?.string().orEmpty()).optString("sha").takeIf { it.isNotBlank() }
        }
      }

      val encodedContent = Base64.encodeToString(template.yamlContent.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
      val payload = JSONObject().apply {
        put("message", "Configure ${template.title} workflow via DevSphere")
        put("content", encodedContent)
        put("branch", branch)
        if (!existingSha.isNullOrBlank()) put("sha", existingSha)
      }

      githubHttp.newCall(
        ghRequest("repos/$repoFullName/contents/${template.filePath}", pat)
          .put(payload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Commit workflow HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        template.filePath
      }
    }
  }

  suspend fun triggerWorkflow(
    pat: String,
    repoFullName: String,
    workflowIdOrFile: String,
    branch: String,
    inputs: Map<String, String> = emptyMap(),
    useBackendProxy: Boolean = false,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val payload = JSONObject().apply {
          put("repoFullName", repoFullName)
          put("workflowId", workflowIdOrFile)
          put("ref", branch)
          if (inputs.isNotEmpty()) put("inputs", JSONObject(inputs))
        }
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/dispatch")
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          Unit
        }
      }

      val payload = JSONObject().apply {
        put("ref", branch)
        if (inputs.isNotEmpty()) put("inputs", JSONObject(inputs))
      }
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/actions/workflows/$workflowIdOrFile/dispatches", pat)
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Workflow dispatch HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
      }
    }
  }

  suspend fun listRuns(
    pat: String,
    repoFullName: String,
    useBackendProxy: Boolean = false,
  ): Result<List<GitHubActionRun>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/runs")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("runs") ?: JSONArray()
          (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseRunJson) }
        }
      }
      githubHttp.newCall(ghRequest("repos/$repoFullName/actions/runs?per_page=15", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Runs HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONObject(raw).optJSONArray("workflow_runs") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseRunJson) }
      }
    }
  }

  suspend fun listJobsAndLogs(
    pat: String,
    repoFullName: String,
    runId: Long,
    useBackendProxy: Boolean = false,
  ): Result<Pair<List<GitHubActionJob>, String>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/runs/$runId/logs")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("jobs") ?: JSONArray()
          val jobs = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseJobJson) }
          jobs to data.optString("logs")
        }
      }

      val jobs = githubHttp.newCall(ghRequest("repos/$repoFullName/actions/runs/$runId/jobs", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Jobs HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONObject(raw).optJSONArray("jobs") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseJobJson) }
      }

      val logsOut = StringBuilder()
      jobs.take(3).forEach { job ->
        runCatching {
          githubHttp.newCall(ghRequest("repos/$repoFullName/actions/jobs/${job.id}/logs", pat).get().build()).execute().use { logResp ->
            if (logResp.isSuccessful) {
              val txt = logResp.body?.string().orEmpty()
              logsOut.appendLine("=== ${job.name} (${job.conclusion ?: job.status}) ===")
              logsOut.appendLine(txt.takeLast(12_000))
            }
          }
        }
      }
      if (logsOut.isEmpty() && jobs.isNotEmpty()) {
        jobs.forEach { j ->
          logsOut.appendLine("Job: ${j.name} [${j.status}${j.conclusion?.let { " / $it" }.orEmpty()}]")
          j.stepsSummary.forEach { logsOut.appendLine("  • $it") }
        }
      }
      jobs to logsOut.toString().trim()
    }
  }

  suspend fun controlRun(
    pat: String,
    repoFullName: String,
    runId: Long,
    action: String, // cancel | rerun
    useBackendProxy: Boolean = false,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val payload = JSONObject().put("repoFullName", repoFullName).put("action", action)
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/runs/$runId/$action")
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          Unit
        }
      }
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/actions/runs/$runId/$action", pat)
          .post("{}".toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Run $action HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
      }
    }
  }

  suspend fun listArtifacts(
    pat: String,
    repoFullName: String,
    runId: Long,
    useBackendProxy: Boolean = false,
  ): Result<List<GitHubArtifactItem>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/runs/$runId/artifacts")
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("artifacts") ?: JSONArray()
          (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseArtifactJson) }
        }
      }
      githubHttp.newCall(ghRequest("repos/$repoFullName/actions/runs/$runId/artifacts", pat).get().build()).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Artifacts HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONObject(raw).optJSONArray("artifacts") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parseArtifactJson) }
      }
    }
  }

  /**
   * Downloads a real GitHub Actions artifact ZIP, extracts it to app filesDir,
   * validates APK/AAB/bundle existence & non-empty size, and computes SHA-256.
   */
  suspend fun downloadAndExtractArtifact(
    context: Context,
    pat: String,
    repoFullName: String,
    artifact: GitHubArtifactItem,
    useBackendProxy: Boolean = false,
  ): Result<ExtractedBuildArtifact> = withContext(Dispatchers.IO) {
    runCatching {
      if (artifact.expired) error("Artifact '${artifact.name}' has expired on GitHub Actions.")
      if (artifact.sizeInBytes <= 0L) error("Artifact '${artifact.name}' reports 0 bytes.")

      val targetRoot = File(context.filesDir, "ide_artifacts").apply { mkdirs() }
      val tempZip = File(targetRoot, "gh_artifact_${artifact.id}.zip")
      val extractDir = File(targetRoot, "gh_${artifact.id}").apply {
        deleteRecursively()
        mkdirs()
      }

      val req = if (useBackendProxy) {
        Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/github-actions/repos/$repoFullName/artifacts/${artifact.id}/zip")
          .get()
          .build()
      } else {
        ghRequest("repos/$repoFullName/actions/artifacts/${artifact.id}/zip", pat).get().build()
      }

      val activeClient = if (useBackendProxy) backendHttp else githubHttp
      activeClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) error("Artifact download failed HTTP ${resp.code}: ${resp.message}")
        val body = resp.body ?: error("Empty artifact ZIP stream.")
        body.byteStream().use { input ->
          FileOutputStream(tempZip).use { output -> input.copyTo(output) }
        }
      }

      if (!tempZip.exists() || tempZip.length() == 0L) {
        error("Downloaded artifact ZIP is empty.")
      }

      val extractedFiles = extractZipArchiveSafely(tempZip, extractDir)
      tempZip.delete()

      if (extractedFiles.isEmpty()) {
        error("Artifact archive '${artifact.name}' contained no extractable files.")
      }

      val chosen = selectPrimaryArtifactFile(extractedFiles)
        ?: error("Artifact archive contained no valid APK, AAB, or build file.")
      if (!chosen.exists() || chosen.length() == 0L) {
        error("Extracted artifact '${chosen.name}' is missing or empty.")
      }

      val artifactType = when {
        chosen.name.endsWith(".apk", ignoreCase = true) -> {
          verifyZipMagic(chosen, "APK")
          "APK"
        }
        chosen.name.endsWith(".aab", ignoreCase = true) -> {
          verifyZipMagic(chosen, "AAB")
          "AAB"
        }
        else -> "BUNDLE"
      }

      ExtractedBuildArtifact(
        file = chosen,
        fileName = chosen.name,
        sizeBytes = chosen.length(),
        sha256 = sha256OfFile(chosen),
        artifactType = artifactType,
      )
    }
  }

  private fun parseRepoJson(json: JSONObject): GitHubRepoItem = GitHubRepoItem(
    id = json.optLong("id"),
    fullName = json.optString("full_name").ifBlank { json.optString("fullName") },
    name = json.optString("name"),
    defaultBranch = json.optString("default_branch").ifBlank { json.optString("defaultBranch").ifBlank { "main" } },
    privateRepo = json.optBoolean("private", json.optBoolean("privateRepo", false)),
    updatedAt = json.optString("updated_at").ifBlank { json.optString("updatedAt") },
  )

  private fun parseWorkflowJson(json: JSONObject): GitHubWorkflowItem = GitHubWorkflowItem(
    id = json.optLong("id"),
    name = json.optString("name"),
    path = json.optString("path"),
    state = json.optString("state", "active"),
  )

  private fun parseRunJson(json: JSONObject): GitHubActionRun = GitHubActionRun(
    id = json.optLong("id"),
    name = json.optString("name").ifBlank { json.optString("display_title").ifBlank { "Workflow Run" } },
    workflowId = json.optLong("workflow_id"),
    status = json.optString("status", "unknown"),
    conclusion = json.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
    headBranch = json.optString("head_branch").ifBlank { "main" },
    event = json.optString("event", "workflow_dispatch"),
    runNumber = json.optInt("run_number", 0),
    htmlUrl = json.optString("html_url"),
    createdAt = json.optString("created_at"),
    updatedAt = json.optString("updated_at"),
  )

  private fun parseJobJson(json: JSONObject): GitHubActionJob {
    val stepsArr = json.optJSONArray("steps") ?: JSONArray()
    val steps = (0 until stepsArr.length()).mapNotNull { i ->
      val s = stepsArr.optJSONObject(i) ?: return@mapNotNull null
      val name = s.optString("name")
      val conc = s.optString("conclusion").ifBlank { s.optString("status") }
      if (name.isBlank()) null else "$name ($conc)"
    }
    return GitHubActionJob(
      id = json.optLong("id"),
      name = json.optString("name"),
      status = json.optString("status"),
      conclusion = json.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
      stepsSummary = steps,
    )
  }

  private fun parseArtifactJson(json: JSONObject): GitHubArtifactItem = GitHubArtifactItem(
    id = json.optLong("id"),
    name = json.optString("name"),
    sizeInBytes = json.optLong("size_in_bytes"),
    expired = json.optBoolean("expired", false),
    archiveDownloadUrl = json.optString("archive_download_url"),
    createdAt = json.optString("created_at"),
  )

  private fun extractGhError(body: String, fallback: String): String =
    runCatching { JSONObject(body).optString("message").ifBlank { fallback } }.getOrDefault(fallback)

  private fun parseBackendData(raw: String, httpCode: Int, httpMessage: String): JSONObject {
    if (httpCode !in 200..299) {
      val msg = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
      error(msg?.takeIf { it.isNotBlank() } ?: "Backend HTTP $httpCode: $httpMessage")
    }
    val obj = JSONObject(raw)
    return obj.optJSONObject("data") ?: obj
  }

  companion object {
    private const val GITHUB_API = "https://api.github.com"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val MAX_EXTRACTED_BYTES = 250L * 1024L * 1024L

    fun extractZipArchiveSafely(zipFile: File, targetDir: File): List<File> {
      val canonicalRoot = targetDir.canonicalPath
      val extracted = mutableListOf<File>()
      var totalWritten = 0L
      ZipInputStream(FileInputStream(zipFile)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            val outFile = File(targetDir, entry.name)
            val canonicalOut = outFile.canonicalPath
            if (!canonicalOut.startsWith(canonicalRoot + File.separator)) {
              error("Unsafe ZIP entry blocked: ${entry.name}")
            }
            outFile.parentFile?.mkdirs()
            val buf = ByteArray(16 * 1024)
            FileOutputStream(outFile).use { fos ->
              while (true) {
                val read = zis.read(buf)
                if (read <= 0) break
                totalWritten += read
                if (totalWritten > MAX_EXTRACTED_BYTES) error("Extracted artifact exceeds safety limit.")
                fos.write(buf, 0, read)
              }
            }
            extracted += outFile
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
      return extracted
    }

    fun selectPrimaryArtifactFile(files: List<File>): File? =
      files.firstOrNull { it.name.endsWith(".aab", ignoreCase = true) && it.length() > 0 }
        ?: files.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.length() > 0 }
        ?: files.maxByOrNull { it.length() }

    private fun verifyZipMagic(file: File, label: String) {
      FileInputStream(file).use { fis ->
        val header = ByteArray(4)
        val n = fis.read(header)
        if (n < 4 || header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte()) {
          error("Downloaded $label '${file.name}' failed binary header validation (corrupt or non-archive payload).")
        }
      }
    }

    fun sha256OfFile(file: File): String {
      val digest = MessageDigest.getInstance("SHA-256")
      val buf = ByteArray(16 * 1024)
      FileInputStream(file).use { fis ->
        while (true) {
          val read = fis.read(buf)
          if (read <= 0) break
          digest.update(buf, 0, read)
        }
      }
      return digest.digest().joinToString("") { "%02x".format(it) }
    }
  }
}
