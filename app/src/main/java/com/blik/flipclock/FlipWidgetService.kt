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
import java.time.LocalTime
import java.util.Locale

class FlipWidgetService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var screenInteractive = true

    private var lastH = ""
    private var lastM = ""
    private var lastS = ""

    private var animOldH = ""
    private var animOldM = ""
    private var animOldS = ""
    private var animNewH = ""
    private var animNewM = ""
    private var animNewS = ""
    private var animStep = 0

    private val animFrameRunnable = object : Runnable {
        override fun run() {
            if (!screenInteractive) return
            animStep++
            val totalSteps = 10
            val progress = (animStep / totalSteps.toFloat()).coerceIn(0f, 1f)
            FlipClockWidgetProvider.renderLiveFrameAll(
                this@FlipWidgetService,
                animOldH, animNewH,
                animOldM, animNewM,
                animOldS, animNewS,
                progress
            )
            if (animStep < totalSteps) {
                handler.postDelayed(this, 30L)
            } else {
                lastH = animNewH
                lastM = animNewM
                lastS = animNewS
                scheduleNextTick()
            }
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!screenInteractive) return
            val mgr = AppWidgetManager.getInstance(this@FlipWidgetService)
            val ids = mgr.getAppWidgetIds(ComponentName(this@FlipWidgetService, FlipClockWidgetProvider::class.java))
            val settings = ClockStorage.loadSettings(this@FlipWidgetService)
            if (ids.isEmpty() || !settings.liveWidgetFlip) {
                stopSelf()
                return
            }

            val (hStr, mStr, sStr) = currentTimeStrings(settings)
            if (lastH.isEmpty()) {
                lastH = hStr
                lastM = mStr
                lastS = sStr
                FlipClockWidgetProvider.renderLiveFrameAll(
                    this@FlipWidgetService,
                    hStr, hStr, mStr, mStr, sStr, sStr, 1f
                )
                scheduleNextTick()
                return
            }

            val changed = hStr != lastH || mStr != lastM || (settings.showSeconds && sStr != lastS)
            if (changed) {
                animOldH = lastH
                animOldM = lastM
                animOldS = lastS
                animNewH = hStr
                animNewM = mStr
                animNewS = sStr
                animStep = 0
                handler.removeCallbacks(animFrameRunnable)
                handler.post(animFrameRunnable)
            } else {
                scheduleNextTick()
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    handler.removeCallbacks(tickRunnable)
                    handler.removeCallbacks(animFrameRunnable)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                    screenInteractive = true
                    handler.removeCallbacks(animFrameRunnable)
                    val settings = ClockStorage.loadSettings(this@FlipWidgetService)
                    val (h, m, s) = currentTimeStrings(settings)
                    lastH = h; lastM = m; lastS = s
                    FlipClockWidgetProvider.renderLiveFrameAll(
                        this@FlipWidgetService, h, h, m, m, s, s, 1f
                    )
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
        val settings = ClockStorage.loadSettings(this)
        if (!settings.liveWidgetFlip) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (screenInteractive) {
            val (h, m, s) = currentTimeStrings(settings)
            lastH = h; lastM = m; lastS = s
            FlipClockWidgetProvider.renderLiveFrameAll(this, h, h, m, m, s, s, 1f)
            scheduleNextTick()
        }
        return START_STICKY
    }

    private fun scheduleNextTick() {
        handler.removeCallbacks(tickRunnable)
        val settings = ClockStorage.loadSettings(this)
        val nowMs = System.currentTimeMillis()
        val delayMs = if (settings.showSeconds) {
            (1000L - (nowMs % 1000L)).coerceIn(40L, 1000L)
        } else {
            (60_000L - (nowMs % 60_000L)).coerceIn(200L, 60_000L)
        }
        handler.postDelayed(tickRunnable, delayMs)
    }

    private fun currentTimeStrings(settings: ClockSettings): Triple<String, String, String> {
        val now = LocalTime.now()
        val hourVal = if (settings.use24Hour) now.hour else ((now.hour % 12).let { if (it == 0) 12 else it })
        return Triple(
            String.format(Locale.US, "%02d", hourVal),
            String.format(Locale.US, "%02d", now.minute),
            String.format(Locale.US, "%02d", now.second)
        )
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "3D-анимация виджета",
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
            .setContentText("3D-анимация виджета активна")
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
        handler.removeCallbacks(animFrameRunnable)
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
            val settings = ClockStorage.loadSettings(context)
            if (ids.isEmpty() || !settings.liveWidgetFlip) {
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
