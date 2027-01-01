package com.wadhakkir.feature.more

import androidx.compose.runtime.Composable
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaLinkRow
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen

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
    val onWidgets: () -> Unit = {},
    val onSettings: () -> Unit = {},
)

/** «الإعدادات والمزيد»: the settings first, then everything that is not in the bar. The wheel on «اليوم» opens it. */
@Composable
fun MoreScreen(actions: MoreActions, onBack: () -> Unit) {
    WaScreen(title = "الإعدادات والمزيد", onBack = onBack) { padding ->
        WaCards(padding) {
            WaRows {
                WaLinkRow("الإعدادات", about = "مدينتك، والمظهر، والوقت", onClick = actions.onSettings)
                WaLinkRow("الأذان والإشعارات", about = "الصوت، وكم تنبيهًا يصلك", onClick = actions.onAlerts)
                WaLinkRow("على شاشة هاتفك", about = "الصلاة القادمة والأذكار، وشاشة القفل", onClick = actions.onWidgets)
                WaLinkRow("كيف أستخدم التطبيق؟", onClick = actions.onGuide)
            }
            WaRows {
                WaLinkRow("القرآن الكريم", about = "المصحف كاملًا", onClick = actions.onQuran)
                WaLinkRow("الأحاديث", about = "٨٠ حديثًا، والبحث في كتب السنة", onClick = actions.onHadith)
                WaLinkRow("الصيام", about = "أسراره وقواعده وأيامه", onClick = actions.onFasting)
                WaLinkRow("زادي اليوم", about = "علامات يومك، لك وحدك", onClick = actions.onAccountability)
                WaLinkRow("ورد القرآن", about = "هدفك اليومي وما قرأت", onClick = actions.onQuranPlan)
                WaLinkRow("أذكاري الخاصة", about = "أذكار تضيفها أنت وتعدّها", onClick = actions.onOwnAdhkar)
                WaLinkRow("التقويم الهجري", onClick = actions.onCalendar)
            }
        }
    }
}
