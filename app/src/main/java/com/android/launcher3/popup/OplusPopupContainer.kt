package com.android.launcher3.popup

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.coloros.lockscreen.R
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Upgraded Kotlin port of ColorOS 17 smartphone long-press popup menu
 * using exact dimens & real vector icons extracted from the decompiled zip:
 * - `deep_shortcut_icon_text_width = 232dp`
 * - `deep_shortcut_icon_text_item_height = 48.8dp`
 * - `deep_shortcut_icon_size = 24dp`
 * - `popup_padding_start = 16dp`, `color_popup_padding_end = 16dp`, `deep_shortcut_drawable_padding = 12dp`
 * - Real icons: `launcher_system_shortcut_ic_remove`, `launcher_system_shortcut_ic_uninstall`,
 *   `ic_oplus_task_shortcut_app_info`, `launcher_system_shortcut_ic_app_edit`, `launcher_system_shortcut_ic_more`
 */
class OplusPopupContainer(
    private val context: Context,
    private val item: LauncherAppItem,
    private val onOpenSettings: () -> Unit,
    private val onRemoveFromHome: (() -> Unit)? = null
) {
    private val density = context.resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()
    private val itemPressSpring = ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.2f)

    fun show(anchor: View) {
        val cardWidth = (232f * density).toInt()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * density
                setColor(Color.parseColor("#F5F6F8FA")) // Non-blur ColorOS light popup surface
            }
            val pv = (8f * density).toInt()
            setPadding(0, pv, 0, pv)
            elevation = 20f * density
        }

        val popup = PopupWindow(
            card,
            cardWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
        }

        val primaryText = Color.parseColor("#E6000000")
        val dangerColor = Color.parseColor("#FFE53935")

        if (onRemoveFromHome != null) {
            card.addView(
                createActionRow("Remove", R.drawable.launcher_system_shortcut_ic_remove, primaryText, primaryText) {
                    popup.dismiss()
                    onRemoveFromHome.invoke()
                }
            )
        }
        card.addView(
            createActionRow("App info", R.drawable.ic_oplus_task_shortcut_app_info, primaryText, primaryText) {
                popup.dismiss()
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${item.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        )
        card.addView(
            createActionRow("Uninstall", R.drawable.launcher_system_shortcut_ic_uninstall, dangerColor, dangerColor) {
                popup.dismiss()
                context.startActivity(
                    Intent(Intent.ACTION_DELETE).apply {
                        data = Uri.parse("package:${item.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        )
        card.addView(
            createActionRow("More features", R.drawable.launcher_system_shortcut_ic_more, primaryText, primaryText) {
                popup.dismiss()
                onOpenSettings()
            }
        )

        val shortcuts = loadDeepShortcuts(item.packageName)
        if (shortcuts.isNotEmpty()) {
            card.addView(createDivider())
            shortcuts.take(4).forEach { shortcut ->
                card.addView(createShortcutRow(shortcut, popup, primaryText))
            }
        }

        // Measure card so it sits neatly above the icon without clipping off screen
        card.measure(
            View.MeasureSpec.makeMeasureSpec(cardWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val screenW = context.resources.displayMetrics.widthPixels
        val marginH = (12f * density).toInt()
        val x = loc[0].coerceIn(marginH, (screenW - cardWidth - marginH).coerceAtLeast(marginH))
        val desiredY = loc[1] - card.measuredHeight - (8f * density).toInt()
        val y = if (desiredY > (48f * density).toInt()) desiredY else loc[1] + anchor.height + (8f * density).toInt()

        popup.showAtLocation(anchor, Gravity.TOP or Gravity.START, x, y)

        card.pivotX = (loc[0] + anchor.width / 2f - x).coerceIn(0f, cardWidth.toFloat())
        card.pivotY = if (desiredY > (48f * density).toInt()) card.measuredHeight.toFloat() else 0f
        card.scaleX = 0.82f
        card.scaleY = 0.82f
        card.alpha = 0f
        card.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(ColorOSInterpolators.EXAGGERATED_EASE)
            .start()
    }

    private fun createShortcutRow(
        shortcut: ShortcutInfo,
        popup: PopupWindow,
        textColor: Int
    ): LinearLayout {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48.8f * density).toInt()
            setPadding(
                (16f * density).toInt(),
                (10f * density).toInt(),
                (16f * density).toInt(),
                (10f * density).toInt()
            )
            isClickable = true
            isFocusable = true
            setOnClickListener {
                popup.dismiss()
                runCatching { launcherApps?.startShortcut(shortcut, null, null) }
            }
        }
        val icon = ImageView(context).apply {
            val size = (24f * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (12f * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#140A84FF"))
            }
            val p = (3f * density).toInt()
            setPadding(p, p, p, p)
            val d = runCatching {
                launcherApps?.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
            }.getOrNull()
            setImageDrawable(d)
        }
        val label = TextView(context).apply {
            text = shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id
            textSize = 15f
            setTextColor(textColor)
            maxLines = 1
        }
        row.addView(icon)
        row.addView(label)
        return row
    }

    private fun createActionRow(
        title: String,
        iconRes: Int,
        textColor: Int,
        iconTint: Int,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (48.8f * density).toInt()
        setPadding(
            (16f * density).toInt(),
            (10f * density).toInt(),
            (16f * density).toInt(),
            (10f * density).toInt()
        )
        isClickable = true
        isFocusable = true
        val icon = ImageView(context).apply {
            val size = (24f * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (12f * density).toInt()
            }
            setImageResource(iconRes)
            setColorFilter(iconTint)
        }
        val label = TextView(context).apply {
            text = title
            textSize = 15f
            setTextColor(textColor)
        }
        addView(icon)
        addView(label)
        setOnClickListener {
            springHelper.animateScale(this, 0.96f, itemPressSpring)
            onClick()
        }
    }

    private fun createDivider(): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            1
        ).apply {
            leftMargin = (16f * density).toInt()
            rightMargin = (16f * density).toInt()
            topMargin = (4f * density).toInt()
            bottomMargin = (4f * density).toInt()
        }
        setBackgroundColor(Color.parseColor("#1A000000"))
    }

    private fun loadDeepShortcuts(packageName: String): List<ShortcutInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return emptyList()
        return runCatching {
            val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
                ?: return emptyList()
            val query = LauncherApps.ShortcutQuery().apply {
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                )
                setPackage(packageName)
            }
            la.getShortcuts(query, Process.myUserHandle()).orEmpty()
        }.getOrDefault(emptyList())
    }
}
