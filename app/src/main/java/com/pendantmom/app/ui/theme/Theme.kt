package com.pendantmom.app.ui.theme

import android.app.Activity
import androidx.compose.material.CheckboxColors
import androidx.compose.material.CheckboxDefaults
import androidx.compose.material.MaterialTheme
import androidx.compose.material.SwitchColors
import androidx.compose.material.SwitchDefaults
import androidx.compose.material.TextFieldColors
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.Typography
import androidx.compose.material.darkColors
import androidx.compose.material.lightColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val LocalEvaPalette = staticCompositionLocalOf { LightEvaPalette }

object EvaTheme {
    val colors: EvaColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalEvaPalette.current
}

private val EvaLightMaterialColors = lightColors(
    primary = LightEvaPalette.primaryInk,
    primaryVariant = LightEvaPalette.primaryInk,
    secondary = LightEvaPalette.wifiLinkBlue,
    secondaryVariant = LightEvaPalette.wifiLinkBlue,
    background = LightEvaPalette.mainBackground,
    surface = LightEvaPalette.cardSurface,
    error = LightEvaPalette.overdueCrimson,
    onPrimary = LightEvaPalette.onPrimaryInk,
    onSecondary = Color.White,
    onBackground = LightEvaPalette.primaryInk,
    onSurface = LightEvaPalette.primaryInk,
    onError = Color.White
)

private val EvaDarkMaterialColors = darkColors(
    primary = DarkEvaPalette.primaryInk,
    primaryVariant = DarkEvaPalette.primaryInk,
    secondary = DarkEvaPalette.wifiLinkBlue,
    secondaryVariant = DarkEvaPalette.wifiLinkBlue,
    background = DarkEvaPalette.mainBackground,
    surface = DarkEvaPalette.cardSurface,
    error = DarkEvaPalette.overdueCrimson,
    onPrimary = DarkEvaPalette.onPrimaryInk,
    onSecondary = Color(0xFF0B1120),
    onBackground = DarkEvaPalette.primaryInk,
    onSurface = DarkEvaPalette.primaryInk,
    onError = DarkEvaPalette.onPrimaryInk
)

private fun buildTypography(palette: EvaColorPalette) = Typography(
    h5 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    h6 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    subtitle1 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    body1 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    body2 = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = palette.secondaryText
    ),
    button = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = palette.secondaryText
    )
)

@Composable
fun evaOutlinedTextFieldColors(
    backgroundColor: Color = Color.Transparent
): TextFieldColors {
    val colors = EvaTheme.colors
    return TextFieldDefaults.outlinedTextFieldColors(
        textColor = colors.primaryInk,
        backgroundColor = backgroundColor,
        cursorColor = colors.primaryInk,
        focusedBorderColor = colors.primaryInk,
        unfocusedBorderColor = colors.dividerHairline,
        focusedLabelColor = colors.primaryInk,
        unfocusedLabelColor = colors.secondaryText,
        placeholderColor = colors.secondaryText,
        leadingIconColor = colors.secondaryText,
        trailingIconColor = colors.secondaryText
    )
}

@Composable
fun evaCheckboxColors(): CheckboxColors {
    val colors = EvaTheme.colors
    return CheckboxDefaults.colors(
        checkedColor = colors.primaryInk,
        uncheckedColor = colors.secondaryText,
        checkmarkColor = colors.onPrimaryInk
    )
}

@Composable
fun evaSwitchColors(): SwitchColors {
    val colors = EvaTheme.colors
    return SwitchDefaults.colors(
        checkedThumbColor = colors.primaryInk,
        checkedTrackColor = colors.primaryInk.copy(alpha = 0.45f),
        uncheckedThumbColor = colors.secondaryText,
        uncheckedTrackColor = colors.selectorControl,
        uncheckedTrackAlpha = 1f
    )
}

@Composable
fun PendantMoMTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkEvaPalette else LightEvaPalette
    val materialColors = if (darkTheme) EvaDarkMaterialColors else EvaLightMaterialColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalEvaPalette provides palette) {
        MaterialTheme(
            colors = materialColors,
            typography = buildTypography(palette),
            shapes = PendantM2Shapes,
            content = content
        )
    }
}
