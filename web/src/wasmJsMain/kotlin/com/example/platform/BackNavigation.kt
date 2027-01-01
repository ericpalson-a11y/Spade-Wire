package com.example.platform

import kotlinx.browser.window

/**
 * Sends the browser's Back button to the screen on top, as Android does, so that pressing it
 * in a battle asks before quitting instead of leaving the page.
 */
object BackNavigation {
    internal val handlers = mutableListOf<() -> Unit>()

    fun install() {
        window.history.pushState(null, "", null)
        window.addEventListener("popstate") {
            val handler = handlers.lastOrNull()
            if (handler == null) {
                window.history.back()
            } else {
                window.history.pushState(null, "", null)
                handler()
            }
        }
    }
}
