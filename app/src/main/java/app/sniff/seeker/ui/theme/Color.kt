package app.sniff.seeker.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The Biscuit palette. Values match design/tokens.css. */
@Immutable
data class BiscuitColors(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val text: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    val safe: Color,
    val careful: Color,
    val danger: Color,
    val safeSoft: Color,
    val carefulSoft: Color,
    val dangerSoft: Color,
    val safeText: Color,
    val carefulText: Color,
    val dangerText: Color,
    val outline: Color,
    val isDark: Boolean,
)

val BiscuitLight = BiscuitColors(
    bg = Color(0xFFFBF3E4),
    surface = Color(0xFFFFFFFF),
    surface2 = Color(0xFFF4E8D3),
    text = Color(0xFF2B1D14),
    muted = Color(0xFF7B6758),
    primary = Color(0xFF2D5BD7),
    onPrimary = Color(0xFFFFFFFF),
    safe = Color(0xFF2E9E6A),
    careful = Color(0xFFD99512),
    danger = Color(0xFFD8432F),
    safeSoft = Color(0xFFDCF3E5),
    carefulSoft = Color(0xFFFBEBC4),
    dangerSoft = Color(0xFFFBDDD6),
    safeText = Color(0xFF1F7A50),
    carefulText = Color(0xFF9A6700),
    dangerText = Color(0xFFC0382A),
    outline = Color(0xFF2B1D14),
    isDark = false,
)

val BiscuitDark = BiscuitColors(
    bg = Color(0xFF1D1611),
    surface = Color(0xFF2A2019),
    surface2 = Color(0xFF372B22),
    text = Color(0xFFF8ECDB),
    muted = Color(0xFFBBA896),
    primary = Color(0xFF3A6BE8),
    onPrimary = Color(0xFFFFFFFF),
    safe = Color(0xFF5FCB95),
    careful = Color(0xFFF2C04E),
    danger = Color(0xFFF47B68),
    safeSoft = Color(0xFF1F3A2C),
    carefulSoft = Color(0xFF40341A),
    dangerSoft = Color(0xFF47241E),
    safeText = Color(0xFF5FCB95),
    carefulText = Color(0xFFF2C04E),
    dangerText = Color(0xFFF47B68),
    outline = Color(0xFF0D0A07),
    isDark = true,
)

val LocalBiscuitColors = staticCompositionLocalOf { BiscuitLight }
