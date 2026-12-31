package io.github.bakil309275.alaisai.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Memory-safe image and bounded stream helpers preventing OOM when decoding
 * high-resolution photos or reading user-selected files via Android SAF.
 */
object SafeImageDecoder {
    const val DEFAULT_MAX_STREAM_BYTES = 25 * 1024 * 1024
    const val MAX_DECODED_PIXELS = 4_000_000L

    /**
     * Computes a power-of-two `inSampleSize` so the decoded bitmap never greatly exceeds
     * [maxTargetPx] on its longest edge or [maxDecodedPixels] total pixels.
     */
    fun computeInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        maxTargetPx: Int,
        maxDecodedPixels: Long = MAX_DECODED_PIXELS,
    ): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxTargetPx <= 0) return 1
        val safeMaxPixels = maxDecodedPixels.coerceAtLeast(maxTargetPx.toLong())
        var sample = 1
        // Halve while BOTH dimensions can still satisfy target or while total pixel count is excessive.
        while (true) {
            val curW = max(1, srcWidth / sample)
            val curH = max(1, srcHeight / sample)
            val curPixels = curW.toLong() * curH.toLong()
            val nextW = srcWidth / (sample * 2)
            val nextH = srcHeight / (sample * 2)
            val canHalveForTarget = max(nextW, nextH) >= maxTargetPx && min(nextW, nextH) >= 1
            val mustHalveForPixels = curPixels > safeMaxPixels && sample < 64
            if ((canHalveForTarget && max(curW, curH) > maxTargetPx * 2) || mustHalveForPixels) {
                sample *= 2
                if (sample >= 64) break
            } else {
                break
            }
        }
        return sample
    }

    /**
     * Reads up to [maxBytes] from [inputStream] in 8 KB chunks.
     * Returns `null` immediately once the stream exceeds [maxBytes], avoiding full buffering in RAM.
     */
    fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray? {
        if (maxBytes < 0) return null
        val out = ByteArrayOutputStream(min(maxBytes, 16 * 1024).coerceAtLeast(0))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Reads up to [maxPreviewBytes] bytes from [inputStream] and reports whether more data remained.
     */
    fun readPrefixBytes(inputStream: InputStream, maxPreviewBytes: Int): Pair<ByteArray, Boolean> {
        val cap = maxPreviewBytes.coerceAtLeast(0)
        val out = ByteArrayOutputStream(min(cap, 16 * 1024))
        val buffer = ByteArray(8 * 1024)
        var total = 0
        var truncated = false
        while (total < cap) {
            val toRead = min(buffer.size, cap - total)
            val read = inputStream.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        if (total >= cap) {
            val extra = inputStream.read()
            if (extra != -1) truncated = true
        }
        return out.toByteArray() to truncated
    }

    /**
     * Two-pass downsampled bitmap decoder reading strictly through [ContentResolver.openInputStream].
     * Never calls `readBytes()` on the raw image stream.
     */
    fun decodeSampledBitmapFromUri(
        context: Context,
        uri: Uri,
        maxTargetPx: Int,
        maxStreamBytes: Int = DEFAULT_MAX_STREAM_BYTES,
    ): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(LimitedInputStream(stream, maxStreamBytes), null, bounds)
                true
            } ?: false
        }.getOrDefault(false)
        if (!boundsOk || bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            maxTargetPx = maxTargetPx,
        )
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(LimitedInputStream(stream, maxStreamBytes), null, opts)
            }
        }.getOrNull()
    }

    private class LimitedInputStream(
        private val delegate: InputStream,
        private val maxBytes: Int,
    ) : InputStream() {
        private var readBytes = 0L

        override fun read(): Int {
            if (readBytes >= maxBytes) throw java.io.IOException("image-stream-too-large")
            val b = delegate.read()
            if (b != -1) readBytes++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (readBytes >= maxBytes) throw java.io.IOException("image-stream-too-large")
            val allowed = min(len.toLong(), maxBytes - readBytes).toInt()
            val n = delegate.read(b, off, allowed)
            if (n > 0) readBytes += n
            return n
        }

        override fun close() {
            delegate.close()
        }
    }
}
