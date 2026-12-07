package com.example.feature.ide.io

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.database.WorkspaceFileEntity
import com.example.core.database.WorkspaceProjectEntity
import com.example.feature.ide.engine.IdeLanguage
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ZipImportSummary(
  val projectName: String,
  val files: List<WorkspaceFileEntity>,
  val skippedCount: Int,
)

object ZipProjectManager {

  private const val MAX_FILE_BYTES = 1024 * 1024
  private const val MAX_FILES_COUNT = 500
  private val ignoredSegments = setOf(
    ".git", "node_modules", ".gradle", "build", ".dart_tool",
    "__pycache__", ".idea", "dist", "__MACOSX", ".next", "target",
  )

  suspend fun importZipFromUri(
    context: Context,
    uri: Uri,
    projectId: String,
    accountId: String,
  ): Result<ZipImportSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val rawName = queryDisplayName(context, uri).orEmpty().removeSuffix(".zip").ifBlank { "Imported Project" }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        importZipStream(stream, rawName, projectId, accountId).getOrThrow()
      } ?: error("Could not open selected ZIP archive.")
    }
  }

  suspend fun importZipStream(
    stream: java.io.InputStream,
    rawProjectName: String,
    projectId: String,
    accountId: String,
  ): Result<ZipImportSummary> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanProjectName = rawProjectName.removeSuffix(".zip").ifBlank { "Imported Project" }
      val rawEntries = mutableListOf<Pair<String, String>>()
      var skipped = 0
      var totalBytesRead = 0L
      val maxTotalBytes = 32L * 1024L * 1024L

      ZipInputStream(java.io.BufferedInputStream(stream)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          if (!entry.isDirectory) {
            val cleanPath = sanitizeZipPath(entry.name)
            val fileName = cleanPath?.substringAfterLast('/').orEmpty()
            if (cleanPath == null ||
              fileName == ".DS_Store" ||
              cleanPath.split('/').any { it in ignoredSegments }
            ) {
              skipped++
            } else if (rawEntries.size >= MAX_FILES_COUNT || totalBytesRead >= maxTotalBytes) {
              skipped++
            } else {
              val bytes = readBounded(zis, MAX_FILE_BYTES)
              if (bytes != null) {
                totalBytesRead += bytes.size
              }
              val decoded = bytes?.let { decodeTextBytes(it) }
              if (decoded == null) {
                skipped++
              } else {
                rawEntries += cleanPath to decoded
              }
            }
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }

      if (rawEntries.isEmpty()) {
        error("No readable source files were found inside the ZIP archive.")
      }

      // Unwrap single top-level root folder (common in GitHub ZIP downloads)
      val firstSegments = rawEntries.mapNotNull {
        it.first.substringBefore('/', "").takeIf { seg -> it.first.contains('/') && seg.isNotBlank() }
      }.toSet()
      val unwrapPrefix = if (firstSegments.size == 1 && rawEntries.all { it.first.startsWith("${firstSegments.first()}/") }) {
        "${firstSegments.first()}/"
      } else {
        ""
      }

      val normalizedEntries = rawEntries.mapNotNull { (origPath, text) ->
        val path = origPath.removePrefix(unwrapPrefix).trimStart('/')
        if (path.isBlank()) null else path to text
      }.distinctBy { it.first }

      val entryIndex = pickInitialEntryIndex(normalizedEntries.map { it.first })
      val now = System.currentTimeMillis()
      val entities = mutableListOf<WorkspaceFileEntity>()
      val createdDirs = HashSet<String>()

      normalizedEntries.forEachIndexed { idx, (path, text) ->
        var dirCursor = path.substringBeforeLast('/', "")
        while (dirCursor.isNotBlank() && createdDirs.add(dirCursor)) {
          val dirParent = dirCursor.substringBeforeLast('/', "")
          val dirName = dirCursor.substringAfterLast('/')
          entities += WorkspaceFileEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            accountId = accountId,
            path = dirCursor,
            name = dirName,
            parentPath = dirParent,
            isDirectory = true,
            languageId = "plaintext",
            updatedAtMillis = now,
          )
          dirCursor = dirParent
        }

        val name = path.substringAfterLast('/')
        val parent = path.substringBeforeLast('/', "")
        val lang = IdeLanguage.detectForPath(path)
        val openOnBoot = idx == entryIndex
        entities += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = projectId,
          accountId = accountId,
          path = path,
          name = name,
          parentPath = parent,
          isDirectory = false,
          languageId = lang.id,
          content = text,
          savedContent = text,
          isOpenTab = openOnBoot,
          tabOrder = if (openOnBoot) 0 else idx + 1,
          updatedAtMillis = now,
        )
      }

      ZipImportSummary(
        projectName = cleanProjectName,
        files = entities,
        skippedCount = skipped,
      )
    }
  }

  suspend fun exportProjectToZipUri(
    context: Context,
    uri: Uri,
    files: List<WorkspaceFileEntity>,
  ): Result<Int> = withContext(Dispatchers.IO) {
    runCatching {
      val nonDirs = files.filter { !it.isDirectory }
      context.contentResolver.openOutputStream(uri)?.use { out ->
        ZipOutputStream(out).use { zos ->
          for (file in nonDirs) {
            val entry = ZipEntry(file.path.trimStart('/'))
            zos.putNextEntry(entry)
            zos.write(file.content.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
          }
        }
      } ?: error("Could not write to target ZIP file.")
      nonDirs.size
    }
  }

  suspend fun exportProjectToTempZipFile(
    context: Context,
    project: WorkspaceProjectEntity,
    files: List<WorkspaceFileEntity>,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val safeSlug = project.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "devsphere-project" }
      val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
      val outFile = File(exportDir, "$safeSlug.zip")
      outFile.outputStream().use { fos ->
        ZipOutputStream(fos).use { zos ->
          for (file in files.filter { !it.isDirectory }) {
            zos.putNextEntry(ZipEntry(file.path.trimStart('/')))
            zos.write(file.content.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
          }
        }
      }
      outFile
    }
  }

  suspend fun readSourceFilesFromUris(
    context: Context,
    uris: List<Uri>,
    projectId: String,
    accountId: String,
    existingPaths: Set<String>,
  ): List<WorkspaceFileEntity> = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val result = mutableListOf<WorkspaceFileEntity>()
    val taken = existingPaths.toMutableSet()
    val createdDirs = HashSet<String>().apply { addAll(existingPaths) }

    fun ensureDirsFor(path: String) {
      var dirCursor = path.substringBeforeLast('/', "")
      while (dirCursor.isNotBlank() && createdDirs.add(dirCursor)) {
        result += WorkspaceFileEntity(
          id = UUID.randomUUID().toString(),
          projectId = projectId,
          accountId = accountId,
          path = dirCursor,
          name = dirCursor.substringAfterLast('/'),
          parentPath = dirCursor.substringBeforeLast('/', ""),
          isDirectory = true,
          languageId = "plaintext",
          updatedAtMillis = now,
        )
        dirCursor = dirCursor.substringBeforeLast('/', "")
      }
    }

    for (uri in uris) {
      val displayName = queryDisplayName(context, uri)?.ifBlank { null } ?: "imported_${UUID.randomUUID().toString().take(5)}.txt"
      val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
      val isZip = displayName.endsWith(".zip", ignoreCase = true) || mime.contains("zip")

      if (isZip) {
        val summary = importZipFromUri(context, uri, projectId, accountId).getOrNull()
        if (summary != null) {
          summary.files.forEach { entry ->
            if (entry.isDirectory) {
              if (createdDirs.add(entry.path)) result += entry
            } else {
              var candidatePath = entry.path
              var suffix = 1
              while (candidatePath in taken) {
                val base = entry.path.substringBeforeLast('.', entry.path)
                val ext = entry.path.substringAfterLast('.', "")
                candidatePath = if (ext.isNotEmpty() && base != entry.path) "${base}_$suffix.$ext" else "${entry.path}_$suffix"
                suffix++
              }
              taken += candidatePath
              ensureDirsFor(candidatePath)
              result += entry.copy(
                path = candidatePath,
                name = candidatePath.substringAfterLast('/'),
                parentPath = candidatePath.substringBeforeLast('/', ""),
              )
            }
          }
          continue
        }
      }

      var candidatePath = displayName
      var suffix = 1
      while (candidatePath in taken) {
        val base = displayName.substringBeforeLast('.', displayName)
        val ext = displayName.substringAfterLast('.', "")
        candidatePath = if (ext.isNotEmpty() && base != displayName) "${base}_$suffix.$ext" else "${displayName}_$suffix"
        suffix++
      }
      taken += candidatePath
      val bytes = context.contentResolver.openInputStream(uri)?.use { readBounded(it, MAX_FILE_BYTES) } ?: continue
      val text = decodeTextBytes(bytes) ?: continue
      val lang = IdeLanguage.detectForPath(candidatePath)
      result += WorkspaceFileEntity(
        id = UUID.randomUUID().toString(),
        projectId = projectId,
        accountId = accountId,
        path = candidatePath,
        name = candidatePath.substringAfterLast('/'),
        parentPath = "",
        isDirectory = false,
        languageId = lang.id,
        content = text,
        savedContent = text,
        isOpenTab = true,
        tabOrder = 99 + result.size,
        updatedAtMillis = now,
      )
    }
    result
  }

  fun pickInitialEntryIndex(paths: List<String>): Int {
    if (paths.isEmpty()) return 0
    val exactPriority = listOf(
      "index.html",
      "src/App.tsx",
      "src/App.jsx",
      "App.jsx",
      "App.tsx",
      "src/main.ts",
      "src/main.js",
      "main.py",
      "app.py",
      "Main.kt",
      "Main.java",
      "src/main.rs",
      "main.go",
      "lib/main.dart",
      "index.js",
      "index.ts",
      "package.json",
      "README.md",
    )
    for (candidate in exactPriority) {
      val idx = paths.indexOfFirst { it.equals(candidate, ignoreCase = true) }
      if (idx >= 0) return idx
    }
    val preferredCodeIdx = paths.indexOfFirst { p ->
      !p.startsWith(".") &&
        !p.contains("/.") &&
        IdeLanguage.detectForPath(p) !in setOf(IdeLanguage.PLAINTEXT, IdeLanguage.YAML, IdeLanguage.INI, IdeLanguage.JSON)
    }
    if (preferredCodeIdx >= 0) return preferredCodeIdx
    val nonHiddenIdx = paths.indexOfFirst { !it.startsWith(".") && !it.contains("/.") }
    return if (nonHiddenIdx >= 0) nonHiddenIdx else 0
  }

  private fun decodeTextBytes(bytes: ByteArray): String? {
    if (bytes.size >= 2) {
      if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
      }
      if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
      }
    }
    val startIdx = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
    for (i in startIdx until bytes.size) {
      if (bytes[i] == 0.toByte()) return null
    }
    return String(bytes, startIdx, bytes.size - startIdx, Charsets.UTF_8)
  }

  private fun sanitizeZipPath(raw: String): String? {
    val normalized = raw.replace('\\', '/').trimStart('/')
    if (normalized.isBlank() || normalized.contains("..")) return null
    return normalized
  }

  private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
    val buffer = ByteArray(4096)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = stream.read(buffer)
      if (read < 0) break
      total += read
      if (total > maxBytes) return null
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
      if (c.moveToFirst()) {
        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) c.getString(idx) else null
      } else null
    }
  }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}
