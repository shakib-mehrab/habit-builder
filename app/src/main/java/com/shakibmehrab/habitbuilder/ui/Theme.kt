package com.shakibmehrab.habitbuilder.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.shakibmehrab.habitbuilder.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Wall, mortar and ink. Every colour on screen comes from here or from [palette]. */
class Tones(
    val ground: Color, val panel: Color, val ink: Color, val soft: Color, val line: Color, val dark: Boolean,
)

private val Day = Tones(Color(0xFFDFE3E1), Color(0xFFF3F5F3), Color(0xFF17201E), Color(0xFF4C5A56), Color(0xFFAAB5B0), false)
private val Night = Tones(Color(0xFF131817), Color(0xFF1E2625), Color(0xFFE9EEEB), Color(0xFF9DABA6), Color(0xFF465350), true)

/** A brick colour with a deeper version for light mode and a brighter one for dark mode. */
class Glaze(val name: String, private val day: Color, private val night: Color) {
    fun face(t: Tones) = if (t.dark) night else day
    fun text(t: Tones) = if (t.dark) Color(0xFF131817) else Color.White
    val argb get() = day.toArgb()
}

val palette = listOf(
    Glaze("Brick red", Color(0xFFB83A22), Color(0xFFEB6A4C)),
    Glaze("Bottle green", Color(0xFF1F6B4A), Color(0xFF4DB582)),
    Glaze("Indigo", Color(0xFF3B4BA8), Color(0xFF8F9CF2)),
    Glaze("Ochre", Color(0xFF8A5A00), Color(0xFFE3A83A)),
    Glaze("Teal", Color(0xFF11707C), Color(0xFF45AFBC)),
    Glaze("Plum", Color(0xFF7F3566), Color(0xFFCF7FB4)),
)

fun glaze(index: Int) = palette[index.mod(palette.size)]

val LocalTones = staticCompositionLocalOf { Day }
val tones: Tones @Composable get() = LocalTones.current

@OptIn(ExperimentalTextApi::class)
private fun face(w: Int) = Font(
    R.font.familjen_grotesk, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

private val Familjen = FontFamily(face(400), face(600), face(700))

object Type {
    private fun of(size: Int, line: Int, weight: Int, track: Double = 0.0) = TextStyle(
        fontFamily = Familjen, fontSize = size.sp, lineHeight = line.sp,
        fontWeight = FontWeight(weight), letterSpacing = track.sp, fontFeatureSettings = "tnum",
    )
    val huge = of(40, 42, 700, -1.0)
    val title = of(26, 30, 700, -0.4)
    val head = of(20, 25, 700, -0.2)
    val strong = of(16, 22, 600)
    val body = of(16, 23, 400)
    val small = of(14, 19, 400)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTones provides if (isSystemInDarkTheme()) Night else Day, content = content)
}

private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
fun clock(time: LocalTime): String = time.format(clockFormat).lowercase(Locale.ENGLISH)
