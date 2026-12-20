package com.yousser.clock

import androidx.test.platform.app.InstrumentationRegistry
import com.yousser.clock.data.Alarm
import com.yousser.clock.data.Store
import org.junit.Test

/**
 * Seeds two switched-off alarms so the screenshots show a real list (and the multi-select bar).
 * They are never scheduled, so they cannot ring during the run.
 */
class SeedTest {
    @Test
    fun seedDisabledAlarms() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        Store.upsertAlarm(ctx, Alarm(id = 9201, hour = 6, minute = 30, enabled = false, label = "منبه تجريبي 1"))
        Store.upsertAlarm(ctx, Alarm(id = 9202, hour = 7, minute = 15, enabled = false, daysMask = 31, label = "منبه تجريبي 2"))
    }
}
