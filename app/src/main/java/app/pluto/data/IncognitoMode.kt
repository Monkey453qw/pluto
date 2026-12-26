package app.pluto.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local privacy switch. It deliberately has no disk backing: a process restart starts OFF.
 */
object IncognitoMode {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun toggle(): Boolean {
        val next = !_enabled.value
        _enabled.value = next
        return next
    }

    /** Used by deterministic unit tests; production UI uses [toggle]. */
    internal fun setForTest(value: Boolean) {
        _enabled.value = value
    }
}
