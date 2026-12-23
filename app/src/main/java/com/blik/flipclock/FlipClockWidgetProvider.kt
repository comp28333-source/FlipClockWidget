package com.blik.flipclock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalTime
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

class FlipClockWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        FlipWidgetService.syncService(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        context.stopService(Intent(context, FlipWidgetService::class.java))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val settings = ClockStorage.loadSettings(context)
        val nextAlarm = AlarmScheduler.getNextAlarmText(context)
        for (id in appWidgetIds) {
            updateWidgetFallback(context, appWidgetManager, id, appWidgetManager.getAppWidgetOptions(id), settings, nextAlarm)
        }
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
        updateWidgetFallback(context, appWidgetManager, appWidgetId, newOptions, settings, nextAlarm)
    }

    companion object {
        private val cardBitmapCache = HashMap<String, Bitmap>()

        fun invalidateCache() {
            cardBitmapCache.clear()
        }

        fun updateAllWidgets(context: Context) {
            invalidateCache()
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = ClockStorage.loadSettings(context)
            val nextAlarm = AlarmScheduler.getNextAlarmText(context)
            for (id in ids) {
                updateWidgetFallback(context, mgr, id, mgr.getAppWidgetOptions(id), settings, nextAlarm)
            }
            FlipWidgetService.syncService(context)
        }

        fun renderLiveFrameAll(
            context: Context,
            oldH: String, newH: String,
            oldM: String, newM: String,
            oldS: String, newS: String,
            progress: Float
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FlipClockWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = ClockStorage.loadSettings(context)
            if (!settings.liveWidgetFlip) return
            val nextAlarm = AlarmScheduler.getNextAlarmText(context)

            for (id in ids) {
                val options = mgr.getAppWidgetOptions(id)
                val views = buildBaseRemoteViews(context, id, settings, nextAlarm)

                val cards = if (settings.showSeconds) 3 else 2
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280).coerceAtLeast(120)
                val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).coerceAtLeast(64)
                val availH = (minHeightDp - 36 - settings.widgetPaddingDp * 2).coerceAtLeast(44)
                val availCardW = ((minWidthDp - settings.widgetPaddingDp * 2 - (cards - 1) * settings.cardGapDp) / cards).coerceAtLeast(40)

                val cardW = 108
                val cardH = ((cardW * availH / availCardW.toFloat()).toInt() / 2 * 2).coerceIn(84, 152)
                val gapPx = (settings.cardGapDp * (cardW / availCardW.toFloat())).roundToInt().coerceIn(0, 24)
                val totalW = cardW * cards + gapPx * (cards - 1)
                val cornerPx = settings.cardCornerDp * (cardW / availCardW.toFloat())

                val frameBmp = Bitmap.createBitmap(totalW, cardH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(frameBmp)

                drawAnimatedCard(canvas, 0f, cardW, cardH, cornerPx, oldH, newH, progress, settings)
                drawAnimatedCard(canvas, (cardW + gapPx).toFloat(), cardW, cardH, cornerPx, oldM, newM, progress, settings)
                if (settings.showSeconds) {
                    drawAnimatedCard(canvas, ((cardW + gapPx) * 2).toFloat(), cardW, cardH, cornerPx, oldS, newS, progress, settings)
                }

                views.setViewVisibility(R.id.widget_live_cards, View.VISIBLE)
                views.setViewVisibility(R.id.widget_fallback_clocks, View.GONE)
                views.setImageViewBitmap(R.id.widget_live_cards, frameBmp)
                mgr.updateAppWidget(id, views)
            }
        }

        private fun getCachedCardBitmap(
            w: Int,
            h: Int,
            cornerPx: Float,
            text: String,
            settings: ClockSettings
        ): Bitmap {
            val key = "${w}_${h}_${cornerPx.roundToInt()}_${text}_${settings.cardColor}_${settings.digitColor}_${settings.cardAlpha}_${settings.widgetDigitSp}_${settings.autoDigitSize}"
            cardBitmapCache[key]?.let { if (!it.isRecycled) return it }
            if (cardBitmapCache.size > 40) cardBitmapCache.clear()

            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val r = cornerPx.coerceIn(0f, min(w, h) / 2f)
            val alpha = settings.cardAlpha.coerceIn(0f, 1f)
            val cardArgb = applyAlpha(settings.cardColor.toInt(), alpha)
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

            cardBitmapCache[key] = bmp
            return bmp
        }

        private fun drawAnimatedCard(
            canvas: Canvas,
            left: Float,
            w: Int,
            h: Int,
            cornerPx: Float,
            oldText: String,
            newText: String,
            progress: Float,
            settings: ClockSettings
        ) {
            val cy = h / 2f
            val newBmp = getCachedCardBitmap(w, h, cornerPx, newText, settings)

            if (progress >= 1f || oldText == newText) {
                canvas.drawBitmap(newBmp, left, 0f, null)
            } else {
                val oldBmp = getCachedCardBitmap(w, h, cornerPx, oldText, settings)

                // Static top half: new digit
                canvas.save()
                canvas.clipRect(left, 0f, left + w, cy)
                canvas.drawBitmap(newBmp, left, 0f, null)
                canvas.restore()

                // Static bottom half: old digit
                canvas.save()
                canvas.clipRect(left, cy, left + w, h.toFloat())
                canvas.drawBitmap(oldBmp, left, 0f, null)
                canvas.restore()

                val cx = w / 2f
                val cam = Camera()
                val m = Matrix()
                cam.setLocation(0f, 0f, -14f)

                if (progress < 0.5f) {
                    val t = (progress * 2f).coerceIn(0f, 1f)
                    canvas.save()
                    canvas.translate(left, 0f)
                    cam.save()
                    cam.rotateX(-t * 90f)
                    cam.getMatrix(m)
                    cam.restore()
                    m.preTranslate(-cx, -cy)
                    m.postTranslate(cx, cy)
                    canvas.concat(m)
                    canvas.clipRect(0f, 0f, w.toFloat(), cy)
                    canvas.drawBitmap(oldBmp, 0f, 0f, null)
                    val shade = Paint().apply { color = Color.argb((115 * t).toInt(), 0, 0, 0) }
                    canvas.drawRect(0f, 0f, w.toFloat(), cy, shade)
                    canvas.restore()
                } else {
                    val t = ((progress - 0.5f) * 2f).coerceIn(0f, 1f)
                    canvas.save()
                    canvas.translate(left, 0f)
                    cam.save()
                    cam.rotateX((1f - t) * 90f)
                    cam.getMatrix(m)
                    cam.restore()
                    m.preTranslate(-cx, -cy)
                    m.postTranslate(cx, cy)
                    canvas.concat(m)
                    canvas.clipRect(0f, cy, w.toFloat(), h.toFloat())
                    canvas.drawBitmap(newBmp, 0f, 0f, null)
                    val shade = Paint().apply { color = Color.argb((90 * (1f - t)).toInt(), 0, 0, 0) }
                    canvas.drawRect(0f, cy, w.toFloat(), h.toFloat(), shade)
                    canvas.restore()
                }
            }

            if (settings.showDivider) {
                val hingeBmp = getCachedHingeBitmap(w, h, settings.dividerColor.toInt())
                canvas.drawBitmap(hingeBmp, left, 0f, null)
            }
        }

        private fun getCachedHingeBitmap(w: Int, h: Int, divCol: Int): Bitmap {
            val key = "hinge_${w}_${h}_${divCol}"
            cardBitmapCache[key]?.let { if (!it.isRecycled) return it }
            val bmp = createHingeRodBitmap(w, h, divCol)
            cardBitmapCache[key] = bmp
            return bmp
        }

        private fun buildBaseRemoteViews(
            context: Context,
            appWidgetId: Int,
            settings: ClockSettings,
            nextAlarm: String?
        ): RemoteViews {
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

            val bgArgb = applyAlpha(settings.appBgColor.toInt(), settings.widgetBgAlpha)
            val bgBmp = createRoundedRectBitmap(112, 72, (settings.cardCornerDp + 6) * 0.75f, bgArgb)
            views.setImageViewBitmap(R.id.widget_bg_image, bgBmp)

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

            return views
        }

        private fun updateWidgetFallback(
            context: Context,
            mgr: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle,
            settings: ClockSettings,
            nextAlarm: String?
        ) {
            val views = buildBaseRemoteViews(context, appWidgetId, settings, nextAlarm)
            val density = context.resources.displayMetrics.density

            views.setViewVisibility(R.id.widget_live_cards, View.GONE)
            views.setViewVisibility(R.id.widget_fallback_clocks, View.VISIBLE)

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
            val availH = (minHeightDp - 36 - settings.widgetPaddingDp * 2).coerceAtLeast(44)
            val availCardW = ((minWidthDp - settings.widgetPaddingDp * 2 - (cardsCount - 1) * settings.cardGapDp) / cardsCount).coerceAtLeast(40)

            val textSp = if (settings.autoDigitSize) {
                min(availH * 0.82f, availCardW * 0.72f).coerceIn(28f, 140f)
            } else {
                settings.widgetDigitSp.toFloat().coerceIn(24f, 160f)
            }

            val cardArgb = applyAlpha(settings.cardColor.toInt(), settings.cardAlpha)
            val digitArgb = settings.digitColor.toInt()
            val dividerArgb = settings.dividerColor.toInt()

            val cardW = 108
            val cardH = ((108f * availH / availCardW.toFloat()).toInt()).coerceIn(80, 152)
            val cornerPx = settings.cardCornerDp * (cardW / availCardW.toFloat())
            val cardBmp = createFlipCardPlateBitmap(cardW, cardH, cornerPx, cardArgb, settings.cardAlpha)
            val hingeBmp = createHingeRodBitmap(cardW, cardH, dividerArgb)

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
