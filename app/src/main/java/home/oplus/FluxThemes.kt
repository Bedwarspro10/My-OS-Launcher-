package home.oplus

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.view.*
import android.widget.*
import com.coloros.lockscreen.ui.ClockFont
import com.coloros.lockscreen.ui.ClockSettings
import com.coloros.lockscreen.ui.WallpaperSettings
import java.io.File

private class Theme(val id: Int, val font: ClockFont, val glass: Boolean = true, val tint: Int? = null)

private val SANS = ClockFont.SANS
private val SERIF = ClockFont.SERIF
private val DOTS = ClockFont.DIGIT00
private val ROMA = ClockFont.ROMA
private val SLAB = ClockFont.DIGIT01
private val ROUND = ClockFont.DIGIT06
private const val WHITE = -1
private val GOLD = 0xFFE8B84B.toInt()
private val PINK = 0xFFF2B8A0.toInt()

private val sections = listOf(
    "Classic" to listOf(Theme(26, SANS), Theme(27, SANS), Theme(28, SANS)),
    "ColorOS" to listOf(Theme(21, SERIF), Theme(19, SANS), Theme(20, SANS)),
    "Sublime Grandeur" to listOf(Theme(23, SANS), Theme(24, SANS), Theme(25, DOTS, false, WHITE)),
    "Live Clock" to listOf(Theme(29, SLAB, false, 0xFF4DA8FF.toInt()), Theme(30, SLAB, false, 0xFFFFB27A.toInt()),
        Theme(31, SLAB, false, PINK)),
    "Make Your Moment" to listOf(Theme(9, ROUND, false, WHITE), Theme(17, ROUND, false, WHITE), Theme(5, SANS)),
    "Chase the Light" to listOf(Theme(15, SERIF, false, GOLD), Theme(11, SERIF, false, PINK), Theme(4, SERIF, false, GOLD)),
    "Glass and crystal" to listOf(Theme(18, SANS), Theme(12, ROUND), Theme(13, DOTS)),
    "Peaks" to listOf(Theme(8, ROMA), Theme(10, SLAB, false, WHITE), Theme(11, SERIF)),
    "Portrait" to listOf(Theme(3, ROUND, false, WHITE), Theme(4, SLAB, false, WHITE), Theme(5, SANS)))

/** Stores a bundled wallpaper where the lock screen reads it; returns the file name. */
fun SettingsActivity.installWallpaper(name: String): String {
    val file = "wallpaper_asset_$name"
    assets.open("wallpapers/$name.webp").use { i -> File(filesDir, file).outputStream().use { i.copyTo(it) } }
    return file
}

fun SettingsActivity.hasCutout(name: String) = assets.list("wallpapers").orEmpty().contains("${name}_fg.webp")

private fun SettingsActivity.applyTheme(theme: Theme) {
    val id = theme.id.toString()
    val lock = if (assets.list("wallpapers").orEmpty().contains("${id}_lock.webp")) "${id}_lock" else id
    val old = ClockSettings.load(this)
    old.copy(
        font = theme.font, textured = theme.glass, tint = theme.tint, lightness = 0.5f,
        wall = WallpaperSettings(file = installWallpaper(lock), depth = hasCutout(lock)),
        home = WallpaperSettings(file = installWallpaper(id)),
    ).save(this)
    Toast.makeText(this, "Theme applied", Toast.LENGTH_SHORT).show()
}

fun SettingsActivity.fluxScreen(): View = page("All Flux themes") {
    sections.forEach { (title, themes) ->
        addView(context.text(title, 16f).apply { setPadding(0, dp(18), 0, dp(10)) })
        addView(LinearLayout(context).apply {
            themes.forEachIndexed { n, theme ->
                val preview = FrameLayout(context).apply {
                    background = round(0xFF333333.toInt(), 18); clipToOutline = true
                    addView(ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(assets.open("wallpapers/${theme.id}_thumb.webp").use { BitmapFactory.decodeStream(it) })
                    }, FrameLayout.LayoutParams(-1, -1))
                    addView(TextView(context).apply {
                        text = "10:30"; textSize = 30f; gravity = Gravity.CENTER
                        typeface = Typeface.createFromAsset(assets, theme.font.asset)
                        setTextColor(theme.tint ?: Color.argb(220, 255, 255, 255))
                    }, FrameLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
                    setOnTouchListener { v, e ->
                        val s = if (e.actionMasked == MotionEvent.ACTION_DOWN) .95f else 1f
                        if (e.actionMasked != MotionEvent.ACTION_MOVE)
                            v.animate().scaleX(s).scaleY(s).setDuration(220).setInterpolator(curve).start()
                        false
                    }
                    setOnClickListener { this@fluxScreen.applyTheme(theme) }
                }
                addView(preview, LinearLayout.LayoutParams(0, dp(220), 1f).apply { if (n > 0) marginStart = dp(8) })
            }
        })
    }
    card { add(row("All wallpapers") { open("wallpapers") }) }
}
