package com.wadhakkir.feature.worship.ui

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary

private const val NAMES_TITLE = "أسماء الله الحسنى"
private const val INTENTIONS_TITLE = "النوايا"

/** Group indexes for the fixed routes worship/names and worship/intentions. */
val NAMES_GROUP: Int get() = WORSHIP_GROUPS.indexOfFirst { it.first == NAMES_TITLE }
val INTENTIONS_GROUP: Int get() = WORSHIP_GROUPS.indexOfFirst { it.first == INTENTIONS_TITLE }

/** عبادتي groups, in the owner's order. Each opens a full-content feed of its categories. */
val WORSHIP_GROUPS: List<Pair<String, List<String>>> = listOf(
    "الصلوات الخمس" to listOf("prayer_meanings", "prayer_khushu", "prayer_preparation", "prayer_benefits", "prayer_adhkar"),
    "أذكار الصباح والمساء" to listOf("morning_adhkar", "evening_adhkar"),
    "الشروق والضحى" to listOf("sunrise_duha"),
    "السنن الرواتب" to listOf("sunnah_prayers"),
    "قيام الليل" to listOf("night_prayer"),
    "الوتر" to listOf("witr"),
    NAMES_TITLE to listOf("allah_names", "allah_names_posts"),
    INTENTIONS_TITLE to listOf("prayer_intentions", "after_prayer_intentions", "work_intentions", "daily_intentions"),
    "فوائد الذكر من كلام أهل العلم" to listOf("dhikr_benefits"),
    "أذكار النوم والاستيقاظ" to listOf("sleep_adhkar"),
)

private val CATEGORY_TITLES = mapOf(
    "prayer_meanings" to "معاني الصلاة", "prayer_khushu" to "الخشوع", "prayer_preparation" to "التهيئة للصلاة",
    "prayer_intentions" to "نوايا الصلاة", "prayer_benefits" to "فضل الصلاة", "prayer_adhkar" to "الأذكار بعد الصلاة",
    "morning_adhkar" to "أذكار الصباح", "evening_adhkar" to "أذكار المساء", "sunrise_duha" to "الشروق والضحى",
    "sunnah_prayers" to "السنن الرواتب", "night_prayer" to "قيام الليل والثلث الأخير", "witr" to "الوتر",
    "work_intentions" to "نوايا العمل", "daily_intentions" to "نوايا العادات اليومية", "allah_names" to "الأسماء",
    "allah_names_posts" to "منشورات الأسماء", "sleep_adhkar" to "النوم والاستيقاظ", "after_prayer_intentions" to "نوايا ما بعد الصلاة",
    "dhikr_benefits" to "فوائد الذكر",
)

@Composable
private fun rememberLibrary(): WorshipLibrary? {
    val library by WorshipLibraryStore.library.collectAsStateWithLifecycle()
    return library
}

/** The worship library section of عبادتي. */
@Composable
fun WorshipLibrarySection(onOpenGroup: (Int) -> Unit) {
    val library = rememberLibrary() ?: return
    WORSHIP_GROUPS.forEachIndexed { index, (title, categories) ->
        val count = categories.sumOf { library.byCategory(it).size }
        if (count > 0) {
            WaCard(modifier = Modifier.fillMaxWidth().clickable { onOpenGroup(index) }) {
                Text(if (title == NAMES_TITLE) "$title (${WaDates.formatNumber(library.byCategory("allah_names").size.toLong())})" else title,
                    style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(categories.mapNotNull { CATEGORY_TITLES[it] }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
    }
}

/** Full-content feed of one group, readable without opening each post; optional slides. */
@Composable
fun WorshipGroupScreen(index: Int, onOpenItem: (String) -> Unit, onBack: () -> Unit) {
    val library = rememberLibrary()
    val (title, categories) = WORSHIP_GROUPS.getOrElse(index) { WORSHIP_GROUPS.first() }
    var slides by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val items = remember(library, query) {
        val q = PostFeed.normalize(query.trim())
        library?.let { lib -> categories.flatMap { cat -> lib.byCategory(cat) } }.orEmpty()
            .filter { q.isEmpty() || q in PostFeed.normalize(it.title + " " + it.fullPost) }
    }
    WaScreen(title = title, onBack = onBack, actions = {
        TextButton(onClick = { slides = !slides }) { Text(if (slides) "قائمة" else "شرائح") }
    }) { padding ->
        if (slides && items.isNotEmpty()) {
            val pager = rememberPagerState { items.size }
            HorizontalPager(pager, Modifier.fillMaxSize().padding(padding)) { page ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(WaTheme.spacing.md)) {
                    Text("${WaDates.formatNumber(page + 1L)} / ${WaDates.formatNumber(items.size.toLong())}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                    FullPost(items[page], onOpenItem)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = WaTheme.spacing.md),
                verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
            ) {
                item(key = "search") {
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("بحث") },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (items.isEmpty()) item(key = "none") { Text("لا توجد نتائج.") }
                var lastCategory = ""
                items.forEach { entry ->
                    if (entry.category != lastCategory) {
                        lastCategory = entry.category
                        item(key = "h-" + entry.category) {
                            Text(CATEGORY_TITLES[entry.category] ?: "", style = MaterialTheme.typography.titleLarge,
                                color = WaTheme.colors.accent, modifier = Modifier.semantics { heading() })
                        }
                    }
                    item(key = entry.id) { WaCard(modifier = Modifier.fillMaxWidth()) { FullPost(entry, onOpenItem) } }
                }
            }
        }
    }
}

/** A notification tap: the one post, or every post a combined notification used. */
@Composable
fun WorshipItemsScreen(ids: List<String>, onOpenItem: (String) -> Unit, onBack: () -> Unit) {
    val library = rememberLibrary()
    val items = ids.mapNotNull { library?.items?.get(it) }
    WaScreen(title = items.singleOrNull()?.title ?: "محتوى التذكير", onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            if (items.isEmpty()) Text("هذا المحتوى لم يعد متاحًا.")
            items.forEach { WaCard(modifier = Modifier.fillMaxWidth()) { FullPost(it, onOpenItem) } }
        }
    }
}

@Composable
private fun FullPost(item: WorshipItem, onOpenItem: (String) -> Unit) {
    Text(item.title, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
    if (item.arabicText.isNotBlank()) {
        Text(item.arabicText, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.accent,
            modifier = Modifier.padding(vertical = WaTheme.spacing.sm))
        if (item.count > 1) Text("العدد: ${WaDates.formatNumber(item.count.toLong())}" + (if (item.countNote.isNotBlank()) " — ${item.countNote}" else ""),
            style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
    }
    Text(item.fullPost, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
    if (item.action.isNotBlank()) {
        Text("تطبيق عملي: ${item.action}", style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary,
            modifier = Modifier.padding(top = WaTheme.spacing.sm))
    }
    if (item.sources.isNotEmpty()) {
        Text("المصادر", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.padding(top = WaTheme.spacing.sm))
        item.sources.forEach { s ->
            Text("• ${s.citation}" + (s.grade?.let { " — $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
        }
    }
    CopyShareRow(item.title) { ShareText.worship(item) }
    if (item.related.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
            TextButton(onClick = { onOpenItem(item.related.first()) }) { Text("محتوى مرتبط") }
        }
    }
}
