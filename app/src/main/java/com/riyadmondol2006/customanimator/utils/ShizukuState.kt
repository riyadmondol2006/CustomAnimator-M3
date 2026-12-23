package com.riyadmondol2006.customanimator.utils

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.riyadmondol2006.customanimator.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

val LocalShizukuAvailable = compositionLocalOf { false }
val LocalShizukuPermission = compositionLocalOf { false }
val LocalWriteSecureSettings = compositionLocalOf { false }

object ShizukuState {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private const val NO_ANSWER_MS = 4_000L

    var isAvailable by mutableStateOf(false)
        private set
    var hasPermission by mutableStateOf(false)
        private set
    var hasWriteSecureSettings by mutableStateOf(false)
        private set

    private var appContext: Context? = null
    private var listenersRegistered = false
    private var grantInFlight = false
    private var isResumed = false
    private var awaitingAnswer = false

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { onBinderAlive() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { refresh() }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, result ->
            if (awaitingAnswer && result != PackageManager.PERMISSION_GRANTED) showNoAccessHint()
            awaitingAnswer = false
            refresh()
        }
    private val noAnswerCheck = Runnable {
        if (awaitingAnswer && isResumed) {
            if (!ShizukuHelper.hasShizukuPermission()) showNoAccessHint()
            awaitingAnswer = false
        }
    }

    fun start(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            listenersRegistered = true
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refresh()
    }

    fun refresh() {
        val context = appContext ?: return
        val available = ShizukuHelper.isShizukuAvailable()
        val permission = ShizukuHelper.hasShizukuPermission()
        val secureSettings = ShizukuHelper.hasWriteSecureSettingsPermission(context)
        onMain {
            isAvailable = available
            hasPermission = permission
            hasWriteSecureSettings = secureSettings
        }
        if (permission && !secureSettings) grantSecureSettings(context)
    }

    fun onResume() {
        isResumed = true
        if (awaitingAnswer) scheduleNoAnswerCheck()
        refresh()
    }

    fun onPause() {
        isResumed = false
    }

    fun requestPermission(context: Context) {
        if (ShizukuHelper.isPermissionDeniedForever()) {
            if (!SetupHelper.openShizukuApp(context)) showNoAccessHint()
            return
        }
        ShizukuHelper.markShizukuRequested(context)
        if (!ShizukuHelper.requestShizukuPermission()) {
            showNoAccessHint()
            return
        }
        awaitingAnswer = true
        scheduleNoAnswerCheck()
    }

    private fun scheduleNoAnswerCheck() {
        mainHandler.removeCallbacks(noAnswerCheck)
        mainHandler.postDelayed(noAnswerCheck, NO_ANSWER_MS)
    }

    private fun showNoAccessHint() {
        val context = appContext ?: return
        Toast.makeText(context, R.string.shizuku_no_access_hint, Toast.LENGTH_LONG).show()
    }

    private fun onBinderAlive() {
        val context = appContext ?: return
        refresh()
        if (!ShizukuHelper.hasShizukuPermission() && ShizukuHelper.shouldAskAutomatically(context)) {
            ShizukuHelper.requestShizukuPermission()
            ShizukuHelper.markShizukuRequested(context)
        }
        scope.launch { AppShortcutManager.warmUp(context) }
    }

    private fun grantSecureSettings(context: Context) {
        if (grantInFlight) return
        grantInFlight = true
        scope.launch {
            ShizukuHelper.grantWriteSecureSettingsPermission(context)
            val granted = ShizukuHelper.hasWriteSecureSettingsPermission(context)
            onMain { hasWriteSecureSettings = granted }
            grantInFlight = false
        }
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }
}

@Composable
fun ProvideShizukuState(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        ShizukuState.start(context)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> ShizukuState.onResume()
                Lifecycle.Event.ON_PAUSE -> ShizukuState.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    CompositionLocalProvider(
        LocalShizukuAvailable provides ShizukuState.isAvailable,
        LocalShizukuPermission provides ShizukuState.hasPermission,
        LocalWriteSecureSettings provides ShizukuState.hasWriteSecureSettings,
        content = content
    )
}
