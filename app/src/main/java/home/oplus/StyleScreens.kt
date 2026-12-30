package home.oplus

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.view.*
import android.widget.*
import com.coloros.lockscreen.MainActivity
import com.coloros.lockscreen.ui.ClockSettings
import com.coloros.lockscreen.ui.WallpaperSettings
import java.io.File

private fun SettingsActivity.caption(s: String) = TextView(this).apply {
    text = s; textSize = 14f; typeface = roboto(500); setTextColor(-1); setShadowLayer(6f, 0f, 1f, Color.BLACK)
}

private fun SettingsActivity.asset(path: String, sample: Int = 1) = runCatching {
    assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}.getOrNull()

private fun SettingsActivity.tile(name: String, preview: android.graphics.Bitmap?, click: () -> Unit) = FrameLayout(this).apply {
    background = round(0xFF222826.toInt(), 22); clipToOutline = true
    if (preview != null) addView(ImageView(context).apply {
        setImageBitmap(preview); scaleType = ImageView.ScaleType.CENTER_CROP
    }, FrameLayout.LayoutParams(-1, -1))
    addView(caption("$name  ›"), FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM).apply { setMargins(dp(14), 0, 0, dp(12)) })
    setOnTouchListener { v, e ->
        val s = if (e.actionMasked == MotionEvent.ACTION_DOWN) .95f else 1f
        if (e.actionMasked != MotionEvent.ACTION_MOVE) v.animate().scaleX(s).scaleY(s).setDuration(220).setInterpolator(curve).start()
        false
    }
    setOnClickListener { click() }
}

private fun SettingsActivity.pair(parent: LinearLayout, height: Int, a: View, b: View) =
    parent.addView(LinearLayout(this).apply {
        addView(a, LinearLayout.LayoutParams(0, -1, 1f))
        addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(8) })
    }, LinearLayout.LayoutParams(-1, dp(height)).apply { topMargin = dp(8) })

fun SettingsActivity.styleScreen(): View = page("Home screen, Lock screen & style") {
    val lock = ClockSettings.load(context)
    val wall = lock.wall.file?.let { BitmapFactory.decodeFile(File(filesDir, it).path) }
        ?: BitmapFactory.decodeResource(resources, com.coloros.lockscreen.R.drawable.wallpaper_coloros)
    fun home() = startActivity(Intent(this@styleScreen, MainActivity::class.java))
    addView(tile("In use", wall) { home() }, LinearLayout.LayoutParams(dp(150), dp(300)).apply { gravity = Gravity.CENTER_HORIZONTAL })
    card { add(row("All Flux themes") { open("flux") }) }
    pair(this, 240, tile("Wallpapers", wall) { open("wallpapers") },
        tile("Always-On Display", asset("wallpapers/19_aod.webp", 2)) { home() })
    pair(this, 150, tile("Icons", IconPacks.icon(context, "com.android.settings", 256)) { open("icons") },
        tile("Font", null) { external(android.provider.Settings.ACTION_DISPLAY_SETTINGS) })
    card {
        jump(com.coloros.lockscreen.R.string.launcher_setting) { open("main") }
        add(row("Lock screen settings", "Opens the lock screen; hold it to customize") { home() })
        add(row("Gestures") { external("android.settings.GESTURE_SETTINGS") })
        add(row("Display size") { external(android.provider.Settings.ACTION_DISPLAY_SETTINGS) })
    }
}

fun SettingsActivity.wallpaperScreen(): View = page("Wallpapers") {
    val ids = assets.list("wallpapers").orEmpty().filter { it.endsWith("_thumb.webp") }
        .map { it.removeSuffix("_thumb.webp") }.sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    fun apply(id: String, lock: Boolean, home: Boolean) {
        fun copy(name: String): String {
            val file = "wallpaper_asset_$name"
            assets.open("wallpapers/$name.webp").use { i -> File(filesDir, file).outputStream().use { i.copyTo(it) } }
            return file
        }
        val old = ClockSettings.load(this@wallpaperScreen)
        val hasLock = assets.list("wallpapers").orEmpty().contains("${id}_lock.webp")
        old.copy(
            wall = if (lock) WallpaperSettings(file = copy(if (hasLock) "${id}_lock" else id),
                depth = !hasLock && hasCutout(id)) else old.wall,
            home = if (home) WallpaperSettings(file = copy(id)) else old.home,
        ).save(this@wallpaperScreen)
        Toast.makeText(this@wallpaperScreen, "Wallpaper applied", Toast.LENGTH_SHORT).show()
    }
    ids.chunked(3).forEach { three ->
        addView(LinearLayout(context).apply {
            (0..2).forEach { n ->
                val id = three.getOrNull(n)
                val view = if (id == null) View(context) else ImageView(context).apply {
                    setImageBitmap(asset("wallpapers/${id}_thumb.webp")); scaleType = ImageView.ScaleType.CENTER_CROP
                    background = round(0xFF333333.toInt(), 16); clipToOutline = true
                    setOnClickListener {
                        android.app.AlertDialog.Builder(this@wallpaperScreen)
                            .setItems(arrayOf("Lock screen", "Home screen", "Both")) { _, i -> apply(id, i != 1, i != 0) }.show()
                    }
                }
                addView(view, LinearLayout.LayoutParams(0, dp(210), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
        })
    }
}

fun SettingsActivity.iconsScreen(): View = page("Icons") {
    val sample = listOf("com.android.contacts.dialer", "com.android.mms", "com.android.settings", "com.android.calendar")
    val checks = ArrayList<TextView>()
    IconPacks.names.forEachIndexed { pack, name ->
        card {
            add(row(name) {
                IconPacks.select(context, pack)
                checks.forEachIndexed { i, t -> t.text = if (i == pack) "✓" else "" }
            }.also { r ->
                val mark = context.text(if (IconPacks.current(context) == pack) "✓" else "", 18f, com.coloros.lockscreen.R.color.primary)
                checks.add(mark); r.addView(mark)
            })
            if (pack > 0) add(LinearLayout(context).apply {
                setPadding(dp(12), dp(8), dp(12), dp(12))
                sample.forEach { pkg ->
                    val path = if (pack == 1) "uxicons/$pkg/recfg.webp" else
                        "iconpack/${if (pkg.endsWith("dialer")) "com.android.contacts.activities.TwelveKeyDialer" else pkg}.png"
                    addView(ImageView(context).apply { setImageBitmap(asset(path)) }, LinearLayout.LayoutParams(0, dp(48), 1f))
                }
            })
        }
    }
}
