package com.aurix.studio.ui.tour

import com.aurix.studio.R
import com.aurix.studio.tr
import com.aurix.studio.trp
import android.content.Context
import com.aurix.studio.ui.components.tickWhileShown
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aurix.studio.BuildConfig
import com.aurix.studio.data.Notifications
import com.aurix.studio.ui.components.AurixButton
import com.aurix.studio.ui.components.AurixOutlinedButton
import com.aurix.studio.ui.components.AurixTextButton
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.Studio
import com.aurix.studio.ui.theme.onStudio
import com.aurix.studio.ui.theme.AurixIcons
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * What What's new shows: an opening page, then [steps] (the newest release's cards), the last of them ending with the
 * line "And [more] more things since you last looked" when older releases were skipped (it opens the Guide).
 * [welcome]: someone from before tours ("Welcome to the new Prism"). [start] is the page it opens at (0, the opening;
 * after a "Show me", the card after the one it came from).
 */
class TourPlan(val welcome: Boolean, val steps: List<TourStep>, val more: Int = 0, val start: Int = 0) {
    val pages: Int get() = steps.size + 1

    /** The same, opening at [page]. */
    fun at(page: Int) = TourPlan(welcome, steps, more, page.coerceIn(0, pages - 1))
}

/**
 * What's new for someone who last saw the tour at [seen] (1.8.8, plan-tour.md §3 C, D7): the newest release's cards,
 * the cards of any older release since folded into [TourPlan.more]. Null when there's nothing new, and for a new
 * install ([seen] 0, not [returning]): that gets First steps, never the history. Someone from before tours ([seen] 0,
 * [returning]) gets the newest release's cards and the Guide line too, not every page.
 */
fun whatsNewPlan(seen: Int, returning: Boolean): TourPlan? {
    if (seen == 0 && !returning) return null
    val after = Tour.stepsAfter(seen)
    if (after.isEmpty()) return null
    val newest = after.maxOf { it.since }
    val cards = after.filter { it.since == newest && it.kind == TourStep.Kind.PLAIN }
    if (cards.isEmpty()) return null
    return TourPlan(welcome = seen == 0, steps = cards, more = after.size - cards.size)
}

/** What's new to show now, if any ([whatsNewPlan] for the tour last seen). */
fun pendingTour(context: Context, returning: Boolean): TourPlan? = whatsNewPlan(Tour.seenVersion(context), returning)

/**
 * After What's new's "Show me" (1.8.8): the cards to come back to, and the page the person was on. The chip "Back to
 * what's new" ([BackToWhatsNew]) is shown while this is set.
 */
object WhatsNewReturn {
    class Pending internal constructor(val plan: TourPlan, internal val from: String?, internal val run: CoachRun?, val hasMore: Boolean = true)

    var pending by mutableStateOf<Pending?>(null)
        private set

    internal fun arm(plan: TourPlan, from: String?, run: CoachRun?, hasMore: Boolean = true) { pending = Pending(plan, from, run, hasMore) }

    fun clear() { pending = null }
}

const val WHATS_NEW_BACK_TAG = "whatsNew:back"
const val WHATS_NEW_MORE_TAG = "whatsNew:more"
const val WHATS_NEW_SHOW_ME_TAG = "whatsNew:showMe"

/**
 * What's new's "Show me" for [step] on [page] of [plan]: the tour steps aside (seen, as before), the place opens with
 * the coach's hole on the control when the card names one ([TourStep.coach]; not on a TV), else as it always did, and
 * the chip back to the next card is armed. [here] is the page showing now (to return to).
 */
internal fun whatsNewShowMe(plan: TourPlan, page: Int, step: TourStep, here: String?, tv: Boolean, open: (String) -> Unit) {
    val route = step.showMe ?: return
    val coach = step.coach
    val run = if (coach != null && !tv) {
        Coach.start(
            listOf(CoachStep(coach.anchor, coach.caption, coach.done, prep = { setPlayerOpen(false); go(route); if (coach.openPlayer) setPlayerOpen(true) })),
            label = tr(R.string.whats_new),
        )
    } else null
    if (run == null) open(route)
    WhatsNewReturn.arm(plan.at(page + 1), here, run, hasMore = page + 1 < plan.pages)
}

/**
 * The chip "Back to what's new", top left, after a "Show me": it puts back the page the person was on and opens What's
 * new at the next card ([onReturn]). When the person presses Back to return to [Pending.from] with more cards left
 * (I105), What's new reopens at the next card automatically. Nothing is drawn (or watched) otherwise.
 */
@Composable
fun BackToWhatsNew(modifier: Modifier = Modifier, onReturn: (TourPlan) -> Unit) {
    val p = WhatsNewReturn.pending ?: return
    val nav = com.aurix.studio.ui.LocalNavigator.current.nav
    val entry by nav.currentBackStackEntryAsState()
    var left by remember(p) { mutableStateOf(false) }
    LaunchedEffect(p, entry?.id) {
        val id = entry?.id ?: return@LaunchedEffect
        if (id != p.from) left = true else if (left) {
            WhatsNewReturn.clear()
            p.run?.let { if (Coach.run === it) Coach.skip() }
            if (p.hasMore) onReturn(p.plan)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 8.dp, start = 12.dp)
                .shadow(8.dp, CircleShape).clip(CircleShape).background(scheme.primaryContainer)
                .clickable {
                    WhatsNewReturn.clear()
                    p.run?.let { if (Coach.run === it) Coach.skip() }
                    if (p.from != null && nav.currentBackStack.value.any { it.id == p.from }) {
                        while (nav.currentBackStackEntry?.id != p.from && nav.popBackStack()) Unit
                    }
                    onReturn(p.plan)
                }
                .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp).testTag(WHATS_NEW_BACK_TAG),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AurixIcons.ArrowBack, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr(R.string.back_to_whats_new), color = scheme.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * #539: What's new and the coach ignore a tap on their Skip this soon after they appear. No one reads and taps that fast;
 * the tools some phones run to tap past splash ads (any button with 跳过 in it) do, the moment a screen appears.
 */
const val SKIP_GUARD_MS = 800L

/** #539: what the tours did, in the diagnostics (when they're on) and in the system log a diagnostics file carries. */
internal object TourLog {
    fun log(line: String) {
        android.util.Log.i("AurixTour", line)
        com.aurix.studio.playback.AudioDiagnostics.log("tour", line)
    }
}

/** How What's new closed (#539: said in the diagnostics). */
internal enum class WhatsNewClose { SKIP, DONE, BACK, SHOW_ME, GUIDE }

/** How long ago [at] ([android.os.SystemClock.elapsedRealtime]) was, as "0.3 s". */
internal fun secondsSince(at: Long): String =
    "%.1f s".format(java.util.Locale.US, (android.os.SystemClock.elapsedRealtime() - at) / 1000f)

/**
 * What's new: a page at a time over the app, swiped or stepped through with Next, skippable at any point. Finishing or
 * skipping it marks it seen for this version ([Tour.markSeen]). "Show me" opens the place (the coach's hole on the
 * control when the card names one) with a chip back to the next card; the "more things" line opens the Guide.
 */
@Composable
fun TourOverlay(plan: TourPlan, onOpen: (String) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val pages = plan.pages
    val pager = rememberPagerState(initialPage = plan.start) { pages }
    val scope = rememberCoroutineScope()
    val nav = com.aurix.studio.ui.LocalNavigator.current
    val tv = remember { com.aurix.studio.ui.tv.TvDevice.isTv(context) }
    // #539: why it closed, and after how long, goes in the diagnostics; Skip does nothing in its first moment.
    val openedAt = remember { android.os.SystemClock.elapsedRealtime() }
    var skipReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(SKIP_GUARD_MS); skipReady = true }
    fun finish(why: WhatsNewClose) {
        TourLog.log("What's new closed: ${why.name.lowercase()}, after ${secondsSince(openedAt)}")
        Tour.markSeen(context); onDone()
    }
    fun skip() {
        if (!skipReady) { TourLog.log("What's new: a tap on Skip ${secondsSince(openedAt)} after it opened was ignored"); return }
        finish(WhatsNewClose.SKIP)
    }
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else finish(WhatsNewClose.BACK) }
    val shown by animateFloatAsState(1f, tween(320), label = "tourIn")

    val lamp = Studio.lamp(MaterialTheme.colorScheme.primary)
    MaterialTheme(MaterialTheme.colorScheme.onStudio(), typography = MaterialTheme.typography) {
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown }.background(ROOM)
            // Taps on the app behind do nothing while the tour is up.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxSize().graphicsLayer { alpha = 1f - offset * 0.6f; val s = 1f - offset * 0.06f; scaleX = s; scaleY = s },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    if (page == 0) Opening(plan)
                    else StepPage(
                        plan.steps[page - 1], page, current = pager.settledPage == page,
                        more = if (page == pages - 1) plan.more else 0,
                        onShowMe = {
                            val step = plan.steps[page - 1]
                            val here = nav.nav.currentBackStackEntry?.id
                            finish(WhatsNewClose.SHOW_ME)
                            whatsNewShowMe(plan, page, step, here, tv, onOpen)
                        },
                        onMore = { finish(WhatsNewClose.GUIDE); onOpen(com.aurix.studio.ui.Routes.GUIDE) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (pager.currentPage == 0) "" else tr(R.string.of_2, pager.currentPage, pages - 1),
                    color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                AurixTextButton(onClick = ::skip, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), shape = CircleShape) { Text(tr(R.string.skip_tour), color = Color.White) }
            }
            }
            Lamps(pages, pager.currentPage, lamp, Modifier.padding(horizontal = 24.dp).padding(top = 8.dp).widthIn(max = 460.dp).fillMaxWidth().align(Alignment.CenterHorizontally))
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (pager.currentPage > 0) AurixTextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) {
                        Text(tr(R.string.back), color = Color.White.copy(alpha = 0.8f))
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    val last = pager.currentPage == pages - 1
                    AurixButton(onClick = { if (last) finish(WhatsNewClose.DONE) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                        Text(if (last) tr(R.string.done) else if (pager.currentPage == 0) tr(R.string.start) else tr(R.string.widget_next))
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun Opening(plan: TourPlan) {
    // A new install gets First steps, never this pager (plan-tour.md §3 B).
    val (title, body) = when {
        !plan.welcome -> tr(R.string.what_s_new_in_aurix, BuildConfig.VERSION_NAME) to
            trp(R.plurals.n_things_to_know, plan.steps.size)
        else -> tr(R.string.welcome_to_the_new_aurix) to tr(R.string.aurix_is_redrawn_from_the_ground, BuildConfig.VERSION_NAME)
    }
    PageColumn(head = { com.aurix.studio.ui.TwoStages(it) }) {
        Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(12.dp))
        Text(body, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        Text(tr(R.string.whats_new_in_the_guide), color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StepPage(step: TourStep, page: Int, current: Boolean, more: Int, onShowMe: () -> Unit, onMore: () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    // One side's light, then the other's.
    val lamp = if (page % 2 == 1) Studio.lamp(accent) else Studio.secondLamp(accent)
    PageColumn(head = { Spotlight(step.icon, step.extras, lamp, it) }) {
        Text(step.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(10.dp))
        Text(step.body, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (step.points.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            val ui = LocalUi.current
            Column(Modifier.fillMaxWidth().clip(ui.card).background(Studio.PANEL).border(1.dp, Studio.EDGE, ui.card).padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                step.points.forEach { p ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 8.dp).size(width = 14.dp, height = 4.dp).clip(CircleShape).background(lamp))
                        Spacer(Modifier.width(12.dp))
                        Text(p, color = Studio.INK, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (step.kind == TourStep.Kind.NOTIFICATIONS) {
            Spacer(Modifier.height(22.dp))
            var allowed by remember { mutableStateOf(Notifications.allowed(context)) }
            // After Android's prompt answers, look again (it shows over the app, and Prism resumes under it).
            val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(lifecycle) { lifecycle.tickWhileShown(700) { allowed = Notifications.allowed(context) } }
            if (allowed) Text(tr(R.string.notifications_are_on), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
            else if (Build.VERSION.SDK_INT >= 33) AurixOutlinedButton(onClick = {
                context.getSharedPreferences("prompts", Context.MODE_PRIVATE).edit().putBoolean("notifications_asked", true).apply()
                c.notificationPrompt?.invoke()
            }) { Text(tr(R.string.allow_notifications), color = Color.White) }
            else Text(tr(R.string.turn_them_on_in_android_s), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
        }
        if (step.showMe != null) {
            Spacer(Modifier.height(18.dp))
            AurixOutlinedButton(onClick = onShowMe, modifier = Modifier.testTag(WHATS_NEW_SHOW_ME_TAG)) { Text(tr(R.string.show_me), color = Color.White) }
        }
        // 1.8.7.6: the release's last card may end with one quiet line to support Prism (once per release).
        if (step.support) {
            Spacer(Modifier.height(18.dp))
            com.aurix.studio.ui.support.SupportWhatsNewLine(step.since, current)
        }
        // 1.8.8: the older releases skipped, folded into one line that opens the Guide (plan-tour.md D7).
        if (more > 0) {
            Spacer(Modifier.height(14.dp))
            AurixTextButton(onClick = onMore, modifier = Modifier.testTag(WHATS_NEW_MORE_TAG)) {
                Text(trp(R.plurals.n_more_things_since, more), color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
            }
        }
    }
}

/** A page: its picture from side to side, cut by the slash, then a phone's width of words; it scrolls if a small screen needs it. */
@Composable
private fun PageColumn(head: @Composable (Modifier) -> Unit, content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val high = (maxHeight * 0.40f).coerceIn(150.dp, 320.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        head(Modifier.fillMaxWidth().height(high).clip(HEAD))
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/** The room behind the stages, as on the first screen. */
private val ROOM = Color(0xFF0B171C)

/** A head's lower edge climbs as the slash does. */
private val HEAD = GenericShape { size, _ -> moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height * 0.88f); lineTo(0f, size.height); close() }

/** What a card is about in the stage's lights: its icon on a disc, and on keys beside it what else it covers. */
@Composable
private fun Spotlight(icon: ImageVector, extras: List<ImageVector>, lamp: Color, modifier: Modifier) {
    val light = remember(lamp) { com.aurix.studio.ui.StageLight(lamp, 14f) }
    val ui = LocalUi.current
    Box(modifier.background(light.body), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.54f)
            val far = size.width
            drawRect(Brush.radialGradient(listOf(light.hot, light.body, light.deep), c, size.width * 0.75f))
            val beams = Path()
            for (i in 0 until 16) {
                val a = Math.toRadians(i * 22.5 + 8).toFloat(); val w = Math.toRadians(if (i % 2 == 0) 6.5 else 3.0).toFloat()
                beams.moveTo(c.x, c.y); beams.lineTo(c.x + far * cos(a - w), c.y + far * sin(a - w)); beams.lineTo(c.x + far * cos(a + w), c.y + far * sin(a + w)); beams.close()
            }
            drawPath(beams, Brush.radialGradient(listOf(light.glow.copy(alpha = 0.7f), light.glow.copy(alpha = 0f)), c, size.width * 0.62f))
            for (i in 1..3) drawCircle(Color.White.copy(alpha = 0.32f - 0.08f * i), (60 + 20 * i).dp.toPx(), c, style = Stroke((3.2f - 0.6f * i).dp.toPx()))
        }
        Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(112.dp).clip(CircleShape).background(Studio.VINYL), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(52.dp)) }
            if (extras.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                extras.take(3).forEach { Box(Modifier.size(44.dp).clip(ui.key).background(Color.White), contentAlignment = Alignment.Center) { Icon(it, null, tint = light.deep, modifier = Modifier.size(23.dp)) } }
            }
        }
    }
}
