package com.aurix.studio.playback.mashup

import com.aurix.studio.AppContainer
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.lang.LanguageRule
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.SongItem
import com.aurix.studio.playback.Energy
import com.aurix.studio.playback.MixTempo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withTimeoutOrNull

/** A song that would go with the first one, and how well. */
data class MashupPick(val song: Song, val match: MashupMatch, val facts: SongFacts)

/** The suggestions so far: they come at once from what's known, and settle as songs are listened to. */
data class MashupPicksState(val picks: List<MashupPick> = emptyList(), /** Still finding or listening. */ val working: Boolean = true, /** Songs left unread for want of Wi-Fi. */ val waiting: Int = 0)

/**
 * Songs to go with the first one picked for a mashup: those YouTube Music finds like it, and the listener's own, put in
 * order by [MashupMatch]. The likeliest are listened to (a few short stretches each, [MixTempo.quickScan]) for their
 * tempo, key and energy. Only suggestions: nothing is ever picked by it.
 */
class MashupPicks(private val c: AppContainer) {
    /** How near the top each song came among those like the last one asked about, so that it counts the same wherever it's said. */
    @Volatile private var alike: Pair<String, Map<String, Double>> = "" to emptyMap()

    fun forSong(first: Song): Flow<MashupPicksState> = channelFlow {
        val own = (c.library.recent.first() + c.library.likedShown.value + c.localMusic.tracks.value.map { it.song })
        val like = withTimeoutOrNull(12_000) { runCatching { similar(first) }.getOrElse { if (it is CancellationException) throw it else emptyList() } }.orEmpty()
        val rank = like.mapIndexed { i, s -> s.id to 1 - i / (like.size + 1.0) }.toMap()
        alike = first.id to rank
        val title = plain(first.title)
        val songs = (like + own).filter { it.id != first.id && c.sing.canSing(it) && !it.isVideo && c.languages.suits(it) && plain(it.title) != title }
            .distinctBy { it.id }.distinctBy { plain(it.title) + "|" + it.primaryArtist.lowercase() }.take(MOST)
        val genres = HashMap<String, String?>()
        runCatching { c.meta.cachedGenres(songs + first) }.getOrNull()?.let { g -> for ((id, v) in g) genres[id] = v }
        val facts = HashMap<String, SongFacts>()
        fun read(s: Song) { facts[s.id] = facts(s, genres[s.id]) }
        (songs + first).forEach(::read)
        var waiting = 0
        fun ranked() = MashupMatch.ranked(songs) { MashupMatch.of(facts.getValue(first.id), facts.getValue(it.id), rank[it.id] ?: 0.0) }
        suspend fun say(working: Boolean) = send(MashupPicksState(ranked().map { (s, m) -> MashupPick(s, m, facts.getValue(s.id)) }, working, waiting))
        say(songs.isNotEmpty())

        // Genres not known yet, by artist: the first song's, then the likeliest others'.
        for (artist in (listOf(first) + ranked().take(LISTEN).map { it.first }).filter { genres[it.id] == null && !it.isLocal }.map { it.primaryArtist }.filter { it.isNotBlank() }.distinct().take(8)) {
            val g = withTimeoutOrNull(4_000) { runCatching { c.meta.artistGenre(artist) }.getOrNull() } ?: continue
            for (s in songs + first) if (s.primaryArtist == artist && genres[s.id] == null) { genres[s.id] = g; read(s) }
        }
        say(songs.isNotEmpty())

        // The first song, then the likeliest, listened to one after another; the order follows what's heard.
        if (c.mixTempo.quickScan(first.id, c.djMayRead()) == MixTempo.QuickResult.NEEDS_NETWORK) waiting++
        read(first)
        val tried = HashSet<String>()
        // Each is about a megabyte: fewer of them on mobile data.
        val most = if (c.network.metered.value) LISTEN_ON_DATA else LISTEN
        while (tried.size < most) {
            val next = ranked().firstOrNull { (s, _) -> s.id !in tried && !c.mixTempo.keyed(s.id) }?.first ?: break
            tried += next.id
            if (c.mixTempo.quickScan(next.id, c.djMayRead()) == MixTempo.QuickResult.NEEDS_NETWORK) waiting++ else read(next)
            say(true)
        }
        say(false)
    }.flowOn(Dispatchers.IO)

    /** How [first] and [second] go together, again once each has been listened to. */
    fun compare(first: Song, second: Song): Flow<MashupComparison> = flow {
        suspend fun say(reading: Boolean, waiting: Boolean = false) {
            val g = runCatching { c.meta.cachedGenres(listOf(first, second)) }.getOrNull().orEmpty()
            val a = facts(first, g[first.id]); val b = facts(second, g[second.id])
            emit(MashupComparison(a, b, MashupMatch.of(a, b, alike.takeIf { it.first == first.id }?.second?.get(second.id) ?: 0.0), reading, waiting))
        }
        val unread = listOf(first, second).filter { !c.mixTempo.keyed(it.id) }
        say(unread.isNotEmpty())
        if (unread.isEmpty()) return@flow
        val left = unread.map { c.mixTempo.quickScan(it.id, c.djMayRead(), priority = android.os.Process.THREAD_PRIORITY_DEFAULT) }
        say(false, waiting = MixTempo.QuickResult.NEEDS_NETWORK in left)
    }.flowOn(Dispatchers.IO)

    private suspend fun similar(first: Song): List<Song> =
        if (first.isLocal) c.ytm.search(first.primaryArtist.ifBlank { first.title }, SearchFilter.SONGS).items.filterIsInstance<SongItem>().map { it.song }
        else c.ytm.next(first.id, "RDAMVM${first.id}").songs

    private fun facts(s: Song, genre: String?): SongFacts {
        val lufs = c.mixTempo.djLoudness(s.id)
        return SongFacts(
            bpm = c.mixTempo.djBpm(s.id), key = c.mixTempo.key(s.id)?.takeIf { it.sure },
            energy = Energy.of(lufs, c.mixTempo.cached(s.id)?.confidence ?: c.mixTempo.djBpm(s.id)?.let { 4.0 }, null),
            genre = genre, language = LanguageRule.which(s.title, s.artists.map { it.name }, genre), artists = s.artists.flatMapTo(HashSet()) { LanguageRule.names(it.name) },
        )
    }

    private companion object {
        const val MOST = 60
        const val LISTEN = 14
        const val LISTEN_ON_DATA = 6
        /** A title without what's in brackets or after a dash: another version of a song isn't a partner for it. */
        fun plain(title: String) = title.lowercase().replace(Regex("""\s*[(\[|-].*"""), "").trim()
    }
}

/** Two songs side by side ([MashupPicks.compare]). */
data class MashupComparison(val first: SongFacts, val second: SongFacts, val match: MashupMatch, val reading: Boolean, val waiting: Boolean = false)
