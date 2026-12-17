package com.wadhakkir.feature.focus.platform

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.feature.focus.data.FocusSessionEntity
import com.wadhakkir.feature.focus.domain.FocusSessionMath
import com.wadhakkir.feature.focus.domain.FocusSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Focus Mode foreground service.
 *
 * Keeps the active session alive at the OS level while the user is doing anything else
 * (closed app, other app, screen off). The persistent notification shows the dhikr-style
 * mm:ss countdown and quick Pause / Resume / Complete actions, all routed through
 * [FocusActionReceiver] so they call the repository on the main-app process.
 *
 * Timing is NOT computed here — it is read from the stored session via
 * [FocusSessionMath.progress] so every surface (Compose screen, notification, recovery
 * after process death) agrees on the same remaining time.
 */
class FocusForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observationJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // ServiceCompat picks the right overload: the three-argument one does not exist before API 29.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(
                title = "جلسة تركيز",
                content = "جارٍ التجهيز…",
                paused = false,
            ),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        observeSession()
        return START_STICKY
    }

    private fun observeSession() {
        observationJob?.cancel()
        val repo = (application as? WaDhakkirApp)?.container?.focusRepository ?: return
        observationJob = scope.launch {
            repo.observeCurrent().collectLatest { live ->
                if (live == null) {
                    // Nothing active — tear down. Terminal state updates the notification briefly
                    // then the service stops itself so Android dismisses the ongoing notification.
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification("انتهت الجلسة", "أحسنت على ما أنجزت.", paused = false, finished = true),
                    )
                    stopSelf()
                    return@collectLatest
                }
                refreshWhileActive(live)
            }
        }
    }

    /**
     * While the session is ACTIVE, refresh the notification every second so the user sees
     * mm:ss ticking. While PAUSED, show the frozen time with no ticking. Cancellation
     * happens automatically when a new session emits from the flow (collectLatest).
     */
    private suspend fun refreshWhileActive(live: FocusSessionEntity) {
        val paused = live.state == FocusSessionState.PAUSED.name
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (paused) {
            val wallFreeze = live.pauseStartedMs ?: System.currentTimeMillis()
            val remaining = FocusSessionMath.progress(live.toDomain(), wallFreeze).remainingMs
            nm.notify(NOTIFICATION_ID, buildNotification(live.title, mmss(remaining), paused = true))
            return
        }
        while (true) {
            val remaining = FocusSessionMath.progress(live.toDomain(), System.currentTimeMillis()).remainingMs
            nm.notify(NOTIFICATION_ID, buildNotification(live.title, mmss(remaining), paused = false))
            if (remaining <= 0L) return
            kotlinx.coroutines.delay(1_000L)
        }
    }

    override fun onDestroy() {
        observationJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    // ---------- Notification plumbing ------------------------------------------------------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "وقت التركيز",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "إشعار مستمر أثناء جلسة التركيز"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(
        title: String,
        content: String,
        paused: Boolean,
        finished: Boolean = false,
    ): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (paused) "متوقّفة مؤقتًا — $title" else title)
            .setContentText(content)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(!finished)
            .setContentIntent(openApp)
        if (!finished) {
            b.addAction(
                0,
                if (paused) "استئناف" else "إيقاف مؤقت",
                FocusActionReceiver.pendingIntent(this, if (paused) FocusActionReceiver.ACTION_RESUME else FocusActionReceiver.ACTION_PAUSE),
            )
            b.addAction(0, "إنهاء", FocusActionReceiver.pendingIntent(this, FocusActionReceiver.ACTION_COMPLETE))
        }
        return b.build()
    }

    companion object {
        private const val CHANNEL_ID = "focus_session_service"
        const val NOTIFICATION_ID = 201

        fun start(context: Context) {
            val intent = Intent(context, FocusForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FocusForegroundService::class.java))
        }

        private fun mmss(ms: Long): String {
            val total = (ms / 1000).coerceAtLeast(0)
            val m = total / 60
            val s = total % 60
            return "%d:%02d".format(m, s)
        }
    }
}
