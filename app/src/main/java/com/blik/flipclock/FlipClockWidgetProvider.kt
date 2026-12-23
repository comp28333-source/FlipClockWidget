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
import android.graphics.Typeface
import android.os.Bundle
import android.os.PowerManager
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalTime
import java.util.Locale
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
                tickWidgets(context, animated = true)
            }
            scheduleNextMinuteTick(context)
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleNextMinuteTick(context)
        FlipWidgetService.syncService(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMinuteTick(context)
        context.stopService(Intent(context, FlipWidgetService::class.java))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        for (id in appWidgetIds) {
            updateWidgetFull(context, appWidgetManager, id, appWidgetManager.getAppWidgetOptions(id), settings, nextAlarm)
        }
        scheduleNextMinuteTick(context)
        FlipWidgetService.syncService(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        updateWidgetFull(context, appWidgetManager, appWidgetId, newOptions, settings, nextAlarm)
    }

    companion object {
        private const val ACTION_MINUTE_FLIP = "com.blik.flipclock.ACTION_MINUTE_FLIP"
        private const val MINUTE_TICK_REQ = 7001
        private const val STATE_PREFS = "flip_widget_state"

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = ClockStorage.loadSettings(context)
            val nextAlarm = AlarmScheduler.getNextAlarmText(context)
            for (id in ids) {
                updateWidgetFull(context, mgr, id, mgr.getAppWidgetOptions(id), settings, nextAlarm)
            }
            scheduleNextMinuteTick(context)
            FlipWidgetService.syncService(context)
        }

        fun tickWidgets(context: Context, animated: Boolean) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val settings = ClockStorage.loadSettings(context)
            val now = LocalTime.now()
            val hourVal = if (settings.use24Hour) now.hour else ((now.hour % 12).let { if (it == 0) 12 else it })
            val hStr = String.format(Locale.US, "%02d", hourVal)
            val mStr = String.format(Locale.US, "%02d", now.minute)
            val sStr = String.format(Locale.US, "%02d", now.second)
            val prefs = context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

            for (id in ids) {
                val lastH = prefs.getString("last_${id}_h", null)
                val lastM = prefs.getString("last_${id}_m", null)
                val lastS = prefs.getString("last_${id}_s", null)

                val hChanged = hStr != lastH
                val mChanged = mStr != lastM
                val sChanged = settings.showSeconds && sStr != lastS

                if (!hChanged && !mChanged && !sChanged) continue

                if (!animated) {
                    val nextAlarm = AlarmScheduler.getNextAlarmText(context)
                    updateWidgetFull(context, mgr, id, mgr.getAppWidgetOptions(id), settings, nextAlarm)
                    continue
                }

                val options = mgr.getAppWidgetOptions(id)
                val (cardW, cardH, cornerPx) = computeCardDims(options, settings)
                val partial = RemoteViews(context.packageName, R.layout.widget_flip_clock)
                val editor = prefs.edit()

                if (hChanged) {
                    val nextPage = 1 - prefs.getInt("page_${id}_h", 0)
                    val (topBmp, botBmp) = renderSplitCardHalves(cardW, cardH, cornerPx, hStr, settings)
                    val topImg = if (nextPage == 0) R.id.img_hours_top_a else R.id.img_hours_top_b
                    val botImg = if (nextPage == 0) R.id.img_hours_bot_a else R.id.img_hours_bot_b
                    partial.setImageViewBitmap(topImg, topBmp)
                    partial.setImageViewBitmap(botImg, botBmp)
                    partial.setDisplayedChild(R.id.vf_hours_top, nextPage)
                    partial.setDisplayedChild(R.id.vf_hours_bot, nextPage)
                    editor.putInt("page_${id}_h", nextPage).putString("last_${id}_h", hStr)
                }

                if (mChanged) {
                    val nextPage = 1 - prefs.getInt("page_${id}_m", 0)
                    val (topBmp, botBmp) = renderSplitCardHalves(cardW, cardH, cornerPx, mStr, settings)
                    val topImg = if (nextPage == 0) R.id.img_minutes_top_a else R.id.img_minutes_top_b
                    val botImg = if (nextPage == 0) R.id.img_minutes_bot_a else R.id.img_minutes_bot_b
                    partial.setImageViewBitmap(topImg, topBmp)
                    partial.setImageViewBitmap(botImg, botBmp)
                    partial.setDisplayedChild(R.id.vf_minutes_top, nextPage)
                    partial.setDisplayedChild(R.id.vf_minutes_bot, nextPage)
                    editor.putInt("page_${id}_m", nextPage).putString("last_${id}_m", mStr)
                }

                if (sChanged) {
                    val nextPage = 1 - prefs.getInt("page_${id}_s", 0)
                    val (topBmp, botBmp) = renderSplitCardHalves(cardW, cardH, cornerPx, sStr, settings)
                    val topImg = if (nextPage == 0) R.id.img_seconds_top_a else R.id.img_seconds_top_b
                    val botImg = if (nextPage == 0) R.id.img_seconds_bot_a else R.id.img_seconds_bot_b
                    partial.setImageViewBitmap(topImg, topBmp)
                    partial.setImageViewBitmap(botImg, botBmp)
                    partial.setDisplayedChild(R.id.vf_seconds_top, nextPage)
                    partial.setDisplayedChild(R.id.vf_seconds_bot, nextPage)
                    editor.putInt("page_${id}_s", nextPage).putString("last_${id}_s", sStr)
                }

                editor.apply()
                mgr.partiallyUpdateAppWidget(id, partial)
            }
        }

        private fun updateWidgetFull(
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

            val bgArgb = applyAlpha(settings.appBgColor.toInt(), settings.widgetBgAlpha)
            val bgBmp = createRoundedRectBitmap(112, 72, (settings.cardCornerDp + 6) * 0.75f, bgArgb)
            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)

            val now = LocalTime.now()
            val hourVal = if (settings.use24Hour) now.hour else ((now.hour % 12).let { if (it == 0) 12 else it })
            val hStr = String.format(Locale.US, "%02d", hourVal)
            val mStr = String.format(Locale.US, "%02d", now.minute)
            val sStr = String.format(Locale.US, "%02d", now.second)

            val (cardW, cardH, cornerPx) = computeCardDims(options, settings)
            val (hTop, hBot) = renderSplitCardHalves(cardW, cardH, cornerPx, hStr, settings)
            val (mTop, mBot) = renderSplitCardHalves(cardW, cardH, cornerPx, mStr, settings)

            views.setImageViewBitmap(R.id.img_hours_top_a, hTop)
            views.setImageViewBitmap(R.id.img_hours_top_b, hTop)
            views.setImageViewBitmap(R.id.img_hours_bot_a, hBot)
            views.setImageViewBitmap(R.id.img_hours_bot_b, hBot)
            views.setDisplayedChild(R.id.vf_hours_top, 0)
            views.setDisplayedChild(R.id.vf_hours_bot, 0)

            views.setImageViewBitmap(R.id.img_minutes_top_a, mTop)
            views.setImageViewBitmap(R.id.img_minutes_top_b, mTop)
            views.setImageViewBitmap(R.id.img_minutes_bot_a, mBot)
            views.setImageViewBitmap(R.id.img_minutes_bot_b, mBot)
            views.setDisplayedChild(R.id.vf_minutes_top, 0)
            views.setDisplayedChild(R.id.vf_minutes_bot, 0)

            if (settings.showSeconds) {
                val (sTop, sBot) = renderSplitCardHalves(cardW, cardH, cornerPx, sStr, settings)
                views.setImageViewBitmap(R.id.img_seconds_top_a, sTop)
                views.setImageViewBitmap(R.id.img_seconds_top_b, sTop)
                views.setImageViewBitmap(R.id.img_seconds_bot_a, sBot)
                views.setImageViewBitmap(R.id.img_seconds_bot_b, sBot)
                views.setDisplayedChild(R.id.vf_seconds_top, 0)
                views.setDisplayedChild(R.id.vf_seconds_bot, 0)
                views.setViewVisibility(R.id.card_seconds, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.card_seconds, View.GONE)
            }

            context.applicationContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE).edit()
                .putInt("page_${appWidgetId}_h", 0).putString("last_${appWidgetId}_h", hStr)
                .putInt("page_${appWidgetId}_m", 0).putString("last_${appWidgetId}_m", mStr)
                .putInt("page_${appWidgetId}_s", 0).putString("last_${appWidgetId}_s", sStr)
                .apply()

            val dateArgb = settings.dateColor.toInt()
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

        private fun computeCardDims(options: Bundle, settings: ClockSettings): Triple<Int, Int, Float> {
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).coerceAtLeast(120)
            val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(64)
            val cardsCount = if (settings.showSeconds) 3 else 2
            val reservedH = 36 + settings.widgetPaddingDp * 2
            val availH = (minHeightDp - reservedH).coerceAtLeast(44)
            val availCardW = ((minWidthDp - settings.widgetPaddingDp * 2 - (cardsCount - 1) * settings.cardGapDp) / cardsCount).coerceAtLeast(40)

            val w = 156
            val h = ((w * availH / availCardW.toFloat()).toInt() / 2 * 2).coerceIn(112, 220)
            val cornerPx = settings.cardCornerDp * (w / availCardW.toFloat())
            return Triple(w, h, cornerPx)
        }

        private fun renderSplitCardHalves(
            w: Int,
            h: Int,
            radiusPx: Float,
            text: String,
            settings: ClockSettings
        ): Pair<Bitmap, Bitmap> {
            val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(full)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val r = radiusPx.coerceIn(0f, min(w, h) / 2f)
            val cardArgb = applyAlpha(settings.cardColor.toInt(), settings.cardAlpha)
            val alpha = settings.cardAlpha.coerceIn(0f, 1f)
            val midY = h / 2f

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cardArgb
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rect, r, r, basePaint)

            if (alpha > 0.05f) {
                val topGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, midY,
                        Color.argb((30 * alpha).toInt(), 255, 255, 255),
                        Color.argb((6 * alpha).toInt(), 0, 0, 0),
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
                        Color.argb((45 * alpha).toInt(), 0, 0, 0),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.save()
                canvas.clipRect(0f, midY, w.toFloat(), h.toFloat())
                canvas.drawRoundRect(rect, r, r, botGrad)
                canvas.restore()

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((36 * alpha).toInt(), 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                }
                canvas.drawRoundRect(RectF(0.75f, 0.75f, w - 0.75f, h - 0.75f), r, r, borderPaint)
            }

            val digitScale = if (settings.autoDigitSize) 0.76f else (settings.widgetDigitSp / 96f).coerceIn(0.32f, 0.90f)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = settings.digitColor.toInt()
                textSize = h * digitScale
                typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val fm = textPaint.fontMetrics
            val textY = midY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(text, w / 2f, textY, textPaint)

            if (settings.showDivider) {
                // Sleek 3D hinge bar + left/right mounts (does NOT chop a thick gap into the digit)
                val divCol = settings.dividerColor.toInt()
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, midY, 0f, midY + 5f,
                        Color.argb(110, 0, 0, 0),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, midY, w.toFloat(), midY + 5f, shadowPaint)

                val rodPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, midY - 1.5f, 0f, midY + 1.5f,
                        Color.argb(150, 180, 185, 195),
                        divCol,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, midY - 1.2f, w.toFloat(), midY + 1.2f, rodPaint)

                val clampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, midY - 8f, 0f, midY + 8f,
                        Color.argb(220, 150, 155, 165),
                        Color.argb(240, 35, 38, 44),
                        Shader.TileMode.CLAMP
                    )
                }
                val cw = (w * 0.048f).coerceAtLeast(5f)
                val ch = (h * 0.095f).coerceAtLeast(8f)
                canvas.drawRoundRect(RectF(0f, midY - ch / 2f, cw, midY + ch / 2f), 2f, 2f, clampPaint)
                canvas.drawRoundRect(RectF(w - cw, midY - ch / 2f, w.toFloat(), midY + ch / 2f), 2f, 2f, clampPaint)
            }

            val topBmp = Bitmap.createBitmap(full, 0, 0, w, h / 2)
            val botBmp = Bitmap.createBitmap(full, 0, h / 2, w, h - h / 2)
            full.recycle()
            return topBmp to botBmp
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
