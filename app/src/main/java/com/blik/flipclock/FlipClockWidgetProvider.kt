package com.blik.flipclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.os.PowerManager
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalTime
import kotlin.math.min
import kotlin.math.roundToInt

class FlipClockWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_MINUTE_FLIP) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) {
                cancelMinuteTick(context)
                return
            }
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive != false) {
                val minuteZero = LocalTime.now().minute == 0
                for (id in ids) {
                    val partial = RemoteViews(context.packageName, R.layout.widget_flip_clock)
                    partial.showNext(R.id.vf_minutes)
                    if (minuteZero) partial.showNext(R.id.vf_hours)
                    mgr.partiallyUpdateAppWidget(id, partial)
                }
            }
            scheduleNextMinuteTick(context)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMinuteTick(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMinuteTick(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        for (id in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(id)
            updateWidget(context, appWidgetManager, id, options, settings, nextAlarm)
        }
        scheduleNextMinuteTick(context)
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
        private const val ACTION_MINUTE_FLIP = "com.blik.flipclock.ACTION_MINUTE_FLIP"
        private const val MINUTE_TICK_REQ = 7001

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = ClockStorage.loadSettings(context)
            val nextAlarm = AlarmScheduler.getNextAlarmText(context)
            for (id in ids) {
                updateWidget(context, mgr, id, mgr.getAppWidgetOptions(id), settings, nextAlarm)
            }
            scheduleNextMinuteTick(context)
        }

        private fun scheduleNextMinuteTick(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = minuteTickPendingIntent(context)
            val now = System.currentTimeMillis()
            val nextMinuteMs = ((now / 60_000L) + 1L) * 60_000L
            try {
                am.setExact(AlarmManager.RTC, nextMinuteMs, pi)
            } catch (_: SecurityException) {
                am.set(AlarmManager.RTC, nextMinuteMs, pi)
            }
        }

        private fun cancelMinuteTick(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(minuteTickPendingIntent(context))
        }

        private fun minuteTickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, FlipClockWidgetProvider::class.java).apply {
                action = ACTION_MINUTE_FLIP
            }
            return PendingIntent.getBroadcast(
                context,
                MINUTE_TICK_REQ,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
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

            val cardW = 96
            val cardH = ((96f * availH / availCardW.toFloat()).toInt()).coerceIn(64, 136)
            val cornerPx = settings.cardCornerDp * (cardW / availCardW.toFloat())
            val cardBmp = createFlipCardBitmap(cardW, cardH, cornerPx, cardArgb, settings.cardAlpha)
            val bgBmp = createRoundedRectBitmap(112, 72, (settings.cardCornerDp + 6) * 0.75f, bgArgb)

            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)
            for (bgId in listOf(
                R.id.card_bg_hours_a, R.id.card_bg_hours_b,
                R.id.card_bg_minutes_a, R.id.card_bg_minutes_b,
                R.id.card_bg_seconds_a, R.id.card_bg_seconds_b
            )) {
                views.setImageViewBitmap(bgId, cardBmp)
            }

            val hourFmt = if (settings.use24Hour) "HH" else "hh"
            for (hId in listOf(R.id.clock_hours_a, R.id.clock_hours_b)) {
                views.setCharSequence(hId, "setFormat24Hour", hourFmt)
                views.setCharSequence(hId, "setFormat12Hour", hourFmt)
            }
            for (mId in listOf(R.id.clock_minutes_a, R.id.clock_minutes_b)) {
                views.setCharSequence(mId, "setFormat24Hour", "mm")
                views.setCharSequence(mId, "setFormat12Hour", "mm")
            }
            for (sId in listOf(R.id.clock_seconds_a, R.id.clock_seconds_b)) {
                views.setCharSequence(sId, "setFormat24Hour", "ss")
                views.setCharSequence(sId, "setFormat12Hour", "ss")
            }

            for (cId in listOf(
                R.id.clock_hours_a, R.id.clock_hours_b,
                R.id.clock_minutes_a, R.id.clock_minutes_b,
                R.id.clock_seconds_a, R.id.clock_seconds_b
            )) {
                views.setTextColor(cId, digitArgb)
                views.setTextViewTextSize(cId, TypedValue.COMPLEX_UNIT_SP, textSp)
            }

            val divVis = if (settings.showDivider) View.VISIBLE else View.GONE
            for (dId in listOf(
                R.id.div_hours_a, R.id.div_hours_b,
                R.id.div_minutes_a, R.id.div_minutes_b,
                R.id.div_seconds_a, R.id.div_seconds_b
            )) {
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

        private fun createFlipCardBitmap(
            w: Int,
            h: Int,
            radiusPx: Float,
            baseColor: Int,
            alphaFraction: Float
        ): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val r = radiusPx.coerceIn(0f, min(w, h) / 2f)

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, r, r, basePaint)

            if (alphaFraction > 0.05f) {
                val midY = h / 2f
                val topHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, midY,
                        Color.argb((26 * alphaFraction).toInt(), 255, 255, 255),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.clipRect(0f, 0f, w.toFloat(), midY)
                canvas.drawRoundRect(rect, r, r, topHighlight)
                canvas.restore()

                val bottomShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, midY, 0f, h.toFloat(),
                        Color.argb((42 * alphaFraction).toInt(), 0, 0, 0),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.clipRect(0f, midY, w.toFloat(), h.toFloat())
                canvas.drawRoundRect(rect, r, r, bottomShade)
                canvas.restore()

                val hingePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((120 * alphaFraction).toInt(), 60, 60, 68)
                }
                val hingeW = (w * 0.045f).coerceAtLeast(3f)
                val hingeH = (h * 0.11f).coerceAtLeast(6f)
                canvas.drawRect(0f, midY - hingeH / 2f, hingeW, midY + hingeH / 2f, hingePaint)
                canvas.drawRect(w - hingeW, midY - hingeH / 2f, w.toFloat(), midY + hingeH / 2f, hingePaint)

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((28 * alphaFraction).toInt(), 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                }
                canvas.drawRoundRect(RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f), r, r, borderPaint)
            }
            return bmp
        }
    }
}
