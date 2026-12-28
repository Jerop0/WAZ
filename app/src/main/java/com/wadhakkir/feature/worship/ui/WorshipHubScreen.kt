package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme

data class WorshipActions(
    val onPrayer: () -> Unit = {},
    val onAdhkar: () -> Unit = {},
    val onQuran: () -> Unit = {},
    val onHadith: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onGroup: (Int) -> Unit = {},
    val onMore: () -> Unit = {},
)

/** «عبادتي»: the five acts of worship that have a page of their own, then the library by its groups. */
@Composable
fun WorshipHubScreen(actions: WorshipActions) {
    WaScreen(
        title = "عبادتي",
        actions = { IconButton(onClick = actions.onMore) { Icon(WaIcons.Menu, contentDescription = "المزيد", tint = WaTheme.colors.textSecondary) } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaLinkRow("الصلاة", about = "المواقيت وتعلّم أحكامها", icon = WaIcons.Mosque, onClick = actions.onPrayer)
            WaLinkRow("الأذكار", about = "الصباح والمساء والنوم، وبعد الصلاة", icon = WaIcons.Sunrise, onClick = actions.onAdhkar)
            WaLinkRow("القرآن الكريم", about = "المصحف كاملًا", icon = WaIcons.Book, onClick = actions.onQuran)
            WaLinkRow("الأحاديث", about = "الصحيح منها، والبحث فيها", icon = WaIcons.Star, onClick = actions.onHadith)
            WaLinkRow("الصيام", about = "أسراره وقواعده وأيامه", icon = WaIcons.Moon, onClick = actions.onFasting)
            WaHint("مكتبة العبادة", Modifier.padding(top = 20.dp))
            WorshipLibrarySection(onOpenGroup = actions.onGroup)
            Spacer(Modifier.height(32.dp))
        }
    }
}
