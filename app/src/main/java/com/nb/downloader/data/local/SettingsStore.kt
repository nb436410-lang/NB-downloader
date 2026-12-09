package com.nb.downloader.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nb_downloader_settings"
)

data class AppSettings(
    val preferredQuality: String = "Auto",
    val wifiOnlyDownloads: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val autoResumePlayback: Boolean = true,
    val downloadNotificationsEnabled: Boolean = true
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val AUTO_RESUME = booleanPreferencesKey("auto_resume_playback")
        val NOTIFICATIONS = booleanPreferencesKey("download_notifications_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            preferredQuality = prefs[Keys.PREFERRED_QUALITY] ?: "Auto",
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: false,
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 3),
            autoResumePlayback = prefs[Keys.AUTO_RESUME] ?: true,
            downloadNotificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true
        )
    }

    suspend fun setPreferredQuality(quality: String) {
        context.settingsDataStore.edit { it[Keys.PREFERRED_QUALITY] = quality }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 3) }
    }

    suspend fun setAutoResumePlayback(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_RESUME] = enabled }
    }

    suspend fun setDownloadNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }
}
