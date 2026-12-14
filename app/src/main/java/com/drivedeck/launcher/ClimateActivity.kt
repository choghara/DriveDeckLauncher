package com.drivedeck.launcher

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.media.AudioManager
import android.widget.*
import java.util.Locale

class ClimateActivity : Activity() {

    private val cyan = Color.rgb(80, 190, 255)
    private val muted = Color.rgb(155, 170, 190)

    private var driverTemp = 21.5
    private var passengerTemp = 22.0
    private var fanLevel = 4
    private var selectedMode = "Comfort"

    private val airflow = mutableSetOf("AUTO", "Face")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(4, 8, 15)
        window.navigationBarColor = Color.rgb(4, 8, 15)
        drawScreen()
    }

    private fun drawScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(9), dp(16), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.rgb(5, 10, 19),
                    Color.rgb(14, 25, 40),
                    Color.rgb(3, 7, 13)
                )
            )
        }

        val header = row()
        header.addView(
            label("DriveDeck  /  CLIMATE", 18f, cyan, true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        header.addView(
            label("VEHICLE LINK  •  NOT CONNECTED", 10f,
                Color.rgb(255, 190, 105), true)
        )
        root.addView(header, LinearLayout.LayoutParams(-1, dp(38)))

        val columns = row()

        columns.addView(
            climatePanel(),
            LinearLayout.LayoutParams(0, -1, 1.08f).apply {
                marginEnd = dp(9)
            }
        )

        columns.addView(
            mediaPanel(),
            LinearLayout.LayoutParams(0, -1, 1.12f).apply {
                marginEnd = dp(9)
            }
        )

        columns.addView(
            airPanel(),
            LinearLayout.LayoutParams(0, -1, 0.92f)
        )

        root.addView(columns, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(
            navigationBar(),
            LinearLayout.LayoutParams(-1, dp(56)).apply {
                topMargin = dp(8)
            }
        )

        setContentView(root)
    }

    private fun climatePanel(): LinearLayout {
        val card = panel()
        card.addView(label("CLIMATE", 15f, Color.WHITE, true))

        val temperatures = row().apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(10))
        }

        temperatures.addView(
            temperatureControl("DRIVER", true),
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        temperatures.addView(
            temperatureControl("PASSENGER", false),
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        card.addView(temperatures)
        card.addView(separator())

        val fanLabel = label(
            "FAN SPEED  •  $fanLevel / 7", 11f, muted, true
        )
        fanLabel.setPadding(0, dp(9), 0, 0)
        card.addView(fanLabel)

        card.addView(SeekBar(this).apply {
            max = 7
            progress = fanLevel
            progressTintList =
                android.content.res.ColorStateList.valueOf(cyan)
            thumbTintList =
                android.content.res.ColorStateList.valueOf(Color.WHITE)

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        fanLevel = progress
                        fanLabel.text = "FAN SPEED  •  $fanLevel / 7"
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        unavailable("Fan speed")
                    }
                }
            )
        }, LinearLayout.LayoutParams(-1, dp(42)))

        card.addView(
            label("AIRFLOW DIRECTION", 11f, muted, true).apply {
                setPadding(0, dp(8), 0, dp(6))
            }
        )

        val airflowRow = row()

        listOf("AUTO", "Face", "Body", "Feet", "Defrost").forEach { name ->
            airflowRow.addView(
                chip(name, airflow.contains(name)) {
                    if (!airflow.add(name)) airflow.remove(name)
                    drawScreen()
                    unavailable("Airflow")
                },
                LinearLayout.LayoutParams(0, dp(39), 1f).apply {
                    marginEnd = dp(3)
                }
            )
        }

        card.addView(airflowRow)

        card.addView(
            android.view.View(this),
            LinearLayout.LayoutParams(1, 0, 1f)
        )

        card.addView(
            label(
                "Interface preview only. Vehicle climate hardware is not connected.",
                10f, muted
            )
        )

        return card
    }

    private fun temperatureControl(
        title: String,
        isDriver: Boolean
    ): LinearLayout {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        box.addView(label(title, 10f, muted, true))

        val value = label(
            temperature(if (isDriver) driverTemp else passengerTemp),
            34f,
            cyan
        )

        box.addView(value)
        box.addView(label("°C", 12f, cyan))

        val controls = row().apply {
            gravity = Gravity.CENTER
        }

        controls.addView(roundButton("−") {
            if (isDriver) {
                driverTemp = (driverTemp - 0.5).coerceAtLeast(16.0)
            } else {
                passengerTemp = (passengerTemp - 0.5).coerceAtLeast(16.0)
            }

            value.text = temperature(
                if (isDriver) driverTemp else passengerTemp
            )
            unavailable("Temperature")
        })

        controls.addView(roundButton("+") {
            if (isDriver) {
                driverTemp = (driverTemp + 0.5).coerceAtMost(30.0)
            } else {
                passengerTemp = (passengerTemp + 0.5).coerceAtMost(30.0)
            }

            value.text = temperature(
                if (isDriver) driverTemp else passengerTemp
            )
            unavailable("Temperature")
        })

        box.addView(controls)
        return box
    }

    private fun mediaPanel(): LinearLayout {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val player = panel()

        player.addView(label("NOW PLAYING", 10f, muted, true))

        player.addView(
            label("♫", 38f, cyan, true).apply {
                gravity = Gravity.CENTER
            }
        )

        player.addView(
            label("DriveDeck Media", 18f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
            }
        )

        player.addView(
            label(
                "Connect a media player to show track details",
                10f, muted
            ).apply {
                gravity = Gravity.CENTER
            }
        )

        val controls = row().apply {
            gravity = Gravity.CENTER
        }

        listOf("◀", "Ⅱ / ▶", "▶").forEach { symbol ->

            controls.addView(
                roundButton(symbol) {
                    val key = when (symbol) {
                        "◀" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                        "▶" -> KeyEvent.KEYCODE_MEDIA_NEXT
                        else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    }
                    sendMediaKey(key)
                },
                LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                    marginEnd = dp(5)
                }
            )
        }

        player.addView(controls)

        wrapper.addView(
            player,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        val modes = panel()
        modes.addView(
            label("DRIVE MODE  •  UI PREVIEW", 10f, muted, true)
        )

        val modeRow = row()

        listOf("Comfort", "Sport", "Eco", "Individual").forEach { mode ->

            modeRow.addView(
                chip(mode, selectedMode == mode) {
                    selectedMode = mode
                    drawScreen()
                    unavailable("Drive mode")
                },
                LinearLayout.LayoutParams(0, dp(43), 1f).apply {
                    marginEnd = dp(3)
                }
            )
        }

        modes.addView(modeRow)

        wrapper.addView(
            modes,
            LinearLayout.LayoutParams(-1, dp(94)).apply {
                topMargin = dp(8)
            }
        )

        return wrapper
    }

    private fun airPanel(): LinearLayout {
        val card = panel()

        card.addView(
            label("AIR & SEATS", 15f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
            }
        )

        card.addView(
            label("PM2.5", 11f, muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(20), 0, 0)
            }
        )

        card.addView(
            label("--", 38f, Color.rgb(116, 220, 145), true).apply {
                gravity = Gravity.CENTER
            }
        )

        card.addView(
            label("SENSOR UNAVAILABLE", 9f, muted, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(15))
            }
        )

        card.addView(separator())

        listOf(
            "Driver Heat",
            "Passenger Vent",
            "Steering Heat"
        ).forEach { name ->

            card.addView(
                chip(name, false) {
                    unavailable(name)
                },
                LinearLayout.LayoutParams(-1, dp(43)).apply {
                    topMargin = dp(8)
                }
            )
        }

        card.addView(
            android.view.View(this),
            LinearLayout.LayoutParams(1, 0, 1f)
        )

        card.addView(
            label(
                "SEAT / STEERING HARDWARE NOT DETECTED",
                9f,
                Color.rgb(255, 190, 105),
                true
            )
        )

        return card
    }

    private fun navigationBar(): LinearLayout {
        val bar = panel().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        listOf(
            "⌂\nHome",
            "❄\nClimate",
            "♫\nMedia",
            "☎\nPhone",
            "▱\nVehicle"
        ).forEach { item ->

            val section = item.substringAfter("\n")

            bar.addView(
                chip(item, section == "Climate") {
                    when (section) {
                        "Home" -> finish()
                        else -> unavailable("$section section")
                    }
                },
                LinearLayout.LayoutParams(0, -1, 1f).apply {
                    marginEnd = dp(4)
                }
            )
        }

        return bar
    }

    private fun panel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(11), dp(12), dp(10))

        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.rgb(34, 48, 66),
                Color.rgb(13, 23, 37),
                Color.rgb(9, 17, 29)
            )
        ).apply {
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.argb(100, 150, 190, 225))
        }

        elevation = dp(3).toFloat()
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun label(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)

        if (bold) {
            typeface = Typeface.create(
                "sans-serif-medium",
                Typeface.BOLD
            )
        }
    }

    private fun chip(
        value: String,
        active: Boolean,
        click: () -> Unit
    ) = Button(this).apply {

        text = value
        textSize = 10f
        isAllCaps = false
        minWidth = 0
        setPadding(dp(3), 0, dp(3), 0)

        setTextColor(if (active) Color.WHITE else muted)

        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (active) {
                intArrayOf(
                    Color.rgb(16, 91, 173),
                    Color.rgb(15, 52, 94)
                )
            } else {
                intArrayOf(
                    Color.rgb(20, 30, 44),
                    Color.rgb(8, 14, 24)
                )
            }
        ).apply {
            cornerRadius = dp(12).toFloat()
            setStroke(
                dp(1),
                if (active) Color.argb(180, 80, 190, 255)
                else Color.argb(65, 190, 210, 230)
            )
        }

        setOnClickListener { click() }
    }

    private fun roundButton(
        value: String,
        click: () -> Unit
    ) = Button(this).apply {

        text = value
        textSize = 14f
        minWidth = 0
        setPadding(dp(4), 0, dp(4), 0)
        setTextColor(Color.WHITE)

        background = GradientDrawable().apply {
            setColor(Color.rgb(9, 18, 30))
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), Color.argb(90, 100, 165, 220))
        }

        setOnClickListener { click() }
    }

    private fun separator() = android.view.View(this).apply {
        setBackgroundColor(Color.argb(45, 190, 215, 240))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1))
    }

    private fun temperature(value: Double) =
        String.format(Locale.US, "%.1f", value)

    private fun sendMediaKey(key: Int) {
        try {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager

            audio.dispatchMediaKeyEvent(
                KeyEvent(KeyEvent.ACTION_DOWN, key)
            )

            audio.dispatchMediaKeyEvent(
                KeyEvent(KeyEvent.ACTION_UP, key)
            )

        } catch (_: Exception) {
            unavailable("Media player")
        }
    }

    private fun unavailable(feature: String) {
        Toast.makeText(
            this,
            "$feature: preview only — vehicle hardware not connected",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun dp(value: Int) =
        (value * resources.displayMetrics.density).toInt()
}
