package dev.kui.ui.components.scrollarea

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import kotlin.math.abs
import kotlin.math.roundToInt

/** What a scrollbar needs to know about the content, whatever scrolls it. */
internal interface KuiScrollPosition {
    /** 0 at the start of the content and 1 at its end. */
    val fraction: Float

    /** How much of the content is visible at once. */
    val visible: Float

    /** Whether the content starts at the bottom, or at the end of the line. */
    val reversed: Boolean

    /** Size of the visible part in pixels. */
    val viewport: Int

    /** Scrolls so that [fraction] is what is passed. */
    suspend fun scrollTo(fraction: Float)
}

internal fun kuiScrollPosition(state: ScrollableState): KuiScrollPosition = when (state) {
    is ScrollState -> PixelPosition(state)
    is LazyListState -> LazyPosition(
        cells = { state.layoutInfo.cells() },
        scrollToItem = state::scrollToItem,
        scrollBy = { state.scrollBy(it) },
    )
    is LazyGridState -> LazyPosition(
        cells = { state.layoutInfo.cells() },
        scrollToItem = state::scrollToItem,
        scrollBy = { state.scrollBy(it) },
    )
    else -> throw IllegalArgumentException(
        "A scrollbar needs a ScrollState, a LazyListState, or a LazyGridState, not ${state::class.simpleName}",
    )
}

/** Everything is measured, so the numbers are exact. */
private class PixelPosition(private val state: ScrollState) : KuiScrollPosition {
    override val fraction: Float
        get() = if (state.maxValue == 0) 0f else state.value.toFloat() / state.maxValue

    override val visible: Float
        // Before the first layout, maxValue is Int.MAX_VALUE.
        get() = if (viewport == 0) 1f else (viewport / (viewport + state.maxValue.toDouble())).toFloat()

    override val reversed: Boolean get() = false

    override val viewport: Int get() = state.viewportSize

    override suspend fun scrollTo(fraction: Float) {
        state.scrollTo((fraction * state.maxValue).roundToInt())
    }
}

/** Some neighboring items of a lazy layout: one of a list, or a line of a grid. */
internal class KuiScrollCell(val index: Int, val count: Int, val offset: Int, val size: Int)

/**
 * What a lazy layout knows: its visible cells in order, each with the space after it.
 *
 * @property cells offsets count from where the first item is when nothing is scrolled.
 * @property length from there to where the last item ends when everything is scrolled.
 */
internal class KuiScrollCells(
    val cells: List<KuiScrollCell>,
    val total: Int,
    val length: Int,
    val viewport: Int,
    val padding: Int,
    val reversed: Boolean,
)

/**
 * The position in a list that has measured only the items on the screen.
 *
 * The usual way is to guess the height of the content from the visible items. With rows of
 * different heights the guess changes with every row, and the thumb jumps back and forth. This
 * counts items instead of pixels: the position is the number of items before the viewport, out of
 * all that are not in it. A row that is partly out counts in part. That number needs no guess, it
 * only grows while scrolling forward, and the same place always gives the same position. When all
 * rows are equally high, it is exact.
 */
internal class LazyPosition(
    private val cells: () -> KuiScrollCells,
    private val scrollToItem: suspend (Int, Int) -> Unit,
    private val scrollBy: suspend (Float) -> Unit,
) : KuiScrollPosition {
    private val average = AverageSize()

    override val fraction: Float
        get() = with(cells()) {
            val before = itemsBefore(0)
            val after = total - itemsBefore(length)
            if (before + after <= 0f) 0f else (before / (before + after)).coerceIn(0f, 1f)
        }

    /** The only guess. It comes from every row seen so far, so it settles and does not follow each new row. */
    override val visible: Float
        get() = with(cells()) {
            val content = average.of(this) * total + padding
            if (viewport == 0 || content <= 0f) 1f else (viewport / content).coerceIn(0f, 1f)
        }

    override val reversed: Boolean get() = cells().reversed

    override val viewport: Int get() = cells().viewport

    override suspend fun scrollTo(fraction: Float) {
        // The sizes at the target are known only when they are on the screen, so go there and correct.
        repeat(8) {
            val here = cells()
            if (here.cells.isEmpty()) return
            val before = here.itemsBefore(0)
            val after = here.total - here.itemsBefore(here.length)
            if (before + after <= 0f) return
            // How far the fraction moves with each pixel: a row leaves at the top while another one comes in below.
            val top = here.cells.last { it === here.cells.first() || it.offset <= 0 }
            val bottom = here.cells.last { it === here.cells.first() || it.offset < here.length }
            val perPixel = (after * top.count / top.size.coerceAtLeast(1) + before * bottom.count / bottom.size.coerceAtLeast(1)) /
                ((before + after) * (before + after))
            val distance = (fraction - before / (before + after)) / perPixel
            when {
                abs(distance) < 0.5f -> return
                abs(distance) <= here.viewport -> scrollBy(distance)
                else -> {
                    val target = (fraction * (before + after)).coerceIn(0f, here.total - 1f)
                    val size = here.cells.sumOf { it.size }.toFloat() / here.cells.sumOf { it.count }
                    scrollToItem(target.toInt(), ((target - target.toInt()) * size).roundToInt())
                }
            }
        }
    }
}

/** Number of items above the line [at], where the one that the line crosses counts in part. */
private fun KuiScrollCells.itemsBefore(at: Int): Float {
    val cell = cells.lastOrNull { it.offset < at } ?: return cells.firstOrNull()?.index?.toFloat() ?: 0f
    val part = if (cell.size == 0) 1f else ((at - cell.offset).toFloat() / cell.size).coerceAtMost(1f)
    return cell.index + cell.count * part
}

/** Average size of an item, from all items that have been on the screen. */
private class AverageSize {
    private var seen = IntRange.EMPTY
    private var count = 0
    private var average = 0f

    fun of(layout: KuiScrollCells): Float {
        val cells = layout.cells
        if (cells.isEmpty()) return average
        val visible = cells.first().index..cells.last().run { index + this.count - 1 }
        val connected = !seen.isEmpty() && visible.first <= seen.last + 1 && visible.last >= seen.first - 1
        for (cell in cells) {
            if (connected && cell.index in seen) continue
            // After many rows a new one still counts a little, in case the content has changed.
            count = (count + cell.count).coerceAtMost(500)
            average += (cell.size.toFloat() / cell.count - average) * cell.count / count
        }
        seen = if (connected) minOf(seen.first, visible.first)..maxOf(seen.last, visible.last) else visible
        return average
    }
}

private fun LazyListLayoutInfo.cells(): KuiScrollCells {
    // Items that are fading out have no index.
    val items = visibleItemsInfo.filter { it.index >= 0 }
    val cells = items.mapIndexedNotNull { i, item ->
        val size = item.size + mainAxisItemSpacing
        val next = items.getOrNull(i + 1)
        when {
            next == null || item.offset + size <= next.offset && item.index + 1 == next.index ->
                KuiScrollCell(item.index, 1, item.offset, size)
            // A sticky header at the top, whose own place is just above the next item.
            item.index + 1 == next.index -> KuiScrollCell(item.index, 1, next.offset - size, size)
            // A sticky header at the top, whose own place is far above.
            else -> null
        }
    }
    val size = if (orientation == Orientation.Vertical) viewportSize.height else viewportSize.width
    val padding = beforeContentPadding + afterContentPadding
    return KuiScrollCells(cells, totalItemsCount, size - padding + mainAxisItemSpacing, size, padding, reverseLayout)
}

private fun LazyGridLayoutInfo.cells(): KuiScrollCells {
    val vertical = orientation == Orientation.Vertical
    val cells = visibleItemsInfo
        .filter { it.row >= 0 && it.column >= 0 }
        .groupBy { if (vertical) it.row else it.column }
        .values
        .map { line ->
            val size = line.maxOf { if (vertical) it.size.height else it.size.width }
            val offset = line.first().offset.let { if (vertical) it.y else it.x }
            KuiScrollCell(line.minOf { it.index }, line.size, offset, size + mainAxisItemSpacing)
        }
        .sortedBy { it.index }
    val size = if (vertical) viewportSize.height else viewportSize.width
    val padding = beforeContentPadding + afterContentPadding
    return KuiScrollCells(cells, totalItemsCount, size - padding + mainAxisItemSpacing, size, padding, reverseLayout)
}
