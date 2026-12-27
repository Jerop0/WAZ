package com.wadhakkir.feature.notice.ui

import com.wadhakkir.feature.share.domain.ShareText
import com.wadhakkir.feature.share.ui.CopyShareRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.theme.WaReadingStyle
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.notice.domain.PagePost
import com.wadhakkir.feature.notice.domain.PageSection

/** Most of the screen, over a dimmed background; a tap on the background closes it. [page] is null when it is gone. */
@Composable
fun NoticeWindow(page: NoticePage?, onClose: () -> Unit, onOpenApp: (String) -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // For touch only: a screen reader has the «إغلاق» button and the back gesture.
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
                .testTag("notice_outside").clearAndSetSemantics { },
        )
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = WaTheme.spacing.md).widthIn(max = 640.dp)
                .fillMaxWidth().fillMaxHeight(0.88f).testTag("notice_window"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(WaTheme.spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
                ) {
                    if (page == null) {
                        Text("هذا الإشعار قديم ولم يعد نصه محفوظًا.", style = WaReadingStyle, color = WaTheme.colors.textPrimary)
                    } else {
                        PageBody(page, onOpenApp)
                    }
                }
                HorizontalDivider(color = WaTheme.colors.border)
                Row(Modifier.fillMaxWidth().padding(WaTheme.spacing.md), horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    WaPrimaryButton("إغلاق", onClick = onClose, modifier = Modifier.weight(1f).testTag("notice_close"))
                    WaSecondaryButton("فتح التطبيق", onClick = { onOpenApp(page?.route ?: "today") }, modifier = Modifier.weight(1f).testTag("notice_open_app"))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PageBody(page: NoticePage, onOpenApp: (String) -> Unit) {
    Column {
        Text(page.title, style = MaterialTheme.typography.headlineSmall, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(page.time, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textSecondary)
        CopyShareRow("الإشعار كاملًا", Modifier.testTag("notice_share_all")) { ShareText.notice(page) }
    }
    page.sections.forEach { SectionText(it) }
    if (page.buttons.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
            page.buttons.forEach { b -> OutlinedButton(onClick = { onOpenApp(b.route) }) { Text(b.label) } }
        }
    }
    val posts = page.sections.filter { it.post != null }.distinctBy { it.post?.id }
    if (posts.isNotEmpty()) {
        Title("المنشور كاملًا")
        posts.forEach { section -> section.post?.let { PostText(section.label, it) } }
    }
    if (page.related.isNotEmpty()) {
        Title("منشورات مرتبطة")
        page.related.forEach { RelatedPost(it) }
    }
    val numbers = page.sections.map { it.lineNo }.filter { it > 0 }.distinct()
    if (numbers.isNotEmpty()) {
        Text(
            "لو لاحظت خطأ، أخبرنا برقم السطر: " + numbers.joinToString("، ") { WaDates.formatNumber(it.toLong()) },
            style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, modifier = Modifier.testTag("notice_numbers"),
        )
    }
}

@Composable
private fun Title(text: String) {
    HorizontalDivider(color = WaTheme.colors.border)
    Text(text, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
}

@Composable
private fun SectionText(section: PageSection) {
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(section.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f).semantics { heading() })
            CopyShareRow(section.label) { ShareText.section(section) }
        }
        Text(section.text, style = WaReadingStyle, color = WaTheme.colors.textPrimary)
        if (section.lineNo > 0) {
            Text("سطر ${WaDates.formatNumber(section.lineNo.toLong())}", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun PostText(label: String?, post: PagePost) {
    Column(verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent)
        Text(post.title, style = MaterialTheme.typography.titleMedium, color = WaTheme.colors.textPrimary)
        PostBody(post)
        CopyShareRow(post.title) { ShareText.post(post) }
    }
}

@Composable
private fun PostBody(post: PagePost) {
    Text(post.text, style = WaReadingStyle, color = WaTheme.colors.textPrimary)
    post.sources.forEach { Text("المصدر: $it", style = MaterialTheme.typography.bodySmall, color = WaTheme.colors.textSecondary) }
}

/** The title; a tap opens the full text in the same window. */
@Composable
private fun RelatedPost(post: PagePost) {
    var open by rememberSaveable(post.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.xs)) {
        Text(
            (if (open) "− " else "+ ") + post.title,
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "إخفاء المنشور" else "قراءة المنشور") { open = !open }
                .padding(vertical = WaTheme.spacing.sm).testTag("notice_related"),
        )
        if (open) PostBody(post)
        CopyShareRow(post.title) { ShareText.post(post) }
    }
}
