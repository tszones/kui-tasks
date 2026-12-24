package dev.kui.ui.components.modal

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.LocalKuiMotion
import dev.kui.ui.theme.LocalKuiSpacing

/** Below this height [KuiModalContent] stops shrinking and the whole pane scrolls instead. */
private val MinContentHeight = 96.dp

/** Room for the focus ring of a checkbox or switch at the edge of the scrolling area. */
private val FocusRingSpace = 4.dp

/** Texts of the title and description of a modal, for accessibility services. */
internal class KuiModalLabels {
    var title: String? by mutableStateOf(null)
    var description: String? by mutableStateOf(null)
}

/** The labels of the pane around this content. The title and description of a component write them. */
internal val LocalKuiModalLabels = staticCompositionLocalOf<KuiModalLabels?> { null }

/**
 * Makes the box of a modal the thing that has focus and that accessibility services read.
 *
 * The box takes the first focus, unless something inside asked for it, and then leaves the Tab
 * order. It has the `dialog` semantics; its name is the title, and the description is read after it.
 *
 * @param prefix read before the title, for a pane that is more than an ordinary dialog.
 */
@Composable
internal fun Modifier.kuiModalPane(labels: KuiModalLabels, prefix: String? = null): Modifier {
    val focusRequester = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    var focusable by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (!hasFocus) focusRequester.requestFocus()
    }

    return this
        .semantics {
            dialog()
            val title = listOfNotNull(prefix, labels.title).joinToString(", ")
            if (title.isNotEmpty()) paneTitle = title
            val all = listOfNotNull(title.ifEmpty { null }, labels.description).joinToString("\n")
            if (all.isNotEmpty()) contentDescription = all
        }
        .focusRequester(focusRequester)
        .onFocusChanged {
            hasFocus = it.hasFocus
            if (it.hasFocus && !it.isFocused) focusable = false
        }
        .focusProperties { canFocus = focusable }
        .focusable()
        // Keeps clicks on the box from reaching the scrim behind it.
        .pointerInput(Unit) {}
}

/**
 * Lets a panel at an edge grow and shrink with its content in a short time, not in one frame. While
 * the software keyboard is there it follows at once, because the keyboard moves by itself.
 */
@Composable
internal fun Modifier.kuiModalResize(): Modifier {
    val motion = LocalKuiMotion.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val keyboard by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    if (motion.baseMillis == 0) return this
    return animateContentSize(if (keyboard) snap() else tween(motion.baseMillis))
}

/**
 * Stacks header, content, and footer, and gives [KuiModalContent] the height the others leave. If
 * that is less than [MinContentHeight], as on a phone on its side, everything scrolls together.
 *
 * @param viewportHeight the height there is at most, in pixels.
 * @param fill whether to take all of it. The footer is then at the bottom.
 * @param belowHandle whether something above it already leaves space at the top.
 */
@Composable
internal fun KuiModalStack(
    viewportHeight: Int,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    belowHandle: Boolean = false,
    content: @Composable () -> Unit,
) {
    val spacing = LocalKuiSpacing.current
    val top = if (belowHandle) 0.dp else spacing.xl
    Layout(
        content = content,
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(start = spacing.xl, top = top, end = spacing.xl, bottom = spacing.xl),
    ) { measurables, constraints ->
        val available = (viewportHeight - top.roundToPx() - spacing.xl.roundToPx()).coerceAtLeast(0)
        val part = Constraints(maxWidth = constraints.maxWidth, maxHeight = available)
        val gaps = IntArray(measurables.size) { index ->
            val touchesContent = measurables[index].layoutId == ContentPart ||
                measurables.getOrNull(index - 1)?.layoutId == ContentPart
            when {
                index == 0 -> 0
                touchesContent -> (spacing.lg - FocusRingSpace).coerceAtLeast(0.dp).roundToPx()
                else -> spacing.lg.roundToPx()
            }
        }
        val fixed = measurables.map { if (it.layoutId == ContentPart) null else it.measure(part) }
        val left = available - gaps.sum() - fixed.sumOf { it?.height ?: 0 }
        val placeables = fixed.mapIndexed { index, placeable ->
            placeable ?: measurables[index].measure(
                part.copy(maxHeight = left.coerceAtLeast(MinContentHeight.roundToPx())),
            )
        }
        val natural = gaps.sum() + placeables.sumOf { it.height }
        val height = if (fill) maxOf(natural, available) else natural
        layout(constraints.maxWidth, constraints.constrainHeight(height)) {
            var y = 0
            placeables.forEachIndexed { index, placeable ->
                y += gaps[index]
                // What is left over goes above the footer.
                if (measurables[index].layoutId == FooterPart) y = maxOf(y, height - placeable.height)
                placeable.placeRelative(0, y)
                y += placeable.height
            }
        }
    }
}

@Composable
internal fun KuiModalHeader(modifier: Modifier, content: @Composable () -> Unit) {
    val spacing = LocalKuiSpacing.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        content()
    }
}

@Composable
internal fun KuiModalTitle(text: String, modifier: Modifier, color: Color) {
    val labels = LocalKuiModalLabels.current
    DisposableEffect(labels, text) {
        labels?.title = text
        onDispose { labels?.title = null }
    }
    KuiText(
        text = text,
        modifier = modifier,
        variant = KuiTextVariant.Title,
        color = color,
    )
}

@Composable
internal fun KuiModalDescription(text: String, modifier: Modifier, color: Color) {
    val labels = LocalKuiModalLabels.current
    DisposableEffect(labels, text) {
        labels?.description = text
        onDispose { labels?.description = null }
    }
    KuiText(
        text = text,
        modifier = modifier,
        variant = KuiTextVariant.Body,
        color = color,
    )
}

/**
 * The part of a [KuiModalStack] that scrolls.
 *
 * @param scrollable `false` when [content] scrolls by itself, such as a `LazyColumn`.
 */
@Composable
internal fun KuiModalContent(modifier: Modifier, scrollable: Boolean = true, content: @Composable () -> Unit) {
    val spacing = LocalKuiSpacing.current
    Column(
        modifier = Modifier
            .layoutId(ContentPart)
            .then(modifier)
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(vertical = FocusRingSpace),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        content()
    }
}

/** Actions at the end of the row. Those that do not fit next to each other continue on the next line. */
@Composable
internal fun KuiModalFooter(modifier: Modifier, content: @Composable () -> Unit) {
    val spacing = LocalKuiSpacing.current
    FlowRow(
        modifier = Modifier
            .layoutId(FooterPart)
            .then(modifier)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

private object ContentPart

private object FooterPart
