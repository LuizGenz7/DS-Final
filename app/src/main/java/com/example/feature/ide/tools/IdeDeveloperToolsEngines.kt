package com.example.feature.ide.tools

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.core.database.IdeApiRequestEntity
import com.example.core.database.IdeCodeSnippetEntity
import com.example.core.database.IdeSshProfileEntity
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceRunLogEntity
import com.example.core.security.CloudCredentialsVault
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ApiExecutionResult(
  val ok: Boolean,
  val statusCode: Int,
  val statusMessage: String,
  val latencyMs: Long,
  val responseSizeBytes: Int,
  val responseHeaders: Map<String, String> = emptyMap(),
  val responseBody: String = "",
  val errorMessage: String? = null,
)

object IdeApiTestingEngine {

  private val envPlaceholderRegex = Regex("""\{\{\s*([A-Za-z_][A-Za-z0-9_]*)\s*\}\}""")

  fun interpolateEnv(input: String, envVars: Map<String, String>): String {
    if (input.isEmpty() || envVars.isEmpty()) return input
    return envPlaceholderRegex.replace(input) { match ->
      val key = match.groupValues[1]
      envVars[key] ?: match.value
    }
  }

  fun parseHeadersJson(rawJson: String): Map<String, String> {
    if (rawJson.isBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(rawJson)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          put(k, obj.optString(k))
        }
      }
    }.getOrDefault(emptyMap())
  }

  fun encodeHeadersMap(headers: Map<String, String>): String {
    val obj = JSONObject()
    headers.forEach { (k, v) ->
      if (k.isNotBlank()) obj.put(k.trim(), v)
    }
    return obj.toString()
  }

  fun prettyFormatBody(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.startsWith("{")) {
      runCatching { return JSONObject(trimmed).toString(2) }
    }
    if (trimmed.startsWith("[")) {
      runCatching { return JSONArray(trimmed).toString(2) }
    }
    return raw
  }

  suspend fun executeRequest(
    httpClient: OkHttpClient,
    vault: CloudCredentialsVault,
    requestEntity: IdeApiRequestEntity,
    envVars: Map<String, String>,
  ): ApiExecutionResult = withContext(Dispatchers.IO) {
    val secretValue = vault.getProviderSecret("api_req_${requestEntity.id}")?.trim().orEmpty()
    val secretRedactions = buildList {
      if (secretValue.length >= 6) add(secretValue)
      envVars.values.filter { it.length >= 8 }.forEach { add(it) }
    }

    val resolvedUrl = interpolateEnv(requestEntity.url.trim(), envVars)
    if (!resolvedUrl.startsWith("http://", ignoreCase = true) && !resolvedUrl.startsWith("https://", ignoreCase = true)) {
      return@withContext ApiExecutionResult(
        ok = false,
        statusCode = 0,
        statusMessage = "Invalid URL",
        latencyMs = 0L,
        responseSizeBytes = 0,
        errorMessage = "URL must start with http:// or https://",
      )
    }

    val method = requestEntity.method.uppercase(Locale.US).ifBlank { "GET" }
    val headerMap = parseHeadersJson(requestEntity.headersJson)
    val builder = Request.Builder().url(resolvedUrl)

    var explicitContentType: String? = null
    headerMap.forEach { (k, v) ->
      val cleanKey = k.trim()
      val cleanVal = interpolateEnv(v, envVars)
      if (cleanKey.equals("Content-Type", ignoreCase = true)) {
        explicitContentType = cleanVal
      }
      if (cleanKey.isNotBlank()) {
        builder.header(cleanKey, cleanVal)
      }
    }

    when (requestEntity.authType.lowercase(Locale.US)) {
      "bearer" -> if (secretValue.isNotBlank()) builder.header("Authorization", "Bearer $secretValue")
      "api_key" -> if (secretValue.isNotBlank()) builder.header("X-API-Key", secretValue)
      "basic" -> if (secretValue.isNotBlank()) {
        val headerVal = if (secretValue.startsWith("Basic ", true)) secretValue else "Basic $secretValue"
        builder.header("Authorization", headerVal)
      }
    }

    val resolvedBody = interpolateEnv(requestEntity.body, envVars)
    val mediaType = (explicitContentType ?: "application/json; charset=utf-8").toMediaTypeOrNull()
    val reqBody = when (method) {
      "GET", "HEAD" -> null
      else -> resolvedBody.toRequestBody(mediaType)
    }
    builder.method(method, reqBody)

    val startNs = System.nanoTime()
    runCatching {
      httpClient.newCall(builder.build()).execute().use { resp ->
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val rawBody = resp.body?.string().orEmpty()
        val pretty = prettyFormatBody(rawBody)
        val redactedBody = vault.redactSecrets(pretty, secretRedactions)
        val headersOut = buildMap {
          for (i in 0 until resp.headers.size) {
            val hName = resp.headers.name(i)
            val hVal = vault.redactSecrets(resp.headers.value(i), secretRedactions)
            put(hName, hVal)
          }
        }
        ApiExecutionResult(
          ok = resp.isSuccessful,
          statusCode = resp.code,
          statusMessage = resp.message,
          latencyMs = elapsedMs,
          responseSizeBytes = rawBody.toByteArray(Charsets.UTF_8).size,
          responseHeaders = headersOut,
          responseBody = redactedBody.take(40_000),
        )
      }
    }.getOrElse { err ->
      val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
      ApiExecutionResult(
        ok = false,
        statusCode = 0,
        statusMessage = "Request Failed",
        latencyMs = elapsedMs,
        responseSizeBytes = 0,
        errorMessage = vault.redactSecrets(err.localizedMessage ?: "Network request failed", secretRedactions),
      )
    }
  }
}

data class SqliteColumnInfo(
  val name: String,
  val type: String,
  val notNull: Boolean,
  val isPrimaryKey: Boolean,
)

data class SqliteQueryResult(
  val columns: List<String>,
  val rows: List<List<String>>,
  val truncated: Boolean = false,
)

object IdeSqliteExplorerEngine {

  fun discoverDatabases(context: Context): List<File> {
    val candidates = linkedSetOf<File>()
    val dirs = listOfNotNull(
      context.getDatabasePath("devsphere.db").parentFile,
      context.filesDir,
      context.cacheDir,
    )
    dirs.forEach { dir ->
      if (dir.exists() && dir.isDirectory) {
        dir.walkTopDown().maxDepth(3).forEach { f ->
          if (f.isFile) {
            val lower = f.name.lowercase(Locale.US)
            if ((lower.endsWith(".db") || lower.endsWith(".sqlite") || lower.endsWith(".sqlite3")) &&
              !lower.endsWith("-wal") && !lower.endsWith("-shm") && !lower.endsWith("-journal")
            ) {
              candidates += f
            }
          }
        }
      }
    }
    return candidates.sortedBy { it.name.lowercase(Locale.US) }
  }

  fun listTables(dbFile: File): Result<List<String>> = runCatching {
    require(dbFile.exists() && dbFile.isFile) { "Database file does not exist: ${dbFile.name}" }
    SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
      db.rawQuery(
        "SELECT name FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY name",
        null,
      ).use { cursor ->
        buildList {
          while (cursor.moveToNext()) {
            add(cursor.getString(0))
          }
        }
      }
    }
  }

  fun describeTable(dbFile: File, tableName: String): Result<List<SqliteColumnInfo>> = runCatching {
    val safeTable = tableName.replace("\"", "\"\"")
    SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
      db.rawQuery("PRAGMA table_info(\"$safeTable\")", null).use { cursor ->
        val nameIdx = cursor.getColumnIndex("name")
        val typeIdx = cursor.getColumnIndex("type")
        val nnIdx = cursor.getColumnIndex("notnull")
        val pkIdx = cursor.getColumnIndex("pk")
        buildList {
          while (cursor.moveToNext()) {
            add(
              SqliteColumnInfo(
                name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "",
                type = if (typeIdx >= 0) cursor.getString(typeIdx).orEmpty() else "",
                notNull = nnIdx >= 0 && cursor.getInt(nnIdx) != 0,
                isPrimaryKey = pkIdx >= 0 && cursor.getInt(pkIdx) > 0,
              ),
            )
          }
        }
      }
    }
  }

  fun executeReadQuery(dbFile: File, rawSql: String, maxRows: Int = 120): Result<SqliteQueryResult> = runCatching {
    val sql = rawSql.trim().trimEnd(';')
    require(sql.isNotBlank()) { "Enter a SQL query first." }
    val firstToken = sql.split(Regex("\\s+")).firstOrNull()?.uppercase(Locale.US).orEmpty()
    require(firstToken in setOf("SELECT", "PRAGMA", "EXPLAIN", "WITH")) {
      "Explorer runs read-only SELECT / PRAGMA / WITH / EXPLAIN queries to protect database integrity."
    }
    SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
      db.rawQuery(sql, null).use { cursor ->
        val cols = cursor.columnNames.toList()
        val rows = ArrayList<List<String>>()
        var truncated = false
        while (cursor.moveToNext()) {
          if (rows.size >= maxRows) {
            truncated = true
            break
          }
          val row = ArrayList<String>(cols.size)
          for (i in cols.indices) {
            val cell = runCatching {
              when (cursor.getType(i)) {
                android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                android.database.Cursor.FIELD_TYPE_BLOB -> "<BLOB ${cursor.getBlob(i)?.size ?: 0}B>"
                else -> cursor.getString(i).orEmpty()
              }
            }.getOrDefault("<unreadable>")
            row += cell
          }
          rows += row
        }
        SqliteQueryResult(columns = cols, rows = rows, truncated = truncated)
      }
    }
  }
}

object IdeCodeSnippetsCatalog {
  val builtInSnippets: List<IdeCodeSnippetEntity> = listOf(
    IdeCodeSnippetEntity(
      id = "builtin_compose_screen",
      accountId = "builtin",
      title = "Compose Screen + StateFlow",
      languageId = "kotlin",
      category = "Jetpack Compose",
      description = "Material 3 responsive LazyColumn screen collecting StateFlow with lifecycle",
      isBuiltIn = true,
      code = """@Composable
fun FeatureScreen(
  viewModel: FeatureViewModel,
  onBack: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  LazyColumn(
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxSize(),
  ) {
    items(state.items, key = { it.id }) { item ->
      ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Text(text = item.title, modifier = Modifier.padding(16.dp))
      }
    }
  }
}""",
    ),
    IdeCodeSnippetEntity(
      id = "builtin_flutter_widget",
      accountId = "builtin",
      title = "Flutter StatefulWidget + Async Refresh",
      languageId = "dart",
      category = "Flutter",
      description = "Material 3 Flutter StatefulWidget with async state handling",
      isBuiltIn = true,
      code = """class WorkspacePanel extends StatefulWidget {
  const WorkspacePanel({super.key});

  @override
  State<WorkspacePanel> createState() => _WorkspacePanelState();
}

class _WorkspacePanelState extends State<WorkspacePanel> {
  bool _loading = false;

  Future<void> _refresh() async {
    setState(() => _loading = true);
    try {
      // Perform async work here
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Workspace')),
      body: Center(
        child: _loading
            ? const CircularProgressIndicator()
            : FilledButton(onPressed: _refresh, child: const Text('Refresh')),
      ),
    );
  }
}""",
    ),
    IdeCodeSnippetEntity(
      id = "builtin_react_hook",
      accountId = "builtin",
      title = "React Typed Fetch Hook",
      languageId = "tsx",
      category = "React / Next.js",
      description = "Abort-safe TypeScript React hook with loading and error state",
      isBuiltIn = true,
      code = """import { useEffect, useState } from 'react';

export function useApiData<T>(url: string) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    fetch(url, { signal: controller.signal })
      .then((res) => {
        if (!res.ok) throw new Error('HTTP ' + res.status);
        return res.json() as Promise<T>;
      })
      .then((json) => { setData(json); setError(null); })
      .catch((err) => { if (err.name !== 'AbortError') setError(String(err)); })
      .finally(() => setLoading(false));
    return () => controller.abort();
  }, [url]);

  return { data, error, loading };
}""",
    ),
    IdeCodeSnippetEntity(
      id = "builtin_nextjs_api",
      accountId = "builtin",
      title = "Next.js App Router GET/POST Route",
      languageId = "typescript",
      category = "React / Next.js",
      description = "NextResponse JSON handler for src/app/api/*/route.ts",
      isBuiltIn = true,
      code = """import { NextRequest, NextResponse } from 'next/server';

export async function GET() {
  return NextResponse.json({ ok: true, timestamp: new Date().toISOString() });
}

export async function POST(req: NextRequest) {
  const body = await req.json();
  return NextResponse.json({ received: body }, { status: 201 });
}""",
    ),
    IdeCodeSnippetEntity(
      id = "builtin_sql_analytics",
      accountId = "builtin",
      title = "SQL Aggregate & Index Template",
      languageId = "sql",
      category = "Database",
      description = "Indexed summary query with COALESCE and ORDER BY",
      isBuiltIn = true,
      code = """SELECT
  project_id,
  COUNT(*) AS total_runs,
  SUM(CASE WHEN exit_code = 0 THEN 1 ELSE 0 END) AS passed_runs,
  ROUND(AVG(duration_ms), 2) AS avg_duration_ms
FROM workspace_run_logs
GROUP BY project_id
ORDER BY total_runs DESC;""",
    ),
    IdeCodeSnippetEntity(
      id = "builtin_dockerfile_node",
      accountId = "builtin",
      title = "Multi-Stage Node.js Dockerfile",
      languageId = "dockerfile",
      category = "DevOps",
      description = "Production Alpine build stage + minimal runtime container",
      isBuiltIn = true,
      code = """FROM node:20-alpine AS builder
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM node:20-alpine AS runner
WORKDIR /app
ENV NODE_ENV=production
COPY --from=builder /app ./
EXPOSE 3000
CMD ["npm", "start"]""",
    ),
  )
}

data class ParsedTestSummary(
  val framework: String,
  val passed: Int,
  val failed: Int,
  val skipped: Int,
  val rawHeadline: String,
  val failingLines: List<String>,
)

data class FileComplexityMetric(
  val path: String,
  val languageId: String,
  val totalLines: Int,
  val codeLines: Int,
  val commentLines: Int,
  val branchPoints: Int,
  val maxNestingDepth: Int,
  val sizeBytes: Int,
  val complexityRating: String,
)

enum class LogSeverityFilter(val label: String) {
  ALL("All"),
  INFO("Info"),
  WARN("Warn"),
  ERROR("Error"),
}

data class SshTcpProbeResult(
  val reachable: Boolean,
  val latencyMs: Long,
  val banner: String?,
  val message: String,
)

object IdeTestAndProfilerEngine {

  private val branchKeywordsRegex = Regex("""\b(if|else\s+if|when|switch|for|while|catch|case)\b|&&|\|\||\?:""")

  fun parseTestOutput(stdout: String, stderr: String, exitCode: Int): ParsedTestSummary {
    val combined = (stdout + "\n" + stderr).trim()
    val failing = combined.lines()
      .filter { line ->
        line.contains("FAIL", ignoreCase = true) ||
          line.contains("ERROR", ignoreCase = true) ||
          line.contains("AssertionError", ignoreCase = true) ||
          line.trimStart().startsWith("✕")
      }
      .take(15)

    // Jest / Vitest: Tests: 2 failed, 14 passed, 16 total
    val jestLine = Regex("""Tests:\s*(.*)""").find(combined)?.groupValues?.getOrNull(1)
    if (jestLine != null) {
      val failed = Regex("""(\d+)\s+failed""").find(jestLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
      val passed = Regex("""(\d+)\s+passed""").find(jestLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
      val skipped = Regex("""(\d+)\s+skipped""").find(jestLine)?.groupValues?.get(1)?.toIntOrNull() ?: 0
      return ParsedTestSummary("Jest / Vitest", passed, failed, skipped, "Tests: $jestLine", failing)
    }

    // Pytest: 5 passed, 1 failed, 1 skipped
    val pytestMatch = Regex("""(\d+)\s+passed(?:,\s*(\d+)\s+failed)?(?:,\s*(\d+)\s+skipped)?""").find(combined)
    if (pytestMatch != null) {
      val passed = pytestMatch.groupValues[1].toIntOrNull() ?: 0
      val failed = pytestMatch.groupValues[2].toIntOrNull() ?: 0
      val skipped = pytestMatch.groupValues[3].toIntOrNull() ?: 0
      return ParsedTestSummary("Pytest / Runner", passed, failed, skipped, pytestMatch.value, failing)
    }

    // Flutter test: +12 -2: Some tests failed. OR All tests passed!
    val flutterPlus = Regex("""\+(\d+)(?:\s+-(\d+))?""").findAll(combined).lastOrNull()
    if (combined.contains("All tests passed!", ignoreCase = true) || flutterPlus != null) {
      val passed = flutterPlus?.groupValues?.get(1)?.toIntOrNull() ?: if (exitCode == 0) 1 else 0
      val failed = flutterPlus?.groupValues?.get(2)?.toIntOrNull() ?: if (exitCode == 0) 0 else 1
      return ParsedTestSummary("Flutter Test", passed, failed, 0, "+$passed -$failed", failing)
    }

    // Gradle / JUnit summary or generic
    val headline = combined.lines().lastOrNull { it.isNotBlank() } ?: "Exit code $exitCode"
    return ParsedTestSummary(
      framework = "Command Runner",
      passed = if (exitCode == 0) 1 else 0,
      failed = if (exitCode == 0) 0 else 1,
      skipped = 0,
      rawHeadline = headline.take(120),
      failingLines = failing,
    )
  }

  fun profileWorkspace(files: List<WorkspaceFileEntity>): List<FileComplexityMetric> =
    files.filter { !it.isDirectory }.map { file ->
      val lines = file.content.lines()
      var commentLines = 0
      var codeLines = 0
      var branchPoints = 0
      var depth = 0
      var maxDepth = 0
      var inBlockComment = false

      for (raw in lines) {
        val t = raw.trim()
        if (t.isEmpty()) continue
        if (inBlockComment) {
          commentLines++
          if (t.contains("*/")) inBlockComment = false
          continue
        }
        if (t.startsWith("/*")) {
          commentLines++
          if (!t.contains("*/")) inBlockComment = true
          continue
        }
        if (t.startsWith("//") || t.startsWith("#") || t.startsWith("--")) {
          commentLines++
          continue
        }
        codeLines++
        branchPoints += branchKeywordsRegex.findAll(t).count()
        for (ch in t) {
          if (ch == '{') {
            depth++
            if (depth > maxDepth) maxDepth = depth
          } else if (ch == '}') {
            depth = (depth - 1).coerceAtLeast(0)
          }
        }
      }

      val rating = when {
        branchPoints >= 25 || maxDepth >= 7 || codeLines >= 350 -> "High Complexity"
        branchPoints >= 10 || maxDepth >= 4 || codeLines >= 150 -> "Moderate"
        else -> "Clean"
      }

      FileComplexityMetric(
        path = file.path,
        languageId = file.languageId,
        totalLines = lines.size,
        codeLines = codeLines,
        commentLines = commentLines,
        branchPoints = branchPoints,
        maxNestingDepth = maxDepth,
        sizeBytes = file.content.toByteArray(Charsets.UTF_8).size,
        complexityRating = rating,
      )
    }.sortedByDescending { it.branchPoints * 10 + it.codeLines }

  fun suggestDefaultTestCommand(files: List<WorkspaceFileEntity>, detectedFramework: String?): String {
    val paths = files.map { it.path.lowercase(Locale.US) }
    val fw = detectedFramework.orEmpty()
    return when {
      fw.contains("Flutter", true) || paths.any { it == "pubspec.yaml" } -> "flutter test"
      paths.any { it == "package.json" } -> "npm test"
      paths.any { it.endsWith(".gradle.kts") || it.endsWith(".gradle") } -> "gradle :app:testDebugUnitTest"
      paths.any { it.endsWith(".py") } -> "pytest"
      paths.any { it == "cargo.toml" } -> "cargo test"
      paths.any { it == "go.mod" } -> "go test ./..."
      else -> "npm test"
    }
  }
}

object IdeStructuredLogHelper {
  fun classify(log: WorkspaceRunLogEntity): LogSeverityFilter = when {
    log.exitCode != 0 || log.stderr.isNotBlank() -> LogSeverityFilter.ERROR
    log.stdout.contains("warn", ignoreCase = true) || log.stdout.contains("deprecated", ignoreCase = true) -> LogSeverityFilter.WARN
    else -> LogSeverityFilter.INFO
  }

  fun filter(
    logs: List<WorkspaceRunLogEntity>,
    severity: LogSeverityFilter,
    query: String,
    vault: CloudCredentialsVault,
  ): List<WorkspaceRunLogEntity> {
    val q = query.trim()
    return logs.filter { log ->
      val sevOk = severity == LogSeverityFilter.ALL || classify(log) == severity
      val qOk = q.isBlank() ||
        log.command.contains(q, ignoreCase = true) ||
        log.stdout.contains(q, ignoreCase = true) ||
        log.stderr.contains(q, ignoreCase = true)
      sevOk && qOk
    }.map { log ->
      log.copy(
        command = vault.redactSecrets(log.command),
        stdout = vault.redactSecrets(log.stdout),
        stderr = vault.redactSecrets(log.stderr),
      )
    }
  }
}

object IdeSshDeploymentEngine {

  suspend fun probeTcpPort(host: String, port: Int, timeoutMs: Int = 3500): SshTcpProbeResult =
    withContext(Dispatchers.IO) {
      val cleanHost = host.trim()
      if (cleanHost.isBlank() || port !in 1..65535) {
        return@withContext SshTcpProbeResult(false, 0L, null, "Enter a valid hostname/IP and port (1-65535).")
      }
      val startNs = System.nanoTime()
      runCatching {
        Socket().use { socket ->
          socket.soTimeout = 1800
          socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
          val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
          val banner = runCatching {
            socket.getInputStream().bufferedReader().readLine()?.trim()?.takeIf { it.isNotBlank() }
          }.getOrNull()
          SshTcpProbeResult(
            reachable = true,
            latencyMs = elapsed,
            banner = banner,
            message = if (banner != null) "TCP $cleanHost:$port reachable (${elapsed}ms) · $banner"
            else "TCP $cleanHost:$port reachable (${elapsed}ms)",
          )
        }
      }.getOrElse { err ->
        val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        SshTcpProbeResult(
          reachable = false,
          latencyMs = elapsed,
          banner = null,
          message = "Unreachable ($cleanHost:$port): ${err.localizedMessage ?: "Connection refused/timed out"}",
        )
      }
    }

  fun buildSandboxDeployCommand(profile: IdeSshProfileEntity): String {
    val cleanUser = profile.username.trim().ifBlank { "deploy" }
    val cleanHost = profile.host.trim()
    val cleanPath = profile.remoteDeployPath.trim().ifBlank { "/var/www/app" }
    val portFlag = if (profile.port != 22) "-p ${profile.port} " else ""
    return "rsync -avz --exclude='.git' --exclude='.env*' -e \"ssh $portFlag-o StrictHostKeyChecking=accept-new\" ./ $cleanUser@$cleanHost:$cleanPath"
  }
}
