package port.settings

import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import com.coloros.lockscreen.MainActivity
import com.coloros.lockscreen.R
import com.coloros.lockscreen.ui.ClockSettings
import com.coloros.lockscreen.ui.WallpaperSettings
import home.oplus.SettingsActivity
import home.oplus.hasCutout
import org.json.JSONObject
import java.io.File

/** Settings rows that keep the behaviour of the old page: a system page or one of our existing screens. */
private val destinations = mapOf(
    "Airplane mode" to Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Wi-Fi" to Settings.ACTION_WIFI_SETTINGS,
    "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "Mobile network" to Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
    "Device Connect" to Settings.ACTION_CAST_SETTINGS, "Home screen, Lock screen & Style" to "style",
    "Display & brightness" to Settings.ACTION_DISPLAY_SETTINGS, "Sound & vibration" to "sound",
    "Notifications & Quick Settings" to "android.settings.ALL_APPS_NOTIFICATION_SETTINGS",
    "Password & biometrics" to Settings.ACTION_SECURITY_SETTINGS, "Privacy and security" to Settings.ACTION_PRIVACY_SETTINGS,
    "Safety & emergency" to "android.settings.EMERGENCY_SETTINGS", "Location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
    "Digital Wellbeing & Family Care" to "android.settings.DIGITAL_WELLBEING_SETTINGS",
    "Apps" to "apps", "Battery" to "android.intent.action.POWER_USAGE_SUMMARY",
    "Accessibility & convenience" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
    "AI" to Settings.ACTION_VOICE_INPUT_SETTINGS, "HeyTap Cloud" to Settings.ACTION_SYNC_SETTINGS,
    "Wallet & payment" to Settings.ACTION_NFC_PAYMENT_SETTINGS, "System & update" to "update", "About device" to "about",
    "Accounts & backup" to Settings.ACTION_SYNC_SETTINGS, "Sign in" to Settings.ACTION_SYNC_SETTINGS,
    "Help & feedback" to Settings.ACTION_SETTINGS,
)

private var json: JSONObject? = null
private val values = mutableStateMapOf<String, Any>()

private fun SettingsActivity.go(destination: String) =
    if (destination.contains('.')) external(destination) else open(destination)

private fun SettingsActivity.applyWallpaper(wall: Any, lock: Boolean, home: Boolean) {
    runCatching {
        fun copy(suffix: String): String {
            // An asset id, the wallpaper already in use (File), the built-in default (drawable id) or an album Uri.
            val name = if (wall is String) "wallpaper_asset_$wall$suffix" else "wallpaper_custom_${System.currentTimeMillis()}$suffix"
            val input = when (wall) {
                is String -> assets.open("wallpapers/$wall$suffix.webp")
                is File -> wall.inputStream()
                is Int -> resources.openRawResource(wall)
                else -> contentResolver.openInputStream(wall as android.net.Uri)!!
            }
            input.use { i -> File(filesDir, name).outputStream().use { i.copyTo(it) } }
            return name
        }
        val old = ClockSettings.load(this)
        val id = wall as? String
        val hasLock = id != null && assets.list("wallpapers").orEmpty().contains("${id}_lock.webp")
        old.copy(
            wall = if (lock) WallpaperSettings(file = copy(if (hasLock) "_lock" else ""),
                depth = id != null && !hasLock && hasCutout(id)) else old.wall,
            home = if (home) WallpaperSettings(file = copy("")) else old.home,
        ).save(this)
    }.onSuccess { Toast.makeText(this, "Wallpaper applied", Toast.LENGTH_SHORT).show() }
        .onFailure { Toast.makeText(this, "Couldn't apply wallpaper", Toast.LENGTH_SHORT).show() }
}

private fun SettingsActivity.styleOpen(route: String) = when (route.removePrefix("style/")) {
    "Wallpapers" -> open("wallpapers")
    "Themes" -> open("flux")
    "Icons" -> open("icons")
    "Launcher", "Colors" -> open("main")
    "Home screen settings" -> open("main")
    "Lock screen", "Always-On Display" -> startActivity(android.content.Intent(this, MainActivity::class.java))
    "Gestures" -> external("android.settings.GESTURE_SETTINGS")
    "Carousel wallpapers" -> external(android.content.Intent.ACTION_SET_WALLPAPER)
    else -> external(Settings.ACTION_DISPLAY_SETTINGS)
}

/** Hosts one of the ported Compose screens as a View in SettingsActivity's screen stack. */
fun SettingsActivity.portScreen(route: String): View {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    @Suppress("DEPRECATION")
    window.decorView.systemUiVisibility = if (night) 0 else
        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    val pageColor = if (night) 0xFF000000.toInt() else 0xFFF0F1F2.toInt()
    window.statusBarColor = pageColor
    window.navigationBarColor = pageColor
    val data = json ?: JSONObject(assets.open("settings_port/screens.json").bufferedReader().readText()).also { json = it }
    return ComposeView(this).apply {
        setBackgroundColor(pageColor)
        isClickable = true
        setContent {
            val colors = if (isSystemInDarkTheme())
                darkColorScheme(primary = Color(0xFF3B88FF), surface = Color(0xFF1C1C1E), surfaceContainer = Color.Black, onSurface = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF8E8E93))
            else lightColorScheme(primary = Color(0xFF0066FF), surface = Color.White, surfaceContainer = Color(0xFFF0F1F2), onSurface = Color(0xFF111111), onSurfaceVariant = Color(0xFF777777))
            MaterialTheme(colors) {
                // The activity's root view already applies the system bar insets.
                Surface(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.systemBars), color = colors.surfaceContainer) {
                    val apply = { w: Any, lock: Boolean, home: Boolean -> applyWallpaper(w, lock, home) }
                    when (route) {
                        "style" -> {
                            val file = ClockSettings.load(this@portScreen).wall.file
                            Personalize(file?.let { File(filesDir, it) } ?: R.drawable.wallpaper_coloros, apply) { styleOpen(it) }
                        }
                        "wallpapers" -> Wallpapers(apply) { styleOpen(it) }
                        else -> {
                            fun on(key: String) = Settings.Global.getInt(contentResolver, key, 0) != 0
                            val summaries = mapOf(
                                "Wi-Fi" to if (on(Settings.Global.WIFI_ON)) "On" else "Off",
                                "Bluetooth" to if (on("bluetooth_on")) "On" else "Off",
                                "airplane" to if (on(Settings.Global.AIRPLANE_MODE_ON)) "on" else "off")
                            val id = if (route == "system") "top_level_settings_oplus" else route.removePrefix("port:")
                            Screen(data, id, values, { title ->
                                // Only the main list is redirected; sub-pages keep their own rows.
                                val d = if (route == "system") destinations[title] else null
                                if (d != null) go(d)
                                d != null
                            }, if (route == "system") summaries else emptyMap()) {
                                if (data.has(it)) open("port:$it") else open(it)
                            }
                        }
                    }
                }
            }
        }
    }
}
