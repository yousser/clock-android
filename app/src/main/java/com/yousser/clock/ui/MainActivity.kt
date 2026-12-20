package com.yousser.clock.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.yousser.clock.alarm.Scheduler
import com.yousser.clock.data.Store

/** A screen the activity can show: one of the four tabs, or a full-screen page from the menu. */
interface Screen {
    val view: View
    fun onShow() {}
    fun onHide() {}
}

class MainActivity : Activity() {
    private lateinit var body: FrameLayout
    private lateinit var bottom: FrameLayout
    private lateinit var tabBar: LinearLayout
    private lateinit var deleteBar: LinearLayout
    private lateinit var overlay: FrameLayout
    private lateinit var tabs: List<Screen>
    private val full = ArrayList<Screen>()
    private var current = 0
    private var ringtoneCallback: ((String) -> Unit)? = null

    /** Alarm multi-select lives here so the bottom bar can show the delete button. */
    var selectedAlarms: Set<Int> = emptySet()
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Theme.dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        // The whole screen is laid out right to left, as the Arabic design needs.
        val root = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Page)
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body = FrameLayout(this)
        tabBar = buildTabBar()
        deleteBar = buildDeleteBar()
        bottom = FrameLayout(this).apply {
            addView(tabBar, FrameLayout.LayoutParams(MATCH, WRAP))
            addView(deleteBar, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        column.addView(body, LinearLayout.LayoutParams(MATCH, 0, 1f))
        column.addView(bottom, LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))
        overlay = FrameLayout(this).apply { visibility = View.GONE }
        root.addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        tabs = listOf(AlarmPage(this), WorldPage(this), StopwatchPage(this), TimerPage(this))
        render()

        if (Build.VERSION.SDK_INT >= 33 && !notificationsOn()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh whichever page is on top, so the battery and notification statuses are current after returning from settings.
        (full.lastOrNull() ?: tabs[current]).onShow()
    }

    override fun onPause() {
        tabs.forEach { it.onHide() }
        super.onPause()
    }

    override fun onBackPressed() {
        when {
            overlay.visibility == View.VISIBLE -> hideSheet()
            full.isNotEmpty() -> {
                full.removeAt(full.size - 1).onHide()
                render()
            }
            selectedAlarms.isNotEmpty() -> setSelection(emptySet())
            else -> super.onBackPressed()
        }
    }

    fun notificationsOn(): Boolean =
        getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** Opens a full-screen page (menus and settings). Back returns to the page below. */
    fun openFull(screen: Screen) {
        full.add(screen)
        render()
    }

    fun openSettings() = openFull(SettingsPage(this))

    /** Opens the system ringtone picker; [onPicked] gets the chosen URI as text, or "" for none. */
    @Suppress("DEPRECATION")
    fun pickRingtone(intent: Intent, onPicked: (String) -> Unit) {
        ringtoneCallback = onPicked
        startActivityForResult(intent, RINGTONE_REQUEST)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RINGTONE_REQUEST) return
        val callback = ringtoneCallback ?: return
        ringtoneCallback = null
        if (resultCode == RESULT_OK) {
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            callback(uri?.toString() ?: "")
        }
    }

    fun refreshAlarms() {
        (tabs[0] as AlarmPage).reload()
    }

    fun setSelection(ids: Set<Int>) {
        selectedAlarms = ids
        updateBottom()
        (tabs[0] as AlarmPage).reload()
    }

    fun showTab(index: Int) {
        if (index == current && full.isEmpty()) return
        current = index
        full.clear()
        selectedAlarms = emptySet()
        render()
    }

    /** Shows [content] as a sheet over the current screen. Tapping outside closes it. */
    fun showSheet(content: View) {
        overlay.removeAllViews()
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(0x66000000)
            setOnClickListener { hideSheet() }
        }
        val radius = dpF(20f)
        val panelBg = GradientDrawable().apply {
            setColor(Page)
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }
        // The panel wraps its content. The scroll view is also WRAP, so it only scrolls when the
        // content is taller than the space under the 72dp top margin (long lists such as the city search).
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(content, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        val panel = FrameLayout(this).apply {
            background = panelBg
            isClickable = true
            addView(scroll, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        scrim.addView(panel, flp(MATCH, WRAP, Gravity.BOTTOM, t = 72))
        overlay.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
        overlay.visibility = View.VISIBLE
    }

    fun hideSheet() {
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        if (full.isEmpty()) tabs[current].onShow()
    }

    private fun render() {
        tabs.forEach { it.onHide() }
        body.removeAllViews()
        val top = full.lastOrNull()
        if (top != null) {
            body.addView(top.view, FrameLayout.LayoutParams(MATCH, MATCH))
            top.onShow()
        } else {
            val tab = tabs[current]
            body.addView(tab.view, FrameLayout.LayoutParams(MATCH, MATCH))
            tab.onShow()
        }
        updateBottom()
    }

    private fun updateBottom() {
        val tabsVisible = full.isEmpty()
        val deleting = tabsVisible && current == 0 && selectedAlarms.isNotEmpty()
        bottom.visibility = if (tabsVisible) View.VISIBLE else View.GONE
        tabBar.visibility = if (deleting) View.GONE else View.VISIBLE
        deleteBar.visibility = if (deleting) View.VISIBLE else View.GONE
        rebuildTabBar()
    }

    private fun buildTabBar(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(thinDivider())
        addView(LinearLayout(context).apply {
            tag = TAB_ROW
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Page)
            setPadding(0, dp(6), 0, dp(6))
        })
    }

    /** Four tabs in one row. In the right-to-left row the alarm tab sits on the right. */
    private fun rebuildTabBar() {
        val row = tabBar.findViewWithTag<LinearLayout>(TAB_ROW) ?: return
        row.removeAllViews()
        TABS.forEachIndexed { i, tab ->
            val (name, icon) = tab
            val selected = current == i && full.isEmpty()
            val item = vStack().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                onTap { showTab(i) }
                addView(glyph(icon, if (selected) Ink else Muted, 26, filled = selected),
                    llp(26, 26, gravity = Gravity.CENTER_HORIZONTAL))
                addView(label(name, 12f, if (selected) Ink else Muted, bold = selected).apply {
                    maxLines = 1
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                }, llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, t = 2))
            }
            row.addView(item, llp(0, WRAP, weight = 1f, gravity = Gravity.CENTER_VERTICAL))
        }
    }

    private fun buildDeleteBar(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(thinDivider())
        val item = vStack().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Page)
            setPadding(dp(24), dp(10), dp(24), dp(10))
            contentDescription = "حذف"
            onTap { confirmDeleteSelected() }
            addView(glyph("trash", Red, 26))
            addView(centred("حذف", 13f, Red, bold = true))
        }
        addView(item, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun confirmDeleteSelected() {
        val ids = selectedAlarms
        confirm(this, "حذف ${ids.size} منبه؟", "حذف", danger = true) {
            ids.forEach { id ->
                Scheduler.cancel(this, id)
                Store.deleteAlarm(this, id)
            }
            selectedAlarms = emptySet()
            updateBottom()
            refreshAlarms()
        }
    }

    companion object {
        private const val RINGTONE_REQUEST = 7
        private const val TAB_ROW = "tab_row"
        private val TABS = listOf("المنبه" to "alarm", "الساعة العالمية" to "world", "ساعة الإيقاف" to "stopwatch", "المؤقت" to "timer")
    }
}

/** Page title on the right; the menu button and actions sit on the left, in a left-to-right group. */
fun Context.pageHeader(title: String, onMenu: (() -> Unit)?, actions: List<View> = emptyList()): LinearLayout {
    val row = hStack()
    // The title sits on the 16dp screen margin the lists use. The 48dp icon boxes start 8dp in, so their glyphs stay inside the margin.
    row.setPaddingRelative(dp(8), dp(8), dp(16), 0)
    row.addView(label(title, 34f, Ink), llp(0, WRAP, weight = 1f))
    val group = hStack().apply { layoutDirection = View.LAYOUT_DIRECTION_LTR }
    if (onMenu != null) group.addView(iconButton("dots", Ink, "القائمة", onMenu).also { it.layoutParams = llp(48, 48) })
    actions.forEach { group.addView(it) }
    row.addView(group)
    return row
}

/** Blue or red confirmation dialog with a cancel button. */
fun confirm(ctx: Context, title: String, ok: String, danger: Boolean = false, onOk: () -> Unit) {
    val dialog = AlertDialog.Builder(ctx)
        .setTitle(title)
        .setPositiveButton(ok) { _, _ -> onOk() }
        .setNegativeButton("إلغاء", null)
        .create()
    dialog.show()
    if (danger) dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Red)
}
