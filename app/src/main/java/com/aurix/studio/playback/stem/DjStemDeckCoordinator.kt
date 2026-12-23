package com.aurix.studio.playback.stem

import android.content.Context
import android.net.Uri
import com.aurix.studio.data.model.Song
import com.aurix.studio.playback.sing.Sing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Prepares identity-bound live stem decks for the current DJ queue pair.
 *
 * Preparation is deliberately opportunistic: Sing supplies the separated vocals and the app's
 * offline-audio resolver supplies the exact audio copy. If either is unavailable, no deck pair is
 * installed and MixEngine continues through its ordinary transition path.
 */
class DjStemDeckCoordinator(
    private val context: Context,
    private val cacheDir: File,
    private val sing: Sing,
    private val outputRate: () -> Int,
    private val audioOnPhone: (String, File) -> Uri?,
    private val currentSongId: () -> String?,
    private val currentPositionMs: () -> Long,
    private val djActive: () -> Boolean,
    private val install: (String, String, PcmDeckBuffer, PcmDeckBuffer) -> Boolean,
    private val detach: () -> Unit,
    private val scope: CoroutineScope,
) : AutoCloseable {
    private data class OwnedDeck(val songId: String, val deck: LiveStemDeck)

    private val lock = Any()
    private var deckA: OwnedDeck? = null
    private var deckB: OwnedDeck? = null
    private var attachedPair: Pair<String, String>? = null
    private var preparingPair: Pair<String, String>? = null
    private var preparation: Job? = null
    private var generation = 0L
    private var failedPair: Pair<String, String>? = null
    private var retryAfterMs = 0L
    private var closed = false

    /** Request preparation without blocking playback or the MixEngine loop. */
    fun preparePair(outgoing: Song, incoming: Song) {
        if (!djActive() || outgoing.id == incoming.id || !sing.canSing(outgoing) || !sing.canSing(incoming)) return
        val pair = outgoing.id to incoming.id
        synchronized(lock) {
            if (closed || preparingPair == pair) return
            val configuredRate = outputRate()
            val activePairStillCompatible = attachedPair == pair &&
                configuredRate > 0 &&
                deckA?.deck?.buffer?.sampleRate == configuredRate &&
                deckB?.deck?.buffer?.sampleRate == configuredRate
            if (activePairStillCompatible) return
            if (failedPair == pair && System.currentTimeMillis() < retryAfterMs) return
            if (attachedPair == pair && !activePairStillCompatible) {
                detach()
                attachedPair = null
                deckA?.deck?.close()
                deckB?.deck?.close()
                deckA = null
                deckB = null
            }
            generation++
            val requestGeneration = generation
            preparation?.cancel()
            preparingPair = pair

            // A stale incoming deck must never make MixEngine reject an otherwise valid ordinary blend.
            if (attachedPair != null && attachedPair != pair) {
                detach()
                attachedPair = null
                deckB?.deck?.close()
                deckB = null
                if (deckA?.songId != outgoing.id) {
                    deckA?.deck?.close()
                    deckA = null
                }
            }

            preparation = scope.launch {
                var createdA: OwnedDeck? = null
                var createdB: OwnedDeck? = null
                var installed = false
                try {
                    val rate = awaitOutputRate()
                    if (rate <= 0) return@launch
                    currentCoroutineContext().ensureActive()

                    val reusableA = synchronized(lock) { deckA?.takeIf { it.songId == outgoing.id } }
                    val a = reusableA ?: createDeck(outgoing, rate)?.also { createdA = it } ?: return@launch
                    val b = createDeck(incoming, rate)?.also { createdB = it } ?: return@launch

                    currentCoroutineContext().ensureActive()
                    if (!djActive() || currentSongId() != outgoing.id) return@launch

                    // Deck A follows the real outgoing playhead; deck B is cued later by MixEngine's
                    // actual transition plan, not guessed here.
                    a.deck.buffer.seekTo((currentPositionMs().coerceAtLeast(0L) * rate / 1000L))
                    b.deck.buffer.seekTo(0L)

                    withContext(Dispatchers.Main.immediate) {
                        synchronized(lock) {
                            if (closed || generation != requestGeneration || !djActive() || currentSongId() != outgoing.id) {
                                return@synchronized
                            }
                            if (!install(outgoing.id, incoming.id, a.deck.buffer, b.deck.buffer)) {
                                return@synchronized
                            }
                            val oldA = deckA
                            val oldB = deckB
                            deckA = a
                            deckB = b
                            attachedPair = pair
                            failedPair = null
                            retryAfterMs = 0L
                            if (oldA !== a) oldA?.deck?.close()
                            if (oldB !== b) oldB?.deck?.close()
                            createdA = null
                            createdB = null
                            installed = true
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Throwable) {
                    // A missing cache entry, unsupported decoder or failed separation is not a playback failure.
                } finally {
                    createdA?.deck?.close()
                    createdB?.deck?.close()
                    synchronized(lock) {
                        if (generation == requestGeneration) {
                            if (!installed && preparingPair == pair) {
                                failedPair = pair
                                retryAfterMs = System.currentTimeMillis() + RETRY_BACKOFF_MS
                            }
                            preparingPair = null
                            preparation = null
                        }
                    }
                }
            }
        }
    }

    /** Called after MixEngine has promoted deck B in the output processor. */
    fun promoteIncoming(songId: String) {
        synchronized(lock) {
            if (deckB?.songId != songId) return
            val oldA = deckA
            deckA = deckB
            deckB = null
            attachedPair = null
            if (oldA !== deckA) oldA?.deck?.close()
        }
    }

    /** Detach stale audio and release both owned deck resources. */
    fun clear() {
        synchronized(lock) {
            generation++
            preparation?.cancel()
            preparation = null
            preparingPair = null
            if (attachedPair != null) detach()
            attachedPair = null
            deckA?.deck?.close()
            deckB?.deck?.close()
            deckA = null
            deckB = null
        }
    }

    private suspend fun awaitOutputRate(): Int {
        repeat(60) {
            currentCoroutineContext().ensureActive()
            outputRate().takeIf { it > 0 }?.let { return it }
            delay(100L)
        }
        return 0
    }

    private suspend fun createDeck(song: Song, rate: Int): OwnedDeck? {
        currentCoroutineContext().ensureActive()
        val vocals = sing.vocalsFor(song) ?: return null
        val safeId = song.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val sourceCopy = File(cacheDir, "dj_stem_source_${safeId}_${System.nanoTime()}.tmp")
        val pcmCopy = File(cacheDir, "dj_stem_pcm_${safeId}_${System.nanoTime()}.pcm")
        val uri = try {
            withContext(Dispatchers.IO) { audioOnPhone(song.id, sourceCopy) }
        } catch (t: Throwable) {
            vocals.close()
            sourceCopy.delete()
            throw t
        } ?: run {
            vocals.close()
            sourceCopy.delete()
            return null
        }

        return try {
            val live = LiveStemDeckFactory.create(
                context = context,
                uri = uri,
                vocals = vocals,
                outputRate = rate,
                pcmCacheFile = pcmCopy,
            )
            OwnedDeck(song.id, live)
        } finally {
            // audioOnPhone copies cached remote audio here; local content URIs leave this file unused.
            sourceCopy.delete()
        }
    }

    companion object {
        /** Avoid repeatedly running neural separation when a pair is unavailable or cannot be decoded. */
        private const val RETRY_BACKOFF_MS = 30_000L
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
        }
        clear()
    }
}
