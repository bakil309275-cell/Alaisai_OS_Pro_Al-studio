package io.github.bakil309275.alaisai.feature.addons

import io.github.bakil309275.alaisai.core.security.AlaisaiCryptoEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.security.MessageDigest

/**
 * Strict `.alaisai-addon.json` package validator matching `src/addons.js` + `src/storage.js` (baseline 2.30.0).
 *
 * Enforces before any extraction or sandbox execution:
 * - Format (`alaisai-addon`) & version (`1`)
 * - Valid addon ID (`1..60` chars, no path separators/control chars/leading-trailing dots/reserved JS names)
 * - Strict path traversal rejection (blocks `..`, `.`, `\`, leading/trailing `/`, URL-encoded `%2e`/`%2f`/`%5c`, depth > 8)
 * - File count (`1..300`), per-file limits (`500,000` text chars / `4,200,000` Base64 chars), total (`14,000,000` chars)
 * - Strict Base64 syntax (`B64_RE`, length % 4 == 0, RFC 4648 decode check)
 * - Required non-binary JSON object `manifest.json` with normalized fields and validated script/style paths
 * - Defense-in-depth canonical path confinement helper ([resolveSafeChildFile])
 *
 * Pure JVM compatible so JUnit tests execute directly without Android instrumentation.
 */
object AddonPackageValidator {

    const val FORMAT = "alaisai-addon"
    const val SUPPORTED_VERSION = 1

    const val MAX_FILES = AddonsModuleContract.MAX_FILES
    const val MAX_FILE_CHARS = AddonsModuleContract.MAX_FILE_CHARS
    const val MAX_BIN_CHARS = AddonsModuleContract.MAX_BIN_CHARS
    const val MAX_TOTAL_CHARS = AddonsModuleContract.MAX_TOTAL_CHARS
    const val MAX_RAW_JSON_CHARS = 18_000_000

    private const val MAX_ID_LENGTH = 60
    private const val MAX_PATH_LENGTH = 200
    private const val MAX_PATH_SEGMENTS = 8
    private const val MAX_SEGMENT_LENGTH = 80
    private const val MAX_LIST_ENTRIES = 20

    val B64_RE = Regex("^[A-Za-z0-9+/]*={0,2}$")
    val VER_RE = Regex("^\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}$")
    private val BAD_CH_RE = Regex("[\\u0000-\\u001f\\u007f\\\\/:*?\"<>|]")
    private val ENCODED_TRAVERSAL_RE = Regex("%2e|%2f|%5c", RegexOption.IGNORE_CASE)
    private val RESERVED_NAMES = setOf("__proto__", "constructor", "prototype")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    /**
     * Parses and validates a raw `.alaisai-addon.json` string with an upfront size guard.
     */
    fun validateJson(rawJson: String): AddonValidationResult {
        if (rawJson.length > MAX_RAW_JSON_CHARS) {
            return AddonValidationResult.Invalid(
                AddonValidationError.PackageTooLarge(rawJson.length.toLong()),
            )
        }
        val dto = runCatching {
            val element = json.parseToJsonElement(rawJson)
            if (element !is JsonObject) {
                return AddonValidationResult.Invalid(AddonValidationError.InvalidFormat)
            }
            json.decodeFromJsonElement(AddonPackageDto.serializer(), element)
        }.getOrElse {
            return AddonValidationResult.Invalid(AddonValidationError.InvalidJson())
        }
        return validate(dto)
    }

    /**
     * Validates a decoded [AddonPackageDto] before persisting or loading into `:feature:compat-runtime`.
     */
    fun validate(pkg: AddonPackageDto): AddonValidationResult {
        if (pkg.format != FORMAT) {
            return AddonValidationResult.Invalid(AddonValidationError.InvalidFormat)
        }
        if (pkg.version != SUPPORTED_VERSION) {
            return AddonValidationResult.Invalid(AddonValidationError.UnsupportedVersion(pkg.version))
        }
        if (!isValidAddonName(pkg.id)) {
            return AddonValidationResult.Invalid(AddonValidationError.InvalidAddonId)
        }
        if (pkg.files.isEmpty() || pkg.files.size > MAX_FILES) {
            return AddonValidationResult.Invalid(AddonValidationError.InvalidFileCount(pkg.files.size))
        }

        val seen = HashSet<String>(pkg.files.size)
        val validatedFiles = ArrayList<ValidatedAddonFile>(pkg.files.size)
        var totalChars = 0L

        for (file in pkg.files) {
            if (!isValidFilePath(file.name)) {
                return AddonValidationResult.Invalid(
                    AddonValidationError.InvalidFilePath(file.name.take(60)),
                )
            }
            if (!seen.add(file.name)) {
                return AddonValidationResult.Invalid(
                    AddonValidationError.DuplicateFilePath(file.name),
                )
            }
            if (file.bin) {
                if (!isValidBase64(file.content)) {
                    return AddonValidationResult.Invalid(AddonValidationError.InvalidBase64(file.name))
                }
                if (file.content.length > MAX_BIN_CHARS) {
                    return AddonValidationResult.Invalid(
                        AddonValidationError.FileTooLarge(file.name, file.content.length, MAX_BIN_CHARS),
                    )
                }
            } else {
                if (file.content.length > MAX_FILE_CHARS) {
                    return AddonValidationResult.Invalid(
                        AddonValidationError.FileTooLarge(file.name, file.content.length, MAX_FILE_CHARS),
                    )
                }
            }
            totalChars += file.content.length.toLong()
            if (totalChars > MAX_TOTAL_CHARS.toLong()) {
                return AddonValidationResult.Invalid(AddonValidationError.PackageTooLarge(totalChars))
            }
            validatedFiles.add(
                ValidatedAddonFile(
                    name = file.name,
                    content = file.content,
                    isBinary = file.bin,
                ),
            )
        }

        val manifestFile = validatedFiles.firstOrNull { it.name == "manifest.json" && !it.isBinary }
            ?: return AddonValidationResult.Invalid(AddonValidationError.MissingManifest)

        val manifest = parseAndNormalizeManifest(pkg.id, manifestFile.content)
            ?: return AddonValidationResult.Invalid(AddonValidationError.InvalidManifest())

        val sha256 = computePackageSha256(pkg.id, validatedFiles)
        return AddonValidationResult.Valid(
            ValidatedAddonPackage(
                id = pkg.id,
                manifest = manifest,
                files = validatedFiles,
                totalChars = totalChars.toInt(),
                sha256 = sha256,
            ),
        )
    }

    /**
     * Exact match to `Store.validName(n)` in `src/storage.js`.
     */
    fun isValidAddonName(name: String): Boolean {
        if (name.length !in 1..MAX_ID_LENGTH) return false
        if (name != name.trim()) return false
        if (BAD_CH_RE.containsMatchIn(name)) return false
        if (name.startsWith('.') || name.endsWith('.')) return false
        if (name in RESERVED_NAMES) return false
        return true
    }

    /**
     * Strict relative file path validation matching `Store.validPath(p)` plus encoded traversal defense.
     */
    fun isValidFilePath(path: String): Boolean {
        if (path.length !in 1..MAX_PATH_LENGTH) return false
        if (path.startsWith('/') || path.endsWith('/') || path.contains('\\')) return false
        if (ENCODED_TRAVERSAL_RE.containsMatchIn(path)) return false
        val segments = path.split('/')
        if (segments.size > MAX_PATH_SEGMENTS) return false
        return segments.all { seg ->
            seg.length in 1..MAX_SEGMENT_LENGTH &&
                seg == seg.trim() &&
                !BAD_CH_RE.containsMatchIn(seg) &&
                seg != "." &&
                seg != ".."
        }
    }

    /**
     * Strict RFC 4648 Base64 validation matching `B64_RE`, modulo 4 length, and actual decode verification.
     */
    fun isValidBase64(content: String): Boolean {
        if (content.isEmpty()) return true
        if (content.length % 4 != 0) return false
        if (!B64_RE.matches(content)) return false
        return runCatching {
            AlaisaiCryptoEngine.decodeBase64(content)
            true
        }.getOrDefault(false)
    }

    /**
     * Defense-in-depth helper guaranteeing a validated relative path stays strictly within [rootDir].
     */
    fun resolveSafeChildFile(rootDir: File, relPath: String): File {
        require(isValidFilePath(relPath)) { "Invalid relative path" }
        val canonicalRoot = rootDir.canonicalFile
        val candidate = File(canonicalRoot, relPath).canonicalFile
        val rootPrefix = canonicalRoot.path + File.separator
        require(candidate.path.startsWith(rootPrefix)) { "Path traversal detected" }
        return candidate
    }

    private fun parseAndNormalizeManifest(addonId: String, rawManifest: String): ValidatedAddonManifest? {
        val dto = runCatching {
            val element = json.parseToJsonElement(rawManifest)
            if (element !is JsonObject) return null
            json.decodeFromJsonElement(AddonManifestDto.serializer(), element)
        }.getOrNull() ?: return null

        val normalizedScripts = sanitizePathList(dto.scripts, default = listOf("main.js"))
        val normalizedStyles = sanitizePathList(dto.styles, default = listOf("style.css"))
        val normalizedVersion = dto.version?.trim()?.takeIf { VER_RE.matches(it) } ?: "1.0.0"

        return ValidatedAddonManifest(
            id = addonId,
            name = dto.name?.trim()?.take(60)?.ifEmpty { addonId } ?: addonId,
            icon = dto.icon?.trim()?.take(8)?.ifEmpty { "🧩" } ?: "🧩",
            version = normalizedVersion,
            description = dto.description?.take(200) ?: "",
            author = dto.author?.take(60) ?: "",
            scripts = normalizedScripts,
            styles = normalizedStyles,
        )
    }

    private fun sanitizePathList(raw: List<String>?, default: List<String>): List<String> =
        if (raw == null) default else raw.filter { isValidFilePath(it) }.take(MAX_LIST_ENTRIES)

    private fun computePackageSha256(addonId: String, files: List<ValidatedAddonFile>): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(addonId.toByteArray(Charsets.UTF_8))
        md.update(0.toByte())
        files.sortedBy { it.name }.forEach { f ->
            md.update(f.name.toByteArray(Charsets.UTF_8))
            md.update(if (f.isBinary) 1.toByte() else 0.toByte())
            md.update(f.content.toByteArray(Charsets.UTF_8))
            md.update(0.toByte())
        }
        return AlaisaiCryptoEngine.toHex(md.digest())
    }
}
