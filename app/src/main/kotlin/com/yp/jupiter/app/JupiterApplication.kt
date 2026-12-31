package com.yp.jupiter.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class JupiterApplication : Application() {
    @javax.inject.Inject lateinit var widgets: dagger.Lazy<JupiterWidgets>

    override fun onCreate() {
        super.onCreate()
        widgets.get().receive(null)
    }
}
