package com.example.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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

class PreferencesRepository(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
    val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    val DATA_SAVER = booleanPreferencesKey("data_saver")
    val FEED_MODE = stringPreferencesKey("preferred_feed_mode")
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
}
