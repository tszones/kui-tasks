package dev.kui.ui.components.icon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.Dp
import dev.kui.ui.theme.LocalKuiContentColor
import dev.kui.ui.theme.LocalKuiControlSizes

/**
 * Draws an icon in one color.
 *
 * ```
 * KuiButton(onClick = onSearch) {
 *     Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
 *         KuiIcon(KuiIcons.Search, contentDescription = null)
 *         KuiButtonText("Search")
 *     }
 * }
 * ```
 *
 * `kui add icon/search` adds `KuiIcons.Search` to the project. Any other [ImageVector] works too.
 *
 * @param contentDescription what accessibility services read; pass a localized text. Pass null when
 *   a text next to the icon, or the control around it, already says the same.
 * @param size width and height. The default comes from [dev.kui.ui.theme.KuiControlSizes.icon]. It does
 *   not grow with the system font size.
 * @param color the default is the content color of the place the icon is in, for example the color of
 *   the label inside a button. With [Color.Unspecified] the icon keeps its own colors.
 * @param strokeWidth width of every line, on the grid of the icon. Lucide icons are drawn with 2 on a
 *   grid of 24. With null the lines stay as they are.
 */
@Composable
fun KuiIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = LocalKuiControlSizes.current.icon,
    color: Color = LocalKuiContentColor.current,
    strokeWidth: Float? = null,
) {
    Image(
        imageVector = remember(icon, strokeWidth) {
            if (strokeWidth == null) icon else icon.withStrokeWidth(strokeWidth)
        },
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = remember(color) { if (color.isSpecified) ColorFilter.tint(color) else null },
    )
}

private fun ImageVector.withStrokeWidth(width: Float): ImageVector {
    val copy = ImageVector.Builder(
        name = name,
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        tintColor = tintColor,
        tintBlendMode = tintBlendMode,
        autoMirror = autoMirror,
    )
    fun addAll(group: VectorGroup) {
        for (node in group) {
            when (node) {
                is VectorPath -> copy.addPath(
                    pathData = node.pathData,
                    pathFillType = node.pathFillType,
                    name = node.name,
                    fill = node.fill,
                    fillAlpha = node.fillAlpha,
                    stroke = node.stroke,
                    strokeAlpha = node.strokeAlpha,
                    strokeLineWidth = width,
                    strokeLineCap = node.strokeLineCap,
                    strokeLineJoin = node.strokeLineJoin,
                    strokeLineMiter = node.strokeLineMiter,
                    trimPathStart = node.trimPathStart,
                    trimPathEnd = node.trimPathEnd,
                    trimPathOffset = node.trimPathOffset,
                )
                is VectorGroup -> {
                    copy.addGroup(
                        name = node.name,
                        rotate = node.rotation,
                        pivotX = node.pivotX,
                        pivotY = node.pivotY,
                        scaleX = node.scaleX,
                        scaleY = node.scaleY,
                        translationX = node.translationX,
                        translationY = node.translationY,
                        clipPathData = node.clipPathData,
                    )
                    addAll(node)
                    copy.clearGroup()
                }
            }
        }
    }
    addAll(root)
    return copy.build()
}
