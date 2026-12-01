package com.buffer.timemanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "buffer_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val fuzzyNotifyEnabled: Boolean = true,
    val weekStartMonday: Boolean = true,
    val dailyDigestEnabled: Boolean = true,
    val hasSeenOnboarding: Boolean = false
)

/**
 * 偏好设置。文件名 `buffer_settings` 与所有键名均已冻结——
 * 覆盖安装时这些是用户数据的一部分，改名等于把设置重置。
 */
class SettingsStore(context: Context) {

    private val appContext = context.applicationContext

    val settings: Flow<AppSettings> = appContext.dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    suspend fun get(): AppSettings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = edit(Keys.THEME) { mode.name }

    suspend fun setRemindersEnabled(enabled: Boolean) = edit(Keys.REMINDERS) { enabled.toString() }

    suspend fun setFuzzyNotifyEnabled(enabled: Boolean) = edit(Keys.FUZZY_NOTIFY) { enabled.toString() }

    suspend fun setWeekStartMonday(monday: Boolean) = edit(Keys.WEEK_START) { monday.toString() }

    suspend fun setDailyDigestEnabled(enabled: Boolean) = edit(Keys.DIGEST) { enabled.toString() }

    suspend fun markOnboardingSeen() = edit(Keys.ONBOARDING) { "true" }

    private suspend fun edit(key: Preferences.Key<String>, value: () -> String) {
        appContext.dataStore.edit { prefs -> prefs[key] = value() }
    }

    private fun Preferences.toSettings(): AppSettings = AppSettings(
        themeMode = this[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM,
        remindersEnabled = this[Keys.REMINDERS]?.toBooleanStrictOrNull() ?: true,
        fuzzyNotifyEnabled = this[Keys.FUZZY_NOTIFY]?.toBooleanStrictOrNull() ?: true,
        weekStartMonday = this[Keys.WEEK_START]?.toBooleanStrictOrNull() ?: true,
        dailyDigestEnabled = this[Keys.DIGEST]?.toBooleanStrictOrNull() ?: true,
        hasSeenOnboarding = this[Keys.ONBOARDING]?.toBooleanStrictOrNull() ?: false
    )

    /** 键名是契约，只许追加，不许改名。 */
    object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val REMINDERS = stringPreferencesKey("reminders_enabled")
        val FUZZY_NOTIFY = stringPreferencesKey("fuzzy_notify_enabled")
        val WEEK_START = stringPreferencesKey("week_start_monday")
        val DIGEST = stringPreferencesKey("daily_digest_enabled")
        val ONBOARDING = stringPreferencesKey("has_seen_onboarding")
        val LAST_BACKUP_AT = stringPreferencesKey("last_backup_at")
    }
}
