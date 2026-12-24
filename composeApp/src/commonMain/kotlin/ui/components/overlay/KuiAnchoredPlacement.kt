package dev.kui.ui.components.overlay

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/** The side of a control on which something floating opens, such as a popover or a menu. */
enum class KuiSide {
    Top,
    Bottom,

    /** Left in left-to-right layouts, right in right-to-left layouts. */
    Start,

    /** Right in left-to-right layouts, left in right-to-left layouts. */
    End,
}

/** How something floating lines up with the control it belongs to, along the [KuiSide] it is on. */
enum class KuiAlign {
    /** At the start edge of the control. Next to a control, at its top. */
    Start,
    Center,

    /** At the end edge of the control. Next to a control, at its bottom. */
    End,
}

/**
 * Where a floating card goes, in the coordinates of the window.
 *
 * @property offset top left corner of the card.
 * @property side the side it ended up on.
 * @property origin the point of the card closest to the middle of the anchor. The card grows from there.
 */
internal data class KuiAnchoredPosition(val offset: IntOffset, val side: KuiSide, val origin: IntOffset)

/**
 * Finds the place of a card next to [anchor], inside [area].
 *
 * The card opens on [side] if it fits there, otherwise on the opposite side. A card meant for the
 * left or right that fits on neither goes below or above. When nothing fits, it covers part of the
 * anchor instead of leaving [area].
 *
 * @param anchor the control. It may be partly or completely outside of [area].
 * @param area the part of the window that is free of system bars and the keyboard.
 * @param gap space between the anchor and the card.
 */
internal data class KuiAnchoredPlacement(
    val anchor: IntRect,
    val area: IntRect,
    val side: KuiSide,
    val align: KuiAlign,
    val gap: Int,
    val layoutDirection: LayoutDirection,
) {
    /**
     * The largest card that has a place. On top or below, that is the side with more room; a card
     * that is measured with this size fits on at least one of them. If both sides have less than
     * [minHeight], the card may use all of [area] and cover the anchor.
     */
    fun maxSize(minHeight: Int): IntSize {
        val height = when (side) {
            KuiSide.Top, KuiSide.Bottom -> maxOf(room(KuiSide.Top), room(KuiSide.Bottom))
            KuiSide.Start, KuiSide.End -> area.height
        }
        return IntSize(area.width, if (height < minHeight) area.height else height)
    }

    /**
     * @param size size of the card.
     * @param current the side the card is on now. It stays there while it fits, so that a list
     *   that gets shorter while someone types does not jump to the other side.
     */
    fun position(size: IntSize, current: KuiSide? = null): KuiAnchoredPosition {
        val beside = side == KuiSide.Start || side == KuiSide.End
        val candidates = listOfNotNull(current, side, side.opposite()) +
            if (beside) listOf(KuiSide.Bottom, KuiSide.Top) else emptyList()
        val chosen = candidates.firstOrNull { fits(size, it) }
            ?: if (room(side) >= room(side.opposite())) side else side.opposite()

        val wanted = when (chosen) {
            KuiSide.Top -> IntOffset(alignedX(size.width), anchor.top - gap - size.height)
            KuiSide.Bottom -> IntOffset(alignedX(size.width), anchor.bottom + gap)
            else -> IntOffset(
                x = if (isLeft(chosen)) anchor.left - gap - size.width else anchor.right + gap,
                y = aligned(anchor.top, anchor.bottom, size.height, align),
            )
        }
        val offset = IntOffset(
            x = wanted.x.within(area.left, area.right - size.width),
            y = wanted.y.within(area.top, area.bottom - size.height),
        )
        val origin = IntOffset(
            x = (anchor.center.x - offset.x).coerceIn(0, size.width),
            y = (anchor.center.y - offset.y).coerceIn(0, size.height),
        )
        return KuiAnchoredPosition(offset, chosen, origin)
    }

    private fun fits(size: IntSize, side: KuiSide): Boolean = when (side) {
        KuiSide.Top, KuiSide.Bottom -> size.height <= room(side)
        KuiSide.Start, KuiSide.End -> size.width <= room(side)
    }

    /** Free space between the anchor and the edge of the area. */
    private fun room(side: KuiSide): Int {
        val space = when {
            side == KuiSide.Top -> minOf(anchor.top, area.bottom) - area.top
            side == KuiSide.Bottom -> area.bottom - maxOf(anchor.bottom, area.top)
            isLeft(side) -> minOf(anchor.left, area.right) - area.left
            else -> area.right - maxOf(anchor.right, area.left)
        }
        return (space - gap).coerceAtLeast(0)
    }

    private fun isLeft(side: KuiSide) = (side == KuiSide.Start) == (layoutDirection == LayoutDirection.Ltr)

    private fun alignedX(width: Int): Int {
        val fromLeft = if (layoutDirection == LayoutDirection.Ltr) align else align.opposite()
        return aligned(anchor.left, anchor.right, width, fromLeft)
    }

    private fun aligned(start: Int, end: Int, size: Int, align: KuiAlign): Int = when (align) {
        KuiAlign.Start -> start
        KuiAlign.Center -> start + (end - start - size) / 2
        KuiAlign.End -> end - size
    }
}

/** Like `coerceIn`, for a card that is larger than the area: it starts at [min]. */
private fun Int.within(min: Int, max: Int): Int = coerceAtMost(max).coerceAtLeast(min)

private fun KuiSide.opposite(): KuiSide = when (this) {
    KuiSide.Top -> KuiSide.Bottom
    KuiSide.Bottom -> KuiSide.Top
    KuiSide.Start -> KuiSide.End
    KuiSide.End -> KuiSide.Start
}

private fun KuiAlign.opposite(): KuiAlign = when (this) {
    KuiAlign.Start -> KuiAlign.End
    KuiAlign.Center -> KuiAlign.Center
    KuiAlign.End -> KuiAlign.Start
}
