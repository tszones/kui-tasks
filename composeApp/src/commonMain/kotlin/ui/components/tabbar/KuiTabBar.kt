package dev.kui.ui.components.tabbar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kui.ui.theme.LocalKuiColors
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiRadius
import dev.kui.ui.theme.LocalKuiSpacing
import dev.kui.ui.theme.LocalKuiTypography
import dev.kui.ui.theme.collectIsFocusVisibleAsState

/** Between a label and the edge of its tab. */
private val TabPadding = 2.dp

private val LocalTabLabels = compositionLocalOf<TabLabels?> { null }

/**
 * Main navigation of an app at the bottom of a phone screen, for three to five pages.
 *
 * ```
 * KuiTabBar {
 *     KuiTabBarItem(
 *         selected = page == Inbox,
 *         onClick = { page = Inbox },
 *         label = "Inbox",
 *         badge = { KuiCountBadge("3", contentDescription = "3 unread") },
 *     ) { Icon(InboxIcon) }
 *     ...
 * }
 * ```
 *
 * The background reaches behind the gesture bar, and the tabs stay above it. Insets that a parent
 * has already handled are not added again.
 *
 * When the software keyboard opens, the bar stays at the bottom, behind the keyboard. Moving it
 * above the keyboard would take the little space that is left for the text, and a tab next to the
 * keys is easy to hit by accident.
 *
 * The left and right arrow keys move focus between the tabs. Accessibility services read each one
 * as a tab with its position, such as "Inbox, 3 unread, tab, 1 of 4".
 *
 * @param modifier applied to the bar.
 * @param windowInsets space to keep clear at the bottom and the sides.
 * @param content one [KuiTabBarItem] per page.
 */
@Composable
fun KuiTabBar(
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val labels = rememberTabLabels()
    val focusManager = LocalFocusManager.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .semantics { isTraversalGroup = true }
            .background(colors.background)
            .drawBehind {
                drawRect(colors.border, size = Size(size.width, 1.dp.roundToPx().toFloat()))
            }
            .windowInsetsPadding(windowInsets)
            .onKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionLeft -> FocusDirection.Left
                    Key.DirectionRight -> FocusDirection.Right
                    else -> null
                }
                direction != null && event.type == KeyEventType.KeyDown && focusManager.moveFocus(direction)
            }
            .padding(horizontal = spacing.xs, vertical = spacing.xs)
            .layout { measurable, constraints ->
                labels.barWidth = constraints.maxWidth
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalTabLabels provides labels) { content() }
    }
}

/**
 * One tab in a [KuiTabBar].
 *
 * All labels in a bar have the same size. They grow with the system font size as far as the
 * longest one fits on its tab.
 *
 * @param selected whether this page is open. The icon and label are then in the foreground color.
 * @param onClick called on click, Enter, or Space, also when the tab is already selected. Many
 *   apps scroll the page to the top in that case.
 * @param label name of the page, one or two short words.
 * @param modifier applied to the tab.
 * @param enabled when false, the tab is dimmed and ignores input.
 * @param badge shown at the top corner of the icon, usually a
 *   [KuiCountBadge][dev.kui.ui.components.badge.KuiCountBadge].
 * @param icon 20 to 24dp icon. It follows [LocalKuiContentColor].
 */
@Composable
fun RowScope.KuiTabBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    badge: (@Composable () -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    val colors = LocalKuiColors.current
    val spacing = LocalKuiSpacing.current
    val radius = LocalKuiRadius.current
    val colorSpec = tween<Color>(LocalKuiMotion.current.fastMillis)

    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val focusVisible by source.collectIsFocusVisibleAsState()

    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.foreground else colors.mutedForeground,
        animationSpec = colorSpec,
        label = "kui-tab-bar-content",
    )
    val background by animateColorAsState(
        targetValue = when {
            pressed && enabled -> colors.accent
            hovered && enabled -> colors.accent.copy(alpha = colors.accent.alpha * 0.5f)
            else -> colors.accent.copy(alpha = 0f)
        },
        animationSpec = colorSpec,
        label = "kui-tab-bar-background",
    )

    Layout(
        contents = listOf(
            { Box { CompositionLocalProvider(LocalKuiContentColor provides contentColor, content = icon) } },
            { TabLabel(label, contentColor) },
            // After the label, so that it is read after the label.
            { if (badge != null) Box { badge() } },
        ),
        modifier = modifier
            .weight(1f)
            .alpha(if (enabled) 1f else 0.5f)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick,
            )
            .background(background, RoundedCornerShape(radius.md))
            .drawBehind {
                if (focusVisible && enabled) {
                    val inset = 1.dp.toPx()
                    drawRoundRect(
                        color = colors.ring,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = CornerRadius(radius.md.toPx() - inset),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = TabPadding, vertical = spacing.xs),
    ) { (iconSlot, labelSlot, badgeSlot), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val iconBox = iconSlot.first().measure(loose)
        val labelBox = labelSlot.first().measure(loose)
        val badgeBox = badgeSlot.firstOrNull()?.measure(loose)
        val gap = 2.dp.roundToPx()
        val width = maxOf(constraints.minWidth, iconBox.width, labelBox.width)
        val contentHeight = iconBox.height + gap + labelBox.height
        val height = maxOf(constraints.minHeight, contentHeight)
        layout(width, height) {
            val top = (height - contentHeight) / 2
            val iconStart = (width - iconBox.width) / 2
            iconBox.placeRelative(iconStart, top)
            labelBox.placeRelative((width - labelBox.width) / 2, top + iconBox.height + gap)
            if (badgeBox != null) {
                // Its center line runs through the corner of the icon; a long count grows outward.
                val overlap = minOf(badgeBox.width, 16.dp.roundToPx()) / 2 + 2.dp.roundToPx()
                val start = minOf(iconStart + iconBox.width - overlap, width - badgeBox.width)
                badgeBox.placeRelative(start, maxOf(top - badgeBox.height / 4, -spacing.xs.roundToPx()))
            }
        }
    }
}

/** The labels of a bar. All of them get the size at which the longest one fits. */
private class TabLabels(private val measurer: TextMeasurer) {
    val texts = mutableStateListOf<State<String>>()

    /** Width of all tabs together. */
    var barWidth by mutableIntStateOf(Constraints.Infinity)

    /** Lays out [text] in one line. */
    fun Density.measure(text: String, style: TextStyle, constraints: Constraints): TextLayoutResult {
        // Not only the width of this tab: when pixels are left over, some tabs are one pixel wider.
        val tabWidth = if (barWidth == Constraints.Infinity || texts.isEmpty()) barWidth else barWidth / texts.size
        val maxWidth = minOf(constraints.maxWidth, maxOf(0, tabWidth - TabPadding.roundToPx() * 2))
        fun layOut(label: String, size: Float, width: Int = Constraints.Infinity) = measurer.measure(
            text = label,
            style = style.copy(fontSize = size.toSp()),
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = 1,
            constraints = Constraints(maxWidth = width),
        )

        val largest = style.fontSize.toPx()
        val smallest = minOf(largest, 10.dp.toPx())
        var size = largest
        for (label in texts) {
            var width = layOut(label.value, size).size.width
            while (width > maxWidth && size > smallest) {
                size = maxOf(smallest, minOf(size * maxWidth / width, size - 0.25f))
                width = layOut(label.value, size).size.width
            }
        }
        return layOut(text, size, maxWidth)
    }
}

@Composable
private fun rememberTabLabels(): TabLabels {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    return remember(measurer) { TabLabels(measurer) }
}

/**
 * Not a text with `autoSize`, because that only knows its own text. The labels would then have different sizes.
 */
@Composable
private fun TabLabel(text: String, color: Color) {
    val labels = LocalTabLabels.current ?: rememberTabLabels()
    val style = LocalKuiTypography.current.caption.let {
        it.copy(
            fontSize = if (it.fontSize.isSp) it.fontSize else 12.sp,
            fontWeight = FontWeight.Medium,
            // The font size varies, so that a fixed line height would leave gaps.
            lineHeight = TextUnit.Unspecified,
        )
    }
    // Known before the first layout, and changed while composing, so that all labels change size in the same frame.
    val currentText = rememberUpdatedState(text)
    remember(labels) { labels.texts.also { it += currentText } }
    DisposableEffect(labels) {
        onDispose { labels.texts -= currentText }
    }

    var result by remember { mutableStateOf<TextLayoutResult?>(null, referentialEqualityPolicy()) }
    Layout(
        modifier = Modifier
            .semantics {
                this.text = AnnotatedString(text)
                getTextLayoutResult { results -> result?.let(results::add) ?: false }
            }
            .drawBehind { result?.let { drawText(it, color) } },
    ) { _, constraints ->
        val label = with(labels) { measure(text, style, constraints) }
        result = label
        layout(label.size.width, label.size.height) { }
    }
}
