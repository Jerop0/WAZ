package com.wadhakkir.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import com.wadhakkir.feature.quran.marks.MarkColour

/** The user's own marks behind the words of the Quran: soft on paper, dark at night, so the letters stay clear on them. */
object MarkPalettes {
    fun of(colour: MarkColour, dark: Boolean): Color = when (colour) {
        MarkColour.GREEN -> if (dark) Color(0xFF1F4A3A) else Color(0xFFCDE8D2)
        MarkColour.YELLOW -> if (dark) Color(0xFF4D4420) else Color(0xFFF6E7A8)
        MarkColour.BLUE -> if (dark) Color(0xFF1F4059) else Color(0xFFCBE1F2)
        MarkColour.ROSE -> if (dark) Color(0xFF522E3A) else Color(0xFFF4D3D8)
    }
}
