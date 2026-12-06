package com.example.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DevSphereColors
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

sealed interface ContentSegment {
  data class Prose(val text: String) : ContentSegment
  data class Code(
    val language: String,
    val code: String,
    val filePath: String? = null,
  ) : ContentSegment
}

private val filePathLineRegex = Regex(
  """^(?:File\s*:\s*|Path\s*:\s*|\*\*|`)?([A-Za-z0-9_./\\-]+\.[A-Za-z0-9]{1,8})(?:\*\*|`|:)?\s*$""",
)

private val leadingCommentPathRegex = Regex(
  """^(?://|#|<!--)\s*([A-Za-z0-9_./\\-]+\.[A-Za-z0-9]{1,8})(?:\s*-->)?\s*$""",
)

private fun parseFenceHeader(header: String): Pair<String, String?> {
  val trimmed = header.trim()
  if (trimmed.isBlank()) return "" to null
  if (trimmed.contains(":")) {
    val parts = trimmed.split(":", limit = 2)
    val lang = parts[0].trim()
    val path = parts.getOrNull(1)?.trim()?.takeIf { it.contains('.') || it.contains('/') }
    return lang to path
  }
  if (trimmed.contains('.') && !trimmed.contains(' ')) {
    val ext = trimmed.substringAfterLast('.', "").lowercase()
    return ext to trimmed
  }
  val tokens = trimmed.split(Regex("\\s+"), limit = 2)
  val lang = tokens[0]
  val path = tokens.getOrNull(1)?.trim()?.removeSurrounding("`")?.takeIf { it.contains('.') || it.contains('/') }
  return lang to path
}

private fun inferLanguageFromFilePath(path: String?): String {
  val ext = path?.substringAfterLast('.', "")?.lowercase().orEmpty()
  return when (ext) {
    "kt", "kts" -> "kotlin"
    "java" -> "java"
    "py" -> "python"
    "js", "mjs", "cjs" -> "javascript"
    "ts" -> "typescript"
    "tsx" -> "tsx"
    "jsx" -> "jsx"
    "json" -> "json"
    "xml" -> "xml"
    "html", "htm" -> "html"
    "css" -> "css"
    "yaml", "yml" -> "yaml"
    "sql" -> "sql"
    "sh", "bash" -> "bash"
    "md" -> "markdown"
    "rs" -> "rust"
    "go" -> "go"
    "cpp", "cc", "cxx" -> "cpp"
    "c", "h" -> "c"
    "php" -> "php"
    else -> ext
  }
}

fun parseMarkdownSegments(raw: String): List<ContentSegment> {
  val segments = mutableListOf<ContentSegment>()
  val normalized = raw.replace("\r\n", "\n")
  val fenceRegex = Regex("```([^\\n]*)\\n([\\s\\S]*?)```")
  var lastIndex = 0

  fun appendCodeSegment(header: String, rawCode: String) {
    val (parsedLang, headerPath) = parseFenceHeader(header)
    var code = rawCode.trimEnd()
    var resolvedPath = headerPath

    // Check if the trailing prose segment is purely a file-path label
    val lastSeg = segments.lastOrNull()
    if (resolvedPath == null && lastSeg is ContentSegment.Prose) {
      val proseLines = lastSeg.text.lines()
      val lastProseLine = proseLines.lastOrNull()?.trim().orEmpty()
      val matchedPath = filePathLineRegex.matchEntire(lastProseLine)?.groupValues?.getOrNull(1)
      if (!matchedPath.isNullOrBlank()) {
        resolvedPath = matchedPath
        val remainingProse = proseLines.dropLast(1).joinToString("\n").trim()
        segments.removeAt(segments.lastIndex)
        if (remainingProse.isNotEmpty()) {
          segments += ContentSegment.Prose(remainingProse)
        }
      }
    }

    // Check first line of code block for a file-path comment like `// app/Main.kt`
    if (resolvedPath == null) {
      val firstLine = code.lineSequence().firstOrNull()?.trim().orEmpty()
      val commentPath = leadingCommentPathRegex.matchEntire(firstLine)?.groupValues?.getOrNull(1)
      if (!commentPath.isNullOrBlank()) {
        resolvedPath = commentPath
      }
    }

    val finalLang = parsedLang.ifBlank { inferLanguageFromFilePath(resolvedPath) }
    segments += ContentSegment.Code(
      language = finalLang,
      code = code,
      filePath = resolvedPath,
    )
  }

  for (match in fenceRegex.findAll(normalized)) {
    if (match.range.first > lastIndex) {
      val prose = normalized.substring(lastIndex, match.range.first).trim()
      if (prose.isNotEmpty()) segments += ContentSegment.Prose(prose)
    }
    appendCodeSegment(match.groupValues[1], match.groupValues[2])
    lastIndex = match.range.last + 1
  }

  if (lastIndex < normalized.length) {
    val tail = normalized.substring(lastIndex)
    val openFenceIndex = tail.indexOf("```")
    if (openFenceIndex >= 0) {
      val beforeFence = tail.substring(0, openFenceIndex).trim()
      if (beforeFence.isNotEmpty()) segments += ContentSegment.Prose(beforeFence)
      val afterFence = tail.substring(openFenceIndex + 3)
      val firstNewline = afterFence.indexOf('\n')
      if (firstNewline >= 0) {
        val header = afterFence.substring(0, firstNewline)
        val streamingCode = afterFence.substring(firstNewline + 1)
        appendCodeSegment(header, streamingCode)
      }
    } else {
      val trimmedTail = tail.trim()
      if (trimmedTail.isNotEmpty()) segments += ContentSegment.Prose(trimmedTail)
    }
  }

  if (segments.isEmpty() && normalized.isNotBlank()) {
    segments += ContentSegment.Prose(normalized)
  }
  return segments
}

private sealed interface ProseBlock {
  data class Heading(val level: Int, val text: String) : ProseBlock
  data class Paragraph(val text: String) : ProseBlock
  data class BulletItem(val text: String, val indentLevel: Int = 0) : ProseBlock
  data class NumberedItem(val number: String, val text: String) : ProseBlock
  data class Blockquote(val text: String) : ProseBlock
  data class Table(val headers: List<String>, val rows: List<List<String>>) : ProseBlock
  data object Divider : ProseBlock
}

private fun parseProseBlocks(prose: String): List<ProseBlock> {
  val lines = prose.lines()
  val blocks = mutableListOf<ProseBlock>()
  var i = 0
  val paragraphBuffer = mutableListOf<String>()

  fun flushParagraph() {
    if (paragraphBuffer.isNotEmpty()) {
      blocks += ProseBlock.Paragraph(paragraphBuffer.joinToString("\n"))
      paragraphBuffer.clear()
    }
  }

  while (i < lines.size) {
    val line = lines[i]
    val trimmed = line.trim()

    if (trimmed.isEmpty()) {
      flushParagraph()
      i++
      continue
    }

    if (Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(trimmed)) {
      flushParagraph()
      blocks += ProseBlock.Divider
      i++
      continue
    }

    val headingMatch = Regex("^(#{1,4})\\s+(.+)$").matchEntire(trimmed)
    if (headingMatch != null) {
      flushParagraph()
      blocks += ProseBlock.Heading(
        level = headingMatch.groupValues[1].length,
        text = headingMatch.groupValues[2].trim(),
      )
      i++
      continue
    }

    // Markdown table detection
    if (trimmed.startsWith("|") && i + 1 < lines.size &&
      Regex("^\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?$").matches(lines[i + 1].trim())
    ) {
      flushParagraph()
      val headers = splitTableRow(trimmed)
      i += 2
      val rows = mutableListOf<List<String>>()
      while (i < lines.size && lines[i].trim().startsWith("|")) {
        rows += splitTableRow(lines[i].trim())
        i++
      }
      blocks += ProseBlock.Table(headers, rows)
      continue
    }

    if (trimmed.startsWith(">")) {
      flushParagraph()
      val quoteLines = mutableListOf<String>()
      while (i < lines.size && lines[i].trim().startsWith(">")) {
        quoteLines += lines[i].trim().removePrefix(">").trimStart()
        i++
      }
      blocks += ProseBlock.Blockquote(quoteLines.joinToString("\n"))
      continue
    }

    val bulletMatch = Regex("^(\\s*)[-*+]\\s+(.+)$").matchEntire(line)
    if (bulletMatch != null) {
      flushParagraph()
      val indent = (bulletMatch.groupValues[1].length / 2).coerceIn(0, 2)
      blocks += ProseBlock.BulletItem(bulletMatch.groupValues[2].trim(), indent)
      i++
      continue
    }

    val orderedMatch = Regex("^\\s*(\\d+)[.)]\\s+(.+)$").matchEntire(line)
    if (orderedMatch != null) {
      flushParagraph()
      blocks += ProseBlock.NumberedItem(orderedMatch.groupValues[1], orderedMatch.groupValues[2].trim())
      i++
      continue
    }

    paragraphBuffer += trimmed
    i++
  }

  flushParagraph()
  return blocks
}

private fun splitTableRow(row: String): List<String> =
  row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

private fun buildInlineMarkdownString(
  text: String,
  colors: DevSphereColors,
): AnnotatedString {
  val inlineRegex = Regex("""(`[^`]+`|\*\*[^*]+\*\*|__[^_]+__|(?<!\*)\*[^*\n]+\*(?!\*)|\[([^\]]+)\]\(([^)]+)\))""")
  return buildAnnotatedString {
    var cursor = 0
    for (match in inlineRegex.findAll(text)) {
      if (match.range.first > cursor) {
        append(text.substring(cursor, match.range.first))
      }
      val token = match.value
      when {
        token.startsWith("`") && token.endsWith("`") -> {
          withStyle(
            SpanStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 13.sp,
              background = colors.colorSurfaceElevated,
              color = if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF93C5FD) else colors.colorAccent,
            ),
          ) {
            append(" ${token.removeSurrounding("`")} ")
          }
        }
        (token.startsWith("**") && token.endsWith("**")) || (token.startsWith("__") && token.endsWith("__")) -> {
          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.colorTextPrimary)) {
            append(token.substring(2, token.length - 2))
          }
        }
        token.startsWith("*") && token.endsWith("*") -> {
          withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            append(token.substring(1, token.length - 1))
          }
        }
        token.startsWith("[") -> {
          val label = match.groupValues[2]
          withStyle(SpanStyle(color = colors.colorAccent, fontWeight = FontWeight.Medium)) {
            append(label)
          }
        }
        else -> append(token)
      }
      cursor = match.range.last + 1
    }
    if (cursor < text.length) {
      append(text.substring(cursor))
    }
  }
}

@Composable
fun RichSocialText(
  text: String,
  onHashtagClick: ((String) -> Unit)? = null,
  onMentionClick: ((String) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val annotated = remember(text, colors) {
    buildAnnotatedString {
      val tokenRegex = Regex("(#[A-Za-z0-9_]+|@[A-Za-z0-9_]+|`[^`]+`)")
      var cursor = 0
      for (match in tokenRegex.findAll(text)) {
        if (match.range.first > cursor) {
          append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
          token.startsWith("#") -> {
            pushStringAnnotation(tag = "HASHTAG", annotation = token.removePrefix("#"))
            withStyle(SpanStyle(color = colors.colorAccent, fontWeight = FontWeight.Medium)) {
              append(token)
            }
            pop()
          }
          token.startsWith("@") -> {
            pushStringAnnotation(tag = "MENTION", annotation = token.removePrefix("@"))
            withStyle(SpanStyle(color = colors.colorAccent, fontWeight = FontWeight.SemiBold)) {
              append(token)
            }
            pop()
          }
          token.startsWith("`") && token.endsWith("`") -> {
            withStyle(
              SpanStyle(
                fontFamily = JetBrainsMonoFontFamily,
                background = colors.colorCodeBackground,
                color = colors.colorTextPrimary,
              ),
            ) {
              append(token.removeSurrounding("`"))
            }
          }
          else -> append(token)
        }
        cursor = match.range.last + 1
      }
      if (cursor < text.length) {
        append(text.substring(cursor))
      }
    }
  }

  @Suppress("DEPRECATION")
  ClickableText(
    text = annotated,
    style = MaterialTheme.typography.bodyLarge.copy(color = colors.colorTextPrimary),
    modifier = modifier,
    onClick = { offset ->
      annotated.getStringAnnotations(tag = "HASHTAG", start = offset, end = offset)
        .firstOrNull()?.let { onHashtagClick?.invoke(it.item) }
      annotated.getStringAnnotations(tag = "MENTION", start = offset, end = offset)
        .firstOrNull()?.let { onMentionClick?.invoke(it.item) }
    },
  )
}

@Composable
fun MarkdownAssistantContent(
  markdown: String,
  onCodeCopied: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = DevSphereTheme.colors
  val segments = remember(markdown) { parseMarkdownSegments(markdown) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    segments.forEach { segment ->
      when (segment) {
        is ContentSegment.Prose -> {
          val blocks = remember(segment.text) { parseProseBlocks(segment.text) }
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            blocks.forEach { block ->
              when (block) {
                is ProseBlock.Heading -> {
                  val style: TextStyle = when (block.level) {
                    1 -> MaterialTheme.typography.titleLarge
                    2 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                  }
                  Text(
                    text = remember(block.text, colors) { buildInlineMarkdownString(block.text, colors) },
                    style = style.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.colorTextPrimary,
                    modifier = Modifier.padding(top = 4.dp),
                  )
                }
                is ProseBlock.Paragraph -> {
                  Text(
                    text = remember(block.text, colors) { buildInlineMarkdownString(block.text, colors) },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = colors.colorTextPrimary,
                  )
                }
                is ProseBlock.BulletItem -> {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(start = (block.indentLevel * 12).dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Text(
                      text = "•",
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                      color = colors.colorAccent,
                      modifier = Modifier.padding(top = 1.dp, end = 8.dp),
                    )
                    Text(
                      text = remember(block.text, colors) { buildInlineMarkdownString(block.text, colors) },
                      style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                      color = colors.colorTextPrimary,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
                is ProseBlock.NumberedItem -> {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Text(
                      text = "${block.number}.",
                      style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                      color = colors.colorAccent,
                      modifier = Modifier.padding(top = 2.dp, end = 8.dp),
                    )
                    Text(
                      text = remember(block.text, colors) { buildInlineMarkdownString(block.text, colors) },
                      style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                      color = colors.colorTextPrimary,
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
                is ProseBlock.Blockquote -> {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(IntrinsicSize.Min)
                      .clip(RoundedCornerShape(8.dp))
                      .background(colors.colorSurfaceElevated.copy(alpha = 0.6f))
                      .padding(end = 10.dp),
                  ) {
                    Box(
                      modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(colors.colorAccent),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                      text = remember(block.text, colors) { buildInlineMarkdownString(block.text, colors) },
                      style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                      color = colors.colorTextSecondary,
                      modifier = Modifier.padding(vertical = 8.dp),
                    )
                  }
                }
                is ProseBlock.Table -> {
                  MarkdownTable(headers = block.headers, rows = block.rows, colors = colors)
                }
                ProseBlock.Divider -> {
                  HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.colorDivider,
                    modifier = Modifier.padding(vertical = 4.dp),
                  )
                }
              }
            }
          }
        }
        is ContentSegment.Code -> {
          CodeBlockCard(
            code = segment.code,
            language = segment.language,
            filePath = segment.filePath,
            onCopied = onCodeCopied,
          )
        }
      }
    }
  }
}

@Composable
private fun MarkdownTable(
  headers: List<String>,
  rows: List<List<String>>,
  colors: DevSphereColors,
) {
  val shape = RoundedCornerShape(12.dp)
  val colCount = headers.size.coerceAtLeast(1)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .border(1.dp, colors.colorDivider, shape)
      .horizontalScroll(rememberScrollState()),
  ) {
    Row(
      modifier = Modifier
        .background(colors.colorSurfaceElevated)
        .padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      headers.forEach { header ->
        Text(
          text = buildInlineMarkdownString(header, colors),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = colors.colorTextPrimary,
          modifier = Modifier.width(136.dp),
        )
      }
    }
    rows.forEachIndexed { rowIdx, row ->
      HorizontalDivider(thickness = 1.dp, color = colors.colorDivider)
      Row(
        modifier = Modifier
          .background(if (rowIdx % 2 == 1) colors.colorSurfaceElevated.copy(alpha = 0.35f) else colors.colorSurface)
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        for (col in 0 until colCount) {
          val cell = row.getOrElse(col) { "" }
          Text(
            text = buildInlineMarkdownString(cell, colors),
            style = MaterialTheme.typography.bodySmall,
            color = colors.colorTextSecondary,
            modifier = Modifier.width(136.dp),
          )
        }
      }
    }
  }
}
