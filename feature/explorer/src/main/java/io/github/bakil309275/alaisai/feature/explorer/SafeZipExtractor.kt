package io.github.bakil309275.alaisai.feature.explorer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ExtractedZipEntry(
    val path: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ExtractedZipEntry) return false
        return path == other.path && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * path.hashCode() + bytes.contentHashCode()
}

/**
 * Local ZIP extractor matching `src/unzip.js` with strict Zip Slip and zip-bomb defenses:
 * - Rejects `..`, leading `/`, `\`, drive prefixes, and encoded traversal (`%2e`, `%2f`, `%5c`)
 * - Counts **actual decompressed bytes mid-stream** (never trusts archive header `size`)
 * - Enforces `maxFiles`, `maxEntryBytes`, and `maxTotalBytes`
 */
object SafeZipExtractor {
    const val MAX_FILES = 6_000
    const val MAX_ENTRY_BYTES = 150L * 1024L * 1024L
    const val MAX_TOTAL_BYTES = 400L * 1024L * 1024L
    const val MAX_IN_MEMORY_ENTRY_BYTES = 16L * 1024L * 1024L
    const val MAX_IN_MEMORY_TOTAL_BYTES = 48L * 1024L * 1024L
    const val MAX_COMPRESSION_RATIO = 100L
    const val RATIO_CHECK_MIN_BYTES = 1024L * 1024L
    private const val BUFFER_BYTES = 16 * 1024

    /**
     * `ZipInputStream` reports `entry.compressedSize == -1` for entries written with a data descriptor
     * (the common streaming case), which would silently disable the ratio guard. This wrapper counts the
     * raw compressed bytes actually consumed so the guard works for every archive.
     */
    private class CountingInputStream(source: InputStream) : FilterInputStream(source) {
        var count: Long = 0L
            private set

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) count++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) count += n.toLong()
            return n
        }

        override fun skip(n: Long): Long {
            val skipped = super.skip(n)
            if (skipped > 0) count += skipped
            return skipped
        }
    }

    private fun effectiveCompressedSize(entryCompressedSize: Long, counter: CountingInputStream, startCount: Long): Long =
        if (entryCompressedSize > 0L) entryCompressedSize else (counter.count - startCount).coerceAtLeast(1L)

    private fun checkCompressionRatio(compressedSize: Long, entryBytes: Long, path: String) {
        if (compressedSize > 0L && entryBytes >= RATIO_CHECK_MIN_BYTES) {
            if (entryBytes / compressedSize > MAX_COMPRESSION_RATIO) {
                throw ExplorerException("zip_bomb", "نسبة ضغط مشبوهة داخل الأرشيف: $path")
            }
        }
    }

    fun readEntries(
        inputStream: InputStream,
        maxFiles: Int = MAX_FILES,
        maxEntryBytes: Long = MAX_IN_MEMORY_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_IN_MEMORY_TOTAL_BYTES,
        isCancelled: () -> Boolean = { false },
        onProgress: (extractedCount: Int) -> Unit = {},
    ): List<ExtractedZipEntry> {
        val results = mutableListOf<ExtractedZipEntry>()
        var totalBytes = 0L
        var fileCount = 0
        val buffer = ByteArray(BUFFER_BYTES)

        val counter = CountingInputStream(inputStream)
        ZipInputStream(counter).use { zis ->
            while (true) {
                if (isCancelled()) {
                    throw ExplorerException("zip_cancelled", "تم إلغاء فك الضغط")
                }
                val entry = zis.nextEntry ?: break
                val normalized = entry.name.replace('\\', '/')
                if (normalized.endsWith("/")) {
                    zis.closeEntry()
                    continue
                }
                if (entry.name.contains('\\') || !ExplorerPathGuard.isSafeRelativePath(normalized)) {
                    throw ExplorerException("zip_slip", "مسار غير آمن داخل الملف: ${entry.name}")
                }
                if (ExplorerPathGuard.shouldSkip(normalized)) {
                    zis.closeEntry()
                    continue
                }
                fileCount++
                if (fileCount > maxFiles) {
                    throw ExplorerException("zip_too_many_files", "عدد الملفات كبير جداً (الحد $maxFiles)")
                }

                val out = ByteArrayOutputStream()
                var entryBytes = 0L
                val startCount = counter.count
                val declaredCompressed = entry.compressedSize
                while (true) {
                    if (isCancelled()) {
                        throw ExplorerException("zip_cancelled", "تم إلغاء فك الضغط")
                    }
                    val read = zis.read(buffer)
                    if (read <= 0) break
                    entryBytes += read.toLong()
                    totalBytes += read.toLong()
                    if (entryBytes > maxEntryBytes) {
                        throw ExplorerException("zip_entry_too_large", "ملف أكبر من الحد المسموح: $normalized")
                    }
                    if (totalBytes > maxTotalBytes) {
                        throw ExplorerException("zip_bomb", "حجم المحتوى بعد الفك يتجاوز الحد الأقصى")
                    }
                    checkCompressionRatio(effectiveCompressedSize(declaredCompressed, counter, startCount), entryBytes, normalized)
                    out.write(buffer, 0, read)
                }
                zis.closeEntry()
                results.add(ExtractedZipEntry(path = normalized, bytes = out.toByteArray()))
                onProgress(results.size)
            }
        }
        return results
    }

    fun extractToDirectory(
        inputStream: InputStream,
        destDir: File,
        maxFiles: Int = MAX_FILES,
        maxEntryBytes: Long = MAX_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_BYTES,
        isCancelled: () -> Boolean = { false },
    ): List<File> {
        val canonicalRoot = destDir.canonicalFile
        if (!canonicalRoot.exists()) canonicalRoot.mkdirs()
        val rootPrefix = canonicalRoot.path + File.separator

        val created = mutableListOf<File>()
        val buffer = ByteArray(BUFFER_BYTES)
        var totalBytes = 0L
        var fileCount = 0

        try {
            val counter = CountingInputStream(inputStream)
            ZipInputStream(counter).use { zis ->
                while (true) {
                    if (isCancelled()) {
                        throw ExplorerException("zip_cancelled", "تم إلغاء فك الضغط")
                    }
                    val entry = zis.nextEntry ?: break
                    val normalized = entry.name.replace('\\', '/')
                    if (normalized.endsWith("/")) {
                        zis.closeEntry()
                        continue
                    }
                    if (entry.name.contains('\\') || !ExplorerPathGuard.isSafeRelativePath(normalized)) {
                        throw ExplorerException("zip_slip", "مسار غير آمن داخل الملف: ${entry.name}")
                    }
                    if (ExplorerPathGuard.shouldSkip(normalized)) {
                        zis.closeEntry()
                        continue
                    }
                    fileCount++
                    if (fileCount > maxFiles) {
                        throw ExplorerException("zip_too_many_files", "عدد الملفات كبير جداً (الحد $maxFiles)")
                    }

                    val outFile = File(canonicalRoot, normalized).canonicalFile
                    if (!outFile.path.startsWith(rootPrefix)) {
                        throw ExplorerException("zip_slip", "تم منع محاولة خروج من مجلد الفك")
                    }
                    outFile.parentFile?.mkdirs()

                    var entryBytes = 0L
                    val startCount = counter.count
                    val declaredCompressed = entry.compressedSize
                    try {
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                if (isCancelled()) {
                                    throw ExplorerException("zip_cancelled", "تم إلغاء فك الضغط")
                                }
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                entryBytes += read.toLong()
                                totalBytes += read.toLong()
                                if (entryBytes > maxEntryBytes) {
                                    throw ExplorerException("zip_entry_too_large", "ملف أكبر من الحد المسموح: $normalized")
                                }
                                if (totalBytes > maxTotalBytes) {
                                    throw ExplorerException("zip_bomb", "حجم المحتوى بعد الفك يتجاوز الحد الأقصى")
                                }
                                checkCompressionRatio(effectiveCompressedSize(declaredCompressed, counter, startCount), entryBytes, normalized)
                                fos.write(buffer, 0, read)
                            }
                        }
                        created.add(outFile)
                    } catch (e: Throwable) {
                        outFile.delete()
                        throw e
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Throwable) {
            created.forEach { runCatching { it.delete() } }
            throw e
        }
        return created
    }
}
