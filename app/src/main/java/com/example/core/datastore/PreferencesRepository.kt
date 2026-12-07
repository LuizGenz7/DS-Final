package com.example.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "devsphere_settings")

data class UserSettings(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val reduceTransparency: Boolean = false,
  val reduceMotion: Boolean = false,
  val dataSaver: Boolean = false,
  val preferredFeedMode: String = "personalized",
)

enum class EditorThemeChoice(val id: String, val label: String) {
  FOLLOW_APP("system", "Follow App Theme"),
  DEVSPHERE_DARK("devsphere_dark", "DevSphere Dark"),
  DEVSPHERE_LIGHT("devsphere_light", "DevSphere Light"),
  MONOKAI_NIGHT("monokai_night", "Monokai Night"),
  NORDIC_SLATE("nordic_slate", "Nordic Slate"),
}

data class IdeEditorSettings(
  val fontSizeSp: Float = 13.5f,
  val tabSize: Int = 2,
  val wordWrap: Boolean = false,
  val showLineNumbers: Boolean = true,
  val autoCloseBrackets: Boolean = true,
  val autoCloseHtmlTags: Boolean = true,
  val autoIndent: Boolean = true,
  val autoSave: Boolean = true,
  val liveDiagnostics: Boolean = true,
  val autocompleteEnabled: Boolean = true,
  val codeFoldingEnabled: Boolean = true,
  val editorTheme: EditorThemeChoice = EditorThemeChoice.FOLLOW_APP,
)

data class CloudIdePreferences(
  val defaultCloudProvider: String = "daytona", // daytona | e2b | custom_runner
  val autoProviderSelection: Boolean = false,
  val defaultBuildProvider: String = "github_actions", // github_actions | cloud_runner
  val defaultRuntimeImage: String = "node-20-flutter-android",
  val idleShutdownMinutes: Int = 30,
  val cloudAuthMode: String = "direct_byok", // backend_proxy | direct_byok
)

data class DriveBackupPreferences(
  val autoBackupEnabled: Boolean = false,
  val backupIntervalHours: Int = 24,
  val defaultBackupFolderId: String? = null,
  val defaultBackupFolderName: String = "DevSphere Backups",
  val defaultBackupProjectId: String? = null,
  val lastScheduledBackupAtMillis: Long = 0L,
  val lastScheduledBackupStatus: String? = null,
)

class PreferencesRepository(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
    val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    val DATA_SAVER = booleanPreferencesKey("data_saver")
    val FEED_MODE = stringPreferencesKey("preferred_feed_mode")

    val IDE_FONT_SIZE = floatPreferencesKey("ide_font_size")
    val IDE_TAB_SIZE = intPreferencesKey("ide_tab_size")
    val IDE_WORD_WRAP = booleanPreferencesKey("ide_word_wrap")
    val IDE_LINE_NUMBERS = booleanPreferencesKey("ide_line_numbers")
    val IDE_AUTO_BRACKETS = booleanPreferencesKey("ide_auto_brackets")
    val IDE_AUTO_HTML_TAGS = booleanPreferencesKey("ide_auto_html_tags")
    val IDE_AUTO_INDENT = booleanPreferencesKey("ide_auto_indent")
    val IDE_AUTO_SAVE = booleanPreferencesKey("ide_auto_save")
    val IDE_LIVE_DIAGNOSTICS = booleanPreferencesKey("ide_live_diagnostics")
    val IDE_AUTOCOMPLETE = booleanPreferencesKey("ide_autocomplete")
    val IDE_CODE_FOLDING = booleanPreferencesKey("ide_code_folding")
    val IDE_THEME = stringPreferencesKey("ide_editor_theme")

    val CLOUD_DEFAULT_PROVIDER = stringPreferencesKey("cloud_default_provider")
    val CLOUD_AUTO_SELECT = booleanPreferencesKey("cloud_auto_select")
    val CLOUD_DEFAULT_BUILD_PROVIDER = stringPreferencesKey("cloud_default_build_provider")
    val CLOUD_DEFAULT_RUNTIME_IMAGE = stringPreferencesKey("cloud_default_runtime_image")
    val CLOUD_IDLE_SHUTDOWN_MINUTES = intPreferencesKey("cloud_idle_shutdown_minutes")
    val CLOUD_AUTH_MODE = stringPreferencesKey("cloud_auth_mode")

    val DRIVE_AUTO_BACKUP_ENABLED = booleanPreferencesKey("drive_auto_backup_enabled")
    val DRIVE_BACKUP_INTERVAL_HOURS = intPreferencesKey("drive_backup_interval_hours")
    val DRIVE_BACKUP_FOLDER_ID = stringPreferencesKey("drive_backup_folder_id")
    val DRIVE_BACKUP_FOLDER_NAME = stringPreferencesKey("drive_backup_folder_name")
    val DRIVE_BACKUP_PROJECT_ID = stringPreferencesKey("drive_backup_project_id")
    val DRIVE_LAST_BACKUP_AT = androidx.datastore.preferences.core.longPreferencesKey("drive_last_backup_at")
    val DRIVE_LAST_BACKUP_STATUS = stringPreferencesKey("drive_last_backup_status")
  }

  val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
    val mode = runCatching {
      ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
    }.getOrDefault(ThemeMode.DARK)
    UserSettings(
      themeMode = mode,
      reduceTransparency = prefs[Keys.REDUCE_TRANSPARENCY] ?: false,
      reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
      dataSaver = prefs[Keys.DATA_SAVER] ?: false,
      preferredFeedMode = prefs[Keys.FEED_MODE] ?: "personalized",
    )
  }

  val ideSettings: Flow<IdeEditorSettings> = context.dataStore.data.map { prefs ->
    val themeId = prefs[Keys.IDE_THEME] ?: EditorThemeChoice.FOLLOW_APP.id
    val themeChoice = EditorThemeChoice.entries.firstOrNull { it.id == themeId } ?: EditorThemeChoice.FOLLOW_APP
    IdeEditorSettings(
      fontSizeSp = (prefs[Keys.IDE_FONT_SIZE] ?: 13.5f).coerceIn(10f, 24f),
      tabSize = if ((prefs[Keys.IDE_TAB_SIZE] ?: 2) == 4) 4 else 2,
      wordWrap = prefs[Keys.IDE_WORD_WRAP] ?: false,
      showLineNumbers = prefs[Keys.IDE_LINE_NUMBERS] ?: true,
      autoCloseBrackets = prefs[Keys.IDE_AUTO_BRACKETS] ?: true,
      autoCloseHtmlTags = prefs[Keys.IDE_AUTO_HTML_TAGS] ?: true,
      autoIndent = prefs[Keys.IDE_AUTO_INDENT] ?: true,
      autoSave = prefs[Keys.IDE_AUTO_SAVE] ?: true,
      liveDiagnostics = prefs[Keys.IDE_LIVE_DIAGNOSTICS] ?: true,
      autocompleteEnabled = prefs[Keys.IDE_AUTOCOMPLETE] ?: true,
      codeFoldingEnabled = prefs[Keys.IDE_CODE_FOLDING] ?: true,
      editorTheme = themeChoice,
    )
  }

  val cloudIdePreferences: Flow<CloudIdePreferences> = context.dataStore.data.map { prefs ->
    CloudIdePreferences(
      defaultCloudProvider = prefs[Keys.CLOUD_DEFAULT_PROVIDER] ?: "daytona",
      autoProviderSelection = prefs[Keys.CLOUD_AUTO_SELECT] ?: false,
      defaultBuildProvider = prefs[Keys.CLOUD_DEFAULT_BUILD_PROVIDER] ?: "github_actions",
      defaultRuntimeImage = prefs[Keys.CLOUD_DEFAULT_RUNTIME_IMAGE] ?: "node-20-flutter-android",
      idleShutdownMinutes = (prefs[Keys.CLOUD_IDLE_SHUTDOWN_MINUTES] ?: 30).coerceIn(5, 240),
      cloudAuthMode = prefs[Keys.CLOUD_AUTH_MODE] ?: "direct_byok",
    )
  }

  val driveBackupPreferences: Flow<DriveBackupPreferences> = context.dataStore.data.map { prefs ->
    DriveBackupPreferences(
      autoBackupEnabled = prefs[Keys.DRIVE_AUTO_BACKUP_ENABLED] ?: false,
      backupIntervalHours = (prefs[Keys.DRIVE_BACKUP_INTERVAL_HOURS] ?: 24).coerceIn(6, 168),
      defaultBackupFolderId = prefs[Keys.DRIVE_BACKUP_FOLDER_ID]?.takeIf { it.isNotBlank() },
      defaultBackupFolderName = prefs[Keys.DRIVE_BACKUP_FOLDER_NAME]?.takeIf { it.isNotBlank() } ?: "DevSphere Backups",
      defaultBackupProjectId = prefs[Keys.DRIVE_BACKUP_PROJECT_ID]?.takeIf { it.isNotBlank() },
      lastScheduledBackupAtMillis = prefs[Keys.DRIVE_LAST_BACKUP_AT] ?: 0L,
      lastScheduledBackupStatus = prefs[Keys.DRIVE_LAST_BACKUP_STATUS]?.takeIf { it.isNotBlank() },
    )
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setReduceTransparency(enabled: Boolean) {
    context.dataStore.edit { it[Keys.REDUCE_TRANSPARENCY] = enabled }
  }

  suspend fun setReduceMotion(enabled: Boolean) {
    context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
  }

  suspend fun setDataSaver(enabled: Boolean) {
    context.dataStore.edit { it[Keys.DATA_SAVER] = enabled }
  }

  suspend fun setPreferredFeedMode(mode: String) {
    context.dataStore.edit { it[Keys.FEED_MODE] = mode }
  }

  suspend fun updateIdeSettings(transform: (IdeEditorSettings) -> IdeEditorSettings) {
    context.dataStore.edit { prefs ->
      val currentTheme = EditorThemeChoice.entries.firstOrNull { it.id == prefs[Keys.IDE_THEME] }
        ?: EditorThemeChoice.FOLLOW_APP
      val current = IdeEditorSettings(
        fontSizeSp = (prefs[Keys.IDE_FONT_SIZE] ?: 13.5f).coerceIn(10f, 24f),
        tabSize = if ((prefs[Keys.IDE_TAB_SIZE] ?: 2) == 4) 4 else 2,
        wordWrap = prefs[Keys.IDE_WORD_WRAP] ?: false,
        showLineNumbers = prefs[Keys.IDE_LINE_NUMBERS] ?: true,
        autoCloseBrackets = prefs[Keys.IDE_AUTO_BRACKETS] ?: true,
        autoCloseHtmlTags = prefs[Keys.IDE_AUTO_HTML_TAGS] ?: true,
        autoIndent = prefs[Keys.IDE_AUTO_INDENT] ?: true,
        autoSave = prefs[Keys.IDE_AUTO_SAVE] ?: true,
        liveDiagnostics = prefs[Keys.IDE_LIVE_DIAGNOSTICS] ?: true,
        autocompleteEnabled = prefs[Keys.IDE_AUTOCOMPLETE] ?: true,
        codeFoldingEnabled = prefs[Keys.IDE_CODE_FOLDING] ?: true,
        editorTheme = currentTheme,
      )
      val next = transform(current)
      prefs[Keys.IDE_FONT_SIZE] = next.fontSizeSp.coerceIn(10f, 24f)
      prefs[Keys.IDE_TAB_SIZE] = if (next.tabSize == 4) 4 else 2
      prefs[Keys.IDE_WORD_WRAP] = next.wordWrap
      prefs[Keys.IDE_LINE_NUMBERS] = next.showLineNumbers
      prefs[Keys.IDE_AUTO_BRACKETS] = next.autoCloseBrackets
      prefs[Keys.IDE_AUTO_HTML_TAGS] = next.autoCloseHtmlTags
      prefs[Keys.IDE_AUTO_INDENT] = next.autoIndent
      prefs[Keys.IDE_AUTO_SAVE] = next.autoSave
      prefs[Keys.IDE_LIVE_DIAGNOSTICS] = next.liveDiagnostics
      prefs[Keys.IDE_AUTOCOMPLETE] = next.autocompleteEnabled
      prefs[Keys.IDE_CODE_FOLDING] = next.codeFoldingEnabled
      prefs[Keys.IDE_THEME] = next.editorTheme.id
    }
  }

  suspend fun updateCloudIdePreferences(transform: (CloudIdePreferences) -> CloudIdePreferences) {
    context.dataStore.edit { prefs ->
      val current = CloudIdePreferences(
        defaultCloudProvider = prefs[Keys.CLOUD_DEFAULT_PROVIDER] ?: "daytona",
        autoProviderSelection = prefs[Keys.CLOUD_AUTO_SELECT] ?: false,
        defaultBuildProvider = prefs[Keys.CLOUD_DEFAULT_BUILD_PROVIDER] ?: "github_actions",
        defaultRuntimeImage = prefs[Keys.CLOUD_DEFAULT_RUNTIME_IMAGE] ?: "node-20-flutter-android",
        idleShutdownMinutes = (prefs[Keys.CLOUD_IDLE_SHUTDOWN_MINUTES] ?: 30).coerceIn(5, 240),
        cloudAuthMode = prefs[Keys.CLOUD_AUTH_MODE] ?: "direct_byok",
      )
      val next = transform(current)
      prefs[Keys.CLOUD_DEFAULT_PROVIDER] = next.defaultCloudProvider
      prefs[Keys.CLOUD_AUTO_SELECT] = next.autoProviderSelection
      prefs[Keys.CLOUD_DEFAULT_BUILD_PROVIDER] = next.defaultBuildProvider
      prefs[Keys.CLOUD_DEFAULT_RUNTIME_IMAGE] = next.defaultRuntimeImage
      prefs[Keys.CLOUD_IDLE_SHUTDOWN_MINUTES] = next.idleShutdownMinutes.coerceIn(5, 240)
      prefs[Keys.CLOUD_AUTH_MODE] = next.cloudAuthMode
    }
  }

  suspend fun updateDriveBackupPreferences(
    transform: (DriveBackupPreferences) -> DriveBackupPreferences,
  ): DriveBackupPreferences {
    var result = DriveBackupPreferences()
    context.dataStore.edit { prefs ->
      val current = DriveBackupPreferences(
        autoBackupEnabled = prefs[Keys.DRIVE_AUTO_BACKUP_ENABLED] ?: false,
        backupIntervalHours = (prefs[Keys.DRIVE_BACKUP_INTERVAL_HOURS] ?: 24).coerceIn(6, 168),
        defaultBackupFolderId = prefs[Keys.DRIVE_BACKUP_FOLDER_ID]?.takeIf { it.isNotBlank() },
        defaultBackupFolderName = prefs[Keys.DRIVE_BACKUP_FOLDER_NAME]?.takeIf { it.isNotBlank() } ?: "DevSphere Backups",
        defaultBackupProjectId = prefs[Keys.DRIVE_BACKUP_PROJECT_ID]?.takeIf { it.isNotBlank() },
        lastScheduledBackupAtMillis = prefs[Keys.DRIVE_LAST_BACKUP_AT] ?: 0L,
        lastScheduledBackupStatus = prefs[Keys.DRIVE_LAST_BACKUP_STATUS]?.takeIf { it.isNotBlank() },
      )
      val next = transform(current)
      val sanitized = next.copy(
        backupIntervalHours = next.backupIntervalHours.coerceIn(6, 168),
        defaultBackupFolderId = next.defaultBackupFolderId?.takeIf { it.isNotBlank() },
        defaultBackupFolderName = next.defaultBackupFolderName.ifBlank { "DevSphere Backups" },
        defaultBackupProjectId = next.defaultBackupProjectId?.takeIf { it.isNotBlank() },
        lastScheduledBackupStatus = next.lastScheduledBackupStatus?.takeIf { it.isNotBlank() },
      )
      result = sanitized
      prefs[Keys.DRIVE_AUTO_BACKUP_ENABLED] = sanitized.autoBackupEnabled
      prefs[Keys.DRIVE_BACKUP_INTERVAL_HOURS] = sanitized.backupIntervalHours
      if (sanitized.defaultBackupFolderId.isNullOrBlank()) prefs.remove(Keys.DRIVE_BACKUP_FOLDER_ID)
      else prefs[Keys.DRIVE_BACKUP_FOLDER_ID] = sanitized.defaultBackupFolderId
      prefs[Keys.DRIVE_BACKUP_FOLDER_NAME] = sanitized.defaultBackupFolderName
      if (sanitized.defaultBackupProjectId.isNullOrBlank()) prefs.remove(Keys.DRIVE_BACKUP_PROJECT_ID)
      else prefs[Keys.DRIVE_BACKUP_PROJECT_ID] = sanitized.defaultBackupProjectId
      prefs[Keys.DRIVE_LAST_BACKUP_AT] = sanitized.lastScheduledBackupAtMillis
      if (sanitized.lastScheduledBackupStatus.isNullOrBlank()) prefs.remove(Keys.DRIVE_LAST_BACKUP_STATUS)
      else prefs[Keys.DRIVE_LAST_BACKUP_STATUS] = sanitized.lastScheduledBackupStatus
    }
    return result
  }
}
