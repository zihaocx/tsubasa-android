package com.tsubasa.android

import android.app.Application
import com.tsubasa.android.data.AppSettings
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.data.SplitTunnelStore
import com.tsubasa.android.vpn.VpnStatus

class TsubasaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.init(this)
        AppSettings.init(this)
        VpnStatus.init(this)
        ProfileStore.init(this)
        SplitTunnelStore.init(this)
    }
}
