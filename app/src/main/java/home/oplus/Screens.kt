package home.oplus

import com.coloros.lockscreen.R

import android.content.Intent
import android.provider.Settings
import android.view.*
import android.widget.*

fun SettingsActivity.modeName() =
    str(if (pick("mode") == 0) R.string.launcher_mode_standard else R.string.launcher_mode_drawer)

fun SettingsActivity.mainScreen() = page(str(R.string.launcher_setting)) {
    card(R.string.launcher_layout) {
        jump(R.string.launcher_mode, value = modeName()) { open("mode") }
        jump(R.string.tog_title_layout, "layout", str(R.string.tog_title_layout_summary))
        switch(R.string.launcher_locked, "launcher_locked", R.string.launcher_locked_description)
        switch(R.string.launcher_is_compact_arrangement_title, "launcher_is_compact_arrangement")
        jump(R.string.launcher_bottom_dock_search, "bottomSearch")
        switch(R.string.search_entry_switch_tips_new, "launcher_search_entry_enable", def = true)
        jump(R.string.launcher_dock_expand_title, "dockExpand")
        jump(R.string.page_indicator_breeno_settings_title, "indicator")
        jump(R.string.dock_search_title, "dockSearch")
        jump(R.string.taskbar_setting, "taskbar")
    }
    card(R.string.launcher_gesture) {
        jump(R.string.launcher_icon_fallen_title, "fallen")
        menu(R.string.launcher_slide_down, "launcher_slide_down", listOf(str(R.string.search_global),
            str(R.string.notification_and_control_center), str(R.string.pull_down_dialog_shelf),
            str(R.string.pull_down_dialog_hiassistant)))
        menu(R.string.launcher_assistant_screen_options, "assistant_screen_type", listOf(
            str(R.string.pull_down_dialog_shelf), str(R.string.google_discover), str(R.string.confirm_close)))
        menu(R.string.browser_news_switch_title, "browser_news_switch", listOf(
            str(R.string.browser_news_defaulet_name), str(R.string.browser_news_switch_select_two))) {
            if (it == 1) sheet(getString(R.string.browser_news_title, str(R.string.browser_news_defaulet_name)),
                str(R.string.browser_news_content), positive = str(R.string.confirm_close),
                negative = str(R.string.browser_news_cancle))
        }
        switch(R.string.launcher_double_click_lock_new, "launcher_double_click_lock")
        switch(R.string.launcher_finger_clear_dot_new, "launcher_finger_clear_dot",
            R.string.launcher_finger_clear_dot_summary_new)
    }
    card(R.string.launcher_vfx) {
        jump(R.string.app_startup_anim_speed, "speed", str(R.string.app_startup_anim_speed_tips))
        jump(R.string.material_blur_switch_title, "blur")
        jump(R.string.page_turn_title, "transitions")
        switch(R.string.launcher_widget_optimize_switch, "launcher_widget_optimize", def = true)
    }
    card(R.string.recent_tasks) { jump(R.string.recent_tasks_management, "recent") }
    recommended(this)
}

/** Two looping previews with radio buttons, used by mode, speed and recent style. */
fun SettingsActivity.choice(key: String, names: List<Int>, previews: List<View>, height: Int = 194,
                            chosen: (Int) -> Unit): View {
    val line = LinearLayout(this).apply { setPadding(dp(32), dp(32), dp(32), dp(24)) }
    val radios = ArrayList<RadioButton>()
    names.indices.forEach { i ->
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        column.addView(previews[i], LinearLayout.LayoutParams(-1, dp(height)))
        column.addView(text(str(names[i]), 14f, R.color.label2).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(24) })
        val radio = RadioButton(this).apply { isClickable = false; isChecked = pick(key) == i }
        radios.add(radio)
        column.addView(radio, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        column.setOnClickListener { if (pick(key) != i) chosen(i) }
        line.addView(column, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(24) })
    }
    line.tag = { i: Int -> save(key, i); radios.forEachIndexed { n, r -> r.isChecked = n == i } }
    return line
}

@Suppress("UNCHECKED_CAST")
fun View.select(i: Int) = (tag as (Int) -> Unit)(i)

fun SettingsActivity.modeScreen() = page(str(R.string.launcher_mode)) {
    val standard = lottie(R.raw.launcher_standard_mode_preview_anim)
    val drawer = lottie(if (pick("drawer_columns") == 1) R.raw.launcher_mode_preview_anim_5columns
        else R.raw.launcher_mode_preview_anim)
    lateinit var options: View
    lateinit var chooser: View
    chooser = choice("mode", listOf(R.string.launcher_mode_standard, R.string.launcher_mode_drawer),
        listOf(standard, drawer)) { i ->
        sheet(str(R.string.launcher_mode), str(R.string.launcher_mode_apply_change_title),
            negative = str(R.string.alert_hide_cancel)) {
            chooser.select(i)
            if (i == 1) {
                options.visibility = View.VISIBLE; options.alpha = 0f
                options.animate().alpha(1f).setDuration(300).start()
            } else options.animate().alpha(0f).setDuration(200).withEndAction { options.visibility = View.GONE }.start()
        }
    }
    card { add(chooser) }
    options = card {
        switch(R.string.add_app_to_launcher, "add_app_to_launcher", def = true)
        switch(R.string.drawer_app_global_search, "drawer_app_global_search", R.string.drawer_app_global_search_tips_new)
        switch(R.string.launcher_is_show_indicated_app, "launcher_is_show_indicated_app", def = true)
        switch(R.string.drawer_is_show_category, "drawer_is_show_category")
        menu(R.string.drawer_default_page_title, "drawer_default_page",
            listOf(str(R.string.floating_tab_all), str(R.string.floating_tab_category)))
        menu(R.string.drawer_layout, "drawer_columns",
            listOf(str(R.string.drawer_columns_four), str(R.string.drawer_columns_five))) {
            drawer.setAnimation(if (it == 1) R.raw.launcher_mode_preview_anim_5columns else R.raw.launcher_mode_preview_anim)
            drawer.playAnimation()
        }
        switch(R.string.drawer_show_app_name, "drawer_show_app_name", def = true)
    }
    options.visibility = if (pick("mode") == 1) View.VISIBLE else View.GONE
}

fun SettingsActivity.indicatorScreen() = page(str(R.string.page_indicator_breeno_settings_title)) {
    val large = resources.configuration.smallestScreenWidthDp >= 600
    val images = if (large) intArrayOf(R.drawable.page_indicator_settings_none_tablet,
        R.drawable.page_indicator_settings_search_tablet, R.drawable.page_indicator_settings_breeno_tablet)
    else intArrayOf(R.drawable.page_indicator_settings_none, R.drawable.page_indicator_settings_search,
        R.drawable.page_indicator_settings_breeno)
    val hints = intArrayOf(R.string.page_indicator_none_menu_description,
        R.string.page_indicator_search_menu_description, R.string.page_indicator_breeno_menu_description)
    val names = listOf(str(R.string.page_indicator_none_menu_title), str(R.string.page_indicator_search_menu_title),
        str(R.string.page_indicator_breeno_menu_title))
    var shown = pick("indicator", 2)
    val base = ImageView(context).apply { setImageResource(images[shown]) }
    val over = ImageView(context).apply { alpha = 0f }
    val hint = context.text(str(hints[shown]), 12f, R.color.label2).apply { gravity = Gravity.CENTER }
    fun show(i: Int) {
        if (i == shown) return
        over.animate().cancel()
        base.setImageResource(images[shown]); over.setImageResource(images[i]); over.alpha = 0f
        over.animate().alpha(1f).setDuration(300).withEndAction { base.setImageResource(images[i]) }.start()
        shown = i; hint.text = str(hints[i])
    }
    card {
        add(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(32), dp(16), dp(24))
            addView(FrameLayout(context).apply { addView(base); addView(over) }, LinearLayout.LayoutParams(-1, dp(194)))
            addView(hint, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        })
    }
    lateinit var alerts: View
    fun choose(i: Int) {
        save("indicator", i); show(i)
        alerts.visibility = if (i == 2) View.VISIBLE else View.GONE
    }
    var toggle: Toggle? = null
    lateinit var menuHolder: FrameLayout
    fun buildMenu() {
        menuHolder.removeAllViews()
        menuHolder.addView(menuRow(str(R.string.page_indicator_additional_features_title), names, shown) {
            choose(it); save("breeno", it == 2); toggle?.set(it == 2, true)
        })
    }
    card {
        val t = Toggle(context).apply { set(shown == 2, false) }
        toggle = t
        add(row(str(R.string.page_indicator_breeno_menu_title), end = t) {
            t.set(!t.on, true); choose(if (t.on) 2 else 0); buildMenu()
        })
        menuHolder = FrameLayout(context)
        add(menuHolder)
        buildMenu()
    }
    alerts = card {
        switch(R.string.page_indicator_message_notification_title, "breeno_alerts",
            R.string.page_indicator_message_notification_description, true)
    }
    alerts.visibility = if (shown == 2) View.VISIBLE else View.GONE
}

fun SettingsActivity.searchScreen(title: Int) = page(str(title)) {
    lateinit var custom: View
    card {
        switch(R.string.dock_search_switch_title, "key_bottom_search_switch", def = true) {
            custom.visibility = if (it) View.VISIBLE else View.GONE
        }
    }
    custom = card {
        jump(R.string.bottom_search_custom_title, str(R.string.bottom_search_custom_summary)) {
            external(Intent.ACTION_WEB_SEARCH)
        }
    }
    custom.visibility = if (flag("key_bottom_search_switch", true)) View.VISIBLE else View.GONE
}

fun SettingsActivity.dockExpandScreen() = page(str(R.string.launcher_dock_expand_title)) {
    val large = resources.configuration.smallestScreenWidthDp >= 600
    fun anim(on: Boolean) = if (on) R.raw.dock_expand_setting_animation_on else R.raw.dock_expand_setting_animation_off
    val preview = context.lottie(anim(flag("dock_expand")))
    card {
        add(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(preview, LinearLayout.LayoutParams(-1, dp(180)))
            addView(context.text(str(R.string.launcher_dock_expand_tip), 12f, R.color.label2).apply { gravity = Gravity.CENTER })
        })
    }
    card {
        switch(R.string.launcher_dock_expand_switch_title, "dock_expand", R.string.launcher_dock_expand_switch_tip) {
            preview.setAnimation(anim(it)); preview.playAnimation()
        }
    }
}

fun SettingsActivity.taskbarScreen() = page(str(R.string.taskbar_setting)) {
    val tutorial = listOf(
        R.raw.taskbar_slide_gesture_guidance to R.string.quick_to_open_subscribe_item,
        R.raw.toggle_app_to_split_screen to R.string.drag_to_multi_window)
    val pager = Pager(context)
    val dots = Dots(context).apply { count = tutorial.size }
    tutorial.forEach { (raw, words) ->
        pager.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), 0)
            addView(context.lottie(raw), LinearLayout.LayoutParams(-1, 0, 1f))
            addView(context.text(str(words), 12f, R.color.label2).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(-1, dp(48)))
        })
    }
    pager.onScroll = { dots.position = it }
    // Keep the page's ScrollView from stealing horizontal drags.
    pager.setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false }
    card {
        add(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF4A5060.toInt()) // dots are white
            addView(pager, LinearLayout.LayoutParams(-1, dp(260)))
            addView(dots, LinearLayout.LayoutParams(-1, dp(28)))
        })
    }
    card {
        switch(R.string.show_taskbar_bottom_title, "key_show_taskbar", def = true)
        menu(R.string.taskbar_show_type, "taskbar_type",
            listOf(str(R.string.taskbar_show_resident), str(R.string.taskbar_show_float))) {
            if (it == 1) sheet(str(R.string.taskbar_show_type_in_app), str(R.string.taskbar_show_by_swipe_up),
                context.lottie(R.raw.taskbar_slide_gesture_guidance))
        }
    }
    card(R.string.taskbar_showing_content) {
        jump(R.string.taskbar_search_title, "taskbarSearch")
        switch(R.string.taskbar_subscribe_breeno, "key_show_breeno", def = true)
        switch(R.string.all_apps, "key_show_allApps", def = true)
        switch(R.string.global_search, "key_show_globalSearch", def = true)
        switch(R.string.taskbar_subscribe_file_bag, "key_show_fileManager", def = true)
        switch(R.string.expand_apps, "dock_expand")
    }
    recommended(this)
}

fun SettingsActivity.fallenScreen() = page(str(R.string.launcher_icon_fallen_title)) {
    card {
        add(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(32), dp(32), dp(32), dp(24))
            addView(context.lottie(R.raw.icon_fallen_setting_animation), LinearLayout.LayoutParams(-1, dp(194)))
            addView(context.text(str(R.string.launcher_icon_fallen_tip), 12f, R.color.label2),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
        })
    }
    card { switch(R.string.launcher_icon_fallen_title, "key_icon_fallen_switch") }
}

fun SettingsActivity.speedScreen() = page(str(R.string.app_startup_anim_speed)) {
    lateinit var chooser: View
    chooser = choice("startup_speed", listOf(R.string.moderate, R.string.enhance),
        listOf(context.lottie(R.raw.setting_app_start_up_moderate), context.lottie(R.raw.setting_app_start_up_enhance))) {
        chooser.select(it)
    }
    card { add(chooser) }
}

fun SettingsActivity.blurScreen() = page(str(R.string.material_blur_switch_title)) {
    card { switch(R.string.material_blur_switch_title, "material_blur", def = true) }
}

fun SettingsActivity.preferencesScreen() = page("Launcher preferences") {
    card {
        jump(R.string.notification_dots_title) { external(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        switch(R.string.auto_add_shortcuts_label, "pref_add_icon_to_home", R.string.auto_add_shortcuts_description, true)
        switch(R.string.allow_rotation_title, "pref_allowRotation", R.string.allow_rotation_desc)
        jump(R.string.developer_options_title, "developer")
    }
}

/** The OEM fills this from a fragment at runtime; no entries are defined in XML. */
fun SettingsActivity.developerScreen() = page(str(R.string.developer_options_title)) {}
