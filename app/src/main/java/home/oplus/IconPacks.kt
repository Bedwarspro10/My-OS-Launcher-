package home.oplus

import android.content.Context
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.runtime.mutableIntStateOf
import java.util.Calendar

/** Icons from the bundled packs, matched to whatever app the real phone uses. */
object IconPacks {
    val names = listOf("System", "ColorOS", "HyperOS")
    /** Read by Compose so that the app grid reloads when the pack changes. */
    val version = mutableIntStateOf(0)

    fun current(c: Context) = c.getSharedPreferences("icon_pack", 0).getInt("pack", 1)
    fun select(c: Context, pack: Int) {
        c.getSharedPreferences("icon_pack", 0).edit().putInt("pack", pack).apply()
        com.coloros.lockscreen.ui.RealAppsRepository.clearApps()
        version.intValue++
    }

    // Package names other phones use (Pixel, Samsung, OnePlus, Vivo), then the pack's own names.
    private val roles = listOf(
        "com.google.android.dialer com.samsung.android.dialer com.oplus.dialer" to
            "com.android.contacts.dialer com.android.contacts.activities.TwelveKeyDialer",
        "com.google.android.contacts com.samsung.android.app.contacts com.oplus.contacts" to "com.android.contacts",
        "com.google.android.apps.messaging com.samsung.android.messaging com.oplus.mms" to "com.android.mms",
        "com.google.android.GoogleCamera com.sec.android.app.camera com.oplus.camera com.oneplus.camera org.codeaurora.snapcam" to
            "com.oplus.camera com.android.camera",
        "com.google.android.apps.photos com.sec.android.gallery3d com.oneplus.gallery" to "com.coloros.gallery3d com.miui.gallery",
        "com.google.android.deskclock com.sec.android.app.clockpackage com.oneplus.deskclock" to "com.coloros.alarmclock com.android.deskclock",
        "com.google.android.calendar com.samsung.android.calendar" to "com.coloros.calendar com.android.calendar",
        "com.google.android.calculator com.sec.android.app.popupcalculator com.oneplus.calculator" to "com.coloros.calculator com.miui.calculator",
        "com.google.android.apps.nbu.files com.sec.android.app.myfiles com.oneplus.filemanager" to "com.coloros.filemanager com.android.fileexplorer",
        "com.google.android.gm com.samsung.android.email.provider" to "com.android.email",
        "com.samsung.android.app.notes com.google.android.keep" to "com.coloros.note com.miui.notes",
    ).map { it.first.split(" ") to it.second.split(" ") }

    fun icon(c: Context, pkg: String, size: Int): Bitmap? {
        val pack = current(c)
        if (pack == 0) return null
        val ids = listOf(pkg) + roles.filter { pkg in it.first || pkg in it.second }.flatMap { it.second }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.clipPath(Path().apply {
            addRoundRect(0f, 0f, size.toFloat(), size.toFloat(), size * .28f, size * .28f, Path.Direction.CW)
        })
        fun draw(path: String) = runCatching {
            c.assets.open(path).use {
                canvas.drawBitmap(BitmapFactory.decodeStream(it)!!, null, Rect(0, 0, size, size), Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }.isSuccess
        if (pack == 2) {
            if (ids.any { "calendar" in it } &&
                draw("iconpack/calendar/Calendar_${Calendar.getInstance().get(Calendar.DAY_OF_MONTH)}.png")) return out
            return if (ids.any { draw("iconpack/$it.png") }) out else null
        }
        val found = ids.any {
            val bg = draw("uxicons/$it/recbg.webp")
            val fg = draw("uxicons/$it/recfg.webp")
            bg || fg
        }
        return if (found) out else null
    }

    fun drawable(c: Context, pkg: String): Drawable? = icon(c, pkg, 192)?.let { BitmapDrawable(c.resources, it) }
}
