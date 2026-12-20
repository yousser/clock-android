package com.yousser.clock.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SliderGeometryTest {
    @Test
    fun rightToLeftMinimumSitsAtTheRightEdge() {
        assertEquals(100f, SliderGeometry.thumbX(0f, 0f, 100f, rtl = true), 0.001f)
    }

    @Test
    fun rightToLeftMaximumSitsAtTheLeftEdge() {
        assertEquals(0f, SliderGeometry.thumbX(1f, 0f, 100f, rtl = true), 0.001f)
    }

    @Test
    fun rightToLeftFillRunsFromTheRightEdgeToTheThumbCentre() {
        val (start, end) = SliderGeometry.fillSpan(0.25f, 0f, 100f, rtl = true)
        assertEquals(75f, start, 0.001f)
        assertEquals(100f, end, 0.001f)
    }

    @Test
    fun rightToLeftMinimumHasNoFill() {
        val (start, end) = SliderGeometry.fillSpan(0f, 0f, 100f, rtl = true)
        assertEquals(end, start, 0.001f)
    }

    @Test
    fun leftToRightFillRunsFromTheLeftEdgeToTheThumbCentre() {
        assertEquals(25f, SliderGeometry.thumbX(0.25f, 0f, 100f, rtl = false), 0.001f)
        val (start, end) = SliderGeometry.fillSpan(0.25f, 0f, 100f, rtl = false)
        assertEquals(0f, start, 0.001f)
        assertEquals(25f, end, 0.001f)
    }

    @Test
    fun touchSelectsTheFractionUnderTheFingerInBothDirections() {
        assertEquals(0.25f, SliderGeometry.fractionForX(75f, 0f, 100f, rtl = true), 0.001f)
        assertEquals(0.25f, SliderGeometry.fractionForX(25f, 0f, 100f, rtl = false), 0.001f)
        for (rtl in listOf(true, false)) {
            val x = SliderGeometry.thumbX(0.6f, 10f, 90f, rtl)
            assertEquals(0.6f, SliderGeometry.fractionForX(x, 10f, 90f, rtl), 0.001f)
        }
    }

    @Test
    fun valuesOutsideTheTrackAreClamped() {
        assertEquals(1f, SliderGeometry.fractionForX(-50f, 0f, 100f, rtl = false), 0.001f)
        assertEquals(0f, SliderGeometry.fractionForX(250f, 0f, 100f, rtl = false), 0.001f)
        assertEquals(0f, SliderGeometry.thumbX(-1f, 0f, 100f, rtl = true) - 100f, 0.001f)
    }

    @Test
    fun emptyTrackGivesNoFraction() {
        assertEquals(0f, SliderGeometry.fractionForX(5f, 10f, 10f, rtl = true), 0.001f)
    }
}
