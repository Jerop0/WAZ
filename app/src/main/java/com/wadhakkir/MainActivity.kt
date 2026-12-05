package com.wadhakkir

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import com.wadhakkir.core.data.prefs.AppSettings
import com.wadhakkir.core.data.prefs.ThemeMode
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.navigation.AppRoot

class MainActivity : ComponentActivity() {
    companion object {
        /** Intent extra carrying an in-app route to deep-link to (set by content notifications). */
        const val EXTRA_OPEN_ROUTE = "open_route"
    }

    // Holds the route a notification wants opened. Set from the launch intent and updated by
    // onNewIntent, so a content reminder deep-links to the exact detail page whether the app was
    // cold-started or already running in the background.
    private val openRoute = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_ROUTE)?.let { openRoute.value = it }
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
        val container = (application as WaDhakkirApp).container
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
                            initialRoute = openRoute.value,
                        )
                    }
                }
            }
        }
    }
}
