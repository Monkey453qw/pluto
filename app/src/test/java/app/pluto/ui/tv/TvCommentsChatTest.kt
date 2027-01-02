package app.pluto.ui.tv

import app.pluto.core.model.ChatMessage
import app.pluto.core.model.Comment
import app.pluto.ui.player.LiveChatState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvCommentsChatTest {
    @Test fun commentActionsAndOptimisticLikeWorkCorrectly() {
        val plain = Comment(id = "c1", author = "Ada", text = "Nice")
        assertFalse(TvCommentsLogic.canToggleLike(plain))
        assertFalse(TvCommentsLogic.canExpandReplies(plain))
        assertEquals(TvCommentRowAction.NONE, TvCommentsLogic.resolveOkAction(plain))

        val likeable = plain.copy(likes = "10", likeToken = "like-1", unlikeToken = "unlike-1")
        assertTrue(TvCommentsLogic.canToggleLike(likeable))
        assertEquals(TvCommentRowAction.TOGGLE_LIKE, TvCommentsLogic.resolveOkAction(likeable))
        val liked = TvCommentsLogic.optimisticLike(likeable)
        assertTrue(liked.liked)
        assertEquals("11", liked.likes)
        val rolledBack = TvCommentsLogic.optimisticLike(liked)
        assertFalse(rolledBack.liked)
        assertEquals("10", rolledBack.likes)

        val threaded = likeable.copy(replyCount = 3, repliesToken = "rep-1")
        assertTrue(TvCommentsLogic.canExpandReplies(threaded))
        assertEquals(TvCommentRowAction.TOGGLE_REPLIES, TvCommentsLogic.resolveOkAction(threaded))
    }

    @Test fun commentBadgePrioritizesPinnedThenCreatorThenArtist() {
        val base = Comment(id = "c1", author = "Ada", text = "Hi")
        assertNull(TvCommentsLogic.badgeLabel(base))
        assertEquals("Artist", TvCommentsLogic.badgeLabel(base.copy(isArtist = true)))
        assertEquals("Creator", TvCommentsLogic.badgeLabel(base.copy(isCreator = true, isArtist = true)))
        assertEquals("Pinned", TvCommentsLogic.badgeLabel(base.copy(pinned = true, isCreator = true)))
    }

    @Test fun liveChatDisplayOrdersNewestAtBottomAndChecksPolling() {
        val newest = ChatMessage(id = "m2", author = "B", text = "Later")
        val older = ChatMessage(id = "m1", author = "A", text = "First")
        assertEquals(listOf("m1", "m2"), TvLiveChatLogic.displayMessages(listOf(newest, older)).map { it.id })

        assertTrue(TvLiveChatLogic.shouldPoll(panelOpen = true, isLive = true, chatToken = "tok"))
        assertFalse(TvLiveChatLogic.shouldPoll(panelOpen = false, isLive = true, chatToken = "tok"))
        assertFalse(TvLiveChatLogic.shouldPoll(panelOpen = true, isLive = false, chatToken = "tok"))
        assertFalse(TvLiveChatLogic.shouldPoll(panelOpen = true, isLive = true, chatToken = "  "))
    }

    @Test fun liveChatRoleAndStatusStatesMatchPlaybackState() {
        assertEquals("Owner", TvLiveChatLogic.roleLabel(ChatMessage(id = "1", author = "O", isOwner = true)))
        assertEquals("Moderator", TvLiveChatLogic.roleLabel(ChatMessage(id = "2", author = "M", isModerator = true)))
        assertEquals("Member", TvLiveChatLogic.roleLabel(ChatMessage(id = "3", author = "S", isMember = true)))
        assertNull(TvLiveChatLogic.roleLabel(ChatMessage(id = "4", author = "U")))

        val off = TvLiveChatLogic.statusState(isLive = false, chatToken = null, state = LiveChatState(), onRetry = {})
        assertTrue(off is TvContentState.Empty)
        assertEquals("Chat is off", (off as TvContentState.Empty).message)

        val loading = TvLiveChatLogic.statusState(isLive = true, chatToken = "t", state = LiveChatState(loading = true), onRetry = {})
        assertTrue(loading is TvContentState.Loading)

        val failed = TvLiveChatLogic.statusState(isLive = true, chatToken = "t", state = LiveChatState(loading = false, failed = true), onRetry = {})
        assertTrue(failed is TvContentState.Error)

        val ended = TvLiveChatLogic.statusState(isLive = true, chatToken = "t", state = LiveChatState(loading = false, over = true), onRetry = {})
        assertEquals("This live chat has ended.", (ended as TvContentState.Empty).message)

        val active = TvLiveChatLogic.statusState(
            isLive = true,
            chatToken = "t",
            state = LiveChatState(messages = listOf(ChatMessage(id = "m1", author = "A", text = "Hi")), loading = false),
            onRetry = {},
        )
        assertNull(active)
    }

    @Test fun liveChatAutoScrollAndPanelsWorkCorrectly() {
        assertFalse(TvLiveChatLogic.shouldAutoScrollBottom(atBottom = true, previousLastId = null, nextLastId = null))
        assertTrue(TvLiveChatLogic.shouldAutoScrollBottom(atBottom = false, previousLastId = null, nextLastId = "m1"))
        assertTrue(TvLiveChatLogic.shouldAutoScrollBottom(atBottom = true, previousLastId = "m1", nextLastId = "m2"))
        assertFalse(TvLiveChatLogic.shouldAutoScrollBottom(atBottom = false, previousLastId = "m1", nextLastId = "m2"))

        val panels = TvPlayerExtrasLogic.availablePanels(
            hasAudioChoices = false,
            hasChapters = false,
            hasRelated = false,
            hasComments = true,
            hasLiveChat = true,
        )
        assertTrue(TvPlayerPanel.COMMENTS in panels)
        assertTrue(TvPlayerPanel.CHAT in panels)
        assertTrue(TvPlayerPanel.COMMENTS.staysOpen)
        assertTrue(TvPlayerPanel.CHAT.staysOpen)
        assertFalse(TvPlayerPanel.QUALITY.staysOpen)
    }

    @Test fun liveChatStopsPollingAndShowsChatOffWhenVideoEnds() {
        assertTrue(TvLiveChatLogic.shouldPoll(panelOpen = true, isLive = true, chatToken = "tok", ended = false))
        assertFalse(TvLiveChatLogic.shouldPoll(panelOpen = true, isLive = true, chatToken = "tok", ended = true))

        val loadedState = LiveChatState(
            messages = listOf(ChatMessage(id = "m1", author = "A", text = "Hello")),
            loading = false,
            failed = false,
            over = false,
        )
        assertNull(TvLiveChatLogic.statusState(isLive = true, chatToken = "tok", state = loadedState, onRetry = {}, ended = false))

        val endedState = TvLiveChatLogic.statusState(isLive = true, chatToken = "tok", state = loadedState, onRetry = {}, ended = true)
        assertTrue(endedState is TvContentState.Empty)
        assertEquals("Chat is off", (endedState as TvContentState.Empty).message)
    }
}
