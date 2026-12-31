package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import io.github.bakil309275.alaisai.core.security.PasswordHashRecord
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow

@Serializable
data class AddonContactEntry(
    val value: String,
    val label: String = "",
)

@Serializable
data class AddonLocalProfile(
    val displayName: String = "",
    val tagline: String = "",
    val bio: String = "",
    val avatarDataUrl: String = "",
    val splashDataUrl: String = "",
    val splashEnabled: Boolean = false,
    val splashMode: String = SPLASH_MODE_FIRST,
    val splashSeen: Boolean = false,
    val phones: List<AddonContactEntry> = emptyList(),
    val emails: List<AddonContactEntry> = emptyList(),
    val banks: List<AddonContactEntry> = emptyList(),
    val links: List<AddonContactEntry> = emptyList(),
    val country: String = "",
    val governorate: String = "",
    val district: String = "",
    val neighborhood: String = "",
    val street: String = "",
    val mapUrl: String = "",
) {
    fun formatAddress(): String =
        listOf(country, governorate, district, neighborhood, street)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("، ")

    fun safeMapUrl(): String? {
        val u = mapUrl.trim()
        return if (u.startsWith("https://", ignoreCase = true) || u.startsWith("http://", ignoreCase = true)) u else null
    }

    fun buildBusinessCardText(fallbackName: String, fallbackTagline: String = ""): String = buildList {
        val name = displayName.trim().ifBlank { fallbackName.trim() }
        if (name.isNotEmpty()) add("*$name*")
        val tag = tagline.trim().ifBlank { fallbackTagline.trim() }
        if (tag.isNotEmpty()) add(tag)
        if (bio.isNotBlank()) add(bio.trim())
        phones.forEach { c ->
            if (c.value.isNotBlank()) {
                val suffix = if (c.label.isNotBlank()) " (${c.label.trim()})" else ""
                add("📞 ${c.value.trim()}$suffix")
            }
        }
        emails.forEach { c ->
            if (c.value.isNotBlank()) {
                val suffix = if (c.label.isNotBlank()) " (${c.label.trim()})" else ""
                add("✉️ ${c.value.trim()}$suffix")
            }
        }
        banks.forEach { c ->
            if (c.value.isNotBlank()) {
                val suffix = if (c.label.isNotBlank()) " (${c.label.trim()})" else ""
                add("🏦 ${c.value.trim()}$suffix")
            }
        }
        val addr = formatAddress()
        if (addr.isNotEmpty()) add("📍 $addr")
        safeMapUrl()?.let { add(it) }
        links.forEach { c ->
            if (c.value.isNotBlank()) add(c.value.trim())
        }
    }.joinToString("\n")

    companion object {
        const val SPLASH_MODE_FIRST = "first"
        const val SPLASH_MODE_EVERY = "every"
    }
}

@Serializable
data class AddonLockRecord(
    val enabled: Boolean = false,
    val hash: PasswordHashRecord? = null,
    val failedAttempts: Int = 0,
    val lockedUntilMs: Long = 0L,
    val lockDurationMs: Long = 0L,
    val lockedAtWallMs: Long = 0L,
    val lockedAtElapsedMs: Long? = null,
    val updatedAtMs: Long = 0L,
)

sealed class AddonPinVerifyOutcome {
    data object Unlocked : AddonPinVerifyOutcome()
    data class WrongPin(val remainingLockSeconds: Long, val failedAttempts: Int) : AddonPinVerifyOutcome()
    data class LockedOut(val remainingLockSeconds: Long) : AddonPinVerifyOutcome()
    data object NotLocked : AddonPinVerifyOutcome()
}

/**
 * Pure-JVM, atomic per-addon store for:
 * - Local add-on profile (display name, bio, avatar image data URL, contacts, address, welcome splash)
 * - Per-addon PIN/password lock gate (PBKDF2-SHA256 at 150,000 iterations matching reference add-ons,
 *   plus exponential backoff lockout matching `src/admin.js:19-34`).
 *
 * Security invariants:
 * - Profile JSON (`addon_profiles/<key>.json`) NEVER contains PINs or hashes.
 * - Lock JSON (`addon_locks/<key>.json`) NEVER stores plaintext PINs/passwords.
 * - Avatar and splash data URLs are strictly restricted to safe raster image MIME types and size caps.
 * - Lockouts survive restarts and resist wall-clock rollback/forward tampering via optional [elapsedMs].
 */
class AddonProfileLockStore(
    private val rootDir: File,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val elapsedMs: (() -> Long)? = null,
) {
    private val profilesDir: File = File(rootDir, "addon_profiles")
    private val locksDir: File = File(rootDir, "addon_locks")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun profileFile(addonId: String): File =
        File(profilesDir, "${sanitizeSafeKey(addonId)}.json")

    fun lockFile(addonId: String): File =
        File(locksDir, "${sanitizeSafeKey(addonId)}.json")

    fun loadProfile(addonId: String): AddonLocalProfile {
        val file = profileFile(addonId)
        if (!file.exists()) return AddonLocalProfile()
        return runCatching {
            val loaded = json.decodeFromString<AddonLocalProfile>(file.readText(Charsets.UTF_8))
            loaded.copy(
                avatarDataUrl = if (isValidAvatarDataUrl(loaded.avatarDataUrl)) loaded.avatarDataUrl else "",
                splashDataUrl = if (isValidSplashDataUrl(loaded.splashDataUrl)) loaded.splashDataUrl else "",
                splashMode = if (loaded.splashMode == AddonLocalProfile.SPLASH_MODE_EVERY) {
                    AddonLocalProfile.SPLASH_MODE_EVERY
                } else {
                    AddonLocalProfile.SPLASH_MODE_FIRST
                },
            )
        }.getOrDefault(AddonLocalProfile())
    }

    fun saveProfile(addonId: String, profile: AddonLocalProfile): Boolean {
        val sanitized = profile.copy(
            displayName = profile.displayName.trim().take(MAX_NAME_LEN),
            tagline = profile.tagline.trim().take(MAX_TAGLINE_LEN),
            bio = profile.bio.trim().take(MAX_BIO_LEN),
            avatarDataUrl = if (isValidAvatarDataUrl(profile.avatarDataUrl)) profile.avatarDataUrl else "",
            splashDataUrl = if (isValidSplashDataUrl(profile.splashDataUrl)) profile.splashDataUrl else "",
            splashMode = if (profile.splashMode == AddonLocalProfile.SPLASH_MODE_EVERY) {
                AddonLocalProfile.SPLASH_MODE_EVERY
            } else {
                AddonLocalProfile.SPLASH_MODE_FIRST
            },
            phones = sanitizeContacts(profile.phones),
            emails = sanitizeContacts(profile.emails),
            banks = sanitizeContacts(profile.banks),
            links = sanitizeContacts(profile.links),
            country = profile.country.trim().take(80),
            governorate = profile.governorate.trim().take(80),
            district = profile.district.trim().take(80),
            neighborhood = profile.neighborhood.trim().take(80),
            street = profile.street.trim().take(120),
            mapUrl = profile.mapUrl.trim().take(300),
        )
        return writeAtomically(profileFile(addonId), json.encodeToString(sanitized))
    }

    fun markSplashSeen(addonId: String): AddonLocalProfile {
        val current = loadProfile(addonId)
        if (current.splashSeen) return current
        val updated = current.copy(splashSeen = true)
        saveProfile(addonId, updated)
        return updated
    }

    fun loadLockRecord(addonId: String): AddonLockRecord {
        val file = lockFile(addonId)
        if (!file.exists()) return AddonLockRecord()
        return runCatching {
            val rec = json.decodeFromString<AddonLockRecord>(file.readText(Charsets.UTF_8))
            if (rec.enabled && rec.hash?.isValid() != true) {
                AddonLockRecord()
            } else {
                rec
            }
        }.getOrDefault(AddonLockRecord())
    }

    fun isLockEnabled(addonId: String): Boolean {
        val rec = loadLockRecord(addonId)
        return rec.enabled && rec.hash?.isValid() == true
    }

    fun listLockedAddonKeys(): Set<String> {
        if (!locksDir.exists() || !locksDir.isDirectory) return emptySet()
        return locksDir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.extension == "json" }
            .mapNotNull { f ->
                val rec = runCatching {
                    json.decodeFromString<AddonLockRecord>(f.readText(Charsets.UTF_8))
                }.getOrNull()
                if (rec != null && rec.enabled && rec.hash?.isValid() == true) f.nameWithoutExtension else null
            }
            .toSet()
    }

    private fun remainingLockMs(rec: AddonLockRecord): Long {
        if (rec.lockedUntilMs <= 0L) return 0L
        val duration = rec.lockDurationMs.coerceAtLeast(0L)
        val wallNow = nowMs()
        val elapsedNow = elapsedMs?.invoke()
        val savedElapsed = rec.lockedAtElapsedMs

        // Same-boot monotonic check (immune to wall-clock forward or backward jumps).
        if (elapsedNow != null && savedElapsed != null && duration > 0L && elapsedNow >= savedElapsed) {
            val spent = elapsedNow - savedElapsed
            return (duration - spent).coerceAtLeast(0L)
        }
        // After reboot or without monotonic source: if wall clock rolled back before lock start,
        // enforce the full remaining lock duration instead of clearing it.
        if (rec.lockedAtWallMs > 0L && duration > 0L && wallNow < rec.lockedAtWallMs) {
            return duration
        }
        val wallRemaining = (rec.lockedUntilMs - wallNow).coerceAtLeast(0L)
        return if (duration > 0L) min(wallRemaining, duration) else wallRemaining
    }

    fun remainingLockSeconds(addonId: String): Long {
        val diff = remainingLockMs(loadLockRecord(addonId))
        return if (diff > 0L) ceil(diff / 1000.0).toLong() else 0L
    }

    suspend fun setPin(
        addonId: String,
        pin: String,
        confirmPin: String,
        iterations: Int = ADDON_LOCK_PBKDF2_ITERATIONS,
    ): String? {
        val validationError = validatePinInput(pin, confirmPin)
        if (validationError != null) return validationError
        val hashed = AlaisaiCryptoEngine.hashPassword(pin, iterations = iterations)
        val rec = AddonLockRecord(
            enabled = true,
            hash = hashed,
            failedAttempts = 0,
            lockedUntilMs = 0L,
            lockDurationMs = 0L,
            lockedAtWallMs = 0L,
            lockedAtElapsedMs = null,
            updatedAtMs = nowMs(),
        )
        return if (writeAtomically(lockFile(addonId), json.encodeToString(rec))) {
            null
        } else {
            "تعذّر حفظ إعدادات القفل"
        }
    }

    suspend fun verifyPin(addonId: String, pin: String): AddonPinVerifyOutcome {
        val rec = loadLockRecord(addonId)
        val hash = rec.hash
        if (!rec.enabled || hash == null || !hash.isValid()) {
            return AddonPinVerifyOutcome.NotLocked
        }
        val now = nowMs()
        val remMs = remainingLockMs(rec)
        if (remMs > 0L) {
            val sec = ceil(remMs / 1000.0).toLong()
            return AddonPinVerifyOutcome.LockedOut(sec)
        }
        val check = AlaisaiCryptoEngine.verifyAndCheckUpgrade(pin, hash)
        return if (check.matched) {
            val reset = rec.copy(
                failedAttempts = 0,
                lockedUntilMs = 0L,
                lockDurationMs = 0L,
                lockedAtWallMs = 0L,
                lockedAtElapsedMs = null,
                updatedAtMs = now,
            )
            writeAtomically(lockFile(addonId), json.encodeToString(reset))
            AddonPinVerifyOutcome.Unlocked
        } else {
            val nextFails = rec.failedAttempts + 1
            val lockDuration = if (nextFails >= LOCKOUT_THRESHOLD) {
                val backoffSec = min(
                    LOCKOUT_BASE_SECONDS * 2.0.pow((nextFails - LOCKOUT_THRESHOLD).toDouble()).toLong(),
                    LOCKOUT_MAX_SECONDS,
                )
                backoffSec * 1000L
            } else {
                0L
            }
            val nextUntil = if (lockDuration > 0L) now + lockDuration else 0L
            val updated = rec.copy(
                failedAttempts = nextFails,
                lockedUntilMs = nextUntil,
                lockDurationMs = lockDuration,
                lockedAtWallMs = if (lockDuration > 0L) now else 0L,
                lockedAtElapsedMs = if (lockDuration > 0L) elapsedMs?.invoke() else null,
                updatedAtMs = now,
            )
            writeAtomically(lockFile(addonId), json.encodeToString(updated))
            val remSec = if (lockDuration > 0L) ceil(lockDuration / 1000.0).toLong() else 0L
            AddonPinVerifyOutcome.WrongPin(remainingLockSeconds = remSec, failedAttempts = nextFails)
        }
    }

    fun clearLock(addonId: String): Boolean {
        val file = lockFile(addonId)
        return !file.exists() || file.delete()
    }

    private fun sanitizeContacts(list: List<AddonContactEntry>): List<AddonContactEntry> =
        list.map { AddonContactEntry(it.value.trim().take(200), it.label.trim().take(80)) }
            .filter { it.value.isNotEmpty() }
            .take(MAX_CONTACTS_PER_GROUP)

    private fun writeAtomically(target: File, content: String): Boolean = runCatching {
        target.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 64
        const val ADDON_LOCK_PBKDF2_ITERATIONS = 150_000
        const val LOCKOUT_THRESHOLD = 5
        const val LOCKOUT_BASE_SECONDS = 30L
        const val LOCKOUT_MAX_SECONDS = 3600L

        const val MAX_AVATAR_PX = 256
        const val MAX_AVATAR_DATA_URL_CHARS = 90_000
        const val MAX_SPLASH_PX = 900
        const val MAX_SPLASH_DATA_URL_CHARS = 140_000

        const val MAX_NAME_LEN = 120
        const val MAX_TAGLINE_LEN = 120
        const val MAX_BIO_LEN = 600
        const val MAX_CONTACTS_PER_GROUP = 20

        private val SAFE_IMAGE_DATA_PREFIXES = listOf(
            "data:image/jpeg;base64,",
            "data:image/png;base64,",
            "data:image/webp;base64,",
        )

        private val PURE_SAFE_KEY_RE = Regex("^[a-zA-Z0-9_-]{2,64}$")

        fun sanitizeSafeKey(addonId: String): String {
            val trimmed = addonId.trim()
            if (trimmed.isEmpty()) return "addon_default"
            // Preserve clean ASCII identifiers verbatim (keeps existing keys like "biz", "med", "lawyer").
            if (PURE_SAFE_KEY_RE.matches(trimmed)) {
                return trimmed
            }
            // Any non-pure-ASCII, oversized, or punctuated ID receives a deterministic SHA-256 digest
            // so distinct IDs like "my-app!", "my-app?", "a b", and "a_b" can never collide.
            val digest = sha256Hex16(trimmed)
            val prefix = trimmed.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').take(32)
            return if (prefix.length >= 2 && !prefix.all { it == '_' }) {
                "${prefix}_$digest"
            } else {
                "addon_$digest"
            }
        }

        private fun sha256Hex16(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            val hex = CharArray(16)
            val alphabet = "0123456789abcdef"
            for (i in 0 until 8) {
                val v = bytes[i].toInt() and 0xFF
                hex[i * 2] = alphabet[v ushr 4]
                hex[i * 2 + 1] = alphabet[v and 0x0F]
            }
            return String(hex)
        }

        fun validatePinInput(pin: String, confirmPin: String): String? {
            if (pin.length < MIN_PIN_LENGTH) return "الرمز يجب ألا يقل عن $MIN_PIN_LENGTH أحرف أو أرقام"
            if (pin.length > MAX_PIN_LENGTH) return "الرمز طويل جداً (الحد الأقصى $MAX_PIN_LENGTH)"
            if (pin != confirmPin) return "الرمزان غير متطابقين"
            return null
        }

        fun isValidAvatarDataUrl(url: String): Boolean {
            if (url.isEmpty()) return true
            if (url.length > MAX_AVATAR_DATA_URL_CHARS) return false
            return SAFE_IMAGE_DATA_PREFIXES.any { url.startsWith(it) }
        }

        fun isValidSplashDataUrl(url: String): Boolean {
            if (url.isEmpty()) return true
            if (url.length > MAX_SPLASH_DATA_URL_CHARS) return false
            return SAFE_IMAGE_DATA_PREFIXES.any { url.startsWith(it) }
        }

        fun shouldShowSplashOnOpen(profile: AddonLocalProfile): Boolean {
            if (!profile.splashEnabled) return false
            if (profile.splashDataUrl.isBlank() || !isValidSplashDataUrl(profile.splashDataUrl)) return false
            return profile.splashMode == AddonLocalProfile.SPLASH_MODE_EVERY || !profile.splashSeen
        }

        fun avatarInitial(name: String, fallback: String = "؟"): String {
            val clean = name.trim()
            return if (clean.isNotEmpty()) clean.substring(0, 1).uppercase(Locale.getDefault()) else fallback
        }

        fun safeHtmlEscape(raw: String): String = buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }

        fun formatStorageSize(bytes: Long): String {
            if (bytes <= 0L) return "0 ك.ب"
            val mb = bytes / 1_048_576.0
            return if (mb < 0.1) {
                val kb = ((bytes + 1023L) / 1024L).coerceAtLeast(1L)
                "$kb ك.ب"
            } else {
                String.format(Locale.US, "%.1f م.ب", mb)
            }
        }
    }
}
