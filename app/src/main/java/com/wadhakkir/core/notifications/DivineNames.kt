package com.wadhakkir.core.notifications

/**
 * The name of Allah shown under a post: one chosen by the editor, else one that fits the text, else a
 * name from the worship library in turn. The eight short entries below are used until it is loaded.
 */
object DivineNames {
    data class Entry(val name: String, val meaning: String, val reference: String)

    private val provider = Entry("الرزّاق", "يرزق عباده، فخذ بالأسباب وتوكّل عليه.", "الذاريات ٥٨")
    private val hearing = Entry("السميع", "يسمع دعاءك وإن خفي صوتك.", "البقرة ١٢٧")
    private val knowing = Entry("العليم", "يعلم ما في قلبك، فجدّد نيّتك.", "البقرة ١٢٧")
    private val seeing = Entry("البصير", "يرى عملك وإن لم يره أحد.", "النساء ٥٨")
    private val near = Entry("القريب", "قريب من عباده، يجيب دعوة الداعي.", "البقرة ١٨٦")
    private val forgiving = Entry("الغفور", "يغفر الذنوب، فلا تقنط من رحمته.", "الزمر ٥٣")
    private val gentle = Entry("اللطيف", "يلطف بعباده ويرزق من يشاء.", "الشورى ١٩")
    private val merciful = Entry("الرحيم", "يرحم عباده، فارجُ رحمته.", "الزمر ٥٣")
    private val rotation = listOf(hearing, knowing, seeing, near, forgiving, gentle, merciful, provider)

    private val marks = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val words = Regex("[ء-ي]+")

    fun line(context: String, slot: Long, postId: String? = null): String {
        com.wadhakkir.feature.worship.data.WorshipCatalog.state.value?.name(postId, slot)?.let {
            return "من أسماء الله الحسنى · ${it.label}\n${it.detail} (${it.reference})"
        }
        val names = com.wadhakkir.feature.worship.data.WorshipLibraryStore.library.value
            ?.byCategory("allah_names").orEmpty().filter { it.nameLine.isNotBlank() }
        val normalized = context.take(600).replace(marks, "").replace('أ', 'ا').replace('إ', 'ا')
        val tokens = words.findAll(normalized).map { it.value }.toSet()
        val entry = when {
            tokens.any { it.contains("رزق") || it.contains("الرزاق") || it.contains("كسب") || it.contains("طعام") } -> provider
            tokens.any { it.contains("توب") || it.contains("استغف") || it.contains("ذنوب") } -> forgiving
            tokens.any { it.contains("دعاء") || it.contains("الدعاء") } -> near
            tokens.any { it == "الوضوء" || it == "النية" || it == "نيتك" } -> knowing
            tokens.any { it == "العمل" || it == "عملك" } -> seeing
            names.isNotEmpty() -> {
                val name = names[Math.floorMod(slot, names.size.toLong()).toInt()]
                return listOf("من أسماء الله الحسنى", name.nameLine, name.verse).filter { it.isNotBlank() }.joinToString("\n")
            }
            else -> rotation[Math.floorMod(slot, rotation.size.toLong()).toInt()]
        }
        return "من أسماء الله الحسنى · ${entry.name}\n${entry.meaning} (${entry.reference})"
    }

    fun append(body: String, context: String, slot: Long, postId: String? = null): String =
        listOf(body, line(context, slot, postId)).filter { it.isNotBlank() }.joinToString("\n\n")
}
