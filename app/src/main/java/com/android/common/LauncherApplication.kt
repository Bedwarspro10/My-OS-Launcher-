package com.android.common

import android.app.Application

/**
 * Port of `com.android.common.LauncherApplication`.
 * ColorOS/HeyTap telemetry, RUS cloud config, and private system hooks are skipped.
 */
class LauncherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: LauncherApplication
            private set
    }
}
