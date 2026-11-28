package com.wadhakkir.feature.purpose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.purpose.data.GoalPriority
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import kotlin.coroutines.cancellation.CancellationException

/** Arabic name of a hierarchy level, e.g. in titles and the level picker. */
fun PurposeLevel.labelAr(): String = when (this) {
    PurposeLevel.LIFE -> "غايتي في الحياة"
    PurposeLevel.LONG_TERM -> "هدف بعيد المدى"
    PurposeLevel.ANNUAL -> "هدف سنوي"
    PurposeLevel.MONTHLY -> "هدف شهري"
    PurposeLevel.WEEKLY -> "هدف أسبوعي"
    PurposeLevel.DAILY -> "هدف يومي"
    PurposeLevel.ACTIVITY -> "نشاط"
}

/** Short form for badges. */
fun PurposeLevel.shortAr(): String = when (this) {
    PurposeLevel.LIFE -> "الغاية"
    PurposeLevel.LONG_TERM -> "بعيد المدى"
    PurposeLevel.ANNUAL -> "سنوي"
    PurposeLevel.MONTHLY -> "شهري"
    PurposeLevel.WEEKLY -> "أسبوعي"
    PurposeLevel.DAILY -> "يومي"
    PurposeLevel.ACTIVITY -> "نشاط"
}

/** Generic, non-personal example text for an empty goal field of this level. */
fun PurposeLevel.placeholderAr(): String = when (this) {
    PurposeLevel.LIFE -> "مثال: أن أعيش لما يرضي الله وأترك أثرًا نافعًا"
    PurposeLevel.LONG_TERM -> "مثال: إتقان مهارة نافعة"
    PurposeLevel.ANNUAL -> "مثال: إنهاء دورة تعليمية هذا العام"
    PurposeLevel.MONTHLY -> "مثال: الالتزام بخطة مذاكرة هذا الشهر"
    PurposeLevel.WEEKLY -> "مثال: ثلاث جلسات تعلم هذا الأسبوع"
    PurposeLevel.DAILY -> "مثال: جلسة تعلم لمدة ٣٠ دقيقة"
    PurposeLevel.ACTIVITY -> "مثال: قراءة صفحتين الآن"
}

fun GoalPriority.labelAr(): String = when (this) {
    GoalPriority.LOW -> "منخفضة"
    GoalPriority.NORMAL -> "عادية"
    GoalPriority.HIGH -> "عالية"
}

/** Map repository errors to friendly Arabic. Cancellation is never swallowed. */
fun purposeErrorAr(e: Throwable): String {
    if (e is CancellationException) throw e
    return when (e) {
        is PurposeRepository.BlankTextException -> "الرجاء كتابة نص الهدف"
        is PurposeRepository.InvalidHierarchyException -> "لا يمكن ربط الأهداف بهذا الشكل (يجب أن يكون الهدف الأعلى في مستوى أكبر)"
        is PurposeRepository.NotFoundException -> "لم يعد هذا الهدف موجودًا"
        else -> "تعذّر تنفيذ العملية، حاول مرة أخرى"
    }
}

/** Small Ice-Blue pill naming the level. */
@Composable
fun LevelBadge(level: PurposeLevel, modifier: Modifier = Modifier) {
    Text(
        text = level.shortAr(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(WaTheme.colors.surfaceSecondary)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Shown only for high priority, to keep rows calm. */
@Composable
fun PriorityMark(priority: GoalPriority, modifier: Modifier = Modifier) {
    if (priority != GoalPriority.HIGH) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Flag, contentDescription = null, tint = WaTheme.colors.warning, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(2.dp))
        Text("أولوية عالية", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.warning)
    }
}
