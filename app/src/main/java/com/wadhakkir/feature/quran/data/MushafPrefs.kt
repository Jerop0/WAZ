package com.wadhakkir.feature.quran.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.wadhakkir.core.data.prefs.startAgain
import com.wadhakkir.feature.quran.domain.MadinahPageIndex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.mushafStore: DataStore<Preferences> by preferencesDataStore(name = "mushaf_prefs", corruptionHandler = startAgain("mushaf_prefs"))

/**
 * Data saved by the retired page-image reader (last page, page bookmarks). Kept, never deleted: the text
 * reader shows the page bookmarks and takes over the last page once (as that page's first ayah).
 */
class MushafPrefs(context: Context) {
    private val store = context.applicationContext.mushafStore

    private object K {
        val LAST_PAGE = intPreferencesKey("last_page")
        val BOOKMARKS = stringPreferencesKey("page_bookmarks")
        val LEGACY_POSITION_MIGRATED = booleanPreferencesKey("legacy_position_migrated")
        val PAGES_CARRIED = booleanPreferencesKey("pages_carried_to_marks")
        val TEXT_POSITION_RESTORED = booleanPreferencesKey("text_position_restored")
    }

    /** Null until the user has opened a page (or a legacy position was migrated). */
    val lastPage: Flow<Int?> = store.data.map { p -> p[K.LAST_PAGE]?.coerceIn(1, MadinahPageIndex.PAGE_COUNT) }
    val bookmarks: Flow<Set<Int>> = store.data.map { parse(it[K.BOOKMARKS]) }

    suspend fun lastPageOnce(): Int? = lastPage.first()
    suspend fun legacyMigrated(): Boolean = store.data.first()[K.LEGACY_POSITION_MIGRATED] ?: false

    suspend fun setLastPage(page: Int) {
        store.edit { it[K.LAST_PAGE] = page.coerceIn(1, MadinahPageIndex.PAGE_COUNT) }
    }

    /** Records the one-time legacy position migration; [page] is set only when it was mapped. */
    suspend fun completeLegacyMigration(page: Int?) {
        store.edit { p ->
            if (page != null && p[K.LAST_PAGE] == null) p[K.LAST_PAGE] = page.coerceIn(1, MadinahPageIndex.PAGE_COUNT)
            p[K.LEGACY_POSITION_MIGRATED] = true
        }
    }

    /** One-time hand-over of the page reader's last page to the restored text reader. */
    suspend fun textPositionRestored(): Boolean = store.data.first()[K.TEXT_POSITION_RESTORED] ?: false
    suspend fun markTextPositionRestored() { store.edit { it[K.TEXT_POSITION_RESTORED] = true } }

    /** The page bookmarks become marks of the Mushaf once; this list stays as it is. */
    suspend fun pagesCarried(): Boolean = store.data.first()[K.PAGES_CARRIED] ?: false
    suspend fun markPagesCarried() { store.edit { it[K.PAGES_CARRIED] = true } }

    suspend fun toggleBookmark(page: Int) {
        store.edit { p ->
            val current = parse(p[K.BOOKMARKS])
            val next = if (page in current) current - page else current + page
            p[K.BOOKMARKS] = next.sorted().joinToString(",")
        }
    }

    private fun parse(s: String?): Set<Int> =
        s?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.filter { it in 1..MadinahPageIndex.PAGE_COUNT }?.toSet() ?: emptySet()
}
