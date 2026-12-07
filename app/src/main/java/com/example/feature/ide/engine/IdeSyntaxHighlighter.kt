package com.example.feature.ide.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.core.datastore.EditorThemeChoice

data class EditorThemePalette(
  val isDark: Boolean,
  val background: Color,
  val gutterBackground: Color,
  val currentLineBackground: Color,
  val textPrimary: Color,
  val lineNumberColor: Color,
  val comment: Color,
  val string: Color,
  val keyword: Color,
  val type: Color,
  val number: Color,
  val annotation: Color,
  val tag: Color,
  val attribute: Color,
  val builtin: Color,
  val bracketMatchBg: Color,
  val errorUnderline: Color,
  val warningUnderline: Color,
) {
  companion object {
    fun resolve(choice: EditorThemeChoice, systemDark: Boolean): EditorThemePalette = when (choice) {
      EditorThemeChoice.FOLLOW_APP -> if (systemDark) DevSphereDark else DevSphereLight
      EditorThemeChoice.DEVSPHERE_DARK -> DevSphereDark
      EditorThemeChoice.DEVSPHERE_LIGHT -> DevSphereLight
      EditorThemeChoice.MONOKAI_NIGHT -> MonokaiNight
      EditorThemeChoice.NORDIC_SLATE -> NordicSlate
    }

    val DevSphereDark = EditorThemePalette(
      isDark = true,
      background = Color(0xFF0A0D13),
      gutterBackground = Color(0xFF0E131C),
      currentLineBackground = Color(0xFF161E2E),
      textPrimary = Color(0xFFE6EDF7),
      lineNumberColor = Color(0xFF5D6B82),
      comment = Color(0xFF6B7994),
      string = Color(0xFF4ADE80),
      keyword = Color(0xFFC084FC),
      type = Color(0xFF22D3EE),
      number = Color(0xFFFBBF24),
      annotation = Color(0xFF60A5FA),
      tag = Color(0xFFF472B6),
      attribute = Color(0xFF93C5FD),
      builtin = Color(0xFF38BDF8),
      bracketMatchBg = Color(0x446E8BFF),
      errorUnderline = Color(0xFFF87171),
      warningUnderline = Color(0xFFFBBF24),
    )

    val DevSphereLight = EditorThemePalette(
      isDark = false,
      background = Color(0xFFF7F9FC),
      gutterBackground = Color(0xFFEDF1F7),
      currentLineBackground = Color(0xFFE5ECFA),
      textPrimary = Color(0xFF111827),
      lineNumberColor = Color(0xFF8A94A6),
      comment = Color(0xFF64748B),
      string = Color(0xFF15803D),
      keyword = Color(0xFF7C3AED),
      type = Color(0xFF0284C7),
      number = Color(0xFFB45309),
      annotation = Color(0xFF2563EB),
      tag = Color(0xFFBE185D),
      attribute = Color(0xFF0369A1),
      builtin = Color(0xFF0F766E),
      bracketMatchBg = Color(0x333B5BDB),
      errorUnderline = Color(0xFFDC2626),
      warningUnderline = Color(0xFFD97706),
    )

    val MonokaiNight = EditorThemePalette(
      isDark = true,
      background = Color(0xFF19181A),
      gutterBackground = Color(0xFF201F22),
      currentLineBackground = Color(0xFF2A282D),
      textPrimary = Color(0xFFFCFCFA),
      lineNumberColor = Color(0xFF727072),
      comment = Color(0xFF727072),
      string = Color(0xFFFFD866),
      keyword = Color(0xFFFF6188),
      type = Color(0xFF78DCE8),
      number = Color(0xFFAB9DF2),
      annotation = Color(0xFFFC9867),
      tag = Color(0xFFFF6188),
      attribute = Color(0xFFA9DC76),
      builtin = Color(0xFF78DCE8),
      bracketMatchBg = Color(0x44FFD866),
      errorUnderline = Color(0xFFFF6188),
      warningUnderline = Color(0xFFFFD866),
    )

    val NordicSlate = EditorThemePalette(
      isDark = true,
      background = Color(0xFF1E242E),
      gutterBackground = Color(0xFF242B37),
      currentLineBackground = Color(0xFF2E3746),
      textPrimary = Color(0xFFECEFF4),
      lineNumberColor = Color(0xFF6A778E),
      comment = Color(0xFF7B88A1),
      string = Color(0xFFA3BE8C),
      keyword = Color(0xFF81A1C1),
      type = Color(0xFF8FBCBB),
      number = Color(0xFFB48EAD),
      annotation = Color(0xFFD08770),
      tag = Color(0xFF81A1C1),
      attribute = Color(0xFF88C0D0),
      builtin = Color(0xFF88C0D0),
      bracketMatchBg = Color(0x4488C0D0),
      errorUnderline = Color(0xFFBF616A),
      warningUnderline = Color(0xFFEBCB8B),
    )
  }
}

object IdeSyntaxHighlighter {

  private val maxHighlightChars = 60_000

  fun findMatchingBracket(text: String, cursor: Int): Pair<Int, Int>? {
    if (text.isEmpty()) return null
    val candidateIndices = listOf(cursor, cursor - 1).filter { it in text.indices }
    val pairs = mapOf('(' to ')', '[' to ']', '{' to '}', '<' to '>')
    val reversePairs = mapOf(')' to '(', ']' to '[', '}' to '{', '>' to '<')

    for (idx in candidateIndices) {
      val ch = text[idx]
      if (ch in pairs) {
        val close = pairs[ch]!!
        var depth = 0
        for (i in idx until text.length) {
          if (text[i] == ch) depth++
          else if (text[i] == close) {
            depth--
            if (depth == 0) return idx to i
          }
        }
      } else if (ch in reversePairs) {
        val open = reversePairs[ch]!!
        var depth = 0
        for (i in idx downTo 0) {
          if (text[i] == ch) depth++
          else if (text[i] == open) {
            depth--
            if (depth == 0) return i to idx
          }
        }
      }
    }
    return null
  }

  fun highlight(
    code: String,
    language: IdeLanguage,
    palette: EditorThemePalette,
    cursorPosition: Int = -1,
    diagnostics: List<CodeDiagnostic> = emptyList(),
  ): AnnotatedString {
    if (code.isEmpty()) return AnnotatedString("")
    if (code.length > maxHighlightChars) return AnnotatedString(code)

    val commentPattern = when (language.commentStyle) {
      CommentStyle.HASH -> "#[^\\n]*"
      CommentStyle.SQL -> "--[^\\n]*|/\\*[\\s\\S]*?\\*/"
      CommentStyle.XML_STYLE -> "<!--[\\s\\S]*?-->"
      CommentStyle.C_STYLE -> "//[^\\n]*|/\\*[\\s\\S]*?\\*/"
      CommentStyle.NONE -> "(?!x)x"
    }

    val isMarkup = language in setOf(
      IdeLanguage.HTML,
      IdeLanguage.XML,
      IdeLanguage.JSX,
      IdeLanguage.TSX,
      IdeLanguage.VUE,
      IdeLanguage.SVELTE,
      IdeLanguage.MDX,
    )

    val tokenRegex = if (isMarkup) {
      Regex(
        """($commentPattern)|("(?:\\.|[^"\\])*")|('(?:\\.|[^'\\])*')|(`(?:\\.|[^`\\])*`)|(</?[A-Za-z][A-Za-z0-9._:-]*)|(/>|>)|(@[A-Za-z_][A-Za-z0-9_.-]*)|(\b\d+(?:\.\d+)?[a-zA-Z%]*\b)|(\b[A-Za-z_][A-Za-z0-9_:-]*\b)""",
      )
    } else {
      Regex(
        """($commentPattern)|("(?:\\.|[^"\\])*")|('(?:\\.|[^'\\])*')|(`(?:\\.|[^`\\])*`)|(@[A-Za-z_][A-Za-z0-9_]*)|(#[0-9a-fA-F]{3,8}\b)|(\b0x[0-9a-fA-F]+\b|\b\d+(?:\.\d+)?[fFlLuU%pxrem]*\b)|(\b[A-Za-z_][A-Za-z0-9_-]*\b)""",
      )
    }

    val kwSet = if (language == IdeLanguage.SQL) {
      language.keywords.map { it.uppercase(java.util.Locale.ROOT) }.toSet()
    } else {
      language.keywords
    }
    val builtinSet = if (language == IdeLanguage.SQL) {
      language.builtins.map { it.uppercase(java.util.Locale.ROOT) }.toSet()
    } else {
      language.builtins
    }

    return buildAnnotatedString {
      append(code)

      for (match in tokenRegex.findAll(code)) {
        val start = match.range.first
        val end = match.range.last + 1
        val value = match.value

        val style: SpanStyle? = if (isMarkup) {
          when {
            match.groups[1] != null -> SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
            match.groups[2] != null || match.groups[3] != null || match.groups[4] != null -> SpanStyle(color = palette.string)
            match.groups[5] != null || match.groups[6] != null -> SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium)
            match.groups[7] != null -> SpanStyle(color = palette.annotation)
            match.groups[8] != null -> SpanStyle(color = palette.number)
            match.groups[9] != null -> when {
              value in kwSet -> SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
              value in builtinSet -> SpanStyle(color = palette.builtin)
              value.firstOrNull()?.isUpperCase() == true -> SpanStyle(color = palette.type)
              else -> null
            }
            else -> null
          }
        } else {
          when {
            match.groups[1] != null -> SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
            match.groups[2] != null || match.groups[3] != null || match.groups[4] != null -> SpanStyle(color = palette.string)
            match.groups[5] != null -> SpanStyle(color = palette.annotation)
            match.groups[6] != null || match.groups[7] != null -> SpanStyle(color = palette.number)
            match.groups[8] != null -> {
              val norm = if (language == IdeLanguage.SQL) value.uppercase(java.util.Locale.ROOT) else value
              when {
                norm in kwSet -> SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
                norm in builtinSet -> SpanStyle(color = palette.builtin)
                value.firstOrNull()?.isUpperCase() == true && value.any { it.isLowerCase() } ->
                  SpanStyle(color = palette.type)
                else -> null
              }
            }
            else -> null
          }
        }

        if (style != null) {
          addStyle(style, start, end)
        }
      }

      if (cursorPosition >= 0) {
        findMatchingBracket(code, cursorPosition)?.let { (openIdx, closeIdx) ->
          val bracketStyle = SpanStyle(
            background = palette.bracketMatchBg,
            color = palette.type,
            fontWeight = FontWeight.Bold,
          )
          if (openIdx in code.indices) addStyle(bracketStyle, openIdx, openIdx + 1)
          if (closeIdx in code.indices) addStyle(bracketStyle, closeIdx, closeIdx + 1)
        }
      }

      for (diag in diagnostics) {
        val s = diag.startOffset.coerceIn(0, code.length)
        val e = diag.endOffset.coerceIn(s, code.length)
        if (e > s) {
          val bg = if (diag.severity == DiagnosticSeverity.ERROR) {
            palette.errorUnderline.copy(alpha = 0.22f)
          } else {
            palette.warningUnderline.copy(alpha = 0.18f)
          }
          addStyle(SpanStyle(background = bg), s, e)
        }
      }
    }
  }
}
