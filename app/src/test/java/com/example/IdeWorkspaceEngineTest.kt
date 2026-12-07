package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.core.database.WorkspaceFileEntity
import com.example.core.datastore.IdeEditorSettings
import com.example.feature.ide.engine.AutocompleteEngine
import com.example.feature.ide.engine.CodeIntelligenceTools
import com.example.feature.ide.engine.DiagnosticsEngine
import com.example.feature.ide.engine.IdeLanguage
import com.example.feature.ide.engine.PreviewModeKind
import com.example.feature.ide.engine.SymbolIndexer
import com.example.feature.ide.engine.UiStructureInspector
import com.example.feature.ide.execution.LocalRuntimeExecutor
import com.example.feature.ide.execution.PackageEcosystem
import com.example.feature.ide.execution.PackageRegistryClient
import com.example.feature.ide.execution.WebPreviewBuilder
import com.example.feature.ide.io.GitHubImportManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IdeWorkspaceEngineTest {

  private fun fakeFile(path: String, content: String): WorkspaceFileEntity {
    val lang = IdeLanguage.detectForPath(path)
    return WorkspaceFileEntity(
      id = "id_$path",
      projectId = "proj_1",
      accountId = "acc_1",
      path = path,
      name = path.substringAfterLast('/'),
      parentPath = path.substringBeforeLast('/', ""),
      isDirectory = false,
      languageId = lang.id,
      content = content,
      savedContent = content,
    )
  }

  @Test
  fun languageAndStackDetectionCoversAllRequestedFormats() {
    assertEquals(IdeLanguage.DOCKERFILE, IdeLanguage.detectForPath("Dockerfile"))
    assertEquals(IdeLanguage.MAKEFILE, IdeLanguage.detectForPath("Makefile"))
    assertEquals(IdeLanguage.TSX, IdeLanguage.detectForPath("src/Button.tsx"))
    assertEquals(IdeLanguage.SVELTE, IdeLanguage.detectForPath("App.svelte"))
    assertEquals(IdeLanguage.VUE, IdeLanguage.detectForPath("Panel.vue"))
    assertEquals(IdeLanguage.GRAPHQL, IdeLanguage.detectForPath("schema.graphql"))
    assertEquals(IdeLanguage.RUST, IdeLanguage.detectForPath("main.rs"))
    assertEquals(IdeLanguage.POWERSHELL, IdeLanguage.detectForPath("deploy.ps1"))

    val stack = IdeLanguage.detectProjectStack(
      listOf(
        fakeFile("package.json", "{}"),
        fakeFile("App.jsx", "function App() { return <div />; }"),
      ),
    )
    assertEquals(IdeLanguage.JSX, stack.first)
    assertEquals("React", stack.second)

    val nextStack = IdeLanguage.detectProjectStack(
      listOf(
        fakeFile("package.json", """{"dependencies":{"next":"15.0.0","react":"19.0.0"}}"""),
        fakeFile("app/page.tsx", "export default function Page() { return <main />; }"),
      ),
    )
    assertEquals("Next.js (App Router)", nextStack.second)

    val flutterStack = IdeLanguage.detectProjectStack(
      listOf(
        fakeFile("pubspec.yaml", "name: demo\ndependencies:\n  flutter:\n    sdk: flutter\n"),
        fakeFile("lib/main.dart", "void main() {}"),
      ),
    )
    assertEquals(IdeLanguage.DART, flutterStack.first)
    assertEquals("Flutter", flutterStack.second)

    val composeStack = IdeLanguage.detectProjectStack(
      listOf(
        fakeFile("app/build.gradle.kts", "plugins { alias(libs.plugins.kotlin.compose) }"),
        fakeFile("app/src/main/java/MainActivity.kt", "@Composable fun App() {}"),
      ),
    )
    assertEquals(IdeLanguage.KOTLIN, composeStack.first)
    assertEquals("Jetpack Compose", composeStack.second)
  }

  @Test
  fun symbolIndexerFindsDefinitionReferencesAndRenamesAcrossFiles() {
    val utils = fakeFile(
      "utils.ts",
      """
      // Formats greeting string
      export function formatGreeting(user: string): string {
        return "Hello " + user;
      }
      """.trimIndent(),
    )
    val main = fakeFile(
      "main.ts",
      """
      import { formatGreeting } from "./utils";
      const msg = formatGreeting("DevSphere");
      """.trimIndent(),
    )

    val symbols = SymbolIndexer.indexProject(listOf(utils, main))
    val def = SymbolIndexer.findDefinition("formatGreeting", main.id, symbols)
    assertNotNull(def)
    assertEquals("utils.ts", def?.filePath)

    val refs = SymbolIndexer.findReferences(listOf(utils, main), "formatGreeting")
    assertEquals(3, refs.size)

    val renamed = SymbolIndexer.renameSymbolInFiles(listOf(utils, main), "formatGreeting", "buildGreeting")
    assertEquals(2, renamed.size)
    assertTrue(renamed.all { it.second.contains("buildGreeting") })
  }

  @Test
  fun autocompleteSuggestsCrossFileSymbolWithAutoImportAndHtmlTags() {
    val helper = fakeFile("helper.ts", "export function computeTotal(price: number) { return price; }")
    val app = fakeFile("app.ts", "const x = comp")
    val symbols = SymbolIndexer.indexProject(listOf(helper, app))

    val tsSuggestions = AutocompleteEngine.suggest(
      content = app.content,
      cursorPosition = app.content.length,
      activeFile = app,
      projectFiles = listOf(helper, app),
      projectSymbols = symbols,
    )
    val match = tsSuggestions.firstOrNull { it.label == "computeTotal" }
    assertNotNull(match)
    assertEquals("import { computeTotal } from \"./helper\";", match?.autoImportLine)

    val htmlFile = fakeFile("index.html", "<div><sec")
    val htmlSuggestions = AutocompleteEngine.suggest(
      content = htmlFile.content,
      cursorPosition = htmlFile.content.length,
      activeFile = htmlFile,
      projectFiles = listOf(htmlFile),
      projectSymbols = emptyList(),
    )
    assertTrue(htmlSuggestions.any { it.label == "<section>" })
  }

  @Test
  fun diagnosticsDetectsJsonBracketsSqlUnusedImportsNextJsAndComposeState() {
    val badJson = fakeFile("config.json", "{\"key\": }")
    val jsonDiags = DiagnosticsEngine.analyze(badJson, emptyList())
    assertTrue(jsonDiags.any { it.code == "JSON_SYNTAX" })

    val badSql = fakeFile("query.sql", "SELECT * FROM users WHERE name = 'alice;")
    val sqlDiags = DiagnosticsEngine.analyze(badSql, emptyList())
    assertTrue(sqlDiags.any { it.code == "SQL_UNCLOSED_STRING" })

    val unused = fakeFile("app.ts", "import { foo } from './bar';\nconsole.log(1);")
    val unusedDiags = DiagnosticsEngine.analyze(unused, emptyList())
    assertTrue(unusedDiags.any { it.code == "UNUSED_IMPORT" })

    val nextPage = fakeFile("app/page.tsx", "import { useState } from 'react';\nexport default function Page(){ const [n,setN]=useState(0); return <button>{n}</button>; }")
    val nextDiags = DiagnosticsEngine.analyze(nextPage, emptyList())
    val useClientDiag = nextDiags.firstOrNull { it.code == "NEXTJS_USE_CLIENT_REQUIRED" }
    assertNotNull(useClientDiag)
    assertTrue(useClientDiag?.quickFix?.replacementContent?.startsWith("\"use client\";") == true)

    val composeFile = fakeFile("HomeScreen.kt", "@Composable\nfun HomeScreen() {\n  var count = mutableStateOf(0)\n}")
    val composeDiags = DiagnosticsEngine.analyze(composeFile, emptyList())
    val rememberDiag = composeDiags.firstOrNull { it.code == "COMPOSE_UNREMEMBERED_STATE" }
    assertNotNull(rememberDiag)
    assertTrue(rememberDiag?.quickFix?.replacementContent?.contains("remember { mutableStateOf(0) }") == true)
  }

  @Test
  fun smartEditFormatsAndAutoClosesHtmlAndBrackets() {
    val settings = IdeEditorSettings()
    val prev = TextFieldValue("<div", TextRange(4))
    val next = TextFieldValue("<div>", TextRange(5))
    val edited = CodeIntelligenceTools.applySmartEdit(prev, next, IdeLanguage.HTML, settings)
    assertEquals("<div></div>", edited.text)
    assertEquals(5, edited.selection.start)

    val formattedJson = CodeIntelligenceTools.formatDocument("{\"a\":1,\"b\":[2,3]}", IdeLanguage.JSON, 2)
    assertTrue(formattedJson.contains("\n  \"a\": 1"))

    val stripped = LocalRuntimeExecutor.stripBasicTypeScriptTypes("const name: string = 'ok';\ninterface X { a: number; }")
    assertTrue(!stripped.contains("interface X"))
    assertTrue(stripped.contains("const name = 'ok';"))
  }

  @Test
  fun webPreviewResolvesVirtualProjectAssetsAndPreviewModeKind() {
    val css = fakeFile("styles/app.css", "body { color: red; }")
    val asset = WebPreviewBuilder.resolveVirtualAsset("${WebPreviewBuilder.PREVIEW_ORIGIN}styles/app.css", listOf(css))
    assertNotNull(asset)
    assertEquals("text/css", asset?.first)

    val dartMain = fakeFile("lib/main.dart", "void main() {}")
    assertEquals(
      PreviewModeKind.STATIC_DESIGN_PREVIEW,
      WebPreviewBuilder.resolvePreviewMode(
        activeFile = dartMain,
        allFiles = listOf(dartMain),
        detectedFramework = "Flutter",
      ),
    )

    val nextPage = fakeFile("app/page.tsx", "export default function Page() { return <main />; }")
    assertEquals(
      PreviewModeKind.BROWSER_INTERACTIVE,
      WebPreviewBuilder.resolvePreviewMode(
        activeFile = nextPage,
        allFiles = listOf(nextPage),
        detectedFramework = "Next.js (App Router)",
      ),
    )
  }

  @Test
  fun gitHubUrlParserPackageManifestsAndUiInspectorWork() {
    val ref = GitHubImportManager.parseGitHubInput("https://github.com/vercel/next.js/tree/canary")
    assertNotNull(ref)
    assertEquals("vercel", ref?.owner)
    assertEquals("next.js", ref?.repo)
    assertEquals("canary", ref?.branch)

    val pkg = """{"name":"app","dependencies":{"react":"^19.0.0"}}"""
    val updatedPkg = PackageRegistryClient.addDependencyToManifest(pkg, PackageEcosystem.NPM, "lucide-react", "0.460.0")
    assertTrue(updatedPkg.contains("\"lucide-react\": \"^0.460.0\""))
    val removedPkg = PackageRegistryClient.removeDependencyFromManifest(updatedPkg, PackageEcosystem.NPM, "lucide-react")
    assertTrue(!removedPkg.contains("lucide-react"))

    val pubspec = "name: demo\ndependencies:\n  flutter:\n    sdk: flutter\n"
    val updatedPub = PackageRegistryClient.addDependencyToManifest(pubspec, PackageEcosystem.PUB, "provider", "6.1.2")
    assertTrue(updatedPub.contains("provider: ^6.1.2"))

    val dartFile = fakeFile("lib/main.dart", "class DemoApp extends StatelessWidget { Widget build(BuildContext c) => Scaffold(body: Column(children: [Text('Hi')])); }")
    val nodes = UiStructureInspector.inspectProjectUi(listOf(dartFile), dartFile)
    assertTrue(nodes.any { it.name == "Scaffold" })
    assertTrue(nodes.any { it.name == "Text" })
  }
}
