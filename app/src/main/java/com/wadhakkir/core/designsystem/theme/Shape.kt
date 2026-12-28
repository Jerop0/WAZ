package com.wadhakkir.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val CardShape = RoundedCornerShape(20.dp)
/** A row or a tile that is a card of its own. */
val RowShape = RoundedCornerShape(18.dp)
/** A field to write in, and the small square cards. */
val FieldShape = RoundedCornerShape(16.dp)
val ButtonShape = RoundedCornerShape(22.dp)
val ChipShape = RoundedCornerShape(19.dp)
/** The square behind an icon. */
val IconShape = RoundedCornerShape(13.dp)

val WaShapes = Shapes(extraSmall = RoundedCornerShape(8.dp), small = IconShape, medium = FieldShape, large = CardShape, extraLarge = CardShape)
