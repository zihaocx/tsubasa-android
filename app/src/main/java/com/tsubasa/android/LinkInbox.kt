package com.tsubasa.android

import kotlinx.coroutines.flow.MutableStateFlow

/** Deep links are delivered by the Activity and consumed by the Compose screen. */
object LinkInbox {
    val link = MutableStateFlow<String?>(null)

    fun receive(raw: String) {
        if (raw.isNotBlank()) link.value = raw
    }

    fun consume() {
        link.value = null
    }
}
