package com.wadhakkir.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Non-destructive migrations. These preserve ALL existing user data — never a
 * destructive fallback, never a table drop (see GitHub issue #1).
 */

/**
 * v1 -> v2: add `isArchived` (soft-delete / legacy-dedup) and `sortOrder` (manual
 * sibling ordering) to the `purpose` table, with safe defaults. Existing rows keep
 * their text, ids, timestamps, parent links and primary-daily flags.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE purpose ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE purpose ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
        // Helpful indices matching the entity (@Index). IF NOT EXISTS keeps it idempotent.
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_parentId ON purpose(parentId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_level ON purpose(level)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_isPrimaryDaily ON purpose(isPrimaryDaily)")
    }
}

/** All migrations, in order, for the database builder. */
val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)
