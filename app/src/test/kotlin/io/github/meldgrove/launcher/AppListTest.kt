package io.github.meldgrove.launcher

import java.text.Collator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppListTest {
    private val collator = Collator.getInstance(Locale.GERMAN)

    private fun app(label: String) = AppEntry(AppKey("test.${label.hashCode()}/.Main", 0), label)

    private fun List<String>.sorted() = sortedByLabel(map(::app), collator)

    private fun labels(apps: List<AppEntry>) = apps.map { it.label }

    @Test
    fun `letters ignore case, accents and leading symbols`() {
        assertEquals("U", letterOf("Über"))
        assertEquals("A", letterOf("  (alpha)"))
        assertEquals("Д", letterOf("дом"))
        assertEquals("S", letterOf("ßtest"))
    }

    @Test
    fun `names without a leading letter share one section`() {
        for (label in listOf("2048", "", "   ", "🎵", "!!!")) assertEquals(label, "#", letterOf(label))
    }

    @Test
    fun `sections are sorted, symbols first`() {
        val sections = sectionsOf(listOf("Zebra", "apple", "Äpfel", "1Password", "Aal", "Molly").sorted(), collator)
        assertEquals(listOf("#", "A", "M", "Z"), sections.map { it.letter })
        assertEquals(listOf("Aal", "Äpfel", "apple"), labels(sections[1].apps))
    }

    @Test
    fun `search ranks name start, word start, then anywhere`() {
        val apps = listOf("Roadmap", "Organic Maps", "Maps", "Camera").sorted()
        assertEquals(listOf("Maps", "Organic Maps", "Roadmap"), labels(search(apps, " MAP ")))
    }

    @Test
    fun `search ignores accents and finds nothing for an empty query`() {
        val apps = listOf(app("Übersetzer"))
        assertEquals(1, search(apps, "uber").size)
        assertEquals(1, search(apps, "über").size)
        assertEquals(0, search(apps, "  ").size)
        assertEquals(0, search(apps, "xyz").size)
    }

    @Test
    fun `saved keys survive a round trip`() {
        val keys = listOf(AppKey("a.b/.Main", 0), AppKey("a.b/.Main", 10))
        assertEquals(keys, AppKey.decodeList(AppKey.encodeList(keys)))
    }

    @Test
    fun `a new order leaves missing apps in their place`() {
        val (a, b, c, missing) = listOf("a", "b", "c", "x").map { AppKey("$it/.Main", 0) }
        assertEquals(listOf(c, missing, a, b), reordered(listOf(a, missing, b, c), listOf(c, a, b)))
    }

    @Test
    fun `damaged saved data is skipped`() {
        for (bad in listOf("", "x", "|a/b", "x|a/b", "0|", "0|a", "0|/b", "0|a/", "\u0000")) assertNull(bad, AppKey.decode(bad))
        assertEquals(listOf(AppKey("a/b", 1)), AppKey.decodeList("junk\n1|a/b\n1|a/b\n\n2|"))
        assertEquals(emptyList<AppKey>(), AppKey.decodeList(null))
    }

    @Test
    fun `search finds the launcher's own entries from the start of a word`() {
        assertTrue(startsNameOrWord("Launcher settings", "laun"))
        assertTrue(startsNameOrWord("Launcher settings", " Settings"))
        assertTrue(startsNameOrWord("Launcher settings", "launcher s"))
        assertFalse(startsNameOrWord("Launcher settings", "ting"))
        assertFalse(startsNameOrWord("Launcher settings", " "))
    }
}
