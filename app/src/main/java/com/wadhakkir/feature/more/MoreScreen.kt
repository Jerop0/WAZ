package com.wadhakkir.feature.more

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
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Brightness5
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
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

/** المزيد — exactly the five approved secondary destinations (V1). No obsolete entries. */
@Composable
fun MoreScreen(
    onOpenSettings: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenQuran: () -> Unit,
    onOpenHadith: () -> Unit,
    onOpenAdhkar: () -> Unit,
    onOpenFocus: () -> Unit,
) {
    WaScreen(title = "المزيد") { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            MoreItem(Icons.Outlined.Settings, "الإعدادات", "المظهر، التقويم الهجري، التذكيرات، الأذونات", onOpenSettings)
            MoreItem(Icons.Outlined.Mosque, "الصلاة", "المواقيت، التذكير، وتعلّم أحكام الصلاة", onOpenPrayer)
            MoreItem(Icons.Outlined.MenuBook, "القرآن", "المصحف كاملًا والقراءة في السياق", onOpenQuran)
            MoreItem(Icons.Outlined.Article, "الأحاديث", "تصفّح الأحاديث والبحث فيها", onOpenHadith)
            MoreItem(Icons.Outlined.Brightness5, "الأذكار", "أذكار الصباح والمساء والنوم والمسجد", onOpenAdhkar)
            MoreItem(Icons.Outlined.CenterFocusStrong, "التركيز", "جلسات التركيز", onOpenFocus)
        }
    }
}

@Composable
private fun MoreItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    WaCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
    }
}
