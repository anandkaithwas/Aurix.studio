package com.aurix.studio.data.foryou

import android.util.Log
import com.aurix.studio.AppContainer
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.lang.LanguageRule
import com.aurix.studio.data.lang.inTurn
import com.aurix.studio.data.model.ArtistItem
import com.aurix.studio.data.model.PlaylistItem
import com.aurix.studio.data.model.Related
import com.aurix.studio.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** What "Because you played" and "Playlists for you" go by, without the network. */
object BecauseRules {
    /** One play: [heard] is how much of the song, 0..1. */
    data class Play(val songId: String, val at: Long, val heard: Double)

    private const val DAY = 86_400_000L
    /** Less of a song than this says nothing of liking it. */
    private const val LISTENED = 0.5
    private const val LAST_DAYS = 14
    private const val LOVED_DAYS = 45
    private const val LOVED = 6

    /**
     * The songs the shelves start from: the one last listened to, then a much played one by someone else, another of those
     * at each [turn]. None where nothing was listened to lately.
     */
    fun seeds(plays: List<Play>, songs: Map<String, Song>, now: Long, turn: Int): List<Song> {
        val good = plays.filter { it.heard >= LISTENED && songs[it.songId]?.primaryArtist?.isNotBlank() == true }
        val last = good.filter { now - it.at < LAST_DAYS * DAY }.maxByOrNull { it.at }?.let { songs.getValue(it.songId) }
        val loved = good.filter { now - it.at < LOVED_DAYS * DAY }.groupBy { it.songId }.entries
            .sortedWith(compareByDescending<Map.Entry<String, List<Play>>> { it.value.size }.thenByDescending { e -> e.value.maxOf { it.at } })
            .map { songs.getValue(it.key) }
            .filter { last == null || LanguageRule.key(it.primaryArtist) != LanguageRule.key(last.primaryArtist) }
            .distinctBy { LanguageRule.key(it.primaryArtist) }.take(LOVED)
        return listOfNotNull(last, if (loved.isEmpty()) null else loved[Math.floorMod(turn, loved.size)])
    }

    private val ASIDE = Regex("\\s*[(\\[](from|feat|ft)\\b[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)

    /** A song's title as a shelf's: without the film it's from and who else is on it. */
    fun short(title: String): String = title.replace(ASIDE, "").trim().ifEmpty { title }

    /** At most [each] songs of an artist, [size] in all, in the order they came. */
    fun spread(songs: List<Song>, size: Int, each: Int): List<Song> {
        val had = HashMap<String, Int>()
        return songs.filter { s -> had.merge(LanguageRule.key(s.primaryArtist), 1, Int::plus)!! <= each }.take(size)
    }

    /** Names other services put beside [artist], taken in turn, each once and never the artist. */
    fun beside(artist: String, lists: List<List<String>>, most: Int): List<String> =
        inTurn(lists).distinctBy(LanguageRule::key).filter { it.isNotBlank() && LanguageRule.key(it) != LanguageRule.key(artist) }.take(most)

    /** Whose playlists are looked for: the most played artist always, and others of [loved] (most played first) in turn. */
    fun around(loved: List<String>, turn: Int, count: Int = 4): List<String> {
        if (loved.size <= count) return loved
        val rest = loved.drop(1)
        return loved.take(1) + List(count - 1) { rest[Math.floorMod(turn * (count - 1) + it, rest.size)] }.distinct()
    }
}

/**
 * Home's "Because you played" (two shelves, each from one song) and "Playlists for you" (YouTube's playlists of the
 * artists played most; they play as songs, as everything here does).
 *
 * New songs come from YouTube Music's radio and Related tab of the song, and from the artists that Deezer and, for who has
 * connected it, Last.fm put beside its singer. Those two are only told the singer's name. What's turned down, already
 * played or in another language is left out, as in the mixes.
 */
class Because(private val c: AppContainer) {
    private val prefs = c.app.getSharedPreferences("because", android.content.Context.MODE_PRIVATE)
    private val lock = Mutex()

    /** The shelves made last, kept on the phone: a mix each, its title the song's. */
    val shelves: StateFlow<List<Mix>> get() = c.forYou.because

    /** Made again when the app is opened, once an hour at most. What can't be made leaves the last ones. */
    suspend fun refresh() = lock.withLock {
        val now = System.currentTimeMillis()
        if (now < prefs.getLong(NEXT, 0) || !c.network.isOnline()) return@withLock
        c.quietNetwork()
        // One that came to nothing (nothing played yet, no answer) is tried again sooner, but not at each look.
        prefs.edit().putLong(NEXT, now + RETRY_MS).apply()
        val made = try { make(now) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "because failed", e); false }
        if (made) prefs.edit().putLong(NEXT, now + HOUR_MS).apply()
    }

    /** True: there are new ones. */
    private suspend fun make(now: Long): Boolean {
        val known = c.forYou.known() ?: return false
        val plays = known.plays.map { e -> BecauseRules.Play(e.songId, e.timestamp, known.songs[e.songId]?.durationSec?.takeIf { it > 0 }?.let { (e.playedMs / 1000.0 / it).coerceAtMost(1.0) } ?: if (e.playedMs >= 60_000) 1.0 else 0.0) }
        val seeds = BecauseRules.seeds(plays, known.songs, now, c.opens.turn)
        val maker = MixMaker(Wider(c.forYou.sources()))
        val had = HashSet<String>()
        val made = ArrayList<String>()
        for (seed in seeds) {
            val id = "$PREFIX${made.size + 1}"
            val found = maker.discover(
                listOf(seed), MixMaker.Recipe(id, SIZE, 1.0, similarArtists = 5), known.taste, setOf(seed.primaryArtist.lowercase()),
                Variety.daySeed(LocalDate.now().toString() + c.opens.turn, seed.id), exclude = had + LocalRadio.sameSong(seed), want = SIZE * 2,
            )
            val songs = BecauseRules.spread(found, SIZE, each = 3)
            if (songs.size < LEAST) continue
            had += songs.map { LocalRadio.sameSong(it) }
            c.forYou.saveMix(id, "${BecauseRules.short(seed.title)} · ${seed.primaryArtist}", MadeForYou.namesLine(songs.map { it.primaryArtist }.distinct()), songs.map { it.primaryArtist }.distinct().take(4), COLORS[made.size % COLORS.size], songs)
            made += id
            Log.i(TAG, "because of ${seed.title}: ${songs.size} songs")
        }
        // With no answer at all the last ones stay.
        if (made.isNotEmpty()) c.db.mixes().deleteOthers("$PREFIX%", made)
        return made.isNotEmpty()
    }

    /** YouTube's own answers, with the artists other services name beside the singer among the similar ones. */
    private inner class Wider(private val base: MixMaker.Sources) : MixMaker.Sources by base {
        override suspend fun related(seed: Song): Related = coroutineScope {
            val own = async { runCatching { base.related(seed) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(Related(emptyList(), emptyList())) }
            val others = async { withTimeoutOrNull(OTHERS_MS) { besideOn(seed.primaryArtist) }.orEmpty() }
            own.await().let { r -> r.copy(artists = inTurn(listOf(others.await(), r.artists)).distinctBy { LanguageRule.key(it.title) }) }
        }
    }

    private suspend fun besideOn(artist: String): List<ArtistItem> = coroutineScope {
        suspend fun ask(what: suspend () -> List<String>) = runCatching { what() }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        val lists = listOf(async { ask { ReleaseRadar.Deezer.similar(c.http, artist) } }, async { ask { c.lastFm.similarArtists(artist) } }).awaitAll()
        BecauseRules.beside(artist, lists.map { l -> l.filter(c.languages::suitsArtist) }, 3).map { name -> async { artistNamed(name) } }.awaitAll().filterNotNull()
    }

    /** The artist of exactly that name on YouTube Music. */
    private suspend fun artistNamed(name: String): ArtistItem? = withContext(Dispatchers.IO) {
        runCatching { c.ytm.search(name, SearchFilter.ARTISTS).items }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
            .filterIsInstance<ArtistItem>().firstOrNull { LanguageRule.key(it.title) == LanguageRule.key(name) }
    }

    // ---- Playlists

    private val listsLock = Mutex()
    private var listsFor: String? = null

    @Serializable
    private data class KeptList(val id: String, val title: String, val subtitle: String, val picture: String?)
    private val keptLists = ListSerializer(KeptList.serializer())

    /** The last ones are kept on the phone, so Home has them from the start and nothing is pushed down as the next come. */
    private val _playlists = MutableStateFlow(
        runCatching { Json.decodeFromString(keptLists, prefs.getString(LISTS, null) ?: "[]") }.getOrDefault(emptyList()).map { PlaylistItem(it.id, it.title, it.subtitle, it.picture) },
    )
    val playlists: StateFlow<List<PlaylistItem>> = _playlists

    /** Others each time the app is opened. */
    suspend fun refreshPlaylists() = listsLock.withLock {
        val key = "${LocalDate.now()}/${c.opens.turn}"
        if (listsFor == key || !c.network.isOnline()) return@withLock
        c.quietNetwork()
        val known = c.forYou.known() ?: return@withLock
        val plays = known.plays.mapNotNull { e -> known.songs[e.songId]?.primaryArtist?.takeIf { it.isNotBlank() && c.languages.suitsArtist(it) && !c.exclusions.isArtistExcluded(null, it) }?.let { MadeForYou.Play(e.songId, it, e.timestamp) } }
        val artists = BecauseRules.around(MadeForYou.topArtists(plays, System.currentTimeMillis(), 10), c.opens.turn)
        if (artists.isEmpty()) return@withLock
        val lists = coroutineScope {
            artists.map { a -> async { withTimeoutOrNull(SEARCH_MS) { playlistsOf(a) }.orEmpty() } }.awaitAll()
        }
        val found = inTurn(lists).distinctBy { it.id }.filterNot { c.exclusions.isPlaylistExcluded(it.id) }
        // A mix needs more than its name to start, so none is kept or shown.
            .filterNot { it.isMix }.take(MOST_LISTS)
        if (found.size < LEAST_LISTS) return@withLock
        _playlists.value = found
        listsFor = key
        prefs.edit().putString(LISTS, Json.encodeToString(keptLists, found.map { KeptList(it.id, it.title, it.subtitle, it.thumbnail) })).apply()
    }

    /** YouTube Music's own of the artist first, then listeners'. */
    private suspend fun playlistsOf(artist: String): List<PlaylistItem> = coroutineScope {
        listOf(SearchFilter.FEATURED_PLAYLISTS, SearchFilter.PLAYLISTS).map { f ->
            async(Dispatchers.IO) { runCatching { c.ytm.search(artist + SONGS, f).items }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList()).filterIsInstance<PlaylistItem>().filter(c.languages::suitsPlaylist) }
        }.awaitAll().let { (featured, listeners) -> (featured.take(2) + listeners.take(2)) }
    }

    companion object {
        const val PREFIX = "because:"
        fun isBecause(id: String) = id.startsWith(PREFIX)

        private const val TAG = "Because"
        private const val NEXT = "next"
        private const val LISTS = "playlists"
        private const val RETRY_MS = 5 * 60_000L
        private const val HOUR_MS = 3_600_000L
        private const val OTHERS_MS = 10_000L
        private const val SEARCH_MS = 12_000L
        private const val SIZE = 24
        /** Searched for with the name, never shown. */
        private const val SONGS = " songs"
        private const val LEAST = 6
        private const val LEAST_LISTS = 3
        private const val MOST_LISTS = 20
        private val COLORS = listOf(0xFFB4532A, 0xFF2A7F8E).map { it.toInt() }
    }
}
