package com.example.feature.ide.execution

import com.example.core.database.WorkspaceFileEntity
import com.example.feature.ide.engine.IdeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

class RemoteCodeExecutor(private val httpClient: OkHttpClient) {

  private val defaultCompilers: Map<IdeLanguage, String> = mapOf(
    IdeLanguage.PYTHON to "cpython-head",
    IdeLanguage.C to "gcc-head",
    IdeLanguage.CPP to "gcc-head",
    IdeLanguage.JAVA to "openjdk-head",
    IdeLanguage.CSHARP to "dotnetcore-head",
    IdeLanguage.GO to "go-head",
    IdeLanguage.RUST to "rust-head",
    IdeLanguage.RUBY to "ruby-head",
    IdeLanguage.PHP to "php-head",
    IdeLanguage.BASH to "bash",
    IdeLanguage.SWIFT to "swift-head",
    IdeLanguage.KOTLIN to "kotlin-head",
    IdeLanguage.SCALA to "scala-head",
    IdeLanguage.PERL to "perl-head",
    IdeLanguage.LUA to "lua-5.4.6",
    IdeLanguage.R_LANG to "r-head",
    IdeLanguage.HASKELL to "ghc-head",
    IdeLanguage.ELIXIR to "elixir-head",
  )

  private val wandboxLangKeys: Map<IdeLanguage, String> = mapOf(
    IdeLanguage.PYTHON to "Python",
    IdeLanguage.C to "C",
    IdeLanguage.CPP to "C++",
    IdeLanguage.JAVA to "Java",
    IdeLanguage.CSHARP to "C#",
    IdeLanguage.GO to "Go",
    IdeLanguage.RUST to "Rust",
    IdeLanguage.RUBY to "Ruby",
    IdeLanguage.PHP to "PHP",
    IdeLanguage.BASH to "Bash script",
    IdeLanguage.SWIFT to "Swift",
    IdeLanguage.KOTLIN to "Kotlin",
    IdeLanguage.SCALA to "Scala",
    IdeLanguage.PERL to "Perl",
    IdeLanguage.LUA to "Lua",
    IdeLanguage.R_LANG to "R",
    IdeLanguage.HASKELL to "Haskell",
    IdeLanguage.ELIXIR to "Elixir",
  )

  @Volatile
  private var discoveredCompilers: Map<String, String>? = null

  fun supportsOnlineExecution(language: IdeLanguage): Boolean =
    language in defaultCompilers

  suspend fun execute(
    file: WorkspaceFileEntity,
    stdin: String = "",
  ): ExecutionResult = withContext(Dispatchers.IO) {
    val lang = IdeLanguage.byId(file.languageId)
    val initialCompiler = defaultCompilers[lang]
      ?: return@withContext ExecutionResult(
        stdout = "",
        stderr = "Remote compiler is not configured for ${lang.displayName}. Local syntax checking and AI code review remain available.",
        exitCode = 1,
        durationMs = 0L,
        executionMode = "UNAVAILABLE",
        commandLabel = "${lang.id} ${file.path}",
      )

    val startedAt = System.currentTimeMillis()
    val firstAttempt = runCompileCall(initialCompiler, file.content, stdin, file.path, startedAt)

    // If hardcoded compiler tag is stale on Wandbox, refresh from /api/list.json and retry once.
    if (firstAttempt.exitCode != 0 && firstAttempt.stderr.contains("400")) {
      val fallback = resolveCompilerFromWandbox(lang)
      if (fallback != null && fallback != initialCompiler) {
        return@withContext runCompileCall(fallback, file.content, stdin, file.path, startedAt)
      }
    }
    firstAttempt
  }

  private fun runCompileCall(
    compiler: String,
    code: String,
    stdin: String,
    filePath: String,
    startedAt: Long,
  ): ExecutionResult {
    val payload = JSONObject().apply {
      put("compiler", compiler)
      put("code", code)
      if (stdin.isNotEmpty()) put("stdin", stdin)
      put("save", false)
    }

    val request = Request.Builder()
      .url("https://wandbox.org/api/compile.json")
      .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    return try {
      httpClient.newCall(request).execute().use { response ->
        val rawBody = response.body?.string().orEmpty()
        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        if (!response.isSuccessful) {
          return ExecutionResult(
            stdout = "",
            stderr = "Remote execution HTTP ${response.code}: ${rawBody.take(300).ifBlank { response.message }}",
            exitCode = 1,
            durationMs = elapsed,
            executionMode = "ONLINE_RUNNER",
            commandLabel = "$compiler $filePath",
          )
        }

        val json = JSONObject(rawBody)
        val compilerOut = json.optString("compiler_output")
        val compilerErr = json.optString("compiler_error")
        val progOut = json.optString("program_output")
        val progErr = json.optString("program_error")
        val statusStr = json.optString("status", "0")
        val exitCode = statusStr.toIntOrNull() ?: if (compilerErr.isNotBlank() || progErr.isNotBlank()) 1 else 0

        val stdoutCombined = listOf(compilerOut, progOut).filter { it.isNotBlank() }.joinToString("\n")
        val stderrCombined = listOf(compilerErr, progErr).filter { it.isNotBlank() }.joinToString("\n")

        ExecutionResult(
          stdout = stdoutCombined,
          stderr = stderrCombined,
          exitCode = exitCode,
          durationMs = elapsed,
          executionMode = "ONLINE_RUNNER",
          commandLabel = "$compiler $filePath",
        )
      }
    } catch (e: Exception) {
      val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
      ExecutionResult(
        stdout = "",
        stderr = "Online runner unavailable (${e.localizedMessage ?: "network error"}). Check internet connectivity or use Web/JS/SQL offline runners.",
        exitCode = 1,
        durationMs = elapsed,
        executionMode = "ONLINE_RUNNER",
        commandLabel = "$compiler $filePath",
      )
    }
  }

  private fun resolveCompilerFromWandbox(language: IdeLanguage): String? {
    val targetName = wandboxLangKeys[language] ?: return null
    val cached = discoveredCompilers
    if (cached != null) return cached[targetName]

    return runCatching {
      val req = Request.Builder().url("https://wandbox.org/api/list.json").get().build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val arr = org.json.JSONArray(resp.body?.string().orEmpty())
        val map = mutableMapOf<String, String>()
        for (i in 0 until arr.length()) {
          val item = arr.optJSONObject(i) ?: continue
          val langName = item.optString("language")
          val compName = item.optString("name")
          if (langName.isNotBlank() && compName.isNotBlank() && !map.containsKey(langName)) {
            map[langName] = compName
          }
        }
        discoveredCompilers = map
        map[targetName]
      }
    }.getOrNull()
  }
}
