package io.github.meldgrove.launcher

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.widget.ImageView
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A quiet, single-color version of an app icon. Apps with a symbol for themed
 * icons get that symbol, all others their icon in dots of ink, like a picture in an old newspaper.
 */
class AppIcon private constructor(private val bitmap: Bitmap, private val isSymbol: Boolean) {

    fun showIn(view: ImageView) {
        view.setImageBitmap(bitmap)
        view.imageTintList = if (isSymbol) view.context.getColorStateList(R.color.text) else null
        view.colorFilter = if (isSymbol) null else inkOnPaper(view.context)
    }

    companion object {
        /** Turns black and white into the two greys of the page, light or dark. */
        private fun inkOnPaper(context: Context): ColorMatrixColorFilter {
            val text = Color.red(context.getColor(R.color.text))
            val surface = Color.red(context.getColor(R.color.surface))
            val dark = minOf(text, surface).toFloat()
            val scale = (maxOf(text, surface) - dark) / 255f
            return ColorMatrixColorFilter(
                floatArrayOf(
                    scale, 0f, 0f, 0f, dark,
                    0f, scale, 0f, 0f, dark,
                    0f, 0f, scale, 0f, dark,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        }

        /** Rows of dots across an icon. */
        private const val DOTS = 26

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
            bitmap.halftone()
            return AppIcon(bitmap, isSymbol = false)
        }

        /** Black where the picture is darker than a diagonal pattern of dots, white elsewhere. */
        private fun Bitmap.halftone() {
            val pixels = IntArray(width * height)
            getPixels(pixels, 0, width, 0, 0, width, height)
            val wave = (2 * PI * DOTS / width / sqrt(2.0)).toFloat()
            for (i in pixels.indices) {
                val pixel = pixels[i]
                val x = i % width
                val y = i / width
                val light = (0.213f * Color.red(pixel) + 0.715f * Color.green(pixel) + 0.072f * Color.blue(pixel)) / 255
                val dots = 0.5f + 0.15f * (cos((x + y) * wave) + cos((x - y) * wave))
                // Four steps of grey at the edge of a dot keep it smooth.
                val shade = (((light - dots) * 4 + 0.5f).coerceIn(0f, 1f) * 255).roundToInt()
                pixels[i] = Color.argb(Color.alpha(pixel), shade, shade, shade)
            }
            setPixels(pixels, 0, width, 0, 0, width, height)
        }

        private fun Drawable.drawWithin(canvas: Canvas, start: Int, end: Int) {
            setBounds(start, start, end, end)
            draw(canvas)
        }
    }
}
