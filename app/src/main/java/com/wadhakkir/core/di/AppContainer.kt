package com.wadhakkir.core.di

import android.content.Context
import androidx.room.Room
import com.wadhakkir.core.data.db.ALL_MIGRATIONS
import com.wadhakkir.core.data.db.WaDhakkirDatabase
import com.wadhakkir.feature.purpose.data.PurposeRepository

/**
 * Minimal manual dependency container. Chosen over Hilt for the foundation to keep
 * the build simple and approachable for the follow-on model. If/when DI grows,
 * TASK-020 covers migrating to Hilt.
 */
class AppContainer(context: Context) {

    private val database: WaDhakkirDatabase = Room.databaseBuilder(
        context.applicationContext,
        WaDhakkirDatabase::class.java,
        WaDhakkirDatabase.NAME,
    )
        // Non-destructive migrations only. We deliberately do NOT call
        // fallbackToDestructiveMigration(): user purpose data must survive upgrades.
        .addMigrations(*ALL_MIGRATIONS)
        .build()

    val purposeRepository: PurposeRepository = PurposeRepository(database.purposeDao())
}
