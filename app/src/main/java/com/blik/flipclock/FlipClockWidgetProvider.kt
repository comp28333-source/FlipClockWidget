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

            val launchIntent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).coerceAtLeast(120)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(64)

            val cardsCount = if (settings.showSeconds) 3 else 2
            val hasTopDate = settings.datePosition == DatePosition.TOP
            val hasBottomRow = settings.datePosition == DatePosition.BOTTOM || (settings.showAlarmBadge && nextAlarm != null)
            val reservedH = (if (hasTopDate) 24 else 0) + (if (hasBottomRow) 24 else 0) + 16
            val availH = (minHeightDp - reservedH).coerceAtLeast(44)
            val availCardW = ((minWidthDp - 16 - (cardsCount - 1) * 6) / cardsCount).coerceAtLeast(40)
            val textSp = min(availH * 0.64f, availCardW * 0.56f).coerceIn(22f, 76f)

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

            val clocks = listOf(R.id.clock_hours, R.id.clock_minutes, R.id.clock_seconds)
            for (cId in clocks) {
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
            views.setCharSequence(R.id.widget_date_top, "setFormat24Hour", pattern)
            views.setCharSequence(R.id.widget_date_top, "setFormat12Hour", pattern)
            views.setTextColor(R.id.widget_date_top, dateArgb)

            views.setCharSequence(R.id.widget_date_bottom, "setFormat24Hour", pattern)
            views.setCharSequence(R.id.widget_date_bottom, "setFormat12Hour", pattern)
            views.setTextColor(R.id.widget_date_bottom, dateArgb)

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
