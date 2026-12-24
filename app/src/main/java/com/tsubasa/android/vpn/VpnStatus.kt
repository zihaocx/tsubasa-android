package com.tsubasa.android.vpn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

sealed interface VpnState {
    data object Disconnected : VpnState
    data class Connecting(val profileId: String) : VpnState
    data class Connected(val profileId: String) : VpnState
    data class Error(val message: String) : VpnState
}

/** Connection state shared by the VpnService, notification and Compose UI. */
object VpnStatus {
    val state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val logs = MutableStateFlow<List<String>>(emptyList())

    fun setConnecting(profileId: String) {
        state.value = VpnState.Connecting(profileId)
    }

    fun setConnected(profileId: String) {
        state.value = VpnState.Connected(profileId)
    }

    fun setDisconnected() {
        state.value = VpnState.Disconnected
    }

    fun clearLogs() {
        logs.value = emptyList()
    }

    fun setError(message: String) {
        state.value = VpnState.Error(message)
        addLog("错误：$message")
    }

    fun addLog(line: String) {
        val clean = line.trim().take(320)
        if (clean.isEmpty()) return
        logs.update { old ->
            (old + clean).takeLast(60)
        }
    }
}
