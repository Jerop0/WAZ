package com.wadhakkir.feature.quran.box

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The line icons that only the Quran pages have, from the design of 1.2.0. */
object QuranIcons {
    private fun line(name: String, path: String): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path), stroke = SolidColor(Color(0f, 0f, 0f)), strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    val Listen by line("listen", "M5 10v4h3l4 3.5v-11L8 10zM15 9.5a4 4 0 0 1 0 5M17.5 7a7.5 7.5 0 0 1 0 10")
    val Repeat by line("repeat", "M5 11a6 6 0 0 1 6-6h7M15 2l3 3-3 3M19 13a6 6 0 0 1-6 6H6M9 22l-3-3 3-3")
    val Pen by line("pen", "M14 5l5 5-9 9H5v-5zM12 7l5 5")
    val Note by line("note", "M4 5h16v11H11l-4 4v-4H4z")
    val More by line("more_dots", "M4.5 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0M11 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0M17.5 12a1 1 0 1 0 2 0a1 1 0 1 0-2 0")
    val Index by line("index", "M5 6h14M5 12h14M5 18h9")
    val Expand by line("expand", "M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7")
    val Down by line("down", "M7 10l5 5 5-5")
    val Eye by line("eye", "M4 12c2-4 5-6 8-6s6 2 8 6c-2 4-5 6-8 6s-6-2-8-6zM12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 0 0 0-5z")
    val Colours by line("colours", "M12 4a8 8 0 0 0 0 16c1.500 0 2-1 1.600-2.200-.6-1.500 .3-2.800 1.900-2.800H17a3 3 0 0 0 3-3c0-4.500-3.600-8-8-8zM7.800 11.500v.01M10.200 8v.01M14.300 8v.01")
    val Sun by line("sun", "M12 8a4 4 0 1 0 0 8a4 4 0 0 0 0-8zM12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.400 1.400M17 17l1.400 1.400M5.6 18.4l1.400-1.400M17 7l1.400-1.400")
    val Speed by line("speed", "M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 0 0 0-7zM12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8")
    val Timer by line("timer", "M12 4a8 8 0 1 0 0 16a8 8 0 0 0 0-16zM12 8v4.5l3 2")
    val Pause by line("pause", "M8 5.5v13M16 5.5v13")
    val Before by line("before", "M18 6l-8 6 8 6zM6 6v12")
    val After by line("after", "M6 6l8 6-8 6zM18 6v12")
}
