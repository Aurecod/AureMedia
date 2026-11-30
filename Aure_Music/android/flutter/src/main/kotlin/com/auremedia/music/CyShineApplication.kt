package com.auremedia.music

import android.app.Application

class AureMediaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidCrashHandler.install(this)
    }
}
