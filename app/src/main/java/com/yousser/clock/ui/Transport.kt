package com.yousser.clock.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

/**
 * The bottom control row of the timer and the stopwatch. Both tabs use this one class, so the buttons cannot drift apart.
 *
 * The primary pill (176 x 64 dp) is always centred in the row, whatever secondary button is shown.
 * The optional secondary round button (64 x 64 dp: cancel, lap or reset) sits on the start edge: right in Arabic, left in English.
 * Every row has the same 24 dp inset and the same height, so the buttons land on the same spot on both tabs.
 */
class TransportRow(private val host: Context) {
    val view: FrameLayout = FrameLayout(host).apply {
        setPadding(host.dp(24), host.dp(24), host.dp(24), host.dp(24))
    }

    /** Replaces the buttons in the row. Without a [secondary] the start edge stays empty, so the pill does not move. */
    fun set(primary: View, secondary: View? = null) {
        view.removeAllViews()
        view.addView(primary, host.flp(176, 64, Gravity.CENTER))
        if (secondary != null) {
            view.addView(secondary, host.flp(64, 64, Gravity.CENTER_VERTICAL or Gravity.START))
        }
    }

    /** Primary pill with a play or pause glyph in blue. */
    fun pill(glyph: String, description: String, onClick: () -> Unit): View =
        host.pillButton(onClick).apply {
            contentDescription = description
            addView(host.glyph(glyph, Blue, 28), host.flp(28, 28, Gravity.CENTER))
        }

    /** Secondary round button with an icon. */
    fun roundIcon(glyph: String, description: String, onClick: () -> Unit): View =
        host.roundButton(onClick).apply {
            contentDescription = description
            addView(host.glyph(glyph, Ink, 22), host.flp(22, 22, Gravity.CENTER))
        }

    /** Secondary round button with a short word inside, such as lap or reset. */
    fun roundText(text: String, onClick: () -> Unit): View =
        host.roundButton(onClick).apply {
            addView(host.centred(text, 15f, Ink), host.flp(WRAP, WRAP, Gravity.CENTER))
        }
}
