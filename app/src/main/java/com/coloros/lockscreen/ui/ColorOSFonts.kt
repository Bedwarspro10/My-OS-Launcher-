package com.coloros.lockscreen.ui

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

private const val UI_FONT = "fonts/OplusSans2.14_No.ttf"

/** For small UI text: no extra top/bottom font padding. */
val ColorOSTextStyle = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))

/**
 * UI font: OplusSans only.
 * The OPPOSans4.0 / OPPOSerif digit subsets are clock fonts (HGHT defaults to 1000, hhea descent is
 * -3543/1000 em). As the primary UI font they stretched digits and inflated the line height of ALL text,
 * including letters that came from the fallback font.
 */
@Composable
fun rememberColorOSFont(weight: Int): FontFamily {
    val assets = LocalContext.current.assets
    return remember(weight) {
        FontFamily(
            Typeface.Builder(assets, UI_FONT)
                .setFontVariationSettings("'wght' $weight")
                .setWeight(weight)
                .build() ?: Typeface.DEFAULT
        )
    }
}
