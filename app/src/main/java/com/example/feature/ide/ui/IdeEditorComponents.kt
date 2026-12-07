package com.example.feature.ide.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.datastore.IdeEditorSettings
import com.example.core.designsystem.LucideIcons
import com.example.feature.ide.engine.CodeDiagnostic
import com.example.feature.ide.engine.CompletionSuggestion
import com.example.feature.ide.engine.DiagnosticSeverity
import com.example.feature.ide.engine.EditorThemePalette
import com.example.feature.ide.engine.FoldableBlock
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.IdeSyntaxHighlighter
import com.example.feature.ide.engine.SignatureHelp
import com.example.feature.ide.engine.SymbolIndexer
import com.example.ui.theme.DevSphereTheme
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun IdeCodeEditorSurface(
  editorValue: TextFieldValue,
  language: IdeLanguage,
  palette: EditorThemePalette,
  settings: IdeEditorSettings,
  diagnostics: List<CodeDiagnostic>,
  foldableBlocks: List<FoldableBlock>,
  collapsedStartLines: Set<Int>,
  completions: List<CompletionSuggestion>,
  signatureHelp: SignatureHelp?,
  hoverInfoText: String?,
  canUndo: Boolean,
  canRedo: Boolean,
  findVisible: Boolean,
  findQuery: String,
  replaceQuery: String,
  onValueChange: (TextFieldValue) -> Unit,
  onToggleFold: (Int) -> Unit,
  onApplyCompletion: (CompletionSuggestion) -> Unit,
  onInsertSymbol: (String, Int) -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onFormatDocument: () -> Unit,
  onToggleComment: () -> Unit,
  onGoToDefinition: () -> Unit,
  onFindReferences: () -> Unit,
  onShowHover: () -> Unit,
  onUpdateFindReplace: (String, String) -> Unit,
  onFindNext: () -> Unit,
  onReplaceAll: () -> Unit,
  onCloseFind: () -> Unit,
  onOpenLanguagePicker: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val lines = remember(editorValue.text) { editorValue.text.split('\n').ifEmpty { listOf("") } }
  val (cursorLine, cursorCol) = remember(editorValue.text, editorValue.selection.start) {
    SymbolIndexer.offsetToLineCol(editorValue.text, editorValue.selection.start)
  }
  val foldableByLine = remember(foldableBlocks) { foldableBlocks.associateBy { it.startLine } }
  val diagnosticsByLine = remember(diagnostics) { diagnostics.groupBy { it.line } }

  val codeStyle = remember(settings.fontSizeSp, palette.textPrimary) {
    TextStyle(
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = settings.fontSizeSp.sp,
      lineHeight = (settings.fontSizeSp * 1.48f).sp,
      color = palette.textPrimary,
    )
  }

  val syntaxTransformation = remember(
    editorValue.text,
    editorValue.selection.start,
    language,
    palette,
    diagnostics,
  ) {
    VisualTransformation { text ->
      val highlighted = IdeSyntaxHighlighter.highlight(
        code = text.text,
        language = language,
        palette = palette,
        cursorPosition = editorValue.selection.start,
        diagnostics = diagnostics,
      )
      TransformedText(highlighted, OffsetMapping.Identity)
    }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(palette.background),
  ) {
    // In-file Find & Replace Bar
    AnimatedVisibility(visible = findVisible) {
      FindReplaceBar(
        findQuery = findQuery,
        replaceQuery = replaceQuery,
        onUpdate = onUpdateFindReplace,
        onFindNext = onFindNext,
        onReplaceAll = onReplaceAll,
        onClose = onCloseFind,
      )
    }

    // Collapsible Code Blocks Bar (when user folds any regions or when blocks exist and folding enabled)
    if (settings.codeFoldingEnabled && collapsedStartLines.isNotEmpty()) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(palette.gutterBackground)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Folded:",
          style = MaterialTheme.typography.labelSmall,
          color = palette.lineNumberColor,
        )
        collapsedStartLines.sorted().forEach { lineNum ->
          val blk = foldableByLine[lineNum]
          if (blk != null) {
            Surface(
              color = palette.currentLineBackground,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.clickable { onToggleFold(lineNum) },
            ) {
              Text(
                text = "▶ L${blk.startLine}–${blk.endLine}: ${blk.label.take(24)}…",
                style = MaterialTheme.typography.labelSmall,
                color = palette.type,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
      }
      HorizontalDivider(color = palette.currentLineBackground)
    }

    // Hover Info / Parameter Signature Help Strip
    if (!hoverInfoText.isNullOrBlank() || signatureHelp != null) {
      Surface(
        color = palette.gutterBackground,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
          signatureHelp?.let { sig ->
            val paramsStr = sig.symbol.parameters.mapIndexed { idx, p ->
              if (idx == sig.activeParameterIndex) "[$p]" else p
            }.joinToString(", ")
            Text(
              text = "${sig.symbol.name}($paramsStr)  ·  ${sig.symbol.filePath}:${sig.symbol.line}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = palette.builtin,
            )
          }
          if (!hoverInfoText.isNullOrBlank()) {
            Text(
              text = hoverInfoText,
              style = MaterialTheme.typography.labelSmall,
              color = palette.annotation,
            )
          }
        }
      }
      HorizontalDivider(color = palette.currentLineBackground)
    }

    // Main Code Area (synchronized vertical scroll + optional horizontal scroll)
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(verticalScroll),
      ) {
        if (settings.showLineNumbers) {
          Column(
            modifier = Modifier
              .background(palette.gutterBackground)
              .padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.End,
          ) {
            lines.forEachIndexed { idx, _ ->
              val lineNum = idx + 1
              val isCurrent = lineNum == cursorLine
              val lineDiags = diagnosticsByLine[lineNum].orEmpty()
              val hasErr = lineDiags.any { it.severity == DiagnosticSeverity.ERROR }
              val hasWarn = lineDiags.any { it.severity == DiagnosticSeverity.WARNING }
              val foldBlock = if (settings.codeFoldingEnabled) foldableByLine[lineNum] else null
              val isCollapsed = lineNum in collapsedStartLines

              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height((settings.fontSizeSp * 1.48f).dp),
              ) {
                if (hasErr || hasWarn) {
                  Box(
                    modifier = Modifier
                      .size(6.dp)
                      .clip(RoundedCornerShape(3.dp))
                      .background(if (hasErr) palette.errorUnderline else palette.warningUnderline),
                  )
                  Spacer(modifier = Modifier.width(3.dp))
                }
                Text(
                  text = lineNum.toString().padStart(3, ' '),
                  style = codeStyle.copy(
                    color = if (isCurrent) palette.type else palette.lineNumberColor,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                  ),
                )
                if (foldBlock != null) {
                  Icon(
                    imageVector = if (isCollapsed) Icons.Rounded.UnfoldMore else Icons.Rounded.UnfoldLess,
                    contentDescription = "Toggle fold at line $lineNum",
                    tint = palette.lineNumberColor,
                    modifier = Modifier
                      .size(13.dp)
                      .clickable { onToggleFold(lineNum) },
                  )
                }
              }
            }
          }
          Box(
            modifier = Modifier
              .width(1.dp)
              .fillMaxHeight()
              .background(palette.currentLineBackground),
          )
        }

        val fieldModifier = Modifier
          .weight(1f)
          .let { if (settings.wordWrap) it else it.horizontalScroll(horizontalScroll) }
          .padding(horizontal = 12.dp, vertical = 12.dp)
          .testTag("ide_code_editor_input")

        BasicTextField(
          value = editorValue,
          onValueChange = onValueChange,
          textStyle = codeStyle,
          cursorBrush = SolidColor(palette.type),
          visualTransformation = syntaxTransformation,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
          ),
          modifier = fieldModifier,
          decorationBox = { innerTextField ->
            if (editorValue.text.isEmpty()) {
              Text(
                text = "// Write ${language.displayName} code here...",
                style = codeStyle.copy(color = palette.comment),
              )
            }
            innerTextField()
          },
        )
      }

      // Status Pill (Line/Col + Diagnostics count + clickable Language Mode picker)
      Surface(
        color = palette.gutterBackground.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(8.dp)
          .clip(RoundedCornerShape(10.dp))
          .clickable(onClick = onOpenLanguagePicker)
          .testTag("ide_language_status_pill"),
      ) {
        val errCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
        val warnCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
        Text(
          text = "Ln $cursorLine, Col $cursorCol · ${language.displayName} ▾" +
            (if (errCount > 0) " · $errCount err" else "") +
            (if (warnCount > 0) " · $warnCount warn" else ""),
          style = MaterialTheme.typography.labelSmall,
          color = if (errCount > 0) palette.errorUnderline else palette.lineNumberColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }

    // Live Autocomplete Suggestion Strip
    AnimatedVisibility(visible = completions.isNotEmpty() && settings.autocompleteEnabled) {
      Column {
        HorizontalDivider(color = palette.currentLineBackground)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(palette.gutterBackground)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          completions.forEachIndexed { idx, item ->
            Surface(
              color = palette.currentLineBackground,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onApplyCompletion(item) }
                .testTag("ide_completion_$idx"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Surface(
                  color = palette.type.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = item.kind.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.type,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
                Column {
                  Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = palette.textPrimary,
                  )
                  Text(
                    text = if (item.autoImportLine != null) "+auto-import · ${item.detail}" else item.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.comment,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Mobile IDE Quick-Symbol & Code Intelligence Accessory Toolbar
    HorizontalDivider(color = palette.currentLineBackground)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(palette.gutterBackground)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 6.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IdeAccessoryIconBtn(
        icon = Icons.AutoMirrored.Rounded.Undo,
        desc = "Undo",
        enabled = canUndo,
        palette = palette,
        onClick = onUndo,
      )
      IdeAccessoryIconBtn(
        icon = Icons.AutoMirrored.Rounded.Redo,
        desc = "Redo",
        enabled = canRedo,
        palette = palette,
        onClick = onRedo,
      )
      IdeAccessoryIconBtn(
        icon = Icons.Rounded.FormatAlignLeft,
        desc = "Format Code",
        enabled = true,
        palette = palette,
        onClick = onFormatDocument,
      )
      IdeAccessoryIconBtn(
        icon = Icons.Rounded.Code,
        desc = "Toggle Comment",
        enabled = true,
        palette = palette,
        onClick = onToggleComment,
      )
      IdeAccessoryIconBtn(
        icon = Icons.Rounded.AutoFixHigh,
        desc = "Go to Definition",
        enabled = true,
        palette = palette,
        onClick = onGoToDefinition,
      )

      val indentStr = " ".repeat(settings.tabSize)
      IdeSymbolKey("Tab", palette) { onInsertSymbol(indentStr, 0) }
      IdeSymbolKey("{ }", palette) { onInsertSymbol("{}", 1) }
      IdeSymbolKey("( )", palette) { onInsertSymbol("()", 1) }
      IdeSymbolKey("[ ]", palette) { onInsertSymbol("[]", 1) }
      IdeSymbolKey("< >", palette) { onInsertSymbol("<>", 1) }
      IdeSymbolKey("=>", palette) { onInsertSymbol(" => ", 0) }
      IdeSymbolKey("=", palette) { onInsertSymbol(" = ", 0) }
      IdeSymbolKey(";", palette) { onInsertSymbol(";", 0) }
      IdeSymbolKey(":", palette) { onInsertSymbol(": ", 0) }
      IdeSymbolKey("\"", palette) { onInsertSymbol("\"\"", 1) }
      IdeSymbolKey("'", palette) { onInsertSymbol("''", 1) }
      IdeSymbolKey("Refs", palette) { onFindReferences() }
      IdeSymbolKey("Docs", palette) { onShowHover() }
    }
  }
}

@Composable
private fun IdeAccessoryIconBtn(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  desc: String,
  enabled: Boolean,
  palette: EditorThemePalette,
  onClick: () -> Unit,
) {
  IconButton(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.size(36.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = desc,
      tint = if (enabled) palette.textPrimary else palette.lineNumberColor.copy(alpha = 0.4f),
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun IdeSymbolKey(
  label: String,
  palette: EditorThemePalette,
  onClick: () -> Unit,
) {
  Surface(
    color = palette.currentLineBackground,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable(onClick = onClick),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
      color = palette.textPrimary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
    )
  }
}

@Composable
private fun FindReplaceBar(
  findQuery: String,
  replaceQuery: String,
  onUpdate: (String, String) -> Unit,
  onFindNext: () -> Unit,
  onReplaceAll: () -> Unit,
  onClose: () -> Unit,
) {
  val colors = DevSphereTheme.colors
  Surface(
    color = colors.colorSurfaceElevated,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = findQuery,
          onValueChange = { onUpdate(it, replaceQuery) },
          placeholder = { Text("Find in file") },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("ide_find_input"),
        )
        TextButton(onClick = onFindNext) { Text("Next") }
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
          Icon(LucideIcons.X, contentDescription = "Close Find", tint = colors.colorTextSecondary)
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = replaceQuery,
          onValueChange = { onUpdate(findQuery, it) },
          placeholder = { Text("Replace with") },
          singleLine = true,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier
            .weight(1f)
            .testTag("ide_replace_input"),
        )
        TextButton(onClick = onReplaceAll) { Text("Replace All") }
      }
    }
  }
}
