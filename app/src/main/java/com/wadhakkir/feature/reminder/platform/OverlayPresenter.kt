package com.wadhakkir.feature.reminder.platform

import android.animation.TimeInterpolator
import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.wadhakkir.MainActivity
import com.wadhakkir.core.notifications.OverlayAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Everything the floating card shows. The thumbnail is a local cached file, never a remote URL. */
data class OverlayCard(
    val title: String,
    val body: String,
    val categoryLabel: String,
    val route: String,
    val hasVideo: Boolean = false,
    val thumbnailPath: String? = null,
)

/**
 * The optional floating reminder card (`TYPE_APPLICATION_OVERLAY`).
 *
 * Design constraints, all deliberate:
 * - One card at a time: showing a new one first removes the previous view.
 * - The window is NOT_FOCUSABLE | NOT_TOUCH_MODAL, so touches outside the card reach the app below.
 * - Every attach is paired with exactly one detach ([removeOnMain]); the view, the auto-dismiss
 *   runnable and the configuration callback are all released together.
 * - A configuration change (rotation, density, locale) or a revoked permission removes the card
 *   instead of leaving a stale window; the caller has already recorded the reminder.
 * - No autoplay and no sound: a video is represented by its thumbnail and an explicit open action.
 * - Starting the app from the card is allowed by Android because the process owns a visible window.
 *
 * All view work happens on the main thread; [show] hops there and reports whether the card is on screen.
 */
object OverlayPresenter {
    private const val TAG = "WaOverlay"
    private const val NAVY = 0xFF013956.toInt()
    private const val ACCENT = 0xFF7FD1C1.toInt()

    private val main = Handler(Looper.getMainLooper())

    private var window: WindowManager? = null
    private var card: View? = null
    private var autoDismiss: Runnable? = null
    private var callbacks: ComponentCallbacks? = null
    private var callbacksContext: Context? = null

    /** True while a card is attached. Main thread only. */
    val isShowing: Boolean get() = card != null

    /** @return true when the card is attached; false when the caller must use a normal notification. */
    suspend fun show(context: Context, content: OverlayCard, durationSec: Int): Boolean =
        withContext(Dispatchers.Main.immediate) { showOnMain(context.applicationContext, content, durationSec) }

    /** Removes any card; safe from any thread. */
    fun dismiss() {
        if (Looper.myLooper() == Looper.getMainLooper()) removeOnMain() else main.post { removeOnMain() }
    }

    /** Called on every resume/startup: a revoked permission must not leave a card behind. */
    fun dismissIfNotPermitted(context: Context) {
        if (!OverlayAccess.canDrawOverlays(context)) dismiss()
    }

    private fun showOnMain(app: Context, content: OverlayCard, durationSec: Int): Boolean {
        if (!OverlayAccess.canDrawOverlays(app)) return false
        removeOnMain() // never two cards

        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = app.resources.displayMetrics
        val width = minOf(dp(app, 340), metrics.widthPixels - dp(app, 16))
        val view = buildView(app, content)

        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Explicit RIGHT (not END): the card always slides in from the right edge of the screen.
            gravity = Gravity.TOP or Gravity.RIGHT
            x = dp(app, 8)
            y = dp(app, 96)
        }

        try {
            wm.addView(view, params)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "overlay window refused: BadToken")
            return false
        } catch (e: SecurityException) {
            Log.w(TAG, "overlay window refused: SecurityException")
            return false
        }

        window = wm
        card = view

        val callback = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = removeOnMain()
            override fun onLowMemory() = Unit
        }
        app.registerComponentCallbacks(callback)
        callbacks = callback
        callbacksContext = app

        val timeout = Runnable { removeOnMain() }
        autoDismiss = timeout
        main.postDelayed(timeout, durationSec.coerceIn(4, 60) * 1000L)

        // Slide in from the right edge.
        view.translationX = width.toFloat()
        view.alpha = 0f
        val interpolator: TimeInterpolator = DecelerateInterpolator()
        view.animate().translationX(0f).alpha(1f).setDuration(260L).setInterpolator(interpolator).start()
        return true
    }

    private fun removeOnMain() {
        autoDismiss?.let { main.removeCallbacks(it) }
        autoDismiss = null
        callbacks?.let { cb -> callbacksContext?.unregisterComponentCallbacks(cb) }
        callbacks = null
        callbacksContext = null
        val view = card
        val wm = window
        card = null
        window = null
        if (view != null && wm != null) {
            view.animate().cancel()
            try {
                wm.removeViewImmediate(view)
            } catch (e: IllegalArgumentException) {
                // The system already removed it (for example permission revoked): nothing left to release.
                Log.d(TAG, "overlay view was already detached")
            }
        }
    }

    private fun openApp(app: Context, route: String) {
        val intent = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        }
        app.startActivity(intent)
    }

    private fun buildView(app: Context, c: OverlayCard): View {
        val root = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(app, 14), dp(app, 12), dp(app, 14), dp(app, 8))
            background = GradientDrawable().apply {
                setColor(NAVY)
                cornerRadius = dp(app, 16).toFloat()
                setStroke(dp(app, 1), 0x33FFFFFF)
            }
            elevation = dp(app, 8).toFloat()
            isClickable = true
            contentDescription = c.title
            setOnClickListener {
                removeOnMain()
                openApp(app, c.route)
            }
        }

        root.addView(text(app, c.categoryLabel, 11f, ACCENT, bold = true))

        c.thumbnailPath?.let { path ->
            decodeThumbnail(path)?.let { bmp ->
                root.addView(
                    ImageView(app).apply {
                        setImageBitmap(bmp)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = c.title
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(app, 120)).apply { topMargin = dp(app, 8) },
                )
            }
        }

        root.addView(text(app, c.title, 16f, Color.WHITE, bold = true).apply { maxLines = 2 }, topMargin(app, 4))
        root.addView(
            text(app, c.body, 14f, 0xFFE6EEF2.toInt(), bold = false).apply {
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
            topMargin(app, 4),
        )

        val actions = LinearLayout(app).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val openLabel = if (c.hasVideo) "▶ مشاهدة" else "فتح"
        actions.addView(
            text(app, openLabel, 14f, ACCENT, bold = true).apply {
                setPadding(dp(app, 8), dp(app, 8), dp(app, 12), dp(app, 8))
                setOnClickListener {
                    removeOnMain()
                    openApp(app, c.route)
                }
            },
        )
        actions.addView(
            text(app, "إغلاق", 14f, 0xFFB8C7D1.toInt(), bold = false).apply {
                setPadding(dp(app, 12), dp(app, 8), dp(app, 8), dp(app, 8))
                contentDescription = "إغلاق التذكير"
                setOnClickListener { removeOnMain() }
            },
        )
        root.addView(actions, topMargin(app, 6))
        return root
    }

    private fun text(app: Context, value: String, sp: Float, color: Int, bold: Boolean): TextView = TextView(app).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.START
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun topMargin(app: Context, marginDp: Int) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(app, marginDp) }

    /** Decode a small, down-sampled preview; a missing or corrupt file simply shows no thumbnail. */
    private fun decodeThumbnail(path: String): Bitmap? {
        val file = File(path)
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 720) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
