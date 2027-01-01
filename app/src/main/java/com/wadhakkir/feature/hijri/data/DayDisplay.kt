package com.wadhakkir.feature.hijri.data

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wadhakkir.R
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.notifications.AlertChannel
import com.wadhakkir.core.notifications.AlertChannels
import com.wadhakkir.core.notifications.AlertHeight
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.azkar.data.AzkarItem
import com.wadhakkir.feature.hijri.domain.DayContent
import com.wadhakkir.feature.hijri.domain.DayLine
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.prayer.data.PrayerLocation
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.ramadan.data.RamadanRepository
import com.wadhakkir.feature.widget.PhoneLine
import com.wadhakkir.feature.widget.PhoneLines
import com.wadhakkir.feature.widget.PhoneRuler
import com.wadhakkir.feature.widget.PhoneScreen
import com.wadhakkir.feature.widget.PhoneState
import com.wadhakkir.feature.widget.PhoneTurns
import com.wadhakkir.feature.widget.WidgetSize
import com.wadhakkir.feature.widget.WidgetViews
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What to show and where. The lock screen is off until the user chooses it; the widget is added to the home screen by hand. */
data class DaySettings(val content: DayContent = DayContent.BOTH, val firstPage: Boolean = true, val lockScreen: Boolean = false)

/** What the widgets need from the rest of the app. */
class PhoneSources(
    val place: suspend () -> PrayerLocation, val use24h: suspend () -> Boolean, val prayers: PrayerRepository, val adhkar: () -> List<AzkarItem>,
)

/**
 * The app on the phone's own screens: three widgets, and a silent line that stays on the lock screen (most phones allow no widgets
 * there). What is left until the next time runs by itself in a counter of Android. Everything is written again every five minutes while a
 * widget is there, with an alarm that never wakes the phone; also when the screen goes on, at the start of a day, after a restart,
 * and when a setting changes. No sound and no vibration. Whatever fails here is logged, and the last good widget stays on the screen.
 */
class DayDisplay(context: Context, private val ramadan: RamadanRepository, private val sources: PhoneSources, private val hijriAdjustment: suspend () -> Int) {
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
    private val writing = Mutex()

    suspend fun update(next: DaySettings) {
        prefs.edit().putString("content", next.content.name).putBoolean("first_page", next.firstPage).putBoolean("lock_screen", next.lockScreen).apply()
        state.value = next
        refresh()
    }

    private val adhkar: List<PhoneLine> by lazy { PhoneLines.adhkar(sources.adhkar()) }

    private suspend fun read(): PhoneState {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val day = WaDates.todayEpochDay()
        val both = DayLine.of(DayContent.BOTH, LocalDate.now(), hijriAdjustment(), ramadan.dates.value.region(ramadan.regionId.value))
        val next = PhoneState.next(sources.place(), now, zone)
        val clock = java.time.LocalTime.now(zone)
        val row = sources.prayers.observeToday(day).first()
        return PhoneState(
            day = day, hijri = both.first(), ramadan = both.getOrNull(1),
            use24h = sources.use24h(), times = next?.first.orEmpty(), nowMinute = clock.hour * 60 + clock.minute, next = next?.second, nextAtMs = next?.third ?: 0,
            done = PrayerName.entries.filter { row?.isDone(it) == true }.toSet(),
        )
    }

    /** Gives each screen its sentence: a new one for those in [advance], and for one whose sentence has no room or no hour any more. */
    private fun withLines(s: PhoneState, sizes: Map<PhoneWidget, List<WidgetSize>>, advance: Set<PhoneScreen>): PhoneState {
        val ruler = PhoneRuler(appContext)
        val all = PhoneLines.of(WorshipLibraryStore.current(appContext), adhkar, s.nowMinute)
        val before = PhoneTurns.parse(prefs.getString(TURNS, null))
        var turns = before
        fun turn(screen: PhoneScreen, isThere: Boolean, fits: (String) -> Boolean): PhoneTurns.Turn? {
            val found = if (!isThere) null else (if (screen in advance) null else turns.now(screen, all, fits)) ?: turns.next(screen, all, Random.Default, fits)
            turns = found?.turns ?: turns.without(screen)
            return found
        }
        val widget = turn(PhoneScreen.WIDGET, PhoneWidget.NEXT in sizes) { WidgetViews.hasRoom(it, sizes.getValue(PhoneWidget.NEXT), s, ruler) }
        val lock = turn(PhoneScreen.LOCK, state.value.lockScreen) { hasLockRow(appContext, it) }
        val dhikr = turn(PhoneScreen.DHIKR, PhoneWidget.DHIKR in sizes) { WidgetViews.dhikrHasRoom(it, sizes.getValue(PhoneWidget.DHIKR), ruler) }
        if (turns != before) prefs.edit().putString(TURNS, turns.toJson()).apply()
        return s.copy(
            line = widget?.text.orEmpty(), lock = lock?.text.orEmpty(), lockWhole = lock?.line?.forms?.first().orEmpty(),
            dhikr = dhikr?.text ?: adhkar.minByOrNull { PhoneLines.letters(it.forms.first()) }?.forms?.first().orEmpty(),
        )
    }

    /** The widgets that lie on a screen of the phone now. */
    fun placed(): Set<PhoneWidget> = PhoneWidget.entries.filter { idsOf(it).isNotEmpty() }.toSet()

    private fun idsOf(w: PhoneWidget): IntArray = AppWidgetManager.getInstance(appContext)?.getAppWidgetIds(ComponentName(appContext, w.provider)) ?: IntArray(0)

    /**
     * Writes everything again; the screens in [advance] get a new sentence. Never throws: a database that is busy, a launcher that refuses
     * or a right that was taken away leaves the last good widget where it is, and the next round comes all the same.
     */
    suspend fun refresh(advance: Set<PhoneScreen> = emptySet()) = writing.withLock {
        var nextAt: Long? = null
        var isNeeded = true
        keepRunning(TAG, "writing the widgets") {
            val widgets = placed()
            isNeeded = widgets.isNotEmpty() || state.value.lockScreen
            if (isNeeded) {
                // First of all, so that a round which is broken off is not the last one.
                arm(true, null)
                val manager = AppWidgetManager.getInstance(appContext)
                val sizes = widgets.associateWith { w -> idsOf(w).flatMap { WidgetViews.sizes(manager.getAppWidgetOptions(it)) }.distinct() }
                val now = withLines(read(), sizes, advance)
                nextAt = now.nextAtMs.takeIf { now.next != null }
                // One that the launcher refuses does not hold the others up.
                for (w in widgets) for (id in idsOf(w)) keepRunning(TAG, "the widget ${w.name}") { manager.updateAppWidget(id, WidgetViews.of(appContext, w, now, manager.getAppWidgetOptions(id))) }
                showOnLockScreen(now)
            }
        }
        keepRunning(TAG, "the next round of the widgets") { arm(isNeeded, nextAt) }
        Unit
    }

    /** The start of the next day, and five minutes or the next prayer. It waits for a phone that sleeps, and Android may move it a little. */
    private fun arm(isNeeded: Boolean, nextAtMs: Long?) {
        if (!isNeeded) {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
            alarms().cancel(nextDay())
            alarms().cancel(soon())
            return
        }
        armNextDay()
        alarms().set(AlarmManager.RTC, PhoneState.nextRefresh(System.currentTimeMillis(), nextAtMs), soon())
    }

    suspend fun nextDhikr() = refresh(setOf(PhoneScreen.DHIKR))

    /** The mark of «زادي اليوم». Yesterday's widget marks nothing, and neither does a prayer whose time has not come. */
    suspend fun toggle(prayer: PrayerName, day: Long) {
        val now = read()
        if (day == now.day && now.canMark(prayer)) sources.prayers.setDone(day, prayer, prayer !in now.done)
        refresh()
    }

    /** The next prayer and its time, one whole sentence, and in small letters the Hijri date alone. */
    private fun showOnLockScreen(now: PhoneState) {
        val manager = NotificationManagerCompat.from(appContext)
        if (!state.value.lockScreen || !NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(appContext)) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        AlertChannels.ensure(appContext)
        try {
            manager.notify(NOTIFICATION_ID, lockScreenLine(appContext, now))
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

    private fun soon(): PendingIntent = PendingIntent.getBroadcast(
        appContext, SOON_REQUEST, Intent(appContext, DayChangeReceiver::class.java).setAction(ACTION_SOON), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** While the app runs it hears that the screen goes on, and that the letters or the colours of the phone are others; nothing is kept alive for it. */
    fun listenForScreen() {
        ContextCompat.registerReceiver(appContext, object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) = refresh(context, goAsync()) {
                if (placed().isNotEmpty() || state.value.lockScreen) refresh(if (intent?.action == Intent.ACTION_SCREEN_ON) EVERY_SCREEN else emptySet())
            }
        }, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_CONFIGURATION_CHANGED) }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Whether this phone lets an app ask for a widget at all. */
    fun canAdd(): Boolean = AppWidgetManager.getInstance(appContext)?.isRequestPinAppWidgetSupported == true

    /** Asks the phone to place a widget; the phone asks the user once more. @return false when its home screen does not offer that. */
    fun add(widget: PhoneWidget): Boolean = canAdd() && try {
        AppWidgetManager.getInstance(appContext).requestPinAppWidget(ComponentName(appContext, widget.provider), null, null)
    } catch (e: IllegalStateException) {
        Log.w(TAG, "the phone did not take the request", e)
        false
    }

    /** «لا أريد» on the card of اليوم. */
    var offerDeclined: Boolean
        get() = prefs.getBoolean("offer_declined", false)
        set(value) { prefs.edit().putBoolean("offer_declined", value).apply() }

    companion object {
        const val NOTIFICATION_ID = 4101
        const val ACTION_NEXT_DAY = "com.wadhakkir.action.NEXT_DAY"
        private const val ACTION_SOON = "com.wadhakkir.action.WIDGETS_SOON"
        private const val SOON_REQUEST = 0x04A2
        private const val TURNS = "phone_turns"
        /** What stands beside a line on the lock screen: the icon, the arrow and the edges. In dp. */
        private const val BESIDE_LOCK_TEXT = 150
        private const val WIDEST_LOCK = 600
        private const val LONGEST_MS = 8_000L
        internal val EVERY_SCREEN = PhoneScreen.entries.toSet()
        private const val TAG = "WaDay"
        private const val ALARM_REQUEST = 0x04A0
        private const val WIDGET_REQUEST = 0x04A1
        internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Whether a sentence stands whole in its one row on the lock screen. */
        fun hasLockRow(context: Context, line: String): Boolean =
            AlertHeight.isOneRow(context, line, minOf(context.resources.configuration.screenWidthDp, WIDEST_LOCK) - BESIDE_LOCK_TEXT)

        /** What stands on the lock screen, for the notification and for the pictures of the tests. */
        fun lockScreenLine(context: Context, now: PhoneState): Notification {
            val next = now.nextAr
            return NotificationCompat.Builder(context, AlertChannel.DAY.id)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(next ?: now.hijri)
                .setContentText(now.lock)
                .setSubText(now.hijri.takeIf { next != null })
                .setStyle(NotificationCompat.BigTextStyle().bigText(now.lockWhole))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setSilent(true).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(next != null)
                .apply { if (next != null) setWhen(now.nextAtMs).setUsesChronometer(true).setChronometerCountDown(true) }
                .setContentIntent(Notices.openApp(context, WIDGET_REQUEST, "today"))
                .build()
        }

        /**
         * For the receivers: does [work], and then lets Android put the app to sleep. Nothing that fails in it closes the app, and it ends
         * before Android counts the receiver as not answering.
         */
        internal fun refresh(context: Context, pending: BroadcastReceiver.PendingResult?, work: suspend (DayDisplay) -> Unit = { it.refresh() }) {
            val display = (context.applicationContext as? WaDhakkirApp)?.container?.dayDisplay
            scope.launch {
                try {
                    keepRunning(TAG, "the widgets") { display?.let { withTimeoutOrNull(LONGEST_MS) { work(it) } } }
                } finally {
                    pending?.finish()
                }
            }
        }
    }
}

/** The widgets. [DayWidget] keeps the name it had as the widget of the date, so those already on a screen go on working. */
enum class PhoneWidget(val titleAr: String, val aboutAr: String, val provider: Class<out AppWidgetProvider>) {
    NEXT("الصلاة القادمة والتاريخ", "والوقت الباقي، وسطر يتغيّر", DayWidget::class.java),
    DHIKR("الأذكار", "ذكر جديد كل ٥ دقائق", DhikrWidget::class.java),
    PRAYERS("صلوات اليوم", "علّم على ما صلّيت", PrayersWidget::class.java),
}

/** Every widget is written by [DayDisplay]. A change of its size writes it again, in the form that fits. */
abstract class PhoneWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = DayDisplay.refresh(context, goAsync())
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = DayDisplay.refresh(context, goAsync())
    override fun onDisabled(context: Context) = DayDisplay.refresh(context, goAsync())
}

class DayWidget : PhoneWidgetProvider()
class DhikrWidget : PhoneWidgetProvider()
class PrayersWidget : PhoneWidgetProvider()

/** A touch on a widget that stays outside the app: the next dhikr, or the mark of a prayer. */
class WidgetTouchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = PrayerName.entries.firstOrNull { it.name == intent.getStringExtra(PRAYER) }
        DayDisplay.refresh(context, goAsync()) { if (prayer != null) it.toggle(prayer, intent.getLongExtra(DAY, 0L)) else it.nextDhikr() }
    }

    companion object {
        private const val PRAYER = "prayer"
        private const val DAY = "day"

        fun dhikr(context: Context): PendingIntent = of(context, 0x04B0, Intent(context, WidgetTouchReceiver::class.java).setAction("dhikr"))
        fun mark(context: Context, prayer: PrayerName, day: Long): PendingIntent =
            of(context, 0x04B1 + prayer.ordinal, Intent(context, WidgetTouchReceiver::class.java).setAction("mark_${prayer.name}").putExtra(PRAYER, prayer.name).putExtra(DAY, day))

        private fun of(context: Context, request: Int, intent: Intent) = PendingIntent.getBroadcast(context, request, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** The start of a day, a restart, and a change of the clock or the time zone; and the alarm of every five minutes. */
class DayChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) = DayDisplay.refresh(context, goAsync()) { it.refresh(DayDisplay.EVERY_SCREEN) }
}
