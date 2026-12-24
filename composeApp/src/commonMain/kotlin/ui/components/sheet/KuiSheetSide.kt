package dev.kui.ui.components.sheet

/** The edge of the window a [KuiSheet] comes from. */
enum class KuiSheetSide {
    /** [End] in a window at least 600dp wide, and [Bottom] in a narrower one, such as on a phone. */
    Auto,

    /** Left, or right where text is read from right to left. */
    Start,

    /** Right, or left where text is read from right to left. */
    End,
    Top,
    Bottom,
}
