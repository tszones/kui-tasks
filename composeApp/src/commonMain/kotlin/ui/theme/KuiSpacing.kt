package dev.kui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale. Provided through [LocalKuiSpacing]. */
@Immutable
data class KuiSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
) {
    companion object {
        val Default: KuiSpacing = KuiSpacing()

        /** Less space, for apps that show a lot at once. Goes with [KuiControlSizes.Compact]. */
        val Compact: KuiSpacing = KuiSpacing(xs = 3.dp, sm = 6.dp, md = 8.dp, lg = 12.dp, xl = 16.dp, xxl = 24.dp)
    }
}
