package com.wadhakkir.feature.prayer.domain

/** The groups of sounds in the settings, in their order. The first one is the default everywhere. */
enum class SoundGroup(val labelAr: String, val aboutAr: String) {
    NONE("بدون صوت", "إشعار هادئ على الشاشة فقط"),
    VIBRATE("اهتزاز فقط", "نبضتان قصيرتان"),
    CALM("نغمة هادئة", "هدوء، أو قطرة، أو نسيم، أو نور، أو نقرة"),
    TAKBIR("الله أكبر، الله أكبر", "مرتان، من أول الأذان"),
    TAKBIR_FOUR("الله أكبر أربع مرات", "التكبيرات الأربع التي يبدأ بها الأذان"),
    SHORT("أذان مختصر", "التكبير والشهادتان، مع زر لإيقافه"),
    ADHAN("الأذان كاملًا", "مع زر لإيقافه"),
    DEVICE("صوت من هاتفي", "اختر نغمة أو ملفًا من جهازك"),
}

/**
 * A muezzin whose recording is in the app. [takbir] is the bundled sound of his first two takbirs. The longer choices are the beginning of
 * his whole recording, until a pause after the last word: [fourMs] and [shortMs] lie inside a silence of one second or more.
 */
enum class MuezzinVoice(val key: String, val labelAr: String, val recordingId: String, val takbir: String, val fourMs: Int, val shortMs: Int) {
    MALMO("malmo", "المركز الإسلامي في مالمو", "general_malmo_2012", "wa_takbir_malmo", 23_000, 102_000),
    ADAM("adam", "تسجيل ثانٍ، Adam-synagda", "general_adam_cc0", "wa_takbir_adam", 30_400, 81_200);

    companion object {
        fun of(key: String?): MuezzinVoice? = entries.firstOrNull { it.key == key }
        fun ofRecording(id: String?): MuezzinVoice? = entries.firstOrNull { it.recordingId == id }
    }
}

/**
 * Every sound an alert can have. [raw] is the name of the bundled sound a notification channel plays. [voiced]: a muezzin
 * is heard, and there are several. [played]: longer than a notification sounds, so the app plays it itself, with a button to stop it.
 */
enum class AlertSound(val group: SoundGroup, val labelAr: String, val raw: String? = null, val voiced: Boolean = false, val played: Boolean = false) {
    NONE(SoundGroup.NONE, "بدون صوت"),
    VIBRATE(SoundGroup.VIBRATE, "اهتزاز فقط"),
    HUDOO(SoundGroup.CALM, "هدوء", "wa_hudoo"),
    QATRA(SoundGroup.CALM, "قطرة", "wa_qatra"),
    NASEEM(SoundGroup.CALM, "نسيم", "wa_naseem"),
    NOOR(SoundGroup.CALM, "نور", "wa_noor"),
    NAQRA(SoundGroup.CALM, "نقرة", "wa_naqra"),
    TAKBIR(SoundGroup.TAKBIR, "الله أكبر، الله أكبر", voiced = true),
    TAKBIR_FOUR(SoundGroup.TAKBIR_FOUR, "الله أكبر أربع مرات", voiced = true, played = true),
    SHORT(SoundGroup.SHORT, "أذان مختصر", voiced = true, played = true),
    ADHAN(SoundGroup.ADHAN, "الأذان كاملًا", voiced = true, played = true),
    DEVICE(SoundGroup.DEVICE, "صوت من هاتفي");

    companion object {
        val CALM: List<AlertSound> = entries.filter { it.group == SoundGroup.CALM }
        /** What sunrise and the night may sound like: never a call to prayer. */
        val QUIET: List<AlertSound> = listOf(NONE, VIBRATE) + CALM
    }
}

/**
 * One choice. A sound from the phone carries the name of the app's private copy ([file], in files/sounds) and the name
 * the user knows it by. [stored] is how the choice is saved.
 */
data class SoundChoice(val sound: AlertSound = AlertSound.NONE, val file: String? = null, val title: String? = null, val voice: MuezzinVoice? = null) {
    /** Who is heard: the chosen muezzin, or the first. */
    val speaker: MuezzinVoice get() = voice ?: MuezzinVoice.MALMO

    /** The bundled sound that a channel plays for this choice. */
    val raw: String? get() = if (sound == AlertSound.TAKBIR) speaker.takbir else sound.raw

    /** Where the recording stops for this choice; null: it plays to its end. */
    val untilMs: Int? get() = when (sound) {
        AlertSound.TAKBIR_FOUR -> speaker.fourMs
        AlertSound.SHORT -> speaker.shortMs
        else -> null
    }
    val labelAr: String get() = if (sound == AlertSound.DEVICE && !title.isNullOrBlank()) title else sound.labelAr
    val stored: String get() = if (sound == AlertSound.DEVICE && file != null) "DEVICE|$file|${title.orEmpty()}" else sound.name + voice?.let { "|${it.key}" }.orEmpty()

    companion object {
        val SILENT = SoundChoice()
        private val SAFE_FILE = Regex("[a-z0-9]{8,64}\\.[a-z0-9]{1,5}")

        /** Anything unknown is «بدون صوت»: a saved choice that cannot be read must never make a noise. */
        fun parse(stored: String?): SoundChoice {
            val parts = stored?.split('|', limit = 3) ?: return SILENT
            val sound = AlertSound.entries.firstOrNull { it.name == parts[0] } ?: return SILENT
            if (sound != AlertSound.DEVICE) return SoundChoice(sound, voice = MuezzinVoice.of(parts.getOrNull(1)).takeIf { sound.voiced })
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
