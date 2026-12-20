package com.yousser.clock.ui

import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import com.yousser.clock.data.Store
import com.yousser.clock.util.Fmt
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.TimeZone

/** The world clock tab: analogue face, local digital time, and a card per saved city. */
class WorldPage(private val host: MainActivity) : Screen {
    private class CityRow(val zone: String, val date: TextView, val time: TextView)

    private val handler = Handler(Looper.getMainLooper())
    private val analog = AnalogView(host)
    private val secondsText = host.centred("", 40f, Ink)
    private val localText = host.centred("", 15f, Muted)
    private val cityList = host.vStack()
    private val rows = ArrayList<CityRow>()

    private val ticker = object : Runnable {
        override fun run() {
            refreshTimes()
            handler.postDelayed(this, 500)
        }
    }

    override val view: View = buildView()

    private fun buildView(): View {
        val header = host.pageHeader(
            "الساعة العالمية",
            { host.openSettings() },
            listOf(host.iconButton("plus", Ink, "إضافة مدينة") { openAddSheet() })
        )
        val clockBox = host.vStack().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(analog, host.llp(280, 280, gravity = Gravity.CENTER_HORIZONTAL, t = 8, b = 12))
            addView(secondsText, host.llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL, t = 12))
            addView(localText, host.llp(WRAP, WRAP, gravity = Gravity.CENTER_HORIZONTAL))
        }
        val scroll = ScrollView(host).apply {
            clipToPadding = false
            setPadding(host.dp(16), 0, host.dp(16), host.dp(24))
            addView(host.vStack().apply {
                addView(clockBox, host.llp(MATCH, WRAP))
                addView(cityList, host.llp(MATCH, WRAP, t = 8))
            }, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        return host.vStack().apply {
            addView(header, host.llp(MATCH, WRAP))
            addView(scroll, host.llp(MATCH, 0, weight = 1f))
        }
    }

    override fun onShow() {
        rebuildCities()
        refreshTimes()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onHide() {
        handler.removeCallbacks(ticker)
    }

    private fun rebuildCities() {
        cityList.removeAllViews()
        rows.clear()
        Store.cities(host).forEach { zone ->
            val date = host.label("", 14f, Muted)
            val time = host.label("", 36f, Ink)
            val card = host.hStack().apply {
                background = host.roundedDp(CardBg, 18)
                clipToOutline = true
                setPaddingRelative(host.dp(20), host.dp(14), host.dp(20), host.dp(14))
                onTap {}
                setOnLongClickListener {
                    removeCity(zone)
                    true
                }
                addView(host.vStack().apply {
                    addView(host.label(Fmt.cityName(zone), 20f, Ink), host.llp(MATCH, WRAP))
                    addView(date, host.llp(MATCH, WRAP))
                }, host.llp(0, WRAP, weight = 1f))
                addView(time, host.llp(WRAP, WRAP))
            }
            cityList.addView(card, host.llp(MATCH, WRAP, b = 10))
            rows.add(CityRow(zone, date, time))
        }
        refreshTimes()
    }

    private fun refreshTimes() {
        val now = Date()
        val local = LocalTime.now()
        analog.setTime(local.hour, local.minute, local.second)
        secondsText.text = Fmt.clockSeconds(now)
        localText.text = "الوقت المحلي · ${Fmt.dayMonth(now)}"
        rows.forEach { row ->
            val tz = TimeZone.getTimeZone(row.zone)
            val zoneId = try { ZoneId.of(row.zone) } catch (e: Exception) { ZoneId.systemDefault() }
            row.date.text = "${Fmt.dayMonth(now, tz)} | ${Fmt.offsetText(zoneId)}"
            row.time.text = Fmt.clock(now, tz)
        }
    }

    private fun removeCity(zone: String) {
        confirm(host, "حذف ${Fmt.cityName(zone)}؟", "حذف", danger = true) {
            Store.saveCities(host, Store.cities(host) - zone)
            rebuildCities()
        }
    }

    private fun openAddSheet() {
        host.showSheet(addCitySheet(host) { zone ->
            val existing = Store.cities(host)
            if (zone !in existing) Store.saveCities(host, existing + zone)
            // Closing the sheet re-shows this tab, which rebuilds the city list.
            host.hideSheet()
        })
    }
}

/** Sheet for adding a city: a search box and the list of matching zones. */
private fun addCitySheet(host: MainActivity, onPick: (String) -> Unit): View {
    val existing = Store.cities(host).toSet()
    val all = ZoneId.getAvailableZoneIds()
        .filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
        .sorted()
    val results = host.vStack()

    fun draw(query: String) {
        results.removeAllViews()
        val q = query.trim()
        all.asSequence()
            .filter { q.isEmpty() || it.contains(q, ignoreCase = true) || Fmt.cityName(it).contains(q, ignoreCase = true) }
            .take(200)
            .forEach { zone ->
                results.addView(cityChoice(host, zone, zone in existing) { onPick(zone) }, host.llp(MATCH, WRAP))
            }
    }

    val search = EditText(host).apply {
        hint = "ابحث عن مدينة"
        setHintTextColor(Faint)
        setTextColor(Ink)
        textSize = 17f
        setSingleLine(true)
        background = null
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                draw(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }
    draw("")

    val top = host.hStack().apply {
        setPaddingRelative(host.dp(12), host.dp(8), host.dp(12), host.dp(8))
        addView(host.iconButton("close", Ink, "إغلاق") { host.hideSheet() })
        addView(host.centred("إضافة مدينة", 20f, Ink), host.llp(0, WRAP, weight = 1f))
        addView(View(host), host.llp(48, 48))
    }
    val searchCard = host.card().apply {
        setPaddingRelative(host.dp(16), host.dp(4), host.dp(16), host.dp(4))
        addView(search, host.llp(MATCH, WRAP))
    }
    return host.vStack().apply {
        setPadding(0, 0, 0, host.dp(24))
        addView(top, host.llp(MATCH, WRAP))
        addView(searchCard, host.llp(MATCH, WRAP, t = 8, l = 16, r = 16))
        addView(results, host.llp(MATCH, WRAP, t = 4))
    }
}

private fun cityChoice(host: MainActivity, zone: String, isExisting: Boolean, onClick: () -> Unit): View =
    host.hStack().apply {
        setPaddingRelative(host.dp(16), host.dp(14), host.dp(16), host.dp(14))
        onTap(onClick)
        addView(host.vStack().apply {
            addView(host.label(Fmt.cityName(zone), 17f, Ink), host.llp(MATCH, WRAP))
            addView(host.label(zone, 13f, Muted), host.llp(MATCH, WRAP))
        }, host.llp(0, WRAP, weight = 1f))
        if (isExisting) addView(host.glyph("check", Blue, 18), host.llp(18, 18))
    }
