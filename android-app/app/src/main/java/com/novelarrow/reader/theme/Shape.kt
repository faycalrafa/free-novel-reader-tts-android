package com.novelarrow.reader.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * `small`: buttons, chips and list pills. `medium`: cards. `large`: search fields and other input bars.
 * `extraLarge`: dialogs and sheets, because Material reads that slot for them.
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(12.dp)
)
