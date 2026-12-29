package com.android.launcher

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.android.launcher.pageindicators.OplusPageIndicator
import com.android.launcher.settings.LauncherSettingsActivity
import com.android.launcher.togglebar.ToggleBarRootView
import com.android.launcher.views.PressFeedbackButton
import com.android.launcher3.OplusBubbleTextView
import com.android.launcher3.OplusHotseat
import com.android.launcher3.OplusWorkspace
import com.android.launcher3.PhoneDeviceProfile
import com.android.launcher3.allapps.OplusLauncherAllAppsContainerView
import com.android.launcher3.anim.ColorOSInterpolators
import com.android.launcher3.anim.ColorOSSpringForce
import com.android.launcher3.effects.WorkspaceTransitionEffect
import com.android.launcher3.folder.FlexibleFolderIcon
import com.android.launcher3.folder.FolderTransitionController
import com.android.launcher3.model.AppCategory
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.popup.OplusPopupContainer
import com.android.launcher3.util.ViewSpringAnimationHelper
import com.android.launcher3.widget.picker.OplusWidgetPickerSheet
import com.oplus.quickstep.views.OplusClearAllPanelView
import android.widget.Toast

/**
 * Main ColorOS 17 Launcher activity translated to Kotlin.
 * Mirrors the exact view hierarchy of `res/layout/launcher.xml`:
 * - `OplusWorkspace`
 * - `OplusPageIndicator`
 * - `OplusHotseat`
 * - `OplusLauncherAllAppsContainerView` (`apps_view`)
 * - Toggle edit toolbar (`toggle_state_toolbar`)
 * - `OplusClearAllPanelView` (`oplus_clear_all_panel`)
 *
 * Glass/blur layers are replaced with normal translucent shapes while keeping exact
 * ColorOS 17 spring physics, curves, and placements.
 */
class Launcher : AppCompatActivity() {

    private val density get() = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()

    private lateinit var rootContainer: FrameLayout
    private lateinit var workspace: OplusWorkspace
    private lateinit var pageIndicator: OplusPageIndicator
    private lateinit var hotseat: OplusHotseat
    private lateinit var allAppsView: OplusLauncherAllAppsContainerView
    private lateinit var editToolbar: LinearLayout
    private lateinit var toggleBarRootView: ToggleBarRootView
    private lateinit var dropTargetBar: OplusDropTargetBar
    private lateinit var clearAllPanel: OplusClearAllPanelView

    private var installedApps: List<LauncherAppItem> = emptyList()
    private var isEditMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupEdgeToEdgeWallpaper()
        buildLauncherHierarchy()
        loadInstalledApps()
    }

    override fun onResume() {
        super.onResume()
        applyGridPrefs()
    }

    private fun setupEdgeToEdgeWallpaper() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
    }

    private fun buildLauncherHierarchy() {
        rootContainer = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
        }

        // 1. OplusWorkspace
        workspace = OplusWorkspace(this).apply {
            onAppClick = { launchApp(it) }
            onAppLongClick = { app, view -> showAppPopup(app, view) }
            onFolderClick = { openFolderOverlay(it) }
            onSwipeUpDrawer = { allAppsView.showDrawer() }
            onSwipeDownNotify = { expandNotificationShade() }
            onLongPressEmpty = { toggleEditMode(true) }
        }
        rootContainer.addView(
            workspace,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                topMargin = (36f * density).toInt()
                bottomMargin = (132f * density).toInt()
            }
        )

        // 2. OplusPageIndicator
        pageIndicator = OplusPageIndicator(this).apply {
            setPadding(
                (12f * density).toInt(),
                (6f * density).toInt(),
                (12f * density).toInt(),
                (6f * density).toInt()
            )
            setOnClickListener { allAppsView.showDrawer() }
        }
        workspace.pageIndicator = pageIndicator
        rootContainer.addView(
            pageIndicator,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = (104f * density).toInt()
            }
        )

        // 3. OplusHotseat (Dock)
        hotseat = OplusHotseat(this).apply {
            onAppClick = { launchApp(it) }
            onAppLongClick = { app, view -> showAppPopup(app, view) }
        }
        rootContainer.addView(
            hotseat,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                leftMargin = (16f * density).toInt()
                rightMargin = (16f * density).toInt()
                bottomMargin = (24f * density).toInt()
            }
        )

        // 4. Toggle Edit Toolbar (mirrors `toggle_state_toolbar` at marginTop 36dp in launcher.xml)
        editToolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            visibility = View.GONE
            setPadding(
                (16f * density).toInt(),
                (8f * density).toInt(),
                (16f * density).toInt(),
                (8f * density).toInt()
            )
            val settingsBtn = PressFeedbackButton(context).apply {
                text = "Settings"
                setTextColor(Color.WHITE)
                textSize = 14f
                drawableRadius = 20f * density
                drawableColor = Color.parseColor("#4DFFFFFF")
                val ph = (16f * density).toInt()
                val pv = (8f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener {
                    startActivity(Intent(this@Launcher, LauncherSettingsActivity::class.java))
                }
            }
            val doneBtn = PressFeedbackButton(context).apply {
                text = "Done"
                setTextColor(Color.WHITE)
                textSize = 14f
                drawableRadius = 20f * density
                drawableColor = Color.parseColor("#660A84FF")
                val ph = (18f * density).toInt()
                val pv = (8f * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener { toggleEditMode(false) }
            }
            addView(
                settingsBtn,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = (10f * density).toInt() }
            )
            addView(doneBtn)
        }
        rootContainer.addView(
            editToolbar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                topMargin = (36f * density).toInt()
            }
        )

        // 4b. DropTargetBar (matches `drop_target_bar` in launcher.xml)
        dropTargetBar = OplusDropTargetBar(this)
        rootContainer.addView(
            dropTargetBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            )
        )

        // 4c. ToggleBarRootView (matches `toggle_bar_root_layout` in launcher.xml)
        toggleBarRootView = ToggleBarRootView(this).apply {
            visibility = View.GONE
            onWidgetsClick = {
                OplusWidgetPickerSheet(this@Launcher) { info ->
                    Toast.makeText(
                        this@Launcher,
                        "Selected widget: ${info.loadLabel(packageManager)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }.show()
            }
            onWallpaperClick = {
                runCatching {
                    startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                }
            }
            onLayoutSelected = { cols, rows ->
                getSharedPreferences("coloros_launcher_prefs", MODE_PRIVATE)
                    .edit()
                    .putInt("grid_cols", cols)
                    .putInt("grid_rows", rows)
                    .apply()
                workspace.columns = cols
                workspace.rows = rows
                loadInstalledApps()
            }
            onEffectSelected = { effect ->
                getSharedPreferences("coloros_launcher_prefs", MODE_PRIVATE)
                    .edit()
                    .putString("page_effect", effect.id)
                    .apply()
                workspace.transitionEffect = effect
                Toast.makeText(this@Launcher, "Effect: ${effect.title}", Toast.LENGTH_SHORT).show()
            }
            onSettingsClick = {
                startActivity(Intent(this@Launcher, LauncherSettingsActivity::class.java))
            }
        }
        rootContainer.addView(
            toggleBarRootView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                leftMargin = (16f * density).toInt()
                rightMargin = (16f * density).toInt()
                bottomMargin = (24f * density).toInt()
            }
        )

        // 5. OplusClearAllPanelView (hidden until recents/overview)
        clearAllPanel = OplusClearAllPanelView(this).apply {
            visibility = View.GONE
        }
        rootContainer.addView(
            clearAllPanel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                bottomMargin = (48f * density).toInt()
            }
        )

        // 6. OplusLauncherAllAppsContainerView (`apps_view`)
        allAppsView = OplusLauncherAllAppsContainerView(this).apply {
            visibility = View.GONE
            onAppClick = {
                hideDrawer()
                launchApp(it)
            }
            onAppLongClick = { app, view -> showAppPopup(app, view) }
        }
        rootContainer.addView(
            allAppsView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Long-press empty space on root opens ColorOS edit mode toolbar
        rootContainer.setOnLongClickListener {
            toggleEditMode(!isEditMode)
            true
        }

        setContentView(rootContainer)
    }

    private fun loadInstalledApps() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        installedApps = resolveInfos
            .filter { it.activityInfo.packageName != packageName }
            .map { ri ->
                val ai = ri.activityInfo
                LauncherAppItem(
                    packageName = ai.packageName,
                    className = ai.name,
                    label = ri.loadLabel(pm).toString(),
                    icon = ri.loadIcon(pm),
                    category = mapCategory(ai.applicationInfo)
                )
            }
            .sortedBy { it.label.lowercase() }

        val dockApps = installedApps.take(OplusHotseat.MAX_DOCK_ICONS)
        val remaining = installedApps.drop(OplusHotseat.MAX_DOCK_ICONS)

        // Group first few media/tools into a ColorOS folder preview
        val toolsFolder = remaining.filter { it.category == AppCategory.TOOLS }.take(6)
        val folders = if (toolsFolder.size >= 2) {
            listOf("Tools" to toolsFolder)
        } else {
            emptyList()
        }
        val workspaceApps = remaining.filterNot { it in toolsFolder }

        hotseat.bindItems(dockApps)
        workspace.bindPages(workspaceApps, folders)
        allAppsView.setApps(installedApps)
    }

    private fun mapCategory(info: ApplicationInfo): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return when (info.category) {
                ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
                ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE -> AppCategory.MEDIA
                ApplicationInfo.CATEGORY_PRODUCTIVITY,
                ApplicationInfo.CATEGORY_MAPS -> AppCategory.TOOLS
                else -> AppCategory.ALL
            }
        }
        return AppCategory.ALL
    }

    private fun applyGridPrefs() {
        val prefs = getSharedPreferences("coloros_launcher_prefs", MODE_PRIVATE)
        val cols = prefs.getInt("grid_cols", PhoneDeviceProfile.NUM_COLUMNS)
        val rows = prefs.getInt("grid_rows", PhoneDeviceProfile.NUM_ROWS)
        val effect = WorkspaceTransitionEffect.fromId(prefs.getString("page_effect", "default"))
        workspace.transitionEffect = effect
        if (workspace.columns != cols || workspace.rows != rows) {
            workspace.columns = cols
            workspace.rows = rows
            loadInstalledApps()
        }
    }

    private fun toggleEditMode(enable: Boolean) {
        isEditMode = enable
        editToolbar.visibility = if (enable) View.VISIBLE else View.GONE
        if (enable) {
            toggleBarRootView.showAnimated()
            hotseat.visibility = View.INVISIBLE
            pageIndicator.visibility = View.INVISIBLE
        } else {
            toggleBarRootView.hideAnimated()
            hotseat.visibility = View.VISIBLE
            pageIndicator.visibility = View.VISIBLE
        }
        val targetScale = if (enable) 0.86f else 1.0f
        springHelper.animateScale(
            workspace,
            targetScale,
            ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.35f)
        )
        // Exact ColorOS FolderTransitionController 633ms zoom pulse when entering edit mode
        if (enable) {
            FolderTransitionController.createToggleBarZoomAnimator(workspace, workspace.height / 2f).start()
        }
    }

    private fun launchApp(item: LauncherAppItem) {
        runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = item.componentName
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            startActivity(intent)
        }
    }

    private fun showAppPopup(item: LauncherAppItem, anchor: View) {
        OplusPopupContainer(
            context = this,
            item = item,
            onOpenSettings = {
                startActivity(Intent(this@Launcher, LauncherSettingsActivity::class.java))
            }
        ).show(anchor)
    }

    private fun openFolderOverlay(folder: FlexibleFolderIcon) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (20f * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 28f * density
                setColor(Color.parseColor("#E620242A"))
            }
        }
        val title = TextView(this).apply {
            text = folder.folderTitle
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (16f * density).toInt())
        }
        val grid = GridLayout(this).apply {
            columnCount = 3
        }
        val dialog = AlertDialog.Builder(this)
            .setView(container)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        folder.items.forEach { app ->
            val icon = OplusBubbleTextView(this).apply {
                bind(app)
                setOnClickListener {
                    dialog.dismiss()
                    launchApp(app)
                }
            }
            grid.addView(icon, GridLayout.LayoutParams().apply {
                width = (88f * density).toInt()
                height = (96f * density).toInt()
            })
        }
        container.addView(title)
        container.addView(grid)
        dialog.show()

        // Animate popup open using ColorOS exact spring curve
        container.scaleX = 0.85f
        container.scaleY = 0.85f
        container.alpha = 0f
        container.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(260L)
            .setInterpolator(ColorOSInterpolators.EXAGGERATED_EASE)
            .start()
        val _unused = ColorOSSpringForce.Presets.folderExpand()
    }

    private fun expandNotificationShade() {
        runCatching {
            val sbService = getSystemService("statusbar") ?: return
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            statusBarManager.getMethod("expandNotificationsPanel").invoke(sbService)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            allAppsView.visibility == View.VISIBLE -> allAppsView.hideDrawer()
            isEditMode -> toggleEditMode(false)
            workspace.currentPage != 0 -> workspace.snapToPage(0)
            else -> {
                // Home launcher stays on home screen
            }
        }
    }
}
