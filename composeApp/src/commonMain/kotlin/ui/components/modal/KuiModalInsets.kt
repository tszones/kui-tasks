package dev.kui.ui.components.modal

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How far a layer has to move down to end where the page ends.
 *
 * Before Compose 1.11, a popup on Android is not higher than the window without its system bars, also
 * when the page is drawn behind them. It starts at the top, so a strip of the page stays uncovered
 * below a drawer. Moved down, it leaves out the status bar instead.
 *
 * @param page the page on the screen.
 * @param layer the layer on the screen, before it is moved.
 * @param systemBars height of the bars at the top and the bottom together. Only a layer that is
 *   short by just that is moved: with the software keyboard open it is even shorter, and on iOS it
 *   begins below the status bar.
 */
internal fun missingHeight(page: Rect, layer: Rect, systemBars: Int): Int {
    val missing = (page.height - layer.height).roundToInt()
    val sameCorner = abs(page.left - layer.left) <= 1f && abs(page.top - layer.top) <= 1f
    return if (sameCorner && missing > 0 && abs(missing - systemBars) <= 1) missing else 0
}

/** Wider than any system bar. If the page is further away from the edge, something else of the app is there. */
private val WidestBar = 64.dp

/**
 * The system bars over a [KuiModalLayer], as far as the page can tell.
 *
 * Up to Android 10, a popup that covers the screen gets no insets, although the bars cover it. The
 * page knows better: either it has insets itself, or it begins and ends at the bars.
 *
 * @param insets those of the page, not of the popup.
 * @param systemBars those of the page without the keyboard.
 */
internal class KuiModalBars(private val insets: WindowInsets, private val systemBars: WindowInsets) : WindowInsets {
    private var page by mutableStateOf<Rect?>(null)
    private var layer by mutableStateOf<Rect?>(null)

    /** How far the layer is to be moved down. See [missingHeight]. */
    var missing by mutableIntStateOf(0)
        private set

    fun placePage(coordinates: LayoutCoordinates) {
        page = coordinates.findRootCoordinates().onScreen()
    }

    /** @param movable whether the layer is moved by [missing]. */
    fun placeLayer(coordinates: LayoutCoordinates, density: Density, movable: Boolean) {
        val now = coordinates.onScreen()
        val page = page
        if (!movable || now == null || page == null) {
            missing = 0
            layer = now
            return
        }
        // Compose does not always report that the window of the popup moved.
        val moved = abs(now.top - page.top - missing) <= 1f
        val start = if (moved) now.translate(0f, -missing.toFloat()) else now
        missing = missingHeight(page, start, systemBars.getTop(density) + systemBars.getBottom(density))
        layer = start.translate(0f, missing.toFloat())
    }

    override fun getLeft(density: Density, layoutDirection: LayoutDirection) =
        density.bar(insets.getLeft(density, layoutDirection)) { page, layer -> page.left - layer.left }

    override fun getTop(density: Density) =
        density.bar(insets.getTop(density)) { page, layer -> page.top - layer.top }

    override fun getRight(density: Density, layoutDirection: LayoutDirection) =
        density.bar(insets.getRight(density, layoutDirection)) { page, layer -> layer.right - page.right }

    override fun getBottom(density: Density) =
        density.bar(insets.getBottom(density)) { page, layer -> layer.bottom - page.bottom }

    private fun Density.bar(inset: Int, distance: (page: Rect, layer: Rect) -> Float): Int {
        val covered = distance(page ?: return 0, layer ?: return 0).roundToInt() + inset
        return if (covered in 0..WidestBar.roundToPx()) covered else 0
    }

    private fun LayoutCoordinates.onScreen(): Rect? =
        positionOnScreen().takeIf { it.isSpecified }?.let { Rect(it, size.toSize()) }
}

/** Those of the outermost layer, for a layer that is opened from another one. */
internal val LocalKuiModalBars = staticCompositionLocalOf<KuiModalBars?> { null }

/** What a panel in a [KuiModalLayer] keeps clear of. Elsewhere the same as `WindowInsets.safeDrawing`. */
@Composable
internal fun kuiModalInsets(): WindowInsets {
    val own = WindowInsets.safeDrawing
    val bars = LocalKuiModalBars.current ?: return own
    return remember(own, bars) { own.union(bars) }
}
