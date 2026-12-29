package com.android.launcher3.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.PathParser
import com.coloros.lockscreen.R

/**
 * Applies the exact ColorOS 17 `ux_icon_mask_hyperelliptical` SVG path
 * extracted verbatim from `resources/res/values/strings.xml` (150x150 viewport).
 */
object ColorOSIconShape {
    private var cachedRawPath: Path? = null

    private fun getRawMaskPath(context: Context): Path {
        cachedRawPath?.let { return it }
        val pathData = context.getString(R.string.ux_icon_mask_hyperelliptical)
        return PathParser.createPathFromPathData(pathData).also { cachedRawPath = it }
    }

    fun getScaledMaskPath(context: Context, sizePx: Int): Path {
        val out = Path(getRawMaskPath(context))
        val scale = sizePx.toFloat() / 150.0f
        val matrix = Matrix().apply { setScale(scale, scale) }
        out.transform(matrix)
        return out
    }

    fun maskToSquircle(context: Context, source: Drawable?, sizePx: Int): Drawable? {
        source ?: return null
        val size = sizePx.coerceAtLeast(1)
        return runCatching {
            val iconBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val iconCanvas = Canvas(iconBitmap)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source is AdaptiveIconDrawable) {
                val inset = -(size * 0.25f).toInt()
                source.background?.let { bg ->
                    bg.setBounds(inset, inset, size - inset, size - inset)
                    bg.draw(iconCanvas)
                }
                source.foreground?.let { fg ->
                    fg.setBounds(inset, inset, size - inset, size - inset)
                    fg.draw(iconCanvas)
                }
            } else {
                source.setBounds(0, 0, size, size)
                source.draw(iconCanvas)
            }

            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val outCanvas = Canvas(output)
            val maskPath = getScaledMaskPath(context, size)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            outCanvas.drawPath(maskPath, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            outCanvas.drawBitmap(iconBitmap, 0f, 0f, paint)
            paint.xfermode = null
            iconBitmap.recycle()

            BitmapDrawable(context.resources, output)
        }.getOrDefault(source)
    }
}
