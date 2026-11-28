package com.wadhakkir.feature.tasks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.purpose.ui.PriorityMark
import com.wadhakkir.feature.tasks.data.Recurrence
import com.wadhakkir.feature.tasks.data.TaskCategory
import com.wadhakkir.feature.tasks.data.TaskEntity
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.TaskProblem
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import kotlin.coroutines.cancellation.CancellationException

fun TaskCategory.labelAr(): String = when (this) {
    TaskCategory.WORSHIP -> "عبادة"
    TaskCategory.LEARNING -> "تعلّم"
    TaskCategory.WORK -> "عمل"
    TaskCategory.FAMILY -> "أسرة"
    TaskCategory.HEALTH -> "صحة"
    TaskCategory.PERSONAL -> "شخصي"
    TaskCategory.OTHER -> "أخرى"
}

fun Recurrence.labelAr(): String = when (this) {
    Recurrence.NONE -> "لا يتكرر"
    Recurrence.DAILY -> "يوميًا"
    Recurrence.WEEKLY -> "أيام محددة"
}

fun TaskProblem.messageAr(): String = when (this) {
    TaskProblem.BLANK_TITLE -> "اكتب عنوان المهمة"
    TaskProblem.TIME_OUT_OF_RANGE -> "الوقت غير صالح"
    TaskProblem.END_WITHOUT_START -> "حدّد وقت البداية قبل وقت النهاية"
    TaskProblem.END_NOT_AFTER_START -> "وقت النهاية يجب أن يكون بعد وقت البداية"
    TaskProblem.TIME_WITHOUT_DATE -> "اختر تاريخًا قبل تحديد الوقت"
    TaskProblem.RECURRING_WITHOUT_DATE -> "اختر تاريخ البداية للتكرار"
    TaskProblem.WEEKLY_WITHOUT_DAYS -> "اختر يومًا واحدًا على الأقل للتكرار"
}

fun taskErrorAr(e: Throwable): String {
    if (e is CancellationException) throw e
    return when (e) {
        is TaskRepository.TaskValidationException -> e.problems.joinToString("\n") { it.messageAr() }
        is TaskRepository.TaskNotFoundException -> "لم تعد هذه المهمة موجودة"
        else -> "تعذّر الحفظ، حاول مرة أخرى"
    }
}

/** "8:00 ص – 8:30 م" / "8:00 ص" / "طوال اليوم" / "بدون وقت". */
fun timeRangeAr(t: TaskEntity, use24h: Boolean): String = when {
    t.allDay -> "طوال اليوم"
    t.startMinute == null -> "بدون وقت"
    t.endMinute == null -> TaskSchedule.formatTime(t.startMinute, use24h)
    else -> "${TaskSchedule.formatTime(t.startMinute, use24h)} – ${TaskSchedule.formatTime(t.endMinute, use24h)}"
}

/**
 * One task line: done toggle (48dp), time, title, category, linked goal, recurrence and
 * a conflict marker when it overlaps another timed task.
 */
@Composable
fun TaskRow(
    task: TaskEntity,
    done: Boolean,
    use24h: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    servesText: String? = null,
    conflict: Boolean = false,
    showTime: Boolean = true,
    extraMeta: String? = null,
) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggle) {
            if (done) Icon(Icons.Outlined.CheckCircle, contentDescription = "تم — اضغط لإعادة الفتح", tint = WaTheme.colors.accent)
            else Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = "اضغط عند الإنجاز", tint = WaTheme.colors.textSecondary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (done) WaTheme.colors.textSecondary else WaTheme.colors.textPrimary,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (showTime) Text(timeRangeAr(task, use24h), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(task.category.labelAr(), style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary)
                if (task.recurrence != Recurrence.NONE) {
                    Icon(Icons.Outlined.Repeat, contentDescription = "متكرر", tint = WaTheme.colors.textSecondary, modifier = Modifier.size(14.dp))
                }
                PriorityMark(task.priority)
            }
            val meta = listOfNotNull(servesText?.let { "يخدم: $it" }, extraMeta).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (conflict) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = WaTheme.colors.warning, modifier = Modifier.size(14.dp))
                    androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
                    Text("يتداخل مع نشاط آخر", style = MaterialTheme.typography.labelSmall, color = WaTheme.colors.warning)
                }
            }
        }
    }
}
