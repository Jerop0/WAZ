package com.wadhakkir.feature.protectedday.platform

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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps the UsageStats-based detector alive while Protected Day
 * is active. Receivers start it only when `ProtectedDay.shouldRunDetector` holds, and it stops itself
 * within a minute once that is no longer true (released, emergency exit, access revoked).
 *
 * A persistent notification is shown so the user knows restriction is active. The
 * notification is *not* a marketing channel — it is low-interruption and provides a
 * quick path back to the app.
 */
class RestrictionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun manager(): ProtectedDayRestrictionManager? =
        (application as? WaDhakkirApp)?.container?.protectedDayRestrictionManager

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        // ServiceCompat picks the right overload: the three-argument one does not exist before API 29.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        val manager = manager()
        if (manager == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        manager.startUsageStatsPolling()
        watchGate(manager)
        return START_STICKY
    }

    /** Stops the service by itself as soon as it has nothing left to do for the user. */
    private fun watchGate(manager: ProtectedDayRestrictionManager) {
        val container = (application as? WaDhakkirApp)?.container ?: return
        watchJob?.cancel()
        watchJob = scope.launch {
            while (true) {
                val repository = container.protectedDayRepository
                val plan = repository.getOrCreateSnapshot(repository.todayEpochDay())
                if (!manager.shouldRunDetector(plan, container.appSelectionRepository.settings.first())) {
                    stopSelf()
                    return@launch
                }
                delay(GATE_CHECK_MS)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        manager()?.stopUsageStatsPolling()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "يوم محمي",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "إشعار مستمر عندما يكون يومك محميًا"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("يومك محمي")
            .setContentText("التطبيقات المقيدة مغلقة حتى تُكمل التزاماتك المطلوبة.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(openApp)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "protected_day_service"
        private const val NOTIFICATION_ID = 101
        private const val GATE_CHECK_MS = 60_000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RestrictionService::class.java))
            } catch (e: IllegalStateException) {
                // Android 12+ may refuse a background start; protection resumes on the next allowed start.
                Log.w("WaRestriction", "foreground start refused: ${e.javaClass.simpleName}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RestrictionService::class.java))
        }
    }
}
