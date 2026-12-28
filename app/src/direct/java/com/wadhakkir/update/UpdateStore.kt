package com.wadhakkir.update

import android.content.Context
import android.util.Log
import com.wadhakkir.core.time.WaDates
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Where the update stands, for the page. */
enum class UpdateStage { IDLE, LOOKING, DOWNLOADING, READY, UP_TO_DATE, OFFLINE, REFUSED }

data class UpdateState(
    val automatic: Boolean = true,
    val wifiOnly: Boolean = true,
    val beta: Boolean = false,
    val stage: UpdateStage = UpdateStage.IDLE,
    /** 0 to 1 while downloading. */
    val progress: Float = 0f,
    val readyName: String? = null,
    val refusal: String? = null,
    val lastCheckMs: Long = 0,
)

/** The three settings, the version that waits, and a short log. All of it stays on the phone. */
class UpdateStore private constructor(context: Context) {
    val folder = File(context.filesDir, "updates")
    private val prefs = context.getSharedPreferences("app_update", Context.MODE_PRIVATE)
    private val log = File(folder, "log.txt")

    private val _state = MutableStateFlow(
        UpdateState(prefs.getBoolean(AUTO, true), prefs.getBoolean(WIFI, true), prefs.getBoolean(BETA, false), lastCheckMs = prefs.getLong(CHECKED, 0))
            .let { s -> prefs.getString(READY, null)?.let(UpdateInfo::parse)?.let { s.copy(stage = UpdateStage.READY, readyName = it.versionName) } ?: s },
    )
    val state: StateFlow<UpdateState> = _state

    @Synchronized
    fun change(f: (UpdateState) -> UpdateState) {
        val next = f(_state.value)
        prefs.edit().putBoolean(AUTO, next.automatic).putBoolean(WIFI, next.wifiOnly).putBoolean(BETA, next.beta).putLong(CHECKED, next.lastCheckMs).apply()
        _state.value = next
    }

    /** The answer of the server that belongs to the file that waits, as it came. */
    var ready: UpdateInfo?
        get() = prefs.getString(READY, null)?.let(UpdateInfo::parse)
        set(value) = prefs.edit().putString(READY, value?.let(::json)).apply()

    /** The person pressed «ابحث عن تحديث»: it is installed when they leave the app, not only at night. */
    var soon: Boolean
        get() = prefs.getBoolean(SOON, false)
        set(value) = prefs.edit().putBoolean(SOON, value).apply()

    private fun json(i: UpdateInfo): String = org.json.JSONObject()
        .put("versionCode", i.versionCode).put("versionName", i.versionName).put("minSdk", i.minSdk).put("size", i.size).put("sha256", i.sha256)
        .put("url", i.url).put("notesAr", org.json.JSONArray(i.notesAr)).toString()

    /** «ما الجديد» of the version that runs now, once: only when it came through this updater. */
    fun takeNews(runningCode: Long): List<String> {
        val info = ready ?: return emptyList()
        if (info.versionCode > runningCode) return emptyList()
        ready = null
        soon = false
        change { it.copy(stage = UpdateStage.IDLE, readyName = null) }
        folder.listFiles { f -> f.name.endsWith(".apk") || f.name.endsWith(".part") }?.forEach { it.delete() }
        write("installed ${info.versionName}")
        return if (info.versionCode == runningCode) info.notesAr else emptyList()
    }

    fun file(info: UpdateInfo) = File(folder, "${info.versionCode}-${info.sha256.take(8)}.apk")

    /** Everything but [keep] leaves the phone, so an old half download never stays. */
    fun clean(keep: UpdateInfo?) {
        val name = keep?.let { file(it).name }
        folder.listFiles { f -> f.name != log.name && (name == null || !f.name.startsWith(name)) }?.forEach { it.delete() }
    }

    @Synchronized
    fun write(line: String) {
        Log.i("WaUpdate", line)
        runCatching {
            folder.mkdirs()
            val now = System.currentTimeMillis()
            val rows = (if (log.isFile) log.readLines() else emptyList()) + "${WaDates.localDate(now)} ${java.time.LocalTime.now().withNano(0)} $line"
            log.writeText(rows.takeLast(60).joinToString("\n"))
        }
    }

    companion object {
        private const val AUTO = "automatic"
        private const val WIFI = "wifi_only"
        private const val BETA = "beta"
        private const val CHECKED = "last_check"
        private const val READY = "ready"
        private const val SOON = "soon"
        @Volatile private var one: UpdateStore? = null

        fun of(context: Context): UpdateStore = one ?: synchronized(this) { one ?: UpdateStore(context.applicationContext).also { one = it } }
    }
}
