package home.oplus

import com.coloros.lockscreen.R

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*

private class Item(val title: String, val icon: Int, val action: String, val value: String? = null)

/** Stock Roboto, loaded from file so that a themed system font does not replace it. */
internal fun roboto(weight: Int): Typeface {
    val base = runCatching { Typeface.createFromFile("/system/fonts/Roboto-Regular.ttf") }
        .getOrDefault(Typeface.SANS_SERIF)
    return if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weight, false) else base
}

/** The main Settings page: large title, pinned search, account card and grouped rows. */
fun SettingsActivity.systemScreen(): View {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val pageColor = (if (night) 0xFF000000 else 0xFFF0F1F3).toInt()
    val cardColor = (if (night) 0xFF1B1B1D else 0xFFFFFFFF).toInt()
    val ink = if (night) -1 else 0xFF111111.toInt()
    val grey = 0xFF8A8A8E.toInt()
    val line = (if (night) 0xFF2C2C2E else 0xFFE8E8EA).toInt()
    val medium = roboto(600)

    fun label(s: String, size: Float, color: Int = ink, face: Typeface = medium) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); typeface = face; includeFontPadding = false
    }
    fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = round(cardColor, 20); clipToOutline = true
    }
    fun press(v: View, action: String) {
        v.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), ColorDrawable(line))
            addState(intArrayOf(), ColorDrawable(0))
            setExitFadeDuration(250)
        }
        v.setOnClickListener { if (!action.contains('.')) open(action) else external(action) }
    }

    fun global(key: String) = Settings.Global.getInt(contentResolver, key, 0) != 0
    @Suppress("DEPRECATION")
    val wifi = if (!global(Settings.Global.WIFI_ON)) "Off" else runCatching {
        (applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as WifiManager)
            .connectionInfo.ssid.trim('"').takeUnless { it.startsWith("<") }
    }.getOrNull() ?: "On"

    val carrier = getSystemService(android.telephony.TelephonyManager::class.java).networkOperatorName
    val groups = listOf(
        listOf(Item("Airplane mode", R.drawable.st_plane, Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            Item("Wi-Fi", R.drawable.st_wifi, Settings.ACTION_WIFI_SETTINGS, wifi),
            Item("Bluetooth", R.drawable.st_bt, Settings.ACTION_BLUETOOTH_SETTINGS, if (global("bluetooth_on")) "On" else "Off"),
            Item("Mobile network", R.drawable.st_mobile, Settings.ACTION_NETWORK_OPERATOR_SETTINGS, carrier),
            Item("Device Connect", R.drawable.st_connect, Settings.ACTION_CAST_SETTINGS)),
        listOf(Item("Home screen, Lock screen & style", R.drawable.st_home, "style"),
            Item("Control center", R.drawable.st_bell, Settings.ACTION_SETTINGS),
            Item("Display & brightness", R.drawable.st_sun, Settings.ACTION_DISPLAY_SETTINGS),
            Item("Sound & vibration", R.drawable.st_sound, "sound"),
            Item("Notifications & Quick Settings", R.drawable.st_bell, "android.settings.ALL_APPS_NOTIFICATION_SETTINGS")),
        listOf(Item("Password & fingerprint", R.drawable.st_key, Settings.ACTION_SECURITY_SETTINGS),
            Item("Privacy and security", R.drawable.st_shield, Settings.ACTION_PRIVACY_SETTINGS),
            Item("Safety & emergency", 0, "android.settings.EMERGENCY_SETTINGS"),
            Item("Digital Wellbeing & Family Care", R.drawable.st_well, "android.settings.DIGITAL_WELLBEING_SETTINGS")),
        listOf(Item("Apps", R.drawable.st_apps, "apps"),
            Item("Battery", R.drawable.st_battery, "android.intent.action.POWER_USAGE_SUMMARY"),
            Item("Shortcut button", R.drawable.st_key, Settings.ACTION_SETTINGS),
            Item("Accessibility & care", R.drawable.st_access, Settings.ACTION_ACCESSIBILITY_SETTINGS)),
        listOf(Item("NEXT AI", R.drawable.st_ai, Settings.ACTION_VOICE_INPUT_SETTINGS),
            Item("Gaming", R.drawable.st_apps, Settings.ACTION_SETTINGS),
            Item("Cloud", R.drawable.st_connect, Settings.ACTION_SYNC_SETTINGS),
            Item("Wallet & payment", R.drawable.st_mobile, Settings.ACTION_NFC_PAYMENT_SETTINGS)),
        listOf(Item("System & update", R.drawable.st_update, "update"),
            Item("About device", R.drawable.st_phone, "about"),
            Item("Accounts & backup", R.drawable.st_account, Settings.ACTION_SYNC_SETTINGS),
            Item("Help & feedback", R.drawable.st_help, Settings.ACTION_SETTINGS)))

    fun icon(id: Int): View = when (id) {
        0 -> label("SOS", 8f, -1).apply { gravity = Gravity.CENTER; background = round(0xFFE0333C.toInt(), 8) }
        -1 -> label("G", 19f, 0xFF1DB13A.toInt(), roboto(800)).apply { gravity = Gravity.CENTER }
        else -> ImageView(this).apply {
            val key = resources.getResourceEntryName(id).removePrefix("st_")
            val file = mapOf("plane" to "airplane", "wifi" to "wifi", "bt" to "bluetooth", "mobile" to "mobile", "connect" to "connect", "home" to "style", "sun" to "display", "sound" to "sound", "bell" to "notif", "shield" to "privacy", "well" to "wellbeing", "apps" to "apps", "battery" to "battery", "key" to "shortcut", "access" to "access", "ai" to "ai", "update" to "system", "phone" to "about", "account" to "accounts", "help" to "help")[key]
            val bitmap = runCatching {
                assets.open("settings/cos_$file.png").use { android.graphics.BitmapFactory.decodeStream(it) }
            }.getOrNull()
            if (bitmap != null) setImageBitmap(bitmap) else setImageResource(id)
        }
    }

    fun row(item: Item) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(52)
        setPadding(dp(16), 0, dp(14), 0)
        addView(icon(item.icon), LinearLayout.LayoutParams(dp(22), if (item.icon == 0) dp(16) else dp(22)))
        addView(label(item.title, 15f), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(17) })
        if (item.action == Settings.ACTION_AIRPLANE_MODE_SETTINGS) {
            // Apps cannot change this setting, so the switch mirrors it and a tap opens the system page.
            addView(Switch(context).apply {
                isChecked = global(Settings.Global.AIRPLANE_MODE_ON); isClickable = false
            })
        } else {
            if (item.value != null) addView(label(item.value, 13f, grey))
            addView(label("›", 22f, grey, roboto(300)).apply { setPadding(dp(8), 0, 0, dp(3)) })
        }
        press(this, item.action)
    }

    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(40))
    }
    column.addView(label("Settings", 32f, face = roboto(700)).apply { setPadding(dp(8), dp(72), 0, 0) },
        LinearLayout.LayoutParams(-1, dp(112)))
    val title = column.getChildAt(0)
    column.addView(View(this), LinearLayout.LayoutParams(-1, dp(56))) // room for the search bar

    val account = card().apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(16), dp(10))
        addView(ImageView(context).apply { setImageResource(R.drawable.st_account) },
            LinearLayout.LayoutParams(dp(44), dp(44)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(label("Account", 16f))
            addView(label("Accounts, sync and backup", 11f, grey).apply {
                setPadding(0, dp(4), 0, 0)
            })
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) })
        setOnClickListener { external(Settings.ACTION_SYNC_SETTINGS) }
    }
    column.addView(account)

    val cards = groups.map { items ->
        val c = card()
        val rows = items.mapIndexed { i, item ->
            val divider = View(this).apply { setBackgroundColor(line) }
            if (i > 0) c.addView(divider, LinearLayout.LayoutParams(-1, 1).apply {
                marginStart = dp(55); marginEnd = dp(16)
            })
            val view = row(item)
            c.addView(view)
            Triple(item.title, view, divider)
        }
        column.addView(c, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        c to rows
    }

    val search = EditText(this).apply {
        hint = "Search"; textSize = 14f; typeface = medium; isSingleLine = true
        setTextColor(ink); setHintTextColor(grey)
        background = round(if (night) 0xF21B1B1D.toInt() else 0xF2FAFAFB.toInt(), 20)
        setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_search, 0, 0, 0)
        compoundDrawablePadding = dp(6); setPadding(dp(10), 0, dp(16), 0)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim()
                account.visibility = if (q.isEmpty()) View.VISIBLE else View.GONE
                cards.forEach { (c, rows) ->
                    var shown = 0
                    rows.forEach { (name, view, divider) ->
                        val hit = name.contains(q, true)
                        view.visibility = if (hit) View.VISIBLE else View.GONE
                        divider.visibility = if (hit && shown > 0) View.VISIBLE else View.GONE
                        if (hit) shown++
                    }
                    c.visibility = if (shown > 0) View.VISIBLE else View.GONE
                }
            }
        })
    }

    // Fade behind the pinned search bar.
    val scrim = View(this).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(pageColor, pageColor and 0x00FFFFFF or (0xD0 shl 24), pageColor and 0x00FFFFFF))
        alpha = 0f
    }
    val scroll = ScrollView(this).apply { addView(column); isFocusableInTouchMode = true }
    val start = dp(112)
    val pin = dp(8)
    scroll.setOnScrollChangeListener { _, _, y, _, _ ->
        search.translationY = maxOf(pin, start - y).toFloat()
        title.alpha = (1f - y / dp(56).toFloat()).coerceIn(0f, 1f)
        scrim.alpha = ((y - start + pin) / dp(24).toFloat()).coerceIn(0f, 1f)
    }
    search.translationY = start.toFloat()

    window.statusBarColor = pageColor
    window.navigationBarColor = pageColor
    @Suppress("DEPRECATION")
    window.decorView.systemUiVisibility = if (night) 0 else
        View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

    return FrameLayout(this).apply {
        setBackgroundColor(pageColor); isClickable = true
        addView(scroll, FrameLayout.LayoutParams(-1, -1))
        addView(scrim, FrameLayout.LayoutParams(-1, dp(68)))
        addView(search, FrameLayout.LayoutParams(-1, dp(40)).apply { marginStart = dp(16); marginEnd = dp(16) })
        scroll.requestFocus()
    }
}
