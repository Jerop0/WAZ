package com.wadhakkir.feature.quran.khatma

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wadhakkir.R
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.notice.data.Notices
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The one reminder of the day for the wird of the Quran: off until the user chooses a time, and silent when the part is done. */
class KhatmaReminder(context: Context) {
    private val app = context.applicationContext
    private val prefs = KhatmaPrefs(app)

    suspend fun schedule() {
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val now = LocalTime.now()
        val at = if (!NotificationGate.masterEnabled) null else KhatmaPlan.remindsAt(prefs.state.first(), WaDates.todayEpochDay(), now.hour * 60 + now.minute)
        val alarm = PendingIntent.getBroadcast(
            app, REQUEST, Intent(app, KhatmaReminderReceiver::class.java).setAction(ACTION), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(alarm)
        if (at == null) return
        val ms = LocalDate.ofEpochDay(at.first).atTime(at.second / 60, at.second % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // A reminder to read does not need its exact minute, so the phone may join it with its other work.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, alarm)
    }

    suspend fun deliver() {
        val s = prefs.state.first()
        val today = WaDates.todayEpochDay()
        val nowMinute = LocalTime.now().let { it.hour * 60 + it.minute }
        val wanted = s.reminderMinute ?: return
        // Not hours later, after the phone was off, and not when the part was read meanwhile.
        if (nowMinute - wanted !in 0..LATEST || KhatmaPlan.remindsAt(s, today, wanted - 1)?.first != today) return
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(app)) return
        AlertChannels.ensure(app)
        if (!NotificationAccess.isChannelEnabled(app, CHANNEL)) return
        val left = s.partTo - s.reached
        val text = if (s.planned && s.partDay == today && left > 0) "الصفحة ${WaDates.formatNumber(s.nextPage.toLong())}، وبقي من ورد اليوم ${pages(left)}." else "هذا وقت القراءة الذي اخترته."
        val open = PendingIntent.getActivity(
            app, REQUEST, Notices.appIntent(app, ROUTE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val built = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(ContextCompat.getColor(app, R.color.notification_accent))
            .setContentTitle("وردك من القرآن").setContentText(text).setAutoCancel(true).setContentIntent(open).setCategory(NotificationCompat.CATEGORY_REMINDER).build()
        try {
            NotificationManagerCompat.from(app).notify(REQUEST, built)
        } catch (_: SecurityException) {
            // The permission was taken back a moment ago.
        }
    }

    companion object {
        /** AlertChannel.QURAN, see the wiring notes. */
        const val CHANNEL = "quran_wird_quiet"
        const val ACTION = "com.wadhakkir.action.QURAN_WIRD"
        /** The route of the القرآن tab. */
        const val ROUTE = "quran"
        private const val REQUEST = 0x04B0
        private const val LATEST = 90

        internal fun pages(n: Int): String = when (n) {
            1 -> "صفحة واحدة"
            2 -> "صفحتان"
            else -> WaDates.formatNumber(n.toLong()) + if (n % 100 in 3..10) " صفحات" else " صفحة"
        }
    }
}

/** The alarm, and arming it again after a restart, an update or a change of the clock. */
class KhatmaReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val reminder = KhatmaReminder(context)
        scope.launch {
            try {
                if (intent?.action == KhatmaReminder.ACTION) reminder.deliver()
                reminder.schedule()
            } catch (e: java.io.IOException) {
                Log.e("WaKhatma", "reminder failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
