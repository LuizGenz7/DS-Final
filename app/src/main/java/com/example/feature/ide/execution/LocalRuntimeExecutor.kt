package com.example.feature.ide.execution

import android.annotation.SuppressLint
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Handler
import android.os.Looper
import android.util.Xml
import android.webkit.JavascriptInterface
import android.webkit.WebView
import com.example.core.database.WorkspaceFileEntity
import com.example.feature.ide.engine.IdeLanguage
import java.io.StringReader
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

data class ExecutionResult(
  val stdout: String,
  val stderr: String,
  val exitCode: Int,
  val durationMs: Long,
  val executionMode: String,
  val commandLabel: String,
)

class LocalRuntimeExecutor(private val context: Context) {

  suspend fun execute(
    file: WorkspaceFileEntity,
    allFiles: List<WorkspaceFileEntity>,
  ): ExecutionResult {
    val lang = IdeLanguage.byId(file.languageId)
    return when (lang) {
      IdeLanguage.JAVASCRIPT, IdeLanguage.TYPESCRIPT -> executeJavaScript(file, lang == IdeLanguage.TYPESCRIPT)
      IdeLanguage.SQL -> executeSql(file)
      IdeLanguage.JSON -> validateJson(file)
      IdeLanguage.XML -> validateXml(file)
      IdeLanguage.CSV -> previewCsv(file)
      else -> ExecutionResult(
        stdout = "",
        stderr = "${lang.displayName} does not execute locally on-device.",
        exitCode = 1,
        durationMs = 0L,
        executionMode = "UNSUPPORTED_LOCAL",
        commandLabel = "local ${file.path}",
      )
    }
  }

  @SuppressLint("SetJavaScriptEnabled")
  private suspend fun executeJavaScript(
    file: WorkspaceFileEntity,
    stripTypeScript: Boolean,
  ): ExecutionResult {
    val startedAt = System.currentTimeMillis()
    val jsSource = if (stripTypeScript) stripBasicTypeScriptTypes(file.content) else file.content

    val result = withTimeoutOrNull(8_000L) {
      withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<ExecutionResult> { cont ->
          val webView = WebView(context.applicationContext)
          webView.settings.javaScriptEnabled = true
          webView.settings.allowFileAccess = false
          webView.settings.allowContentAccess = false

          val outLines = mutableListOf<String>()
          val errLines = mutableListOf<String>()
          var finished = false

          fun finish(exitCode: Int) {
            if (finished) return
            finished = true
            val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            webView.destroy()
            if (cont.isActive) {
              cont.resume(
                ExecutionResult(
                  stdout = outLines.joinToString("\n"),
                  stderr = errLines.joinToString("\n"),
                  exitCode = exitCode,
                  durationMs = duration,
                  executionMode = "ON_DEVICE_JS",
                  commandLabel = "node-webview ${file.path}",
                ),
              )
            }
          }

          val bridge = object {
            @JavascriptInterface
            fun log(level: String, text: String) {
              if (level == "error") errLines += text else outLines += text
            }

            @JavascriptInterface
            fun done(exitCode: Int) {
              Handler(Looper.getMainLooper()).post { finish(exitCode) }
            }
          }

          webView.addJavascriptInterface(bridge, "__DSRuntime")
          cont.invokeOnCancellation {
            Handler(Looper.getMainLooper()).post {
              runCatching { webView.destroy() }
            }
          }

          val escaped = JSONObject.quote(jsSource)
          val wrapperHtml = """
            <!doctype html><html><head><meta charset="utf-8"></head><body>
            <script>
              (function() {
                const fmt = (args) => Array.from(args).map(a => {
                  if (typeof a === 'object' && a !== null) {
                    try { return JSON.stringify(a, null, 2); } catch (_) { return String(a); }
                  }
                  return String(a);
                }).join(' ');
                console.log = (...a) => __DSRuntime.log('log', fmt(a));
                console.info = (...a) => __DSRuntime.log('info', fmt(a));
                console.warn = (...a) => __DSRuntime.log('warn', '[warn] ' + fmt(a));
                console.error = (...a) => __DSRuntime.log('error', fmt(a));
                try {
                  const fn = new Function($escaped);
                  const ret = fn();
                  if (ret !== undefined) {
                    __DSRuntime.log('log', '=> ' + fmt([ret]));
                  }
                  __DSRuntime.done(0);
                } catch (err) {
                  __DSRuntime.log('error', (err && err.stack) ? err.stack : String(err));
                  __DSRuntime.done(1);
                }
              })();
            </script></body></html>
          """.trimIndent()

          webView.loadDataWithBaseURL("https://devsphere.local/", wrapperHtml, "text/html", "utf-8", null)
        }
      }
    }

    return result ?: ExecutionResult(
      stdout = "",
      stderr = "JavaScript execution timed out after 8000ms.",
      exitCode = 124,
      durationMs = 8000L,
      executionMode = "ON_DEVICE_JS",
      commandLabel = "node-webview ${file.path}",
    )
  }

  private suspend fun executeSql(file: WorkspaceFileEntity): ExecutionResult = withContext(Dispatchers.IO) {
    val startedAt = System.currentTimeMillis()
    val stdout = StringBuilder()
    val stderr = StringBuilder()
    var exitCode = 0

    val db = SQLiteDatabase.create(null)
    try {
      val statements = splitSqlStatements(file.content)
      if (statements.isEmpty()) {
        stderr.append("No SQL statements found in ${file.path}.")
        exitCode = 1
      } else {
        for (stmt in statements) {
          val trimmed = stmt.trim()
          if (trimmed.isEmpty()) continue
          val head = trimmed.split(Regex("""\s+""")).firstOrNull()?.uppercase(Locale.ROOT).orEmpty()
          if (head in setOf("SELECT", "PRAGMA", "WITH", "EXPLAIN")) {
            db.rawQuery(trimmed, null).use { cursor ->
              val cols = cursor.columnNames
              if (cols.isNotEmpty()) {
                val rows = mutableListOf<List<String>>()
                while (cursor.moveToNext()) {
                  rows += (0 until cols.size).map { colIdx ->
                    if (cursor.isNull(colIdx)) "NULL" else cursor.getString(colIdx).orEmpty()
                  }
                }
                stdout.appendLine(formatAsciiTable(cols.toList(), rows))
                stdout.appendLine("(${rows.size} row${if (rows.size == 1) "" else "s"})")
              }
            }
          } else {
            db.execSQL(trimmed)
            stdout.appendLine("OK: ${trimmed.lines().first().take(72)}")
          }
        }
      }
    } catch (e: Exception) {
      stderr.appendLine(e.message ?: "SQLite execution failed")
      exitCode = 1
    } finally {
      runCatching { db.close() }
    }

    ExecutionResult(
      stdout = stdout.toString().trimEnd(),
      stderr = stderr.toString().trimEnd(),
      exitCode = exitCode,
      durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
      executionMode = "ON_DEVICE_SQLITE",
      commandLabel = "sqlite3 :memory: < ${file.path}",
    )
  }

  private fun validateJson(file: WorkspaceFileEntity): ExecutionResult {
    val startedAt = System.currentTimeMillis()
    return try {
      val trimmed = file.content.trim()
      val formatted = if (trimmed.startsWith("{")) {
        JSONObject(trimmed).toString(2)
      } else {
        JSONArray(trimmed).toString(2)
      }
      ExecutionResult(
        stdout = "Valid JSON (${formatted.lines().size} formatted lines)\n$formatted",
        stderr = "",
        exitCode = 0,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        executionMode = "STRUCTURED_PREVIEW",
        commandLabel = "json-validate ${file.path}",
      )
    } catch (e: Exception) {
      ExecutionResult(
        stdout = "",
        stderr = e.message ?: "Invalid JSON",
        exitCode = 1,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        executionMode = "STRUCTURED_PREVIEW",
        commandLabel = "json-validate ${file.path}",
      )
    }
  }

  private fun validateXml(file: WorkspaceFileEntity): ExecutionResult {
    val startedAt = System.currentTimeMillis()
    return try {
      val parser = Xml.newPullParser()
      parser.setInput(StringReader(file.content))
      var tagCount = 0
      var event = parser.eventType
      while (event != XmlPullParser.END_DOCUMENT) {
        if (event == XmlPullParser.START_TAG) tagCount++
        event = parser.next()
      }
      ExecutionResult(
        stdout = "Valid XML ($tagCount elements parsed)",
        stderr = "",
        exitCode = 0,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        executionMode = "STRUCTURED_PREVIEW",
        commandLabel = "xml-lint ${file.path}",
      )
    } catch (e: Exception) {
      ExecutionResult(
        stdout = "",
        stderr = e.message ?: "Malformed XML",
        exitCode = 1,
        durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
        executionMode = "STRUCTURED_PREVIEW",
        commandLabel = "xml-lint ${file.path}",
      )
    }
  }

  private fun previewCsv(file: WorkspaceFileEntity): ExecutionResult {
    val startedAt = System.currentTimeMillis()
    val lines = file.content.lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) {
      return ExecutionResult("", "CSV file is empty.", 1, 1L, "STRUCTURED_PREVIEW", "csv-preview ${file.path}")
    }
    val delim = if (file.name.endsWith(".tsv", ignoreCase = true)) '\t' else ','
    val parsed = lines.map { row -> row.split(delim).map { it.trim().trim('"') } }
    val headers = parsed.first()
    val rows = parsed.drop(1).map { row ->
      (0 until headers.size).map { idx -> row.getOrElse(idx) { "" } }
    }
    return ExecutionResult(
      stdout = formatAsciiTable(headers, rows) + "\n(${rows.size} rows)",
      stderr = "",
      exitCode = 0,
      durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L),
      executionMode = "STRUCTURED_PREVIEW",
      commandLabel = "csv-preview ${file.path}",
    )
  }

  private fun formatAsciiTable(headers: List<String>, rows: List<List<String>>): String {
    val widths = headers.indices.map { col ->
      val maxRow = rows.maxOfOrNull { it.getOrElse(col) { "" }.length } ?: 0
      maxOf(headers[col].length, maxRow).coerceAtMost(28)
    }
    fun formatRow(cells: List<String>): String =
      cells.indices.joinToString(" | ") { idx ->
        val raw = cells.getOrElse(idx) { "" }.take(28)
        raw.padEnd(widths[idx])
      }
    val separator = widths.joinToString("-+-") { "-".repeat(it) }
    return buildString {
      appendLine(formatRow(headers))
      appendLine(separator)
      rows.forEach { appendLine(formatRow(it)) }
    }.trimEnd()
  }

  private fun splitSqlStatements(sql: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inSingle = false
    var inDouble = false
    var inLineComment = false
    var i = 0
    while (i < sql.length) {
      val ch = sql[i]
      val next = sql.getOrNull(i + 1)
      if (inLineComment) {
        if (ch == '\n') inLineComment = false
        i++
        continue
      }
      if (!inSingle && !inDouble && ch == '-' && next == '-') {
        inLineComment = true
        i += 2
        continue
      }
      if (ch == '\'' && !inDouble) inSingle = !inSingle
      else if (ch == '"' && !inSingle) inDouble = !inDouble
      if (ch == ';' && !inSingle && !inDouble) {
        val s = current.toString().trim()
        if (s.isNotEmpty()) result += s
        current.clear()
      } else {
        current.append(ch)
      }
      i++
    }
    val tail = current.toString().trim()
    if (tail.isNotEmpty()) result += tail
    return result
  }

  companion object {
    fun stripBasicTypeScriptTypes(tsCode: String): String {
      var code = tsCode
      // Remove interface and type blocks
      code = code.replace(Regex("""(?m)^\s*(?:export\s+)?interface\s+\w+[^{]*\{[^}]*\}"""), "")
      code = code.replace(Regex("""(?m)^\s*(?:export\s+)?type\s+\w+\s*=[^;]+;"""), "")
      // Strip parameter & variable type annotations like `(tasks: Task[])` or `const x: string = 'a'`
      code = code.replace(Regex("""(\b[A-Za-z_][A-Za-z0-9_]*)\s*:\s*[A-Za-z_][A-Za-z0-9_<>\[\]]*(?:\s*[|&]\s*[A-Za-z_][A-Za-z0-9_<>\[\]]*)*(?=\s*[,)=])"""), "$1")
      code = code.replace(Regex("""\)\s*:\s*[A-Za-z_][A-Za-z0-9_<>\[\]|&\s]*\s*\{"""), ") {")
      // Strip `as Type` casts
      code = code.replace(Regex("""\s+as\s+[A-Za-z_][A-Za-z0-9_<>\[\]]*"""), "")
      return code
    }
  }
}
