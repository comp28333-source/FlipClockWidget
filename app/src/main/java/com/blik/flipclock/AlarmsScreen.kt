package com.blik.flipclock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val DayLabels = listOf(
    1 to "Пн", 2 to "Вт", 3 to "Ср", 4 to "Чт", 5 to "Пт", 6 to "Сб", 7 to "Вс"
)

@Composable
fun AlarmsScreen(
    alarms: List<AlarmItem>,
    accentColor: Long,
    onSaveAlarm: (AlarmItem) -> Unit,
    onToggleAlarm: (AlarmItem, Boolean) -> Unit,
    onDeleteAlarm: (AlarmItem) -> Unit,
    onRequestPermissions: () -> Unit
) {
    var editingAlarm by remember { mutableStateOf<AlarmItem?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (alarms.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Будильников пока нет.\nНажмите + чтобы добавить.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 15.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingAlarm = alarm }
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute),
                                    color = if (alarm.enabled) Color.White else Color(0xFF6B7280),
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val daysText = if (alarm.repeatDays.isEmpty()) {
                                    "Однократно"
                                } else if (alarm.repeatDays.size == 7) {
                                    "Каждый день"
                                } else {
                                    DayLabels.filter { it.first in alarm.repeatDays }.joinToString(" ") { it.second }
                                }
                                Text(
                                    text = "${alarm.label} • $daysText",
                                    color = Color(0xFF9CA3AF),
                                    fontSize = 13.sp
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onDeleteAlarm(alarm) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color(0xFF9CA3AF))
                                }
                                Switch(
                                    checked = alarm.enabled,
                                    onCheckedChange = { enabled ->
                                        if (enabled) onRequestPermissions()
                                        onToggleAlarm(alarm, enabled)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                onRequestPermissions()
                editingAlarm = AlarmItem(id = -1, hour = 7, minute = 30, enabled = true)
            },
            containerColor = Color(accentColor),
            contentColor = Color.Black,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "Добавить будильник")
        }
    }

    editingAlarm?.let { initial ->
        AlarmEditorDialog(
            initial = initial,
            accentColor = accentColor,
            onDismiss = { editingAlarm = null },
            onConfirm = { saved ->
                onSaveAlarm(saved)
                editingAlarm = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmEditorDialog(
    initial: AlarmItem,
    accentColor: Long,
    onDismiss: () -> Unit,
    onConfirm: (AlarmItem) -> Unit
) {
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = true
    )
    var label by remember { mutableStateOf(initial.label) }
    var repeatDays by remember { mutableStateOf(initial.repeatDays) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1D24),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text(if (initial.id < 0) "Новый будильник" else "Редактировать") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeInput(state = timeState)
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DayLabels.forEach { (dayInt, dayTitle) ->
                        val active = dayInt in repeatDays
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (active) Color(accentColor) else Color.White.copy(alpha = 0.08f))
                                .clickable {
                                    repeatDays = if (active) repeatDays - dayInt else repeatDays + dayInt
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = dayTitle,
                                color = if (active) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Вибрация", color = Color.White, fontSize = 14.sp)
                    Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(
                    initial.copy(
                        hour = timeState.hour,
                        minute = timeState.minute,
                        label = label.ifBlank { "Будильник" },
                        repeatDays = repeatDays,
                        vibrate = vibrate,
                        enabled = true
                    )
                )
            }) {
                Text("Сохранить", color = Color(accentColor), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = Color(0xFF9CA3AF))
            }
        }
    )
}
