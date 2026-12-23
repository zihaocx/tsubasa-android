package com.tsubasa.android

import android.app.Application
import com.tsubasa.android.data.ProfileStore
import com.tsubasa.android.data.SplitTunnelStore

class TsubasaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.init(this)
        ProfileStore.init(this)
        SplitTunnelStore.init(this)
    }
}
