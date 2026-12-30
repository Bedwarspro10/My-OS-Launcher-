package com.coloros.lockscreen.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class HeaderWidget { NONE, WEATHER, STEPS }

/** TOP: header above clock. BOTTOM: header below. STACKED: two rows, header beside. */
enum class ClockLayout { TOP, BOTTOM, STACKED }

const val MOCK_TEMP = "22°"
const val MOCK_STEPS = "689"

data class ClockSettings(
    val header: HeaderWidget = HeaderWidget.WEATHER,
    val layout: ClockLayout = ClockLayout.TOP,
    val font: ClockFont = ClockFont.DIGIT00,
    val size: Float = 0.82f,
    /** Stroke thickness, 0..1 over the font's wght axis; -1 keeps the font's own weight. */
    val weight: Float = -1f,
    val textured: Boolean = true,
    val tint: Int? = null,
    val lightness: Float = 0.5f,
    val wall: WallpaperSettings = WallpaperSettings(),
    /** Home screen wallpaper: only file, blur and pattern effect are used. */
    val home: WallpaperSettings = WallpaperSettings(),
    val icons: IconSettings = IconSettings(),
) {
    /** Swatch colour with the lightness bar applied (black -> colour -> white). */
    val shownTint: Int?
        get() = tint?.let {
            val target = if (lightness < 0.5f) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            androidx.core.graphics.ColorUtils.blendARGB(it, target, kotlin.math.abs(lightness - 0.5f) * 2f)
        }

    fun save(context: Context, store: String = "lock_clock") {
        context.getSharedPreferences(store, Context.MODE_PRIVATE).edit()
            .putString("header", header.name).putString("layout", layout.name)
            .putString("font", font.name).putFloat("size", size).putFloat("weight", weight)
            .putBoolean("textured", textured)
            .putBoolean("hasTint", tint != null).putInt("tint", tint ?: 0)
            .putFloat("lightness", lightness)
            .putFloat("w_scale", wall.scale).putFloat("w_x", wall.panX).putFloat("w_y", wall.panY)
            .putBoolean("w_blurOn", wall.blurOn).putFloat("w_blur", wall.blur)
            .putFloat("w_h", wall.hue).putFloat("w_s", wall.saturation).putFloat("w_l", wall.lightness)
            .putString("w_lut", wall.lut).putBoolean("w_depth", wall.depth).putString("w_file", wall.file)
            .putString("w_pattern", wall.patternEffect.name)
            .putString("h_file", home.file).putBoolean("h_blurOn", home.blurOn).putFloat("h_blur", home.blur)
            .putString("h_pattern", home.patternEffect.name)
            .putInt("i_style", icons.style).putBoolean("i_art", icons.artPlus).putFloat("i_size", icons.size)
            .putFloat("i_corner", icons.corner).putInt("i_name", icons.name).putInt("i_color", icons.color)
            .apply()
    }

    companion object {
        /** The Home widget's own look. First run starts as a copy of the Lock clock. */
        fun loadHome(context: Context, lock: ClockSettings): ClockSettings {
            if (context.getSharedPreferences("home_clock_face", Context.MODE_PRIVATE).all.isEmpty()) {
                lock.save(context, "home_clock_face")
            }
            return load(context, "home_clock_face")
        }

        fun load(context: Context, store: String = "lock_clock"): ClockSettings {
            val p = context.getSharedPreferences(store, Context.MODE_PRIVATE)
            val d = ClockSettings()
            return ClockSettings(
                header = HeaderWidget.entries.find { it.name == p.getString("header", null) } ?: d.header,
                layout = ClockLayout.entries.find { it.name == p.getString("layout", null) } ?: d.layout,
                font = ClockFont.entries.find { it.name == p.getString("font", null) } ?: d.font,
                size = p.getFloat("size", d.size),
                weight = p.getFloat("weight", d.weight),
                textured = p.getBoolean("textured", d.textured),
                tint = if (p.getBoolean("hasTint", false)) p.getInt("tint", 0) else null,
                lightness = p.getFloat("lightness", 0.5f),
                home = WallpaperSettings(
                    file = p.getString("h_file", null),
                    blurOn = p.getBoolean("h_blurOn", false),
                    blur = p.getFloat("h_blur", 0.5f),
                    patternEffect = WallpaperPatternEffect.fromName(p.getString("h_pattern", "ORIGINAL")),
                ),
                icons = IconSettings(
                    p.getInt("i_style", 0), p.getBoolean("i_art", true),
                    p.getFloat("i_size", IconSettings.DEFAULT_SIZE), p.getFloat("i_corner", 0f),
                    p.getInt("i_name", 2).coerceIn(0, 4), p.getInt("i_color", 0),
                ),
                wall = WallpaperSettings(
                    p.getFloat("w_scale", 1f), p.getFloat("w_x", 0f), p.getFloat("w_y", 0f),
                    p.getBoolean("w_blurOn", false), p.getFloat("w_blur", 0.5f),
                    p.getFloat("w_h", 0f), p.getFloat("w_s", 0f), p.getFloat("w_l", 0f),
                    p.getString("w_lut", null), p.getBoolean("w_depth", false), p.getString("w_file", null),
                    WallpaperPatternEffect.fromName(p.getString("w_pattern", "ORIGINAL")),
                ),
            )
        }
    }
}

object EditorSpec {
    const val MORPH_MS = 480   // duration is not an XML value
}

class LockEditorState(private val context: Context) {
    var committed: ClockSettings by mutableStateOf(ClockSettings.load(context))
        private set
    var draft: ClockSettings by mutableStateOf(committed)

    // Settings writes the same preferences; pick its changes up. Held in a field so it is not collected.
    private val storeListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        if (!editing) {
            committed = ClockSettings.load(context)
            draft = committed
        }
    }
    init {
        context.getSharedPreferences("lock_clock", Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(storeListener)
    }
    var editing by mutableStateOf(false)
        private set
    var sheetOpen by mutableStateOf(false)
    var effectsOpen by mutableStateOf(false)
    var iconsOpen by mutableStateOf(false)
    var hasSubject by mutableStateOf(false)
    var discardOpen by mutableStateOf(false)
    var partialAod by mutableStateOf(false)
    private var committedPartialAod = false

    /** 0 = lock screen, 1 = editor card. */
    val morph = Animatable(0f)

    /** 0 = Lock screen page, 1 = Always-On Display page. */
    val page = Animatable(0f)

    val settings: ClockSettings get() = if (editing) draft else committed

    /** Editor offset while opened from Home: 1 = below the screen, 0 = in place. */
    val rise = Animatable(0f)
    private var returnHome: (suspend () -> Unit)? = null

    private val changed get() = draft != committed || partialAod != committedPartialAod

    private fun spec() = tween<Float>(EditorSpec.MORPH_MS, easing = OppoSprings.COMMON.asEasing())

    suspend fun enter() {
        if (editing) return
        draft = committed
        partialAod = committedPartialAod
        page.snapTo(0f)
        editing = true
        morph.animateTo(1f, spec())
    }

    /** Opens straight on the Home screen card, rising from the bottom. */
    suspend fun enterFromHome(onReturn: suspend () -> Unit) {
        if (editing) return
        returnHome = onReturn
        draft = committed
        partialAod = committedPartialAod
        rise.snapTo(1f)
        page.snapTo(-1f)
        morph.snapTo(1f)
        editing = true
        rise.animateTo(0f, spec())
    }

    private suspend fun leave() {
        sheetOpen = false
        effectsOpen = false
        iconsOpen = false
        discardOpen = false
        returnHome?.let { back ->
            returnHome = null
            rise.animateTo(1f, spec())
            back()
            morph.snapTo(0f)
            page.snapTo(0f)
            editing = false
            rise.snapTo(0f)
            return
        }
        if (page.value != 0f) page.animateTo(0f, spec())
        morph.animateTo(0f, spec())
        editing = false
    }

    suspend fun apply() {
        committed = draft
        committedPartialAod = partialAod
        committed.save(context)
        leave()
    }

    suspend fun cancel() {
        if (changed) {
            sheetOpen = false
            effectsOpen = false
            iconsOpen = false
            discardOpen = true
        } else leave()
    }

    suspend fun discard() {
        draft = committed
        partialAod = committedPartialAod
        leave()
    }
}

/** Most saturated colour of the wallpaper, lightened: the eyedropper swatch. */
fun wallpaperAccent(bitmap: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(bitmap, 24, 48, true)
    val hsv = FloatArray(3)
    var best = 0f
    var hue = 320f
    for (x in 0 until small.width) for (y in 0 until small.height) {
        android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
        val score = hsv[1] * hsv[2]
        if (score > best) { best = score; hue = hsv[0] }
    }
    return android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.4f, 1f))
}
