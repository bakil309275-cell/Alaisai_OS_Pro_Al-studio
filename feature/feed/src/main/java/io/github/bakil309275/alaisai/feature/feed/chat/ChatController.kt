package io.github.bakil309275.alaisai.feature.feed.chat

import io.github.bakil309275.alaisai.core.network.api.AlaisaiApi
import io.github.bakil309275.alaisai.core.network.model.AlaisaiErrorFormatter
import io.github.bakil309275.alaisai.core.network.model.DmSendRequest
import io.github.bakil309275.alaisai.core.network.model.DmSendResponse
import io.github.bakil309275.alaisai.core.network.model.DmThreadResponse
import io.github.bakil309275.alaisai.core.network.model.FriendsResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.core.network.model.PulseRequest
import io.github.bakil309275.alaisai.core.network.model.PulseResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Transport abstraction bound strictly to verified routes already present in `AlaisaiApi.kt`
 * (`v1/friends`, `v1/pulse`, `v1/dm`). Does not assume or fabricate `push.js`.
 */
interface ChatTransport {
    suspend fun getFriends(): FriendsResponse
    suspend fun pulse(hide: Boolean? = null): PulseResponse
    suspend fun getThread(friendId: Int, afterId: Int, typingWire: Int): DmThreadResponse
    suspend fun sendMessage(request: DmSendRequest): DmSendResponse
    suspend fun deleteMessage(messageId: Int): Boolean
}

class AlaisaiApiChatTransport(
    private val api: AlaisaiApi,
) : ChatTransport {
    override suspend fun getFriends(): FriendsResponse = api.getFriends()

    override suspend fun pulse(hide: Boolean?): PulseResponse =
        api.pulse(PulseRequest(hide = hide))

    override suspend fun getThread(friendId: Int, afterId: Int, typingWire: Int): DmThreadResponse =
        api.getDmThread(friendId = friendId, afterId = afterId, typing = typingWire)

    override suspend fun sendMessage(request: DmSendRequest): DmSendResponse =
        api.sendDm(request)

    override suspend fun deleteMessage(messageId: Int): Boolean =
        api.deleteDm(messageId).ok
}

class ChatController(
    private val transport: ChatTransport,
    currentUserId: Int,
) {
    private val _state = MutableStateFlow(ChatUiState(currentUserId = currentUserId))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var tempMessageSeq = -1

    suspend fun loadFriends(): Boolean {
        _state.update { it.copy(isLoading = true, errorMessage = null) }
        return try {
            val response = transport.getFriends()
            _state.update { it.copy(friends = response.friends, isLoading = false, isOffline = false) }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isLoading = false,
                    errorMessage = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تحميل قائمة الأصدقاء"),
                )
            }
            false
        }
    }

    suspend fun pulse(hide: Boolean? = null): Boolean {
        return try {
            val response = transport.pulse(hide = hide)
            _state.update { ChatStateReducer.applyPulse(it, response) }
            true
        } catch (_: Throwable) {
            _state.update { it.copy(isOffline = true) }
            false
        }
    }

    suspend fun toggleHidePresence(hide: Boolean): Boolean {
        val previous = _state.value.hidePresence
        _state.update { it.copy(hidePresence = hide) }
        val ok = pulse(hide = hide)
        if (!ok) {
            _state.update { it.copy(hidePresence = previous, errorMessage = "تعذّر تحديث الخصوصية") }
        }
        return ok
    }

    fun openConversation(friend: PublicUserDto) {
        _state.update { current ->
            val unread = current.unreadByUserId.toMutableMap().apply { remove(friend.id) }
            current.copy(
                activeFriend = friend,
                messages = emptyList(),
                lastMessageId = 0,
                readUpToId = 0,
                peerTypingState = ChatTypingState.IDLE,
                selfTypingState = ChatTypingState.IDLE,
                unreadByUserId = unread,
                newMessageAlertCount = 0,
                errorMessage = null,
            )
        }
    }

    fun closeConversation() {
        _state.update {
            it.copy(
                activeFriend = null,
                messages = emptyList(),
                lastMessageId = 0,
                readUpToId = 0,
                peerTypingState = ChatTypingState.IDLE,
                selfTypingState = ChatTypingState.IDLE,
            )
        }
    }

    fun updateSelfTyping(typing: ChatTypingState) {
        _state.update { it.copy(selfTypingState = typing) }
    }

    suspend fun pollActiveConversation(): Boolean {
        val snapshot = _state.value
        val friend = snapshot.activeFriend ?: return false
        return try {
            val response = transport.getThread(
                friendId = friend.id,
                afterId = snapshot.lastMessageId,
                typingWire = snapshot.selfTypingState.wireValue,
            )
            _state.update { current ->
                if (current.activeFriend?.id != friend.id) {
                    current
                } else {
                    ChatStateReducer.applyThread(current, response)
                }
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(errorMessage = AlaisaiErrorFormatter.formatThrowable(t, "تعذّر تحديث المحادثة"))
            }
            false
        }
    }

    suspend fun sendText(rawText: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val friend = _state.value.activeFriend ?: return false
        val issue = ChatPolicy.validateTextMessage(rawText)
        if (issue != null) {
            _state.update { it.copy(errorMessage = issue) }
            return false
        }
        val text = rawText.trim()
        val tempId = tempMessageSeq--
        val pending = ChatMessageItem(
            id = tempId,
            fromUserId = _state.value.currentUserId,
            isMine = true,
            text = text,
            timestampMs = nowMs,
            isPending = true,
        )
        _state.update {
            it.copy(
                messages = it.messages + pending,
                selfTypingState = ChatTypingState.IDLE,
                errorMessage = null,
            )
        }
        return try {
            val response = transport.sendMessage(DmSendRequest(to = friend.id, text = text))
            if (!response.ok) {
                _state.update {
                    it.copy(
                        messages = it.messages.filterNot { m -> m.id == tempId },
                        errorMessage = "تعذّر إرسال الرسالة",
                    )
                }
                return false
            }
            pollActiveConversation()
            true
        } catch (_: Throwable) {
            _state.update {
                it.copy(
                    messages = it.messages.filterNot { m -> m.id == tempId },
                    isOffline = true,
                    errorMessage = "لا اتصال بالإنترنت؛ أعد المحاولة عند عودته",
                )
            }
            false
        }
    }

    suspend fun sendVoiceClip(fileId: String, durationSeconds: Int, sizeBytes: Long): Boolean {
        val friend = _state.value.activeFriend ?: return false
        val issue = ChatPolicy.validateVoiceClip(sizeBytes = sizeBytes, durationSeconds = durationSeconds)
        if (issue != null) {
            _state.update { it.copy(errorMessage = issue) }
            return false
        }
        return try {
            val response = transport.sendMessage(
                DmSendRequest(
                    to = friend.id,
                    text = "",
                    fid = fileId.trim(),
                    dur = durationSeconds,
                ),
            )
            if (!response.ok) {
                _state.update { it.copy(errorMessage = "تعذّر إرسال المقطع الصوتي") }
                return false
            }
            pollActiveConversation()
            true
        } catch (_: Throwable) {
            _state.update { it.copy(errorMessage = "تعذّر إرسال المقطع الصوتي") }
            false
        }
    }

    suspend fun deleteMessage(messageId: Int): Boolean {
        return try {
            val ok = transport.deleteMessage(messageId)
            if (ok) {
                _state.update { ChatStateReducer.removeMessage(it, messageId) }
            } else {
                _state.update { it.copy(errorMessage = "تعذّر حذف الرسالة") }
            }
            ok
        } catch (_: Throwable) {
            _state.update { it.copy(errorMessage = "تعذّر حذف الرسالة") }
            false
        }
    }
}
