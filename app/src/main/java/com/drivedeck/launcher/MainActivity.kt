package com.drivedeck.launcher

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import java.util.concurrent.Executors

class MainActivity : Activity(), LocationListener {
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var speedGauge: CockpitGaugeView
    private lateinit var gpsStatus: TextView
    private lateinit var weatherText: TextView
    private lateinit var map: WebView
    private lateinit var locationManager: LocationManager
    private var mapReady = false
    private var lastWeatherFetch = 0L
    private var lastLocation: Location? = null
    private var locationStarted = false
    private var showingApps = false
    private var previousMusicVolume = -1
    private var dashboardVolumeSeekBar: SeekBar? = null

    private val tick = object : Runnable {
        override fun run() {
            if (::clock.isInitialized) {
                val now = Calendar.getInstance()
                clock.text = String.format(Locale.getDefault(), "%02d:%02d",
                    now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
                date.text = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(Date())
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(9, 13, 20)
        window.navigationBarColor = Color.rgb(9, 13, 20)
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        buildHome()
        handler.post(tick)
        requestGpsPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        if (::locationManager.isInitialized) startGpsIfAllowed()
        dashboardVolumeSeekBar?.let {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            it.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
    }

    override fun onPause() {
        stopGps()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        stopGps()
        if (::map.isInitialized) map.destroy()
        io.shutdown()
        super.onDestroy()
    }

    private fun buildHome() {
        showingApps = false
        mapReady = false

        val base = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(9, 11, 15), Color.rgb(17, 21, 29), Color.rgb(7, 9, 13))
            )
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brand = TextView(this).apply {
            text = "DRIVEDECK  /  AUTOMOTIVE"
            textSize = 13f
            letterSpacing = .16f
            setTextColor(Color.rgb(99, 223, 255))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))

        val dateBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        clock = TextView(this).apply {
            textSize = 29f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        date = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.rgb(160, 169, 182))
        }
        dateBox.addView(clock)
        dateBox.addView(date)
        top.addView(
            smallButton("❄ CLIMATE", "Open climate preview") { startActivity(Intent(this, ClimateActivity::class.java)) },
            LinearLayout.LayoutParams(-2, dp(34)).apply { marginEnd = dp(12) }
        )
        top.addView(dateBox)
        base.addView(top)
        base.addView(quickControls(), LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(5) })

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(9))
        }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val gaugeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val speedCard = panel(Color.rgb(15, 20, 28)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(5), dp(3), dp(5))
        }

        speedGauge = CockpitGaugeView(this, false)
        speedGauge.setSpeed(0f)
        speedCard.addView(speedGauge, LinearLayout.LayoutParams(-1, dp(164)))

        val rpmCard = panel(Color.rgb(15, 20, 28)).apply {
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(5), dp(3), dp(5))
        }
        rpmCard.addView(
            CockpitGaugeView(this, true),
            LinearLayout.LayoutParams(-1, dp(164))
        )

        gaugeRow.addView(speedCard, gaugeCardWeight(speedCard))
        gaugeRow.addView(rpmCard, gaugeCardWeight(rpmCard))
        left.addView(gaugeRow, LinearLayout.LayoutParams(-1, dp(174)))

        gpsStatus = label(
            "WAITING FOR GPS FIX",
            10f,
            Color.rgb(255, 183, 91)
        ).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(3))
        }
        left.addView(gpsStatus, LinearLayout.LayoutParams(-1, dp(23)))

        val weatherCard = panel(Color.rgb(17, 23, 32)).apply {
            setPadding(dp(11), dp(7), dp(11), dp(7))
        }
        weatherCard.addView(
            label("LOCAL WEATHER", 10f, Color.rgb(99, 223, 255))
        )
        weatherText = label(
            "Waiting for GPS location…",
            13f,
            Color.WHITE
        )
        weatherCard.addView(weatherText)
        left.addView(
            weatherCard,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(5)
            }
        )

        val mediaControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        mediaControls.addView(
            smallButton("◀", "Previous track") {
                mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply {
                marginEnd = dp(4)
            }
        )
        mediaControls.addView(
            smallButton("Ⅱ / ▶", "Play or pause") {
                mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            },
            LinearLayout.LayoutParams(0, dp(39), 1f).apply {
                marginEnd = dp(4)
            }
        )
        mediaControls.addView(
            smallButton("▶|", "Next track") {
                mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            },
            LinearLayout.LayoutParams(0, dp(39), 1f)
        )
        left.addView(
            mediaControls,
            LinearLayout.LayoutParams(-1, dp(39)).apply {
                topMargin = dp(6)
            }
        )

        left.addView(
            actionButton("OPEN MUSIC") { openMusic() },
            LinearLayout.LayoutParams(-1, dp(35)).apply {
                topMargin = dp(5)
            }
        )

        body.addView(
            left,
            LinearLayout.LayoutParams(0, -1, .94f).apply {
                marginEnd = dp(11)
            }
        )

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val mapHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        mapHeader.addView(
            label("LIVE NAVIGATION MAP", 11f, Color.rgb(99, 223, 255)),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        mapHeader.addView(
            smallButton("NAVIGATE", "Open navigation app") {
                openMaps()
            }
        )
        right.addView(mapHeader, LinearLayout.LayoutParams(-1, dp(36)))

        map = WebView(this).apply {
            setBackgroundColor(Color.rgb(9, 13, 19))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    mapReady = true
                    lastLocation?.let { updateMap(it) }
                }
            }
            loadDataWithBaseURL(
                "https://localhost/",
                mapHtml(),
                "text/html",
                "UTF-8",
                null
            )
        }

        right.addView(map, LinearLayout.LayoutParams(-1, 0, 1f))
        body.addView(right, LinearLayout.LayoutParams(0, -1, 1.38f))
        base.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        bottom.addView(
            actionButton("MAPS") { openMaps() },
            bottomButtonParams(true)
        )
        bottom.addView(
            actionButton("PHONE") { openPhone() },
            bottomButtonParams(true)
        )
        bottom.addView(
            actionButton("ALL APPS") { showApps() },
            bottomButtonParams(true)
        )
        bottom.addView(
            actionButton("SETTINGS") { openSettings() },
            bottomButtonParams(false)
        )

        base.addView(bottom)
        setContentView(base)
    }

    private fun gaugeCardWeight(view: View): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, -1, 1f).apply {
            marginEnd = dp(4)
        }
    }

    private fun bottomButtonParams(withMargin: Boolean): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, dp(39), 1f).apply {
            if (withMargin) marginEnd = dp(6)
        }
    }

    private fun panel(color: Int) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(color, 16)
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
    }

    private fun actionButton(textValue: String, action: () -> Unit) = Button(this).apply {
        text = textValue; textSize = 10f; isAllCaps = false
        setTextColor(Color.WHITE)
        background = rounded(Color.rgb(38, 65, 88), 10)
        setOnClickListener { action() }
    }

    private fun smallButton(textValue: String, description: String, action: () -> Unit) = Button(this).apply {
        text = textValue; contentDescription = description; textSize = 10f
        isAllCaps = false; minWidth = 0; setPadding(dp(7), 0, dp(7), 0)
        setTextColor(Color.WHITE); background = rounded(Color.rgb(47, 66, 87), 9)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), Color.argb(35, 255, 255, 255))
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun mapHtml() = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1.0">
        <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
        <style>html,body,#map{height:100%;width:100%;margin:0;background:#172333}
        .leaflet-control-attribution{font-size:8px}</style></head>
        <body><div id="map"></div>
        <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
        <script>
        var map=L.map('map').setView([24.8607,67.0011],12);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',{
          maxZoom:19,attribution:'© OpenStreetMap'
        }).addTo(map);
        var marker=L.marker([24.8607,67.0011]).addTo(map);
        function setPosition(lat,lon,zoom){marker.setLatLng([lat,lon]);map.setView([lat,lon],zoom||15);}
        </script></body></html>
    """.trimIndent()

    private fun requestGpsPermissionIfNeeded() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ), 501)
        } else startGpsIfAllowed()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 501) {
            if (grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                startGpsIfAllowed()
            } else {
                gpsStatus.text = "GPS permission not granted"
                toast("Allow location permission to use GPS speed and local weather")
            }
        }
    }

    private fun startGpsIfAllowed() {
        if (showingApps || locationStarted) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        try {
            var started = false
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
                started = true
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 10f, this, Looper.getMainLooper())
                started = true
            }
            locationStarted = started
            if (started) {
                gpsStatus.text = "Searching for satellite fix…"
                val last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (last != null) onLocationChanged(last)
            } else gpsStatus.text = "Enable device location"
        } catch (_: SecurityException) {
            gpsStatus.text = "GPS permission required"
        } catch (_: Exception) {
            gpsStatus.text = "GPS unavailable"
        }
    }

    private fun stopGps() {
        if (locationStarted) {
            try { locationManager.removeUpdates(this) } catch (_: Exception) {}
            locationStarted = false
        }
    }

    override fun onLocationChanged(location: Location) {
        lastLocation = location

        // Only genuine GPS-provider readings are allowed to drive the speedometer.
        if (location.provider == LocationManager.GPS_PROVIDER) {
            val kmh = if (location.hasSpeed()) location.speed * 3.6f else 0f
            if (::speedGauge.isInitialized) speedGauge.setSpeed(kmh)

            val accuracy = if (location.hasAccuracy()) {
                "±${location.accuracy.toInt()} m"
            } else {
                "accuracy unknown"
            }
            gpsStatus.text = "GPS FIX  •  $accuracy"
        }

        // Network location can still update the map and local weather.
        updateMap(location)

        val now = System.currentTimeMillis()
        if (now - lastWeatherFetch > 10 * 60 * 1000L) {
            lastWeatherFetch = now
            fetchWeather(location.latitude, location.longitude)
        }
    }

    @Deprecated("Deprecated by Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) { gpsStatus.text = "GPS provider enabled" }
    override fun onProviderDisabled(provider: String) { gpsStatus.text = "Waiting for GPS…" }

    private fun updateMap(location: Location) {
        if (mapReady && ::map.isInitialized) {
            val js = "setPosition(${location.latitude},${location.longitude},15);"
            map.evaluateJavascript(js, null)
        }
    }

    private fun fetchWeather(lat: Double, lon: Double) {
        io.execute {
            try {
                val address = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto")
                val connection = address.openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.requestMethod = "GET"
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val current = JSONObject(response).getJSONObject("current")
                val temp = current.optDouble("temperature_2m")
                val humidity = current.optInt("relative_humidity_2m")
                val wind = current.optDouble("wind_speed_10m")
                val code = current.optInt("weather_code")
                val summary = "${weatherEmoji(code)}  ${temp.toInt()}°C  •  ${weatherDescription(code)}\nHumidity $humidity%  •  Wind ${wind.toInt()} km/h"
                runOnUiThread { if (::weatherText.isInitialized) weatherText.text = summary }
            } catch (_: Exception) {
                runOnUiThread { if (::weatherText.isInitialized) weatherText.text = "Weather unavailable\nCheck internet connection" }
            }
        }
    }

    private fun weatherDescription(code: Int): String = when (code) {
        0 -> "Clear"; 1, 2 -> "Mostly clear"; 3 -> "Cloudy"
        45, 48 -> "Fog"; 51, 53, 55 -> "Drizzle"; 56, 57 -> "Freezing drizzle"
        61, 63, 65 -> "Rain"; 66, 67 -> "Freezing rain"; 71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Showers"; 85, 86 -> "Snow showers"; 95, 96, 99 -> "Thunderstorm"
        else -> "Current conditions"
    }

    private fun weatherEmoji(code: Int): String = when (code) {
        0 -> "☀"; 1, 2 -> "🌤"; 3 -> "☁"; 45, 48 -> "🌫"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧"
        71, 73, 75, 77, 85, 86 -> "❄"; 95, 96, 99 -> "⛈"
        else -> "🌡"
    }


    private fun quickControls(): LinearLayout {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val currentVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.rgb(16, 22, 31), 14)
            setPadding(dp(7), dp(4), dp(7), dp(4))
        }

        fun addControl(view: View, width: Int = -2, weight: Float = 0f) {
            bar.addView(view, LinearLayout.LayoutParams(width, -1, weight).apply {
                marginEnd = dp(5)
            })
        }

        addControl(quickControlButton("◉  Wi-Fi", Color.rgb(99, 223, 255)) {
            try {
                startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
            } catch (_: Exception) {
                try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                catch (_: Exception) { toast("Connectivity settings unavailable") }
            }
        })

        addControl(quickControlButton("ᛒ  Bluetooth", Color.rgb(70, 116, 220)) {
            try { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            catch (_: Exception) { toast("Bluetooth settings unavailable") }
        })

        addControl(quickControlButton("−", Color.rgb(99, 223, 255)) {
            val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v - 1).coerceAtLeast(0), 0)
            previousMusicVolume = -1
            dashboardVolumeSeekBar?.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        })

        val volume = SeekBar(this).apply {
            max = maxVolume.coerceAtLeast(1)
            progress = currentVolume
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(99, 223, 255))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
                        previousMusicVolume = -1
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        dashboardVolumeSeekBar = volume
        addControl(volume, 0, 1f)

        addControl(quickControlButton("+", Color.rgb(99, 223, 255)) {
            val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v + 1).coerceAtMost(maxVolume), 0)
            previousMusicVolume = -1
            volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        })

        var muted = currentVolume == 0
        val muteButton = quickControlButton(
            if (muted) "×  Mute" else "◖  Mute",
            Color.rgb(255, 24, 56)
        ) {
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (!muted) {
                previousMusicVolume = now.coerceAtLeast(1)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                muted = true
                it.text = "×  Mute"
            } else {
                val restore = if (previousMusicVolume > 0) previousMusicVolume else 1
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, restore.coerceAtMost(maxVolume), 0)
                muted = false
                previousMusicVolume = -1
                it.text = "◖  Mute"
            }
            volume.progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        addControl(muteButton, dp(76))
        return bar
    }

    private fun quickControlButton(
        caption: String,
        accent: Int,
        action: (TextView) -> Unit
    ): TextView {
        return TextView(this).apply {
            text = caption
            textSize = 11f
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(dp(9), 0, dp(9), 0)
            setTextColor(accent)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.rgb(24, 31, 42))
                cornerRadius = dp(11).toFloat()
                setStroke(dp(1), Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { action(this) }
        }
    }

    private fun mediaKey(keyCode: Int) {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            val down = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
            val up = KeyEvent(KeyEvent.ACTION_UP, keyCode)
            audio.dispatchMediaKeyEvent(down)
            audio.dispatchMediaKeyEvent(up)
        } catch (_: Exception) {
            toast("No active media player")
        }
    }

    private fun launchFirst(vararg packages: String): Boolean {
        for (pkg in packages) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                try { startActivity(intent); return true } catch (_: Exception) {}
            }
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

    private fun showApps() {
        showingApps = true
        stopGps()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(10, 16, 26), Color.rgb(19, 29, 43)))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("YOUR APPS", 22f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(actionButton("HOME") { buildHome(); startGpsIfAllowed() })
        root.addView(header)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps: List<ResolveInfo> = packageManager.queryIntentActivities(query, 0)
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
        apps.forEach { info ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(7), dp(10), dp(7))
                isClickable = true; isFocusable = true
                setOnClickListener {
                    val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) try { startActivity(launch) } catch (_: Exception) {}
                }
            }
            val icon = ImageView(this).apply {
                setImageDrawable(info.loadIcon(packageManager))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(12) })
            row.addView(label(info.loadLabel(packageManager).toString(), 15f, Color.WHITE),
                LinearLayout.LayoutParams(0, -2, 1f))
            list.addView(row)
            list.addView(View(this).apply { setBackgroundColor(Color.argb(35, 255, 255, 255)) },
                LinearLayout.LayoutParams(-1, dp(1)))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
