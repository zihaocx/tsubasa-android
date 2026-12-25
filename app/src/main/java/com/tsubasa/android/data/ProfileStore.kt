package com.tsubasa.android.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray

/** Process-wide profile storage. Initialized once from [com.tsubasa.android.TsubasaApp]. */
object ProfileStore {
    private const val PREFS = "tsubasa_profiles"
    private const val KEY_PROFILES = "profiles"
    private const val KEY_SELECTED = "selected"

    private lateinit var prefs: SharedPreferences
    val profiles = MutableStateFlow<List<TunnelProfile>>(emptyList())
    val selectedId = MutableStateFlow<String?>(null)

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val list = ArrayList<TunnelProfile>()
        val raw = prefs.getString(KEY_PROFILES, null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    runCatching { TunnelProfile.fromJson(array.getJSONObject(i)) }
                        .onSuccess { list.add(it) }
                }
            } catch (_: Exception) {
                // Corrupt store is ignored; the user can re-import the link.
            }
        }
        profiles.value = list
        val saved = prefs.getString(KEY_SELECTED, null)
        selectedId.value = saved?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    @Synchronized
    fun upsert(profile: TunnelProfile): TunnelProfile {
        val current = profiles.value
        val duplicate = current.firstOrNull { it.name == profile.name && it.servers == profile.servers }
        val final = if (duplicate != null) profile.copy(id = duplicate.id) else profile
        val next = current.filterNot { it.id == final.id } + final
        profiles.value = next
        selectedId.value = final.id
        persist()
        return final
    }

    @Synchronized
    fun update(profile: TunnelProfile): Boolean {
        val current = profiles.value
        if (current.none { it.id == profile.id }) return false
        profiles.value = current.map { if (it.id == profile.id) profile else it }
        persist()
        return true
    }

    @Synchronized
    fun rename(id: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.length > 80) return false
        val current = profiles.value
        val index = current.indexOfFirst { it.id == id }
        if (index < 0) return false
        val next = current.toMutableList()
        next[index] = next[index].copy(name = clean)
        profiles.value = next
        persist()
        return true
    }

    @Synchronized
    fun delete(id: String) {
        val next = profiles.value.filterNot { it.id == id }
        profiles.value = next
        if (selectedId.value == id) selectedId.value = next.firstOrNull()?.id
        persist()
    }

    @Synchronized
    fun select(id: String) {
        if (profiles.value.none { it.id == id }) return
        selectedId.value = id
        prefs.edit().putString(KEY_SELECTED, id).apply()
    }

    fun find(id: String?): TunnelProfile? = profiles.value.firstOrNull { it.id == id }

    private fun persist() {
        val array = JSONArray()
        profiles.value.forEach { array.put(it.toJson()) }
        prefs.edit()
            .putString(KEY_PROFILES, array.toString())
            .putString(KEY_SELECTED, selectedId.value)
            .apply()
    }
}
