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
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.wadhakkir.core.notifications.DivineNames
import com.wadhakkir.feature.worship.data.WorshipCatalog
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
    onOpenNames: (() -> Unit)? = null,
    onOpenIntentions: (() -> Unit)? = null,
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
            // Phase 1 library: the five prayers, adhkar, Duha, Rawatib, night, Witr, intentions and the names.
            onOpenWorshipReminders?.let {
                WorshipEntry(Icons.Outlined.Brightness5, "تذكيرات العبادات", "الضحى، قيام الليل، الثلث الأخير، الوتر، نية العمل", it)
            }
            onOpenWorshipGroup?.let { WorshipLibrarySection(onOpenGroup = it) }
            onOpenQuran?.let { WorshipEntry(Icons.Outlined.GridView, "القرآن الكريم", "السور وورد القراءة", it) }
            onOpenHadith?.let { WorshipEntry(Icons.Outlined.GridView, "الأحاديث", "المتن والمصدر ودرجة الحديث", it) }
            onOpenNames?.let { WorshipEntry(Icons.Outlined.Brightness5, "أسماء الله الحسنى", "المعاني والمراجع", it) }
            onOpenIntentions?.let { WorshipEntry(Icons.Outlined.Brightness5, "النوايا", "العمل والطعام والصلاة", it) }
            onOpenFasting?.let { WorshipEntry(Icons.Outlined.Mosque, "الصيام", "رمضان وصيام التطوع", it) }
            onOpenSettings?.let { WorshipEntry(Icons.Outlined.GridView, "الإعدادات", "التنبيهات والمظهر والوقت", it) }
        }
    }
}

@Composable
fun WorshipReadingScreen(names: Boolean, onBack: () -> Unit) {
    val published by WorshipCatalog.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val rows = if (names) {
        published?.names.orEmpty().map { it.label to (it.detail + "\n" + it.reference) }
            .ifEmpty { DivineNames.defaults.map { it.name to (it.meaning + "\n" + it.reference) } }
    } else {
        published?.intentions.orEmpty().map { it.label to it.detail }.ifEmpty {
            listOf(
                "العمل" to "انوِ إتقان عملك ونفع الناس والكسب الحلال.",
                "الطعام" to "انوِ بطعامك أن تتقوّى على الطاعة.",
                "الصلاة" to "تهيّأ للوقوف بين يدي الله واستحضر نيّتك.",
                "القرآن" to "خصّص من وقت الانتظار دقائق للقراءة والتدبّر.",
            )
        }
    }
    WaScreen(title = if (names) "أسماء الله الحسنى" else "النوايا", onBack = onBack) { padding ->
        val matches = rows.filter { it.first.contains(query.trim()) || it.second.contains(query.trim()) }
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = WaTheme.spacing.md)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("بحث") }, modifier = Modifier.fillMaxWidth())
            if (matches.isEmpty()) Text("لا توجد نتائج.")
            androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                items(matches.size) { index ->
                    val (title, body) = matches[index]
                    WaCard(modifier = Modifier.fillMaxWidth()) {
                        Text(title, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.accent)
                        Text(body, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
                    }
                }
            }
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
