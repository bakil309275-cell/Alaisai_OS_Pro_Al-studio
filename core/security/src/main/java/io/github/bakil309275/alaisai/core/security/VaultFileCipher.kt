package io.github.bakil309275.alaisai.core.security

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM streaming encryption port for app-private Vault files (`filesDir/vault/`).
 *
 * Wire format (`AVLT1`):
 * - 5 bytes: ASCII magic `"AVLT1"`
 * - 4 bytes: big-endian chunk size (`Int`)
 * - 12 bytes: base random nonce (per-chunk nonce derives by XORing chunk index into last 4 bytes)
 * - Repeated chunks until EOF:
 *   - 4 bytes: big-endian ciphertext length (`Int`, includes 16-byte GCM tag)
 *   - 1 byte: `1` if final chunk, `0` otherwise
 *   - N bytes: AES-256-GCM ciphertext authenticated with AAD = `"AVLT1|<aad>|<chunkIndex>|<isFinal>"`
 *
 * This format supports streaming files up to 1 GiB without loading them in memory, and detects
 * tampering, byte flipping, reordering, truncation, and cross-namespace swapping.
 */
interface VaultFileCipher {
    fun encryptStream(input: InputStream, output: OutputStream, aad: String, onPlainBytes: (ByteArray, Int) -> Unit)
    fun decryptStream(input: InputStream, output: OutputStream, aad: String, onPlainBytes: (ByteArray, Int) -> Unit)
    fun isEncryptedHeader(prefix: ByteArray): Boolean = hasVaultMagic(prefix)

    companion object {
        val MAGIC: ByteArray = "AVLT1".toByteArray(Charsets.US_ASCII)
        const val MAGIC_LENGTH: Int = 5

        fun hasVaultMagic(prefix: ByteArray): Boolean {
            if (prefix.size < MAGIC_LENGTH) return false
            for (i in 0 until MAGIC_LENGTH) {
                if (prefix[i] != MAGIC[i]) return false
            }
            return true
        }
    }
}

class AesGcmVaultFileCipher(
    private val keyBytes: ByteArray,
    private val chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES,
    private val secureRandom: SecureRandom = SecureRandom(),
) : VaultFileCipher {

    init {
        require(keyBytes.size == KEY_SIZE_BYTES) { "Vault AES-256 key must be exactly 32 bytes" }
        require(chunkSizeBytes in MIN_CHUNK_SIZE_BYTES..MAX_CHUNK_SIZE_BYTES) {
            "Invalid vault chunk size"
        }
    }

    private val secretKey = SecretKeySpec(keyBytes.copyOf(), "AES")

    override fun encryptStream(
        input: InputStream,
        output: OutputStream,
        aad: String,
        onPlainBytes: (ByteArray, Int) -> Unit,
    ) {
        val baseNonce = ByteArray(NONCE_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val dos = DataOutputStream(output)
        dos.write(VaultFileCipher.MAGIC)
        dos.writeInt(chunkSizeBytes)
        dos.write(baseNonce)

        var currentBuf = ByteArray(chunkSizeBytes)
        var nextBuf = ByteArray(chunkSizeBytes)
        var currentLen = readUpToChunk(input, currentBuf)
        var chunkIndex = 0

        while (true) {
            val nextLen = if (currentLen > 0) readUpToChunk(input, nextBuf) else 0
            val isFinal = nextLen == 0

            val plainSlice = if (currentLen == currentBuf.size) currentBuf else currentBuf.copyOf(currentLen)
            if (currentLen > 0) {
                onPlainBytes(plainSlice, currentLen)
            }

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                secretKey,
                GCMParameterSpec(GCM_TAG_BITS, deriveChunkNonce(baseNonce, chunkIndex)),
            )
            cipher.updateAAD(buildChunkAad(aad, chunkIndex, isFinal))
            val ciphertext = cipher.doFinal(plainSlice)

            dos.writeInt(ciphertext.size)
            dos.writeByte(if (isFinal) 1 else 0)
            dos.write(ciphertext)

            if (isFinal) break
            chunkIndex++
            val swap = currentBuf
            currentBuf = nextBuf
            nextBuf = swap
            currentLen = nextLen
        }
        dos.flush()
    }

    private fun readUpToChunk(input: InputStream, target: ByteArray): Int {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    override fun decryptStream(
        input: InputStream,
        output: OutputStream,
        aad: String,
        onPlainBytes: (ByteArray, Int) -> Unit,
    ) {
        val dis = DataInputStream(input)
        val header = ByteArray(VaultFileCipher.MAGIC_LENGTH)
        dis.readFully(header)
        if (!VaultFileCipher.hasVaultMagic(header)) {
            throw GeneralSecurityException("vault-bad-header")
        }
        val storedChunkSize = dis.readInt()
        if (storedChunkSize !in MIN_CHUNK_SIZE_BYTES..MAX_CHUNK_SIZE_BYTES) {
            throw GeneralSecurityException("vault-bad-chunk-size")
        }
        val baseNonce = ByteArray(NONCE_SIZE_BYTES)
        dis.readFully(baseNonce)

        var chunkIndex = 0
        var sawFinal = false
        while (true) {
            val ctLen = dis.readInt()
            if (ctLen < GCM_TAG_BYTES || ctLen > storedChunkSize + GCM_TAG_BYTES) {
                throw GeneralSecurityException("vault-bad-chunk-length")
            }
            val finalFlag = dis.readUnsignedByte()
            val isFinal = when (finalFlag) {
                0 -> false
                1 -> true
                else -> throw GeneralSecurityException("vault-bad-final-flag")
            }
            val ciphertext = ByteArray(ctLen)
            dis.readFully(ciphertext)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey,
                GCMParameterSpec(GCM_TAG_BITS, deriveChunkNonce(baseNonce, chunkIndex)),
            )
            cipher.updateAAD(buildChunkAad(aad, chunkIndex, isFinal))
            val plain = cipher.doFinal(ciphertext)
            if (plain.isNotEmpty()) {
                output.write(plain)
                onPlainBytes(plain, plain.size)
            }
            chunkIndex++
            if (isFinal) {
                sawFinal = true
                break
            }
        }
        if (!sawFinal || dis.read() != -1) {
            throw GeneralSecurityException("vault-trailing-or-truncated-data")
        }
    }

    private fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Int): ByteArray {
        val out = baseNonce.copyOf()
        val idxBytes = ByteBuffer.allocate(4).putInt(chunkIndex).array()
        for (i in 0 until 4) {
            out[NONCE_SIZE_BYTES - 4 + i] = (out[NONCE_SIZE_BYTES - 4 + i].toInt() xor idxBytes[i].toInt()).toByte()
        }
        return out
    }

    private fun buildChunkAad(aad: String, chunkIndex: Int, isFinal: Boolean): ByteArray =
        "AVLT1|$aad|$chunkIndex|${if (isFinal) 1 else 0}".toByteArray(Charsets.UTF_8)

    companion object {
        const val KEY_SIZE_BYTES = 32
        const val NONCE_SIZE_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val GCM_TAG_BYTES = 16
        const val DEFAULT_CHUNK_SIZE_BYTES = 64 * 1024
        private const val MIN_CHUNK_SIZE_BYTES = 64
        private const val MAX_CHUNK_SIZE_BYTES = 4 * 1024 * 1024
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun fromHex(keyHex: String, chunkSizeBytes: Int = DEFAULT_CHUNK_SIZE_BYTES): AesGcmVaultFileCipher =
            AesGcmVaultFileCipher(
                keyBytes = AlaisaiCryptoEngine.fromHex(keyHex.trim()),
                chunkSizeBytes = chunkSizeBytes,
            )

        fun generateKeyHex(secureRandom: SecureRandom = SecureRandom()): String {
            val key = ByteArray(KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }
            return AlaisaiCryptoEngine.toHex(key)
        }
    }
}
