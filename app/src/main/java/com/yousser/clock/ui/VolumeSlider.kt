package com.yousser.clock.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.roundToInt

private const val TAG = "VolumeSlider"

/**
 * Ring volume slider drawn by hand: track, fill and thumb in one View. Every position comes from
 * [SliderGeometry] with the one explicit [rtl] flag, so the fill and the thumb cannot disagree.
 * A plain View is not mirrored by the framework, unlike a SeekBar's progress drawable.
 * Progress runs 0..[maxProgress]; the caller turns it into the stored volume.
 */
class VolumeSlider(
    ctx: Context,
    private val languageRtl: Boolean,
    initial: Int,
    description: String,
    private val onUserChange: (Int) -> Unit,
) : View(ctx) {
    private val maxProgress = 90
    private var progress = initial.coerceIn(0, maxProgress)

    // Track ends sit this far in from each edge, so the thumb and its shadow are not clipped.
    private val edge = ctx.dpF(15f)
    private val trackRadius = ctx.dpF(3f)
    private val trackHeight = ctx.dpF(6f)
    private val discRadius = ctx.dpF(11f)
    private val ringWidth = ctx.dpF(2f)
    private val shadowBlur = ctx.dpF(4f)
    private val shadowDrop = ctx.dpF(1f)

    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = TrackOff }
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Blue }
    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
        setShadowLayer(shadowBlur, 0f, shadowDrop, 0x66000000)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
        color = if (Theme.dark) BlueText else Blue
    }
    private val trackRect = RectF()
    private val fillRect = RectF()

    /**
     * The one direction flag used for drawing and touch: right-to-left when the chosen language is
     * right-to-left or when this view resolves to right-to-left layout.
     */
    private val rtl: Boolean
        get() = languageRtl || layoutDirection == LAYOUT_DIRECTION_RTL

    init {
        // The shadow blur needs a software layer to draw reliably on every device.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isFocusable = true
        contentDescription = description
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        Log.i(TAG, "slider direction: rtl=$rtl languageRtl=$languageRtl layoutRtl=${layoutDirection == LAYOUT_DIRECTION_RTL}")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val f = progress / maxProgress.toFloat()
        val left = edge
        val right = width - edge
        val cy = height / 2f

        trackRect.set(left, cy - trackHeight / 2, right, cy + trackHeight / 2)
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, offPaint)

        val (fillStart, fillEnd) = SliderGeometry.fillSpan(f, left, right, rtl)
        if (fillEnd - fillStart > 0f) {
            fillRect.set(fillStart, trackRect.top, fillEnd, trackRect.bottom)
            canvas.drawRoundRect(fillRect, trackRadius, trackRadius, onPaint)
        }

        val cx = SliderGeometry.thumbX(f, left, right, rtl)
        canvas.drawCircle(cx, cy, discRadius, discPaint)
        canvas.drawCircle(cx, cy, discRadius - ringWidth / 2, ringPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                setFromX(event.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                setFromX(event.x)
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun setFromX(x: Float) {
        val f = SliderGeometry.fractionForX(x, edge, width - edge, rtl)
        setProgressValue((f * maxProgress).roundToInt(), fromUser = true)
    }

    private fun setProgressValue(value: Int, fromUser: Boolean) {
        val next = value.coerceIn(0, maxProgress)
        if (next == progress) return
        progress = next
        invalidate()
        if (fromUser) onUserChange(next)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        // Reported as a SeekBar so screen readers use the same slider controls.
        info.className = "android.widget.SeekBar"
        info.setRangeInfo(
            AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,
                0f,
                maxProgress.toFloat(),
                progress.toFloat(),
            ),
        )
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        if (super.performAccessibilityAction(action, arguments)) return true
        val changed = when (action) {
            AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id -> {
                val value = arguments?.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE) ?: return false
                setProgressValue(value.roundToInt(), fromUser = true)
                true
            }
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> {
                setProgressValue(progress + 1, fromUser = true)
                true
            }
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> {
                setProgressValue(progress - 1, fromUser = true)
                true
            }
            else -> false
        }
        if (changed) sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED)
        return changed
    }
}
