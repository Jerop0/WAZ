package com.wadhakkir.feature.quran.mushaf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wadhakkir.R
import kotlin.math.roundToInt

/** The green frame of the first two pages, as the design cuts it: 8.5 % above and below, 12.1 % at the sides, repeated whole. */
@Composable
fun PageFrame(colors: QuranColors, modifier: Modifier = Modifier) {
    val picture = ImageBitmap.imageResource(R.drawable.page_frame)
    val filter = ornamentFilter(colors)
    Canvas(modifier.fillMaxSize()) { frame(picture, 34.dp.toPx().roundToInt(), filter) }
}

private fun DrawScope.frame(picture: ImageBitmap, edge: Int, filter: ColorFilter?) {
    val sw = (picture.width * 0.121f).roundToInt()
    val sh = (picture.height * 0.085f).roundToInt()
    val w = size.width.roundToInt()
    val h = size.height.roundToInt()
    fun part(sx: Int, sy: Int, swidth: Int, sheight: Int, x: Int, y: Int, width: Int, height: Int) =
        drawImage(picture, IntOffset(sx, sy), IntSize(swidth, sheight), IntOffset(x, y), IntSize(width, height), colorFilter = filter)
    val midW = picture.width - 2 * sw
    val midH = picture.height - 2 * sh
    // The sides are made of whole pieces of the pattern, a little narrower or wider so that they fit.
    val across = maxOf(1, ((w - 2 * edge) / (midW * edge / sh.toFloat())).roundToInt())
    val down = maxOf(1, ((h - 2 * edge) / (midH * edge / sw.toFloat())).roundToInt())
    fun at(i: Int, n: Int, whole: Int) = edge + (whole - 2 * edge) * i / n
    for (i in 0 until across) {
        val x = at(i, across, w)
        val width = at(i + 1, across, w) - x
        part(sw, 0, midW, sh, x, 0, width, edge)
        part(sw, picture.height - sh, midW, sh, x, h - edge, width, edge)
    }
    for (i in 0 until down) {
        val y = at(i, down, h)
        val height = at(i + 1, down, h) - y
        part(0, sh, sw, midH, 0, y, edge, height)
        part(picture.width - sw, sh, sw, midH, w - edge, y, edge, height)
    }
    part(0, 0, sw, sh, 0, 0, edge, edge)
    part(picture.width - sw, 0, sw, sh, w - edge, 0, edge, edge)
    part(0, picture.height - sh, sw, sh, 0, h - edge, edge, edge)
    part(picture.width - sw, picture.height - sh, sw, sh, w - edge, h - edge, edge, edge)
}
