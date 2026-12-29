package io.github.bakil309275.alaisai.core.network

import io.github.bakil309275.alaisai.core.network.model.SafeUrlHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeUrlHelperTest {

    @Test
    fun isSafeHttpsUrl_allowsCleanHttpsAndBlocksUnsafeSchemesOrSpoofing() {
        assertTrue(SafeUrlHelper.isSafeHttpsUrl("https://alaisai.example.com/path?a=1"))
        assertTrue(SafeUrlHelper.isSafeHttpsUrl("  https://cdn.example.com/video.mp4  "))

        assertFalse(SafeUrlHelper.isSafeHttpsUrl(""))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("   "))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("http://alaisai.example.com/insecure"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("file:///etc/passwd"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("content://media/external/images/1"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("https://trusted.example.com@evil.example.com/"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("https://example.com/\ninjected"))
        assertFalse(SafeUrlHelper.isSafeHttpsUrl("https://example.com/" + "a".repeat(2050)))
    }

    @Test
    fun isSafeWebUrl_allowsHttpAndHttpsOnlyAndBlocksSpoofing() {
        assertTrue(SafeUrlHelper.isSafeWebUrl("https://example.com"))
        assertTrue(SafeUrlHelper.isSafeWebUrl("http://example.com/page"))

        assertFalse(SafeUrlHelper.isSafeWebUrl("javascript:void(0)"))
        assertFalse(SafeUrlHelper.isSafeWebUrl("file:///sdcard/secret"))
        assertFalse(SafeUrlHelper.isSafeWebUrl("content://settings/system"))
        assertFalse(SafeUrlHelper.isSafeWebUrl("https://user:pass@example.com"))
        assertFalse(SafeUrlHelper.isSafeWebUrl("https://example.com/\r\nheader"))
        assertFalse(SafeUrlHelper.isSafeWebUrl("mailto:test@example.com"))
    }

    @Test
    fun isSafeExternalShareUrl_allowsHttpsAndMailtoOnly() {
        assertTrue(SafeUrlHelper.isSafeExternalShareUrl("https://wa.me/?text=hello"))
        assertTrue(SafeUrlHelper.isSafeExternalShareUrl("mailto:?subject=Alaisai&body=Link"))
        assertTrue(SafeUrlHelper.isSafeExternalShareUrl("MAILTO:user@example.com"))

        assertFalse(SafeUrlHelper.isSafeExternalShareUrl("http://wa.me/?text=hello"))
        assertFalse(SafeUrlHelper.isSafeExternalShareUrl("javascript:alert(1)"))
        assertFalse(SafeUrlHelper.isSafeExternalShareUrl("file:///data/data/app"))
        assertFalse(SafeUrlHelper.isSafeExternalShareUrl("mailto:bad@example.com\nX-Inject:1"))
        assertFalse(SafeUrlHelper.isSafeExternalShareUrl(""))
    }

    @Test
    fun sanitizeTelNumber_stripsInjectionCharsAndCapsLength() {
        assertEquals("+967770123456", SafeUrlHelper.sanitizeTelNumber("+967 770-123-456".replace("-", "")))
        assertEquals("+967-770*12#", SafeUrlHelper.sanitizeTelNumber("+967-770*12#;tel:?&abc"))
        assertEquals("*123#", SafeUrlHelper.sanitizeTelNumber("*123#"))
        assertEquals("", SafeUrlHelper.sanitizeTelNumber("javascript:alert(1)"))
        assertEquals("", SafeUrlHelper.sanitizeTelNumber("https://evil.example/12345"))
        assertEquals("", SafeUrlHelper.sanitizeTelNumber("12"))
        assertEquals(24, SafeUrlHelper.sanitizeTelNumber("1".repeat(40)).length)
    }
}
