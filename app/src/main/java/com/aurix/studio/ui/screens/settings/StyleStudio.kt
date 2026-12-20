package com.aurix.studio.ui.screens.settings

import androidx.compose.foundation.background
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
import com.aurix.studio.ui.theme.PrismIcons
import com.aurix.studio.ui.theme.Studio

/** Style Studio's key among the root's entries (it's a page of pages, not one of the map's). */
const val STYLE_STUDIO = "style_studio"

/** Everything about how the app looks, in one place: the map's first group, apart from the rest of Settings. */
val stylePages: List<SettingsPageId> get() = SettingsPageId.entries.filter { it.group == SettingsRootGroup.MAKE_IT_YOURS }

/**
 * Style Studio: the Vibes and the six desks, each with what it's for and how it stands. Opened from its one entry on
 * the Settings root, so that how the app looks isn't mixed in with how it works.
 */
@Composable
fun StyleStudioScreen(bottomPadding: Dp, showBack: Boolean = true) {
    val nav = LocalNavigator.current
    com.aurix.studio.ui.screens.StoredSettings {
        StyleStudioContent(bottomPadding, LocalAppSettings.current, LocalIsDark.current, showBack) { nav.go(Routes.settings(it.key)) }
    }
}

@Composable
internal fun StyleStudioContent(bottomPadding: Dp, settings: AppSettings, dark: Boolean, showBack: Boolean, onBack: (() -> Unit)? = null, onOpen: (SettingsPageId) -> Unit) {
    SettingsPageScaffold(tr(R.string.style_studio), bottomPadding, showBack = showBack, onBack = onBack) {
        item("desks") {
            SettingsGroup(null) { stylePages.forEach { p -> DeskRow(p, p.value(settings, dark)) { onOpen(p) } } }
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
        Modifier.fillMaxWidth().then(HairlineInset(16.dp + 42.dp + 14.dp)).testTag(SettingsTags.ROW_LINK)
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
        Icon(PrismIcons.ChevronRight, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
    }
}
