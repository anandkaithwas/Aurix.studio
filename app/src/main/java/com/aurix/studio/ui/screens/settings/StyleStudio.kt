package com.aurix.studio.ui.screens.settings

import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import com.aurix.studio.ui.theme.LocalContainer
import com.aurix.studio.ui.screens.VibeSleeve
import com.aurix.studio.ui.screens.LookPhones
import com.aurix.studio.data.looks.Seasons
import com.aurix.studio.data.looks.BuiltInLooks
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurix.studio.R
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.tr
import com.aurix.studio.ui.LocalNavigator
import com.aurix.studio.ui.Routes
import com.aurix.studio.ui.theme.LocalAppSettings
import com.aurix.studio.ui.theme.LocalIsDark
import com.aurix.studio.ui.theme.LocalUi
import com.aurix.studio.ui.theme.AurixIcons
import com.aurix.studio.ui.theme.Studio

/** Style Studio's key among the root's entries (it's a page of pages, not one of the map's). */
const val STYLE_STUDIO = "style_studio"

/** Everything about how the app looks, in one place: the map's first group, apart from the rest of Settings. */
val stylePages: List<SettingsPageId> get() = SettingsPageId.entries.filter { it.group == SettingsRootGroup.STUDIO }

/** For tests: Style Studio's rack of Vibes, and one of them on it. */
internal const val VIBE_RACK_TAG = "settings:studio:rack"

/**
 * Style Studio: what the app is wearing now with the rack of Vibes to change it by a tap, then the desks, each with what
 * it's for and how it stands. Opened from its one entry on the Settings root, so that how the app looks isn't mixed in
 * with how it works.
 */
@Composable
fun StyleStudioScreen(bottomPadding: Dp, showBack: Boolean = true) {
    val nav = LocalNavigator.current
    com.aurix.studio.ui.screens.StoredSettings {
        StyleStudioContent(bottomPadding, LocalAppSettings.current, LocalIsDark.current, showBack, rack = { VibeRack() }) { nav.go(Routes.settings(it.key)) }
    }
}

@Composable
internal fun StyleStudioContent(
    bottomPadding: Dp, settings: AppSettings, dark: Boolean, showBack: Boolean, onBack: (() -> Unit)? = null,
    rack: (@Composable () -> Unit)? = null, onOpen: (SettingsPageId) -> Unit,
) {
    SettingsPageScaffold(tr(R.string.style_studio), bottomPadding, showBack = showBack, onBack = onBack) {
        if (rack != null) item("rack") { rack() }
        item("desks") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stylePages.forEach { p -> DeskRow(p, p.value(settings, dark)) { onOpen(p) } }
            }
        }
    }
}

/**
 * The rack: a studio panel, dark on light pages too, with the Vibe worn now on three small phones (Home, the player, the
 * lyrics) and every other one's sleeve beside it, swiped through. A tap wears it at once; the bar's Undo takes it off.
 */
@Composable
internal fun VibeRack() {
    val c = LocalContainer.current
    val app = LocalAppSettings.current
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    val mine by c.looks.mine.collectAsState()
    val current by c.looks.currentId.collectAsState()
    val today = remember { Seasons.today() }
    val vibes = remember(mine, today, current) { BuiltInLooks.all.filter { Seasons.shown(it.id, today) || it.id == current } + mine }
    val now = vibes.firstOrNull { it.id == current }
    // The one worn is in sight when the page opens.
    val list = rememberLazyListState(vibes.indexOfFirst { it.id == current }.coerceAtLeast(0))
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(ui.card).background(Studio.PANEL).padding(vertical = 16.dp).testTag(VIBE_RACK_TAG)) {
        Text(
            now?.let { tr(R.string.you_re_on, it.name) } ?: tr(R.string.you_re_on_your_own_mix), Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.titleLarge, color = Studio.INK,
        )
        Spacer(Modifier.height(14.dp))
        LookPhones(app, 88.dp, Modifier.align(Alignment.CenterHorizontally), gap = 12.dp)
        Spacer(Modifier.height(16.dp))
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(vibes, key = { it.id }) { look ->
                val on = look.id == current
                val s = remember(look, app) { c.looks.preview(look) }
                Column(Modifier.width(148.dp)) {
                    VibeSleeve(
                        look, s,
                        Modifier.fillMaxWidth().height(132.dp).clip(ui.tile)
                            .border(if (on) 2.dp else 1.dp, if (on) Studio.lamp(MaterialTheme.colorScheme.primary) else Studio.KEY_LIT, ui.tile)
                            .selectable(on, role = Role.RadioButton) { if (!on) scope.launch { c.looks.apply(look) } },
                    )
                    // The lamp under the one worn.
                    Box(
                        Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).size(width = 28.dp, height = 4.dp).clip(RoundedCornerShape(50))
                            .background(if (on) Studio.lamp(MaterialTheme.colorScheme.primary) else Studio.LED_OFF),
                    )
                }
            }
        }
    }
}

/** A desk: its name, in plain words what's on it, and how it stands now ([value]). */
@Composable
private fun DeskRow(page: SettingsPageId, value: String, onClick: () -> Unit) {
    val ui = LocalUi.current
    val scheme = MaterialTheme.colorScheme
    val lines = if (LocalDensity.current.fontScale >= 1.3f) Int.MAX_VALUE else 1
    Row(
        Modifier.fillMaxWidth().clip(ui.tile).background(scheme.surfaceContainerHigh).testTag(SettingsTags.ROW_LINK)
            .semantics { settingsRowValue = value; settingsRowChanged = false; settingsRootEntry = page.key }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = ui.gap(76.dp).coerceAtLeast(56.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A key of the studio's equipment, its sign lit.
        Box(Modifier.size(42.dp).clip(ui.key).background(Studio.PANEL), contentAlignment = Alignment.Center) {
            Icon(page.icon, null, Modifier.size(22.dp), tint = Studio.lamp(scheme.primary))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(page.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            Text(page.plain, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface.copy(alpha = 0.8f), maxLines = lines, overflow = TextOverflow.Ellipsis)
            if (value.isNotBlank()) Text(value, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface.copy(alpha = 0.65f), maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Icon(AurixIcons.ChevronRight, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
    }
}
