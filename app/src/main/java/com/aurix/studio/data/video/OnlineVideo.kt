package com.aurix.studio.data.video

import java.util.Locale

/** A video of YouTube's, of any kind, as its lists have it. */
data class OnlineVideo(
    val id: String,
    val title: String,
    val channel: String = "",
    val picture: String? = null,
    /** 0 where it isn't known, or is on air. */
    val seconds: Long = 0,
    /** -1 where YouTube doesn't say. */
    val views: Long = -1,
    /** When it came, in YouTube's words ("2 days ago"), and as a time (seconds), 0 where it isn't known. */
    val age: String = "",
    val at: Long = 0,
    val live: Boolean = false,
) {
    /** What its place is kept under, and its address for the player. */
    val address: String get() = ADDRESS + id

    companion object {
        const val ADDRESS = "prism://watch/"
        fun idOf(address: String?): String? = address?.takeIf { it.startsWith(ADDRESS) }?.removePrefix(ADDRESS)?.substringBefore('?')
    }
}

/**
 * What the video side's YouTube opens on: each kind is a few searches, in the languages the app suggests. They're what
 * YouTube is asked, never shown.
 */
enum class VideoKind(val searches: List<String>, /** Only what's on air. */ val live: Boolean = false, /** What's older than this many days is left out, while enough is left. */ val days: Int = 0) {
    ALL(emptyList()),
    NEWS(listOf("hindi news today", "punjabi news today", "bhojpuri news today", "haryana news today"), days = 3),
    COMEDY(listOf("hindi comedy video", "haryanvi comedy video", "bhojpuri comedy video", "punjabi comedy video")),
    MOVIES(listOf("new hindi movie trailer", "hindi full movie", "bhojpuri full movie", "punjabi full movie")),
    CRICKET(listOf("cricket highlights hindi", "india cricket news hindi"), days = 30),
    DEVOTIONAL(listOf("hindi bhajan", "gurbani kirtan", "bhojpuri bhakti", "haryanvi bhajan")),
    COOKING(listOf("recipe in hindi", "punjabi recipe", "bihari recipe")),
    TECH(listOf("mobile review hindi", "tech news hindi"), days = 60),
    LEARNING(listOf("science explained in hindi", "general knowledge hindi", "history documentary hindi")),
    GAMING(listOf("hindi gaming video", "bgmi hindi gameplay")),
    MUSIC(listOf("new hindi song video", "new punjabi song video", "new bhojpuri song video", "new haryanvi song video")),
    LIVE(listOf("hindi news live", "live bhajan", "live cricket hindi", "punjabi live"), live = true);

    companion object {
        /** The kinds "All" takes one search of each: a bit of everything. */
        val MIXED = listOf(NEWS, COMEDY, MOVIES, CRICKET, MUSIC, COOKING, TECH, DEVOTIONAL, LEARNING)
    }

    /** What YouTube is asked for it: for [ALL] another search of each kind on each [turn], so it isn't the same page every time. */
    fun asked(turn: Int): List<String> = if (this != ALL) searches else MIXED.map { it.searches[Math.floorMod(turn, it.searches.size)] }
}

/** The lists' own rules, without the network. */
object VideoRules {
    /** [found], one list a search, as one: in turn, each video once, what's too old or not on air left out. */
    fun together(kind: VideoKind, found: List<List<OnlineVideo>>, nowSeconds: Long): List<OnlineVideo> {
        val all = com.aurix.studio.data.lang.inTurn(found).distinctBy { it.id }
        if (kind.live) return all.filter { it.live }
        val settled = all.filterNot { it.live && kind != VideoKind.NEWS }
        if (kind.days == 0) return settled
        val fresh = settled.filter { it.live || it.at > 0 && nowSeconds - it.at <= kind.days * 86_400L }
        return if (fresh.size >= ENOUGH) fresh else settled
    }

    private const val ENOUGH = 6

    /** "12 हज़ार", "1.2M": a count as short as it's written in [locale]. */
    fun count(n: Long, locale: Locale): String = android.icu.text.CompactDecimalFormat.getInstance(locale, android.icu.text.CompactDecimalFormat.CompactStyle.SHORT).format(n)

    /** The pictures' heights offered for a video, the tallest first, each once. */
    fun heights(all: List<Int>): List<Int> = all.filter { it > 0 }.distinct().sortedDescending()
}
