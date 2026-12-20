package com.aurix.studio

import android.app.Application
import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.ThemeMode
import com.aurix.studio.ui.theme.SpectrumPresets
import com.aurix.studio.ui.theme.ThemeSet
import com.aurix.studio.ui.theme.ThemeShuffle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ThemeShuffleTest {
    private var clock = 0L
    private fun shuffle() = ThemeShuffle(RuntimeEnvironment.getApplication(), now = { clock })

    @Test fun everyOpeningHasOtherColorsThanTheLast() {
        var last = shuffle().look.value
        repeat(30) { val now = shuffle().look.value; assertNotEquals(last, now); last = now }
        val s = shuffle()
        val before = s.look.value
        s.left(); clock += ThemeShuffle.A_MOMENT_MS; s.opened()
        assertNotEquals(before, s.look.value)
    }

    @Test fun aMomentAwayKeepsThem() {
        val s = shuffle()
        val before = s.look.value
        s.opened(); s.left(); clock += 5_000; s.opened()
        assertEquals(before, s.look.value)
    }

    @Test fun switchedOffItIsTheListenersOwnAndStaysOff() {
        val s = shuffle()
        s.setOn(false)
        assertNull(s.look.value)
        assertNull(shuffle().look.value)
        s.setOn(true)
        assertTrue(s.look.value != null)
    }

    @Test fun onlyTheColorsChange() {
        val own = AppSettings(themeMode = ThemeMode.LIGHT, accent = 0xFF123456.toInt(), textScale = 1.2f)
        assertEquals(own, ThemeShuffle.wear(own, null))
        for (set in ThemeSet.entries) {
            val worn = ThemeShuffle.wear(own, set)
            assertEquals(ThemeMode.LIGHT, worn.themeMode)
            assertEquals(1.2f, worn.textScale)
            assertEquals(set.accent, worn.accent)
            assertTrue(set.light, SpectrumPresets.all.any { it.key == set.light && it.season == null })
        }
    }
}
