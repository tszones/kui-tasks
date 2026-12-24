package dev.kui.ui.theme

import androidx.compose.runtime.Immutable

/** Duration tokens in milliseconds. Provided through [LocalKuiMotion]. */
@Immutable
data class KuiMotion(
    val fastMillis: Int = 120,
    val baseMillis: Int = 180,
) {
    companion object {
        val Default: KuiMotion = KuiMotion()
    }
}
