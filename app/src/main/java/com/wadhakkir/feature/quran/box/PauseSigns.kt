package com.wadhakkir.feature.quran.box

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * The six signs of pausing that the Quran text has. The names and meanings are those of the design; the prompt asks to compare
 * them with the closing pages of the Complex's printed Mushaf, and until that is done they are the app's own words.
 */
enum class PauseSign(val sign: Char, val nameAr: String, val meaningAr: String) {
    MUST('\u06D8', "وقف لازم", "قف هنا."),
    BETTER_STOP('\u06D7', "الوقف أولى", "الوصل جائز، والوقف أحسن."),
    EITHER('\u06DA', "وقف جائز", "قف أو صِل، كلاهما سواء."),
    BETTER_GO_ON('\u06D6', "الوصل أولى", "الوقف جائز، والوصل أحسن."),
    ONE_OF_TWO('\u06DB', "وقف التعانق", "قف على أحد الموضعين، لا على كليهما."),
    SILENCE('\u06DC', "سكتة لطيفة", "اسكت قليلًا دون أن تتنفس."),
}

object PauseSigns {
    fun inside(word: String): PauseSign? = PauseSign.entries.firstOrNull { it.sign in word }
}

/** «علامات الوقف». */
@Composable
fun PauseSignsScreen(onBack: () -> Unit, onReferences: () -> Unit) {
    WaScreen(title = "علامات الوقف", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("pause_signs")) {
            WaHint("اضغط على أي علامة في الصفحة ليظهر معناها. هذا شرح مبسّط كتبه التطبيق.")
            WaRows {
                PauseSign.entries.forEach { s ->
                    Row(Modifier.heightIn(min = 72.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        // The sign stands on a space, as it has no letter here.
                        Text("\u00A0${s.sign}", style = WaQuranReadingStyle.copy(fontSize = 38.sp), color = WaTheme.colors.accent, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.nameAr, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                            Text(s.meaningAr, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
                        }
                    }
                }
            }
            WaRows { WaLinkRow("المصادر والمراجع", onClick = onReferences) }
        }
    }
}

/** A book as «سورة» describes it: its title, and its author, publisher and edition in the source's own lines. */
data class QuranBookInfo(val slug: String, val title: String, val about: String) {
    companion object {
        const val ASSET = "quran/surah_works.json"

        /** The slugs of the works that lie in the app or come from our server (backend/src/QuranTexts.php). */
        val USED = setOf(
            "tafsir-mokhtasar", "tafsir-saadi", "tafsir-katheer", "ayat-nozool", "tajweed-aya", "eerab-word-aya", "eerab-word", "word-tasreef", "word-qeraat", "word-pic",
            "amaaken-words", "fawaed-page", "asmaa-sowar", "nozool-sowar", "makiyu_madaniu_Falih", "adad_ayat-sowar", "adad_ayat-sowar_fn", "fadael-sowar", "eerab-aya",
        )

        fun parse(json: String): List<QuranBookInfo> = JSONArray(json).let { a -> List(a.length()) { a.getJSONObject(it) } }
            .map { QuranBookInfo(it.getString("slug"), it.getString("title").trim(), it.optString("description").replace("\r", "").replace(Regex("\n{2,}"), "\n").trim()) }
            // A note between the makers of the site, not about the book.
            .map { if ("تغيير المرحلة" in it.about) it.copy(about = "") else it }
            .filter { it.slug in USED }
    }
}

private val OTHERS = listOf(
    "نص القرآن وخط «حفص» وزخارف الصفحة" to "مجمع الملك فهد لطباعة المصحف الشريف، المدينة المنورة. النص والخط دون تغيير.",
    "أماكن السطور والزخارف" to "quran-ws، عن مصحف المدينة النبوية.",
    "التفسير الميسر، والسراج في بيان غريب القرآن، والترجمات" to "موسوعة القرآن الكريم QuranEnc.com. تظهر نسخة كل نص تحته.",
    "معاني الكلمات، والرسم، ومقاصد السور" to "الفريق العلمي بمركز تفسير للدراسات القرآنية. «معاني الكلمات» هو الإصدار الأول، و«مقاصد السور» من «المختصر في التفسير». عن طريق تطبيق «سورة».",
    "تفسير الطبري، وتفسير البغوي" to "عن طريق تطبيق «سورة»، مركز تفسير للدراسات القرآنية.",
    "التلاوات آية بآية" to "everyayah.com",
    "«كل القراء»، ووقت كل آية" to "mp3quran.net",
    "وقت كل كلمة" to "quran-align، Colin Fair، رخصة CC BY 4.0. تغيّر ترتيب الملف فقط.",
    "ألوان التجويد" to "نظام ألوان دار المعرفة، عن طريق quran.ws/tajweed-schemes، رخصة CC BY 4.0.",
)

/** «المصادر والمراجع»: every book and every source of the Quran pages. */
@Composable
fun QuranReferencesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val books by produceState(emptyList<QuranBookInfo>(), context) {
        value = withContext(Dispatchers.IO) { QuranBookInfo.parse(context.assets.open(QuranBookInfo.ASSET).bufferedReader().use { it.readText() }) }
    }
    WaScreen(title = "المصادر والمراجع", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("quran_references")) {
            WaHint("هذا التطبيق مستقل ولا يمثل مجمع الملك فهد ولا مركز تفسير.")
            OTHERS.forEach { (title, about) -> Source(title, about) }
            books.forEach { b -> Source(b.title, listOf(b.about, "عن طريق تطبيق «سورة»، مركز تفسير للدراسات القرآنية.").filter { it.isNotBlank() }.joinToString("\n")) }
        }
    }
}

@Composable
private fun Source(title: String, about: String) = WaCard {
    Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
    Text(about, style = WaReadingStyle, color = WaTheme.colors.textSecondary)
}
