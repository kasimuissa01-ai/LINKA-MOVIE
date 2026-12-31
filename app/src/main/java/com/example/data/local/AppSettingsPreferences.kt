package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User settings shown in Profile, persisted on this device only. */
data class AppSettings(
    val wifiOnlyDownloads: Boolean = true,
    val autoplayNext: Boolean = true,
    val notifications: Boolean = true
)

/**
 * Persists Profile settings in private SharedPreferences (same pattern as
 * [GenrePreferenceManager]) so toggles survive process death and are read
 * back on launch. No network, no new tables.
 *
 * Note: this stores the user's choices. Enforcement points (download worker,
 * player autoplay, notification posting) live outside this bundle and must
 * read from here to act on them.
 */
class AppSettingsPreferences private constructor(context: Context) {

    companion object {
        private const val PREFS_NAME = "movieroom_app_settings"
        private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
        private const val KEY_AUTOPLAY_NEXT = "autoplay_next"
        private const val KEY_NOTIFICATIONS = "notifications"

        @Volatile
        private var instance: AppSettingsPreferences? = null

        fun getInstance(context: Context): AppSettingsPreferences {
            return instance ?: synchronized(this) {
                instance ?: AppSettingsPreferences(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true),
        autoplayNext = prefs.getBoolean(KEY_AUTOPLAY_NEXT, true),
        notifications = prefs.getBoolean(KEY_NOTIFICATIONS, true)
    )

    fun setWifiOnlyDownloads(enabled: Boolean) {
        // commit() (not apply) so a toggle survives an immediate app kill.
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, enabled).commit()
        _settings.value = _settings.value.copy(wifiOnlyDownloads = enabled)
    }

    fun setAutoplayNext(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTOPLAY_NEXT, enabled).commit()
        _settings.value = _settings.value.copy(autoplayNext = enabled)
    }

    fun setNotifications(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS, enabled).commit()
        _settings.value = _settings.value.copy(notifications = enabled)
    }
}
