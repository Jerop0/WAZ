package com.wadhakkir.feature.intro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wadhakkir.core.data.prefs.AppPrefs
import com.wadhakkir.core.designsystem.component.WaBrandLockup
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.theme.WaTheme
import kotlinx.coroutines.launch

/**
 * Minimal first-launch intro (replaces the old multi-step onboarding). It asks for nothing —
 * no purpose, no goals, no privacy step, no personal data. It shows the approved brand lockup
 * and the Qur'anic call to remembrance, then enters the app. Permissions are requested
 * contextually when the user enables the relevant feature, not here.
 */
class IntroViewModel(private val prefs: AppPrefs) : ViewModel() {
    fun markSeen(onDone: () -> Unit) {
        viewModelScope.launch {
            prefs.setOnboardingCompleted(true)
            onDone()
        }
    }
}

@Composable
fun IntroScreen(viewModel: IntroViewModel, onEnter: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(WaTheme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        WaBrandLockup(symbolSize = 96.dp, showLatinWordmark = true, showTagline = false)
        Spacer(Modifier.height(WaTheme.spacing.xl))
        Text(
            "وَذَكِّرْ فَإِنَّ الذِّكْرَىٰ تَنفَعُ الْمُؤْمِنِينَ",
            style = MaterialTheme.typography.headlineSmall,
            color = WaTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(WaTheme.spacing.xs))
        Text(
            "الذاريات: ٥٥",
            style = MaterialTheme.typography.labelMedium,
            color = WaTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(WaTheme.spacing.xl))
        WaPrimaryButton(
            text = "ادخل",
            onClick = { viewModel.markSeen(onEnter) },
            modifier = Modifier.testTag("intro_enter"),
        )
    }
}
