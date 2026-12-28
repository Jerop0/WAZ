package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.SectionHeader
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaTopAction
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hadith.data.HadithSeeder
import com.wadhakkir.feature.hadith.domain.HadithLibrary
import com.wadhakkir.feature.worship.data.WorshipCatalog

data class WorshipActions(
    val onPrayer: () -> Unit = {},
    val onAdhkar: () -> Unit = {},
    val onHadith: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onGroup: (Int) -> Unit = {},
    val onMore: () -> Unit = {},
)

/** «عبادتي»: the acts of worship that have a page of their own, then the library by its groups. The Quran has its own tab. */
@Composable
fun WorshipHubScreen(actions: WorshipActions) {
    val hadiths by WorshipCatalog.state.collectAsStateWithLifecycle()
    WaScreen(
        title = "عبادتي",
        actions = { WaTopAction(WaIcons.Menu, "المزيد والإعدادات", Modifier.testTag("open_more"), onClick = actions.onMore) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter).padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            WaLinkCard("الصلاة", WaIcons.Mosque, about = "المواقيت وتعلّم أحكامها", onClick = actions.onPrayer)
            WaLinkCard("الأذكار", WaIcons.Beads, about = "الصباح والمساء وبعد الصلاة", onClick = actions.onAdhkar)
            val count = HadithLibrary.visible(emptyList(), hadiths?.hadith).size.takeIf { it > 0 } ?: HadithSeeder.COUNT
            WaLinkCard("الأحاديث", WaIcons.Hadith, about = "البحث، وهل يصح؟", value = WaDates.formatNumber(count.toLong()), onClick = actions.onHadith)
            WaLinkCard("الصيام", WaIcons.Moon, about = "أسراره وقواعده وأيامه", onClick = actions.onFasting)
            SectionHeader("مكتبة العبادة", Modifier.padding(top = 4.dp))
            WorshipLibrarySection(onOpenGroup = actions.onGroup)
        }
    }
}
