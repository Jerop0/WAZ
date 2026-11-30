package com.wadhakkir.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Premium but restrained rounding. Cards use large; buttons use medium.
 *
 * Aligned to the WaZaker brand kit radius ladder (8/12/16/24 dp). `extraLarge` (28 dp) is
 * intentionally kept to preserve Material3 defaults for bottom sheets / large containers
 * that read it implicitly — removing it is a separate task after a usage audit (D5).
 */
val WaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
