package com.wadhakkir.feature.notice.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.notice.data.NoticeStore
import com.wadhakkir.feature.notice.data.Notices
import com.wadhakkir.feature.notice.domain.NoticePage

/**
 * The reading window of a notification: it lies over whatever the user is doing and closes back to it. Opened only
 * by the notification's own tap or button. It is a window of its own (its own task, not in the recent apps), so
 * closing it never brings the app forward, and it needs no permission to draw over other apps.
 */
class NoticeActivity : ComponentActivity() {
    private val page = mutableStateOf<NoticePage?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        show(intent)
        val settings = (application as WaDhakkirApp).container.appPrefs.settings
        setContent {
            val saved by settings.collectAsStateWithLifecycle(initialValue = null)
            val dark = when (saved?.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = dark) {
                    NoticeWindow(page.value, onClose = ::finishAndRemoveTask, onOpenApp = ::openApp)
                }
            }
        }
    }

    /** Another notification was tapped while this window was open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent) {
        page.value = NoticeStore.load(this, intent.getStringExtra(EXTRA_KEY))
        // Its button does not remove a notification by itself; the user has now read it.
        intent.getIntExtra(EXTRA_NOTIFICATION, 0).takeIf { it != 0 }?.let { NotificationManagerCompat.from(this).cancel(it) }
    }

    private fun openApp(route: String) {
        startActivity(Notices.appIntent(this, route))
        finishAndRemoveTask()
    }

    companion object {
        private const val EXTRA_KEY = "notice_key"
        private const val EXTRA_NOTIFICATION = "notification_id"

        fun intent(context: Context, key: String, notificationId: Int): Intent = Intent(context, NoticeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            data = Uri.fromParts("wazaker-notice", key, null) // each notification keeps its own page
            putExtra(EXTRA_KEY, key)
            putExtra(EXTRA_NOTIFICATION, notificationId)
        }
    }
}
