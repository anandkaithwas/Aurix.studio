package com.aurix.studio.data.looks

import com.aurix.studio.R
import com.aurix.studio.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** One Look in the Vibe Crate's index (themes/index.json in Aurix.Studio's GitHub repository). */
@Serializable
data class GalleryEntry(
    val id: String,
    val name: String,
    /** Who made it (their GitHub name); empty for Aurix.Studio's own. */
    val by: String = "",
    val note: String = "",
    /** The Look as a code (`PRISMLOOK1:…`): every entry has one, so its card can be drawn without a download. */
    val code: String,
    /** A `.aurixlook` file beside the index, for a Look with its own photos or font; downloaded only when it's used. */
    val file: String? = null,
)

@Serializable
private data class GalleryIndex(val format: Int = 1, val edition: Int = 0, val looks: List<GalleryEntry> = emptyList())

/** A gallery Look: its entry, and the Look its code makes (checked like any shared Look). */
data class GalleryLook(val entry: GalleryEntry, val look: Look)

/**
 * The Vibe Crate: more Vibes than the app's own nine, by Aurix.Studio and by listeners (themes/, by pull request, each one
 * looked at before it's added). The list comes with the app ([packed], assets/looks/crate.json), so it's there offline
 * and nothing is asked of anyone; only Refresh asks GitHub for a newer one, which sees a download and nothing else.
 * Each Look is checked exactly as a shared one is.
 */
class LookGallery(private val http: OkHttpClient, private val dir: File, private val kinds: () -> Map<String, Char>, private val packed: () -> String) {
    private val file get() = File(dir, "crate.json")
    @Volatile private var cached: List<GalleryLook>? = null

    /** The crate's Looks. [refresh] asks GitHub first, and throws when that fails (what was there stays). */
    suspend fun looks(refresh: Boolean = false): List<GalleryLook> = withContext(Dispatchers.IO) {
        if (!refresh) cached?.let { return@withContext it }
        if (refresh) {
            val text = get("$RAW/index.json", MAX_INDEX)
            parse(text, kinds()) // only a readable index replaces the one kept
            dir.mkdirs()
            file.writeText(text)
        }
        val kept = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
        parse(newer(packed(), kept), kinds()).also { cached = it }
    }

    /** [g]'s whole Look: from its code, or its .aurixlook file (with photos and font) when it has one. */
    suspend fun fetch(g: GalleryLook, store: LookStore): Look = withContext(Dispatchers.IO) {
        val name = g.entry.file ?: return@withContext g.look
        val bytes = getBytes("$RAW/$name", LookStore.MAX_FILE + 64 * 1024)
        store.readFile(bytes.inputStream()).copy(name = g.look.name, note = g.look.note)
    }

    private fun get(url: String, max: Long): String = getBytes(url, max).decodeToString()

    private fun getBytes(url: String, max: Long): ByteArray =
        http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException(tr(R.string.github_answered_http, resp.code))
            val body = resp.body
            if (body.contentLength() > max) throw IOException(tr(R.string.that_s_too_big_for_a))
            val out = java.io.ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > max) throw IOException(tr(R.string.that_s_too_big_for_a))
                }
            }
            out.toByteArray()
        }

    companion object {
        /** Where the gallery lives: Aurix.Studio's repository on GitHub. */
        const val RAW = "https://raw.githubusercontent.com/anandkaithwas/Aurix.studio/main/themes"
        /** Where to read how to add a Look. */
        const val ADD_YOURS = "https://github.com/anandkaithwas/Aurix.studio/tree/main/themes"
        private const val MAX_INDEX = 1L * 1024 * 1024
        private val json = Json { ignoreUnknownKeys = true }
        private val ID = Regex("[a-z0-9][a-z0-9-]{0,39}")

        /**
         * The list to show: the one that came with the app ([packed]), or the one downloaded ([kept]) when that is a later
         * edition, or the same with as many Looks or more. An older download never hides what an update brought.
         */
        fun newer(packed: String, kept: String?): String {
            if (kept == null) return packed
            val b = runCatching { json.decodeFromString(GalleryIndex.serializer(), kept) }.getOrNull() ?: return packed
            val a = json.decodeFromString(GalleryIndex.serializer(), packed)
            return if (b.format == 1 && compareValuesBy(b, a, { it.edition }, { it.looks.size }) >= 0) kept else packed
        }

        /**
         * The index's Looks that can be used: a sensible id (once), a code that reads as a Look, and a file (if any) named
         * `<id>.aurixlook`. Names and notes are kept short; anything else is skipped rather than failing the gallery.
         */
        fun parse(text: String, kinds: Map<String, Char>): List<GalleryLook> {
            val index = json.decodeFromString(GalleryIndex.serializer(), text)
            if (index.format > 1) throw IOException(tr(R.string.the_gallery_needs_a_newer_aurix))
            val seen = HashSet<String>()
            return index.looks.mapNotNull { e ->
                if (!ID.matches(e.id) || !seen.add(e.id)) return@mapNotNull null
                if (e.file != null && e.file != "${e.id}.${LookStore.FILE_EXTENSION}") return@mapNotNull null
                val look = LookCode.decode(e.code, kinds) ?: return@mapNotNull null
                val by = e.by.filter { it.isLetterOrDigit() || it in "-_ ." }.take(39)
                val note = e.note.filter { !it.isISOControl() }.take(80)
                GalleryLook(
                    e.copy(by = by, note = note),
                    look.copy(
                        id = "gallery-${e.id}", name = e.name.filter { !it.isISOControl() }.trim().take(Look.MAX_NAME).ifBlank { look.name },
                        note = listOfNotNull(by.takeIf { it.isNotBlank() }?.let { tr(R.string.by_2, it) }, note.takeIf { it.isNotBlank() }).joinToString(" · "),
                    ),
                )
            }
        }
    }
}
