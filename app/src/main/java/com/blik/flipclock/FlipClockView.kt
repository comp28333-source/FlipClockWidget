package com.blik.flipclock

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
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

private val TopHalfShape = GenericShape { size, _ ->
    addRect(Rect(0f, 0f, size.width, size.height / 2f))
}

private val BottomHalfShape = GenericShape { size, _ ->
    addRect(Rect(0f, size.height / 2f, size.width, size.height))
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
                FlipCard(
                    value = hourStr,
                    cardSize = cardSide,
                    fontSize = fontSize,
                    settings = settings
                )
                FlipCard(
                    value = minStr,
                    cardSize = cardSide,
                    fontSize = fontSize,
                    settings = settings
                )
                if (settings.showSeconds) {
                    FlipCard(
                        value = secStr,
                        cardSize = cardSide,
                        fontSize = fontSize,
                        settings = settings
                    )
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
            anim.animateTo(1f, animationSpec = tween(durationMillis = 320))
            prevValue = currentValue
        }
    }

    val progress = anim.value
    val cardColor = Color(settings.cardColor).copy(alpha = settings.cardAlpha.coerceIn(0.15f, 1f))
    val digitColor = Color(settings.digitColor)
    val dividerColor = Color(settings.dividerColor)
    val shape = RoundedCornerShape(settings.cardCornerDp.dp)
    val camDist = with(LocalDensity.current) { 14f * density }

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
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(TopHalfShape)
                .background(cardColor),
            contentAlignment = Alignment.Center
        ) {
            Text(text = currentValue, style = textStyle, maxLines = 1)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(BottomHalfShape)
                .background(cardColor),
            contentAlignment = Alignment.Center
        ) {
            Text(text = if (progress < 1f) prevValue else currentValue, style = textStyle, maxLines = 1)
        }

        if (progress < 0.5f) {
            val angle = -(progress * 2f) * 90f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = camDist
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .clip(TopHalfShape)
                    .background(cardColor),
                contentAlignment = Alignment.Center
            ) {
                Text(text = prevValue, style = textStyle, maxLines = 1)
            }
        }

        if (progress in 0.5f..0.999f) {
            val angle = (1f - (progress - 0.5f) * 2f) * 90f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = camDist
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .clip(BottomHalfShape)
                    .background(cardColor),
                contentAlignment = Alignment.Center
            ) {
                Text(text = currentValue, style = textStyle, maxLines = 1)
            }
        }

        if (settings.showDivider) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(dividerColor)
                    .align(Alignment.Center)
            )
        }
    }
}
