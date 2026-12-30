package com.coloros.lockscreen.ui

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import com.android.launcher3.icons.ColorOSIconShape

/**
 * Loads ALL real installed apps and real Android widgets from the device.
 * Replaces fake/mock apps in the launcher while keeping the styled OEM icon mapping intact.
 */
data class RealAppEntry(
    val packageName: String,
    val className: String,
    val label: String,
    val category: String,
    val installTimeMs: Long,
    val iconBitmap: Bitmap?,
    val styledIconRes: Int? = null
) {
    val key: String get() = "$packageName/$className"
    val componentName: ComponentName get() = ComponentName(packageName, className)
}

data class RealWidgetGroup(
    val packageName: String,
    val appLabel: String,
    val appIcon: Bitmap?,
    val widgets: List<AppWidgetProviderInfo>
)

object RealAppsRepository {
    @Volatile
    private var cachedApps: List<RealAppEntry>? = null

    @Volatile
    private var cachedWidgets: List<RealWidgetGroup>? = null

    fun loadAllApps(context: Context, forceRefresh: Boolean = false): List<RealAppEntry> {
        if (!forceRefresh) cachedApps?.let { return it }
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())
        val sizePx = (56f * appContext.resources.displayMetrics.density).toInt().coerceIn(72, 192)
        val list = resolves
            .filter { it.activityInfo != null && it.activityInfo.packageName != appContext.packageName }
            .mapNotNull { ri ->
                runCatching {
                    val ai = ri.activityInfo
                    val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(ai.packageName)
                    val rawIcon = runCatching { ri.loadIcon(pm) }.getOrNull()
                    val masked = runCatching { ColorOSIconShape.maskToSquircle(appContext, rawIcon, sizePx) }.getOrNull()
                    val bmp = home.oplus.IconPacks.icon(appContext, ai.packageName, sizePx)
                        ?: drawableToBitmap(masked ?: rawIcon, sizePx)
                    val installTime = runCatching {
                        pm.getPackageInfo(ai.packageName, 0).firstInstallTime
                    }.getOrDefault(0L)
                    val cat = mapCategory(ai.applicationInfo)
                    RealAppEntry(
                        packageName = ai.packageName,
                        className = ai.name,
                        label = label,
                        category = cat,
                        installTimeMs = installTime,
                        iconBitmap = bmp,
                    )
                }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
        cachedApps = list
        return list
    }

    fun clearApps() { cachedApps = null }

    fun launchApp(context: Context, app: RealAppEntry) {
        runCatching {
            if (home.oplus.openIfSettingsApp(context, app.packageName)) return
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = app.componentName
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            context.startActivity(intent)
        }
    }

    fun loadRealWidgets(context: Context, forceRefresh: Boolean = false): List<RealWidgetGroup> {
        if (!forceRefresh) cachedWidgets?.let { return it }
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val providers = runCatching {
            AppWidgetManager.getInstance(appContext)?.installedProviders
        }.getOrNull() ?: return emptyList()
        val groups = runCatching {
            providers
                .filter { it != null && it.provider != null && it.provider.packageName != null }
                .groupBy { it.provider.packageName }
                .mapNotNull { (pkg, widgets) ->
                    runCatching {
                        val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                        val appLabel = appInfo?.let { runCatching { pm.getApplicationLabel(it)?.toString() }.getOrNull() }
                            ?.takeIf { it.isNotBlank() } ?: pkg
                        val safeWidgets = widgets.sortedBy { info ->
                            runCatching { info.loadLabel(pm)?.toString().orEmpty() }.getOrDefault("").lowercase()
                        }
                        // Never call Drawable.draw() on a background thread (can native-crash on OEM themes)
                        RealWidgetGroup(
                            packageName = pkg,
                            appLabel = appLabel,
                            appIcon = null,
                            widgets = safeWidgets,
                        )
                    }.getOrNull()
                }
                .sortedBy { it.appLabel.lowercase() }
        }.getOrDefault(emptyList())
        cachedWidgets = groups
        return groups
    }

    /** Safely loads an app icon bitmap on the calling (UI) thread with strict size caps. */
    fun loadWidgetIconSafe(context: Context, packageName: String, sizePx: Int): Bitmap? {
        val safePx = sizePx.coerceIn(32, 128)
        return runCatching {
            val pm = context.packageManager
            val raw = pm.getApplicationIcon(packageName).mutate()
            drawableToBitmap(raw, safePx)
        }.getOrNull()
    }

    private fun mapCategory(info: ApplicationInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return when (info.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> "Social"
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE -> "Media"
                ApplicationInfo.CATEGORY_GAME -> "Games"
                ApplicationInfo.CATEGORY_PRODUCTIVITY,
                ApplicationInfo.CATEGORY_MAPS -> "Tools"
                else -> "Apps"
            }
        }
        return "Apps"
    }

    private fun drawableToBitmap(drawable: Drawable?, sizePx: Int): Bitmap? {
        drawable ?: return null
        return runCatching {
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }
}
