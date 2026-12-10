package com.apkbuilder.app

import android.app.Application

/**
 * V1.6: application class whose only job is to install the [CrashLog]
 * uncaught-exception handler before any activity starts, so a fatal
 * crash in ANY screen is recorded to disk and can be shown (and
 * screenshotted) on the next launch. Registered in the manifest as
 * `android:name=".BuilderApp"`.
 */
class BuilderApp : Application() {

    companion object {
        /** The running application instance, set in [onCreate]. */
        var instance: BuilderApp? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashLog.install()
    }
}
