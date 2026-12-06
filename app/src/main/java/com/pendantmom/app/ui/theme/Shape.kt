package com.pendantmom.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Shapes
import androidx.compose.ui.unit.dp

// Soft aesthetic card corners and circular pill controls
val PendantM2Shapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp)
)

val BannerShape = RoundedCornerShape(22.dp)
val ModalSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
val PillShape = RoundedCornerShape(50)

val M2StandardEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
val M2DecelerateEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)
val M2AccelerateEasing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)
