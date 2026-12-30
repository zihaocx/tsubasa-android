package com.tsubasa.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

enum class ThemeMode(val stored: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light"),
}

/** Small app-wide preferences that are not tied to a VPN profile. */
object AppSettings {
    private const val PREFS = "tsubasa_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_BOOT_CONNECT = "auto_connect_on_boot"
    private const val KEY_POWER_SAVING = "power_saving"

    private lateinit var prefs: SharedPreferences
    val themeMode = MutableStateFlow(ThemeMode.LIGHT)
    val autoConnectOnBoot = MutableStateFlow(false)
    val powerSaving = MutableStateFlow(false)

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        themeMode.value = ThemeMode.entries.firstOrNull {
            it.stored == prefs.getString(KEY_THEME, null)
        } ?: ThemeMode.LIGHT
        autoConnectOnBoot.value = prefs.getBoolean(KEY_BOOT_CONNECT, false)
        powerSaving.value = prefs.getBoolean(KEY_POWER_SAVING, false)
    }

    @Synchronized
    fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_THEME, mode.stored).apply()
        }
    }

    @Synchronized
    fun setAutoConnectOnBoot(enabled: Boolean) {
        autoConnectOnBoot.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_BOOT_CONNECT, enabled).apply()
        }
    }

    @Synchronized
    fun setPowerSaving(enabled: Boolean) {
        powerSaving.value = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_POWER_SAVING, enabled).apply()
        }
    }
}
