package com.wadhakkir

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wadhakkir.core.data.db.ALL_MIGRATIONS
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskSkipEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real-SQLite migration test. Builds a genuine schema-v1 database with data (exactly the
 * table the first release created), then opens it with the app's Room configuration.
 * Room runs every migration and VALIDATES the resulting schema against the entities —
 * any mistake in the migration SQL makes it throw — and the data must all survive.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"

    @Before fun clean() { ctx.deleteDatabase(name) }
    @After fun tearDown() { ctx.deleteDatabase(name) }

    private fun createV1WithData() {
        val raw = ctx.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        raw.execSQL(
            "CREATE TABLE IF NOT EXISTS `purpose` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`level` TEXT NOT NULL, `text` TEXT NOT NULL, `parentId` INTEGER, `isPrimaryDaily` INTEGER NOT NULL, " +
                "`createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL)",
        )
        raw.execSQL("INSERT INTO purpose VALUES (1, 'LIFE', 'sample life purpose', NULL, 0, 100, 100)")
        raw.execSQL("INSERT INTO purpose VALUES (2, 'WEEKLY', 'sample weekly goal', 1, 0, 200, 200)")
        raw.execSQL("INSERT INTO purpose VALUES (3, 'DAILY', 'sample daily goal', 2, 1, 300, 300)")
        raw.version = 1
        raw.close()
    }

    @Test
    fun v1Database_migratesThroughEveryVersion_andKeepsAllData() = runTest {
        createV1WithData()
        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name)
            .addMigrations(*ALL_MIGRATIONS) // no destructive fallback, same as the app
            .build()
        try {
            val rows = db.purposeDao().getAllActive().sortedBy { it.id }
            assertEquals(listOf(1L, 2L, 3L), rows.map { it.id })
            assertEquals("sample life purpose", rows[0].text)
            assertEquals(PurposeLevel.WEEKLY, rows[1].level)
            assertEquals(1L, rows[1].parentId)
            assertTrue(rows[2].isPrimaryDaily)
            assertEquals(300L, rows[2].createdAtMs)
            // Columns added by later versions got their safe defaults.
            rows.forEach {
                assertFalse(it.isArchived); assertFalse(it.isCompleted)
                assertEquals(GoalPriority.NORMAL, it.priority); assertNull(it.targetDateMs)
            }
            // Tables added by later versions exist and work.
            val taskId = db.taskDao().insert(TaskEntity(title = "t", purposeId = 3, createdAtMs = 1, updatedAtMs = 1))
            db.taskDao().insertSkip(TaskSkipEntity(taskId, 10))
            assertEquals(1, db.taskDao().observeSkips().first().size)
            db.reflectionDao().saveAnswers(mapOf("why_here" to "sample answer"), now = 5)
            assertEquals(1, db.reflectionDao().observeAll().first().size)
            db.contentDao().insert(
                com.wadhakkir.feature.content.data.SavedAyahEntity("103:1-2", 103, "العصر", 1, 2, "x", "src", 1),
            )
            assertEquals(1, db.contentDao().observeSaved().first().size)
            // The focus mode is gone since v29, and its table stays with what the user recorded.
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM focus_session").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            db.availabilityDao().insert(com.wadhakkir.feature.availability.data.AvailabilityEntity(6, 18))
            assertEquals(1, db.availabilityDao().observeAll().first().size)
            // v9 tables work after migration.
            db.protectedDayDao().upsertTemplate(
                com.wadhakkir.feature.protectedday.data.ProtectedDayTemplateEntity(updatedAtMs = 1),
            )
            db.protectedDayDao().upsertSnapshot(
                com.wadhakkir.feature.protectedday.data.ProtectedDaySnapshotEntity(
                    epochDay = 20_000, templateVersionMs = 1, active = true, createdAtMs = 1, updatedAtMs = 1,
                ),
            )
            db.protectedDayDao().upsertCommitment(
                com.wadhakkir.feature.protectedday.data.ProtectedDayCommitmentEntity(
                    ownerType = "snapshot", ownerId = "20000", localId = "quran",
                    title = "قراءة القرآن", kind = "QURAN", requirement = "REQUIRED",
                    unit = "PAGES", target = 2, progress = 1, completedAtMinute = null,
                    linkedTaskId = null, linkedGoalId = null, orderIndex = 0,
                ),
            )
            assertEquals(1, db.protectedDayDao().getCommitments("snapshot", "20000").size)
            // v10 tables work after migration.
            db.prayerDao().upsert(
                com.wadhakkir.feature.prayer.data.PrayerTimeEntity(
                    dateEpochDay = 20_000, updatedAtMs = 1,
                ),
            )
            db.dailyQuranDao().upsert(
                com.wadhakkir.feature.quran.data.DailyQuranEntity(
                    dateEpochDay = 20_000, updatedAtMs = 1,
                ),
            )
            db.dhikrDao().upsert(
                com.wadhakkir.feature.adhkar.data.DhikrEntity(
                    name = "سبحان الله", updatedAtMs = 1,
                ),
            )
            db.learningResourceDao().upsert(
                com.wadhakkir.feature.learning.data.LearningResourceEntity(
                    title = "test", type = "BOOK", createdAtMs = 1,
                ),
            )
            val userSentenceId = db.reminderSentenceDao().insert(
                com.wadhakkir.feature.reminder.data.ReminderUserSentenceEntity(
                    text = "تذكير", category = "INTENTION", createdAtMs = 1,
                ),
            )
            db.reminderSentenceDao().addFavorite("USER", userSentenceId)
            assertEquals(1, db.reminderSentenceDao().getFavorites().size)
            // v11 content library: starter topics seeded; items table works.
            assertTrue(db.contentLibraryDao().observeTopics("POSTS").first().size >= 3)
            db.contentLibraryDao().upsertItem(
                com.wadhakkir.feature.content.data.ContentItemEntity(
                    section = "POSTS", topicId = "death_hereafter", type = "ARTICLE", titleAr = "ع",
                ),
            )
            assertEquals(1, db.contentLibraryDao().observeItems("POSTS").first().size)
            // v18 content_item.videoUrl exists and round-trips (external video reference).
            val videoItemId = db.contentLibraryDao().upsertItem(
                com.wadhakkir.feature.content.data.ContentItemEntity(
                    section = "POSTS", topicId = "death_hereafter", type = "VIDEO", titleAr = "ف",
                    videoUrl = "https://www.youtube.com/watch?v=sc6mWlEgLUU",
                ),
            )
            assertEquals(
                "https://www.youtube.com/watch?v=sc6mWlEgLUU",
                db.contentLibraryDao().getItem(videoItemId)?.videoUrl,
            )
            // v12 accountability.
            db.accountabilityDao().upsert(
                com.wadhakkir.feature.accountability.data.AccountabilityEntity(dateEpochDay = 20_000, updatedAtMs = 1),
            )
            assertEquals(true, db.accountabilityDao().get(20_000) != null)
            // v13 hadith.
            db.hadithDao().insertAll(listOf(com.wadhakkir.feature.hadith.data.HadithEntity(collectionAr = "ص", textAr = "ن")))
            assertEquals(1, db.hadithDao().all().size)
            // v14 sura names (the quran_ayah text table is dropped in v22).
            db.quranTextDao().insertSurahs(
                listOf(com.wadhakkir.feature.quran.data.QuranSurahEntity(1, "الفاتحة", 7)),
            )
            assertEquals(1, db.quranTextDao().surahCount())
            // v23 delivery history (Room).
            db.deliveryHistoryDao().insert(
                com.wadhakkir.feature.reminder.data.DeliveryHistoryEntity(
                    postId = "p1", revision = 1, topicId = "t", category = "POST", deliveredAtMs = 5, repostEventId = null, dedupeKey = "p1",
                ),
            )
            assertEquals(1, db.deliveryHistoryDao().latestPerKey().size)
            // v25 favorites.
            db.contentLibraryDao().insertFavorite(com.wadhakkir.feature.content.data.PostFavoriteEntity("p1", 1))
            assertEquals(listOf("p1"), db.contentLibraryDao().observeFavoriteKeys().first())
            // v24 quran text table is back.
            db.quranTextDao().insertAyat(listOf(com.wadhakkir.feature.quran.data.QuranAyahEntity("1:1", 1, 1, "ب")))
            assertEquals(1, db.quranTextDao().ayahCount())
            // v15 quran bookmarks.
            db.quranBookmarkDao().insert(
                com.wadhakkir.feature.quran.data.QuranBookmarkEntity("2:255", 2, 255, "البقرة", "x", 1),
            )
            assertEquals(1, db.quranBookmarkDao().observeRefs().first().size)
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /**
     * v25 -> v26: published VIDEO posts become notification-eligible (they were stuck at 0 and the
     * user could never toggle them); an archived video, an article the user opted out of and every
     * other column are left exactly as they were.
     */
    @Test
    fun v25VideoPosts_becomeNotificationEligible_userArticleChoiceKept() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(25) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val w = helper.writableDatabase
        val cols = "(id, section, topicId, type, titleAr, publishedAtMs, sortOrder, notifyEligible, remoteId, status)"
        w.execSQL("INSERT INTO content_item $cols VALUES (3003, 'POSTS', 'death_hereafter', 'VIDEO', 'الموت والآخرة', 0, 3, 0, 'bf187714', 'PUBLISHED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (3004, 'POSTS', 'death_hereafter', 'VIDEO', 'الاستعداد للموت', 0, 4, 0, NULL, 'ARCHIVED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (1006, 'POSTS', 'repentance_istighfar', 'ARTICLE', 'لا تؤجل التوبة', 0, 6, 0, NULL, 'PUBLISHED')")
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val dao = db.contentLibraryDao()
            val video = dao.getItem(3003)!!
            assertTrue(video.notifyEligible)
            assertEquals("bf187714", video.remoteId)
            assertEquals("الموت والآخرة", video.titleAr)
            assertFalse(dao.getItem(3004)!!.notifyEligible) // archived stays hidden
            assertFalse(dao.getItem(1006)!!.notifyEligible) // an article opt-out is the user's choice
            assertEquals(listOf(3003L), dao.notifyEligibleItems().map { it.id })
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /**
     * v26 -> v27 on a real v26 file holding both duplicate shapes: one row per post remains, merged by
     * server identity only; favorites and delivery history follow the surviving row; a same-title post
     * with a different identity is NOT merged; afterwards the unique index refuses a duplicate.
     */
    @Test
    fun v26DuplicatePosts_mergeByIdentity_keepFavoritesAndHistory() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(26) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val s1001 = com.wadhakkir.feature.content.data.LegacyPostIds.serverIdOf(1001)
        val s1002 = com.wadhakkir.feature.content.data.LegacyPostIds.serverIdOf(1002)
        val w = helper.writableDatabase
        val cols = "(id, section, topicId, type, titleAr, bodyAr, publishedAtMs, sortOrder, notifyEligible, remoteId, postRevision, status)"
        // Shape 1: bundled 1001 (unadopted) + its server copy 5001 with newer server text.
        w.execSQL("INSERT INTO content_item $cols VALUES (1001, 'POSTS', 'death_hereafter', 'ARTICLE', 'الموت مش بعيد', 'نص قديم', 0, 1, 1, NULL, 1, 'PUBLISHED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (5001, 'POSTS', 'death_hereafter', 'ARTICLE', 'الموت مش بعيد', 'نص الخادم', 0, 1, 1, '$s1001', 3, 'PUBLISHED')")
        // Shape 1b: 1002 was never seeded, only its server copy exists.
        w.execSQL("INSERT INTO content_item $cols VALUES (5002, 'POSTS', 'death_hereafter', 'ARTICLE', 'منشور 1002', 'ب', 0, 2, 1, '$s1002', 1, 'PUBLISHED')")
        // Shape 2: one server post stored twice by overlapping syncs.
        w.execSQL("INSERT INTO content_item $cols VALUES (6001, 'POSTS', 't', 'ARTICLE', 'مكرر', 'ج', 0, 3, 1, 'srv-x', 1, 'PUBLISHED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (6002, 'POSTS', 't', 'ARTICLE', 'مكرر', 'ج', 0, 3, 1, 'srv-x', 2, 'PUBLISHED')")
        // Same title, different identity: intentionally separate, must stay two posts.
        w.execSQL("INSERT INTO content_item $cols VALUES (7001, 'POSTS', 't', 'ARTICLE', 'عنوان واحد', 'د', 0, 4, 1, 'srv-a', 1, 'PUBLISHED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (7002, 'POSTS', 't', 'ARTICLE', 'عنوان واحد', 'د', 0, 5, 1, 'srv-b', 1, 'PUBLISHED')")
        w.execSQL("INSERT INTO post_favorite (postKey, createdAtMs) VALUES ('$s1001', 11), ('$s1002', 12), ('srv-x', 13)")
        w.execSQL(
            "INSERT INTO notification_delivery (postId, revision, topicId, category, deliveredAtMs, repostEventId, dedupeKey) VALUES " +
                "('$s1001', 3, 't', 'POST', 100, NULL, '$s1001'), ('$s1001', 3, 't', 'POST', 200, 'evt-1', '$s1001#evt-1')",
        )
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val dao = db.contentLibraryDao()
            val items = dao.allItems()
            assertEquals(listOf(1001L, 1002L, 6002L, 7001L, 7002L), items.map { it.id }.sorted())
            val merged = dao.getItem(1001)!!
            assertEquals(s1001, merged.remoteId)
            assertEquals("نص الخادم", merged.bodyAr)
            assertEquals(3, merged.postRevision)
            assertEquals(s1002, dao.getItem(1002)!!.remoteId)
            assertEquals(2, dao.getItem(6002)!!.postRevision) // highest revision kept
            assertEquals(setOf("local-1001", "local-1002", "srv-x"), dao.observeFavoriteKeys().first().toSet())
            val history = db.openHelper.readableDatabase.query("SELECT postId, dedupeKey FROM notification_delivery ORDER BY deliveredAtMs").use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
            }
            assertEquals(listOf("local-1001" to "local-1001", "local-1001" to "local-1001#evt-1"), history)
            val refused = runCatching {
                db.openHelper.writableDatabase.execSQL("INSERT INTO content_item $cols VALUES (8001, 'POSTS', 't', 'ARTICLE', 'x', 'x', 0, 9, 1, 'srv-a', 1, 'PUBLISHED')")
            }
            assertTrue(refused.isFailure)
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /**
     * v27 -> v28: حسن الخلق / النية rows and topics become POSTS (ids, topics, favorites and notification
     * choices kept); the attachment and private Ramadan tables exist and work.
     */
    @Test
    fun v27CharacterAndIntention_becomePosts_favoritesKept_newTablesWork() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(27) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val w = helper.writableDatabase
        val cols = "(id, section, topicId, type, titleAr, publishedAtMs, sortOrder, notifyEligible, remoteId, status)"
        w.execSQL("INSERT INTO content_item $cols VALUES (1101, 'INTENTION', 'intention_general', 'ARTICLE', 'نية الأكل', 0, 1, 0, NULL, 'PUBLISHED')")
        w.execSQL("INSERT INTO content_item $cols VALUES (1301, 'CHARACTER', 'character_neighbors', 'ARTICLE', 'حق الجار', 0, 2, 1, NULL, 'PUBLISHED')")
        w.execSQL("INSERT INTO post_favorite (postKey, createdAtMs) VALUES ('local-1301', 5)")
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val dao = db.contentLibraryDao()
            assertEquals("POSTS", dao.getItem(1101)!!.section)
            assertEquals("intention_general", dao.getItem(1101)!!.topicId) // the topic stays as a filter
            assertFalse(dao.getItem(1101)!!.notifyEligible) // the user's notification choice is kept
            assertEquals("POSTS", dao.getItem(1301)!!.section)
            assertEquals(setOf("local-1301"), dao.observeFavoriteKeys().first().toSet())
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM content_topic WHERE section IN ('CHARACTER', 'INTENTION')").use {
                it.moveToFirst(); assertEquals(0, it.getInt(0))
            }
            val ramadan = db.ramadanDao()
            ramadan.upsertItem(com.wadhakkir.feature.ramadan.data.RamadanPrepItemEntity(hijriYear = 1448, title = "خطة القرآن", sortOrder = 0, createdAtMs = 1))
            assertEquals(listOf("خطة القرآن"), ramadan.items(1448).map { it.title })
            dao.upsertAttachments(listOf(com.wadhakkir.feature.content.data.ContentAttachmentEntity("srv-1", "m1", "IMAGE", 0, true, altText = "صورة")))
            assertEquals("صورة", dao.observeAttachmentsOf("srv-1").first().single().altText)
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /**
     * v20 -> v21 (hadith provenance) on a real v20 file that already holds hadith rows: the rows keep
     * their text and ids, receive their stable source key, and are UNVERIFIED (never auto-verified).
     */
    @Test
    fun v20HadithRows_surviveProvenanceMigration_unverified() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(20) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val w = helper.writableDatabase
        w.execSQL("INSERT INTO hadith (id, collectionAr, numberAr, textAr, gradeAr) VALUES (5, 'الأربعون النووية', '7', 'نص الحديث', NULL)")
        w.execSQL("INSERT INTO hadith (id, collectionAr, numberAr, textAr, gradeAr) VALUES (6, 'مجموعة أخرى', '1', 'نص آخر', 'صحيح')")
        // The step to v21 alone, taken back afterwards: v29 later retires the first of these two collections.
        w.beginTransaction()
        try {
            ALL_MIGRATIONS.single { it.startVersion == 20 }.migrate(w)
            w.query("SELECT textAr, hadithKey, verificationStatus FROM hadith WHERE id = 5").use {
                it.moveToFirst()
                assertEquals(listOf("نص الحديث", "nawawi40-7", "UNVERIFIED"), listOf(it.getString(0), it.getString(1), it.getString(2)))
            }
        } finally {
            w.endTransaction()
        }
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val rows = db.hadithDao().all().associateBy { it.id }
            assertNull("retired by the owner in 1.1.0", rows[5])
            assertEquals("نص آخر", rows.getValue(6).textAr)
            assertNull(rows.getValue(6).hadithKey)
            assertEquals("صحيح", rows.getValue(6).gradeAr) // the source's grade text is kept, not promoted
            assertTrue(rows.values.all { it.verificationStatus == "UNVERIFIED" && it.graderAr == null && it.isnadAr == null })
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /**
     * v21 -> v22 (official Mushaf replaces the text reader): the seeded `quran_ayah` text table is dropped,
     * while the user's ayah bookmarks and the sura names used for navigation are kept unchanged.
     */
    @Test
    fun v21QuranText_isDroppedThenRecreatedEmpty_bookmarksAndSuraNamesKept() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(21) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val w = helper.writableDatabase
        w.execSQL("INSERT INTO quran_ayah (ref, surah, ayah, textAr) VALUES ('2:255', 2, 255, 'نص')")
        w.execSQL("INSERT INTO quran_surah (number, nameAr, ayahCount) VALUES (2, 'البقرة', 286)")
        w.execSQL("INSERT INTO quran_bookmark (ref, surah, ayah, surahNameAr, textAr, savedAtMs) VALUES ('2:255', 2, 255, 'البقرة', 'نص', 7)")
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val bookmarks = db.quranBookmarkDao().observeAll().first()
            assertEquals(listOf("2:255"), bookmarks.map { it.ref })
            assertEquals(7L, bookmarks.single().savedAtMs)
            assertEquals("البقرة", db.quranTextDao().surahOnce(2)?.nameAr)
            // v22 dropped the old seeded text; v24 recreates the table empty (the seeder refills it).
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM quran_ayah").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
            }
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }

    /** v29 -> v30 (1.2.0): a bookmark of 1.1.0 is a mark of the Mushaf, and its own table still has it. */
    @Test
    fun v29BookmarksJoinTheMarks() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(29) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        helper.writableDatabase.execSQL("INSERT INTO quran_bookmark (ref, surah, ayah, surahNameAr, textAr, savedAtMs) VALUES ('112:1', 112, 1, 'الإخلاص', 'x', 7)")
        helper.close()
        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val mark = db.quranMarkDao().all().single()
            assertEquals(com.wadhakkir.feature.quran.marks.MarkPlace.ayah(112, 1), mark.place)
            assertEquals(com.wadhakkir.feature.quran.marks.MarkKind.BOOKMARK, mark.kindOf)
            assertEquals(7L, mark.createdAtMs)
            assertEquals(listOf("112:1"), db.quranBookmarkDao().observeRefs().first())
        } finally {
            db.close()
        }
    }

    /** v28 -> v29 (1.1.0): the two old hadith collections and the two video posts go; everything of the user stays. */
    @Test
    fun v28_losesOnlyTheRetiredHadithsAndVideos() = runTest {
        createV1WithData()
        val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name).callback(
                object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(28) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        ALL_MIGRATIONS.filter { it.startVersion >= oldVersion && it.endVersion <= newVersion }
                            .sortedBy { it.startVersion }.forEach { it.migrate(db) }
                    }
                },
            ).build(),
        )
        val w = helper.writableDatabase
        fun columns(table: String): Set<String> = w.query("PRAGMA table_info(`$table`)").use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
        val focus = mapOf("title" to "'s'", "startEpochMs" to "1", "plannedDurationMs" to "60000", "pausedAccumulatedMs" to "0", "state" to "'COMPLETED'", "completionCondition" to "'TIMER'", "createdAtMs" to "1")
        w.execSQL("INSERT INTO focus_session (${focus.keys.joinToString()}) VALUES (${focus.values.joinToString()})")
        w.execSQL("INSERT INTO ramadan_plan (hijriYear, intention, notes, updatedAtMs) VALUES (1448, 'نيتي', 'ملاحظة', 1)")
        w.execSQL("INSERT INTO quran_bookmark (ref, surah, ayah, surahNameAr, textAr, savedAtMs) VALUES ('2:255', 2, 255, 'البقرة', 'نص', 7)")
        assertTrue("collectionAr" in columns("hadith"))
        // A star on a post that goes, and one on a post that stays.
        w.execSQL("INSERT INTO post_favorite (postKey, createdAtMs) VALUES ('local-1003', 1), ('local-1001', 2)")
        w.execSQL("INSERT INTO hadith (id, collectionAr, numberAr, textAr, verificationStatus) VALUES (1, 'الأربعون النووية', '1', 'x', 'UNVERIFIED'), (2, 'كتاب آخر', '1', 'y', 'UNVERIFIED')")
        helper.close()

        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            val read = db.openHelper.readableDatabase
            fun count(sql: String) = read.query(sql).use { it.moveToFirst(); it.getInt(0) }
            assertEquals(30, read.version)
            assertEquals(1, count("SELECT COUNT(*) FROM focus_session"))
            assertEquals(1, count("SELECT COUNT(*) FROM hadith"))
            assertEquals(0, count("SELECT COUNT(*) FROM hadith WHERE collectionAr LIKE 'الأربعون%'"))
            assertEquals(0, count("SELECT COUNT(*) FROM content_item WHERE id IN (1003, 1004)"))
            assertEquals(listOf("local-1001"), db.contentLibraryDao().observeFavoriteKeys().first())
            assertEquals("نيتي", db.ramadanDao().observePlan(1448).first()?.intention)
            assertEquals(1, db.quranBookmarkDao().observeAll().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun freshInstall_createsLatestSchema() = runTest {
        val db = Room.databaseBuilder(ctx, WaDhakkirDatabase::class.java, name).addMigrations(*ALL_MIGRATIONS).build()
        try {
            assertTrue(db.purposeDao().getAllActive().isEmpty())
            assertEquals(30, db.openHelper.readableDatabase.version)
        } finally {
            db.close()
        }
    }
}
