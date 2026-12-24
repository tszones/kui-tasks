package dev.kui.ui.components.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The icons of this project. Each one is a file of its own that adds a property here, so only the
 * icons you installed show up when you type `KuiIcons.`
 *
 * ```
 * kui add icon/search icon/chevron-down
 * ```
 */
object KuiIcons

/**
 * Builds an icon from the shapes of an SVG file, with its numbers unchanged:
 *
 * ```
 * val KuiIcons.Search by lazy {
 *     kuiIcon("Search") {
 *         path("m21 21-4.34-4.34")
 *         circle(cx = 11f, cy = 11f, r = 8f)
 *     }
 * }
 * ```
 *
 * @param viewBox the grid the shapes are drawn on, as in the SVG file.
 * @param autoMirror flips the icon in right-to-left layouts, for arrows that mean back or forward.
 */
fun kuiIcon(
    name: String,
    viewBox: String = "0 0 24 24",
    autoMirror: Boolean = false,
    shapes: KuiIconScope.() -> Unit,
): ImageVector {
    val (left, top, width, height) = viewBox.split(' ').map(String::toFloat)
    val vector = ImageVector.Builder(
        name = name,
        // What `Image` uses when it gets no size.
        defaultWidth = (24f * width / height).dp,
        defaultHeight = 24.dp,
        viewportWidth = width,
        viewportHeight = height,
        autoMirror = autoMirror,
    )
    vector.addGroup(translationX = -left, translationY = -top)
    KuiIconScope(vector).shapes()
    return vector.build()
}

/**
 * The shapes of an icon. Unless told otherwise they are outlines with a round pen 2 units wide, like
 * all of Lucide. `KuiIcon` replaces the colors, so an icon in one color can leave them at black.
 */
class KuiIconScope internal constructor(private val vector: ImageVector.Builder) {
    /** [data] is the `d` attribute of an SVG path. */
    fun path(
        data: String,
        fill: Color? = null,
        stroke: Color? = Color.Black,
        strokeWidth: Float = 2f,
        strokeCap: StrokeCap = StrokeCap.Round,
        strokeJoin: StrokeJoin = StrokeJoin.Round,
        fillType: PathFillType = PathFillType.NonZero,
    ) = add(addPathNodes(data), fill, stroke, strokeWidth, strokeCap, strokeJoin, fillType)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, stroke: Color = Color.Black, strokeWidth: Float = 2f) =
        add(nodes { moveTo(x1, y1); lineTo(x2, y2) }, fill = null, stroke, strokeWidth)

    fun circle(
        cx: Float,
        cy: Float,
        r: Float,
        fill: Color? = null,
        stroke: Color? = Color.Black,
        strokeWidth: Float = 2f,
    ) = ellipse(cx, cy, r, r, fill, stroke, strokeWidth)

    fun ellipse(
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        fill: Color? = null,
        stroke: Color? = Color.Black,
        strokeWidth: Float = 2f,
    ) {
        val shape = nodes {
            moveTo(cx + rx, cy)
            arcTo(rx, ry, 0f, isMoreThanHalf = false, isPositiveArc = true, cx - rx, cy)
            arcTo(rx, ry, 0f, isMoreThanHalf = false, isPositiveArc = true, cx + rx, cy)
            close()
        }
        add(shape, fill, stroke, strokeWidth)
    }

    /** [radius] rounds the corners: `rx` and `ry` in SVG. */
    fun rect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        radius: Float = 0f,
        fill: Color? = null,
        stroke: Color? = Color.Black,
        strokeWidth: Float = 2f,
    ) {
        val r = minOf(radius, width / 2, height / 2)
        val shape = nodes {
            moveTo(x + r, y)
            horizontalLineToRelative(width - 2 * r)
            if (r > 0f) arcToRelative(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, r, r)
            verticalLineToRelative(height - 2 * r)
            if (r > 0f) arcToRelative(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, -r, r)
            horizontalLineToRelative(2 * r - width)
            if (r > 0f) arcToRelative(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, -r, -r)
            verticalLineToRelative(2 * r - height)
            if (r > 0f) arcToRelative(r, r, 0f, isMoreThanHalf = false, isPositiveArc = true, r, -r)
            close()
        }
        add(shape, fill, stroke, strokeWidth)
    }

    private fun nodes(build: PathBuilder.() -> Unit): List<PathNode> = PathBuilder().apply(build).nodes

    private fun add(
        nodes: List<PathNode>,
        fill: Color?,
        stroke: Color?,
        strokeWidth: Float,
        strokeCap: StrokeCap = StrokeCap.Round,
        strokeJoin: StrokeJoin = StrokeJoin.Round,
        fillType: PathFillType = PathFillType.NonZero,
    ) {
        vector.addPath(
            pathData = nodes,
            pathFillType = fillType,
            fill = fill?.let(::SolidColor),
            stroke = stroke?.let(::SolidColor),
            strokeLineWidth = if (stroke == null) 0f else strokeWidth,
            strokeLineCap = strokeCap,
            strokeLineJoin = strokeJoin,
        )
    }
}
