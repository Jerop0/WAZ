package com.wadhakkir.update

import android.app.Activity
import android.app.Application
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.BuildConfig
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaCards
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaRows
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.prayer.data.AdhanPlaybackService
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The copy that comes from us: it finds, checks and installs its own new versions. The copy from Google Play has none of this. */
object AppUpdates {
    const val HAS_PAGE = true

    /** An http address of our own test server; only a debug build has one. */
    internal val testBase: String? = if (BuildConfig.DEBUG) BuildConfig.UPDATE_BASE else null

    @Volatile internal var appOpen = false
        private set

    fun start(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) {
                started += 1
                appOpen = true
                if (started == 1) {
                    openings.value += 1
                    look(app)
                }
            }
            override fun onActivityStopped(activity: Activity) {
                started -= 1
                appOpen = started > 0
                if (!appOpen) UpdateSchedule.appClosed(app)
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        UpdateSchedule.daily(app, UpdateStore.of(app).state.value)
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO + com.wadhakkir.core.notifications.keepRunningHandler("WaUpdate"))

    /** Counts how often the app came to the front. */
    private val openings = MutableStateFlow(0)

    /** The card on the first page was touched. */
    private val asked = MutableStateFlow(false)

    /** Asks the server for the newest version, beside everything else that happens at the start. */
    private fun look(app: Application, atOnce: Boolean = false) {
        background.launch {
            val store = UpdateStore.of(app)
            val now = System.currentTimeMillis()
            if (!atOnce && !UpdateRules.mayLook(now, store.lookedMs)) return@launch
            try {
                val info = UpdateServer(BuildConfig.UPDATE_BASE, testBase).latest(store.state.value.beta)
                store.lookedMs = now
                store.change { it.copy(offer = info?.takeIf { i -> UpdateRules.wanted(i, BuildConfig.VERSION_CODE.toLong(), Build.VERSION.SDK_INT) }) }
            } catch (e: IOException) {
                // Without internet the last answer stays.
                store.write("not reached on opening: ${e.message}")
            }
        }
    }

    /** The version to speak of on the pages: never one that already runs. */
    private fun UpdateState.newer(): UpdateInfo? = offer?.takeIf { it.versionCode > BuildConfig.VERSION_CODE }

    /**
     * «ما الجديد» once after an update, and the sheet about a newer version, once for each opening. [inMushaf] and [fromNotice]:
     * nothing stands in the way there, and the card on the first page speaks instead.
     */
    @Composable
    fun News(inMushaf: Boolean, fromNotice: Boolean) {
        val context = LocalContext.current
        val store = remember { UpdateStore.of(context) }
        val state by store.state.collectAsStateWithLifecycle()
        val opening by openings.collectAsStateWithLifecycle()
        val touched by asked.collectAsStateWithLifecycle()
        // Saved, because Android may end the app while the person allows it to install.
        var shown by rememberSaveable { mutableStateOf(store.state.value.now) }
        var decided by remember { mutableStateOf(0) }
        LaunchedEffect(touched) {
            if (touched) { shown = true; asked.value = false }
        }
        val offer = state.newer()
        LaunchedEffect(offer, opening) {
            if (offer == null || decided == opening) return@LaunchedEffect
            decided = opening
            val now = System.currentTimeMillis()
            val prayers = PrayerMoments.of(context, ZoneId.systemDefault())
            if (UpdateRules.mayOffer(offer, store.later, WaDates.todayEpochDay(), now, prayers, AdhanPlaybackService.active, inMushaf, fromNotice)) shown = true
        }
        if (offer != null && shown) {
            UpdateSheet(
                state, offer, BuildConfig.VERSION_NAME, metered = remember { context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered },
                onNow = { UpdateSchedule.rightNow(context) },
                onLater = {
                    shown = false
                    if (!state.now) store.later = offer.versionCode to WaDates.todayEpochDay()
                },
            )
        }
        NewsOfThisVersion()
    }

    /** «نسخة جديدة جاهزة · حدّث»: on the first page as long as there is one. */
    @Composable
    fun Card() {
        val store = LocalContext.current.let { c -> remember { UpdateStore.of(c) } }
        val state by store.state.collectAsStateWithLifecycle()
        if (state.newer() != null) UpdateCard { asked.value = true }
    }

    @Composable
    private fun NewsOfThisVersion() {
        val context = LocalContext.current
        var lines by rememberSaveable { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(Unit) {
            val news = withContext(Dispatchers.IO) { UpdateStore.of(context).takeNews(BuildConfig.VERSION_CODE.toLong()) }
            if (news.isNotEmpty()) {
                lines = news
                UpdateNotice.hide(context)
            }
        }
        if (lines.isNotEmpty()) NewsDialog(lines) { lines = emptyList() }
    }

    @Composable
    fun Page(onBack: () -> Unit) {
        val context = LocalContext.current
        val store = remember { UpdateStore.of(context) }
        val state by store.state.collectAsStateWithLifecycle()
        var allowed by remember { mutableStateOf(Installer.allowed(context)) }
        LifecycleResumeEffect(Unit) {
            allowed = Installer.allowed(context)
            UpdateNotice.hide(context)
            onPauseOrDispose { }
        }
        fun change(f: (UpdateState) -> UpdateState) {
            store.change(f)
            UpdateSchedule.daily(context, store.state.value)
        }
        UpdatePage(
            state, allowed, BuildConfig.VERSION_NAME, onBack, newer = state.newer()?.versionName, actions =
            UpdateActions(
                onAllow = { Installer.openPermission(context) },
                onLook = { UpdateSchedule.now(context) },
                onAutomatic = { on -> change { it.copy(automatic = on) } },
                onWifi = { on -> change { it.copy(wifiOnly = on) } },
                onBeta = { on ->
                    change { it.copy(beta = on) }
                    // The other channel has another newest version: ask now, and not at the next opening. What waits is asked about again before it is installed.
                    look(context.applicationContext as Application, atOnce = true)
                },
                onNow = { asked.value = true },
            ),
        )
    }
}

data class UpdateActions(
    val onAllow: () -> Unit = {},
    val onLook: () -> Unit = {},
    /** «حدّث الآن»: the sheet with what is new, which brings and installs it. */
    val onNow: () -> Unit = {},
    val onAutomatic: (Boolean) -> Unit = {},
    val onWifi: (Boolean) -> Unit = {},
    val onBeta: (Boolean) -> Unit = {},
)

private fun UpdateState.words(): String? = when (stage) {
    UpdateStage.IDLE -> null
    UpdateStage.LOOKING -> "نبحث الآن…"
    UpdateStage.DOWNLOADING -> "نُنزّل النسخة الجديدة…"
    UpdateStage.READY -> "النسخة ${readyName.orEmpty()} جاهزة. تُثبَّت وحدها بعد أن تخرج من التطبيق، بعيدًا عن أوقات الصلاة."
    UpdateStage.UP_TO_DATE -> "عندك أحدث نسخة."
    UpdateStage.OFFLINE -> "لم نصل إلى الخادم. نحاول مرة أخرى وحدنا، ويكمل التنزيل من حيث توقف."
    UpdateStage.REFUSED -> "لم نثبّت النسخة الجديدة: ${refusal.orEmpty()} نسختك الحالية كما هي."
}

/** «التحديث» in the settings. */
@Composable
fun UpdatePage(state: UpdateState, allowed: Boolean, versionName: String, onBack: () -> Unit = {}, actions: UpdateActions = UpdateActions(), /** The newer version for this phone, or null. */ newer: String? = null) {
    WaScreen(title = "التحديث", onBack = onBack) { padding ->
        WaCards(padding, Modifier.testTag("updates")) {
            WaCard(label = "النسخة الحالية") {
                Text(versionName, style = MaterialTheme.typography.headlineLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.testTag("version"))
                state.words()?.let {
                    Text(
                        it, style = MaterialTheme.typography.bodyLarge, color = if (state.stage == UpdateStage.REFUSED) WaTheme.colors.error else WaTheme.colors.textPrimary,
                        modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("update_state"),
                    )
                }
                if (state.stage == UpdateStage.DOWNLOADING) WaProgressLine(state.progress, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            if (!allowed) WaCard {
                Text(
                    "ليصلك كل جديد وحده، اسمح لـ WaZaker بتثبيت التطبيقات في الصفحة التي ستُفتح، ثم ارجع. مرة واحدة فقط.",
                    style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(bottom = 10.dp),
                )
                WaPrimaryButton("افتح صفحة السماح", onClick = actions.onAllow, modifier = Modifier.fillMaxWidth().testTag("allow_install"))
            }
            val busy = state.stage == UpdateStage.LOOKING || state.stage == UpdateStage.DOWNLOADING
            newer?.let { WaPrimaryButton("حدّث الآن إلى $it", onClick = actions.onNow, modifier = Modifier.fillMaxWidth().testTag("update_now")) }
            WaSecondaryButton("ابحث عن تحديث", onClick = actions.onLook, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("look_for_update"))
            WaRows {
                WaSwitchRow("تحديث تلقائي", state.automatic, about = "يبحث مرة كل يوم، ويثبّت ليلًا.", onChange = actions.onAutomatic)
                WaSwitchRow("على الواي فاي فقط", state.wifiOnly, enabled = state.automatic, onChange = actions.onWifi)
                WaSwitchRow("استقبل النسخ التجريبية", state.beta, about = "تصلك قبل غيرك، وقد يكون فيها ما يحتاج إصلاحًا.", onChange = actions.onBeta)
            }
            WaHint("لا يرسل هاتفك عنك شيئًا. كل نسخة نتأكد من توقيعها قبل تثبيتها، وتبقى بياناتك كما هي.")
        }
    }
}

@Composable
fun NewsDialog(lines: List<String>, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("ما الجديد", style = MaterialTheme.typography.titleLarge) },
        text = { Column { lines.take(3).forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp)) } } },
        confirmButton = { TextButton(onClick = onClose) { Text("حسنًا", style = MaterialTheme.typography.labelLarge) } },
        modifier = Modifier.testTag("whats_new"),
        containerColor = WaTheme.colors.card,
    )
}
