package com.wadhakkir.feature.prayer.domain

import org.json.JSONObject

/** What the user hears when a prayer time begins. */
enum class AdhanSound(val labelAr: String) {
    SILENT("إشعار صامت"),
    TONE("نغمة الإشعار القصيرة"),
    FULL("أذان كامل"),
}

/**
 * The Adhan at the prayer time itself. Separate from the advance reminder and from the follow-up after
 * the prayer: none of them changes another. Off until the user turns it on, and then it starts with
 * the short tone, never with a full recording.
 */
data class AdhanSettings(
    val enabled: Boolean = false,
    val prayers: Set<PrayerName> = PrayerName.entries.toSet(),
    val sound: AdhanSound = AdhanSound.TONE,
    /** Chosen recording id; null = the first one in the catalog. */
    val recordingId: String? = null,
) {
    fun isOn(prayer: PrayerName): Boolean = enabled && prayer in prayers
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

    /** The recording to play, or null when nothing suitable is bundled (the short tone is used then). */
    fun recordingFor(prayer: PrayerName, selectedId: String?): AdhanRecording? {
        if (prayer == PrayerName.FAJR) recordings.firstOrNull { it.fajrOnly }?.let { return it }
        return general.firstOrNull { it.id == selectedId } ?: general.firstOrNull()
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

    /** One notification per prayer per day, so one prayer's alert never replaces another's. */
    fun notificationId(prayer: PrayerName, epochDay: Long): Int = 0x52000 + Math.floorMod(epochDay, 1000L).toInt() * 8 + prayer.ordinal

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
     * How one Adhan is presented. A full recording plays only when one exists, the phone is neither
     * silenced nor in Do Not Disturb, and Android lets playback start (needs exact alarms on 12+).
     * Otherwise it falls back to the notification tone, which Android itself mutes when it should.
     */
    fun presentation(sound: AdhanSound, hasRecording: Boolean, phoneAudible: Boolean, canStartPlayback: Boolean): AdhanSound =
        if (sound == AdhanSound.FULL && !(hasRecording && phoneAudible && canStartPlayback)) AdhanSound.TONE else sound
}
