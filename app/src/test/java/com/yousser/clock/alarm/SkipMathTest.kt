package com.yousser.clock.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Skipped occurrences: the next ring passes over them, and the occurrence after rings. */
class SkipMathTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val newYork = ZoneId.of("America/New_York")

    private fun ms(t: ZonedDateTime): Long = t.toInstant().toEpochMilli()

    @Test
    fun noSkipsGivesThePlainNextRing() {
        val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, riyadh)
        val plain = AlarmMath.nextTrigger(7, 0, AlarmMath.WEEKDAYS, now)
        val effective = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.WEEKDAYS, now, emptySet())
        assertEquals(plain, effective)
    }

    @Test
    fun skippingTheNextWeekdayRingsTheFollowingWeekday() {
        // 20 December 2026 is a Sunday, so the next weekday ring is Monday 21 at 07:00.
        val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, riyadh)
        val monday = AlarmMath.nextTrigger(7, 0, AlarmMath.WEEKDAYS, now)
        assertEquals(LocalDate.of(2026, 12, 21), monday.toLocalDate())

        val next = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.WEEKDAYS, now, setOf(ms(monday)))
        assertEquals(LocalDate.of(2026, 12, 22), next.toLocalDate())
        assertEquals(LocalTime.of(7, 0), next.toLocalTime())
    }

    @Test
    fun skippingTwoOccurrencesInARowPassesBoth() {
        val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, riyadh)
        val monday = AlarmMath.nextTrigger(7, 0, AlarmMath.WEEKDAYS, now)
        val tuesday = AlarmMath.nextTrigger(7, 0, AlarmMath.WEEKDAYS, monday)
        val next = AlarmMath.effectiveNextTrigger(
            7, 0, AlarmMath.WEEKDAYS, now, setOf(ms(monday), ms(tuesday))
        )
        assertEquals(LocalDate.of(2026, 12, 23), next.toLocalDate())
    }

    @Test
    fun dailyAlarmSkippedTodayRingsTomorrowAndResumes() {
        val now = ZonedDateTime.of(2026, 12, 19, 6, 0, 0, 0, riyadh)
        val today = AlarmMath.nextTrigger(7, 0, AlarmMath.ALL_DAYS, now)
        val skipped = setOf(ms(today))
        val next = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.ALL_DAYS, now, skipped)
        assertEquals(LocalDate.of(2026, 12, 20), next.toLocalDate())

        // Once the skipped time has passed, the normal schedule is back and nothing is skipped any more.
        val afterSkip = ZonedDateTime.of(2026, 12, 19, 7, 30, 0, 0, riyadh)
        val resumed = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.ALL_DAYS, afterSkip, emptySet())
        assertEquals(LocalDate.of(2026, 12, 20), resumed.toLocalDate())
    }

    @Test
    fun skipsFarAwayDoNotChangeTheNextRing() {
        val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, riyadh)
        val plain = AlarmMath.nextTrigger(7, 0, AlarmMath.WEEKDAYS, now)
        val farAway = ZonedDateTime.of(2027, 3, 1, 7, 0, 0, 0, riyadh)
        val effective = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.WEEKDAYS, now, setOf(ms(farAway)))
        assertEquals(plain, effective)
    }

    @Test
    fun skipAcrossTheUsDaylightSavingStartKeepsTheLocalTime() {
        // US clocks go forward on Sunday 8 March 2026. A daily 07:00 alarm skipped on Sunday
        // rings on Monday 9 March at 07:00 local time, now on daylight time (UTC-4).
        val now = ZonedDateTime.of(2026, 3, 7, 8, 0, 0, 0, newYork)
        val sunday = AlarmMath.nextTrigger(7, 0, AlarmMath.ALL_DAYS, now)
        assertEquals(LocalDate.of(2026, 3, 8), sunday.toLocalDate())

        val next = AlarmMath.effectiveNextTrigger(7, 0, AlarmMath.ALL_DAYS, now, setOf(ms(sunday)))
        assertEquals(LocalDate.of(2026, 3, 9), next.toLocalDate())
        assertEquals(LocalTime.of(7, 0), next.toLocalTime())
        assertEquals(ZoneOffset.ofHours(-4), next.offset)
    }

    @Test
    fun encodeAndDecodeRoundTrip() {
        val encoded = AlarmMath.encodeSkips(setOf(3_000L, 1_000L))
        assertEquals("1000,3000", encoded)
        assertEquals(setOf(1_000L, 3_000L), AlarmMath.decodeSkips(encoded))
    }

    @Test
    fun decodeIgnoresEmptyAndBadEntries() {
        assertTrue(AlarmMath.decodeSkips("").isEmpty())
        assertEquals(setOf(5L), AlarmMath.decodeSkips("0,abc,5"))
        assertEquals("", AlarmMath.encodeSkips(emptySet()))
    }

    @Test
    fun pruneDropsPastOccurrencesOnly() {
        assertEquals(setOf(300L), AlarmMath.pruneSkips(setOf(100L, 200L, 300L), 200L))
        assertFalse(AlarmMath.pruneSkips(setOf(100L), 200L).contains(100L))
    }
}
