package com.blik.flipclock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun topHalfRoundedShape(cornerPx: Float) = GenericShape { size, _ ->
    val r = cornerPx.coerceIn(0f, minOf(size.width, size.height / 2f))
    addRoundRect(
        RoundRect(
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height / 2f,
            topLeftCornerRadius = CornerRadius(r, r),
            topRightCornerRadius = CornerRadius(r, r),
            bottomLeftCornerRadius = CornerRadius.Zero,
            bottomRightCornerRadius = CornerRadius.Zero
        )
    )
}

private fun bottomHalfRoundedShape(cornerPx: Float) = GenericShape { size, _ ->
    val r = cornerPx.coerceIn(0f, minOf(size.width, size.height / 2f))
    addRoundRect(
        RoundRect(
            left = 0f,
            top = size.height / 2f,
            right = size.width,
            bottom = size.height,
            topLeftCornerRadius = CornerRadius.Zero,
            topRightCornerRadius = CornerRadius.Zero,
            bottomLeftCornerRadius = CornerRadius(r, r),
            bottomRightCornerRadius = CornerRadius(r, r)
        )
    )
}

@Composable
fun FlipClockDisplay(
    settings: ClockSettings,
    nextAlarmText: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val msToNextSec = 1000L - (System.currentTimeMillis() % 1000L)
            delay(msToNextSec.coerceIn(50L, 1000L))
        }
    }

    val hourVal = if (settings.use24Hour) now.hour else ((now.hour % 12).let { if (it == 0) 12 else it })
    val hourStr = String.format(Locale.US, "%02d", hourVal)
    val minStr = String.format(Locale.US, "%02d", now.minute)
    val secStr = String.format(Locale.US, "%02d", now.second)

    val dateStr = remember(now.toLocalDate(), settings.dateFormat) {
        runCatching {
            now.format(DateTimeFormatter.ofPattern(settings.dateFormat.pattern, Locale.getDefault()))
        }.getOrDefault("")
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else Modifier

    BoxWithConstraints(
        modifier = modifier.then(clickMod),
        contentAlignment = Alignment.Center
    ) {
        val cards = if (settings.showSeconds) 3 else 2
        val gap = if (compact) (settings.cardGapDp * 0.8f).dp else settings.cardGapDp.dp
        val maxCardW = (maxWidth - gap * (cards - 1) - 16.dp) / cards
        val maxCardH = if (compact) 118.dp else (maxHeight * 0.68f).coerceIn(100.dp, 280.dp)
        val cardSide = minOf(maxCardW, maxCardH).coerceIn(64.dp, 260.dp)
        val fontSize = if (compact) {
            val ratio = (settings.widgetDigitSp / 72f).coerceIn(0.6f, 1.3f)
            (cardSide.value * 0.72f * ratio).coerceIn(28f, cardSide.value * 0.88f).sp
        } else {
            val ratio = if (settings.autoDigitSize) 1.0f else (settings.widgetDigitSp / 72f).coerceIn(0.55f, 1.45f)
            (cardSide.value * 0.72f * ratio).coerceIn(32f, cardSide.value * 0.92f).sp
        }
        val dateFontSize = settings.dateSizeSp.coerceIn(10, if (compact) 20 else 32).sp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (settings.datePosition == DatePosition.TOP && dateStr.isNotEmpty()) {
                Text(
                    text = dateStr,
                    color = Color(settings.dateColor),
                    fontSize = dateFontSize,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlipCard(value = hourStr, cardSize = cardSide, fontSize = fontSize, settings = settings)
                FlipCard(value = minStr, cardSize = cardSide, fontSize = fontSize, settings = settings)
                if (settings.showSeconds) {
                    FlipCard(value = secStr, cardSize = cardSide, fontSize = fontSize, settings = settings)
                }
            }

            val showBottomDate = settings.datePosition == DatePosition.BOTTOM && dateStr.isNotEmpty()
            val showAlarm = settings.showAlarmBadge && nextAlarmText != null
            if (showBottomDate || showAlarm) {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showBottomDate) {
                        Text(
                            text = dateStr,
                            color = Color(settings.dateColor),
                            fontSize = dateFontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (showAlarm) {
                        Text(
                            text = "⏰ $nextAlarmText",
                            color = Color(settings.accentColor),
                            fontSize = dateFontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlipCard(
    value: String,
    cardSize: Dp,
    fontSize: TextUnit,
    settings: ClockSettings
) {
    var prevValue by remember { mutableStateOf(value) }
    var currentValue by remember { mutableStateOf(value) }
    val anim = remember { Animatable(1f) }

    LaunchedEffect(value) {
        if (value != currentValue) {
            prevValue = currentValue
            currentValue = value
            anim.snapTo(0f)
            anim.animateTo(1f, animationSpec = tween(durationMillis = 360))
            prevValue = currentValue
        }
    }

    val progress = anim.value
    val isFlipping = progress < 1f && prevValue != currentValue
    val densityObj = LocalDensity.current
    val cornerPx = with(densityObj) { settings.cardCornerDp.dp.toPx() }
    val camDist = 18f * densityObj.density
    val topShape = remember(cornerPx) { topHalfRoundedShape(cornerPx) }
    val bottomShape = remember(cornerPx) { bottomHalfRoundedShape(cornerPx) }

    val cardColor = Color(settings.cardColor).copy(alpha = settings.cardAlpha.coerceIn(0.15f, 1f))
    val topBrush = Brush.verticalGradient(
        colors = listOf(cardColor, cardColor.copy(alpha = cardColor.alpha * 0.94f))
    )
    val bottomColorDark = cardColor.copy(
        red = cardColor.red * 0.85f,
        green = cardColor.green * 0.85f,
        blue = cardColor.blue * 0.85f
    )
    val bottomBrush = Brush.verticalGradient(
        colors = listOf(cardColor, bottomColorDark)
    )
    val digitColor = Color(settings.digitColor)

    val textStyle = TextStyle(
        color = digitColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        fontFamily = if (settings.condensedDigits) FontFamily.SansSerif else FontFamily.Default,
        letterSpacing = if (settings.condensedDigits) (-2).sp else 0.sp,
        fontFeatureSettings = "tnum",
        textAlign = TextAlign.Center
    )

    Box(
        modifier = Modifier
            .size(width = cardSize, height = cardSize * 1.06f)
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.12f * settings.cardAlpha),
                shape = RoundedCornerShape(settings.cardCornerDp.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        // Static top half: new value
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = topShape
                    clip = true
                }
                .background(topBrush),
            contentAlignment = Alignment.Center
        ) {
            Text(text = currentValue, style = textStyle, maxLines = 1)
        }

        // Static bottom half: previous value while flipping, then currentValue
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = bottomShape
                    clip = true
                }
                .background(bottomBrush),
            contentAlignment = Alignment.Center
        ) {
            Text(text = if (isFlipping) prevValue else currentValue, style = textStyle, maxLines = 1)
        }

        // Top flap folding down (0..0.5)
        if (isFlipping && progress < 0.5f) {
            val t = (progress * 2f).coerceIn(0f, 1f)
            val angle = -t * 90f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = camDist
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        shape = topShape
                        clip = true
                    }
                    .background(topBrush),
                contentAlignment = Alignment.Center
            ) {
                Text(text = prevValue, style = textStyle, maxLines = 1)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f * t))
                )
            }
        }

        // Bottom flap unfolding from center down (0.5..1.0)
        if (isFlipping && progress >= 0.5f) {
            val t = ((progress - 0.5f) * 2f).coerceIn(0f, 1f)
            val angle = (1f - t) * 90f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = camDist
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        shape = bottomShape
                        clip = true
                    }
                    .background(bottomBrush),
                contentAlignment = Alignment.Center
            ) {
                Text(text = currentValue, style = textStyle, maxLines = 1)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f * (1f - t)))
                )
            }
        }

        // Sleek 3D metallic hinge rod & side clamps
        if (settings.showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.Center)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFA1A7B3).copy(alpha = 0.6f),
                                Color(settings.dividerColor)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 6.dp, height = 14.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF9CA3AF), Color(0xFF1F242D))),
                        RoundedCornerShape(2.dp)
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 6.dp, height = 14.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF9CA3AF), Color(0xFF1F242D))),
                        RoundedCornerShape(2.dp)
                    )
            )
        }
    }
}
