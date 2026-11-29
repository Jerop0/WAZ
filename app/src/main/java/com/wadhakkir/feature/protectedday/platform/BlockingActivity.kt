package com.wadhakkir.feature.protectedday.platform

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.wadhakkir.WaDhakkirApp
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.protectedday.ui.BlockingScreen
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Full-screen gate shown when the user opens a restricted app while Protected Day is active.
 *
 * This Activity is launched from the detector with [Intent.FLAG_ACTIVITY_NEW_TASK].
 * It is not part of the Compose Navigation graph because it must be reachable from a
 * background service/receiver without a [NavHostController].
 */
class BlockingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as WaDhakkirApp).container
        val manager = container.protectedDayRestrictionManager
        val repo = container.protectedDayRepository

        setContent {
            val plan by manager.currentPlan.collectAsStateWithLifecycle()
            val settings by manager.currentSettings.collectAsStateWithLifecycle()
            val dark = false // blocking screen is always light; night mode handled by system if desired.
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                WaDhakkirTheme(darkTheme = dark) {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        BlockingScreen(
                            plan = plan,
                            whatsAppException = settings.whatsAppException,
                            onContinue = {
                                val openApp = Intent(this, com.wadhakkir.MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                                startActivity(openApp)
                                finish()
                            },
                            onEmergencyExit = { minutes ->
                                lifecycleScope.launch {
                                    val nowMinute = LocalTime.now().hour * 60 + LocalTime.now().minute
                                    val until = (nowMinute + minutes).coerceAtMost(24 * 60)
                                    repo.setEmergencyExit(repo.todayEpochDay(), until)
                                    finish()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_EPOCH_DAY = "epoch_day"

        fun intent(context: Context, epochDay: Long): Intent =
            Intent(context, BlockingActivity::class.java).putExtra(EXTRA_EPOCH_DAY, epochDay)
    }
}
