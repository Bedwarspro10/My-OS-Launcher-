package com.android.launcher3.model

import android.content.ComponentName
import android.graphics.drawable.Drawable

/**
 * Standard Android launcher item model used across Workspace, Hotseat, Folder, and All Apps.
 */
data class LauncherAppItem(
    val packageName: String,
    val className: String,
    val label: String,
    val icon: Drawable?,
    val category: AppCategory = AppCategory.ALL
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, className)

    val uniqueKey: String
        get() = "$packageName/$className"
}

enum class AppCategory(val title: String) {
    ALL("All"),
    COMMUNICATION("Communication"),
    SOCIAL("Social"),
    MEDIA("Media"),
    GAMES("Games"),
    TOOLS("Tools")
}
