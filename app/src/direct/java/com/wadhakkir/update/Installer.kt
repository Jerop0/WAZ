package com.wadhakkir.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import com.wadhakkir.BuildConfig
import com.wadhakkir.MainActivity
import com.wadhakkir.R
import com.wadhakkir.core.notifications.NotificationAccess
import com.wadhakkir.core.notifications.NotificationGate
import com.wadhakkir.navigation.Routes
import java.io.File

/** Hands a checked file to Android's own installer. */
object Installer {
    /** «السماح من هذا المصدر» for this app. Asked for once. */
    fun allowed(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun install(context: Context, file: File, info: UpdateInfo) {
        val installer = context.packageManager.packageInstaller
        // A try that Android never finished must not stay behind.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            // Android 12 and later: an app that updates itself may do it without a tap. Android can still ask for one.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("wadhakkir.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out, 64 * 1024) }
                    session.fsync(out)
                }
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val answer = Intent(context, InstallAnswer::class.java).setPackage(context.packageName)
                UpdateStore.of(context).write("installing ${info.versionName}")
                session.commit(PendingIntent.getBroadcast(context, id, answer, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            UpdateStore.of(context).change { it.copy(now = false) }
            UpdateStore.of(context).write("the installer failed: ${e.javaClass.simpleName}")
        }
    }
}

/** What Android's installer answered. When all goes well the app is already the new one, and nothing arrives here. */
class InstallAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = UpdateStore.of(context)
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                store.write("Android asks the person")
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                // Whoever pressed «حدّث الآن» and is still here sees Android's question at once.
                val here = store.state.value.now && AppUpdates.appOpen && confirm != null &&
                    runCatching { context.startActivity(Intent(confirm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                if (!here) UpdateNotice.show(context, confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> store.write("installed")
            else -> {
                store.change { it.copy(now = false) }
                store.write("not installed, $status: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                if (status == PackageInstaller.STATUS_FAILURE_INVALID || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE || status == PackageInstaller.STATUS_FAILURE_CONFLICT) {
                    store.ready = null
                    store.clean(null)
                }
            }
        }
    }
}

/** Runs in the new version, right after it was installed. */
class UpdateDone : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && UpdateStore.of(context).state.value.now) UpdateNotice.done(context)
    }
}

/** One quiet line, only when Android wants the person: it opens Android's own window, or our page when the permission is missing. */
object UpdateNotice {
    private const val CHANNEL = "app_update"
    private const val ID = 9_100

    fun show(context: Context, confirm: Intent?) {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(context)) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "تحديث التطبيق", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
        val target = confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_ROUTE, Routes.UPDATES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("نسخة جديدة جاهزة")
            .setContentText("اضغط لتثبيتها. تبقى بياناتك كما هي.")
            .setContentIntent(PendingIntent.getActivity(context, ID, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true).setSilent(true).build()
        runCatching { NotificationManagerCompat.from(context).notify(ID, notification) }
    }

    /** Android does not open an app again after an update. Whoever pressed «حدّث الآن» finds the way back here. */
    fun done(context: Context) {
        if (!NotificationGate.masterEnabled || !NotificationAccess.areNotificationsEnabled(context)) return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "تحديث التطبيق", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
        val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("تم التحديث إلى ${BuildConfig.VERSION_NAME}")
            .setContentText("اضغط لتعود إلى التطبيق.")
            .setContentIntent(PendingIntent.getActivity(context, ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true).setSilent(true).build()
        runCatching { NotificationManagerCompat.from(context).notify(ID, notification) }
    }

    fun hide(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
