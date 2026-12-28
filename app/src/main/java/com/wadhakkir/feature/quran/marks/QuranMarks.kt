package com.wadhakkir.feature.quran.marks

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

enum class MarkKind(val labelAr: String) { BOOKMARK("فواصلي"), COLOUR("ألواني"), NOTE("تعليقاتي") }
enum class MarkScope { WORD, AYAH, PAGE, SURAH }

/** The four soft colours; what they look like on each paper is in MarkPalettes. */
enum class MarkColour(val labelAr: String) { GREEN("أخضر"), YELLOW("أصفر"), BLUE("أزرق"), ROSE("وردي") }

/** Where a mark stands. What a scope does not need is 0. */
data class MarkPlace(val scope: MarkScope, val surah: Int = 0, val ayah: Int = 0, val word: Int = 0, val page: Int = 0) {
    companion object {
        fun word(surah: Int, ayah: Int, word: Int) = MarkPlace(MarkScope.WORD, surah, ayah, word)
        fun ayah(surah: Int, ayah: Int) = MarkPlace(MarkScope.AYAH, surah, ayah)
        fun page(page: Int) = MarkPlace(MarkScope.PAGE, page = page)
        fun surah(surah: Int) = MarkPlace(MarkScope.SURAH, surah)
    }
}

/** A bookmark, a colour or a note of the user. It stays on the phone. One of each kind for a place; [id] says which. */
@Entity(tableName = "quran_mark")
data class QuranMarkEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val scope: String,
    val surah: Int,
    val ayah: Int,
    val word: Int,
    val page: Int,
    /** The name of a bookmark. */
    val name: String,
    val colour: String,
    /** The note. */
    val note: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    val kindOf: MarkKind? get() = MarkKind.entries.firstOrNull { it.name == kind }
    val colourOf: MarkColour get() = MarkColour.entries.firstOrNull { it.name == colour } ?: MarkColour.GREEN
    val place: MarkPlace? get() = MarkScope.entries.firstOrNull { it.name == scope }?.let { MarkPlace(it, surah, ayah, word, page) }

    companion object {
        fun idOf(kind: MarkKind, p: MarkPlace) = "${kind.name}:${p.scope.name}:${p.surah}:${p.ayah}:${p.word}:${p.page}"

        fun of(kind: MarkKind, p: MarkPlace, name: String = "", colour: MarkColour = MarkColour.GREEN, note: String = "", nowMs: Long, createdMs: Long = nowMs) =
            QuranMarkEntity(idOf(kind, p), kind.name, p.scope.name, p.surah, p.ayah, p.word, p.page, name.trim(), colour.name, note.trim(), createdMs, nowMs)
    }
}

@Dao
abstract class QuranMarkDao {
    @Query("SELECT * FROM quran_mark ORDER BY updatedAtMs DESC")
    abstract fun observeAll(): Flow<List<QuranMarkEntity>>

    @Query("SELECT * FROM quran_mark")
    abstract suspend fun all(): List<QuranMarkEntity>

    @Query("SELECT * FROM quran_mark WHERE id = :id")
    abstract suspend fun get(id: String): QuranMarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun put(marks: List<QuranMarkEntity>)

    @Query("DELETE FROM quran_mark WHERE id = :id")
    abstract suspend fun delete(id: String)

    /** Only what is new or newer than what the phone has. Nothing is removed. Returns how many were written. */
    @Transaction
    open suspend fun merge(incoming: List<QuranMarkEntity>): Int {
        val newer = MarksCopy.newer(all(), incoming)
        put(newer)
        return newer.size
    }
}

class QuranMarksRepository(private val dao: QuranMarkDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun observeAll(): Flow<List<QuranMarkEntity>> = dao.observeAll()

    suspend fun bookmark(place: MarkPlace, name: String, colour: MarkColour) = write(MarkKind.BOOKMARK, place) { created, now ->
        QuranMarkEntity.of(MarkKind.BOOKMARK, place, name = name, colour = colour, nowMs = now, createdMs = created)
    }

    suspend fun colour(place: MarkPlace, colour: MarkColour) = write(MarkKind.COLOUR, place) { created, now ->
        QuranMarkEntity.of(MarkKind.COLOUR, place, colour = colour, nowMs = now, createdMs = created)
    }

    /** An empty note takes the note away. */
    suspend fun note(place: MarkPlace, text: String) {
        if (text.isBlank()) return remove(MarkKind.NOTE, place)
        write(MarkKind.NOTE, place) { created, now -> QuranMarkEntity.of(MarkKind.NOTE, place, note = text, nowMs = now, createdMs = created) }
    }

    suspend fun remove(kind: MarkKind, place: MarkPlace) = dao.delete(QuranMarkEntity.idOf(kind, place))
    suspend fun remove(id: String) = dao.delete(id)

    suspend fun copy(): String = MarksCopy.write(dao.all(), clock())

    /** The number of marks that came back; throws when the file is not a copy of ours. */
    suspend fun restore(json: String): Int = dao.merge(MarksCopy.read(json))

    /** The page bookmarks of the oldest reader join the others once; the caller remembers that it was done. */
    suspend fun carryOverPages(pages: Collection<Int>): Int =
        dao.merge(pages.map { QuranMarkEntity.of(MarkKind.BOOKMARK, MarkPlace.page(it), nowMs = 1L) })

    private suspend fun write(kind: MarkKind, place: MarkPlace, make: (created: Long, now: Long) -> QuranMarkEntity) {
        val now = clock()
        dao.put(listOf(make(dao.get(QuranMarkEntity.idOf(kind, place))?.createdAtMs ?: now, now)))
    }
}

/** «احفظ نسخة» and «استرجع نسخة»: one file that the user keeps wherever they like. */
object MarksCopy {
    const val FILE_NAME = "wadhakkir-quran-marks.json"
    const val MIME = "application/json"
    private const val FORMAT = "wadhakkir-quran-marks"
    private const val VERSION = 1

    fun write(marks: List<QuranMarkEntity>, nowMs: Long): String = JSONObject()
        .put("format", FORMAT).put("version", VERSION).put("savedAtMs", nowMs)
        .put("marks", JSONArray(marks.map { m ->
            JSONObject().put("kind", m.kind).put("scope", m.scope).put("surah", m.surah).put("ayah", m.ayah).put("word", m.word).put("page", m.page)
                .put("name", m.name).put("colour", m.colour).put("note", m.note).put("createdAtMs", m.createdAtMs).put("updatedAtMs", m.updatedAtMs)
        }))
        .toString(1)

    /** @throws IllegalArgumentException when the file is another one. A mark this version does not know is left out. */
    fun read(json: String): List<QuranMarkEntity> {
        val o = try { JSONObject(json) } catch (e: org.json.JSONException) { throw IllegalArgumentException("not a copy", e) }
        require(o.optString("format") == FORMAT) { "not a copy" }
        val rows = o.optJSONArray("marks") ?: JSONArray()
        return (0 until rows.length()).mapNotNull { i ->
            val m = rows.optJSONObject(i) ?: return@mapNotNull null
            val kind = MarkKind.entries.firstOrNull { it.name == m.optString("kind") } ?: return@mapNotNull null
            val scope = MarkScope.entries.firstOrNull { it.name == m.optString("scope") } ?: return@mapNotNull null
            val place = MarkPlace(scope, m.optInt("surah"), m.optInt("ayah"), m.optInt("word"), m.optInt("page"))
            if (!sensible(place)) return@mapNotNull null
            QuranMarkEntity.of(
                kind, place, m.optString("name"), MarkColour.entries.firstOrNull { it.name == m.optString("colour") } ?: MarkColour.GREEN,
                m.optString("note"), nowMs = m.optLong("updatedAtMs"), createdMs = m.optLong("createdAtMs"),
            )
        }
    }

    fun newer(here: List<QuranMarkEntity>, incoming: List<QuranMarkEntity>): List<QuranMarkEntity> {
        val known = here.associateBy { it.id }
        return incoming.groupBy { it.id }.map { (_, same) -> same.maxBy { it.updatedAtMs } }.filter { m -> known[m.id].let { it == null || it.updatedAtMs < m.updatedAtMs } }
    }

    private fun sensible(p: MarkPlace) = when (p.scope) {
        MarkScope.PAGE -> p.page in 1..604
        MarkScope.SURAH -> p.surah in 1..114
        MarkScope.AYAH -> p.surah in 1..114 && p.ayah in 1..286
        MarkScope.WORD -> p.surah in 1..114 && p.ayah in 1..286 && p.word >= 1
    }
}
