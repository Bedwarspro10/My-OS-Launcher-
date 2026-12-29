package com.android.launcher.settings

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable

/**
 * Shared base for ColorOS 17 settings sub-pages that display real Lottie preview animations
 * from `res/raw/` (e.g. `icon_fallen_setting_animation`, `launcher_standard_mode_preview_anim`).
 */
open class BaseColorOSSettingActivity(
    private val pageTitle: String,
    private val pageSubtitle: String,
    private val lottieRawName: String? = null
) : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#111318"))
            val p = (20f * density).toInt()
            setPadding(p, (48f * density).toInt(), p, p)
        }
        root.addView(TextView(this).apply {
            text = pageTitle
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, (12f * density).toInt())
        })
        if (lottieRawName != null) {
            val resId = resources.getIdentifier(lottieRawName, "raw", packageName)
            if (resId != 0) {
                root.addView(
                    LottieAnimationView(this).apply {
                        setAnimation(resId)
                        repeatCount = LottieDrawable.INFINITE
                        playAnimation()
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 24f * density
                            setColor(Color.parseColor("#1C1F26"))
                        }
                    },
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        (240f * density).toInt()
                    ).apply { bottomMargin = (20f * density).toInt() }
                )
            }
        }
        root.addView(TextView(this).apply {
            text = pageSubtitle
            textSize = 15f
            setTextColor(Color.parseColor("#B3FFFFFF"))
        })
        setContentView(root)
    }
}

class LauncherModeSettingActivity : BaseColorOSSettingActivity(
    pageTitle = "Home Screen Mode",
    pageSubtitle = "Standard mode and Drawer mode preview (using real ColorOS 17 Lottie asset).",
    lottieRawName = "launcher_standard_mode_preview_anim"
)

class LauncherIconFallenSettingActivity : BaseColorOSSettingActivity(
    pageTitle = "Icon Pull-down Gesture",
    pageSubtitle = "One-handed icon pull-down animation preview from res/raw/icon_fallen_setting_animation.json.",
    lottieRawName = "icon_fallen_setting_animation"
)

class LauncherQsbSettingsActivity : BaseColorOSSettingActivity(
    pageTitle = "Search at the Bottom",
    pageSubtitle = "Configure bottom search bar behavior. External Breeno/Global Search IPC is skipped."
)

class LauncherDockExpandSettingActivity : BaseColorOSSettingActivity(
    pageTitle = "Dock Expand Settings",
    pageSubtitle = "Configure dock recent/suggested apps expansion."
)

class LauncherStartUpSpeedSettingActivity : BaseColorOSSettingActivity(
    pageTitle = "App Animation Speed",
    pageSubtitle = "Controls ColorOS spring response curves for opening and closing apps."
)

class LauncherDockBottomSearchSettingsActivity : BaseColorOSSettingActivity(
    pageTitle = "Dock Bottom Search",
    pageSubtitle = "Configure the bottom search pill on the home screen."
)
