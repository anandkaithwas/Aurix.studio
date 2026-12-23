package com.aurix.studio.playback

import com.aurix.studio.data.prefs.CrossfadeCurve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * AURIX's native two-deck gain envelope.
 *
 * The input is normalized transition progress (0..1). The returned pair is (incoming, outgoing).
 * This is deliberately a pure function: playback, preview rendering and tests can share one definition.
 *
 * Legacy curve preferences are mapped here so existing users keep their selected sound while the actual
 * gain law is owned by AURIX. Custom saved transitions and Automix move scripts remain separate.
 */
internal object AurixBlendEnvelope {
    enum class Character { BALANCED, SOFT, PUNCH, LINEAR }

    fun gains(progress: Float, legacy: CrossfadeCurve): Pair<Float, Float> =
        gains(progress, when (legacy) {
            CrossfadeCurve.EQUAL_POWER -> Character.BALANCED
            CrossfadeCurve.LINEAR -> Character.LINEAR
            CrossfadeCurve.S_CURVE -> Character.SOFT
            CrossfadeCurve.DJ_CUT -> Character.PUNCH
        })

    fun gains(progress: Float, character: Character): Pair<Float, Float> {
        val x = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
        return when (character) {
            Character.BALANCED -> {
                // Quintic time-warp keeps the equal-power law quiet at both ends and smooth at the handover.
                val t = smootherStep(x)
                equalPower(t)
            }
            Character.SOFT -> {
                // A restrained amplitude exchange for material where a pronounced centre overlap feels busy.
                val t = smootherStep(x)
                t to (1f - t)
            }
            Character.PUNCH -> {
                // Hold each deck near its own level, then make a decisive but smooth centre exchange.
                val t = smootherStep(((x - PUNCH_START) / (PUNCH_END - PUNCH_START)).coerceIn(0f, 1f))
                equalPower(t)
            }
            Character.LINEAR -> x to (1f - x)
        }
    }

    private fun equalPower(progress: Float): Pair<Float, Float> {
        val angle = (progress * PI / 2.0)
        return sin(angle).toFloat().coerceIn(0f, 1f) to cos(angle).toFloat().coerceIn(0f, 1f)
    }

    private fun smootherStep(x: Float): Float = x * x * x * (x * (x * 6f - 15f) + 10f)

    private const val PUNCH_START = 0.36f
    private const val PUNCH_END = 0.64f
}
