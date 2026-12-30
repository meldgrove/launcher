package io.github.meldgrove.launcher

import kotlin.math.abs

/** Pixels at least this opaque belong to the icon itself, others to its shadow. */
private const val SOLID = 200

/** With less contrast than this, a symbol does not stand out from its background. */
private const val MIN_CONTRAST = 48

/**
 * A symbol for an icon that brings none for themed icons: the more a color
 * differs from the icon's background, the more opaque. Null if that gives no
 * clear symbol, as with photos and drawings.
 *
 * Takes the ARGB colors of a square icon, row by row, and returns the opacity
 * of each pixel, from 0 to 255.
 */
fun symbolOf(pixels: IntArray, size: Int): IntArray? {
    fun isSolid(index: Int) = pixels[index] ushr 24 >= SOLID

    // The first and last pixel of every row and column.
    val outline = ArrayList<Int>(4 * size)
    fun trace(line: IntProgression): Boolean {
        val first = line.firstOrNull(::isSolid) ?: return false
        outline += first
        outline += line.last(::isSolid)
        return true
    }
    val height = (0 until size).count { row -> trace(row * size until (row + 1) * size) }
    val width = (0 until size).count { column -> trace(column until size * size step size) }
    if (outline.isEmpty()) return null

    val red = percentile(50, outline) { pixels[it].channel(16) }
    val green = percentile(50, outline) { pixels[it].channel(8) }
    val blue = percentile(50, outline) { pixels[it].channel(0) }
    val distances = IntArray(pixels.size) {
        val pixel = pixels[it]
        maxOf(abs(pixel.channel(16) - red), abs(pixel.channel(8) - green), abs(pixel.channel(0) - blue))
    }
    // Whatever varies along the outline, such as a gradient, is background too.
    val solid = pixels.indices.filter(::isSolid)
    val low = percentile(90, outline) { distances[it] }
    val high = percentile(98, solid) { distances[it] }

    // Even a circle fills 79 percent of its box. Anything sparser is a logo
    // without a background: in one color it is the symbol, else a drawing.
    val hasBackground = solid.size * 4 >= width * height * 3
    return when {
        hasBackground && high - low >= MIN_CONTRAST -> IntArray(pixels.size) {
            if (isSolid(it)) ((distances[it] - low) * 255 / (high - low)).coerceIn(0, 255) else 0
        }.takeIf { it.sum() < solid.size * 255 * 3 / 4 } // Else only a border was taken for the background.
        !hasBackground && high < MIN_CONTRAST -> IntArray(pixels.size) { pixels[it] ushr 24 }
        else -> null
    }
}

private fun Int.channel(shift: Int) = this shr shift and 0xFF

private inline fun percentile(percent: Int, indices: List<Int>, value: (Int) -> Int): Int {
    val values = IntArray(indices.size) { value(indices[it]) }
    values.sort()
    return values[values.lastIndex * percent / 100]
}
