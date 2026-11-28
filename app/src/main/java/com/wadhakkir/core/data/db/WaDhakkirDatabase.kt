package com.wadhakkir.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wadhakkir.feature.purpose.data.PurposeDao
import com.wadhakkir.feature.purpose.data.PurposeEntity

/**
 * App Room database.
 *
 * MIGRATION RULE (handoff): bump [version] and add a Migration when you change any
 * entity. Do NOT rely on destructive migration in release. New feature tables
 * (focus sessions, activities, alarms, content) get added here as they are built.
 */
@Database(
    entities = [
        PurposeEntity::class,
    ],
    version = 2, // v2: purpose.isArchived + purpose.sortOrder (see MIGRATION_1_2)
    exportSchema = false, // TODO(TASK-018): enable + configure room.schemaLocation + emulator migration test
)
@TypeConverters(Converters::class)
abstract class WaDhakkirDatabase : RoomDatabase() {
    abstract fun purposeDao(): PurposeDao

    companion object {
        const val NAME = "wadhakkir.db"
    }
}
