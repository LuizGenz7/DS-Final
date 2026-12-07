package com.example.feature.ide.engine

import com.example.core.database.WorkspaceFileEntity

enum class PreviewModeKind(
  val label: String,
  val badge: String,
  val isInteractive: Boolean,
  val description: String,
) {
  BROWSER_INTERACTIVE(
    label = "Browser Interactive Preview",
    badge = "Browser Live",
    isInteractive = true,
    description = "Rendered live inside Android WebView with DOM events and console capture.",
  ),
  STATIC_DESIGN_PREVIEW(
    label = "Static Design / Hierarchy Preview",
    badge = "Static AST",
    isInteractive = false,
    description = "Honest static source & widget/route hierarchy summary (connect Cloud Runner for native/SSR execution).",
  ),
  FLUTTER_WEB_RUNTIME(
    label = "Flutter Web Runtime",
    badge = "Flutter Web",
    isInteractive = true,
    description = "Live interactive Flutter Web session served by DevSphere Cloud Runner.",
  ),
  REMOTE_DEV_SERVER(
    label = "Remote Dev Server",
    badge = "Cloud Server",
    isInteractive = true,
    description = "Live Vite / Next.js dev server streamed from DevSphere Cloud Runner.",
  ),
  REMOTE_ANDROID_EMULATOR(
    label = "Remote Android Emulator",
    badge = "Remote Device",
    isInteractive = true,
    description = "Interactive Android session hosted on DevSphere Cloud Runner.",
  ),
}

data class UiHierarchyNode(
  val name: String,
  val category: String,
  val fileId: String,
  val filePath: String,
  val line: Int,
  val detail: String,
  val depth: Int = 0,
)

enum class DiffKind {
  CONTEXT,
  ADDED,
  REMOVED,
}

data class DiffLine(
  val kind: DiffKind,
  val oldLineNumber: Int?,
  val newLineNumber: Int?,
  val text: String,
)

object UiStructureInspector {

  private val flutterWidgetNames = setOf(
    "MaterialApp", "CupertinoApp", "Scaffold", "AppBar", "Column", "Row", "Container",
    "Center", "Padding", "SizedBox", "Expanded", "Flexible", "Stack", "Positioned",
    "ListView", "GridView", "Card", "Text", "ElevatedButton", "FilledButton",
    "OutlinedButton", "TextButton", "IconButton", "FloatingActionButton", "Icon",
    "TextField", "SafeArea", "SingleChildScrollView", "CircularProgressIndicator",
  )

  private val composeWidgetNames = setOf(
    "Scaffold", "TopAppBar", "Column", "Row", "Box", "Surface", "Card", "ElevatedCard",
    "LazyColumn", "LazyRow", "Text", "Button", "FilledTonalButton", "OutlinedButton",
    "TextButton", "IconButton", "FloatingActionButton", "ExtendedFloatingActionButton",
    "Icon", "OutlinedTextField", "TextField", "Spacer", "HorizontalDivider",
    "CircularProgressIndicator", "NavigationBar", "ModalBottomSheet", "AlertDialog",
  )

  fun inspectProjectUi(
    files: List<WorkspaceFileEntity>,
    activeFile: WorkspaceFileEntity?,
  ): List<UiHierarchyNode> {
    val ordered = buildList {
      if (activeFile != null && !activeFile.isDirectory) add(activeFile)
      files.filter { !it.isDirectory && it.id != activeFile?.id }.take(12).forEach { add(it) }
    }

    val nodes = mutableListOf<UiHierarchyNode>()
    for (file in ordered) {
      val lang = IdeLanguage.byId(file.languageId)
      val pathLower = file.path.lowercase()

      // Next.js App / Pages Router routes
      if ((pathLower.contains("/app/") || pathLower.startsWith("app/") ||
          pathLower.contains("/pages/") || pathLower.startsWith("pages/")) &&
        (lang == IdeLanguage.TSX || lang == IdeLanguage.JSX)
      ) {
        val routePath = inferNextRoute(file.path)
        if (routePath != null) {
          nodes += UiHierarchyNode(
            name = "Route $routePath",
            category = if (file.content.contains("use client")) "Client Route" else "Server / Page Route",
            fileId = file.id,
            filePath = file.path,
            line = 1,
            detail = file.name,
            depth = 0,
          )
        }
      }

      when (lang) {
        IdeLanguage.DART -> nodes += inspectDartFile(file)
        IdeLanguage.KOTLIN -> nodes += inspectComposeFile(file)
        IdeLanguage.JSX, IdeLanguage.TSX -> nodes += inspectReactFile(file)
        IdeLanguage.HTML -> nodes += inspectHtmlFile(file)
        else -> Unit
      }
      if (nodes.size >= 80) break
    }
    return nodes.take(80)
  }

  private fun inferNextRoute(path: String): String? {
    val norm = path.replace('\\', '/')
    val appSegment = norm.substringAfter("app/", "")
    if (appSegment.isNotBlank() && appSegment != norm) {
      val file = appSegment.substringAfterLast('/')
      if (file.startsWith("page.") || file.startsWith("layout.") || file.startsWith("route.")) {
        val dir = appSegment.substringBeforeLast('/', "")
        val clean = if (dir.isBlank()) "/" else "/$dir"
        return "$clean (${file.substringBefore('.')})"
      }
    }
    val pagesSegment = norm.substringAfter("pages/", "")
    if (pagesSegment.isNotBlank() && pagesSegment != norm) {
      val withoutExt = pagesSegment.substringBeforeLast('.')
      val clean = if (withoutExt == "index") "/" else "/${withoutExt.removeSuffix("/index")}"
      return clean
    }
    return null
  }

  private fun inspectDartFile(file: WorkspaceFileEntity): List<UiHierarchyNode> {
    val out = mutableListOf<UiHierarchyNode>()
    val classRegex = Regex("""class\s+([A-Za-z_][A-Za-z0-9_]*)\s+extends\s+(StatelessWidget|StatefulWidget|State<[^>]+>)""")
    val widgetCallRegex = Regex("""\b([A-Z][A-Za-z0-9_]*)\s*\(""")
    val lines = file.content.lines()
    for (i in lines.indices) {
      val line = lines[i]
      val clsMatch = classRegex.find(line)
      if (clsMatch != null) {
        out += UiHierarchyNode(
          name = clsMatch.groupValues[1],
          category = clsMatch.groupValues[2],
          fileId = file.id,
          filePath = file.path,
          line = i + 1,
          detail = line.trim().take(70),
          depth = 0,
        )
      }
      for (m in widgetCallRegex.findAll(line)) {
        val w = m.groupValues[1]
        if (w in flutterWidgetNames) {
          out += UiHierarchyNode(
            name = w,
            category = "Widget",
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            detail = line.trim().take(70),
            depth = 1,
          )
        }
      }
    }
    return out
  }

  private fun inspectComposeFile(file: WorkspaceFileEntity): List<UiHierarchyNode> {
    val out = mutableListOf<UiHierarchyNode>()
    val lines = file.content.lines()
    val callRegex = Regex("""\b([A-Z][A-Za-z0-9_]*)\s*(?:\(|\{)""")
    var nextIsComposable = false
    for (i in lines.indices) {
      val trimmed = lines[i].trim()
      if (trimmed.startsWith("@Composable")) {
        nextIsComposable = true
        continue
      }
      if (nextIsComposable) {
        val fnMatch = Regex("""fun\s+([A-Za-z_][A-Za-z0-9_]*)""").find(trimmed)
        if (fnMatch != null) {
          out += UiHierarchyNode(
            name = "@Composable ${fnMatch.groupValues[1]}",
            category = "Composable",
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            detail = trimmed.take(70),
            depth = 0,
          )
          nextIsComposable = false
          continue
        }
        if (trimmed.isNotEmpty() && !trimmed.startsWith("@")) nextIsComposable = false
      }
      for (m in callRegex.findAll(trimmed)) {
        val name = m.groupValues[1]
        if (name in composeWidgetNames) {
          out += UiHierarchyNode(
            name = name,
            category = "Compose UI",
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            detail = trimmed.take(70),
            depth = 1,
          )
        }
      }
    }
    return out
  }

  private fun inspectReactFile(file: WorkspaceFileEntity): List<UiHierarchyNode> {
    val out = mutableListOf<UiHierarchyNode>()
    val lines = file.content.lines()
    val compRegex = Regex("""(?:export\s+(?:default\s+)?)?(?:async\s+)?function\s+([A-Z][A-Za-z0-9_]*)""")
    val tagRegex = Regex("""<([A-Za-z][A-Za-z0-9.]*)""")
    for (i in lines.indices) {
      val trimmed = lines[i].trim()
      compRegex.find(trimmed)?.let { m ->
        out += UiHierarchyNode(
          name = m.groupValues[1],
          category = "Component",
          fileId = file.id,
          filePath = file.path,
          line = i + 1,
          detail = trimmed.take(70),
          depth = 0,
        )
      }
      for (m in tagRegex.findAll(trimmed)) {
        val tag = m.groupValues[1]
        if (tag.first().isUpperCase() || tag in setOf("main", "section", "header", "nav", "form", "button")) {
          out += UiHierarchyNode(
            name = "<$tag>",
            category = if (tag.first().isUpperCase()) "JSX Component" else "Element",
            fileId = file.id,
            filePath = file.path,
            line = i + 1,
            detail = trimmed.take(70),
            depth = 1,
          )
        }
      }
    }
    return out
  }

  private fun inspectHtmlFile(file: WorkspaceFileEntity): List<UiHierarchyNode> {
    val out = mutableListOf<UiHierarchyNode>()
    val lines = file.content.lines()
    val tagRegex = Regex("""<(header|nav|main|section|article|aside|footer|form|button|table|canvas)\b""")
    for (i in lines.indices) {
      val trimmed = lines[i].trim()
      tagRegex.findAll(trimmed).forEach { m ->
        out += UiHierarchyNode(
          name = "<${m.groupValues[1]}>",
          category = "HTML Landmark",
          fileId = file.id,
          filePath = file.path,
          line = i + 1,
          detail = trimmed.take(70),
          depth = 0,
        )
      }
    }
    return out
  }

  fun computeUnifiedDiff(savedText: String, currentText: String): List<DiffLine> {
    if (savedText == currentText) return emptyList()
    val oldLines = savedText.lines()
    val newLines = currentText.lines()
    val n = oldLines.size
    val m = newLines.size

    // Guard quadratic DP for very large files by prefix/suffix trimming + fallback hunking
    var prefix = 0
    while (prefix < n && prefix < m && oldLines[prefix] == newLines[prefix]) prefix++
    var suffix = 0
    while (suffix < n - prefix && suffix < m - prefix &&
      oldLines[n - 1 - suffix] == newLines[m - 1 - suffix]
    ) suffix++

    val midOld = oldLines.subList(prefix, n - suffix)
    val midNew = newLines.subList(prefix, m - suffix)
    val result = mutableListOf<DiffLine>()

    val contextStart = (prefix - 2).coerceAtLeast(0)
    for (i in contextStart until prefix) {
      result += DiffLine(DiffKind.CONTEXT, i + 1, i + 1, oldLines[i])
    }

    if (midOld.size * midNew.size <= 40_000) {
      val dp = Array(midOld.size + 1) { IntArray(midNew.size + 1) }
      for (i in midOld.indices.reversed()) {
        for (j in midNew.indices.reversed()) {
          dp[i][j] = if (midOld[i] == midNew[j]) {
            dp[i + 1][j + 1] + 1
          } else {
            maxOf(dp[i + 1][j], dp[i][j + 1])
          }
        }
      }
      var i = 0
      var j = 0
      while (i < midOld.size && j < midNew.size) {
        when {
          midOld[i] == midNew[j] -> {
            result += DiffLine(DiffKind.CONTEXT, prefix + i + 1, prefix + j + 1, midOld[i])
            i++; j++
          }
          dp[i + 1][j] >= dp[i][j + 1] -> {
            result += DiffLine(DiffKind.REMOVED, prefix + i + 1, null, midOld[i])
            i++
          }
          else -> {
            result += DiffLine(DiffKind.ADDED, null, prefix + j + 1, midNew[j])
            j++
          }
        }
      }
      while (i < midOld.size) {
        result += DiffLine(DiffKind.REMOVED, prefix + i + 1, null, midOld[i])
        i++
      }
      while (j < midNew.size) {
        result += DiffLine(DiffKind.ADDED, null, prefix + j + 1, midNew[j])
        j++
      }
    } else {
      midOld.forEachIndexed { idx, line ->
        result += DiffLine(DiffKind.REMOVED, prefix + idx + 1, null, line)
      }
      midNew.forEachIndexed { idx, line ->
        result += DiffLine(DiffKind.ADDED, null, prefix + idx + 1, line)
      }
    }

    val tailEnd = minOf(suffix, 2)
    for (k in 0 until tailEnd) {
      val oldIdx = n - suffix + k
      val newIdx = m - suffix + k
      result += DiffLine(DiffKind.CONTEXT, oldIdx + 1, newIdx + 1, oldLines[oldIdx])
    }
    return result
  }
}
