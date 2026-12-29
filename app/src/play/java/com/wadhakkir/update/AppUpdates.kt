package com.wadhakkir.update

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/** The copy from Google Play: only Google brings and installs its versions (In-App Updates, flexible). */
object AppUpdates {
    const val HAS_PAGE = false

    fun start(@Suppress("UNUSED_PARAMETER") app: Application) = Unit

    @Composable
    fun Page(onBack: () -> Unit) = onBack()

    @Composable
    fun Card() = Unit

    /** Google offers the version on each opening of the app and brings it in the background; one quiet question ends it. */
    @Composable
    fun News(inMushaf: Boolean, fromNotice: Boolean) {
        val context = LocalContext.current
        val manager = remember { AppUpdateManagerFactory.create(context) }
        /** Google's own question was just answered: coming back from it is not a new opening. */
        var answered by rememberSaveable { mutableStateOf(false) }
        var ready by remember { mutableStateOf(false) }
        val flow = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { answered = true }
        DisposableEffect(manager) {
            val listener = InstallStateUpdatedListener { if (it.installStatus() == InstallStatus.DOWNLOADED) ready = true }
            manager.registerListener(listener)
            onDispose { manager.unregisterListener(listener) }
        }
        LifecycleStartEffect(manager) {
            val back = answered
            answered = false
            // Fails where the app did not come from Google Play; there is then nothing to offer.
            manager.appUpdateInfo.addOnSuccessListener { info ->
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    ready = true
                } else if (!back && !inMushaf && !fromNotice && info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                    runCatching { manager.startUpdateFlowForResult(info, flow, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()) }
                }
            }
            onStopOrDispose { }
        }
        if (ready) {
            AlertDialog(
                onDismissRequest = { ready = false },
                title = { Text("نسخة جديدة جاهزة", style = MaterialTheme.typography.titleLarge) },
                text = { Text("يُغلق التطبيق لحظة ثم يعود. تبقى بياناتك كما هي.", style = MaterialTheme.typography.bodyLarge) },
                confirmButton = { TextButton(onClick = { manager.completeUpdate() }) { Text("ثبّتها الآن", style = MaterialTheme.typography.labelLarge) } },
                dismissButton = { TextButton(onClick = { ready = false }) { Text("لاحقًا", style = MaterialTheme.typography.labelLarge) } },
                containerColor = MaterialTheme.colorScheme.background,
            )
        }
    }
}
