package com.android.launcher.settings

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable
import com.android.launcher.views.PressFeedbackButton

/**
 * Kotlin port of `com.android.launcher.settings.LauncherSettingsActivity`.
 * Displays real ColorOS 17 Lottie preview animations straight from `res/raw/`
 * and lets the user configure grid layout and jump to sub-settings screens.
 */
class LauncherSettingsActivity : AppCompatActivity() {

    private val density get() = resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("coloros_launcher_prefs", MODE_PRIVATE)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111318"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20f * density).toInt()
            setPadding(p, (48f * density).toInt(), p, p)
        }

        val header = TextView(this).apply {
            text = "Home Screen & Lock Screen"
            textSize = 26f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, (16f * density).toInt())
        }
        root.addView(header)

        // Real ColorOS 17 Lottie preview animation from res/raw/
        val previewResId = resources.getIdentifier("launcher_mode_preview_anim", "raw", packageName)
        if (previewResId != 0) {
            val lottie = LottieAnimationView(this).apply {
                setAnimation(previewResId)
                repeatCount = LottieDrawable.INFINITE
                playAnimation()
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 24f * density
                    setColor(Color.parseColor("#1C1F26"))
                }
            }
            root.addView(
                lottie,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (200f * density).toInt()
                ).apply { bottomMargin = (20f * density).toInt() }
            )
        }

        // Grid Layout selector
        val gridLabel = TextView(this).apply {
            val cols = prefs.getInt("grid_cols", 4)
            val rows = prefs.getInt("grid_rows", 6)
            text = "Home Screen Layout: ${cols}×${rows}"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, (8f * density).toInt(), 0, (8f * density).toInt())
        }
        root.addView(gridLabel)

        val gridRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        listOf(4 to 6, 5 to 6, 4 to 5, 5 to 7).forEach { (c, r) ->
            val btn = PressFeedbackButton(this).apply {
                text = "${c}×${r}"
                setTextColor(Color.WHITE)
                textSize = 14f
                drawableRadius = 18f * density
                drawableColor = Color.parseColor("#2BFFFFFF")
                val ph = (16f * density).toInt()
                val pv = (10f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener {
                    prefs.edit().putInt("grid_cols", c).putInt("grid_rows", r).apply()
                    gridLabel.text = "Home Screen Layout: ${c}×${r}"
                }
            }
            gridRow.addView(
                btn,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    rightMargin = (8f * density).toInt()
                }
            )
        }
        root.addView(
            gridRow,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (24f * density).toInt() }
        )

        // Sub-settings entries matching ColorOS 17 AndroidManifest.xml
        val entries = listOf(
            "Home screen mode" to LauncherModeSettingActivity::class.java,
            "Icon pull-down gesture" to LauncherIconFallenSettingActivity::class.java,
            "Search at the bottom" to LauncherQsbSettingsActivity::class.java,
            "App animation speed" to LauncherStartUpSpeedSettingActivity::class.java,
            "Dock expand settings" to LauncherDockExpandSettingActivity::class.java
        )
        entries.forEach { (title, clazz) ->
            val row = PressFeedbackButton(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 16f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                drawableRadius = 18f * density
                drawableColor = Color.parseColor("#1C1F26")
                val ph = (20f * density).toInt()
                val pv = (16f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener {
                    startActivity(Intent(this@LauncherSettingsActivity, clazz))
                }
            }
            root.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10f * density).toInt() }
            )
        }

        scroll.addView(root)
        setContentView(scroll)
    }
}
