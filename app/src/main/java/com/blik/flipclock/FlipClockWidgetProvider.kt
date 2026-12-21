package com.blik.flipclock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kotlin.math.min
import kotlin.math.roundToInt

class FlipClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        for (id in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(id)
            updateWidget(context, appWidgetManager, id, options, settings, nextAlarm)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions, settings, nextAlarm)
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = ClockStorage.loadSettings(context)
            val nextAlarm = AlarmScheduler.getNextAlarmText(context)
            for (id in ids) {
                updateWidget(context, mgr, id, mgr.getAppWidgetOptions(id), settings, nextAlarm)
            }
        }

        private fun updateWidget(
            context: Context,
            mgr: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle,
            settings: ClockSettings,
            nextAlarm: String?
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_flip_clock)
            val density = context.resources.displayMetrics.density

            val launchIntent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            val padPx = (settings.widgetPaddingDp * density).roundToInt()
            views.setViewPadding(R.id.widget_content, padPx, padPx, padPx, padPx)

            val halfGapPx = ((settings.cardGapDp * density) / 2f).roundToInt()
            views.setViewPadding(R.id.card_hours, 0, 0, halfGapPx, 0)
            views.setViewPadding(
                R.id.card_minutes,
                halfGapPx,
                0,
                if (settings.showSeconds) halfGapPx else 0,
                0
            )
            views.setViewPadding(R.id.card_seconds, halfGapPx, 0, 0, 0)

            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).coerceAtLeast(120)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(64)

            val cardsCount = if (settings.showSeconds) 3 else 2
            val hasTopDate = settings.datePosition == DatePosition.TOP
            val hasBottomRow = settings.datePosition == DatePosition.BOTTOM || (settings.showAlarmBadge && nextAlarm != null)
            val reservedH = (if (hasTopDate) settings.dateSizeSp + 8 else 0) +
                (if (hasBottomRow) settings.dateSizeSp + 8 else 0) +
                settings.widgetPaddingDp * 2
            val availH = (minHeightDp - reservedH).coerceAtLeast(44)
            val availCardW = ((minWidthDp - settings.widgetPaddingDp * 2 - (cardsCount - 1) * settings.cardGapDp) / cardsCount).coerceAtLeast(40)

            val textSp = if (settings.autoDigitSize) {
                min(availH * 0.82f, availCardW * 0.72f).coerceIn(28f, 140f)
            } else {
                settings.widgetDigitSp.toFloat().coerceIn(24f, 160f)
            }

            val cardArgb = applyAlpha(settings.cardColor.toInt(), settings.cardAlpha)
            val digitArgb = settings.digitColor.toInt()
            val dividerArgb = settings.dividerColor.toInt()
            val dateArgb = settings.dateColor.toInt()
            val bgArgb = applyAlpha(settings.appBgColor.toInt(), settings.widgetBgAlpha)

            val cardW = 112
            val cardH = ((112f * availH / availCardW.toFloat()).toInt()).coerceIn(72, 160)
            val cornerPx = settings.cardCornerDp * (cardW / availCardW.toFloat())
            val cardBmp = createRoundedRectBitmap(cardW, cardH, cornerPx, cardArgb)
            val bgBmp = createRoundedRectBitmap(128, 84, (settings.cardCornerDp + 6) * 0.8f, bgArgb)

            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)
            views.setImageViewBitmap(R.id.card_bg_hours, cardBmp)
            views.setImageViewBitmap(R.id.card_bg_minutes, cardBmp)
            views.setImageViewBitmap(R.id.card_bg_seconds, cardBmp)

            val hourFmt = if (settings.use24Hour) "HH" else "hh"
            views.setCharSequence(R.id.clock_hours, "setFormat24Hour", hourFmt)
            views.setCharSequence(R.id.clock_hours, "setFormat12Hour", hourFmt)
            views.setCharSequence(R.id.clock_minutes, "setFormat24Hour", "mm")
            views.setCharSequence(R.id.clock_minutes, "setFormat12Hour", "mm")
            views.setCharSequence(R.id.clock_seconds, "setFormat24Hour", "ss")
            views.setCharSequence(R.id.clock_seconds, "setFormat12Hour", "ss")

            for (cId in listOf(R.id.clock_hours, R.id.clock_minutes, R.id.clock_seconds)) {
                views.setTextColor(cId, digitArgb)
                views.setTextViewTextSize(cId, TypedValue.COMPLEX_UNIT_SP, textSp)
            }

            val divVis = if (settings.showDivider) View.VISIBLE else View.GONE
            for (dId in listOf(R.id.div_hours, R.id.div_minutes, R.id.div_seconds)) {
                views.setInt(dId, "setBackgroundColor", dividerArgb)
                views.setViewVisibility(dId, divVis)
            }

            views.setViewVisibility(
                R.id.card_seconds,
                if (settings.showSeconds) View.VISIBLE else View.GONE
            )

            val pattern = settings.dateFormat.pattern
            val dateSp = settings.dateSizeSp.toFloat().coerceIn(10f, 32f)

            views.setCharSequence(R.id.widget_date_top, "setFormat24Hour", pattern)
            views.setCharSequence(R.id.widget_date_top, "setFormat12Hour", pattern)
            views.setTextColor(R.id.widget_date_top, dateArgb)
            views.setTextViewTextSize(R.id.widget_date_top, TypedValue.COMPLEX_UNIT_SP, dateSp)

            views.setCharSequence(R.id.widget_date_bottom, "setFormat24Hour", pattern)
            views.setCharSequence(R.id.widget_date_bottom, "setFormat12Hour", pattern)
            views.setTextColor(R.id.widget_date_bottom, dateArgb)
            views.setTextViewTextSize(R.id.widget_date_bottom, TypedValue.COMPLEX_UNIT_SP, dateSp)

            views.setViewVisibility(
                R.id.widget_date_top,
                if (settings.datePosition == DatePosition.TOP) View.VISIBLE else View.GONE
            )
            views.setViewVisibility(
                R.id.widget_date_bottom,
                if (settings.datePosition == DatePosition.BOTTOM) View.VISIBLE else View.GONE
            )

            if (settings.showAlarmBadge && nextAlarm != null) {
                views.setViewVisibility(R.id.widget_alarm_badge, View.VISIBLE)
                views.setTextViewText(R.id.widget_alarm_badge, "⏰ $nextAlarm")
                views.setTextColor(R.id.widget_alarm_badge, settings.accentColor.toInt())
                views.setTextViewTextSize(R.id.widget_alarm_badge, TypedValue.COMPLEX_UNIT_SP, dateSp)
            } else {
                views.setViewVisibility(R.id.widget_alarm_badge, View.GONE)
            }

            mgr.updateAppWidget(appWidgetId, views)
        }

        private fun applyAlpha(argb: Int, alphaFraction: Float): Int {
            val a = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
            return (a shl 24) or (argb and 0x00FFFFFF)
        }

        private fun createRoundedRectBitmap(w: Int, h: Int, radiusPx: Float, color: Int): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            val r = radiusPx.coerceIn(0f, min(w, h) / 2f)
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
            return bmp
        }
    }
}
