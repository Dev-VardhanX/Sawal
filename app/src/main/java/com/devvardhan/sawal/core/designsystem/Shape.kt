package com.devvardhan.sawal.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val SawalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp), // Text fields
    large = RoundedCornerShape(16.dp),  // Cards and dialogs
    extraLarge = RoundedCornerShape(24.dp),
)
