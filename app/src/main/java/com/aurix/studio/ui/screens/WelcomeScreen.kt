package com.aurix.studio.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.ui.components.Record
import com.aurix.studio.ui.theme.LocalIsDark
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.StatusBarIcons
import com.aurix.studio.ui.theme.Studio

/** The studio with its lights down: what the record lies on. */
private val ROOM = Color(0xFF0B171C)

/** Shorter than this there's no room for the record above the buttons (a phone on its side). */
private val ROOM_FOR_A_RECORD = 520.dp

/**
 * The first screen of a new install: a record turning, the app's name, and two ways on. Signing in comes first and is
 * the lit key; everything else the app can do is found inside, not listed here. Dark whatever the theme.
 */
@Composable
fun WelcomeScreen(onSignIn: () -> Unit, onAccount: () -> Unit, onSkip: () -> Unit) {
    StatusBarIcons(lightBar = false)
    LightNavigationIcons()
    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    BoxWithConstraints(Modifier.fillMaxSize().background(ROOM)) {
        val tall = maxHeight
        val wide = maxWidth
        // It scrolls: with large text the buttons went off the bottom and new listeners couldn't go on. When it doesn't
        // fit it opens at the buttons; the record is a swipe away.
        val scroll = rememberScrollState()
        LaunchedEffect(scroll.maxValue) { if (scroll.maxValue > 0 && scroll.value == 0) scroll.scrollTo(scroll.maxValue) }
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).heightIn(min = tall).testTag("welcome"),
            verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tall >= ROOM_FOR_A_RECORD) Turntable(wide, tall * 0.50f, lamp) else Spacer(Modifier.statusBarsPadding().height(8.dp))
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 20.dp)) {
                Text(tr(R.string.app_name), color = Studio.INK, style = MaterialTheme.typography.displayMedium)
                Text(tr(R.string.your_music_refracted), Modifier.padding(top = 4.dp, bottom = 28.dp), color = Studio.QUIET, style = MaterialTheme.typography.titleMedium)
                WelcomeKey(tr(R.string.sign_in_with_google), lamp, Studio.inkOn(lamp), onSignIn)
                WelcomeKey(tr(R.string.welcome_go_on), Studio.KEY, Studio.INK, onSkip, Modifier.padding(top = 10.dp))
                Links(onAccount, rememberRestoreFlow())
            }
        }
    }
}

/** The record, partly off the top and the side, turning; fading into the room below it. */
@Composable
private fun Turntable(wide: Dp, high: Dp, lamp: Color) {
    val across = minOf(wide * 0.96f, high * 1.14f)
    Box(Modifier.fillMaxWidth().height(high).clipToBounds().clearAndSetSemantics { }, contentAlignment = Alignment.TopCenter) {
        Box(Modifier.offset(x = wide * 0.14f, y = -across * 0.12f).requiredSize(across).border(5.dp, lamp, CircleShape).padding(9.dp)) {
            Record(cover = null, turning = true, Modifier.fillMaxSize()) {
                // The app's own mark for the label: its launcher picture keeps a wide margin, so it's drawn larger.
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize().scale(1.35f))
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to ROOM)))
    }
}

/** A way on: a full-width key whose words wrap rather than being cut. */
@Composable
private fun WelcomeKey(text: String, fill: Color, ink: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(LocalUi.current.tile).background(fill).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
}

/** The two rarer ways: an account kept on this phone, and a backup from another one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Links(onAccount: () -> Unit, onRestore: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for ((text, act) in listOf(tr(R.string.prism_account) to onAccount, tr(R.string.restore_from_a_backup) to onRestore)) Box(
            Modifier.heightIn(min = 48.dp).clip(LocalUi.current.key).clickable(role = Role.Button, onClick = act).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Text(text, color = Studio.QUIET, style = MaterialTheme.typography.labelLarge) }
    }
}

/** Light icons on the navigation bar while this dark page is up, and the theme's again after it. */
@Composable
private fun LightNavigationIcons() {
    val view = LocalView.current
    val window = (view.context as? android.app.Activity)?.window ?: return
    val themeDark = LocalIsDark.current
    DisposableEffect(window, themeDark) {
        val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
        // After this frame's other effects: the app sets the theme's own icons in one of them.
        view.post { bars.isAppearanceLightNavigationBars = false }
        onDispose { bars.isAppearanceLightNavigationBars = !themeDark }
    }
}
