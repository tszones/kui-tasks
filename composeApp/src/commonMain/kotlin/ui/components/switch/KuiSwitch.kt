package dev.kui.ui.components.switch

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing

/**
 * 36x20dp on/off switch, controlled through [checked] and [onCheckedChange].
 *
 * The thumb and colors animate with [dev.kui.ui.theme.KuiMotion] durations; provide
 * `KuiMotion(fastMillis = 0, baseMillis = 0)` to turn the animation off. Android's system-wide
 * animation scale is respected by Compose itself.
 *
 * To make a whole row clickable and give the switch a name for accessibility services, put the
 * toggle on the row, pass `onCheckedChange = null`, and share one interaction source so the
 * switch still shows keyboard focus:
 *
 * ```
 * val source = remember { MutableInteractionSource() }
 * Row(
 *     modifier = Modifier.toggleable(
 *         value = checked,
 *         interactionSource = source,
 *         indication = null,
 *         role = Role.Switch,
 *         onValueChange = { checked = it },
 *     ),
 *     horizontalArrangement = Arrangement.spacedBy(8.dp),
 *     verticalAlignment = Alignment.CenterVertically,
 * ) {
 *     KuiSwitch(checked = checked, onCheckedChange = null, interactionSource = source)
 *     KuiLabel("Notifications")
 * }
 * ```
 *
 * @param checked whether the switch is on.
 * @param onCheckedChange called with the new value on click or Space. When null, the switch
 *   only draws its state: it has no click action, focus, or semantics of its own.
 * @param modifier applied to the switch.
 * @param enabled when false, the switch is dimmed and ignores input.
 * @param interactionSource where focus is observed. Pass the row's source when the row owns the
 *   toggle.
 */
@Composable
fun KuiSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = LocalKuiColors.current
    val motion = LocalKuiMotion.current

    val fallbackSource = remember { MutableInteractionSource() }
    val resolvedSource = interactionSource ?: fallbackSource
    val focusVisible by resolvedSource.collectIsFocusVisibleAsState()
    val showFocus = focusVisible && enabled

    val colorSpec = tween<Color>(
        durationMillis = if (enabled) motion.fastMillis else 0,
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.primary else colors.muted,
        animationSpec = colorSpec,
        label = "kui-switch-track",
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) colors.primary else colors.mutedForeground,
        animationSpec = colorSpec,
        label = "kui-switch-border",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.primaryForeground else colors.mutedForeground,
        animationSpec = colorSpec,
        label = "kui-switch-thumb-color",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 19.dp else 3.dp,
        animationSpec = tween(durationMillis = if (enabled) motion.baseMillis else 0),
        label = "kui-switch-thumb",
    )

    Box(
        modifier = modifier
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        interactionSource = resolvedSource,
                        indication = null,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            )
            .size(width = 36.dp, height = 20.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .kuiFocusRing(visible = showFocus, color = colors.ring, cornerRadius = 10.dp)
            .background(trackColor, CircleShape)
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                .size(14.dp)
                .background(thumbColor, CircleShape),
        )
    }
}
