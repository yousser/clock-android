package com.yousser.clock.ui

import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
    private val transport = TransportRow(host)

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
            setPadding(host.dp(16), 0, host.dp(16), host.dp(16))
            addView(lapList, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        return host.vStack().apply {
            addView(header, host.llp(MATCH, WRAP))
            addView(timeText, host.llp(MATCH, WRAP, t = 56, b = 36))
            addView(laps, host.llp(MATCH, 0, weight = 1f))
            addView(transport.view, host.llp(MATCH, WRAP))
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

    /** Same row as the timer: the pill stays centred, and lap or reset sits on the start edge. */
    private fun rebuildControls() {
        if (st.running) {
            transport.set(
                transport.pill("pause", "إيقاف مؤقت") {
                    save(StopwatchState(running = false, accumulatedMs = elapsedNow(), laps = st.laps))
                },
                transport.roundText("لفة") { save(st.copy(laps = st.laps + elapsedNow())) }
            )
        } else {
            val reset = if (elapsedNow() > 0L) transport.roundText("إعادة") { save(StopwatchState()) } else null
            transport.set(
                transport.pill("play", "تشغيل") {
                    val nowE = SystemClock.elapsedRealtime()
                    val nowW = System.currentTimeMillis()
                    save(
                        st.copy(
                            running = true,
                            startedAtElapsed = nowE,
                            bootWallAtStart = StopwatchMath.bootWall(nowW, nowE)
                        )
                    )
                },
                reset
            )
        }
    }
}
