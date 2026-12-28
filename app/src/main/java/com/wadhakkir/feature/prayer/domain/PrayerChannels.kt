package com.wadhakkir.feature.prayer.domain

/** How one notification channel of the prayers sounds. Android fixes this when it creates the channel. */
data class PrayerChannel(
    val id: String,
    val nameAr: String,
    val moment: SoundMoment,
    val sound: SoundChoice,
    /** Heard with the volume of the alarm, also while the phone is silent. */
    val asAlarm: Boolean = false,
)

/**
 * The channels that the user's present choices need. Each sound has an id of its own, because Android never changes the sound
 * of a channel that exists: a new choice is a new channel, and the channel of the old choice is deleted.
 */
object PrayerChannels {
    const val PREFIX_AT = "prayer_at_"
    const val PREFIX_BEFORE = "prayer_before_"

    fun prefix(moment: SoundMoment): String = if (moment == SoundMoment.AT) PREFIX_AT else PREFIX_BEFORE

    /** Every sound taken from the phone has a file name of its own, so another file is another channel. */
    private fun suffix(sound: SoundChoice): String =
        if (sound.sound == AlertSound.DEVICE) "device_" + (sound.file?.substringBefore('.')?.takeLast(16) ?: "none") else sound.sound.name.lowercase()

    fun id(moment: SoundMoment, sound: SoundChoice, asAlarm: Boolean = false): String =
        prefix(moment) + suffix(sound) + if (asAlarm) "_loud" else ""

    private fun channel(moment: SoundMoment, sound: SoundChoice, asAlarm: Boolean = false) = PrayerChannel(
        id(moment, sound, asAlarm),
        (if (moment == SoundMoment.AT) "دخول وقت الصلاة" else "قبل الصلاة") + "، " + sound.labelAr + if (asAlarm) " (والهاتف صامت)" else "",
        moment, sound, asAlarm,
    )

    /** What is heard when the whole Adhan cannot be played, for example without the exact alarms. */
    val ADHAN_FALLBACK = SoundChoice(AlertSound.TAKBIR)

    /** The tone for a silent phone: the chosen one, or the calmest when the choice has no tone of its own. */
    fun loudTone(sound: SoundChoice): SoundChoice = when (sound.sound) {
        AlertSound.NONE, AlertSound.VIBRATE -> SoundChoice(AlertSound.HUDOO)
        AlertSound.ADHAN -> ADHAN_FALLBACK
        AlertSound.DEVICE -> if (sound.file == null) SoundChoice(AlertSound.HUDOO) else sound
        else -> sound
    }

    fun needed(settings: AdhanSettings, quiet: QuietAlert): List<PrayerChannel> = SoundMoment.entries.flatMap { moment ->
        val choices = (PrayerName.entries.map { settings.soundOf(moment, it) }).distinct()
        choices.flatMap { sound ->
            listOfNotNull(
                channel(moment, sound),
                channel(moment, ADHAN_FALLBACK).takeIf { sound.sound == AlertSound.ADHAN },
                channel(moment, loudTone(sound), asAlarm = true).takeIf { quiet == QuietAlert.TONE },
            )
        }
    }.distinctBy { it.id }
}
