package com.yousser.clock.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.SeekBar
import android.widget.TextView
import com.yousser.clock.R
import kotlin.math.cos
import kotlin.math.sin

/** Follows the system light/dark setting. Set from MainActivity when the screen is created. */
object Theme {
    var dark = false
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

/** Blue for filled shapes (switch track, selected chip, buttons). White text on it is 4.8:1. */
val Blue: Int get() = 0xFF1F6FE0.toInt()
/** Blue for text and icons on the page. At least 4.5:1 on the page and card colours in both themes. */
val BlueText: Int get() = if (Theme.dark) 0xFF4A90FF.toInt() else 0xFF1F6FE0.toInt()
/** Red for text and icons. At least 4.5:1 on the page and card colours in both themes. */
val Red: Int get() = if (Theme.dark) 0xFFFF6961.toInt() else 0xFFB3261E.toInt()
val Page: Int get() = if (Theme.dark) 0xFF000000.toInt() else 0xFFF7F7F7.toInt()
val Ink: Int get() = if (Theme.dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
/** Secondary text. At least 4.5:1 on the page and card colours in both themes. */
val Muted: Int get() = if (Theme.dark) 0xFF9A9AA0.toInt() else 0xFF6E6E73.toInt()
/** Disabled items and outlines of unselected circles. Meets the 3:1 rule for graphics. Not used for reading text. */
val Faint: Int get() = if (Theme.dark) 0xFF6E6E73.toInt() else 0xFF8A8A8F.toInt()
val CardBg: Int get() = if (Theme.dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
/** Off switch track and slider background. Meets the 3:1 rule against the page. */
val TrackOff: Int get() = if (Theme.dark) 0xFF6E6E73.toInt() else 0xFF8A8A8F.toInt()
val Divider: Int get() = if (Theme.dark) 0xFF2C2C2E.toInt() else 0xFFE5E5E5.toInt()

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpF(v: Float): Float = v * resources.displayMetrics.density

/** Text view. Start alignment follows the layout direction, so Arabic text starts at the right edge. */
fun Context.label(text: String, sp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(color)
    if (bold) typeface = Typeface.DEFAULT_BOLD
    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
}

fun Context.centred(text: String, sp: Float, color: Int, bold: Boolean = false): TextView =
    label(text, sp, color, bold).apply {
        textAlignment = View.TEXT_ALIGNMENT_CENTER
        gravity = Gravity.CENTER
    }

fun rounded(color: Int, radiusPx: Float): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusPx
}

fun Context.roundedDp(color: Int, radiusDp: Int): GradientDrawable = rounded(color, dpF(radiusDp.toFloat()))

fun circle(color: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
}

/**
 * Slider track: a 6dp bar, grey for the unfilled part and blue for the filled part.
 * The fill starts at the track's start edge (left in LTR, right in RTL) and ends under the
 * centre of the SeekBar's thumb. The direction comes from the SeekBar's own resolved layout
 * direction, not from the device locale or from this drawable's layout direction, so the
 * fill always agrees with the thumb. The thumb centre is read from the thumb bounds at draw
 * time; before the first layout it falls back to the progress level.
 */
class SliderTrack(ctx: Context, private val seekBar: SeekBar) : Drawable() {
    private val radius = ctx.dpF(3f)
    private val barHeight = ctx.dpF(6f)
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = TrackOff }
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Blue }
    private val barRect = RectF()
    private val fillRect = RectF()
    private var fraction = 0f

    override fun onBoundsChange(bounds: Rect) {
        val top = bounds.centerY() - barHeight / 2f
        barRect.set(bounds.left.toFloat(), top, bounds.right.toFloat(), top + barHeight)
        invalidateSelf()
    }

    override fun onLevelChange(level: Int): Boolean {
        val next = (level / 10000f).coerceIn(0f, 1f)
        if (next == fraction) return false
        fraction = next
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(barRect, radius, radius, offPaint)
        val rtl = seekBar.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val thumbBounds = seekBar.thumb?.bounds
        val thumbX = if (thumbBounds != null && !thumbBounds.isEmpty) {
            thumbBounds.exactCenterX()
        } else {
            // Not laid out yet: the same position the thumb will take, from the progress level.
            if (rtl) barRect.right - barRect.width() * fraction else barRect.left + barRect.width() * fraction
        }
        fillRect.set(barRect)
        if (rtl) {
            fillRect.left = thumbX.coerceIn(barRect.left, barRect.right)
        } else {
            fillRect.right = thumbX.coerceIn(barRect.left, barRect.right)
        }
        if (fillRect.width() <= 0f) return
        canvas.drawRoundRect(fillRect, radius, radius, onPaint)
    }

    override fun getIntrinsicHeight(): Int = barHeight.toInt()

    override fun setAlpha(alpha: Int) {
        offPaint.alpha = alpha
        onPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        offPaint.colorFilter = colorFilter
        onPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Slider thumb: a white 22dp disc with a 2dp accent ring and a soft shadow under it.
 * Drawn by hand because a SeekBar thumb gets no elevation of its own. The drawable is
 * bigger than the disc by the shadow margin, so the shadow is not clipped.
 */
class SliderThumb(ctx: Context) : Drawable() {
    private val discRadius = ctx.dpF(11f)
    private val ringWidth = ctx.dpF(2f)
    private val shadowSpread = ctx.dpF(4f)
    private val shadowDrop = ctx.dpF(1f)
    private val side = ((discRadius + shadowSpread + shadowDrop) * 2).toInt()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
        color = if (Theme.dark) BlueText else Blue
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val outer = discRadius + shadowSpread
        // Dark shadow fading out from the disc edge to the outer radius.
        shadow.shader = RadialGradient(
            bounds.exactCenterX(), bounds.exactCenterY() + shadowDrop, outer,
            intArrayOf(0x66000000, 0x66000000, 0x00000000),
            floatArrayOf(0f, discRadius / outer, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    override fun draw(canvas: Canvas) {
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        canvas.drawCircle(cx, cy + shadowDrop, discRadius + shadowSpread, shadow)
        canvas.drawCircle(cx, cy, discRadius, fill)
        canvas.drawCircle(cx, cy, discRadius - ringWidth / 2, ring)
    }

    override fun getIntrinsicWidth(): Int = side
    override fun getIntrinsicHeight(): Int = side
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
        ring.alpha = alpha
        shadow.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
        ring.colorFilter = colorFilter
        shadow.colorFilter = colorFilter
    }
}

/** Linear layout parameters in dp. */
fun Context.llp(
    w: Int = WRAP,
    h: Int = WRAP,
    weight: Float = 0f,
    gravity: Int = Gravity.NO_GRAVITY,
    l: Int = 0,
    t: Int = 0,
    r: Int = 0,
    b: Int = 0
): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(
        if (w < 0) w else dp(w),
        if (h < 0) h else dp(h),
        weight
    )
    // Without a gravity the parent's gravity applies (centring in a centred row). Setting 0 would pin the child to the start edge.
    if (gravity != Gravity.NO_GRAVITY) p.gravity = gravity
    p.setMargins(dp(l), dp(t), dp(r), dp(b))
    return p
}

/** Frame layout parameters in dp. */
fun Context.flp(
    w: Int = WRAP,
    h: Int = WRAP,
    gravity: Int = Gravity.NO_GRAVITY,
    l: Int = 0,
    t: Int = 0,
    r: Int = 0,
    b: Int = 0
): FrameLayout.LayoutParams {
    val p = FrameLayout.LayoutParams(
        if (w < 0) w else dp(w),
        if (h < 0) h else dp(h)
    )
    if (gravity != Gravity.NO_GRAVITY) p.gravity = gravity
    p.setMargins(dp(l), dp(t), dp(r), dp(b))
    return p
}

/** Ripple-free press feedback that keeps the view's own background. */
fun View.onTap(onClick: () -> Unit) {
    setOnClickListener { onClick() }
    isClickable = true
    val tv = TypedValue()
    if (context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)) {
        foreground = context.getDrawable(tv.resourceId)
    }
}

/** Press feedback for a round or pill button: a ripple clipped to a rounded shape of [radiusDp] (half the height for a circle). */
fun View.onTapRounded(radiusDp: Int, onClick: () -> Unit) {
    setOnClickListener { onClick() }
    isClickable = true
    val tint = ColorStateList.valueOf(if (Theme.dark) 0x40FFFFFF.toInt() else 0x40000000.toInt())
    foreground = RippleDrawable(tint, null, rounded(Color.WHITE, context.dpF(radiusDp.toFloat())))
}

fun Context.vStack(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

fun Context.hStack(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

/** Rounded card used for list rows. */
fun Context.card(): LinearLayout = vStack().apply {
    background = roundedDp(CardBg, 18)
    clipToOutline = true
}

/** Thin horizontal line. */
fun Context.thinDivider(): View = View(this).apply {
    setBackgroundColor(Divider)
    layoutParams = llp(MATCH, 1)
}

/**
 * Blue-or-grey pill switch. Checked: blue track, thumb on the left.
 * The view is 56x48 dp so the touch target is at least 48dp tall; the 32dp track is drawn in the middle.
 */
class SwitchView(context: Context, private val onChange: (Boolean) -> Unit) : View(context) {
    var checked = false
        private set
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }

    init {
        isClickable = true
        setOnClickListener {
            checked = !checked
            invalidate()
            onChange(checked)
        }
    }

    fun setState(value: Boolean) {
        checked = value
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(56), context.dp(48))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = context.dpF(32f)
        val top = (height - h) / 2f
        val mid = height / 2f
        track.color = if (checked) Blue else TrackOff
        canvas.drawRoundRect(0f, top, w, top + h, h / 2, h / 2, track)
        val cx = if (checked) h / 2 else w - h / 2
        canvas.drawCircle(cx, mid, h / 2 - context.dpF(3f), thumb)
    }
}

/** Analog clock face: ticks, Western numerals, three hands. */
class AnalogView(context: Context) : View(context) {
    private var hour = 0
    private var minute = 0
    private var second = 0
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val numerals = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    fun setTime(h: Int, m: Int, s: Int) {
        hour = h
        minute = m
        second = s
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f
        val cx = width / 2f
        val cy = height / 2f
        val d = context.dpF(1f)
        fill.color = 0x1A000000
        canvas.drawCircle(cx, cy + 4 * d, r, fill)
        fill.color = CardBg
        canvas.drawCircle(cx, cy, r, fill)
        line.color = Ink
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90)
            val outer = r * 0.94f
            val inner = if (i % 5 == 0) r * 0.82f else r * 0.89f
            line.strokeWidth = if (i % 5 == 0) 2.5f * d else d
            canvas.drawLine(
                cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat(),
                cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat(), line
            )
        }
        numerals.color = Ink
        numerals.textSize = r * 0.2f
        val baseline = -(numerals.ascent() + numerals.descent()) / 2
        for (n in 1..12) {
            val a = Math.toRadians(n * 30.0 - 90)
            val x = cx + (cos(a) * r * 0.66).toFloat()
            val y = cy + (sin(a) * r * 0.66).toFloat() + baseline
            canvas.drawText(n.toString(), x, y, numerals)
        }
        fun hand(angleDeg: Double, length: Float, width: Float, color: Int, tail: Float = 0f) {
            val a = Math.toRadians(angleDeg)
            line.color = color
            line.strokeWidth = width
            canvas.drawLine(
                cx - (cos(a) * tail).toFloat(), cy - (sin(a) * tail).toFloat(),
                cx + (cos(a) * length).toFloat(), cy + (sin(a) * length).toFloat(), line
            )
        }
        val hourAngle = ((hour % 12) + minute / 60.0) * 30 - 90
        val minuteAngle = (minute + second / 60.0) * 6 - 90
        val secondAngle = second * 6.0 - 90
        hand(hourAngle, r * 0.5f, 6 * d, Ink)
        hand(minuteAngle, r * 0.74f, 4 * d, Ink)
        hand(secondAngle, r * 0.8f, 2 * d, Blue, tail = r * 0.22f)
        fill.color = Blue
        canvas.drawCircle(cx, cy, 6 * d, fill)
        fill.color = CardBg
        canvas.drawCircle(cx, cy, 3 * d, fill)
    }
}

/**
 * Wheel for picking a number from [items] (index based). Uses the platform number picker.
 * Calls [onSelected] with the index whenever the member moves it, and plays the wheel tick.
 */
fun Context.wheel(items: List<String>, selected: Int, widthDp: Int, onSelected: (Int) -> Unit): NumberPicker {
    val picker = NumberPicker(this)
    picker.minValue = 0
    picker.maxValue = items.size - 1
    picker.wrapSelectorWheel = false
    picker.displayedValues = items.toTypedArray()
    picker.value = clampIndex(selected, items.size)
    picker.layoutParams = llp(widthDp, WRAP)
    val ticker = WheelTicker(picker, this)
    picker.setOnValueChangedListener { _, _, new ->
        ticker.tick()
        onSelected(new)
    }
    return picker
}

fun glyphRes(kind: String, filled: Boolean): Int = when (kind) {
    "alarm" -> if (filled) R.drawable.ic_glyph_alarm_filled else R.drawable.ic_glyph_alarm
    "world" -> if (filled) R.drawable.ic_glyph_world_filled else R.drawable.ic_glyph_world
    "stopwatch" -> if (filled) R.drawable.ic_glyph_stopwatch_filled else R.drawable.ic_glyph_stopwatch
    "timer" -> if (filled) R.drawable.ic_glyph_timer_filled else R.drawable.ic_glyph_timer
    "play" -> if (filled) R.drawable.ic_glyph_play_filled else R.drawable.ic_glyph_play
    "pause" -> if (filled) R.drawable.ic_glyph_pause_filled else R.drawable.ic_glyph_pause
    "plus" -> R.drawable.ic_glyph_plus
    "close" -> R.drawable.ic_glyph_close
    "check" -> R.drawable.ic_glyph_check
    "dots" -> R.drawable.ic_glyph_dots
    "back" -> R.drawable.ic_glyph_back
    "chevron" -> R.drawable.ic_glyph_chevron
    "selector" -> R.drawable.ic_glyph_selector
    "lap" -> R.drawable.ic_glyph_lap
    "reset" -> R.drawable.ic_glyph_reset
    "trash" -> R.drawable.ic_glyph_trash
    else -> 0
}

/** Vector glyph tinted to [color], [sizeDp] square. */
fun Context.glyph(kind: String, color: Int, sizeDp: Int, filled: Boolean = false): ImageView {
    val view = ImageView(this)
    val res = glyphRes(kind, filled)
    if (res != 0) view.setImageResource(res)
    view.setColorFilter(color)
    view.scaleType = ImageView.ScaleType.FIT_CENTER
    view.contentDescription = null
    return view.also { it.layoutParams = llp(sizeDp, sizeDp) }
}

/** Round icon button (48dp touch target) with a glyph inside. */
fun Context.iconButton(kind: String, color: Int, description: String, onClick: () -> Unit): FrameLayout {
    val box = FrameLayout(this)
    box.layoutParams = llp(48, 48)
    box.addView(glyph(kind, color, 22).also { it.layoutParams = flp(22, 22, Gravity.CENTER) })
    box.contentDescription = description
    box.onTapRounded(24, onClick)
    return box
}

/** Large round pill button (play/pause). */
fun Context.pillButton(onClick: () -> Unit): FrameLayout = FrameLayout(this).apply {
    background = roundedDp(CardBg, 50)
    layoutParams = llp(176, 64)
    onTapRounded(32, onClick)
}

/** Small round white button (lap, reset, add). */
fun Context.roundButton(onClick: () -> Unit): FrameLayout = FrameLayout(this).apply {
    background = roundedDp(CardBg, 50)
    layoutParams = llp(64, 64)
    onTapRounded(32, onClick)
}
