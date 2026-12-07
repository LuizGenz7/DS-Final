package com.example.feature.ide.execution

import com.example.core.database.WorkspaceFileEntity
import com.example.feature.ide.engine.IdeLanguage
import java.io.ByteArrayInputStream
import java.io.InputStream
import org.json.JSONObject

object WebPreviewBuilder {

  const val PREVIEW_ORIGIN = "https://preview.devsphere.local/"

  private val consoleBridgeScript = """
    <script>
      (function() {
        if (window.__dsBridgeInstalled) return;
        window.__dsBridgeInstalled = true;
        const serialize = (args) => Array.from(args).map(v => {
          if (typeof v === 'object' && v !== null) {
            try { return JSON.stringify(v); } catch (_) { return String(v); }
          }
          return String(v);
        }).join(' ');
        ['log', 'info', 'warn', 'error'].forEach(level => {
          const orig = console[level] ? console[level].bind(console) : function() {};
          console[level] = function() {
            orig.apply(console, arguments);
            if (window.DevSpherePreview && window.DevSpherePreview.onConsole) {
              window.DevSpherePreview.onConsole(level, serialize(arguments));
            }
          };
        });
        window.addEventListener('error', function(ev) {
          if (window.DevSpherePreview && window.DevSpherePreview.onConsole) {
            window.DevSpherePreview.onConsole('error', ev.message + ' (' + (ev.filename || '') + ':' + ev.lineno + ')');
          }
        });
      })();
    </script>
  """.trimIndent()

  private fun buildEnvBootstrapScript(envVars: Map<String, String>): String {
    if (envVars.isEmpty()) return ""
    val json = JSONObject().apply {
      envVars.forEach { (k, v) ->
        // Never leak private secrets into client JS unless public or explicitly referenced safely
        if (k.startsWith("NEXT_PUBLIC_") || k.startsWith("VITE_") || k.startsWith("PUBLIC_") || k == "NODE_ENV") {
          put(k, v)
        }
      }
    }
    return "<script>window.process = window.process || { env: $json };</script>\n"
  }

  fun resolvePreviewMode(
    activeFile: WorkspaceFileEntity?,
    allFiles: List<WorkspaceFileEntity>,
    cloudPreviewUrl: String? = null,
    detectedFramework: String? = null,
  ): com.example.feature.ide.engine.PreviewModeKind {
    val nonDirs = allFiles.filter { !it.isDirectory }
    val framework = detectedFramework ?: com.example.feature.ide.engine.IdeLanguage.detectProjectStack(nonDirs).second.orEmpty()
    val activeLang = activeFile?.let { IdeLanguage.byId(it.languageId) }

    if (!cloudPreviewUrl.isNullOrBlank()) {
      return when {
        framework.contains("Flutter", true) || activeLang == IdeLanguage.DART ->
          com.example.feature.ide.engine.PreviewModeKind.FLUTTER_WEB_RUNTIME
        else -> com.example.feature.ide.engine.PreviewModeKind.REMOTE_DEV_SERVER
      }
    }

    val hasFlutterOrNative = framework.contains("Flutter", true) ||
      framework.contains("Compose", true) ||
      framework.contains("Android", true) ||
      activeLang == IdeLanguage.DART ||
      activeLang == IdeLanguage.KOTLIN ||
      activeLang == IdeLanguage.JAVA ||
      activeLang == IdeLanguage.SWIFT

    if (hasFlutterOrNative && nonDirs.none { it.name.equals("index.html", true) }) {
      return com.example.feature.ide.engine.PreviewModeKind.STATIC_DESIGN_PREVIEW
    }

    return when (activeLang) {
      IdeLanguage.HTML, IdeLanguage.CSS, IdeLanguage.SCSS, IdeLanguage.SASS, IdeLanguage.LESS,
      IdeLanguage.JSX, IdeLanguage.TSX, IdeLanguage.VUE, IdeLanguage.SVELTE,
      IdeLanguage.MARKDOWN, IdeLanguage.MDX, IdeLanguage.JSON, IdeLanguage.CSV,
      IdeLanguage.JAVASCRIPT, IdeLanguage.TYPESCRIPT,
      -> com.example.feature.ide.engine.PreviewModeKind.BROWSER_INTERACTIVE
      IdeLanguage.XML -> if (activeFile.name.endsWith(".svg", true)) {
        com.example.feature.ide.engine.PreviewModeKind.BROWSER_INTERACTIVE
      } else {
        com.example.feature.ide.engine.PreviewModeKind.STATIC_DESIGN_PREVIEW
      }
      null -> if (nonDirs.any { it.name.equals("index.html", true) || it.name.endsWith(".jsx", true) || it.name.endsWith(".tsx", true) }) {
        com.example.feature.ide.engine.PreviewModeKind.BROWSER_INTERACTIVE
      } else {
        com.example.feature.ide.engine.PreviewModeKind.STATIC_DESIGN_PREVIEW
      }
      else -> com.example.feature.ide.engine.PreviewModeKind.STATIC_DESIGN_PREVIEW
    }
  }

  fun buildEntryHtml(
    activeFile: WorkspaceFileEntity?,
    allFiles: List<WorkspaceFileEntity>,
    envVars: Map<String, String> = emptyMap(),
  ): String {
    val nonDirs = allFiles.filter { !it.isDirectory }
    val activeLang = activeFile?.let { IdeLanguage.byId(it.languageId) }
    val envScript = buildEnvBootstrapScript(envVars)

    if (activeLang == IdeLanguage.MARKDOWN || activeLang == IdeLanguage.MDX) {
      return renderMarkdownHtml(activeFile?.name ?: "README.md", activeFile?.content.orEmpty())
    }
    if (activeLang == IdeLanguage.JSON && nonDirs.none { it.name.equals("index.html", true) }) {
      return renderJsonPreview(activeFile?.name ?: "data.json", activeFile?.content.orEmpty())
    }
    if (activeLang == IdeLanguage.CSV) {
      return renderCsvPreview(activeFile?.name ?: "data.csv", activeFile?.content.orEmpty())
    }
    if (activeLang == IdeLanguage.XML && activeFile?.name?.endsWith(".svg", true) == true) {
      return injectConsoleBridge(
        """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>body{display:grid;place-items:center;min-height:100vh;margin:0;background:#0d1017;color:#f1f4f9;}</style></head>
        <body>${activeFile.content}</body></html>""",
      )
    }
    if (activeLang == IdeLanguage.VUE) {
      return renderSfcPreview(activeFile?.name ?: "App.vue", activeFile?.content.orEmpty(), isVue = true)
    }
    if (activeLang == IdeLanguage.SVELTE) {
      return renderSfcPreview(activeFile?.name ?: "App.svelte", activeFile?.content.orEmpty(), isVue = false)
    }

    if (activeLang == IdeLanguage.DART || activeLang == IdeLanguage.KOTLIN || activeLang == IdeLanguage.JAVA || activeLang == IdeLanguage.SWIFT) {
      return renderStaticNativeDesignSummary(activeFile, nonDirs)
    }

    val htmlFile = if (activeLang == IdeLanguage.HTML) {
      activeFile
    } else {
      nonDirs.firstOrNull { it.path.equals("index.html", ignoreCase = true) }
        ?: nonDirs.firstOrNull { it.name.endsWith(".html", ignoreCase = true) }
    }

    val reactEntryFiles = buildList {
      if (activeLang == IdeLanguage.JSX || activeLang == IdeLanguage.TSX) {
        add(activeFile!!)
      }
      nonDirs.filter {
        it.id != activeFile?.id && (it.name.endsWith(".jsx", true) || it.name.endsWith(".tsx", true))
      }.forEach { add(it) }
    }

    val cssBundle = nonDirs.filter { it.name.endsWith(".css", true) }.joinToString("\n") { it.content }

    val baseHtml = if (htmlFile != null) {
      var html = htmlFile.content
      if (reactEntryFiles.isNotEmpty() && !html.contains("__dsRenderJsx")) {
        val combinedJsx = reactEntryFiles.joinToString("\n\n") { transpileSimpleJsx(it.content) }
        val miniReactRuntime = buildMiniReactBridge(combinedJsx)
        html = html.replace(Regex("""<script[^>]*type=["']text/babel["'][^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
        html = injectBeforeBodyEnd(html, miniReactRuntime)
      }
      injectConsoleBridge(envScript + html)
    } else if (reactEntryFiles.isNotEmpty()) {
      // Multi-file React / Next.js component entry resolution (page.tsx, App.tsx, index.tsx)
      val prioritized = reactEntryFiles.sortedBy { file ->
        when {
          activeFile != null && file.id == activeFile.id -> 0
          file.path.endsWith("app/page.tsx", true) || file.path.endsWith("app/page.jsx", true) -> 1
          file.path.endsWith("App.tsx", true) || file.path.endsWith("App.jsx", true) -> 2
          file.path.endsWith("pages/index.tsx", true) || file.path.endsWith("pages/index.jsx", true) -> 3
          else -> 4
        }
      }
      val combinedJsx = prioritized.joinToString("\n\n") { transpileSimpleJsx(it.content) }
      val rendered = buildMiniReactBridge(combinedJsx)
      injectConsoleBridge(
        """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        $envScript
        <style>body{font-family:system-ui,sans-serif;background:#0d1017;color:#f1f4f9;padding:16px;margin:0;}$cssBundle</style>
        </head><body><div id="root"></div>$rendered</body></html>""",
      )
    } else {
      val js = nonDirs.filter { it.name.endsWith(".js", true) }.joinToString("\n") { it.content }
      injectConsoleBridge(
        """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        $envScript
        <style>$cssBundle</style></head><body>
        <div style="font-family:system-ui,sans-serif;padding:20px;color:#e6edf7;background:#0d1017;min-height:100vh;">
          <h3>DevSphere Preview</h3>
          <p style="color:#a6b0c2;">Open or add an <code>index.html</code>, <code>.jsx</code>/<code>.tsx</code>, <code>.vue</code>, <code>.svelte</code>, <code>.md</code>, <code>.json</code>, or <code>.csv</code> file to render live here, or connect Cloud Runner for remote SSR/native execution.</p>
        </div>
        <script>$js</script></body></html>""",
      )
    }

    return baseHtml
  }

  private fun renderStaticNativeDesignSummary(
    activeFile: WorkspaceFileEntity?,
    files: List<WorkspaceFileEntity>,
  ): String {
    val stack = com.example.feature.ide.engine.IdeLanguage.detectProjectStack(files).second
      ?: activeFile?.let { IdeLanguage.byId(it.languageId).displayName }
      ?: "Project"
    val nodes = com.example.feature.ide.engine.UiStructureInspector.inspectProjectUi(files, activeFile)
    val nodeRows = if (nodes.isEmpty()) {
      "<p style='color:#94a3b8;'>No Widget or Composable declarations parsed yet in ${activeFile?.name ?: "this workspace"}.</p>"
    } else {
      nodes.take(28).joinToString("") { node ->
        val indent = node.depth * 18
        val safeName = node.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        "<div style='margin-left:${indent}px;padding:8px 10px;border-left:2px solid #6e8bff;background:#151c2c;border-radius:8px;margin-bottom:6px;'>" +
          "<strong style='color:#e6edf7;'>$safeName</strong> " +
          "<span style='color:#6e8bff;font-size:11px;'>[${node.category}] · ${node.filePath}:${node.line}</span>" +
          "</div>"
      }
    }
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <style>body{margin:0;padding:18px;font-family:system-ui,sans-serif;background:#0d1017;color:#e6edf7;line-height:1.5;}
      .badge{display:inline-block;padding:4px 10px;border-radius:999px;background:#263046;color:#fbbf24;font-size:12px;font-weight:600;margin-bottom:10px;}
      .note{padding:12px;border:1px solid #263046;border-radius:10px;background:#111726;color:#a6b0c2;font-size:13px;margin-bottom:14px;}</style></head>
      <body>
        <span class="badge">Static Design & Hierarchy Preview · $stack</span>
        <div class="note">
          Android phones cannot locally run a native Flutter Engine or Gradle/Compose compiler APK loop without an external SDK host.
          Connect a <strong>DevSphere Cloud Runner</strong> under <em>Tools → Toolchain &amp; .env</em> to run live <code>flutter run -d web-server</code> or build downloadable APKs/AABs.
        </div>
        <h4 style="margin:0 0 10px 0;">Parsed UI Tree (${nodes.size} nodes)</h4>
        $nodeRows
      </body></html>"""
  }

  private fun renderSfcPreview(title: String, source: String, isVue: Boolean): String {
    val style = Regex("""<style[^>]*>([\s\S]*?)</style>""", RegexOption.IGNORE_CASE)
      .find(source)?.groupValues?.get(1).orEmpty()
    val script = Regex("""<script[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
      .find(source)?.groupValues?.get(1).orEmpty()
    var template = if (isVue) {
      Regex("""<template[^>]*>([\s\S]*?)</template>""", RegexOption.IGNORE_CASE)
        .find(source)?.groupValues?.get(1).orEmpty()
    } else {
      source
        .replace(Regex("""<script[^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""<style[^>]*>[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
    }
    if (isVue) {
      template = template.replace(Regex("""@click\s*=\s*"([^"]+)""""), """onclick="$1()"""")
    }
    return injectConsoleBridge(
      """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <title>$title</title><style>$style</style></head>
      <body>$template<script>try{$script}catch(e){console.error(e.message);}</script></body></html>""",
    )
  }

  private fun renderJsonPreview(title: String, raw: String): String {
    val pretty = runCatching {
      val t = raw.trim()
      if (t.startsWith("[")) org.json.JSONArray(t).toString(2) else JSONObject(t).toString(2)
    }.getOrElse { raw }
    val escaped = pretty.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <title>$title</title>
      <style>body{margin:0;padding:16px;background:#0d1017;color:#a9dc76;font-family:monospace;font-size:13px;white-space:pre-wrap;}</style>
      </head><body>$escaped</body></html>"""
  }

  private fun renderCsvPreview(title: String, raw: String): String {
    val lines = raw.lines().filter { it.isNotBlank() }
    val delim = if (title.endsWith(".tsv", true)) '\t' else ','
    val rows = lines.map { line ->
      line.split(delim).joinToString("") { cell ->
        val safe = cell.trim().trim('"').replace("&", "&amp;").replace("<", "&lt;")
        "<td>$safe</td>"
      }
    }
    val tableRows = rows.mapIndexed { idx, cells ->
      if (idx == 0) "<tr style='background:#1d2432;font-weight:bold;color:#6e8bff;'>$cells</tr>" else "<tr>$cells</tr>"
    }.joinToString("\n")
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <style>body{margin:0;padding:12px;background:#0d1017;color:#f1f4f9;font-family:system-ui,sans-serif;}
      table{width:100%;border-collapse:collapse;font-size:13px;}td{border:1px solid #263046;padding:8px;}</style>
      </head><body><table>$tableRows</table></body></html>"""
  }

  fun resolveVirtualAsset(
    requestUrl: String,
    files: List<WorkspaceFileEntity>,
  ): Pair<String, InputStream>? {
    val relPath = requestUrl
      .removePrefix(PREVIEW_ORIGIN)
      .substringBefore('?')
      .substringBefore('#')
      .trimStart('/')
    if (relPath.isBlank()) return null

    val match = files.firstOrNull { !it.isDirectory && it.path.equals(relPath, ignoreCase = true) }
      ?: files.firstOrNull { !it.isDirectory && it.name.equals(relPath.substringAfterLast('/'), ignoreCase = true) }
      ?: return null

    val mime = when {
      match.name.endsWith(".css", true) -> "text/css"
      match.name.endsWith(".js", true) || match.name.endsWith(".mjs", true) -> "application/javascript"
      match.name.endsWith(".ts", true) -> "application/javascript"
      match.name.endsWith(".json", true) -> "application/json"
      match.name.endsWith(".svg", true) -> "image/svg+xml"
      match.name.endsWith(".html", true) -> "text/html"
      else -> "text/plain"
    }

    val payload = if (match.name.endsWith(".ts", true)) {
      LocalRuntimeExecutor.stripBasicTypeScriptTypes(match.content)
    } else {
      match.content
    }

    return mime to ByteArrayInputStream(payload.toByteArray(Charsets.UTF_8))
  }

  private fun injectConsoleBridge(html: String): String {
    return if (html.contains("<head>", ignoreCase = true)) {
      html.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>\n$consoleBridgeScript")
    } else {
      "$consoleBridgeScript\n$html"
    }
  }

  private fun injectBeforeBodyEnd(html: String, snippet: String): String {
    return if (html.contains("</body>", ignoreCase = true)) {
      html.replaceFirst(Regex("</body>", RegexOption.IGNORE_CASE), "$snippet\n</body>")
    } else {
      "$html\n$snippet"
    }
  }

  private fun transpileSimpleJsx(jsx: String): String {
    var out = LocalRuntimeExecutor.stripBasicTypeScriptTypes(jsx)
    out = out.replace(Regex("""^\s*import\s+.*$""", RegexOption.MULTILINE), "")
    out = out.replace(Regex("""^\s*export\s+default\s+""", RegexOption.MULTILINE), "")
    // Lightweight JSX-to-h() helper for offline mobile preview of simple components
    val tagSelfClose = Regex("""<([a-zA-Z][a-zA-Z0-9]*)\s*([^/>]*)\s*/>""")
    out = tagSelfClose.replace(out) { m ->
      val tag = m.groupValues[1]
      val tagRef = if (tag.first().isUpperCase()) tag else "\"$tag\""
      "React.createElement($tagRef, ${attrsToJsObject(m.groupValues[2])})"
    }
    var prev: String
    val tagPair = Regex("""<([a-zA-Z][a-zA-Z0-9]*)([^>]*)>([\s\S]*?)</\1>""")
    var iterations = 0
    do {
      prev = out
      out = tagPair.replace(out) { m ->
        val tag = m.groupValues[1]
        val tagRef = if (tag.first().isUpperCase()) tag else "\"$tag\""
        val attrs = attrsToJsObject(m.groupValues[2])
        val childrenRaw = m.groupValues[3].trim()
        val childrenExpr = convertJsxChildren(childrenRaw)
        "React.createElement($tagRef, $attrs${if (childrenExpr.isNotEmpty()) ", $childrenExpr" else ""})"
      }
      iterations++
    } while (out != prev && iterations < 12)
    return out
  }

  private fun attrsToJsObject(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "null"
    val pairs = mutableListOf<String>()
    val attrRegex = Regex("""([A-Za-z_:][A-Za-z0-9_:-]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|\{([^}]*)\})""")
    for (m in attrRegex.findAll(trimmed)) {
      val key = m.groupValues[1]
      val strVal = m.groupValues[2].ifEmpty { m.groupValues[3] }
      val exprVal = m.groupValues[4]
      val jsVal = if (exprVal.isNotEmpty()) exprVal else JSONObject.quote(strVal)
      pairs += "\"$key\": $jsVal"
    }
    return if (pairs.isEmpty()) "null" else "{${pairs.joinToString(", ")}}"
  }

  private fun convertJsxChildren(raw: String): String {
    if (raw.isEmpty()) return ""
    val parts = mutableListOf<String>()
    var i = 0
    val textBuf = StringBuilder()
    fun flushText() {
      val t = textBuf.toString().replace(Regex("""\s+"""), " ").trim()
      if (t.isNotEmpty()) parts += JSONObject.quote(t)
      textBuf.clear()
    }
    while (i < raw.length) {
      if (raw[i] == '{') {
        flushText()
        var depth = 1
        var j = i + 1
        while (j < raw.length && depth > 0) {
          if (raw[j] == '{') depth++
          else if (raw[j] == '}') depth--
          j++
        }
        val expr = raw.substring(i + 1, (j - 1).coerceAtLeast(i + 1)).trim()
        if (expr.isNotEmpty()) parts += expr
        i = j
      } else if (raw.startsWith("React.createElement(", i)) {
        flushText()
        var depth = 0
        var j = i
        while (j < raw.length) {
          if (raw[j] == '(') depth++
          else if (raw[j] == ')') {
            depth--
            if (depth == 0) {
              j++
              break
            }
          }
          j++
        }
        parts += raw.substring(i, j)
        i = j
      } else {
        textBuf.append(raw[i])
        i++
      }
    }
    flushText()
    return parts.joinToString(", ")
  }

  private fun buildMiniReactBridge(transpiledCode: String): String {
    val firstComponent = Regex("""function\s+([A-Z][A-Za-z0-9_]*)""").find(transpiledCode)?.groupValues?.get(1) ?: "App"
    return """
      <script>
        (function() {
          let hooks = [];
          let hookIdx = 0;
          let rootComp = null;
          let rootEl = document.getElementById('root');

          window.React = {
            createElement(type, props, ...children) {
              if (typeof type === 'function') return type({ ...(props || {}), children });
              const el = document.createElement(type);
              if (props) {
                Object.keys(props).forEach(k => {
                  if (k === 'className') el.className = props[k];
                  else if (k.startsWith('on') && typeof props[k] === 'function') {
                    el.addEventListener(k.slice(2).toLowerCase(), props[k]);
                  } else if (k !== 'children') {
                    el.setAttribute(k, props[k]);
                  }
                });
              }
              children.flat(Infinity).forEach(c => {
                if (c == null || c === false) return;
                el.appendChild(c instanceof Node ? c : document.createTextNode(String(c)));
              });
              return el;
            },
            useState(init) {
              const idx = hookIdx++;
              if (!(idx in hooks)) hooks[idx] = typeof init === 'function' ? init() : init;
              const setState = (val) => {
                hooks[idx] = typeof val === 'function' ? val(hooks[idx]) : val;
                render();
              };
              return [hooks[idx], setState];
            },
            useEffect(fn) { setTimeout(fn, 0); }
          };

          function render() {
            if (!rootEl || !rootComp) return;
            hookIdx = 0;
            rootEl.innerHTML = '';
            rootEl.appendChild(window.React.createElement(rootComp, null));
          }

          $transpiledCode
          if (typeof $firstComponent === 'function') {
            rootComp = $firstComponent;
            render();
          }
        })();
      </script>
    """.trimIndent()
  }

  private fun renderMarkdownHtml(title: String, md: String): String {
    val escaped = md
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
    val htmlBody = escaped.lines().joinToString("\n") { line ->
      when {
        line.startsWith("### ") -> "<h3>${line.drop(4)}</h3>"
        line.startsWith("## ") -> "<h2>${line.drop(3)}</h2>"
        line.startsWith("# ") -> "<h1>${line.drop(2)}</h1>"
        line.startsWith("- ") || line.startsWith("* ") -> "<li>${line.drop(2)}</li>"
        line.startsWith("```") -> "<hr/>"
        line.isBlank() -> "<br/>"
        else -> "<p>${line.replace(Regex("""\*\*(.+?)\*\*"""), "<strong>$1</strong>").replace(Regex("""`(.+?)`"""), "<code>$1</code>")}</p>"
      }
    }
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
      <title>$title</title>
      <style>
        body { font-family: system-ui, sans-serif; background: #0d1017; color: #e6edf7; padding: 20px; line-height: 1.6; }
        code { background: #1c2436; padding: 2px 6px; border-radius: 6px; color: #6e8bff; }
        h1, h2, h3 { color: #ffffff; margin-top: 16px; }
        li { margin-left: 18px; }
      </style></head><body>$htmlBody</body></html>"""
  }
}
