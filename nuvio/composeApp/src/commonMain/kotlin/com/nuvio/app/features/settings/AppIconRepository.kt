package com.nuvio.app.features.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class AppIconSettingsState(
    val selected: AppIconOption = AppIconOption.ORIGINAL,
)

internal object AppIconRepository {
    private val _state = MutableStateFlow(AppIconSettingsState())
    val state: StateFlow<AppIconSettingsState> = _state.asStateFlow()

    fun ensureLoaded() = Unit

    suspend fun select(icon: AppIconOption) = Unit

    fun clearFailure() = Unit
}
