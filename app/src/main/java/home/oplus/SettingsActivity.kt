package home.oplus

import com.coloros.lockscreen.R

import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import port.settings.portScreen
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.*
import android.widget.*

/** Single activity holding a stack of settings screens. Every control only stores its own state. */
class SettingsActivity : ComponentActivity() {
    val store by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    fun flag(key: String, def: Boolean = false) = store.getBoolean(key, def)
    fun pick(key: String, def: Int = 0) = store.getInt(key, def)
    fun save(key: String, v: Boolean) = store.edit().putBoolean(key, v).apply()
    fun save(key: String, v: Int) = store.edit().putInt(key, v).apply()
    fun str(id: Int) = getString(id)

    private lateinit var host: FrameLayout
    private val stack = ArrayList<String>()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // A dispatcher callback so that Compose BackHandlers on the ported screens take priority.
        onBackPressedDispatcher.addCallback(this) { back() }
        host = FrameLayout(this).apply { fitsSystemWindows = true }
        setContentView(host)
        stack.addAll(state?.getStringArrayList("stack") ?: arrayListOf(intent.getStringExtra("start") ?: "main"))
        host.addView(screen(stack.last()))
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out); out.putStringArrayList("stack", stack)
    }

    fun open(route: String) {
        val old = host.getChildAt(host.childCount - 1)
        val next = screen(route)
        stack.add(route)
        host.addView(next)
        roundWhileMoving(next); shade(old, true)
        next.translationX = host.width.toFloat()
        next.animate().translationX(0f).setDuration(350).setInterpolator(curve).start()
        old.animate().translationX(-host.width * 0.3f).setDuration(350).setInterpolator(curve)
            .withEndAction { host.removeView(old) }.start()
    }

    private fun back() {
        if (stack.size == 1) {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.coui_close_slide_enter, R.anim.coui_close_slide_exit)
            return
        }
        val old = host.getChildAt(host.childCount - 1)
        stack.removeAt(stack.lastIndex)
        // Rebuilt so that summaries show the latest values.
        val previous = screen(stack.last())
        host.addView(previous, 0)
        roundWhileMoving(old); shade(previous, false)
        previous.translationX = -host.width * 0.3f
        previous.animate().translationX(0f).setDuration(350).setInterpolator(curve).start()
        old.animate().translationX(host.width.toFloat()).setDuration(350).setInterpolator(curve)
            .withEndAction { host.removeView(old) }.start()
    }

    private fun roundWhileMoving(v: View) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, o: android.graphics.Outline) =
                o.setRoundRect(0, 0, view.width, view.height, dp(32).toFloat())
        }
        v.clipToOutline = true
        v.postDelayed({ v.clipToOutline = false }, 360)
    }

    private fun shade(v: View, out: Boolean) {
        android.animation.ValueAnimator.ofFloat(if (out) 0f else 1f, if (out) 1f else 0f).apply {
            duration = 350
            addUpdateListener {
                val f = it.animatedValue as Float
                v.alpha = 1f - 0.5f * f
                if (android.os.Build.VERSION.SDK_INT >= 31) v.setRenderEffect(if (f < 0.01f) null else
                    android.graphics.RenderEffect.createBlurEffect(24f * f, 24f * f, android.graphics.Shader.TileMode.CLAMP))
            }
            start()
        }
    }

    /** Toolbar plus scrolling column of cards. */
    fun page(title: String, fill: LinearLayout.() -> Unit): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(col(R.color.page)); isClickable = true
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(16), dp(8))
        }
        val glassBack = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xD9FFFFFF.toInt())
                setStroke(dp(1), 0x40FFFFFF)
            }
            elevation = dp(4).toFloat()
            val arrow = ImageView(this@SettingsActivity).apply {
                setImageResource(R.drawable.oem_back_arrow)
                setColorFilter(col(R.color.label))
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(9), dp(9), dp(9), dp(9))
            }
            addView(arrow, FrameLayout.LayoutParams(-1, -1))
            setOnClickListener {
                animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(140).setInterpolator(curve).start()
                    back()
                }.start()
            }
        }
        bar.addView(glassBack, LinearLayout.LayoutParams(dp(40), dp(40)).apply {
            marginEnd = dp(12)
        })
        bar.addView(text(title, 20f).apply {
            paint.isFakeBoldText = true
            if (stack.size <= 1 && title == str(R.string.launcher_setting))
                setOnLongClickListener { open("extras"); true }
        })
        root.addView(bar)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(40))
        }
        column.fill()
        root.addView(ScrollView(this).apply { addView(column) }, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    fun LinearLayout.card(title: Int? = null, fill: Card.() -> Unit): Card {
        if (title != null) addView(text(str(title), 14f, R.color.label2).apply { setPadding(dp(16), dp(12), 0, dp(6)) })
        val card = Card(context).apply(fill)
        addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        return card
    }

    fun Card.jump(title: Int, summary: String? = null, value: String? = null, click: () -> Unit) {
        val end = text((if (value == null) "" else "$value  ") + "›", 16f, R.color.label3)
        add(row(str(title), summary, end, click))
    }

    fun Card.jump(title: Int, route: String, summary: String? = null) = jump(title, summary) { open(route) }

    fun Card.switch(title: Int, key: String, summary: Int? = null, def: Boolean = false,
                    changed: (Boolean) -> Unit = {}) {
        val toggle = Toggle(context).apply { set(flag(key, def), false) }
        add(row(str(title), summary?.let { str(it) }, toggle) {
            toggle.set(!toggle.on, true); save(key, toggle.on); changed(toggle.on)
        })
    }

    fun Card.menu(title: Int, key: String, items: List<String>, def: Int = 0, changed: (Int) -> Unit = {}) =
        add(menuRow(str(title), items, pick(key, def).coerceIn(0, items.lastIndex)) { save(key, it); changed(it) })

    fun external(action: String) {
        try { startActivity(Intent(action)) }
        catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, R.string.activity_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    fun recommended(column: LinearLayout) = with(column) {
        card(R.string.bottom_recommended_header_title) {
            jump(R.string.wallpapers_and_style) { external(Intent.ACTION_SET_WALLPAPER) }
            jump(R.string.launcher_lock_setting_search) { external(Settings.ACTION_SECURITY_SETTINGS) }
        }
    }

    private fun screen(route: String): View = when (route) {
        "mode" -> modeScreen()
        "indicator" -> indicatorScreen()
        "bottomSearch" -> searchScreen(R.string.launcher_bottom_dock_search)
        "dockSearch" -> searchScreen(R.string.dock_search_title)
        "taskbarSearch" -> searchScreen(R.string.taskbar_search_title)
        "dockExpand" -> dockExpandScreen()
        "taskbar" -> taskbarScreen()
        "fallen" -> fallenScreen()
        "speed" -> speedScreen()
        "layout" -> layoutScreen()
        "transitions" -> transitionScreen()
        "recent" -> recentScreen()
        "blur" -> blurScreen()
        "extras" -> extrasScreen()
        "preferences" -> preferencesScreen()
        "developer" -> developerScreen()
        "animations" -> animationsScreen()
        "system" -> portScreen(route)
        "about" -> aboutScreen()
        "update" -> systemUpdateScreen()
        "sound" -> soundScreen()
        "apps" -> appsScreen()
        "style" -> portScreen(route)
        "wallpapers" -> portScreen(route)
        "icons" -> iconsScreen()
        "flux" -> fluxScreen()
        else -> if (route.startsWith("port:")) portScreen(route) else mainScreen()
    }
}
