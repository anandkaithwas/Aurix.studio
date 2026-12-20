package com.aurix.studio

import com.aurix.studio.ui.screens.SettingsIndex
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 1.8.9 I80, I90: the small wording fixes that are more than a string's text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Words189Test {
    @Before fun freshLanguage() { Strings.resources = null }
    // Strings keeps the language it first loads for the JVM's life: it mustn't leak into the next test class.
    @After fun forgetLanguage() { Strings.resources = null }

    @Test fun classicFindsTheTonearm() {
        assertTrue(SettingsIndex.search("classic").any { it.title == tr(R.string.tonearm) })
    }

    /** The old name is gone from every English string, and the old words still find the setting. */
    @Test fun sameLoudnessByItsName() {
        val english = java.io.File("src/main/res/values/strings.xml").readText()
        assertTrue(!english.contains("Normalize volume"))
        assertTrue(SettingsIndex.search("normalize volume").any { it.title == tr(R.string.same_loudness_for_every_song) })
    }

    @Test @Config(qualifiers = "ar-rEG") fun arabicHasOneWordPerButton() {
        assertNotEquals(tr(R.string.widget_next), tr(R.string.up_next))
    }

}
