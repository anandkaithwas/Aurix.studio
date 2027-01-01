package com.aurix.studio

import com.aurix.studio.data.db.PlayEventEntity
import com.aurix.studio.data.db.toEntity
import com.aurix.studio.data.foryou.LocalRadio
import com.aurix.studio.data.foryou.ReleaseRadar
import com.aurix.studio.data.innertube.SearchFilter
import com.aurix.studio.data.model.SongItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * "Because you played" and "Playlists for you" made by the app itself from real answers, for someone who listened to five
 * songs in the four languages. Prints what came, to read by eye. Live.
 */
@Category(LiveNetwork::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BecauseLiveTest {
    private val made = lazy { AppContainer(RuntimeEnvironment.getApplication()) }
    private val c by made

    @After fun close() = made.closeAfterTest()

    @Test fun realShelves() = runBlocking {
        org.robolectric.shadows.ShadowLog.stream = System.out
        val cm = RuntimeEnvironment.getApplication().getSystemService(android.net.ConnectivityManager::class.java)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance().also { org.robolectric.Shadows.shadowOf(it).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        org.robolectric.Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        assertTrue("the test's phone is online", c.network.isOnline())
        c.languages.start()
        val played = listOf("Kesariya Arijit Singh", "Lover Diljit Dosanjh", "Lollipop Lagelu Pawan Singh", "52 Gaj Ka Daman Renuka Panwar", "Raataan Lambiyan Jubin Nautiyal").map { q ->
            c.ytm.search(q, SearchFilter.SONGS).items.filterIsInstance<SongItem>().first().song
        }
        val now = System.currentTimeMillis()
        c.db.songs().upsertAll(played.map { it.toEntity() })
        played.forEachIndexed { i, s -> repeat(3) { c.db.plays().insert(PlayEventEntity(songId = s.id, timestamp = now - (i + 1) * 3_600_000L - it * 86_400_000L, playedMs = s.durationSec.coerceAtLeast(120) * 1000L)) } }
        println("[live] Deezer beside Arijit Singh: " + runCatching { ReleaseRadar.Deezer.similar(c.http, "Arijit Singh") })
        withTimeout(120_000) { c.because.refresh() }
        val shelves = withTimeout(10_000) { c.because.shelves.first { it.isNotEmpty() } }
        shelves.forEach { m ->
            println("[live] Because you played ${m.title}: ${m.songs.size}")
            m.songs.forEach { println("[live]   ${it.title} - ${it.artistText}") }
        }
        assertEquals("the last one played comes first", "${com.aurix.studio.data.foryou.BecauseRules.short(played[0].title)} · ${played[0].primaryArtist}", shelves.first().title)
        val all = shelves.flatMap { it.songs }
        assertEquals("no song twice", all.size, all.distinctBy { LocalRadio.sameSong(it) }.size)
        assertTrue("none played already", all.none { s -> played.any { it.id == s.id } })
        withTimeout(60_000) { c.because.refreshPlaylists() }
        println("[live] Playlists for you: ${c.because.playlists.value.size}")
        c.because.playlists.value.forEach { println("[live]   ${it.title} - ${it.subtitle}") }
        assertTrue(c.because.playlists.value.size >= 3)
    }
}
