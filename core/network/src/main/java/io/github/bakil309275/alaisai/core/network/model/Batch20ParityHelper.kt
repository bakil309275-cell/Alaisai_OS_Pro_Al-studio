package io.github.bakil309275.alaisai.core.network.model

/**
 * Pure, unit-testable parity helpers for Batch #20:
 * - Private Groups (`worker.js` lines 1560–1588)
 * - Support / Contact Inbox (`worker.js` lines 1775, 1878–1891)
 * - Test Devices (`eco.js` lines 216–226)
 */
object Batch20ParityHelper {

    val MSG_KINDS: List<String> = listOf("inq", "req", "sub", "post", "bug", "oth")

    const val MAX_GROUP_NAME_LEN = 40
    const val MAX_GROUP_DESCR_LEN = 200
    const val MAX_GROUP_MEMBERS = 200
    const val MAX_INBOX_NAME_LEN = 60
    const val MAX_INBOX_PHONE_LEN = 25
    const val MAX_INBOX_SUBJECT_LEN = 100
    const val MAX_INBOX_TEXT_LEN = 4000

    private val DEVICE_ID_RE = Regex("^[A-Za-z0-9_-]{16,64}$")

    fun normalizeInboxKind(kind: String): String =
        if (kind in MSG_KINDS) kind else "oth"

    fun inboxKindLabel(kind: String): String = when (normalizeInboxKind(kind)) {
        "inq" -> "استفسار"
        "req" -> "طلب"
        "sub" -> "اشتراك"
        "post" -> "بلاغ منشور"
        "bug" -> "عطل فني"
        else -> "أخرى"
    }

    fun isValidInboxText(text: String): Boolean {
        val clean = text.trim()
        return clean.isNotEmpty() && clean.length <= MAX_INBOX_TEXT_LEN
    }

    fun isValidDeviceId(did: String): Boolean =
        DEVICE_ID_RE.matches(did.trim())

    fun isValidGroupName(name: String): Boolean {
        val clean = name.trim()
        return clean.length in 2..MAX_GROUP_NAME_LEN
    }

    fun canInviteFriendToGroup(
        friendId: Int,
        memberIds: Set<Int>,
        pendingIds: Set<Int>,
        isOwner: Boolean,
    ): Boolean {
        if (!isOwner || friendId <= 0) return false
        if (memberIds.size + pendingIds.size >= MAX_GROUP_MEMBERS) return false
        return friendId !in memberIds && friendId !in pendingIds
    }
}
