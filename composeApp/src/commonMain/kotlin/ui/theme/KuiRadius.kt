package dev.kui.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Corner radii for Neutral components. Provided through [LocalKuiRadius]. */
@Immutable
data class KuiRadius(
    val sm: Dp = 6.dp,
    val md: Dp = 8.dp,
    val lg: Dp = 10.dp,
) {
    companion object {
        val Default: KuiRadius = KuiRadius()
    }
}
