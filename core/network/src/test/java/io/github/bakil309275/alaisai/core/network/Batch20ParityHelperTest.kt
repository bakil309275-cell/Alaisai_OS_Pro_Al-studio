package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.Batch20ParityHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch20ParityHelperTest {

    @Test
    fun inboxKinds_matchWorkerJsAndNormalizeUnknown() {
        assertEquals(listOf("inq", "req", "sub", "post", "bug", "oth"), Batch20ParityHelper.MSG_KINDS)
        assertEquals("inq", Batch20ParityHelper.normalizeInboxKind("inq"))
        assertEquals("oth", Batch20ParityHelper.normalizeInboxKind("unknown_kind"))
        assertEquals("استفسار", Batch20ParityHelper.inboxKindLabel("inq"))
        assertEquals("عطل فني", Batch20ParityHelper.inboxKindLabel("bug"))
        assertEquals("أخرى", Batch20ParityHelper.inboxKindLabel("invalid"))
    }

    @Test
    fun inboxTextValidation_enforcesWorkerBounds() {
        assertFalse(Batch20ParityHelper.isValidInboxText(""))
        assertFalse(Batch20ParityHelper.isValidInboxText("   "))
        assertTrue(Batch20ParityHelper.isValidInboxText("مرحباً"))
        assertTrue(Batch20ParityHelper.isValidInboxText("a".repeat(Batch20ParityHelper.MAX_INBOX_TEXT_LEN)))
        assertFalse(Batch20ParityHelper.isValidInboxText("a".repeat(Batch20ParityHelper.MAX_INBOX_TEXT_LEN + 1)))
    }

    @Test
    fun deviceIdValidation_matchesEcoJsRegex() {
        assertTrue(Batch20ParityHelper.isValidDeviceId("abcDEF_12345-67890"))
        assertTrue(Batch20ParityHelper.isValidDeviceId("a".repeat(16)))
        assertTrue(Batch20ParityHelper.isValidDeviceId("a".repeat(64)))
        assertFalse(Batch20ParityHelper.isValidDeviceId("short_123"))
        assertFalse(Batch20ParityHelper.isValidDeviceId("a".repeat(65)))
        assertFalse(Batch20ParityHelper.isValidDeviceId("bad!char@device#1234"))
    }

    @Test
    fun groupHelpers_validateNameAndInviteRules() {
        assertFalse(Batch20ParityHelper.isValidGroupName("ا"))
        assertTrue(Batch20ParityHelper.isValidGroupName("فريق العمل"))
        assertFalse(Batch20ParityHelper.isValidGroupName("م".repeat(41)))

        val members = setOf(1, 2)
        val pending = setOf(3)
        assertTrue(Batch20ParityHelper.canInviteFriendToGroup(4, members, pending, isOwner = true))
        assertFalse(Batch20ParityHelper.canInviteFriendToGroup(4, members, pending, isOwner = false))
        assertFalse(Batch20ParityHelper.canInviteFriendToGroup(2, members, pending, isOwner = true))
        assertFalse(Batch20ParityHelper.canInviteFriendToGroup(3, members, pending, isOwner = true))
        assertFalse(Batch20ParityHelper.canInviteFriendToGroup(0, members, pending, isOwner = true))

        val fullMembers = (1..200).toSet()
        assertFalse(Batch20ParityHelper.canInviteFriendToGroup(201, fullMembers, emptySet(), isOwner = true))
    }
}
