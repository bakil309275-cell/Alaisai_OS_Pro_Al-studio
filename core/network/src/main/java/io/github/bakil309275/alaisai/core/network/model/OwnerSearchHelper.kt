package io.github.bakil309275.alaisai.core.network.model

/**
 * Pure JVM Arabic-normalized quick section search for the Owner Dashboard.
 *
 * Parity with `reference/Alaisai_OS_Pro_v2.33.2/src/ownersearch.js` (lines 9, 30–49, 66–68).
 */
object OwnerSearchHelper {

    data class QuickSection(
        val id: String,
        val icon: String,
        val titleAr: String,
        val keywords: String,
    )

    private val DIACRITICS_RE = Regex("[\u064B-\u065F\u0670\u0640]")
    private val ALEF_RE = Regex("[أإآٱ]")
    private val WS_RE = Regex("\\s+")

    const val SEC_CARDS = "cards"
    const val SEC_PAYOUTS = "payouts"
    const val SEC_INBOX = "inbox"
    const val SEC_SUBS = "subs"
    const val SEC_GUARD = "guard"
    const val SEC_ALERTS = "alerts"
    const val SEC_ADS = "ads"
    const val SEC_AGENTS = "agents"
    const val SEC_REPORTS = "reports"
    const val SEC_USERS = "users"
    const val SEC_BACKUPS = "backups"
    const val SEC_CHANNEL = "channel"
    const val SEC_GITFLASH = "gitflash"

    val QUICK_SECTIONS: List<QuickSection> = listOf(
        QuickSection(SEC_GUARD, "🛡", "صندوق الحارس والدعم", "الحارس رسائل كلود الرصد البلاغات الامان مساعدة أجهزة جديدة تحقق دخول"),
        QuickSection(SEC_SUBS, "🔑", "طلبات الاشتراك المعلّقة", "اشتراك طلب موافقة رمز تفعيل إثبات دفع"),
        QuickSection(SEC_CHANNEL, "⚙️", "إعدادات القناة المتقدمة", "قناة نشر خطط مدد أسعار تواصل أرشفة تنظيف سياسات"),
        QuickSection(SEC_USERS, "👥", "الحسابات المسجلة", "حسابات مستخدمين أعضاء حظر حذف"),
        QuickSection(SEC_REPORTS, "🚩", "منشورات عليها بلاغات", "بلاغ بلاغات منشور مبلغ إخفاء حذف"),
        QuickSection(SEC_INBOX, "📩", "صندوق الوارد الكامل", "وارد رسائل تواصل بلاغ دعم"),
        QuickSection(SEC_ADS, "🎬", "إعلانات الفيديو والمكافآت", "إعلان إعلانات فيديو مكافأة هدية رصيد"),
        QuickSection(SEC_CARDS, "🎟", "كروت الشحن والطباعة", "كارت كروت شحن باقة طباعة PDF A4"),
        QuickSection(SEC_PAYOUTS, "💸", "طلبات السحب والعمولات", "سحب عمولة رصيد دفع رفض اعتماد"),
        QuickSection(SEC_AGENTS, "🏪", "الوكلاء ونقاط البيع", "وكيل وكلاء نقاط بيع بحث"),
        QuickSection(SEC_ALERTS, "🚨", "تنبيهات الأمان وتجاوز الحد", "تنبيه تنبيهات أمان هجوم تخمين تحويل حد تدقيق"),
        QuickSection(SEC_BACKUPS, "💾", "النسخ الاحتياطية على الخادم", "نسخ احتياطي استعادة خادم"),
        QuickSection(SEC_GITFLASH, "⚡", "GitFlash (للمالك فقط)", "فلاش جت رفع مستودع جيت هب نشر"),
    )

    /** Matches `norm()` in `src/ownersearch.js:9`. */
    fun normalizeArabic(raw: String): String = raw
        .lowercase()
        .replace(DIACRITICS_RE, "")
        .replace(ALEF_RE, "ا")
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace('ؤ', 'و')
        .replace('ئ', 'ي')
        .trim()

    fun filterQuickSections(
        query: String,
        includeGitFlash: Boolean = true,
        limitWhenSearching: Int = 8,
    ): List<QuickSection> {
        val pool = if (includeGitFlash) QUICK_SECTIONS else QUICK_SECTIONS.filterNot { it.id == SEC_GITFLASH }
        val normalized = normalizeArabic(query)
        if (normalized.isEmpty()) return pool
        val tokens = normalized.split(WS_RE).filter { it.isNotEmpty() }
        return pool.filter { sec ->
            val hay = normalizeArabic("${sec.titleAr} ${sec.keywords}")
            tokens.all { hay.contains(it) }
        }.take(limitWhenSearching.coerceAtLeast(1))
    }
}
