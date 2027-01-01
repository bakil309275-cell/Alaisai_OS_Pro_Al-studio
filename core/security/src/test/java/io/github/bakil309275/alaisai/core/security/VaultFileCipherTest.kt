package io.github.bakil309275.alaisai.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException

class VaultFileCipherTest {

    @Test
    fun encryptDecrypt_roundTripMultiChunkAndEmptyFile() {
        val keyHex = AesGcmVaultFileCipher.generateKeyHex()
        val cipher = AesGcmVaultFileCipher.fromHex(keyHex, chunkSizeBytes = 128)

        val payload = ByteArray(500) { i -> ((i * 37 + 13) and 0xFF).toByte() }
        val encryptedOut = ByteArrayOutputStream()
        val plainSeenOnEnc = ByteArrayOutputStream()
        cipher.encryptStream(
            input = ByteArrayInputStream(payload),
            output = encryptedOut,
            aad = "scope|addon:test\u0001doc1",
        ) { chunk, len -> plainSeenOnEnc.write(chunk, 0, len) }
        val ciphertext = encryptedOut.toByteArray()

        assertTrue(VaultFileCipher.hasVaultMagic(ciphertext))
        assertArrayEquals(payload, plainSeenOnEnc.toByteArray())
        assertFalse(ciphertext.contentEquals(payload))

        val decryptedOut = ByteArrayOutputStream()
        val plainSeenOnDec = ByteArrayOutputStream()
        cipher.decryptStream(
            input = ByteArrayInputStream(ciphertext),
            output = decryptedOut,
            aad = "scope|addon:test\u0001doc1",
        ) { chunk, len -> plainSeenOnDec.write(chunk, 0, len) }
        assertArrayEquals(payload, decryptedOut.toByteArray())
        assertArrayEquals(payload, plainSeenOnDec.toByteArray())

        // Empty file round-trip
        val emptyEnc = ByteArrayOutputStream()
        cipher.encryptStream(ByteArrayInputStream(ByteArray(0)), emptyEnc, "scope|empty") { _, _ -> }
        val emptyDec = ByteArrayOutputStream()
        cipher.decryptStream(ByteArrayInputStream(emptyEnc.toByteArray()), emptyDec, "scope|empty") { _, _ -> }
        assertArrayEquals(ByteArray(0), emptyDec.toByteArray())
    }

    @Test(expected = GeneralSecurityException::class)
    fun decrypt_rejectsTamperedCiphertextByte() {
        val cipher = AesGcmVaultFileCipher.fromHex(AesGcmVaultFileCipher.generateKeyHex(), chunkSizeBytes = 128)
        val enc = ByteArrayOutputStream()
        cipher.encryptStream(
            ByteArrayInputStream("top-secret-vault-payload".toByteArray(Charsets.UTF_8)),
            enc,
            "scope|k1",
        ) { _, _ -> }
        val tampered = enc.toByteArray()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
        cipher.decryptStream(ByteArrayInputStream(tampered), ByteArrayOutputStream(), "scope|k1") { _, _ -> }
    }

    @Test(expected = GeneralSecurityException::class)
    fun decrypt_rejectsWrongAadNamespaceSwap() {
        val cipher = AesGcmVaultFileCipher.fromHex(AesGcmVaultFileCipher.generateKeyHex(), chunkSizeBytes = 128)
        val enc = ByteArrayOutputStream()
        cipher.encryptStream(
            ByteArrayInputStream("private-doc".toByteArray(Charsets.UTF_8)),
            enc,
            "scope|addon:a\u0001doc1",
        ) { _, _ -> }
        cipher.decryptStream(
            ByteArrayInputStream(enc.toByteArray()),
            ByteArrayOutputStream(),
            "scope|addon:b\u0001doc1",
        ) { _, _ -> }
    }

    @Test(expected = GeneralSecurityException::class)
    fun decrypt_rejectsTrailingBytes() {
        val cipher = AesGcmVaultFileCipher.fromHex(AesGcmVaultFileCipher.generateKeyHex(), chunkSizeBytes = 128)
        val enc = ByteArrayOutputStream()
        cipher.encryptStream(
            ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8)),
            enc,
            "scope|k1",
        ) { _, _ -> }
        val withTrailer = enc.toByteArray() + byteArrayOf(0x00)
        cipher.decryptStream(ByteArrayInputStream(withTrailer), ByteArrayOutputStream(), "scope|k1") { _, _ -> }
    }
}
