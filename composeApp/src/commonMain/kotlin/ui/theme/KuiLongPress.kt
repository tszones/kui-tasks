package dev.kui.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

private object LongPressKey

/** Tells a parent that opens something on a long press whether the finger is on a child that needs the press itself. */
internal class KuiLongPressState {
    var isTaken = false
        internal set
}

/**
 * Keeps a long press for what is inside, for example to select text. A context menu around it then
 * does not open. The text fields of Kui have it already.
 *
 * @param rightButton keeps the right mouse button as well. Set it for a text field: on most platforms
 *   it takes that button itself, but not on iOS.
 */
fun Modifier.kuiKeepsLongPress(rightButton: Boolean = false): Modifier = this then LongPressElement(null, rightButton)

/** Fills in [state] when a finger goes down, before the `Main` pass reaches this modifier. */
internal fun Modifier.kuiLongPressParent(state: KuiLongPressState): Modifier =
    this then LongPressElement(state, rightButton = false)

private data class LongPressElement(
    val state: KuiLongPressState?,
    val rightButton: Boolean,
) : ModifierNodeElement<LongPressNode>() {
    override fun create() = LongPressNode(state, rightButton)

    override fun update(node: LongPressNode) {
        node.state = state
        node.rightButton = rightButton
    }

    override fun InspectorInfo.inspectableProperties() {
        name = if (state == null) "kuiKeepsLongPress" else "kuiLongPressParent"
        properties["rightButton"] = rightButton
    }
}

private class LongPressNode(
    var state: KuiLongPressState?,
    var rightButton: Boolean,
) : Modifier.Node(), PointerInputModifierNode, TraversableNode {
    override val traverseKey: Any get() = LongPressKey

    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
        if (pointerEvent.changes.none { it.changedToDownIgnoreConsumed() }) return
        when (pass) {
            // From the outside in.
            PointerEventPass.Initial -> state?.isTaken = false
            // From the inside out. A parent with a menu takes the press from the menus around it, too.
            PointerEventPass.Main -> {
                traverseAncestors(LongPressKey) {
                    (it as LongPressNode).state?.isTaken = true
                    true
                }
                if (rightButton && pointerEvent.buttons.isSecondaryPressed) pointerEvent.changes.forEach { it.consume() }
            }
            PointerEventPass.Final -> Unit
        }
    }

    override fun onCancelPointerInput() = Unit
}
