package io.github.meldgrove.launcher

import android.content.Context
import android.content.SharedPreferences

/** Gestures that nothing on the screen would show otherwise. */
enum class Tip { SEARCH, SETTINGS }

/** The settings, saved on the phone only. Unreadable data counts as empty. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var favorites: List<AppKey>
        get() = read(FAVORITES)
        private set(value) = write(FAVORITES, value)

    var hidden: List<AppKey>
        get() = read(HIDDEN)
        private set(value) = write(HIDDEN, value)

    /** All settings together, to export and import them. */
    var settings: LauncherSettings
        get() = LauncherSettings(
            favorites,
            hidden,
            Shortcut.entries.mapNotNull { shortcut -> chosen(shortcut)?.let { shortcut to it } }.toMap(),
            Shortcut.entries.filterTo(HashSet(), ::isOff),
        )
        set(value) {
            favorites = value.favorites
            hidden = value.hidden
            for (shortcut in Shortcut.entries) {
                if (shortcut in value.off) turnOff(shortcut) else choose(shortcut, value.shortcuts[shortcut])
            }
        }

    /** What was saved before the last import. Any later change drops it. */
    var beforeImport: LauncherSettings? = null
        private set

    fun import(new: LauncherSettings) {
        val before = settings
        settings = new
        beforeImport = before
    }

    fun undoImport() {
        beforeImport?.let { settings = it }
        beforeImport = null
    }

    /** Whether the user has done what [tip] explains, so it need not be shown any more. */
    fun knows(tip: Tip): Boolean = runCatching { prefs.getBoolean(nameOf(tip), false) }.getOrDefault(false)

    fun learned(tip: Tip) {
        if (!knows(tip)) prefs.edit().putBoolean(nameOf(tip), true).apply()
    }

    /** The app the user has chosen for [shortcut], if any. */
    fun chosen(shortcut: Shortcut): AppKey? = read(nameOf(shortcut)).firstOrNull()

    /** Null goes back to the only fitting app, or to asking. */
    fun choose(shortcut: Shortcut, key: AppKey?) {
        write(nameOf(shortcut), listOfNotNull(key))
        setOff(shortcut, false)
    }

    /** Whether the user wants [shortcut] to open nothing. */
    fun isOff(shortcut: Shortcut): Boolean =
        runCatching { prefs.getBoolean(offNameOf(shortcut), false) }.getOrDefault(false)

    fun turnOff(shortcut: Shortcut) {
        write(nameOf(shortcut), emptyList())
        setOff(shortcut, true)
    }

    private fun setOff(shortcut: Shortcut, off: Boolean) {
        if (off == isOff(shortcut)) return
        beforeImport = null
        prefs.edit().putBoolean(offNameOf(shortcut), off).apply()
    }

    fun addFavorite(key: AppKey) {
        favorites = favorites - key + key
    }

    fun removeFavorite(key: AppKey) {
        favorites = favorites - key
    }

    fun reorderFavorites(shown: List<AppKey>) {
        favorites = reordered(favorites, shown)
    }

    /** A hidden favorite keeps its place for when it is shown again. */
    fun hide(key: AppKey) {
        hidden = hidden - key + key
    }

    fun unhide(key: AppKey) {
        hidden = hidden - key
    }

    /** Called when an app is uninstalled. */
    fun forget(packageName: String, userSerial: Long) {
        for (name in listOf(FAVORITES, HIDDEN) + Shortcut.entries.map(::nameOf)) {
            write(name, read(name).filterNot { it.userSerial == userSerial && it.packageName == packageName })
        }
    }

    private fun read(name: String): List<AppKey> =
        AppKey.decodeList(runCatching { prefs.getString(name, null) }.getOrNull())

    private fun write(name: String, keys: List<AppKey>) {
        if (keys == read(name)) return
        beforeImport = null
        prefs.edit().putString(name, AppKey.encodeList(keys)).apply()
    }

    private fun nameOf(shortcut: Shortcut) = shortcut.name.lowercase()

    private fun offNameOf(shortcut: Shortcut) = "no_" + nameOf(shortcut)

    private fun nameOf(tip: Tip) = "knows_" + tip.name.lowercase()

    private companion object {
        const val FAVORITES = "favorites"
        const val HIDDEN = "hidden"
    }
}
