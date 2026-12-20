package com.yousser.clock.ui

import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.yousser.clock.alarm.AlarmMath
import com.yousser.clock.alarm.Scheduler
import com.yousser.clock.data.Store

/** Settings opened from the three-dot button. Every row saves to Store straight away. */
class SettingsPage(private val host: MainActivity) : Screen {
    override val view: View = settingsPage(host, "الإعدادات") {
        var alarmTone = Store.alarmRingtone(host)
        var timerTone = Store.timerRingtone(host)

        section("إعدادات الساعة")
        link("تعديل وقت النظام", null) {
            host.startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
        }
        divider()

        section("الإعدادات العامة")
        val alarmValue = host.label(ringtoneTitle(host, alarmTone), 15f, Muted)
        link("نغمة المنبه", alarmValue) {
            host.pickRingtone(ringtoneIntent(RingtoneManager.TYPE_ALARM, alarmTone)) { picked ->
                alarmTone = picked.takeIf { it.isNotEmpty() }
                Store.setAlarmRingtone(host, alarmTone)
                alarmValue.text = ringtoneTitle(host, alarmTone)
            }
        }
        val timerValue = host.label(ringtoneTitle(host, timerTone), 15f, Muted)
        link("نغمة رنين المؤقت", timerValue) {
            host.pickRingtone(ringtoneIntent(RingtoneManager.TYPE_ALARM, timerTone)) { picked ->
                timerTone = picked.takeIf { it.isNotEmpty() }
                Store.setTimerRingtone(host, timerTone)
                timerValue.text = ringtoneTitle(host, timerTone)
            }
        }
        divider()
        volumeRow(Store.ringVolumePercent(host))
        dropdownRow(
            title = "صمت تلقائياً",
            subtitle = "حدد وقت الفاصل بعد كتم صوت التنبيهات والمؤقتات",
            options = Store.SILENCE_CHOICES,
            text = { "$it ${AlarmMath.minutesWord(it.toLong())}" },
            selected = Store.silenceMinutes(host)
        ) { Store.setSilenceMinutes(host, it) }
        divider()

        switchRow("صوت العجلات", "نقرة صوتية واهتزاز خفيف عند تحريك العجلات", Store.wheelSoundOn(host)) {
            Store.setWheelSoundOn(host, it)
        }
        divider()

        link("البطارية والتنبيهات", null) { host.openFull(HelpPage(host)) }
        link("إعدادات التنبيهات الإضافية", null) { host.openFull(ExtraSettingsPage(host)) }
    }
}

/** Extra alarm settings: snooze, volume keys, pre-ring, vibration and lock screen. */
class ExtraSettingsPage(private val host: MainActivity) : Screen {
    override val view: View = settingsPage(host, "إعدادات التنبيهات الإضافية") {
        switchRow("الاهتزاز عند رنين المنبه", null, Store.vibrateOn(host)) {
            Store.setVibrateOn(host, it)
        }
        divider()
        switchRow("صوت تصاعدي", "ارتفاع صوت التنبيه تدريجياً", Store.risingVolumeOn(host)) {
            Store.setRisingVolumeOn(host, it)
        }
        divider()
        dropdownRow(
            title = "غفوة",
            subtitle = null,
            options = Store.SNOOZE_CHOICES,
            text = { "$it ${AlarmMath.minutesWord(it.toLong())}" },
            selected = Store.snoozeMinutes(host)
        ) { Store.setSnoozeMinutes(host, it) }
        divider()
        dropdownRow(
            title = "عدد الغفوات",
            subtitle = "عدد مرات الغفوة المسموحة لكل رنين",
            options = Store.SNOOZE_LIMIT_CHOICES,
            text = { "$it مرات" },
            selected = Store.snoozeLimit(host)
        ) { Store.setSnoozeLimit(host, it) }
        divider()
        dropdownRow(
            title = "أزرار الصوت",
            subtitle = "تخصيص وظيفة زر الطاقة وأزرار مستوى الصوت أثناء الرنين",
            options = listOf(Store.VOLUME_SNOOZE, Store.VOLUME_STOP, Store.VOLUME_MUTE, Store.VOLUME_NONE),
            text = { volumeKeyLabel(it) },
            selected = Store.volumeKeyAction(host)
        ) { Store.setVolumeKeyAction(host, it) }
        divider()
        switchRow("الإشعار قبل الرنين", "عرض إشعار قبل رنين المنبهات بعشر دقائق", Store.preRingOn(host)) {
            Store.setPreRingOn(host, it)
            Scheduler.rescheduleAll(host)
        }
        divider()
        switchRow(
            "إظهار التنبيهات على شاشة القفل",
            "عرض التنبيهات التي ترن خلال 12 ساعة على شاشة القفل.",
            Store.lockScreenOn(host)
        ) {
            Store.setLockScreenOn(host, it)
        }
    }
}

/** Battery, notification and full-screen checks. The status refreshes each time the page is shown. */
class HelpPage(private val host: MainActivity) : Screen {
    private val cards = host.vStack()

    override val view: View = settingsPage(host, "البطارية والتنبيهات") {
        addView(
            host.label("لكي يرن المنبه في وقته حتى والتطبيق مغلق، تأكد من هذه الإعدادات.", 15f, Muted),
            host.llp(MATCH, WRAP, b = 16)
        )
        addView(cards, host.llp(MATCH, WRAP))
    }

    override fun onShow() {
        fill()
    }

    private fun fill() {
        cards.removeAllViews()
        val pkgUri = Uri.parse("package:${host.packageName}")

        val batteryOk = host.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(host.packageName)
        card(
            title = "توفير البطارية",
            body = "اجعل التطبيق بلا قيود بطارية حتى لا يوقفه الهاتف.",
            status = if (batteryOk) "التطبيق بلا قيود" else "مقيّد: قد يتأخر المنبه",
            ok = batteryOk,
            button = if (batteryOk) null else "فتح الإعداد"
        ) {
            open(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            )
        }

        card(
            title = "المنبهات الدقيقة",
            body = "هذا التطبيق يستخدم نظام المنبهات الرسمي، ولا يحتاج إذناً إضافياً.",
            status = "لا يلزم إجراء",
            ok = true,
            button = null
        ) { }

        val notifOk = host.notificationsOn()
        card(
            title = "الإشعارات",
            body = "تحتاج الإشعارات لعرض شاشة الرنين وزر الإيقاف.",
            status = if (notifOk) "مفعلة" else "متوقفة",
            ok = notifOk,
            button = if (notifOk) null else "فتح الإشعارات"
        ) {
            open(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, host.packageName),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            )
        }

        val fullScreenOk = if (Build.VERSION.SDK_INT >= 34) {
            host.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }
        card(
            title = "الشاشة الكاملة عند الرنين",
            body = "على أندرويد 14 وما بعده، اسمح للتطبيق بعرض شاشة الرنين فوق القفل.",
            status = if (fullScreenOk) "مسموح" else "غير مسموح",
            ok = fullScreenOk,
            button = if (fullScreenOk || Build.VERSION.SDK_INT < 34) null else "فتح الإعداد"
        ) {
            open(
                Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", pkgUri),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            )
        }
    }

    private fun open(intent: Intent, fallback: Intent?) {
        try {
            host.startActivity(intent)
        } catch (e: Exception) {
            fallback?.let {
                try {
                    host.startActivity(it)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun card(
        title: String,
        body: String,
        status: String,
        ok: Boolean,
        button: String?,
        onButton: () -> Unit
    ) {
        val box = host.card().apply {
            setPadding(host.dp(16), host.dp(16), host.dp(16), host.dp(16))
        }
        box.addView(host.label(title, 18f, Ink, bold = true), host.llp(MATCH, WRAP))
        box.addView(host.label(body, 14f, Muted), host.llp(MATCH, WRAP, t = 8))
        box.addView(host.label(status, 14f, if (ok) BlueText else Red, bold = true), host.llp(MATCH, WRAP, t = 8))
        if (button != null) {
            box.addView(
                host.label(button, 15f, BlueText, bold = true).apply {
                    // A 48dp tall target; the text sits centred in it.
                    gravity = Gravity.CENTER_VERTICAL
                    onTap(onButton)
                },
                host.llp(WRAP, 48, t = 8)
            )
        }
        cards.addView(box, host.llp(MATCH, WRAP, b = 16))
    }
}

/** Shared page frame: a back button and title, then a scrolling list built by [build]. */
private fun settingsPage(host: MainActivity, title: String, build: LinearLayout.() -> Unit): View {
    val list = host.vStack().apply(build)
    val header = host.hStack().apply {
        setPaddingRelative(host.dp(8), host.dp(8), host.dp(16), host.dp(8))
        addView(host.iconButton("back", Ink, "رجوع") { host.onBackPressed() }, host.llp(48, 48))
        addView(host.label(title, 30f, Ink), host.llp(0, WRAP, weight = 1f, l = 4))
    }
    val scroll = ScrollView(host).apply {
        clipToPadding = false
        // 16dp side margin, the same as the other pages.
        setPadding(host.dp(16), 0, host.dp(16), host.dp(8))
        addView(list, FrameLayout.LayoutParams(MATCH, WRAP))
    }
    return host.vStack().apply {
        addView(header, host.llp(MATCH, WRAP))
        addView(scroll, host.llp(MATCH, 0, weight = 1f))
    }
}

/** Settings row spacing: 12dp above and below, at least 56dp for a one-line row and 72dp for a row with a subtitle. */
private const val ROW_MIN_ONE_LINE = 56
private const val ROW_MIN_TWO_LINES = 72

private fun View.rowFrame(minHeightDp: Int) {
    minimumHeight = context.dp(minHeightDp)
    setPaddingRelative(0, context.dp(12), 0, context.dp(12))
}

private fun LinearLayout.section(text: String) {
    with(context) {
        addView(label(text, 14f, BlueText), llp(MATCH, WRAP, t = 24, b = 8))
    }
}

private fun LinearLayout.divider() {
    with(context) {
        addView(thinDivider(), llp(MATCH, 1))
    }
}

/** A row that opens something; [value] is shown before the chevron. */
private fun LinearLayout.link(title: String, value: TextView?, onClick: () -> Unit) {
    with(context) {
        val row = hStack().apply {
            rowFrame(ROW_MIN_ONE_LINE)
            onTap(onClick)
        }
        row.addView(label(title, 17f, Ink), llp(0, WRAP, weight = 1f))
        if (value != null) row.addView(value, llp(WRAP, WRAP, r = 8))
        row.addView(glyph("chevron", Muted, 18), llp(18, 18))
        addView(row, llp(MATCH, WRAP))
    }
}

private fun Context.textColumn(title: String, subtitle: String?): LinearLayout = vStack().apply {
    addView(label(title, 17f, Ink), llp(MATCH, WRAP))
    if (subtitle != null) addView(label(subtitle, 13f, Muted), llp(MATCH, WRAP, t = 4))
}

private fun LinearLayout.switchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val sw = SwitchView(context) { onChange(it) }
    sw.setState(checked)
    with(context) {
        // The whole row toggles, not only the text. The 48dp switch box sets the row height, so the row is a 48dp target.
        val row = hStack().apply {
            rowFrame(if (subtitle == null) ROW_MIN_ONE_LINE else ROW_MIN_TWO_LINES)
            onTap { sw.performClick() }
        }
        row.addView(textColumn(title, subtitle), llp(0, WRAP, weight = 1f, r = 12))
        row.addView(sw, llp(56, 48, gravity = Gravity.CENTER_VERTICAL))
        addView(row, llp(MATCH, WRAP))
    }
}

/** A value that opens a single-choice list in a dialog. Saves the choice straight away. */
private fun <T> LinearLayout.dropdownRow(
    title: String,
    subtitle: String?,
    options: List<T>,
    text: (T) -> String,
    selected: T,
    onPick: (T) -> Unit
) {
    var current = selected
    with(context) {
        val value = label(text(selected), 15f, Muted)
        val row = hStack().apply {
            gravity = Gravity.CENTER_VERTICAL
            rowFrame(if (subtitle == null) ROW_MIN_ONE_LINE else ROW_MIN_TWO_LINES)
        }
        row.addView(textColumn(title, subtitle), llp(0, WRAP, weight = 1f, r = 12))
        // The choice box is 48dp tall so the whole value is an easy target.
        val choice = hStack().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(4), 0, dp(4), 0)
            onTap {
                val labels: Array<CharSequence> = options.map { text(it) as CharSequence }.toTypedArray()
                AlertDialog.Builder(this@with)
                    .setTitle(title)
                    .setSingleChoiceItems(labels, options.indexOf(current)) { dialog, which ->
                        dialog.dismiss()
                        current = options[which]
                        value.text = text(current)
                        onPick(current)
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            addView(glyph("selector", Muted, 18), llp(18, 18, r = 4))
            addView(value)
        }
        row.addView(choice, llp(WRAP, 48))
        addView(row, llp(MATCH, WRAP))
    }
}

/** Ring volume from 10 to 100 percent. Saves as the member moves it. */
private fun LinearLayout.volumeRow(initial: Int) {
    with(context) {
        addView(label("مستوى صوت نغمة الرنين", 17f, Ink), llp(MATCH, WRAP, t = 24))
    }
    val appContext = context
    val bar = SeekBar(context)
    bar.apply {
        // Pin the direction on the SeekBar itself: the framework places the thumb with this direction,
        // and the track reads it back, so fill and thumb cannot resolve differently from an LTR ancestor.
        // Arabic (and the other right-to-left languages) get RTL: the slider starts at the right edge.
        layoutDirection = if (isRtlLanguage(appContext.resources.configuration)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        max = 90
        progress = (initial - 10).coerceIn(0, 90)
        progressDrawable = SliderTrack(appContext, bar)
        setThumb(SliderThumb(appContext))
        // The thumb is 32dp with its shadow; an 11dp offset keeps the 22dp disc at the track ends.
        setThumbOffset(appContext.dp(11))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) Store.setRingVolumePercent(appContext, progress + 10)
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })
    }
    with(context) {
        // 48dp tall slider, 4dp above and 16dp below: room before the next row.
        addView(bar, llp(MATCH, 48, t = 4, b = 16))
    }
}

private fun isRtlLanguage(config: android.content.res.Configuration): Boolean {
    val language = if (config.locales.isEmpty) "" else config.locales[0].language
    return language in setOf("ar", "fa", "he", "iw", "ur")
}

private fun volumeKeyLabel(action: String): String = when (action) {
    Store.VOLUME_SNOOZE -> "غفوة"
    Store.VOLUME_STOP -> "إيقاف"
    Store.VOLUME_MUTE -> "كتم الصوت"
    else -> "بدون"
}

/** Name of the chosen ringtone, or the default label when none is set. */
fun ringtoneTitle(ctx: Context, uri: String?): String {
    if (uri.isNullOrEmpty()) return "الافتراضية"
    return try {
        RingtoneManager.getRingtone(ctx, Uri.parse(uri))?.getTitle(ctx) ?: "مخصصة"
    } catch (_: Exception) {
        "مخصصة"
    }
}

private fun ringtoneIntent(type: Int, current: String?): Intent =
    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let { Uri.parse(it) })
