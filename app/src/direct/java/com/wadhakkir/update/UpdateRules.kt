package com.wadhakkir.update

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.json.JSONObject

/** What the server says about the newest version. Texts are for the user; nothing in it is trusted before the file is checked. */
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val minSdk: Int,
    val size: Long,
    val sha256: String,
    val url: String,
    val notesAr: List<String>,
) {
    companion object {
        /** Null when there is no version to offer, or when a part of the answer is missing or impossible. */
        fun parse(json: String): UpdateInfo? = runCatching {
            val o = JSONObject(json)
            val notes = o.optJSONArray("notesAr")
            UpdateInfo(
                o.getLong("versionCode"), o.getString("versionName"), o.getInt("minSdk"), o.getLong("size"), o.getString("sha256").lowercase(), o.getString("url"),
                (0 until (notes?.length() ?: 0)).map { notes!!.getString(it).trim() }.filter { it.isNotEmpty() }.take(3),
            ).takeIf { it.versionCode > 0 && it.size in 1..MAX_SIZE && Regex("[0-9a-f]{64}").matches(it.sha256) }
        }.getOrNull()

        const val MAX_SIZE = 200L * 1024 * 1024
    }
}

/** A version that stands in a file: what Android reads from it. */
data class ApkIdentity(val packageName: String, val versionCode: Long, val certificates: Set<String>)

/** Why a file is not installed. The first reason found is written in the log. */
enum class Refusal(val textAr: String) {
    NOT_HTTPS("العنوان غير آمن."),
    WRONG_HASH("الملف وصل ناقصًا أو متغيرًا."),
    UNREADABLE("الملف ليس تطبيقًا صالحًا."),
    OTHER_PACKAGE("الملف لتطبيق آخر."),
    NOT_NEWER("النسخة ليست أحدث."),
    OTHER_CERTIFICATE("توقيع الملف ليس توقيعنا."),
}

/** Everything that decides about an update, without Android. */
object UpdateRules {
    /** [testBase] is an http address that only a debug build accepts, for the round on the test device. */
    fun addressAllowed(url: String, testBase: String?): Boolean =
        url.startsWith("https://") || testBase != null && testBase.isNotEmpty() && url.startsWith(testBase)

    fun wanted(info: UpdateInfo, installedCode: Long, sdk: Int): Boolean = info.versionCode > installedCode && info.minSdk <= sdk

    /** Null only when all is right: the address, the hash, the package, the version and the certificate. */
    fun refusal(info: UpdateInfo, sha256: String, file: ApkIdentity?, installed: ApkIdentity, testBase: String?): Refusal? = when {
        !addressAllowed(info.url, testBase) -> Refusal.NOT_HTTPS
        sha256.lowercase() != info.sha256 -> Refusal.WRONG_HASH
        file == null -> Refusal.UNREADABLE
        file.packageName != installed.packageName -> Refusal.OTHER_PACKAGE
        file.versionCode <= installed.versionCode || file.versionCode != info.versionCode -> Refusal.NOT_NEWER
        file.certificates.isEmpty() || file.certificates != installed.certificates -> Refusal.OTHER_CERTIFICATE
        else -> null
    }

    /** Minutes that no installation touches on each side of a prayer. */
    const val PRAYER_MINUTES = 30L

    /** Deep in the night, when the phone is least likely to be in a hand. */
    private val NIGHT = LocalTime.of(1, 0)
    private val NIGHT_END = LocalTime.of(4, 30)

    fun nearPrayer(nowMs: Long, prayers: List<Long>): Boolean = prayers.any { kotlin.math.abs(it - nowMs) < PRAYER_MINUTES * 60_000L }

    /** The server is asked at most every ten minutes when the app is opened: who closes it and opens it again expects to see a new version. A clock that went back does not stop it. */
    fun mayLook(nowMs: Long, lastMs: Long): Boolean = nowMs < lastMs || nowMs - lastMs >= 10 * 60_000L

    /** Minutes before a prayer in which nothing stands between a person and the app. */
    const val BEFORE_PRAYER_MINUTES = 10L

    /**
     * Whether the sheet comes by itself. [later] is the version that was put off and the day it was. When it may not come, the
     * card on the first page still says that there is a new version.
     */
    fun mayOffer(info: UpdateInfo, later: Pair<Long, Long>?, today: Long, nowMs: Long, prayers: List<Long>, adhan: Boolean, inMushaf: Boolean, fromNotice: Boolean): Boolean =
        !adhan && !inMushaf && !fromNotice && !(later != null && later.first == info.versionCode && later.second == today) &&
            prayers.none { it - nowMs in 0..BEFORE_PRAYER_MINUTES * 60_000L }

    /**
     * [prayers] are the times of yesterday, today and tomorrow. [soon]: the person asked for the update and has left the app.
     * [now]: they pressed «حدّث الآن» and wait for it; only an Adhan that is playing holds it up.
     */
    fun mayInstall(nowMs: Long, zone: ZoneId, prayers: List<Long>, appOpen: Boolean, soundPlaying: Boolean, soon: Boolean, now: Boolean = false, adhan: Boolean = false): Boolean {
        if (now) return !adhan
        if (appOpen || soundPlaying || nearPrayer(nowMs, prayers)) return false
        val clock = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalTime()
        return soon || clock >= NIGHT && clock < NIGHT_END
    }

    /** When to look again: at the end of a prayer's half hour for whoever asked, else at the next night outside of it. */
    fun nextTry(nowMs: Long, zone: ZoneId, prayers: List<Long>, soon: Boolean): Long {
        fun outside(at: Long): Long = prayers.filter { kotlin.math.abs(it - at) < PRAYER_MINUTES * 60_000L }.maxOrNull()?.let { it + PRAYER_MINUTES * 60_000L } ?: at
        val soonest = nowMs + 10 * 60_000L
        if (soon) return outside(soonest)
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        if (now.toLocalTime() >= NIGHT && now.toLocalTime() < NIGHT_END) return outside(soonest)
        val day: LocalDate = if (now.toLocalTime() < NIGHT) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return outside(day.atTime(NIGHT).atZone(zone).toInstant().toEpochMilli())
    }
}
