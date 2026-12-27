package com.wadhakkir.feature.notice.domain

import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.worship.domain.WorshipItem
import com.wadhakkir.feature.worship.domain.WorshipLibrary
import com.wadhakkir.feature.worship.domain.strings
import org.json.JSONArray
import org.json.JSONObject

/** A full post as the reading window shows it. */
data class PagePost(val id: String, val title: String, val text: String, val sources: List<String>)

/** One section of the notification in full, with the post behind it. [lineNo] is 0 for a text without a number. */
data class PageSection(val label: String, val text: String, val lineNo: Int, val post: PagePost?)

/** A button that opens the app at [route]. */
data class PageButton(val label: String, val route: String)

/**
 * Everything the reading window needs, fixed at the moment the notification was sent: the window reads this one
 * small file, so it opens at once, needs no internet, and always shows the texts that were in the notification.
 */
data class NoticePage(
    val title: String,
    val time: String,
    val sections: List<PageSection>,
    val related: List<PagePost>,
    val buttons: List<PageButton>,
    /** Where «فتح التطبيق» goes. */
    val route: String,
) {
    fun toJson(): String = JSONObject()
        .put("title", title).put("time", time).put("route", route)
        .put("sections", JSONArray(sections.map { s ->
            JSONObject().put("label", s.label).put("text", s.text).put("no", s.lineNo).apply { s.post?.let { put("post", json(it)) } }
        }))
        .put("related", JSONArray(related.map(::json)))
        .put("buttons", JSONArray(buttons.map { JSONObject().put("label", it.label).put("route", it.route) }))
        .toString()

    private fun json(p: PagePost) =
        JSONObject().put("id", p.id).put("title", p.title).put("text", p.text).put("sources", JSONArray(p.sources))

    companion object {
        const val MAX_RELATED = 6

        fun parse(raw: String): NoticePage {
            val o = JSONObject(raw)
            fun rows(key: String) = o.getJSONArray(key).let { a -> List(a.length()) { a.getJSONObject(it) } }
            fun post(p: JSONObject) = PagePost(p.getString("id"), p.getString("title"), p.getString("text"), p.optJSONArray("sources").strings())
            return NoticePage(
                title = o.getString("title"), time = o.getString("time"), route = o.getString("route"),
                sections = rows("sections").map { s ->
                    PageSection(s.getString("label"), s.getString("text"), s.getInt("no"), s.optJSONObject("post")?.let(::post))
                },
                related = rows("related").map(::post),
                buttons = rows("buttons").map { PageButton(it.getString("label"), it.getString("route")) },
            )
        }

        /**
         * The page of [notice]. [fixedPosts] are the posts behind the sections that are not library lines, by section
         * kind; [linked] are the dashboard's posts by server id, for the lines whose editor ticked them.
         */
        fun of(
            library: WorshipLibrary,
            notice: Notice,
            title: String,
            time: String,
            buttons: List<PageButton>,
            route: String? = null,
            fixedPosts: Map<com.wadhakkir.feature.worship.domain.SectionKind, PagePost> = emptyMap(),
            linked: Map<String, PagePost> = emptyMap(),
        ): NoticePage {
            val items = notice.sections.mapNotNull { it.itemId }.distinct().mapNotNull(library.items::get)
            return NoticePage(
                title = title,
                time = time,
                sections = notice.sections.map { s ->
                    PageSection(s.label, s.text, s.lineNo, s.itemId?.let(library.items::get)?.let(::post) ?: fixedPosts[s.kind])
                },
                related = related(library, items, linked),
                buttons = buttons,
                route = route ?: if (items.isEmpty()) "today" else "worship/bundle/" + items.joinToString(",") { it.id },
            )
        }

        /**
         * Posts linked to the intention, the name or the dhikr of this notification, and nothing else: first the
         * ones the editor ticked, then the ones the library links to these items.
         */
        fun related(library: WorshipLibrary, shown: List<WorshipItem>, linked: Map<String, PagePost>): List<PagePost> {
            val ids = shown.map { it.id }.toSet()
            val main = shown.filter { it.line?.type in LINKING }
            val ticked = main.flatMap { it.line?.posts.orEmpty() }.distinct().mapNotNull(linked::get)
            val own = main.flatMap { it.related }.distinct().filter { it !in ids }.mapNotNull(library.items::get)
                .filter { it.line == null || it.line.on }.map(::post)
            return (ticked + own).distinctBy { it.id }.take(MAX_RELATED)
        }

        private val LINKING = setOf(
            com.wadhakkir.feature.worship.domain.LineType.INTENTION,
            com.wadhakkir.feature.worship.domain.LineType.NAME,
            com.wadhakkir.feature.worship.domain.LineType.DHIKR,
        )

        /** The ayah of a name, when its post does not quote it. A name whose ayah waits for a review is switched off, and has none. */
        fun ayahBeside(item: WorshipItem): String? = item.line?.takeIf { item.isName && it.on }?.ayah
            ?.takeIf { it.isNotBlank() && it.substringAfter('﴿').substringBefore('﴾') !in item.fullPost }

        fun post(item: WorshipItem): PagePost = PagePost(
            id = item.id,
            title = item.title,
            text = listOfNotNull(
                item.arabicText.takeIf { it.isNotBlank() && it !in item.fullPost },
                item.count.takeIf { it > 1 }?.let { "العدد: " + WaDates.formatNumber(it.toLong()) + if (item.countNote.isBlank()) "" else " (${item.countNote})" },
                item.fullPost,
                ayahBeside(item),
                item.action.takeIf { it.isNotBlank() && it !in item.fullPost }?.let { "تطبيق عملي: $it" },
            ).joinToString("\n\n"),
            sources = item.sources.map { s -> s.citation + (s.grade?.let { " — $it" } ?: "") }.filter { it.isNotBlank() }.distinct(),
        )
    }
}
