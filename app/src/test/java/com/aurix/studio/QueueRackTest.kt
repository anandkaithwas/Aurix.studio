package com.aurix.studio

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.HistoryShuffleOrder
import com.aurix.studio.playback.QueueKind
import com.aurix.studio.playback.QueueRack
import com.aurix.studio.playback.QueueSource
import com.aurix.studio.playback.RackRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The Queue Rack on the real [com.aurix.studio.playback.PlayerConnection]: what's moved on from is kept whole, and comes back so. */
@RunWith(RobolectricTestRunner::class)
class QueueRackTest {
    private val app get() = ApplicationProvider.getApplicationContext<PrismApp>()
    private val c get() = app.container
    private lateinit var player: ExoPlayer

    private fun songs(n: Int, prefix: String) = (0 until n).map { Song("$prefix$it", "Song $prefix$it") }
    private fun list(id: String) = QueueSource(QueueKind.PLAYLIST, "List $id", originId = id)
    private fun rows(until: (List<RackRow>) -> Boolean): List<RackRow> = runBlocking { withTimeout(10_000) { c.queueRack.rows.first(until) } }
    private val ids get() = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }

    @Before fun setUp() {
        File(app.filesDir, "queues").deleteRecursively()
        runBlocking { c.settings.editNow { it.clear() } }
        runBlocking { withTimeout(10_000) { c.settings.flow.first { !it.behavior.keepShuffle } } }
        player = ExoPlayer.Builder(app).build()
        player.setShuffleOrder(HistoryShuffleOrder(IntArray(0)) { player.currentMediaItemIndex })
        c.player.testPlayer = player
    }
    @After fun tearDown() { c.player.testPlayer = null; player.release() }

    @Test fun aQueueMovedOnFromComesBackWhereItWasLeft() {
        c.player.playQueue(songs(6, "a"), 2, list("A"))
        player.seekTo(2, 61_000)
        c.player.playQueue(songs(4, "b"), 0, list("B"))
        val a = rows { it.size == 1 }.single()
        assertEquals("List A", a.title); assertEquals(6, a.count); assertEquals(2, a.index); assertEquals(61_000L, a.positionMs); assertEquals("Song a2", a.song)
        player.seekTo(3, 5_000)

        assertTrue(runBlocking { c.player.playFromRack(a.id) })
        assertEquals(songs(6, "a").map { it.id }, ids)
        assertEquals("a2", player.currentMediaItem?.mediaId); assertEquals(61_000L, player.currentPosition)
        assertEquals("its own list again, so its page shows it's playing", "A", c.queue.source.value.originId)
        val b = rows { r -> r.singleOrNull()?.title == "List B" }.single()
        assertEquals("and the other took its place", 3, b.index)
    }

    @Test fun shuffleAndRepeatComeBackInTheSameOrder() {
        c.player.playQueue(songs(8, "a"), 0, list("A"), shuffle = true)
        player.repeatMode = Player.REPEAT_MODE_ALL
        val order = player.shuffleOrder.let { so -> generateSequence(so.firstIndex) { i -> so.getNextIndex(i).takeIf { it >= 0 } }.toList() }
        c.player.playQueue(songs(3, "b"), 0, list("B"))
        player.repeatMode = Player.REPEAT_MODE_OFF
        assertTrue(runBlocking { c.player.playFromRack(rows { it.size == 1 }.single().id) })
        assertTrue(player.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
        assertEquals(order, player.shuffleOrder.let { so -> generateSequence(so.firstIndex) { i -> so.getNextIndex(i).takeIf { it >= 0 } }.toList() })
    }

    @Test fun theSameListIsKeptOnceAndASongTappedByItselfIsNot() {
        c.player.playQueue(songs(5, "a"), 0, list("A"))
        c.player.playQueue(songs(5, "b"), 0, list("B"))
        rows { it.size == 1 }
        c.player.playQueue(songs(5, "a"), 4, list("A"))
        rows { it.size == 2 }
        c.player.playQueue(songs(5, "c"), 0, list("C"))
        val r = rows { l -> l.size == 2 && l.first().title == "List A" }
        assertEquals("the newer place", 4, r.first().index)
        c.player.playSingle(Song("x", "X")); rows { it.size == 3 }
        player.addMediaItem(player.getMediaItemAt(0).buildUpon().setMediaId("y").build())
        c.player.playQueue(songs(5, "d"), 0, list("D"))
        Thread.sleep(500)
        assertEquals("what Autoplay adds to one song isn't a queue", 3, c.queueRack.rows.value.size)
    }

    @Test fun theStoreKeepsTheNewestAndSurvivesARestartAndABrokenFile() {
        val dir = File(app.filesDir, "queues")
        for (i in 0 until QueueRack.MOST + 4) c.player.playQueue(songs(3, "l${i}_"), 0, list("L$i"))
        val kept = rows { it.size == QueueRack.MOST && it.first().title == "List L${QueueRack.MOST + 2}" }
        dir.resolve("5.json").writeText("{ not a queue")
        val again = QueueRack(dir, CoroutineScope(Dispatchers.Default))
        assertEquals(kept.map { it.id }, runBlocking { withTimeout(10_000) { again.rows.first { it.isNotEmpty() } } }.map { it.id })
        assertFalse("a file that can't be read is let go of", dir.resolve("5.json").exists())
        again.remove(kept.first().id)
        assertEquals(QueueRack.MOST - 1, runBlocking { withTimeout(10_000) { again.rows.first { it.size < QueueRack.MOST } } }.size)
    }
}
