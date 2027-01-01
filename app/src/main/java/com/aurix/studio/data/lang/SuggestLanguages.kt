package com.aurix.studio.data.lang

import android.util.Log
import com.aurix.studio.AppContainer
import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.model.AlbumItem
import com.aurix.studio.data.model.ArtistItem
import com.aurix.studio.data.model.BrowseItem
import com.aurix.studio.data.model.MoodItem
import com.aurix.studio.data.model.NextResult
import com.aurix.studio.data.model.PlaylistItem
import com.aurix.studio.data.model.PodcastItem
import com.aurix.studio.data.model.Shelf
import com.aurix.studio.data.model.Song
import com.aurix.studio.data.model.SongItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Home's shelves beside the songs, one for each kind of thing YouTube Music has. [searches]: "%" is the language. */
internal enum class ShelfKind(
    val title: Int, val filter: SearchFilter, val searches: List<String>, /** Looked for among these too. */ val also: SearchFilter? = null,
    /** Which of what's found is really that. */ val takes: (BrowseItem) -> Boolean = { true },
) {
    NEW(R.string.new_releases, SearchFilter.ALBUMS, listOf("new % songs", "latest % songs", "new % single", "latest % album")),
    REMIXES(R.string.home_remixes, SearchFilter.VIDEOS, listOf("% remix songs", "new % dj remix", "% club remix", "old % songs remix"), SearchFilter.SONGS, { Remixes.named(it.title) && !Remixes.nonstop(it.title) }),
    MASHUPS(R.string.home_mashups, SearchFilter.VIDEOS, listOf("% mashup", "% love mashup", "new % mashup songs", "% party mashup"), takes = { Remixes.named(it.title) }),
    NONSTOP(R.string.home_nonstop, SearchFilter.VIDEOS, listOf("% nonstop dj mix", "% party mix nonstop", "% nonstop remix songs", "% dj mix"), takes = { Remixes.nonstop(it.title) || (it is SongItem && it.song.durationSec >= 900) }),
    ALBUMS(R.string.albums, SearchFilter.ALBUMS, listOf("% hits", "best of %", "% top songs", "% superhit album")),
    PLAYLISTS(R.string.playlists, SearchFilter.FEATURED_PLAYLISTS, listOf("% hits", "% party", "% romance", "% songs", "% workout")),
    COMMUNITY(R.string.community_playlists, SearchFilter.PLAYLISTS, listOf("% songs", "best % songs", "% love songs", "% dj mix", "trending % songs")),
    ARTISTS(R.string.artists, SearchFilter.ARTISTS, emptyList()),
    VIDEOS(R.string.videos, SearchFilter.VIDEOS, listOf("new % video song", "% hit video song", "latest % music video", "% dance video song")),
    LIVE(R.string.live, SearchFilter.LIVE, listOf("% songs live radio", "% music live stream", "% hits live")),
}

/** The singers of [l] shown at [turn]: another three each time, all of them in the course of it. */
internal fun singersNow(l: SuggestLanguage, turn: Int): List<String> = List(3) { l.singers[(turn * 3 + it) % l.singers.size] }

/**
 * Suggestions are in Hindi, Punjabi, Bhojpuri and Haryanvi only: Home, Explore, charts, moods, radios, autoplay, mixes,
 * Smart Shuffle and Smart Downloads. Search, what it opens, the library, playlists and the history are never touched.
 *
 * What [LanguageRule] can't tell is left out until it's known: the artist is looked up in the background (Apple's genres
 * for their songs) and remembered on the phone. Does nothing until [start], which the app calls as it opens.
 */
class SuggestLanguages(private val c: AppContainer) {
    @Volatile var on = false
        private set

    private val prefs by lazy { c.app.getSharedPreferences("suggest_languages", android.content.Context.MODE_PRIVATE) }
    private val learned = ConcurrentHashMap<String, LanguageVerdict>()
    /** Artists found by searching for one of the languages: taken to sing in it until they've been looked up. */
    private val guessed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Artists of these languages who also sing in others: their songs Apple files under another ("artist\ttitle"). */
    private val elsewhere: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val toLearn = Channel<String>(LEARN_AT_ONCE, kotlinx.coroutines.channels.BufferOverflow.DROP_LATEST)

    fun start() {
        if (on) return
        prefs.getStringSet(YES, null)?.forEach { learned[it] = LanguageVerdict.YES }
        prefs.getStringSet(NO, null)?.forEach { learned[it] = LanguageVerdict.NO }
        prefs.getStringSet(ELSEWHERE, null)?.let(elsewhere::addAll)
        on = true
        c.innerTube.homeCountry = "IN"
        c.ytm.siftShelves = ::sift
        c.ytm.siftRadio = ::siftRadio
        c.homeCache.sift = ::sift
        c.scope.launch(Dispatchers.IO) { for (name in toLearn) runCatching { learn(name) }.onFailure { if (it is CancellationException) throw it else Log.w(TAG, "couldn't look up an artist", it) } }
        // Mixes made before this version hold songs in every language: made again, once.
        if (!prefs.getBoolean(REMADE, false)) c.scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(20_000)
            runCatching { c.forYou.refresh(force = true) }.onSuccess { prefs.edit().putBoolean(REMADE, true).apply() }
        }
    }

    // ---- What may be suggested

    private fun known(artist: String) = learned[artist] ?: if (artist in guessed) LanguageVerdict.YES else LanguageVerdict.UNKNOWN

    fun of(song: Song): LanguageVerdict {
        val names = song.artists.map { it.name }
        val v = LanguageRule.of(song.title, names, known = ::known)
        if (v == LanguageVerdict.YES && elsewhere.isNotEmpty()) {
            val title = c.meta.appleTitle(song.title)
            if (names.flatMap(LanguageRule::names).any { "$it\t$title" in elsewhere }) return LanguageVerdict.NO
        }
        // Who to ask about: an artist nothing is known of, or one who sings in several languages.
        names.flatMap(LanguageRule::names).take(2).forEach { if (!learned.containsKey(it) && (v == LanguageVerdict.UNKNOWN || it in guessed || it in SEVERAL)) ask(it) }
        return v
    }

    /** Whether [song] may be suggested. A file on the phone nothing is known of may: it's the listener's own. */
    fun suits(song: Song): Boolean = !on || song.isEpisode || when (of(song)) {
        LanguageVerdict.YES -> true
        LanguageVerdict.NO -> false
        // A remix or mashup is by a DJ nobody can say the language of: left in unless it's known to be another.
        LanguageVerdict.UNKNOWN -> song.isLocal || Remixes.named(song.title)
    }

    /** An artist whose releases may be suggested: not one known to sing in other languages. */
    fun suitsArtist(name: String): Boolean = !on || LanguageRule.of("", listOf(name), known = ::known) != LanguageVerdict.NO

    private fun suits(item: BrowseItem): Boolean = when (item) {
        is SongItem -> suits(item.song)
        // Podcasts and shows are recommendations too: keep only ones identified as one of our four languages.
        is PodcastItem -> suits(item.title, "", "")
        is MoodItem -> !com.aurix.studio.data.meta.Genres.isRegional(item.title)
        is ArtistItem -> suits(item.title, "", "")
        is AlbumItem -> suits(item.title, item.subtitle, "")
        is PlaylistItem -> suits(item.title, "", item.subtitle)
    }

    /** A card: by its title, then the artists in its small print ([by], an album's; [among], some of a playlist's). */
    private fun suits(title: String, by: String, among: String): Boolean {
        val small = listOf(by, among).filter { it.isNotBlank() }
        val v = LanguageRule.of(title, small.ifEmpty { listOf(title) }, card = true, known = ::known)
        if (v == LanguageVerdict.UNKNOWN) small.ifEmpty { listOf(title) }.flatMap(LanguageRule::names).take(2).forEach(::ask)
        return v == LanguageVerdict.YES || (v == LanguageVerdict.UNKNOWN && Remixes.named(title))
    }

    /** [shelves] with only what may be suggested; a shelf left with nothing goes. */
    fun sift(shelves: List<Shelf>): List<Shelf> = if (!on) shelves else
        shelves.mapNotNull { s -> s.copy(items = s.items.filter(::suits)).takeIf { it.items.isNotEmpty() } }

    /**
     * The songs of the radio or mix [list]; the one it was started from ([seed]) stays. A song's radio keeps what suits;
     * one of YouTube's mixes only loses what's known to be in another language. Artists' stations and shuffles are whole.
     */
    private fun siftRadio(songs: List<Song>, seed: String?, list: String): List<Song> = when {
        list.startsWith("RDAMVM") -> songs.filter { it.id == seed || suits(it) }
        list.startsWith("RDTMAK") -> songs.filter { it.id == seed || it.isEpisode || of(it) != LanguageVerdict.NO }.ifEmpty { songs }
        else -> songs
    }

    // ---- Somewhere to go on to

    /**
     * A song's radio with too little left in it (it was started from a song in another language, found by searching): goes
     * on with a radio from a song that suits, so the music doesn't stop.
     */
    suspend fun goOn(r: NextResult, seed: String?): NextResult {
        if (!on || r.songs.count { it.id != seed } >= ENOUGH) return r
        val from = (c.library.recent.value.take(40) + c.library.likedShown.value.take(40))
            .filter { !it.isLocal && !it.isEpisode && it.id != seed && of(it) == LanguageVerdict.YES }.randomOrNull() ?: starters().randomOrNull() ?: return r
        val more = runCatching { c.ytm.next(from.id, "RDAMVM${from.id}") }.getOrElse { if (it is CancellationException) throw it else null }
        val songs = more?.songs?.filter { it.id != seed }?.ifEmpty { null } ?: starters().shuffled()
        return r.copy(
            songs = (r.songs + songs).distinctBy { it.id }, continuation = more?.continuation,
            counterparts = r.counterparts + more?.counterparts.orEmpty(), counterpartSongs = r.counterpartSongs + more?.counterpartSongs.orEmpty(),
        )
    }

    private suspend fun starters(): List<Song> = ownShelves().flatMap { s -> s.items.filterIsInstance<SongItem>().map { it.song } }

    /** Songs for a first AI DJ set when nothing has been played or liked yet: the four languages' own, taken in turn. */
    suspend fun firstSet(): List<Song> {
        val shelves = if (on) ownShelves().map { s -> s.items.filterIsInstance<SongItem>() }
        else coroutineScope { SuggestLanguage.entries.map { l -> async { songsFor(l.searches.first()).orEmpty() } }.awaitAll() }
        return inTurn(shelves).map { it.song }.distinctBy { it.id }
    }

    /**
     * The AI DJ's songs for a mood: its own searches ([com.aurix.studio.playback.DjPersonality.searches]) in each of the four
     * languages, taken in turn. Two of them at a time, others each time it's asked.
     */
    suspend fun moodSet(mood: com.aurix.studio.playback.DjPersonality): List<Song> {
        val turn = moodTurn.getAndIncrement() + now().first
        val lists = coroutineScope {
            SuggestLanguage.entries.map { l ->
                async { List(2) { mood.searches[(turn + it) % mood.searches.size].replace("%", l.label.lowercase()) }.map { s -> async { songsFor(s).orEmpty() } }.awaitAll().let(::inTurn).take(MOOD_EACH) }
            }.awaitAll()
        }
        val songs = inTurn(lists.map { it.shuffled() }).map { it.song }.filter { !it.isLive && !it.isEpisode && (it.durationSec == 0 || it.durationSec in 60..600) }
        val more = if (mood.remixEvery > 0) remixes().filter { r -> songs.none { it.id == r.id } }.shuffled() else emptyList()
        return Remixes.weave(songs, more, mood.remixEvery).distinctBy { it.id }
    }

    private val remixLock = Mutex()
    private var keptRemixes: Pair<String, List<Song>>? = null

    /**
     * Remixes and mashups of a song's length in the four languages, taken in turn: what Autoplay, radios and the AI DJ put
     * between the songs. Others each time the app is opened. The long ones are for Home, where they're picked.
     */
    suspend fun remixes(): List<Song> = if (!on) emptyList() else remixLock.withLock {
        val (turn, key) = now()
        keptRemixes?.takeIf { it.first == key }?.let { return@withLock it.second }
        val lists = coroutineScope {
            SuggestLanguage.entries.map { l ->
                async {
                    inTurn(listOf(ShelfKind.REMIXES, ShelfKind.MASHUPS).map { k ->
                        async {
                            // One further on than Home's shelves, so it isn't only what those show.
                            val search = k.searches[(turn + 1) % k.searches.size].replace("%", l.label.lowercase())
                            withTimeoutOrNull(SEARCH_MS) {
                                runCatching { searched(search, k.filter) }.getOrElse { if (it is CancellationException) throw it else null }
                            }.orEmpty().filterIsInstance<SongItem>().map { it.song }
                        }
                    }.awaitAll()).filter { Remixes.named(it.title) && !it.isLive && !it.isEpisode && it.durationSec in 60..600 && of(it) != LanguageVerdict.NO }
                }
            }.awaitAll()
        }
        val made = inTurn(lists).distinctBy { it.id }
        if (made.isNotEmpty()) keptRemixes = key to made
        made
    }
    private val moodTurn = java.util.concurrent.atomic.AtomicInteger()

    private val shelvesLock = Mutex()
    private var kept: Pair<String, List<Shelf>>? = null

    /** A shelf of songs for each language, another search's each time the app is opened: YouTube's own Home seldom has Bhojpuri or Haryanvi. */
    suspend fun ownShelves(): List<Shelf> = if (!on) emptyList() else shelvesLock.withLock {
        val (turn, key) = now()
        kept?.takeIf { it.first == key }?.let { return@withLock it.second }
        val made = coroutineScope {
            SuggestLanguage.entries.map { l -> async { songsFor(l.searches[turn % l.searches.size])?.let { Shelf(l.label, items = it) } } }.awaitAll().filterNotNull()
        }
        // Kept only when all came (one that failed is asked for again next time).
        if (made.size == SuggestLanguage.entries.size) kept = key to made
        made
    }

    /** Which of its searches each shelf makes now, and what's kept goes by: another each day and each time the app is opened. */
    private fun now(): Pair<Int, String> = LocalDate.now().toEpochDay().let { ((it + c.opens.turn) % 1_000_000).toInt() to "$it/${c.opens.turn}" }

    /** What the shelves' and remixes' searches found lately: both make the same ones in turn, and so does the app opened again soon. */
    private val finds = java.util.concurrent.ConcurrentHashMap<Pair<String, SearchFilter>, Pair<Long, List<BrowseItem>>>()

    private suspend fun searched(search: String, filter: SearchFilter): List<BrowseItem> {
        val at = android.os.SystemClock.elapsedRealtime()
        finds.values.removeAll { at - it.first > FINDS_MS }
        finds[search to filter]?.let { return it.second }
        return withContext(Dispatchers.IO) { c.ytm.search(search, filter).items }.also { if (it.isNotEmpty()) finds[search to filter] = at to it }
    }

    private val kindsLock = Mutex()
    @Volatile private var keptKinds: Pair<String, List<Shelf>>? = null
    /** The last of [kindShelves], for Home to show while the next are looked for. */
    val lastKinds: List<Shelf> get() = keptKinds?.second.orEmpty()

    /**
     * Everything else YouTube Music has, a shelf of each kind: new releases, albums, playlists, artists, videos and live
     * streams, each looked for in all four languages and taken in turn, so none of them crowds the others out.
     */
    suspend fun kindShelves(): List<Shelf> = if (!on) emptyList() else kindsLock.withLock {
        val (turn, key) = now()
        keptKinds?.takeIf { it.first == key }?.let { return@withLock it.second }
        val atOnce = kotlinx.coroutines.sync.Semaphore(SEARCHES_AT_ONCE)
        suspend fun found(search: String, filter: SearchFilter): List<BrowseItem> = atOnce.withPermit {
            withTimeoutOrNull(SEARCH_MS) {
                runCatching { searched(search, filter) }.getOrElse { if (it is CancellationException) throw it else null }
            }.orEmpty()
        }
        val made = coroutineScope {
            ShelfKind.entries.map { k ->
                async {
                    val lists = SuggestLanguage.entries.map { l ->
                        async {
                            if (k == ShelfKind.ARTISTS) singersNow(l, turn).map { name -> async { found(name, k.filter).filterIsInstance<ArtistItem>().firstOrNull { LanguageRule.key(it.title) == LanguageRule.key(name) } } }.awaitAll().filterNotNull()
                            else {
                                val search = k.searches[turn % k.searches.size].replace("%", l.label.lowercase())
                                inTurn(listOfNotNull(k.filter, k.also).map { f -> async { found(search, f) } }.awaitAll()).filter { k.takes(it) && !ofOther(it) }.distinctBy { it.id }.take(EACH)
                            }
                        }
                    }.awaitAll()
                    Shelf(tr(k.title), items = inTurn(lists).distinctBy { it.id }).takeIf { it.items.isNotEmpty() }
                }
            }.awaitAll().filterNotNull()
        }
        if (made.isNotEmpty()) keptKinds = key to made
        made
    }

    /** Known to be in another language: what a search for one of the four found is taken to be in it otherwise. */
    private fun ofOther(item: BrowseItem): Boolean = when (item) {
        is SongItem -> of(item.song)
        is AlbumItem, is PlaylistItem, is PodcastItem -> LanguageRule.of(item.title, listOf(item.subtitle), card = true, known = ::known)
        is ArtistItem -> LanguageRule.of("", listOf(item.title), known = ::known)
        is MoodItem -> LanguageVerdict.NO
    } == LanguageVerdict.NO

    /** A playlist that isn't known to be of another language. */
    fun suitsPlaylist(item: PlaylistItem): Boolean = !on || !ofOther(item)

    /** The songs of [search], whose artists are [guessed] to sing in the language searched for. */
    private suspend fun songsFor(search: String): List<SongItem>? = withTimeoutOrNull(SEARCH_MS) {
        runCatching { withContext(Dispatchers.IO) { c.ytm.search(search, SearchFilter.SONGS).items } }
            .getOrElse { if (it is CancellationException) throw it else null }
            ?.filterIsInstance<SongItem>()?.filter { of(it.song) != LanguageVerdict.NO }
            ?.onEach { i -> i.song.artists.firstOrNull()?.name?.let(LanguageRule::names)?.let(guessed::addAll) }
            ?.take(SHELF_SONGS)?.takeIf { it.isNotEmpty() }
    }

    /**
     * The YouTube page's videos: [what] looked for in each of the four languages, taken in turn, without those known to be
     * in another. Fails only when none of the searches came back.
     */
    suspend fun videos(what: String, filter: SearchFilter): List<SongItem> {
        suspend fun found(search: String) = withContext(Dispatchers.IO) { c.ytm.search(search, filter).items.filterIsInstance<SongItem>() }
        if (!on) return found(what)
        val lists = coroutineScope {
            SuggestLanguage.entries.map { l -> async { runCatching { found("${l.label} $what") }.onFailure { if (it is CancellationException) throw it } } }.awaitAll()
        }
        if (lists.all { it.isFailure }) lists.first().getOrThrow()
        return inTurn(lists.map { it.getOrDefault(emptyList()) }).distinctBy { it.song.id }.filter { of(it.song) != LanguageVerdict.NO }
    }

    /** Home's shelves with the four languages' own in front. */
    suspend fun home(shelves: List<Shelf>): List<Shelf> = home(shelves, ownShelves())

    fun home(shelves: List<Shelf>, own: List<Shelf>): List<Shelf> = own + shelves.filter { s -> own.none { it.title.equals(s.title, true) } }

    /** A mood or genre's page ([title]), filled with songs in Hindi and Punjabi when little of YouTube's own suits. */
    suspend fun moodPage(title: String, shelves: List<Shelf>): List<Shelf> {
        if (!on || title.isBlank() || shelves.sumOf { it.items.size } >= MOOD_ENOUGH) return shelves
        return coroutineScope {
            listOf(SuggestLanguage.HINDI, SuggestLanguage.PUNJABI).map { l -> async { songsFor("${l.label} $title songs")?.let { Shelf("$title · ${l.label}", items = it) } } }.awaitAll().filterNotNull()
        } + shelves
    }

    // ---- Learning artists

    private fun ask(artist: String) { if (on && asked.size < ASK_MOST && asked.add(artist)) toLearn.trySend(artist) }

    private suspend fun learn(artist: String) {
        c.quietNetwork()
        val songs = c.meta.appleSongs(artist) ?: run { asked -= artist; return }
        // Nothing on Apple's side: it stays unknown (or guessed).
        val v = LanguageRule.ofArtist(songs) ?: return
        learned[artist] = v
        if (v == LanguageVerdict.YES) songs.forEach { (title, genres) ->
            val says = genres.split('|').map(LanguageRule::ofGenre)
            if (LanguageVerdict.NO in says && LanguageVerdict.YES !in says) elsewhere += "$artist\t$title"
        }
        prefs.edit().putStringSet(if (v == LanguageVerdict.YES) YES else NO, learnedAs(v) + artist).putStringSet(ELSEWHERE, HashSet(elsewhere)).apply()
    }

    private fun learnedAs(v: LanguageVerdict): Set<String> = HashSet(prefs.getStringSet(if (v == LanguageVerdict.YES) YES else NO, emptySet()).orEmpty())

    private companion object {
        const val TAG = "SuggestLanguages"
        const val YES = "yes"
        const val NO = "no"
        const val ELSEWHERE = "elsewhere"
        const val REMADE = "mixes_remade"
        const val ENOUGH = 5
        const val MOOD_ENOUGH = 12
        const val SHELF_SONGS = 20
        const val SEARCH_MS = 10_000L
        /** How long what a search found is used again ([searched]). */
        const val FINDS_MS = 2 * 3_600_000L
        /** How many searches for Home's shelves run side by side, and how much of each language a shelf takes. */
        const val SEARCHES_AT_ONCE = 6
        const val EACH = 6
        /** How many of each language's songs a mood takes. */
        const val MOOD_EACH = 10
        const val LEARN_AT_ONCE = 60
        /** Artists asked about in one session: one request to Apple each, three seconds apart. */
        const val ASK_MOST = 300
        val SEVERAL = listOf(
            "Shreya Ghoshal", "Sonu Nigam", "Udit Narayan", "Hariharan", "Sadhana Sargam", "Javed Ali", "Papon", "Jonita Gandhi", "Benny Dayal", "Armaan Malik",
            "Anuradha Paudwal", "Kavita Krishnamurthy", "Asha Bhosle", "Lata Mangeshkar", "Kumar Sanu", "Sunidhi Chauhan", "Neeti Mohan", "Amit Trivedi", "Arijit Singh", "T-Series",
        ).map(LanguageRule::key).toSet()
    }
}
