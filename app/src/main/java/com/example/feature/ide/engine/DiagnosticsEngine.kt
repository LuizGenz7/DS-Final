package com.example.feature.ide.engine

import android.util.Xml
import com.example.core.database.WorkspaceFileEntity
import java.io.StringReader
import org.xmlpull.v1.XmlPullParser

enum class DiagnosticSeverity {
  ERROR,
  WARNING,
  INFO,
}

data class QuickFixAction(
  val label: String,
  val replacementContent: String,
)

data class CodeDiagnostic(
  val severity: DiagnosticSeverity,
  val line: Int,
  val column: Int,
  val startOffset: Int,
  val endOffset: Int,
  val message: String,
  val code: String,
  val quickFix: QuickFixAction? = null,
)

object DiagnosticsEngine {

  private val htmlVoidTags = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "input",
    "link", "meta", "param", "source", "track", "wbr", "!doctype",
  )

  fun analyze(
    file: WorkspaceFileEntity,
    projectSymbols: List<CodeSymbol>,
  ): List<CodeDiagnostic> {
    val content = file.content
    if (content.isBlank() || content.length > 80_000) return emptyList()

    val lang = IdeLanguage.byId(file.languageId)
    val list = mutableListOf<CodeDiagnostic>()

    when (lang) {
      IdeLanguage.JSON -> {
        list += analyzeJson(content)
        if (file.name.equals("package.json", ignoreCase = true)) {
          list += analyzeNextJsPackageJson(content)
        }
      }
      IdeLanguage.XML -> list += analyzeXml(content)
      IdeLanguage.HTML -> {
        list += analyzeHtmlTags(content)
        list += analyzeBrackets(content, lang)
      }
      IdeLanguage.CSS, IdeLanguage.SCSS, IdeLanguage.LESS -> {
        list += analyzeBrackets(content, lang)
        list += analyzeCssRules(content)
      }
      IdeLanguage.SQL -> list += analyzeSql(content)
      IdeLanguage.PYTHON, IdeLanguage.YAML -> list += analyzeBrackets(content, lang)
      else -> {
        list += analyzeBrackets(content, lang)
        if (lang in setOf(IdeLanguage.JAVASCRIPT, IdeLanguage.TYPESCRIPT, IdeLanguage.JSX, IdeLanguage.TSX, IdeLanguage.KOTLIN, IdeLanguage.JAVA, IdeLanguage.DART, IdeLanguage.GO, IdeLanguage.PYTHON)) {
          list += analyzeUnusedImports(content, lang)
        }
        if (lang in setOf(IdeLanguage.JAVASCRIPT, IdeLanguage.TYPESCRIPT)) {
          list += analyzeLikelyUndefinedCalls(content, lang, projectSymbols)
        }
        if (lang in setOf(IdeLanguage.JSX, IdeLanguage.TSX)) {
          list += analyzeNextJsAppRouter(file.path, content)
        }
        if (lang == IdeLanguage.KOTLIN) {
          list += analyzeJetpackCompose(content)
        }
      }
    }

    return list.sortedWith(compareBy<CodeDiagnostic> { it.severity.ordinal }.thenBy { it.line }.thenBy { it.column })
      .take(40)
  }

  private fun analyzeBrackets(content: String, lang: IdeLanguage): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val stack = ArrayDeque<Pair<Char, Int>>()
    val pairs = mapOf('(' to ')', '[' to ']', '{' to '}')
    val reverse = mapOf(')' to '(', ']' to '[', '}' to '{')

    var inSingle = false
    var inDouble = false
    var inBacktick = false
    var inLineComment = false
    var inBlockComment = false
    var escaped = false

    var i = 0
    while (i < content.length) {
      val ch = content[i]
      val next = content.getOrNull(i + 1)

      if (inLineComment) {
        if (ch == '\n') inLineComment = false
        i++
        continue
      }
      if (inBlockComment) {
        if (ch == '*' && next == '/') {
          inBlockComment = false
          i += 2
          continue
        }
        i++
        continue
      }

      if (inSingle || inDouble || inBacktick) {
        if (escaped) {
          escaped = false
        } else if (ch == '\\') {
          escaped = true
        } else if (inSingle && ch == '\'') {
          inSingle = false
        } else if (inDouble && ch == '"') {
          inDouble = false
        } else if (inBacktick && ch == '`') {
          inBacktick = false
        } else if ((inSingle || inDouble) && ch == '\n' && lang != IdeLanguage.PYTHON && lang != IdeLanguage.SQL) {
          val (line, col) = SymbolIndexer.offsetToLineCol(content, i)
          diagnostics += CodeDiagnostic(
            severity = DiagnosticSeverity.ERROR,
            line = line,
            column = col,
            startOffset = (i - 1).coerceAtLeast(0),
            endOffset = i,
            message = "Unterminated string literal",
            code = "UNTERMINATED_STRING",
            quickFix = QuickFixAction(
              label = "Close string literal",
              replacementContent = content.substring(0, i) + (if (inDouble) "\"" else "'") + content.substring(i),
            ),
          )
          inSingle = false
          inDouble = false
        }
        i++
        continue
      }

      if (lang.commentStyle == CommentStyle.HASH && ch == '#') {
        inLineComment = true
        i++
        continue
      }
      if (lang.commentStyle == CommentStyle.SQL && ch == '-' && next == '-') {
        inLineComment = true
        i += 2
        continue
      }
      if (lang.commentStyle == CommentStyle.C_STYLE && ch == '/' && next == '/') {
        inLineComment = true
        i += 2
        continue
      }
      if (ch == '/' && next == '*') {
        inBlockComment = true
        i += 2
        continue
      }

      when (ch) {
        '\'' -> inSingle = true
        '"' -> inDouble = true
        '`' -> inBacktick = true
        '(', '[', '{' -> stack.addLast(ch to i)
        ')', ']', '}' -> {
          val expectedOpen = reverse[ch]
          if (stack.isEmpty() || stack.last().first != expectedOpen) {
            val (line, col) = SymbolIndexer.offsetToLineCol(content, i)
            diagnostics += CodeDiagnostic(
              severity = DiagnosticSeverity.ERROR,
              line = line,
              column = col,
              startOffset = i,
              endOffset = (i + 1).coerceAtMost(content.length),
              message = "Unexpected closing '$ch'",
              code = "UNMATCHED_CLOSING_BRACKET",
            )
          } else {
            stack.removeLast()
          }
        }
      }
      i++
    }

    for ((openChar, offset) in stack) {
      val (line, col) = SymbolIndexer.offsetToLineCol(content, offset)
      val closing = pairs[openChar] ?: '}'
      diagnostics += CodeDiagnostic(
        severity = DiagnosticSeverity.ERROR,
        line = line,
        column = col,
        startOffset = offset,
        endOffset = (offset + 1).coerceAtMost(content.length),
        message = "Unclosed '$openChar' — missing '$closing'",
        code = "UNCLOSED_BRACKET",
        quickFix = QuickFixAction(
          label = "Append missing '$closing'",
          replacementContent = "$content$closing",
        ),
      )
    }

    return diagnostics
  }

  private fun analyzeJson(content: String): List<CodeDiagnostic> {
    return try {
      val trimmed = content.trim()
      if (trimmed.startsWith("{")) {
        org.json.JSONObject(trimmed)
      } else if (trimmed.startsWith("[")) {
        org.json.JSONArray(trimmed)
      } else {
        throw org.json.JSONException("JSON root must be an object { } or array [ ]")
      }
      emptyList()
    } catch (e: Exception) {
      val msg = e.message ?: "Invalid JSON syntax"
      val charPos = Regex("""at character (\d+)""").find(msg)?.groupValues?.get(1)?.toIntOrNull() ?: 0
      val safeOffset = charPos.coerceIn(0, (content.length - 1).coerceAtLeast(0))
      val (line, col) = SymbolIndexer.offsetToLineCol(content, safeOffset)
      listOf(
        CodeDiagnostic(
          severity = DiagnosticSeverity.ERROR,
          line = line,
          column = col,
          startOffset = safeOffset,
          endOffset = (safeOffset + 1).coerceAtMost(content.length),
          message = msg,
          code = "JSON_SYNTAX",
        ),
      )
    }
  }

  private fun analyzeXml(content: String): List<CodeDiagnostic> {
    return try {
      val parser = Xml.newPullParser()
      parser.setInput(StringReader(content))
      while (parser.next() != XmlPullParser.END_DOCUMENT) {
        // Walk entire XML stream
      }
      emptyList()
    } catch (e: Exception) {
      val line = (e as? org.xmlpull.v1.XmlPullParserException)?.lineNumber?.coerceAtLeast(1) ?: 1
      val col = (e as? org.xmlpull.v1.XmlPullParserException)?.columnNumber?.coerceAtLeast(1) ?: 1
      listOf(
        CodeDiagnostic(
          severity = DiagnosticSeverity.ERROR,
          line = line,
          column = col,
          startOffset = 0,
          endOffset = content.indexOf('\n').let { if (it < 0) content.length else it },
          message = e.message?.substringBefore('\n') ?: "Malformed XML",
          code = "XML_SYNTAX",
        ),
      )
    }
  }

  private fun analyzeHtmlTags(content: String): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val tagRegex = Regex("""<(/?)([A-Za-z!][A-Za-z0-9-]*)([^>]*)>""")
    val stack = ArrayDeque<Pair<String, Int>>()

    for (match in tagRegex.findAll(content)) {
      val isClose = match.groupValues[1] == "/"
      val tag = match.groupValues[2].lowercase()
      val attrs = match.groupValues[3]
      if (tag.startsWith("!--") || tag in htmlVoidTags || attrs.trimEnd().endsWith("/")) continue

      if (!isClose) {
        stack.addLast(tag to match.range.first)
      } else {
        if (stack.isEmpty() || stack.last().first != tag) {
          val (line, col) = SymbolIndexer.offsetToLineCol(content, match.range.first)
          diagnostics += CodeDiagnostic(
            severity = DiagnosticSeverity.WARNING,
            line = line,
            column = col,
            startOffset = match.range.first,
            endOffset = match.range.last + 1,
            message = "Mismatched closing tag </$tag>",
            code = "HTML_MISMATCH_TAG",
          )
        } else {
          stack.removeLast()
        }
      }
    }

    for ((tag, offset) in stack) {
      val (line, col) = SymbolIndexer.offsetToLineCol(content, offset)
      diagnostics += CodeDiagnostic(
        severity = DiagnosticSeverity.WARNING,
        line = line,
        column = col,
        startOffset = offset,
        endOffset = (offset + tag.length + 2).coerceAtMost(content.length),
        message = "Unclosed <$tag> tag",
        code = "HTML_UNCLOSED_TAG",
        quickFix = QuickFixAction(
          label = "Close </$tag>",
          replacementContent = "$content\n</$tag>",
        ),
      )
    }

    return diagnostics
  }

  private fun analyzeCssRules(content: String): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val lines = content.lines()
    var offset = 0
    var depth = 0
    for (i in lines.indices) {
      val line = lines[i]
      val trimmed = line.trim()
      if (trimmed.contains('{')) depth++
      if (trimmed.contains('}')) depth = (depth - 1).coerceAtLeast(0)
      if (depth > 0 && trimmed.contains(':') && !trimmed.endsWith(';') && !trimmed.endsWith('{') && !trimmed.startsWith("/*") && !trimmed.startsWith("//") && !trimmed.startsWith("@")) {
        diagnostics += CodeDiagnostic(
          severity = DiagnosticSeverity.WARNING,
          line = i + 1,
          column = line.length.coerceAtLeast(1),
          startOffset = offset,
          endOffset = offset + line.length,
          message = "Missing trailing ';' in CSS declaration",
          code = "CSS_SEMICOLON",
          quickFix = QuickFixAction(
            label = "Add missing ';'",
            replacementContent = content.substring(0, offset + line.length) + ";" + content.substring(offset + line.length),
          ),
        )
      }
      offset += line.length + 1
    }
    return diagnostics
  }

  private fun analyzeSql(content: String): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val singleQuotes = content.count { it == '\'' }
    if (singleQuotes % 2 != 0) {
      val idx = content.lastIndexOf('\'')
      val (line, col) = SymbolIndexer.offsetToLineCol(content, idx)
      diagnostics += CodeDiagnostic(
        severity = DiagnosticSeverity.ERROR,
        line = line,
        column = col,
        startOffset = idx,
        endOffset = (idx + 1).coerceAtMost(content.length),
        message = "Unclosed SQL string literal (')",
        code = "SQL_UNCLOSED_STRING",
      )
    }
    return diagnostics
  }

  private fun analyzeUnusedImports(content: String, lang: IdeLanguage): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val lines = content.lines()
    var offset = 0
    val importRegex = when (lang) {
      IdeLanguage.PYTHON -> Regex("""^(?:from\s+\S+\s+)?import\s+([A-Za-z_][A-Za-z0-9_]*)""")
      IdeLanguage.KOTLIN, IdeLanguage.JAVA, IdeLanguage.DART -> Regex("""^import\s+(?:[\w.]+)\.([A-Za-z_][A-Za-z0-9_]*);?$""")
      else -> Regex("""^import\s+(?:\{\s*([A-Za-z_][A-Za-z0-9_]*)\s*\}|([A-Za-z_][A-Za-z0-9_]*))\s+from\s+""")
    }

    for (i in lines.indices) {
      val line = lines[i]
      val m = importRegex.find(line.trim())
      if (m != null) {
        val symbol = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }
        if (!symbol.isNullOrBlank()) {
          val restOfFile = content.removeRange(offset, (offset + line.length).coerceAtMost(content.length))
          val used = Regex("""\b${Regex.escape(symbol)}\b""").containsMatchIn(restOfFile)
          if (!used) {
            val cleaned = lines.filterIndexed { index, _ -> index != i }.joinToString("\n")
            diagnostics += CodeDiagnostic(
              severity = DiagnosticSeverity.INFO,
              line = i + 1,
              column = 1,
              startOffset = offset,
              endOffset = offset + line.length,
              message = "Unused import '$symbol'",
              code = "UNUSED_IMPORT",
              quickFix = QuickFixAction(
                label = "Remove unused import",
                replacementContent = cleaned,
              ),
            )
          }
        }
      }
      offset += line.length + 1
    }
    return diagnostics
  }

  private fun analyzeLikelyUndefinedCalls(
    content: String,
    lang: IdeLanguage,
    projectSymbols: List<CodeSymbol>,
  ): List<CodeDiagnostic> {
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val known = HashSet<String>().apply {
      addAll(lang.keywords)
      addAll(lang.builtins)
      addAll(projectSymbols.map { it.name })
      addAll(listOf("alert", "confirm", "parseInt", "parseFloat", "isNaN", "Number", "Boolean", "Error", "Date", "RegExp", "require", "module", "exports"))
    }
    Regex("""\b(?:const|let|var|function|class|interface|type)\s+([A-Za-z_][A-Za-z0-9_]*)""").findAll(content).forEach {
      known.add(it.groupValues[1])
    }

    val callRegex = Regex("""(?<![.\w])([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
    for (m in callRegex.findAll(content)) {
      val name = m.groupValues[1]
      if (name !in known) {
        val (line, col) = SymbolIndexer.offsetToLineCol(content, m.range.first)
        diagnostics += CodeDiagnostic(
          severity = DiagnosticSeverity.WARNING,
          line = line,
          column = col,
          startOffset = m.range.first,
          endOffset = m.range.first + name.length,
          message = "'$name' may not be defined or imported",
          code = "POSSIBLE_UNDEFINED",
        )
      }
    }
    return diagnostics.take(8)
  }

  private fun analyzeNextJsAppRouter(path: String, content: String): List<CodeDiagnostic> {
    val norm = path.replace('\\', '/').lowercase()
    val inAppDir = norm.startsWith("app/") || norm.contains("/app/")
    if (!inAppDir) return emptyList()
    val hasDirective = content.trimStart().startsWith("\"use client\"") ||
      content.trimStart().startsWith("'use client'")
    if (hasDirective) return emptyList()

    val hookRegex = Regex("""\b(useState|useEffect|useRef|useReducer|useRouter|usePathname|useSearchParams)\s*\(""")
    val match = hookRegex.find(content) ?: return emptyList()
    val (line, col) = SymbolIndexer.offsetToLineCol(content, match.range.first)
    return listOf(
      CodeDiagnostic(
        severity = DiagnosticSeverity.ERROR,
        line = line,
        column = col,
        startOffset = match.range.first,
        endOffset = match.range.first + match.groupValues[1].length,
        message = "Next.js App Router hook '${match.groupValues[1]}' requires \"use client\"; at the top of the file.",
        code = "NEXTJS_USE_CLIENT_REQUIRED",
        quickFix = QuickFixAction(
          label = "Add \"use client\"; directive",
          replacementContent = "\"use client\";\n\n$content",
        ),
      ),
    )
  }

  private fun analyzeJetpackCompose(content: String): List<CodeDiagnostic> {
    if (!content.contains("@Composable")) return emptyList()
    val diagnostics = mutableListOf<CodeDiagnostic>()
    val lines = content.lines()
    var offset = 0
    for (i in lines.indices) {
      val line = lines[i]
      if (line.contains("mutableStateOf(") && !line.contains("remember")) {
        val col = line.indexOf("mutableStateOf(") + 1
        val replacedLine = line.replace(Regex("""mutableStateOf\(([^)]*)\)"""), "remember { mutableStateOf($1) }")
        val updatedContent = lines.mapIndexed { idx, s -> if (idx == i) replacedLine else s }.joinToString("\n")
        diagnostics += CodeDiagnostic(
          severity = DiagnosticSeverity.WARNING,
          line = i + 1,
          column = col,
          startOffset = offset + col - 1,
          endOffset = offset + col + 14,
          message = "Creating mutableStateOf without remember resets state on every recomposition.",
          code = "COMPOSE_UNREMEMBERED_STATE",
          quickFix = QuickFixAction(
            label = "Wrap with remember { ... }",
            replacementContent = updatedContent,
          ),
        )
      }
      offset += line.length + 1
    }
    return diagnostics.take(5)
  }

  private fun analyzeNextJsPackageJson(content: String): List<CodeDiagnostic> {
    val isNext16 = Regex(""""next"\s*:\s*"[^"]*16\.""").containsMatchIn(content)
    if (!isNext16) return emptyList()
    val hasValidNodeEngine = content.contains(">=20.9") || content.contains(">=20") || content.contains(">=22")
    if (hasValidNodeEngine) return emptyList()
    val lineIdx = content.lines().indexOfFirst { it.contains("\"next\"") }.coerceAtLeast(0)
    val fixed = runCatching {
      val json = org.json.JSONObject(content)
      val engines = json.optJSONObject("engines") ?: org.json.JSONObject()
      engines.put("node", ">=20.9.0")
      json.put("engines", engines)
      json.toString(2) + "\n"
    }.getOrNull()
    return listOf(
      CodeDiagnostic(
        severity = DiagnosticSeverity.INFO,
        line = lineIdx + 1,
        column = 1,
        startOffset = 0,
        endOffset = 1,
        message = "Next.js 16 requires Node.js >= 20.9.0. Declare \"engines\": { \"node\": \">=20.9.0\" }.",
        code = "NEXTJS16_NODE_ENGINE",
        quickFix = fixed?.let { QuickFixAction("Set engines.node >=20.9.0", it) },
      ),
    )
  }
}
