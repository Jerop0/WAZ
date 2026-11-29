package com.wadhakkir.feature.availability.data

import com.wadhakkir.feature.availability.domain.WeeklyAvailability
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Declared weekly free-time. Separate from the task database; the scheduler reads both. */
class AvailabilityRepository(private val dao: AvailabilityDao) {

    fun observe(): Flow<WeeklyAvailability> =
        dao.observeAll().map { rows -> WeeklyAvailability(rows.map { it.dayOfWeek to it.hour }.toSet()) }

    suspend fun setAvailable(day: Int, hour: Int, available: Boolean) {
        if (available) dao.insert(AvailabilityEntity(day, hour)) else dao.delete(day, hour)
    }

    /** Toggle one cell; returns the new availability of that cell. */
    suspend fun toggle(day: Int, hour: Int): Boolean {
        val now = dao.count(day, hour) > 0
        setAvailable(day, hour, !now)
        return !now
    }

    /** Mark a whole hour range [startHour..endHour] on a day available or not. */
    suspend fun setRange(day: Int, startHour: Int, endHour: Int, available: Boolean) {
        (minOf(startHour, endHour)..maxOf(startHour, endHour)).forEach { setAvailable(day, it, available) }
    }

    suspend fun clearDay(day: Int) = dao.clearDay(day)
    suspend fun clearAll() = dao.clearAll()
}
