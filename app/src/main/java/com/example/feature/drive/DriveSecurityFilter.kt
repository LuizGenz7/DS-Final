package com.example.feature.drive

import com.example.core.database.WorkspaceFileEntity

data class DriveFilterResult(
  val includedFiles: List<WorkspaceFileEntity>,
  val excludedSecretPaths: List<String>,
  val excludedBuildPaths: List<String>,
)

/**
 * Security gate for Google Drive backups, uploads, and project synchronization.
 *
 * Strictly excludes environment secrets, signing keys, keystores, private certificates,
 * local credentials, and generated build/cache artifacts so sensitive data is never pushed to Drive.
 */
object DriveSecurityFilter {

  private val ignoredBuildDirectories = setOf(
    ".git",
    "node_modules",
    ".gradle",
    "build",
    ".dart_tool",
    "__pycache__",
    ".idea",
    "dist",
    ".next",
    "target",
    "out",
  )

  private val sensitiveExactFileNames = setOf(
    "google-services.json",
    "googleservice-info.plist",
    "local.properties",
    "keystore.properties",
    "signing.properties",
    "secrets.properties",
    "credentials.json",
    "service-account.json",
    "client_secret.json",
    "id_rsa",
    "id_ed25519",
    "id_ecdsa",
    ".npmrc",
    ".pypirc",
    ".netrc",
  )

  private val sensitiveExtensions = setOf(
    "jks",
    "keystore",
    "bks",
    "p12",
    "pfx",
    "pem",
    "key",
    "der",
    "csr",
    "ppk",
    "mobileprovision",
  )

  fun isBuildOrVendorPath(path: String): Boolean {
    val clean = path.replace('\\', '/').trimStart('/')
    if (clean.isBlank()) return true
    val segments = clean.split('/').filter { it.isNotBlank() }
    return segments.any { it.lowercase() in ignoredBuildDirectories }
  }

  fun isSensitiveFilePath(path: String): Boolean {
    val clean = path.replace('\\', '/').trimStart('/')
    val fileName = clean.substringAfterLast('/').lowercase()
    if (fileName.isBlank()) return false

    // Exclude all .env files except harmless .env.example template
    if ((fileName == ".env" || fileName.startsWith(".env.")) && fileName != ".env.example") {
      return true
    }

    if (fileName in sensitiveExactFileNames) return true

    val ext = fileName.substringAfterLast('.', "")
    if (ext in sensitiveExtensions) return true

    if (fileName.endsWith(".secret.json") ||
      fileName.endsWith("-credentials.json") ||
      fileName.endsWith("_credentials.json") ||
      fileName.startsWith("service-account") && fileName.endsWith(".json") ||
      fileName.startsWith("firebase-adminsdk") && fileName.endsWith(".json")
    ) {
      return true
    }

    return false
  }

  fun containsSensitiveKeyMaterial(content: String): Boolean {
    if (content.isBlank()) return false
    return content.contains("-----BEGIN RSA PRIVATE KEY-----") ||
      content.contains("-----BEGIN PRIVATE KEY-----") ||
      content.contains("-----BEGIN EC PRIVATE KEY-----") ||
      content.contains("-----BEGIN OPENSSH PRIVATE KEY-----")
  }

  fun filterProjectFiles(
    files: List<WorkspaceFileEntity>,
    selectedFolders: Set<String> = emptySet(),
  ): DriveFilterResult {
    val normalizedFolders = selectedFolders
      .map { it.replace('\\', '/').trim().trim('/') }
      .filter { it.isNotBlank() }
      .toSet()

    val included = mutableListOf<WorkspaceFileEntity>()
    val excludedSecrets = mutableListOf<String>()
    val excludedBuilds = mutableListOf<String>()

    for (file in files) {
      if (file.isDirectory) continue
      val path = file.path.replace('\\', '/').trimStart('/')
      if (normalizedFolders.isNotEmpty()) {
        val matchesFolder = normalizedFolders.any { folder ->
          path == folder || path.startsWith("$folder/")
        }
        if (!matchesFolder) continue
      }

      when {
        isSensitiveFilePath(path) || containsSensitiveKeyMaterial(file.content) -> {
          excludedSecrets += path
        }
        isBuildOrVendorPath(path) -> {
          excludedBuilds += path
        }
        else -> {
          included += file
        }
      }
    }

    return DriveFilterResult(
      includedFiles = included,
      excludedSecretPaths = excludedSecrets,
      excludedBuildPaths = excludedBuilds,
    )
  }
}
