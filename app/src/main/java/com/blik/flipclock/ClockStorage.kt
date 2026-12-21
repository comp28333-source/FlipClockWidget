package com.blik.flipclock

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ClockStorage {
    private const val PREFS = "flip_clock_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_ALARMS = "alarms_json"
    private const val KEY_NEXT_ALARM_ID = "next_alarm_id"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadSettings(context: Context): ClockSettings {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return ClockSettings()
        return runCatching { json.decodeFromString<ClockSettings>(raw) }.getOrDefault(ClockSettings())
    }

    fun saveSettings(context: Context, settings: ClockSettings) {
        prefs(context).edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }

    fun loadAlarms(context: Context): List<AlarmItem> {
        val raw = prefs(context).getString(KEY_ALARMS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AlarmItem>>(raw) }
            .getOrDefault(emptyList())
            .sortedWith(compareBy({ it.hour }, { it.minute }))
    }

    fun saveAlarms(context: Context, alarms: List<AlarmItem>) {
        prefs(context).edit().putString(KEY_ALARMS, json.encodeToString(alarms)).apply()
    }

    fun nextAlarmId(context: Context): Int {
        val p = prefs(context)
        val id = p.getInt(KEY_NEXT_ALARM_ID, 100)
        p.edit().putInt(KEY_NEXT_ALARM_ID, id + 1).apply()
        return id
    }
}
