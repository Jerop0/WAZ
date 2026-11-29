package com.wadhakkir.feature.protectedday.data

import com.wadhakkir.feature.protectedday.domain.Commitment
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/**
 * Repository for the Protected Day template and daily snapshots.
 *
 * - One reusable template (id = 1) stored in [protected_day_template].
 * - One independent snapshot per local calendar day stored in [protected_day_snapshot]
 *   plus its commitments in [protected_day_commitment].
 * - Template edits never rewrite historical snapshots.
 * - Carry-forward is explicit and deduplicated.
 */
class ProtectedDayRepository(
    private val dao: ProtectedDayDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /** Observe the reusable template commitments. */
    fun observeTemplate(): Flow<List<Commitment>> =
        dao.observeCommitments(OWNER_TEMPLATE, TEMPLATE_OWNER_ID)
            .map { list -> list.sortedBy { it.orderIndex }.map { it.toDomain() } }

    /** Replace the entire template with a new ordered list of commitments. */
    suspend fun saveTemplate(commitments: List<Commitment>) {
        val now = clock()
        val template = ProtectedDayTemplateEntity(id = 1L, updatedAtMs = now)
        val entities = commitments.mapIndexed { index, c ->
            c.toEntity(OWNER_TEMPLATE, TEMPLATE_OWNER_ID, index)
        }
        dao.replaceTemplateCommitments(template, entities)
    }

    /** Observe a snapshot as a domain plan; emits null if no snapshot exists for the day. */
    fun observeSnapshot(epochDay: Long): Flow<ProtectedDayPlan?> = combine(
        dao.observeSnapshot(epochDay),
        dao.observeCommitments(OWNER_SNAPSHOT, epochDay.toString()),
    ) { snapshot, commitments ->
        snapshot?.toDomain(commitments.sortedBy { it.orderIndex }.map { it.toDomain() })
    }

    /** Get or lazily create today's snapshot from the current template. */
    suspend fun getOrCreateSnapshot(epochDay: Long): ProtectedDayPlan {
        val existing = dao.getSnapshot(epochDay)
        if (existing != null) {
            val commitments = dao.getCommitments(OWNER_SNAPSHOT, epochDay.toString())
                .sortedBy { it.orderIndex }
                .map { it.toDomain() }
            return existing.toDomain(commitments)
        }

        val templateVersion = dao.getTemplate()?.updatedAtMs ?: 0L
        val templateCommitments = dao.getCommitments(OWNER_TEMPLATE, TEMPLATE_OWNER_ID)
            .sortedBy { it.orderIndex }
            .map { it.toDomain() }

        val snapshot = ProtectedDaySnapshotEntity(
            epochDay = epochDay,
            templateVersionMs = templateVersion,
            active = false,
        )
        val entities = templateCommitments.mapIndexed { index, c ->
            c.toEntity(OWNER_SNAPSHOT, epochDay.toString(), index)
        }
        dao.replaceSnapshot(snapshot, entities)
        return snapshot.toDomain(templateCommitments)
    }

    /** Activate/deactivate protection for a day. */
    suspend fun setActive(epochDay: Long, active: Boolean) {
        val plan = getOrCreateSnapshot(epochDay)
        val updated = plan.copy(active = active)
        saveSnapshot(updated)
    }

    /** Set the auto-start minute for a day's protection; null means active immediately. */
    suspend fun setStartMinute(epochDay: Long, startMinute: Int?) {
        val plan = getOrCreateSnapshot(epochDay)
        val updated = plan.copy(startMinute = startMinute)
        saveSnapshot(updated)
    }

    /** Emergency exit: suspend restriction until [untilMinute] (exclusive). */
    suspend fun setEmergencyExit(epochDay: Long, untilMinute: Int?) {
        val plan = getOrCreateSnapshot(epochDay)
        val updated = plan.copy(emergencyUntilMinute = untilMinute)
        saveSnapshot(updated)
    }

    /** Set absolute progress on a snapshot commitment. */
    suspend fun setProgress(epochDay: Long, id: String, progress: Int, nowMinute: Int) {
        updateCommitment(epochDay, id) { c ->
            ProtectedDay.setProgress(ProtectedDayPlan(epochDay, listOf(c)), id, progress, nowMinute)
                .commitments.first()
        }
    }

    /** Add delta to a snapshot commitment's progress. */
    suspend fun addProgress(epochDay: Long, id: String, delta: Int, nowMinute: Int) {
        updateCommitment(epochDay, id) { c ->
            ProtectedDay.addProgress(ProtectedDayPlan(epochDay, listOf(c)), id, delta, nowMinute)
                .commitments.first()
        }
    }

    /** Mark a simple commitment done/undone. */
    suspend fun setDone(epochDay: Long, id: String, done: Boolean, nowMinute: Int) {
        updateCommitment(epochDay, id) { c ->
            ProtectedDay.setDone(ProtectedDayPlan(epochDay, listOf(c)), id, done, nowMinute)
                .commitments.first()
        }
    }

    /** Required commitments still incomplete for review at the day boundary. */
    suspend fun unresolvedForReview(epochDay: Long): List<Commitment> {
        val plan = getOrCreateSnapshot(epochDay)
        return ProtectedDay.unresolvedForReview(plan)
    }

    /**
     * Carry selected unresolved commitments from [fromEpochDay] into [toEpochDay].
     * Deduplicates by id against the target snapshot's existing commitments so a carried
     * item never doubles a template item. Preserves partial progress.
     */
    suspend fun carryForward(fromEpochDay: Long, toEpochDay: Long, carriedIds: Set<String>) {
        val source = getOrCreateSnapshot(fromEpochDay)
        val toCarry = ProtectedDay.unresolvedForReview(source)
            .filter { it.id in carriedIds }

        val target = getOrCreateSnapshot(toEpochDay)
        val merged = ProtectedDay.nextDay(
            newEpochDay = toEpochDay,
            template = target.commitments,
            carriedForward = toCarry,
        )
        saveSnapshot(merged)
    }

    /** Convenience: today as an epoch day in the repository's zone. */
    fun todayEpochDay(): Long = LocalDate.now(zone).toEpochDay()

    // --- internals ---------------------------------------------------------------------

    private suspend fun saveSnapshot(plan: ProtectedDayPlan) {
        val existing = dao.getSnapshot(plan.epochDay)
        val snapshot = ProtectedDaySnapshotEntity(
            epochDay = plan.epochDay,
            templateVersionMs = existing?.templateVersionMs ?: 0L,
            active = plan.active,
            startMinute = plan.startMinute,
            emergencyUntilMinute = plan.emergencyUntilMinute,
            releasedAtMinute = if (ProtectedDay.isReleased(plan)) plan.emergencyUntilMinute ?: 0 else null,
            createdAtMs = existing?.createdAtMs ?: clock(),
            updatedAtMs = clock(),
        )
        val entities = plan.commitments.mapIndexed { index, c ->
            c.toEntity(OWNER_SNAPSHOT, plan.epochDay.toString(), index)
        }
        dao.updateSnapshotCommitments(snapshot, entities)
    }

    private suspend fun updateCommitment(
        epochDay: Long,
        id: String,
        transform: (Commitment) -> Commitment,
    ) {
        val entity = dao.getCommitments(OWNER_SNAPSHOT, epochDay.toString())
            .firstOrNull { it.localId == id }
            ?: return
        val updated = transform(entity.toDomain())
        dao.upsertCommitment(
            updated.toEntity(OWNER_SNAPSHOT, epochDay.toString(), entity.orderIndex),
        )
    }

    companion object {
        private const val TEMPLATE_OWNER_ID = "1"
    }
}

private fun ProtectedDaySnapshotEntity.toDomain(commitments: List<Commitment>): ProtectedDayPlan =
    ProtectedDayPlan(
        epochDay = epochDay,
        commitments = commitments,
        active = active,
        startMinute = startMinute,
        emergencyUntilMinute = emergencyUntilMinute,
    )
