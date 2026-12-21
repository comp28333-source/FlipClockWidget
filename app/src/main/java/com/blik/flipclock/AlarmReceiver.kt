package com.blik.flipclock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.blik.flipclock.ACTION_TRIGGER_ALARM"
        const val ACTION_DISMISS = "com.blik.flipclock.ACTION_DISMISS"
        private const val CHANNEL_ID = "flip_clock_alarms"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                AlarmScheduler.rescheduleAll(context)
            }
            ACTION_DISMISS -> {
                val id = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(id)
            }
            ACTION_TRIGGER_ALARM -> {
                val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, 100)
                val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: "Будильник"
                val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_ALARM_VIBRATE, true)
                val soundUri = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_SOUND)

                handleAlarmTrigger(context, alarmId, label, vibrate, soundUri)
            }
        }
    }

    private fun handleAlarmTrigger(
        context: Context,
        alarmId: Int,
        label: String,
        vibrate: Boolean,
        soundUri: String?
    ) {
        val alarms = ClockStorage.loadAlarms(context).toMutableList()
        val idx = alarms.indexOfFirst { it.id == alarmId }
        if (idx >= 0) {
            val item = alarms[idx]
            if (item.repeatDays.isEmpty()) {
                alarms[idx] = item.copy(enabled = false)
                ClockStorage.saveAlarms(context, alarms)
            } else {
                AlarmScheduler.scheduleAlarm(context, item)
            }
        }

        val activityIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_ALARM_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_ALARM_SOUND, soundUri)
        }

        val fullScreenPi = PendingIntent.getActivity(
            context,
            alarmId,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Будильники Flip Clock",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Уведомления сработавших будильников"
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Flip Clock — Будильник")
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .build()

        nm.notify(alarmId, notif)
        runCatching { context.startActivity(activityIntent) }
    }
}
