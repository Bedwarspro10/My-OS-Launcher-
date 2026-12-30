package com.android.launcher

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.android.launcher.pageindicators.OplusPageIndicator
import com.android.launcher.pagepreview.PagePreviewListContainer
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
import com.android.launcher3.glass.OemLauncherGlassSurfaceView
import com.android.launcher3.folder.FolderTransitionController
import com.android.launcher3.model.AppCategory
import com.android.launcher3.model.LauncherAppItem
import com.android.launcher3.popup.OplusPopupContainer
import com.android.launcher3.util.ViewSpringAnimationHelper
import com.android.launcher3.widget.picker.OplusWidgetPickerSheet
import com.oplus.quickstep.views.OplusClearAllPanelView

/**
 * Main ColorOS 17 smartphone Launcher activity translated to Kotlin.
 * Mirrors `res/layout/launcher.xml` hierarchy and exact decompiled metrics:
 * - `OplusWorkspace` (4x6 phone profile, squircle-masked icons, 6 exact EffectAgent transitions)
 * - `OplusPageIndicator` (pill capsule in edit mode)
 * - `OplusHotseat` (dock with gesture bottom margin `26dp` + inset)
 * - `ToggleStateToolbar` (left: `Group`/`Cancel`, center: `N selected`, right: `Done`)
 * - `PagePreviewListContainer` (wireframe thumbnails with blue selected dots)
 * - `ToggleBarRootView` (exact 4 items from `togglebar_bar_main.xml` + `Create folder` / `Remove`)
 * - `OplusLauncherAllAppsContainerView` (`All`/`Categories`, divider, A-Z `#`, search + color filter)
 */
class Launcher : AppCompatActivity() {

    private val density get() = resources.displayMetrics.density
    private val springHelper = ViewSpringAnimationHelper()

    private lateinit var rootContainer: FrameLayout
    private lateinit var workspace: OplusWorkspace
    private lateinit var pageIndicator: OplusPageIndicator
    private lateinit var hotseat: OplusHotseat
    private lateinit var allAppsView: OplusLauncherAllAppsContainerView
    private lateinit var editToolbar: FrameLayout
    private lateinit var editLeftBtn: PressFeedbackButton
    private lateinit var editCountLabel: TextView
    private lateinit var editDoneBtn: PressFeedbackButton
    private lateinit var pagePreviewStrip: PagePreviewListContainer
    private lateinit var toggleBarRootView: ToggleBarRootView
    private lateinit var dropTargetBar: OplusDropTargetBar
    private lateinit var clearAllPanel: OplusClearAllPanelView

    private var installedApps: List<LauncherAppItem> = emptyList()
    private var isEditMode = false
    private var statusBarTopPx = 0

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
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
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
            onSelectionChanged = { count -> updateEditSelectionUI(count) }
        }
        rootContainer.addView(
            workspace,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                topMargin = (PhoneDeviceProfile.WORKSPACE_PADDING_TOP_DP * density).toInt()
                bottomMargin = (140f * density).toInt()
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
            setOnClickListener {
                if (!isEditMode) allAppsView.showDrawer()
            }
        }
        workspace.pageIndicator = pageIndicator
        rootContainer.addView(
            pageIndicator,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = (114f * density).toInt()
            }
        )

        // 3. OplusHotseat (Dock — `oplusLayoutHotseatMarginBottomGestureDp = 26dp`)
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
                bottomMargin = (PhoneDeviceProfile.HOTSEAT_MARGIN_BOTTOM_GESTURE_DP * density).toInt()
            }
        )

        // 4. ToggleStateToolbar (Exact ColorOS 17 edit-mode top bar: Group/Cancel | N selected | Done)
        editToolbar = FrameLayout(this).apply {
            visibility = View.GONE
            setPadding(
                (16f * density).toInt(),
                0,
                (16f * density).toInt(),
                0
            )
        }
        editLeftBtn = PressFeedbackButton(this).apply {
            text = "Group"
            setTextColor(Color.WHITE)
            textSize = 14f
            drawableRadius = 20f * density
            drawableColor = Color.parseColor("#593A433C")
            val ph = (18f * density).toInt()
            val pv = (8f * density).toInt()
            setPadding(ph, pv, ph, pv)
            setOnClickListener {
                if (workspace.selectedKeys.isNotEmpty()) {
                    workspace.clearSelection()
                } else {
                    Toast.makeText(this@Launcher, "Tap icons to select and group", Toast.LENGTH_SHORT).show()
                }
            }
        }
        editCountLabel = TextView(this).apply {
            text = ""
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        editDoneBtn = PressFeedbackButton(this).apply {
            text = "Done"
            setTextColor(Color.WHITE)
            textSize = 14f
            drawableRadius = 20f * density
            drawableColor = Color.parseColor("#59499A7E")
            val ph = (20f * density).toInt()
            val pv = (8f * density).toInt()
            setPadding(ph, pv, ph, pv)
            setOnClickListener { toggleEditMode(false) }
        }
        editToolbar.addView(
            editLeftBtn,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL)
        )
        editToolbar.addView(
            editCountLabel,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        editToolbar.addView(
            editDoneBtn,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL)
        )
        rootContainer.addView(
            editToolbar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (48f * density).toInt(),
                Gravity.TOP
            ).apply {
                topMargin = (40f * density).toInt()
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

        // 4c. PagePreviewListContainer (wireframe thumbnails shown when selecting icons in edit mode)
        pagePreviewStrip = PagePreviewListContainer(this).apply {
            visibility = View.GONE
            onPageSelected = { idx -> workspace.snapToPage(idx) }
        }
        rootContainer.addView(
            pagePreviewStrip,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                bottomMargin = (118f * density).toInt()
            }
        )

        // 4d. ToggleBarRootView (exact 4 items from `togglebar_bar_main.xml` + `Create folder`/`Remove`)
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
                runCatching { startActivity(Intent(Intent.ACTION_SET_WALLPAPER)) }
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
            onCreateFolderClick = {
                val count = workspace.selectedKeys.size
                Toast.makeText(this@Launcher, "Grouped $count apps into folder", Toast.LENGTH_SHORT).show()
                workspace.clearSelection()
            }
            onRemoveSelectedClick = {
                val count = workspace.selectedKeys.size
                Toast.makeText(this@Launcher, "Removed $count apps from Home", Toast.LENGTH_SHORT).show()
                workspace.clearSelection()
            }
        }
        rootContainer.addView(
            toggleBarRootView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                bottomMargin = (20f * density).toInt()
            }
        )

        // 5. OplusClearAllPanelView (hidden until recents/overview)
        clearAllPanel = OplusClearAllPanelView(this).apply { visibility = View.GONE }
        rootContainer.addView(
            clearAllPanel,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply { bottomMargin = (48f * density).toInt() }
        )

        // 6. OplusLauncherAllAppsContainerView (`apps_view`)
        allAppsView = OplusLauncherAllAppsContainerView(this).apply {
            visibility = View.GONE
            onAppClick = {
                hideDrawer()
                launchApp(it)
            }
            onAppLongClick = { app, view -> showAppPopup(app, view) }
            onOpenSettings = {
                startActivity(Intent(this@Launcher, LauncherSettingsActivity::class.java))
            }
        }
        rootContainer.addView(
            allAppsView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Apply proper status bar inset to Edit Mode toolbar so it never overlaps the clock/battery
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
            val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            statusBarTopPx = top
            val lp = editToolbar.layoutParams as FrameLayout.LayoutParams
            lp.topMargin = top + (8f * density).toInt()
            editToolbar.layoutParams = lp
            insets
        }

        // Long-press empty space on root opens ColorOS edit mode
        rootContainer.setOnLongClickListener {
            toggleEditMode(!isEditMode)
            true
        }

        setContentView(rootContainer)
    }

    private fun updateEditSelectionUI(count: Int) {
        if (!isEditMode) return
        if (count > 0) {
            editLeftBtn.crossFadeTextChange("Cancel")
            editCountLabel.text = "$count selected"
            editCountLabel.visibility = View.VISIBLE
            toggleBarRootView.setSelectionMode(true)
            pageIndicator.visibility = View.INVISIBLE
            pagePreviewStrip.bindPages(workspace.totalPages, workspace.currentPage, count)
            pagePreviewStrip.visibility = View.VISIBLE
        } else {
            editLeftBtn.crossFadeTextChange("Group")
            editCountLabel.visibility = View.GONE
            toggleBarRootView.setSelectionMode(false)
            pagePreviewStrip.visibility = View.GONE
            pageIndicator.visibility = View.VISIBLE
        }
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
                    icon = home.oplus.IconPacks.drawable(this, ai.packageName) ?: ri.loadIcon(pm),
                    category = mapCategory(ai.applicationInfo)
                )
            }
            .sortedBy { it.label.lowercase() }

        val dockApps = installedApps.take(PhoneDeviceProfile.NUM_HOTSEAT_ICONS)
        val remaining = installedApps.drop(PhoneDeviceProfile.NUM_HOTSEAT_ICONS)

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
        workspace.isEditMode = enable
        editToolbar.visibility = if (enable) View.VISIBLE else View.GONE
        pageIndicator.showPillBackground = enable
        if (enable) {
            toggleBarRootView.showAnimated()
            hotseat.visibility = View.INVISIBLE
            updateEditSelectionUI(0)
            FolderTransitionController.createToggleBarZoomAnimator(workspace, workspace.height / 2f).start()
        } else {
            toggleBarRootView.hideAnimated()
            pagePreviewStrip.visibility = View.GONE
            hotseat.visibility = View.VISIBLE
            pageIndicator.visibility = View.VISIBLE
        }
        val targetScale = if (enable) 0.84f else 1.0f
        springHelper.animateScale(
            workspace,
            targetScale,
            ViewSpringAnimationHelper.SpringType(bounce = 0.0f, response = 0.35f)
        )
    }

    private fun launchApp(item: LauncherAppItem) {
        runCatching {
            if (home.oplus.openIfSettingsApp(this, item.componentName.packageName)) return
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
            },
            onRemoveFromHome = {
                Toast.makeText(this@Launcher, "Removed ${item.label}", Toast.LENGTH_SHORT).show()
            }
        ).show(anchor)
    }

    private fun openFolderOverlay(folder: FlexibleFolderIcon) {
        // This launcher stores ordinary folders as 1x1 workspace items, so the expanded
        // surface keeps the OEM SMALL_FOLDER scene (effect type 2). The content radius comes
        // from launcher_folder_content_background.xml (30dp). The Oplus service is replaced
        // by the app-side wallpaper glass surface on this non-Oplus device.
        val folderGlass = OemLauncherGlassSurfaceView(
            this,
            profile = OemLauncherGlassSurfaceView.Profile.FOLDER_SMALL
        ).apply {
            setCornerRadiusDp(30f)
            // Snapshot the workspace before the dialog is attached, then apply the folder scene.
            refreshBackdropFrom(rootContainer)
        }
        val container = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            addView(
                folderGlass,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (20f * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val title = TextView(this).apply {
            text = folder.folderTitle
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (16f * density).toInt())
        }
        val grid = GridLayout(this).apply { columnCount = 3 }
        container.minimumWidth = (300f * density).toInt()
        val dialog = AlertDialog.Builder(this).setView(container).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setLayout(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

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
        content.addView(title)
        content.addView(grid)
        container.addView(
            content,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        dialog.show()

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
            isEditMode && workspace.selectedKeys.isNotEmpty() -> workspace.clearSelection()
            isEditMode -> toggleEditMode(false)
            workspace.currentPage != 0 -> workspace.snapToPage(0)
            else -> Unit
        }
    }
}
