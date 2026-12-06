package com.pendantmom.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pendantmom.app.ui.theme.EvaTheme
import com.pendantmom.app.ui.theme.LightEvaPalette

@Composable
fun EvaLogo(
    modifier: Modifier = Modifier,
    iconSize: Dp = 32.dp,
    showWordmark: Boolean = true
) {
    val palette = EvaTheme.colors
    val discColor = if (MaterialTheme.colors.isLight) palette.primaryInk else palette.selectorControl
    val strokeColor = Color.White
    val accentStrokeColor = LightEvaPalette.syncedAudioTint

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Canvas(modifier = Modifier.size(iconSize)) {
            val scale = size.width / 32f
            drawCircle(
                color = discColor,
                radius = 16f * scale,
                center = Offset(16f * scale, 16f * scale)
            )
            drawCircle(
                color = strokeColor,
                radius = 1.4f * scale,
                center = Offset(16f * scale, 6.2f * scale),
                style = Stroke(width = 1.35f * scale)
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(9.5f * scale, 10.8f * scale),
                size = Size(13f * scale, 2.2f * scale),
                cornerRadius = CornerRadius(1.1f * scale, 1.1f * scale)
            )
            drawRoundRect(
                color = accentStrokeColor,
                topLeft = Offset(9.5f * scale, 15.8f * scale),
                size = Size(9f * scale, 2.2f * scale),
                cornerRadius = CornerRadius(1.1f * scale, 1.1f * scale)
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(9.5f * scale, 20.8f * scale),
                size = Size(13f * scale, 2.2f * scale),
                cornerRadius = CornerRadius(1.1f * scale, 1.1f * scale)
            )
        }
        if (showWordmark) {
            Text(
                text = "Eva",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = palette.primaryInk
            )
        }
    }
}
