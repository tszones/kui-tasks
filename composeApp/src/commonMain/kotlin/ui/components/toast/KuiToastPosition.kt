package dev.kui.ui.components.toast

/** Where in the window a [KuiToaster] shows its toasts. */
enum class KuiToastPosition {
    /** [BottomEnd] in a window at least 600dp wide, and [BottomCenter] in a narrower one, such as on a phone. */
    Auto,
    TopStart,
    TopCenter,
    TopEnd,
    BottomStart,
    BottomCenter,
    BottomEnd,
}
