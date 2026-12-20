package com.aurix.studio.playback.mashup

import com.aurix.studio.playback.MusicKey
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** What's known of a song for putting it with another. Anything may be missing (null): not read yet, or not clear. */
data class SongFacts(
    val bpm: Double? = null, val key: MusicKey? = null, /** 0 calm – 1 energetic. */ val energy: Float? = null,
    val genre: String? = null, val language: String? = null, /** Lowercase names. */ val artists: Set<String> = emptySet(),
)

/** How two songs' speeds go together: as they are, brought together, or too far apart (they take turns). */
enum class BeatFit { SAME, MEETS, APART }

/** How their keys do: as they are, with a small move, or not really. */
enum class KeyFit { SAME, MOVED, DIFFERENT }

/**
 * How well two songs would make a mashup, from the same rules the mashup is then made by ([MashupPlan]): so "the speeds
 * meet" here is layered there. [score] is 0–100; [known] how much of it rests on something read rather than a middle guess.
 */
data class MashupMatch(
    val score: Int, val known: Double, val beat: BeatFit?, val key: KeyFit?,
    val sameGenre: Boolean, val sameLanguage: Boolean, val sameArtist: Boolean, val sameEnergy: Boolean,
) {
    enum class Grade { GREAT, GOOD, ROUGH, UNREAD }

    /** In a word. Unread until the beat or the key has been: the rest alone doesn't say how it would sound. */
    val grade: Grade get() = when {
        beat == null && key == null -> Grade.UNREAD
        beat == BeatFit.APART || score < 50 -> Grade.ROUGH
        score >= 75 -> Grade.GREAT
        else -> Grade.GOOD
    }

    companion object {
        private const val BEAT = 0.30
        private const val KEY = 0.20
        private const val GENRE = 0.15
        private const val LANGUAGE = 0.15
        private const val STYLE = 0.10
        private const val ENERGY = 0.10
        /** What something unread counts as: neither for nor against, a little under a fair match. */
        private const val UNREAD = 0.45
        /** The furthest apart two speeds can be and still be laid over each other: each meets the other half way. */
        private val FURTHEST = 2 * ln(1 + MashupPlan.MOST_STRETCH)

        /** [similar]: how near the top YouTube Music puts the second song among those like the first (1: first; 0: not at all). */
        fun of(a: SongFacts, b: SongFacts, similar: Double = 0.0): MashupMatch {
            var sum = 0.0
            var known = 0.0
            fun add(weight: Double, fit: Double?) { sum += weight * (fit ?: UNREAD); if (fit != null) known += weight }

            val gap = if (a.bpm != null && b.bpm != null && a.bpm > 0 && b.bpm > 0) listOf(b.bpm, b.bpm * 2, b.bpm / 2).minOf { abs(ln(it / a.bpm)) } else null
            add(BEAT, gap?.let { g -> (1 - (g / FURTHEST) * (g / FURTHEST)).coerceAtLeast(0.0) })
            val beat = gap?.let { if (it <= 0.02) BeatFit.SAME else if (it <= FURTHEST) BeatFit.MEETS else BeatFit.APART }

            val ka = a.key?.takeIf { it.sure }; val kb = b.key?.takeIf { it.sure }
            val moved = if (ka != null && kb != null) MashupPlan.keys(ka, kb) else null
            val clash = moved?.let { (x, y) -> MusicKey.clash(ka!!.shifted(x), kb!!.shifted(y)) }
            val steps = moved?.let { abs(it.first) + abs(it.second) } ?: 0
            add(KEY, clash?.let { (1 - it) * (1 - 0.08 * steps) })
            val key = clash?.let { if (it > 0.5) KeyFit.DIFFERENT else if (steps == 0) KeyFit.SAME else KeyFit.MOVED }

            val genre = if (a.genre != null && b.genre != null) a.genre == b.genre else null
            add(GENRE, genre?.let { if (it) 1.0 else 0.2 })
            val language = if (a.language != null && b.language != null) a.language == b.language else null
            add(LANGUAGE, language?.let { if (it) 1.0 else 0.3 })
            val artist = a.artists.any { it in b.artists }
            add(STYLE, maxOf(similar, if (artist) 0.8 else 0.0).coerceIn(0.0, 1.0).takeIf { it > 0 })
            val energy = if (a.energy != null && b.energy != null) abs(a.energy - b.energy) else null
            add(ENERGY, energy?.let { (1 - 1.6 * it).coerceAtLeast(0.0) })
            return MashupMatch((sum * 100).roundToInt(), known, beat, key, genre == true, language == true, artist, energy != null && energy <= 0.2)
        }

        /** [songs] with the best match first; as they came where they're equal. */
        fun <T> ranked(songs: List<T>, match: (T) -> MashupMatch): List<Pair<T, MashupMatch>> =
            songs.map { it to match(it) }.sortedByDescending { (_, m) -> m.score + if (m.beat == BeatFit.APART) -25 else 0 }
    }
}
