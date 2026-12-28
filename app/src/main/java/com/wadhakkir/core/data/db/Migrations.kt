package com.wadhakkir.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Non-destructive migrations. These preserve ALL existing user data — never a
 * destructive fallback, never a table drop.
 */

/**
 * v1 -> v2: add `isArchived` (soft-delete / legacy-dedup) and `sortOrder` (manual
 * sibling ordering) to `purpose`, with safe defaults. Existing rows keep their text,
 * ids, timestamps, parent links and primary-daily flags.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE purpose ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE purpose ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_parentId ON purpose(parentId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_level ON purpose(level)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_purpose_isPrimaryDaily ON purpose(isPrimaryDaily)")
    }
}

/**
 * v2 -> v3: goal priority, target date and completion on `purpose`, plus the new
 * `purpose_reflection` table for the user's own guided answers. Purely additive:
 * existing goals default to NORMAL priority, no date, not completed.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE purpose ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'")
        db.execSQL("ALTER TABLE purpose ADD COLUMN targetDateMs INTEGER")
        db.execSQL("ALTER TABLE purpose ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE purpose ADD COLUMN completedAtMs INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS purpose_reflection (" +
                "questionKey TEXT NOT NULL, " +
                "answer TEXT NOT NULL, " +
                "updatedAtMs INTEGER NOT NULL, " +
                "PRIMARY KEY(questionKey))",
        )
    }
}

/**
 * v3 -> v4: new `task` and `task_completion` tables (timed, schedulable tasks linked to
 * goals by id). Purely additive — no existing table or row is touched.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `task` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, `notes` TEXT, `category` TEXT NOT NULL, " +
                "`purposeId` INTEGER, `priority` TEXT NOT NULL, `dateEpochDay` INTEGER, " +
                "`startMinute` INTEGER, `endMinute` INTEGER, `allDay` INTEGER NOT NULL, " +
                "`recurrence` TEXT NOT NULL, `recurrenceDays` INTEGER NOT NULL, " +
                "`isCompleted` INTEGER NOT NULL, `completedAtMs` INTEGER, `isArchived` INTEGER NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_purposeId` ON `task` (`purposeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_dateEpochDay` ON `task` (`dateEpochDay`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `task_completion` (" +
                "`taskId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `completedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`taskId`, `epochDay`))",
        )
    }
}

/**
 * v4 -> v5: recurring-series editing. `task.untilEpochDay` (series end), `task.seriesParentId`
 * (origin of a split/detached task) and a new `task_skip` table. Purely additive.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `task` ADD COLUMN `untilEpochDay` INTEGER")
        db.execSQL("ALTER TABLE `task` ADD COLUMN `seriesParentId` INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `task_skip` (" +
                "`taskId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, PRIMARY KEY(`taskId`, `epochDay`))",
        )
    }
}

/** v5 -> v6: new `saved_ayah` table (bookmarked verses). Purely additive. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `saved_ayah` (" +
                "`ref` TEXT NOT NULL, `surahNumber` INTEGER NOT NULL, `surahNameAr` TEXT NOT NULL, " +
                "`ayahStart` INTEGER NOT NULL, `ayahEnd` INTEGER NOT NULL, `textAr` TEXT NOT NULL, " +
                "`source` TEXT NOT NULL, `savedAtMs` INTEGER NOT NULL, PRIMARY KEY(`ref`))",
        )
    }
}

/** v6 -> v7: new `focus_session` table. Purely additive. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `focus_session` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                "`purposeId` INTEGER, `taskId` INTEGER, `startEpochMs` INTEGER NOT NULL, " +
                "`plannedDurationMs` INTEGER NOT NULL, `pausedAccumulatedMs` INTEGER NOT NULL, " +
                "`pauseStartedMs` INTEGER, `state` TEXT NOT NULL, `completionCondition` TEXT NOT NULL, " +
                "`endedAtMs` INTEGER, `createdAtMs` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_session_state` ON `focus_session` (`state`)")
    }
}

/** v7 -> v8: new `availability` table (declared weekly free-time). Purely additive. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `availability` (" +
                "`dayOfWeek` INTEGER NOT NULL, `hour` INTEGER NOT NULL, PRIMARY KEY(`dayOfWeek`, `hour`))",
        )
    }
}

/**
 * v8 -> v9: Protected Day persistence.
 * - `protected_day_template` (one reusable template, id = 1)
 * - `protected_day_snapshot` (one independent plan per local calendar day)
 * - `protected_day_commitment` (commitments for either template or snapshot)
 * Purely additive; no existing table is touched.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `protected_day_template` (" +
                "`id` INTEGER PRIMARY KEY NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `protected_day_snapshot` (" +
                "`epochDay` INTEGER PRIMARY KEY NOT NULL, " +
                "`templateVersionMs` INTEGER NOT NULL, " +
                "`active` INTEGER NOT NULL, " +
                "`startMinute` INTEGER, " +
                "`emergencyUntilMinute` INTEGER, " +
                "`releasedAtMinute` INTEGER, " +
                "`createdAtMs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `protected_day_commitment` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`ownerType` TEXT NOT NULL, " +
                "`ownerId` TEXT NOT NULL, " +
                "`localId` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, " +
                "`requirement` TEXT NOT NULL, " +
                "`unit` TEXT NOT NULL, " +
                "`target` INTEGER NOT NULL, " +
                "`progress` INTEGER NOT NULL, " +
                "`completedAtMinute` INTEGER, " +
                "`linkedTaskId` INTEGER, " +
                "`linkedGoalId` INTEGER, " +
                "`orderIndex` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_protected_day_commitment_owner` " +
                "ON `protected_day_commitment` (`ownerType`, `ownerId`, `localId`)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_protected_day_commitment_owner_lookup` " +
                "ON `protected_day_commitment` (`ownerType`, `ownerId`)",
        )
    }
}

/**
 * v9 -> v10: daily system + reminder user sentences/favorites.
 * Purely additive; no existing table is touched.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `prayer_time` (" +
                "`dateEpochDay` INTEGER PRIMARY KEY NOT NULL, " +
                "`fajrMinute` INTEGER, `dhuhrMinute` INTEGER, `asrMinute` INTEGER, " +
                "`maghribMinute` INTEGER, `ishaMinute` INTEGER, " +
                "`fajrDone` INTEGER NOT NULL, `dhuhrDone` INTEGER NOT NULL, " +
                "`asrDone` INTEGER NOT NULL, `maghribDone` INTEGER NOT NULL, " +
                "`ishaDone` INTEGER NOT NULL, " +
                "`method` TEXT NOT NULL, `city` TEXT, `country` TEXT, " +
                "`latitude` REAL, `longitude` REAL, " +
                "`reminderEnabled` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_quran` (" +
                "`dateEpochDay` INTEGER PRIMARY KEY NOT NULL, " +
                "`pagesRead` INTEGER NOT NULL, `ayahsRead` INTEGER NOT NULL, " +
                "`reviewDone` INTEGER NOT NULL, " +
                "`targetPages` INTEGER NOT NULL, `targetAyahs` INTEGER NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `dhikr` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `target` INTEGER NOT NULL, " +
                "`progress` INTEGER NOT NULL, `period` TEXT NOT NULL, " +
                "`orderIndex` INTEGER NOT NULL, `active` INTEGER NOT NULL, " +
                "`lastResetEpochDay` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `learning_resource` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`goalId` INTEGER, `title` TEXT NOT NULL, " +
                "`type` TEXT NOT NULL, `url` TEXT, `filePath` TEXT, " +
                "`targetMinutes` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminder_user_sentence` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`text` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_reminder_user_sentence_category` " +
                "ON `reminder_user_sentence` (`category`)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reminder_favorite` (" +
                "`source` TEXT NOT NULL, `sentenceId` INTEGER NOT NULL, " +
                "`addedAtMs` INTEGER NOT NULL, " +
                "PRIMARY KEY(`source`, `sentenceId`))",
        )
    }
}

/**
 * v11 — content library (topics + items) for Posts / Good Character / Intention. Starter
 * topic rows are seeded (structure, not religious claims); zero content items.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_topic` (" +
                "`id` TEXT PRIMARY KEY NOT NULL, `section` TEXT NOT NULL, " +
                "`titleAr` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                "`enabled` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_item` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`section` TEXT NOT NULL, `topicId` TEXT, `type` TEXT NOT NULL, " +
                "`titleAr` TEXT NOT NULL, `bodyAr` TEXT, `coverAssetPath` TEXT, " +
                "`authorAr` TEXT, `sourceAr` TEXT, `referenceAr` TEXT, `gradeAr` TEXT, " +
                "`videoAssetPath` TEXT, `videoThumbAssetPath` TEXT, " +
                "`publishedAtMs` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL)",
        )
        // Seed starter topics (structure only).
        val topics = listOf(
            Triple("death_hereafter", "POSTS", "الموت والآخرة"),
            Triple("repentance_istighfar", "POSTS", "التوبة والاستغفار"),
            Triple("provision_trust", "POSTS", "الرزق والتوكل"),
            Triple("character_general", "CHARACTER", "حسن الخلق"),
            Triple("intention_general", "INTENTION", "النية والإخلاص"),
        )
        topics.forEachIndexed { i, (id, section, title) ->
            db.execSQL(
                "INSERT OR IGNORE INTO `content_topic` (`id`,`section`,`titleAr`,`sortOrder`,`enabled`) " +
                    "VALUES ('$id','$section','$title',$i,1)",
            )
        }
    }
}

/** v12 — daily self-accountability (adhkar + Quran) for حاسب نفسك. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_accountability` (" +
                "`dateEpochDay` INTEGER PRIMARY KEY NOT NULL, " +
                "`wirdAdhkar` INTEGER NOT NULL, `morningAdhkar` INTEGER NOT NULL, " +
                "`eveningAdhkar` INTEGER NOT NULL, `sleepAdhkar` INTEGER NOT NULL, " +
                "`quran` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
    }
}

/** v13 — hadith library (owner-supplied dataset; empty until seeded). */
val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `hadith` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`collectionAr` TEXT NOT NULL, `numberAr` TEXT, `textAr` TEXT NOT NULL, " +
                "`gradeAr` TEXT, `narratorAr` TEXT, `topicId` TEXT, `sourceAr` TEXT, " +
                "`explanationAr` TEXT)",
        )
    }
}

/** v14 — complete Quran text (surahs + ayat; owner-supplied dataset, empty until seeded). */
val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quran_surah` (" +
                "`number` INTEGER PRIMARY KEY NOT NULL, `nameAr` TEXT NOT NULL, " +
                "`ayahCount` INTEGER NOT NULL, `revelationPlaceAr` TEXT)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quran_ayah` (" +
                "`ref` TEXT PRIMARY KEY NOT NULL, `surah` INTEGER NOT NULL, " +
                "`ayah` INTEGER NOT NULL, `textAr` TEXT NOT NULL)",
        )
    }
}

/** v15 — Quran bookmarks. */
val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quran_bookmark` (" +
                "`ref` TEXT PRIMARY KEY NOT NULL, `surah` INTEGER NOT NULL, `ayah` INTEGER NOT NULL, " +
                "`surahNameAr` TEXT NOT NULL, `textAr` TEXT NOT NULL, `savedAtMs` INTEGER NOT NULL)",
        )
    }
}

/** v16 — prayer-learning topics (شروط/أركان/واجبات/سنن الصلاة). Structure only; lessons are
 * owner-supplied content_item rows with their own source + school attribution. */
val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val topics = listOf(
            Triple("prayer_conditions", "PRAYER_LEARNING", "شروط الصلاة"),
            Triple("prayer_pillars", "PRAYER_LEARNING", "أركان الصلاة"),
            Triple("prayer_obligations", "PRAYER_LEARNING", "واجبات الصلاة"),
            Triple("prayer_sunan", "PRAYER_LEARNING", "سنن الصلاة"),
        )
        topics.forEachIndexed { i, (id, section, title) ->
            db.execSQL(
                "INSERT OR IGNORE INTO `content_topic` (`id`,`section`,`titleAr`,`sortOrder`,`enabled`) " +
                    "VALUES ('$id','$section','$title',$i,1)",
            )
        }
    }
}

/** v17 — Good Character topic "آداب الجار" (neighbors). Structure only; the specific
 * neighbor hadith (Al-Adab Al-Mufrad / Ahmad) is owner-supplied with its verified wording +
 * grade — the app never presents an unverified narration as authentic. */
val MIGRATION_16_17 = object : Migration(16, 17) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT OR IGNORE INTO `content_topic` (`id`,`section`,`titleAr`,`sortOrder`,`enabled`) " +
                "VALUES ('character_neighbors','CHARACTER','آداب الجار',1,1)",
        )
    }
}

/** v18 — add `content_item.videoUrl` so a VIDEO item can reference an external video (e.g.
 * YouTube) when no bundled MP4 exists. Purely additive, nullable; existing rows keep NULL and
 * every bundled-asset video keeps playing offline. The app never presents an external URL as a
 * bundled/offline asset — see ContentDetailScreen. */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `videoUrl` TEXT")
    }
}

/** v19 — add `content_item.notifyEligible` so each post/intention/character item has its own
 * opt-in for general content notifications, independent of the 100-sentence catalog. Purely
 * additive, NOT NULL DEFAULT 0; existing rows stay ineligible until the seeder opts them in. */
val MIGRATION_18_19 = object : Migration(18, 19) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `notifyEligible` INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v20 — versioned content platform. Purely additive: new nullable/defaulted columns and three new
 * tables. Existing rows keep working: bundled posts have `remoteId = NULL` (stable id `local-<id>`),
 * revision 1 and status PUBLISHED. Nothing is dropped or rewritten, so notification history and all
 * bundled content survive the upgrade.
 */
val MIGRATION_19_20 = object : Migration(19, 20) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `content_topic` ADD COLUMN `currentVersion` TEXT")
        db.execSQL("ALTER TABLE `content_topic` ADD COLUMN `description` TEXT")
        db.execSQL("ALTER TABLE `content_topic` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE `content_topic` ADD COLUMN `updatedAtMs` INTEGER NOT NULL DEFAULT 0")

        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `remoteId` TEXT")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `postRevision` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `checksum` TEXT")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `notifyCategory` TEXT")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `thumbnailUrl` TEXT")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `expiresAtMs` INTEGER")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'PUBLISHED'")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `videoSha256` TEXT")
        db.execSQL("ALTER TABLE `content_item` ADD COLUMN `videoSizeBytes` INTEGER")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_sync_state` (`id` INTEGER NOT NULL, `revision` INTEGER NOT NULL, " +
                "`lastCheckedAtMs` INTEGER NOT NULL, `lastSuccessAtMs` INTEGER NOT NULL, `lastError` TEXT, PRIMARY KEY(`id`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_repost` (`eventId` TEXT NOT NULL, `postId` TEXT NOT NULL, " +
                "`reason` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, PRIMARY KEY(`eventId`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_media` (`mediaId` TEXT NOT NULL, `postId` TEXT NOT NULL, " +
                "`kind` TEXT NOT NULL, `url` TEXT NOT NULL, `sha256` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                "`state` TEXT NOT NULL, `localPath` TEXT, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`mediaId`))",
        )
    }
}

/** All migrations, in order, for the database builder. */
/**
 * v21: hadith provenance. Adds nullable source fields and a verification status (default
 * UNVERIFIED, so no existing row is ever presented as verified). Existing rows keep their text,
 * grade and ids; bundled Forty-Hadith rows receive their stable source-derived key.
 */
val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (col in listOf(
            "hadithKey", "isnadAr", "bookAr", "chapterAr", "takhrijAr", "graderAr",
            "gradingReferenceAr", "variantGroupId", "verifiedAt", "reviewer",
        )) {
            db.execSQL("ALTER TABLE `hadith` ADD COLUMN `$col` TEXT")
        }
        db.execSQL("ALTER TABLE `hadith` ADD COLUMN `verificationStatus` TEXT NOT NULL DEFAULT 'UNVERIFIED'")
        db.execSQL(
            "UPDATE `hadith` SET `hadithKey` = CASE `collectionAr` " +
                "WHEN 'الأربعون النووية' THEN 'nawawi40-' || `numberAr` " +
                "WHEN 'الأربعون القدسية' THEN 'qudsi40-' || `numberAr` END " +
                "WHERE `hadithKey` IS NULL AND `numberAr` IS NOT NULL",
        )
    }
}

/**
 * v21 -> v22: the reflowing text reader is replaced by the official Madinah Mushaf page images, so the
 * seeded Quran text table (`quran_ayah`, app-bundled content, never user data) is dropped. User data is
 * untouched: `quran_bookmark` keeps every sura:aya bookmark (shown on its verified official page) and
 * `quran_surah` keeps the sura names used for navigation.
 */
val MIGRATION_21_22 = object : Migration(21, 22) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS `quran_ayah`")
    }
}

/**
 * v22 -> v23: general-stream delivery history moves into Room. Additive only; the old DataStore
 * history is copied in by NotificationHistoryStore on first use and is not deleted.
 */
val MIGRATION_22_23 = object : Migration(22, 23) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notification_delivery` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`postId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `topicId` TEXT, `category` TEXT NOT NULL, " +
                "`deliveredAtMs` INTEGER NOT NULL, `repostEventId` TEXT, `dedupeKey` TEXT NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_delivery_dedupeKey_deliveredAtMs` ON `notification_delivery` (`dedupeKey`, `deliveredAtMs`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_delivery_deliveredAtMs` ON `notification_delivery` (`deliveredAtMs`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_notification_delivery_postId` ON `notification_delivery` (`postId`)")
    }
}

/**
 * v23 -> v24: the text reader is back, so its seeded text table returns (same schema as v14). Additive:
 * QuranSeeder refills the 6236 ayat from the bundled asset; bookmarks and names were never dropped.
 */
val MIGRATION_23_24 = object : Migration(23, 24) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quran_ayah` (" +
                "`ref` TEXT PRIMARY KEY NOT NULL, `surah` INTEGER NOT NULL, " +
                "`ayah` INTEGER NOT NULL, `textAr` TEXT NOT NULL)",
        )
    }
}

/** v24 -> v25: starred posts (additive). */
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `post_favorite` (`postKey` TEXT PRIMARY KEY NOT NULL, `createdAtMs` INTEGER NOT NULL)")
    }
}

/**
 * v26 — data only: published VIDEO posts become notification-eligible. They were stored with
 * notifyEligible = 0 (bundled seed default and the server's legacy import), and the settings screen
 * only ever listed ARTICLE rows, so a 0 on a video can never be the user's own opt-out. Without this
 * the sync rule "the server never forces a post on over the user's choice" kept the death/Hereafter
 * videos out of the notification rotation forever.
 */
val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE `content_item` SET `notifyEligible` = 1 WHERE `type` = 'VIDEO' AND `status` = 'PUBLISHED'")
    }
}

/**
 * v26 -> v27: one row per post. Merges duplicate rows by SERVER IDENTITY only (never by similar text),
 * keeps the user's favorites and notification history on the surviving row, then adds a unique index
 * on `remoteId` so a duplicate can never be stored again.
 *
 * Two shapes existed (see docs/PROGRESS.md, phase 6):
 * 1. A bundled row (id in LEGACY_SEED_IDS, remoteId NULL) plus its server copy in another row (remoteId =
 *    the deterministic legacy server id): sync ran before the seeder, or an older build did not adopt.
 *    The bundled row keeps its id (its notification identity is "local-<id>") and takes the server
 *    content; the server copy's favorite/history keys move to it; the copy row is removed.
 * 2. Several rows with the same remoteId (two overlapping sync runs): the bundled-id row, else the
 *    highest revision, else the lowest id, is kept; keys of the others move to it.
 */
val MIGRATION_26_27 = object : Migration(26, 27) {
    private val serverColumns = listOf(
        "section", "topicId", "type", "titleAr", "bodyAr", "authorAr", "sourceAr", "referenceAr", "gradeAr",
        "videoUrl", "publishedAtMs", "sortOrder", "postRevision", "checksum", "notifyCategory", "thumbnailUrl",
        "expiresAtMs", "status", "videoSha256", "videoSizeBytes",
    )

    private fun stableKey(id: Long, remoteId: String?): String =
        if (remoteId == null || id in com.wadhakkir.feature.content.data.ContentItemEntity.LEGACY_SEED_IDS) "local-$id" else remoteId

    /** Moves favorite and delivery-history keys of a removed row to the surviving row's key. */
    private fun moveKeys(db: SupportSQLiteDatabase, from: String, to: String) {
        if (from == to) return
        db.execSQL("INSERT OR IGNORE INTO `post_favorite` (`postKey`, `createdAtMs`) SELECT ?, `createdAtMs` FROM `post_favorite` WHERE `postKey` = ?", arrayOf(to, from))
        db.execSQL("DELETE FROM `post_favorite` WHERE `postKey` = ?", arrayOf(from))
        db.execSQL(
            "UPDATE `notification_delivery` SET `postId` = ?, `dedupeKey` = ? || substr(`dedupeKey`, length(?) + 1) WHERE `postId` = ?",
            arrayOf(to, to, from, from),
        )
    }

    private fun rowIdsWithRemote(db: SupportSQLiteDatabase, remoteId: String): List<Pair<Long, Int>> =
        db.query("SELECT `id`, `postRevision` FROM `content_item` WHERE `remoteId` = ? ORDER BY `id`", arrayOf(remoteId)).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getInt(1)) }
        }

    private fun rowExists(db: SupportSQLiteDatabase, id: Long, unadoptedOnly: Boolean): Boolean =
        db.query("SELECT 1 FROM `content_item` WHERE `id` = ?" + if (unadoptedOnly) " AND `remoteId` IS NULL" else "", arrayOf(id)).use { it.moveToFirst() }

    override fun migrate(db: SupportSQLiteDatabase) {
        // Shape 2 first, so each server id has at most one row below.
        val dupRemote = db.query("SELECT `remoteId` FROM `content_item` WHERE `remoteId` IS NOT NULL GROUP BY `remoteId` HAVING COUNT(*) > 1").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        for (remoteId in dupRemote) {
            val rows = rowIdsWithRemote(db, remoteId)
            val keep = rows.firstOrNull { it.first in com.wadhakkir.feature.content.data.ContentItemEntity.LEGACY_SEED_IDS }
                ?: rows.sortedWith(compareByDescending<Pair<Long, Int>> { it.second }.thenBy { it.first }).first()
            for ((id, _) in rows) {
                if (id == keep.first) continue
                moveKeys(db, stableKey(id, remoteId), stableKey(keep.first, remoteId))
                db.execSQL("DELETE FROM `content_item` WHERE `id` = ?", arrayOf(id))
            }
        }
        // Shape 1: bundled row + its server copy elsewhere.
        for ((serverId, legacyId) in com.wadhakkir.feature.content.data.LegacyPostIds.BY_SERVER_ID) {
            val copy = rowIdsWithRemote(db, serverId).firstOrNull { it.first != legacyId }?.first ?: continue
            val copyKey = stableKey(copy, serverId)
            if (rowExists(db, legacyId, unadoptedOnly = true)) {
                val set = serverColumns.joinToString(", ") { "`$it` = (SELECT `$it` FROM `content_item` WHERE `id` = $copy)" }
                db.execSQL(
                    "UPDATE `content_item` SET $set, `notifyEligible` = (`notifyEligible` AND (SELECT `notifyEligible` FROM `content_item` WHERE `id` = $copy)) WHERE `id` = $legacyId",
                )
                db.execSQL("DELETE FROM `content_item` WHERE `id` = ?", arrayOf(copy))
                db.execSQL("UPDATE `content_item` SET `remoteId` = ? WHERE `id` = ?", arrayOf(serverId, legacyId))
            } else if (!rowExists(db, legacyId, unadoptedOnly = false)) {
                // The bundled row was never seeded: the server copy takes its id, so seeding cannot add one.
                db.execSQL("UPDATE `content_item` SET `id` = ? WHERE `id` = ?", arrayOf(legacyId, copy))
            } else {
                continue // the bundled id belongs to another server post: leave both untouched
            }
            moveKeys(db, copyKey, "local-$legacyId")
        }
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_content_item_remoteId` ON `content_item` (`remoteId`)")
    }
}

/**
 * v27 -> v28 (additive, nothing removed):
 * - one Posts system: حسن الخلق / النية rows and topics move into the POSTS section (topics, ids,
 *   favorites, history and notification choices unchanged — every key is the post's stable id);
 * - `content_attachment`: optional ordered image/audio attachments of synced posts;
 * - `ramadan_prep_item` / `ramadan_plan`: the user's private Ramadan preparation.
 */
val MIGRATION_27_28 = object : Migration(27, 28) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE `content_item` SET `section` = 'POSTS' WHERE `section` IN ('CHARACTER', 'INTENTION')")
        db.execSQL("UPDATE `content_topic` SET `section` = 'POSTS' WHERE `section` IN ('CHARACTER', 'INTENTION')")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `content_attachment` (`postId` TEXT NOT NULL, `mediaId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`sortOrder` INTEGER NOT NULL, `isPrimary` INTEGER NOT NULL, `altText` TEXT, `caption` TEXT, `transcript` TEXT, " +
                "`width` INTEGER, `height` INTEGER, `durationSec` INTEGER, `mimeType` TEXT, PRIMARY KEY(`postId`, `mediaId`))",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_content_attachment_postId` ON `content_attachment` (`postId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ramadan_prep_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `hijriYear` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, `details` TEXT, `targetEpochDay` INTEGER, `done` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `doneAtMs` INTEGER)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ramadan_prep_item_hijriYear` ON `ramadan_prep_item` (`hijriYear`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ramadan_plan` (`hijriYear` INTEGER NOT NULL, `intention` TEXT NOT NULL, `notes` TEXT NOT NULL, " +
                "`updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`hijriYear`))",
        )
    }
}

/**
 * v28 -> v29 (version 1.1.0): الأربعون النووية and الأربعون القدسية leave the phone, and so do the two posts that were only a
 * bundled video, with their stars. The 80 hadiths of the new library are seeded by HadithSeeder. The focus mode is gone, but
 * `focus_session` stays in the file as it is: nothing the user recorded is dropped.
 */
val MIGRATION_28_29 = object : Migration(28, 29) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DELETE FROM `hadith` WHERE `collectionAr` IN ('الأربعون النووية', 'الأربعون القدسية')")
        for (id in com.wadhakkir.feature.content.data.RetiredPosts.BUNDLED_VIDEOS) {
            val serverId = com.wadhakkir.feature.content.data.LegacyPostIds.serverIdOf(id)
            db.execSQL("DELETE FROM `post_favorite` WHERE `postKey` IN (?, ?)", arrayOf<Any>("local-$id", serverId))
            db.execSQL("DELETE FROM `content_item` WHERE `id` = ? OR `remoteId` = ?", arrayOf<Any>(id, serverId))
        }
    }
}

/** v29 -> v30 (version 1.2.0, additive): the marks of the Mushaf. */
val MIGRATION_29_30 = object : Migration(29, 30) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `quran_mark` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `scope` TEXT NOT NULL, `surah` INTEGER NOT NULL, " +
                "`ayah` INTEGER NOT NULL, `word` INTEGER NOT NULL, `page` INTEGER NOT NULL, `name` TEXT NOT NULL, `colour` TEXT NOT NULL, `note` TEXT NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
        // The bookmarks of the text reader go on as bookmarks of the Mushaf; their own table stays as it is.
        db.execSQL(
            "INSERT OR IGNORE INTO `quran_mark` SELECT 'BOOKMARK:AYAH:' || surah || ':' || ayah || ':0:0', 'BOOKMARK', 'AYAH', surah, ayah, 0, 0, '', 'GREEN', '', savedAtMs, savedAtMs FROM `quran_bookmark`",
        )
    }
}

val ALL_MIGRATIONS = arrayOf(
    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
    MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
    MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
    MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18,
    MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25,
    MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30,
)
