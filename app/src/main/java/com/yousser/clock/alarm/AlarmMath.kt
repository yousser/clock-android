package com.yousser.clock.alarm

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/** Pure date arithmetic for alarms, kept free of Android types so it can be unit tested. */
object AlarmMath {
    const val ALL_DAYS = 0x7F
    const val WEEKDAYS = 0x1F

    fun dayBit(day: DayOfWeek): Int = 1 shl (day.value - 1)

    /**
     * The next moment strictly after [now] when an alarm at [hour]:[minute] rings.
     * [daysMask] 0 means a one-time alarm (today if still ahead, otherwise tomorrow).
     */
    fun nextTrigger(hour: Int, minute: Int, daysMask: Int, now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(hour, minute)
        val today = now.toLocalDate()
        for (offset in 0..8) {
            val date = today.plusDays(offset.toLong())
            if (daysMask != 0 && (daysMask and dayBit(date.dayOfWeek)) == 0) continue
            // ZonedDateTime.of moves a time lost in a DST gap forward, and picks the earlier offset in an overlap.
            val candidate = ZonedDateTime.of(LocalDateTime.of(date, time), now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return ZonedDateTime.of(LocalDateTime.of(today.plusDays(1), time), now.zone)
    }

    /** Whole minutes from [now] until [target], never negative. */
    fun wholeMinutesUntil(now: ZonedDateTime, target: ZonedDateTime): Long {
        val d = Duration.between(now.toInstant(), target.toInstant())
        return if (d.isNegative) 0L else d.toMinutes()
    }

    /** Human text such as "6 ساعات و 22 دقيقة" (numbers are returned separately for styling). */
    fun hoursAndMinutes(totalMinutes: Long): Pair<Long, Long> = Pair(totalMinutes / 60, totalMinutes % 60)

    fun hoursWord(h: Long): String = when (h) {
        1L -> "ساعة"
        2L -> "ساعتان"
        in 3L..10L -> "ساعات"
        else -> "ساعة"
    }

    fun minutesWord(m: Long): String = when (m) {
        2L -> "دقيقتان"
        in 3L..10L -> "دقائق"
        else -> "دقيقة"
    }

    fun repeatLabel(daysMask: Int): String = when (daysMask) {
        0 -> "مرة"
        ALL_DAYS -> "يومياً"
        WEEKDAYS -> "أيام العمل"
        else -> listOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY
        ).filter { (daysMask and dayBit(it)) != 0 }.joinToString(" ") { dayNameAr(it) }
    }

    fun dayNameAr(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "الاثنين"
        DayOfWeek.TUESDAY -> "الثلاثاء"
        DayOfWeek.WEDNESDAY -> "الأربعاء"
        DayOfWeek.THURSDAY -> "الخميس"
        DayOfWeek.FRIDAY -> "الجمعة"
        DayOfWeek.SATURDAY -> "السبت"
        DayOfWeek.SUNDAY -> "الأحد"
    }
}
