package com.example.feature.ide.execution

import com.example.core.database.WorkspaceFileEntity
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

enum class PackageEcosystem(val label: String, val manifestName: String) {
  NPM("npm / React / Next.js", "package.json"),
  PUB("pub.dev / Flutter & Dart", "pubspec.yaml"),
  MAVEN("Maven / Android Gradle", "build.gradle.kts"),
}

data class InstalledDependency(
  val name: String,
  val version: String,
  val scope: String, // dependencies | devDependencies | implementation | etc.
  val ecosystem: PackageEcosystem,
)

data class RegistryPackageMatch(
  val name: String,
  val latestVersion: String,
  val description: String,
  val ecosystem: PackageEcosystem,
  val coordinate: String = name,
)

class PackageRegistryClient(private val httpClient: OkHttpClient) {

  suspend fun searchPackages(
    ecosystem: PackageEcosystem,
    query: String,
  ): Result<List<RegistryPackageMatch>> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) return@withContext Result.success(emptyList())
    runCatching {
      val encoded = URLEncoder.encode(clean, "UTF-8")
      when (ecosystem) {
        PackageEcosystem.NPM -> searchNpm(encoded)
        PackageEcosystem.PUB -> searchPubDev(encoded)
        PackageEcosystem.MAVEN -> searchMaven(encoded)
      }
    }
  }

  private fun searchNpm(encodedQuery: String): List<RegistryPackageMatch> {
    val req = Request.Builder()
      .url("https://registry.npmjs.org/-/v1/search?text=$encodedQuery&size=12")
      .get()
      .build()
    return httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) error("npm registry HTTP ${resp.code}")
      val root = JSONObject(resp.body?.string().orEmpty())
      val objs = root.optJSONArray("objects") ?: return@use emptyList()
      (0 until objs.length()).mapNotNull { i ->
        val pkg = objs.optJSONObject(i)?.optJSONObject("package") ?: return@mapNotNull null
        val name = pkg.optString("name")
        if (name.isBlank()) return@mapNotNull null
        RegistryPackageMatch(
          name = name,
          latestVersion = pkg.optString("version", "latest"),
          description = pkg.optString("description"),
          ecosystem = PackageEcosystem.NPM,
          coordinate = name,
        )
      }
    }
  }

  private fun searchPubDev(encodedQuery: String): List<RegistryPackageMatch> {
    val req = Request.Builder()
      .url("https://pub.dev/api/search?q=$encodedQuery")
      .get()
      .build()
    return httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) error("pub.dev HTTP ${resp.code}")
      val root = JSONObject(resp.body?.string().orEmpty())
      val arr = root.optJSONArray("packages") ?: return@use emptyList()
      val names = (0 until minOf(arr.length(), 10)).mapNotNull { i ->
        arr.optJSONObject(i)?.optString("package")?.takeIf { it.isNotBlank() }
      }
      names.map { pkgName ->
        val detail = fetchPubPackageMeta(pkgName)
        RegistryPackageMatch(
          name = pkgName,
          latestVersion = detail.first,
          description = detail.second,
          ecosystem = PackageEcosystem.PUB,
          coordinate = pkgName,
        )
      }
    }
  }

  private fun fetchPubPackageMeta(pkgName: String): Pair<String, String> = runCatching {
    val req = Request.Builder().url("https://pub.dev/api/packages/$pkgName").get().build()
    httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@use "latest" to ""
      val json = JSONObject(resp.body?.string().orEmpty())
      val latest = json.optJSONObject("latest")
      val version = latest?.optString("version").orEmpty().ifBlank { "latest" }
      val desc = latest?.optJSONObject("pubspec")?.optString("description").orEmpty()
      version to desc
    }
  }.getOrDefault("latest" to "")

  private fun searchMaven(encodedQuery: String): List<RegistryPackageMatch> {
    val req = Request.Builder()
      .url("https://search.maven.org/solrsearch/select?q=$encodedQuery&rows=12&wt=json")
      .get()
      .build()
    return httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) error("Maven Central HTTP ${resp.code}")
      val root = JSONObject(resp.body?.string().orEmpty())
      val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return@use emptyList()
      (0 until docs.length()).mapNotNull { i ->
        val d = docs.optJSONObject(i) ?: return@mapNotNull null
        val group = d.optString("g")
        val artifact = d.optString("a")
        val version = d.optString("latestVersion")
        if (group.isBlank() || artifact.isBlank()) return@mapNotNull null
        val coord = "$group:$artifact"
        RegistryPackageMatch(
          name = artifact,
          latestVersion = version.ifBlank { "1.0.0" },
          description = group,
          ecosystem = PackageEcosystem.MAVEN,
          coordinate = coord,
        )
      }
    }
  }

  companion object {
    fun detectEcosystem(files: List<WorkspaceFileEntity>, framework: String?): PackageEcosystem {
      val paths = files.filter { !it.isDirectory }.map { it.path.lowercase() }
      return when {
        paths.any { it == "pubspec.yaml" || it.endsWith(".dart") } ||
          framework?.contains("Flutter", true) == true -> PackageEcosystem.PUB
        paths.any { it.endsWith("build.gradle.kts") || it.endsWith("build.gradle") || it.endsWith(".kt") } ||
          framework?.contains("Kotlin", true) == true ||
          framework?.contains("Compose", true) == true -> PackageEcosystem.MAVEN
        else -> PackageEcosystem.NPM
      }
    }

    fun parseInstalledDependencies(files: List<WorkspaceFileEntity>): List<InstalledDependency> {
      val result = mutableListOf<InstalledDependency>()

      files.firstOrNull { !it.isDirectory && it.name.equals("package.json", true) }?.let { pkg ->
        runCatching {
          val obj = JSONObject(pkg.content)
          listOf("dependencies", "devDependencies").forEach { section ->
            val map = obj.optJSONObject(section) ?: return@forEach
            val keys = map.keys()
            while (keys.hasNext()) {
              val key = keys.next()
              result += InstalledDependency(key, map.optString(key), section, PackageEcosystem.NPM)
            }
          }
        }
      }

      files.firstOrNull { !it.isDirectory && it.name.equals("pubspec.yaml", true) }?.let { pubspec ->
        result += parsePubspecDependencies(pubspec.content)
      }

      files.filter { !it.isDirectory && (it.name.equals("build.gradle.kts", true) || it.name.equals("build.gradle", true)) }
        .forEach { gradle ->
          val regex = Regex("""(implementation|api|testImplementation|androidTestImplementation)\s*\(\s*["']([^"']+)["']\s*\)""")
          for (m in regex.findAll(gradle.content)) {
            val scope = m.groupValues[1]
            val coord = m.groupValues[2]
            val parts = coord.split(':')
            val name = if (parts.size >= 2) "${parts[0]}:${parts[1]}" else coord
            val ver = if (parts.size >= 3) parts[2] else "catalog"
            result += InstalledDependency(name, ver, scope, PackageEcosystem.MAVEN)
          }
        }

      return result
    }

    private fun parsePubspecDependencies(yaml: String): List<InstalledDependency> {
      val out = mutableListOf<InstalledDependency>()
      var currentSection: String? = null
      for (line in yaml.lines()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
        val indent = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        if (indent == 0 && trimmed.endsWith(":")) {
          val sec = trimmed.removeSuffix(":")
          currentSection = if (sec == "dependencies" || sec == "dev_dependencies") sec else null
          continue
        }
        if (currentSection != null && indent in 1..3 && trimmed.contains(":")) {
          val key = trimmed.substringBefore(":").trim()
          val value = trimmed.substringAfter(":").trim().ifBlank { "sdk/map" }
          if (key != "sdk" && key != "flutter") {
            out += InstalledDependency(key, value, currentSection, PackageEcosystem.PUB)
          }
        }
      }
      return out
    }

    fun addDependencyToManifest(
      content: String,
      ecosystem: PackageEcosystem,
      packageCoord: String,
      version: String,
    ): String = when (ecosystem) {
      PackageEcosystem.NPM -> {
        val root = runCatching { JSONObject(content) }.getOrElse { JSONObject().put("name", "app").put("version", "1.0.0") }
        val deps = root.optJSONObject("dependencies") ?: JSONObject().also { root.put("dependencies", it) }
        val cleanVer = if (version.startsWith("^") || version.startsWith("~")) version else "^$version"
        deps.put(packageCoord, cleanVer)
        root.toString(2) + "\n"
      }
      PackageEcosystem.PUB -> {
        val lines = content.lines().toMutableList()
        val entryLine = "  $packageCoord: ^$version"
        val existingIdx = lines.indexOfFirst { it.trim().startsWith("$packageCoord:") }
        if (existingIdx >= 0) {
          lines[existingIdx] = entryLine
        } else {
          val depsIdx = lines.indexOfFirst { it.trim() == "dependencies:" }
          if (depsIdx >= 0) {
            lines.add(depsIdx + 1, entryLine)
          } else {
            lines += ""
            lines += "dependencies:"
            lines += entryLine
          }
        }
        lines.joinToString("\n")
      }
      PackageEcosystem.MAVEN -> {
        val coordWithVersion = "$packageCoord:$version"
        val stmt = "  implementation(\"$coordWithVersion\")"
        if (content.contains(packageCoord)) {
          content.replace(Regex("""[ \t]*(?:implementation|api)\(["']${Regex.escape(packageCoord)}:[^"']+["']\)"""), stmt)
        } else {
          val depIdx = content.indexOf("dependencies {")
          if (depIdx >= 0) {
            val insertAt = depIdx + "dependencies {".length
            content.substring(0, insertAt) + "\n" + stmt + content.substring(insertAt)
          } else {
            content.trimEnd() + "\n\ndependencies {\n$stmt\n}\n"
          }
        }
      }
    }

    fun removeDependencyFromManifest(
      content: String,
      ecosystem: PackageEcosystem,
      packageName: String,
    ): String = when (ecosystem) {
      PackageEcosystem.NPM -> {
        val root = runCatching { JSONObject(content) }.getOrNull() ?: return content
        root.optJSONObject("dependencies")?.remove(packageName)
        root.optJSONObject("devDependencies")?.remove(packageName)
        root.toString(2) + "\n"
      }
      PackageEcosystem.PUB -> {
        content.lines()
          .filterNot { it.trim().startsWith("$packageName:") }
          .joinToString("\n")
      }
      PackageEcosystem.MAVEN -> {
        content.lines()
          .filterNot { it.contains("\"$packageName") || it.contains("'$packageName") }
          .joinToString("\n")
      }
    }
  }
}
