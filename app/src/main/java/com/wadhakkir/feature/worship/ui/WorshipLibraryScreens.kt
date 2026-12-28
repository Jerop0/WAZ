package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.CardLabel
import com.wadhakkir.core.designsystem.component.CardPaddingWithActions
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkCard
import com.wadhakkir.core.designsystem.component.WaReadingText
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSearchField
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.component.waCardPart
import com.wadhakkir.core.designsystem.theme.WaNaskhStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.content.data.LibraryPosts
import com.wadhakkir.feature.content.data.PostFeed
import com.wadhakkir.feature.library.ui.PostText
import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary

private const val NAMES_TITLE = "أسماء الله الحسنى"
private const val INTENTIONS_TITLE = "النوايا"
private const val PRAYERS_TITLE = "الصلوات الخمس"
private const val BENEFITS_TITLE = "فوائد الذكر من كلام أهل العلم"

/** Group indexes for the fixed routes worship/names and worship/intentions. */
val NAMES_GROUP: Int get() = WORSHIP_GROUPS.indexOfFirst { it.first == NAMES_TITLE }
val INTENTIONS_GROUP: Int get() = WORSHIP_GROUPS.indexOfFirst { it.first == INTENTIONS_TITLE }

/** عبادتي groups, in the owner's order. Each opens a full-content feed of its categories. */
val WORSHIP_GROUPS: List<Pair<String, List<String>>> = listOf(
    PRAYERS_TITLE to listOf("prayer_meanings", "prayer_khushu", "prayer_preparation", "prayer_benefits", "prayer_adhkar"),
    "أذكار الصباح والمساء" to listOf("morning_adhkar", "evening_adhkar"),
    "الشروق والضحى" to listOf("sunrise_duha"),
    "السنن الرواتب" to listOf("sunnah_prayers"),
    "قيام الليل" to listOf("night_prayer"),
    "الوتر" to listOf("witr"),
    NAMES_TITLE to listOf("allah_names", "allah_names_posts"),
    INTENTIONS_TITLE to listOf("prayer_intentions", "after_prayer_intentions", "work_intentions", "daily_intentions"),
    BENEFITS_TITLE to listOf("dhikr_benefits"),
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

/** What a group looks like among the cards of عبادتي. The four of the approved picture come first. */
private class GroupCard(val group: String, val icon: ImageVector, val about: String? = null, val title: String = group)

private val GROUP_CARDS: List<GroupCard> by lazy(LazyThreadSafetyMode.NONE) {
    val first = listOf(
        GroupCard(NAMES_TITLE, WaIcons.Names, "المعنى، وكيف تتعبد به"),
        GroupCard(INTENTIONS_TITLE, WaIcons.Heart, "للصلاة والعمل ويومك كله"),
        GroupCard(PRAYERS_TITLE, WaIcons.Mosque, "المعاني والخشوع والتهيئة"),
        GroupCard(BENEFITS_TITLE, WaIcons.Leaf, "من كلام أهل العلم", "فوائد الذكر"),
    )
    val icons = mapOf("أذكار الصباح والمساء" to WaIcons.Sunrise, "الشروق والضحى" to WaIcons.Sunrise, "قيام الليل" to WaIcons.Moon, "الوتر" to WaIcons.Moon, "أذكار النوم والاستيقاظ" to WaIcons.Bed)
    first + WORSHIP_GROUPS.filter { (title, _) -> first.none { it.group == title } }.map { (title, categories) ->
        // The parts of the group, unless they only say its name again.
        GroupCard(title, icons[title] ?: WaIcons.Mosque, categories.mapNotNull { CATEGORY_TITLES[it] }.filter { it != title }.takeIf { it.isNotEmpty() }?.joinToString(" · "))
    }
}

/** The worship library section of عبادتي. */
@Composable
fun WorshipLibrarySection(onOpenGroup: (Int) -> Unit) {
    val library = rememberLibrary() ?: return
    GROUP_CARDS.forEach { card ->
        val index = WORSHIP_GROUPS.indexOfFirst { it.first == card.group }
        val categories = WORSHIP_GROUPS[index].second
        val count = if (card.group == NAMES_TITLE) library.byCategory(NAMES).size else categories.sumOf { library.byCategory(it).size }
        if (count > 0) WaLinkCard(card.title, card.icon, about = card.about, value = WaDates.formatNumber(count.toLong())) { onOpenGroup(index) }
    }
}

private const val NAMES = "allah_names"

/** The bookmarks of the posts. The library's names, intentions and benefits are also posts of المنشورات, so they share them. */
class SavedMarks(val keys: Set<String> = emptySet(), val toggle: (String) -> Unit = {})

private val POST_CATEGORIES = setOf(
    NAMES, "allah_names_posts", "dhikr_benefits", "prayer_intentions", "after_prayer_intentions", "work_intentions", "daily_intentions",
)

/** The key of the item's bookmark; null for an item that is not a post of its own. */
internal fun markOf(item: WorshipItem): String? = if (item.category in POST_CATEGORIES) "local-" + LibraryPosts.idOf(item.id) else null

/** Full-content feed of one group, readable without opening each post; optional slides. */
@Composable
fun WorshipGroupScreen(index: Int, onOpenItem: (String) -> Unit, onBack: () -> Unit, saved: SavedMarks = SavedMarks()) {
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
                WaCards(PaddingValues(0.dp)) {
                    WaHint("${WaDates.formatNumber(page + 1L)} من ${WaDates.formatNumber(items.size.toLong())}")
                    FullPost(items[page], onOpenItem, saved)
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = WaTheme.spacing.screenGutter, end = WaTheme.spacing.screenGutter, top = 4.dp, bottom = 24.dp),
            ) {
                item(key = "search") { WaSearchField(query, "بحث", { query = it }) }
                if (items.isEmpty()) item(key = "none") { WaHint("لا نتائج.", Modifier.padding(top = WaTheme.spacing.cards)) }
                items.groupBy { it.category }.forEach { (category, entries) ->
                    item(key = "h-$category") { SectionHeader(CATEGORY_TITLES[category].orEmpty(), Modifier.padding(top = WaTheme.spacing.cards, bottom = 2.dp)) }
                    if (category == NAMES) {
                        // Every name has a page of its own, with the next one a tap away.
                        itemsIndexed(entries, key = { _, e -> e.id }) { i, e -> NameRow(e, i == 0, i == entries.lastIndex, if (i == 0) Modifier.padding(top = 8.dp) else Modifier) { onOpenItem(e.id) } }
                    } else {
                        itemsIndexed(entries, key = { _, e -> e.id }) { _, e -> Column(Modifier.padding(top = 10.dp)) { FullPost(e, onOpenItem, saved) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameRow(item: WorshipItem, first: Boolean, last: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).waCardPart(first, last).heightIn(min = 58.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
            item.line?.text?.substringAfter(" — ", "")?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary) }
        }
        Icon(WaIcons.Forward, contentDescription = null, tint = WaTheme.colors.textSecondary, modifier = Modifier.size(18.dp))
    }
}

/** One item of the library, or every item that a combined notification used. One of the names opens its own page. */
@Composable
fun WorshipItemsScreen(ids: List<String>, onOpenItem: (String) -> Unit, onBack: () -> Unit, saved: SavedMarks = SavedMarks()) {
    val library = rememberLibrary()
    val items = ids.mapNotNull { library?.items?.get(it) }
    val single = items.singleOrNull()
    if (library != null && single != null && single.isName) {
        NamePage(single, library, onOpenItem, onBack, saved)
        return
    }
    WaScreen(title = if (single != null) CATEGORY_TITLES[single.category] ?: single.title else "محتوى التذكير", onBack = onBack) { padding ->
        WaCards(padding) {
            if (items.isEmpty() && library != null) WaHint("هذا المحتوى لم يعد متاحًا.")
            items.forEach { FullPost(it, onOpenItem, saved) }
        }
    }
}

@Composable
private fun FullPost(item: WorshipItem, onOpenItem: (String) -> Unit, saved: SavedMarks) {
    val mark = markOf(item)
    WaCard(Modifier.testTag("worship_${item.id}"), padding = CardPaddingWithActions) {
        Text(item.title, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
        if (item.arabicText.isNotBlank()) {
            WaReadingText(item.arabicText, Modifier.padding(top = 4.dp), style = WaNaskhStyle)
            if (item.count > 1) WaHint("العدد: ${WaDates.formatNumber(item.count.toLong())}" + (if (item.countNote.isNotBlank()) " — ${item.countNote}" else ""))
        }
        PostText(item.fullPost, Modifier.padding(top = 4.dp))
        if (item.action.isNotBlank()) WaReadingText("تطبيق عملي: ${item.action}", Modifier.padding(top = 8.dp))
        if (item.sources.isNotEmpty()) Sources(item, Modifier.padding(top = 8.dp))
        CopyShareRow(item.title, Modifier.padding(top = 4.dp), saved = mark in saved.keys, onSave = mark?.let { key -> { saved.toggle(key) } }) { ShareText.worship(item) }
        if (item.related.isNotEmpty()) WaTextAction("محتوى مرتبط", onClick = { onOpenItem(item.related.first()) })
    }
}

@Composable
internal fun Sources(item: WorshipItem, modifier: Modifier = Modifier) {
    Column(modifier) {
        CardLabel("المصادر")
        item.sources.forEach { s -> WaHint(WaDates.textDigits("· ${s.citation}" + (s.grade?.let { " — $it" } ?: ""))) }
    }
}
