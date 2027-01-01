package com.wadhakkir.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The thin line icons of the app. They take the tint of [androidx.compose.material3.Icon]. */
object WaIcons {
    private fun line(name: String, path: String, width: Float = 1.5f): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private fun filled(name: String, path: String): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path), fill = SolidColor(Color.Black), stroke = SolidColor(Color.Black), strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private const val BOOKMARK = "M7 4h10v16l-5-4-5 4z"
    private const val STAR = "M12 4l2.4 5 5.4.7-4 3.8 1 5.4-4.8-2.7-4.8 2.7 1-5.4-4-3.8 5.4-.7z"
    private const val MOON = "M19 14.5A8 8 0 1 1 10 4a6.5 6.5 0 0 0 9 10.5z"

    /** The moon of the Ramadan page, one filled shape. */
    val Crescent by lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder("crescent", 24.dp, 24.dp, 24f, 24f).addPath(pathData = addPathNodes(MOON), fill = SolidColor(Color.Black)).build()
    }

    val Home by line("home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Mosque by line("mosque", "M5 20v-8c0-4 4-6 7-9 3 3 7 5 7 9v8M10 20v-4a2 2 0 0 1 4 0v4M3 20h18")
    val Quran by line("quran", "M12 7c-2-1.6-5-2-8-1.5V17c3-.5 6 0 8 1.5 2-1.5 5-2 8-1.5V5.5C17 5 14 5.4 12 7zM12 7v11.5M8.5 3.5L12 5l3.5-1.5")
    val Posts by line("posts", "M5 4h14v16H5zM8 8h8M8 12h8M8 16h5")
    /** A string of beads. */
    val Beads by line("beads", "M6.92 15.89a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M4.33 12.91a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M3.77 9.00a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M5.41 5.42a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M8.73 3.28a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M12.67 3.28a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M15.99 5.42a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M17.63 9.00a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M17.07 12.91a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M14.48 15.89a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0-2.6 0M12 16.500v2.500M10.300 21.500l1.700-2.500 1.700 2.500")
    val Hadith by line("hadith", "M6 4h11a1 1 0 0 1 1 1v15H7a2 2 0 0 1-2-2V5a1 1 0 0 1 1-1zM5 18a2 2 0 0 1 2-2h11M9 8h5M9 11h5")
    val Names by line("names", "M12 3l2.6 3.4L19 5l-1.4 4.4L21 12l-3.4 2.6L19 19l-4.4-1.4L12 21l-2.6-3.4L5 19l1.4-4.4L3 12l3.4-2.6L5 5l4.4 1.4z")
    val Heart by line("heart", "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.5A4 4 0 0 1 19 10c0 5.5-7 10-7 10z")
    val Leaf by line("leaf", "M5 19c0-8 5-14 14-14 0 9-6 14-14 14zM5 19c3-5 6-8 10-10")
    val Clock by line("clock", "M12 4a8 8 0 1 0 8 8M12 8v4l3 2")
    val Copy by line("copy", "M9 9h10v11H9zM6 15H5V4h10v2")
    val Share by line("share", "M8 11l8-5M8 13l8 5M3.5 12a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0-4.6 0M15.9 5a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0-4.6 0M15.9 19a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0-4.6 0")
    val Bookmark by line("bookmark", BOOKMARK)
    val BookmarkFilled by filled("bookmark_filled", BOOKMARK)
    val Book by line("book", "M12 6c-2-1.5-5-2-8-1.5V18c3-.5 6 0 8 1.5 2-1.5 5-2 8-1.5V4.5C17 4 14 4.5 12 6zM12 6v13.5")
    val Moon by line("moon", MOON)
    /** The settings: a wheel with eight teeth. */
    val Gear by line("gear", "M12 8.8a3.2 3.2 0 1 0 0 6.400a3.2 3.2 0 0 0 0-6.400zM10.300 3.500h3.400l.5 2.300 1.500.7 2.100-1.200 2.300 2.300-1.200 2.100.6 1.400 2.400.6v3.200l-2.400.6-.6 1.400 1.200 2.100-2.300 2.300-2.100-1.200-1.500.7-.5 2.300h-3.400l-.5-2.300-1.500-.7-2.100 1.200-2.300-2.300 1.200-2.100-.6-1.400-2.400-.6v-3.200l2.400-.6.6-1.400-1.200-2.100 2.300-2.300 2.100 1.200 1.500-.7z")
    /** A young plant. */
    val Plant by line("plant", "M12 20v-9M12 13c0-3-2.500-5-6.500-5 0 3.500 2.500 5 6.500 5zM12 11c0-3.500 2.500-6 6.500-6 0 4-2.500 6-6.500 6z")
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
    val Sunrise by line("sunrise", "M4 18h16M7 14a5 5 0 0 1 10 0M12 4v3M5 8l1.8 1.6M19 8l-1.8 1.6")
    val Bed by line("bed", "M4 18v-11M4 14h16v4M20 14v-1.5a3 3 0 0 0-3-3h-6V14M7.5 9.5a1.6 1.6 0 1 0 .01 0")
    val Star by line("star", STAR)
    val StarFilled by filled("star_filled", STAR)
    val Pin by line("pin", "M12 21c-4-4.5-6.5-7.6-6.5-11a6.5 6.5 0 0 1 13 0c0 3.4-2.5 6.5-6.5 11zM12 7.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5z")
    val Sound by line("sound", "M4 9.5v5h3.5L12 18V6L7.5 9.5zM15 9.5a3.5 3.5 0 0 1 0 5M17.5 7a7 7 0 0 1 0 10")
    val Stop by line("stop", "M7 7h10v10H7z")
    val Undo by line("undo", "M9 7L4.5 11.5 9 16M5 11.5h9a5 5 0 0 1 0 10h-2")
    val Play by line("play", "M8 5.5v13l10.5-6.5z")
    val Download by line("download", "M12 4v11M7.5 11l4.5 4.5 4.5-4.5M5 20h14")
    val More by line("more", "M12 5.5v.01M12 12v.01M12 18.5v.01", 2.4f)
}
