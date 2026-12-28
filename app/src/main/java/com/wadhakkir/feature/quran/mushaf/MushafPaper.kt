package com.wadhakkir.feature.quran.mushaf

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.wadhakkir.core.designsystem.theme.QuranPalettes

/** The three papers of the Mushaf. كريمي is the first choice; the reader keeps its own, whatever the theme of the app is. */
enum class MushafPaper(val labelAr: String) {
    CREAM("كريمي"), WHITE("أبيض"), NIGHT("ليلي");

    val colors: QuranColors get() = when (this) {
        CREAM -> QuranPalettes.Cream
        WHITE -> QuranPalettes.White
        NIGHT -> QuranPalettes.Night
    }
}

/** design/colors_quran.json. [ring] numbers, [chosen] behind an ayah, [word] the chosen or recited word, [gold] the basmala of page 2. */
@Immutable
data class QuranColors(
    val bg: Color, val surface: Color, val line: Color, val strong: Color, val text: Color, val text2: Color, val action: Color, val onAction: Color,
    val gold: Color, val ring: Color, val chosen: Color, val word: Color,
    /** How bright the ornaments are drawn: a little darker at night. */
    val ornament: Float, val dark: Boolean,
)
