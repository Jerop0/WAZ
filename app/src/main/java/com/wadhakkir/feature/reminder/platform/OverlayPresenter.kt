package com.wadhakkir.feature.reminder.platform

import android.animation.ValueAnimator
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
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.wadhakkir.MainActivity
import com.wadhakkir.core.notifications.OverlayAccess
import com.wadhakkir.feature.reminder.domain.OverlayEdge
import com.wadhakkir.feature.reminder.domain.OverlayGeometry
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** Everything the floating viewer shows. Media are local files/assets only, never remote URLs. */
data class OverlayCard(
    val title: String,
    /** Short preview for the compact card. */
    val body: String,
    val categoryLabel: String,
    val route: String,
    val hasVideo: Boolean = false,
    val thumbnailPath: String? = null,
    /** Complete post text for the expanded viewer. */
    val fullBody: String = body,
    /** App-private file path or `asset:///` URI of the uploaded/bundled video. */
    val videoPath: String? = null,
    /** An uploaded video exists but is not cached on the device yet. */
    val videoPending: Boolean = false,
    /** Media id of that uploaded video, for the in-overlay "download" action. Never a remote URL. */
    val videoMediaId: String? = null,
    /** The pending video is downloading right now. */
    val videoDownloading: Boolean = false,
)

/**
 * The optional floating reminder (`TYPE_APPLICATION_OVERLAY`) and in-overlay post viewer.
 *
 * - Compact state: a large readable card (title, preview, video poster, open + close actions).
 * - Expanded state: the SAME window grows into a viewer with the full title and text, and the
 *   uploaded video in a Media3 player (aspect ratio preserved, no autoplay, user-controlled play,
 *   pause and progress). Expanding never launches the app; "فتح في التطبيق" is a separate action.
 * - Drag by the header; on release the card snaps to the nearer left/right edge. Edge and vertical
 *   position are remembered.
 * - A prominent close button is always visible. The auto-dismiss duration (user preference) applies
 *   only to the untouched compact card; touching, dragging or expanding cancels it.
 * - One overlay at a time. A new reminder replaces an untouched compact card, but never interrupts
 *   a viewer the user is reading/watching: then [show] returns false and the caller falls back to
 *   an ordinary notification.
 * - Every attach is paired with one detach; the player, timers and callbacks are released together.
 *   A configuration change re-lays the window out; a revoked permission removes it.
 */
object OverlayPresenter {
    private const val TAG = "WaOverlay"
    private const val NAVY = 0xFF013956.toInt()
    private const val ACCENT = 0xFF7FD1C1.toInt()
    private const val TEXT = 0xFFE6EEF2.toInt()
    private const val MUTED = 0xFFB8C7D1.toInt()
    private const val POSITION_PREFS = "wa_overlay_position"

    private val main = Handler(Looper.getMainLooper())

    private var window: WindowManager? = null
    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var content: OverlayCard? = null
    private var expanded = false
    private var touched = false
    private var player: ExoPlayer? = null
    private var autoDismiss: Runnable? = null
    private var callbacks: ComponentCallbacks? = null
    private var appContext: Context? = null
    private val watchScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watchJob: Job? = null

    /** True while an overlay is attached. Main thread only. */
    val isShowing: Boolean get() = root != null

    /** @return true when the overlay is attached; false when the caller must use a normal notification. */
    suspend fun show(context: Context, content: OverlayCard, durationSec: Int): Boolean =
        withContext(Dispatchers.Main.immediate) { showOnMain(context.applicationContext, content, durationSec) }

    /** Removes any overlay; safe from any thread. */
    fun dismiss() {
        if (Looper.myLooper() == Looper.getMainLooper()) removeOnMain() else main.post { removeOnMain() }
    }

    /** Called on every resume/startup: a revoked permission must not leave a window behind. */
    fun dismissIfNotPermitted(context: Context) {
        if (!OverlayAccess.canDrawOverlays(context)) dismiss()
    }

    private fun showOnMain(app: Context, c: OverlayCard, durationSec: Int): Boolean {
        if (!OverlayAccess.canDrawOverlays(app)) {
            removeOnMain()
            return false
        }
        // Never interrupt someone reading or watching; never show two overlays.
        if (root != null && (expanded || touched)) return false
        removeOnMain()

        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = app.resources.displayMetrics
        val (edge, savedY) = loadPosition(app, defaultY = dp(app, 96))
        val frame = OverlayGeometry.frame(
            expanded = false, edge = edge, y = savedY, measuredHeight = dp(app, 260),
            screenW = metrics.widthPixels, screenH = metrics.heightPixels, density = metrics.density,
        )
        val lp = WindowManager.LayoutParams(
            frame.width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT // x is measured from the left edge
            x = frame.x
            y = frame.y
        }

        val view = container(app)
        appContext = app
        content = c
        expanded = false
        touched = false
        root = view
        params = lp
        window = wm
        fillCompact(app, view, c)

        try {
            wm.addView(view, lp)
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "overlay window refused: BadToken")
            clearState()
            return false
        } catch (e: SecurityException) {
            Log.w(TAG, "overlay window refused: SecurityException")
            clearState()
            return false
        }

        val callback = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = relayout()
            override fun onLowMemory() = Unit
        }
        app.registerComponentCallbacks(callback)
        callbacks = callback

        val timeout = Runnable { if (!expanded && !touched) removeOnMain() }
        autoDismiss = timeout
        main.postDelayed(timeout, durationSec.coerceIn(4, 60) * 1000L)

        // Slide in from the docked edge.
        val offset = if (edge == OverlayEdge.RIGHT) frame.width.toFloat() else -frame.width.toFloat()
        view.translationX = offset
        view.alpha = 0f
        view.animate().translationX(0f).alpha(1f).setDuration(260L).setInterpolator(DecelerateInterpolator()).start()
        return true
    }

    // --- states ------------------------------------------------------------------------------------

    private fun fillCompact(app: Context, view: LinearLayout, c: OverlayCard) {
        view.removeAllViews()
        view.addView(header(app, c.categoryLabel))

        poster(app, c, heightDp = 180)?.let { posterView ->
            posterView.setOnClickListener { expand() }
            view.addView(posterView)
        }
        view.addView(
            text(app, c.title, 18f, Color.WHITE, bold = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END },
            matchWidth(app, topMarginDp = 8),
        )
        view.addView(
            text(app, c.body, 15f, TEXT, bold = false).apply {
                maxLines = 4
                ellipsize = android.text.TextUtils.TruncateAt.END
                setOnClickListener { expand() }
            },
            matchWidth(app, topMarginDp = 4),
        )
        if (c.videoPending) view.addView(text(app, pendingVideoText(c), 12f, MUTED, bold = false), matchWidth(app, 4))

        val actions = row(app)
        actions.addView(pill(app, if (c.videoPath != null) "▶ مشاهدة" else "قراءة المنشور", primary = true) { expand() })
        if (c.videoPending && !c.videoDownloading && c.videoMediaId != null) {
            actions.addView(pill(app, "⬇ تنزيل الفيديو", primary = false) { requestVideo() })
        }
        actions.addView(pill(app, "فتح في التطبيق", primary = false) { openInApp() })
        view.addView(actions, matchWidth(app, topMarginDp = 10))
    }

    private fun expand() {
        val app = appContext ?: return
        val view = root ?: return
        val c = content ?: return
        if (expanded) return
        expanded = true
        cancelAutoDismiss()

        view.removeAllViews()
        view.addView(header(app, c.categoryLabel))

        val videoPath = c.videoPath
        if (videoPath != null) {
            view.addView(videoBox(app, c, videoPath))
        } else {
            poster(app, c, heightDp = 200)?.let { view.addView(it) }
        }

        val scroll = ScrollView(app).apply { isFillViewport = false; isVerticalScrollBarEnabled = true }
        val column = LinearLayout(app).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        column.addView(text(app, c.title, 19f, Color.WHITE, bold = true), matchWidth(app, topMarginDp = 4))
        column.addView(
            text(app, c.fullBody, 16f, TEXT, bold = false).apply { setLineSpacing(0f, 1.35f) },
            matchWidth(app, topMarginDp = 8),
        )
        if (c.videoPending) {
            column.addView(text(app, pendingVideoText(c), 12f, MUTED, bold = false), matchWidth(app, 8))
            watchPendingVideo()
        }
        scroll.addView(column)
        view.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(app, 8) })

        val actions = row(app)
        if (c.videoPending && !c.videoDownloading && c.videoMediaId != null) {
            actions.addView(pill(app, "⬇ تنزيل الفيديو", primary = false) { requestVideo() })
        }
        actions.addView(pill(app, "فتح في التطبيق", primary = false) { openInApp() })
        actions.addView(pill(app, "إغلاق", primary = true) { removeOnMain() })
        view.addView(actions, matchWidth(app, topMarginDp = 8))

        relayout()
    }

    private fun pendingVideoText(c: OverlayCard): String =
        if (c.videoDownloading) "جارٍ تنزيل الفيديو… يمكنك قراءة النص الآن، وسيعمل الفيديو هنا عند اكتماله."
        else "الفيديو غير منزَّل على هذا الجهاز بعد. النص متاح الآن."

    /**
     * Queue this post's video ("download now"); it runs only with a connection. The overlay stays open
     * (the app is not opened) and switches to the player when the verified file is ready.
     */
    private fun requestVideo() {
        val app = appContext ?: return
        val c = content ?: return
        val mediaId = c.videoMediaId ?: return
        com.wadhakkir.feature.content.sync.MediaDownloadScheduler.downloadNow(app, mediaId)
        content = c.copy(videoDownloading = true)
        touched = true
        cancelAutoDismiss()
        val wasExpanded = expanded
        expanded = false
        if (wasExpanded) expand() else root?.let { fillCompact(app, it, content!!) }
    }

    /** While the expanded viewer waits for a video, check the local cache every few seconds. */
    private fun watchPendingVideo() {
        val mediaId = content?.videoMediaId ?: return
        watchJob?.cancel()
        watchJob = watchScope.launch {
            while (true) {
                delay(3_000)
                val app = appContext ?: return@launch
                val row = runCatching {
                    (app as com.wadhakkir.WaDhakkirApp).container.contentLibraryRepository.media(mediaId)
                }.getOrNull()
                val path = row?.takeIf { it.state == com.wadhakkir.feature.content.data.MediaState.DOWNLOADED }?.localPath
                if (path != null && File(path).isFile) {
                    val c = content ?: return@launch
                    content = c.copy(videoPath = path, videoPending = false, videoDownloading = false)
                    expanded = false
                    expand() // rebuilds the viewer with the Media3 player for the local file
                    return@launch
                }
                val downloading = row?.state == com.wadhakkir.feature.content.data.MediaState.DOWNLOADING
                val current = content
                if (current != null && current.videoDownloading != downloading) {
                    content = current.copy(videoDownloading = downloading)
                }
            }
        }
    }

    // --- building blocks ---------------------------------------------------------------------------

    private fun container(app: Context) = LinearLayout(app).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(app, 16), dp(app, 10), dp(app, 16), dp(app, 12))
        background = GradientDrawable().apply {
            setColor(NAVY)
            cornerRadius = dp(app, 20).toFloat()
            setStroke(dp(app, 1), 0x33FFFFFF)
        }
        elevation = dp(app, 10).toFloat()
        isClickable = true
    }

    /** Category label + drag grip + a large, always-visible close button. */
    private fun header(app: Context, label: String): View {
        val bar = row(app).apply {
            gravity = Gravity.CENTER_VERTICAL
            contentDescription = "اسحب لتحريك التذكير"
        }
        bar.addView(
            text(app, label, 12f, ACCENT, bold = true),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        bar.addView(text(app, "⠿", 18f, MUTED, bold = false).apply { setPadding(dp(app, 8), 0, dp(app, 8), 0) })
        val close = TextView(app).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            contentDescription = "إغلاق التذكير"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x33FFFFFF)
            }
            setOnClickListener { removeOnMain() }
        }
        bar.addView(close, LinearLayout.LayoutParams(dp(app, 44), dp(app, 44)))
        bar.setOnTouchListener(dragListener(app))
        return bar
    }

    private fun poster(app: Context, c: OverlayCard, heightDp: Int): View? {
        val bmp = c.thumbnailPath?.let { decodeThumbnail(it) }
        if (bmp == null && !c.hasVideo) return null
        val frame = FrameLayout(app).apply {
            background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(app, 12).toFloat() }
            clipToOutline = true
        }
        if (bmp != null) {
            frame.addView(
                ImageView(app).apply {
                    setImageBitmap(bmp)
                    scaleType = ImageView.ScaleType.FIT_CENTER // never crop or upscale-crop the poster
                    contentDescription = c.title
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        if (c.hasVideo) {
            frame.addView(
                text(app, "▶", 34f, Color.WHITE, bold = true).apply { gravity = Gravity.CENTER },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
            )
        }
        frame.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(app, heightDp)).apply { topMargin = dp(app, 8) }
        return frame
    }

    /** Media3 player in a box that follows the video's own aspect ratio (bounded by screen height). */
    private fun videoBox(app: Context, c: OverlayCard, path: String): View {
        val metrics = app.resources.displayMetrics
        val boxWidth = OverlayGeometry.expandedWidth(metrics.widthPixels, metrics.density) - dp(app, 32)
        val maxHeight = (metrics.heightPixels * 0.4f).toInt()
        val frame = FrameLayout(app).apply {
            setBackgroundColor(Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, minOf(boxWidth * 9 / 16, maxHeight))
                .apply { topMargin = dp(app, 8) }
        }
        val uri = if (path.startsWith("asset:///")) Uri.parse(path) else Uri.fromFile(File(path))
        val exo = ExoPlayer.Builder(app).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = false // no autoplay, no sound until the user presses play
            prepare()
        }
        player = exo
        val playerView = PlayerView(app).apply {
            this.player = exo
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowNextButton(false)
            setShowPreviousButton(false)
            contentDescription = "فيديو المنشور"
        }
        frame.addView(playerView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val posterImage = c.thumbnailPath?.let { decodeThumbnail(it) }?.let { bmp ->
            ImageView(app).apply {
                setImageBitmap(bmp)
                scaleType = ImageView.ScaleType.FIT_CENTER
                isClickable = false
            }.also { frame.addView(it, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
        }
        val error = text(app, "تعذّر تشغيل الفيديو المحفوظ.", 13f, MUTED, bold = false).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        frame.addView(error, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        exo.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width <= 0 || videoSize.height <= 0) return
                val ratio = videoSize.height.toFloat() * videoSize.pixelWidthHeightRatio.let { if (it > 0f) 1f / it else 1f } / videoSize.width
                val h = (boxWidth * ratio).toInt().coerceIn(dp(app, 120), maxHeight)
                frame.layoutParams = (frame.layoutParams as LinearLayout.LayoutParams).apply { height = h }
                frame.requestLayout()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) posterImage?.visibility = View.GONE
            }

            override fun onRenderedFirstFrame() {
                posterImage?.visibility = View.GONE
            }

            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                Log.w(TAG, "overlay video failed: ${e.errorCodeName}")
                error.visibility = View.VISIBLE
            }
        })
        return frame
    }

    private fun row(app: Context) = LinearLayout(app).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
    }

    private fun pill(app: Context, label: String, primary: Boolean, onClick: () -> Unit): View =
        text(app, label, 15f, if (primary) NAVY else Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(app, 44)
            setPadding(dp(app, 16), dp(app, 10), dp(app, 16), dp(app, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(app, 22).toFloat()
                if (primary) setColor(ACCENT) else { setColor(Color.TRANSPARENT); setStroke(dp(app, 1), MUTED) }
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(app, 8)
            }
            setOnClickListener { onClick() }
        }

    private fun text(app: Context, value: String, sp: Float, color: Int, bold: Boolean): TextView = TextView(app).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.START
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun matchWidth(app: Context, topMarginDp: Int) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = dp(app, topMarginDp) }

    // --- window management ---------------------------------------------------------------------------

    /** Re-apply size and position for the current state (after expand, rotation or a drag). */
    private fun relayout() {
        val app = appContext ?: return
        val view = root ?: return
        val lp = params ?: return
        val wm = window ?: return
        if (!OverlayAccess.canDrawOverlays(app)) { removeOnMain(); return }
        val m = app.resources.displayMetrics
        val edge = OverlayGeometry.snapEdge(lp.x + lp.width / 2, m.widthPixels)
        val frame = OverlayGeometry.frame(expanded, edge, lp.y, view.height.coerceAtLeast(dp(app, 200)), m.widthPixels, m.heightPixels, m.density)
        lp.width = frame.width
        lp.height = frame.height ?: WindowManager.LayoutParams.WRAP_CONTENT
        lp.x = frame.x
        lp.y = frame.y
        try { wm.updateViewLayout(view, lp) } catch (_: IllegalArgumentException) { clearState() }
    }

    private fun dragListener(app: Context): View.OnTouchListener = object : View.OnTouchListener {
        private val slop = ViewConfiguration.get(app).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val lp = params ?: return false
            val wm = window ?: return false
            val view = root ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; dragging = false
                    touched = true
                    cancelAutoDismiss()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        lp.x = startX + dx.toInt()
                        lp.y = startY + dy.toInt()
                        try { wm.updateViewLayout(view, lp) } catch (_: IllegalArgumentException) { }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (dragging) snapToEdge(app) else v.performClick()
                    dragging = false
                    return true
                }
            }
            return false
        }
    }

    private fun snapToEdge(app: Context) {
        val lp = params ?: return
        val wm = window ?: return
        val view = root ?: return
        val m = app.resources.displayMetrics
        val edge = OverlayGeometry.snapEdge(lp.x + lp.width / 2, m.widthPixels)
        val targetX = OverlayGeometry.xFor(edge, lp.width, m.widthPixels, m.density)
        val h = if (lp.height > 0) lp.height else view.height
        lp.y = OverlayGeometry.clampY(lp.y, h, m.heightPixels, m.density)
        savePosition(app, edge, lp.y)
        ValueAnimator.ofInt(lp.x, targetX).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                if (root !== view) { cancel(); return@addUpdateListener }
                lp.x = a.animatedValue as Int
                try { wm.updateViewLayout(view, lp) } catch (_: IllegalArgumentException) { cancel() }
            }
            start()
        }
    }

    private fun openInApp() {
        val app = appContext ?: return
        val route = content?.route ?: return
        removeOnMain()
        val intent = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        }
        app.startActivity(intent)
    }

    private fun cancelAutoDismiss() {
        autoDismiss?.let { main.removeCallbacks(it) }
        autoDismiss = null
    }

    private fun removeOnMain() {
        cancelAutoDismiss()
        val view = root
        val wm = window
        clearState()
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

    /** Releases the player and every reference; does not touch the window manager. */
    private fun clearState() {
        watchJob?.cancel()
        watchJob = null
        player?.let { p ->
            runCatching { p.stop() }
            p.release()
        }
        player = null
        callbacks?.let { cb -> appContext?.unregisterComponentCallbacks(cb) }
        callbacks = null
        root = null
        window = null
        params = null
        content = null
        expanded = false
        touched = false
        appContext = null
    }

    // --- persistence & media helpers ----------------------------------------------------------------

    private fun loadPosition(app: Context, defaultY: Int): Pair<OverlayEdge, Int> {
        val sp = app.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE)
        val edge = runCatching { OverlayEdge.valueOf(sp.getString("edge", null) ?: "RIGHT") }.getOrDefault(OverlayEdge.RIGHT)
        return edge to sp.getInt("y", defaultY)
    }

    private fun savePosition(app: Context, edge: OverlayEdge, y: Int) {
        app.getSharedPreferences(POSITION_PREFS, Context.MODE_PRIVATE).edit().putString("edge", edge.name).putInt("y", y).apply()
    }

    /** Decode a down-sampled preview; a missing or corrupt file simply shows no poster. */
    private fun decodeThumbnail(path: String): Bitmap? {
        val file = File(path)
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 1080) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
