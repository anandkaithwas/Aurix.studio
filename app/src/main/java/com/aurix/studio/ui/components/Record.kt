package com.aurix.studio.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import kotlin.math.min

/** A record's label, as a share of its width. */
const val RECORD_LABEL = 0.46f

/** One turn in 3 s: calmer to look at than a real 33⅓. */
private const val DEGREES_A_SECOND = 120f

/**
 * A record with [cover] for its label (a bare platter's dark one while null, or [label] drawn on it). While [turning] it spins, easing up to speed
 * and running down as a platter does; still with Reduce motion. Only its label's layer turns and the light on the grooves
 * stays where the lamp is, so a frame costs a transform, not a redraw.
 */
@Composable
fun Record(cover: String?, turning: Boolean, modifier: Modifier = Modifier, label: (@Composable () -> Unit)? = null) {
    val still = LocalUi.current.reduceMotion
    val angle = remember { mutableFloatStateOf(0f) }
    val speed = remember { FloatArray(1) }
    val spin = turning && !still
    LaunchedEffect(spin) {
        if (!spin && speed[0] < 0.5f) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
            last = now
            speed[0] += ((if (spin) DEGREES_A_SECOND else 0f) - speed[0]) * min(1f, dt * if (spin) 2.4f else 1.4f)
            angle.floatValue = (angle.floatValue + speed[0] * dt) % 360f
            if (!spin && speed[0] < 0.5f) { speed[0] = 0f; break }
        }
    }
    Box(
        modifier.drawWithCache {
            val r = size.minDimension / 2
            val groove = Stroke(0.7.dp.toPx())
            val light = Brush.linearGradient(
                0.28f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.20f), 0.72f to Color.Transparent,
                start = Offset.Zero, end = Offset(size.width, size.height),
            )
            onDrawBehind {
                drawCircle(Studio.VINYL, r)
                for (i in 0 until 12) drawCircle(Color.White.copy(alpha = if (i % 4 == 0) 0.12f else 0.06f), r * (0.51f + 0.037f * i), style = groove)
                drawCircle(light, r)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize(RECORD_LABEL).graphicsLayer { rotationZ = angle.floatValue }.clip(CircleShape).background(Studio.KEY_LIT)) {
            label?.invoke()
            if (cover != null) Artwork(cover, Modifier.fillMaxSize(), CircleShape, size = 400)
        }
        Box(Modifier.size(7.dp).background(Studio.INK, CircleShape))
    }
}
