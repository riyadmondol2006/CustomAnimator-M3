package com.riyadmondol2006.customanimator.utils

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SetupStageTest {

    private fun stage(running: Boolean, authorized: Boolean, secureSettings: Boolean, installed: Boolean) =
        SetupHelper.stageOf(running, authorized, secureSettings, installed)

    @Test
    fun aRunningServerWithoutTheManagerAppCanStillBeAsked() {
        assertEquals(
            SetupStage.NOT_AUTHORIZED,
            stage(running = true, authorized = false, secureSettings = false, installed = false)
        )
    }

    @Test
    fun secureSettingsDoNotHideMissingAuthorisation() {
        assertEquals(
            SetupStage.NOT_AUTHORIZED,
            stage(running = true, authorized = false, secureSettings = true, installed = true)
        )
    }

    @Test
    fun secureSettingsAloneAreEnoughWhenShizukuIsNotRunning() {
        assertEquals(
            SetupStage.READY,
            stage(running = false, authorized = false, secureSettings = true, installed = false)
        )
    }

    @Test
    fun remainingStagesFollowTheSetupSteps() {
        assertEquals(SetupStage.NOT_INSTALLED, stage(running = false, authorized = false, secureSettings = false, installed = false))
        assertEquals(SetupStage.NOT_RUNNING, stage(running = false, authorized = false, secureSettings = false, installed = true))
        assertEquals(SetupStage.AUTHORIZED, stage(running = true, authorized = true, secureSettings = false, installed = true))
        assertEquals(SetupStage.READY, stage(running = true, authorized = true, secureSettings = true, installed = true))
    }

    @Test
    fun asksAgainWhenAndroidAllowsShizukuButTheServerDoesNot() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(ShizukuHelper.shouldAskAutomatically(context))

        ShizukuHelper.markShizukuRequested(context)
        assertFalse(ShizukuHelper.shouldAskAutomatically(context))

        shadowOf(context).grantPermissions("moe.shizuku.manager.permission.API_V23")
        assertTrue(ShizukuHelper.shouldAskAutomatically(context))
    }
}
