package app.pluto.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class FullscreenSwipeDecisionTest {

    private val width = 400f

    @Test
    fun upwardCentreSwipeOpensShelf() {
        assertEquals(
            FullscreenSwipeAction.OPEN_NEXT,
            fullscreenSwipeAction(
                dragY = -120f,
                velocityY = -700f,
                startX = 200f,
                width = width,
                sideSwipes = true,
                shelfOpen = false,
            ),
        )
    }

    @Test
    fun downwardCentreSwipeExitsFullscreenWhenShelfIsClosed() {
        assertEquals(
            FullscreenSwipeAction.EXIT_FULLSCREEN,
            fullscreenSwipeAction(
                dragY = 100f,
                velocityY = 500f,
                startX = 200f,
                width = width,
                sideSwipes = true,
                shelfOpen = false,
            ),
        )
    }

    @Test
    fun enabledSideSwipesReserveLeftAndRightEdges() {
        val left = fullscreenSwipeAction(
            dragY = -140f,
            velocityY = -1_200f,
            startX = 80f,
            width = width,
            sideSwipes = true,
            shelfOpen = false,
        )
        val right = fullscreenSwipeAction(
            dragY = 140f,
            velocityY = 1_200f,
            startX = 320f,
            width = width,
            sideSwipes = true,
            shelfOpen = false,
        )

        assertEquals(FullscreenSwipeAction.NONE, left)
        assertEquals(FullscreenSwipeAction.NONE, right)
    }

    @Test
    fun disabledSideSwipesAllowShelfAndExitAcrossTheWholePicture() {
        val leftUp = fullscreenSwipeAction(
            dragY = -100f,
            velocityY = -500f,
            startX = 20f,
            width = width,
            sideSwipes = false,
            shelfOpen = false,
        )
        val rightDown = fullscreenSwipeAction(
            dragY = 100f,
            velocityY = 500f,
            startX = 380f,
            width = width,
            sideSwipes = false,
            shelfOpen = false,
        )

        assertEquals(FullscreenSwipeAction.OPEN_NEXT, leftUp)
        assertEquals(FullscreenSwipeAction.EXIT_FULLSCREEN, rightDown)
    }

    @Test
    fun fastShortFlickStillOpensShelf() {
        assertEquals(
            FullscreenSwipeAction.OPEN_NEXT,
            fullscreenSwipeAction(
                dragY = -20f,
                velocityY = -1_300f,
                startX = 200f,
                width = width,
                sideSwipes = true,
                shelfOpen = false,
            ),
        )
    }

    @Test
    fun shortSlowMovementDoesNothing() {
        assertEquals(
            FullscreenSwipeAction.NONE,
            fullscreenSwipeAction(
                dragY = -24f,
                velocityY = -100f,
                startX = 200f,
                width = width,
                sideSwipes = false,
                shelfOpen = false,
            ),
        )
    }

    @Test
    fun downwardSwipeClosesOpenShelfInsteadOfExitingFullscreen() {
        assertEquals(
            FullscreenSwipeAction.CLOSE_NEXT,
            fullscreenSwipeAction(
                dragY = 110f,
                velocityY = 400f,
                startX = 200f,
                width = width,
                sideSwipes = false,
                shelfOpen = true,
            ),
        )
    }

    @Test
    fun shelfStateChangesOnlyForOpenCloseAndExitActions() {
        assertEquals(
            true,
            nextShelfAfterSwipe(
                currentlyOpen = false,
                action = FullscreenSwipeAction.OPEN_NEXT,
            ),
        )

        assertEquals(
            false,
            nextShelfAfterSwipe(
                currentlyOpen = true,
                action = FullscreenSwipeAction.CLOSE_NEXT,
            ),
        )

        assertEquals(
            false,
            nextShelfAfterSwipe(
                currentlyOpen = true,
                action = FullscreenSwipeAction.EXIT_FULLSCREEN,
            ),
        )

        assertEquals(
            true,
            nextShelfAfterSwipe(
                currentlyOpen = true,
                action = FullscreenSwipeAction.NONE,
            ),
        )
    }
}
