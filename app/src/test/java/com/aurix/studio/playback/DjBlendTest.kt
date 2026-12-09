package com.aurix.studio.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DjBlendTest {
    @Test fun djModeEnablesItsOwnTransitionsWhenNormalCrossfadeIsOff() {
        assertTrue(DjBlend.enabled(mixOn = false, dj = true))
    }

    @Test fun normalPlaybackStillRespectsCrossfadeSwitch() {
        assertFalse(DjBlend.enabled(mixOn = false, dj = false))
        assertTrue(DjBlend.enabled(mixOn = true, dj = false))
    }

    @Test fun djAutomixDoesNotDependOnNormalAutomixPreference() {
        assertTrue(DjBlend.automixEnabled(mixOn = false, automix = false, dj = true))
    }

    @Test fun normalAutomixStillRequiresCrossfadeAndAutomix() {
        assertFalse(DjBlend.automixEnabled(mixOn = false, automix = true, dj = false))
        assertFalse(DjBlend.automixEnabled(mixOn = true, automix = false, dj = false))
        assertTrue(DjBlend.automixEnabled(mixOn = true, automix = true, dj = false))
    }
}