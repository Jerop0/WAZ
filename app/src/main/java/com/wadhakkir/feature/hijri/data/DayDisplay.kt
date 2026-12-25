package com.wadhakkir.feature.hijri.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.hijri.domain.DayLine
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What to show and where. The lock screen is off until the user chooses it; the widget is added to the home screen by hand. */
data class DaySettings(val content: DayContent = DayContent.BOTH, val firstPage: Boolean = true, val lockScreen: Boolean = false)

/**
 * The Hijri date and the Ramadan countdown outside the app: the widget, and a silent line that stays on the lock
 * screen (most phones allow no widgets there). Written again at the start of each day, after a restart, and when a
 * setting changes. It is not one of the daily posts: no sound, no vibration.
 */
class DayDisplay(context: Context, private val ramadan: RamadanRepository, private val hijriAdjustment: suspend () -> Int) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("day_display", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        DaySettings(
            content = DayContent.entries.firstOrNull { it.name == prefs.getString("content", null) } ?: DayContent.BOTH,
            firstPage = prefs.getBoolean("first_page", true),
            lockScreen = prefs.getBoolean("lock_screen", false),
        ),
    )
    val settings: StateFlow<DaySettings> = state.asStateFlow()

    suspend fun update(next: DaySettings) {
        prefs.edit().putString("content", next.content.name).putBoolean("first_page", next.firstPage).putBoolean("lock_screen", next.lockScreen).apply()
        state.value = next
        refresh()
    }

    private suspend fun lines(): List<String> =
        DayLine.of(state.value.content, LocalDate.now(), hijriAdjustment(), ramadan.dates.value.region(ramadan.regionId.value))

    suspend fun refresh() {
        val lines = lines()
        val widgets = AppWidgetManager.getInstance(appContext)
        val placed = widgets?.getAppWidgetIds(ComponentName(appContext, DayWidget::class.java)) ?: IntArray(0)
        if (placed.isNotEmpty()) widgets.updateAppWidget(placed, view(lines))
        showOnLockScreen(lines)
        if (placed.isNotEmpty() || state.value.lockScreen) armNextDay() else alarms().cancel(nextDay())
    }

    private fun view(lines: List<String>) = RemoteViews(appContext.packageName, R.layout.day_widget).apply {
        setTextViewText(R.id.day_first, lines.first())
        setTextViewText(R.id.day_second, lines.getOrNull(1).orEmpty())
        setViewVisibility(R.id.day_second, if (lines.size > 1) View.VISIBLE else View.GONE)
        setOnClickPendingIntent(R.id.day_root, Notices.openApp(appContext, WIDGET_REQUEST, "ramadan"))
    }

    private fun showOnLockScreen(lines: List<String>) {
        val manager = NotificationManagerCompat.from(appContext)
        if (!state.value.lockScreen || !NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext)) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        AlertChannels.ensure(appContext)
        val line = NotificationCompat.Builder(appContext, AlertChannel.DAY.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(lines.first())
            .setContentText(lines.getOrNull(1))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setContentIntent(Notices.openApp(appContext, WIDGET_REQUEST, "ramadan"))
            .build()
        try {
            manager.notify(NOTIFICATION_ID, line)
        } catch (e: SecurityException) {
            Log.w(TAG, "notifications were switched off in between", e)
        }
    }

    private fun alarms() = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Shortly after midnight; not exact, because a few minutes make no difference to a date. */
    private fun armNextDay() {
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).plusSeconds(5).toInstant().toEpochMilli()
        alarms().setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, nextDay())
    }

    private fun nextDay(): PendingIntent = PendingIntent.getBroadcast(
        appContext, ALARM_REQUEST, Intent(appContext, DayChangeReceiver::class.java).setAction(ACTION_NEXT_DAY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Asks the phone to place the widget. @return false when its home screen does not offer that. */
    fun addWidget(): Boolean {
        val manager = AppWidgetManager.getInstance(appContext) ?: return false
        return manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(ComponentName(appContext, DayWidget::class.java), null, null)
    }

    companion object {
        const val NOTIFICATION_ID = 4101
        const val ACTION_NEXT_DAY = "com.wadhakkir.action.NEXT_DAY"
        private const val TAG = "WaDay"
        private const val ALARM_REQUEST = 0x04A0
        private const val WIDGET_REQUEST = 0x04A1
        internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** For the receivers: refreshes and then lets Android put the app to sleep again. */
        internal fun refresh(context: Context, pending: BroadcastReceiver.PendingResult) {
            val display = (context.applicationContext as? WaDhakkirApp)?.container?.dayDisplay
            scope.launch {
                try {
                    display?.refresh()
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "the date could not be written", e)
                } catch (e: java.io.IOException) {
                    Log.e(TAG, "the date could not be written", e)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

/** The widget of the home screen: two lines, and a tap opens «الاستعداد لرمضان». */
class DayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = DayDisplay.refresh(context, goAsync())
}

/** The start of a day, a restart, and a change of the clock or the time zone. */
class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) = DayDisplay.refresh(context, goAsync())
}
