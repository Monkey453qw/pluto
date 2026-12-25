package app.pluto.ui.player

/** Remembers the window's own brightness once, then restores it when fullscreen ends or the controls leave. */
internal class WindowBrightness {
    private var original: Float? = null

    fun set(window: android.view.Window, value: Float) {
        if (original == null) original = window.attributes.screenBrightness
        val attrs = window.attributes
        attrs.screenBrightness = value
        window.attributes = attrs
    }

    fun restore(window: android.view.Window) {
        val back = original ?: return
        original = null
        val attrs = window.attributes
        attrs.screenBrightness = back
        window.attributes = attrs
    }
}
