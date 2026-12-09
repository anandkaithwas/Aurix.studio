package com.aurix.studio.data.canvas

import com.aurix.studio.data.prefs.AppSettings
import com.aurix.studio.data.prefs.CanvasPrefs
import com.aurix.studio.data.prefs.ImmersiveCanvasSource
import com.aurix.studio.data.prefs.ImmersiveCanvasSource.COVER
import com.aurix.studio.data.prefs.ImmersiveCanvasSource.SAME
import com.aurix.studio.data.prefs.ImmersiveCanvasSource.VIDEO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** #596 (1.8.8.5): Immersive mode's "Canvas source", the player's by default, falling back to it where the song lacks the kind. */
class ImmersiveCanvasTest {
    private val cover = CanvasArtwork("https://motion/cover.mp4")
    private val loop = CanvasArtwork("clip:v", clip = VideoClip("v", 10_000, 15_000, 720))

    @Test fun eachArtworkIsItsKind() {
        assertEquals(COVER, canvasKind(cover))
        assertEquals(VIDEO, canvasKind(loop))
    }

    @Test fun sameAsThePlayerChangesNothing() {
        for (player in listOf(null, cover, loop)) for (chosen in listOf(null, cover, spotify, loop)) {
            assertSame(player, immersiveCanvas(SAME, player, chosen))
            assertFalse(immersiveLooksUp(SAME, player))
        }
        assertEquals("as Prism comes", SAME, AppSettings().behavior.canvas.immersiveSource)
    }

    @Test fun theChosenKindShowsWhereTheSongHasIt() {
        assertSame("a loop over the player's animated cover", loop, immersiveCanvas(VIDEO, cover, loop))
        assertSame("the player had none", loop, immersiveCanvas(VIDEO, null, loop))
    }

    @Test fun withoutTheChosenKindThePlayersShows() {
        assertSame(cover, immersiveCanvas(VIDEO, cover, null))
        assertNull("nothing at all", immersiveCanvas(COVER, null, null))
    }

    @Test fun nothingIsLookedUpWhenThePlayersIsAlreadyThatKind() {
        assertFalse(immersiveLooksUp(COVER, cover))
        assertSame(cover, immersiveCanvas(COVER, cover, null))
        assertTrue(immersiveLooksUp(COVER, loop))
        assertTrue(immersiveLooksUp(VIDEO, null))
    }

    @Test fun onlyAKindWhoseSwitchIsOnIsLookedUp() {
        val asComes = AppSettings()
        fun with(prefs: CanvasPrefs) = asComes.copy(behavior = asComes.behavior.copy(canvas = prefs))
        assertFalse(immersiveKindOn(SAME, asComes))
        assertTrue("animated covers come on", immersiveKindOn(COVER, asComes))
        assertFalse("animated covers off", immersiveKindOn(COVER, with(CanvasPrefs(covers = false))))
        assertFalse("loops from videos come off", immersiveKindOn(VIDEO, asComes))
        assertTrue(immersiveKindOn(VIDEO, with(CanvasPrefs(useVideos = true))))
        assertFalse("Canvas off as a whole", immersiveKindOn(VIDEO, with(CanvasPrefs(useVideos = true, enabled = false))))
        assertEquals(3, ImmersiveCanvasSource.entries.size)
    }
}
