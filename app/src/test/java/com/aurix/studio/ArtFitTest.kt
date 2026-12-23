package com.aurix.studio

import com.aurix.studio.data.ArtFit
import com.aurix.studio.data.model.hiRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers fetched no bigger than they're shown ([com.aurix.studio.data.FitArtInterceptor]). */
class ArtFitTest {
    private val cover = hiRes("https://lh3.googleusercontent.com/abc-DEF_1=w60-h60-l90-rj", 462)!!

    @Test fun aSmallCoverIsFetchedSmall() {
        assertEquals("https://lh3.googleusercontent.com/abc-DEF_1=w120-h120-l90-rj", ArtFit.url(cover, 99))
        assertEquals("https://lh3.googleusercontent.com/abc-DEF_1=w226-h226-l90-rj", ArtFit.url(cover, 121))
    }

    /** Never fewer pixels than are shown, and never more than were asked for. */
    @Test fun itIsNeverBlurredNorMadeBigger() {
        for (px in 1..1200) {
            val size = ArtFit.url(cover, px)?.substringAfter("=w")?.substringBefore("-")?.toInt() ?: continue
            assertTrue("$px shown from $size", size in px until 462)
        }
        assertNull(ArtFit.url(cover, 462))
        assertNull(ArtFit.url(cover, 2000))
    }

    @Test fun otherPicturesAreLeftAlone() {
        assertNull(ArtFit.url("https://i.ytimg.com/vi/abc/hqdefault.jpg", 50))
        assertNull(ArtFit.url("https://lh3.googleusercontent.com/banner=w1440-h600-p-l90-rj", 50))
        assertNull(ArtFit.url("https://example.com/a.jpg", 50))
        assertEquals(emptyList<String>(), ArtFit.others("https://example.com/a.jpg", "https://example.com/a.jpg"))
    }

    /** Offline, a cover kept in any size is still shown. */
    @Test fun withoutAConnectionAnySizeWillDo() {
        val asked = ArtFit.url(cover, 99)!!
        val others = ArtFit.others(cover, asked)
        assertEquals(cover, others.first())
        assertTrue(asked !in others && others.size == others.distinct().size)
        assertTrue(others.any { "=w544-h544-l90-rj" in it })
    }
}
