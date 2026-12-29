package home.oplus

import com.coloros.lockscreen.R

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.view.*
import android.widget.*

/** Mini home grid, like ToggleBarLayoutItemPreview. */
class GridPreview(c: Context) : View(c) {
    var cols = 4
    var rows = 6
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    fun set(c: Int, r: Int) { cols = c; rows = r; invalidate() }
    override fun onDraw(canvas: Canvas) {
        val cw = width / cols.toFloat()
        val ch = height / (rows + 1f)
        val radius = minOf(cw, ch) * 0.3f
        paint.color = context.col(R.color.label3)
        for (r in 0..rows) for (c in 0 until cols) {
            if (r == rows && c >= 4) continue
            canvas.drawCircle((c + 0.5f) * cw, (r + 0.5f) * ch, radius, paint)
        }
    }
}

fun SettingsActivity.layoutScreen() = page(str(R.string.tog_title_layout)) {
    val grids = listOf(3 to 5, 3 to 6, 4 to 5, 4 to 6, 4 to 7, 5 to 5, 5 to 6, 5 to 9)
    var chosen = pick("layout", 3)
    val big = GridPreview(context).apply { set(grids[chosen].first, grids[chosen].second) }
    addView(big, LinearLayout.LayoutParams(dp(220), dp(380)).apply { gravity = Gravity.CENTER_HORIZONTAL })
    val strip = LinearLayout(context)
    val done = context.text(str(R.string.apply), 16f).apply {
        gravity = Gravity.CENTER; background = context.round(col(R.color.card), 22); visibility = View.INVISIBLE
    }
    val cells = ArrayList<View>()
    fun mark() = cells.forEachIndexed { i, v ->
        v.background = context.round(col(if (i == chosen) R.color.track else R.color.card), 16)
    }
    grids.forEachIndexed { i, (c, r) ->
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; contentDescription = "$c × $r"
            addView(GridPreview(context).apply { set(c, r) }, LinearLayout.LayoutParams(dp(44), dp(64)))
            addView(context.text("$c×$r", 12f).apply { gravity = Gravity.CENTER })
            setOnClickListener {
                chosen = i; mark()
                big.animate().scaleX(0.9f).scaleY(0.9f).alpha(0f).setDuration(120).withEndAction {
                    big.set(c, r); big.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(250).start()
                }.start()
                done.visibility = if (i == pick("layout", 3)) View.INVISIBLE else View.VISIBLE
            }
        }
        cells.add(cell)
        strip.addView(cell, LinearLayout.LayoutParams(dp(72), dp(100)).apply { marginEnd = dp(8) })
    }
    mark()
    addView(HorizontalScrollView(context).apply { addView(strip) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    addView(done, LinearLayout.LayoutParams(dp(220), dp(44)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(16) })
    done.setOnClickListener { save("layout", chosen); done.visibility = View.INVISIBLE }
}

fun SettingsActivity.transitionScreen() = page(str(R.string.page_turn_title)) {
    var chosen = pick("effect")
    val pager = Pager(context).apply { effect = chosen; columns = 4 }
    val colors = intArrayOf(0xFF4F8EF7.toInt(), 0xFF35B86B.toInt(), 0xFFF29A38.toInt())
    repeat(3) { page ->
        val grid = GridLayout(context).apply {
            columnCount = 4; setPadding(dp(18), dp(20), 0, 0); background = context.round(0xFF3A4050.toInt(), 24)
        }
        repeat(16) {
            grid.addView(View(context).apply { background = context.round(colors[(page + it) % 3], 12) },
                GridLayout.LayoutParams().apply { width = dp(40); height = dp(40); setMargins(dp(6), dp(10), dp(6), dp(10)) })
        }
        pager.addView(grid)
    }
    pager.onScroll = { Effects.apply(pager, it, chosen) }
    pager.setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false }
    addView(pager, LinearLayout.LayoutParams(dp(244), dp(320)).apply { gravity = Gravity.CENTER_HORIZONTAL })
    val strip = LinearLayout(context)
    val done = context.text(str(R.string.apply), 16f).apply {
        gravity = Gravity.CENTER; background = context.round(col(R.color.card), 22); visibility = View.INVISIBLE
    }
    val chips = ArrayList<TextView>()
    fun mark() = chips.forEachIndexed { i, v ->
        v.background = context.round(col(if (i == chosen) R.color.track else R.color.card), 16)
    }
    Effects.names.forEachIndexed { i, name ->
        val chip = context.text(name, 13f).apply {
            gravity = Gravity.CENTER
            setOnClickListener {
                chosen = i; pager.effect = i; mark(); pager.snapTo(0)
                Effects.apply(pager, 0f, i)
                pager.postDelayed({ pager.snapTo(1) }, 400)
                done.visibility = if (i == pick("effect")) View.INVISIBLE else View.VISIBLE
            }
        }
        chips.add(chip)
        strip.addView(chip, LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginEnd = dp(8) })
    }
    mark()
    addView(HorizontalScrollView(context).apply { addView(strip) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    addView(done, LinearLayout.LayoutParams(dp(220), dp(44)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(16) })
    done.setOnClickListener { save("effect", chosen); done.visibility = View.INVISIBLE }
}

fun SettingsActivity.recentScreen() = page(str(R.string.recent_tasks_management)) {
    val night = resources.configuration.uiMode and 0x30 == 0x20
    lateinit var chooser: View
    chooser = choice("recent_style", listOf(R.string.oplus_recent_layout_stacked, R.string.oplus_recent_layout_tiled),
        listOf(context.lottie(if (night) R.raw.recent_style_setting_stacked_anim_dark else R.raw.recent_style_setting_stacked_anim_bright),
            context.lottie(if (night) R.raw.recent_style_setting_tiled_anim_dark else R.raw.recent_style_setting_tiled_anim_bright))) {
        chooser.select(it)
    }
    card { add(chooser) }
    val apps = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
    card {
        apps.forEach { app ->
            val key = "lock_" + app.activityInfo.packageName
            val toggle = Toggle(context).apply { set(flag(key), false) }
            val line = context.row(app.loadLabel(packageManager).toString(), end = toggle) {
                toggle.set(!toggle.on, true); save(key, toggle.on)
            }
            line.addView(ImageView(context).apply { setImageDrawable(app.loadIcon(packageManager)) }, 0,
                LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) })
            add(line)
        }
    }
}

/** Screens the OEM shows from outside the settings list. */
fun SettingsActivity.extrasScreen() = page("Guides and dialogs") {
    card {
        jump(R.string.two_panel_guide_settings_title) {
            sheet(str(R.string.two_panel_guide_title), str(R.string.two_panel_guide_message),
                context.lottie(R.raw.layout_upgrade_guide), str(R.string.two_panel_guide_upgrade)) {
                sheet(str(R.string.two_panel_guide_confirm_title), str(R.string.two_panel_guide_confirm_message),
                    positive = str(R.string.two_panel_guide_confirm_upgrade),
                    negative = str(R.string.two_panel_guide_confirm_later))
            }
        }
        jump(R.string.dock_ota_guide_title) {
            sheet(str(R.string.dock_ota_guide_title), str(R.string.dock_ota_guide_message),
                context.lottie(R.raw.dock_ota_dialog_animation), str(R.string.dock_ota_guide_go_settings)) { open("dockSearch") }
        }
        jump(R.string.taskbar_show_type_in_app) {
            val group = RadioGroup(context)
            listOf(R.string.taskbar_show_resident, R.string.taskbar_show_float).forEachIndexed { i, s ->
                group.addView(RadioButton(context).apply {
                    id = i + 1; text = str(s); isChecked = pick("taskbar_type") == i
                })
            }
            sheet(str(R.string.taskbar_show_type_in_app), null, group, str(R.string.taskbar_type_select_confirm)) {
                save("taskbar_type", (group.checkedRadioButtonId - 1).coerceAtLeast(0))
            }
        }
        jump(R.string.pull_down_dialog_title) {
            sheet(str(R.string.pull_down_dialog_title), str(R.string.pull_down_dialog_message))
        }
    }
    card {
        add(context.row("All animations", end = context.text("›", 16f, R.color.label3)) { open("animations") })
        add(context.row("Launcher preferences", end = context.text("›", 16f, R.color.label3)) { open("preferences") })
    }
}

/** Every Lottie file shipped in the OEM package, by file name. */
fun SettingsActivity.animationsScreen() = page("All animations") {
    R.raw::class.java.fields.sortedBy { it.name }.forEach { field ->
        card {
            add(context.row(field.name, end = context.text("▶", 14f, R.color.label3)) {
                sheet(field.name, null, context.lottie(field.getInt(null)))
            })
        }
    }
}
