package io.github.meldgrove.launcher

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconSymbolTest {
    private val size = 40
    private val clear = 0
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFE00000.toInt()
    private val green = 0xFF007A00.toInt()

    private fun icon(color: (x: Int, y: Int) -> Int) = IntArray(size * size) { color(it % size, it / size) }

    private fun inLogo(x: Int, y: Int) = x in 15..24 && y in 10..29

    /** The logo is opaque, everything else see-through. */
    private fun assertLogo(symbol: IntArray?) =
        assertEquals(icon { x, y -> if (inLogo(x, y)) 255 else 0 }.toList(), symbol?.toList())

    @Test
    fun `the background goes, light or dark`() {
        assertLogo(symbolOf(icon { x, y -> if (inLogo(x, y)) black else white }, size))
        assertLogo(symbolOf(icon { x, y -> if (inLogo(x, y)) white else black }, size))
    }

    @Test
    fun `colors of the same brightness are told apart`() {
        assertLogo(symbolOf(icon { x, y -> if (inLogo(x, y)) red else green }, size))
    }

    @Test
    fun `a gradient counts as background`() {
        assertLogo(symbolOf(icon { x, y -> if (inLogo(x, y)) white else 0xFF000000.toInt() or y }, size))
    }

    @Test
    fun `a round icon loses its background and shadow`() {
        assertLogo(
            symbolOf(
                icon { x, y ->
                    val radius = hypot(x - 19.5, y - 19.5)
                    if (inLogo(x, y)) black else if (radius < 17) white else if (radius < 19) 0x50000000 else clear
                },
                size,
            ),
        )
    }

    @Test
    fun `a logo in one color without a background is the symbol`() {
        fun inCross(x: Int, y: Int) = x in 15..24 || y in 15..24
        val symbol = symbolOf(icon { x, y -> if (inCross(x, y)) red else clear }, size)
        assertEquals(icon { x, y -> if (inCross(x, y)) 255 else 0 }.toList(), symbol?.toList())
    }

    @Test
    fun `icons without a clear symbol give none`() {
        assertNull("empty", symbolOf(icon { _, _ -> clear }, size))
        assertNull("one color", symbolOf(icon { _, _ -> red }, size))
        assertNull("picture", symbolOf(icon { x, y -> if ((x / 5 + y / 5) % 2 == 0) black else white }, size))
        assertNull(
            "thin border",
            symbolOf(
                icon { x, y -> if (inLogo(x, y)) red else if (x in 1..38 && y in 1..38) white else black },
                size,
            ),
        )
        assertNull(
            "drawing without a background",
            symbolOf(icon { x, y -> if (x in 15..24) red else if (y in 15..24) white else clear }, size),
        )
    }
}
