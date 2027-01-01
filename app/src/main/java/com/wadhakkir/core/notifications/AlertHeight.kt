package com.wadhakkir.core.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.wadhakkir.R
import kotlin.math.roundToInt

/**
 * Whether a whole text is visible in an expanded notification, measured with this phone's own font and text size. Android
 * says nothing when it cuts one, and the first thing lost is the last line: the ayah.
 */
object AlertHeight {
    private const val TAG = "AlertHeight"
    /** The size of the body text of a notification, the same on every version the app supports. */
    private const val TEXT_SP = 14f
    /** From Android 12 on a phone may give its notifications a font of their own, whose Arabic letters are wider than those of a text view. */
    private const val OWN_FONT = 31
    /** From Android 16 on they have it on every phone, and another room: there only Android's own layout says what fits. */
    private const val OWN_ROOM = 36
    /** The text of a notification is drawn with this space between its lines, on top of the height of each. */
    const val SPACING = 1.2f
    /** Room for the text beside the header, the title and the buttons, in dp: 202 and 161 in Android's layouts, a little kept back. */
    private val roomDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 199f else 158f
    /** What the shade, the icon and the margins take from the width of the screen, in dp. */
    private val besideDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 104f else 68f
    /** The greatest height of a notification in the shade, and what stands beside it there, in dp. */
    private const val HIGHEST_DP = 358
    private const val SHADE_DP = 32
    /** A text that is laid out only to see the letters. */
    private const val LETTERS = "وو"
    /** The part of a row that no phone cuts. */
    private const val SURELY = 0.94f

    fun textPx(context: Context): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SP, context.resources.displayMetrics)

    /** What the row of buttons takes from the text, in dp; a little less than in Android's layouts. */
    private const val BUTTONS_DP = 38f

    /** Before Android 12 the text can be a little wider, and its lines are then parted in another way, which once took one line more. */
    private const val WIDER_DP = 5f

    fun fits(context: Context, text: CharSequence, buttons: Boolean = true): Boolean {
        val drawn = if (Build.VERSION.SDK_INT >= OWN_FONT) isWholeAsDrawn(context, text, buttons) else null
        if (drawn != null && (!drawn || Build.VERSION.SDK_INT >= OWN_ROOM)) return drawn
        return maxOf(layout(context, text).height, layout(context, text, WIDER_DP).height, layout(context, text, strategy = Layout.BREAK_STRATEGY_SIMPLE).height) <=
            (roomDp + if (buttons) 0f else BUTTONS_DP) * context.resources.displayMetrics.density
    }

    /** How many lines a sentence takes on this phone. */
    fun linesOf(context: Context, text: CharSequence): Int = layout(context, text).lineCount

    /**
     * Whether a text stands whole in the one row of a notification that is not expanded, and is no wider than [widthDp]. Android rounds the size of
     * the letters to whole pixels, and every letter with it: 38.5 became 39, and a sentence of 667 pixels 694. So it is measured with the
     * rounded size too, and a part of the row stays free.
     */
    fun isOneRow(context: Context, text: CharSequence, widthDp: Int): Boolean {
        val (paint, width) = row(context)
        val rounded = plain(context).apply { textSize = textSize.roundToInt().toFloat() }
        return maxOf(Layout.getDesiredWidth(text, paint), Layout.getDesiredWidth(text, rounded)) <= minOf(widthDp * context.resources.displayMetrics.density, width) * SURELY
    }

    /** The text as the notification lays it out. */
    internal fun layout(context: Context, text: CharSequence, widerDp: Float = 0f, strategy: Int = Layout.BREAK_STRATEGY_HIGH_QUALITY): StaticLayout {
        val metrics = context.resources.displayMetrics
        val screen = context.resources.configuration.let { minOf(it.screenWidthDp, it.screenHeightDp) } * metrics.density
        return build(text, if (Build.VERSION.SDK_INT >= OWN_ROOM) row(context).paint else plain(context), (screen - (besideDp - widerDp) * metrics.density).toInt().coerceAtLeast(1), strategy)
    }

    private fun build(text: CharSequence, paint: TextPaint, width: Int, strategy: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, SPACING)
            .setBreakStrategy(strategy) // high quality, as a text view does
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUseLineSpacingFromFallbacks(true) }
            .build()

    /** The row of text in a notification that is not expanded: its letters, and its width in pixels. */
    private data class Row(val paint: TextPaint, val width: Float)

    /** The row as it was found on this phone, and the settings of the phone that it belongs to. */
    @Volatile private var found: Pair<Configuration, Row>? = null

    private fun plain(context: Context) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textSize = textPx(context)
    }

    private fun row(context: Context): Row {
        val now = Configuration(context.resources.configuration)
        found?.takeIf { it.first == now }?.let { return it.second }
        val view = drawn(context, LETTERS, buttons = false, expanded = false)
        val row = Row(TextPaint(view?.paint ?: plain(context)), view?.let { (it.width - it.compoundPaddingLeft - it.compoundPaddingRight).toFloat() }?.takeIf { it > 0 } ?: Float.MAX_VALUE)
        found = now to row
        return row
    }

    /** Null when this phone does not lay a notification out for an app. */
    private fun isWholeAsDrawn(context: Context, text: CharSequence, buttons: Boolean): Boolean? {
        val body = drawn(context, text, buttons) ?: return null
        val layout = body.layout ?: return null
        return layout.getLineEnd(layout.lineCount - 1) == body.text.length && layout.height <= body.height && (0 until layout.lineCount).none { layout.getEllipsisCount(it) > 0 }
    }

    /** The text in Android's own layout of a notification, at the greatest height that the shade allows. Nothing is shown. */
    private fun drawn(context: Context, text: CharSequence, buttons: Boolean, expanded: Boolean = true): TextView? {
        try {
            val n = Notification.Builder(context, "measure").setSmallIcon(R.drawable.ic_notification).setContentTitle("و").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            if (buttons) {
                val nothing = PendingIntent.getBroadcast(context, 0, Intent("com.wadhakkir.MEASURE").setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
                n.addAction(Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_notification), "و", nothing).build())
            }
            val metrics = context.resources.displayMetrics
            val view: View = (if (expanded) n.createBigContentView() else n.createContentView())?.apply(context, FrameLayout(context)) ?: return null
            view.measure(
                MeasureSpec.makeMeasureSpec(minOf(metrics.widthPixels, metrics.heightPixels) - (SHADE_DP * metrics.density).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((HIGHEST_DP * metrics.density).toInt(), MeasureSpec.AT_MOST),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            return bodyOf(view, text.toString())
        } catch (e: RuntimeException) {
            Log.w(TAG, "a notification could not be laid out to measure it", e)
            return null
        }
    }

    private fun bodyOf(view: View, text: String): TextView? = when (view) {
        is TextView -> view.takeIf { it.text.toString() == text }
        is ViewGroup -> (view.childCount - 1 downTo 0).firstNotNullOfOrNull { bodyOf(view.getChildAt(it), text) }
        else -> null
    }
}
