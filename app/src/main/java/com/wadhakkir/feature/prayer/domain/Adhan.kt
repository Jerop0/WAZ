package com.wadhakkir.feature.prayer.domain

import org.json.JSONObject

/**
 * The alert at the prayer time itself and what the two alerts of a prayer sound like. On from the start and without a sound:
 * a sound comes only from the user's own choice. [atSounds] and [beforeSounds] hold the prayers that have a sound of their own.
 */
data class AdhanSettings(
    val enabled: Boolean = true,
    val prayers: Set<PrayerName> = PrayerName.entries.toSet(),
    val at: SoundChoice = SoundChoice.SILENT,
    val before: SoundChoice = SoundChoice.SILENT,
    val atSounds: Map<PrayerName, SoundChoice> = emptyMap(),
    val beforeSounds: Map<PrayerName, SoundChoice> = emptyMap(),
    /** The Adhan starts soft and rises slowly. */
    val rise: Boolean = true,
    /** The volume of the whole Adhan inside the app, 0 to 1, on top of the phone's own volume. */
    val adhanVolume: Float = DEFAULT_VOLUME,
    /** The user opened «مخصص»; see [AlertMode.of]. */
    val custom: Boolean = false,
) {
    fun isOn(prayer: PrayerName): Boolean = enabled && prayer in prayers

    /** The prayers whose time is announced. */
    val on: Set<PrayerName> get() = if (enabled) prayers else emptySet()

    /** A sound of its own counts only in «مخصص»; in the other two every prayer sounds the same. */
    fun soundOf(moment: SoundMoment, prayer: PrayerName): SoundChoice = when (moment) {
        SoundMoment.AT -> atSounds[prayer]?.takeIf { custom } ?: at
        SoundMoment.BEFORE -> beforeSounds[prayer]?.takeIf { custom } ?: before
    }

    /** Every private file that a choice still needs. */
    val files: Set<String> get() = (listOf(at, before) + atSounds.values + beforeSounds.values).mapNotNull { it.file }.toSet()

    companion object {
        const val DEFAULT_VOLUME = 0.6f
        /** Under this the Adhan would be thought broken. */
        const val MIN_VOLUME = 0.1f
    }
}

/** One bundled recording. Every provenance field is mandatory (see docs/ADHAN_AUDIO.md). */
data class AdhanRecording(
    val id: String,
    val titleAr: String,
    val assetPath: String,
    /** Contains «الصلاة خير من النوم»: used for Fajr only and never for another prayer. */
    val fajrOnly: Boolean,
    val creator: String,
    val source: String,
    val license: String,
    /** Shown to the user; required by the CC BY licence. */
    val attributionAr: String = "",
    val sha256: String = "",
)

data class AdhanCatalog(val recordings: List<AdhanRecording>) {
    val general: List<AdhanRecording> get() = recordings.filterNot { it.fajrOnly }

    /**
     * The recording to play, or null when nothing suitable is bundled (the first words of the Adhan are used then). The whole Adhan of
     * Fajr is only ever the recording of Fajr; the shorter choices end long before the words that are its own.
     */
    fun recordingFor(prayer: PrayerName, choice: SoundChoice): AdhanRecording? {
        if (prayer == PrayerName.FAJR && choice.sound == AlertSound.ADHAN) recordings.firstOrNull { it.fajrOnly }?.let { return it }
        return general.firstOrNull { it.id == choice.speaker.recordingId } ?: general.firstOrNull()
    }

    companion object {
        const val ASSET_PATH = "adhan/catalog.json"

        /** A row without a title, file, creator, source or licence is dropped: it may not be played. */
        fun parse(json: String): AdhanCatalog {
            val rows = JSONObject(json).optJSONArray("recordings") ?: return AdhanCatalog(emptyList())
            return AdhanCatalog(
                (0 until rows.length()).mapNotNull { i ->
                    val o = rows.optJSONObject(i) ?: return@mapNotNull null
                    fun text(key: String): String? = o.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
                    AdhanRecording(
                        id = text("id") ?: return@mapNotNull null,
                        titleAr = text("titleAr") ?: return@mapNotNull null,
                        assetPath = text("assetPath") ?: return@mapNotNull null,
                        fajrOnly = o.optBoolean("fajrOnly", false),
                        creator = text("creator") ?: return@mapNotNull null,
                        source = text("source") ?: return@mapNotNull null,
                        license = text("license") ?: return@mapNotNull null,
                        attributionAr = text("attributionAr").orEmpty(),
                        sha256 = text("sha256").orEmpty(),
                    )
                }.distinctBy { it.id },
            )
        }
    }
}

/** One prayer time that may sound. */
data class AdhanDue(val prayer: PrayerName, val atMs: Long)

object AdhanPolicy {
    /** After this an Adhan is no longer "the prayer time" and is skipped, never queued. */
    const val MAX_LATE_MS = 10 * 60_000L

    /** One notification per prayer, day and moment, so one alert never replaces another. */
    fun notificationId(prayer: PrayerName, epochDay: Long, moment: SoundMoment = SoundMoment.AT): Int =
        (if (moment == SoundMoment.AT) 0x52000 else 0x58000) + Math.floorMod(epochDay, 1000L).toInt() * 8 + prayer.ordinal

    /**
     * An advance reminder set to 0 minutes would arrive together with the Adhan. Then only the Adhan alert is
     * sent, and it carries the intention the advance reminder would have shown.
     */
    fun mergesAdvanceReminder(remindersEnabled: Boolean, advanceMinutes: Int, adhan: AdhanSettings, prayer: PrayerName): Boolean =
        remindersEnabled && advanceMinutes == 0 && adhan.isOn(prayer)

    /** The next enabled prayer time strictly in the future, or null. */
    fun next(times: List<AdhanDue>, settings: AdhanSettings, nowMs: Long): AdhanDue? =
        times.filter { settings.isOn(it.prayer) && it.atMs > nowMs + 1_000L }.minByOrNull { it.atMs }

    /**
     * The sound one alert really has. The whole Adhan plays only when a recording exists, the phone is neither silenced nor
     * in Do Not Disturb, and Android lets playback start (needs exact alarms on 12+); otherwise its first words come with the
     * notification, which Android itself mutes when it should. A sound file that is gone is silence, never another sound.
     */
    fun presentation(choice: SoundChoice, hasRecording: Boolean, phoneAudible: Boolean, canStartPlayback: Boolean, fileReady: Boolean): SoundChoice = when {
        choice.sound.played && !(hasRecording && phoneAudible && canStartPlayback) -> PrayerChannels.fallback(choice)
        choice.sound == AlertSound.DEVICE && !fileReady -> SoundChoice.SILENT
        else -> choice
    }
}
