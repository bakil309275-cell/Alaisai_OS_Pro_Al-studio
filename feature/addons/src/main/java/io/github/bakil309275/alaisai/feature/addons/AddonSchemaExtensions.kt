package io.github.bakil309275.alaisai.feature.addons

import kotlinx.serialization.Serializable
import java.util.Locale
import java.util.UUID

/**
 * Dynamic user-defined field attached to any add-on module (`items`, `bookings`, or a custom section id).
 * Mirrors `settings.customFields` from the business management reference schema.
 */
@Serializable
data class AddonCustomField(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String = TYPE_TEXT,
) {
    companion object {
        const val TYPE_TEXT = "text"
        const val TYPE_NUMBER = "number"
        const val TYPE_DATE = "date"

        val ALL_TYPES = listOf(TYPE_TEXT, TYPE_NUMBER, TYPE_DATE)
    }
}

/**
 * Single record inside a user-created custom section/tab inside any add-on.
 */
@Serializable
data class AddonCustomSectionEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String = "",
    val amount: Double = 0.0,
    val paid: Double = 0.0,
    val date: String = "",
    val note: String = "",
    val cf: Map<String, String> = emptyMap(),
) {
    val remain: Double get() = (amount - paid).coerceAtLeast(0.0)
}

/**
 * User-created section/tab inside an add-on so users can expand beyond built-in tabs
 * (e.g. "المشتريات", "المصروفات", "الموردين", "فروع المتجر", "الورشة").
 */
@Serializable
data class AddonCustomSection(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val emoji: String = "📁",
    val entries: List<AddonCustomSectionEntry> = emptyList(),
)

/**
 * Pure-JVM helpers for customizable dropdown lists, dynamic custom fields, user-created sections,
 * and scrollable/exportable statement tables (TSV clipboard copy, plain-text share, printable HTML).
 */
object AddonSchemaExtensions {
    const val KEY_LIST1_CATS = "list1Cats"
    const val KEY_LIST2_CATS = "list2Cats"
    const val KEY_STATUSES = "statuses"
    const val KEY_PAYMENT_METHODS = "paymentMethods"
    const val KEY_UNITS = "units"

    const val MODULE_ITEMS = "items"
    const val MODULE_BOOKINGS = "bookings"

    val DEFAULT_PAYMENT_METHODS = listOf("نقداً", "حوالة", "بطاقة", "إلكتروني")
    val DEFAULT_UNITS = listOf("قطعة", "علبة", "خدمة", "جلسة", "ساعة", "متر", "كجم")
    val SECTION_EMOJIS = listOf("📁", "📥", "📤", "💰", "🛠️", "📦", "🧾", "📊", "🏷️", "👥", "🏢", "📌")

    const val MAX_LIST_ITEMS = 60
    const val MAX_CUSTOM_FIELDS_PER_MODULE = 20
    const val MAX_CUSTOM_SECTIONS = 12

    fun sanitizeLabel(raw: String, maxLen: Int = 60): String =
        raw.trim().replace(Regex("\\s+"), " ").take(maxLen)

    fun effectiveList(
        customLists: Map<String, List<String>>,
        key: String,
        defaults: List<String>,
    ): List<String> {
        val saved = customLists[key] ?: return defaults
        return saved.map { sanitizeLabel(it) }.filter { it.isNotEmpty() }.distinct().ifEmpty { defaults }
    }

    fun addListItem(
        customLists: Map<String, List<String>>,
        key: String,
        defaults: List<String>,
        rawValue: String,
    ): Map<String, List<String>> {
        val clean = sanitizeLabel(rawValue)
        if (clean.isEmpty()) return customLists
        val current = effectiveList(customLists, key, defaults)
        if (current.any { it.equals(clean, ignoreCase = true) }) return customLists
        if (current.size >= MAX_LIST_ITEMS) return customLists
        return customLists + (key to (current + clean))
    }

    fun renameListItem(
        customLists: Map<String, List<String>>,
        key: String,
        defaults: List<String>,
        index: Int,
        newRawValue: String,
    ): Map<String, List<String>> {
        val clean = sanitizeLabel(newRawValue)
        if (clean.isEmpty()) return customLists
        val current = effectiveList(customLists, key, defaults)
        if (index !in current.indices) return customLists
        if (current.indices.any { it != index && current[it].equals(clean, ignoreCase = true) }) {
            return customLists
        }
        val updated = current.toMutableList().apply { this[index] = clean }
        return customLists + (key to updated)
    }

    fun removeListItem(
        customLists: Map<String, List<String>>,
        key: String,
        defaults: List<String>,
        index: Int,
    ): Map<String, List<String>> {
        val current = effectiveList(customLists, key, defaults)
        if (index !in current.indices || current.size <= 1) return customLists
        val updated = current.filterIndexed { i, _ -> i != index }
        return customLists + (key to updated)
    }

    fun normalizeFieldType(type: String): String = when (type.trim().lowercase(Locale.ROOT)) {
        AddonCustomField.TYPE_NUMBER -> AddonCustomField.TYPE_NUMBER
        AddonCustomField.TYPE_DATE -> AddonCustomField.TYPE_DATE
        else -> AddonCustomField.TYPE_TEXT
    }

    fun customFieldTypeLabel(type: String): String = when (normalizeFieldType(type)) {
        AddonCustomField.TYPE_NUMBER -> "رقم"
        AddonCustomField.TYPE_DATE -> "تاريخ"
        else -> "نص"
    }

    fun addCustomField(
        fieldsMap: Map<String, List<AddonCustomField>>,
        module: String,
        name: String,
        type: String,
        id: String = UUID.randomUUID().toString(),
    ): Map<String, List<AddonCustomField>> {
        val cleanName = sanitizeLabel(name, 48)
        if (cleanName.isEmpty()) return fieldsMap
        val current = fieldsMap[module].orEmpty()
        if (current.size >= MAX_CUSTOM_FIELDS_PER_MODULE) return fieldsMap
        if (current.any { it.name.equals(cleanName, ignoreCase = true) }) return fieldsMap
        val next = current + AddonCustomField(id = id, name = cleanName, type = normalizeFieldType(type))
        return fieldsMap + (module to next)
    }

    fun renameCustomField(
        fieldsMap: Map<String, List<AddonCustomField>>,
        module: String,
        fieldId: String,
        newName: String,
    ): Map<String, List<AddonCustomField>> {
        val cleanName = sanitizeLabel(newName, 48)
        if (cleanName.isEmpty()) return fieldsMap
        val current = fieldsMap[module] ?: return fieldsMap
        val next = current.map { if (it.id == fieldId) it.copy(name = cleanName) else it }
        return fieldsMap + (module to next)
    }

    fun removeCustomField(
        fieldsMap: Map<String, List<AddonCustomField>>,
        module: String,
        fieldId: String,
    ): Map<String, List<AddonCustomField>> {
        val current = fieldsMap[module] ?: return fieldsMap
        return fieldsMap + (module to current.filterNot { it.id == fieldId })
    }

    fun addCustomSection(
        sections: List<AddonCustomSection>,
        title: String,
        emoji: String = "📁",
        id: String = UUID.randomUUID().toString(),
    ): List<AddonCustomSection> {
        val cleanTitle = sanitizeLabel(title, 36)
        if (cleanTitle.isEmpty()) return sections
        if (sections.size >= MAX_CUSTOM_SECTIONS) return sections
        if (sections.any { it.title.equals(cleanTitle, ignoreCase = true) }) return sections
        val cleanEmoji = emoji.trim().ifBlank { "📁" }.take(6)
        return sections + AddonCustomSection(id = id, title = cleanTitle, emoji = cleanEmoji)
    }

    fun renameCustomSection(
        sections: List<AddonCustomSection>,
        sectionId: String,
        newTitle: String,
        newEmoji: String,
    ): List<AddonCustomSection> {
        val cleanTitle = sanitizeLabel(newTitle, 36)
        if (cleanTitle.isEmpty()) return sections
        val cleanEmoji = newEmoji.trim().ifBlank { "📁" }.take(6)
        return sections.map {
            if (it.id == sectionId) it.copy(title = cleanTitle, emoji = cleanEmoji) else it
        }
    }

    fun removeCustomSection(
        sections: List<AddonCustomSection>,
        sectionId: String,
    ): List<AddonCustomSection> = sections.filterNot { it.id == sectionId }

    fun upsertSectionEntry(
        sections: List<AddonCustomSection>,
        sectionId: String,
        entry: AddonCustomSectionEntry,
    ): List<AddonCustomSection> = sections.map { sec ->
        if (sec.id != sectionId) sec
        else {
            val idx = sec.entries.indexOfFirst { it.id == entry.id }
            val nextEntries = if (idx >= 0) {
                sec.entries.toMutableList().apply { this[idx] = entry }
            } else {
                listOf(entry) + sec.entries
            }
            sec.copy(entries = nextEntries)
        }
    }

    fun removeSectionEntry(
        sections: List<AddonCustomSection>,
        sectionId: String,
        entryId: String,
    ): List<AddonCustomSection> = sections.map { sec ->
        if (sec.id != sectionId) sec
        else sec.copy(entries = sec.entries.filterNot { it.id == entryId })
    }

    fun formatCompactMoney(value: Double, currency: String = ""): String {
        val num = if (value % 1.0 == 0.0) {
            String.format(Locale.US, "%,.0f", value)
        } else {
            String.format(Locale.US, "%,.2f", value)
        }
        return if (currency.isBlank()) num else "$num $currency"
    }

    private fun cleanTsvCell(raw: String): String =
        raw.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim()

    /**
     * Builds tab-separated statement text (pasteable directly into Excel / Google Sheets / notes).
     */
    fun buildStatementTableTsv(
        title: String,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String>? = null,
    ): String = buildString {
        if (title.isNotBlank()) {
            appendLine(cleanTsvCell(title))
        }
        appendLine(headers.joinToString("\t") { cleanTsvCell(it) })
        rows.forEach { row ->
            appendLine(row.joinToString("\t") { cleanTsvCell(it) })
        }
        if (totalsRow != null && totalsRow.isNotEmpty()) {
            appendLine(totalsRow.joinToString("\t") { cleanTsvCell(it) })
        }
    }.trimEnd()

    /**
     * Builds readable multi-line share text for messaging apps (WhatsApp / Telegram).
     */
    fun buildStatementShareText(
        title: String,
        businessName: String,
        dateIso: String,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String>? = null,
    ): String = buildString {
        if (businessName.isNotBlank()) appendLine("*$businessName*")
        appendLine("📊 $title — $dateIso")
        appendLine("────────────────")
        if (rows.isEmpty()) {
            appendLine("لا توجد بيانات مسجّلة.")
        } else {
            rows.forEachIndexed { rIdx, row ->
                val parts = headers.mapIndexedNotNull { cIdx, h ->
                    val v = row.getOrNull(cIdx)?.trim().orEmpty()
                    if (v.isEmpty() || h == "#") null else "$h: $v"
                }
                appendLine("${rIdx + 1}) ${parts.joinToString(" | ")}")
            }
        }
        if (totalsRow != null && totalsRow.isNotEmpty()) {
            appendLine("────────────────")
            val totParts = headers.mapIndexedNotNull { cIdx, h ->
                val v = totalsRow.getOrNull(cIdx)?.trim().orEmpty()
                if (v.isEmpty() || h == "#") null else "$h: $v"
            }
            if (totParts.isNotEmpty()) appendLine(totParts.joinToString(" | "))
        }
    }.trimEnd()

    /**
     * Builds a self-contained printable RTL HTML statement sheet inspired by the reference HTML app.
     */
    fun buildStatementHtmlDocument(
        title: String,
        businessName: String,
        dateIso: String,
        headers: List<String>,
        rows: List<List<String>>,
        totalsRow: List<String>? = null,
        accentHex: String = "#0f766e",
    ): String {
        val esc = AddonProfileLockStore.Companion::safeHtmlEscape
        val headCells = headers.joinToString("") { "<th>${esc(it)}</th>" }
        val bodyRows = if (rows.isEmpty()) {
            "<tr><td colspan=\"${headers.size.coerceAtLeast(1)}\" class=\"empty\">لا توجد بيانات</td></tr>"
        } else {
            rows.joinToString("\n") { row ->
                val tds = headers.indices.joinToString("") { c ->
                    "<td>${esc(row.getOrNull(c).orEmpty())}</td>"
                }
                "<tr>$tds</tr>"
            }
        }
        val footHtml = if (totalsRow != null && totalsRow.isNotEmpty()) {
            val fds = headers.indices.joinToString("") { c ->
                "<td>${esc(totalsRow.getOrNull(c).orEmpty())}</td>"
            }
            "<tfoot><tr>$fds</tr></tfoot>"
        } else ""

        return "<!doctype html><html lang=\"ar\" dir=\"rtl\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<title>${esc(title)}</title>" +
            "<style>*{box-sizing:border-box}body{margin:0;padding:16px;font-family:Tajawal,Tahoma,Arial,sans-serif;background:#eef2f7;color:#1f2937}" +
            ".sheet{max-width:1100px;margin:0 auto;background:#fff;border-radius:14px;padding:18px;box-shadow:0 2px 10px rgba(0,0,0,.08)}" +
            "header{display:flex;justify-content:space-between;align-items:center;border-bottom:2px solid ${esc(accentHex)};padding-bottom:10px;margin-bottom:14px;flex-wrap:wrap;gap:8px}" +
            "h1{margin:0;font-size:18px;color:${esc(accentHex)}}.meta{font-size:12px;color:#64748b}" +
            ".tablewrap{overflow-x:auto;border-radius:10px}table{width:100%;border-collapse:collapse;font-size:13px}" +
            "th,td{border:1px solid #e2e8f0;padding:8px 7px;text-align:center;white-space:nowrap}" +
            "th{background:#f1f5f9;color:#334155}tbody tr:nth-child(even){background:#f8fafc}" +
            "tfoot td{background:#f1f5f9;font-weight:800;color:#0f172a}.empty{color:#94a3b8;padding:24px}" +
            ".btn{border:0;background:${esc(accentHex)};color:#fff;padding:8px 16px;border-radius:8px;font-weight:700;cursor:pointer;margin-top:12px}" +
            "@media print{body{background:#fff;padding:0}.sheet{box-shadow:none}.btn{display:none}}</style></head>" +
            "<body><div class=\"sheet\"><header><div><h1>${esc(title)}</h1>" +
            "<div class=\"meta\">${esc(businessName)}</div></div>" +
            "<div class=\"meta\">التاريخ: ${esc(dateIso)}</div></header>" +
            "<div class=\"tablewrap\"><table><thead><tr>$headCells</tr></thead>" +
            "<tbody>$bodyRows</tbody>$footHtml</table></div>" +
            "<button class=\"btn\" onclick=\"window.print()\">طباعة الكشف</button></div></body></html>"
    }
}
