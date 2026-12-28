package com.aurix.studio

import com.aurix.studio.data.looks.LookCode
import com.aurix.studio.data.looks.LookGallery
import com.aurix.studio.data.looks.LookStore
import com.aurix.studio.data.prefs.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * The Vibe Crate (themes/ in the repository, see its README): everything in index.json has to be usable, since
 * the app quietly skips entries it can't use. Run it before adding a Look.
 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class ThemeGalleryTest {
    private val repo by lazy { SettingsRepository(org.robolectric.RuntimeEnvironment.getApplication(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    private val kinds by lazy { repo.lookKinds }
    private val folder = File("../themes")

    @Test
    fun everyLookInTheGalleryIsUsable() {
        val text = File(folder, "index.json").readText()
        val raw = Regex("\"id\"\\s*:").findAll(text).count()
        val looks = LookGallery.parse(text, kinds)
        assertEquals("Entries Aurix.Studio would skip (bad id, repeated id, bad code or file name)", raw, looks.size)
        looks.forEach { g ->
            assertTrue("${g.entry.id}: name up to 40", g.entry.name.length <= 40)
            assertTrue("${g.entry.id}: note up to 80", g.entry.note.length <= 80)
            // Nothing in the code is dropped as not being a look setting.
            val code = LookCode.decode(g.entry.code, kinds)!!
            assertEquals(g.entry.id, code.values, LookCode.sanitized(code, kinds).values)
            assertTrue("${g.entry.id}: an empty Look", g.look.values.isNotEmpty())
            g.entry.file?.let { name ->
                val f = File(folder, name)
                assertTrue("${g.entry.id}: $name is missing", f.isFile)
                assertTrue("${g.entry.id}: $name is over 8 MB", f.length() <= LookStore.MAX_FILE)
                ZipFile(f).use { z -> assertTrue("${g.entry.id}: $name has no look.txt", z.getEntry("look.txt") != null) }
            }
        }
    }

    /** Each choice is one its setting knows (a typo would quietly read as the default), and each background is drawn. */
    @Test
    fun everyChoiceIsARealOne() {
        val labels = com.aurix.studio.data.looks.LookLabels
        LookGallery.parse(File(folder, "index.json").readText(), kinds).forEach { g ->
            val previewed = repo.lookAfter(g.look.values)
            for ((k, v) in g.look.values) {
                assertEquals("${g.entry.id} $k", v, previewed[k])
                if (k == com.aurix.studio.data.looks.Look.BACKDROPS) com.aurix.studio.data.looks.Backgrounds.parse(v).values.filter { '|' !in it }.forEach { b ->
                    assertTrue("${g.entry.id}: no background $b", com.aurix.studio.ui.theme.Backdrop.entries.any { it.name == b })
                } else if (v.startsWith("s:")) assertTrue("${g.entry.id} $k: '${v.drop(2)}' isn't one of its choices", labels.value(k, v) != v.drop(2))
            }
        }
    }

    /** The list in the app is this folder's, and a download only takes its place when it isn't older. */
    @Test
    fun theAppBringsTheListAndKeepsTheNewerOne() {
        val packed = org.robolectric.RuntimeEnvironment.getApplication().assets.open("looks/crate.json").use { it.readBytes().decodeToString() }
        assertEquals(File(folder, "index.json").readText(), packed)
        fun index(edition: Int, looks: Int) = """{"format": 1, "edition": $edition, "looks": [${(1..looks).joinToString { """{"id": "l$it", "name": "L", "code": "x"}""" }}]}"""
        val app = index(2, 3)
        assertEquals(app, LookGallery.newer(app, null))
        assertEquals(app, LookGallery.newer(app, "not a list"))
        // Prism's old list had no edition.
        assertEquals(app, LookGallery.newer(app, """{"format": 1, "looks": []}"""))
        assertEquals(app, LookGallery.newer(app, index(1, 9)))
        assertEquals(app, LookGallery.newer(app, index(2, 2)))
        for (later in listOf(index(2, 4), index(3, 1))) assertEquals(later, LookGallery.newer(app, later))
    }

    @Test
    fun badEntriesAreSkipped() {
        val good = LookGallery.parse(File(folder, "index.json").readText(), kinds).first().entry.code
        val text = """
            {"format": 1, "looks": [
              {"id": "ok", "name": "Fine", "by": "someone", "code": "$good"},
              {"id": "ok", "name": "Same id", "code": "$good"},
              {"id": "Bad Id!", "name": "Bad id", "code": "$good"},
              {"id": "nocode", "name": "No Look", "code": "PRISMLOOK1:nope"},
              {"id": "path", "name": "Bad file", "code": "$good", "file": "../../secret.prismlook"},
              {"id": "extra", "name": "Unknown fields are fine", "code": "$good", "stars": 5}
            ]}
        """.trimIndent()
        val looks = LookGallery.parse(text, kinds)
        assertEquals(listOf("ok", "extra"), looks.map { it.entry.id })
        assertEquals("by someone", looks.first().look.note)
        assertEquals("gallery-ok", looks.first().look.id)
    }
}
