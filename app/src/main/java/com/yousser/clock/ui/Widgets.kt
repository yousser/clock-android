package com.yousser.clock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

val Blue = Color(0xFF2F7DF6)
val Page = Color(0xFFF7F7F7)
val Ink = Color(0xFF000000)
val Muted = Color(0xFF8E8E93)
val Faint = Color(0xFFC4C4C4)
val CardBg = Color(0xFFFFFFFF)
val TrackOff = Color(0xFFE2E2E2)

/** Blue-or-grey pill switch. Checked: blue track, thumb on the left. */
@Composable
fun ClockSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .size(width = 56.dp, height = 32.dp)
            .clickable { onChange(!checked) }
    ) {
        val h = size.height
        drawRoundRect(
            color = if (checked) Blue else TrackOff,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2, h / 2)
        )
        val thumbX = if (checked) h / 2 else size.width - h / 2
        drawCircle(color = Color.White, radius = h / 2 - 3.dp.toPx(), center = Offset(thumbX, h / 2))
    }
}

/** Analog clock face drawn on a canvas: ticks, Western numerals, three hands. */
@Composable
fun AnalogClock(hour: Int, minute: Int, second: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2
        val c = center
        drawCircle(color = Color(0x1A000000), radius = r, center = Offset(c.x, c.y + 4.dp.toPx()))
        drawCircle(color = Color.White, radius = r, center = c)
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90)
            val outer = r * 0.94f
            val inner = if (i % 5 == 0) r * 0.82f else r * 0.89f
            val w = if (i % 5 == 0) 2.5.dp.toPx() else 1.dp.toPx()
            drawLine(
                color = Color(0xFF222222),
                start = Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                end = Offset(c.x + (cos(a) * outer).toFloat(), c.y + (sin(a) * outer).toFloat()),
                strokeWidth = w
            )
        }
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = r * 0.2f
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }
        val baseline = -(paint.ascent() + paint.descent()) / 2
        drawContext.canvas.nativeCanvas.apply {
            for (n in 1..12) {
                val a = Math.toRadians(n * 30.0 - 90)
                val x = c.x + (cos(a) * r * 0.66).toFloat()
                val y = c.y + (sin(a) * r * 0.66).toFloat() + baseline
                drawText(n.toString(), x, y, paint)
            }
        }
        fun hand(angleDeg: Double, length: Float, width: Float, color: Color, tail: Float = 0f) {
            val a = Math.toRadians(angleDeg)
            val end = Offset(c.x + (cos(a) * length).toFloat(), c.y + (sin(a) * length).toFloat())
            val back = Offset(c.x - (cos(a) * tail).toFloat(), c.y - (sin(a) * tail).toFloat())
            drawLine(color, back, end, strokeWidth = width, cap = StrokeCap.Round)
        }
        val hourAngle = ((hour % 12) + minute / 60.0) * 30 - 90
        val minuteAngle = (minute + second / 60.0) * 6 - 90
        val secondAngle = second * 6.0 - 90
        hand(hourAngle, r * 0.5f, 6.dp.toPx(), Color.Black)
        hand(minuteAngle, r * 0.74f, 4.dp.toPx(), Color.Black)
        hand(secondAngle, r * 0.8f, 2.dp.toPx(), Blue, tail = r * 0.22f)
        drawCircle(color = Blue, radius = 6.dp.toPx(), center = c)
        drawCircle(color = Color.White, radius = 3.dp.toPx(), center = c)
    }
}

/** Vertical wheel picker that snaps to the centre row. Values are indices into [items]. */
@Composable
fun WheelPicker(
    items: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 52.dp
) {
    val density = LocalDensity.current
    val itemPx = with(density) { itemHeight.toPx() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selected)
    val current by remember {
        derivedStateOf {
            val f = listState.firstVisibleItemIndex
            val off = listState.firstVisibleItemScrollOffset
            (f + if (off > itemPx / 2) 1 else 0).coerceIn(0, items.size - 1)
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) {
            if (listState.firstVisibleItemScrollOffset != 0) listState.animateScrollToItem(current)
            if (current != selected) onSelected(current)
        }
    }
    LaunchedEffect(selected) {
        if (current != selected && !listState.isScrollInProgress) listState.scrollToItem(selected)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.height(itemHeight * 5),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(items.size + 4) { idx ->
            if (idx < 2 || idx >= items.size + 2) {
                Spacer(Modifier.height(itemHeight).fillMaxWidth())
            } else {
                val v = idx - 2
                val isSel = v == current
                Box(
                    Modifier.height(itemHeight).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = items[v],
                        style = TextStyle(
                            fontSize = if (isSel) 40.sp else 24.sp,
                            fontWeight = if (isSel) FontWeight.Medium else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        ),
                        color = if (isSel) Ink else Faint
                    )
                }
            }
        }
    }
}

/** Rounded white card used for list rows. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .background(CardBg, RoundedCornerShape(18.dp))
    ) { content() }
}

/** Large round blue-on-white action button (play/pause), as in the design. */
@Composable
fun PillButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .size(width = 176.dp, height = 64.dp)
            .background(CardBg, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Small round white button (lap, reset, add). */
@Composable
fun RoundButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .size(64.dp)
            .background(CardBg, RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Glyphs drawn with canvas so they match the design without extra icon assets. */
@Composable
fun Glyph(kind: String, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        when (kind) {
            "alarm" -> {
                drawCircle(color, radius = w * 0.4f, center = center)
                drawCircle(Color.White, radius = w * 0.3f, center = center)
                drawLine(color, center, Offset(center.x, center.y - w * 0.2f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, center, Offset(center.x + w * 0.14f, center.y + w * 0.06f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.02f, h * 0.2f), Offset(w * 0.18f, h * 0.04f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.98f, h * 0.2f), Offset(w * 0.82f, h * 0.04f), strokeWidth = stroke * 1.2f, cap = StrokeCap.Round)
            }
            "world" -> {
                drawCircle(color, radius = w * 0.46f, center = center)
                drawLine(Color.White, center, Offset(center.x, center.y - w * 0.26f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(Color.White, center, Offset(center.x + w * 0.2f, center.y + w * 0.1f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "stopwatch" -> {
                drawCircle(color, radius = w * 0.4f, center = Offset(center.x, center.y + w * 0.06f))
                drawRect(color, Offset(w * 0.4f, 0f), Size(w * 0.2f, w * 0.14f))
                drawLine(Color.White, Offset(center.x, center.y + w * 0.06f), Offset(center.x, center.y - w * 0.1f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "timer" -> {
                val p = Path().apply {
                    moveTo(w * 0.2f, h * 0.06f)
                    lineTo(w * 0.8f, h * 0.06f)
                    lineTo(w * 0.5f, h * 0.5f)
                    lineTo(w * 0.8f, h * 0.94f)
                    lineTo(w * 0.2f, h * 0.94f)
                    lineTo(w * 0.5f, h * 0.5f)
                    close()
                }
                drawPath(p, color)
            }
            "play" -> {
                val p = Path().apply {
                    moveTo(w * 0.3f, h * 0.2f)
                    lineTo(w * 0.85f, h * 0.5f)
                    lineTo(w * 0.3f, h * 0.8f)
                    close()
                }
                drawPath(p, color)
            }
            "pause" -> {
                drawRoundRect(color, Offset(w * 0.28f, h * 0.22f), Size(w * 0.16f, h * 0.56f), androidx.compose.ui.geometry.CornerRadius(3f))
                drawRoundRect(color, Offset(w * 0.56f, h * 0.22f), Size(w * 0.16f, h * 0.56f), androidx.compose.ui.geometry.CornerRadius(3f))
            }
            "plus" -> {
                drawLine(color, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.85f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.15f, h * 0.5f), Offset(w * 0.85f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "close" -> {
                drawLine(color, Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "check" -> {
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.52f)
                    lineTo(w * 0.4f, h * 0.8f)
                    lineTo(w * 0.88f, h * 0.2f)
                }
                drawPath(p, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
            "dots" -> {
                for (i in 0 until 3) drawCircle(color, radius = w * 0.07f, center = Offset(center.x, h * (0.2f + i * 0.3f)))
            }
            "back" -> {
                drawLine(color, Offset(w * 0.8f, h * 0.5f), Offset(w * 0.2f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.5f, h * 0.2f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.2f, h * 0.5f), Offset(w * 0.5f, h * 0.8f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            "chevron" -> {
                drawLine(color, Offset(w * 0.6f, h * 0.2f), Offset(w * 0.3f, h * 0.5f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.3f, h * 0.5f), Offset(w * 0.6f, h * 0.8f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
    }
}

