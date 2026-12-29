package com.wadhakkir.update

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wadhakkir.R
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.theme.CardShape
import com.wadhakkir.core.designsystem.theme.LogoPaper
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates

/** «١٣ ميجابايت». */
internal fun sizeAr(bytes: Long): String = WaDates.formatNumber(((bytes + 999_999) / 1_000_000).coerceAtLeast(1)) + " ميجابايت"

/** The newer version, and everything that has to be known to decide. Nothing is brought before «حدّث الآن». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(state: UpdateState, offer: UpdateInfo, running: String, metered: Boolean, onNow: () -> Unit, onLater: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onLater, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WaTheme.colors.card, dragHandle = null, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) { UpdateSheetContent(state, offer, running, metered, onNow, onLater) }
}

@Composable
fun UpdateSheetContent(state: UpdateState, offer: UpdateInfo, running: String, metered: Boolean, onNow: () -> Unit, onLater: () -> Unit) {
    val context = LocalContext.current
    /** «حدّث الآن» was pressed, and Android wants a permission first. */
    var needsLeave by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(needsLeave) {
        if (needsLeave && Installer.allowed(context)) {
            needsLeave = false
            onNow()
        }
        onPauseOrDispose { }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 22.dp, bottom = 18.dp).testTag("update_sheet"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val shape = RoundedCornerShape(16.dp)
            Box(Modifier.size(60.dp).clip(shape).background(LogoPaper).border(1.dp, WaTheme.colors.border, shape), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.size(50.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("نسخة جديدة جاهزة", style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { heading() })
                Text("${offer.versionName} بدل $running · ${sizeAr(offer.size)}", style = MaterialTheme.typography.labelMedium, color = WaTheme.colors.textSecondary, modifier = Modifier.testTag("update_versions"))
            }
        }
        offer.notesAr.take(3).forEach { line ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(top = 11.dp).size(5.dp).background(WaTheme.colors.accent, CircleShape))
                Text(line, style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary)
            }
        }
        val said = when {
            needsLeave -> "اسمح لـ WaZaker بتثبيت التطبيقات في الصفحة التي ستُفتح، ثم ارجع، ونكمل وحدنا."
            state.now && state.stage == UpdateStage.READY -> "نثبّتها الآن…"
            state.now -> "نُنزّل النسخة الجديدة…"
            state.stage == UpdateStage.OFFLINE -> "لم نصل إلى الخادم. افتح الإنترنت ثم حاول مرة أخرى."
            state.stage == UpdateStage.REFUSED -> "لم نثبّت النسخة الجديدة: ${state.refusal.orEmpty()} نسختك الحالية كما هي."
            metered && state.wifiOnly -> "أنت الآن على بيانات الهاتف لا على الواي فاي. حجم النسخة ${sizeAr(offer.size)}."
            else -> null
        }
        said?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = WaTheme.colors.textPrimary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("update_said")) }
        if (state.now) {
            WaProgressLine(if (state.stage == UpdateStage.READY) 1f else state.progress, Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("update_progress"))
        } else {
            WaPrimaryButton(
                if (needsLeave) "افتح صفحة السماح" else "حدّث الآن",
                onClick = {
                    when {
                        needsLeave -> Installer.openPermission(context)
                        Installer.allowed(context) -> onNow()
                        else -> needsLeave = true
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("update_now"),
            )
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("update_later")) {
                Text("لاحقًا", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent)
            }
        }
        // Android closes an app that it updates and does not open it again.
        Text(
            "يُغلق التطبيق لحظة، ثم تفتحه من جديد. تبقى بياناتك كما هي.", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** On top of «اليوم» until the version is here. */
@Composable
fun UpdateCard(onOpen: () -> Unit) {
    WaCard(Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onOpen).testTag("update_card")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("نسخة جديدة جاهزة", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            Text("حدّث", style = MaterialTheme.typography.labelLarge, color = WaTheme.colors.accent)
        }
    }
}
