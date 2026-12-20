package com.yousser.clock.alarm

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.yousser.clock.data.Store
import com.yousser.clock.util.Fmt
import java.util.Date

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private val RING_BG = 0xFF1E1F24.toInt()
private val RING_BUTTON_MUTED = 0xFF3A3D46.toInt()
// Same blue as the app's fills, so white text on it passes 4.5:1.
private val RING_BUTTON_BLUE = 0xFF1F6FE0.toInt()
private val RING_LABEL = 0xFFBDBDBD.toInt()

/** Full-screen ring screen shown over the lock screen. */
class RingActivity : Activity() {
    private var kind = RingService.KIND_ALARM
    private var alarmId = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockScreenFlags()
        readIntent(intent)
        showRing()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readIntent(intent)
        showRing()
    }

    private fun showRing() {
        window.statusBarColor = RING_BG
        window.navigationBarColor = RING_BG
        setContentView(buildRing())
    }

    private fun readIntent(i: Intent) {
        kind = i.getStringExtra(RingService.EXTRA_KIND) ?: RingService.KIND_ALARM
        alarmId = i.getIntExtra(RingService.EXTRA_ID, -1)
    }

    private fun applyLockScreenFlags() {
        // The setting decides whether the ring screen may appear over the lock screen.
        val lock = Store.lockScreenOn(this)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(lock)
            setTurnScreenOn(lock)
        } else if (lock) {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun snoozeLeft(): Boolean =
        kind == RingService.KIND_ALARM && alarmId >= 0 &&
            AlarmMath.snoozeAllowed(Store.snoozesUsed(this), Store.snoozeLimit(this))

    private fun buildRing(): View {
        val alarm = Store.alarm(this, alarmId)
        val now = Date()

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ringText(
                if (kind == RingService.KIND_TIMER) "انتهى المؤقت" else "المنبه يرن",
                20f, Color.WHITE, "sans-serif-medium"
            ), lp(WRAP, WRAP))
            addView(ringText(Fmt.clock(now), 72f, Color.WHITE, "sans-serif-light"), lp(WRAP, WRAP))
            val label = alarm?.label.orEmpty()
            if (label.isNotEmpty()) {
                addView(ringText(label, 18f, RING_LABEL, "sans-serif"), lp(WRAP, WRAP, top = dp(8)))
            }
        }

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            if (kind == RingService.KIND_ALARM && snoozeLeft()) {
                addView(
                    ringButton("غفوة ${Store.snoozeMinutes(this@RingActivity)} دقائق", RING_BUTTON_MUTED) { snooze() },
                    lp(0, dp(64), weight = 1f, side = dp(8))
                )
            }
            addView(
                ringButton("إيقاف", RING_BUTTON_BLUE) { dismiss() },
                lp(0, dp(64), weight = 1f, side = dp(8))
            )
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(32), dp(24), dp(40))
            addView(header, lp(MATCH, 0, weight = 1f))
            addView(buttons, lp(MATCH, WRAP))
        }

        return FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(RING_BG)
            addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        }
    }

    private fun ringText(value: String, sizeSp: Float, color: Int, family: String): TextView =
        TextView(this).apply {
            text = value
            textSize = sizeSp
            setTextColor(color)
            typeface = Typeface.create(family, Typeface.NORMAL)
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }

    private fun ringButton(label: String, fill: Int, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines = 1
            val shape = GradientDrawable().apply {
                setColor(fill)
                cornerRadius = dp(32).toFloat()
            }
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), shape, null)
            setOnClickListener { onClick() }
        }

    private fun lp(w: Int, h: Int, weight: Float = 0f, top: Int = 0, side: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight).apply {
            topMargin = top
            leftMargin = side
            rightMargin = side
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /** Volume keys do what the member chose in extra alarm settings while the ring screen is up. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (Store.volumeKeyAction(this)) {
                Store.VOLUME_SNOOZE -> { snooze(); return true }
                Store.VOLUME_STOP -> { dismiss(); return true }
                Store.VOLUME_MUTE -> {
                    startService(Intent(this, RingService::class.java).setAction(RingService.ACTION_MUTE))
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun stopService() {
        startService(Intent(this, RingService::class.java).setAction(RingService.ACTION_STOP))
        getSystemService(NotificationManager::class.java).cancel(RingService.NOTIFICATION_ID)
    }

    private fun dismiss() {
        // Repeating alarms stay on; the next trigger is already armed.
        stopService()
        finish()
    }

    private fun snooze() {
        if (snoozeLeft()) {
            Store.setSnoozesUsed(this, Store.snoozesUsed(this) + 1)
            Scheduler.snooze(this, alarmId, Store.snoozeMinutes(this))
        }
        stopService()
        finish()
    }
}
