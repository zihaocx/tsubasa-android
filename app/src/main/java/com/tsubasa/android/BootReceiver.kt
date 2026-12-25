package com.tsubasa.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import com.tsubasa.android.data.AppSettings
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.vpn.TsubasaVpnService

/** Optional boot-time connect; only runs when the user enabled it in Settings. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!AppSettings.autoConnectOnBoot.value) return
        val profileId = ProfileStore.selectedId.value
            ?: ProfileStore.profiles.value.firstOrNull()?.id
            ?: return
        // A boot receiver cannot show the VPN consent dialog. If consent is
        // missing, leave the app to ask for it on the next launch.
        if (runCatching { VpnService.prepare(context) }.getOrNull() != null) return
        TsubasaVpnService.connect(context, profileId)
    }
}
