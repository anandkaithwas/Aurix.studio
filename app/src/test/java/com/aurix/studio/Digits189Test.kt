package com.aurix.studio

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Arabic (A4 of the 1.8.8.5 check): the figures the app writes itself take the language's digits, as %d does.
 * Only the formatting locale is Arabic, not the resources: settings' labels are read once for the whole test run, so
 * another language's resources would stay with the tests after this one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Digits189Test {
    private var before: java.util.Locale? = null

    @Before fun arabicFigures() {
        before = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
    }
    @After fun back() { before?.let { java.util.Locale.setDefault(it) }; Strings.resources = null }

    private val western = Regex("[0-9]")

    @Test fun datesAndHours() {
        val day = java.time.LocalDate.of(2026, 9, 18).format(localDates("MMMd"))
        assertFalse(day, western.containsMatchIn(day))
        val hour = java.time.LocalTime.of(22, 0).format(localDates("j"))
        assertFalse(hour, western.containsMatchIn(hour))
    }
}
