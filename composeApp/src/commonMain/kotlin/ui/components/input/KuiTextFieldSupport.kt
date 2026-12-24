package dev.kui.ui.components.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusProperties
import androidx.compose.ui.focus.FocusPropertiesModifierNode
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import dev.kui.ui.theme.KuiFocusRingReach
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.kuiFocusRing

// Shared by KuiInput, KuiPasswordInput, and KuiTextarea. Not part of the public API.

/**
 * Bridges a `value` / `onValueChange` pair to the [TextFieldState] that Foundation text fields
 * edit. Create it with [rememberKuiControlledText].
 *
 * The caller owns the text; the field owns the cursor, selection, and IME composition. Every
 * user edit is reported once. If the caller then keeps a different value, the field shows the
 * caller's value again.
 */
internal class KuiControlledText(initialValue: String) {
    val state = TextFieldState(initialValue)

    var onValueChange: (String) -> Unit = {}

    /** Bumped after each report so the field recomposes even if the caller kept its old value. */
    var reports by mutableIntStateOf(0)
        private set

    /** The last text both sides know about: reported to the caller, or received from it. */
    private var lastSharedText = initialValue

    /** Sends a pending user edit to the caller. Does nothing when there is none. */
    fun report() {
        val text = state.text.toString()
        if (text == lastSharedText) return
        lastSharedText = text
        onValueChange(text)
        reports++
    }

    /** Applies the caller's [value] unless a newer user edit has not been reported yet. */
    @OptIn(ExperimentalFoundationApi::class) // undoState, before Compose 1.13.
    fun accept(value: String) {
        val text = state.text.toString()
        if (text != lastSharedText) return
        if (text != value) {
            state.replaceKeepingCursor(value)
            // Undo must not bring back text that the caller replaced or rejected.
            state.undoState.clearHistory()
        }
        lastSharedText = value
    }

    /** Reports pending text before [handler] runs, so a submit action reads the latest value. */
    fun reportingBefore(handler: KeyboardActionHandler?): KeyboardActionHandler? =
        handler?.let {
            KeyboardActionHandler { performDefaultAction ->
                report()
                it.onKeyboardAction(performDefaultAction)
            }
        }
}

@Composable
internal fun rememberKuiControlledText(
    value: String,
    onValueChange: (String) -> Unit,
): KuiControlledText {
    val controlled = remember { KuiControlledText(value) }
    // Reading the counter re-runs the SideEffect below after every report.
    controlled.reports
    SideEffect {
        controlled.onValueChange = onValueChange
        controlled.accept(value)
    }
    LaunchedEffect(controlled) {
        snapshotFlow { controlled.state.text.toString() }.collect { controlled.report() }
    }
    return controlled
}

/**
 * Replaces only the part that differs from [newText], so the cursor keeps its place relative to
 * the text around it. Text after the cursor is matched first because a user edit always ends at
 * the cursor.
 */
private fun TextFieldState.replaceKeepingCursor(newText: String) = edit {
    val oldText = asCharSequence()
    val maxSuffix = minOf(oldText.length - selection.max, newText.length)
    var suffix = 0
    while (
        suffix < maxSuffix &&
        oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
    ) {
        suffix++
    }
    val maxPrefix = minOf(oldText.length, newText.length) - suffix
    var prefix = 0
    while (prefix < maxPrefix && oldText[prefix] == newText[prefix]) {
        prefix++
    }
    replace(prefix, oldText.length - suffix, newText.substring(prefix, newText.length - suffix))
}

/** Body typography in the theme foreground color, at the size set by the control sizes. */
@Composable
internal fun kuiTextFieldTextStyle(): TextStyle {
    val body = LocalKuiTypography.current.body
    val sizes = LocalKuiControlSizes.current
    return body.copy(
        color = LocalKuiColors.current.foreground,
        fontSize = if (sizes.fieldFontSize.isSpecified) sizes.fieldFontSize else body.fontSize,
        lineHeight = if (sizes.fieldLineHeight.isSpecified) sizes.fieldLineHeight else body.lineHeight,
    )
}

/** Provides theme selection colors to the text field in [content]. */
@Composable
internal fun KuiTextFieldSelectionTheme(content: @Composable () -> Unit) {
    val colors = LocalKuiColors.current
    val selectionColors = TextSelectionColors(
        handleColor = colors.primary,
        backgroundColor = colors.primary.copy(alpha = 0.2f),
    )
    CompositionLocalProvider(
        LocalTextSelectionColors provides selectionColors,
        content = content,
    )
}

/**
 * Foundation ignores a keyboard action handler while the IME action is unspecified. A single-line
 * field that has a [handler] therefore uses [ImeAction.Done] unless the caller chose an action.
 */
internal fun KeyboardOptions.withActionFor(handler: KeyboardActionHandler?): KeyboardOptions {
    val hasAction = imeAction != ImeAction.Unspecified && imeAction != ImeAction.Default
    return if (handler == null || hasAction) this else copy(imeAction = ImeAction.Done)
}

/** A frame that holds a text field together with other things, and draws the look of the field for all of them. */
internal class KuiTextFieldGroup {
    val focus = FocusRequester()

    /** The field takes the width that the others in the [row] leave. */
    fun field(row: RowScope): Modifier = with(row) { Modifier.weight(1f).focusRequester(focus) }

    var enabled by mutableStateOf(true)
    var isError by mutableStateOf(false)
    var focused by mutableStateOf(false)
}

internal val LocalKuiTextFieldGroup = staticCompositionLocalOf<KuiTextFieldGroup?> { null }

/** How wide a text field is: as wide as it can, or what the others in a [KuiTextFieldGroup] leave. */
internal val LocalKuiTextFieldPlace = staticCompositionLocalOf<Modifier> { Modifier.fillMaxWidth() }

/** Marks the text field as invalid for accessibility services. */
internal fun Modifier.kuiTextFieldError(isError: Boolean, errorDescription: String): Modifier =
    if (isError) semantics { error(errorDescription) } else this

/**
 * Keeps the whole field visible in scroll containers. On their own, text fields only report the
 * cursor, so an on-screen keyboard covers the lower border.
 */
internal fun Modifier.kuiTextFieldIntoView(): Modifier = this then KuiTextFieldIntoViewElement

private object KuiTextFieldIntoViewElement : ModifierNodeElement<KuiTextFieldIntoViewNode>() {
    override fun create() = KuiTextFieldIntoViewNode()
    override fun update(node: KuiTextFieldIntoViewNode) = Unit
    override fun hashCode() = "KuiTextFieldIntoView".hashCode()
    override fun equals(other: Any?) = other === this
    override fun InspectorInfo.inspectableProperties() {
        name = "kuiTextFieldIntoView"
    }
}

private class KuiTextFieldIntoViewNode :
    Modifier.Node(),
    FocusPropertiesModifierNode,
    BringIntoViewModifierNode {

    /** Scroll containers keep this rectangle visible when they shrink. */
    override fun applyFocusProperties(focusProperties: FocusProperties) {
        if (isAttached) focusProperties.focusRect = focusProperties.focusRect.toField()
    }

    /** Runs when the field gains focus and when the cursor moves. */
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) = bringIntoView {
        if (isAttached && childCoordinates.isAttached) {
            boundsProvider()
                ?.translate(requireLayoutCoordinates().localPositionOf(childCoordinates))
                ?.toField()
        } else {
            null
        }
    }

    /**
     * Extends the height of a cursor rectangle to the field and its focus ring. A field that does not fit where it is,
     * or may not fit once a keyboard opens, only gets some space around the cursor, so that the cursor stays visible.
     */
    private fun Rect.toField(): Rect {
        val height = requireLayoutCoordinates().size.height.toFloat()
        return with(requireDensity()) {
            val ring = KuiFocusRingReach.toPx()
            if (height <= WholeFieldMaxHeight.toPx() && ancestors().all { it.size.height >= height }) {
                Rect(left, -ring, right, height + ring)
            } else {
                val space = CursorSpace.toPx()
                Rect(left, (top - space).coerceAtLeast(-ring), right, (bottom + space).coerceAtMost(height + ring))
            }
        }
    }

    /** With their modifiers, because the size of a scroll container without them is that of its content. */
    private fun ancestors(): Sequence<LayoutCoordinates> =
        generateSequence(requireLayoutCoordinates().parentCoordinates) { it.parentCoordinates }
}

/**
 * For Compose before 1.10, where scroll containers always keep the whole field visible and there
 * is nothing to set. Newer versions have this property themselves, and then it is the one used.
 */
@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
private var FocusProperties.focusRect: Rect
    get() = Rect.Zero
    set(_) = Unit

private val WholeFieldMaxHeight: Dp = 200.dp
private val CursorSpace: Dp = 12.dp

/**
 * Background, border, focus ring, placeholder, and icon slots around [innerTextField]. Runs
 * inside the text field's decorator, so the whole frame belongs to the field's hit target.
 */
@Composable
internal fun KuiTextFieldFrame(
    isEmpty: Boolean,
    singleLine: Boolean,
    enabled: Boolean,
    isError: Boolean,
    focused: Boolean,
    placeholder: String?,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    innerTextField: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val group = LocalKuiTextFieldGroup.current
    SideEffect {
        group?.enabled = enabled
        group?.isError = isError
        group?.focused = focused
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = LocalKuiControlSizes.current.medium)
            .then(if (group == null) Modifier.kuiTextFieldLook(enabled, isError, focused) else Modifier)
            .padding(
                horizontal = if (group == null) spacing.md else 0.dp,
                vertical = if (singleLine) spacing.xs else spacing.sm,
            ),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalKuiContentColor provides colors.mutedForeground, content = leadingIcon)
            Spacer(Modifier.width(spacing.sm))
        }
        Box(modifier = Modifier.weight(1f)) {
            if (placeholder != null && isEmpty) {
                BasicText(
                    text = placeholder,
                    style = kuiTextFieldTextStyle().copy(color = colors.mutedForeground),
                    maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(spacing.sm))
            CompositionLocalProvider(LocalKuiContentColor provides colors.mutedForeground, content = trailingIcon)
        }
    }
}

/** Background, border, and focus ring of a text field. */
@Composable
internal fun Modifier.kuiTextFieldLook(enabled: Boolean, isError: Boolean, focused: Boolean): Modifier {
    val colors = LocalKuiColors.current
    val radius = LocalKuiRadius.current.md
    val motion = LocalKuiMotion.current
    val shape = RoundedCornerShape(radius)
    val showFocus = focused && enabled
    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> colors.destructive
            showFocus -> colors.ring
            else -> colors.input
        },
        animationSpec = tween(durationMillis = if (enabled) motion.fastMillis else 0),
        label = "kui-text-field-border",
    )
    return this
        .alpha(if (enabled) 1f else 0.5f)
        .kuiFocusRing(visible = showFocus, color = colors.ring, cornerRadius = radius)
        .background(colors.background, shape)
        .border(1.dp, borderColor, shape)
}
