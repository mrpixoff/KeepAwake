package io.github.mrpixoff.keepawake

import android.app.Application
import com.google.android.material.color.DynamicColors

class KeepAwakeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Material You on Android 12+: activities get the wallpaper-based color
        // roles. Older releases keep the calm built-in palette from themes.xml.
        DynamicColors.applyToActivitiesIfAvailable(this)
        AppContainer.init(applicationContext)
        AppContainer.controller().restoreOnProcessStart()
    }
}
