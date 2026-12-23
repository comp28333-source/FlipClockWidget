package com.blik.flipclock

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
            updateWidget(context, appWidgetManager, id, appWidgetManager.getAppWidgetOptions(id), settings, nextAlarm)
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
            val cardH = ((112f * availH / availCardW.toFloat()).toInt()).coerceIn(80, 160)
            val cornerPx = settings.cardCornerDp * (cardW / availCardW.toFloat())
            val cardBmp = createFlipCardPlateBitmap(cardW, cardH, cornerPx, cardArgb, settings.cardAlpha)
            val hingeBmp = createHingeRodBitmap(cardW, cardH, dividerArgb)
            val bgBmp = createRoundedRectBitmap(112, 72, (settings.cardCornerDp + 6) * 0.75f, bgArgb)

            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)
            views.setImageViewBitmap(R.id.card_bg_hours, cardBmp)
            views.setImageViewBitmap(R.id.card_bg_minutes, cardBmp)
            views.setImageViewBitmap(R.id.card_bg_seconds, cardBmp)

            val hingeVis = if (settings.showDivider) View.VISIBLE else View.GONE
            for (hId in listOf(R.id.hinge_hours, R.id.hinge_minutes, R.id.hinge_seconds)) {
                views.setImageViewBitmap(hId, hingeBmp)
                views.setViewVisibility(hId, hingeVis)
            }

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

        private fun createFlipCardPlateBitmap(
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
            val alpha = alphaFraction.coerceIn(0f, 1f)

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = baseColor
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, r, r, basePaint)

            if (alpha > 0.05f) {
                val midY = h / 2f
                val topGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, midY,
                        Color.argb((28 * alpha).toInt(), 255, 255, 255),
                        Color.argb((8 * alpha).toInt(), 0, 0, 0),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.clipRect(0f, 0f, w.toFloat(), midY)
                canvas.drawRoundRect(rect, r, r, topGrad)
                canvas.restore()

                val botGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, midY, 0f, h.toFloat(),
                        Color.argb((12 * alpha).toInt(), 255, 255, 255),
                        Color.argb((42 * alpha).toInt(), 0, 0, 0),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.clipRect(0f, midY, w.toFloat(), h.toFloat())
                canvas.drawRoundRect(rect, r, r, botGrad)
                canvas.restore()

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((34 * alpha).toInt(), 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                }
                canvas.drawRoundRect(RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f), r, r, borderPaint)
            }
            return bmp
        }

        private fun createHingeRodBitmap(w: Int, h: Int, divCol: Int): Bitmap {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val midY = h / 2f

            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, midY, 0f, midY + 4f,
                    Color.argb(95, 0, 0, 0),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, midY, w.toFloat(), midY + 4f, shadowPaint)

            val rodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, midY - 1.2f, 0f, midY + 1.2f,
                    Color.argb(130, 180, 185, 195),
                    Color.argb(180, Color.red(divCol), Color.green(divCol), Color.blue(divCol)),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, midY - 1.1f, w.toFloat(), midY + 1.1f, rodPaint)

            val clampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, midY - 6f, 0f, midY + 6f,
                    Color.argb(230, 160, 165, 175),
                    Color.argb(245, 30, 34, 40),
                    Shader.TileMode.CLAMP
                )
            }
            val cw = (w * 0.055f).coerceAtLeast(5f)
            val ch = (h * 0.11f).coerceAtLeast(9f)
            canvas.drawRoundRect(RectF(0f, midY - ch / 2f, cw, midY + ch / 2f), 2f, 2f, clampPaint)
            canvas.drawRoundRect(RectF(w - cw, midY - ch / 2f, w.toFloat(), midY + ch / 2f), 2f, 2f, clampPaint)
            return bmp
        }
    }
}
