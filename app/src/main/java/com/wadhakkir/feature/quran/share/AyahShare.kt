package com.wadhakkir.feature.quran.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.wadhakkir.R
import com.wadhakkir.core.text.AyahText
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.quran.mushaf.QuranColors
import com.wadhakkir.feature.share.domain.ShareText
import java.io.File
import kotlin.math.roundToInt

/** What is shared: ayat of one sura, one after the other, from the Quran file. */
data class SharedAyat(val surahAr: String, val from: Int, val ayat: List<String>) {
    val to: Int get() = from + ayat.size - 1
    val referenceAr: String get() = "سورة ${surahAr.removePrefix("سورة ")}، " + if (ayat.size == 1) "الآية ${n(from)}" else "الآيات ${n(from)}–${n(to)}"

    fun text(tashkeel: Boolean): String {
        val words = ayat.withIndex().joinToString(" ") { (i, t) -> (if (tashkeel) t else plain(t)) + if (ayat.size > 1) " (${n(from + i)})" else "" }
        return "﴿$words﴾\n[$referenceAr]\n\n${ShareText.SIGNATURE}"
    }

    private fun n(i: Int) = WaDates.formatNumber(i.toLong())

    companion object {
        private val MARKS = Regex("[\u064B-\u0653\u0656-\u065F\u06D6-\u06ED\u08F0-\u08FF]")
        private val STRETCH = Regex("\u0640(?!\u0654)")

        /** Without the vowel signs. No letter changes: the small alef and a hamza above stay, for they are letters of the word. */
        fun plain(text: String): String = STRETCH.replace(MARKS.replace(text, ""), "").replace('\u0671', '\u0627').replace(Regex("\\s+"), " ").trim()
    }
}

/** The ayah as a picture: خط «حفص» on paper or night, inside the frame of the Mushaf, its place under it, and a small «WaZaker». */
object AyahPicture {
    private const val WIDTH = 1080
    private const val EDGE = 96
    private const val ROOM = 64

    fun draw(context: Context, shared: SharedAyat, colors: QuranColors): Bitmap {
        val quran = paint(context, R.font.hafs_20, colors.text.toArgb())
        val small = paint(context, R.font.ibm_plex_sans_arabic_regular, colors.text2.toArgb()).apply { textSize = 34f }
        val name = paint(context, R.font.ibm_plex_sans_arabic_medium, colors.action.toArgb()).apply { textSize = 38f }
        val inner = WIDTH - 2 * (EDGE + ROOM)
        val words = SpannableStringBuilder().apply {
            shared.ayat.forEachIndexed { i, t ->
                if (i > 0) append(' ')
                append(t)
                val at = length
                append(AyahText.numbered("", shared.from + i))
                setSpan(ForegroundColorSpan(colors.ring.toArgb()), at, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        quran.textSize = size(words.length)
        val body = layout(words, quran, inner, 1.35f)
        val place = layout(shared.referenceAr, small, inner, 1.1f)
        val mark = layout("WaZaker", name, inner, 1.1f)
        val height = maxOf(WIDTH, 2 * (EDGE + ROOM) + body.height + 40 + place.height + 28 + mark.height)
        val picture = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        canvas.drawColor(colors.bg.toArgb())
        frame(context, canvas, height, colors)
        // The ayah stands in the middle of the room above its place.
        val top = EDGE + ROOM
        val room = height - 2 * top - place.height - mark.height - 68
        canvas.at(top + (room - body.height).coerceAtLeast(0) / 2f) { body.draw(it) }
        canvas.at((height - top - mark.height - 28 - place.height).toFloat()) { place.draw(it) }
        canvas.at((height - top - mark.height).toFloat()) { mark.draw(it) }
        return picture
    }

    private fun size(letters: Int): Float = when { letters < 60 -> 84f; letters < 160 -> 70f; letters < 400 -> 58f; letters < 900 -> 48f; else -> 40f }

    private inline fun Canvas.at(y: Float, draw: (Canvas) -> Unit) {
        save()
        translate((EDGE + ROOM).toFloat(), y)
        draw(this)
        restore()
    }

    private fun paint(context: Context, font: Int, color: Int) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = ResourcesCompat.getFont(context, font); this.color = color }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(0f, spacing).setIncludePad(true).build()

    /** The same cut of the ornament as on the first two pages (PageFrame). */
    private fun frame(context: Context, canvas: Canvas, h: Int, colors: QuranColors) {
        val art = BitmapFactory.decodeResource(context.resources, R.drawable.page_frame, BitmapFactory.Options().apply { inScaled = false }) ?: return
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            if (colors.ornament < 1f) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(colors.ornament, colors.ornament, colors.ornament, 1f) })
        }
        val sw = (art.width * 0.121f).roundToInt()
        val sh = (art.height * 0.085f).roundToInt()
        val midW = art.width - 2 * sw
        val midH = art.height - 2 * sh
        fun part(sx: Int, sy: Int, w: Int, hh: Int, x: Int, y: Int, width: Int, height: Int) =
            canvas.drawBitmap(art, Rect(sx, sy, sx + w, sy + hh), Rect(x, y, x + width, y + height), paint)
        val across = maxOf(1, ((WIDTH - 2 * EDGE) / (midW * EDGE / sh.toFloat())).roundToInt())
        val down = maxOf(1, ((h - 2 * EDGE) / (midH * EDGE / sw.toFloat())).roundToInt())
        fun at(i: Int, n: Int, whole: Int) = EDGE + (whole - 2 * EDGE) * i / n
        for (i in 0 until across) {
            val x = at(i, across, WIDTH); val w = at(i + 1, across, WIDTH) - x
            part(sw, 0, midW, sh, x, 0, w, EDGE)
            part(sw, art.height - sh, midW, sh, x, h - EDGE, w, EDGE)
        }
        for (i in 0 until down) {
            val y = at(i, down, h); val hh = at(i + 1, down, h) - y
            part(0, sh, sw, midH, 0, y, EDGE, hh)
            part(art.width - sw, sh, sw, midH, WIDTH - EDGE, y, EDGE, hh)
        }
        part(0, 0, sw, sh, 0, 0, EDGE, EDGE)
        part(art.width - sw, 0, sw, sh, WIDTH - EDGE, 0, EDGE, EDGE)
        part(0, art.height - sh, sw, sh, 0, h - EDGE, EDGE, EDGE)
        part(art.width - sw, art.height - sh, sw, sh, WIDTH - EDGE, h - EDGE, EDGE, EDGE)
        art.recycle()
    }

    /** One file in the cache, written over the next time. The other app may read only this file. Call away from the main thread. */
    fun file(context: Context, picture: Bitmap): Intent {
        val file = File(context.cacheDir, "shared").apply { mkdirs() }.let { File(it, "ayah.png") }
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".sounds", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        return Intent.createChooser(send, "مشاركة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
