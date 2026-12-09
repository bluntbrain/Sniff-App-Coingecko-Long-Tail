package app.sniff.seeker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.sniff.seeker.R

// Both fonts are variable fonts, so each weight is the same file with a different setting.
private fun variable(resId: Int, weight: Int) = Font(
    resId = resId,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Headlines. */
val Fredoka = FontFamily(
    variable(R.font.fredoka, 500),
    variable(R.font.fredoka, 600),
)

/** Body text. */
val Nunito = FontFamily(
    variable(R.font.nunito, 600),
    variable(R.font.nunito, 700),
    variable(R.font.nunito, 800),
)

private fun display(size: Int, line: Int) = TextStyle(
    fontFamily = Fredoka,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = line.sp,
)

private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
    fontFamily = Nunito,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
)

// Sizes follow the type scale in design/tokens.css.
val Typography = Typography(
    displaySmall = display(34, 36),
    headlineSmall = display(24, 28),
    titleLarge = display(19, 23),
    titleMedium = display(17, 21),
    bodyLarge = body(15, 21),
    bodyMedium = body(15, 21),
    bodySmall = body(13, 18),
    labelLarge = display(17, 21),
    labelSmall = body(11, 12, FontWeight.ExtraBold).copy(letterSpacing = 0.8.sp),
)
