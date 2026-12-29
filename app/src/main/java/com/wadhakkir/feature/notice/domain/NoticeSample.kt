package com.wadhakkir.feature.notice.domain

import com.wadhakkir.feature.worship.domain.Moment
import com.wadhakkir.feature.worship.domain.WorshipLibrary

/** A real notification of Asr, made in the same way as those that come, for the pictures of «شكل الإشعار» and the guide. */
object NoticeSample {
    const val TITLE = "حان وقت صلاة العصر"
    private const val NAME = "name_khabir"

    /** Null when the library has no line for it. */
    fun of(library: WorshipLibrary): Notice? =
        NoticeBuilder.compose(library, NoticeSlot(Moment.AT, "asr"), 0, NoticeHistory.EMPTY, preferName = NAME)?.notice
}
