package com.blik.flipclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

object AlarmScheduler {
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_ALARM_VIBRATE = "extra_alarm_vibrate"
    const val EXTRA_ALARM_SOUND = "extra_alarm_sound"

    fun computeNextTriggerMillis(alarm: AlarmItem, now: ZonedDateTime = ZonedDateTime.now()): Long {
        var candidate = now
            .withHour(alarm.hour)
            .withMinute(alarm.minute)
            .withSecond(0)
            .withNano(0)

        if (alarm.repeatDays.isEmpty()) {
            if (!candidate.isAfter(now)) {
                candidate = candidate.plusDays(1)
            }
            return candidate.toInstant().toEpochMilli()
        }

        for (offset in 0..7) {
            val test = candidate.plusDays(offset.toLong())
            val isoDay = test.dayOfWeek.value
            if (isoDay in alarm.repeatDays && test.isAfter(now)) {
                return test.toInstant().toEpochMilli()
            }
        }
        return candidate.plusDays(1).toInstant().toEpochMilli()
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return
        }
        val triggerMs = computeNextTriggerMillis(alarm)
        scheduleExactMillis(context, alarm.id, alarm.label, alarm.vibrate, alarm.soundUri, triggerMs)
    }

    fun scheduleSnooze(context: Context, alarmId: Int, label: String, vibrate: Boolean, soundUri: String?, minutes: Int = 5) {
        val triggerMs = System.currentTimeMillis() + minutes * 60_000L
        scheduleExactMillis(context, alarmId, "$label (повтор)", vibrate, soundUri, triggerMs)
    }

    private fun scheduleExactMillis(
        context: Context,
        alarmId: Int,
        label: String,
        vibrate: Boolean,
        soundUri: String?,
        triggerMs: Long
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, label)
            putExtra(EXTRA_ALARM_VIBRATE, vibrate)
            putExtra(EXTRA_ALARM_SOUND, soundUri)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            alarmId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMs, showIntent), pi)
        } catch (_: SecurityException) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } catch (_: Throwable) {
            }
        }
    }

    fun cancelAlarm(context: Context, alarmId: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun rescheduleAll(context: Context) {
        val alarms = ClockStorage.loadAlarms(context)
        alarms.forEach { alarm ->
            if (alarm.enabled) scheduleAlarm(context, alarm) else cancelAlarm(context, alarm.id)
        }
    }

    fun getNextAlarmText(context: Context): String? {
        val now = ZonedDateTime.now()
        val enabled = ClockStorage.loadAlarms(context).filter { it.enabled }
        if (enabled.isEmpty()) return null
        val soonest = enabled.minByOrNull { computeNextTriggerMillis(it, now) } ?: return null
        val triggerZdt = Instant.ofEpochMilli(computeNextTriggerMillis(soonest, now))
            .atZone(ZoneId.systemDefault())
        val dayNames = mapOf(1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Вс")
        val timeStr = String.format(Locale.US, "%02d:%02d", soonest.hour, soonest.minute)
        return if (triggerZdt.toLocalDate() == now.toLocalDate()) {
            timeStr
        } else {
            "${dayNames[triggerZdt.dayOfWeek.value] ?: ""} $timeStr"
        }
    }
}
