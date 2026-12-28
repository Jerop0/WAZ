package com.wadhakkir.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * WaZaker 4dp spacing scale (brand kit: 4/8/12/16/24/32/48/64 dp).
 * Use WaTheme.spacing.md etc. — never raw dp for layout gaps.
 */
@Immutable
data class Spacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val smd: Dp = 12.dp, // brand-kit step between sm and md
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 48.dp,
    val xxxl: Dp = 64.dp, // brand-kit top of scale
    /** Between the edge of the phone and the cards. */
    val screenGutter: Dp = 18.dp,
    /** Between two cards. */
    val cards: Dp = 12.dp,
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }
