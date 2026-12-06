package com.pendantmom.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class EvaColorPalette(
    val mainBackground: Color,
    val cardSurface: Color,
    val primaryInk: Color,
    val onPrimaryInk: Color,
    val secondaryText: Color,
    val selectorControl: Color,
    val deviceStatusCard: Color,
    val navArrowCircle: Color,
    val onNavArrowCircle: Color,
    val quickTileBg: Color,
    val connectBanner: Color,
    val syncedAudioTint: Color,
    val connectedDot: Color,
    val wifiLinkBlue: Color,
    val batteryCoral: Color,
    val dividerHairline: Color,
    val overdueCrimson: Color
)

val LightEvaPalette = EvaColorPalette(
    mainBackground = Color(0xFFF5F5F5),
    cardSurface = Color(0xFFFFFFFF),
    primaryInk = Color(0xFF1A1A1A),
    onPrimaryInk = Color(0xFFFFFFFF),
    secondaryText = Color(0xFF5E5E66),
    selectorControl = Color(0xFFE3E4E8),
    deviceStatusCard = Color(0xFFDCE0EA),
    navArrowCircle = Color(0xFF6B707B),
    onNavArrowCircle = Color(0xFFFFFFFF),
    quickTileBg = Color(0xFFEDE6E6),
    connectBanner = Color(0xFFDDE2E9),
    syncedAudioTint = Color(0xFFD6EDE2),
    connectedDot = Color(0xFF229954),
    wifiLinkBlue = Color(0xFF2563EB),
    batteryCoral = Color(0xFFD96B57),
    dividerHairline = Color(0xFFE2E2E6),
    overdueCrimson = Color(0xFFC0392B)
)

val DarkEvaPalette = EvaColorPalette(
    mainBackground = Color(0xFF121214),
    cardSurface = Color(0xFF1E1E22),
    primaryInk = Color(0xFFF4F4F5),
    onPrimaryInk = Color(0xFF121214),
    secondaryText = Color(0xFFA1A1AA),
    selectorControl = Color(0xFF2C2C33),
    deviceStatusCard = Color(0xFF252832),
    navArrowCircle = Color(0xFF3E424E),
    onNavArrowCircle = Color(0xFFF4F4F5),
    quickTileBg = Color(0xFF2E2A2D),
    connectBanner = Color(0xFF272B35),
    syncedAudioTint = Color(0xFF1D352B),
    connectedDot = Color(0xFF2ECC71),
    wifiLinkBlue = Color(0xFF60A5FA),
    batteryCoral = Color(0xFFF09D8E),
    dividerHairline = Color(0xFF32323A),
    overdueCrimson = Color(0xFFF87171)
)

object PendantColors {
    val MainBackground = Color(0xFFF5F5F5)
    val WhiteSurface = Color(0xFFFFFFFF)
    val PrimaryInk = Color(0xFF1A1A1A)
    val SecondaryText = Color(0xFF5E5E66)
    val SelectorControl = Color(0xFFE3E4E8)
    val DeviceStatusCard = Color(0xFFDCE0EA)
    val NavArrowCircle = Color(0xFF6B707B)
    val QuickTileBg = Color(0xFFEDE6E6)
    val ConnectBanner = Color(0xFFDDE2E9)
    val SyncedAudioTint = Color(0xFFD6EDE2)
    val ConnectedDot = Color(0xFF229954)
    val WifiLinkBlue = Color(0xFF2563EB)
    val BatteryCoral = Color(0xFFD96B57)
    val DividerHairline = Color(0xFFE2E2E6)
    val OverdueCrimson = Color(0xFFC0392B)
}
