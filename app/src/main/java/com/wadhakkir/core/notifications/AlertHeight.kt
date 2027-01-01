package com.wadhakkir.core.notifications

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue

/**
 * Whether a whole text is visible in an expanded notification, measured with this phone's own font and text size. Android
 * says nothing when it cuts one, and the first thing lost is the last line: the ayah.
 */
object AlertHeight {
    /** The size of the body text of a notification until Android 15. */
    private const val TEXT_SP = 14f
    /** Android 16 writes it larger on some phones and as before on others, and has a little less room: a text must fit both ways. */
    private const val LARGER_SP = 16f
    private const val ROOM_16 = 188f
    /** The text of a notification is drawn with this space between its lines, on top of the height of each. */
    const val SPACING = 1.2f
    /** Room for the text beside the header, the title and the buttons, in dp: 202 and 161 in Android's layouts, a little kept back. */
    private val roomDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 199f else 158f
    /** What the shade, the icon and the margins take from the width of the screen, in dp. */
    private val besideDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 104f else 68f

    fun textPx(context: Context): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SP, context.resources.displayMetrics)

    /** What the row of buttons takes from the text, in dp; a little less than in Android's layouts. */
    private const val BUTTONS_DP = 38f

    /** Before Android 12 the text can be a little wider, and its lines are then parted in another way, which once took one line more. */
    private const val WIDER_DP = 5f

    fun fits(context: Context, text: CharSequence, buttons: Boolean = true): Boolean {
        fun fits(sp: Float, room: Float) = maxOf(
            layout(context, text, sp = sp).height, layout(context, text, WIDER_DP, sp = sp).height, layout(context, text, strategy = Layout.BREAK_STRATEGY_SIMPLE, sp = sp).height,
        ) <= (room + if (buttons) 0f else BUTTONS_DP) * context.resources.displayMetrics.density
        return fits(TEXT_SP, roomDp) && (Build.VERSION.SDK_INT < 36 || fits(LARGER_SP, ROOM_16))
    }

    /** The letters of a line on this version of Android, for a line that must not be longer than one row. */
    val lineSp: Float get() = if (Build.VERSION.SDK_INT >= 36) LARGER_SP else TEXT_SP

    /** How many lines a sentence takes on this phone. */
    fun linesOf(context: Context, text: CharSequence): Int = layout(context, text).lineCount

    /** The text as the notification lays it out. */
    internal fun layout(context: Context, text: CharSequence, widerDp: Float = 0f, strategy: Int = Layout.BREAK_STRATEGY_HIGH_QUALITY, sp: Float = TEXT_SP): StaticLayout {
        val metrics = context.resources.displayMetrics
        val screen = context.resources.configuration.let { minOf(it.screenWidthDp, it.screenHeightDp) } * metrics.density
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
        }
        val width = (screen - (besideDp - widerDp) * metrics.density).toInt().coerceAtLeast(1)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, SPACING)
            .setBreakStrategy(strategy) // high quality, as a text view does
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUseLineSpacingFromFallbacks(true) }
            .build()
    }
}
