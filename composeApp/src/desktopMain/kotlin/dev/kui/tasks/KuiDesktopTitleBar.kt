package dev.kui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.kui.ui.components.button.KuiButton
import dev.kui.ui.components.button.KuiButtonSize
import dev.kui.ui.components.button.KuiButtonVariant
import dev.kui.ui.components.icon.KuiIcon
import dev.kui.ui.components.icon.KuiIcons
import dev.kui.ui.components.icon.X
import dev.kui.ui.components.icon.kuiIcon
import dev.kui.ui.components.separator.KuiSeparator
import dev.kui.ui.components.text.KuiText
import dev.kui.ui.components.text.KuiTextVariant
import dev.kui.ui.theme.LocalKuiColors
import java.awt.MouseInfo
import java.awt.Point

private val MinimizeGlyph: ImageVector by lazy {
    kuiIcon("KuiWindowMinimize") {
        line(5f, 12f, 19f, 12f)
    }
}

private val MaximizeGlyph: ImageVector by lazy {
    kuiIcon("KuiWindowMaximize") {
        rect(5f, 5f, 14f, 14f)
    }
}

private val RestoreGlyph: ImageVector by lazy {
    kuiIcon("KuiWindowRestore") {
        rect(4f, 8f, 12f, 12f)
        path("M8 8V4h12v12h-4")
    }
}

/**
 * Undecorated desktop window title bar drawn with Kui tokens.
 *
 * The free space moves the window, double-click maximizes or restores it, and the three buttons
 * use [KuiButton] so hover, focus, and theming match the rest of the app.
 */
@Composable
internal fun KuiDesktopTitleBar(
    window: ComposeWindow,
    title: String,
    maximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalKuiColors.current
    val currentMaximized by rememberUpdatedState(maximized)
    val currentToggleMaximize by rememberUpdatedState(onToggleMaximize)

    val dragModifier = Modifier
        .pointerInput(window) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (currentMaximized) return@awaitEachGesture
                val startPointer = MouseInfo.getPointerInfo()?.location?.let(::Point) ?: return@awaitEachGesture
                val startWindow = window.location
                drag(down.id) { change ->
                    change.consume()
                    val pointer = MouseInfo.getPointerInfo()?.location ?: return@drag
                    window.location = Point(
                        startWindow.x + pointer.x - startPointer.x,
                        startWindow.y + pointer.y - startPointer.y,
                    )
                }
            }
        }
        .pointerInput(window) {
            detectTapGestures(onDoubleTap = { currentToggleMaximize() })
        }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(colors.background),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(dragModifier)
                    .padding(start = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                KuiText(
                    text = title,
                    variant = KuiTextVariant.Label,
                    color = colors.foreground,
                )
            }
            Row(
                modifier = Modifier.padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WindowButton(MinimizeGlyph, "最小化", onMinimize)
                WindowButton(
                    icon = if (maximized) RestoreGlyph else MaximizeGlyph,
                    description = if (maximized) "还原" else "最大化",
                    onClick = onToggleMaximize,
                )
                WindowButton(KuiIcons.X, "关闭", onClose)
            }
        }
        KuiSeparator()
    }
}

@Composable
private fun WindowButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    KuiButton(
        onClick = onClick,
        size = KuiButtonSize.Icon,
        variant = KuiButtonVariant.Ghost,
    ) {
        KuiIcon(icon, contentDescription = description, size = 14.dp)
    }
}
