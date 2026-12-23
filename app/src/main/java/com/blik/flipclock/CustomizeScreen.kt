package com.blik.flipclock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val PaletteColors = listOf(
    0xFF0E0E10L, 0xFF1E293BL, 0xFF18181BL, 0xFFF3F4F6L, 0xFFEDE6D6L,
    0xFFDADADCL, 0xFFFFFFFFL, 0xFF111827L, 0xFF38BDF8L, 0xFF22C55EL,
    0xFFFF9F1CL, 0xFFEF4444L, 0xFFA855F7L, 0xFFF472B6L, 0xFF000000L
)

@Composable
fun CustomizeScreen(
    settings: ClockSettings,
    onUpdate: (ClockSettings) -> Unit,
    onPinWidget: () -> Unit
) {
    val scroll = rememberScrollState()
    val today = remember { LocalDate.now() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(
            onClick = onPinWidget,
            colors = ButtonDefaults.buttonColors(containerColor = Color(settings.accentColor)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Default.Widgets, contentDescription = null, tint = Color.Black)
            Spacer(Modifier.width(8.dp))
            Text("Добавить виджет на экран", color = Color.Black, fontWeight = FontWeight.Bold)
        }

        SectionTitle("Темы оформления")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClockThemes.presets.forEach { preset ->
                val selected = settings.themeId == preset.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(preset.appBgColor),
                    modifier = Modifier
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) Color(preset.accentColor) else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onUpdate(
                                settings.copy(
                                    themeId = preset.id,
                                    cardColor = preset.cardColor,
                                    digitColor = preset.digitColor,
                                    dividerColor = preset.dividerColor,
                                    appBgColor = preset.appBgColor,
                                    accentColor = preset.accentColor,
                                    dateColor = preset.dateColor
                                )
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp, 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(preset.cardColor)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("13", color = Color(preset.digitColor), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(preset.name, color = Color(preset.digitColor), fontSize = 11.sp)
                    }
                }
            }
        }

        SectionTitle("Размеры шрифта и отступы")
        SettingSwitch("Авторазмер цифр под виджет", settings.autoDigitSize) {
            onUpdate(settings.copy(autoDigitSize = it))
        }
        if (!settings.autoDigitSize) {
            SliderRow(
                "Размер цифр на виджете: ${settings.widgetDigitSp} sp",
                settings.widgetDigitSp.toFloat(),
                24f..160f
            ) {
                onUpdate(settings.copy(widgetDigitSp = it.roundToInt()))
            }
        }
        SliderRow(
            "Размер шрифта даты: ${settings.dateSizeSp} sp",
            settings.dateSizeSp.toFloat(),
            10f..32f
        ) {
            onUpdate(settings.copy(dateSizeSp = it.roundToInt()))
        }
        SliderRow(
            "Зазор между карточками: ${settings.cardGapDp} dp",
            settings.cardGapDp.toFloat(),
            0f..20f
        ) {
            onUpdate(settings.copy(cardGapDp = it.roundToInt()))
        }
        SliderRow(
            "Отступ от краёв виджета: ${settings.widgetPaddingDp} dp",
            settings.widgetPaddingDp.toFloat(),
            0f..20f
        ) {
            onUpdate(settings.copy(widgetPaddingDp = it.roundToInt()))
        }

        SectionTitle("Формат времени и карточки")
        SettingSwitch("3D-анимация перекида на виджете", settings.liveWidgetFlip) {
            onUpdate(settings.copy(liveWidgetFlip = it))
        }
        SettingSwitch("Показывать секунды (ЧЧ:ММ:СС)", settings.showSeconds) {
            onUpdate(settings.copy(showSeconds = it))
        }
        SettingSwitch("24-часовой формат", settings.use24Hour) {
            onUpdate(settings.copy(use24Hour = it))
        }
        SettingSwitch("Горизонтальная линия перекида", settings.showDivider) {
            onUpdate(settings.copy(showDivider = it))
        }
        SettingSwitch("Значок ближайшего будильника", settings.showAlarmBadge) {
            onUpdate(settings.copy(showAlarmBadge = it))
        }

        SectionTitle("Отображение даты")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                DatePosition.TOP to "Сверху",
                DatePosition.BOTTOM to "Снизу",
                DatePosition.NONE to "Скрыть"
            ).forEach { (pos, title) ->
                FilterChip(
                    selected = settings.datePosition == pos,
                    onClick = { onUpdate(settings.copy(datePosition = pos)) },
                    label = { Text(title) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (settings.datePosition != DatePosition.NONE) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DateFormatPreset.entries.forEach { fmt ->
                    val sample = runCatching {
                        today.format(DateTimeFormatter.ofPattern(fmt.pattern, Locale.getDefault()))
                    }.getOrDefault(fmt.title)
                    val selected = settings.dateFormat == fmt
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) Color(settings.accentColor).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.06f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdate(settings.copy(dateFormat = fmt)) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(sample, color = Color.White, fontSize = 14.sp)
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(settings.accentColor))
                            }
                        }
                    }
                }
            }
        }

        SectionTitle("Цвета и прозрачность")
        ColorPickerRow("Цвет карточки", settings.cardColor) {
            onUpdate(settings.copy(themeId = "custom", cardColor = it))
        }
        ColorPickerRow("Цвет цифр", settings.digitColor) {
            onUpdate(settings.copy(themeId = "custom", digitColor = it))
        }
        ColorPickerRow("Цвет даты", settings.dateColor) {
            onUpdate(settings.copy(themeId = "custom", dateColor = it))
        }
        ColorPickerRow("Цвет линии", settings.dividerColor) {
            onUpdate(settings.copy(themeId = "custom", dividerColor = it))
        }
        ColorPickerRow("Цвет фона виджета и экрана", settings.appBgColor) {
            onUpdate(settings.copy(themeId = "custom", appBgColor = it))
        }

        SliderRow("Скругление углов: ${settings.cardCornerDp} dp", settings.cardCornerDp.toFloat(), 0f..28f) {
            onUpdate(settings.copy(cardCornerDp = it.roundToInt()))
        }
        SliderRow("Прозрачность карточек: ${(settings.cardAlpha * 100).roundToInt()}%", settings.cardAlpha, 0.0f..1.0f) {
            onUpdate(settings.copy(cardAlpha = it))
        }
        SliderRow("Фон виджета: ${(settings.widgetBgAlpha * 100).roundToInt()}%", settings.widgetBgAlpha, 0.0f..1.0f) {
            onUpdate(settings.copy(widgetBgAlpha = it))
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Color(0xFF9CA3AF),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ColorPickerRow(title: String, current: Long, onSelect: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Color.White, fontSize = 13.sp)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PaletteColors.forEach { hex ->
                val isSelected = current == hex
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.3f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column {
        Text(label, color = Color.White, fontSize = 13.sp)
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}
