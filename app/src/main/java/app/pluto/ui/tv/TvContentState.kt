package app.pluto.ui.tv

sealed interface TvContentState {
    data object Loading : TvContentState

    data class Empty(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null,
    ) : TvContentState

    data class Error(
        val message: String,
        val onRetry: () -> Unit,
    ) : TvContentState

    data class Offline(
        val message: String,
        val onRetry: () -> Unit,
    ) : TvContentState
}
