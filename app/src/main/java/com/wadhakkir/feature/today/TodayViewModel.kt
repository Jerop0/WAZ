package com.wadhakkir.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.data.DhikrEntity
import com.wadhakkir.feature.adhkar.data.DhikrRepository
import com.wadhakkir.feature.content.data.AkhirahReflection
import com.wadhakkir.feature.content.data.Ayah
import com.wadhakkir.feature.content.data.ContentRepository
import com.wadhakkir.feature.content.domain.DailyContent
import com.wadhakkir.feature.prayer.data.PrayerRepository
import com.wadhakkir.feature.protectedday.data.ProtectedDayRepository
import com.wadhakkir.feature.protectedday.domain.ProtectedDay
import com.wadhakkir.feature.protectedday.domain.ProtectedDayPlan
import com.wadhakkir.feature.protectedday.domain.ProtectedStatus
import com.wadhakkir.feature.purpose.data.PurposeEntity
import com.wadhakkir.feature.purpose.data.PurposeLevel
import com.wadhakkir.feature.purpose.data.PurposeRepository
import com.wadhakkir.feature.purpose.domain.PurposeLogic
import com.wadhakkir.feature.purpose.domain.PurposeTree
import com.wadhakkir.feature.purpose.ui.purposeErrorAr
import com.wadhakkir.feature.quran.data.DailyQuranEntity
import com.wadhakkir.feature.quran.data.DailyQuranRepository
import com.wadhakkir.feature.tasks.data.TaskRepository
import com.wadhakkir.feature.tasks.domain.TaskOccurrence
import com.wadhakkir.feature.tasks.domain.TaskProgress
import com.wadhakkir.feature.tasks.domain.TaskSchedule
import com.wadhakkir.feature.tasks.ui.taskErrorAr
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId

/** An open, concrete goal step with the bigger goal it serves (the "why"). */
data class NextStep(val goal: PurposeEntity, val servesText: String?)

data class TodayState(
    val loading: Boolean = true,
    val nowMs: Long = System.currentTimeMillis(),
    val today: Long = WaDates.todayEpochDay(),
    val nowMinute: Int = LocalTime.now(ZoneId.systemDefault()).hour * 60 + LocalTime.now(ZoneId.systemDefault()).minute,
    val life: PurposeEntity? = null,
    val mainGoal: PurposeEntity? = null,
    /** Ancestors of today's main goal, closest first. */
    val mainGoalWhy: List<PurposeEntity> = emptyList(),
    /** Today's scheduled tasks (timed first, then untimed). */
    val schedule: List<TaskOccurrence> = emptyList(),
    val conflicts: Set<Long> = emptySet(),
    val nextSteps: List<NextStep> = emptyList(),
    /** Today's tasks + today's goal steps: done / total. */
    val todayDone: Int = 0,
    val todayTotal: Int = 0,
    val needsNextStepCount: Int = 0,
    val hasAnyGoal: Boolean = false,
    val goalText: Map<Long, String> = emptyMap(),
    val use24h: Boolean = false,
    /** Hijri date adjustment (−1/0/+1) for the Today Hijri line. */
    val hijriAdjustment: Int = 0,
    /** Mandatory daily content — always present on Today. */
    val ayah: Ayah? = null,
    val ayahSaved: Boolean = false,
    val reflection: AkhirahReflection? = null,
    /** Protected Day snapshot and status. */
    val protectedDayPlan: ProtectedDayPlan? = null,
    val protectedDayStatus: ProtectedStatus = ProtectedDay.status(ProtectedDayPlan(epochDay = 0L), 0),
    /** Prayer progress: done / 5. */
    val prayerDone: Int = 0,
    /** Daily Quran progress. */
    val dailyQuran: DailyQuranEntity? = null,
    /** Active adhkar with current progress. */
    val adhkar: List<DhikrEntity> = emptyList(),
)

class TodayViewModel(
    private val repo: PurposeRepository,
    private val tasks: TaskRepository,
    private val content: ContentRepository,
    private val protectedDayRepository: ProtectedDayRepository,
    private val prayerRepository: PrayerRepository,
    private val dailyQuranRepository: DailyQuranRepository,
    private val dhikrRepository: DhikrRepository,
    settings: Flow<AppSettings>,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private val today = WaDates.todayEpochDay()
    private val nowMinute: Int
        get() = LocalTime.now(ZoneId.systemDefault()).hour * 60 + LocalTime.now(ZoneId.systemDefault()).minute

    val state: StateFlow<TodayState> = combine(
        repo.observeAll(),
        tasks.observeActive(),
        tasks.observeCompletedDays(),
        tasks.observeSkippedDays(),
        settings,
        protectedDayRepository.observeSnapshot(today),
        prayerRepository.observeToday(today),
        dailyQuranRepository.observeToday(today),
        dhikrRepository.observeActive(today),
    ) { values ->
        val active = values[0] as List<PurposeEntity>
        val allTasks = values[1] as List<com.wadhakkir.feature.tasks.data.TaskEntity>
        val done = values[2] as Map<Long, Set<Long>>
        val skips = values[3] as Map<Long, Set<Long>>
        val s = values[4] as AppSettings
        val protectedPlan = values[5] as ProtectedDayPlan?
        val prayerRow = values[6] as com.wadhakkir.feature.prayer.data.PrayerTimeEntity?
        val quran = values[7] as DailyQuranEntity?
        val adhkar = values[8] as List<DhikrEntity>

        val now = System.currentTimeMillis()
        val byId = active.associateBy { it.id }
        val life = active.filter { it.level == PurposeLevel.LIFE }.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))
        val main = active.filter { it.isPrimaryDaily }.minWithOrNull(compareBy({ it.createdAtMs }, { it.id }))
        val actionable = active.filter { it.level == PurposeLevel.DAILY || it.level == PurposeLevel.ACTIVITY }
        val todaySteps = actionable.filter { g ->
            g.isPrimaryDaily ||
                (g.targetDateMs != null && WaDates.isSameDay(g.targetDateMs, now)) ||
                (g.completedAtMs != null && WaDates.isSameDay(g.completedAtMs, now))
        }
        val schedule = TaskSchedule.dayAgenda(allTasks, today, done, skips)
        val forest = PurposeTree.buildForest(active, TaskProgress.linkedWork(allTasks))
        val plan = protectedPlan ?: ProtectedDayPlan(epochDay = today)
        TodayState(
            loading = false,
            nowMs = now,
            today = today,
            nowMinute = nowMinute,
            life = life,
            mainGoal = main,
            mainGoalWhy = main?.let { PurposeLogic.chainToRoot(it.id, byId).drop(1) } ?: emptyList(),
            schedule = schedule,
            conflicts = TaskSchedule.conflicts(schedule),
            nextSteps = PurposeTree.suggestNextActions(active.filter { it.id != main?.id }, limit = 4)
                .map { g -> NextStep(g, g.parentId?.let { byId[it]?.text }) },
            todayDone = todaySteps.count { it.isCompleted } + schedule.count { it.done },
            todayTotal = todaySteps.size + schedule.size,
            needsNextStepCount = PurposeTree.flatten(forest).count { it.needsNextStep && it.goal.level != PurposeLevel.LIFE },
            hasAnyGoal = active.isNotEmpty(),
            goalText = byId.mapValues { it.value.text },
            use24h = s.use24hTime,
            hijriAdjustment = s.hijriAdjustment,
            ayah = DailyContent.ayahFor(today),
            reflection = DailyContent.reflectionFor(today),
            protectedDayPlan = plan,
            protectedDayStatus = ProtectedDay.status(plan, nowMinute),
            prayerDone = prayerRow?.doneCount ?: 0,
            dailyQuran = quran,
            adhkar = adhkar,
        )
    }.combine(content.observeSavedRefs()) { base, refs ->
        base.copy(ayahSaved = base.ayah?.ref in refs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    fun setCompleted(id: Long, done: Boolean) {
        viewModelScope.launch {
            try {
                repo.setCompleted(id, done)
                if (done) _message.value = "أحسنت، تم تسجيل الإنجاز"
            } catch (e: Exception) { _message.value = purposeErrorAr(e) }
        }
    }

    fun toggleTask(occ: TaskOccurrence) {
        viewModelScope.launch {
            try {
                tasks.setDone(occ.task.id, occ.epochDay, !occ.done)
                if (!occ.done) _message.value = "أحسنت، تم تسجيل الإنجاز"
            } catch (e: Exception) { _message.value = taskErrorAr(e) }
        }
    }

    fun toggleSaveAyah() {
        val ayah = state.value.ayah ?: return
        viewModelScope.launch {
            try {
                val saved = content.toggleSaved(ayah)
                _message.value = if (saved) "حُفظت الآية" else "أُزيلت من المحفوظات"
            } catch (e: Exception) { _message.value = "تعذّر الحفظ" }
        }
    }

    fun incrementAdhkar(id: Long) {
        viewModelScope.launch {
            runCatching { dhikrRepository.increment(id, 1, today) }
        }
    }
}
