package com.mepankaja.usage

import android.app.*
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.app.usage.*
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import android.widget.*
import java.util.Calendar
import kotlin.concurrent.thread

class Stat(val pkg: String) {
    var time = 0L; var opens = 0; var last = 0L; var wifi = 0L; var mobile = 0L
    val sessions = mutableListOf<Pair<Long, Long>>()
    val screens = mutableMapOf<String, Int>()
}

class MainActivity : Activity() {
    private var days = 1
    private var sort = 0
    private var page = 0
    private var animate = true
    private var animated = -1
    private var pulse: android.animation.ObjectAnimator? = null
    private val ticker = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() { load(true); ticker.postDelayed(this, 15000) }
    }
    private var rows = listOf<Stat>()
    private var screen = 0L
    private var unlocks = 0
    private lateinit var tabRow: LinearLayout
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private lateinit var dash: LinearLayout
    private lateinit var header: TextView
    private lateinit var list: ListView

    private val orange = 0xFFFF7A18.toInt()
    private val palette = intArrayOf(orange, 0xFFFF4D8D.toInt(), 0xFF9B6DFF.toInt(), 0xFF22D3EE.toInt(), 0xFF4ADE80.toInt(), 0xFFFFC928.toInt())
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun glass(tint: Int = Color.WHITE, radius: Int = 20) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(tint and 0xFFFFFF or 0x38000000, tint and 0xFFFFFF or 0x10000000)
    ).apply { cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0x40FFFFFF) }

    private fun glow(color: Int, x: Float, y: Float) = GradientDrawable().apply {
        gradientType = GradientDrawable.RADIAL_GRADIENT
        gradientRadius = dp(280).toFloat()
        setGradientCenter(x, y)
        colors = intArrayOf(color and 0xFFFFFF or 0x66000000, color and 0xFFFFFF)
    }

    private fun txt(t: String, sp: Float, color: Int = Color.WHITE) =
        TextView(this).apply { text = t; textSize = sp; setTextColor(color) }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun wide(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        days = prefs.getInt("days", 1)
        val root = column().apply {
            fitsSystemWindows = true
            setPadding(dp(16), dp(16), dp(16), 0)
            background = LayerDrawable(arrayOf(ColorDrawable(0xFF0E0B16.toInt()),
                glow(orange, 0.9f, 0.05f), glow(palette[2], 0f, 0.55f), glow(palette[1], 1f, 0.9f)))
        }
        header = txt("", 16f).apply { background = glass(orange, 28); setPadding(dp(20), dp(20), dp(20), dp(20)) }
        val row = LinearLayout(this)
        val tabs = listOf("Today" to 1, "7 days" to 7).map { (name, d) ->
            txt(name, 15f).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(12))
                row.addView(this, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
            } to d
        }
        fun paint() = tabs.forEach { (v, d) -> v.background = glass(if (d == days) orange else Color.WHITE, 50) }
        tabs.forEach { (v, d) -> v.setOnClickListener { days = d; paint(); bounce(v); animated = -1; load() } }
        paint()
        list = ListView(this).apply {
            divider = ColorDrawable(Color.TRANSPARENT); dividerHeight = dp(10)
            clipToPadding = false; setPadding(0, 0, 0, dp(16))
        }
        dash = column().apply { setPadding(0, 0, 0, dp(10)) }
        list.addHeaderView(dash, null, false)
        root.addView(txt(DateFormat.format("EEEE, d MMMM", System.currentTimeMillis()).toString().uppercase(), 11f, 0xFFD6D0E0.toInt()).apply { letterSpacing = 0.12f })
        root.addView(txt("Usage Tracker", 28f, orange).apply { typeface = Typeface.DEFAULT_BOLD })
        val live = txt("● LIVE • updates every 15s", 11f, 0xFF4ADE80.toInt())
        pulse = android.animation.ObjectAnimator.ofFloat(live, "alpha", 1f, 0.25f).apply {
            duration = 900; repeatCount = -1; repeatMode = android.animation.ValueAnimator.REVERSE; start()
        }
        root.addView(live)
        root.addView(header, wide(12)); root.addView(row, wide(12)); root.addView(list, wide(12))
        tabRow = row
        (list.layoutParams as LinearLayout.LayoutParams).apply { height = 0; weight = 1f }
        val dock = LinearLayout(this).apply {
            background = glass(orange, 40); setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val items = listOf("Home", "Apps", "Limits", "History", "Settings").mapIndexed { i, name ->
            txt(name, 12f).apply {
                setCompoundDrawablesWithIntrinsicBounds(0, listOf(R.drawable.ic_home, R.drawable.ic_apps, R.drawable.ic_limits, R.drawable.ic_history, R.drawable.ic_settings)[i], 0, 0)
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(6))
                dock.addView(this, LinearLayout.LayoutParams(dp(62), -2))
            }
        }
        fun mark() = items.forEachIndexed { i, v -> v.background = if (i == minOf(page, 4)) glass(orange, 32) else null
            v.compoundDrawableTintList = ColorStateList.valueOf(if (i == minOf(page, 4)) 0xFFFFB45C.toInt() else 0xFFD6D0E0.toInt()) }
        items.forEachIndexed { i, v -> v.setOnClickListener { page = i; mark(); bounce(v); animate = true; animated = -1; render(); list.setSelection(0) } }
        mark()
        root.addView(dock, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; setMargins(0, dp(8), 0, dp(12)) })
        setContentView(root)
        if (b == null) {
            val splash = android.widget.FrameLayout(this).apply { setBackgroundColor(0xFF0E0B16.toInt()); isClickable = true }
            val logo = ImageView(this).apply { setImageResource(R.mipmap.ic_launcher); scaleX = 0.3f; scaleY = 0.3f; alpha = 0f }
            splash.addView(logo, android.widget.FrameLayout.LayoutParams(dp(120), dp(120), Gravity.CENTER))
            addContentView(splash, ViewGroup.LayoutParams(-1, -1))
            logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(600).setInterpolator(android.view.animation.OvershootInterpolator()).start()
            splash.animate().alpha(0f).setStartDelay(900).setDuration(300).withEndAction { (splash.parent as ViewGroup).removeView(splash) }.start()
        }
    }

    override fun onResume() {
        super.onResume(); animate = true; animated = -1; load()
        pulse?.resume()
        ticker.postDelayed(refresh, 15000)
    }

    override fun onPause() { super.onPause(); pulse?.pause(); ticker.removeCallbacks(refresh) }

    private fun enter(v: View, order: Int) {
        v.alpha = 0f; v.translationY = dp(28).toFloat()
        v.animate().alpha(1f).translationY(0f).setStartDelay(order * 60L).setDuration(380)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    private fun bounce(v: View) {
        v.scaleX = 0.85f; v.scaleY = 0.85f
        v.animate().scaleX(1f).scaleY(1f).setDuration(350).setInterpolator(android.view.animation.OvershootInterpolator()).start()
    }

    @Suppress("DEPRECATION")
    private fun allowed() = getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED

    private fun load(silent: Boolean = false) {
        if (silent && !allowed()) return
        if (!allowed()) {
            header.visibility = View.VISIBLE
            header.text = "One step left\n\nAllow usage access so your stats can be shown. Your data stays on this phone.\n\nTAP TO ALLOW ›"
            header.setOnClickListener { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
            return
        }
        if (!silent) { header.visibility = View.VISIBLE; header.text = "Loading…" }
        val period = days
        thread {
            val now = System.currentTimeMillis()
            val start = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, 1 - period)
            }.timeInMillis
            val map = mutableMapOf<String, Stat>()
            fun stat(p: String) = map.getOrPut(p) { Stat(p) }

            var cur: String? = null; var since = 0L; var paused = 0L
            var on: Long? = null; var seenScreen = false; var screen = 0L; var unlocks = 0
            fun close(t: Long) {
                cur?.let {
                    val end = if (paused > 0) paused else t
                    stat(it).apply { time += end - since; last = end; sessions.add(since to end) }
                }
                cur = null; paused = 0
            }
            val events = getSystemService(UsageStatsManager::class.java).queryEvents(start, now)
            val e = UsageEvents.Event()
            while (events.getNextEvent(e)) {
                val t = e.timeStamp
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        val p = e.packageName
                        if (p == cur && (paused == 0L || t - paused < 2000)) paused = 0
                        else { close(t); cur = p; since = t; stat(p).opens++ }
                        val name = e.className?.substringAfterLast('.') ?: "?"
                        stat(p).screens.merge(name, 1, Int::plus)
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED -> if (e.packageName == cur) paused = t
                    UsageEvents.Event.SCREEN_INTERACTIVE -> { on = t; seenScreen = true }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                        close(t)
                        screen += on?.let { t - it } ?: if (!seenScreen) t - start else 0L
                        on = null; seenScreen = true
                    }
                    UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
                }
            }
            close(now)
            on?.let { screen += now - it }

            val byUid = mutableMapOf<Int, Pair<Long, Long>>()
            val net = getSystemService(NetworkStatsManager::class.java)
            for (type in listOf(ConnectivityManager.TYPE_WIFI, ConnectivityManager.TYPE_MOBILE)) {
                try {
                    net.querySummary(type, null, start, now).use { s ->
                        val bk = NetworkStats.Bucket()
                        while (s.hasNextBucket()) {
                            s.getNextBucket(bk)
                            val (w, m) = byUid[bk.uid] ?: (0L to 0L)
                            val n = bk.rxBytes + bk.txBytes
                            byUid[bk.uid] = if (type == ConnectivityManager.TYPE_WIFI) w + n to m else w to m + n
                        }
                    }
                } catch (_: Exception) {}
            }
            for (a in packageManager.getInstalledApplications(0)) {
                val (w, m) = byUid.remove(a.uid) ?: continue
                stat(a.packageName).apply { wifi = w; mobile = m }
            }
            val rows = map.values.sortedByDescending { it.time }
            runOnUiThread {
                if (period == days) {
                    animate = !silent
                    val scroll = list.onSaveInstanceState()
                    show(rows, screen, unlocks)
                    if (silent && scroll != null) list.onRestoreInstanceState(scroll)
                }
            }
        }
    }

    private fun dur(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}m ${ms / 1000 % 60}s"
    private fun size(n: Long) = Formatter.formatShortFileSize(this, n)
    private fun label(p: String) = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
    } catch (_: Exception) { p }

    private fun show(r: List<Stat>, sc: Long, un: Int) {
        rows = r; screen = sc; unlocks = un
        header.visibility = View.GONE
        render()
    }

    private var accent = 0
    private fun card(title: String, value: String, tap: (() -> Unit)? = null) {
        val color = palette[accent++ % palette.size]
        val v = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = glass(color, 18); setPadding(dp(14), dp(14), dp(16), dp(14)) }
        val icon = when (title) {
            "Model", "Brand / device" -> R.drawable.ic_c_model
            "Processor", "RAM" -> R.drawable.ic_c_chip
            "Display" -> R.drawable.ic_c_display
            "Storage" -> R.drawable.ic_c_storage
            "Battery", "Phone battery usage" -> R.drawable.ic_c_battery
            "Time since restart", "Default period" -> R.drawable.ic_c_clock
            "Android", "Usage access", "System apps" -> R.drawable.ic_c_shield
            else -> R.drawable.ic_c_info
        }
        v.addView(ImageView(this).apply { setImageResource(icon); background = pill(color and 0xFFFFFF or 0x55000000); setPadding(dp(10), dp(10), dp(10), dp(10)) }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val col = column().apply { setPadding(dp(14), 0, 0, 0) }
        col.addView(txt(title.uppercase(), 11f, color))
        col.addView(txt(value, 16f).apply { typeface = Typeface.DEFAULT_BOLD })
        v.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        tap?.let { a -> v.addView(txt("›", 26f, color)); v.setOnClickListener { a() } }
        dash.addView(v, wide(8))
    }

    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(50).toFloat() }

    private fun open(action: String) = try { startActivity(Intent(action)) } catch (_: Exception) {}

    private fun device() {
        val mem = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val disk = StatFs(Environment.getDataDirectory().path)
        val bat = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val dm = resources.displayMetrics
        card("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
        card("Brand / device", "${Build.BRAND} / ${Build.DEVICE}")
        card("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nSecurity patch ${Build.VERSION.SECURITY_PATCH}")
        card("Processor", "${Build.HARDWARE} • ${Build.SUPPORTED_ABIS.firstOrNull()}")
        card("Display", "${dm.widthPixels} × ${dm.heightPixels} (app area) • ${dm.densityDpi} dpi")
        card("RAM", "${size(mem.availMem)} free of ${size(mem.totalMem)}")
        card("Storage", "${size(disk.availableBytes)} free of ${size(disk.totalBytes)}")
        card("Battery", "${bat?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)}% • ${(bat?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10.0} °C • ${bat?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)} mV\n${if ((bat?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) > 0) "Plugged in" else "On battery"}")
        card("Time since restart", dur(SystemClock.elapsedRealtime()))
    }

    private fun settings() {
        card("Default period", if (prefs.getInt("days", 1) == 1) "Today (tap to change)" else "7 days (tap to change)") {
            prefs.edit().putInt("days", if (prefs.getInt("days", 1) == 1) 7 else 1).apply(); render()
        }
        card("System apps", if (prefs.getBoolean("hide", false)) "Hidden in lists (tap to show)" else "Shown (tap to hide)") {
            prefs.edit().putBoolean("hide", !prefs.getBoolean("hide", false)).apply(); render()
        }
        card("Usage access", "Open permission settings") { open(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        card("Phone battery usage", "Open the system battery screen") { open(Intent.ACTION_POWER_USAGE_SUMMARY) }
        card("Device info", "Model, Android, storage, battery") { page = 5; render(); list.setSelection(0) }
        card("Clear limits", "Remove every app restriction") { getSharedPreferences("limits", MODE_PRIVATE).edit().clear().apply() }
        card("About", "Usage Tracker 1.1 by Pankaja Meher")
    }

    private fun limits() {
        val on = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("$packageName/") == true
        card("Blocking service", if (on) "On" else "Off: tap, then enable Usage Tracker") { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        val all = getSharedPreferences("limits", MODE_PRIVATE).all
        if (all.isEmpty()) card("No restrictions", "Tap an app, then Block this app")
        all.forEach { (pkg, value) ->
            val until = value as Long
            val left = until - System.currentTimeMillis()
            val state = when {
                until == Long.MAX_VALUE -> "Permanent"
                left > 0 -> "Blocked for ${dur(left)}"
                else -> "Expired"
            }
            card(label(pkg), "$state • tap to remove") { getSharedPreferences("limits", MODE_PRIVATE).edit().remove(pkg).apply(); render() }
        }
    }

    private fun history() {
        val recent = rows.flatMap { r -> r.sessions.map { r.pkg to it } }.sortedByDescending { it.second.first }.take(100)
        if (recent.isEmpty()) card("No history", "Use a few apps, then come back")
        recent.forEach { (pkg, t) -> card(label(pkg), "${DateFormat.format("dd MMM, HH:mm", t.first)} • ${dur(t.second - t.first)}") }
    }

    private fun block(pkg: String) {
        val names = arrayOf("15 minutes", "30 minutes", "1 hour", "2 hours", "3 hours", "6 hours", "12 hours", "24 hours", "Permanent")
        val minutes = longArrayOf(15, 30, 60, 120, 180, 360, 720, 1440, 0)
        AlertDialog.Builder(this).setTitle("Block ${label(pkg)}").setItems(names) { _, i ->
            val until = if (minutes[i] == 0L) Long.MAX_VALUE else System.currentTimeMillis() + minutes[i] * 60000
            getSharedPreferences("limits", MODE_PRIVATE).edit().putLong(pkg, until).apply()
            Toast.makeText(this, "Saved. Turn on the blocking service in Limits.", Toast.LENGTH_LONG).show()
        }.show()
    }

    private fun system(p: String) = try {
        packageManager.getApplicationInfo(p, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
    } catch (_: Exception) { false }

    private fun render() {
        tabRow.visibility = if (page < 2 || page == 3) View.VISIBLE else View.GONE
        val visible = if (prefs.getBoolean("hide", false)) rows.filterNot { system(it.pkg) } else rows
        val sorted = visible.sortedByDescending { listOf(it.time, it.opens.toLong(), it.wifi + it.mobile)[sort] }
        val shown = when (page) { 0 -> visible.take(5); 1 -> sorted; else -> emptyList() }
        val level = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        header.visibility = View.GONE
        dash.removeAllViews()
        accent = 0
        if (page == 2) limits()
        if (page == 3) history()
        if (page == 4) settings()
        if (page == 5) { card("Back to settings", "Device info") { page = 4; render() }; device() }
        if (page == 0) {
        val top = rows.take(5).map { it.time.toFloat() }
        val rest = rows.drop(5).sumOf { it.time }.toFloat()
        val ring = Chart(this, (top + rest).toFloatArray(), palette, true, animate = animate, center = "${screen / 3600000}h ${screen / 60000 % 60}m")
        ring.background = glass(radius = 28)
        dash.addView(ring, LinearLayout.LayoutParams(-1, dp(230)))

        val tiles = LinearLayout(this)
        listOf("$unlocks\nUnlocks", "${rows.sumOf { it.opens }}\nOpens",
            "${size(rows.sumOf { it.wifi + it.mobile })}\nData", "$level%\nBattery").forEachIndexed { i, t ->
            tiles.addView(txt(t, 13f).apply { gravity = Gravity.CENTER; background = glass(palette[i], 16); setPadding(0, dp(12), 0, dp(12)) },
                LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        dash.addView(tiles, wide(10))

        val hours = FloatArray(24)
        val cal = Calendar.getInstance()
        rows.flatMap { it.sessions }.forEach { (from, to) ->
            var t = from
            while (t < to) {
                cal.timeInMillis = t
                val h = cal.get(Calendar.HOUR_OF_DAY)
                val next = minOf(to, t + 3600000 - (cal.get(Calendar.MINUTE) * 60000 + cal.get(Calendar.SECOND) * 1000 + cal.get(Calendar.MILLISECOND)))
                hours[h] += (next - t).toFloat()
                t = next
            }
        }
        dash.addView(txt("When you use your phone", 16f, orange).apply { typeface = Typeface.DEFAULT_BOLD }, wide(18))
        dash.addView(Chart(this, hours, palette, false, "", animate).apply { background = glass() }, LinearLayout.LayoutParams(-1, dp(120)).apply { topMargin = dp(6) })
        dash.addView(txt("12 AM               6 AM               12 PM               6 PM", 10f, 0xFFD6D0E0.toInt()), wide(4))
        dash.addView(txt("Top apps", 16f, orange).apply { typeface = Typeface.DEFAULT_BOLD }, wide(18))
        if (rows.isEmpty()) card("Nothing yet", "Use a few apps, then come back")

        }
        if (page == 1) {
        val seg = LinearLayout(this).apply { background = glass(radius = 50); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        listOf("Time", "Opens", "Data").forEachIndexed { i, name ->
            seg.addView(txt(name, 14f).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
                if (i == sort) background = pill(orange)
                setOnClickListener { sort = i; render() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        dash.addView(seg, wide(2))
        }
        val max = shown.maxOfOrNull { it.time }?.coerceAtLeast(1) ?: 1
        list.adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, old: View?, parent: ViewGroup): View {
                val s = shown[i]
                val color = palette[i % palette.size]
                val card = LinearLayout(this@MainActivity).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    background = glass(color)
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                }
                val icon = ImageView(this@MainActivity)
                try { icon.setImageDrawable(packageManager.getApplicationIcon(s.pkg)) }
                catch (_: Exception) { icon.setImageResource(android.R.drawable.sym_def_app_icon) }
                icon.background = glass(radius = 14)
                icon.setPadding(dp(7), dp(7), dp(7), dp(7))
                card.addView(icon, LinearLayout.LayoutParams(dp(52), dp(52)))
                val col = column().apply { setPadding(dp(14), 0, 0, 0) }
                col.addView(txt(label(s.pkg), 16f).apply { typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                col.addView(txt("${dur(s.time)} • ${s.opens} opens • ${size(s.wifi + s.mobile)}", 13f, 0xFFD6D0E0.toInt()))
                col.addView(ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    this.max = 1000
                    val target = (s.time * 1000 / max).toInt()
                    progress = target
                    if (animate && i > animated) android.animation.ObjectAnimator.ofInt(this, "progress", 0, target).setDuration(800).start()
                    progressTintList = ColorStateList.valueOf(color)
                }, wide(4))
                card.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
                card.addView(txt("${if (screen > 0) s.time * 100 / screen else 0}%  ›", 13f, color).apply { setPadding(dp(10), 0, 0, 0) })
                if (animate && i > animated) { animated = i; enter(card, minOf(i, 6)) }
                return card
            }
        }
        if (animate) for (i in 0 until dash.childCount) enter(dash.getChildAt(i), i)
        list.setOnItemClickListener { _, _, i, _ -> detail(shown[i - list.headerViewsCount]) }
    }

    private fun detail(s: Stat) {
        val f = { t: Long -> DateFormat.format("dd MMM, HH:mm", t).toString() }
        val info = try { packageManager.getPackageInfo(s.pkg, 0) } catch (_: Exception) { null }
        val sheet = Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val body = column().apply { setPadding(dp(20), dp(20), dp(20), dp(24)) }

        val icon = ImageView(this).apply { background = glass(orange, 28); setPadding(dp(14), dp(14), dp(14), dp(14)) }
        try { icon.setImageDrawable(packageManager.getApplicationIcon(s.pkg)) }
        catch (_: Exception) { icon.setImageResource(android.R.drawable.sym_def_app_icon) }
        body.addView(icon, LinearLayout.LayoutParams(dp(88), dp(88)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        body.addView(txt(label(s.pkg), 22f).apply { gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD }, wide(10))
        body.addView(txt(dur(s.time), 36f, orange).apply { gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD })
        body.addView(txt("${if (screen > 0) s.time * 100 / screen else 0}% of screen time", 13f, 0xFFD6D0E0.toInt()).apply { gravity = Gravity.CENTER })

        fun tiles(vararg items: Pair<String, String>) {
            val row = LinearLayout(this)
            items.forEachIndexed { i, (name, value) ->
                row.addView(txt("$value\n$name", 14f).apply { gravity = Gravity.CENTER; background = glass(palette[(i + 1) % palette.size], 18); setPadding(dp(4), dp(14), dp(4), dp(14)) },
                    LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
            }
            body.addView(row, wide(12))
        }
        val lengths = s.sessions.map { it.second - it.first }
        tiles("Opens" to "${s.opens}", "Wi-Fi" to size(s.wifi), "Mobile" to size(s.mobile))
        tiles("Average" to dur(if (lengths.isEmpty()) 0 else lengths.sum() / lengths.size), "Longest" to dur(lengths.maxOrNull() ?: 0))

        fun section(name: String) = body.addView(txt(name, 16f, orange).apply { typeface = Typeface.DEFAULT_BOLD }, wide(22))
        fun line(left: String, right: String, color: Int) {
            val row = LinearLayout(this).apply { background = glass(radius = 14); setPadding(dp(14), dp(11), dp(14), dp(11)); gravity = Gravity.CENTER_VERTICAL }
            row.addView(View(this).apply { background = pill(color) }, LinearLayout.LayoutParams(dp(8), dp(8)))
            row.addView(txt(left, 14f).apply { setPadding(dp(10), 0, dp(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(txt(right, 13f, 0xFFD6D0E0.toInt()))
            body.addView(row, wide(6))
        }
        section("Screens visited")
        s.screens.entries.sortedByDescending { it.value }.take(10).forEach { line(it.key, "× ${it.value}", palette[2]) }
        section("App info")
        line("Package", s.pkg, palette[3])
        info?.let {
            line("Version", it.versionName ?: "?", palette[3])
            line("Installed", f(it.firstInstallTime), palette[3])
            line("Updated", f(it.lastUpdateTime), palette[3])
        }

        fun action(name: String, color: Int, tap: () -> Unit) = body.addView(txt(name, 15f).apply {
            gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD; background = glass(color, 50); setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { tap() }
        }, wide(12))
        action("Open app", orange) { packageManager.getLaunchIntentForPackage(s.pkg)?.let { startActivity(it) } }
        if (s.pkg != packageName) action("Block this app", palette[1]) { block(s.pkg) }
        action("Battery / app info", palette[2]) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${s.pkg}"))) }
        action("Close", Color.WHITE) { sheet.dismiss() }

        sheet.setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            background = LayerDrawable(arrayOf(ColorDrawable(0xFF0E0B16.toInt()), glow(orange, 0.5f, 0.1f), glow(palette[2], 0f, 0.8f)))
            addView(body)
        })
        sheet.show()
        for (i in 0 until body.childCount) enter(body.getChildAt(i), minOf(i, 10))
        bounce(icon)
    }
}

class Chart(c: android.content.Context, private val v: FloatArray, private val colors: IntArray, private val ring: Boolean, private val center: String, private val animate: Boolean) : View(c) {
    private var grow = 1f

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animate) android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000
            addUpdateListener { grow = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: android.graphics.Canvas) {
        val d = resources.displayMetrics.density
        if (ring) {
            val r = height / 2f - 24 * d
            val x = width / 2f
            val y = height / 2f
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 18 * d
            paint.color = 0x22FFFFFF
            canvas.drawCircle(x, y, r, paint)
            val total = v.sum().coerceAtLeast(1f)
            var start = -90f
            v.forEachIndexed { i, n ->
                val sweep = n / total * 360
                paint.color = colors[i % colors.size]
                canvas.drawArc(x - r, y - r, x + r, y + r, -90f + (start + 90f) * grow, (sweep * grow - 1.5f).coerceAtLeast(0f), false, paint)
                start += sweep
            }
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.textSize = 30 * d
            canvas.drawText(center, x, y + 4 * d, paint)
            paint.textSize = 13 * d
            canvas.drawText("screen time", x, y + 26 * d, paint)
        } else {
            val max = v.maxOrNull()?.coerceAtLeast(1f) ?: 1f
            val w = (width - 24 * d) / v.size
            paint.color = colors[0]
            v.forEachIndexed { i, n ->
                val x = 12 * d + i * w
                val top = height - 12 * d - n / max * (height - 24 * d) * grow
                canvas.drawRoundRect(x + d, top, x + w - d, height - 12 * d, 3 * d, 3 * d, paint)
            }
        }
    }
}
