package com.riyadmondol2006.customanimator.utils

import android.content.Context
import android.util.Log
import com.riyadmondol2006.customanimator.service.BatteryAlertService
import com.riyadmondol2006.customanimator.service.ForegroundAppWatcherService
import com.riyadmondol2006.customanimator.service.PowerButtonService
import com.riyadmondol2006.customanimator.service.ScreenshotWatcherService

object BackgroundState {

    private const val TAG = "BackgroundState"

    fun sync(context: Context) {
        val appContext = context.applicationContext
        attempt("foreground app watcher") { ForegroundAppWatcherService.sync(appContext) }
        attempt("screenshot watcher") { ScreenshotWatcherService.sync(appContext) }
        attempt("battery alert service") { BatteryAlertService.sync(appContext) }
        attempt("power button service") { PowerButtonService.sync(appContext) }
        attempt("terminal tiles") { TerminalTileSlots.sync(appContext, TerminalPresetManager(appContext)) }
        attempt("toggle tiles") { ToggleTileSlots.sync(appContext, ToggleTileManager(appContext)) }
        attempt("width tiles") { WidthTileSlots.sync(appContext, WidthPresetManager(appContext)) }
        attempt("animation tiles") { AnimationTileSlots.sync(appContext, PresetManager(appContext)) }
        attempt("profile tiles") { ProfileTileSlots.sync(appContext, ProfileManager(appContext)) }
        attempt("app shortcuts") { AppScreenShortcuts.publish(appContext) }
    }

    private inline fun attempt(name: String, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync $name", e)
        }
    }
}
