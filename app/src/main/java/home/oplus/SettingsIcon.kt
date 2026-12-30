package home.oplus

import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Opens our Settings page in place of the phone's when its app icon is tapped. */
fun openIfSettingsApp(context: Context, packageName: String): Boolean {
    val system = context.packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)
        ?.activityInfo?.packageName ?: "com.android.settings"
    if (packageName != system) return false
    context.startActivity(Intent(context, SettingsActivity::class.java)
        .putExtra("start", "system")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return true
}
