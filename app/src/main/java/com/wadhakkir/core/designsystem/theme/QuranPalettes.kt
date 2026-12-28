package com.wadhakkir.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import com.wadhakkir.feature.quran.mushaf.QuranColors

/** The colours of the Mushaf page (design 1.2.0). Raw values stand only in this package. */
internal object QuranPalettes {
    val Cream = QuranColors(
        bg = Color(0xFFFBF7EE), surface = Color(0xFFF1EBDC), line = Color(0xFFDDD3BE), strong = Color(0xFF7C7560), text = Color(0xFF1C2526),
        text2 = Color(0xFF5A5F55), action = Color(0xFF0B6358), onAction = Color(0xFFFFFFFF), gold = Color(0xFF9A7B3F), ring = Color(0xFFB08A3C),
        chosen = Color(0xFFCFE5DF), word = Color(0xFFA3231F), ornament = 1f, dark = false,
    )
    val White = Cream.copy(bg = Color(0xFFFFFFFF), surface = LightPalette.soft, line = LightPalette.line, strong = LightPalette.text2)
    val Night = QuranColors(
        bg = Color(0xFF0B1A22), surface = Color(0xFF12262F), line = Color(0xFF1E3540), strong = Color(0xFF6D8B96), text = Color(0xFFE9F1F2),
        text2 = Color(0xFFA9BEC4), action = Color(0xFF7FD1C1), onAction = Color(0xFF06222C), gold = Color(0xFF8FA9A3), ring = Color(0xFFD6B25E),
        chosen = Color(0xFF173B42), word = Color(0xFFFFC96B), ornament = 0.82f, dark = true,
    )
}
