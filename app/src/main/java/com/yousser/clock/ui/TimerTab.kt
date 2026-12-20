package com.yousser.clock.ui

import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.yousser.clock.alarm.Scheduler
import com.yousser.clock.data.Store
import com.yousser.clock.data.TimerMode
import com.yousser.clock.data.TimerState
import com.yousser.clock.util.Fmt

/** The timer tab: set a duration with the wheels or pick a recent one, then run, pause and resume it. */
class TimerPage(private val host: MainActivity) : Screen {
    private val handler = Handler(Looper.getMainLooper())
    private var t = TimerState()
    private var recents: List<Long> = emptyList()
    private var hours = 0
    private var minutes = 5
    private var seconds = 0
    private val chips = ArrayList<Pair<Long, TextView>>()

    private val display: TextView = host.centred("", 72f, Ink).apply {
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val subtitle: TextView = host.centred("", 16f, Muted)
    private val content = host.vStack()
    private val controls = host.hStack()

    private val ticker = object : Runnable {
        override fun run() {
            if (t.mode != TimerMode.RUNNING) return
            updateTimes()
            if (System.currentTimeMillis() >= t.endAtWall) {
                // The end has passed: give the ring a second to clear the saved state, then reload it.
                handler.postDelayed(reload, 1000)
            } else {
                handler.postDelayed(this, 200)
            }
        }
    }

    private val reload = Runnable {
        t = Store.timer(host)
        rebuild()
    }

    override val view: View = host.vStack().apply {
        addView(host.pageHeader("المؤقت", { host.openSettings() }), host.llp(MATCH, WRAP))
        addView(content, host.llp(MATCH, 0, weight = 1f))
        addView(controls, host.llp(MATCH, WRAP))
    }

    override fun onShow() {
        t = Store.timerSnapshot(host)
        recents = Store.recentTimers(host)
        rebuild()
    }

    override fun onHide() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun selectedMs(): Long = (hours * 3600L + minutes * 60L + seconds) * 1000L

    private fun save(s: TimerState) {
        Store.saveTimer(host, s)
        t = s
        rebuild()
    }

    /** Rebuilds the body for the current mode and restarts the ticker while running. */
    private fun rebuild() {
        handler.removeCallbacks(ticker)
        handler.removeCallbacks(reload)
        content.removeAllViews()
        controls.removeAllViews()
        chips.clear()
        if (t.mode == TimerMode.IDLE) buildSetup() else buildRunning()
        updateTimes()
        if (t.mode == TimerMode.RUNNING) handler.post(ticker)
    }

    private fun updateTimes() {
        when (t.mode) {
            TimerMode.RUNNING -> {
                val remaining = (t.endAtWall - System.currentTimeMillis()).coerceAtLeast(0L)
                display.text = Fmt.hms((remaining + 999) / 1000)
                subtitle.text = "يعمل المؤقت"
            }
            TimerMode.PAUSED -> {
                display.text = Fmt.hms((t.remainingMs + 999) / 1000)
                subtitle.text = "متوقف مؤقتاً"
            }
            TimerMode.IDLE -> Unit
        }
    }

    private fun buildRunning() {
        val column = host.vStack().apply {
            gravity = Gravity.CENTER
            addView(this@TimerPage.display, host.llp(WRAP, WRAP))
            addView(subtitle, host.llp(WRAP, WRAP, t = 8))
        }
        content.addView(column, host.llp(MATCH, MATCH))

        controls.gravity = Gravity.CENTER_VERTICAL
        controls.setPaddingRelative(host.dp(24), host.dp(24), host.dp(24), host.dp(24))
        controls.addView(roundIcon("close") {
            Scheduler.cancelTimer(host)
            save(TimerState())
        })
        controls.addView(View(host), host.llp(0, 0, weight = 1f))
        if (t.mode == TimerMode.RUNNING) {
            controls.addView(pill("pause") {
                val rem = (t.endAtWall - System.currentTimeMillis()).coerceAtLeast(0L)
                Scheduler.cancelTimer(host)
                save(TimerState(TimerMode.PAUSED, 0L, rem))
            })
        } else {
            controls.addView(pill("play") {
                val end = System.currentTimeMillis() + t.remainingMs
                save(TimerState(TimerMode.RUNNING, end, 0L))
                Scheduler.scheduleTimer(host, end)
            })
        }
        controls.addView(View(host), host.llp(0, 0, weight = 1f))
        controls.addView(View(host), host.llp(64, 64))
    }

    private fun buildSetup() {
        // Wheels run left to right: hours, minutes, seconds, with the labels underneath.
        // Each wheel is 96dp and each colon cell is 28dp wide, so the labels below line up under the wheels.
        val wheelRow = host.hStack().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(host.wheel((0..23).map { Fmt.two(it) }, hours, 96) {
                hours = it
                refreshChips()
            })
            addView(colon(), host.llp(16, WRAP, l = 6, r = 6))
            addView(host.wheel((0..59).map { Fmt.two(it) }, minutes, 96) {
                minutes = it
                refreshChips()
            })
            addView(colon(), host.llp(16, WRAP, l = 6, r = 6))
            addView(host.wheel((0..59).map { Fmt.two(it) }, seconds, 96) {
                seconds = it
                refreshChips()
            })
        }
        val labels = host.hStack().apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            listOf("ساعات", "دقائق", "ثوانٍ").forEachIndexed { i, name ->
                if (i > 0) addView(View(host), host.llp(28, 0))
                addView(host.centred(name, 14f, Muted), host.llp(96, WRAP))
            }
        }
        val setup = host.vStack().apply {
            addView(wheelRow, host.llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, t = 24))
            addView(labels, host.llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, t = 8))
        }

        // Recent durations, three per row, on the 16dp screen margin.
        val recent = recents.take(6)
        if (recent.isNotEmpty()) {
            val grid = host.vStack()
            val chosen = selectedMs()
            recent.chunked(3).forEach { rowItems ->
                val row = host.hStack()
                rowItems.forEach { ms ->
                    val chip = host.centred(Fmt.hms(ms / 1000), 17f, Ink)
                    chip.onTapRounded(24) { pick(ms) }
                    styleChip(chip, ms == chosen)
                    chips.add(ms to chip)
                    row.addView(chip, host.llp(0, 48, weight = 1f, l = 4, r = 4))
                }
                // Keep a short last row on the same grid.
                repeat(3 - rowItems.size) {
                    row.addView(View(host), host.llp(0, 0, weight = 1f, l = 4, r = 4))
                }
                grid.addView(row, host.llp(MATCH, WRAP, b = 8))
            }
            // Chips sit 4dp in from the grid, so the grid takes 12dp and the outer chip edges land on the 16dp margin.
            setup.addView(grid, host.llp(MATCH, WRAP, t = 24, l = 12, r = 12))
        } else {
            setup.addView(View(host), host.llp(MATCH, 0, weight = 1f))
        }
        content.addView(setup, host.llp(MATCH, MATCH))

        controls.gravity = Gravity.CENTER
        controls.setPaddingRelative(host.dp(24), host.dp(24), host.dp(24), host.dp(24))
        controls.addView(pill("play") {
            val ms = selectedMs()
            if (ms > 0L) {
                val end = System.currentTimeMillis() + ms
                Store.addRecentTimer(host, ms)
                recents = Store.recentTimers(host)
                save(TimerState(TimerMode.RUNNING, end, 0L))
                Scheduler.scheduleTimer(host, end)
            }
        })
    }

    /** Sets the wheels to a recent duration. */
    private fun pick(ms: Long) {
        val total = ms / 1000
        hours = (total / 3600).toInt().coerceIn(0, 23)
        minutes = ((total % 3600) / 60).toInt()
        seconds = (total % 60).toInt()
        rebuild()
    }

    private fun refreshChips() {
        val chosen = selectedMs()
        chips.forEach { (ms, view) -> styleChip(view, ms == chosen) }
    }

    private fun styleChip(view: TextView, selected: Boolean) {
        view.background = host.roundedDp(if (selected) Blue else CardBg, 24)
        view.setTextColor(if (selected) Color.WHITE else Ink)
    }

    private fun colon(): TextView = host.centred(":", 36f, Ink)

    private fun roundIcon(kind: String, onClick: () -> Unit): View =
        host.roundButton(onClick).apply {
            addView(host.glyph(kind, Ink, 22), host.flp(22, 22, Gravity.CENTER))
        }

    private fun pill(kind: String, onClick: () -> Unit): View =
        host.pillButton(onClick).apply {
            addView(host.glyph(kind, Blue, 28), host.flp(28, 28, Gravity.CENTER))
        }
}
