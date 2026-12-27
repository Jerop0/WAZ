package com.wadhakkir.core.notifications

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue

/**
 * Whether a whole text is visible in an expanded notification, measured with this phone's own font and text size. Android
 * says nothing when it cuts one, and the first thing lost is the last line: the ayah.
 */
object AlertHeight {
    /** The size of the body text of a notification, the same on every version the app supports. */
    private const val TEXT_SP = 14f
    /** Room for the text beside the header, the title and the buttons, in dp; a little is kept back. */
    private val roomDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 219f else 164f
    /** What the shade, the icon and the margins take from the width of the screen, in dp. */
    private val besideDp: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 102f else 52f

    fun textPx(context: Context): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, TEXT_SP, context.resources.displayMetrics)

    fun fits(context: Context, text: CharSequence): Boolean {
        val metrics = context.resources.displayMetrics
        val screen = context.resources.configuration.let { minOf(it.screenWidthDp, it.screenHeightDp) } * metrics.density
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT
            textSize = textPx(context)
        }
        val width = (screen - besideDp * metrics.density).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUseLineSpacingFromFallbacks(true) }
            .build()
        return layout.height <= roomDp * metrics.density
    }
}
