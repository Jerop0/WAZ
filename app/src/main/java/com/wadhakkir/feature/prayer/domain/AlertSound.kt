package com.wadhakkir.feature.prayer.domain

/** The groups of sounds in the settings, in their order. The first one is the default everywhere. */
enum class SoundGroup(val labelAr: String, val aboutAr: String) {
    NONE("بدون صوت", "إشعار هادئ على الشاشة فقط"),
    VIBRATE("اهتزاز فقط", "نبضتان قصيرتان"),
    CALM("نغمة هادئة", "هدوء، أو قطرة، أو نسيم، أو نور"),
    TAKBIR("الله أكبر الله أكبر", "أول الأذان فقط، نحو ١٠ ثوانٍ"),
    ADHAN("الأذان كاملًا", "مع زر لإيقافه"),
    DEVICE("صوت من هاتفي", "اختر نغمة أو ملفًا من جهازك"),
}

/** Every sound a prayer alert can have. [raw] is the name of the bundled sound a notification channel plays. */
enum class AlertSound(val group: SoundGroup, val labelAr: String, val raw: String? = null) {
    NONE(SoundGroup.NONE, "بدون صوت"),
    VIBRATE(SoundGroup.VIBRATE, "اهتزاز فقط"),
    HUDOO(SoundGroup.CALM, "هدوء", "wa_hudoo"),
    QATRA(SoundGroup.CALM, "قطرة", "wa_qatra"),
    NASEEM(SoundGroup.CALM, "نسيم", "wa_naseem"),
    NOOR(SoundGroup.CALM, "نور", "wa_noor"),
    TAKBIR(SoundGroup.TAKBIR, "الله أكبر الله أكبر", "wa_takbir"),
    ADHAN(SoundGroup.ADHAN, "الأذان كاملًا"),
    DEVICE(SoundGroup.DEVICE, "صوت من هاتفي");

    companion object {
        val CALM: List<AlertSound> = entries.filter { it.group == SoundGroup.CALM }
    }
}

/**
 * One choice. A sound from the phone carries the name of the app's private copy ([file], in files/sounds) and the name
 * the user knows it by. [stored] is how the choice is saved.
 */
data class SoundChoice(val sound: AlertSound = AlertSound.NONE, val file: String? = null, val title: String? = null) {
    val labelAr: String get() = if (sound == AlertSound.DEVICE && !title.isNullOrBlank()) title else sound.labelAr
    val stored: String get() = if (sound == AlertSound.DEVICE && file != null) "DEVICE|$file|${title.orEmpty()}" else sound.name

    companion object {
        val SILENT = SoundChoice()
        private val SAFE_FILE = Regex("[a-z0-9]{8,64}\\.[a-z0-9]{1,5}")

        /** Anything unknown is «بدون صوت»: a saved choice that cannot be read must never make a noise. */
        fun parse(stored: String?): SoundChoice {
            val parts = stored?.split('|', limit = 3) ?: return SILENT
            val sound = AlertSound.entries.firstOrNull { it.name == parts[0] } ?: return SILENT
            if (sound != AlertSound.DEVICE) return SoundChoice(sound)
            // «صوت من هاتفي» before a sound was picked: it stays chosen, and silent.
            if (parts.size == 1) return SoundChoice(sound)
            val file = parts[1].takeIf { SAFE_FILE.matches(it) } ?: return SILENT
            return SoundChoice(sound, file, parts.getOrNull(2)?.takeIf { it.isNotBlank() })
        }
    }
}

/** The two alerts of a prayer that can sound. */
enum class SoundMoment(val key: String, val titleAr: String) {
    AT("at", "الصوت عند دخول الوقت"),
    BEFORE("before", "الصوت قبل الصلاة"),
}

/** «كم تنبيهًا تريد؟» */
enum class AlertMode(val labelAr: String, val aboutAr: String) {
    CALM("هادئ", "تنبيه واحد عند دخول وقت كل صلاة."),
    USUAL("معتاد", "تنبيه قبل الصلاة، وتنبيه عند دخول وقتها."),
    CUSTOM("مخصص", "اختر ما تريد لكل صلاة وحدها.");

    companion object {
        /** [custom] is set when the user opened «مخصص» and has not changed anything there yet. */
        fun of(at: Set<PrayerName>, before: Set<PrayerName>, custom: Boolean): AlertMode {
            val all = PrayerName.entries.toSet()
            return when {
                custom -> CUSTOM
                at == all && before == all -> USUAL
                at == all && before.isEmpty() -> CALM
                else -> CUSTOM
            }
        }
    }
}
