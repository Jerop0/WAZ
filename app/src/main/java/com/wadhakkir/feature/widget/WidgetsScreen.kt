package com.wadhakkir.feature.widget

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.BackgroundRestrictions
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.hijri.data.PhoneWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How to add a widget by hand on this phone, in three steps. Pure. */
object WidgetHelp {
    fun steps(manufacturer: String?): List<String> {
        val m = manufacturer.orEmpty().lowercase()
        val word = when {
            listOf("samsung").any { it in m } -> "«الأدوات» أسفل الشاشة"
            listOf("xiaomi", "redmi", "poco").any { it in m } -> "«إضافة أدوات» أسفل الشاشة"
            else -> "«الأدوات» (Widgets)"
        }
        return listOf("اضغط ضغطة طويلة على مكان فارغ في شاشة هاتفك.", "اختر $word، ثم ابحث عن WaZaker.", "اسحب ما تريده إلى الشاشة.")
    }

    /** These phones have a permission of their own for it, and refuse without a word. */
    fun needsPermission(manufacturer: String?): Boolean = manufacturer.orEmpty().lowercase().let { m -> listOf("xiaomi", "redmi", "poco", "vivo", "oppo", "realme").any { it in m } }
}

/** «على شاشة هاتفك»: each widget with one button, and the line of the lock screen. */
@Composable
fun WidgetsScreen(display: DayDisplay, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val day by display.settings.collectAsStateWithLifecycle()
    var placed by remember { mutableStateOf(display.placed()) }
    var asked by remember { mutableStateOf<PhoneWidget?>(null) }
    var help by remember { mutableStateOf(!display.canAdd()) }
    LifecycleResumeEffect(Unit) {
        placed = display.placed()
        onPauseOrDispose { }
    }
    // «أُضيف» is said only when the widget really lies on the screen. A phone that took the request and did nothing gets the help.
    LaunchedEffect(asked) {
        val wanted = asked ?: return@LaunchedEffect
        repeat(20) {
            delay(1_000)
            placed = display.placed()
            if (wanted in placed) { asked = null; help = false; return@LaunchedEffect }
        }
        help = true
        asked = null
    }
    WidgetsContent(
        placed, help, day.lockScreen, onBack,
        onAdd = { w -> if (display.add(w)) asked = w else help = true },
        onLockScreen = { on ->
            scope.launch { display.update(day.copy(lockScreen = on)) }
            if (on && !NotificationAccess.areNotificationsEnabled(context)) NotificationAccess.openAppNotificationSettings(context)
        },
        onPermission = if (WidgetHelp.needsPermission(Build.MANUFACTURER)) ({ BackgroundRestrictions.openAppDetailsSettings(context) }) else null,
    )
}

@Composable
fun WidgetsContent(
    placed: Set<PhoneWidget>, help: Boolean, lockScreen: Boolean, onBack: () -> Unit = {}, onAdd: (PhoneWidget) -> Unit = {}, onLockScreen: (Boolean) -> Unit = {},
    onPermission: (() -> Unit)? = null,
) {
    WaScreen(title = "على شاشة هاتفك", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("widgets")) {
            WaHint("اضغط «أضف»، ثم وافق في نافذة الهاتف. لا تحتاج إلى شيء آخر.")
            PhoneWidget.entries.forEach { w ->
                WaCard(Modifier.testTag("widget_${w.name}")) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(w.titleAr, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                            WaHint(w.aboutAr)
                        }
                        if (w in placed) Text("أُضيف", style = MaterialTheme.typography.titleSmall, color = WaTheme.colors.accent, modifier = Modifier.testTag("added_${w.name}"))
                        else WaPrimaryButton("أضف", { onAdd(w) }, Modifier.testTag("add_${w.name}"))
                    }
                }
            }
            WaRows { WaSwitchRow("شاشة القفل", lockScreen, Modifier.testTag("lock_screen"), about = "الصلاة القادمة وذكر، والهاتف مغلق. بلا صوت ولا اهتزاز.") { onLockScreen(it) } }
            if (help) Help(onPermission)
        }
    }
}

@Composable
private fun Help(onPermission: (() -> Unit)?) = WaCard(Modifier.testTag("widget_help"), label = "إن لم يظهر على شاشتك") {
    onPermission?.let {
        WaHint("بعض الهواتف تطلب إذنًا: افتح إعدادات التطبيق، ثم الأذونات، واسمح بـ«اختصارات الشاشة الرئيسية»، ثم اضغط «أضف» مرة أخرى.", Modifier.padding(top = 4.dp))
        WaTextAction("فتح إعدادات التطبيق", it)
    }
    WidgetHelp.steps(Build.MANUFACTURER).forEachIndexed { i, step ->
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StepPicture(i)
            Text("${WaDates.formatNumber(i + 1L)}. $step", style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        }
    }
}

/** A small phone: a long press, the list of widgets, and the widget on the screen. */
@Composable
private fun StepPicture(step: Int) {
    val line = WaTheme.colors.textSecondary
    val accent = WaTheme.colors.accent
    val soft = WaTheme.colors.soft
    Canvas(Modifier.size(width = 54.dp, height = 88.dp)) {
        val pen = Stroke(2.dp.toPx())
        val round = CornerRadius(8.dp.toPx())
        drawRoundRect(soft, cornerRadius = round)
        drawRoundRect(line, cornerRadius = round, style = pen)
        fun part(x: Float, y: Float, w: Float, h: Float, filled: Boolean) {
            val at = Offset(size.width * x, size.height * y)
            val box = Size(size.width * w, size.height * h)
            if (filled) drawRoundRect(accent, at, box, CornerRadius(4.dp.toPx())) else drawRoundRect(line, at, box, CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        }
        when (step) {
            0 -> { drawCircle(accent, 6.dp.toPx(), center); drawCircle(accent, 13.dp.toPx(), center, style = pen) }
            1 -> { part(0.15f, 0.55f, 0.7f, 0.14f, true); part(0.15f, 0.74f, 0.7f, 0.14f, false) }
            else -> { part(0.12f, 0.12f, 0.76f, 0.24f, true); for (i in 0..2) part(0.14f + i * 0.27f, 0.78f, 0.18f, 0.11f, false) }
        }
    }
}
