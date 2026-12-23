package com.aurix.studio.playback.djintelligence

import com.aurix.studio.playback.MusicKey

/**
 * Converts a Camelot wheel label back to the native MusicKey representation.
 * The result is round-trip checked against MusicKey.camelot to prevent wheel drift.
 */
internal fun musicKeyFromCamelot(value: String?, confidence: Double): MusicKey? {
    val match = value?.let { Regex("^(1[0-2]|[1-9])([AB])$").matchEntire(it) } ?: return null
    if (!confidence.isFinite() || confidence !in 0.0..1.0) return null
    val number = match.groupValues[1].toInt()
    val minor = match.groupValues[2] == "A"
    val tonic = Math.floorMod((number - 1) * 7 - (if (minor) 3 else 0) - 1, 12)
    return MusicKey(tonic, minor, confidence.toFloat()).takeIf { it.camelot == value }
}
