package io.github.meldgrove.launcher

import android.content.Context
import android.content.SharedPreferences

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
        )
        set(value) {
            favorites = value.favorites
            hidden = value.hidden
            for (shortcut in Shortcut.entries) write(nameOf(shortcut), listOfNotNull(value.shortcuts[shortcut]))
        }

    /** The app the user has chosen for [shortcut], if any. */
    fun chosen(shortcut: Shortcut): AppKey? = read(nameOf(shortcut)).firstOrNull()

    fun choose(shortcut: Shortcut, key: AppKey) = write(nameOf(shortcut), listOf(key))

    fun addFavorite(key: AppKey) {
        favorites = favorites - key + key
    }

    fun removeFavorite(key: AppKey) {
        favorites = favorites - key
    }

    fun reorderFavorites(shown: List<AppKey>) {
        favorites = reordered(favorites, shown)
    }

    fun hide(key: AppKey) {
        removeFavorite(key)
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
        prefs.edit().putString(name, AppKey.encodeList(keys)).apply()
    }

    private fun nameOf(shortcut: Shortcut) = shortcut.name.lowercase()

    private companion object {
        const val FAVORITES = "favorites"
        const val HIDDEN = "hidden"
    }
}
