package com.wadhakkir.feature.prayer.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.wadhakkir.feature.prayer.domain.PrayerName

/**
 * Prayer times and completion state for one local calendar day.
 * Times are stored as minutes-from-midnight (null = not configured).
 * Completion is user-recorded only; the app never fabricates a prayer.
 */
@Entity(tableName = "prayer_time")
data class PrayerTimeEntity(
    @PrimaryKey val dateEpochDay: Long,
    val fajrMinute: Int? = null,
    val dhuhrMinute: Int? = null,
    val asrMinute: Int? = null,
    val maghribMinute: Int? = null,
    val ishaMinute: Int? = null,
    val fajrDone: Boolean = false,
    val dhuhrDone: Boolean = false,
    val asrDone: Boolean = false,
    val maghribDone: Boolean = false,
    val ishaDone: Boolean = false,
    val method: String = CalculationMethod.MWL.name,
    val city: String? = null,
    val country: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val reminderEnabled: Boolean = true,
    val updatedAtMs: Long,
) {
    fun isDone(name: PrayerName): Boolean = when (name) {
        PrayerName.FAJR -> fajrDone
        PrayerName.DHUHR -> dhuhrDone
        PrayerName.ASR -> asrDone
        PrayerName.MAGHRIB -> maghribDone
        PrayerName.ISHA -> ishaDone
    }

    fun withDone(name: PrayerName, done: Boolean): PrayerTimeEntity = when (name) {
        PrayerName.FAJR -> copy(fajrDone = done)
        PrayerName.DHUHR -> copy(dhuhrDone = done)
        PrayerName.ASR -> copy(asrDone = done)
        PrayerName.MAGHRIB -> copy(maghribDone = done)
        PrayerName.ISHA -> copy(ishaDone = done)
    }

    fun minuteOf(name: PrayerName): Int? = when (name) {
        PrayerName.FAJR -> fajrMinute
        PrayerName.DHUHR -> dhuhrMinute
        PrayerName.ASR -> asrMinute
        PrayerName.MAGHRIB -> maghribMinute
        PrayerName.ISHA -> ishaMinute
    }

    fun withMinute(name: PrayerName, minute: Int?): PrayerTimeEntity = when (name) {
        PrayerName.FAJR -> copy(fajrMinute = minute)
        PrayerName.DHUHR -> copy(dhuhrMinute = minute)
        PrayerName.ASR -> copy(asrMinute = minute)
        PrayerName.MAGHRIB -> copy(maghribMinute = minute)
        PrayerName.ISHA -> copy(ishaMinute = minute)
    }

    val doneCount: Int get() = listOf(fajrDone, dhuhrDone, asrDone, maghribDone, ishaDone).count { it }
}

enum class CalculationMethod {
    MWL,      // Muslim World League
    ISNA,     // Islamic Society of North America
    EGYPT,    // Egyptian General Authority of Survey
    MAKKAH,   // Umm al-Qura University, Makkah
    KARACHI,  // University of Islamic Sciences, Karachi
    TEHRAN,   // Institute of Geophysics, University of Tehran
    JAFARI,   // Shia Ithna-Ashari, Leva Institute, Qum
    CUSTOM,   // User-entered times
}
