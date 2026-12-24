package dev.kui.ui.components.badge

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.destructiveFill

/**
 * Small round count, such as the number of unread messages on a tab. Without [text] it is a dot.
 *
 * ```
 * KuiCountBadge(if (unread > 99) "99+" else "$unread", contentDescription = "$unread unread")
 * ```
 *
 * The text grows with the system font size up to 130%. Larger, the badge would hide the icon it is on.
 *
 * [KuiBadgeVariant.Outline] looks like Secondary here: a border does not fit this size.
 *
 * @param text the count, up to about three characters. `null` or empty draws a dot.
 * @param modifier applied to the badge.
 * @param variant colors.
 * @param contentDescription what accessibility services read instead of [text]. A dot is only read
 *   when this is set.
 */
@Composable
fun KuiCountBadge(
    text: String?,
    modifier: Modifier = Modifier,
    variant: KuiBadgeVariant = KuiBadgeVariant.Default,
    contentDescription: String? = text,
) {
    val colors = LocalKuiColors.current
    val density = LocalDensity.current
    val (background, content) = when (variant) {
        KuiBadgeVariant.Default -> colors.primary to colors.primaryForeground
        KuiBadgeVariant.Secondary, KuiBadgeVariant.Outline -> colors.secondary to colors.secondaryForeground
        KuiBadgeVariant.Destructive -> {
            // Opaque, because the badge is on top of an icon.
            colors.destructiveFill.compositeOver(colors.background) to colors.destructiveForeground
        }
    }
    val described = modifier.clearAndSetSemantics {
        if (!contentDescription.isNullOrEmpty()) this.contentDescription = contentDescription
    }
    if (text.isNullOrEmpty()) {
        Box(described.size(8.dp).background(background, CircleShape))
        return
    }
    fun textSize(value: Int) = with(density) { minOf(value.sp.toPx(), (value * 1.3f).dp.toPx()).toSp() }
    Box(
        modifier = described
            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
            .background(background, CircleShape)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = LocalKuiTypography.current.caption.copy(
                color = content,
                fontSize = textSize(10),
                lineHeight = textSize(14),
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}
