package com.blik.flipclock

import kotlinx.serialization.Serializable

@Serializable
enum class DatePosition { TOP, BOTTOM, NONE }

@Serializable
enum class DateFormatPreset(val pattern: String, val title: String) {
    SHORT_DAY_MONTH("EEE, d MMM", "Пн, 21 дек"),
    FULL_DAY_MONTH("EEEE, d MMMM", "Понедельник, 21 декабря"),
    NUMERIC_DOT("dd.MM.yyyy", "21.12.2026"),
    NUMERIC_DASH("yyyy-MM-dd", "2026-12-21"),
    US_FORMAT("MMM d, yyyy", "Dec 21, 2026"),
    DAY_WITH_YEAR("EEE, dd.MM.yy", "Пн, 21.12.26")
}

@Serializable
data class ThemePreset(
    val id: String,
    val name: String,
    val cardColor: Long,
    val digitColor: Long,
    val dividerColor: Long,
    val appBgColor: Long,
    val accentColor: Long,
    val dateColor: Long
)

object ClockThemes {
    val presets = listOf(
        ThemePreset("classic", "Classic Flip", 0xFF0E0E10L, 0xFFDADADCL, 0xFF000000L, 0xFF121418L, 0xFF38BDF8L, 0xFF9CA3AFL),
        ThemePreset("pure_light", "Paper White", 0xFFF3F4F6L, 0xFF111827L, 0xFFD1D5DBL, 0xFFE5E7EBL, 0xFF2563EBL, 0xFF4B5563L),
        ThemePreset("retro_cream", "Retro Cream", 0xFFEDE6D6L, 0xFF2C2621L, 0xFFC8BEAAL, 0xFF1E1B18L, 0xFFD97706L, 0xFFD6CEC0L),
        ThemePreset("midnight", "Midnight Blue", 0xFF0F172AL, 0xFFE2E8F0L, 0xFF020617L, 0xFF090D16L, 0xFF60A5FAL, 0xFF94A3B8L),
        ThemePreset("cyber", "Neon Matrix", 0xFF090D0BL, 0xFF22C55EL, 0xFF000000L, 0xFF050706L, 0xFF4ADE80L, 0xFF86EFACL),
        ThemePreset("amber", "Nixie Amber", 0xFF1A120BL, 0xFFFF9F1CL, 0xFF000000L, 0xFF0E0905L, 0xFFFFBF69L, 0xFFD97706L),
        ThemePreset("crimson", "Crimson Dark", 0xFF180E12L, 0xFFFCA5A5L, 0xFF090507L, 0xFF0E070AL, 0xFFEF4444L, 0xFFE57373L),
        ThemePreset("nord", "Nordic Slate", 0xFF2E3440L, 0xFFECEFF4L, 0xFF1B1F27L, 0xFF242933L, 0xFF88C0D0L, 0xFFD8DEE9L)
    )

    fun byId(id: String): ThemePreset = presets.find { it.id == id } ?: presets.first()
}

@Serializable
data class ClockSettings(
    val themeId: String = "classic",
    val cardColor: Long = 0xFF0E0E10L,
    val digitColor: Long = 0xFFDADADCL,
    val dividerColor: Long = 0xFF000000L,
    val appBgColor: Long = 0xFF121418L,
    val accentColor: Long = 0xFF38BDF8L,
    val dateColor: Long = 0xFF9CA3AFL,
    val showSeconds: Boolean = true,
    val use24Hour: Boolean = true,
    val showDivider: Boolean = true,
    val cardCornerDp: Int = 16,
    val cardAlpha: Float = 1.0f,
    val widgetBgAlpha: Float = 0.0f,
    val datePosition: DatePosition = DatePosition.BOTTOM,
    val dateFormat: DateFormatPreset = DateFormatPreset.SHORT_DAY_MONTH,
    val showAlarmBadge: Boolean = true,
    val condensedDigits: Boolean = true,
    val autoDigitSize: Boolean = false,
    val widgetDigitSp: Int = 72,
    val dateSizeSp: Int = 14,
    val cardGapDp: Int = 6,
    val widgetPaddingDp: Int = 6,
    val liveWidgetFlip: Boolean = true
)

@Serializable
data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true,
    val label: String = "Будильник",
    val repeatDays: Set<Int> = emptySet(),
    val vibrate: Boolean = true,
    val soundUri: String? = null
)
