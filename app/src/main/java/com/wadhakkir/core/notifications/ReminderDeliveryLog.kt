package com.wadhakkir.core.notifications

import android.content.Context
import java.io.File
import java.io.IOException

/** The independent reminder families. Each has its own alarm and never cancels another. */
enum class ReminderFamily { GENERAL, PRAYER, ADHKAR, ADHAN, FASTING, WORSHIP }

enum class DeliveryOutcome { POSTED, BLOCKED, NOTHING_TO_SHOW, SKIPPED_LATE, SKIPPED_QUIET, SKIPPED_DUPLICATE }

/**
 * One alarm that reached the app: which slot, when it was due, when it arrived and what happened.
 * Never contains the reminder's text, a place or anything about other apps.
 */
data class DeliveryLogEntry(
    val family: ReminderFamily,
    /** Stable name of the occurrence inside its family, e.g. `FAJR`, `morning`. No user text. */
    val slot: String,
    val scheduledMs: Long,
    val receivedMs: Long,
    val finishedMs: Long,
    val outcome: DeliveryOutcome,
    val exactAllowed: Boolean,
) {
    val latenessMs: Long get() = receivedMs - scheduledMs

    fun encode(): String =
        listOf(family.name, slot.replace(SEPARATOR, ' '), scheduledMs, receivedMs, finishedMs, outcome.name, exactAllowed)
            .joinToString(SEPARATOR.toString())

    companion object {
        private const val SEPARATOR = '\t'

        /** Null for a damaged or unknown line, which is then ignored. */
        fun decode(line: String): DeliveryLogEntry? {
            val p = line.split(SEPARATOR)
            if (p.size != 7) return null
            return DeliveryLogEntry(
                family = ReminderFamily.entries.firstOrNull { it.name == p[0] } ?: return null,
                slot = p[1],
                scheduledMs = p[2].toLongOrNull() ?: return null,
                receivedMs = p[3].toLongOrNull() ?: return null,
                finishedMs = p[4].toLongOrNull() ?: return null,
                outcome = DeliveryOutcome.entries.firstOrNull { it.name == p[5] } ?: return null,
                exactAllowed = p[6] == "true",
            )
        }
    }
}

/** Pure skip rules for an alarm that arrives late or twice. A skipped reminder is never queued. */
object DeliveryPolicy {
    const val MAX_LATE_GENERAL_MS = 2 * 60 * 60_000L
    const val MAX_LATE_ADHKAR_MS = 3 * 60 * 60_000L
    private const val DUPLICATE_WINDOW_MS = 6 * 60 * 60_000L

    fun isTooLate(scheduledMs: Long, nowMs: Long, maxLateMs: Long): Boolean = nowMs - scheduledMs > maxLateMs

    /**
     * The same slot was already shown a short while ago: the clock was set back, or the times were
     * recalculated after the reminder fired. Compared in both directions because the clock can move back.
     */
    fun isDuplicate(log: List<DeliveryLogEntry>, family: ReminderFamily, slot: String, nowMs: Long): Boolean =
        log.any {
            it.family == family && it.slot == slot && it.outcome == DeliveryOutcome.POSTED &&
                kotlin.math.abs(nowMs - it.receivedMs) < DUPLICATE_WINDOW_MS
        }
}

/**
 * The last [MAX_ENTRIES] alarms, in one small file on this device. It lives in the no-backup folder and
 * is never uploaded; it leaves the phone only when the user shares it from the notifications screen.
 */
class ReminderDeliveryLog(private val file: File) {

    @Synchronized
    fun entries(): List<DeliveryLogEntry> = try {
        if (file.isFile) file.readLines().mapNotNull(DeliveryLogEntry::decode) else emptyList()
    } catch (_: IOException) {
        emptyList()
    }

    /** Diagnostics must never break a reminder: a full or unwritable disk is ignored. */
    @Synchronized
    fun record(entry: DeliveryLogEntry) {
        try {
            val kept = (entries() + entry).takeLast(MAX_ENTRIES)
            val tmp = File(file.path + ".tmp")
            tmp.writeText(kept.joinToString("\n") { it.encode() })
            tmp.renameTo(file)
        } catch (_: IOException) {
            // ignored on purpose
        }
    }

    companion object {
        const val MAX_ENTRIES = 200

        @Volatile
        private var instance: ReminderDeliveryLog? = null

        fun get(context: Context): ReminderDeliveryLog = instance ?: synchronized(this) {
            instance ?: ReminderDeliveryLog(
                File(context.applicationContext.noBackupFilesDir, "reminder_delivery_log.tsv"),
            ).also { instance = it }
        }
    }
}
