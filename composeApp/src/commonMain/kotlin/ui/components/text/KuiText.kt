package dev.kui.ui.components.text

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiTypography

/**
 * Text primitive for Kui.
 *
 * Reads [LocalKuiTypography] and [LocalKuiColors] from the active [dev.kui.ui.theme.KuiTheme]
 * and renders a single [BasicText]. No Material dependency.
 *
 * [variant] selects a typography role. [color] defaults to the theme foreground; pass an
 * explicit color for muted or on-accent text.
 */
@Composable
fun KuiText(
    text: String,
    modifier: Modifier = Modifier,
    variant: KuiTextVariant = KuiTextVariant.Body,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
) {
    val typography = LocalKuiTypography.current
    val colors = LocalKuiColors.current
    val token = when (variant) {
        KuiTextVariant.Display -> typography.display
        KuiTextVariant.Heading -> typography.heading
        KuiTextVariant.Title -> typography.title
        KuiTextVariant.Body -> typography.body
        KuiTextVariant.Label -> typography.label
        KuiTextVariant.Caption -> typography.caption
    }
    val resolvedColor = if (color.isSpecified) color else colors.foreground

    BasicText(
        text = text,
        modifier = modifier,
        style = token.copy(
            color = resolvedColor,
            textAlign = textAlign ?: token.textAlign,
        ),
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}
