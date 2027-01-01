package com.aurix.studio.playback

import com.aurix.studio.R
import com.aurix.studio.tr
import kotlin.math.abs
import kotlin.math.ln

/** How a DJ set's energy should go: level, rising to a peak, or settling down. */
enum class DjFlow(val label: String) { STEADY(tr(R.string.steady)), BUILD(tr(R.string.build_up)), WIND_DOWN(tr(R.string.wind_down)) }

/**
 * Who is holding the decks: a personality steers the sequencer's actual choices, not just labels. Each bundles an
 * energy curve ([flow], kept in step with the Energy pads by [com.aurix.studio.data.prefs.SettingsRepository.setDjPersonality]),
 * the weights of a step's key/tempo/energy/artist terms, how far apart tempos may be and still blend ([tempoTolerance],
 * a multiplier on the match/far thresholds), and how long blends run ([lengthScale] on the automatic length, applied by
 * the crossfade engine while DJ mode is on). DESI's artist weight is negative on purpose: the same artist (or film)
 * back to back is the point — a medley, as in the classic Bollywood DJ mashups. Each looks for songs of its own too
 * ([searches], "%" being each of the four languages: [com.aurix.studio.data.lang.SuggestLanguages.moodSet]) and draws a set
 * toward its own speed ([pace] in BPM, [wPace] strong; Smooth takes songs as they come).
 */
enum class DjPersonality(
    val label: String, val flow: DjFlow, val wKey: Double, val wTempo: Double, val wEnergy: Double, val wArtist: Double,
    val tempoTolerance: Double, val lengthScale: Double, val pace: ClosedFloatingPointRange<Double>, val wPace: Double, val searches: List<String>,
    /** A remix or mashup after every so many of its songs (0: none). */
    val remixEvery: Int,
) {
    SMOOTH(tr(R.string.dj_p_smooth), DjFlow.STEADY, 1.0, 0.8, 0.6, 0.7, 1.0, 1.0, 85.0..115.0, 0.0,
        listOf("% romantic songs", "% love songs", "soft % songs", "% unplugged songs"), 6),
    PARTY(tr(R.string.dj_p_party), DjFlow.BUILD, 0.7, 0.55, 1.05, 0.35, 1.35, 0.8, 118.0..138.0, 0.9,
        listOf("% party songs", "% dance songs", "% club songs", "% dj remix songs"), 1),
    RETRO(tr(R.string.dj_p_retro), DjFlow.STEADY, 1.25, 1.05, 0.45, 0.6, 0.85, 0.7, 92.0..118.0, 0.5,
        listOf("90s % songs", "old % songs", "% evergreen songs", "80s % songs"), 5),
    DESI(tr(R.string.dj_p_desi), DjFlow.BUILD, 0.85, 0.8, 0.85, -0.55, 1.15, 1.15, 88.0..108.0, 0.6,
        listOf("% folk songs", "% dhol songs", "desi % songs", "% wedding songs"), 3),
    CHILL(tr(R.string.dj_p_chill), DjFlow.WIND_DOWN, 1.1, 0.9, 0.95, 0.7, 0.9, 1.5, 62.0..88.0, 0.9,
        listOf("% lofi songs", "% sad songs", "relaxing % songs", "% acoustic songs"), 0),
}

/** What DJ mode knows about a song: its key and tempo when they're clear, its loudness, and its artist. */
data class DjTrack(val id: String, val key: MusicKey?, val bpm: Double?, val loudness: Float?, val artist: String?)

/**
 * Orders songs into a DJ set, the way a DJ picks the next record: in a key that blends (the Camelot wheel), at a
 * tempo close enough to beat-match (octave-free, so 85 and 170 BPM sit together), along an energy curve ([DjFlow]),
 * and not the same artist twice running, nor soon after. A greedy pass from the playing song, then the set is worked over while that makes
 * it smoother overall: stretches reversed (2-opt), and single songs lifted out and put where they fit better. Pure, so
 * it's unit-tested.
 */
object DjSequencer {
    /** Tempos up to this far apart (8%) can be beat-matched: cheap. */
    private val TEMPO_MATCH = ln(1.08)
    /** Beyond matching, the gap costs more up to this far apart (25%), the most past it. */
    private val TEMPO_FAR = ln(1.25)
    /** A key that isn't clear: neither a neighbour nor a clash, but nothing to build a blend on either. */
    private const val KEY_UNKNOWN = 0.5
    private const val DEFAULT_BPM = 110.0
    /** As far from a mood's speed as can be told apart (40%). */
    private val PACE_FAR = ln(1.4)

    /**
     * The set's order: [tracks] (not [start], the song before them) arranged to follow on from [start] as smoothly
     * as can be found. [first] (one of [tracks]): that song goes first, and the rest are the set that follows on from it
     * (#374, Shuffle in DJ mode); null, the default, leaves the whole order to the set.
     */
    fun order(start: DjTrack, tracks: List<DjTrack>, flow: DjFlow, first: DjTrack? = null, personality: DjPersonality = DjPersonality.SMOOTH): List<DjTrack> {
        if (first != null && first in tracks) return listOf(first) + order(first, tracks - first, flow, personality = personality)
        if (tracks.size < 2) return tracks
        val energy = energies(listOf(start) + tracks)
        val n = tracks.size
        // What the DJ has been taught about each song after each other one: asked once a pair, as the search looks at them over and over.
        val lessons = Array(n + 1) { a -> DoubleArray(n) { b -> if (a == b + 1) 0.0 else taught(trackOf(start, tracks, a - 1), tracks[b], flow, personality) } }
        // Greedy: each next song is the one that follows best from the last.
        val left = tracks.indices.toMutableList()
        val seq = ArrayList<Int>(n)
        var prev = -1
        while (left.isNotEmpty()) {
            val pos = seq.size + 1
            val pick = left.minBy { i -> step(trackOf(start, tracks, prev), tracks[i], energyOf(energy, prev), energy[i + 1], pos, n, flow, personality, lessons[prev + 1][i]) }
            seq += pick; left.remove(pick); prev = pick
        }
        // 2-opt: reverse any stretch that lowers the whole set's cost, until none does (a few passes at most). A reversed
        // stretch runs the energy backwards, so with a set that builds or winds down it rarely helps: there, one song in
        // the wrong place is what's left, and moving just that one puts it right. Steps
        // count squared, so one clash costs more than a few small compromises: a set is judged by its worst blends.
        var best = total(start, tracks, seq, energy, flow, personality, lessons)
        repeat(6) {
            var improved = false
            for (i in 0 until n - 1) for (j in i + 1 until n) {
                seq.subList(i, j + 1).reverse()
                val c = total(start, tracks, seq, energy, flow, personality, lessons)
                if (c < best - 1e-9) { best = c; improved = true } else seq.subList(i, j + 1).reverse()
            }
            for (i in 0 until n) for (j in 0 until n) if (j != i && j != i - 1 && j != i + 1) {
                val song = seq.removeAt(i)
                seq.add(j, song)
                val c = total(start, tracks, seq, energy, flow, personality, lessons)
                if (c < best - 1e-9) { best = c; improved = true } else { seq.removeAt(j); seq.add(i, song) }
            }
            if (!improved) return seq.map { tracks[it] }
        }
        return seq.map { tracks[it] }
    }

    /**
     * #374: Shuffle with DJ mode on deals a new set. [window] is the stretch of the queue DJ mode orders, as it is now
     * (null: a song it can't place yet, not scanned, or not a song: those stay after the set), following [start]
     * (the song before it; null when unknown). Another song than the window's first leads, picked at random among the
     * better-blending half of those that could follow [start], and the rest are the set that follows on from it
     * ([order] with `first`). Returns the window's new order as indices into it, or null when there's no other order.
     */
    fun newSet(start: DjTrack?, window: List<DjTrack?>, flow: DjFlow, random: java.util.Random, personality: DjPersonality = DjPersonality.SMOOTH): List<Int>? {
        if (window.size < 2) return null
        val known = window.indices.filter { window[it] != null }
        val rest = window.indices.filter { window[it] == null }
        val from = start ?: DjTrack("", null, null, null, null)
        if (known.size < 2) {
            // With no analysis, shuffle freely. With one analysed track, never promote an unanalysed item ahead of it.
            if (known.size == 1) {
                val only = known.single()
                if (only == 0) return null
                return listOf(only) + window.indices.filter { it != only }
            }
            val lead = (1 until window.size).random(kotlin.random.Random(random.nextLong()))
            return listOf(lead) + window.indices.filter { it != lead }
        }
        val tracks = known.map { window[it]!! }
        val energy = energies(listOf(from) + tracks)
        val candidates = known.indices.filter { known[it] != 0 }
            .sortedBy { k -> step(from, tracks[k], energy[0], energy[k + 1], 1, tracks.size, flow, personality, taught(from, tracks[k], flow, personality)) }
        val better = candidates.take(maxOf(1, (candidates.size + 1) / 2))
        val lead = tracks[better[random.nextInt(better.size)]]
        val set = order(from, tracks, flow, first = lead, personality = personality)
        return set.map { t -> known[tracks.indexOf(t)] } + rest
    }

    private fun trackOf(start: DjTrack, tracks: List<DjTrack>, i: Int) = if (i < 0) start else tracks[i]
    private fun energyOf(energy: DoubleArray, i: Int) = energy[i + 1]

    /** What the skill book ([DjTask.SET_ORDER]) says of [b] after [a], as a cost. */
    fun taught(a: DjTrack, b: DjTrack, flow: DjFlow, personality: DjPersonality): Double =
        DjSkillBook.ask(DjTask.SET_ORDER, DjScene(personality, flow, deck(a), deck(b))).cost

    private fun deck(t: DjTrack) = DjDeck(t.bpm, t.key, DjDeck.feel(t.loudness, t.bpm))

    /** The whole set's cost, [seq] following [start] (each step's cost squared). [taught]: [DjSequencer.taught] for each pair, the start first. */
    fun total(start: DjTrack, tracks: List<DjTrack>, seq: List<Int>, energy: DoubleArray, flow: DjFlow, personality: DjPersonality = DjPersonality.SMOOTH, taught: Array<DoubleArray>? = null): Double {
        var sum = 0.0
        var prev = -1
        for ((k, i) in seq.withIndex()) {
            val s = step(trackOf(start, tracks, prev), tracks[i], energyOf(energy, prev), energy[i + 1], k + 1, seq.size, flow, personality, taught?.let { it[prev + 1][i] } ?: 0.0)
            sum += s * s
            // The same voice again two or three songs on is nearly as tiring as twice running.
            val artist = tracks[i].artist
            if (artist != null && personality.wArtist > 0) for (back in 2..3) if (k - back >= 0 && artist.equals(tracks[seq[k - back]].artist, ignoreCase = true)) sum += personality.wArtist * personality.wArtist * if (back == 2) 0.5 else 0.25
            prev = i
        }
        return sum
    }

    /** What going from [a] to [b] costs, [b] being the [pos]th of [n] songs in the set; [taught]: what the DJ's skills add. */
    fun step(a: DjTrack, b: DjTrack, ea: Double, eb: Double, pos: Int, n: Int, flow: DjFlow, personality: DjPersonality = DjPersonality.SMOOTH, taught: Double = 0.0): Double {
        val key = if (a.key?.sure == true && b.key?.sure == true) MusicKey.clash(a.key, b.key) else KEY_UNKNOWN
        val match = TEMPO_MATCH * personality.tempoTolerance
        val far = TEMPO_FAR * personality.tempoTolerance
        val tempo = tempoGap(a.bpm, b.bpm)?.let { g ->
            if (g <= match) 0.5 * g / match else 0.5 + 0.5 * ((g - match) / (far - match)).coerceAtMost(1.0)
        } ?: 0.5
        // Where in the set [b] falls, 0 (first) to 1 (last): the energy curve's target there.
        val p = if (n > 1) (pos - 1).toDouble() / (n - 1) else 0.5
        val energy = when (flow) {
            DjFlow.STEADY -> abs(eb - ea)
            DjFlow.BUILD -> abs(eb - p)
            DjFlow.WIND_DOWN -> abs(eb - (1 - p))
        }
        val artist = if (a.artist != null && a.artist.equals(b.artist, ignoreCase = true)) 1.0 else 0.0
        return personality.wKey * key + personality.wTempo * tempo + personality.wEnergy * energy + personality.wArtist * artist + personality.wPace * paceGap(b.bpm, personality.pace) + taught
    }

    /**
     * How far a song's speed is from a mood's own, 0 (within it) to 1; half when it isn't known. Not octave-free: a lofi song
     * and a dance track twice its speed don't feel the same, however well they'd beat-match.
     */
    fun paceGap(bpm: Double?, pace: ClosedFloatingPointRange<Double>): Double {
        if (bpm == null || !bpm.isFinite() || bpm <= 0) return 0.5
        val gap = if (bpm < pace.start) ln(pace.start / bpm) else if (bpm > pace.endInclusive) ln(bpm / pace.endInclusive) else 0.0
        return (gap / PACE_FAR).coerceAtMost(1.0)
    }

    /** How far apart two tempos are (|ln ratio|), octave-free; null when either is unknown or invalid. */
    fun tempoGap(a: Double?, b: Double?): Double? {
        if (a == null || b == null || !a.isFinite() || !b.isFinite() || a <= 0 || b <= 0) return null
        return listOf(b, b * 2, b / 2).minOf { abs(ln(it / a)) }
    }

    /**
     * Each song's energy within the set, 0 (calmest) to 1 (most intense): its loudness and tempo, ranked among the
     * set's songs (all but the first, the one playing, which is placed among them), so it's relative to the set rather
     * than an absolute scale. Unknown counts as the middle.
     */
    fun energies(tracks: List<DjTrack>): DoubleArray {
        val raw = tracks.map { t ->
            val loud = t.loudness?.takeIf { it.isFinite() }?.toDouble()
            // ~10 BPM counts like 1 dB (a faster song feels more intense at the same loudness).
            val bpm = t.bpm?.takeIf { it.isFinite() && it > 0 } ?: DEFAULT_BPM
            loud?.plus((bpm - DEFAULT_BPM) / 10.0)
        }
        val known = raw.withIndex().drop(1).filter { it.value != null }.sortedBy { it.value }
        val out = DoubleArray(tracks.size) { 0.5 }
        if (known.size < 2) return out
        for ((rank, v) in known.withIndex()) out[v.index] = rank.toDouble() / (known.size - 1)
        raw[0]?.let { first -> out[0] = known.count { it.value!! < first }.toDouble() / known.size }
        return out
    }
}
