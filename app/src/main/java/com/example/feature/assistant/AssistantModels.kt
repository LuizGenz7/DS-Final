package com.example.feature.assistant

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.core.common.TimeUtils
import com.example.core.database.AssistantConversationEntity
import com.example.core.designsystem.LucideIcons
import java.util.Calendar
import java.util.Locale

enum class AssistantMode(
  val apiValue: String,
  val label: String,
  val description: String,
  val icon: ImageVector,
) {
  ASK(
    apiValue = "chat",
    label = "Ask",
    description = "General software and technology questions.",
    icon = LucideIcons.Sparkles,
  ),
  CODE(
    apiValue = "code",
    label = "Code",
    description = "Generate or modify implementation code.",
    icon = LucideIcons.Code2,
  ),
  DEBUG(
    apiValue = "debug",
    label = "Debug",
    description = "Diagnose errors and propose verified fixes.",
    icon = LucideIcons.Bug,
  ),
  REVIEW(
    apiValue = "review",
    label = "Review",
    description = "Review code for quality, correctness, and security.",
    icon = LucideIcons.ShieldCheck,
  ),
  ARCHITECTURE(
    apiValue = "architecture",
    label = "Architecture",
    description = "Design application and backend systems.",
    icon = LucideIcons.Network,
  ),
  LEARN(
    apiValue = "learn",
    label = "Learn",
    description = "Teach programming concepts progressively.",
    icon = LucideIcons.GraduationCap,
  ),
  EXPLAIN(
    apiValue = "explain",
    label = "Explain",
    description = "Explain existing code or technical concepts.",
    icon = LucideIcons.BookOpen,
  );

  companion object {
    fun fromApiValue(raw: String?): AssistantMode =
      entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) } ?: ASK
  }
}

enum class TemplateCategory(val label: String, val apiSlug: String?) {
  ALL("All", null),
  BUILD("Build", "build"),
  DEBUG("Debug", "debug"),
  REVIEW("Review", "review"),
  ARCHITECTURE("Architecture", "architecture"),
  LEARN("Learn", "learn"),
}

data class StarterTemplate(
  val id: String,
  val category: TemplateCategory,
  val title: String,
  val description: String,
  val icon: ImageVector,
  val prompt: String,
  val recommendedMode: AssistantMode,
)

val DevSphereStarterTemplates: List<StarterTemplate> = listOf(
  StarterTemplate(
    id = "build_feature",
    category = TemplateCategory.BUILD,
    title = "Build an app feature",
    description = "Turn an idea into a working implementation.",
    icon = LucideIcons.Code2,
    prompt = "Help me build this app feature. First explain the implementation plan, then list the files to create or edit, provide complete code, identify dependencies and configuration, and finish with testing steps.",
    recommendedMode = AssistantMode.CODE,
  ),
  StarterTemplate(
    id = "debug_error",
    category = TemplateCategory.DEBUG,
    title = "Fix an error",
    description = "Find the root cause and fix it.",
    icon = LucideIcons.Bug,
    prompt = "Help me debug this error. Explain what is causing it, identify the likely file or component involved, provide the corrected code, and show me how to verify the fix.",
    recommendedMode = AssistantMode.DEBUG,
  ),
  StarterTemplate(
    id = "review_code",
    category = TemplateCategory.REVIEW,
    title = "Review my code",
    description = "Find bugs, risks, and improvements.",
    icon = LucideIcons.ShieldCheck,
    prompt = "Review the code I provide for correctness, security, performance, readability, and maintainability. List findings by severity, explain their impact, and provide concrete fixes.",
    recommendedMode = AssistantMode.REVIEW,
  ),
  StarterTemplate(
    id = "design_system",
    category = TemplateCategory.ARCHITECTURE,
    title = "Design a system",
    description = "Plan a scalable app or backend.",
    icon = LucideIcons.Network,
    prompt = "Help me design the architecture for this application. Cover the frontend, backend, APIs, database structure, authentication, security, integrations, deployment, scalability, and testing. Explain important trade-offs.",
    recommendedMode = AssistantMode.ARCHITECTURE,
  ),
  StarterTemplate(
    id = "create_api",
    category = TemplateCategory.BUILD,
    title = "Create an API",
    description = "Design endpoints and server logic.",
    icon = LucideIcons.Route,
    prompt = "Help me design and implement this API. Define endpoints, HTTP methods, request and response examples, validation, authentication, authorization, error handling, database operations, and tests.",
    recommendedMode = AssistantMode.CODE,
  ),
  StarterTemplate(
    id = "design_database",
    category = TemplateCategory.ARCHITECTURE,
    title = "Design a database",
    description = "Structure data for reliable queries.",
    icon = LucideIcons.Database,
    prompt = "Help me design the database for this feature. Identify entities and relationships, propose collections or tables, fields, indexes, validation rules, access patterns, and migration considerations.",
    recommendedMode = AssistantMode.ARCHITECTURE,
  ),
  StarterTemplate(
    id = "learn_programming",
    category = TemplateCategory.LEARN,
    title = "Learn programming",
    description = "Understand concepts through examples.",
    icon = LucideIcons.GraduationCap,
    prompt = "Teach me this programming language or concept step by step. Start with the fundamentals, show clear examples, explain common mistakes, and give me a small practical exercise.",
    recommendedMode = AssistantMode.LEARN,
  ),
  StarterTemplate(
    id = "explain_code",
    category = TemplateCategory.LEARN,
    title = "Explain this code",
    description = "Understand what code does and why.",
    icon = LucideIcons.BookOpen,
    prompt = "Explain this code step by step. Describe the purpose of each important section, how the components interact, what data flows through it, and any potential issues.",
    recommendedMode = AssistantMode.EXPLAIN,
  ),
  StarterTemplate(
    id = "optimize_performance",
    category = TemplateCategory.REVIEW,
    title = "Optimize performance",
    description = "Find bottlenecks and improve speed.",
    icon = LucideIcons.Gauge,
    prompt = "Analyze this implementation for performance bottlenecks. Explain what is inefficient, prioritize improvements by impact, provide optimized code where appropriate, and describe how to measure the results.",
    recommendedMode = AssistantMode.REVIEW,
  ),
  StarterTemplate(
    id = "security_check",
    category = TemplateCategory.REVIEW,
    title = "Security check",
    description = "Identify security weaknesses.",
    icon = LucideIcons.Lock,
    prompt = "Review this application or code for security weaknesses. Check authentication, authorization, input validation, data exposure, secrets handling, dependencies, file uploads, and abuse protection. Prioritize findings and provide safe remediation steps.",
    recommendedMode = AssistantMode.REVIEW,
  ),
  StarterTemplate(
    id = "android_dev",
    category = TemplateCategory.BUILD,
    title = "Android development",
    description = "Build with Kotlin and Android tools.",
    icon = LucideIcons.Smartphone,
    prompt = "Help me implement this Android feature using the project’s existing architecture and conventions. Include Kotlin code, required files, Gradle dependencies, permissions if needed, lifecycle considerations, and testing instructions.",
    recommendedMode = AssistantMode.CODE,
  ),
  StarterTemplate(
    id = "deploy_project",
    category = TemplateCategory.BUILD,
    title = "Deploy a project",
    description = "Prepare and release an application.",
    icon = LucideIcons.CloudUpload,
    prompt = "Help me prepare this project for deployment. Review environment variables, build configuration, database migrations, security, hosting requirements, logging, monitoring, rollback strategy, and production verification.",
    recommendedMode = AssistantMode.ARCHITECTURE,
  ),
)

data class AttachedCodeFile(
  val uriString: String,
  val fileName: String,
  val extension: String,
  val sizeBytes: Long,
  val content: String,
) {
  fun toSelectedCodePayload(): String = "// File: $fileName\n$content"
}

sealed interface AttachmentLoadResult {
  data class Success(val file: AttachedCodeFile) : AttachmentLoadResult
  data class Error(val message: String) : AttachmentLoadResult
}

object AssistantAttachmentHelper {
  const val MAX_CODE_FILE_BYTES = 65_536L // 64 KB UTF-8 text/code context limit

  val supportedExtensions = setOf(
    "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx",
    "html", "css", "json", "xml", "yaml", "yml",
    "php", "go", "rs", "cpp", "c", "h",
    "sql", "md", "txt", "log",
  )

  fun validateExtensionAndSize(fileName: String, sizeBytes: Long?): String? {
    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    if (ext !in supportedExtensions) {
      return "Unsupported file type '.${ext.ifBlank { "unknown" }}'. Attach a code or text file (.kt, .java, .py, .js, .ts, .json, .xml, .sql, .md, .txt, etc.)."
    }
    if (sizeBytes != null && sizeBytes > MAX_CODE_FILE_BYTES) {
      return "File '$fileName' exceeds the 64 KB code context limit for DevSphere AI."
    }
    return null
  }

  fun readCodeFile(context: Context, uri: Uri): AttachmentLoadResult {
    val resolver = context.contentResolver
    val fileName = queryDisplayName(context, uri)?.takeIf { it.isNotBlank() } ?: "snippet.txt"
    val declaredSize = queryDeclaredSize(context, uri)
    validateExtensionAndSize(fileName, declaredSize)?.let { err ->
      return AttachmentLoadResult.Error(err)
    }

    val rawBytes = runCatching {
      resolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0L
        while (true) {
          val read = input.read(buf)
          if (read < 0) break
          total += read
          if (total > MAX_CODE_FILE_BYTES) {
            return AttachmentLoadResult.Error("File '$fileName' exceeds the 64 KB code context limit for DevSphere AI.")
          }
          out.write(buf, 0, read)
        }
        out.toByteArray()
      }
    }.getOrNull() ?: return AttachmentLoadResult.Error("Could not read '$fileName'.")

    if (rawBytes.isEmpty()) {
      return AttachmentLoadResult.Error("Selected file '$fileName' is empty.")
    }

    // Reject binary files containing null bytes
    if (rawBytes.any { it == 0.toByte() }) {
      return AttachmentLoadResult.Error("'$fileName' appears to be a binary file and cannot be analyzed as code.")
    }

    val text = rawBytes.toString(Charsets.UTF_8)
    val ext = fileName.substringAfterLast('.', "txt").lowercase(Locale.ROOT)
    return AttachmentLoadResult.Success(
      AttachedCodeFile(
        uriString = uri.toString(),
        fileName = fileName,
        extension = ext,
        sizeBytes = rawBytes.size.toLong(),
        content = text,
      ),
    )
  }

  fun formatBytes(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    else -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0) cursor.getString(idx) else null
      } else {
        null
      }
    }
  }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

  private fun queryDeclaredSize(context: Context, uri: Uri): Long? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
      } else {
        null
      }
    }
  }.getOrNull()
}

data class ParsedUserPrompt(
  val cleanText: String,
  val mode: AssistantMode?,
  val templateCategory: String?,
)

object AssistantPromptFormatter {
  private val headerRegex = Regex("""^\[Mode:\s*([a-zA-Z]+)(?:\s*\|\s*Template:\s*([a-zA-Z_-]+))?\]\s*\n+""")

  fun formatOutgoingPrompt(
    prompt: String,
    mode: AssistantMode,
    templateCategory: String? = null,
  ): String {
    val trimmed = prompt.trim()
    if (trimmed.isEmpty()) return ""
    if (mode == AssistantMode.ASK && templateCategory.isNullOrBlank()) {
      return trimmed
    }
    val metaPart = buildString {
      append("[Mode: ")
      append(mode.apiValue)
      if (!templateCategory.isNullOrBlank()) {
        append(" | Template: ")
        append(templateCategory)
      }
      append("]")
    }
    return "$metaPart\n$trimmed"
  }

  fun parseStoredPrompt(raw: String): ParsedUserPrompt {
    val match = headerRegex.find(raw)
    return if (match != null) {
      val modeApi = match.groupValues[1]
      val category = match.groupValues[2].takeIf { it.isNotBlank() }
      val clean = raw.substring(match.range.last + 1).trim()
      ParsedUserPrompt(
        cleanText = clean.ifBlank { raw },
        mode = AssistantMode.fromApiValue(modeApi),
        templateCategory = category,
      )
    } else {
      ParsedUserPrompt(cleanText = raw, mode = null, templateCategory = null)
    }
  }
}

enum class AssistantErrorKind {
  QUOTA_REACHED,
  PROVIDER_UNAVAILABLE,
  NETWORK_OFFLINE,
  EMPTY_RESPONSE,
  AUTH_REQUIRED,
  GENERAL,
}

data class ClassifiedAssistantError(
  val kind: AssistantErrorKind,
  val userMessage: String,
)

fun classifyAssistantError(
  code: String,
  httpStatus: Int? = null,
  rawMessage: String? = null,
): ClassifiedAssistantError {
  val normCode = code.uppercase(Locale.ROOT)
  val normMsg = rawMessage.orEmpty()
  val lowerMsg = normMsg.lowercase(Locale.ROOT)

  return when {
    normCode == "RATE_LIMITED" ||
      normCode == "QUOTA_EXCEEDED" ||
      normCode == "AI_QUOTA_EXCEEDED" ||
      httpStatus == 429 -> ClassifiedAssistantError(
      kind = AssistantErrorKind.QUOTA_REACHED,
      userMessage = "You have reached your current DevSphere AI usage limit.",
    )

    normCode == "AUTH_REQUIRED" || normCode == "NO_SIGNED_IN_USER" || httpStatus == 401 ->
      ClassifiedAssistantError(
        kind = AssistantErrorKind.AUTH_REQUIRED,
        userMessage = "Your session expired. Sign in again to continue with DevSphere AI.",
      )

    normCode == "EMPTY_RESPONSE" ->
      ClassifiedAssistantError(
        kind = AssistantErrorKind.EMPTY_RESPONSE,
        userMessage = "DevSphere AI returned an empty response. Your prompt is preserved—tap Retry to try again.",
      )

    normCode == "NETWORK_UNAVAILABLE" || normCode == "TIMEOUT" ->
      ClassifiedAssistantError(
        kind = AssistantErrorKind.NETWORK_OFFLINE,
        userMessage = if (normCode == "TIMEOUT") {
          "Connection timed out. Your prompt is saved—check your connection and retry."
        } else {
          "No internet connection. Connect to the internet and tap Retry."
        },
      )

    normCode == "SERVER_ERROR" ||
      normCode == "AI_ERROR" ||
      normCode == "AI_UNAVAILABLE" ||
      (httpStatus != null && httpStatus >= 500) ||
      lowerMsg.contains("gemini") ||
      lowerMsg.contains("generativelanguage") ||
      lowerMsg.contains("api key") -> ClassifiedAssistantError(
      kind = AssistantErrorKind.PROVIDER_UNAVAILABLE,
      userMessage = "DevSphere AI is temporarily unavailable. Please try again shortly.",
    )

    lowerMsg.contains("quota") ||
      lowerMsg.contains("daily limit") ||
      lowerMsg.contains("rate limit") -> ClassifiedAssistantError(
      kind = AssistantErrorKind.QUOTA_REACHED,
      userMessage = "You have reached your current DevSphere AI usage limit.",
    )

    else -> ClassifiedAssistantError(
      kind = AssistantErrorKind.GENERAL,
      userMessage = normMsg.ifBlank { "Unable to reach DevSphere AI right now. Please try again." },
    )
  }
}

data class ConversationDateGroup(
  val label: String,
  val items: List<AssistantConversationEntity>,
)

fun groupAndFilterConversations(
  conversations: List<AssistantConversationEntity>,
  query: String,
  nowMillis: Long = System.currentTimeMillis(),
): List<ConversationDateGroup> {
  val trimmed = query.trim().lowercase(Locale.ROOT)
  val filtered = if (trimmed.isEmpty()) {
    conversations
  } else {
    conversations.filter {
      it.title.lowercase(Locale.ROOT).contains(trimmed) ||
        (it.lastMessagePreview?.lowercase(Locale.ROOT)?.contains(trimmed) == true)
    }
  }

  val startOfToday = Calendar.getInstance().apply {
    timeInMillis = nowMillis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }.timeInMillis

  val startOfYesterday = startOfToday - 86_400_000L
  val startOfWeek = startOfToday - 7 * 86_400_000L

  val today = mutableListOf<AssistantConversationEntity>()
  val yesterday = mutableListOf<AssistantConversationEntity>()
  val lastWeek = mutableListOf<AssistantConversationEntity>()
  val older = mutableListOf<AssistantConversationEntity>()

  filtered.sortedByDescending { TimeUtils.parseIsoMillis(it.updatedAt) }.forEach { conv ->
    val millis = TimeUtils.parseIsoMillis(conv.updatedAt)
    when {
      millis <= 0L || millis >= startOfToday -> today += conv
      millis >= startOfYesterday -> yesterday += conv
      millis >= startOfWeek -> lastWeek += conv
      else -> older += conv
    }
  }

  return buildList {
    if (today.isNotEmpty()) add(ConversationDateGroup("Today", today))
    if (yesterday.isNotEmpty()) add(ConversationDateGroup("Yesterday", yesterday))
    if (lastWeek.isNotEmpty()) add(ConversationDateGroup("Previous 7 Days", lastWeek))
    if (older.isNotEmpty()) add(ConversationDateGroup("Older", older))
  }
}
