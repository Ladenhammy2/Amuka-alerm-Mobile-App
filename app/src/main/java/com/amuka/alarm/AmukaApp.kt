package com.amuka.alarm

import android.app.Application
import timber.log.Timber

class AmukaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
    }
}
