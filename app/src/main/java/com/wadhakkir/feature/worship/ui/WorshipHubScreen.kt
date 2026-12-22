package com.wadhakkir.feature.worship.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brightness5
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.theme.WaTheme

/**
 * عبادتي — prayer, adhkar, reading, intentions and fasting.
 * Each opens its own existing screen; prayer and adhkar are never merged into one content screen.
 */
@Composable
fun WorshipHubScreen(
    onOpenPrayer: () -> Unit,
    onOpenAdhkar: () -> Unit,
    onOpenMore: (() -> Unit)? = null,
    onOpenQuran: (() -> Unit)? = null,
    onOpenHadith: (() -> Unit)? = null,
    onOpenFasting: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onOpenWorshipGroup: ((Int) -> Unit)? = null,
    onOpenWorshipReminders: (() -> Unit)? = null,
) {
    WaScreen(
        title = "عبادتي",
        actions = {
            if (onOpenMore != null) {
                IconButton(onClick = onOpenMore) {
                    Icon(Icons.Outlined.GridView, contentDescription = "المزيد")
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            WorshipEntry(
                icon = Icons.Outlined.Mosque,
                title = "الصلاة",
                subtitle = "المواقيت، التذكير، وتعلّم أحكام الصلاة",
                onClick = onOpenPrayer,
            )
            WorshipEntry(
                icon = Icons.Outlined.Brightness5,
                title = "الأذكار",
                subtitle = "أذكار الصباح والمساء والنوم والمسجد",
                onClick = onOpenAdhkar,
            )
            onOpenWorshipReminders?.let {
                WorshipEntry(Icons.Outlined.Brightness5, "تذكيرات العبادات", "الشروق، الضحى، قيام الليل، الثلث الأخير، الوتر، نية العمل", it)
            }
            onOpenWorshipGroup?.let { WorshipLibrarySection(onOpenGroup = it) }
            onOpenQuran?.let { WorshipEntry(Icons.Outlined.GridView, "القرآن الكريم", "السور وورد القراءة", it) }
            onOpenHadith?.let { WorshipEntry(Icons.Outlined.GridView, "الأحاديث", "المتن والمصدر ودرجة الحديث", it) }
            onOpenFasting?.let { WorshipEntry(Icons.Outlined.Mosque, "الصيام", "رمضان وصيام التطوع", it) }
            onOpenSettings?.let { WorshipEntry(Icons.Outlined.GridView, "الإعدادات", "التنبيهات والمظهر والوقت", it) }
        }
    }
}

@Composable
private fun WorshipEntry(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    WaCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                Spacer(Modifier.size(WaTheme.spacing.xs))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
            }
        }
    }
}
