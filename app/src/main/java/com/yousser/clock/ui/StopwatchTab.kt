package com.yousser.clock.ui

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import com.yousser.clock.data.Store
import com.yousser.clock.data.StopwatchMath
import com.yousser.clock.data.StopwatchState
import com.yousser.clock.util.Fmt

/** The stopwatch tab: running time, laps (newest first), and start, pause, lap and reset. */
class StopwatchPage(private val host: MainActivity) : Screen {
    private val handler = Handler(Looper.getMainLooper())
    private var st: StopwatchState = StopwatchState()
    private val timeText: TextView = host.centred("", 64f, Ink).apply {
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    }
    private val lapList = host.vStack()
    private val controls = host.hStack()

    private val ticker = object : Runnable {
        override fun run() {
            render()
            if (st.running) handler.postDelayed(this, 31)
        }
    }

    override val view: View = buildView()

    private fun buildView(): View {
        val header = host.pageHeader("ساعة الإيقاف", { host.openSettings() })
        val laps = ScrollView(host).apply {
            clipToPadding = false
            setPadding(host.dp(20), 0, host.dp(20), host.dp(16))
            addView(lapList, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        controls.apply {
            setPaddingRelative(host.dp(40), host.dp(24), host.dp(40), host.dp(24))
            gravity = Gravity.CENTER_VERTICAL
        }
        return host.vStack().apply {
            addView(header, host.llp(MATCH, WRAP))
            addView(timeText, host.llp(MATCH, WRAP, t = 56, b = 36))
            addView(laps, host.llp(MATCH, 0, weight = 1f))
            addView(controls, host.llp(MATCH, WRAP))
        }
    }

    override fun onShow() {
        st = loadState()
        rebuildAll()
        startTicker()
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    /** Loads the saved run; a run interrupted by a reboot is stopped at the time saved before it started. */
    private fun loadState(): StopwatchState {
        val saved = Store.stopwatch(host)
        return if (StopwatchMath.interrupted(saved, System.currentTimeMillis(), SystemClock.elapsedRealtime())) {
            StopwatchState(running = false, accumulatedMs = saved.accumulatedMs, laps = saved.laps)
                .also { Store.saveStopwatch(host, it) }
        } else {
            saved
        }
    }

    private fun elapsedNow(): Long =
        StopwatchMath.elapsed(st, SystemClock.elapsedRealtime(), System.currentTimeMillis())

    private fun save(s: StopwatchState) {
        Store.saveStopwatch(host, s)
        st = s
        rebuildAll()
        startTicker()
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun render() {
        timeText.text = Fmt.stopwatch(elapsedNow())
    }

    private fun rebuildAll() {
        render()
        rebuildLaps()
        rebuildControls()
    }

    /** Laps newest first. Each row shows the split since the previous lap and the total. */
    private fun rebuildLaps() {
        lapList.removeAllViews()
        val laps = st.laps
        laps.reversed().forEachIndexed { index, total ->
            val number = laps.size - index
            val prev = laps.getOrNull(laps.size - index - 2) ?: 0L
            lapList.addView(lapRow(number, total - prev, total), host.llp(MATCH, WRAP))
        }
    }

    private fun lapRow(number: Int, split: Long, total: Long): View = host.hStack().apply {
        setPaddingRelative(0, host.dp(12), 0, host.dp(12))
        addView(host.label("لفة $number", 17f, Muted))
        addView(View(host), host.llp(0, 0, weight = 1f))
        addView(host.label(Fmt.stopwatch(split), 17f, Ink))
        addView(View(host), host.llp(24, 0))
        addView(host.label(Fmt.stopwatch(total), 17f, Muted))
    }

    private fun rebuildControls() {
        controls.removeAllViews()
        if (st.running) {
            controls.addView(roundText("لفة") {
                save(st.copy(laps = st.laps + elapsedNow()))
            })
            controls.addView(pill("pause") {
                save(StopwatchState(running = false, accumulatedMs = elapsedNow(), laps = st.laps))
            })
            controls.addView(View(host), host.llp(64, 64))
        } else {
            if (elapsedNow() > 0L) {
                controls.addView(roundText("إعادة") { save(StopwatchState()) })
            } else {
                controls.addView(View(host), host.llp(64, 64))
            }
            controls.addView(pill("play") {
                val nowE = SystemClock.elapsedRealtime()
                val nowW = System.currentTimeMillis()
                save(
                    st.copy(
                        running = true,
                        startedAtElapsed = nowE,
                        bootWallAtStart = StopwatchMath.bootWall(nowW, nowE)
                    )
                )
            })
            controls.addView(View(host), host.llp(64, 64))
        }
    }

    private fun roundText(text: String, onClick: () -> Unit): View =
        host.roundButton(onClick).apply {
            addView(host.centred(text, 15f, Ink), host.flp(WRAP, WRAP, Gravity.CENTER))
        }

    private fun pill(glyph: String, onClick: () -> Unit): View =
        host.pillButton(onClick).apply {
            addView(host.glyph(glyph, Blue, 28), host.flp(28, 28, Gravity.CENTER))
        }
}
