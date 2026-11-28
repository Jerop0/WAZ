package com.wadhakkir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.navigation.AppRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as WaDhakkirApp).container
        setContent {
            // Arabic-first: force RTL layout direction app-wide for now. A per-user
            // locale/direction setting is a later task (EPIC-E20 settings).
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        AppRoot(purposeRepository = container.purposeRepository)
                    }
                }
            }
        }
    }
}
