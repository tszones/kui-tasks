package dev.kui.ui.components.separator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors

/**
 * Thin divider between groups of content.
 *
 * Horizontal separators fill the available width at 1dp high; vertical separators fill the
 * available height at 1dp wide. The default color is the theme border token. The separator
 * is decorative and hidden from accessibility semantics by default.
 */
@Composable
fun KuiSeparator(
    modifier: Modifier = Modifier,
    orientation: KuiSeparatorOrientation = KuiSeparatorOrientation.Horizontal,
    color: Color = LocalKuiColors.current.border,
) {
    val sizeModifier = when (orientation) {
        KuiSeparatorOrientation.Horizontal -> Modifier.fillMaxWidth().height(1.dp)
        KuiSeparatorOrientation.Vertical -> Modifier.fillMaxHeight().width(1.dp)
    }
    Box(
        modifier = modifier
            .then(sizeModifier)
            .background(color)
            .clearAndSetSemantics { },
    )
}
