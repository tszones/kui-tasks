package dev.kui.ui.components.scrollarea

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Scrolls its content vertically and shows a scrollbar. Give it a height, or a parent that limits it.
 *
 * ```
 * KuiScrollArea(Modifier.height(288.dp)) {
 *     tags.forEach { KuiText(it) }
 * }
 * ```
 *
 * For a lazy list or grid, or to scroll sideways, use the overload that takes the state of what
 * scrolls.
 *
 * @param modifier applied to the area.
 * @param state the scroll position.
 * @param content placed in a column.
 */
@Composable
fun KuiScrollArea(
    modifier: Modifier = Modifier,
    state: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    KuiScrollArea(vertical = state, modifier = modifier) {
        Column(Modifier.verticalScroll(state), content = content)
    }
}

/**
 * Shows scrollbars over content that scrolls by itself. Pass the same state to both:
 *
 * ```
 * val state = rememberLazyListState()
 * KuiScrollArea(vertical = state) {
 *     LazyColumn(state = state) { ... }
 * }
 * ```
 *
 * The states of `verticalScroll`, `horizontalScroll`, lazy lists, and lazy grids work. See
 * [KuiScrollbar] for what the bar does. It lies on top of the content, so leave 12dp at the edge
 * free of small controls.
 *
 * @param vertical state of what scrolls up and down, or null.
 * @param modifier applied to the area.
 * @param horizontal state of what scrolls sideways, or null.
 */
@Composable
fun KuiScrollArea(
    vertical: ScrollableState?,
    modifier: Modifier = Modifier,
    horizontal: ScrollableState? = null,
    content: @Composable () -> Unit,
) {
    val pointer = rememberKuiScrollPointer()
    Box(modifier.kuiScrollPointer(pointer), propagateMinConstraints = true) {
        content()
        Box(Modifier.matchParentSize()) {
            // With both, each bar ends before the corner.
            val both = vertical != null && horizontal != null
            val touch by pointer
            if (vertical != null) {
                KuiScrollbar(
                    state = vertical,
                    orientation = Orientation.Vertical,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(bottom = if (both) KuiScrollbarThickness else 0.dp)
                        .fillMaxHeight(),
                    touch = touch,
                )
            }
            if (horizontal != null) {
                KuiScrollbar(
                    state = horizontal,
                    orientation = Orientation.Horizontal,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(end = if (both) KuiScrollbarThickness else 0.dp)
                        .fillMaxWidth(),
                    touch = touch,
                )
            }
        }
    }
}
