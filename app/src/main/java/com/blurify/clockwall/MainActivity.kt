package com.blurify.clockwall

import android.app.Activity
import android.app.AlertDialog
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Launcher screen: set the wallpaper, pick the clock colours and adjust the fingerprint effect. */
class MainActivity : Activity() {
    private val dp get() = resources.displayMetrics.density
    private val dim = Color.argb(170, 255, 255, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * dp).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad * 2, pad, pad)
        }
        root.addView(TextView(this).apply {
            text = "Petal Clock"
            textSize = 30f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "A petal live wallpaper with a big soft clock. It wakes up from outlines every time you turn on the screen, the petals sway on the lock screen, and they sweep away to a calm blue home screen when you unlock."
            textSize = 15f
            setTextColor(Color.argb(190, 255, 255, 255))
            gravity = Gravity.CENTER
            setPadding(0, pad / 2, 0, pad)
        })
        root.addView(Button(this).apply {
            text = "Set as wallpaper"
            setOnClickListener {
                startActivity(
                    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(this@MainActivity, ClockWallpaperService::class.java)
                    )
                )
            }
        })
        addColorControls(root, pad)
        if (BuildConfig.FINGERPRINT_FX) addFingerprintControls(root, pad)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.rgb(8, 18, 58))
            isFillViewport = true
            addView(root)
        })
    }

    private fun heading(root: LinearLayout, pad: Int, title: String, note: String) {
        root.addView(TextView(this).apply {
            text = title
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, pad + pad / 2, 0, 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(TextView(this).apply {
            text = note
            textSize = 13f
            setTextColor(dim)
            setPadding(0, pad / 4, 0, pad / 3)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    // --- clock colours ----------------------------------------------------------------------------------------

    private fun addColorControls(root: LinearLayout, pad: Int) {
        val prefs = getSharedPreferences(Settings.CLOCK_PREFS, MODE_PRIVATE)
        heading(root, pad, "Clock colours", "Pick a colour for each row of digits, or make your own with Custom.")
        colorRow(root, "Top digits", Settings.defaultTop) {
            prefs.getInt("top", Settings.defaultTop)
        }.also { row -> row.onPick = { prefs.edit().putInt("top", it).apply() } }
        colorRow(root, "Bottom digits", Settings.defaultBottom) {
            prefs.getInt("bottom", Settings.defaultBottom)
        }.also { row -> row.onPick = { prefs.edit().putInt("bottom", it).apply() } }
    }

    private class ColorRow {
        var onPick: (Int) -> Unit = {}
    }

    private fun colorRow(root: LinearLayout, label: String, def: Int, current: () -> Int): ColorRow {
        val row = ColorRow()
        val presets = intArrayOf(
            Color.rgb(255, 255, 255), Settings.defaultBottom, Color.rgb(185, 166, 255), Color.rgb(158, 163, 172), Color.rgb(10, 12, 18), Color.rgb(189, 217, 255),
            Color.rgb(120, 220, 230), Color.rgb(255, 196, 214), Color.rgb(255, 214, 140), Color.rgb(170, 240, 190),
        )
        val caption = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, (8 * dp).toInt(), 0, (6 * dp).toInt())
        }
        root.addView(caption, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val swatches = mutableListOf<Pair<View, Int?>>() // null = the custom swatch
        val size = (36 * dp).toInt()
        val gap = (10 * dp).toInt()

        fun refresh() {
            val c = current() or 0xFF000000.toInt()
            caption.text = "$label · ${hex(c)}" + if (c == (def or 0xFF000000.toInt())) " (default)" else ""
            val isPreset = presets.any { it == c }
            for ((v, preset) in swatches) {
                val selected = if (preset == null) !isPreset else preset == c
                val fillColor = preset ?: c
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (preset == null && isPreset) {
                        // rainbow ring: the custom colour button
                        gradientType = GradientDrawable.SWEEP_GRADIENT
                        colors = intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)
                    } else setColor(fillColor)
                    setStroke(((if (selected) 3 else 1) * dp).toInt(), if (selected) Color.WHITE else Color.argb(90, 255, 255, 255))
                }
            }
        }

        fun pick(c: Int) {
            row.onPick(c or 0xFF000000.toInt())
            refresh()
        }

        for (p in presets) {
            val v = View(this).apply { setOnClickListener { pick(p) } }
            swatches += v to p
            strip.addView(v, LinearLayout.LayoutParams(size, size).apply { marginEnd = gap })
        }
        val custom = View(this).apply {
            contentDescription = "Custom colour"
            setOnClickListener { customDialog(label, current()) { pick(it) } }
        }
        swatches += custom to null
        strip.addView(custom, LinearLayout.LayoutParams(size, size))
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(strip)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        refresh()
        return row
    }

    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    /** Hue, saturation and brightness sliders with a live preview, or a hex code. */
    private fun customDialog(label: String, start: Int, done: (Int) -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(start, hsv)
        val pad = (20 * dp).toInt()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val preview = View(this)
        box.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (56 * dp).toInt()))
        val code = EditText(this).apply {
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(7))
            hint = "#RRGGBB"
        }
        var syncing = false
        val bars = mutableListOf<SeekBar>()

        fun color() = Color.HSVToColor(hsv)
        fun show(fromText: Boolean = false) {
            preview.background = GradientDrawable().apply {
                cornerRadius = 14 * dp
                setColor(color())
                setStroke((1 * dp).toInt(), Color.GRAY)
            }
            if (!fromText) {
                syncing = true
                code.setText(hex(color()))
                syncing = false
            }
        }

        for ((i, name) in listOf("Hue", "Saturation", "Brightness").withIndex()) {
            box.addView(TextView(this).apply {
                text = name
                setPadding(0, pad / 2, 0, 0)
            })
            val bar = SeekBar(this).apply {
                max = if (i == 0) 360 else 100
                progress = if (i == 0) hsv[0].toInt() else (hsv[i] * 100).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        hsv[i] = if (i == 0) p.toFloat() else p / 100f
                        show()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) {}
                    override fun onStopTrackingTouch(bar: SeekBar) {}
                })
            }
            bars += bar
            box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        code.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (syncing) return
                val t = s?.toString()?.trim()?.removePrefix("#") ?: return
                if (t.length != 6) return
                val c = t.toIntOrNull(16) ?: return
                Color.colorToHSV(c or 0xFF000000.toInt(), hsv)
                bars[0].progress = hsv[0].toInt()
                bars[1].progress = (hsv[1] * 100).toInt()
                bars[2].progress = (hsv[2] * 100).toInt()
                show(fromText = true)
            }
        })
        box.addView(code, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = pad / 2
        })
        show()
        AlertDialog.Builder(this)
            .setTitle("$label colour")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Use colour") { _, _ -> done(color()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // --- fingerprint bud --------------------------------------------------------------------------------------

    /** Pick the fingerprint look, switch it off, or line it up with the phone's fingerprint icon. */
    private fun addFingerprintControls(root: LinearLayout, pad: Int) {
        val prefs = getSharedPreferences(Settings.FX_PREFS, MODE_PRIVATE)
        heading(root, pad, "Fingerprint effect",
            "A glow around the fingerprint icon that opens out when you unlock. Pick a look, then move or resize it " +
                "to sit right under your phone's fingerprint icon. Standard is a plain white ring that suits any colours.")
        root.addView(Switch(this).apply {
            text = "Fingerprint effect"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("enabled", true)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("enabled", on).apply() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(TextView(this).apply {
            text = "Look"
            textSize = 13f
            setTextColor(dim)
            setPadding(0, pad / 2, 0, 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val looks = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val current = prefs.getInt("style", PetalBloomFx.STYLE_BLOOM)
        for ((i, name) in PetalBloomFx.STYLE_NAMES.withIndex()) {
            looks.addView(RadioButton(this).apply {
                id = View.generateViewId()
                text = name
                setTextColor(Color.WHITE)
                isChecked = i == current
                setOnCheckedChangeListener { _, on -> if (on) prefs.edit().putInt("style", i).apply() }
            })
        }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(looks)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        fun slider(label: String, key: String, def: Int, lo: Int, hi: Int, unit: (Int) -> String) {
            val caption = TextView(this).apply {
                textSize = 13f
                setTextColor(dim)
                setPadding(0, pad / 2, 0, 0)
            }
            val value = prefs.getInt(key, def)
            caption.text = "$label: ${unit(value)}"
            root.addView(caption, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            root.addView(SeekBar(this).apply {
                max = hi - lo
                progress = value - lo
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
                        caption.text = "$label: ${unit(p + lo)}"
                        prefs.edit().putInt(key, p + lo).apply()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) {}
                    override fun onStopTrackingTouch(bar: SeekBar) {}
                })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        slider("Height", "offsetY", 0, -80, 80) { if (it == 0) "default" else if (it < 0) "${-it} up" else "$it down" }
        slider("Size", "size", 100, 60, 150) { "$it%" }
    }
}
