package io.github.meldgrove.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import kotlin.math.roundToInt

/**
 * A quiet, single-color version of an app icon: its symbol in dark grey (white
 * in dark mode). Apps without a symbol for themed icons get one made from their
 * icon. Where that is not possible, the icon is shown in grey, dimmed in dark mode.
 */
class AppIcon private constructor(private val bitmap: Bitmap, private val isSymbol: Boolean) {

    fun showIn(view: ImageView) {
        view.setImageBitmap(bitmap)
        view.imageTintMode = if (isSymbol) PorterDuff.Mode.SRC_IN else PorterDuff.Mode.MULTIPLY
        view.imageTintList = view.context.getColorStateList(if (isSymbol) R.color.accent else R.color.icon_dim)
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
            if (icon is AdaptiveIconDrawable) {
                icon.background?.drawWithin(canvas, -bleed, size + bleed)
                icon.foreground?.drawWithin(canvas, -bleed, size + bleed)
            } else {
                val inset = size / 8
                icon.drawWithin(canvas, inset, size - inset)
            }
            val pixels = IntArray(size * size)
            bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
            val made = symbolOf(pixels, size)
            if (made != null) {
                val white = IntArray(made.size) { Color.argb(made[it], 255, 255, 255) }
                return AppIcon(Bitmap.createBitmap(white, size, size, Bitmap.Config.ARGB_8888), isSymbol = true)
            }
            val greyed = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            Canvas(greyed).drawBitmap(bitmap, 0f, 0f, grey)
            return AppIcon(greyed, isSymbol = false)
        }

        private fun Drawable.drawWithin(canvas: Canvas, start: Int, end: Int) {
            setBounds(start, start, end, end)
            draw(canvas)
        }
    }
}
