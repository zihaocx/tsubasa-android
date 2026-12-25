package com.tsubasa.android.vpn

import android.content.Context
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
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
    val stats = MutableStateFlow<EngineStats?>(null)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private var logFile: File? = null

    @Synchronized
    fun init(context: Context) {
        if (logFile != null) return
        val file = File(context.filesDir, "connection.log")
        logFile = file
        if (file.exists()) {
            runCatching {
                val previous = file.readLines().takeLast(60)
                if (previous.isNotEmpty()) logs.value = previous
            }
        }
    }

    fun setConnecting(profileId: String) {
        stats.value = null
        state.value = VpnState.Connecting(profileId)
    }

    fun setConnected(profileId: String) {
        state.value = VpnState.Connected(profileId)
    }

    fun setDisconnected() {
        stats.value = null
        state.value = VpnState.Disconnected
    }

    fun updateStats(snapshot: EngineStats?) {
        stats.value = snapshot
    }

    @Synchronized
    fun clearLogs() {
        logs.value = emptyList()
        runCatching { logFile?.writeText("") }
    }

    fun setError(message: String) {
        stats.value = null
        state.value = VpnState.Error(message)
        addLog("错误：$message")
    }

    @Synchronized
    fun addLog(line: String) {
        val clean = line.replace('\n', ' ').replace('\r', ' ').trim().take(320)
        if (clean.isEmpty()) return
        val stamped = "${LocalTime.now().format(timeFormatter)} $clean"
        logs.update { old ->
            (old + stamped).takeLast(60)
        }
        val file = logFile ?: return
        runCatching {
            if (file.length() > 512L * 1024L) {
                val keep = file.readLines().takeLast(300)
                file.writeText(keep.joinToString("\n") + "\n")
            }
            file.appendText(stamped + "\n")
        }
    }
}
