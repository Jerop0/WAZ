package com.wadhakkir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WaDhakkirApp).container
        setContent {
            // null until DataStore has been read once, so we never flash the wrong screen.
            val settings: AppSettings? by container.appPrefs.settings.collectAsStateWithLifecycle(initialValue = null)
            val s = settings
            val dark = when (s?.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                else -> isSystemInDarkTheme()
            }
            // Arabic-first: RTL layout app-wide.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = dark) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        if (s == null) WaLoading() else AppRoot(container = container, startOnboarding = !s.onboardingCompleted)
                    }
                }
            }
        }
    }
}
