package com.wadhakkir.feature.hadith.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** One kind of hadith: [plain] is the app's own sentence, [quote] is the text of [source], letter by letter. */
data class HadithType(val name: String, val plain: String, val quote: String, val source: String)

data class HadithTypes(val note: String, val types: List<HadithType>) {
    companion object {
        const val ASSET = "hadith/types.json"

        fun parse(json: String): HadithTypes {
            val o = JSONObject(json)
            val rows = o.getJSONArray("types")
            return HadithTypes(
                o.getString("noteAr"),
                List(rows.length()) { i -> rows.getJSONObject(i).let { HadithType(it.getString("type"), it.getString("plainAr"), it.getString("quoteAr"), it.getString("source")) } },
            )
        }

        fun read(context: Context): HadithTypes = parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })
    }
}

/** «أنواع الحديث»: for each kind one simple sentence, then its definition from a book of the science of hadith. */
@Composable
fun HadithTypesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<HadithTypes?>(null, context) { value = withContext(Dispatchers.IO) { HadithTypes.read(context) } }
    WaScreen(title = "أنواع الحديث", onBack = onBack) { padding ->
        val page = loaded ?: return@WaScreen
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaHint(page.note, Modifier.padding(top = 8.dp, bottom = 4.dp))
            page.types.forEach { type ->
                WaCard {
                    Text(type.name, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.accent, modifier = Modifier.semantics { heading() })
                    Text(type.plain, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    WaReadingText("«${type.quote}»", Modifier.padding(top = 10.dp))
                    Text(type.source, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
