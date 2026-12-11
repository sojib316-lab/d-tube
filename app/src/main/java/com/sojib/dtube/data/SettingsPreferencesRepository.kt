package com.sojib.dtube.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sojib.dtube.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "dtube_settings")

enum class VideoQualityPreference(val label: String) {
    HIGHEST("Highest Available"),
    HD_1080("1080p Full HD"),
    HD_720("720p HD"),
    SD_480("480p SD"),
    AUDIO_ONLY("Audio Only")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val downloadFolderUri: String? = null,
    val downloadFolderLabel: String = "DTube Library (App & Downloads)",
    val defaultVideoQuality: VideoQualityPreference = VideoQualityPreference.HIGHEST,
    val downloadNotificationsEnabled: Boolean = true,
    val resumeVideoPosition: Boolean = true,
    val pauseOnHeadsetDisconnect: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val shieldsEnabled: Boolean = true,
    val blockTrackers: Boolean = true,
    val javascriptEnabled: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val browserHomeUrl: String = "https://duckduckgo.com",
    val totalBlockedRequests: Long = 0L
)

class SettingsPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DOWNLOAD_FOLDER_URI = stringPreferencesKey("download_folder_uri")
        val DOWNLOAD_FOLDER_LABEL = stringPreferencesKey("download_folder_label")
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val DOWNLOAD_NOTIFICATIONS = booleanPreferencesKey("download_notifications")
        val RESUME_VIDEO_POSITION = booleanPreferencesKey("resume_video_position")
        val PAUSE_ON_HEADSET_DISCONNECT = booleanPreferencesKey("pause_on_headset_disconnect")
        val DEFAULT_PLAYBACK_SPEED = floatPreferencesKey("default_playback_speed")
        val SHIELDS_ENABLED = booleanPreferencesKey("shields_enabled")
        val BLOCK_TRACKERS = booleanPreferencesKey("block_trackers")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val SAFE_BROWSING_ENABLED = booleanPreferencesKey("safe_browsing_enabled")
        val BROWSER_HOME_URL = stringPreferencesKey("browser_home_url")
        val TOTAL_BLOCKED_REQUESTS = longPreferencesKey("total_blocked_requests")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            downloadFolderUri = prefs[Keys.DOWNLOAD_FOLDER_URI],
            downloadFolderLabel = prefs[Keys.DOWNLOAD_FOLDER_LABEL] ?: "DTube Library (App & Downloads)",
            defaultVideoQuality = prefs[Keys.DEFAULT_QUALITY]?.let {
                runCatching { VideoQualityPreference.valueOf(it) }.getOrNull()
            } ?: VideoQualityPreference.HIGHEST,
            downloadNotificationsEnabled = prefs[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
            resumeVideoPosition = prefs[Keys.RESUME_VIDEO_POSITION] ?: true,
            pauseOnHeadsetDisconnect = prefs[Keys.PAUSE_ON_HEADSET_DISCONNECT] ?: true,
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_PLAYBACK_SPEED] ?: 1.0f,
            shieldsEnabled = prefs[Keys.SHIELDS_ENABLED] ?: true,
            blockTrackers = prefs[Keys.BLOCK_TRACKERS] ?: true,
            javascriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            safeBrowsingEnabled = prefs[Keys.SAFE_BROWSING_ENABLED] ?: true,
            browserHomeUrl = prefs[Keys.BROWSER_HOME_URL] ?: "https://duckduckgo.com",
            totalBlockedRequests = prefs[Keys.TOTAL_BLOCKED_REQUESTS] ?: 0L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDownloadFolder(uri: String?, label: String) {
        context.dataStore.edit {
            if (uri == null) {
                it.remove(Keys.DOWNLOAD_FOLDER_URI)
            } else {
                it[Keys.DOWNLOAD_FOLDER_URI] = uri
            }
            it[Keys.DOWNLOAD_FOLDER_LABEL] = label
        }
    }

    suspend fun setDefaultVideoQuality(quality: VideoQualityPreference) {
        context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = quality.name }
    }

    suspend fun setDownloadNotifications(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DOWNLOAD_NOTIFICATIONS] = enabled }
    }

    suspend fun setResumeVideoPosition(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESUME_VIDEO_POSITION] = enabled }
    }

    suspend fun setPauseOnHeadsetDisconnect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PAUSE_ON_HEADSET_DISCONNECT] = enabled }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_PLAYBACK_SPEED] = speed }
    }

    suspend fun setShieldsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHIELDS_ENABLED] = enabled }
    }

    suspend fun setBlockTrackers(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BLOCK_TRACKERS] = enabled }
    }

    suspend fun setJavascriptEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.JAVASCRIPT_ENABLED] = enabled }
    }

    suspend fun setSafeBrowsingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAFE_BROWSING_ENABLED] = enabled }
    }

    suspend fun setBrowserHomeUrl(url: String) {
        context.dataStore.edit { it[Keys.BROWSER_HOME_URL] = url }
    }

    suspend fun incrementBlockedRequests(by: Long = 1L) {
        context.dataStore.edit {
            val current = it[Keys.TOTAL_BLOCKED_REQUESTS] ?: 0L
            it[Keys.TOTAL_BLOCKED_REQUESTS] = current + by
        }
    }

    suspend fun resetBlockedRequests() {
        context.dataStore.edit { it[Keys.TOTAL_BLOCKED_REQUESTS] = 0L }
    }
}
