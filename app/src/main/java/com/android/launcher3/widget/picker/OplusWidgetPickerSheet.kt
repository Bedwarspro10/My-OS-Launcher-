package com.android.launcher3.widget.picker

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

/**
 * Smartphone-only Widget Picker sheet using standard Android `AppWidgetManager`
 * (works on any Android OEM outside ColorOS).
 */
class OplusWidgetPickerSheet(
    private val context: Context,
    private val onWidgetSelected: (AppWidgetProviderInfo) -> Unit
) {
    private val density = context.resources.displayMetrics.density

    fun show() {
        val manager = AppWidgetManager.getInstance(context)
        val providers = manager.installedProviders
            .sortedBy { it.loadLabel(context.packageManager).lowercase() }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (18f * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * density
                setColor(Color.parseColor("#F21C1F26"))
            }
        }
        container.addView(TextView(context).apply {
            text = "Widgets"
            textSize = 20f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, (12f * density).toInt())
        })

        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(context).apply {
            addView(list)
        }
        val dialog = AlertDialog.Builder(context)
            .setView(container)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        providers.take(40).forEach { info ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val ph = (12f * density).toInt()
                val pv = (10f * density).toInt()
                setPadding(ph, pv, ph, pv)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 16f * density
                    setColor(Color.parseColor("#1AFFFFFF"))
                }
                setOnClickListener {
                    dialog.dismiss()
                    onWidgetSelected(info)
                }
            }
            val icon = ImageView(context).apply {
                val size = (40f * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (12f * density).toInt()
                }
                setImageDrawable(info.loadIcon(context, context.resources.displayMetrics.densityDpi))
            }
            val textCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            textCol.addView(TextView(context).apply {
                text = info.loadLabel(context.packageManager)
                textSize = 14f
                setTextColor(Color.WHITE)
                maxLines = 1
            })
            textCol.addView(TextView(context).apply {
                text = "${info.minWidth}×${info.minHeight} dp"
                textSize = 11f
                setTextColor(Color.parseColor("#99FFFFFF"))
            })
            row.addView(icon)
            row.addView(textCol)
            list.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8f * density).toInt() }
            )
        }

        container.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (420f * density).toInt()
            )
        )
        dialog.show()
    }
}
