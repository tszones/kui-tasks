package dev.kui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Neutral typography tokens: size, weight, and line height for each text role.
 *
 * Provided through [LocalKuiTypography]. Components read these tokens instead of
 * hard-coding font sizes, so a subtree can override the scale without changing APIs.
 */
@Immutable
data class KuiTypography(
    val display: TextStyle = TextStyle(
        fontSize = 30.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 36.sp,
    ),
    val heading: TextStyle = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 32.sp,
    ),
    val title: TextStyle = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 24.sp,
    ),
    val body: TextStyle = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
    ),
    val label: TextStyle = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 20.sp,
    ),
    val caption: TextStyle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp,
    ),
) {
    /**
     * The same sizes in another font. Give [fontFamily] the weights 400, 500, and 600. A character
     * that it does not have, for example a Chinese one, comes from the fonts of the system.
     */
    fun withFontFamily(fontFamily: FontFamily): KuiTypography = KuiTypography(
        display = display.copy(fontFamily = fontFamily),
        heading = heading.copy(fontFamily = fontFamily),
        title = title.copy(fontFamily = fontFamily),
        body = body.copy(fontFamily = fontFamily),
        label = label.copy(fontFamily = fontFamily),
        caption = caption.copy(fontFamily = fontFamily),
    )

    companion object {
        val Default: KuiTypography = KuiTypography()
    }
}
