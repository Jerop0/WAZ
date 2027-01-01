package com.wadhakkir.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.wadhakkir.R
import com.wadhakkir.feature.hijri.data.PhoneWidget
import com.wadhakkir.feature.hijri.data.WidgetTouchReceiver
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.prayer.domain.PrayerName
import kotlin.math.ceil

/**
 * Measures with the phone's own letters, at the size that the user chose for them. The layouts of the widgets name the same font: the home
 * screen of Android 16 has another one for what names none, and its Arabic letters are wider.
 */
class PhoneRuler(context: Context) : Ruler {
    private val metrics = context.resources.displayMetrics

    override fun lay(text: String, sp: Float, width: Float): Laid {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SANS_SERIF; textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics); density = metrics.density }
        val most = if (width == Float.MAX_VALUE) ceil(Layout.getDesiredWidth(text, paint)).toInt() + 1 else (width * metrics.density).toInt().coerceAtLeast(1)
        val laid = StaticLayout.Builder.obtain(text, 0, text.length, paint, most).setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
            // As a TextView does: Arabic letters come from a font that is taller than the first one.
            .apply { if (Build.VERSION.SDK_INT >= 28) setUseLineSpacingFromFallbacks(true) }.build()
        // Too narrow for a word, a row ends inside it.
        val whole = (0 until laid.lineCount - 1).all { text[laid.getLineEnd(it) - 1].isWhitespace() }
        return Laid(laid.lineCount, laid.height / metrics.density, (0 until laid.lineCount).maxOf { laid.getLineMax(it) } / metrics.density, whole)
    }
}

/** A size of a widget in dp. */
data class WidgetSize(val width: Float, val height: Float)

/** Draws the widgets. Each size is measured first, and holds only what has room in it. */
object WidgetViews {
    /** The size that the widgets are asked for, until the phone says how large they are. */
    private val FIRST = WidgetSize(250f, 110f)

    /** Every size that a widget can have on this phone: upright and lying. */
    fun sizes(options: Bundle?): List<WidgetSize> {
        if (options == null) return listOf(FIRST)
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            val all = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty().filter { it.width > 0 && it.height > 0 }
            if (all.isNotEmpty()) return all.map { WidgetSize(it.width, it.height) }.distinct().take(MOST_SIZES)
        }
        val (narrow, wide) = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) to options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val (low, high) = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) to options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        if (narrow <= 0 || high <= 0) return listOf(FIRST)
        // Upright the widget is narrow and high, lying it is wide and low.
        return listOf(WidgetSize(narrow.toFloat(), high.toFloat()), WidgetSize(maxOf(wide, narrow).toFloat(), (if (low > 0) low else high).toFloat()))
    }

    fun of(context: Context, widget: PhoneWidget, s: PhoneState, options: Bundle?): RemoteViews {
        val sizes = sizes(options)
        if (sizes.distinct().size == 1) return draw(context, widget, s, sizes.first())
        if (Build.VERSION.SDK_INT >= 31) return RemoteViews(sizes.associate { SizeF(it.width, it.height) to draw(context, widget, s, it) })
        return RemoteViews(draw(context, widget, s, sizes[1]), draw(context, widget, s, sizes[0]))
    }

    fun draw(context: Context, widget: PhoneWidget, s: PhoneState, size: WidgetSize): RemoteViews = when (widget) {
        PhoneWidget.NEXT -> next(context, s, size)
        PhoneWidget.DHIKR -> dhikr(context, s, size)
        PhoneWidget.PRAYERS -> prayers(context, s, size)
    }

    private fun RemoteViews.show(id: Int, on: Boolean) = setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
    /**
     * As large as they were measured, and not in sp: when the letters of the phone are made larger, the home screen draws the old widget again at
     * once, and a word that has no room any more would be missing. The next round measures with the new letters.
     */
    private fun RemoteViews.letters(context: Context, id: Int, sp: Float) {
        val metrics = context.resources.displayMetrics
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics) / metrics.density)
    }

    fun textsOf(s: PhoneState): NextTexts {
        val next = s.nextAr ?: return NextTexts(s.hijri, null, CHOOSE_CITY, s.ramadan, s.line)
        // The widest the counter can be, so that it has room for the whole time.
        return NextTexts(next, "باقٍ 00:00:00", s.hijri, s.ramadan, s.line)
    }

    private fun next(context: Context, s: PhoneState, size: WidgetSize): RemoteViews {
        val texts = textsOf(s)
        val plan = WidgetFit.plan(size.width, size.height, texts, PhoneRuler(context))
        return RemoteViews(context.packageName, if (plan.stacked) R.layout.widget_next_small else R.layout.widget_next).apply {
            setTextViewText(R.id.next_name, texts.name)
            letters(context, R.id.next_name, WidgetFit.NAME * plan.head)
            show(R.id.next_left, s.next != null && plan.left)
            letters(context, R.id.next_count, WidgetFit.LEFT * plan.head)
            if (s.next != null) {
                setChronometerCountDown(R.id.next_count, true)
                setChronometer(R.id.next_count, SystemClock.elapsedRealtime() + s.nextAtMs - System.currentTimeMillis(), null, true)
            }
            show(R.id.next_left_word, plan.word)
            letters(context, R.id.next_left_word, WidgetFit.LEFT * plan.head)
            for ((id, on, text) in listOf(Triple(R.id.next_hijri, plan.date, texts.date), Triple(R.id.next_ramadan, plan.ramadan, texts.ramadan.orEmpty()))) {
                show(id, on)
                setTextViewText(id, text)
                letters(context, id, WidgetFit.DATE * plan.scale)
            }
            show(R.id.next_line, plan.line)
            setTextViewText(R.id.next_line, texts.line)
            letters(context, R.id.next_line, plan.sentence)
            if (plan.stacked) {
                val px = context.resources.displayMetrics.density / 2
                val (sides, ends) = if (plan.line) WidgetFit.SIDES to WidgetFit.ENDS else WidgetFit.SMALL_ENDS to WidgetFit.SMALL_ENDS
                setViewPadding(R.id.widget_root, (sides * px).toInt(), (ends * px).toInt(), (sides * px).toInt(), (ends * px).toInt())
            }
            setOnClickPendingIntent(R.id.widget_root, Notices.openApp(context, 0x04A1, if (s.next == null) "prayer_tracker" else "today"))
        }
    }

    /** Room for the sentence of «الصلاة القادمة» in every size that shows one. */
    fun hasRoom(line: String, sizes: List<WidgetSize>, s: PhoneState, ruler: Ruler): Boolean {
        val texts = textsOf(s)
        return sizes.all { WidgetFit.hasRoom(line, it.width, it.height, texts, ruler) }
    }

    /** Room for a dhikr with letters that are easy to read. In the smallest sizes the line under it stays away. */
    fun dhikrHasRoom(text: String, sizes: List<WidgetSize>, ruler: Ruler): Boolean = sizes.all { dhikrFits(text, it, false, ruler) }

    private fun dhikrFits(text: String, size: WidgetSize, about: Boolean, ruler: Ruler, sp: Float = LEAST_DHIKR): Boolean {
        val under = if (about) ruler.lay(DHIKR_ABOUT, ABOUT, Float.MAX_VALUE) else Laid(0, 0f, 0f)
        return under.width <= size.width - 28f && ruler.lay(text, sp, size.width - 30f).let { it.whole && it.height <= size.height - 16f - WidgetFit.ROUNDED - under.height }
    }

    private fun dhikr(context: Context, s: PhoneState, size: WidgetSize) = RemoteViews(context.packageName, R.layout.widget_dhikr).apply {
        val ruler = PhoneRuler(context)
        val about = dhikrFits(s.dhikr, size, true, ruler)
        setTextViewText(R.id.dhikr_text, s.dhikr)
        letters(context, R.id.dhikr_text, WidgetFit.letters(s.dhikr, WidgetFit.MOST, SMALLEST_DHIKR) { dhikrFits(s.dhikr, size, about, ruler, it) })
        show(R.id.dhikr_about, about)
        letters(context, R.id.dhikr_about, ABOUT)
        setOnClickPendingIntent(R.id.widget_root, WidgetTouchReceiver.dhikr(context))
    }

    private val CELLS = listOf(R.id.mark_fajr, R.id.mark_dhuhr, R.id.mark_asr, R.id.mark_maghrib, R.id.mark_isha)
    private val NAMES = listOf(R.id.name_fajr, R.id.name_sunrise, R.id.name_dhuhr, R.id.name_asr, R.id.name_maghrib, R.id.name_isha)

    /** Whether the five prayers and sunrise have room for their names. */
    private fun namesFit(size: WidgetSize, ruler: Ruler): Boolean {
        val names = (PrayerName.entries.map { it.labelAr } + "الشروق").map { ruler.lay(it, PRAYER, Float.MAX_VALUE) }
        return names.maxOf { it.width } <= (size.width - 24f) / 6 && ruler.lay("صلوات اليوم", TITLE, Float.MAX_VALUE).height + names.maxOf { it.height } + 43f + 16f + WidgetFit.ROUNDED <= size.height
    }

    private fun prayers(context: Context, s: PhoneState, size: WidgetSize): RemoteViews {
        val names = namesFit(size, PhoneRuler(context))
        val marks = if (size.width >= 182f && size.height >= 46f) R.layout.widget_prayers_small else R.layout.widget_prayers_tiny
        return RemoteViews(context.packageName, if (names) R.layout.widget_prayers else marks).apply {
            PrayerName.entries.forEachIndexed { i, prayer ->
                val done = prayer in s.done
                val can = s.canMark(prayer)
                setTextViewText(CELLS[i], if (done) "✓" else "")
                setInt(CELLS[i], "setBackgroundResource", if (done) R.drawable.widget_mark_done else if (can) R.drawable.widget_mark_open else R.drawable.widget_mark_wait)
                setContentDescription(CELLS[i], prayer.labelAr + if (done) "، صلّيتها" else if (can) "، لم تُعلَّم" else "، لم يدخل وقتها")
                setOnClickPendingIntent(CELLS[i], WidgetTouchReceiver.mark(context, prayer, s.day))
            }
            if (names) {
                setTextViewText(R.id.prayers_count, s.countAr)
                for (id in listOf(R.id.prayers_title, R.id.prayers_count)) letters(context, id, TITLE)
                for (id in NAMES) letters(context, id, PRAYER)
            }
            setOnClickPendingIntent(R.id.widget_root, Notices.openApp(context, 0x04A3, "accountability"))
        }
    }

    private const val CHOOSE_CITY = "اختر مدينتك لترى مواقيت الصلاة"
    private const val DHIKR_ABOUT = "يتغيّر كل ٥ دقائق · اضغط للتالي"
    private const val ABOUT = 11f
    private const val TITLE = 13f
    private const val PRAYER = 12f
    private const val LEAST_DHIKR = 13f
    private const val SMALLEST_DHIKR = 10f
    private const val MOST_SIZES = 12
}
