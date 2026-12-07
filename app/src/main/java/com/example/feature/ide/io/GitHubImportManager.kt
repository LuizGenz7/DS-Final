package com.example.feature.ide.io

import com.example.core.network.NetworkConfig
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class ParsedGitHubRepo(
  val owner: String,
  val repo: String,
  val branch: String?,
)

class GitHubImportManager(
  private val httpClient: OkHttpClient,
  private val authedBackendHttpClient: OkHttpClient? = null,
  private val backendBaseUrl: String = NetworkConfig.baseUrl,
) {

  suspend fun importRepo(
    repoInput: String,
    branchOverride: String?,
    projectId: String,
    accountId: String,
    pat: String = "",
    useBackendProxy: Boolean = false,
  ): Result<ZipImportSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val parsed = parseGitHubInput(repoInput)
        ?: error("Enter a GitHub repository like 'owner/repo' or 'https://github.com/owner/repo'.")

      val fullName = "${parsed.owner}/${parsed.repo}"
      var resolvedBranch = branchOverride?.trim()?.ifBlank { null } ?: parsed.branch
      var resolvedName = parsed.repo

      if (useBackendProxy && authedBackendHttpClient != null) {
        val refQuery = resolvedBranch?.let { "?ref=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val proxyReq = Request.Builder()
          .url("${backendBaseUrl.trimEnd('/')}/integrations/github/repos/$fullName/archive$refQuery")
          .get()
          .build()
        return@runCatching authedBackendHttpClient.newCall(proxyReq).execute().use { resp ->
          if (!resp.isSuccessful) {
            error("Failed to clone GitHub repo via OAuth HTTP ${resp.code}: ${resp.message}")
          }
          val bodyStream = resp.body?.byteStream() ?: error("Empty archive stream from GitHub proxy.")
          ZipProjectManager.importZipStream(
            stream = bodyStream,
            rawProjectName = resolvedName,
            projectId = projectId,
            accountId = accountId,
          ).getOrThrow()
        }
      }

      val metaBuilder = Request.Builder()
        .url("https://api.github.com/repos/$fullName")
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "DevSphere-Android-IDE")
      if (pat.isNotBlank()) metaBuilder.header("Authorization", "Bearer ${pat.trim()}")

      if (resolvedBranch == null) {
        httpClient.newCall(metaBuilder.build()).execute().use { resp ->
          if (resp.isSuccessful) {
            val json = JSONObject(resp.body?.string().orEmpty())
            resolvedBranch = json.optString("default_branch").ifBlank { null }
            resolvedName = json.optString("name").ifBlank { parsed.repo }
          } else if (resp.code == 404) {
            error("GitHub repository '$fullName' was not found or is private. Connect GitHub under Settings -> Integrations for private repositories.")
          }
        }
      }

      val targetBranch = resolvedBranch ?: "main"
      val zipUrl = if (pat.isNotBlank()) {
        "https://api.github.com/repos/$fullName/zipball/${URLEncoder.encode(targetBranch, "UTF-8")}"
      } else {
        "https://codeload.github.com/$fullName/zip/refs/heads/$targetBranch"
      }
      val zipReqBuilder = Request.Builder()
        .url(zipUrl)
        .header("User-Agent", "DevSphere-Android-IDE")
        .get()
      if (pat.isNotBlank()) zipReqBuilder.header("Authorization", "Bearer ${pat.trim()}")

      httpClient.newCall(zipReqBuilder.build()).execute().use { resp ->
        if (!resp.isSuccessful) {
          error("Failed to download repository archive HTTP ${resp.code} (branch '$targetBranch').")
        }
        val bodyStream = resp.body?.byteStream() ?: error("Empty archive stream from GitHub.")
        ZipProjectManager.importZipStream(
          stream = bodyStream,
          rawProjectName = resolvedName,
          projectId = projectId,
          accountId = accountId,
        ).getOrThrow()
      }
    }
  }

  companion object {
    fun parseGitHubInput(raw: String): ParsedGitHubRepo? {
      val trimmed = raw.trim().removeSuffix("/")
      if (trimmed.isBlank()) return null

      val normalized = trimmed
        .removePrefix("https://github.com/")
        .removePrefix("http://github.com/")
        .removePrefix("github.com/")
        .removeSuffix(".git")

      val parts = normalized.split('/').filter { it.isNotBlank() }
      if (parts.size < 2) return null
      val owner = parts[0]
      val repo = parts[1].removeSuffix(".git")
      if (!owner.matches(Regex("[A-Za-z0-9._-]+")) || !repo.matches(Regex("[A-Za-z0-9._-]+"))) {
        return null
      }
      val branch = if (parts.size >= 4 && parts[2] == "tree") {
        parts.drop(3).joinToString("/")
      } else {
        null
      }
      return ParsedGitHubRepo(owner = owner, repo = repo, branch = branch)
    }
  }
}
