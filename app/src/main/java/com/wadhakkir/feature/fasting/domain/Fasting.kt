package com.wadhakkir.feature.fasting.domain

import com.wadhakkir.feature.notice.domain.EatingDay
import com.wadhakkir.feature.ramadan.domain.RamadanSeason
import java.time.DayOfWeek
import java.time.LocalDate

/** How often an occasion comes; the user switches whole groups on or off. */
enum class OccasionGroup(val labelAr: String) { WEEKLY("الاثنين والخميس"), MONTHLY("الأيام البيض"), YEARLY("المواسم السنوية") }

/** A day on which voluntary fasting is recommended. [sourceId] names the narration in assets/fasting/sources.json. */
enum class FastingOccasion(val labelAr: String, val group: OccasionGroup, val sourceId: String) {
    MONDAY("الاثنين", OccasionGroup.WEEKLY, "deeds_shown"),
    THURSDAY("الخميس", OccasionGroup.WEEKLY, "deeds_shown"),
    WHITE_DAY("الأيام البيض", OccasionGroup.MONTHLY, "white_days"),
    SHAWWAL("ست من شوال", OccasionGroup.YEARLY, "shawwal"),
    DHUL_HIJJAH("العشر الأوائل من ذي الحجة", OccasionGroup.YEARLY, "dhul_hijjah"),
    ARAFAH("يوم عرفة", OccasionGroup.YEARLY, "arafah"),
    TASUA("تاسوعاء", OccasionGroup.YEARLY, "tasua"),
    ASHURA("عاشوراء", OccasionGroup.YEARLY, "ashura"),
}

/** Why no voluntary fast is suggested on a day. Each one has its source. */
enum class NoFastReason(val labelAr: String, val sourceId: String?) {
    RAMADAN("رمضان", null),
    EID("يوم عيد، والصيام فيه منهي عنه", "eid"),
    TASHREEQ("أيام التشريق أيام أكل وشرب", "tashreeq"),
    BEFORE_RAMADAN("قبل رمضان بيوم أو يومين", "before_ramadan"),
}

/** The Hijri date of a Gregorian day after the user's own adjustment. */
data class HijriDay(val year: Int, val month: Int, val day: Int)

data class FastingDay(
    val date: LocalDate,
    val occasions: List<FastingOccasion>,
    val noFast: NoFastReason?,
    /** Sha'ban: the Prophet ﷺ fasted most in it; mentioned beside the day's occasions, never on its own. */
    val inShaban: Boolean,
) {
    val suggested: Boolean get() = noFast == null && occasions.isNotEmpty()
}

/** How a day looks in the calendar. A day has one mark: what forbids it first, then the rarest reason to fast. */
enum class FastingMark(val labelAr: String) {
    FORBIDDEN("أيام لا تُصام"), RAMADAN("رمضان"), WHITE("الأيام البيض"), SEASON("المواسم السنوية"), WEEKLY("الاثنين والخميس"), SHAWWAL("ست من شوال"), NONE("");

    companion object {
        private val SEASONS = setOf(FastingOccasion.DHUL_HIJJAH, FastingOccasion.ARAFAH, FastingOccasion.TASUA, FastingOccasion.ASHURA)

        fun of(day: FastingDay): FastingMark = when {
            day.noFast == NoFastReason.RAMADAN -> RAMADAN
            day.noFast != null -> FORBIDDEN
            day.occasions.any { it in SEASONS } -> SEASON
            FastingOccasion.WHITE_DAY in day.occasions -> WHITE
            FastingOccasion.MONDAY in day.occasions || FastingOccasion.THURSDAY in day.occasions -> WEEKLY
            FastingOccasion.SHAWWAL in day.occasions -> SHAWWAL
            else -> NONE
        }
    }
}

/** Why a day is marked, in one line. */
fun FastingDay.whyAr(): String = when {
    noFast == NoFastReason.RAMADAN -> "من رمضان."
    noFast != null -> noFast.labelAr + "."
    occasions.isEmpty() -> "ليس من الأيام المستحبة المذكورة في هذه الصفحة."
    else -> occasions.joinToString("، و") {
        when (it) { FastingOccasion.MONDAY -> "يوم اثنين"; FastingOccasion.THURSDAY -> "يوم خميس"; FastingOccasion.WHITE_DAY -> "من الأيام البيض"; FastingOccasion.SHAWWAL -> "من شوال، لمن يصوم ستًّا منه"
            FastingOccasion.DHUL_HIJJAH -> "من العشر الأوائل من ذي الحجة"; FastingOccasion.ARAFAH -> "يوم عرفة"; FastingOccasion.TASUA -> "تاسوعاء"; FastingOccasion.ASHURA -> "عاشوراء" }
    } + "، يُستحب صيامه."
}

/**
 * Which days are recommended for voluntary fasting, and which must never be suggested.
 * Ramadan and the day before it follow the region's announced or expected dates; without them, the
 * Hijri month after the user's adjustment. Nothing here asks or assumes that the user fasts.
 */
object FastingCalendar {
    fun day(date: LocalDate, hijri: HijriDay, seasons: List<RamadanSeason>): FastingDay {
        val season = seasons.firstOrNull { it.hijriYear == hijri.year || !date.isBefore(it.start.minusDays(2)) && !date.isAfter(it.lastDay.plusDays(1)) }
        val inRamadan = season?.let { !date.isBefore(it.start) && !date.isAfter(it.lastDay) } ?: (hijri.month == 9)
        val fitr = season?.let { date == it.lastDay.plusDays(1) } == true || (hijri.month == 10 && hijri.day == 1)
        val beforeRamadan = season?.let { date == it.start.minusDays(1) || date == it.start.minusDays(2) }
            ?: (hijri.month == 8 && hijri.day >= 29)
        val noFast = when {
            inRamadan -> NoFastReason.RAMADAN
            fitr || (hijri.month == 12 && hijri.day == 10) -> NoFastReason.EID
            hijri.month == 12 && hijri.day in 11..13 -> NoFastReason.TASHREEQ
            beforeRamadan -> NoFastReason.BEFORE_RAMADAN
            else -> null
        }
        val occasions = buildList {
            when (date.dayOfWeek) {
                DayOfWeek.MONDAY -> add(FastingOccasion.MONDAY)
                DayOfWeek.THURSDAY -> add(FastingOccasion.THURSDAY)
                else -> Unit
            }
            if (hijri.day in 13..15) add(FastingOccasion.WHITE_DAY)
            if (hijri.month == 10 && !fitr) add(FastingOccasion.SHAWWAL)
            if (hijri.month == 12 && hijri.day in 1..8) add(FastingOccasion.DHUL_HIJJAH)
            if (hijri.month == 12 && hijri.day == 9) add(FastingOccasion.ARAFAH)
            if (hijri.month == 1 && hijri.day == 9) add(FastingOccasion.TASUA)
            if (hijri.month == 1 && hijri.day == 10) add(FastingOccasion.ASHURA)
        }
        return FastingDay(date, if (noFast == null) occasions else emptyList(), noFast, hijri.month == 8 && noFast == null)
    }

    /** The occasions of [day] that the user wants to hear about. */
    fun wanted(day: FastingDay, groups: Set<OccasionGroup>): List<FastingOccasion> =
        if (day.suggested) day.occasions.filter { it.group in groups } else emptyList()
}

/**
 * Whether the person eats on this day: a day of Ramadan and a day for which they pressed «ناوي أصوم» is a fasting day; on a
 * recommended day without an answer they may be fasting. «ليس الآن», the two feasts and أيام التشريق are ordinary days.
 */
fun FastingDay.eating(answers: FastingAnswers): EatingDay {
    val day = date.toEpochDay()
    return when {
        noFast == NoFastReason.RAMADAN -> EatingDay.FASTING
        noFast == NoFastReason.EID || noFast == NoFastReason.TASHREEQ || day in answers.declined -> EatingDay.ORDINARY
        day in answers.intended -> EatingDay.FASTING
        suggested -> EatingDay.MAYBE
        else -> EatingDay.ORDINARY
    }
}

/** Short Egyptian-Arabic messages. One message per day, whatever the number of occasions. */
object FastingMessages {
    fun eve(occasions: List<FastingOccasion>, shaban: Boolean): String {
        val main = occasions.maxByOrNull { it.ordinal }!!
        val lead = when (main) {
            FastingOccasion.MONDAY -> "بكرة الاثنين، تحب تصوم؟"
            FastingOccasion.THURSDAY -> "بكرة الخميس، تحب تصوم؟"
            FastingOccasion.WHITE_DAY -> "بكرة من الأيام البيض، فرصة لصيام ثلاثة أيام من الشهر."
            FastingOccasion.SHAWWAL -> "لسه فيه وقت تصوم الست من شوال. تحب تصوم بكرة؟"
            FastingOccasion.DHUL_HIJJAH -> "إحنا في العشر الأوائل من ذي الحجة، والعمل الصالح فيها له فضل كبير. تحب تصوم بكرة؟"
            FastingOccasion.ARAFAH -> "بكرة يوم عرفة. تحب تصومه؟"
            FastingOccasion.TASUA -> "بكرة تاسوعاء، وبعده عاشوراء. تحب تصوم اليومين؟"
            FastingOccasion.ASHURA -> "بكرة يوم عاشوراء. تحب تصومه؟"
        }
        val also = occasions.filter { it != main }.joinToString("، ") { it.labelAr }
        return buildString {
            append(lead)
            if (also.isNotEmpty()) append(" (ويوافق ").append(also).append(")")
            if (shaban) append(" وفي شعبان كان النبي ﷺ يكثر من الصيام.")
        }
    }

    /** Gentle lines for the fasting day; practical, not rulings. */
    val tips: List<String> = listOf(
        "الصيام مش بس إنك تمنع نفسك عن الأكل والشرب، جرّب النهارده تحفظ لسانك كمان.",
        "لو حد استفزّك النهارده، قول: إني صائم، وعدّيها.",
        "قلّل التصفّح النهارده، واقرأ مكانه صفحة من القرآن.",
        "اعمل خير صغير النهارده: صدقة، أو مساعدة لحد محتاج.",
        "خلّي صيامك يهدّي غضبك، وابعد عن الجدال.",
        "غضّ بصرك واحفظ وقتك، الصيام تدريب للنفس كلها.",
    )

    fun tip(epochDay: Long): String = tips[Math.floorMod(epochDay, tips.size.toLong()).toInt()]

    /** Motivational intentions: reasons to fast, not a prescribed verbal formula. */
    val intentions: List<String> = listOf(
        "أصوم ابتغاء رضا الله وحده.",
        "أصوم اتّباعًا لسنة النبي ﷺ.",
        "أصوم لأدرّب نفسي وأقوّي إرادتي.",
        "أصوم لأتعلّم الصبر.",
        "أصوم استعدادًا لرمضان.",
        "أصوم لأتحكّم في شهواتي بدل ما تتحكّم فيّ.",
        "أصوم لأحفظ لساني عن الغيبة والكذب.",
        "أصوم لأتعلّم الإخلاص في عمل لا يراه أحد.",
        "أصوم لأعيش اليوم وأنا أكثر استحضارًا لله.",
    )

    /** A narration about the occasion at hand, else about fasting itself. Only short ones fit a notification. */
    fun virtue(sources: List<com.wadhakkir.feature.fasting.data.FastingSource>, occasions: List<FastingOccasion>, turn: Long): com.wadhakkir.feature.fasting.data.FastingSource? {
        val short = sources.filter { it.quoteAr.length <= MAX_QUOTE }
        val about = short.filter { s -> occasions.any { it.sourceId == s.id } }.ifEmpty { short.filter { it.topic == "VIRTUE" } }
        return about.sortedBy { it.id }.let { if (it.isEmpty()) null else it[Math.floorMod(turn, it.size.toLong()).toInt()] }
    }

    /** With vowel marks. */
    private const val MAX_QUOTE = 190

    fun intention(epochDay: Long): String = intentions[Math.floorMod(epochDay, intentions.size.toLong()).toInt()]
}
