package com.android.launcher3.notification

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Standard Android `NotificationListenerService` for notification dots/badges.
 * Replaces privileged Oplus `BadgeProvider` / `com.oplus.permission.notifictionmanager.BADGE_READ`.
 */
class NotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn?.packageName?.let { pkg ->
            activePackages.add(pkg)
            onChanged?.invoke(activePackages.toSet())
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn?.packageName?.let { pkg ->
            val stillActive = activeNotifications?.any { it.packageName == pkg } == true
            if (!stillActive) {
                activePackages.remove(pkg)
                onChanged?.invoke(activePackages.toSet())
            }
        }
    }

    companion object {
        val activePackages: MutableSet<String> = mutableSetOf()
        var onChanged: ((Set<String>) -> Unit)? = null
    }
}
