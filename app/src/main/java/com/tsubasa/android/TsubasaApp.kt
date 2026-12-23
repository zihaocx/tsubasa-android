package com.tsubasa.android

import android.app.Application
import com.tsubasa.android.data.ProfileStore

class TsubasaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ProfileStore.init(this)
    }
}
