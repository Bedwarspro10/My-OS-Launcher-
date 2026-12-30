package home.oplus

import android.app.ActivityManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*

private fun SettingsActivity.night() =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
private fun SettingsActivity.ink() = if (night()) -1 else 0xFF111111.toInt()

private fun SettingsActivity.label(s: String, size: Float = 15f, grey: Boolean = false) = TextView(this).apply {
    text = s; textSize = size; typeface = roboto(if (grey) 400 else 500)
    setTextColor(if (grey) 0xFF8A8A8E.toInt() else ink())
}

private fun SettingsActivity.sub(title: String, fill: LinearLayout.() -> Unit) =
    page(title, fill).apply { setBackgroundColor((if (night()) 0xFF000000 else 0xFFF0F1F3).toInt()) }

private fun SettingsActivity.box(parent: LinearLayout) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(4))
    background = round((if (night()) 0xFF1B1B1D else 0xFFFFFFFF).toInt(), 20); clipToOutline = true
    parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
}

private fun SettingsActivity.line(card: LinearLayout, title: String, value: String = "", click: (() -> Unit)? = null) {
    card.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(50); setPadding(dp(16), dp(6), dp(16), dp(6))
        addView(label(title), LinearLayout.LayoutParams(0, -2, 1f))
        addView(label(if (click == null) value else "$value  ›", 13f, true))
        if (click != null) setOnClickListener { click() }
    })
}

/** Loops res/raw/about_idle; while held, plays res/raw/about_hold instead. */
private fun SettingsActivity.videoCard(): View {
    var player: MediaPlayer? = null
    var surface: Surface? = null
    var held = false
    val video = TextureView(this)
    fun play() {
        player?.release(); player = null
        val clip = if (held) "settings/about_fireworks.mp4" else "settings/about_live.mp4"
        val target = surface ?: return
        player = MediaPlayer().apply {
            assets.openFd(clip).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            prepare()
            setSurface(target); isLooping = true; setVolume(0f, 0f)
            // Center-crop the video into the card.
            val scale = maxOf(video.width / videoWidth.toFloat(), video.height / videoHeight.toFloat())
            video.setTransform(android.graphics.Matrix().apply {
                setScale(videoWidth * scale / video.width, videoHeight * scale / video.height,
                    video.width / 2f, video.height / 2f)
            })
            start()
        }
    }
    video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { surface = Surface(t); play() }
        override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) {}
        override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
        override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
            player?.release(); player = null; surface?.release(); surface = null
            return true
        }
    }
    return FrameLayout(this).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF2A1A5E.toInt(), 0xFF8A3A8C.toInt(), 0xFFE8703A.toInt()))
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(24).toFloat())
        }
        clipToOutline = true
        addView(video, FrameLayout.LayoutParams(-1, -1))
        addView(TextView(context).apply {
            text = "Android ${Build.VERSION.RELEASE}"; textSize = 36f; typeface = roboto(600)
            setTextColor(-1); gravity = Gravity.CENTER
        }, FrameLayout.LayoutParams(-1, -1))
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent.requestDisallowInterceptTouchEvent(true); held = true; play()
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(200).setInterpolator(curve).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    held = false; play()
                    v.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(curve).start()
                }
            }
            true
        }
    }
}

fun SettingsActivity.aboutScreen() = sub("About device") {
    addView(videoCard(), LinearLayout.LayoutParams(-1, dp(290)))
    val disk = StatFs(Environment.getDataDirectory().path)
    val gb = 1_000_000_000.0
    val used = (disk.totalBytes - disk.availableBytes) / gb
    val top = box(this)
    line(top, "Device name", Settings.Global.getString(contentResolver, "device_name") ?: Build.MODEL) {
        external(Settings.ACTION_DEVICE_INFO_SETTINGS)
    }
    line(top, "Storage", "%.0f GB / %.0f GB".format(used, disk.totalBytes / gb)) {
        external(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
    }
    top.addView(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100; progress = (used * 100 / (disk.totalBytes / gb)).toInt(); setPadding(dp(16), 0, dp(16), 0)
    })
    val info = box(this)
    val memory = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
    line(info, "${Build.MANUFACTURER} ${Build.MODEL}")
    if (Build.VERSION.SDK_INT >= 31) line(info, "Processor", Build.SOC_MODEL)
    line(info, "RAM", "%.1f GB".format(memory.totalMem / gb))
    val m = resources.displayMetrics
    line(info, "Resolution", "${m.widthPixels} × ${m.heightPixels}")
    line(info, "Android version", Build.VERSION.RELEASE)
    line(info, "Build number", Build.DISPLAY)
}

fun SettingsActivity.systemUpdateScreen() = sub("System settings") {
    fun go(card: LinearLayout, title: String, action: String) = line(card, title) { external(action) }
    go(box(this), "Updates", "android.settings.SYSTEM_UPDATE_SETTINGS")
    val input = box(this)
    go(input, "Language & region", Settings.ACTION_LOCALE_SETTINGS)
    go(input, "Keyboard & input", Settings.ACTION_INPUT_METHOD_SETTINGS)
    go(input, "Date & time", Settings.ACTION_DATE_SETTINGS)
    val data = box(this)
    go(data, "Backup & reset", Settings.ACTION_PRIVACY_SETTINGS)
    go(data, "Usage access", Settings.ACTION_USAGE_ACCESS_SETTINGS)
    go(box(this), "All system settings", Settings.ACTION_SETTINGS)
}

fun SettingsActivity.soundScreen() = sub("Sound & vibration") {
    val audio = getSystemService(AudioManager::class.java)
    val modes = box(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
    val tabs = listOf("Ring" to AudioManager.RINGER_MODE_NORMAL, "Vibrate" to AudioManager.RINGER_MODE_VIBRATE,
        "Silent" to AudioManager.RINGER_MODE_SILENT).map { (name, mode) ->
        label(name, 13f).apply { gravity = Gravity.CENTER } to mode
    }
    fun mark() = tabs.forEach { (v, mode) ->
        v.background = if (audio.ringerMode == mode) round(0x40888888, 18) else null
    }
    tabs.forEach { (v, mode) ->
        modes.addView(v, LinearLayout.LayoutParams(0, dp(36), 1f))
        v.setOnClickListener {
            // Silent needs Do Not Disturb access, so fall back to the system page.
            try { audio.ringerMode = mode; mark() } catch (e: SecurityException) { external(Settings.ACTION_SOUND_SETTINGS) }
        }
    }
    mark()
    val volumes = box(this)
    listOf("Media" to AudioManager.STREAM_MUSIC, "Ringtone" to AudioManager.STREAM_RING,
        "Notifications" to AudioManager.STREAM_NOTIFICATION, "Alarm" to AudioManager.STREAM_ALARM).forEach { (name, stream) ->
        volumes.addView(label(name).apply { setPadding(dp(16), dp(10), dp(16), 0) })
        volumes.addView(SeekBar(context).apply {
            max = audio.getStreamMaxVolume(stream); progress = audio.getStreamVolume(stream)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    if (user) runCatching { audio.setStreamVolume(stream, p, 0) }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        })
    }
    val more = box(this)
    line(more, "Ringtone") { external(Settings.ACTION_SOUND_SETTINGS) }
    line(more, "Do Not Disturb") { external("android.settings.ZEN_MODE_SETTINGS") }
    line(more, "More sound settings") { external(Settings.ACTION_SOUND_SETTINGS) }
}

fun SettingsActivity.appsScreen() = sub("Apps") {
    val top = box(this)
    line(top, "Default apps") { external(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }
    line(top, "App management") { external(Settings.ACTION_APPLICATION_SETTINGS) }
    line(top, "Special app access") { external("android.settings.MANAGE_SPECIAL_APP_ACCESSES") }
    val apps = packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .distinctBy { it.activityInfo.packageName }
        .map { it to it.loadLabel(packageManager).toString() }.sortedBy { it.second.lowercase() }
    val search = EditText(context).apply { hint = "Search ${apps.size} apps"; textSize = 14f; isSingleLine = true
        setTextColor(ink()); setHintTextColor(0xFF8A8A8E.toInt()) }
    addView(search)
    val rows = apps.map { (info, name) ->
        val pkg = info.activityInfo.packageName
        val card = box(this)
        card.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(6), dp(14), dp(6))
            addView(ImageView(context).apply { setImageDrawable(info.loadIcon(packageManager)) },
                LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0)
                addView(label(name, 14f)); addView(label(pkg, 11f, true))
            })
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
            }
        })
        name to card
    }
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) = rows.forEach { (name, card) ->
            card.visibility = if (name.contains(s.toString(), true)) View.VISIBLE else View.GONE
        }
    })
}
