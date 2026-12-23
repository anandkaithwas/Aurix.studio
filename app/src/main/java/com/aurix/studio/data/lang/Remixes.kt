package com.aurix.studio.data.lang

/**
 * Remixes, mashups and DJ mixes, told by their titles. They're mostly uploads by DJs and channels no catalogue knows, and
 * YouTube files them as videos without a song of their own, so the rules made for ordinary songs would lose them all.
 */
object Remixes {
    private val WORDS = listOf(
        "remix", "remixes", "remixed", "rmx", "mashup", "mashups", "mash up", "medley", "megamix", "mega mix", "dj mix", "party mix", "club mix", "dj song", "dj songs", "bootleg",
        "रीमिक्स", "रिमिक्स", "मैशअप", "मेशअप", "डीजे",
    ).map(LanguageRule::key)
    private val LONG = listOf("nonstop", "non stop", "megamix", "mega mix", "dj mix", "party mix", "dj set", "jukebox", "नॉनस्टॉप", "नॉन स्टॉप").map(LanguageRule::key)

    private fun has(title: String, words: List<String>) = (" " + LanguageRule.key(title) + " ").let { t -> words.any { " $it " in t } }

    /** A long mix that plays on by itself, an evening's rather than a song's. */
    fun nonstop(title: String): Boolean = has(title, LONG)

    fun named(title: String): Boolean = has(title, WORDS) || nonstop(title)

    /** [songs] with one of [more] after every [every] of them (0: none), each of those once, until they run out. */
    fun <T> weave(songs: List<T>, more: List<T>, every: Int): List<T> {
        if (every <= 0 || more.isEmpty()) return songs
        val rest = more.iterator()
        return songs.flatMapIndexed { i, s -> if ((i + 1) % every == 0 && rest.hasNext()) listOf(s, rest.next()) else listOf(s) }
    }
}
