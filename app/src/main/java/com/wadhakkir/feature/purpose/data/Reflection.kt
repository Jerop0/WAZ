package com.wadhakkir.feature.purpose.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * The user's own answer to one guided "Why am I here?" question. Stored only on the
 * device. The questions are generic product prompts ([ReflectionQuestion]); answers
 * are never seeded, bundled or uploaded.
 */
@Entity(tableName = "purpose_reflection")
data class ReflectionEntity(
    @PrimaryKey val questionKey: String,
    val answer: String,
    val updatedAtMs: Long,
)

/** Optional guided questions. Keys are stable; prompts can be reworded freely. */
enum class ReflectionQuestion(val key: String, val promptAr: String, val hintAr: String) {
    WHY_HERE("why_here", "لماذا أنا هنا؟", "ما الغاية التي تريد أن تعيش من أجلها؟"),
    WHO_BECOME("who_become", "ماذا أريد أن أكون؟", "صف الإنسان الذي تسعى أن تصبحه."),
    LIFE_GOALS("life_goals", "ما أهم أهداف حياتي؟", "أهم ما تريد تحقيقه في حياتك."),
    SERVE_DEEN("serve_deen", "كيف أريد أن أخدم ديني؟", "المجال الذي ترجو أن تنفع به."),
    TEACH_CHILDREN("teach_children", "ماذا أريد أن يتعلمه أبنائي؟", "ما تتمنى أن تغرسه فيمن تربيهم."),
    KNOWLEDGE("knowledge", "ما العلم الذي أحتاج إلى تعلمه؟", "علم شرعي أو مهارة نافعة."),
    FAMILY("family", "كيف أريد أن أكون نافعًا لأهلي؟", "برّ، رعاية، حضور، دعم."),
    HABIT_DROP("habit_drop", "ما العادة التي أريد التخلص منها؟", "عادة واحدة تكفي للبداية."),
    REMEMBERED("remembered", "بماذا أريد أن أُذكَر بعد موتي؟", "الأثر الذي تحب أن يبقى بعدك."),
    THIS_YEAR("this_year", "ما أهم شيء أريد إنجازه هذا العام؟", "هدف واحد واضح لهذا العام."),
    ;

    companion object {
        fun fromKey(key: String): ReflectionQuestion? = entries.firstOrNull { it.key == key }
    }
}

@Dao
abstract class ReflectionDao {
    @Query("SELECT * FROM purpose_reflection")
    abstract fun observeAll(): Flow<List<ReflectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(entity: ReflectionEntity)

    @Query("DELETE FROM purpose_reflection WHERE questionKey = :key")
    abstract suspend fun deleteAnswer(key: String)

    /**
     * Save a batch of answers atomically. A blank answer removes that one answer
     * (the user cleared it); untouched questions are left exactly as they were.
     */
    @Transaction
    open suspend fun saveAnswers(answers: Map<String, String>, now: Long) {
        for ((key, raw) in answers) {
            val text = raw.trim()
            if (text.isEmpty()) deleteAnswer(key) else upsert(ReflectionEntity(key, text, now))
        }
    }
}
