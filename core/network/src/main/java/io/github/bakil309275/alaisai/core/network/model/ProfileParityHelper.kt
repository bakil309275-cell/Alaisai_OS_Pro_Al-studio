package io.github.bakil309275.alaisai.core.network.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure, unit-testable parity helpers for Profile & Account (`src/community.js` lines 784–943).
 */
object ProfileParityHelper {

    const val KIND_PERSON = "person"
    const val KIND_BUSINESS = "business"
    const val KIND_COMPANY = "company"
    const val KIND_PRO = "pro"

    val ALL_ACCOUNT_KINDS: List<String> = listOf(
        KIND_PERSON,
        KIND_BUSINESS,
        KIND_COMPANY,
        KIND_PRO,
    )

    const val MAX_NAME_LEN = 40
    const val MAX_BIO_LEN = 600
    const val MAX_EMAIL_LEN = 80
    const val MAX_PHONE_LEN = 25
    const val MAX_AVATAR_DATA_URL_LEN = 90_000
    const val TARGET_AVATAR_PX = 192
    const val TARGET_AVATAR_LIMIT_BYTES = 60_000

    fun accountKindLabel(kind: String): String = when (kind) {
        KIND_BUSINESS -> "🏪 تاجر / نشاط تجاري"
        KIND_COMPANY -> "🏢 شركة أو مؤسسة"
        KIND_PRO -> "👨‍⚕️ مختص (طبيب، محامٍ، مهندس…)"
        else -> "👤 شخصي"
    }

    fun accountKindShortLabel(kind: String): String = when (kind) {
        KIND_BUSINESS -> "🏪 تاجر"
        KIND_COMPANY -> "🏢 شركة"
        KIND_PRO -> "👨‍⚕️ مختص"
        else -> "👤 شخصي"
    }

    fun avatarInitial(name: String): String {
        val clean = name.trim()
        return if (clean.isEmpty()) "؟" else clean.take(1)
    }

    fun shouldShowEmailVerifyBanner(user: UserPrivateDto, emailVerifyNeeded: Boolean): Boolean {
        if (emailVerifyNeeded) return true
        return user.ver == 0 && (!user.email.isNullOrBlank())
    }

    fun isValidSixDigitCode(code: String): Boolean {
        val clean = code.trim()
        return clean.length == 6 && clean.all { it in '0'..'9' }
    }

    fun isCurrentDevice(did: String, currentDid: String): Boolean {
        return did.isNotBlank() && currentDid.isNotBlank() && did == currentDid
    }

    fun canRemoveDevice(did: String, currentDid: String, totalDevices: Int): Boolean {
        if (totalDevices < 2) return false
        return !isCurrentDevice(did, currentDid)
    }

    fun friendBadgeLabel(friend: String): String = when (friend) {
        "friends" -> "🤝 صديق"
        "sent" -> "⏳ طلب مُرسَل"
        "incoming" -> "📩 أرسل لك طلباً"
        else -> ""
    }

    fun formatArabicDate(tsMillis: Long): String {
        if (tsMillis <= 0L) return ""
        val sdf = SimpleDateFormat("d MMMM yyyy", Locale("ar"))
        return sdf.format(Date(tsMillis))
    }

    fun formatTimeAgoArabic(tsMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (tsMillis <= 0L) return ""
        val diff = (nowMillis - tsMillis).coerceAtLeast(0L)
        val mins = (diff + 30_000L) / 60_000L
        return when {
            mins < 1L -> "الآن"
            mins < 60L -> "$mins د"
            mins < 1440L -> "${(mins + 30L) / 60L} س"
            else -> "${(mins + 720L) / 1440L} يوم"
        }
    }

    fun contactSummary(email: String?, phone: String?): String {
        return listOfNotNull(
            email?.trim()?.takeIf { it.isNotEmpty() },
            phone?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
    }
}
