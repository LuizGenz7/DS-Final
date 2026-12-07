package com.example.feature.ide.engine

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.core.datastore.IdeEditorSettings
import org.json.JSONArray
import org.json.JSONObject

data class FoldableBlock(
  val startLine: Int,
  val endLine: Int,
  val label: String,
)

object CodeIntelligenceTools {

  fun applySmartEdit(
    previous: TextFieldValue,
    incoming: TextFieldValue,
    language: IdeLanguage,
    settings: IdeEditorSettings,
  ): TextFieldValue {
    val oldText = previous.text
    val newText = incoming.text
    val cursor = incoming.selection.start

    // Only apply smart helpers on single-character insertion
    if (newText.length != oldText.length + 1 || cursor <= 0 || cursor > newText.length) {
      return incoming
    }

    val insertedChar = newText[cursor - 1]

    // 1. Auto-indent on Enter
    if (insertedChar == '\n' && settings.autoIndent) {
      val beforeNewline = newText.substring(0, cursor - 1)
      val lineStart = beforeNewline.lastIndexOf('\n').let { if (it < 0) 0 else it + 1 }
      val prevLine = beforeNewline.substring(lineStart)
      val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
      val trimmedPrev = prevLine.trimEnd()
      val opensBlock = trimmedPrev.endsWith("{") ||
        trimmedPrev.endsWith("[") ||
        trimmedPrev.endsWith("(") ||
        (language == IdeLanguage.PYTHON && trimmedPrev.endsWith(":"))
      val indentStep = " ".repeat(settings.tabSize)
      val nextChar = newText.getOrNull(cursor)
      val closingBraceBetween = (trimmedPrev.endsWith("{") && nextChar == '}') ||
        (trimmedPrev.endsWith("[") && nextChar == ']') ||
        (trimmedPrev.endsWith("(") && nextChar == ')')

      return if (closingBraceBetween) {
        val inserted = "$baseIndent$indentStep\n$baseIndent"
        val updated = newText.substring(0, cursor) + inserted + newText.substring(cursor)
        val newCursor = cursor + baseIndent.length + indentStep.length
        TextFieldValue(updated, TextRange(newCursor))
      } else {
        val extra = if (opensBlock) indentStep else ""
        val inserted = "$baseIndent$extra"
        val updated = newText.substring(0, cursor) + inserted + newText.substring(cursor)
        TextFieldValue(updated, TextRange(cursor + inserted.length))
      }
    }

    // 2. Auto-close HTML tags when typing `>`
    if (insertedChar == '>' && settings.autoCloseHtmlTags && language in setOf(
        IdeLanguage.HTML, IdeLanguage.XML, IdeLanguage.JSX, IdeLanguage.TSX, IdeLanguage.VUE, IdeLanguage.SVELTE,
      )
    ) {
      val beforeCursor = newText.substring(0, cursor)
      val match = Regex("""<([A-Za-z][A-Za-z0-9._:-]*)[^>]*>$""").find(beforeCursor)
      val tag = match?.groupValues?.get(1)
      val voidTags = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr")
      if (tag != null && !beforeCursor.endsWith("/>") && tag.lowercase() !in voidTags) {
        val closing = "</$tag>"
        if (!newText.substring(cursor).startsWith(closing)) {
          val updated = newText.substring(0, cursor) + closing + newText.substring(cursor)
          return TextFieldValue(updated, TextRange(cursor))
        }
      }
    }

    // 3. Auto-close brackets and quotes
    if (settings.autoCloseBrackets) {
      val closingPair = when (insertedChar) {
        '(' -> ')'
        '[' -> ']'
        '{' -> '}'
        '"' -> '"'
        '\'' -> '\''
        '`' -> '`'
        else -> null
      }
      if (closingPair != null) {
        val nextChar = newText.getOrNull(cursor)
        if (nextChar == null || nextChar.isWhitespace() || nextChar in setOf(')', ']', '}', ',', ';')) {
          val updated = newText.substring(0, cursor) + closingPair + newText.substring(cursor)
          return TextFieldValue(updated, TextRange(cursor))
        }
      }
    }

    return incoming
  }

  fun formatDocument(content: String, language: IdeLanguage, tabSize: Int): String {
    if (content.isBlank()) return content
    if (language == IdeLanguage.JSON) {
      val trimmed = content.trim()
      runCatching {
        return if (trimmed.startsWith("{")) {
          JSONObject(trimmed).toString(tabSize) + "\n"
        } else {
          JSONArray(trimmed).toString(tabSize) + "\n"
        }
      }
    }

    val indentUnit = " ".repeat(tabSize)
    var level = 0
    val formattedLines = mutableListOf<String>()
    for (rawLine in content.lines()) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) {
        formattedLines += ""
        continue
      }
      if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")") || trimmed.startsWith("</")) {
        level = (level - 1).coerceAtLeast(0)
      }
      formattedLines += indentUnit.repeat(level) + trimmed

      val opens = trimmed.count { it == '{' } - trimmed.count { it == '}' }
      if (opens > 0) {
        level += opens
      } else if (opens < 0 && !trimmed.startsWith("}")) {
        level = (level + opens).coerceAtLeast(0)
      } else if (language == IdeLanguage.HTML && trimmed.startsWith("<") && !trimmed.startsWith("</") && !trimmed.startsWith("<!") && !trimmed.contains("</") && !trimmed.endsWith("/>")) {
        val tagName = Regex("""^<([A-Za-z0-9-]+)""").find(trimmed)?.groupValues?.get(1)?.lowercase()
        if (tagName !in setOf("meta", "link", "br", "hr", "img", "input")) {
          level++
        }
      }
    }
    return formattedLines.joinToString("\n").trimEnd() + "\n"
  }

  fun formatSelection(content: String, start: Int, end: Int, language: IdeLanguage, tabSize: Int): String {
    val s = start.coerceIn(0, content.length)
    val e = end.coerceIn(s, content.length)
    if (s == e) return formatDocument(content, language, tabSize)
    val selected = content.substring(s, e)
    val formatted = formatDocument(selected, language, tabSize).trimEnd('\n')
    return content.substring(0, s) + formatted + content.substring(e)
  }

  fun toggleComment(content: String, selection: TextRange, language: IdeLanguage): Pair<String, TextRange> {
    val prefix = language.commentStyle.linePrefix.let { if (it == "<!--") "//" else it }
    val lines = content.lines().toMutableList()
    if (lines.isEmpty()) return content to selection

    val startLine = SymbolIndexer.offsetToLineCol(content, selection.min).first - 1
    val endLine = SymbolIndexer.offsetToLineCol(content, selection.max).first - 1
    val safeStart = startLine.coerceIn(0, lines.lastIndex)
    val safeEnd = endLine.coerceIn(safeStart, lines.lastIndex)

    val allCommented = (safeStart..safeEnd).all { idx ->
      val t = lines[idx].trimStart()
      t.isEmpty() || t.startsWith(prefix)
    }

    for (idx in safeStart..safeEnd) {
      val line = lines[idx]
      if (allCommented) {
        val trimmedStart = line.trimStart()
        val indent = line.take(line.length - trimmedStart.length)
        lines[idx] = indent + trimmedStart.removePrefix("$prefix ").removePrefix(prefix)
      } else if (line.isNotBlank()) {
        val trimmedStart = line.trimStart()
        val indent = line.take(line.length - trimmedStart.length)
        lines[idx] = "$indent$prefix $trimmedStart"
      }
    }

    val updated = lines.joinToString("\n")
    return updated to TextRange(selection.start.coerceAtMost(updated.length))
  }

  fun organizeImports(content: String, language: IdeLanguage): String {
    val lines = content.lines()
    val importLines = mutableListOf<String>()
    val otherLines = mutableListOf<String>()
    var inHeader = true
    for (line in lines) {
      val trimmed = line.trim()
      if (inHeader && (trimmed.startsWith("import ") || trimmed.startsWith("from "))) {
        importLines += trimmed
      } else {
        if (trimmed.isNotEmpty() && !trimmed.startsWith("package ")) inHeader = false
        otherLines += line
      }
    }
    if (importLines.isEmpty()) return content
    val sorted = importLines.distinct().sorted()
    val pkgIdx = otherLines.indexOfFirst { it.trim().startsWith("package ") }
    return if (pkgIdx >= 0) {
      buildList {
        addAll(otherLines.subList(0, pkgIdx + 1))
        add("")
        addAll(sorted)
        addAll(otherLines.subList(pkgIdx + 1, otherLines.size).dropWhile { it.isBlank() }.let { listOf("") + it })
      }.joinToString("\n")
    } else {
      (sorted + "" + otherLines.dropWhile { it.isBlank() }).joinToString("\n")
    }
  }

  fun removeUnusedImports(content: String, language: IdeLanguage): String {
    val lines = content.lines()
    val importSymbolRegex = when (language) {
      IdeLanguage.PYTHON -> Regex("""^(?:from\s+\S+\s+)?import\s+([A-Za-z_][A-Za-z0-9_]*)""")
      IdeLanguage.KOTLIN, IdeLanguage.JAVA, IdeLanguage.DART -> Regex("""^import\s+(?:[\w.]+)\.([A-Za-z_][A-Za-z0-9_]*);?$""")
      else -> Regex("""^import\s+(?:\{\s*([A-Za-z_][A-Za-z0-9_]*)\s*\}|([A-Za-z_][A-Za-z0-9_]*))\s+from\s+""")
    }

    var offset = 0
    val keepLines = mutableListOf<String>()
    for (line in lines) {
      val m = importSymbolRegex.find(line.trim())
      val sym = m?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
      if (!sym.isNullOrBlank()) {
        val rest = content.removeRange(offset, (offset + line.length).coerceAtMost(content.length))
        if (Regex("""\b${Regex.escape(sym)}\b""").containsMatchIn(rest)) {
          keepLines += line
        }
      } else {
        keepLines += line
      }
      offset += line.length + 1
    }
    return keepLines.joinToString("\n")
  }

  fun computeFoldableRegions(content: String): List<FoldableBlock> {
    val lines = content.lines()
    val stack = ArrayDeque<Pair<Int, String>>()
    val blocks = mutableListOf<FoldableBlock>()
    for (i in lines.indices) {
      val line = lines[i]
      if (line.contains('{') && !line.contains('}')) {
        stack.addLast((i + 1) to line.trim().take(48))
      } else if (line.contains('}') && !line.contains('{') && stack.isNotEmpty()) {
        val (startLine, label) = stack.removeLast()
        if (i + 1 - startLine >= 2) {
          blocks += FoldableBlock(startLine = startLine, endLine = i + 1, label = label)
        }
      }
    }
    return blocks.sortedBy { it.startLine }
  }
}
