package io.github.meldgrove.launcher

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** One launchable activity in one profile. Stable across restarts and updates. */
data class AppKey(val component: String, val userSerial: Long) {

    val packageName get() = component.substringBefore('/')

    fun encode() = "$userSerial|$component"

    companion object {
        /** Returns null for anything that is not a saved key, so bad data is skipped. */
        fun decode(text: String): AppKey? {
            val serial = text.substringBefore('|', "").toLongOrNull() ?: return null
            val component = text.substringAfter('|')
            val slash = component.indexOf('/')
            if (slash <= 0 || slash == component.lastIndex) return null
            return AppKey(component, serial)
        }

        fun decodeList(text: String?): List<AppKey> =
            text.orEmpty().lineSequence().mapNotNull(::decode).distinct().toList()

        fun encodeList(keys: Collection<AppKey>) = keys.joinToString("\n") { it.encode() }
    }
}

data class AppEntry(
    val key: AppKey,
    val label: String,
    val isPrivate: Boolean = false,
    val canUninstall: Boolean = false,
) {
    val packageName get() = key.packageName
    internal val searchLabel = plain(label)
    internal val searchWords = searchLabel.split(wordBreak)
    internal val letter = letterOfPlain(searchLabel)
}

data class Section(val letter: String, val apps: List<AppEntry>)

/** Section for names that start with a digit or symbol. */
const val OTHER_LETTER = "#"

private val marks = Regex("\\p{Mn}+")
private val wordBreak = Regex("[^\\p{L}\\p{N}]+")

/** Lower case without accents, so "uber" finds "Über". */
internal fun plain(text: String): String =
    marks.replace(Normalizer.normalize(text, Normalizer.Form.NFKD), "").lowercase(Locale.ROOT).replace("ß", "ss")

fun letterOf(label: String): String = letterOfPlain(plain(label))

private fun letterOfPlain(text: String): String {
    val first = text.trimStart { !it.isLetterOrDigit() && !it.isSurrogate() }
    if (first.isEmpty()) return OTHER_LETTER
    val codePoint = first.codePointAt(0)
    if (!Character.isLetter(codePoint)) return OTHER_LETTER
    return String(Character.toChars(Character.toUpperCase(codePoint)))
}

/** Section with the favorites, above all letters. */
const val FAVORITES_LETTER = "★"

/** [saved] with the apps of [shown] in their new order. Apps that are missing right now keep their place. */
fun reordered(saved: List<AppKey>, shown: List<AppKey>): List<AppKey> {
    val next = shown.iterator()
    val moved = shown.toSet()
    return saved.map { if (it in moved) next.next() else it }
}

/** Expects [apps] sorted by name and keeps their order. */
fun sectionsOf(apps: List<AppEntry>, collator: Collator): List<Section> =
    apps.groupBy { it.letter }
        .map { (letter, group) -> Section(letter, group) }
        .sortedWith(
            compareBy<Section> { it.letter != OTHER_LETTER }.thenBy(collator) { it.letter },
        )

fun sortedByLabel(apps: List<AppEntry>, collator: Collator): List<AppEntry> =
    apps.sortedWith(compareBy<AppEntry, String>(collator) { it.label }.thenBy { it.key.encode() })

/** Finds an entry of the launcher itself: [query] starts its name or a word in it. */
fun startsNameOrWord(name: String, query: String): Boolean {
    val wanted = plain(query.trim())
    val text = plain(name)
    return wanted.isNotEmpty() && (text.startsWith(wanted) || text.split(wordBreak).any { it.startsWith(wanted) })
}

/**
 * Best matches first: start of the name, start of a word, anywhere in the name.
 * Expects [apps] sorted by name and keeps their order among equal matches.
 */
fun search(apps: List<AppEntry>, query: String): List<AppEntry> {
    val wanted = plain(query.trim())
    if (wanted.isEmpty()) return emptyList()
    fun rank(app: AppEntry) = when {
        app.searchLabel.startsWith(wanted) -> 0
        app.searchWords.any { it.startsWith(wanted) } -> 1
        app.searchLabel.contains(wanted) -> 2
        else -> 3
    }
    return apps.map { it to rank(it) }
        .filter { it.second < 3 }
        .sortedBy { it.second }
        .map { it.first }
}
