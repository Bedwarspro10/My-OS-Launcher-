package com.coloros.lockscreen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.coloros.lockscreen.ui.ColorOSLockScreen

class MainActivity : ComponentActivity() {
    companion object {
        /** "lock", "home" or "aod": open that editor. */
        const val EXTRA_EDITOR = "editor"
    }

    private var editorRequest by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_EDITOR)?.let { editorRequest = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) editorRequest = intent.getStringExtra(EXTRA_EDITOR)

        // Full edge-to-edge transparent status bar & navigation bar
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        // Ask for the panel's fastest mode at the current resolution (e.g. 120 Hz).
        @Suppress("DEPRECATION")
        val display = windowManager.defaultDisplay
        val current = display.mode
        display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate }
            ?.let { best -> window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId } }

        setContent {
            ColorOSLockScreen(editorRequest) { editorRequest = null }
        }
    }
}
