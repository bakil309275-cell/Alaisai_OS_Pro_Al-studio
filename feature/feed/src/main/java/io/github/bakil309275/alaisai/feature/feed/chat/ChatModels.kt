package io.github.bakil309275.alaisai.feature.feed.chat

import io.github.bakil309275.alaisai.core.network.model.DmFileDto
import io.github.bakil309275.alaisai.core.network.model.DmMessageDto
import io.github.bakil309275.alaisai.core.network.model.DmThreadResponse
import io.github.bakil309275.alaisai.core.network.model.PublicUserDto
import io.github.bakil309275.alaisai.core.network.model.PulseResponse

/**
 * Pure-JVM chat domain state and validation matching `src/chat.js`:
 * - Presence heartbeat interval: 25s (`PULSE_INTERVAL_MS`).
 * - Privacy toggle: hiding your online status hides others' status from you as well.
 * - DM polling: 1.5s while actively typing, 2.8s idle (`POLL_TYPING_MS`, `POLL_IDLE_MS`).
 * - Messages capped at 1,000 characters; voice clips capped at 4 MB / 120s.
 * - Retention notice: server deletes conversations after 90 days.
 * - Live audio/video calls are intentionally omitted (require a TURN relay server).
 * - Does NOT depend on or fabricate the missing `push.js` module.
 */
enum class ChatTypingState(val wireValue: Int) {
    IDLE(0),
    TYPING(1),
    RECORDING_VOICE(2),
    ;

    companion object {
        fun fromWire(value: Int): ChatTypingState =
            entries.firstOrNull { it.wireValue == value } ?: IDLE
    }
}

data class ChatFriendRow(
    val user: PublicUserDto,
    val isOnline: Boolean,
    val lastSeenAtMs: Long,
    val unreadCount: Int,
)

data class ChatVoiceDraft(
    val accumulatedMs: Long = 0L,
    val segmentStartedAtMs: Long = 0L,
    val isPaused: Boolean = false,
    val isRecording: Boolean = false,
) {
    fun elapsedMs(nowMs: Long): Long {
        if (!isRecording) return accumulatedMs
        return accumulatedMs + if (isPaused) 0L else (nowMs - segmentStartedAtMs).coerceAtLeast(0L)
    }

    fun elapsedSeconds(nowMs: Long): Int = (elapsedMs(nowMs) / 1_000L).toInt()

    fun pause(nowMs: Long): ChatVoiceDraft {
        if (!isRecording || isPaused) return this
        return copy(
            accumulatedMs = accumulatedMs + (nowMs - segmentStartedAtMs).coerceAtLeast(0L),
            isPaused = true,
        )
    }

    fun resume(nowMs: Long): ChatVoiceDraft {
        if (!isRecording || !isPaused) return this
        return copy(
            segmentStartedAtMs = nowMs,
            isPaused = false,
        )
    }
}

data class ChatMessageItem(
    val id: Int,
    val fromUserId: Int,
    val isMine: Boolean,
    val text: String,
    val timestampMs: Long,
    val voiceAttachment: DmFileDto? = null,
    val isReadByPeer: Boolean = false,
    val isPending: Boolean = false,
)

data class ChatUiState(
    val currentUserId: Int = 0,
    val friends: List<PublicUserDto> = emptyList(),
    val onlineIds: Set<Int> = emptySet(),
    val seenByUserId: Map<Int, Long> = emptyMap(),
    val unreadByUserId: Map<Int, Int> = emptyMap(),
    val hidePresence: Boolean = false,
    val activeFriend: PublicUserDto? = null,
    val messages: List<ChatMessageItem> = emptyList(),
    val lastMessageId: Int = 0,
    val readUpToId: Int = 0,
    val peerOnline: Boolean = false,
    val peerLastSeenAtMs: Long = 0L,
    val peerTypingState: ChatTypingState = ChatTypingState.IDLE,
    val selfTypingState: ChatTypingState = ChatTypingState.IDLE,
    val isLoading: Boolean = false,
    val isOffline: Boolean = false,
    val errorMessage: String? = null,
    val newMessageAlertCount: Int = 0,
) {
    val totalUnread: Int
        get() = unreadByUserId.values.sum()

    val onlineCount: Int
        get() = friends.count { it.id in onlineIds }

    val sortedFriends: List<ChatFriendRow>
        get() = friends
            .map { friend ->
                ChatFriendRow(
                    user = friend,
                    isOnline = friend.id in onlineIds,
                    lastSeenAtMs = seenByUserId[friend.id] ?: 0L,
                    unreadCount = unreadByUserId[friend.id] ?: 0,
                )
            }
            .sortedWith(
                compareByDescending<ChatFriendRow> { it.isOnline }
                    .thenByDescending { it.unreadCount }
                    .thenBy { it.user.name },
            )
}

object ChatPolicy {
    const val PULSE_INTERVAL_MS = 25_000L
    const val POLL_TYPING_MS = 1_500L
    const val POLL_IDLE_MS = 2_800L
    const val MAX_MESSAGE_CHARS = 1_000
    const val MAX_VOICE_BYTES = 4L * 1024L * 1024L
    const val MAX_VOICE_SECONDS = 120
    const val MIN_VOICE_SECONDS = 1
    const val RETENTION_DAYS = 90

    fun validateTextMessage(rawText: String): String? {
        val clean = rawText.trim()
        if (clean.isEmpty()) return "الرسالة فارغة"
        if (clean.length > MAX_MESSAGE_CHARS) return "الرسالة تتجاوز الحد المسموح (1000 حرف)"
        return null
    }

    fun validateVoiceClip(sizeBytes: Long, durationSeconds: Int): String? {
        if (durationSeconds < MIN_VOICE_SECONDS) return "المقطع قصير جداً"
        if (durationSeconds > MAX_VOICE_SECONDS) return "المقطع أطول من الحد (120 ثانية)"
        if (sizeBytes <= 0L) return "ملف الصوت فارغ"
        if (sizeBytes > MAX_VOICE_BYTES) return "المقطع كبير (الحد 4 م.ب)"
        return null
    }

    fun pollDelayMs(selfTyping: ChatTypingState): Long =
        if (selfTyping != ChatTypingState.IDLE) POLL_TYPING_MS else POLL_IDLE_MS

    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return "$mins:${secs.toString().padStart(2, '0')}"
    }

    fun statusLabel(
        peerTyping: ChatTypingState,
        peerOnline: Boolean,
        peerLastSeenAtMs: Long,
    ): String = when {
        peerTyping == ChatTypingState.RECORDING_VOICE -> "يسجّل مقطعاً صوتياً…"
        peerTyping == ChatTypingState.TYPING -> "يكتب الآن…"
        peerOnline -> "متصل الآن"
        peerLastSeenAtMs > 0L -> "غير متصل"
        else -> ""
    }
}

/**
 * Pure state reducer mirroring `Chat` mutations in `src/chat.js`.
 */
object ChatStateReducer {

    fun applyPulse(current: ChatUiState, pulse: PulseResponse): ChatUiState {
        val prevUnread = current.totalUnread
        val seen = pulse.seen.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
        val unread = pulse.unread.entries.mapNotNull { (k, v) ->
            k.toIntOrNull()?.takeIf { v > 0 }?.let { it to v }
        }.toMap()
        val nextUnread = unread.values.sum()
        val inActiveThread = current.activeFriend != null
        val alertDelta = if (!inActiveThread && nextUnread > prevUnread) (nextUnread - prevUnread) else 0
        return current.copy(
            onlineIds = pulse.online.toSet(),
            seenByUserId = seen,
            unreadByUserId = unread,
            hidePresence = pulse.hide,
            isOffline = false,
            errorMessage = null,
            newMessageAlertCount = current.newMessageAlertCount + alertDelta,
        )
    }

    fun applyThread(current: ChatUiState, response: DmThreadResponse): ChatUiState {
        val existingById = current.messages
            .filterNot { it.isPending }
            .associateBy { it.id }
            .toMutableMap()

        var maxId = current.lastMessageId
        for (dto: DmMessageDto in response.msgs) {
            val item = ChatMessageItem(
                id = dto.id,
                fromUserId = dto.from,
                isMine = dto.from == current.currentUserId,
                text = dto.text,
                timestampMs = dto.ts,
                voiceAttachment = dto.f,
                isReadByPeer = dto.from == current.currentUserId && dto.id <= response.readUpTo,
                isPending = false,
            )
            existingById[dto.id] = item
            if (dto.id > maxId) maxId = dto.id
        }

        val updated = existingById.values
            .sortedBy { it.id }
            .map { msg ->
                if (msg.isMine) msg.copy(isReadByPeer = msg.id <= response.readUpTo) else msg
            }

        return current.copy(
            messages = updated,
            lastMessageId = maxId,
            readUpToId = response.readUpTo,
            peerOnline = response.online,
            peerLastSeenAtMs = response.seen,
            peerTypingState = ChatTypingState.fromWire(response.typing),
            isOffline = false,
            errorMessage = null,
        )
    }

    fun removeMessage(current: ChatUiState, messageId: Int): ChatUiState =
        current.copy(messages = current.messages.filterNot { it.id == messageId })
}
