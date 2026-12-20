package com.yousser.clock

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.yousser.clock.data.Alarm
import org.json.JSONArray
import org.junit.Test

/**
 * Seeds two switched-off alarms so the screenshots show a real list (and the multi-select bar).
 * They are never scheduled, so they cannot ring during the run.
 *
 * The list is written with commit() (synchronous): apply() could still be pending when this
 * test process exits, and the app would then start with an empty list.
 */
class SeedTest {
    @Test
    fun seedDisabledAlarms() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val list = listOf(
            Alarm(id = 9201, hour = 6, minute = 30, enabled = false, label = "منبه تجريبي 1"),
            Alarm(id = 9202, hour = 7, minute = 15, enabled = false, daysMask = 31, label = "منبه تجريبي 2")
        )
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val ok = ctx.getSharedPreferences("clock_store", Context.MODE_PRIVATE)
            .edit().putString("alarms", arr.toString()).commit()
        check(ok) { "seed write failed" }
    }
}
