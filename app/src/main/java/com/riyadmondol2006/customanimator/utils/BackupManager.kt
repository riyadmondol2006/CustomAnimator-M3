package com.riyadmondol2006.customanimator.utils

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

    private const val FORMAT_VERSION = 1
    private const val TOGGLE_TILES = "toggle_tiles"

    private val PREFS_FILES = listOf(
        "custom_animator_prefs",
        "animator_presets",
        "width_presets",
        "terminal_presets",
        "profiles",
        TOGGLE_TILES,
        "auto_force_stop",
        "auto_permission_disabler",
        "close_apps_exclusions",
        "game_mode_apps",
        "game_mode_exclusions",
        "per_app_width",
        "per_app_refresh_rate",
        "app_threading",
        "fps_overlay_prefs",
        "compile_booster_prefs",
        "apk_installer_prefs",
        "otp_copier_prefs",
        "prime_notify_rules",
        "prime_notify_ignore",
        "prime_notify_log_prefs",
        "battery_alerts",
        "button_remapper_prefs",
        "sound_tile_prefs",
        "screenshot_actions_prefs",
        "system_colors_prefs"
    )

    private val EXCLUDED_KEYS = mapOf(
        "custom_animator_prefs" to setOf("last_changelog_version", "onboarding_completed"),
        "fps_overlay_prefs" to setOf("enabled"),
        "battery_alerts" to setOf("low_notified", "high_notified"),
        "button_remapper_prefs" to setOf("previous_assistant", "previous_recognizer"),
        "prime_notify_rules" to setOf("has_proximity_sensor"),
        "screenshot_actions_prefs" to setOf("screenshot_folder")
    )

    private fun isExcluded(prefsName: String, key: String): Boolean =
        key in EXCLUDED_KEYS[prefsName].orEmpty() ||
            (prefsName == TOGGLE_TILES && key.startsWith(ToggleTileManager.STATE_KEY_PREFIX))

    fun exportToJson(context: Context): String {
        val root = JSONObject()
        root.put("format", FORMAT_VERSION)
        root.put("app_version", BuildConfigVersion.name(context))
        root.put("created_at", System.currentTimeMillis())

        val prefsJson = JSONObject()
        PREFS_FILES.forEach { name ->
            val entries = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (isExcluded(name, key)) return@forEach
                val entry = when (value) {
                    is String -> JSONObject().put("type", "string").put("value", value)
                    is Boolean -> JSONObject().put("type", "boolean").put("value", value)
                    is Int -> JSONObject().put("type", "int").put("value", value)
                    is Long -> JSONObject().put("type", "long").put("value", value)
                    is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
                    is Set<*> -> JSONObject()
                        .put("type", "string_set")
                        .put("value", JSONArray().apply { value.forEach { put(it.toString()) } })
                    else -> null
                }
                if (entry != null) entries.put(key, entry)
            }
            prefsJson.put(name, entries)
        }
        root.put("preferences", prefsJson)
        return root.toString(2)
    }

    fun writeBackup(context: Context, uri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(exportToJson(context).toByteArray())
                out.flush()
            } ?: return false
            true
        } catch (e: Exception) {
            false
        }
    }

    fun restoreBackup(context: Context, uri: Uri): Boolean {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return false
            importFromJson(context, text)
        } catch (e: Exception) {
            false
        }
    }

    fun importFromJson(context: Context, json: String): Boolean {
        return try {
            val root = JSONObject(json)
            if (root.optInt("format", 0) !in 1..FORMAT_VERSION) return false
            val prefsJson = root.optJSONObject("preferences") ?: return false
            val restored = mutableMapOf<String, Map<String, Any>>()

            prefsJson.keys().forEach { prefsName ->
                if (prefsName !in PREFS_FILES) return@forEach
                val entries = prefsJson.optJSONObject(prefsName) ?: return false
                restored[prefsName] = readEntries(prefsName, entries) ?: return false
            }

            restored.forEach { (prefsName, entries) ->
                val preferences = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                val editor = preferences.edit()
                preferences.all.keys.forEach { key ->
                    if (!isExcluded(prefsName, key)) editor.remove(key)
                }
                entries.forEach { (key, value) ->
                    when (value) {
                        is String -> editor.putString(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Set<*> -> editor.putStringSet(key, value.filterIsInstanceTo(mutableSetOf<String>()))
                    }
                }
                if (!editor.commit()) return false
            }
            if (TOGGLE_TILES in restored) ToggleTileManager(context).dropOrphanStates()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun readEntries(prefsName: String, entries: JSONObject): Map<String, Any>? {
        val values = mutableMapOf<String, Any>()
        entries.keys().forEach { key ->
            if (isExcluded(prefsName, key)) return@forEach
            val entry = entries.optJSONObject(key) ?: return null
            val raw = if (entry.has("value")) entry.opt("value") else return null
            val value = when (entry.optString("type")) {
                "string" -> raw as? String
                "boolean" -> raw as? Boolean
                "int" -> wholeNumber(raw)?.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()
                "long" -> wholeNumber(raw)
                "float" -> (raw as? Number)?.toFloat()?.takeIf { it.isFinite() }
                "string_set" -> {
                    val array = raw as? JSONArray ?: return null
                    val strings = mutableSetOf<String>()
                    for (index in 0 until array.length()) {
                        strings.add(array.opt(index) as? String ?: return null)
                    }
                    strings
                }
                else -> null
            } ?: return null
            values[key] = value
        }
        return values
    }

    private fun wholeNumber(value: Any?): Long? {
        val number = value as? Number ?: return null
        val double = number.toDouble()
        if (!double.isFinite() || double % 1.0 != 0.0) return null
        val long = number.toLong()
        return long.takeIf { double == it.toDouble() }
    }

    fun suggestedFileName(): String {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
            .format(java.util.Date())
        return "customanimator-backup-$stamp.json"
    }

    private object BuildConfigVersion {
        fun name(context: Context): String {
            return try {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
            } catch (e: Exception) {
                ""
            }
        }
    }
}
