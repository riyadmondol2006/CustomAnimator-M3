package com.riyadmondol2006.customanimator.utils

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.riyadmondol2006.customanimator.data.Profile
import com.riyadmondol2006.customanimator.data.ProfileAnimation
import com.riyadmondol2006.customanimator.data.SharedItem
import com.riyadmondol2006.customanimator.data.ShortcutEntry
import com.riyadmondol2006.customanimator.data.ShortcutType
import com.riyadmondol2006.customanimator.notify.data.NotificationRule
import com.riyadmondol2006.customanimator.notify.data.RuleAction
import com.riyadmondol2006.customanimator.notify.data.RulesManager
import com.riyadmondol2006.customanimator.screenshot.ScreenshotPrefs
import com.riyadmondol2006.customanimator.ui.theme.ThemeMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrefsManagersTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun backupEntry(type: String, value: Any): JSONObject =
        JSONObject().put("type", type).put("value", value)

    private fun addToggleTile(label: String) = ToggleTileManager(context).addTile(
        presetKey = "custom",
        label = label,
        onCommand = "settings put global example 1",
        offCommand = "settings put global example 0",
        readCommand = "settings get global example",
        onValue = "1",
        iconKey = "tune",
        collapsePanel = true,
        showToast = false
    )!!

    @Test
    fun infoNoticeStartsVisibleAndStaysDismissed() {
        assertFalse(InfoNoticeManager.isDismissed(context, "game_mode_info"))
        InfoNoticeManager.dismiss(context, "game_mode_info")
        assertTrue(InfoNoticeManager.isDismissed(context, "game_mode_info"))
        assertFalse(InfoNoticeManager.isDismissed(context, "hwui_restart"))
    }

    @Test
    fun selectedAppsRoundTripAndToggle() {
        val manager = GameModeManager(context)
        manager.setSelectedPackages(setOf("com.example.game", "com.example.other"))
        assertEquals(setOf("com.example.game", "com.example.other"), manager.getSelectedPackages())

        assertTrue(manager.getSelectedPackages().contains("com.example.game"))
        val afterRemove = manager.togglePackage("com.example.game")
        assertFalse(afterRemove.contains("com.example.game"))
        val afterAdd = manager.togglePackage("com.example.game")
        assertTrue(afterAdd.contains("com.example.game"))
    }

    @Test
    fun gameModeExclusionsAreStoredApartFromGames() {
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))
        val exclusions = GameModeExclusionManager(context)
        exclusions.setSelectedPackages(setOf("com.example.messenger"))

        assertEquals(setOf("com.example.messenger"), exclusions.getSelectedPackages())
        assertEquals(setOf("com.example.game"), GameModeManager(context).getSelectedPackages())
        assertFalse(
            GameModeTargets.resolve(context, setOf("com.example.game"), exclusions.getSelectedPackages())
                .contains("com.example.messenger")
        )
    }

    @Test
    fun selectedAppsNeverKeepOwnPackage() {
        val manager = GameModeManager(context)
        manager.setSelectedPackages(setOf(context.packageName, "com.example.app"))
        assertFalse(manager.getSelectedPackages().contains(context.packageName))
        assertTrue(manager.getSelectedPackages().contains("com.example.app"))
    }

    @Test
    fun selectedAppsSurviveCorruptStorage() {
        context.getSharedPreferences("game_mode_apps", Context.MODE_PRIVATE)
            .edit().putString("selected_packages", "not-json").apply()
        assertTrue(GameModeManager(context).getSelectedPackages().isEmpty())
    }

    @Test
    fun threadingConfigsPersistOnlyNonDefaults() {
        val manager = AppThreadingManager(context)
        manager.getConfigs().keys.forEach { manager.setConfig(it, AppThreadingConfig()) }

        manager.setConfig("com.example.game", AppThreadingConfig(ThreadAffinityMode.BIG, ThreadPriority.HIGH))
        manager.setConfig("com.example.plain", AppThreadingConfig())

        val configs = manager.getConfigs()
        assertEquals(1, configs.size)
        assertEquals(ThreadAffinityMode.BIG, configs["com.example.game"]?.affinity)
        assertEquals(ThreadPriority.HIGH, configs["com.example.game"]?.priority)
        assertFalse(configs.containsKey("com.example.plain"))

        manager.setConfig("com.example.game", AppThreadingConfig())
        assertTrue(manager.getConfigs().isEmpty())
    }

    @Test
    fun threadingEnumsFallBackToDefaults() {
        assertEquals(ThreadAffinityMode.ALL, ThreadAffinityMode.fromValue(null))
        assertEquals(ThreadAffinityMode.ALL, ThreadAffinityMode.fromValue("nonsense"))
        assertEquals(ThreadAffinityMode.LITTLE, ThreadAffinityMode.fromValue("little"))
        assertEquals(ThreadPriority.NORMAL, ThreadPriority.fromValue("nonsense"))
        assertEquals(ThreadPriority.HIGH, ThreadPriority.fromValue("high"))
        assertTrue(ThreadPriority.HIGH.nice < ThreadPriority.NORMAL.nice)
        assertTrue(ThreadPriority.LOW.nice > ThreadPriority.NORMAL.nice)
    }

    @Test
    fun threadingSurvivesCorruptStorage() {
        context.getSharedPreferences("app_threading", Context.MODE_PRIVATE)
            .edit().putString("configs", "{{{").apply()
        assertTrue(AppThreadingManager(context).getConfigs().isEmpty())
    }

    @Test
    fun settingsManagerDefaultsAndRoundTrip() {
        assertEquals(ThemeMode.SYSTEM, SettingsManager.getThemeMode(context))
        SettingsManager.setThemeMode(context, ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, SettingsManager.getThemeMode(context))

        assertEquals("slider", SettingsManager.getInputMode(context))
        SettingsManager.setInputMode(context, "text")
        assertEquals("text", SettingsManager.getInputMode(context))

        assertNull(SettingsManager.getLastScreen(context))
        SettingsManager.setLastScreen(context, "HWUI_TWEAKS")
        SettingsManager.setLastTab(context, "MORE")
        assertEquals("HWUI_TWEAKS", SettingsManager.getLastScreen(context))
        assertEquals("MORE", SettingsManager.getLastTab(context))
    }

    @Test
    fun animationPresetsRoundTrip() {
        val manager = PresetManager(context)
        assertTrue(manager.savePreset("Fast", 0.5f, 0.5f, 0.5f))
        val presets = manager.getAllPresets()
        assertEquals(1, presets.size)
        assertEquals("Fast", presets[0].name)
        assertEquals(0.5f, presets[0].windowAnimationScale, 0.001f)

        assertTrue(manager.deletePreset(presets[0].id))
        assertTrue(manager.getAllPresets().isEmpty())
    }

    @Test
    fun widthPresetsRoundTrip() {
        val manager = WidthPresetManager(context)
        assertTrue(manager.savePreset("Compact", 400))
        val presets = manager.getAllPresets()
        assertEquals(1, presets.size)
        assertEquals(400, presets[0].widthDp)
        assertTrue(manager.deletePreset(presets[0].id))
        assertTrue(manager.getAllPresets().isEmpty())
    }

    @Test
    fun backupExportsAndRestoresPreferences() {
        SettingsManager.setInputMode(context, "text")
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))

        val json = BackupManager.exportToJson(context)
        assertTrue(json.contains("custom_animator_prefs"))

        SettingsManager.setInputMode(context, "slider")
        assertTrue(BackupManager.importFromJson(context, json))
        assertEquals("text", SettingsManager.getInputMode(context))
    }

    @Test
    fun backupRestoresProfilesRulesTilesAndPerAppConfiguration() {
        val profile = Profile(
            id = "focus",
            name = "Focus",
            iconKey = "tune",
            animation = ProfileAnimation(0.5f, 0.25f, 0f),
            smallestWidthDp = 450
        )
        assertTrue(ProfileManager(context).saveProfile(profile))
        RulesManager(context).addRule(
            NotificationRule(
                id = "rule",
                packageNames = listOf("com.example.app"),
                appNames = listOf("Example"),
                actions = listOf(RuleAction.widget())
            )
        )
        val tile = addToggleTile("Example")
        PerAppWidthManager(context).setWidth("com.example.app", 450)
        PerAppRefreshRateManager(context).setRate("com.example.app", 90f)
        AppThreadingManager(context).setConfig(
            "com.example.app",
            AppThreadingConfig(ThreadAffinityMode.BIG, ThreadPriority.HIGH)
        )
        GameModeManager(context).setSelectedPackages(setOf("com.example.game"))
        GameModeExclusionManager(context).setSelectedPackages(setOf("com.example.chat"))

        val json = BackupManager.exportToJson(context)
        val rulesJson = context.getSharedPreferences("prime_notify_rules", Context.MODE_PRIVATE)
            .getString("notification_rules_list", null)
        listOf(
            "profiles",
            "prime_notify_rules",
            "toggle_tiles",
            "per_app_width",
            "per_app_refresh_rate",
            "app_threading",
            "game_mode_apps",
            "game_mode_exclusions"
        ).forEach { name ->
            assertTrue(context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit())
        }

        assertTrue(BackupManager.importFromJson(context, json))
        assertEquals(profile, ProfileManager(context).getProfile("focus"))
        assertEquals(rulesJson, context.getSharedPreferences("prime_notify_rules", Context.MODE_PRIVATE)
            .getString("notification_rules_list", null))
        assertEquals(tile, ToggleTileManager(context).getTiles().single())
        assertEquals(450, PerAppWidthManager(context).getOverrides()["com.example.app"])
        assertEquals(90f, PerAppRefreshRateManager(context).getOverrides()["com.example.app"]!!, 0.001f)
        assertEquals(ThreadAffinityMode.BIG, AppThreadingManager(context).getConfigs()["com.example.app"]?.affinity)
        assertEquals(setOf("com.example.game"), GameModeManager(context).getSelectedPackages())
        assertEquals(setOf("com.example.chat"), GameModeExclusionManager(context).getSelectedPackages())
    }

    @Test
    fun backupPreservesTransientDeviceState() {
        val screenshots = ScreenshotPrefs(context)
        screenshots.watcherEnabled = true
        screenshots.folderUri = "content://screenshots/tree/primary"
        val alerts = BatteryAlertPrefs(context)
        alerts.lowEnabled = true
        alerts.lowNotified = true
        RulesManager(context).hasProximitySensor()

        val root = JSONObject(BackupManager.exportToJson(context))
        val preferences = root.getJSONObject("preferences")
        assertFalse(preferences.getJSONObject("screenshot_actions_prefs").has("screenshot_folder"))
        assertFalse(preferences.getJSONObject("battery_alerts").has("low_notified"))
        assertFalse(preferences.getJSONObject("prime_notify_rules").has("has_proximity_sensor"))

        screenshots.watcherEnabled = false
        alerts.lowEnabled = false
        assertTrue(BackupManager.importFromJson(context, root.toString()))
        assertTrue(screenshots.watcherEnabled)
        assertEquals("content://screenshots/tree/primary", screenshots.folderUri)
        assertTrue(alerts.lowEnabled)
        assertTrue(alerts.lowNotified)
    }

    @Test
    fun backupLeavesOutRuntimeState() {
        BatteryTweaksManager.setAppliedPreset(context, BatteryTweaksManager.GROUP_SAVER, "extreme")
        LiveActivityManager.setEnabled(context, true)
        RevokedPermissionsStore(context).recordRevoked("com.example.app", listOf("android.permission.CAMERA"))
        FpsOverlayManager.setEnabled(context, true)
        FpsOverlayManager.setMetricEnabled(context, SystemMeterMetric.RAM, true)
        SettingsManager.markOnboardingCompleted(context)
        SettingsManager.setLastSeenChangelogVersion(context, 203)

        val preferences = JSONObject(BackupManager.exportToJson(context)).getJSONObject("preferences")
        assertFalse(preferences.has("battery_tweaks"))
        assertFalse(preferences.has("live_activity_prefs"))
        assertFalse(preferences.has("auto_permission_disabler_state"))
        assertFalse(preferences.getJSONObject("fps_overlay_prefs").has("enabled"))
        assertTrue(preferences.getJSONObject("fps_overlay_prefs").has("metric_ram"))
        assertFalse(preferences.getJSONObject("custom_animator_prefs").has("onboarding_completed"))
        assertFalse(preferences.getJSONObject("custom_animator_prefs").has("last_changelog_version"))
    }

    @Test
    fun oldBackupImportsWithoutTouchingRuntimeState() {
        BatteryTweaksManager.setAppliedPreset(context, BatteryTweaksManager.GROUP_SAVER, "light")
        LiveActivityManager.setEnabled(context, true)
        RevokedPermissionsStore(context).recordRevoked("com.example.app", listOf("android.permission.CAMERA"))
        FpsOverlayManager.setEnabled(context, true)
        SettingsManager.markOnboardingCompleted(context)
        SettingsManager.setLastSeenChangelogVersion(context, 204)

        val preferences = JSONObject()
            .put(
                "custom_animator_prefs",
                JSONObject()
                    .put("input_mode", backupEntry("string", "text"))
                    .put("onboarding_completed", backupEntry("boolean", false))
                    .put("last_changelog_version", backupEntry("int", 195))
            )
            .put("fps_overlay_prefs", JSONObject().put("enabled", backupEntry("boolean", false)))
            .put("battery_tweaks", JSONObject().put("saver_preset", backupEntry("string", "extreme")))
            .put("live_activity_prefs", JSONObject().put("enabled", backupEntry("boolean", false)))
            .put("auto_permission_disabler_state", JSONObject().put("revoked_map", backupEntry("string", "{}")))
        val json = JSONObject().put("format", 1).put("preferences", preferences).toString()

        assertTrue(BackupManager.importFromJson(context, json))
        assertEquals("text", SettingsManager.getInputMode(context))
        assertEquals("light", BatteryTweaksManager.getAppliedPreset(context, BatteryTweaksManager.GROUP_SAVER))
        assertTrue(LiveActivityManager.isEnabled(context))
        assertEquals(
            listOf("android.permission.CAMERA"),
            RevokedPermissionsStore(context).getRevoked("com.example.app")
        )
        assertTrue(FpsOverlayManager.isEnabled(context))
        assertTrue(SettingsManager.hasCompletedOnboarding(context))
        assertEquals(204, SettingsManager.getLastSeenChangelogVersion(context))
    }

    @Test
    fun backupKeepsLocalStateOfRestoredToggleTilesOnly() {
        val manager = ToggleTileManager(context)
        val kept = addToggleTile("Kept")
        manager.setStoredState(kept.id, true)

        val root = JSONObject(BackupManager.exportToJson(context))
        val tiles = root.getJSONObject("preferences").getJSONObject("toggle_tiles")
        assertTrue(tiles.keys().asSequence().none { it.startsWith("state_") })

        val replaced = addToggleTile("Replaced")
        manager.setStoredState(replaced.id, true)
        tiles.put("state_${kept.id}", backupEntry("boolean", false))
        tiles.put("state_unknown", backupEntry("boolean", true))

        assertTrue(BackupManager.importFromJson(context, root.toString()))
        assertEquals(listOf(kept), manager.getTiles())
        assertTrue(manager.getStoredState(kept.id))
        assertFalse(manager.getStoredState(replaced.id))
        assertFalse(manager.getStoredState("unknown"))
    }

    @Test
    fun malformedBackupDoesNotEraseCurrentSettings() {
        SettingsManager.setInputMode(context, "text")
        val root = JSONObject(BackupManager.exportToJson(context))
        root.getJSONObject("preferences")
            .getJSONObject("custom_animator_prefs")
            .getJSONObject("input_mode")
            .put("type", "unknown")

        assertFalse(BackupManager.importFromJson(context, root.toString()))
        assertEquals("text", SettingsManager.getInputMode(context))
    }

    @Test
    fun backupRejectsGarbage() {
        assertFalse(BackupManager.importFromJson(context, "definitely not json"))
        assertFalse(BackupManager.importFromJson(context, JSONObject().put("preferences", JSONObject()).toString()))
    }

    @Test
    fun shortcutsRoundTripUpdateAndDelete() {
        val icon = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val entry = ShortcutEntry(
            id = "photo",
            type = ShortcutType.FILE,
            label = "Holiday",
            uri = "content://media/1",
            mimeType = "image/jpeg"
        )

        ShortcutStore.save(context, entry, icon)
        assertEquals(listOf(entry), ShortcutStore.getAll(context))
        assertEquals(8, ShortcutStore.loadIcon(context, "photo")?.width)

        val reassigned = entry.copy(packageName = "com.example.gallery", activityName = "com.example.gallery.View")
        ShortcutStore.update(context, reassigned)
        assertEquals(reassigned, ShortcutStore.get(context, "photo"))

        ShortcutStore.delete(context, "photo")
        assertTrue(ShortcutStore.getAll(context).isEmpty())
        assertNull(ShortcutStore.loadIcon(context, "photo"))
    }

    @Test
    fun shortcutDefaultHandlerIsRememberedPerFileType() {
        val gallery = ComponentName("com.example.gallery", "com.example.gallery.View")
        assertNull(ShortcutStore.getDefaultHandler(context, "image/jpeg"))

        ShortcutStore.setDefaultHandler(context, "image/jpeg", gallery)
        assertEquals(gallery, ShortcutStore.getDefaultHandler(context, "image/jpeg"))
        assertNull(ShortcutStore.getDefaultHandler(context, "application/pdf"))

        ShortcutStore.setDefaultHandler(context, "image/jpeg", null)
        assertNull(ShortcutStore.getDefaultHandler(context, "image/jpeg"))
    }

    @Test
    fun shortcutLinksGetASchemeOnlyWhenMissing() {
        assertEquals("https://example.com", ShortcutMaker.normalizeLink(" example.com "))
        assertEquals("myapp://open", ShortcutMaker.normalizeLink("myapp://open"))
    }

    @Test
    fun saveToDeviceAsksUntilAFolderIsChosen() {
        val folder = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FSaved")
        assertNull(SaveToDeviceManager.getDefaultFolder(context))

        SaveToDeviceManager.setDefaultFolder(context, folder)
        assertEquals(folder, SaveToDeviceManager.getDefaultFolder(context))
        assertEquals("Documents/Saved", SaveToDeviceManager.folderLabel(folder))

        SaveToDeviceManager.setDefaultFolder(context, null)
        assertNull(SaveToDeviceManager.getDefaultFolder(context))
    }

    @Test
    fun saveToDeviceReadsSharedTextAndIgnoresFileUris() {
        val text = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, "hello")
        assertEquals(listOf(SharedItem(text = "hello")), SaveToDeviceManager.sharedItems(text))

        val file = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/data/secret"))
        assertTrue(SaveToDeviceManager.sharedItems(file).isEmpty())
    }

    @Test
    fun shortcutFoldersPointAtTheDocumentBehindThePickedTree() {
        val tree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADownload")
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ADownload",
            ShortcutMaker.folderUri(tree).toString()
        )
    }
}
