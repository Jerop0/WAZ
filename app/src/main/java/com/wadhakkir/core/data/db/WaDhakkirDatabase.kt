package com.wadhakkir.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wadhakkir.feature.purpose.data.PurposeDao
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.ReflectionDao
import com.wadhakkir.feature.purpose.data.ReflectionEntity

/**
 * App Room database.
 *
 * MIGRATION RULE: bump [version] and add a non-destructive Migration (Migrations.kt)
 * for every schema change. Destructive fallback is never enabled.
 *
 * History: v1 purpose · v2 +isArchived +sortOrder · v3 +priority +targetDateMs
 * +isCompleted +completedAtMs, new purpose_reflection table.
 */
@Database(
    entities = [
        PurposeEntity::class,
        ReflectionEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class WaDhakkirDatabase : RoomDatabase() {
    abstract fun purposeDao(): PurposeDao
    abstract fun reflectionDao(): ReflectionDao

    companion object {
        const val NAME = "wadhakkir.db"
    }
}
