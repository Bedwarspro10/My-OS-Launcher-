package com.android.quickstep

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.oplus.quickstep.views.OplusClearAllPanelView

/**
 * Non-privileged Kotlin shell for `com.android.quickstep.RecentsActivity`.
 * Note: Actual task snapshot retrieval and `REMOVE_TASKS` require system signature
 * permissions (`START_TASKS_FROM_RECENTS`, `MANAGE_ACTIVITY_TASKS`).
 */
class RecentsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#CC0E1014"))
        }
        root.addView(TextView(this).apply {
            text = "Recent tasks require system privileges (START_TASKS_FROM_RECENTS / MANAGE_ACTIVITY_TASKS)."
            setTextColor(Color.parseColor("#CCFFFFFF"))
            textSize = 14f
            gravity = Gravity.CENTER
            val p = (32f * density).toInt()
            setPadding(p, p, p, p)
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))
        root.addView(OplusClearAllPanelView(this).apply {
            onClearAllClick = { finish() }
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            bottomMargin = (48f * density).toInt()
        })
        setContentView(root)
    }
}
