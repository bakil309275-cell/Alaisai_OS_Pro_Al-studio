package io.github.bakil309275.alaisai.core.security.version

import kotlinx.serialization.Serializable

/**
 * Unified version and changelog reference matching `/android-native/` baseline (`2.33.2`, `versionCode = 23320`).
 *
 * Verified against `reference/Alaisai_OS_Pro_v2.33.2/` where `src/version.js`, `package.json`,
 * and `release-manifest.json` all align on `2.33.2`.
 */
@Serializable
data class ChangelogEntry(
    val version: String,
    val date: String,
    val items: List<String>,
)

object AppVersionInfo {
    const val BASELINE_VERSION = "2.33.2"
    const val NATIVE_VERSION_NAME = "2.33.2-native-alpha1"
    const val NATIVE_VERSION_CODE = 23320
    const val LEGACY_WEB_VERSION_JS = "2.33.2"

    const val VERSION_CONFLICT_NOTE =
        "المرجع الرسمي المعتمد هو Alaisai OS Pro v2.33.2 (main @ b6a2f2744130b74419724b2abb4caebb7329e4b0) حيث تتطابق src/version.js وpackage.json وrelease-manifest.json عند 2.33.2."

    val CHANGELOG: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "2.33.2",
            date = "2026-12-22",
            items = listOf(
                "ترقية المرجع الرسمي المعتمد إلى Alaisai OS Pro v2.33.2 (commit b6a2f2744130b74419724b2abb4caebb7329e4b0).",
                "المرحلة 1: إعادة البناء الدقيق للهوية البصرية (الألوان الداكنة/الفاتحة، تدرجات 135°، خط Tajawal الأصلي، شاشة #splash، شريط الحالة الأصلي بأيقونات الرموز وساعة عربية 12 ساعة، ورموز .eco-*).",
                "إضافة تجهيز اختبارات لقطات الشاشة الأصلية عبر Roborazzi + Robolectric (بانتظار التشغيل الخارجي عبر GitHub Actions).",
            ),
        ),
        ChangelogEntry(
            version = "2.30.0",
            date = "2026-12-21",
            items = listOf(
                "خط الأساس الأصلي Android (Kotlin + Jetpack Compose + Material 3 RTL) بـ 13 وحدة Gradle.",
                "الأمان: استبدال security-crypto بـ Android Keystore + Google Tink + DataStore، وتشفير PBKDF2 بـ 600,000 دورة وغلاف alaisai-backup v2.",
                "الإضافات والخزنة: مدقق حزم .alaisai-addon.json وخزنة filesDir + Room v3 ومشغّل التوافق المعزول (7b) وNative Plugin SDK v1 (7c).",
                "المزامنة والسحابة: مركز السحابة المتعدد (WebDAV بقواعد davOk، العيسائي كلاود alc_، Google Drive، SAF) وجدولة WorkManager وسياسة المرآة/الأساسي.",
                "المجتمع والوسائط والمستكشف: رفع مجزّأ مستأنَف مع Media3/ExoPlayer وكاش محلي، المستكشف الآمن، شجرة 5 مستويات، فك ZIP محلي ضد Zip Slip، وطبقة المحادثة المباشرة.",
                "التحديثات والاختبارات: محرك التحقق من التحديثات الأصلية (HTTPS + SHA-256 + التراجع الآمن) وحزمة اختبارات التكافؤ مع fixture legacy-backup-v1.json.",
            ),
        ),
        ChangelogEntry(
            version = "2.22.0",
            date = "2026-12-14",
            items = listOf(
                "ربط العيسائي كلاود: خيار رسمي في مساحات التخزين والتخزين الأساسي (مرآة/أساسي) مع تشفير النسخ قبل الرفع.",
            ),
        ),
        ChangelogEntry(
            version = "2.21.28",
            date = "2026-12-14",
            items = listOf(
                "رفع صعوبة تجزئة كلمة مرور الإدارة والنسخ الاحتياطية إلى 600 ألف جولة PBKDF2 مع توافق القراءة للنسخ القديمة.",
            ),
        ),
        ChangelogEntry(
            version = "2.21.26",
            date = "2026-12-13",
            items = listOf(
                "تشديد WebDAV لمنع HTTP لعناوين الإنترنت العامة مع السماح للشبكة المحلية فقط.",
            ),
        ),
        ChangelogEntry(
            version = "2.19.0",
            date = "2026-12-03",
            items = listOf(
                "التخزين الأساسي (مرآة/أساسي) بنسخ تلقائي واستعادة وتشفير اختياري بكلمة مرور.",
            ),
        ),
        ChangelogEntry(
            version = "2.17.0",
            date = "2026-11-29",
            items = listOf(
                "الأصدقاء المباشر: متصل الآن، يكتب الآن، رسائل نصية ومقاطع صوتية، وخصوصية الحالة.",
            ),
        ),
        ChangelogEntry(
            version = "2.0.0",
            date = "2026-10-11",
            items = listOf(
                "التأسيس الأول: تجزئة كلمات المرور وعزل التطبيقات والنسخ الاحتياطي المشفّر والوضع الداكن/الفاتح.",
            ),
        ),
    )

    fun latestEntry(): ChangelogEntry = CHANGELOG.first()
}

/**
 * Ensures the "What's New" dialog is shown exactly once per `versionCode` (mirroring `src/version.js`).
 */
class WhatsNewGate(
    private val currentVersionCode: Int = AppVersionInfo.NATIVE_VERSION_CODE,
) {
    fun shouldShow(lastSeenVersionCode: Int): Boolean =
        lastSeenVersionCode < currentVersionCode

    fun markSeen(): Int = currentVersionCode

    fun entryForVersion(version: String = AppVersionInfo.BASELINE_VERSION): ChangelogEntry? =
        AppVersionInfo.CHANGELOG.firstOrNull { it.version == version }
}
