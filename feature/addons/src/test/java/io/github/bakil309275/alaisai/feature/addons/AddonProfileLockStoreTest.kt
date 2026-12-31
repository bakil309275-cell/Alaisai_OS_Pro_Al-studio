package io.github.bakil309275.alaisai.feature.addons

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AddonProfileLockStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pinLock_setVerifyRejectAndNeverStoresPlaintext() = runTest {
        var now = 1_000_000L
        val store = AddonProfileLockStore(tempFolder.newFolder(), nowMs = { now })

        assertFalse(store.isLockEnabled("biz"))
        assertEquals(AddonPinVerifyOutcome.NotLocked, store.verifyPin("biz", "1234"))

        // Reject short or mismatched PIN
        assertNotNull(store.setPin("biz", "12", "12", iterations = 1_000))
        assertNotNull(store.setPin("biz", "2468", "9999", iterations = 1_000))

        // Valid PIN
        assertNull(store.setPin("biz", "4829", "4829", iterations = 1_000))
        assertTrue(store.isLockEnabled("biz"))

        // Never plaintext on disk
        val raw = store.lockFile("biz").readText(Charsets.UTF_8)
        assertFalse(raw.contains("4829"))

        // Wrong PIN rejected
        val wrong = store.verifyPin("biz", "0000")
        assertTrue(wrong is AddonPinVerifyOutcome.WrongPin)
        assertEquals(1, (wrong as AddonPinVerifyOutcome.WrongPin).failedAttempts)

        // Matching PIN unlocks and resets failures
        assertEquals(AddonPinVerifyOutcome.Unlocked, store.verifyPin("biz", "4829"))
        assertEquals(0, store.loadLockRecord("biz").failedAttempts)

        // Clear lock
        assertTrue(store.clearLock("biz"))
        assertFalse(store.isLockEnabled("biz"))
    }

    @Test
    fun pinLock_exponentialBackoffAfterFiveFailuresAndResetsAfterExpiry() = runTest {
        var now = 10_000L
        val store = AddonProfileLockStore(tempFolder.newFolder(), nowMs = { now })
        assertNull(store.setPin("lawyer", "9090", "9090", iterations = 1_000))

        repeat(4) { idx ->
            val out = store.verifyPin("lawyer", "1111") as AddonPinVerifyOutcome.WrongPin
            assertEquals(idx + 1, out.failedAttempts)
            assertEquals(0L, out.remainingLockSeconds)
        }

        // 5th failure triggers 30s lockout
        val fifth = store.verifyPin("lawyer", "1111") as AddonPinVerifyOutcome.WrongPin
        assertEquals(5, fifth.failedAttempts)
        assertEquals(30L, fifth.remainingLockSeconds)

        // Even correct PIN is blocked while locked out
        val blocked = store.verifyPin("lawyer", "9090")
        assertTrue(blocked is AddonPinVerifyOutcome.LockedOut)

        // Advance past 30s -> 6th failure triggers 60s lockout
        now += 31_000L
        val sixth = store.verifyPin("lawyer", "1111") as AddonPinVerifyOutcome.WrongPin
        assertEquals(6, sixth.failedAttempts)
        assertEquals(60L, sixth.remainingLockSeconds)

        // Advance past 60s -> correct PIN unlocks cleanly
        now += 61_000L
        assertEquals(AddonPinVerifyOutcome.Unlocked, store.verifyPin("lawyer", "9090"))
        assertEquals(0L, store.remainingLockSeconds("lawyer"))
    }

    @Test
    fun profile_savesAtomicallyAndValidatesImagesAndSplash() {
        val store = AddonProfileLockStore(tempFolder.newFolder())
        val validAvatar = "data:image/jpeg;base64,AAAA"
        val validSplash = "data:image/png;base64,BBBB"

        val saved = store.saveProfile(
            "إدارة الأعمال",
            AddonLocalProfile(
                displayName = "متجر النور",
                tagline = "مواد بناء",
                bio = "خدمة سريعة",
                avatarDataUrl = validAvatar,
                splashDataUrl = validSplash,
                splashEnabled = true,
                splashMode = AddonLocalProfile.SPLASH_MODE_FIRST,
                phones = listOf(AddonContactEntry("777123456", "واتساب")),
                emails = listOf(AddonContactEntry("info@example.com", "العمل")),
                country = "اليمن",
                governorate = "صنعاء",
                mapUrl = "https://maps.google.com/?q=15.3,44.2",
            ),
        )
        assertTrue(saved)

        val loaded = store.loadProfile("إدارة الأعمال")
        assertEquals("متجر النور", loaded.displayName)
        assertEquals(validAvatar, loaded.avatarDataUrl)
        assertEquals("اليمن، صنعاء", loaded.formatAddress())
        assertTrue(AddonProfileLockStore.shouldShowSplashOnOpen(loaded))

        val afterSeen = store.markSplashSeen("إدارة الأعمال")
        assertFalse(AddonProfileLockStore.shouldShowSplashOnOpen(afterSeen))

        val everyMode = afterSeen.copy(splashMode = AddonLocalProfile.SPLASH_MODE_EVERY)
        assertTrue(AddonProfileLockStore.shouldShowSplashOnOpen(everyMode))

        val card = loaded.buildBusinessCardText("Fallback")
        assertTrue(card.contains("*متجر النور*"))
        assertTrue(card.contains("777123456"))
        assertTrue(card.contains("اليمن، صنعاء"))
    }

    @Test
    fun validationHelpers_rejectUnsafeDataUrlsAndAvoidUnicodeKeyCollisions() {
        assertTrue(AddonProfileLockStore.isValidAvatarDataUrl(""))
        assertTrue(AddonProfileLockStore.isValidAvatarDataUrl("data:image/jpeg;base64,abc"))
        assertFalse(AddonProfileLockStore.isValidAvatarDataUrl("data:text/html;base64,abc"))
        assertFalse(AddonProfileLockStore.isValidAvatarDataUrl("javascript:alert(1)"))
        assertFalse(
            AddonProfileLockStore.isValidAvatarDataUrl(
                "data:image/jpeg;base64," + "a".repeat(AddonProfileLockStore.MAX_AVATAR_DATA_URL_CHARS),
            ),
        )

        val k1 = AddonProfileLockStore.sanitizeSafeKey("إدارة الأعمال")
        val k2 = AddonProfileLockStore.sanitizeSafeKey("الخدمات الزراعية")
        assertNotEquals(k1, k2)

        assertEquals(
            "&lt;script&gt;&quot;x&quot;&#39;y&#39;&amp;",
            AddonProfileLockStore.safeHtmlEscape("<script>\"x\"'y'&"),
        )
        assertEquals("م", AddonProfileLockStore.avatarInitial("  متجر النور"))
        assertEquals("5 ك.ب", AddonProfileLockStore.formatStorageSize(5000))
    }

    @Test
    fun listLockedAddonKeys_returnsOnlyEnabledValidLocks() = runTest {
        val store = AddonProfileLockStore(tempFolder.newFolder())
        assertNull(store.setPin("biz", "1234", "1234", iterations = 1_000))
        assertNull(store.setPin("med", "5678", "5678", iterations = 1_000))
        store.clearLock("med")

        val keys = store.listLockedAddonKeys()
        assertEquals(setOf(AddonProfileLockStore.sanitizeSafeKey("biz")), keys)
    }

    @Test
    fun sanitizeSafeKey_preventsPunctuationWhitespaceAndLengthCollisions() {
        // Pure safe ASCII keys remain clean and unchanged for backwards compatibility.
        assertEquals("biz", AddonProfileLockStore.sanitizeSafeKey("biz"))
        assertEquals("med_v2-beta", AddonProfileLockStore.sanitizeSafeKey("med_v2-beta"))

        val distinctPairs = listOf(
            "my-app!" to "my-app?",
            "a b" to "a_b",
            "shop/1" to "shop:1",
            ("x".repeat(64) + "A") to ("x".repeat(64) + "B"),
            "متجر-1" to "متجر-2",
        )
        for ((a, b) in distinctPairs) {
            assertNotEquals(
                "Expected unique storage keys for '$a' vs '$b'",
                AddonProfileLockStore.sanitizeSafeKey(a),
                AddonProfileLockStore.sanitizeSafeKey(b),
            )
        }
    }

    @Test
    fun lockout_resistsWallClockTamperingAndPersistsAcrossRestart() = runTest {
        val dir = tempFolder.newFolder()
        var wall = 1_000_000_000L
        var elapsed = 50_000L
        val store = AddonProfileLockStore(
            rootDir = dir,
            nowMs = { wall },
            elapsedMs = { elapsed },
        )
        assertNull(store.setPin("biz", "2468", "2468", iterations = 1_000))
        repeat(AddonProfileLockStore.LOCKOUT_THRESHOLD) {
            val out = store.verifyPin("biz", "0000")
            assertTrue(out is AddonPinVerifyOutcome.WrongPin)
        }
        assertTrue(store.remainingLockSeconds("biz") >= AddonProfileLockStore.LOCKOUT_BASE_SECONDS)

        // Attempt to bypass lockout by jumping wall clock far into the future.
        wall += 86_400_000L
        val afterForwardJump = store.verifyPin("biz", "2468")
        assertTrue("Forward wall-clock jump must NOT bypass active monotonic lockout", afterForwardJump is AddonPinVerifyOutcome.LockedOut)

        // Re-open store (simulates process restart without monotonic elapsed clock) and roll wall clock back.
        val restartedStore = AddonProfileLockStore(
            rootDir = dir,
            nowMs = { 900_000_000L }, // earlier than lockedAtWallMs
            elapsedMs = null,
        )
        val afterRollback = restartedStore.verifyPin("biz", "2468")
        assertTrue("Wall-clock rollback after restart must keep lockout active", afterRollback is AddonPinVerifyOutcome.LockedOut)

        // Once monotonic time genuinely passes lockout window, unlock succeeds.
        elapsed += (AddonProfileLockStore.LOCKOUT_BASE_SECONDS + 1L) * 1000L
        val unlocked = store.verifyPin("biz", "2468")
        assertEquals(AddonPinVerifyOutcome.Unlocked, unlocked)
    }
}
