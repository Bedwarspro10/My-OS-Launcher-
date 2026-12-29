package com.android.launcher.views

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet

/**
 * Direct Kotlin translation of `com.android.launcher.views.PressFeedbackNoBlurButton`.
 * Uses solid non-blur ColorOS 17 background colors with identical press spring physics.
 */
class PressFeedbackNoBlurButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : PressFeedbackButton(context, attrs, defStyleAttr) {

    init {
        val solidBg = Color.parseColor("#E6FFFFFF")
        drawableColor = solidBg
        disableColor = solidBg
    }
}
