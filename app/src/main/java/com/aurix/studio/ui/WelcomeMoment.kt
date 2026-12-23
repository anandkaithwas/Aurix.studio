package com.aurix.studio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The app's own colors from its mark: cyan through green. */
private val MARK = listOf(Color(0xFF00E5FF), Color(0xFF19EDC3), Color(0xFF3BF974))

/** The launch screen's color ("splash_bg"), so Android's own launch screen runs into this one. */
private val GROUND = Color(0xFF0B0A12)

private const val WORD_MS = 420
private const val BETWEEN_WORDS_MS = 140L
private const val LOGO_AFTER_MS = 320L
private const val HOLD_MS = 900L
private val LOGO = 208.dp
private const val LEAVE_MS = 320

/**
 * "Welcome to Aurix.Studio." as the app opens: the words rise one after another, the app's logo grows in under them, and it
 * all fades into Home, which loads behind it all the while. A tap (or Back) goes straight there. [still], with motion reduced
 * (Lite mode reduces it too), the words just show for a moment.
 *
 * The words move whole, never letter by letter: Hindi, Arabic and others join their letters. Drawn inside the app's own
 * theme, so there is only ever one of those.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WelcomeMoment(still: Boolean, onDone: () -> Unit) {
    val message = tr(R.string.welcome_message)
    val words = remember(message) { message.split(' ').filter { it.isNotBlank() } }
    val scope = rememberCoroutineScope()
    val mark = remember { Animatable(if (still) 1f else 0f) }
    val shown = remember(words) { words.map { Animatable(if (still) 1f else 0f) } }
    val page = remember { Animatable(1f) }
    var leaving by remember { mutableStateOf(false) }

    fun leave() {
        if (leaving) return
        leaving = true
        scope.launch {
            page.animateTo(0f, tween(if (still) 0 else LEAVE_MS, easing = LinearEasing))
            onDone()
        }
    }

    LaunchedEffect(words) {
        if (!still) {
            val logo = launch { delay(LOGO_AFTER_MS); mark.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
            shown.map { word ->
                val job = launch { word.animateTo(1f, tween(WORD_MS, easing = FastOutSlowInEasing)) }
                delay(BETWEEN_WORDS_MS)
                job
            }.forEach { it.join() }
            logo.join()
        }
        delay(HOLD_MS)
        leave()
    }
    BackHandler(enabled = !leaving) { leave() }

    Box(
        Modifier.fillMaxSize().testTag(WELCOME_TAG).graphicsLayer { alpha = page.value }.background(GROUND)
            .clickable(remember { MutableInteractionSource() }, indication = null) { leave() }
            .clearAndSetSemantics { contentDescription = message; liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.75f
            drawCircle(Brush.radialGradient(listOf(MARK[0].copy(alpha = 0.16f * mark.value), Color.Transparent), center, r), r, center)
            val low = Offset(size.width * 0.8f, size.height * 0.75f)
            drawCircle(Brush.radialGradient(listOf(MARK[2].copy(alpha = 0.10f * mark.value), Color.Transparent), low, r), r, low)
        }
        Column(Modifier.padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                words.forEachIndexed { i, word ->
                    val brand = word.contains(BRAND)
                    Text(
                        buildAnnotatedString {
                            withStyle(if (brand) SpanStyle(Brush.linearGradient(MARK), fontWeight = FontWeight.SemiBold) else SpanStyle(Color.White)) { append(word) }
                        },
                        Modifier.graphicsLayer {
                            val v = shown[i].value
                            alpha = v
                            translationY = (1f - v) * 18.dp.toPx()
                        },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
            }
            // The mark's own drawing has a quarter of empty room around it: that's the space between it and the words.
            Image(
                painterResource(R.drawable.ic_launcher_foreground), null,
                Modifier.size(LOGO).graphicsLayer {
                    alpha = mark.value
                    val s = 0.82f + 0.18f * mark.value
                    scaleX = s; scaleY = s
                },
            )
        }
    }
}

private const val BRAND = "Aurix"
internal const val WELCOME_TAG = "welcome:moment"
