package io.github.bakil309275.alaisai.feature.addons

import kotlinx.serialization.Serializable

@Serializable
data class AddonPackageFileDto(
    val name: String = "",
    val content: String = "",
    val bin: Boolean = false,
)

@Serializable
data class AddonPackageDto(
    val format: String = "",
    val version: Int = 0,
    val id: String = "",
    val files: List<AddonPackageFileDto> = emptyList(),
)

@Serializable
data class AddonManifestDto(
    val name: String? = null,
    val icon: String? = null,
    val version: String? = null,
    val description: String? = null,
    val author: String? = null,
    val scripts: List<String>? = null,
    val styles: List<String>? = null,
)

data class ValidatedAddonManifest(
    val id: String,
    val name: String,
    val icon: String,
    val version: String,
    val description: String,
    val author: String,
    val scripts: List<String>,
    val styles: List<String>,
)

data class ValidatedAddonFile(
    val name: String,
    val content: String,
    val isBinary: Boolean,
)

data class ValidatedAddonPackage(
    val id: String,
    val manifest: ValidatedAddonManifest,
    val files: List<ValidatedAddonFile>,
    val totalChars: Int,
    val sha256: String,
)

sealed class AddonValidationError(
    val code: String,
    val messageAr: String,
) {
    data class InvalidJson(val detail: String = "") : AddonValidationError(
        code = "invalid_json",
        messageAr = "ملف الحزمة ليس JSON صالحاً",
    )

    data object InvalidFormat : AddonValidationError(
        code = "invalid_format",
        messageAr = "هذا ليس ملف إضافة صالحاً (alaisai-addon)",
    )

    data class UnsupportedVersion(val version: Int) : AddonValidationError(
        code = "unsupported_version",
        messageAr = "إصدار حزمة الإضافة غير مدعوم ($version)",
    )

    data object InvalidAddonId : AddonValidationError(
        code = "invalid_addon_id",
        messageAr = "معرّف الإضافة غير صالح (1–60 حرفاً دون مسارات أو محارف محظورة)",
    )

    data class InvalidFileCount(val count: Int) : AddonValidationError(
        code = "invalid_file_count",
        messageAr = "عدد الملفات غير صالح ($count — المسموح 1 إلى ${AddonPackageValidator.MAX_FILES})",
    )

    data class InvalidFilePath(val rawPath: String) : AddonValidationError(
        code = "invalid_file_path",
        messageAr = "مسار ملف غير صالح أو محاولة اختراق مسار داخل الحزمة",
    )

    data class DuplicateFilePath(val path: String) : AddonValidationError(
        code = "duplicate_file_path",
        messageAr = "توجد مسارات ملفات مكررة داخل الحزمة",
    )

    data class InvalidBase64(val path: String) : AddonValidationError(
        code = "invalid_base64",
        messageAr = "محتوى Base64 تالف أو غير صالح للملف: $path",
    )

    data class FileTooLarge(val path: String, val length: Int, val max: Int) : AddonValidationError(
        code = "file_too_large",
        messageAr = "حجم الملف $path تجاوز الحد الأقصى ($length > $max)",
    )

    data class PackageTooLarge(val totalChars: Long) : AddonValidationError(
        code = "package_too_large",
        messageAr = "الحجم الكلي للإضافة تجاوز الحد الأقصى ($totalChars > ${AddonPackageValidator.MAX_TOTAL_CHARS})",
    )

    data object MissingManifest : AddonValidationError(
        code = "missing_manifest",
        messageAr = "الملف manifest.json غير موجود أو ثنائي",
    )

    data class InvalidManifest(val detail: String = "") : AddonValidationError(
        code = "invalid_manifest",
        messageAr = "الملف manifest.json غير صالح",
    )
}

sealed interface AddonValidationResult {
    data class Valid(val pkg: ValidatedAddonPackage) : AddonValidationResult
    data class Invalid(val error: AddonValidationError) : AddonValidationResult
}
