package com.wadhakkir.feature.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme

data class MoreActions(
    val onQuran: () -> Unit = {},
    val onHadith: () -> Unit = {},
    val onFasting: () -> Unit = {},
    val onAccountability: () -> Unit = {},
    val onOwnAdhkar: () -> Unit = {},
    val onQuranPlan: () -> Unit = {},
    val onCalendar: () -> Unit = {},
    val onAlerts: () -> Unit = {},
    val onGuide: () -> Unit = {},
    val onSettings: () -> Unit = {},
)

/** «المزيد»: everything that is not on the first page or in the bar, one row each. */
@Composable
fun MoreScreen(actions: MoreActions, onBack: () -> Unit) {
    WaScreen(title = "المزيد", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter)) {
            WaLinkRow("القرآن الكريم", about = "المصحف كاملًا", onClick = actions.onQuran)
            WaLinkRow("الأحاديث", about = "٨٠ حديثًا، والبحث في كتب السنة", onClick = actions.onHadith)
            WaLinkRow("الصيام", about = "أسراره وقواعده وأيامه", onClick = actions.onFasting)
            WaLinkRow("حاسب نفسك", about = "علامات يومك، لك وحدك", onClick = actions.onAccountability)
            WaLinkRow("ورد القرآن", about = "هدفك اليومي وما قرأت", onClick = actions.onQuranPlan)
            WaLinkRow("أذكاري الخاصة", about = "أذكار تضيفها أنت وتعدّها", onClick = actions.onOwnAdhkar)
            WaLinkRow("التقويم الهجري", onClick = actions.onCalendar)
            Spacer(Modifier.height(20.dp))
            WaLinkRow("الأذان والإشعارات", onClick = actions.onAlerts)
            WaLinkRow("كيف أستخدم التطبيق؟", onClick = actions.onGuide)
            WaLinkRow("الإعدادات", onClick = actions.onSettings)
            Spacer(Modifier.height(32.dp))
        }
    }
}
