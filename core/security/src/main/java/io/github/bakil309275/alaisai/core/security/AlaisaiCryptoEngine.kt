package io.github.bakil309275.alaisai.core.security

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Byte-compatible cryptographic engine matching `src/security.js` (baseline 2.30.0):
 * - Password hashing: `pbkdf2-sha256` at 600,000 iterations (OWASP recommendation)
 * - Legacy password reads:
 *   - `pbkdf2-sha256` at 120,000 iterations (prior native snapshot) → flagged for upgrade
 *   - `sha256-iter` at 60,000 iterations (legacy non-HTTPS web records) → flagged for upgrade
 * - Backup envelope: `alaisai-backup` version 2 (`AES-256-GCM`, 16-byte salt, 12-byte IV, 128-bit tag)
 *
 * All CPU-intensive derivations and cipher operations run off the main thread on [Dispatchers.Default]
 * to avoid ANRs on low-end Android devices.
 *
 * Pure JVM compatible (no `android.util.Base64` dependency) so unit tests run directly on JVM.
 */
@Serializable
data class PasswordHashRecord(
    val algo: String,
    val iter: Int,
    val salt: String,
    val hash: String,
) {
    fun isValid(): Boolean =
        algo in VALID_ALGOS &&
            iter in 1..AlaisaiCryptoEngine.MAX_ITERATIONS &&
            HEX_SALT_REGEX.matches(salt) &&
            HEX_HASH_REGEX.matches(hash)

    companion object {
        private val VALID_ALGOS = setOf(
            AlaisaiCryptoEngine.ALGO_PBKDF2,
            AlaisaiCryptoEngine.ALGO_SHA256_ITER,
        )
        private val HEX_SALT_REGEX = Regex("^[0-9a-f]{16,128}$")
        private val HEX_HASH_REGEX = Regex("^[0-9a-f]{64}$")
    }
}

data class PasswordVerificationResult(
    val matched: Boolean,
    val needsUpgrade: Boolean,
)

@Serializable
data class BackupEnvelopeV2(
    val format: String = AlaisaiCryptoEngine.BACKUP_FORMAT,
    val version: Int = AlaisaiCryptoEngine.BACKUP_VERSION,
    val encrypted: Boolean = true,
    val kdf: String = AlaisaiCryptoEngine.ALGO_PBKDF2,
    val iter: Int = AlaisaiCryptoEngine.PBKDF2_ITERATIONS,
    val salt: String,
    val iv: String,
    val data: String,
)

object AlaisaiCryptoEngine {

    const val PBKDF2_ITERATIONS = 600_000
    const val LEGACY_NATIVE_ITERATIONS = 120_000
    const val LEGACY_FALLBACK_ITERATIONS = 60_000
    const val MAX_ITERATIONS = 1_000_000

    const val BACKUP_FORMAT = "alaisai-backup"
    const val BACKUP_VERSION = 2
    const val ALGO_PBKDF2 = "pbkdf2-sha256"
    const val ALGO_SHA256_ITER = "sha256-iter"

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BYTES = 32
    private const val GCM_TAG_BITS = 128

    private val COMMON_PASSWORDS = setOf(
        "1234", "12345", "123456", "1234567", "12345678",
        "0000", "1111", "password", "admin", "qwerty",
        "alaisai", "111111", "000000",
    )

    private val secureRandom = SecureRandom()

    /**
     * Checks password strength matching `src/security.js` (`Sec.passwordIssue`).
     */
    fun passwordIssue(password: String): String? {
        if (password.length < 6) return "كلمة المرور يجب ألا تقل عن 6 أحرف"
        if (password.lowercase() in COMMON_PASSWORDS) return "كلمة المرور شائعة وضعيفة، اختر غيرها"
        if (password.all { it == password[0] }) return "كلمة المرور شائعة وضعيفة، اختر غيرها"
        return null
    }

    /**
     * Hashes a password using `pbkdf2-sha256` at [PBKDF2_ITERATIONS] (600,000) off the main thread.
     */
    suspend fun hashPassword(
        password: String,
        iterations: Int = PBKDF2_ITERATIONS,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): PasswordHashRecord = withContext(dispatcher) {
        require(iterations in 1..MAX_ITERATIONS) { "Invalid PBKDF2 iterations: $iterations" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val saltHex = toHex(salt)
        val derived = pbkdf2Sha256Bytes(password, salt, iterations, KEY_BYTES)
        PasswordHashRecord(
            algo = ALGO_PBKDF2,
            iter = iterations,
            salt = saltHex,
            hash = toHex(derived),
        )
    }

    /**
     * Derives a 256-bit hex digest matching `src/security.js` (`derive(pw, algo, iter, saltHex)`).
     */
    suspend fun deriveHashHex(
        password: String,
        algo: String,
        iterations: Int,
        saltHex: String,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): String = withContext(dispatcher) {
        require(iterations in 1..MAX_ITERATIONS) { "Invalid iteration count: $iterations" }
        val salt = fromHex(saltHex)
        when (algo) {
            ALGO_PBKDF2 -> toHex(pbkdf2Sha256Bytes(password, salt, iterations, KEY_BYTES))
            ALGO_SHA256_ITER -> toHex(sha256IterBytes(password, salt, iterations))
            else -> throw IllegalArgumentException("Unsupported KDF algorithm: $algo")
        }
    }

    /**
     * Verifies a password against a current or legacy [PasswordHashRecord] using constant-time comparison.
     * Signals [PasswordVerificationResult.needsUpgrade] = `true` when matched against legacy `sha256-iter`
     * (e.g., 60,000) or PBKDF2 records with fewer than 600,000 iterations (e.g., 120,000).
     */
    suspend fun verifyAndCheckUpgrade(
        password: String,
        record: PasswordHashRecord,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): PasswordVerificationResult = withContext(dispatcher) {
        if (!record.isValid()) {
            return@withContext PasswordVerificationResult(matched = false, needsUpgrade = false)
        }
        val salt = fromHex(record.salt)
        val actualBytes = when (record.algo) {
            ALGO_PBKDF2 -> pbkdf2Sha256Bytes(password, salt, record.iter, KEY_BYTES)
            ALGO_SHA256_ITER -> sha256IterBytes(password, salt, record.iter)
            else -> return@withContext PasswordVerificationResult(matched = false, needsUpgrade = false)
        }
        val expectedBytes = fromHex(record.hash)
        val matched = MessageDigest.isEqual(actualBytes, expectedBytes)
        val needsUpgrade = matched && (record.algo != ALGO_PBKDF2 || record.iter < PBKDF2_ITERATIONS)
        PasswordVerificationResult(matched = matched, needsUpgrade = needsUpgrade)
    }

    /**
     * Encrypts UTF-8 plaintext into an `alaisai-backup` v2 envelope byte-compatible with WebCrypto `src/security.js`.
     */
    suspend fun encryptBackup(
        plaintext: String,
        passphrase: String,
        iterations: Int = PBKDF2_ITERATIONS,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): BackupEnvelopeV2 = withContext(dispatcher) {
        require(iterations in 1..MAX_ITERATIONS) { "Invalid backup iterations: $iterations" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = pbkdf2Sha256Bytes(passphrase, salt, iterations, KEY_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        BackupEnvelopeV2(
            format = BACKUP_FORMAT,
            version = BACKUP_VERSION,
            encrypted = true,
            kdf = ALGO_PBKDF2,
            iter = iterations,
            salt = encodeBase64(salt),
            iv = encodeBase64(iv),
            data = encodeBase64(ciphertext),
        )
    }

    /**
     * Decrypts an `alaisai-backup` v2 envelope (supporting 600k, legacy 120k, or any valid iteration count `1..1_000_000`).
     */
    suspend fun decryptBackup(
        envelope: BackupEnvelopeV2,
        passphrase: String,
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): String = withContext(dispatcher) {
        require(envelope.format == BACKUP_FORMAT) { "bad-envelope-format" }
        require(envelope.version == BACKUP_VERSION) { "bad-envelope-version" }
        require(envelope.kdf == ALGO_PBKDF2) { "bad-envelope-kdf" }
        require(envelope.iter in 1..MAX_ITERATIONS) { "bad-envelope-iter" }
        require(envelope.salt.isNotBlank() && envelope.iv.isNotBlank() && envelope.data.isNotBlank()) {
            "bad-envelope"
        }

        val salt = decodeBase64(envelope.salt)
        val iv = decodeBase64(envelope.iv)
        val ciphertext = decodeBase64(envelope.data)
        require(salt.isNotEmpty() && iv.size == IV_BYTES && ciphertext.size >= 16) {
            "bad-envelope-bytes"
        }

        val keyBytes = pbkdf2Sha256Bytes(passphrase, salt, envelope.iter, KEY_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    /**
     * Derives PBKDF2-HMAC-SHA256 bytes matching WebCrypto `enc.encode(pw)`.
     * - For ASCII passwords on API 26+/JVM, uses native `SecretKeyFactory` (`PBKDF2WithHmacSHA256`) for speed.
     * - For non-ASCII UTF-8 passwords (e.g., Arabic) or older Android API 24–25 lacking the factory,
     *   uses RFC 2898 HMAC-SHA256 directly over UTF-8 bytes to guarantee exact byte-level parity.
     */
    internal fun pbkdf2Sha256Bytes(
        password: String,
        salt: ByteArray,
        iterations: Int,
        outputLength: Int,
    ): ByteArray {
        val isAscii = password.all { it.code in 0..0x7F }
        if (isAscii) {
            try {
                val spec = PBEKeySpec(password.toCharArray(), salt, iterations, outputLength * 8)
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                return factory.generateSecret(spec).encoded
            } catch (_: NoSuchAlgorithmException) {
                // Fall through to pure RFC 2898 HMAC-SHA256 for Android API 24–25 compatibility.
            }
        }
        return pbkdf2HmacSha256Utf8(password.toByteArray(Charsets.UTF_8), salt, iterations, outputLength)
    }

    /**
     * RFC 2898 PBKDF2-HMAC-SHA256 over raw UTF-8 password bytes (exact match to WebCrypto).
     */
    private fun pbkdf2HmacSha256Utf8(
        passwordBytes: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int,
    ): ByteArray {
        val hLen = 32
        val blocks = (dkLen + hLen - 1) / hLen
        val result = ByteArray(blocks * hLen)
        val effectiveMac = if (passwordBytes.isEmpty()) {
            null
        } else {
            Mac.getInstance("HmacSHA256").apply {
                init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            }
        }
        val blockIndex = ByteArray(4)
        for (block in 1..blocks) {
            blockIndex[0] = ((block ushr 24) and 0xFF).toByte()
            blockIndex[1] = ((block ushr 16) and 0xFF).toByte()
            blockIndex[2] = ((block ushr 8) and 0xFF).toByte()
            blockIndex[3] = (block and 0xFF).toByte()

            var u = if (effectiveMac != null) {
                effectiveMac.reset()
                effectiveMac.update(salt)
                effectiveMac.doFinal(blockIndex)
            } else {
                hmacSha256RawKey(ByteArray(0), salt + blockIndex)
            }
            val t = u.copyOf()
            for (i in 1 until iterations) {
                u = if (effectiveMac != null) {
                    effectiveMac.reset()
                    effectiveMac.doFinal(u)
                } else {
                    hmacSha256RawKey(ByteArray(0), u)
                }
                for (j in 0 until hLen) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, result, (block - 1) * hLen, hLen)
        }
        return if (dkLen == result.size) result else result.copyOf(dkLen)
    }

    private fun hmacSha256RawKey(key: ByteArray, message: ByteArray): ByteArray {
        val blockSize = 64
        val md = MessageDigest.getInstance("SHA-256")
        val normalizedKey = if (key.size > blockSize) md.digest(key) else key
        val oKeyPad = ByteArray(blockSize) { 0x5c }
        val iKeyPad = ByteArray(blockSize) { 0x36 }
        for (i in normalizedKey.indices) {
            oKeyPad[i] = (oKeyPad[i].toInt() xor normalizedKey[i].toInt()).toByte()
            iKeyPad[i] = (iKeyPad[i].toInt() xor normalizedKey[i].toInt()).toByte()
        }
        md.reset()
        md.update(iKeyPad)
        val inner = md.digest(message)
        md.reset()
        md.update(oKeyPad)
        return md.digest(inner)
    }

    /**
     * Legacy fallback hash matching `src/security.js`:
     * `let d = concat(salt, enc.encode(pw)); for (i = 0; i < iter; i++) d = sha256(concat(d, salt));`
     */
    internal fun sha256IterBytes(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        var d = ByteArray(salt.size + password.toByteArray(Charsets.UTF_8).size)
        val pwBytes = password.toByteArray(Charsets.UTF_8)
        System.arraycopy(salt, 0, d, 0, salt.size)
        System.arraycopy(pwBytes, 0, d, salt.size, pwBytes.size)
        for (i in 0 until iterations) {
            md.reset()
            md.update(d)
            md.update(salt)
            d = md.digest()
        }
        return d
    }

    fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(chars)
    }

    fun fromHex(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Invalid hex length" }
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex character" }
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encodeBase64(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            out.append(B64_ALPHABET[b0 ushr 2])
            out.append(B64_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (hasB1) B64_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) B64_ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decodeBase64(input: String): ByteArray {
        val clean = buildString(input.length) {
            for (c in input) {
                if (c != ' ' && c != '\n' && c != '\r' && c != '\t') append(c)
            }
        }
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 == 0) { "Invalid Base64 length" }
        var pad = 0
        if (clean.endsWith("==")) pad = 2 else if (clean.endsWith("=")) pad = 1
        val outLen = (clean.length / 4) * 3 - pad
        val out = ByteArray(outLen)
        var oi = 0
        var i = 0
        while (i < clean.length) {
            val v0 = b64Index(clean[i])
            val v1 = b64Index(clean[i + 1])
            val c2 = clean[i + 2]
            val c3 = clean[i + 3]
            val v2 = if (c2 == '=') 0 else b64Index(c2)
            val v3 = if (c3 == '=') 0 else b64Index(c3)
            require(v0 >= 0 && v1 >= 0 && v2 >= 0 && v3 >= 0) { "Invalid Base64 character" }
            if ((c2 == '=' || c3 == '=') && i + 4 < clean.length) {
                throw IllegalArgumentException("Unexpected Base64 padding")
            }
            if (c2 == '=' && c3 != '=') {
                throw IllegalArgumentException("Malformed Base64 padding")
            }
            val n = (v0 shl 18) or (v1 shl 12) or (v2 shl 6) or v3
            if (oi < outLen) out[oi++] = ((n ushr 16) and 0xFF).toByte()
            if (oi < outLen) out[oi++] = ((n ushr 8) and 0xFF).toByte()
            if (oi < outLen) out[oi++] = (n and 0xFF).toByte()
            i += 4
        }
        return out
    }

    private fun b64Index(c: Char): Int = when (c) {
        in 'A'..'Z' -> c - 'A'
        in 'a'..'z' -> c - 'a' + 26
        in '0'..'9' -> c - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }

    fun encodeBase64UrlNoPad(bytes: ByteArray): String =
        encodeBase64(bytes)
            .replace('+', '-')
            .replace('/', '_')
            .trimEnd('=')
}
