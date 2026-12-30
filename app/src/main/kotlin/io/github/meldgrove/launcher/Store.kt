package io.github.meldgrove.launcher

import android.content.Context
import android.content.SharedPreferences

/** Favorites and hidden apps, saved on the phone only. Unreadable data counts as empty. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var favorites: List<AppKey>
        get() = read(FAVORITES)
        private set(value) = write(FAVORITES, value)

    var hidden: List<AppKey>
        get() = read(HIDDEN)
        private set(value) = write(HIDDEN, value)

    fun addFavorite(key: AppKey) {
        favorites = favorites - key + key
    }

    fun removeFavorite(key: AppKey) {
        favorites = favorites - key
    }

    /** Swaps two favorites. Apps that are missing right now keep their place. */
    fun swapFavorites(a: AppKey, b: AppKey) {
        favorites = favorites.map {
            when (it) {
                a -> b
                b -> a
                else -> it
            }
        }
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
        val gone = { key: AppKey ->
            key.userSerial == userSerial && key.component.substringBefore('/') == packageName
        }
        favorites = favorites.filterNot(gone)
        hidden = hidden.filterNot(gone)
    }

    private fun read(name: String): List<AppKey> =
        AppKey.decodeList(runCatching { prefs.getString(name, null) }.getOrNull())

    private fun write(name: String, keys: List<AppKey>) {
        prefs.edit().putString(name, AppKey.encodeList(keys)).apply()
    }

    private companion object {
        const val FAVORITES = "favorites"
        const val HIDDEN = "hidden"
    }
}
