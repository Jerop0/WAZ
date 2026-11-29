package com.wadhakkir.feature.adhkar.ui.dhikrtap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wadhakkir.core.designsystem.component.WaCard
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaScreen
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaStepsProgress
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.time.WaDates
import com.wadhakkir.feature.adhkar.domain.DhikrTapMode
import com.wadhakkir.feature.adhkar.domain.OrbSpawn
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * The play area. Exactly one orb is visible at a time. After every successful tap the ViewModel
 * returns a monotonic tapId; a LaunchedEffect keyed on that id waits [spawnDelayMs] and then
 * places a new orb in a random safe position — never on top of the previous orb. Pausing cancels
 * the pending spawn (the key stops changing, and the orb stays where it is).
 */
@Composable
fun DhikrTapGameScreen(
    viewModel: DhikrTapGameViewModel,
    onExit: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dhikrName = state.dhikr?.name ?: ""
    val session = state.session
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    WaScreen(title = "لعبة الذكر", onBack = onExit) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(WaTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.md),
        ) {
            // ---------- Top: dhikr + progress ----------
            WaCard {
                Text(dhikrName, style = MaterialTheme.typography.titleLarge, color = WaTheme.colors.textPrimary)
                val targetText = session.target?.let { "/ ${WaDates.formatNumber(it.toLong())}" } ?: "— بلا هدف"
                Text(
                    "هذه الجلسة: ${WaDates.formatNumber(session.count.toLong())} $targetText",
                    style = MaterialTheme.typography.labelMedium,
                    color = WaTheme.colors.textSecondary,
                )
                // Visible progress toward the target (Target mode only).
                session.target?.let { target ->
                    Spacer(Modifier.height(WaTheme.spacing.xs))
                    WaStepsProgress(
                        done = session.count.coerceAtMost(target),
                        total = target,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // ---------- Center: enclosed play area ----------
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(WaTheme.colors.surfaceSecondary)
                    .border(1.dp, WaTheme.colors.border, RoundedCornerShape(24.dp)),
            ) {
                val widthDp = this.maxWidth
                val heightDp = this.maxHeight
                val widthPx = with(density) { widthDp.toPx() }
                val heightPx = with(density) { heightDp.toPx() }
                val cfg = viewModel.config

                var orbPosPx by remember { mutableStateOf<OrbSpawn.Position?>(null) }
                // Collect animation: while an orb is being "collected" after a tap, it fades
                // and scales up before the next one spawns. 1f = fully visible, 0f = gone.
                val collectAnim = remember { Animatable(1f) }
                // Place the first orb once we know the area size.
                LaunchedEffect(widthPx, heightPx) {
                    if (orbPosPx == null && widthPx > 0 && heightPx > 0) {
                        orbPosPx = OrbSpawn.next(widthPx, heightPx, previous = null, config = cfg, random = Random.Default)
                    }
                }
                // After each successful tap (session.lastTapId changes), play the collect
                // animation, then schedule the next spawn.
                LaunchedEffect(session.lastTapId, widthPx, heightPx) {
                    if (session.lastTapId != Long.MIN_VALUE && !session.paused && !session.isComplete) {
                        // Fade/scale the collected orb out during the spawn delay.
                        collectAnim.snapTo(1f)
                        collectAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = cfg.spawnDelayMs.toInt(),
                                easing = FastOutSlowInEasing,
                            ),
                        )
                        orbPosPx = OrbSpawn.next(widthPx, heightPx, previous = orbPosPx, config = cfg, random = Random.Default)
                        collectAnim.snapTo(1f)
                    }
                }

                orbPosPx?.let { p ->
                    val xDp = with(density) { (p.x - cfg.orbRadius).toDp() }
                    val yDp = with(density) { (p.y - cfg.orbRadius).toDp() }
                    val diameter = with(density) { (cfg.orbRadius * 2f).toDp() }
                    Orb(
                        text = dhikrName,
                        diameter = diameter,
                        enabled = !session.paused && !session.isComplete,
                        onTap = {
                            if (!session.paused && !session.isComplete) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.tap()
                            }
                        },
                        collectAlpha = collectAnim.value,
                        modifier = Modifier.offset(x = xDp, y = yDp),
                    )
                }

                if (session.paused) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("متوقفة مؤقتًا",
                            style = MaterialTheme.typography.titleMedium,
                            color = WaTheme.colors.textPrimary)
                    }
                }
            }

            // ---------- Bottom: counter + pause/resume + exit ----------
            WaCard {
                Text(
                    WaDates.formatNumber(session.count.toLong()),
                    style = MaterialTheme.typography.displayMedium,
                    color = WaTheme.colors.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(WaTheme.spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(WaTheme.spacing.sm)) {
                    if (session.paused) {
                        WaPrimaryButton(text = "استئناف", onClick = { viewModel.resume() }, modifier = Modifier.weight(1f))
                    } else {
                        WaSecondaryButton(text = "إيقاف مؤقت", onClick = { viewModel.pause() }, modifier = Modifier.weight(1f))
                    }
                    WaSecondaryButton(text = "خروج", onClick = onExit, modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // Completion dialog (Target mode only).
    if (state.justCompleted) {
        AlertDialog(
            onDismissRequest = { viewModel.acknowledgeCompletion() },
            title = { Text("تم بلوغ الهدف") },
            text = {
                Text("عدد هذه الجلسة: ${WaDates.formatNumber(session.count.toLong())}",
                    fontWeight = FontWeight.Medium)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.acknowledgeCompletion()
                    viewModel.restart(session.mode)
                }) { Text("جلسة أخرى") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.acknowledgeCompletion(); onExit()
                }) { Text("خروج") }
            },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

/**
 * The glowing interactive orb. Subtle breathing scale; the tap target is the full circle.
 * [collectAlpha] is the collect-animation progress from the owning screen: 1f = freshly
 * spawned, 0f = fully collected (invisible). Combined with the breathing scale it produces
 * a quiet scale-up-and-fade when the orb is collected.
 */
@Composable
private fun Orb(
    text: String,
    diameter: androidx.compose.ui.unit.Dp,
    enabled: Boolean,
    onTap: () -> Unit,
    collectAlpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "orb-glow")
    val breath by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb-scale",
    )
    // Fading orb also scales up slightly: visual "collect" gesture.
    val collectScale = 1f + (1f - collectAlpha) * 0.25f
    val interaction = remember { MutableInteractionSource() }
    val bg = if (enabled) WaTheme.colors.accent else WaTheme.colors.surfaceSecondary
    Box(
        modifier
            .size(diameter)
            .scale(breath * collectScale)
            .alpha(collectAlpha.coerceIn(0f, 1f))
            .clip(CircleShape)
            .background(bg)
            .border(2.dp, WaTheme.colors.border, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
            ) { onTap() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = WaTheme.colors.onAccent,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}
