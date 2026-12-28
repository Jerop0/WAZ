package com.wadhakkir.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The thin line icons of design 1.1.0. They take the tint of [androidx.compose.material3.Icon]. */
object WaIcons {
    private fun line(name: String, path: String, width: Float = 1.5f): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    /** The crescent of the Ramadan page, one filled shape. */
    val Crescent: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder("crescent", 112.dp, 112.dp, 112f, 112f)
            .addPath(pathData = addPathNodes("M70 12A46 46 0 1 0 104 74A40 40 0 1 1 70 12Z"), fill = SolidColor(Color.Black)).build()
    }

    val Home by line("home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Mosque by line("mosque", "M5 20v-8c0-4 4-6 7-9 3 3 7 5 7 9v8M10 20v-4a2 2 0 0 1 4 0v4M3 20h18")
    val Book by line("book", "M12 6c-2-1.5-5-2-8-1.5V18c3-.5 6 0 8 1.5 2-1.5 5-2 8-1.5V4.5C17 4 14 4.5 12 6zM12 6v13.5")
    val Moon by line("moon", "M19 14.5A8 8 0 1 1 10 4a6.5 6.5 0 0 0 9 10.5z")
    val Menu by line("menu", "M4 7h16M4 12h16M4 17h10")
    /** Towards the right, which is back in a right-to-left app. */
    val Back by line("back", "M9 5l7 7-7 7")
    /** Towards the left: a row that opens a page. */
    val Forward by line("forward", "M15 5l-7 7 7 7")
    val Search by line("search", "M11 4a7 7 0 1 0 0 14a7 7 0 0 0 0-14zM16.2 16.2L20.5 20.5")
    val Close by line("close", "M6 6l12 12M18 6L6 18")
    val Check by line("check", "M5 12.5l4.5 4.5L19 7.5")
    val CheckBold by line("check_bold", "M5 12.5l4.5 4.5L19 7.5", 2.4f)
    val CheckCircle by line("check_circle", "M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18zM8 12.5l3 3 5-6", 1.7f)
    val TextSize by line("text_size", "M5 18l5-12 5 12M7 14h6M16 18l2.5-6 2.5 6M17 16h3")
    val Sunrise by line("sunrise", "M4 18h16M7 18a5 5 0 0 1 10 0M12 5v4M5 9l2 2M19 9l-2 2")
    val Bed by line("bed", "M4 18v-9M4 14h16v4M20 14c0-2.5-2-4-5-4h-5v4M7 10.5a1.5 1.5 0 1 0 0 .01")
    val Star by line("star", "M12 4l2.4 5 5.6.7-4.1 3.8 1.1 5.5-5-2.8-5 2.8 1.1-5.5L4 9.7 9.6 9z")
    val StarFilled: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder("star_filled", 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes("M12 4l2.4 5 5.6.7-4.1 3.8 1.1 5.5-5-2.8-5 2.8 1.1-5.5L4 9.7 9.6 9z"), fill = SolidColor(Color.Black)).build()
    }
    val Pin by line("pin", "M12 21c-4-4.5-6.5-7.6-6.5-11a6.5 6.5 0 0 1 13 0c0 3.4-2.5 6.5-6.5 11zM12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5z")
    val Sound by line("sound", "M4 9.5v5h3.5L12 18V6L7.5 9.5zM15 9.5a3.5 3.5 0 0 1 0 5M17.5 7a7 7 0 0 1 0 10")
    val Stop by line("stop", "M7 7h10v10H7z")
    val Undo by line("undo", "M9 7L4.5 11.5 9 16M5 11.5h9a5 5 0 0 1 0 10h-2")
    val Play by line("play", "M8 5.5v13l10.5-6.5z")
    val Download by line("download", "M12 4v11M7.5 11l4.5 4.5 4.5-4.5M5 20h14")
    val More by line("more", "M12 5.5v.01M12 12v.01M12 18.5v.01", 2.4f)
}
