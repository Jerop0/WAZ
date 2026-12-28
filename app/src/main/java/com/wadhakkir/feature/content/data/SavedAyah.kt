package com.wadhakkir.feature.content.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** An ayah the user saved from Today. Stored locally; the verse text is kept for offline view. */
@Entity(tableName = "saved_ayah")
data class SavedAyahEntity(
    @PrimaryKey val ref: String,
    val surahNumber: Int,
    val surahNameAr: String,
    val ayahStart: Int,
    val ayahEnd: Int,
    val textAr: String,
    val source: String,
    val savedAtMs: Long,
)

@Dao
abstract class ContentDao {
    @Query("SELECT * FROM saved_ayah ORDER BY savedAtMs DESC")
    abstract fun observeSaved(): Flow<List<SavedAyahEntity>>

    @Query("SELECT ref FROM saved_ayah")
    abstract fun observeSavedRefs(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entity: SavedAyahEntity)

    @Query("DELETE FROM saved_ayah WHERE ref = :ref")
    abstract suspend fun delete(ref: String)

    @Query("SELECT COUNT(*) FROM saved_ayah WHERE ref = :ref")
    abstract suspend fun count(ref: String): Int
}

class ContentRepository(
    private val dao: ContentDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeSaved(): Flow<List<SavedAyahEntity>> = dao.observeSaved()
    fun observeSavedRefs(): Flow<Set<String>> = dao.observeSavedRefs().map { it.toSet() }

    /** Save or un-save an ayah. Returns true if it is saved afterwards. */
    suspend fun toggleSaved(ayah: Ayah, textAr: String): Boolean {
        if (dao.count(ayah.ref) > 0) {
            dao.delete(ayah.ref); return false
        }
        dao.insert(
            SavedAyahEntity(
                ref = ayah.ref, surahNumber = ayah.surahNumber, surahNameAr = ayah.surahNameAr,
                ayahStart = ayah.ayahStart, ayahEnd = ayah.ayahEnd, textAr = textAr,
                source = "نص عثماني برواية حفص عن عاصم", savedAtMs = clock(),
            ),
        )
        return true
    }

    suspend fun remove(ref: String) = dao.delete(ref)
}
