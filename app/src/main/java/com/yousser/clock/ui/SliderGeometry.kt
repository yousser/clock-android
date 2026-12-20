package com.yousser.clock.ui

/**
 * Where the ring volume slider draws its thumb and its fill, and which fraction a touch selects.
 * Plain arithmetic with no Android types, so the right-to-left mapping can be unit tested.
 * Right-to-left: the minimum sits at the right edge and the fill runs from the right edge to the thumb.
 * Left-to-right: the minimum sits at the left edge and the fill runs from the left edge to the thumb.
 */
object SliderGeometry {
    /** x of the thumb centre on a track from [left] to [right]; [fraction] 0 is the minimum, 1 the maximum. */
    fun thumbX(fraction: Float, left: Float, right: Float, rtl: Boolean): Float {
        val f = fraction.coerceIn(0f, 1f)
        return if (rtl) right - (right - left) * f else left + (right - left) * f
    }

    /** The filled part as an x range: it starts at the track's start edge and ends under the thumb centre. */
    fun fillSpan(fraction: Float, left: Float, right: Float, rtl: Boolean): Pair<Float, Float> {
        val x = thumbX(fraction, left, right, rtl)
        return if (rtl) Pair(x, right) else Pair(left, x)
    }

    /** The fraction (0..1) a touch at [x] selects on the same track. */
    fun fractionForX(x: Float, left: Float, right: Float, rtl: Boolean): Float {
        val width = right - left
        if (width <= 0f) return 0f
        val f = if (rtl) (right - x) / width else (x - left) / width
        return f.coerceIn(0f, 1f)
    }
}
