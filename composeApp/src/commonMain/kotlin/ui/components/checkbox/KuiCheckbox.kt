package dev.kui.ui.components.checkbox

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.collectIsFocusVisibleAsState
import dev.kui.ui.theme.kuiFocusRing

/**
 * 16dp checkbox, controlled through [checked] and [onCheckedChange].
 *
 * To make a whole row clickable and give the checkbox a name for accessibility services, put
 * the toggle on the row, pass `onCheckedChange = null`, and share one interaction source so the
 * checkbox still shows keyboard focus:
 *
 * ```
 * val source = remember { MutableInteractionSource() }
 * Row(
 *     modifier = Modifier.toggleable(
 *         value = checked,
 *         interactionSource = source,
 *         indication = null,
 *         role = Role.Checkbox,
 *         onValueChange = { checked = it },
 *     ),
 *     horizontalArrangement = Arrangement.spacedBy(8.dp),
 *     verticalAlignment = Alignment.CenterVertically,
 * ) {
 *     KuiCheckbox(checked = checked, onCheckedChange = null, interactionSource = source)
 *     KuiLabel("Remember me")
 * }
 * ```
 *
 * @param checked whether the box is checked.
 * @param onCheckedChange called with the new value on click or Space. When null, the checkbox
 *   only draws its state: it has no click action, focus, or semantics of its own.
 * @param modifier applied to the checkbox.
 * @param enabled when false, the checkbox is dimmed and ignores input.
 * @param interactionSource where focus is observed. Pass the row's source when the row owns the
 *   toggle.
 */
@Composable
fun KuiCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    CheckboxBox(
        state = ToggleableState(checked),
        interaction = if (onCheckedChange != null) {
            Modifier.toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
        } else {
            Modifier
        },
        source = source,
        enabled = enabled,
        modifier = modifier,
    )
}

/**
 * A checkbox with a third state for "some of them", drawn as a line. It is for a checkbox that
 * stands for several others, such as "select all" above a list:
 *
 * ```
 * KuiCheckbox(
 *     state = when {
 *         selected.isEmpty() -> ToggleableState.Off
 *         selected.size == files.size -> ToggleableState.On
 *         else -> ToggleableState.Indeterminate
 *     },
 *     onClick = { selected = if (selected.size == files.size) emptySet() else files.toSet() },
 *     modifier = Modifier.semantics { contentDescription = "Select all files" },
 * )
 * ```
 *
 * A click cannot lead to the third state, so [onClick] has no value: the caller decides what the
 * next state is. For a whole row that is clickable, use `triStateToggleable` on the row and pass
 * `onClick = null` here.
 *
 * @param state checked, unchecked, or [ToggleableState.Indeterminate] for some of them.
 * @param onClick called on click or Space. When null, the checkbox only draws its state.
 */
@Composable
fun KuiCheckbox(
    state: ToggleableState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    CheckboxBox(
        state = state,
        interaction = if (onClick != null) {
            Modifier.triStateToggleable(
                state = state,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onClick,
            )
        } else {
            Modifier
        },
        source = source,
        enabled = enabled,
        modifier = modifier,
    )
}

@Composable
private fun CheckboxBox(
    state: ToggleableState,
    interaction: Modifier,
    source: MutableInteractionSource,
    enabled: Boolean,
    modifier: Modifier,
) {
    val colors = LocalKuiColors.current
    val motion = LocalKuiMotion.current

    val focusVisible by source.collectIsFocusVisibleAsState()
    val showFocus = focusVisible && enabled

    // The full theme radius would turn a 16dp box into a circle that looks like a radio button.
    val cornerRadius = minOf(LocalKuiRadius.current.sm, 4.dp)
    val shape = RoundedCornerShape(cornerRadius)
    val backgroundColor by animateColorAsState(
        targetValue = if (state == ToggleableState.Off) colors.background else colors.primary,
        animationSpec = tween(durationMillis = if (enabled) motion.fastMillis else 0),
        label = "kui-checkbox-background",
    )

    Box(
        modifier = modifier
            .then(interaction)
            .size(16.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .kuiFocusRing(visible = showFocus, color = colors.ring, cornerRadius = cornerRadius)
            .background(backgroundColor, shape)
            .border(1.dp, colors.primary, shape),
    ) {
        if (state != ToggleableState.Off) {
            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                val path = Path().apply {
                    if (state == ToggleableState.On) {
                        moveTo(size.width * 0.14f, size.height * 0.52f)
                        lineTo(size.width * 0.4f, size.height * 0.78f)
                        lineTo(size.width * 0.88f, size.height * 0.24f)
                    } else {
                        moveTo(size.width * 0.14f, size.height * 0.5f)
                        lineTo(size.width * 0.86f, size.height * 0.5f)
                    }
                }
                drawPath(
                    path = path,
                    color = colors.primaryForeground,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
    }
}
