package com.example.feature.ide.engine

import com.example.core.database.WorkspaceFileEntity

enum class CompletionKind(val badge: String) {
  SYMBOL("SYM"),
  KEYWORD("KW"),
  API("API"),
  TAG("TAG"),
  CSS("CSS"),
  FILE("FILE"),
  SNIPPET("SNP"),
}

data class CompletionSuggestion(
  val label: String,
  val insertText: String,
  val detail: String,
  val kind: CompletionKind,
  val replacePrefixLength: Int,
  val autoImportLine: String? = null,
)

object AutocompleteEngine {

  private val htmlTags = listOf(
    "div", "span", "section", "main", "header", "footer", "nav", "article",
    "h1", "h2", "h3", "p", "a", "button", "input", "form", "label", "img",
    "ul", "ol", "li", "table", "thead", "tbody", "tr", "th", "td",
    "script", "style", "link", "meta", "canvas", "svg",
  )

  private val htmlAttributes = listOf(
    "class=\"\"", "id=\"\"", "href=\"\"", "src=\"\"", "alt=\"\"", "type=\"\"",
    "placeholder=\"\"", "value=\"\"", "onClick={}", "className=\"\"", "v-if=\"\"",
    "v-for=\"\"", "v-model=\"\"", "bind:value={}", "on:click={}",
  )

  private val cssProperties = listOf(
    "display: flex;", "display: grid;", "flex-direction: column;",
    "justify-content: center;", "align-items: center;", "gap: 12px;",
    "padding: 16px;", "margin: 0;", "background: ", "color: ",
    "border-radius: 12px;", "border: 1px solid ", "font-size: 16px;",
    "font-weight: 600;", "width: 100%;", "height: 100%;",
    "position: relative;", "box-shadow: 0 8px 24px rgba(0,0,0,0.2);",
    "transition: all 0.2s ease;", "grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));",
  )

  private val flutterSnippets = listOf(
    "Scaffold(" to "Scaffold(\n  appBar: AppBar(title: const Text('Title')),\n  body: const Center(child: Text('Hello')),\n)",
    "Column(" to "Column(\n  mainAxisAlignment: MainAxisAlignment.center,\n  children: [\n    \n  ],\n)",
    "Row(" to "Row(\n  mainAxisAlignment: MainAxisAlignment.spaceBetween,\n  children: [\n    \n  ],\n)",
    "ElevatedButton(" to "ElevatedButton(\n  onPressed: () {},\n  child: const Text('Action'),\n)",
    "StatelessWidget" to "class MyWidget extends StatelessWidget {\n  const MyWidget({super.key});\n\n  @override\n  Widget build(BuildContext context) {\n    return const SizedBox();\n  }\n}",
    "StatefulWidget" to "class MyScreen extends StatefulWidget {\n  const MyScreen({super.key});\n  @override\n  State<MyScreen> createState() => _MyScreenState();\n}\n\nclass _MyScreenState extends State<MyScreen> {\n  @override\n  Widget build(BuildContext context) {\n    return const Scaffold();\n  }\n}",
    "ListView.builder" to "ListView.builder(\n  itemCount: items.length,\n  itemBuilder: (context, index) {\n    return ListTile(title: Text(items[index].toString()));\n  },\n)",
  )

  private val composeModifierChains = listOf(
    "fillMaxWidth()" to "fillMaxWidth()",
    "fillMaxSize()" to "fillMaxSize()",
    "padding(16.dp)" to "padding(16.dp)",
    "padding(horizontal = 16.dp, vertical = 12.dp)" to "padding(horizontal = 16.dp, vertical = 12.dp)",
    "clickable { }" to "clickable { }",
    "clip(RoundedCornerShape(12.dp))" to "clip(RoundedCornerShape(12.dp))",
    "background(MaterialTheme.colorScheme.surface)" to "background(MaterialTheme.colorScheme.surface)",
    "weight(1f)" to "weight(1f)",
    "height(48.dp)" to "height(48.dp)",
  )

  private val composeSnippets = listOf(
    "@Composable" to "@Composable\nfun NewSection(modifier: Modifier = Modifier) {\n  Column(modifier = modifier.padding(16.dp)) {\n    Text(\"New Section\")\n  }\n}",
    "remember" to "remember { mutableStateOf(\"\") }",
    "LazyColumn" to "LazyColumn(\n  verticalArrangement = Arrangement.spacedBy(8.dp),\n) {\n  items(items) { item ->\n    Text(item.toString())\n  }\n}",
    "Scaffold" to "Scaffold(\n  topBar = { TopAppBar(title = { Text(\"Screen\") }) },\n) { innerPadding ->\n  Column(modifier = Modifier.padding(innerPadding)) {\n    \n  }\n}",
  )

  private val nextjsSnippets = listOf(
    "\"use client\";" to "\"use client\";\n",
    "\"use server\";" to "\"use server\";\n",
    "NextResponse.json" to "NextResponse.json({ ok: true }, { status: 200 })",
    "generateMetadata" to "export async function generateMetadata() {\n  return { title: \"DevSphere Page\" };\n}",
  )

  private val manifestPermissions = listOf(
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.CAMERA",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.VIBRATE",
  )

  fun suggest(
    content: String,
    cursorPosition: Int,
    activeFile: WorkspaceFileEntity,
    projectFiles: List<WorkspaceFileEntity>,
    projectSymbols: List<CodeSymbol>,
  ): List<CompletionSuggestion> {
    val safeCursor = cursorPosition.coerceIn(0, content.length)
    val beforeCursor = content.substring(0, safeCursor)
    val currentLineStart = beforeCursor.lastIndexOf('\n').let { if (it < 0) 0 else it + 1 }
    val lineBeforeCursor = beforeCursor.substring(currentLineStart)
    val lang = IdeLanguage.byId(activeFile.languageId)

    val suggestions = mutableListOf<CompletionSuggestion>()

    // 0. Compose Modifier chain completion after `.`
    if (lang == IdeLanguage.KOTLIN) {
      val modMatch = Regex("""(?:Modifier(?:\.[A-Za-z0-9_]+\([^)]*\))*)\.([A-Za-z0-9_]*)$""").find(lineBeforeCursor)
      if (modMatch != null) {
        val typed = modMatch.groupValues[1]
        composeModifierChains
          .filter { typed.isEmpty() || it.first.startsWith(typed, ignoreCase = true) }
          .take(8)
          .forEach { (label, insert) ->
            suggestions += CompletionSuggestion(
              label = ".$label",
              insertText = insert,
              detail = "Jetpack Compose Modifier",
              kind = CompletionKind.API,
              replacePrefixLength = typed.length,
            )
          }
        if (suggestions.isNotEmpty()) return suggestions
      }
    }

    // 0b. AndroidManifest permission suggestions
    if (lang == IdeLanguage.XML && activeFile.name.equals("AndroidManifest.xml", ignoreCase = true)) {
      val permMatch = Regex("""android\.permission\.([A-Z_]*)$""").find(lineBeforeCursor)
      if (permMatch != null) {
        val typed = permMatch.groupValues[0]
        manifestPermissions
          .filter { it.startsWith(typed, ignoreCase = true) }
          .forEach { perm ->
            suggestions += CompletionSuggestion(
              label = perm,
              insertText = perm,
              detail = "Android Manifest Permission",
              kind = CompletionKind.API,
              replacePrefixLength = typed.length,
            )
          }
        if (suggestions.isNotEmpty()) return suggestions
      }
    }

    // 1. File path completion inside import / src / href quotes
    val pathQuoteMatch = Regex("""(?:from|import|src|href)\s*[=(]?\s*["']([^"']*)$""").find(lineBeforeCursor)
    if (pathQuoteMatch != null) {
      val typedPath = pathQuoteMatch.groupValues[1]
      val cleanTyped = typedPath.removePrefix("./")
      projectFiles
        .filter { !it.isDirectory && it.id != activeFile.id }
        .filter { cleanTyped.isEmpty() || it.path.contains(cleanTyped, ignoreCase = true) }
        .take(8)
        .forEach { file ->
          val rel = if (file.path.startsWith("./")) file.path else "./${file.path}"
          suggestions += CompletionSuggestion(
            label = file.path,
            insertText = rel,
            detail = "Project file (${IdeLanguage.byId(file.languageId).displayName})",
            kind = CompletionKind.FILE,
            replacePrefixLength = typedPath.length,
          )
        }
      if (suggestions.isNotEmpty()) return suggestions
    }

    // 2. HTML / JSX / Vue / Svelte tag completion after `<`
    val isMarkupLang = lang in setOf(
      IdeLanguage.HTML, IdeLanguage.XML, IdeLanguage.JSX, IdeLanguage.TSX,
      IdeLanguage.VUE, IdeLanguage.SVELTE,
    )
    if (isMarkupLang) {
      val tagMatch = Regex("""<([A-Za-z0-9_-]*)$""").find(lineBeforeCursor)
      if (tagMatch != null) {
        val prefix = tagMatch.groupValues[1]
        htmlTags
          .filter { prefix.isEmpty() || it.startsWith(prefix, ignoreCase = true) }
          .take(8)
          .forEach { tag ->
            val snippet = if (tag in setOf("img", "input", "meta", "link")) "<$tag />" else "<$tag></$tag>"
            suggestions += CompletionSuggestion(
              label = "<$tag>",
              insertText = snippet,
              detail = "HTML element",
              kind = CompletionKind.TAG,
              replacePrefixLength = prefix.length + 1,
            )
          }
        // Also suggest React/Vue/Svelte component symbols!
        projectSymbols
          .filter { it.kind == SymbolKind.COMPONENT && (prefix.isEmpty() || it.name.startsWith(prefix, ignoreCase = true)) }
          .take(5)
          .forEach { sym ->
            suggestions += CompletionSuggestion(
              label = "<${sym.name} />",
              insertText = "<${sym.name} />",
              detail = "Component in ${sym.filePath}",
              kind = CompletionKind.SYMBOL,
              replacePrefixLength = prefix.length + 1,
            )
          }
        return suggestions
      }

      // Attribute completion inside open tag `<tag ...`
      val insideOpenTag = lineBeforeCursor.lastIndexOf('<') > lineBeforeCursor.lastIndexOf('>')
      val attrPrefix = Regex("""\s([A-Za-z0-9_:-]*)$""").find(lineBeforeCursor)?.groupValues?.get(1)
      if (insideOpenTag && attrPrefix != null) {
        htmlAttributes
          .filter { attrPrefix.isEmpty() || it.startsWith(attrPrefix, ignoreCase = true) }
          .take(8)
          .forEach { attr ->
            suggestions += CompletionSuggestion(
              label = attr.substringBefore('='),
              insertText = attr,
              detail = "Attribute",
              kind = CompletionKind.TAG,
              replacePrefixLength = attrPrefix.length,
            )
          }
      }
    }

    // 3. CSS / SCSS / Sass / Less property completion
    if (lang in setOf(IdeLanguage.CSS, IdeLanguage.SCSS, IdeLanguage.SASS, IdeLanguage.LESS)) {
      val cssPrefix = Regex("""([a-z-]*)$""").find(lineBeforeCursor.trimStart())?.groupValues?.get(1).orEmpty()
      if (cssPrefix.isNotEmpty() || lineBeforeCursor.trim().isEmpty()) {
        cssProperties
          .filter { cssPrefix.isEmpty() || it.startsWith(cssPrefix, ignoreCase = true) }
          .take(8)
          .forEach { prop ->
            suggestions += CompletionSuggestion(
              label = prop.substringBefore(':'),
              insertText = prop,
              detail = "CSS property",
              kind = CompletionKind.CSS,
              replacePrefixLength = cssPrefix.length,
            )
          }
      }
    }

    // 4. Identifier completion (framework snippets + symbols + builtins + keywords)
    val wordMatch = Regex("""([@A-Za-z_$"][A-Za-z0-9_$.]*)$""").find(lineBeforeCursor) ?: return suggestions.take(10)
    val prefix = wordMatch.groupValues[1]
    if (prefix.isEmpty()) return suggestions.take(10)

    val seen = HashSet<String>()

    when (lang) {
      IdeLanguage.DART -> flutterSnippets.forEach { (label, snippet) ->
        if (label.startsWith(prefix, ignoreCase = true) && seen.add(label)) {
          suggestions += CompletionSuggestion(
            label = label,
            insertText = snippet,
            detail = "Flutter Widget Snippet",
            kind = CompletionKind.SNIPPET,
            replacePrefixLength = prefix.length,
          )
        }
      }
      IdeLanguage.KOTLIN -> composeSnippets.forEach { (label, snippet) ->
        if (label.startsWith(prefix, ignoreCase = true) && seen.add(label)) {
          suggestions += CompletionSuggestion(
            label = label,
            insertText = snippet,
            detail = "Jetpack Compose Snippet",
            kind = CompletionKind.SNIPPET,
            replacePrefixLength = prefix.length,
          )
        }
      }
      IdeLanguage.JSX, IdeLanguage.TSX, IdeLanguage.TYPESCRIPT, IdeLanguage.JAVASCRIPT -> {
        nextjsSnippets.forEach { (label, snippet) ->
          if (label.startsWith(prefix, ignoreCase = true) && seen.add(label)) {
            suggestions += CompletionSuggestion(
              label = label,
              insertText = snippet,
              detail = "Next.js / React Snippet",
              kind = CompletionKind.SNIPPET,
              replacePrefixLength = prefix.length,
            )
          }
        }
      }
      else -> Unit
    }

    // Project symbols (prioritize current file, then other files with optional auto-import)
    val sortedSymbols = projectSymbols.sortedByDescending { it.fileId == activeFile.id }
    for (sym in sortedSymbols) {
      if (sym.name.startsWith(prefix, ignoreCase = true) && sym.name != prefix && seen.add(sym.name)) {
        val needsImport = sym.fileId != activeFile.id &&
          !content.contains(sym.name) &&
          lang in setOf(IdeLanguage.JAVASCRIPT, IdeLanguage.TYPESCRIPT, IdeLanguage.JSX, IdeLanguage.TSX)
        val importPath = if (needsImport) {
          "./" + sym.filePath.substringBeforeLast('.')
        } else null
        val importStmt = importPath?.let { "import { ${sym.name} } from \"$it\";" }
        val insert = if (sym.kind == SymbolKind.FUNCTION) "${sym.name}()" else sym.name
        suggestions += CompletionSuggestion(
          label = sym.name,
          insertText = insert,
          detail = "${sym.kind.shortLabel} · ${sym.filePath}:${sym.line}",
          kind = CompletionKind.SYMBOL,
          replacePrefixLength = prefix.length,
          autoImportLine = importStmt,
        )
      }
    }

    // Language builtins / APIs
    for (api in lang.builtins) {
      if (api.startsWith(prefix, ignoreCase = true) && api != prefix && seen.add(api)) {
        suggestions += CompletionSuggestion(
          label = api,
          insertText = api,
          detail = "${lang.displayName} API",
          kind = CompletionKind.API,
          replacePrefixLength = prefix.length,
        )
      }
    }

    // Language keywords
    for (kw in lang.keywords) {
      if (kw.startsWith(prefix, ignoreCase = true) && kw != prefix && seen.add(kw)) {
        suggestions += CompletionSuggestion(
          label = kw,
          insertText = kw,
          detail = "${lang.displayName} keyword",
          kind = CompletionKind.KEYWORD,
          replacePrefixLength = prefix.length,
        )
      }
    }

    return suggestions.take(12)
  }
}
