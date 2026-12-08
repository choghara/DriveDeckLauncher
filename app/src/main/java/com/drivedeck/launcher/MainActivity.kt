package com.drivedeck.launcher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var appArea: LinearLayout
    private var showingApps = false

    private val tick = object : Runnable {
        override fun run() {
            val now = java.util.Calendar.getInstance()
            clock.text = String.format("%02d:%02d", now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE))
            val fmt = java.text.SimpleDateFormat("EEEE, dd MMMM yyyy", java.util.Locale.getDefault())
            date.text = fmt.format(java.util.Date())
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(9, 13, 20)
        window.navigationBarColor = Color.rgb(9, 13, 20)
        buildHome()
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun buildHome() {
        showingApps = false
        val base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(18), dp(26), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(10, 16, 26), Color.rgb(19, 29, 43), Color.rgb(8, 12, 19)))
        }

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = TextView(this).apply {
            text = "DRIVEDECK  /  COMMAND"
            textSize = 13f; letterSpacing = .18f; setTextColor(Color.rgb(126, 190, 255))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val dateBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.END }
        clock = TextView(this).apply { textSize = 30f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-light", Typeface.NORMAL) }
        date = TextView(this).apply { textSize = 11f; setTextColor(Color.rgb(160, 177, 198)) }
        dateBox.addView(clock); dateBox.addView(date)
        top.addView(dateBox)
        base.addView(top)

        val middle = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(22), 0, dp(18)) }
        val welcome = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        welcome.addView(TextView(this).apply {
            text = "Good drive."
            textSize = 29f; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif", Typeface.BOLD)
        })
        welcome.addView(TextView(this).apply {
            text = "Everything you need, one touch away."
            textSize = 13f; setTextColor(Color.rgb(153, 170, 192))
        })
        middle.addView(welcome, LinearLayout.LayoutParams(0, -2, 1f))
        val status = TextView(this).apply {
            text = "●  SYSTEM READY"
            textSize = 11f; letterSpacing = .08f; setTextColor(Color.rgb(90, 220, 165))
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = rounded(Color.rgb(23, 57, 53), 40)
        }
        middle.addView(status)
        base.addView(middle)

        appArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row1.addView(tile("MAPS", "Navigation & traffic", "↗", Color.rgb(32, 82, 115)) { openMaps() }, weight())
        row1.addView(tile("MUSIC", "Your audio apps", "♫", Color.rgb(91, 55, 112)) { openMusic() }, weight())
        row1.addView(tile("PHONE", "Calls & contacts", "☎", Color.rgb(35, 91, 83)) { openPhone() }, weight())
        appArea.addView(row1)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
        row2.addView(tile("ALL APPS", "Browse installed apps", "▦", Color.rgb(65, 74, 91)) { showApps() }, weight())
        row2.addView(tile("SETTINGS", "Android settings", "⚙", Color.rgb(86, 75, 49)) { openSettings() }, weight())
        row2.addView(tile("WEATHER", "Local forecast", "☼", Color.rgb(46, 77, 105)) { openWeather() }, weight())
        appArea.addView(row2)
        base.addView(appArea, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = TextView(this).apply {
            text = "DRIVEDECK  •  ANDROID 13 READY                                      Tap a tile to launch"
            textSize = 10f; letterSpacing = .06f; setTextColor(Color.rgb(105, 123, 146))
            setPadding(0, dp(12), 0, 0)
        }
        base.addView(footer)
        setContentView(base)
    }

    private fun weight() = LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(12) }

    private fun tile(title: String, subtitle: String, symbol: String, color: Int, action: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(12), dp(12), dp(12))
            background = rounded(color, 18)
            isClickable = true; isFocusable = true
            setOnClickListener { action() }
        }
        card.addView(TextView(this).apply {
            text = symbol; textSize = 27f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        })
        card.addView(TextView(this).apply {
            text = title; textSize = 14f; setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(0, dp(6), 0, dp(2))
        })
        card.addView(TextView(this).apply { text = subtitle; textSize = 10f; setTextColor(Color.rgb(220, 227, 237)) })
        return card
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), Color.argb(28, 255, 255, 255)) }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun launchFirst(vararg packages: String): Boolean {
        for (pkg in packages) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) { startActivity(intent); return true }
        }
        return false
    }

    private fun openMaps() {
        if (!launchFirst("com.google.android.apps.maps", "com.waze")) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=navigation"))) }
            catch (_: Exception) { toast("No navigation app found") }
        }
    }

    private fun openMusic() {
        if (!launchFirst("com.spotify.music", "com.google.android.apps.youtube.music", "com.google.android.youtube")) {
            showApps()
            toast("Choose an installed music app")
        }
    }

    private fun openPhone() {
        try { startActivity(Intent(Intent.ACTION_DIAL)) }
        catch (_: Exception) { toast("Phone app unavailable") }
    }

    private fun openSettings() {
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        catch (_: Exception) { toast("Settings unavailable") }
    }

    private fun openWeather() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather+near+me"))) }
        catch (_: Exception) { toast("Weather unavailable") }
    }

    private fun showApps() {
        showingApps = true
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(18), dp(22), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(10, 16, 26), Color.rgb(19, 29, 43)))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "YOUR APPS"; textSize = 22f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val back = Button(this).apply { text = "HOME"; setOnClickListener { buildHome() } }
        header.addView(back)
        root.addView(header)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps: List<ResolveInfo> = packageManager.queryIntentActivities(query, 0)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
        apps.forEach { info ->
            val name = info.loadLabel(packageManager).toString()
            val row = TextView(this).apply {
                text = "  ${info.loadIcon(packageManager).let { "●" }}   $name"
                textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(12), dp(13), dp(12), dp(13))
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) startActivity(launch)
                }
            }
            list.addView(row)
            val line = View(this).apply { setBackgroundColor(Color.argb(35, 255, 255, 255)) }
            list.addView(line, LinearLayout.LayoutParams(-1, dp(1)))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
