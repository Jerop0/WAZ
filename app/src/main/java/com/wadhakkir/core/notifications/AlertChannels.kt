package com.wadhakkir.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import com.wadhakkir.R

/** How a channel sounds. */
enum class AlertTone { NONE, CHIME, CHIME_AS_ALARM }

/**
 * Every notification channel of the app except the focus timer. Android fixes the sound of a channel when it
 * is created, so the app's own tone needed new ids; [replaces] names the channels each one took over.
 */
enum class AlertChannel(
    val id: String,
    val nameAr: String,
    val aboutAr: String,
    val importance: Int,
    val tone: AlertTone,
    val replaces: List<String> = emptyList(),
) {
    PRAYER(
        "prayer_alerts", "قبل الصلاة وبعدها", "النية والتهيؤ قبل الصلاة، والأذكار وفوائدها بعدها",
        NotificationManager.IMPORTANCE_HIGH, AlertTone.CHIME, listOf("prayer_reminder"),
    ),
    PRAYER_LOUD(
        "prayer_before_loud", "قبل الأذان والهاتف صامت", "نغمة قصيرة بصوت المنبّه، إن اخترتها من إعدادات الصلاة",
        NotificationManager.IMPORTANCE_HIGH, AlertTone.CHIME_AS_ALARM,
    ),
    ADHAN(
        "adhan_time", "دخول وقت الصلاة", "إشعار بنغمة قصيرة عند دخول وقت الصلاة",
        NotificationManager.IMPORTANCE_HIGH, AlertTone.CHIME, listOf("adhan_tone"),
    ),
    ADHAN_SILENT(
        "adhan_silent", "دخول وقت الصلاة (دون نغمة)", "إشعار صامت، وإشعار التحكم أثناء تشغيل الأذان",
        NotificationManager.IMPORTANCE_LOW, AlertTone.NONE,
    ),
    DAILY(
        "daily_posts", "منشور الصباح ومنشور المساء", "منشور واحد صباحًا ومنشور واحد مساءً",
        NotificationManager.IMPORTANCE_HIGH, AlertTone.CHIME,
        listOf("scheduled_remembrance", "repeating_reminder", "low_interruption_reminder"),
    ),
    FASTING(
        "fasting_alerts", "تذكيرات الصيام", "تذكير بأيام الصيام المستحبة، وبصيامك إذا نويته",
        NotificationManager.IMPORTANCE_DEFAULT, AlertTone.CHIME, listOf("fasting_reminder"),
    ),
    DAY(
        "day_line", "التاريخ الهجري وعداد رمضان", "سطر ثابت صامت على شاشة القفل، إن اخترته من الإعدادات",
        NotificationManager.IMPORTANCE_LOW, AlertTone.NONE,
    ),
}

object AlertChannels {
    /** Channels of the alerts that the owner stopped on 2026-12-24: they must not stay in the phone's settings. */
    private val RETIRED = listOf("worship_reminders", "adhkar_reminder")

    /**
     * The app's own tone: two clear rising notes, one and a half seconds. It is named, not numbered, because
     * Android keeps this address for the life of the channel while resource numbers change between versions.
     */
    fun tone(context: Context): Uri = Uri.parse(
        "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/raw/" +
            context.resources.getResourceEntryName(R.raw.wa_chime),
    )

    fun attributes(tone: AlertTone): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (tone == AlertTone.CHIME_AS_ALARM) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** Safe to call at any time and as often as needed. */
    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        for (channel in AlertChannel.entries) {
            val old = channel.replaces.mapNotNull(manager::getNotificationChannel)
            // Someone who switched the old channels off in the phone's settings keeps the new one off.
            val blocked = old.isNotEmpty() && old.all { it.importance == NotificationManager.IMPORTANCE_NONE }
            manager.createNotificationChannel(
                NotificationChannel(channel.id, channel.nameAr, if (blocked) NotificationManager.IMPORTANCE_NONE else channel.importance).apply {
                    description = channel.aboutAr
                    if (channel == AlertChannel.DAY) {
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                        setShowBadge(false)
                    }
                    if (channel.tone == AlertTone.NONE) {
                        setSound(null, null)
                        enableVibration(false)
                    } else {
                        setSound(tone(context), attributes(channel.tone))
                        enableVibration(true)
                    }
                },
            )
            old.forEach { manager.deleteNotificationChannel(it.id) }
        }
        RETIRED.forEach(manager::deleteNotificationChannel)
    }
}
