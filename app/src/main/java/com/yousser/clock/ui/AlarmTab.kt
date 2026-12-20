package com.yousser.clock.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.yousser.clock.R
import com.yousser.clock.alarm.AlarmMath
import com.yousser.clock.alarm.Scheduler
import com.yousser.clock.data.Alarm
import com.yousser.clock.data.Store
import com.yousser.clock.util.Fmt
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The alarm list tab: subtitle, cards, multi-select, and the add button. */
class AlarmPage(private val host: MainActivity) : Screen {
    private val header = FrameLayout(host)
    private val subtitle = host.centred("", 22f, Ink)
    private val list = host.vStack()
    private val plus = host.roundButton { openSheet(null) }
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refreshSubtitle()
            handler.postDelayed(this, 15_000)
        }
    }

    override val view: View = buildView()

    private fun buildView(): View {
        val top = host.vStack().apply {
            addView(header, host.llp(MATCH, WRAP))
            addView(subtitle, host.llp(MATCH, WRAP, t = 36, b = 28))
        }
        val scroll = ScrollView(host).apply {
            clipToPadding = false
            setPadding(host.dp(16), 0, host.dp(16), host.dp(120))
            addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        val content = host.vStack().apply {
            addView(top, host.llp(MATCH, WRAP))
            addView(scroll, host.llp(MATCH, 0, weight = 1f))
        }
        // Scroll view sits under the header; the page itself is the full screen.
        plus.contentDescription = "إضافة منبه"
        plus.addView(host.glyph("plus", Blue, 26).also { it.layoutParams = host.flp(26, 26, Gravity.CENTER) })
        plus.elevation = host.dpF(8f)
        return FrameLayout(host).apply {
            addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
            // The button sits on the start (left in RTL) edge, so its margin goes on the left.
            addView(plus, host.flp(64, 64, Gravity.BOTTOM or Gravity.END, l = 16, b = 16))
        }
    }

    override fun onShow() {
        reload()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    /** Rebuilds the header, subtitle and cards from the saved alarms. */
    fun reload() {
        val alarms = Store.alarms(host)
        val selected = host.selectedAlarms
        val selecting = selected.isNotEmpty()
        header.removeAllViews()
        val headerView = if (selecting) selectionHeader(alarms) else host.pageHeader("المنبه", { host.openSettings() })
        header.addView(headerView, FrameLayout.LayoutParams(MATCH, WRAP))
        list.removeAllViews()
        alarms.forEach { a ->
            list.addView(alarmCard(a, selecting, a.id in selected), host.llp(MATCH, WRAP, b = 12))
        }
        plus.visibility = if (selecting) View.GONE else View.VISIBLE
        refreshSubtitle()
    }

    private fun refreshSubtitle() {
        val now = ZonedDateTime.now()
        val soonest = Store.alarms(host).filter { it.enabled }
            .map { Scheduler.effectiveTrigger(host, it, now) }
            .minByOrNull { it.toInstant() }
        subtitle.text = if (soonest != null) {
            "التنبيه بعد ${Fmt.hoursMinutes(AlarmMath.wholeMinutesUntil(now, soonest))}"
        } else {
            "لا يوجد منبه مفعل"
        }
    }

    private fun selectionHeader(alarms: List<Alarm>): View = host.hStack().apply {
        setPaddingRelative(host.dp(12), host.dp(8), host.dp(12), 0)
        addView(host.iconButton("close", Ink, "إلغاء التحديد") { host.setSelection(emptySet()) })
        addView(host.label("${host.selectedAlarms.size} محدد", 22f, Ink), host.llp(0, WRAP, weight = 1f, l = 8))
        addView(host.label("تحديد الكل", 16f, BlueText).apply {
            setPadding(host.dp(12), host.dp(14), host.dp(12), host.dp(14))
            onTap { host.setSelection(alarms.map { it.id }.toSet()) }
        })
    }

    private fun alarmCard(a: Alarm, selecting: Boolean, selected: Boolean): View = host.hStack().apply {
        background = host.roundedDp(CardBg, 18).apply {
            if (selected) setStroke(host.dp(2), Blue)
        }
        clipToOutline = true
        setPaddingRelative(host.dp(20), host.dp(16), host.dp(20), host.dp(16))
        onTap {
            if (selecting) {
                val ids = host.selectedAlarms
                host.setSelection(if (selected) ids - a.id else ids + a.id)
            } else {
                openSheet(a)
            }
        }
        setOnLongClickListener {
            host.setSelection(host.selectedAlarms + a.id)
            true
        }
        if (selecting) addView(selectionCircle(selected), host.llp(26, 26, l = 14))
        val sub = listOf(a.label, AlarmMath.repeatLabel(a.daysMask)).filter { it.isNotEmpty() }.joinToString(" · ")
        addView(host.vStack().apply {
            addView(host.label("${Fmt.two(a.hour)}:${Fmt.two(a.minute)}", 46f, if (a.enabled) Ink else Faint),
                host.llp(MATCH, WRAP))
            addView(host.label(sub, 15f, Muted), host.llp(MATCH, WRAP))
            Scheduler.skippedAhead(host, a)?.let { skipped ->
                addView(host.label(host.getString(R.string.skipped_until, dayText(host, skipped)), 15f, Muted),
                    host.llp(MATCH, WRAP))
            }
        }, host.llp(0, WRAP, weight = 1f))
        if (!selecting) {
            // Switching off a repeating alarm asks what to stop; the switch comes back on if the member cancels.
            addView(SwitchView(host) { on ->
                if (!on && a.daysMask != 0) host.showSheet(switchOffSheet(host, a)) else toggle(a, on)
            }.apply { setState(a.enabled) },
                host.llp(56, 48, gravity = Gravity.CENTER_VERTICAL))
        }
    }

    private fun selectionCircle(selected: Boolean): View = FrameLayout(host).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (selected) Blue else Color.TRANSPARENT)
            setStroke(host.dp(2), if (selected) Blue else Faint)
        }
        if (selected) {
            addView(host.glyph("check", Color.WHITE, 16).also { it.layoutParams = host.flp(16, 16, Gravity.CENTER) })
        }
    }

    private fun toggle(a: Alarm, on: Boolean) {
        val updated = a.copy(enabled = on)
        Store.upsertAlarm(host, updated)
        Scheduler.schedule(host, updated)
        reload()
    }

    private fun openSheet(editing: Alarm?) {
        host.showSheet(alarmSheet(host, editing))
    }
}

/** Locale for dates in the app's language, with Latin digits as elsewhere in the app. */
private fun dateLocale(ctx: Context): Locale =
    Locale.Builder().setLocale(ctx.resources.configuration.locales[0]).setUnicodeLocaleKeyword("nu", "latn").build()

/** "22 December" in the app's language. */
private fun dayText(ctx: Context, t: ZonedDateTime): String =
    DateTimeFormatter.ofPattern("d MMMM", dateLocale(ctx)).format(t)

private val CancelBg: Int get() = if (Theme.dark) 0xFF3A3A3C.toInt() else 0xFFE9E9EB.toInt()

/**
 * Shown when a repeating, enabled alarm is switched off. Skip only the next ring, stop the whole
 * repeat, or cancel (the list then shows the switch on again, as the sheet is closed).
 */
private fun switchOffSheet(host: MainActivity, alarm: Alarm): View {
    val locale = dateLocale(host)
    val next = Scheduler.effectiveTrigger(host, alarm)
    val once = host.getString(
        R.string.skip_once, dayText(host, next), next.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    )

    val options = host.card().apply {
        addView(switchOffOption(host, once) {
            Scheduler.skipNext(host, alarm.id)
            host.hideSheet()
            host.refreshAlarms()
        })
        addView(host.thinDivider(), host.llp(MATCH, 1))
        addView(switchOffOption(host, host.getString(R.string.stop_repeating)) {
            val off = alarm.copy(enabled = false)
            Store.upsertAlarm(host, off)
            Scheduler.schedule(host, off)
            host.hideSheet()
            host.refreshAlarms()
        })
    }
    val cancel = host.label(host.getString(R.string.cancel), 17f, Ink).apply {
        gravity = Gravity.CENTER
        textAlignment = View.TEXT_ALIGNMENT_CENTER
        minimumHeight = host.dp(56)
        setPadding(host.dp(16), host.dp(16), host.dp(16), host.dp(16))
        background = host.roundedDp(CancelBg, 14)
        onTap {
            host.hideSheet()
            host.refreshAlarms()
        }
    }

    return host.vStack().apply {
        setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(24))
        addView(host.centred(host.getString(R.string.switch_off_title), 14f, Muted), host.llp(MATCH, WRAP, b = 12))
        addView(options, host.llp(MATCH, WRAP))
        addView(cancel, host.llp(MATCH, WRAP, t = 12))
    }
}

private fun switchOffOption(ctx: Context, text: String, onClick: () -> Unit): View = ctx.label(text, 17f, Ink).apply {
    gravity = Gravity.CENTER
    textAlignment = View.TEXT_ALIGNMENT_CENTER
    minimumHeight = ctx.dp(56)
    setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))
    onTap(onClick)
}

/** Add or edit sheet. Shown over the list. */
private fun alarmSheet(host: MainActivity, editing: Alarm?): View {
    val start = LocalTime.now()
    var hour = editing?.hour ?: start.hour
    var minute = editing?.minute ?: start.minute
    var days = editing?.daysMask ?: 0
    var ringtone = editing?.ringtone ?: ""
    var vibrate = editing?.vibrate ?: true
    var deleteAfter = editing?.deleteAfterRing ?: false

    val nextLabel = host.centred("", 14f, Muted)
    fun updateNext() {
        val now = ZonedDateTime.now()
        val next = AlarmMath.nextTrigger(hour, minute, days, now)
        nextLabel.text = "التنبيه بعد ${Fmt.hoursMinutes(AlarmMath.wholeMinutesUntil(now, next))}"
    }
    updateNext()

    fun ringName(): String = if (ringtone.isEmpty()) {
        "النغمة الافتراضية"
    } else {
        try {
            RingtoneManager.getRingtone(host, Uri.parse(ringtone))?.getTitle(host) ?: "نغمة مخصصة"
        } catch (e: Exception) {
            "نغمة مخصصة"
        }
    }
    val ringValue = host.label(ringName(), 15f, Muted).apply { setSingleLine(true) }
    val repeatValue = host.label(AlarmMath.repeatLabel(days), 15f, Muted).apply { setSingleLine(true) }

    val labelField = EditText(host).apply {
        setText(editing?.label ?: "")
        hint = "ادخل الوصف"
        setHintTextColor(Muted)
        setTextColor(Ink)
        textSize = 17f
        setSingleLine(true)
        background = null
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    val close = host.iconButton("close", Ink, "إغلاق") { host.hideSheet() }
    val save = host.iconButton("check", Ink, "حفظ") {
        val alarm = Alarm(
            id = editing?.id ?: Store.newAlarmId(host),
            hour = hour,
            minute = minute,
            // Editing keeps the alarm's on/off state; only a new alarm starts on.
            enabled = editing?.enabled ?: true,
            daysMask = days,
            ringtone = ringtone.ifEmpty { null },
            vibrate = vibrate,
            deleteAfterRing = deleteAfter,
            label = labelField.text.toString().trim()
        )
        Store.upsertAlarm(host, alarm)
        Scheduler.schedule(host, alarm)
        host.hideSheet()
        host.refreshAlarms()
    }
    val titleRow = host.hStack().apply {
        setPaddingRelative(host.dp(12), host.dp(8), host.dp(12), host.dp(8))
        // Right-to-left row: close sits on the right, save (check) on the left.
        addView(close)
        addView(host.vStack().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(host.centred(if (editing == null) "إضافة منبه" else "تعديل المنبه", 22f, Ink))
            addView(nextLabel)
        }, host.llp(0, WRAP, weight = 1f))
        addView(save)
    }

    // Minutes sit on the right, hours on the left, as in the design.
    val wheels = host.hStack().apply {
        gravity = Gravity.CENTER
        addView(host.vStack().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(host.centred("دق", 14f, Muted))
            addView(host.wheel((0..59).map { Fmt.two(it) }, minute, 110) {
                minute = it
                updateNext()
            })
        }, host.llp(110, WRAP))
        addView(host.vStack().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(host.centred("س", 14f, Muted))
            addView(host.wheel((0..23).map { Fmt.two(it) }, hour, 110) {
                hour = it
                updateNext()
            })
        }, host.llp(110, WRAP, r = 24))
    }

    val ringRow = sheetRow(host, "نغمة الرنين", ringValue) {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "نغمة الرنين")
        if (ringtone.isNotEmpty()) {
            intent.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(ringtone))
        }
        host.pickRingtone(intent) { picked ->
            ringtone = picked
            ringValue.text = ringName()
        }
    }
    val repeatRow = sheetRow(host, "تكرار", repeatValue) {
        showRepeatDialog(host, days) { picked ->
            days = picked
            repeatValue.text = AlarmMath.repeatLabel(days)
            updateNext()
        }
    }
    val vibrateRow = switchRow(host, "الاهتزاز عند رنين المنبه", vibrate) { vibrate = it }
    val deleteRow = switchRow(host, "الحذف بعدما رن المنبه", deleteAfter) { deleteAfter = it }
    val labelRow = host.hStack().apply {
        setPaddingRelative(host.dp(16), host.dp(8), host.dp(16), host.dp(8))
        addView(host.label("تسمية", 17f, Ink))
        addView(labelField, host.llp(0, WRAP, weight = 1f, l = 12))
    }

    return host.vStack().apply {
        setPadding(0, 0, 0, host.dp(24))
        addView(titleRow, host.llp(MATCH, WRAP))
        addView(wheels, host.llp(MATCH, WRAP, t = 8))
        addView(cardOf(host, 12, ringRow, repeatRow, vibrateRow, deleteRow))
        addView(cardOf(host, 12, labelRow))
        if (editing != null) {
            addView(host.label("حذف المنبه", 16f, Red).apply {
                gravity = Gravity.CENTER
                setPadding(host.dp(16), host.dp(12), host.dp(16), host.dp(12))
                onTap {
                    confirm(host, "حذف المنبه؟", "حذف", danger = true) {
                        Scheduler.cancel(host, editing.id)
                        Store.deleteAlarm(host, editing.id)
                        host.hideSheet()
                        host.refreshAlarms()
                    }
                }
            }, host.llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, t = 8))
        }
    }
}

private fun cardOf(ctx: Context, topDp: Int, vararg rows: View): View = ctx.card().apply {
    rows.forEach { addView(it) }
    layoutParams = ctx.llp(MATCH, WRAP, t = topDp, l = 16, r = 16)
}

private fun sheetRow(ctx: Context, title: String, value: TextView, onClick: () -> Unit): View = ctx.hStack().apply {
    setPaddingRelative(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))
    onTap(onClick)
    addView(ctx.label(title, 17f, Ink))
    addView(View(ctx), ctx.llp(0, 0, weight = 1f))
    addView(value, ctx.llp(WRAP, WRAP, l = 6))
    addView(ctx.glyph("chevron", Muted, 14), ctx.llp(14, 14))
}

/** A setting with a switch. The whole row toggles it, not only the small switch. */
private fun switchRow(ctx: Context, title: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
    val sw = SwitchView(ctx, onChange).apply { setState(checked) }
    return ctx.hStack().apply {
        setPaddingRelative(ctx.dp(16), ctx.dp(4), ctx.dp(16), ctx.dp(4))
        onTap { sw.performClick() }
        addView(ctx.label(title, 17f, Ink), ctx.llp(0, WRAP, weight = 1f))
        addView(sw, ctx.llp(56, 48, gravity = Gravity.CENTER_VERTICAL))
    }
}

/** Repeat picker: once, every day, weekdays, or chosen days. */
private fun showRepeatDialog(ctx: Context, current: Int, onPick: (Int) -> Unit) {
    var mask = current
    val list = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), ctx.dp(8))
    }
    fun drawRows() {
        list.removeAllViews()
        listOf("مرة" to 0, "يومياً" to AlarmMath.ALL_DAYS, "أيام العمل" to AlarmMath.WEEKDAYS).forEach { (name, v) ->
            list.addView(dayRow(ctx, name, mask == v) {
                mask = v
                drawRows()
            })
        }
        list.addView(ctx.label("أو اختر أياماً محددة", 13f, Muted).apply {
            setPadding(0, ctx.dp(10), 0, ctx.dp(6))
        })
        listOf(
            DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
        ).forEach { d ->
            val bit = AlarmMath.dayBit(d)
            list.addView(dayRow(ctx, AlarmMath.dayNameAr(d), (mask and bit) != 0) {
                mask = mask xor bit
                drawRows()
            })
        }
    }
    drawRows()
    AlertDialog.Builder(ctx)
        .setTitle("تكرار")
        .setView(list)
        .setPositiveButton("تم") { _, _ -> onPick(mask) }
        .setNegativeButton("إلغاء", null)
        .show()
}

private fun dayRow(ctx: Context, name: String, checked: Boolean, onClick: () -> Unit): View = ctx.hStack().apply {
    setPadding(0, ctx.dp(14), 0, ctx.dp(14))
    onTap(onClick)
    addView(ctx.label(name, 16f, Ink), ctx.llp(0, WRAP, weight = 1f))
    val mark: View = if (checked) ctx.glyph("check", Blue, 18) else View(ctx)
    addView(mark, ctx.llp(18, 18))
}
