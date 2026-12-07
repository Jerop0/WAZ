package com.wadhakkir.feature.reminder.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.wadhakkir.feature.reminder.domain.DeliveryRecord
import com.wadhakkir.feature.reminder.domain.RotationCategory

/**
 * One general-stream notification actually shown on this device. Local only, never uploaded.
 * Kept in Room (not a capped DataStore string) so cooldowns stay meaningful at a one-minute cadence.
 */
@Entity(
    tableName = "notification_delivery",
    indices = [Index(value = ["dedupeKey", "deliveredAtMs"]), Index(value = ["deliveredAtMs"]), Index(value = ["postId"])],
)
data class DeliveryHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val postId: String,
    val revision: Int,
    val topicId: String?,
    val category: String,
    val deliveredAtMs: Long,
    val repostEventId: String?,
    val dedupeKey: String,
) {
    fun toRecord(): DeliveryRecord? = RotationCategory.parse(category)?.let {
        DeliveryRecord(postId, revision, topicId, it, deliveredAtMs, repostEventId)
    }

    companion object {
        fun of(r: DeliveryRecord) = DeliveryHistoryEntity(
            postId = r.postId, revision = r.revision, topicId = r.topicId, category = r.category.name,
            deliveredAtMs = r.deliveredAtMs, repostEventId = r.repostEventId, dedupeKey = r.dedupeKey,
        )
    }
}

@Dao
abstract class DeliveryHistoryDao {
    @Insert
    abstract suspend fun insert(row: DeliveryHistoryEntity)

    @Insert
    abstract suspend fun insertAll(rows: List<DeliveryHistoryEntity>)

    /** The most recent delivery of every distinct key (post or repost event). */
    @Query(
        "SELECT * FROM notification_delivery d WHERE d.deliveredAtMs = " +
            "(SELECT MAX(x.deliveredAtMs) FROM notification_delivery x WHERE x.dedupeKey = d.dedupeKey)",
    )
    abstract suspend fun latestPerKey(): List<DeliveryHistoryEntity>

    @Query("SELECT * FROM notification_delivery WHERE deliveredAtMs >= :sinceMs ORDER BY deliveredAtMs DESC")
    abstract suspend fun since(sinceMs: Long): List<DeliveryHistoryEntity>

    @Query("SELECT * FROM notification_delivery ORDER BY deliveredAtMs DESC LIMIT :limit")
    abstract suspend fun latest(limit: Int): List<DeliveryHistoryEntity>

    @Query("SELECT * FROM notification_delivery WHERE postId = :postId ORDER BY deliveredAtMs DESC")
    abstract suspend fun forPost(postId: String): List<DeliveryHistoryEntity>

    @Query("SELECT COUNT(*) FROM notification_delivery")
    abstract suspend fun count(): Int

    @Query("DELETE FROM notification_delivery WHERE deliveredAtMs < :beforeMs")
    abstract suspend fun deleteBefore(beforeMs: Long): Int
}
