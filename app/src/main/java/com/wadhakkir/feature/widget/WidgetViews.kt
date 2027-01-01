package com.wadhakkir.feature.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.wadhakkir.R
import com.wadhakkir.feature.hijri.data.PhoneWidget
import com.wadhakkir.feature.hijri.data.WidgetTouchReceiver
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.prayer.domain.PrayerName

/** Draws the widgets. Each has a full and a small form; the phone says how much room there is. */
object WidgetViews {
    fun isSmall(widget: PhoneWidget, options: Bundle?): Boolean {
        val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        // Zero: the phone has not said it yet.
        return width in 1 until 220 || height in 1 until (if (widget == PhoneWidget.DHIKR) 60 else 90)
    }

    fun of(context: Context, widget: PhoneWidget, s: PhoneState, small: Boolean): RemoteViews = when (widget) {
        PhoneWidget.NEXT -> next(context, s, small)
        PhoneWidget.DHIKR -> dhikr(context, s, small)
        PhoneWidget.PRAYERS -> prayers(context, s, small)
    }

    private fun RemoteViews.show(id: Int, on: Boolean) = setViewVisibility(id, if (on) View.VISIBLE else View.GONE)

    private fun next(context: Context, s: PhoneState, small: Boolean) = RemoteViews(context.packageName, if (small) R.layout.widget_next_small else R.layout.widget_next).apply {
        val next = s.next
        setTextViewText(R.id.next_name, s.nextAr ?: s.hijri)
        show(R.id.next_left, next != null)
        if (next != null) {
            val left = s.nextAtMs - System.currentTimeMillis()
            setChronometerCountDown(R.id.next_count, true)
            setChronometer(R.id.next_count, SystemClock.elapsedRealtime() + left, null, true)
        }
        if (!small) {
            setTextViewText(R.id.next_head, if (next == null) "اختر مدينتك لترى مواقيت الصلاة" else s.prayerAfterAr ?: if (next.tomorrow) "الصلاة القادمة غدًا" else "الصلاة القادمة")
            setTextViewText(R.id.next_hijri, listOfNotNull(s.hijri.takeIf { next != null }, s.ramadan).joinToString(" · "))
            setTextViewText(R.id.next_line, s.line)
        }
        setOnClickPendingIntent(R.id.widget_root, Notices.openApp(context, 0x04A1, if (next == null) "prayer_tracker" else "today"))
    }

    private fun dhikr(context: Context, s: PhoneState, small: Boolean) = RemoteViews(context.packageName, R.layout.widget_dhikr).apply {
        setTextViewText(R.id.dhikr_text, s.dhikr)
        show(R.id.dhikr_about, !small)
        setOnClickPendingIntent(R.id.widget_root, WidgetTouchReceiver.dhikr(context))
    }

    private val CELLS = listOf(R.id.mark_fajr, R.id.mark_dhuhr, R.id.mark_asr, R.id.mark_maghrib, R.id.mark_isha)

    private fun prayers(context: Context, s: PhoneState, small: Boolean) = RemoteViews(context.packageName, if (small) R.layout.widget_prayers_small else R.layout.widget_prayers).apply {
        PrayerName.entries.forEachIndexed { i, prayer ->
            val done = prayer in s.done
            val can = s.canMark(prayer)
            setTextViewText(CELLS[i], if (done) "✓" else "")
            setInt(CELLS[i], "setBackgroundResource", if (done) R.drawable.widget_mark_done else if (can) R.drawable.widget_mark_open else R.drawable.widget_mark_wait)
            setContentDescription(CELLS[i], prayer.labelAr + if (done) "، صلّيتها" else if (can) "، لم تُعلَّم" else "، لم يدخل وقتها")
            setOnClickPendingIntent(CELLS[i], WidgetTouchReceiver.mark(context, prayer, s.day))
        }
        if (!small) setTextViewText(R.id.prayers_count, s.countAr)
        setOnClickPendingIntent(R.id.widget_root, Notices.openApp(context, 0x04A3, "accountability"))
    }
}
