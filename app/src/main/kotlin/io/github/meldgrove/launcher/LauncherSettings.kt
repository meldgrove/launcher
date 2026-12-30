package io.github.meldgrove.launcher

/** What a tap on the time or the date opens. */
enum class Shortcut { CLOCK, CALENDAR }

/** Everything the app saves, as one value to export and import. */
data class LauncherSettings(
    val favorites: List<AppKey> = emptyList(),
    val hidden: List<AppKey> = emptyList(),
    val shortcuts: Map<Shortcut, AppKey> = emptyMap(),
    /** Those that open nothing. */
    val off: Set<Shortcut> = emptySet(),
) {
    /**
     * One app per line: what it is, its profile, its component. The numbers of
     * profiles differ between phones, so the file holds the names in [profiles]
     * instead. Apps of other profiles are left out.
     */
    fun toText(profiles: Map<Long, String>): String = buildString {
        fun line(kind: String, key: AppKey) {
            val profile = profiles[key.userSerial] ?: return
            append("$kind $profile ${key.component}\n")
        }
        append("$FILE_HEADER\n")
        favorites.forEach { line(FAVORITE, it) }
        hidden.forEach { line(HIDDEN, it) }
        shortcuts.forEach { (shortcut, key) -> line(nameOf(shortcut), key) }
        off.forEach { append("${nameOf(it)} $NONE\n") }
    }

    companion object {
        private const val FILE_HEADER = "Meldgrove Launcher settings"
        private const val FAVORITE = "favorite"
        private const val HIDDEN = "hidden"
        private const val NONE = "none"

        private fun nameOf(shortcut: Shortcut) = shortcut.name.lowercase()

        /** Null if [text] is not an exported file. Lines that make no sense here are skipped. */
        fun fromText(text: String, profiles: Map<Long, String>): LauncherSettings? {
            val lines = text.lines().map(String::trim)
            if (lines.first() != FILE_HEADER) return null
            val serials = profiles.entries.associate { (serial, name) -> name to serial }
            val apps = lines.drop(1).mapNotNull { line ->
                val parts = line.split(' ', limit = 3)
                val serial = parts.getOrNull(1)?.let(serials::get)
                val key = parts.getOrNull(2)?.let { AppKey.decode("$serial|$it") }
                key?.let { parts[0] to it }
            }
            fun keys(kind: String) = apps.filter { it.first == kind }.map { it.second }.distinct()
            return LauncherSettings(
                favorites = keys(FAVORITE),
                hidden = keys(HIDDEN),
                shortcuts = Shortcut.entries.mapNotNull { shortcut ->
                    keys(nameOf(shortcut)).firstOrNull()?.let { shortcut to it }
                }.toMap(),
                off = Shortcut.entries.filterTo(HashSet()) { "${nameOf(it)} $NONE" in lines },
            )
        }
    }
}
