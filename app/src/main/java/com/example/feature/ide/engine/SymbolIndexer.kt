package com.example.feature.ide.engine

import com.example.core.database.WorkspaceFileEntity

enum class SymbolKind(val shortLabel: String) {
  FUNCTION("fn"),
  CLASS("cls"),
  INTERFACE("int"),
  VARIABLE("var"),
  COMPONENT("cmp"),
  TABLE("tbl"),
  TAG("tag"),
}

data class CodeSymbol(
  val name: String,
  val kind: SymbolKind,
  val fileId: String,
  val filePath: String,
  val line: Int,
  val column: Int,
  val offset: Int,
  val signature: String,
  val parameters: List<String> = emptyList(),
  val docComment: String? = null,
)

data class SymbolReference(
  val fileId: String,
  val filePath: String,
  val line: Int,
  val column: Int,
  val offset: Int,
  val linePreview: String,
)

data class SignatureHelp(
  val symbol: CodeSymbol,
  val activeParameterIndex: Int,
)

object SymbolIndexer {

  private val fnPatterns = listOf(
    Regex("""^\s*(?:export\s+(?:default\s+)?)?(?:async\s+)?function\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)"""),
    Regex("""^\s*(?:export\s+)?(?:const|let|var)\s+([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(?:async\s*)?\(([^)]*)\)\s*=>"""),
    Regex("""^\s*(?:public|private|protected|internal|override|suspend|inline|static|final|\s)*fun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)"""),
    Regex("""^\s*(?:async\s+)?def\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)"""),
    Regex("""^\s*func\s+(?:\([^)]*\)\s*)?([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)"""),
    Regex("""^\s*(?:pub\s+)?(?:async\s+)?fn\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)"""),
    Regex("""^\s*(?:public|private|protected|static|async|override|\s)*[A-Za-z0-9_<>\[\]?]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)\s*(?:\{|=>)"""),
  )

  private val classPatterns = listOf(
    Regex("""^\s*(?:export\s+(?:default\s+)?)?(?:data\s+|sealed\s+|abstract\s+|open\s+|public\s+|private\s+|internal\s+|pub\s+)?(?:class|struct|enum|object|record)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
    Regex("""^\s*(?:export\s+)?(?:interface|protocol|trait|type)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
  )

  private val varPattern = Regex(
    """^\s*(?:export\s+)?(?:const|let|var|val)\s+([A-Za-z_][A-Za-z0-9_]*)\b""",
  )

  private val sqlTablePattern = Regex(
    """CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?[`"'\[]?([A-Za-z_][A-Za-z0-9_]*)[`"'\]]?""",
    RegexOption.IGNORE_CASE,
  )

  fun indexProject(files: List<WorkspaceFileEntity>): List<CodeSymbol> {
    val result = mutableListOf<CodeSymbol>()
    for (file in files) {
      if (file.isDirectory) continue
      result += indexFile(file)
    }
    return result
  }

  fun indexFile(file: WorkspaceFileEntity): List<CodeSymbol> {
    val symbols = mutableListOf<CodeSymbol>()
    val lines = file.content.lines()
    var runningOffset = 0
    var pendingDoc: String? = null

    val lang = IdeLanguage.byId(file.languageId)
    if (lang == IdeLanguage.SQL) {
      for (match in sqlTablePattern.findAll(file.content)) {
        val name = match.groupValues[1]
        val offset = match.range.first
        val (line, col) = offsetToLineCol(file.content, offset)
        symbols += CodeSymbol(
          name = name,
          kind = SymbolKind.TABLE,
          fileId = file.id,
          filePath = file.path,
          line = line,
          column = col,
          offset = offset,
          signature = "TABLE $name",
        )
      }
    }

    for (i in lines.indices) {
      val lineText = lines[i]
      val trimmed = lineText.trim()

      if (trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("/*") || trimmed.startsWith("*")) {
        val cleaned = trimmed.removePrefix("//").removePrefix("#").removePrefix("/**").removePrefix("/*").removePrefix("*").removeSuffix("*/").trim()
        if (cleaned.isNotEmpty()) {
          pendingDoc = if (pendingDoc == null) cleaned else "$pendingDoc\n$cleaned"
        }
        runningOffset += lineText.length + 1
        continue
      }

      var matchedLine = false
      for (pattern in fnPatterns) {
        val m = pattern.find(lineText)
        if (m != null) {
          val name = m.groupValues[1]
          if (name !in setOf("if", "for", "while", "switch", "catch", "when", "return")) {
            val rawParams = m.groupValues.getOrNull(2).orEmpty()
            val params = rawParams.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val prevNonBlank = (i - 1 downTo (i - 3).coerceAtLeast(0))
              .firstOrNull { lines[it].trim().isNotEmpty() }
              ?.let { lines[it].trim() }
              .orEmpty()
            val isComposable = lang == IdeLanguage.KOTLIN &&
              (prevNonBlank.startsWith("@Composable") || lineText.contains("@Composable"))
            val isReactComp = name.firstOrNull()?.isUpperCase() == true &&
              (lang == IdeLanguage.JSX || lang == IdeLanguage.TSX)
            val kind = if (isComposable || isReactComp) SymbolKind.COMPONENT else SymbolKind.FUNCTION
            symbols += CodeSymbol(
              name = name,
              kind = kind,
              fileId = file.id,
              filePath = file.path,
              line = i + 1,
              column = m.range.first + 1,
              offset = runningOffset + m.range.first,
              signature = trimmed.take(90),
              parameters = params,
              docComment = pendingDoc,
            )
            matchedLine = true
            break
          }
        }
      }

      if (!matchedLine) {
        for ((idx, pattern) in classPatterns.withIndex()) {
          val m = pattern.find(lineText)
          if (m != null) {
            val name = m.groupValues[1]
            val isFlutterWidget = lang == IdeLanguage.DART &&
              (trimmed.contains("StatelessWidget") || trimmed.contains("StatefulWidget"))
            val kind = when {
              idx == 1 -> SymbolKind.INTERFACE
              isFlutterWidget -> SymbolKind.COMPONENT
              else -> SymbolKind.CLASS
            }
            symbols += CodeSymbol(
              name = name,
              kind = kind,
              fileId = file.id,
              filePath = file.path,
              line = i + 1,
              column = m.range.first + 1,
              offset = runningOffset + m.range.first,
              signature = trimmed.take(90),
              docComment = pendingDoc,
            )
            matchedLine = true
            break
          }
        }
      }

      if (!matchedLine) {
        val vm = varPattern.find(lineText)
        if (vm != null) {
          val name = vm.groupValues[1]
          symbols += CodeSymbol(
            name = name,
            kind = SymbolKind.VARIABLE,
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            column = vm.range.first + 1,
            offset = runningOffset + vm.range.first,
            signature = trimmed.take(90),
            docComment = pendingDoc,
          )
        }
      }

      if (trimmed.isNotEmpty()) pendingDoc = null
      runningOffset += lineText.length + 1
    }

    return symbols
  }

  fun wordAtOffset(text: String, offset: Int): String? {
    if (text.isEmpty()) return null
    val pos = offset.coerceIn(0, text.length)
    var start = pos
    while (start > 0 && isIdentifierChar(text[start - 1])) start--
    var end = pos
    while (end < text.length && isIdentifierChar(text[end])) end++
    return if (end > start) text.substring(start, end) else null
  }

  fun findDefinition(
    word: String,
    activeFileId: String?,
    projectSymbols: List<CodeSymbol>,
  ): CodeSymbol? {
    if (word.isBlank()) return null
    return projectSymbols.firstOrNull { it.name == word && it.fileId == activeFileId }
      ?: projectSymbols.firstOrNull { it.name == word }
      ?: projectSymbols.firstOrNull { it.name.equals(word, ignoreCase = true) }
  }

  fun findReferences(
    files: List<WorkspaceFileEntity>,
    symbolName: String,
  ): List<SymbolReference> {
    if (symbolName.isBlank()) return emptyList()
    val regex = Regex("""\b${Regex.escape(symbolName)}\b""")
    val refs = mutableListOf<SymbolReference>()
    for (file in files) {
      if (file.isDirectory) continue
      val lines = file.content.lines()
      var offsetBase = 0
      for (i in lines.indices) {
        val line = lines[i]
        for (m in regex.findAll(line)) {
          refs += SymbolReference(
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            column = m.range.first + 1,
            offset = offsetBase + m.range.first,
            linePreview = line.trim().take(100),
          )
        }
        offsetBase += line.length + 1
      }
    }
    return refs
  }

  fun findSignatureHelp(
    text: String,
    cursor: Int,
    symbols: List<CodeSymbol>,
  ): SignatureHelp? {
    val safeCursor = cursor.coerceIn(0, text.length)
    var depth = 0
    var commaCount = 0
    var i = safeCursor - 1
    while (i >= 0) {
      val ch = text[i]
      when (ch) {
        ')' -> depth++
        '(' -> {
          if (depth == 0) {
            val fnName = wordAtOffset(text, i)
            if (!fnName.isNullOrBlank()) {
              val match = symbols.firstOrNull { it.name == fnName && it.parameters.isNotEmpty() }
                ?: symbols.firstOrNull { it.name == fnName }
              if (match != null) {
                return SignatureHelp(symbol = match, activeParameterIndex = commaCount)
              }
            }
            return null
          }
          depth--
        }
        ',' -> if (depth == 0) commaCount++
        ';', '\n' -> if (depth == 0) return null
      }
      i--
    }
    return null
  }

  fun renameSymbolInFiles(
    files: List<WorkspaceFileEntity>,
    oldName: String,
    newName: String,
  ): List<Pair<WorkspaceFileEntity, String>> {
    if (oldName.isBlank() || newName.isBlank() || oldName == newName) return emptyList()
    val regex = Regex("""\b${Regex.escape(oldName)}\b""")
    return files.mapNotNull { file ->
      if (file.isDirectory) return@mapNotNull null
      if (!regex.containsMatchIn(file.content)) return@mapNotNull null
      val updated = regex.replace(file.content, newName)
      if (updated != file.content) file to updated else null
    }
  }

  private fun isIdentifierChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_' || ch == '$'

  fun offsetToLineCol(text: String, offset: Int): Pair<Int, Int> {
    val safe = offset.coerceIn(0, text.length)
    var line = 1
    var lastBreak = -1
    for (i in 0 until safe) {
      if (text[i] == '\n') {
        line++
        lastBreak = i
      }
    }
    return line to (safe - lastBreak)
  }
}
