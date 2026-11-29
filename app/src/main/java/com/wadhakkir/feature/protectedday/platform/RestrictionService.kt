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
import androidx.core.app.NotificationCompat
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp

/**
 * Foreground service that keeps the UsageStats-based detector alive while Protected Day
 * is active. It is started/stopped by the app and receivers when today's gate status changes.
 *
 * A persistent notification is shown so the user knows restriction is active. The
 * notification is *not* a marketing channel — it is low-interruption and provides a
 * quick path back to the app.
 */
class RestrictionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    private fun manager(): ProtectedDayRestrictionManager? =
        (application as? WaDhakkirApp)?.container?.protectedDayRestrictionManager

    override fun onCreate() {
        super.onCreate()
        createChannel()
        manager()?.startUsageStatsPolling()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            },
        )
        manager()?.startUsageStatsPolling()
        return START_STICKY
    }

    override fun onDestroy() {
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

        fun start(context: Context) {
            val intent = Intent(context, RestrictionService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RestrictionService::class.java))
        }
    }
}
