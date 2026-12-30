package io.github.meldgrove.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherSettingsTest {
    private val oldPhone = mapOf(0L to "personal", 10L to "work")
    private val newPhone = mapOf(12L to "personal", 13L to "work")

    private val settings = LauncherSettings(
        favorites = listOf(AppKey("b/.Main", 0), AppKey("a/.Main", 10)),
        hidden = listOf(AppKey("c/.Main", 0)),
        shortcuts = mapOf(Shortcut.CLOCK to AppKey("d/.Main", 0), Shortcut.CALENDAR to AppKey("e/.Main", 10)),
    )

    @Test
    fun `an export reads back the same`() {
        assertEquals(settings, LauncherSettings.fromText(settings.toText(oldPhone), oldPhone))
        assertEquals(LauncherSettings(), LauncherSettings.fromText(LauncherSettings().toText(oldPhone), oldPhone))
    }

    @Test
    fun `a clock that opens nothing stays so, whatever the calendar opens`() {
        val none = LauncherSettings(
            shortcuts = mapOf(Shortcut.CALENDAR to AppKey("e/.Main", 0)), off = setOf(Shortcut.CLOCK),
        )
        assertEquals(none, LauncherSettings.fromText(none.toText(oldPhone), oldPhone))
    }

    @Test
    fun `apps move to the same kind of profile on another phone`() {
        val moved = LauncherSettings.fromText(settings.toText(oldPhone), newPhone)!!
        assertEquals(listOf(AppKey("b/.Main", 12), AppKey("a/.Main", 13)), moved.favorites)
        assertEquals(AppKey("e/.Main", 13), moved.shortcuts[Shortcut.CALENDAR])
    }

    @Test
    fun `apps of a profile that does not exist are left out`() {
        val personal = mapOf(0L to "personal")
        val expected = LauncherSettings(
            listOf(AppKey("b/.Main", 0)), settings.hidden, mapOf(Shortcut.CLOCK to AppKey("d/.Main", 0)),
        )
        assertEquals(expected, LauncherSettings.fromText(settings.toText(oldPhone), personal))
        assertEquals(expected, LauncherSettings.fromText(settings.toText(personal), oldPhone))
    }

    @Test
    fun `other files are refused and damaged lines skipped`() {
        for (other in listOf("", "\n", "favorite personal a/b", "\u0000\u0001")) {
            assertNull(LauncherSettings.fromText(other, oldPhone))
        }
        val text = "Meldgrove Launcher settings\r\nfavorite\r\nfavorite personal\r\nfavorite personal junk\r\n" +
            "favorite nobody a/b\r\nnew personal a/b\r\n\r\nfavorite personal a/b\r\nfavorite personal a/b\r\n"
        assertEquals(LauncherSettings(listOf(AppKey("a/b", 0))), LauncherSettings.fromText(text, oldPhone))
    }
}
