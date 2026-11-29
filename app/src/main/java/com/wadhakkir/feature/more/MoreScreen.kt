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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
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

/** المزيد — secondary sections. Unbuilt ones are shown disabled with their backlog task. */
@Composable
fun MoreScreen(
    onOpenSettings: () -> Unit,
    onOpenWorship: () -> Unit,
    onOpenReminder: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenQuran: () -> Unit,
    onOpenWird: () -> Unit,
    onOpenLearning: () -> Unit,
) {
    WaScreen(
        title = "المزيد",
        actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "الإعدادات") } },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = WaTheme.spacing.md, vertical = WaTheme.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm),
        ) {
            MoreItem(Icons.Outlined.Settings, "الإعدادات", "المظهر، الجدول، الخصوصية، عن التطبيق", enabled = true, onClick = onOpenSettings)
            MoreItem(Icons.Outlined.CenterFocusStrong, "التذكيرات", "جمل التفكّر في النية والآخرة", enabled = true, onClick = onOpenReminder)
            MoreItem(Icons.Outlined.Mosque, "الصلاة", "تتبع الصلوات اليومية", enabled = true, onClick = onOpenPrayer)
            MoreItem(Icons.Outlined.MenuBook, "القرآن", "تقدمك اليومي في القراءة", enabled = true, onClick = onOpenQuran)
            MoreItem(Icons.Outlined.School, "وردي", "أذكاري اليومية", enabled = true, onClick = onOpenWird)
            MoreItem(Icons.Outlined.AutoStories, "مصادر التعلم", "فيديوهات، دورات، كتب، PDF", enabled = true, onClick = onOpenLearning)
            MoreItem(Icons.Outlined.AutoStories, "زاد", "لم يُبنَ بعد — المهمة WAZ-024")
            MoreItem(Icons.AutoMirrored.Outlined.MenuBook, "مكتبتي", "لم يُبنَ بعد — المهمة WAZ-025")
            MoreItem(Icons.Outlined.Alarm, "المنبه", "لم يُبنَ بعد — المهمة WAZ-020")
        }
    }
}

@Composable
private fun MoreItem(icon: ImageVector, title: String, subtitle: String, enabled: Boolean = false, onClick: () -> Unit = {}) {
    WaCard(modifier = if (enabled) Modifier.clickable(onClick = onClick) else Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else WaTheme.colors.textSecondary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(WaTheme.spacing.md))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) WaTheme.colors.textPrimary else WaTheme.colors.textSecondary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary)
            }
        }
    }
}

