package com.wadhakkir.feature.reminder.domain

import com.wadhakkir.core.notifications.AlertText
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The two posts outside the prayers. [pool] is the dashboard's name for the hour; the button opens [adhkarRoute]. */
enum class DailyPost(val time: LocalTime, val pool: String, val adhkarLabel: String, val adhkarRoute: String) {
    MORNING(LocalTime.of(7, 0), "07:00", "أذكار الصباح", "adhkar/morning"),
    EVENING(LocalTime.of(21, 0), "21:00", "أذكار النوم", "adhkar/sleep"),
}

data class DailyPostDue(val post: DailyPost, val atMs: Long)

/**
 * One post in the morning and one in the evening, at fixed hours, for everyone who allows notifications. The
 * owner decided on 2026-12-24 that there is nothing to set here; older saved intervals, days and quiet hours
 * are kept on the device but not read.
 */
object DailyPosts {
    /** The next post strictly after [nowMs]. */
    fun next(nowMs: Long, zone: ZoneId): DailyPostDue {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return (0L..1L).flatMap { offset -> DailyPost.entries.map { DailyPostDue(it, at(today.plusDays(offset), it, zone)) } }
            .first { it.atMs > nowMs + 1_000L }
    }

    fun at(date: LocalDate, post: DailyPost, zone: ZoneId): Long = date.atTime(post.time).atZone(zone).toInstant().toEpochMilli()

    /** The post an alarm belongs to by its own hour; null for the hourly alarms that older versions set. */
    fun of(dueMs: Long, zone: ZoneId): DailyPost? {
        val time = Instant.ofEpochMilli(dueMs).atZone(zone).toLocalTime()
        return DailyPost.entries.firstOrNull { it.time == time }
    }

    /** The post's opening, then [companion] (the intention, a name of Allah and its ayah), like a prayer notification. */
    fun text(post: String, companion: String?): String =
        AlertText.fit(listOfNotNull(AlertText.summary(post), companion).joinToString("\n"))
}
