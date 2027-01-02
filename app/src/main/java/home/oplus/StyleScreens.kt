package home.oplus

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.*
import android.widget.*
import com.coloros.lockscreen.MainActivity
import com.coloros.lockscreen.R
import com.coloros.lockscreen.ui.ClockFont
import com.coloros.lockscreen.ui.ClockSettings
import com.coloros.lockscreen.ui.WallpaperSettings
import java.io.File
import java.util.Date

fun SettingsActivity.asset(path: String, sample: Int = 1): Bitmap? = runCatching {
    assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}.getOrNull()

fun SettingsActivity.image(bitmap: Bitmap?) = ImageView(this).apply {
    setImageBitmap(bitmap); scaleType = ImageView.ScaleType.CENTER_CROP
}

/** Date over tall digits, as on the lock screen cards. */
fun SettingsActivity.clock(font: ClockFont, size: Float, tint: Int?, time: String) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
    fun line(s: String, sp: Float) = TextView(context).apply {
        text = s; textSize = sp; gravity = Gravity.CENTER; includeFontPadding = false
        setTextColor(tint ?: 0xE6FFFFFF.toInt())
    }
    addView(line(android.text.format.DateFormat.format("d MMM EEE", Date()).toString(), size / 6))
    addView(line(time, size).apply {
        typeface = Typeface.createFromAsset(assets, font.asset); textScaleX = 0.62f
    })
}

fun View.pressable() = setOnTouchListener { v, e ->
    if (e.actionMasked != MotionEvent.ACTION_MOVE) {
        val s = if (e.actionMasked == MotionEvent.ACTION_DOWN) .95f else 1f
        v.animate().scaleX(s).scaleY(s).setDuration(220).setInterpolator(curve).start()
    }
    false
}

fun SettingsActivity.frame(radius: Int, click: () -> Unit) = FrameLayout(this).apply {
    background = round(col(R.color.card), radius); clipToOutline = true
    pressable(); setOnClickListener { click() }
}

fun SettingsActivity.pill(label: String, click: () -> Unit) = TextView(this).apply {
    text = label; textSize = 14f; typeface = roboto(600); gravity = Gravity.CENTER
    setTextColor(col(R.color.label)); setPadding(dp(28), dp(11), dp(28), dp(11))
    background = round((col(R.color.surface_top) and 0x00FFFFFF) or (0xF0 shl 24), 22)
    elevation = dp(4).toFloat(); pressable(); setOnClickListener { click() }
}

private fun FrameLayout.caption(a: SettingsActivity, s: String) = addView(TextView(context).apply {
    text = "$s  ›"; textSize = 13f; typeface = roboto(600); setTextColor(a.col(R.color.label))
}, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM).apply { setMargins(context.dp(14), 0, 0, context.dp(12)) })

private fun SettingsActivity.iconRow(title: String, color: Int, glyph: String, click: () -> Unit) =
    row(title, click = click).apply {
        addView(TextView(context).apply {
            text = glyph; textSize = 14f; setTextColor(-1); gravity = Gravity.CENTER; background = round(color, 14)
        }, 0, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(12) })
    }

fun SettingsActivity.styleScreen(): View = page("Home screen, Lock screen & style") {
    val now = android.text.format.DateFormat.format("HH:mm", Date()).toString()
    val set = ClockSettings.load(context)
    val wall = set.wall.file?.let { BitmapFactory.decodeFile(File(filesDir, it).path) }
        ?: BitmapFactory.decodeResource(resources, R.drawable.wallpaper_coloros)
    fun lock() = startActivity(Intent(this@styleScreen, MainActivity::class.java))

    val preview = frame(22) { lock() }.apply {
        addView(image(wall), FrameLayout.LayoutParams(-1, -1))
        addView(clock(set.font, 62f, set.shownTint, now), FrameLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        addView(pill("✓ In use") { lock() }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            .apply { bottomMargin = dp(14) })
    }
    addView(preview, LinearLayout.LayoutParams(dp(170), dp(360)).apply { gravity = Gravity.CENTER_HORIZONTAL })
    addView(pill("All Flux themes") { open("flux") },
        LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(20); bottomMargin = dp(16) })

    fun columns(height: Int, a: View, b: View) = addView(LinearLayout(context).apply {
        addView(a, LinearLayout.LayoutParams(0, -1, 1f))
        addView(b, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(8) })
    }, LinearLayout.LayoutParams(-1, dp(height)).apply { topMargin = dp(8) })

    val wallpapers = frame(22) { open("wallpapers") }.apply {
        addView(image(wall), FrameLayout.LayoutParams(-1, -1)); caption(this@styleScreen, "Wallpapers")
    }
    val aod = frame(22) { lock() }.apply {
        background = round(Color.BLACK, 22)
        addView(clock(set.font, 34f, -1, now), FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        addView(TextView(context).apply { text = "Always-On Display  ›"; textSize = 13f; setTextColor(-1) },
            FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM).apply { setMargins(dp(14), 0, 0, dp(12)) })
    }
    val icons = frame(22) { open("icons") }.apply {
        val grid = GridLayout(context).apply { columnCount = 3 }
        listOf("com.android.settings", "com.android.mms", "com.android.contacts.dialer", "com.oplus.camera",
            "com.coloros.gallery3d", "com.coloros.filemanager").forEach {
            grid.addView(ImageView(context).apply { setImageBitmap(IconPacks.icon(context, it, 96)) },
                ViewGroup.MarginLayoutParams(dp(34), dp(34)).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        }
        addView(grid, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); caption(this@styleScreen, "Icons")
    }
    fun big(text: String, label: String, click: () -> Unit) = frame(22, click).apply {
        addView(TextView(context).apply { this.text = text; textSize = 44f; setTextColor(col(R.color.label)); gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-1, -1))
        caption(this@styleScreen, label)
    }
    columns(290, wallpapers, LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(aod, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(icons, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
    })
    columns(140, big("Aa", "Font") { external(android.provider.Settings.ACTION_DISPLAY_SETTINGS) },
        big("🎨", "More") { external(android.provider.Settings.ACTION_DISPLAY_SETTINGS) })

    card {
        add(iconRow("Home screen settings", 0xFF2E7CF6.toInt(), "⌂") { open("main") })
        add(iconRow("Lock screen settings", 0xFFF0862E.toInt(), "🔒") { lock() })
        add(iconRow("Gestures", 0xFF2FA86A.toInt(), "↗") { external("android.settings.GESTURE_SETTINGS") })
    }
}

private fun SettingsActivity.ids() = assets.list("wallpapers").orEmpty().filter { it.endsWith("_thumb.webp") }
    .map { it.removeSuffix("_thumb.webp") }.sortedBy { it.toIntOrNull() ?: 0 }

private val groups = listOf("Classic" to listOf(26, 27, 28, 18, 12, 13), "ColorOS" to listOf(19, 20, 21, 6, 7, 22),
    "Sublime Grandeur" to listOf(23, 24, 25, 8, 10, 11), "Live Clock" to listOf(29, 30, 31),
    "Portrait" to listOf(1, 2, 3, 4, 5, 9, 14, 15, 16, 17))

fun SettingsActivity.wallpaperScreen(): View = page("Wallpapers") {
    card {
        add(row("Choose from album", "A photo of your own") {
            startActivity(Intent(this@wallpaperScreen, MainActivity::class.java))
        })
    }
    groups.forEach { (title, list) ->
        addView(context.text("$title  ${list.size}", 14f).apply { setPadding(dp(4), dp(12), 0, dp(8)) })
        list.chunked(3).forEach { three ->
            addView(LinearLayout(context).apply {
                (0..2).forEach { n ->
                    val id = three.getOrNull(n)
                    val view = if (id == null) View(context) else frame(16) { open("preview:$id") }.apply {
                        addView(image(asset("wallpapers/${id}_thumb.webp")), FrameLayout.LayoutParams(-1, -1))
                    }
                    addView(view, LinearLayout.LayoutParams(0, dp(210), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
                }
            })
        }
    }
}

private fun SettingsActivity.applyWallpaper(id: String, lock: Boolean, home: Boolean) {
    val old = ClockSettings.load(this)
    val special = assets.list("wallpapers").orEmpty().contains("${id}_lock.webp")
    old.copy(
        wall = if (lock) WallpaperSettings(file = installWallpaper(if (special) "${id}_lock" else id),
            depth = !special && hasCutout(id)) else old.wall,
        home = if (home) WallpaperSettings(file = installWallpaper(id)) else old.home,
    ).save(this)
    Toast.makeText(this, "Wallpaper applied", Toast.LENGTH_SHORT).show()
}

private fun SettingsActivity.applyTo(id: String) {
    val dialog = Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = round(col(R.color.surface_top), 28)
        setPadding(dp(20), dp(20), dp(20), dp(12))
        addView(context.text("Choose where to apply this wallpaper", 16f).apply { gravity = Gravity.CENTER })
    }
    listOf("Lock screen", "Home screen", "Lock screen and Home screen").forEachIndexed { i, name ->
        box.addView(pill(name) { dialog.dismiss(); applyWallpaper(id, i != 1, i != 0) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }
    dialog.setContentView(box)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0)); setGravity(Gravity.BOTTOM)
        setLayout(resources.displayMetrics.widthPixels - dp(24), -2)
        attributes = attributes.apply { y = dp(16); windowAnimations = android.R.style.Animation_InputMethod }
    }
    dialog.show()
}

/** Full-screen wallpaper with a thumbnail strip and the Apply to button. */
fun SettingsActivity.previewScreen(first: String): View = FrameLayout(this).apply {
    var shown = first
    isClickable = true; setBackgroundColor(Color.BLACK)
    val big = image(asset("wallpapers/$shown.webp"))
    addView(big, FrameLayout.LayoutParams(-1, -1))
    val strip = LinearLayout(context)
    ids().forEach { id ->
        strip.addView(frame(10) {
            shown = id
            big.animate().alpha(0f).setDuration(120).withEndAction {
                big.setImageBitmap(asset("wallpapers/$id.webp")); big.animate().alpha(1f).setDuration(200).start()
            }.start()
        }.apply { addView(image(asset("wallpapers/${id}_thumb.webp", 2)), FrameLayout.LayoutParams(-1, -1)) },
            LinearLayout.LayoutParams(dp(52), dp(104)).apply { marginEnd = dp(8) })
    }
    addView(HorizontalScrollView(context).apply { addView(strip); setPadding(dp(16), 0, dp(16), 0) },
        FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = dp(92) })
    addView(pill("Apply to") { applyTo(shown) },
        FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(32), 0, dp(32), dp(28)) })
}

fun SettingsActivity.iconsScreen(): View = page("Icons") {
    val checks = ArrayList<TextView>()
    IconPacks.names.forEachIndexed { pack, name ->
        card {
            val mark = context.text(if (IconPacks.current(context) == pack) "✓" else "", 18f, R.color.primary)
            checks.add(mark)
            add(row(name, end = mark) {
                IconPacks.select(context, pack)
                checks.forEachIndexed { i, t -> t.text = if (i == pack) "✓" else "" }
            })
        }
    }
}
