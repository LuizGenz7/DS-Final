package com.example.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

object CodeSyntaxHighlighter {

  private val commonKeywords = setOf(
    "fun", "val", "var", "class", "interface", "object", "enum", "sealed", "data",
    "suspend", "override", "private", "public", "internal", "protected", "open",
    "abstract", "companion", "import", "package", "return", "if", "else", "when",
    "for", "while", "do", "break", "continue", "try", "catch", "finally", "throw",
    "in", "is", "as", "by", "init", "this", "super", "true", "false", "null",
    "function", "const", "let", "async", "await", "export", "default", "from",
    "type", "extends", "implements", "new", "switch", "case", "def", "lambda",
    "with", "yield", "pass", "raise", "except", "None", "True", "False", "self",
    "select", "from", "where", "insert", "into", "update", "delete", "create",
    "table", "join", "on", "group", "order", "limit", "and", "or", "not", "null",
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "UPDATE", "DELETE", "CREATE",
    "TABLE", "JOIN", "ON", "GROUP", "ORDER", "BY", "LIMIT", "AND", "OR", "NOT",
    "fn", "pub", "mut", "impl", "struct", "trait", "mod", "use", "match", "func",
    "go", "defer", "chan", "void", "int", "float", "double", "boolean", "string",
    "final", "static", "throws", "async", "await",
  )

  fun highlight(
    code: String,
    language: String,
    isDark: Boolean,
  ): AnnotatedString {
    if (code.isEmpty() || code.length > 24_000) {
      return AnnotatedString(code)
    }

    val commentColor = if (isDark) Color(0xFF73819A) else Color(0xFF64748B)
    val stringColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val keywordColor = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED)
    val typeColor = if (isDark) Color(0xFF22D3EE) else Color(0xFF0284C7)
    val numberColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val annotationColor = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    val normLang = language.lowercase().trim()
    val hashComments = normLang in setOf("py", "python", "sh", "bash", "zsh", "yaml", "yml", "toml", "rb", "ruby")
    val sqlComments = normLang in setOf("sql", "psql", "sqlite")

    val commentPattern = when {
      hashComments -> "#[^\\n]*"
      sqlComments -> "--[^\\n]*|/\\*[\\s\\S]*?\\*/"
      else -> "//[^\\n]*|/\\*[\\s\\S]*?\\*/"
    }

    val tokenRegex = Regex(
      """($commentPattern)|("(?:\\.|[^"\\])*")|('(?:\\.|[^'\\])*')|(`[^`\n]*`)|(@[A-Za-z_][A-Za-z0-9_]*)|(\b\d+(?:\.\d+)?[fFlLuU]?\b)|(\b[A-Za-z_][A-Za-z0-9_]*\b)""",
    )

    return buildAnnotatedString {
      var cursor = 0
      for (match in tokenRegex.findAll(code)) {
        if (match.range.first > cursor) {
          append(code.substring(cursor, match.range.first))
        }
        val value = match.value
        val style: SpanStyle? = when {
          match.groups[1] != null -> SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)
          match.groups[2] != null || match.groups[3] != null || match.groups[4] != null ->
            SpanStyle(color = stringColor)
          match.groups[5] != null -> SpanStyle(color = annotationColor)
          match.groups[6] != null -> SpanStyle(color = numberColor)
          match.groups[7] != null -> when {
            value in commonKeywords -> SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium)
            value.firstOrNull()?.isUpperCase() == true && value.any { it.isLowerCase() } ->
              SpanStyle(color = typeColor)
            else -> null
          }
          else -> null
        }

        if (style != null) {
          pushStyle(style)
          append(value)
          pop()
        } else {
          append(value)
        }
        cursor = match.range.last + 1
      }
      if (cursor < code.length) {
        append(code.substring(cursor))
      }
    }
  }
}
