package io.github.bakil309275.alaisai.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class SafeImageDecoderTest {

    @Test
    fun computeInSampleSize_handlesLargeImagesAndExtremeAspectRatios() {
        // Invalid or tiny dimensions fall back cleanly to 1.
        assertEquals(1, SafeImageDecoder.computeInSampleSize(0, 1000, 256))
        assertEquals(1, SafeImageDecoder.computeInSampleSize(100, -1, 256))
        assertEquals(1, SafeImageDecoder.computeInSampleSize(256, 256, 256))

        // 8000x6000 (48MP) image targeting 256px avatar MUST be heavily downsampled.
        val avatarSample = SafeImageDecoder.computeInSampleSize(8000, 6000, 256)
        assertTrue("Expected heavy downsampling for 8000x6000 avatar, got $avatarSample", avatarSample >= 16)
        assertTrue((8000L / avatarSample) * (6000L / avatarSample) <= SafeImageDecoder.MAX_DECODED_PIXELS)

        // 4032x3024 (12MP) camera photo targeting 900px splash stays crisp yet bounded.
        val splashSample = SafeImageDecoder.computeInSampleSize(4032, 3024, 900)
        assertTrue("Expected sample >= 2 for 12MP splash, got $splashSample", splashSample >= 2)
        assertTrue((4032L / splashSample) * (3024L / splashSample) <= SafeImageDecoder.MAX_DECODED_PIXELS)

        // Panorama (20000x1000 = 20MP) must still be bounded below pixel cap.
        val panoSample = SafeImageDecoder.computeInSampleSize(20_000, 1_000, 900)
        assertTrue("Expected sample >= 4 for 20MP panorama, got $panoSample", panoSample >= 4)
        assertTrue((20_000L / panoSample) * (1_000L / panoSample) <= SafeImageDecoder.MAX_DECODED_PIXELS)
    }

    @Test
    fun readBoundedBytes_stopsImmediatelyWhenExceedingLimit() {
        val exact = ByteArray(1024) { (it % 251).toByte() }
        val ok = SafeImageDecoder.readBoundedBytes(ByteArrayInputStream(exact), 1024)
        assertNotNull(ok)
        assertArrayEquals(exact, ok)

        var bytesDelivered = 0
        val infiniteStream = object : InputStream() {
            override fun read(): Int {
                bytesDelivered++
                return 0x41
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val chunk = minOf(len, 8192)
                for (i in 0 until chunk) b[off + i] = 0x41
                bytesDelivered += chunk
                return chunk
            }
        }
        val rejected = SafeImageDecoder.readBoundedBytes(infiniteStream, 10 * 1024)
        assertNull(rejected)
        // Confirm stream aborted early instead of reading gigabytes into RAM.
        assertTrue("Stream should stop shortly past cap, read=$bytesDelivered", bytesDelivered <= 32 * 1024)
    }

    @Test
    fun readPrefixBytes_truncatesLargeTextWithoutLoadingFullStream() {
        val small = "hello".toByteArray(Charsets.UTF_8)
        val (sBytes, sTrunc) = SafeImageDecoder.readPrefixBytes(ByteArrayInputStream(small), 64)
        assertArrayEquals(small, sBytes)
        assertFalse(sTrunc)

        val large = ByteArray(50_000) { 'x'.code.toByte() }
        val (lBytes, lTrunc) = SafeImageDecoder.readPrefixBytes(ByteArrayInputStream(large), 128)
        assertEquals(128, lBytes.size)
        assertTrue(lTrunc)
    }
}
