package io.github.bakil309275.alaisai.core.network.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * Pure DTOs and validation/serialization helpers for Batch #26:
 * 1. Owner advanced channel settings (`src/control.js`: addon policies, subscription plans,
 *    public contact channels, and auto-archive/cleanup retention days 60/240).
 * 2. Wallet local card vault (`src/commerce.js`: «مشترياتي من الكروت»).
 *
 * Placed in `:core:network` so `kotlinx.serialization` plugin runs in one central module.
 */

enum class AddonPolicyState(val wire: String, val labelAr: String) {
    ON("on", "متاحة"),
    WARN("warn", "تنبيه"),
    OFF("off", "موقوفة"),
}

@Serializable
data class ChannelAddonPolicyDto(
    val state: String = "on",
    val msg: String = "",
    val account: Boolean = false,
    val sub: Boolean = false,
    val plans: List<ChannelPlanDto> = emptyList(),
)

@Serializable
data class ChannelRetainDto(
    val archiveDays: Int = ChannelSettingsHelper.DEFAULT_ARCHIVE_DAYS,
    val deleteDays: Int = ChannelSettingsHelper.DEFAULT_DELETE_DAYS,
)

@Serializable
data class ChannelPayMethodDto(
    val name: String = "",
    val details: String = "",
)

@Serializable
data class ChannelExternalLinkDto(
    val name: String = "",
    val url: String = "",
)

@Serializable
data class ChannelDraftDto(
    val format: String = "alaisai-channel",
    val version: Int = 1,
    val seq: Int = 0,
    val api: String = "",
    val addons: Map<String, ChannelAddonPolicyDto> = emptyMap(),
    val plans: List<ChannelPlanDto> = emptyList(),
    val contact: ChannelContactDto = ChannelContactDto(),
    val retain: ChannelRetainDto = ChannelRetainDto(),
    val pay: List<ChannelPayMethodDto> = emptyList(),
    val channels: List<ChannelExternalLinkDto> = emptyList(),
    val items: List<ChannelItemDto> = emptyList(),
    val revoked: List<String> = emptyList(),
    val updated: Long = 0L,
)

data class ChannelPruneResult(
    val draft: ChannelDraftDto,
    val archivedCount: Int,
    val deletedCount: Int,
)

@Serializable
data class WalletVaultCardDto(
    val pin: String,
    val label: String = "كرت شحن",
    val amount: Double = 0.0,
    val ts: Long = 0L,
    val st: String = "ok", // "ok" | "used" | "invalid"
)

object ChannelSettingsHelper {
    const val ALL_ADDONS_KEY = "*"
    const val DEFAULT_ARCHIVE_DAYS = 60
    const val DEFAULT_DELETE_DAYS = 240
    const val MAX_PLANS = 20
    const val MAX_PAY_METHODS = 10
    const val MAX_EXTERNAL_CHANNELS = 6
    const val MAX_VAULT_CARDS = 300
    const val DAY_MS = 86_400_000L

    private val HTTPS_CHANNEL_URL_RE = Regex("^https://[^\\s\"'<>]{4,300}$")

    val PRESET_PLANS: List<Pair<String, Int>> = listOf(
        "أسبوع" to 7,
        "شهر" to 30,
        "3 أشهر" to 90,
        "6 أشهر" to 180,
        "سنة" to 365,
        "مدى الحياة" to 0,
    )

    private val jsonPretty = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val jsonCompact = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun normalizePolicyState(raw: String): String = when (raw.trim().lowercase()) {
        "warn" -> AddonPolicyState.WARN.wire
        "off" -> AddonPolicyState.OFF.wire
        else -> AddonPolicyState.ON.wire
    }

    fun policyStateLabel(raw: String): String = when (normalizePolicyState(raw)) {
        "warn" -> AddonPolicyState.WARN.labelAr
        "off" -> AddonPolicyState.OFF.labelAr
        else -> AddonPolicyState.ON.labelAr
    }

    /** Returns an Arabic validation error, or `null` when valid (`archiveDays >= 1` and `deleteDays > archiveDays`). */
    fun validateRetain(archiveDays: Int, deleteDays: Int): String? {
        if (archiveDays < 1 || archiveDays > 3650) {
            return "مدة الأرشفة يجب أن تكون بين 1 و3650 يوماً"
        }
        if (deleteDays <= archiveDays || deleteDays > 36500) {
            return "مدة الحذف يجب أن تكون أكبر من مدة الأرشفة"
        }
        return null
    }

    /** Returns an Arabic validation error, or `null` when valid (`label` non-blank, `days` in `0..36500`). */
    fun validatePlan(label: String, days: Int): String? {
        if (label.trim().isEmpty()) {
            return "اكتب اسماً لكل مدة أو احذف الصف الفارغ"
        }
        if (days < 0 || days > 36500) {
            return "عدد الأيام يجب أن يكون بين 0 (دائم) و36500"
        }
        return null
    }

    fun formatPlanSummary(plan: ChannelPlanDto): String {
        val dur = if (plan.days == 0) "دائم" else "${plan.days} يوم"
        return if (plan.price.isNotBlank()) "${plan.label} ($dur) — ${plan.price}" else "${plan.label} ($dur)"
    }

    /** Matches `src/control.js:814` (`name|details`, max 10 entries, name<=40, details<=200). */
    fun parsePayMethodsText(raw: String): List<ChannelPayMethodDto> =
        raw.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf('|')
                if (idx <= 0) return@mapNotNull null
                val name = line.substring(0, idx).trim().take(40)
                val details = line.substring(idx + 1).trim().take(200)
                if (name.isEmpty() || details.isEmpty()) null
                else ChannelPayMethodDto(name = name, details = details)
            }
            .take(MAX_PAY_METHODS)
            .toList()

    fun formatPayMethodsText(items: List<ChannelPayMethodDto>): String =
        items.joinToString("\n") { "${it.name}|${it.details}" }

    /** Matches `src/control.js:818` (`name|https://...`, max 6 entries, strict HTTPS URL check). */
    fun parseExternalChannelsText(raw: String): List<ChannelExternalLinkDto> =
        raw.lineSequence()
            .mapNotNull { line ->
                val idx = line.indexOf('|')
                if (idx <= 0) return@mapNotNull null
                val name = line.substring(0, idx).trim().take(40)
                val url = line.substring(idx + 1).trim()
                if (name.isEmpty() || !HTTPS_CHANNEL_URL_RE.matches(url)) null
                else ChannelExternalLinkDto(name = name, url = url)
            }
            .take(MAX_EXTERNAL_CHANNELS)
            .toList()

    fun formatExternalChannelsText(items: List<ChannelExternalLinkDto>): String =
        items.joinToString("\n") { "${it.name}|${it.url}" }

    /**
     * Exact parity with `src/control.js:21-26` (`prune(ch, now)`):
     * - Deletes items that expired (`expires > 0 && expires < nowMs`) or are older than `deleteDays`.
     * - Archives non-archived items older than `archiveDays` (`arch = true`, clears `body`).
     */
    fun pruneDraft(
        draft: ChannelDraftDto,
        nowMs: Long = System.currentTimeMillis(),
    ): ChannelPruneResult {
        val archiveDays = if (draft.retain.archiveDays > 0) draft.retain.archiveDays else DEFAULT_ARCHIVE_DAYS
        val deleteDays = if (draft.retain.deleteDays > 0) draft.retain.deleteDays else DEFAULT_DELETE_DAYS
        var deleted = 0
        var archived = 0
        val kept = ArrayList<ChannelItemDto>(draft.items.size)
        for (item in draft.items) {
            val expired = item.expires > 0L && item.expires < nowMs
            val tooOld = nowMs - item.created > deleteDays.toLong() * DAY_MS
            if (expired || tooOld) {
                deleted++
                continue
            }
            if (!item.arch && nowMs - item.created > archiveDays.toLong() * DAY_MS) {
                archived++
                kept.add(item.copy(arch = true, body = ""))
            } else {
                kept.add(item)
            }
        }
        return ChannelPruneResult(
            draft = draft.copy(items = kept),
            archivedCount = archived,
            deletedCount = deleted,
        )
    }

    fun newChannelItemId(nowMs: Long = System.currentTimeMillis()): String =
        "ch_${nowMs.toString(36)}"

    fun exportDraftJson(draft: ChannelDraftDto, pretty: Boolean = true): String =
        if (pretty) jsonPretty.encodeToString(draft) else jsonCompact.encodeToString(draft)

    fun parseDraftJson(raw: String): ChannelDraftDto? = runCatching {
        if (raw.isBlank()) null else jsonCompact.decodeFromString<ChannelDraftDto>(raw)
    }.getOrNull()

    fun encodeVaultCards(cards: List<WalletVaultCardDto>): String =
        jsonCompact.encodeToString(cards.take(MAX_VAULT_CARDS))

    fun decodeVaultCards(raw: String): List<WalletVaultCardDto> = runCatching {
        if (raw.isBlank()) emptyList() else jsonCompact.decodeFromString<List<WalletVaultCardDto>>(raw)
    }.getOrDefault(emptyList())

    /** Converts Arabic-Indic digits to ASCII digits and extracts a valid 9-digit PIN, or `null`. */
    fun normalizeCardPin(raw: String): String? {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
            }
        }
        val clean = sb.toString()
        return if (clean.length == 9) clean else null
    }

    fun formatStorageSize(bytes: Long): String {
        val safe = if (bytes < 0L) 0L else abs(bytes)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f غ.ب", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f م.ب", safe / (1024.0 * 1024.0))
            safe >= 1024L -> "${safe / 1024L} ك.ب"
            else -> "$safe ب"
        }
    }
}
