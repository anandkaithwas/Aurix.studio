package com.aurix.studio.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DjOpenerTest {
    @Test
    fun theFirstSongOfASetOpensOnItsIntroAndTheRestAtTheirExcerpts() {
        val o = DjOpener()
        o.djOn(null)
        assertTrue(o.started("a"))
        assertTrue("asked again for the same start", o.started("a"))
        assertFalse(o.started("b"))
        assertFalse(o.started("c"))
    }

    @Test
    fun theSongThereWhenTheDjIsTurnedOnOpensTheSet() {
        val o = DjOpener()
        o.djOn("a")
        assertTrue(o.started("a"))
        assertFalse(o.started("b"))
    }

    @Test
    fun theSongStartedJustBeforeTheDjCameOnStillOpens() {
        // Start on the AI DJ's page: the queue is set (song "a" starts), then the AI DJ is turned on.
        val o = DjOpener()
        o.djOn("a")
        assertTrue(o.started("a"))
    }

    @Test
    fun theOpenerComingRoundAgainComesInAtItsExcerpt() {
        val o = DjOpener()
        o.djOn(null)
        o.started("a")
        o.started("b")
        assertFalse(o.started("a"))
    }

    @Test
    fun aNewSetAfterTurningTheDjOffAndOnHasItsOwnOpener() {
        val o = DjOpener()
        o.djOn(null)
        o.started("a")
        o.started("b")
        o.djOff()
        o.djOn(null)
        assertTrue(o.started("c"))
        assertFalse(o.started("d"))
    }
}
