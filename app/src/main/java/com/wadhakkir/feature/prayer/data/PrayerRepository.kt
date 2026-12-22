package com.wadhakkir.feature.prayer.data

import com.wadhakkir.feature.prayer.domain.PrayerConfig
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.prayer.domain.PrayerSchedule
import com.wadhakkir.feature.prayer.domain.PrayerStatus
import com.wadhakkir.feature.prayer.domain.PrayerTimes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Repository for daily prayer times and completion.
 *
 * - One row per local calendar day stores the five prayer times and completion flags.
 * - The user chooses the calculation method and location; defaults are safe placeholders.
 * - Completion is only ever recorded explicitly by the user.
 */
class PrayerRepository(
    private val dao: PrayerDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Observe today's prayer row, emitting null if it has never been created. */
    fun observeToday(todayEpochDay: Long): Flow<PrayerTimeEntity?> = dao.observe(todayEpochDay)

    /** Get or create today's row with default values. */
    suspend fun getOrCreateToday(todayEpochDay: Long): PrayerTimeEntity {
        return dao.get(todayEpochDay) ?: PrayerTimeEntity(
            dateEpochDay = todayEpochDay,
            updatedAtMs = clock(),
        ).also { dao.upsert(it) }
    }

    /** Set completion for one prayer on a specific day. */
    suspend fun setDone(epochDay: Long, name: PrayerName, done: Boolean) {
        val current = getOrCreateToday(epochDay)
        dao.upsert(current.withDone(name, done).copy(updatedAtMs = clock()))
    }

    /** Update the scheduled time for one prayer on a specific day. */
    suspend fun setTime(epochDay: Long, name: PrayerName, minute: Int?) {
        val current = getOrCreateToday(epochDay)
        dao.upsert(current.withMinute(name, minute).copy(updatedAtMs = clock()))
    }

    /** Replace the whole day's configuration (method, location, reminder). */
    suspend fun setConfig(epochDay: Long, config: PrayerConfig, reminderEnabled: Boolean) {
        val current = getOrCreateToday(epochDay)
        dao.upsert(
            current.copy(
                method = config.method,
                city = config.city,
                country = config.country,
                latitude = config.latitude,
                longitude = config.longitude,
                reminderEnabled = reminderEnabled,
                updatedAtMs = clock(),
            ),
        )
    }

    /** Toggle the gentle missed-prayer reminder for a day. */
    suspend fun setReminderEnabled(epochDay: Long, enabled: Boolean) {
        val current = getOrCreateToday(epochDay)
        dao.upsert(current.copy(reminderEnabled = enabled, updatedAtMs = clock()))
    }

    /**
     * Compute today's five prayer times from the selected location and store them. Keeps
     * existing done flags and applies the user's corrections; only overwrites times/location. No-op if location unconfigured.
     */
    suspend fun autofillTimes(epochDay: Long, location: PrayerLocation, timezoneOffsetHours: Double) {
        if (!location.isConfigured) return
        val times = PrayerTimes.compute(
            date = LocalDate.ofEpochDay(epochDay),
            latitude = location.lat!!,
            longitude = location.lon!!,
            timezoneOffsetHours = timezoneOffsetHours,
            method = location.calcMethod,
            asr = location.asrMethod,
        )
        if (times.isEmpty()) return
        val current = getOrCreateToday(epochDay)
        dao.upsert(
            current.copy(
                fajrMinute = location.corrected(PrayerName.FAJR, times[PrayerName.FAJR]),
                dhuhrMinute = location.corrected(PrayerName.DHUHR, times[PrayerName.DHUHR]),
                asrMinute = location.corrected(PrayerName.ASR, times[PrayerName.ASR]),
                maghribMinute = location.corrected(PrayerName.MAGHRIB, times[PrayerName.MAGHRIB]),
                ishaMinute = location.corrected(PrayerName.ISHA, times[PrayerName.ISHA]),
                city = location.cityAr,
                country = location.countryAr,
                // Coordinates (device fix or chosen city) live only in the backup-excluded
                // preferences, never in the daily history, which Android may back up.
                latitude = null,
                longitude = null,
                method = location.method,
                updatedAtMs = clock(),
            ),
        )
    }

    /** Compute UI-ready status for each prayer at [nowMinute]. */
    fun observeStatus(todayEpochDay: Long, nowMinute: Int): Flow<List<PrayerStatus>> =
        observeToday(todayEpochDay).map { row ->
            val times = PrayerSchedule.all.associateWith { row?.minuteOf(it) }
            val done = PrayerSchedule.all.filter { row?.isDone(it) == true }.toSet()
            PrayerSchedule.status(times, done, row?.reminderEnabled ?: true, nowMinute)
        }

    /** Most recent day before [epochDay] with missed prayers, for the gentle overdue notice. */
    suspend fun recentMissed(epochDay: Long, limit: Int = 3): List<PrayerTimeEntity> =
        dao.recentMissed(epochDay, limit)
}
