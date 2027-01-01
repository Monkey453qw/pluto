package app.pluto.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvContentStateTest {
    @Test fun transitionsFromLoadingToEmptyErrorAndOfflinePreserveActions() {
        var retries = 0
        val retry: () -> Unit = { retries++ }

        val loading: TvContentState = TvContentState.Loading
        assertTrue(loading is TvContentState.Loading)

        val empty = TvContentState.Empty(message = "Nothing here yet.", actionLabel = "Try again", onAction = retry)
        assertEquals("Nothing here yet.", empty.message)
        assertEquals("Try again", empty.actionLabel)
        empty.onAction?.invoke()
        assertEquals(1, retries)

        val error = errorToTvContentState("Request timed out. Try again.", retry)
        assertTrue(error is TvContentState.Error)
        (error as TvContentState.Error).onRetry()
        assertEquals(2, retries)

        val offline = errorToTvContentState("You're offline. Check your connection.", retry)
        assertTrue(offline is TvContentState.Offline)
        (offline as TvContentState.Offline).onRetry()
        assertEquals(3, retries)
    }

    @Test fun offlineClassifierHandlesCaseAndAlternatePhrasing() {
        val retry = {}
        assertTrue(errorToTvContentState("OFFLINE mode active", retry) is TvContentState.Offline)
        assertTrue(errorToTvContentState("Please check your connection", retry) is TvContentState.Offline)
        assertTrue(errorToTvContentState("HTTP 500 server error", retry) is TvContentState.Error)
    }
}
