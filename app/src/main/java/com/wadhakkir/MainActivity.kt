package com.wadhakkir

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.di.AppContainer
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.core.notifications.keepRunning
import com.wadhakkir.navigation.AppRoot
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        /** Intent extra carrying an in-app route to deep-link to (set by content notifications). */
        const val EXTRA_OPEN_ROUTE = "open_route"
    }

    // Holds the route a notification wants opened. Set from the launch intent and updated by
    // onNewIntent, so a content reminder deep-links to the exact detail page whether the app was
    // cold-started or already running in the background.
    private val openRoute = mutableStateOf<String?>(null)
    private val openRouteNonce = mutableIntStateOf(0)
    /** A notification brought the person here; true until the app is left. */
    private val fromNotice = mutableStateOf(false)
    private lateinit var appContainer: AppContainer
    private var notificationReconcileJob: Job? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let {
            openRoute.value = it
            openRouteNonce.intValue += 1
            fromNotice.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install the WaZaker splash BEFORE super.onCreate so the system draws the branded
        // splash (brand background + standalone symbol) instead of the platform default.
        // Hold the splash on-screen until DataStore has been read once, so we never cross-
        // fade into a blank frame while deciding whether to route to onboarding. Capped at
        // 1500 ms so a slow / stalled DataStore read (which happens in instrumented tests
        // and in rare device conditions) can never deadlock the UI — after the ceiling the
        // splash fades and the Compose WaLoading placeholder takes over until settings arrive.
        val splash = installSplashScreen()
        var settingsReady = false
        val splashStartMs = android.os.SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            !settingsReady && (android.os.SystemClock.uptimeMillis() - splashStartMs) < 1500L
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRoute.value = intent?.getStringExtra(EXTRA_OPEN_ROUTE)
        fromNotice.value = openRoute.value != null && savedInstanceState == null
        appContainer = (application as WaDhakkirApp).container
        val container = appContainer
        setContent {
            // null until DataStore has been read once, so we never flash the wrong screen.
            val settings: AppSettings? by container.appPrefs.settings.collectAsStateWithLifecycle(initialValue = null)
            val s = settings
            settingsReady = (s != null)
            val dark = when (s?.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            // Arabic-first: RTL layout app-wide.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = dark) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (s == null) WaLoading() else AppRoot(
                            container = container,
                            startOnboarding = !s.onboardingCompleted,
                            alertStepsPending = s.alertStepsPending,
                            initialRoute = openRoute.value,
                            initialRouteNonce = openRouteNonce.intValue,
                            fromNotice = fromNotice.value,
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        fromNotice.value = false
    }

    override fun onResume() {
        super.onResume()
        if (!::appContainer.isInitialized) return
        notificationReconcileJob?.cancel()
        notificationReconcileJob = lifecycleScope.launch {
            // Returning from notification, exact-alarm or battery settings re-reads the real state
            // and immediately restores every enabled schedule. No grant is inferred from navigation.
            // Whatever fails here, the app itself must open: this runs on every start.
            keepRunning("WaMain", "resume reconcile") {
                appContainer.notificationCoordinator.reconcile()
                // App-open content check, throttled so repeatedly resuming never hammers the server.
                if (appContainer.contentSyncPrefs.shouldCheckOnOpen(System.currentTimeMillis(), 5 * 60 * 1000L)) {
                    com.wadhakkir.feature.content.sync.ContentSyncScheduler.syncNow(applicationContext)
                }
            }
            // Last, because the phone may need half a minute to answer: the alarms above are already armed.
            keepRunning("WaMain", "automatic place") {
                if (appContainer.autoPlace.refreshIfDue(System.currentTimeMillis())) appContainer.notificationCoordinator.reconcile()
            }
        }
    }
}
