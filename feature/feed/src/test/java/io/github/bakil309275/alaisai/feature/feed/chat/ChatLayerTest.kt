package io.github.bakil309275.alaisai.feature.feed.chat

import io.github.bakil309275.alaisai.core.network.model.DmFileDto
import io.github.bakil309275.alaisai.core.network.model.DmMessageDto
import io.github.bakil309275.alaisai.core.network.model.DmSendRequest
import io.github.bakil309275.alaisai.core.network.model.DmSendResponse
import io.github.bakil309275.alaisai.core.network.model.DmThreadResponse
import io.github.bakil309275.alaisai.core.network.model.FriendsResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.core.network.model.PulseResponse
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLayerTest {

    private class FakeChatTransport : ChatTransport {
        var friendsList: List<PublicUserDto> = emptyList()
        var pulseResponse = PulseResponse()
        var threadResponse = DmThreadResponse()
        var sendOk = true
        var failPulse = false
        var lastSendRequest: DmSendRequest? = null
        var deletedIds = mutableListOf<Int>()

        override suspend fun getFriends(): FriendsResponse = FriendsResponse(friends = friendsList)

        override suspend fun pulse(hide: Boolean?): PulseResponse {
            if (failPulse) throw RuntimeException("offline")
            return pulseResponse.copy(hide = hide ?: pulseResponse.hide)
        }

        override suspend fun getThread(friendId: Int, afterId: Int, typingWire: Int): DmThreadResponse =
            threadResponse

        override suspend fun sendMessage(request: DmSendRequest): DmSendResponse {
            lastSendRequest = request
            return DmSendResponse(ok = sendOk, id = 101)
        }

        override suspend fun deleteMessage(messageId: Int): Boolean {
            deletedIds.add(messageId)
            return true
        }
    }

    @Test
    fun pulseSortsOnlineAndUnreadFriendsAndTracksPrivacyToggle() = runTest {
        val transport = FakeChatTransport().apply {
            friendsList = listOf(
                PublicUserDto(id = 1, name = "خالد"),
                PublicUserDto(id = 2, name = "أحمد"),
                PublicUserDto(id = 3, name = "سارة"),
            )
            pulseResponse = PulseResponse(
                hide = false,
                online = listOf(3),
                seen = mapOf("1" to 1000L, "2" to 2000L),
                unread = mapOf("2" to 4, "3" to 1),
            )
        }
        val controller = ChatController(transport, currentUserId = 99)
        assertTrue(controller.loadFriends())
        assertTrue(controller.pulse())

        val st = controller.state.value
        assertEquals(1, st.onlineCount)
        assertEquals(5, st.totalUnread)
        assertEquals(5, st.newMessageAlertCount)
        assertEquals(listOf(3, 2, 1), st.sortedFriends.map { it.user.id })

        // Hide presence rollback when offline
        transport.failPulse = true
        assertFalse(controller.toggleHidePresence(true))
        assertFalse(controller.state.value.hidePresence)

        // Hide presence succeeds when online
        transport.failPulse = false
        assertTrue(controller.toggleHidePresence(true))
        assertTrue(controller.state.value.hidePresence)
    }

    @Test
    fun conversationSendPollReadReceiptAndDeleteFlow() = runTest {
        val peer = PublicUserDto(id = 7, name = "منى")
        val transport = FakeChatTransport().apply {
            threadResponse = DmThreadResponse(
                msgs = listOf(
                    DmMessageDto(id = 10, from = 99, text = "مرحباً", ts = 1000L),
                    DmMessageDto(
                        id = 11,
                        from = 7,
                        text = "",
                        ts = 2000L,
                        f = DmFileDto(id = "v_1", type = "audio/webm", size = 12_000L, dur = 65),
                    ),
                ),
                online = true,
                typing = ChatTypingState.TYPING.wireValue,
                readUpTo = 10,
            )
        }
        val controller = ChatController(transport, currentUserId = 99)
        controller.openConversation(peer)
        assertTrue(controller.sendText("  مرحباً  "))
        assertEquals("مرحباً", transport.lastSendRequest?.text)

        val st = controller.state.value
        assertEquals(2, st.messages.size)
        assertTrue(st.messages[0].isMine)
        assertTrue(st.messages[0].isReadByPeer)
        assertEquals(ChatTypingState.TYPING, st.peerTypingState)
        assertEquals("1:05", ChatPolicy.formatDuration(65))

        // Delete removes message from state
        assertTrue(controller.deleteMessage(10))
        assertEquals(listOf(10), transport.deletedIds)
        assertEquals(listOf(11), controller.state.value.messages.map { it.id })
    }

    @Test
    fun validatesMessageAndVoiceClipLimitsAndPauseResumeDuration() {
        assertNotNull(ChatPolicy.validateTextMessage("   "))
        assertNotNull(ChatPolicy.validateTextMessage("a".repeat(ChatPolicy.MAX_MESSAGE_CHARS + 1)))
        assertNull(ChatPolicy.validateTextMessage("رسالة صالحة"))

        assertNotNull(ChatPolicy.validateVoiceClip(sizeBytes = 1000L, durationSeconds = 0))
        assertNotNull(ChatPolicy.validateVoiceClip(sizeBytes = 1000L, durationSeconds = 121))
        assertNotNull(ChatPolicy.validateVoiceClip(sizeBytes = ChatPolicy.MAX_VOICE_BYTES + 1, durationSeconds = 10))
        assertNull(ChatPolicy.validateVoiceClip(sizeBytes = 50_000L, durationSeconds = 15))

        // Pause excludes paused time from elapsed duration (matching `recMs` in `src/chat.js`)
        val started = ChatVoiceDraft(segmentStartedAtMs = 1_000L, isRecording = true)
        val paused = started.pause(nowMs = 4_000L) // 3s recorded
        assertEquals(3_000L, paused.elapsedMs(nowMs = 20_000L))
        val resumed = paused.resume(nowMs = 20_000L)
        assertEquals(5_000L, resumed.elapsedMs(nowMs = 22_000L)) // 3s + 2s = 5s
        assertEquals(5, resumed.elapsedSeconds(nowMs = 22_000L))
    }
}
