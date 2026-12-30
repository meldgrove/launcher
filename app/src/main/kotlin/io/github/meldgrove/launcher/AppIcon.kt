package io.github.meldgrove.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import kotlin.math.roundToInt

/**
 * A quiet, single-color version of an app icon. Apps with a symbol for themed
 * icons get that symbol in dark grey (white in dark mode), all others their icon in grey.
 */
class AppIcon private constructor(private val bitmap: Bitmap, private val isSymbol: Boolean) {

    fun showIn(view: ImageView) {
        view.setImageBitmap(bitmap)
        view.imageTintList = if (isSymbol) view.context.getColorStateList(R.color.accent) else null
    }

    companion object {
        private val grey = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }

        fun load(context: Context, activity: LauncherActivityInfo): AppIcon? = try {
            val size = context.resources.getDimensionPixelSize(R.dimen.icon_large)
            activity.getIcon(0)?.let { render(it.mutate(), size) }
        } catch (e: RuntimeException) {
            Log.w("Launcher", "No icon for ${activity.componentName}", e)
            null
        } catch (e: OutOfMemoryError) {
            Log.w("Launcher", "Icon too large: ${activity.componentName}", e)
            null
        }

        private fun render(icon: Drawable, size: Int): AppIcon {
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            // Layers of adaptive icons reach a quarter beyond the visible part.
            val bleed = (size * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            val symbol = (icon as? AdaptiveIconDrawable)?.monochrome
            if (symbol != null) {
                symbol.setTint(Color.WHITE)
                symbol.drawWithin(canvas, -bleed, size + bleed)
                return AppIcon(bitmap, isSymbol = true)
            }
            canvas.saveLayer(null, grey)
            if (icon is AdaptiveIconDrawable) {
                icon.background?.drawWithin(canvas, -bleed, size + bleed)
                icon.foreground?.drawWithin(canvas, -bleed, size + bleed)
            } else {
                val inset = size / 8
                icon.drawWithin(canvas, inset, size - inset)
            }
            canvas.restore()
            return AppIcon(bitmap, isSymbol = false)
        }

        private fun Drawable.drawWithin(canvas: Canvas, start: Int, end: Int) {
            setBounds(start, start, end, end)
            draw(canvas)
        }
    }
}
