package com.wadhakkir.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import com.wadhakkir.feature.prayer.data.SoundFiles
import com.wadhakkir.feature.prayer.domain.AdhanSettings
import com.wadhakkir.feature.prayer.domain.AlertSound
import com.wadhakkir.feature.prayer.domain.PrayerChannel
import com.wadhakkir.feature.prayer.domain.PrayerChannels
import com.wadhakkir.feature.prayer.domain.QuietAlert
import com.wadhakkir.feature.prayer.domain.SoundChoice
import com.wadhakkir.feature.prayer.domain.SoundMoment

/**
 * The channels whose sound the user does not choose: they have none. The two alerts of a prayer have a channel for each chosen
 * sound, see [PrayerChannels]. Android fixes the sound of a channel when it is created, so these have new ids since 1.1.0;
 * [replaces] names the channels each one took over.
 */
enum class AlertChannel(
    val id: String,
    val nameAr: String,
    val aboutAr: String,
    val importance: Int,
    val replaces: List<String> = emptyList(),
) {
    AFTER(
        "prayer_after_quiet", "بعد الصلاة", "أذكار الصلاة وفائدة من فوائد الذكر، إن اخترتها",
        NotificationManager.IMPORTANCE_DEFAULT,
    ),
    ADHAN_PLAYING(
        "adhan_playing", "أثناء تشغيل الأذان", "إشعار فيه زر لإيقاف الأذان الكامل",
        NotificationManager.IMPORTANCE_LOW,
    ),
    DAILY(
        "daily_posts_quiet", "إشعار الشروق وإشعار الليل", "واحد وقت الشروق وواحد قبل النوم، إن اخترتهما",
        NotificationManager.IMPORTANCE_DEFAULT,
        listOf("daily_posts", "scheduled_remembrance", "repeating_reminder", "low_interruption_reminder"),
    ),
    FASTING(
        "fasting_quiet", "تذكيرات الصيام", "تذكير بأيام الصيام المستحبة، وبصيامك إذا نويته",
        NotificationManager.IMPORTANCE_DEFAULT, listOf("fasting_alerts", "fasting_reminder"),
    ),
    QURAN(
        "quran_wird_quiet", "ورد القرآن", "تذكير واحد في اليوم بوردك، إن اخترته",
        NotificationManager.IMPORTANCE_DEFAULT,
    ),
    DAY(
        "day_line", "التاريخ الهجري وعداد رمضان", "سطر ثابت صامت على شاشة القفل، إن اخترته من الإعدادات",
        NotificationManager.IMPORTANCE_LOW,
    ),
}

object AlertChannels {
    /** Channels of alerts that no longer exist, among them the focus timer: they must not stay in the phone's settings. */
    private val RETIRED = listOf("worship_reminders", "adhkar_reminder", "focus_session")

    /** What the prayer alerts used before 1.1.0. Whoever switched one off in the phone's settings keeps its successor off. */
    private val OLD_AT = listOf("adhan_time", "adhan_silent", "adhan_tone")
    private val OLD_BEFORE = listOf("prayer_alerts", "prayer_reminder")

    /** The two short pulses of «اهتزاز فقط». */
    val PULSES = longArrayOf(0, 300, 200, 300)

    /**
     * A bundled sound. It is named, not numbered, because Android keeps this address for the life of the channel while
     * resource numbers change between versions.
     */
    fun rawUri(context: Context, name: String): Uri =
        Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/$name")

    /** What [choice] plays through a channel; null for no sound, for the whole Adhan (the app plays it) and for a lost file. */
    fun soundUri(context: Context, choice: SoundChoice): Uri? = when (choice.sound) {
        AlertSound.DEVICE -> choice.file?.let { SoundFiles.uri(context, it) }
        else -> choice.raw?.let { rawUri(context, it) }
    }

    fun attributes(asAlarm: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (asAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun manager(context: Context): NotificationManager? = context.getSystemService(NotificationManager::class.java)

    private fun isOff(channel: NotificationChannel) = channel.importance == NotificationManager.IMPORTANCE_NONE

    /** The channels without a choice. Safe to call at any time and as often as needed. */
    fun ensure(context: Context) {
        val manager = manager(context) ?: return
        for (channel in AlertChannel.entries) {
            val old = channel.replaces.mapNotNull(manager::getNotificationChannel)
            // Someone who switched the old channels off in the phone's settings keeps the new one off.
            val blocked = old.isNotEmpty() && old.all(::isOff)
            manager.createNotificationChannel(
                NotificationChannel(channel.id, channel.nameAr, if (blocked) NotificationManager.IMPORTANCE_NONE else channel.importance).apply {
                    description = channel.aboutAr
                    if (channel == AlertChannel.DAY) {
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        setShowBadge(false)
                    }
                    setSound(null, null)
                    enableVibration(false)
                },
            )
            old.forEach { manager.deleteNotificationChannel(it.id) }
        }
        RETIRED.forEach(manager::deleteNotificationChannel)
    }

    /**
     * The channels of the two prayer alerts: the ones the present choices need are created, and every other one of the same
     * alert is deleted. When all the present ones were switched off in the phone's settings, the new one starts switched off.
     */
    fun ensurePrayer(context: Context, settings: AdhanSettings, quiet: QuietAlert) {
        val manager = manager(context) ?: return
        val needed = PrayerChannels.needed(settings, quiet)
        for (moment in SoundMoment.entries) {
            val old = if (moment == SoundMoment.AT) OLD_AT else OLD_BEFORE
            val present = manager.notificationChannels.filter { it.id.startsWith(PrayerChannels.prefix(moment)) || it.id in old }
            val blocked = present.isNotEmpty() && present.all(::isOff)
            val wanted = needed.filter { it.moment == moment }
            wanted.forEach { create(context, manager, it, blocked && present.none { p -> p.id == it.id }) }
            val ids = wanted.map { it.id }.toSet()
            present.filter { it.id !in ids }.forEach { manager.deleteNotificationChannel(it.id) }
        }
    }

    private fun create(context: Context, manager: NotificationManager, channel: PrayerChannel, blocked: Boolean) {
        val importance = if (blocked) NotificationManager.IMPORTANCE_NONE else NotificationManager.IMPORTANCE_HIGH
        manager.createNotificationChannel(
            NotificationChannel(channel.id, channel.nameAr, importance).apply {
                description = if (channel.moment == SoundMoment.AT) "حان وقت الصلاة" else "النية والتهيؤ قبل الصلاة"
                // High without a sound: it shows itself on the screen and makes no noise.
                val uri = soundUri(context, channel.sound)
                if (uri == null) setSound(null, null) else setSound(uri, attributes(channel.asAlarm))
                if (channel.sound.sound == AlertSound.VIBRATE) {
                    vibrationPattern = PULSES
                    enableVibration(true)
                } else {
                    enableVibration(false)
                }
            },
        )
    }

    /**
     * The channel of «إشعار الشروق» or «إشعار الليل». Without a sound both have the one they always had. A sound needs a channel of its
     * own, because Android never changes the sound of one that exists; the channels of earlier choices are deleted.
     */
    fun daily(context: Context, key: String, nameAr: String, sound: AlertSound): String {
        val manager = manager(context) ?: return AlertChannel.DAILY.id
        val prefix = "daily_${key}_"
        val id = if (sound == AlertSound.NONE) AlertChannel.DAILY.id else prefix + sound.name.lowercase()
        // Whoever switched them off in the phone's settings hears nothing after a new choice either.
        val blocked = manager.getNotificationChannel(AlertChannel.DAILY.id)?.let(::isOff) == true
        manager.notificationChannels.filter { it.id.startsWith(prefix) && it.id != id }.forEach { manager.deleteNotificationChannel(it.id) }
        if (sound != AlertSound.NONE) manager.createNotificationChannel(
            NotificationChannel(id, "$nameAr، ${sound.labelAr}", if (blocked) NotificationManager.IMPORTANCE_NONE else NotificationManager.IMPORTANCE_DEFAULT).apply {
                val uri = sound.raw?.let { rawUri(context, it) }
                if (uri == null) setSound(null, null) else setSound(uri, attributes(asAlarm = false))
                enableVibration(sound == AlertSound.VIBRATE)
                if (sound == AlertSound.VIBRATE) vibrationPattern = PULSES
            },
        )
        return id
    }

    /** True when the user switched off every channel of [moment] in the phone's settings. */
    fun isBlocked(context: Context, moment: SoundMoment): Boolean {
        val present = manager(context)?.notificationChannels.orEmpty().filter { it.id.startsWith(PrayerChannels.prefix(moment)) }
        return present.isNotEmpty() && present.all(::isOff)
    }
}
