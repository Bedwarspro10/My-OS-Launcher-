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
import com.android.launcher3.PhoneDeviceProfile
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.util.ViewSpringAnimationHelper

/**
 * Kotlin port of ColorOS 17 smartphone long-press popup menu matching `oplus_deep_shortcut.xml`.
 * Supports standard Android deep shortcuts via `LauncherApps` (works on any Android OEM).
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
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = (210f * density).toInt()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 22f * density
                setColor(Color.parseColor("#F222252B")) // Non-blur solid ColorOS dark card
            }
            val pv = (6f * density).toInt()
            setPadding(0, pv, 0, pv)
            elevation = 16f * density
        }

        val popup = PopupWindow(
            card,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
        }

        // Real Android deep shortcuts (if this app is default home or permitted)
        val shortcuts = loadDeepShortcuts(item.packageName)
        shortcuts.take(4).forEachIndexed { idx, shortcut ->
            card.addView(createShortcutRow(shortcut, popup))
            if (idx < shortcuts.lastIndex || true) {
                card.addView(createDivider())
            }
        }

        // Standard ColorOS smartphone system shortcuts (`oplusSystemShortcutHeightDp` proportions)
        card.addView(createActionRow("App info") {
            popup.dismiss()
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${item.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        })
        if (onRemoveFromHome != null) {
            card.addView(createDivider())
            card.addView(createActionRow("Remove from Home") {
                popup.dismiss()
                onRemoveFromHome.invoke()
            })
        }
        card.addView(createDivider())
        card.addView(createActionRow("Uninstall", Color.parseColor("#FFFF6961")) {
            popup.dismiss()
            context.startActivity(
                Intent(Intent.ACTION_DELETE).apply {
                    data = Uri.parse("package:${item.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        })
        card.addView(createDivider())
        card.addView(createActionRow("Home settings") {
            popup.dismiss()
            onOpenSettings()
        })

        // Position near anchor icon
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val x = loc[0].coerceAtLeast((12f * density).toInt())
        val y = (loc[1] - (12f * density).toInt()).coerceAtLeast((48f * density).toInt())
        popup.showAtLocation(anchor, Gravity.TOP or Gravity.START, x, y)

        // Animate entrance with ColorOS EXAGGERATED_EASE curve
        card.scaleX = 0.85f
        card.scaleY = 0.85f
        card.alpha = 0f
        card.pivotY = card.height.toFloat()
        card.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(220L)
            .setInterpolator(ColorOSInterpolators.EXAGGERATED_EASE)
            .start()
    }

    private fun createShortcutRow(shortcut: ShortcutInfo, popup: PopupWindow): LinearLayout {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = ((PhoneDeviceProfile.SYSTEM_SHORTCUT_HEIGHT_DP - 12f) * density).toInt()
            val ph = (16f * density).toInt()
            val pv = (10f * density).toInt()
            setPadding(ph, pv, ph, pv)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                popup.dismiss()
                runCatching {
                    launcherApps?.startShortcut(shortcut, null, null)
                }
            }
        }
        val icon = ImageView(context).apply {
            val size = (24f * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (12f * density).toInt()
            }
            val d = runCatching {
                launcherApps?.getShortcutIconDrawable(shortcut, context.resources.displayMetrics.densityDpi)
            }.getOrNull()
            setImageDrawable(d)
        }
        val label = TextView(context).apply {
            text = shortcut.shortLabel ?: shortcut.longLabel ?: shortcut.id
            textSize = 14f
            setTextColor(Color.WHITE)
            maxLines = 1
        }
        row.addView(icon)
        row.addView(label)
        return row
    }

    private fun createActionRow(
        title: String,
        textColor: Int = Color.WHITE,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (46f * density).toInt()
        val ph = (18f * density).toInt()
        val pv = (10f * density).toInt()
        setPadding(ph, pv, ph, pv)
        isClickable = true
        isFocusable = true
        addView(TextView(context).apply {
            text = title
            textSize = 14f
            setTextColor(textColor)
        })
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
            leftMargin = (18f * density).toInt()
            rightMargin = (18f * density).toInt()
        }
        setBackgroundColor(Color.parseColor("#1FFFFFFF"))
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
