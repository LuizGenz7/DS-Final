package com.example.feature.ide.cloud

import com.example.core.database.WorkspaceFileEntity
import com.example.core.network.NetworkConfig
import com.example.feature.ide.io.ZipImportSummary
import com.example.feature.ide.io.ZipProjectManager
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class GitCommitSummary(
  val sha: String,
  val message: String,
  val authorName: String,
  val dateIso: String,
  val htmlUrl: String = "",
)

data class GitCompareFileDiff(
  val filename: String,
  val status: String,
  val additions: Int,
  val deletions: Int,
  val patch: String,
)

data class GitCompareResult(
  val status: String,
  val aheadBy: Int,
  val behindBy: Int,
  val totalCommits: Int,
  val files: List<GitCompareFileDiff> = emptyList(),
)

data class GitPullRequestItem(
  val number: Int,
  val title: String,
  val state: String,
  val authorLogin: String,
  val headBranch: String,
  val baseBranch: String,
  val htmlUrl: String = "",
  val draft: Boolean = false,
  val updatedAt: String = "",
)

data class GitPullRequestFile(
  val filename: String,
  val status: String,
  val additions: Int,
  val deletions: Int,
  val patch: String,
)

/**
 * Full Git & GitHub repository workflow client (create repo, branches, commit & push, pull,
 * history, compare diffs, and PR review/approval).
 * Supports both Backend OAuth Proxy (/integrations/github/...) and Direct PAT fallback.
 */
class GitHubGitClient(
  baseHttpClient: OkHttpClient,
  authedBackendHttpClient: OkHttpClient? = null,
  private val backendBaseUrl: String = NetworkConfig.baseUrl,
) {

  private val githubHttp: OkHttpClient = baseHttpClient.newBuilder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private val backendHttp: OkHttpClient = (authedBackendHttpClient ?: baseHttpClient).newBuilder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private fun ghRequest(path: String, pat: String): Request.Builder =
    Request.Builder()
      .url("$GITHUB_API/${path.trimStart('/')}")
      .header("Accept", "application/vnd.github+json")
      .header("X-GitHub-Api-Version", "2022-11-28")
      .header("User-Agent", "DevSphere-Android-IDE")
      .apply {
        if (pat.isNotBlank()) header("Authorization", "Bearer ${pat.trim()}")
      }

  private fun proxyUrl(path: String): String =
    "${backendBaseUrl.trimEnd('/')}/integrations/github/${path.trimStart('/')}"

  suspend fun createRepository(
    name: String,
    description: String,
    isPrivate: Boolean,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<GitHubRepoItem> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanName = name.trim()
      require(cleanName.isNotBlank()) { "Repository name is required." }
      if (useBackendProxy) {
        val payload = JSONObject().apply {
          put("name", cleanName)
          put("description", description.trim())
          put("private", isPrivate)
          put("autoInit", true)
        }
        val req = Request.Builder()
          .url(proxyUrl("repos"))
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          parseRepoJson(data.optJSONObject("repo") ?: data)
        }
      }

      if (pat.isBlank()) error("Connect GitHub in Settings -> Integrations first.")
      val payload = JSONObject().apply {
        put("name", cleanName)
        put("description", description.trim())
        put("private", isPrivate)
        put("auto_init", true)
      }
      githubHttp.newCall(
        ghRequest("user/repos", pat)
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Create repo HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        parseRepoJson(JSONObject(raw))
      }
    }
  }

  suspend fun createBranch(
    repoFullName: String,
    newBranch: String,
    fromBranch: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanNew = newBranch.trim().removePrefix("refs/heads/")
      val cleanBase = fromBranch.trim().removePrefix("refs/heads/").ifBlank { "main" }
      require(cleanNew.isNotBlank() && !cleanNew.contains(" ")) { "Enter a valid branch name without spaces." }

      if (useBackendProxy) {
        val payload = JSONObject().apply {
          put("branch", cleanNew)
          put("fromBranch", cleanBase)
        }
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/branches"))
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          data.optString("branch").ifBlank { cleanNew }
        }
      }

      if (pat.isBlank()) error("Connect GitHub first.")
      val baseSha = githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/ref/heads/${encodeSeg(cleanBase)}", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Base branch '$cleanBase' HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        JSONObject(raw).getJSONObject("object").getString("sha")
      }
      val createPayload = JSONObject().apply {
        put("ref", "refs/heads/$cleanNew")
        put("sha", baseSha)
      }
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/refs", pat)
          .post(createPayload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Create branch HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        cleanNew
      }
    }
  }

  suspend fun renameBranch(
    repoFullName: String,
    oldBranch: String,
    newBranch: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanOld = oldBranch.trim()
      val cleanNew = newBranch.trim()
      require(cleanOld.isNotBlank() && cleanNew.isNotBlank() && !cleanNew.contains(" ")) {
        "Provide valid branch names without spaces."
      }
      if (useBackendProxy) {
        val payload = JSONObject().apply {
          put("oldBranch", cleanOld)
          put("newBranch", cleanNew)
        }
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/branches/rename"))
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          data.optString("branch").ifBlank { cleanNew }
        }
      }

      if (pat.isBlank()) error("Connect GitHub first.")
      val payload = JSONObject().put("new_name", cleanNew)
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/branches/${encodeSeg(cleanOld)}/rename", pat)
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Rename branch HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        JSONObject(raw).optString("name").ifBlank { cleanNew }
      }
    }
  }

  suspend fun listCommits(
    repoFullName: String,
    branch: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<List<GitCommitSummary>> = withContext(Dispatchers.IO) {
    runCatching {
      val encBranch = URLEncoder.encode(branch.ifBlank { "main" }, "UTF-8")
      if (useBackendProxy) {
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/commits?sha=$encBranch"))
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("commits") ?: JSONArray()
          (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseCommitJson) }
        }
      }

      githubHttp.newCall(
        ghRequest("repos/$repoFullName/commits?sha=$encBranch&per_page=25", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Commits HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseCommitJson) }
      }
    }
  }

  suspend fun compareBranchesOrCommits(
    repoFullName: String,
    baseRef: String,
    headRef: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<GitCompareResult> = withContext(Dispatchers.IO) {
    runCatching {
      require(baseRef.isNotBlank() && headRef.isNotBlank()) { "Select both base and compare refs." }
      if (useBackendProxy) {
        val qBase = URLEncoder.encode(baseRef.trim(), "UTF-8")
        val qHead = URLEncoder.encode(headRef.trim(), "UTF-8")
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/compare?base=$qBase&head=$qHead"))
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          parseCompareJson(data)
        }
      }

      githubHttp.newCall(
        ghRequest("repos/$repoFullName/compare/${encodeSeg(baseRef.trim())}...${encodeSeg(headRef.trim())}", pat)
          .get()
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Compare HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        parseCompareJson(JSONObject(raw))
      }
    }
  }

  /**
   * Commits workspace source files to the target GitHub branch and pushes the ref.
   * Deliberately excludes `.env` files so user secrets are never pushed to remote repos.
   */
  suspend fun commitAndPushWorkspace(
    repoFullName: String,
    branch: String,
    message: String,
    files: List<WorkspaceFileEntity>,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<GitCommitSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanMsg = message.trim()
      require(cleanMsg.isNotBlank()) { "Enter a commit message." }
      val targetBranch = branch.trim().ifBlank { "main" }
      val pushableFiles = files.filter {
        !it.isDirectory &&
          !it.name.equals(".env", ignoreCase = true) &&
          !it.path.startsWith(".env.", ignoreCase = true) &&
          !it.path.startsWith(".git/")
      }.take(200)
      require(pushableFiles.isNotEmpty()) { "No commitable source files found in workspace." }

      if (useBackendProxy) {
        val filesJson = JSONArray().apply {
          pushableFiles.forEach { file ->
            put(
              JSONObject().apply {
                put("path", file.path)
                put("content", file.content)
              },
            )
          }
        }
        val payload = JSONObject().apply {
          put("branch", targetBranch)
          put("message", cleanMsg)
          put("files", filesJson)
        }
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/commit"))
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          parseCommitJson(data.optJSONObject("commit") ?: data)
        }
      }

      if (pat.isBlank()) error("Connect GitHub first.")

      // 1. Resolve current branch tip SHA; initialize empty repository if needed.
      var parentCommitSha: String? = null
      var baseTreeSha: String? = null
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/ref/heads/${encodeSeg(targetBranch)}", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (resp.isSuccessful) {
          parentCommitSha = JSONObject(raw).getJSONObject("object").getString("sha")
        } else if (resp.code == 409 || resp.code == 404) {
          // Initialize empty repository via Contents API with first file
          val seedFile = pushableFiles.first()
          val encoded = android.util.Base64.encodeToString(
            seedFile.content.toByteArray(Charsets.UTF_8),
            android.util.Base64.NO_WRAP,
          )
          val initPayload = JSONObject().apply {
            put("message", cleanMsg)
            put("content", encoded)
            put("branch", targetBranch)
          }
          githubHttp.newCall(
            ghRequest("repos/$repoFullName/contents/${seedFile.path}", pat)
              .put(initPayload.toString().toRequestBody(JSON_MEDIA))
              .build(),
          ).execute().use { initResp ->
            val initRaw = initResp.body?.string().orEmpty()
            if (!initResp.isSuccessful) {
              error("Init push HTTP ${initResp.code}: ${extractGhError(initRaw, initResp.message)}")
            }
            parentCommitSha = JSONObject(initRaw).optJSONObject("commit")?.optString("sha")
          }
        } else {
          error("Branch ref HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        }
      }

      val resolvedParent = parentCommitSha ?: error("Unable to resolve branch '$targetBranch' commit SHA.")
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/commits/$resolvedParent", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Read commit HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        baseTreeSha = JSONObject(raw).getJSONObject("tree").getString("sha")
      }

      // 2. Build Git tree in a single request
      val treeEntries = JSONArray().apply {
        pushableFiles.forEach { f ->
          put(
            JSONObject().apply {
              put("path", f.path)
              put("mode", "100644")
              put("type", "blob")
              put("content", f.content)
            },
          )
        }
      }
      val treePayload = JSONObject().apply {
        if (!baseTreeSha.isNullOrBlank()) put("base_tree", baseTreeSha)
        put("tree", treeEntries)
      }
      val newTreeSha = githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/trees", pat)
          .post(treePayload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Create tree HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        JSONObject(raw).getString("sha")
      }

      // 3. Create commit object
      val commitPayload = JSONObject().apply {
        put("message", cleanMsg)
        put("tree", newTreeSha)
        put("parents", JSONArray().put(resolvedParent))
      }
      val createdCommitJson = githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/commits", pat)
          .post(commitPayload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Create commit HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        JSONObject(raw)
      }
      val newCommitSha = createdCommitJson.getString("sha")

      // 4. Push branch ref
      val refPayload = JSONObject().apply {
        put("sha", newCommitSha)
        put("force", false)
      }
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/git/refs/heads/${encodeSeg(targetBranch)}", pat)
          .patch(refPayload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Push ref HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
      }

      GitCommitSummary(
        sha = newCommitSha,
        message = cleanMsg,
        authorName = createdCommitJson.optJSONObject("author")?.optString("name").orEmpty().ifBlank { "DevSphere" },
        dateIso = createdCommitJson.optJSONObject("author")?.optString("date").orEmpty(),
        htmlUrl = createdCommitJson.optString("html_url"),
      )
    }
  }

  suspend fun pullRepoArchive(
    repoFullName: String,
    branch: String,
    projectId: String,
    accountId: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<ZipImportSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val encRef = URLEncoder.encode(branch.ifBlank { "main" }, "UTF-8")
      val req = if (useBackendProxy) {
        Request.Builder()
          .url(proxyUrl("repos/$repoFullName/archive?ref=$encRef"))
          .get()
          .build()
      } else {
        ghRequest("repos/$repoFullName/zipball/${encodeSeg(branch.ifBlank { "main" })}", pat).get().build()
      }
      val client = if (useBackendProxy) backendHttp else githubHttp
      val repoName = repoFullName.substringAfterLast('/')
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          error("Pull archive HTTP ${resp.code}: ${resp.message}")
        }
        val stream = resp.body?.byteStream() ?: error("Empty archive stream from GitHub.")
        ZipProjectManager.importZipStream(
          stream = stream,
          rawProjectName = repoName,
          projectId = projectId,
          accountId = accountId,
        ).getOrThrow()
      }
    }
  }

  suspend fun listPullRequests(
    repoFullName: String,
    state: String = "open",
    pat: String,
    useBackendProxy: Boolean,
  ): Result<List<GitPullRequestItem>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanState = state.ifBlank { "open" }
      if (useBackendProxy) {
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/pulls?state=$cleanState"))
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("pullRequests") ?: data.optJSONArray("pulls") ?: JSONArray()
          (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parsePullRequestJson) }
        }
      }

      githubHttp.newCall(
        ghRequest("repos/$repoFullName/pulls?state=$cleanState&per_page=25", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("Pull requests HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parsePullRequestJson) }
      }
    }
  }

  suspend fun getPullRequestFiles(
    repoFullName: String,
    prNumber: Int,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<List<GitPullRequestFile>> = withContext(Dispatchers.IO) {
    runCatching {
      if (useBackendProxy) {
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/pulls/$prNumber/files"))
          .get()
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          val data = parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          val arr = data.optJSONArray("files") ?: JSONArray()
          (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parsePrFileJson) }
        }
      }

      githubHttp.newCall(
        ghRequest("repos/$repoFullName/pulls/$prNumber/files?per_page=50", pat).get().build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("PR files HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parsePrFileJson) }
      }
    }
  }

  suspend fun reviewPullRequest(
    repoFullName: String,
    prNumber: Int,
    event: String, // APPROVE | COMMENT | REQUEST_CHANGES
    body: String,
    pat: String,
    useBackendProxy: Boolean,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanEvent = event.uppercase().takeIf { it in setOf("APPROVE", "COMMENT", "REQUEST_CHANGES") }
        ?: "COMMENT"
      val payload = JSONObject().apply {
        put("event", cleanEvent)
        if (body.isNotBlank()) put("body", body.trim())
      }
      if (useBackendProxy) {
        val req = Request.Builder()
          .url(proxyUrl("repos/$repoFullName/pulls/$prNumber/reviews"))
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build()
        return@runCatching backendHttp.newCall(req).execute().use { resp ->
          parseBackendData(resp.body?.string().orEmpty(), resp.code, resp.message)
          Unit
        }
      }

      if (pat.isBlank()) error("Connect GitHub first.")
      githubHttp.newCall(
        ghRequest("repos/$repoFullName/pulls/$prNumber/reviews", pat)
          .post(payload.toString().toRequestBody(JSON_MEDIA))
          .build(),
      ).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) error("PR review HTTP ${resp.code}: ${extractGhError(raw, resp.message)}")
      }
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

  private fun parseCommitJson(json: JSONObject): GitCommitSummary {
    val commitObj = json.optJSONObject("commit")
    val authorObj = commitObj?.optJSONObject("author") ?: json.optJSONObject("author")
    return GitCommitSummary(
      sha = json.optString("sha"),
      message = commitObj?.optString("message") ?: json.optString("message"),
      authorName = authorObj?.optString("name")
        ?: authorObj?.optString("login")
        ?: json.optString("authorName").ifBlank { "Developer" },
      dateIso = authorObj?.optString("date") ?: json.optString("dateIso"),
      htmlUrl = json.optString("html_url").ifBlank { json.optString("htmlUrl") },
    )
  }

  private fun parseCompareJson(json: JSONObject): GitCompareResult {
    val arr = json.optJSONArray("files") ?: JSONArray()
    val files = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::parseCompareFileJson) }
    val commitsCount = json.optInt("total_commits", json.optJSONArray("commits")?.length() ?: 0)
    return GitCompareResult(
      status = json.optString("status", "compared"),
      aheadBy = json.optInt("ahead_by", json.optInt("aheadBy", 0)),
      behindBy = json.optInt("behind_by", json.optInt("behindBy", 0)),
      totalCommits = commitsCount,
      files = files,
    )
  }

  private fun parseCompareFileJson(json: JSONObject): GitCompareFileDiff = GitCompareFileDiff(
    filename = json.optString("filename"),
    status = json.optString("status", "modified"),
    additions = json.optInt("additions", 0),
    deletions = json.optInt("deletions", 0),
    patch = json.optString("patch"),
  )

  private fun parsePullRequestJson(json: JSONObject): GitPullRequestItem {
    val head = json.optJSONObject("head")
    val base = json.optJSONObject("base")
    val user = json.optJSONObject("user")
    return GitPullRequestItem(
      number = json.optInt("number"),
      title = json.optString("title"),
      state = json.optString("state", "open"),
      authorLogin = user?.optString("login") ?: json.optString("authorLogin"),
      headBranch = head?.optString("ref") ?: json.optString("headBranch"),
      baseBranch = base?.optString("ref") ?: json.optString("baseBranch"),
      htmlUrl = json.optString("html_url").ifBlank { json.optString("htmlUrl") },
      draft = json.optBoolean("draft", false),
      updatedAt = json.optString("updated_at").ifBlank { json.optString("updatedAt") },
    )
  }

  private fun parsePrFileJson(json: JSONObject): GitPullRequestFile = GitPullRequestFile(
    filename = json.optString("filename"),
    status = json.optString("status", "modified"),
    additions = json.optInt("additions", 0),
    deletions = json.optInt("deletions", 0),
    patch = json.optString("patch"),
  )

  private fun encodeSeg(value: String): String =
    value.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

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
  }
}
