package com.wadhakkir.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wadhakkir.feature.adhkar.data.DhikrDao
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.accountability.data.AccountabilityDao
import com.wadhakkir.feature.accountability.data.AccountabilityEntity
import com.wadhakkir.feature.availability.data.AvailabilityDao
import com.wadhakkir.feature.availability.data.AvailabilityEntity
import com.wadhakkir.feature.content.data.ContentDao
import com.wadhakkir.feature.content.data.ContentItemEntity
import com.wadhakkir.feature.content.data.ContentLibraryDao
import com.wadhakkir.feature.content.data.ContentMediaEntity
import com.wadhakkir.feature.content.data.ContentRepostEntity
import com.wadhakkir.feature.content.data.ContentSyncStateEntity
import com.wadhakkir.feature.content.data.ContentTopicEntity
import com.wadhakkir.feature.hadith.data.HadithDao
import com.wadhakkir.feature.hadith.data.HadithEntity
import com.wadhakkir.feature.quran.data.QuranAyahEntity
import com.wadhakkir.feature.quran.data.QuranBookmarkDao
import com.wadhakkir.feature.quran.data.QuranBookmarkEntity
import com.wadhakkir.feature.quran.data.QuranSurahEntity
import com.wadhakkir.feature.quran.data.QuranTextDao
import com.wadhakkir.feature.content.data.SavedAyahEntity
import com.wadhakkir.feature.learning.data.LearningResourceDao
import com.wadhakkir.feature.learning.data.LearningResourceEntity
import com.wadhakkir.feature.prayer.data.PrayerDao
import com.wadhakkir.feature.prayer.data.PrayerTimeEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayCommitmentEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayDao
import com.wadhakkir.feature.protectedday.data.ProtectedDaySnapshotEntity
import com.wadhakkir.feature.protectedday.data.ProtectedDayTemplateEntity
import com.wadhakkir.feature.purpose.data.PurposeDao
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.ReflectionDao
import com.wadhakkir.feature.purpose.data.ReflectionEntity
import com.wadhakkir.feature.quran.data.DailyQuranDao
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.reminder.data.ReminderFavoriteEntity
import com.wadhakkir.feature.reminder.data.ReminderSentenceDao
import com.wadhakkir.feature.reminder.data.ReminderUserSentenceEntity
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
 * +isCompleted +completedAtMs, new purpose_reflection table · v4 new task, task_completion · v5 +task.untilEpochDay +task.seriesParentId, new task_skip · v6 new saved_ayah · v7 new focus_session · v8 new availability · v9 new protected_day tables · v10 new prayer_time, daily_quran, dhikr, learning_resource, reminder_user_sentence, reminder_favorite · v11 content library · v12 daily_accountability · v13 hadith · v14 quran text · v15 quran_bookmark · v16 prayer-learning topics · v17 character_neighbors topic · v18 +content_item.videoUrl · v19 +content_item.notifyEligible · v20 versioned content platform (+content_item post revision/status/media columns, +content_topic version columns, new content_sync_state, content_repost, content_media) · v21 hadith provenance (+hadithKey, isnad, book/chapter, takhrij, grader, grading reference, variant group, verification status/date/reviewer) · v22 drop quran_ayah (the Quran is read only from the official Mushaf pages; sura names, bookmarks and reading position are kept) · v23 notification_delivery (general-stream delivery history moved from a 400-entry DataStore string to Room) · v24 quran_ayah again (the lightweight text reader is restored; the page-image Mushaf is gone) · v25 post_favorite (starred posts, by stable post id) · v26 data only: published video posts notification-eligible · v29 the two retired hadith collections and the bundled video posts leave the phone; focus_session is no longer read, and its table stays · v30 new quran_mark (bookmarks with a name and a colour, coloured words, notes), filled from quran_bookmark, which stays.
 */
@Database(
    entities = [
        PurposeEntity::class,
        ReflectionEntity::class,
        TaskEntity::class,
        TaskCompletionEntity::class,
        TaskSkipEntity::class,
        SavedAyahEntity::class,
        AvailabilityEntity::class,
        ProtectedDayTemplateEntity::class,
        ProtectedDaySnapshotEntity::class,
        ProtectedDayCommitmentEntity::class,
        PrayerTimeEntity::class,
        DailyQuranEntity::class,
        DhikrEntity::class,
        LearningResourceEntity::class,
        ReminderUserSentenceEntity::class,
        ReminderFavoriteEntity::class,
        ContentTopicEntity::class,
        ContentItemEntity::class,
        AccountabilityEntity::class,
        HadithEntity::class,
        QuranSurahEntity::class,
        QuranAyahEntity::class,
        QuranBookmarkEntity::class,
        com.wadhakkir.feature.quran.marks.QuranMarkEntity::class,
        com.wadhakkir.feature.reminder.data.DeliveryHistoryEntity::class,
        com.wadhakkir.feature.content.data.PostFavoriteEntity::class,
        ContentSyncStateEntity::class,
        ContentRepostEntity::class,
        ContentMediaEntity::class,
        com.wadhakkir.feature.content.data.ContentAttachmentEntity::class,
        com.wadhakkir.feature.ramadan.data.RamadanPrepItemEntity::class,
        com.wadhakkir.feature.ramadan.data.RamadanPlanEntity::class,
    ],
    version = 30,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class WaDhakkirDatabase : RoomDatabase() {
    abstract fun purposeDao(): PurposeDao
    abstract fun reflectionDao(): ReflectionDao
    abstract fun taskDao(): TaskDao
    abstract fun contentDao(): ContentDao
    abstract fun availabilityDao(): AvailabilityDao
    abstract fun protectedDayDao(): ProtectedDayDao
    abstract fun prayerDao(): PrayerDao
    abstract fun dailyQuranDao(): DailyQuranDao
    abstract fun dhikrDao(): DhikrDao
    abstract fun learningResourceDao(): LearningResourceDao
    abstract fun reminderSentenceDao(): ReminderSentenceDao
    abstract fun contentLibraryDao(): ContentLibraryDao
    abstract fun accountabilityDao(): AccountabilityDao
    abstract fun hadithDao(): HadithDao
    abstract fun quranTextDao(): QuranTextDao
    abstract fun quranBookmarkDao(): QuranBookmarkDao
    abstract fun quranMarkDao(): com.wadhakkir.feature.quran.marks.QuranMarkDao
    abstract fun quranTotalsDao(): com.wadhakkir.feature.quran.khatma.QuranTotalsDao
    abstract fun deliveryHistoryDao(): com.wadhakkir.feature.reminder.data.DeliveryHistoryDao
    abstract fun ramadanDao(): com.wadhakkir.feature.ramadan.data.RamadanDao

    companion object {
        const val NAME = "wadhakkir.db"
    }
}
