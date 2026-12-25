package com.wadhakkir.feature.notice.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.wadhakkir.feature.notice.domain.NoticeHistory
import com.wadhakkir.feature.notice.domain.NoticePage
import com.wadhakkir.feature.worship.domain.strings
import java.io.File
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The pages of the notifications already sent, one small file each, and the lines they used. On this phone only. */
object NoticeStore {
    private const val TAG = "WaNotice"
    /** About a week of notifications: older ones are no longer in anyone's tray. */
    private const val KEEP = 140
    private val KEY = Regex("[a-z0-9_-]{1,80}")

    private fun folder(context: Context) = File(context.noBackupFilesDir, "notices")
    private fun historyFile(context: Context) = AtomicFile(File(context.noBackupFilesDir, "notice-history.json"))

    fun save(context: Context, key: String, page: NoticePage) {
        require(KEY.matches(key)) { "bad notice key" }
        val dir = folder(context).apply { mkdirs() }
        File(dir, "$key.json").writeText(page.toJson())
        dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP).forEach { it.delete() }
    }

    /** Null when the file is gone or damaged. */
    fun load(context: Context, key: String?): NoticePage? {
        if (key == null || !KEY.matches(key)) return null
        val file = File(folder(context), "$key.json")
        if (!file.isFile) return null
        return try {
            NoticePage.parse(file.readText())
        } catch (e: IOException) {
            Log.w(TAG, "a saved notification could not be read", e)
            null
        } catch (e: JSONException) {
            Log.w(TAG, "a saved notification is damaged", e)
            null
        }
    }

    fun history(context: Context): NoticeHistory {
        val file = historyFile(context)
        if (!file.baseFile.isFile) return NoticeHistory.EMPTY
        return try {
            decode(file.readFully().toString(Charsets.UTF_8))
        } catch (e: IOException) {
            Log.w(TAG, "the history starts again", e)
            NoticeHistory.EMPTY
        } catch (e: JSONException) {
            Log.w(TAG, "the history starts again", e)
            NoticeHistory.EMPTY
        }
    }

    fun saveHistory(context: Context, history: NoticeHistory) {
        val file = historyFile(context)
        val out = file.startWrite()
        try {
            out.write(encode(history).toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    fun encode(h: NoticeHistory): String = JSONObject()
        .put("used", JSONObject().apply { h.used.forEach { (group, ids) -> put(group, JSONArray(ids)) } })
        .put("days", JSONObject().apply { h.days.forEach { (id, day) -> put(id, day) } })
        .put("today", h.today.first).put("seen", JSONArray(h.today.second.toList()))
        .toString()

    fun decode(raw: String): NoticeHistory {
        val o = JSONObject(raw)
        val used = o.getJSONObject("used")
        val days = o.getJSONObject("days")
        return NoticeHistory(
            used = used.keys().asSequence().associateWith { used.getJSONArray(it).strings() },
            days = days.keys().asSequence().associateWith { days.getLong(it) },
            today = o.getLong("today") to o.optJSONArray("seen").strings().toSet(),
        )
    }
}
