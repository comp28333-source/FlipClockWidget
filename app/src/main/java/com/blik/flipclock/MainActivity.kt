package com.blik.flipclock

import android.Manifest
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity

class MainActivity : FragmentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersive()

        setContent {
            var settings by remember { mutableStateOf(ClockStorage.loadSettings(this)) }
            var alarms by remember { mutableStateOf(ClockStorage.loadAlarms(this)) }
            var selectedTab by remember { mutableIntStateOf(0) }
            var fullScreenClock by remember { mutableStateOf(false) }

            val nextAlarmText = remember(alarms) { AlarmScheduler.getNextAlarmText(this) }

            DisposableEffect(fullScreenClock) {
                if (fullScreenClock) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }

            fun updateSettings(newSettings: ClockSettings) {
                settings = newSettings
                ClockStorage.saveSettings(this, newSettings)
                FlipClockWidgetProvider.updateAllWidgets(this)
            }

            fun updateAlarms(newList: List<AlarmItem>) {
                val sorted = newList.sortedWith(compareBy({ it.hour }, { it.minute }))
                alarms = sorted
                ClockStorage.saveAlarms(this, sorted)
                FlipClockWidgetProvider.updateAllWidgets(this)
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(settings.accentColor),
                    background = Color(settings.appBgColor),
                    surface = Color(0xFF1A1D24)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(settings.appBgColor))
                        .imePadding()
                ) {
                    if (fullScreenClock) {
                        FlipClockDisplay(
                            settings = settings,
                            nextAlarmText = nextAlarmText,
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            compact = false,
                            onClick = { fullScreenClock = false }
                        )
                    } else {
                        Scaffold(
                            containerColor = Color(settings.appBgColor),
                            bottomBar = {
                                NavigationBar(containerColor = Color(0xFF161920)) {
                                    NavigationBarItem(
                                        selected = selectedTab == 0,
                                        onClick = { selectedTab = 0 },
                                        icon = { Icon(Icons.Default.AccessTime, contentDescription = null) },
                                        label = { Text("Часы") }
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        icon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                        label = { Text("Оформление") }
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 2,
                                        onClick = { selectedTab = 2 },
                                        icon = { Icon(Icons.Default.Alarm, contentDescription = null) },
                                        label = { Text("Будильники") }
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (selectedTab == 0) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        FlipClockDisplay(
                                            settings = settings,
                                            nextAlarmText = nextAlarmText,
                                            modifier = Modifier.fillMaxSize().padding(16.dp),
                                            compact = false,
                                            onClick = { fullScreenClock = true }
                                        )
                                        IconButton(
                                            onClick = { fullScreenClock = true },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(12.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Fullscreen,
                                                contentDescription = "Полный экран",
                                                tint = Color(settings.dateColor)
                                            )
                                        }
                                    }
                                } else {
                                    FlipClockDisplay(
                                        settings = settings,
                                        nextAlarmText = nextAlarmText,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(175.dp)
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        compact = true
                                    )
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                                    if (selectedTab == 1) {
                                        CustomizeScreen(
                                            settings = settings,
                                            onUpdate = ::updateSettings,
                                            onPinWidget = ::requestPinWidget
                                        )
                                    } else {
                                        AlarmsScreen(
                                            alarms = alarms,
                                            accentColor = settings.accentColor,
                                            onSaveAlarm = { item ->
                                                val finalItem = if (item.id < 0) {
                                                    item.copy(id = ClockStorage.nextAlarmId(this@MainActivity))
                                                } else item
                                                val list = alarms.filterNot { it.id == finalItem.id } + finalItem
                                                AlarmScheduler.scheduleAlarm(this@MainActivity, finalItem)
                                                updateAlarms(list)
                                            },
                                            onToggleAlarm = { item, enabled ->
                                                val updated = item.copy(enabled = enabled)
                                                if (enabled) {
                                                    AlarmScheduler.scheduleAlarm(this@MainActivity, updated)
                                                } else {
                                                    AlarmScheduler.cancelAlarm(this@MainActivity, updated.id)
                                                }
                                                updateAlarms(alarms.map { if (it.id == updated.id) updated else it })
                                            },
                                            onDeleteAlarm = { item ->
                                                AlarmScheduler.cancelAlarm(this@MainActivity, item.id)
                                                updateAlarms(alarms.filterNot { it.id == item.id })
                                            },
                                            onRequestPermissions = ::ensureAlarmPermissions
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FlipClockWidgetProvider.updateAllWidgets(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    private fun applyImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun requestPinWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, FlipClockWidgetProvider::class.java)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(this, "Добавьте виджет Flip Clock через меню рабочего стола", Toast.LENGTH_LONG).show()
        }
    }

    private fun ensureAlarmPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                runCatching {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                }
            }
        }
    }
}
