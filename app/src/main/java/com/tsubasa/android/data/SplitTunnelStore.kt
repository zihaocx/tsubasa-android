package com.tsubasa.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

enum class SplitTunnelMode(val stored: String) {
    ALL("all"),
    ONLY_SELECTED("only"),
    EXCLUDE_SELECTED("exclude"),
}

data class SplitTunnelConfig(
    val mode: SplitTunnelMode = SplitTunnelMode.ALL,
    val packages: Set<String> = emptySet(),
)

/** Global per-app VPN routing preference, persisted in app-private preferences. */
object SplitTunnelStore {
    private const val PREFS = "tsubasa_split_tunnel"
    private const val KEY_MODE = "mode"
    private const val KEY_PACKAGES = "packages"

    private lateinit var prefs: SharedPreferences
    val config = MutableStateFlow(SplitTunnelConfig())

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val mode = SplitTunnelMode.entries.firstOrNull {
            it.stored == prefs.getString(KEY_MODE, null)
        } ?: SplitTunnelMode.ALL
        val packages = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty().toSet()
        config.value = SplitTunnelConfig(mode, packages)
    }

    @Synchronized
    fun update(mode: SplitTunnelMode, packages: Set<String>) {
        val clean = packages.filter { it.isNotBlank() }.toSet()
        config.value = SplitTunnelConfig(mode, clean)
        if (::prefs.isInitialized) {
            prefs.edit()
                .putString(KEY_MODE, mode.stored)
                .putStringSet(KEY_PACKAGES, clean)
                .apply()
        }
    }
}
