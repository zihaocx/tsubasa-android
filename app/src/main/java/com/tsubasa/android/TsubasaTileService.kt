package com.tsubasa.android

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.vpn.TsubasaVpnService
import com.tsubasa.android.vpn.VpnState
import com.tsubasa.android.vpn.VpnStatus

/** One-tap connect/disconnect from Android's Quick Settings. */
class TsubasaTileService : TileService() {
    override fun onStartListening() {
        updateTile()
    }

    override fun onClick() {
        val state = VpnStatus.state.value
        if (state is VpnState.Connected || state is VpnState.Connecting) {
            TsubasaVpnService.disconnect(this)
        } else {
            val profileId = ProfileStore.selectedId.value
                ?: ProfileStore.profiles.value.firstOrNull()?.id
            if (profileId == null) {
                openApp()
            } else if (runCatching { VpnService.prepare(this) }.getOrNull() != null) {
                // VPN consent is a UI flow; open the app instead of silently
                // failing from the tile.
                openApp()
            } else {
                TsubasaVpnService.connect(this, profileId)
            }
        }
        updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val state = VpnStatus.state.value
        val active = state is VpnState.Connected || state is VpnState.Connecting
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Tsubasa"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val name = when (state) {
                is VpnState.Connected -> ProfileStore.find(state.profileId)?.name
                is VpnState.Connecting -> ProfileStore.find(state.profileId)?.name
                else -> null
            }
            tile.subtitle = name ?: "未连接"
        }
        tile.updateTile()
    }
}
