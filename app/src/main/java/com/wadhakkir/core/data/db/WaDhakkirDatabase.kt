package com.wadhakkir.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wadhakkir.feature.availability.data.AvailabilityDao
import com.wadhakkir.feature.availability.data.AvailabilityEntity
import com.wadhakkir.feature.content.data.ContentDao
import com.wadhakkir.feature.focus.data.FocusDao
import com.wadhakkir.feature.focus.data.FocusSessionEntity
import com.wadhakkir.feature.content.data.SavedAyahEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayCommitmentEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayDao
import com.wadhakkir.feature.protectedday.data.ProtectedDaySnapshotEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayTemplateEntity
import com.wadhakkir.feature.purpose.data.PurposeDao
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.ReflectionDao
import com.wadhakkir.feature.purpose.data.ReflectionEntity
import com.wadhakkir.feature.tasks.data.TaskCompletionEntity
import com.wadhakkir.feature.tasks.data.TaskDao
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskSkipEntity

/**
 * App Room database.
 *
 * MIGRATION RULE: bump [version] and add a non-destructive Migration (Migrations.kt)
 * for every schema change. Destructive fallback is never enabled.
 *
 * History: v1 purpose · v2 +isArchived +sortOrder · v3 +priority +targetDateMs
 * +isCompleted +completedAtMs, new purpose_reflection table · v4 new task, task_completion · v5 +task.untilEpochDay +task.seriesParentId, new task_skip · v6 new saved_ayah · v7 new focus_session · v8 new availability · v9 new protected_day_template, protected_day_snapshot, protected_day_commitment.
 */
@Database(
    entities = [
        PurposeEntity::class,
        ReflectionEntity::class,
        TaskEntity::class,
        TaskCompletionEntity::class,
        TaskSkipEntity::class,
        SavedAyahEntity::class,
        FocusSessionEntity::class,
        AvailabilityEntity::class,
        ProtectedDayTemplateEntity::class,
        ProtectedDaySnapshotEntity::class,
        ProtectedDayCommitmentEntity::class,
    ],
    version = 9,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class WaDhakkirDatabase : RoomDatabase() {
    abstract fun purposeDao(): PurposeDao
    abstract fun reflectionDao(): ReflectionDao
    abstract fun taskDao(): TaskDao
    abstract fun contentDao(): ContentDao
    abstract fun focusDao(): FocusDao
    abstract fun availabilityDao(): AvailabilityDao
    abstract fun protectedDayDao(): ProtectedDayDao

    companion object {
        const val NAME = "wadhakkir.db"
    }
}
