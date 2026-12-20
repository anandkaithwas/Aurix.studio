package com.aurix.studio

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aurix.studio.ui.theme.SpectrumPresets

/**
 * The light and type the app had before the redesign of 20 December 2026. Some tests compare a drawing, pixel for pixel,
 * with a picture kept from then: drawn in these, they still show that an option turned off changes nothing.
 */
object OldLook {
    val light = SpectrumPresets.Light(
        colors = listOf(
            0.00f to Color(0xFFFF4D5E), 0.20f to Color(0xFFFF9F43), 0.38f to Color(0xFFFFD84D),
            0.56f to Color(0xFF3DDC97), 0.76f to Color(0xFF36B8FF), 1.00f to Color(0xFF7C5CFF),
        ),
        deep = listOf(
            0.00f to Color(0xFFE23347), 0.20f to Color(0xFFE57A12), 0.38f to Color(0xFFC79A00),
            0.56f to Color(0xFF15A86C), 0.76f to Color(0xFF1789D6), 1.00f to Color(0xFF6A44F0),
        ),
        ring = listOf(0xFFFF4D5E, 0xFFFF9F43, 0xFFFFD84D, 0xFF3DDC97, 0xFF36B8FF, 0xFF7C5CFF, 0xFFFF4D5E).map { Color(it) },
        hues = listOf(0xFFFF5A6A, 0xFFFF9F43, 0xFFF2C53D, 0xFF3DDC97, 0xFF36B8FF, 0xFF5A8BFF, 0xFF8B6CFF).map { Color(it) },
    )

    @OptIn(ExperimentalTextApi::class)
    private val outfit = FontFamily(listOf(200, 300, 400, 500, 600, 700, 800, 900).map { w ->
        Font(R.font.outfit, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    })

    val type: Typography = run {
        fun style(size: Float, line: Float, weight: Int, tracking: Float = 0f) =
            TextStyle(fontFamily = outfit, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = tracking.em)
        Typography(
            displayLarge = style(56f, 60f, 200, -0.03f), displayMedium = style(44f, 50f, 200, -0.025f), displaySmall = style(36f, 42f, 200, -0.02f),
            headlineLarge = style(36f, 42f, 200, -0.02f), headlineMedium = style(28f, 34f, 300, -0.015f), headlineSmall = style(24f, 30f, 300, -0.01f),
            titleLarge = style(22f, 28f, 300, -0.01f), titleMedium = style(16f, 22f, 500, -0.003f), titleSmall = style(14f, 20f, 500),
            bodyLarge = style(16f, 22f, 400), bodyMedium = style(14.5f, 20f, 400), bodySmall = style(13f, 18f, 400, 0.003f),
            labelLarge = style(14f, 18f, 500, 0.01f), labelMedium = style(12.5f, 16f, 500, 0.02f), labelSmall = style(11.5f, 14f, 500, 0.05f),
        )
    }
}
