package com.wadhakkir.update

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.wadhakkir.core.designsystem.component.WaHint
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaProgressLine
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSwitchRow
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import kotlinx.coroutines.Dispatchers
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
            override fun onActivityStarted(activity: Activity) { started += 1; appOpen = true }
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

    /** «ما الجديد» once, on the first opening after an update. */
    @Composable
    fun News() {
        val context = LocalContext.current
        var lines by rememberSaveable { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(Unit) {
            val news = withContext(Dispatchers.IO) { UpdateStore.of(context).takeNews(BuildConfig.VERSION_CODE.toLong()) }
            if (news.isNotEmpty()) lines = news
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
            state, allowed, BuildConfig.VERSION_NAME, onBack,
            UpdateActions(
                onAllow = { Installer.openPermission(context) },
                onLook = { UpdateSchedule.now(context) },
                onAutomatic = { on -> change { it.copy(automatic = on) } },
                onWifi = { on -> change { it.copy(wifiOnly = on) } },
                onBeta = { on -> change { it.copy(beta = on) } },
            ),
        )
    }
}

data class UpdateActions(
    val onAllow: () -> Unit = {},
    val onLook: () -> Unit = {},
    val onAutomatic: (Boolean) -> Unit = {},
    val onWifi: (Boolean) -> Unit = {},
    val onBeta: (Boolean) -> Unit = {},
)

private fun UpdateState.words(): String? = when (stage) {
    UpdateStage.IDLE -> null
    UpdateStage.LOOKING -> "نبحث الآن…"
    UpdateStage.DOWNLOADING -> "نُنزّل النسخة الجديدة…"
    UpdateStage.READY -> "النسخة ${WaDates.digits(readyName.orEmpty())} جاهزة. تُثبَّت وحدها بعد أن تخرج من التطبيق، بعيدًا عن أوقات الصلاة."
    UpdateStage.UP_TO_DATE -> "عندك أحدث نسخة."
    UpdateStage.OFFLINE -> "لم نصل إلى الخادم. نحاول مرة أخرى وحدنا، ويكمل التنزيل من حيث توقف."
    UpdateStage.REFUSED -> "لم نثبّت النسخة الجديدة: ${refusal.orEmpty()} نسختك الحالية كما هي."
}

/** «التحديث» in the settings. */
@Composable
fun UpdatePage(state: UpdateState, allowed: Boolean, versionName: String, onBack: () -> Unit = {}, actions: UpdateActions = UpdateActions()) {
    WaScreen(title = "التحديث", onBack = onBack) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = WaTheme.spacing.screenGutter).testTag("updates")) {
            WaHint("النسخة الحالية")
            Text(WaDates.digits(versionName), style = MaterialTheme.typography.headlineLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.testTag("version"))
            state.words()?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyLarge, color = if (state.stage == UpdateStage.REFUSED) WaTheme.colors.error else WaTheme.colors.textPrimary,
                    modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.testTag("update_state"),
                )
            }
            if (state.stage == UpdateStage.DOWNLOADING) WaProgressLine(state.progress, Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            if (!allowed) {
                Text(
                    "ليصلك كل جديد وحده، اسمح لـ«وَذَكِّر» بتثبيت التطبيقات في الصفحة التي ستُفتح، ثم ارجع. مرة واحدة فقط.",
                    style = MaterialTheme.typography.bodyLarge, color = WaTheme.colors.textPrimary, modifier = Modifier.padding(bottom = 10.dp),
                )
                WaPrimaryButton("افتح صفحة السماح", onClick = actions.onAllow, modifier = Modifier.fillMaxWidth().testTag("allow_install"))
                Spacer(Modifier.height(10.dp))
            }
            val busy = state.stage == UpdateStage.LOOKING || state.stage == UpdateStage.DOWNLOADING
            WaSecondaryButton("ابحث عن تحديث", onClick = actions.onLook, enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("look_for_update"))
            Spacer(Modifier.height(18.dp))
            WaSwitchRow("تحديث تلقائي", state.automatic, about = "يبحث مرة كل يوم، ويثبّت ليلًا.", onChange = actions.onAutomatic)
            WaSwitchRow("على الواي فاي فقط", state.wifiOnly, enabled = state.automatic, onChange = actions.onWifi)
            WaSwitchRow("استقبل النسخ التجريبية", state.beta, about = "تصلك قبل غيرك، وقد يكون فيها ما يحتاج إصلاحًا.", onChange = actions.onBeta)
            WaHint("لا يرسل هاتفك عنك شيئًا. كل نسخة نتأكد من توقيعها قبل تثبيتها، وتبقى بياناتك كما هي.", Modifier.padding(vertical = 14.dp))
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
        containerColor = MaterialTheme.colorScheme.background,
    )
}
