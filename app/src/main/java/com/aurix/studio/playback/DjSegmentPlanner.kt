package com.aurix.studio.playback

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * A short, phrase-aligned excerpt selected for DJ playback. Times are relative to the source song.
 *
 * This is an audio-feature estimate, not semantic chorus detection: [score] ranks sections by sustained energy,
 * bass presence and stronger moments. If a reliable beat grid or full-song shape is unavailable, no excerpt is
 * returned and the caller should use its normal playback path rather than guessing.
 */
data class DjSegment(
    val startMs: Long,
    val endMs: Long,
    val score: Double,
) {
    val durationMs: Long get() = endMs - startMs
}

/**
 * Finds an engaging section without simply taking the loudest few seconds. Candidate excerpts are aligned to 16-beat
 * phrases, avoid the quiet intro and detected outro, and are ranked by sustained energy plus bass and peak energy.
 *
 * The planner is deliberately pure. Playback integration can then seek to [DjSegment.startMs] and schedule the
 * existing beat-matched MixEngine transition at [DjSegment.endMs].
 */
object DjSegmentPlanner {
    const val DEFAULT_LENGTH_MS = 75_000L
    const val MIN_LENGTH_MS = 45_000L
    const val MAX_LENGTH_MS = 105_000L
    private const val MIN_PHRASE_GAP_MS = 8_000L
    private const val MIN_VALID_ENERGY = 0.015f

    fun choose(
        shape: SongShape?,
        tempo: Tempo?,
        durationMs: Long,
        lengthMs: Long = DEFAULT_LENGTH_MS,
    ): DjSegment? {
        if (shape == null || shape.seconds < 20 || tempo == null || !tempo.steady || durationMs <= 0) return null
        val length = lengthMs.coerceIn(MIN_LENGTH_MS, MAX_LENGTH_MS).coerceAtMost(durationMs)
        if (length < MIN_LENGTH_MS) return null

        val beatMs = tempo.periodMs.takeIf { it.isFinite() && it > 0 } ?: return null
        val phraseMs = beatMs * MixMoves.PHRASE_BEATS
        if (!phraseMs.isFinite() || phraseMs < MIN_PHRASE_GAP_MS) return null

        val first = tempo.firstSoundMs.coerceAtLeast(0)
        val musicEnd = minOf(
            durationMs,
            tempo.lastSoundMs.takeIf { it > first } ?: durationMs,
            shape.outroStartMs(first, tempo.lastSoundMs).takeIf { it > first } ?: durationMs,
        )
        val earliest = first + phraseMs.roundToLong()
        val latest = musicEnd - length
        if (latest < earliest) return null

        // Candidate starts follow the song's phrase grid, anchored to its first measured beat.
        val firstPhrase = tempo.firstBeatMs + ceil((earliest - tempo.firstBeatMs).toDouble() / phraseMs).toLong() * phraseMs.roundToLong()
        if (firstPhrase > latest) return null

        fun sample(fromMs: Long, toMs: Long): List<Int> {
            val from = (fromMs / 1000).toInt().coerceIn(0, shape.seconds)
            val to = ceil(toMs / 1000.0).toInt().coerceIn(from, shape.seconds)
            return (from until to).toList()
        }

        fun median(values: List<Float>): Double {
            if (values.isEmpty()) return 0.0
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid].toDouble()
        }

        var best: DjSegment? = null
        var start = firstPhrase
        while (start <= latest) {
            val indices = sample(start, start + length)
            val energies = indices.map { shape.energy[it].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f }
            val bass = indices.map { shape.bass[it].takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f }
            if (energies.isNotEmpty() && energies.maxOrNull()!! >= MIN_VALID_ENERGY) {
                val sortedEnergy = energies.sorted()
                val upper = sortedEnergy[(sortedEnergy.size * 0.8).toInt().coerceIn(0, sortedEnergy.lastIndex)]
                val score = 0.65 * median(energies) + 0.20 * median(bass) + 0.15 * upper
                if (best == null || score > best.score) best = DjSegment(start, start + length, score)
            }
            start += phraseMs.roundToLong().coerceAtLeast(1L)
        }
        return best
    }

    /**
     * Builds an excerpt around a known best-part marker (YouTube's Most Replayed curve or a chorus from synced lyrics).
     * The marker is kept inside the excerpt; its beginning is moved back to a 16-beat phrase boundary.
     */
    fun aroundBestPart(
        bestPartMs: Long?,
        tempo: Tempo?,
        durationMs: Long,
        lengthMs: Long = DEFAULT_LENGTH_MS,
    ): DjSegment? {
        if (bestPartMs == null || bestPartMs < 0 || durationMs <= 0 || tempo == null || !tempo.steady) return null
        val beatMs = tempo.periodMs.takeIf { it.isFinite() && it > 0 } ?: return null
        val phraseMs = (beatMs * MixMoves.PHRASE_BEATS)
            .takeIf { it.isFinite() && it >= MIN_PHRASE_GAP_MS && it <= Long.MAX_VALUE.toDouble() } ?: return null
        val length = lengthMs.coerceIn(MIN_LENGTH_MS, MAX_LENGTH_MS).coerceAtMost(durationMs)
        if (length < MIN_LENGTH_MS) return null

        val first = tempo.firstSoundMs.coerceAtLeast(0)
        val musicEnd = minOf(durationMs, tempo.lastSoundMs.takeIf { it > first } ?: durationMs)
        // A best-part marker is source metadata, not a hint to clamp to the nearest audible sample.
        // Reject stale/out-of-range markers, including a marker exactly at the exclusive track end.
        if (first >= musicEnd || bestPartMs < first || bestPartMs >= musicEnd) return null
        val marker = bestPartMs
        val phraseLength = phraseMs.roundToLong()
        if (phraseLength <= 0 || phraseLength > musicEnd - first) return null

        val desired = maxOf(first + phraseLength, marker - length / 3)
        val anchor = tempo.firstBeatMs.toDouble()
        val phraseIndex = ceil((desired - anchor) / phraseMs)
        val alignedStart = anchor + phraseIndex * phraseMs
        if (!alignedStart.isFinite() || alignedStart < Long.MIN_VALUE.toDouble() || alignedStart > Long.MAX_VALUE.toDouble()) return null
        var start = alignedStart.toLong()

        // A late marker may need the excerpt pulled back from the end, still on the same phrase grid.
        val latest = musicEnd - length
        if (start > latest) {
            val latestPhrase = floor((latest - anchor) / phraseMs)
            val pulledBackStart = anchor + latestPhrase * phraseMs
            if (!pulledBackStart.isFinite() || pulledBackStart < Long.MIN_VALUE.toDouble() || pulledBackStart > Long.MAX_VALUE.toDouble()) return null
            start = pulledBackStart.toLong()
        }

        // Keep end exclusive: a marker at endMs belongs to the following section, not this excerpt.
        if (start < first + phraseLength || start > latest) return null
        val end = start + length
        if (marker !in start until end) return null
        return DjSegment(start, end, 1.0)
    }
}
