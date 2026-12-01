package com.dayos.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dayos.scheduling.model.SchedulingMode
import com.dayos.scheduling.model.SchedulingPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dayosPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "dayos_preferences")

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class DayosUserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val schedulingMode: SchedulingMode = SchedulingMode.ASSISTED,
    val wakeUpMinute: Int = 7 * 60,
    val sleepMinute: Int = 23 * 60,
    val minBreakMinutes: Int = 10,
    val maxDailyHours: Int = 9,
    val quietHoursStartMinute: Int = 23 * 60,
    val quietHoursEndMinute: Int = 7 * 60,
    val notificationsEnabled: Boolean = true,
    val obsidianVaultTreeUri: String? = null,
    val sourceFolderTreeUri: String? = null,
    val autoOrganizeFiles: Boolean = false,
    val alarmMediaUri: String? = null,
    val alarmMediaLabel: String = "Shuzo Matsuoka — You Are The Sun (Default Video)",
    val alarmMediaIsVideo: Boolean = true
) {
    fun toSchedulingPreferences(): SchedulingPreferences = SchedulingPreferences(
        mode = schedulingMode,
        wakeUpMinute = wakeUpMinute,
        sleepMinute = sleepMinute,
        minBreakMinutes = minBreakMinutes,
        maxDailyScheduledMinutes = maxDailyHours * 60
    )
}

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SCHEDULING_MODE = stringPreferencesKey("scheduling_mode")
        val WAKE_MINUTE = intPreferencesKey("wake_minute")
        val SLEEP_MINUTE = intPreferencesKey("sleep_minute")
        val MIN_BREAK = intPreferencesKey("min_break")
        val MAX_DAILY_HOURS = intPreferencesKey("max_daily_hours")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val OBSIDIAN_VAULT_URI = stringPreferencesKey("obsidian_vault_uri")
        val SOURCE_FOLDER_URI = stringPreferencesKey("source_folder_uri")
        val AUTO_ORGANIZE_FILES = booleanPreferencesKey("auto_organize_files")
        val PROFILE_SEEDED_V1 = booleanPreferencesKey("ankush_profile_seeded_v1")
        val ALARM_MEDIA_URI = stringPreferencesKey("alarm_media_uri")
        val ALARM_MEDIA_LABEL = stringPreferencesKey("alarm_media_label")
        val ALARM_MEDIA_IS_VIDEO = booleanPreferencesKey("alarm_media_is_video")
    }

    val settingsFlow: Flow<DayosUserSettings> = context.dayosPrefsDataStore.data.map { prefs ->
        DayosUserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            schedulingMode = prefs[Keys.SCHEDULING_MODE]?.let { runCatching { SchedulingMode.valueOf(it) }.getOrNull() } ?: SchedulingMode.ASSISTED,
            wakeUpMinute = prefs[Keys.WAKE_MINUTE] ?: (7 * 60),
            sleepMinute = prefs[Keys.SLEEP_MINUTE] ?: (23 * 60),
            minBreakMinutes = prefs[Keys.MIN_BREAK] ?: 10,
            maxDailyHours = prefs[Keys.MAX_DAILY_HOURS] ?: 9,
            quietHoursStartMinute = prefs[Keys.QUIET_START] ?: (23 * 60),
            quietHoursEndMinute = prefs[Keys.QUIET_END] ?: (7 * 60),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            obsidianVaultTreeUri = prefs[Keys.OBSIDIAN_VAULT_URI],
            sourceFolderTreeUri = prefs[Keys.SOURCE_FOLDER_URI],
            autoOrganizeFiles = prefs[Keys.AUTO_ORGANIZE_FILES] ?: false,
            alarmMediaUri = prefs[Keys.ALARM_MEDIA_URI],
            alarmMediaLabel = prefs[Keys.ALARM_MEDIA_LABEL] ?: "Shuzo Matsuoka — You Are The Sun (Default Video)",
            alarmMediaIsVideo = prefs[Keys.ALARM_MEDIA_IS_VIDEO] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dayosPrefsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSchedulingMode(mode: SchedulingMode) {
        context.dayosPrefsDataStore.edit { it[Keys.SCHEDULING_MODE] = mode.name }
    }

    suspend fun setWakeSleep(wakeMinute: Int, sleepMinute: Int) {
        context.dayosPrefsDataStore.edit {
            it[Keys.WAKE_MINUTE] = wakeMinute
            it[Keys.SLEEP_MINUTE] = sleepMinute
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dayosPrefsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setObsidianVaultUri(uri: String?) {
        context.dayosPrefsDataStore.edit {
            if (uri == null) it.remove(Keys.OBSIDIAN_VAULT_URI) else it[Keys.OBSIDIAN_VAULT_URI] = uri
        }
    }

    suspend fun setSourceFolderUri(uri: String?) {
        context.dayosPrefsDataStore.edit {
            if (uri == null) it.remove(Keys.SOURCE_FOLDER_URI) else it[Keys.SOURCE_FOLDER_URI] = uri
        }
    }

    suspend fun setAutoOrganizeFiles(enabled: Boolean) {
        context.dayosPrefsDataStore.edit { it[Keys.AUTO_ORGANIZE_FILES] = enabled }
    }

    suspend fun isProfileSeeded(): Boolean {
        return context.dayosPrefsDataStore.data.first()[Keys.PROFILE_SEEDED_V1] ?: false
    }

    suspend fun markProfileSeeded() {
        context.dayosPrefsDataStore.edit { it[Keys.PROFILE_SEEDED_V1] = true }
    }

    suspend fun setAlarmMedia(uri: String?, label: String, isVideo: Boolean) {
        context.dayosPrefsDataStore.edit {
            if (uri == null) it.remove(Keys.ALARM_MEDIA_URI) else it[Keys.ALARM_MEDIA_URI] = uri
            it[Keys.ALARM_MEDIA_LABEL] = label
            it[Keys.ALARM_MEDIA_IS_VIDEO] = isVideo
        }
    }
}
