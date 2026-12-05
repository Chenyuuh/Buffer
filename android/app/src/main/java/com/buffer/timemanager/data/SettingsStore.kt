package com.buffer.timemanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.buffer.timemanager.domain.Clock
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "buffer_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val remindersEnabled: Boolean = true,
    val fuzzyNotifyEnabled: Boolean = true,
    val weekStartMonday: Boolean = true,
    val dailyDigestEnabled: Boolean = true,
    // v4.1.0 首页默认状态：false = 收起成两个计数圆，true = 直接展开成两栏
    val homeExpandedByDefault: Boolean = false,
    // 上次导出备份的时刻，只用来在设置里提示「多久没备份了」
    val lastBackupAt: Long = 0L,
    // v5.0.6 UI 皮肤：classic / liquid。启动时读一次，切换后需要重启才完全生效
    val uiStyle: String = "liquid",
    /** 液态玻璃的浓淡：1 = 最厚，0 = 几乎全透。 */
    val glassOpacity: Float = 0.82f,
    val hasSeenOnboarding: Boolean = false,
    // v2.1.0 番茄钟：只追加，默认值就是「25 / 5 / 15 / 有声」
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroShortBreak: Int = 5,
    val pomodoroLongBreak: Int = 15,
    val pomodoroSoundEnabled: Boolean = true,
    // v3.9.0 专注模式运行态：不改数据库，只存这一轮的绝对结束时刻与来源
    val focusEndAt: Long = 0L,
    val focusTotalSeconds: Long = 0L,
    val focusPrompt: String = "",
    // v4.0.9 生活小票：被藏起来的应用（forever 列表 + 只对某一天生效的列表）
    val hiddenUsageApps: List<String> = emptyList(),
    val todayHiddenUsageApps: List<String> = emptyList(),
    val todayHiddenUsageDay: Long = 0L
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

    suspend fun setUIStyle(style: String) = edit(Keys.UI_STYLE) { style }

    suspend fun setGlassOpacity(value: Float) =
        edit(Keys.GLASS_OPACITY) { value.coerceIn(0.15f, 1f).toString() }

    suspend fun setRemindersEnabled(enabled: Boolean) = edit(Keys.REMINDERS) { enabled.toString() }

    suspend fun setFuzzyNotifyEnabled(enabled: Boolean) = edit(Keys.FUZZY_NOTIFY) { enabled.toString() }

    suspend fun setWeekStartMonday(monday: Boolean) = edit(Keys.WEEK_START) { monday.toString() }

    suspend fun setDailyDigestEnabled(enabled: Boolean) = edit(Keys.DIGEST) { enabled.toString() }

    suspend fun markOnboardingSeen() = edit(Keys.ONBOARDING) { "true" }

    suspend fun setHomeExpandedByDefault(expanded: Boolean) =
        edit(Keys.HOME_EXPANDED) { expanded.toString() }

    suspend fun markBackupDone() =
        edit(Keys.LAST_BACKUP_AT) { System.currentTimeMillis().toString() }

    // ---------------------------------------------------------------- 番茄钟（v2.1.0 追加）

    suspend fun setPomodoroFocusMinutes(minutes: Int) =
        edit(Keys.POMO_FOCUS) { minutes.coerceIn(1, 180).toString() }

    suspend fun setPomodoroShortBreak(minutes: Int) =
        edit(Keys.POMO_SHORT_BREAK) { minutes.coerceIn(1, 60).toString() }

    suspend fun setPomodoroLongBreak(minutes: Int) =
        edit(Keys.POMO_LONG_BREAK) { minutes.coerceIn(1, 120).toString() }

    suspend fun setPomodoroSoundEnabled(enabled: Boolean) =
        edit(Keys.POMO_SOUND) { enabled.toString() }

    // ---------------------------------------------------------------- 专注运行态（v3.9.0 追加）

    /**
     * 一次写入专注状态。endAt = 0 表示没有专注在进行（暂停/结束/归零）。
     * 三个键一起写，避免「结束了但总时长还留着」这种半截状态。
     */
    suspend fun setFocusState(endAt: Long, totalSeconds: Long, prompt: String) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.FOCUS_END_AT] = endAt.coerceAtLeast(0L)
            prefs[Keys.FOCUS_TOTAL_SECONDS] = totalSeconds.coerceAtLeast(0L)
            prefs[Keys.FOCUS_PROMPT] = prompt
        }
    }

    suspend fun clearFocusState() = setFocusState(0L, 0L, "")

    // ---------------------------------------------------------------- 生活小票隐藏（v4.0.9 追加）

    /**
     * 把某个应用从小票里藏掉。forever = false 时只对今天生效，
     * 第二天自动失效（用日期做配对，旧日期的那份数据读的时候直接当空）。
     */
    suspend fun hideUsageApp(packageName: String, forever: Boolean) {
        val today = Clock.today().toEpochDay()
        appContext.dataStore.edit { prefs ->
            if (forever) {
                prefs[Keys.HIDDEN_APPS] = (prefs[Keys.HIDDEN_APPS] ?: emptySet()) + packageName
            } else {
                val previous = if (prefs[Keys.TODAY_HIDDEN_DAY] == today) {
                    prefs[Keys.TODAY_HIDDEN_APPS] ?: emptySet()
                } else {
                    emptySet()
                }
                prefs[Keys.TODAY_HIDDEN_APPS] = previous + packageName
                prefs[Keys.TODAY_HIDDEN_DAY] = today
            }
        }
    }

    suspend fun unhideUsageApp(packageName: String) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.HIDDEN_APPS] = (prefs[Keys.HIDDEN_APPS] ?: emptySet()) - packageName
            prefs[Keys.TODAY_HIDDEN_APPS] = (prefs[Keys.TODAY_HIDDEN_APPS] ?: emptySet()) - packageName
        }
    }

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
        hasSeenOnboarding = this[Keys.ONBOARDING]?.toBooleanStrictOrNull() ?: false,
        homeExpandedByDefault = this[Keys.HOME_EXPANDED]?.toBooleanStrictOrNull() ?: false,
        lastBackupAt = this[Keys.LAST_BACKUP_AT]?.toLongOrNull() ?: 0L,
        uiStyle = this[Keys.UI_STYLE] ?: "liquid",
        glassOpacity = this[Keys.GLASS_OPACITY]?.toFloatOrNull()?.coerceIn(0.15f, 1f) ?: 0.82f,
        pomodoroFocusMinutes = this[Keys.POMO_FOCUS]?.toIntOrNull()?.coerceIn(1, 180) ?: 25,
        pomodoroShortBreak = this[Keys.POMO_SHORT_BREAK]?.toIntOrNull()?.coerceIn(1, 60) ?: 5,
        pomodoroLongBreak = this[Keys.POMO_LONG_BREAK]?.toIntOrNull()?.coerceIn(1, 120) ?: 15,
        pomodoroSoundEnabled = this[Keys.POMO_SOUND]?.toBooleanStrictOrNull() ?: true,
        focusEndAt = this[Keys.FOCUS_END_AT] ?: 0L,
        focusTotalSeconds = this[Keys.FOCUS_TOTAL_SECONDS] ?: 0L,
        focusPrompt = this[Keys.FOCUS_PROMPT] ?: "",
        hiddenUsageApps = this[Keys.HIDDEN_APPS]?.toList().orEmpty(),
        todayHiddenUsageApps = this[Keys.TODAY_HIDDEN_APPS]?.toList().orEmpty(),
        todayHiddenUsageDay = this[Keys.TODAY_HIDDEN_DAY] ?: 0L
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
        val HOME_EXPANDED = stringPreferencesKey("home_expanded_by_default")
        val UI_STYLE = stringPreferencesKey("ui_style")
        val GLASS_OPACITY = stringPreferencesKey("glass_opacity")

        // v2.1.0 番茄钟：旧键一个都没动，这里只追加
        val POMO_FOCUS = stringPreferencesKey("pomodoro_focus_minutes")
        val POMO_SHORT_BREAK = stringPreferencesKey("pomodoro_short_break_minutes")
        val POMO_LONG_BREAK = stringPreferencesKey("pomodoro_long_break_minutes")
        val POMO_SOUND = stringPreferencesKey("pomodoro_sound_enabled")

        // v3.9.0 专注模式：运行态放 DataStore，数据库版本保持 3 不动
        val FOCUS_END_AT = longPreferencesKey("focus_end_at")
        val FOCUS_TOTAL_SECONDS = longPreferencesKey("focus_total_seconds")
        val FOCUS_PROMPT = stringPreferencesKey("focus_prompt")

        // v4.0.9 生活小票：只记录被藏起来的包名，不碰系统里的任何使用数据
        val HIDDEN_APPS = stringSetPreferencesKey("usage_hidden_apps")
        val TODAY_HIDDEN_APPS = stringSetPreferencesKey("usage_today_hidden_apps")
        val TODAY_HIDDEN_DAY = longPreferencesKey("usage_today_hidden_day")
    }
}
