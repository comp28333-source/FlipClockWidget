package com.blik.flipclock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class FlipWidgetService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var screenInteractive = true

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!screenInteractive) return
            val mgr = AppWidgetManager.getInstance(this@FlipWidgetService)
            val ids = mgr.getAppWidgetIds(ComponentName(this@FlipWidgetService, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) {
                stopSelf()
                return
            }
            val settings = ClockStorage.loadSettings(this@FlipWidgetService)
            FlipClockWidgetProvider.tickWidgets(this@FlipWidgetService, animated = true)

            val nowMs = System.currentTimeMillis()
            val delayMs = if (settings.showSeconds) {
                (1000L - (nowMs % 1000L)).coerceIn(50L, 1000L)
            } else {
                (60_000L - (nowMs % 60_000L)).coerceIn(200L, 60_000L)
            }
            handler.postDelayed(this, delayMs)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    handler.removeCallbacks(tickRunnable)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                    screenInteractive = true
                    FlipClockWidgetProvider.tickWidgets(this@FlipWidgetService, animated = false)
                    scheduleNextTick()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive = pm?.isInteractive != false

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (screenInteractive) {
            FlipClockWidgetProvider.tickWidgets(this, animated = false)
            scheduleNextTick()
        }
        return START_STICKY
    }

    private fun scheduleNextTick() {
        handler.removeCallbacks(tickRunnable)
        val settings = ClockStorage.loadSettings(this)
        val nowMs = System.currentTimeMillis()
        val delayMs = if (settings.showSeconds) {
            (1000L - (nowMs % 1000L)).coerceIn(50L, 1000L)
        } else {
            (60_000L - (nowMs % 60_000L)).coerceIn(200L, 60_000L)
        }
        handler.postDelayed(tickRunnable, delayMs)
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Анимация виджета часов",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(ch)

        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("Flip Clock")
            .setContentText("Живой перекид виджета активен")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "flip_clock_widget_live"
        private const val NOTIF_ID = 4201

        fun syncService(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) {
                context.stopService(Intent(context, FlipWidgetService::class.java))
                return
            }
            val intent = Intent(context, FlipWidgetService::class.java)
            runCatching {
                context.startForegroundService(intent)
            }
        }
    }
}
