# Alaisai OS Pro — Native Android (`Alaisai_OS_Pro_Native`)

**تطبيق أندرويد أصلي حقيقي ومتكامل (Native Android App)** مبني بالكامل بـ **Kotlin + Jetpack Compose + Material 3 (RTL / LTR) + Hilt + Room v3 + Paging 3 + Media3/ExoPlayer + WorkManager + FCM**.

> **تنبيه الاستقلالية:** هذا المستودع يمثّل نسخة **Android Native الأصلية الكاملة** من **Alaisai OS Pro**، ومحتوى مجلد `/android-native/` هنا يمثّل **جذر المشروع مباشرةً**.

- **Package / Application ID:** `io.github.bakil309275.alaisai`
- **الإصدار الحالي:** `2.33.2-native` (`versionCode = 23320`، مطابق للمرجع `2.33.2`)
- **حالة الجودة والفحوص (`Alaisai_OS_Pro_Al-studio`):** **SonarCloud** (`0` أخطاء برمجية — Reliability **`A`** · `0` روائح كود — Maintainability **`A`** · `0` نقاط أمنية حسّاسة · `0.8%` تكرار فقط)، و**GitHub Actions** (`verify` ✅ · `build` ✅).
- **Firebase Project:** `Alaisai-Pro` (FCM بدلاً من Web Push)
- **مواءمة المرجع:** يتطابق `src/version.js` في النسخة المرجعية الحالية عند `2.33.2`.
- **مطابقة `push.js`:** ملف `tools/worker/push.js` (`71` سطراً) متوفر في النسخة المرجعية وتطابقه واجهة `PushApi.kt` حرفياً (يلزم فقط أسرار Firebase للتسليم الحي).

## الوحدات الـ 13 المربوطة داخل `:app`
- **النواة (`:core:*`):** `:core:design` (`Tajawal` + `AlaisaiI18n` `RTL`/`LTR` — **1,577** مفتاح ترجمة فريداً، + `AlaisaiDialogFrame` بسقف ارتفاع يمنع تداخل الحوارات مع شريط الهاتف)، `:core:security` (Android Keystore + Google Tink `1.16.0` + DataStore لخزينة الجلسة وكروت `مشترياتي` + `AlaisaiCryptoEngine` PBKDF2 `600k` / `alaisai-backup v2` + `NativeUpdateEngine` + `AppVersionInfo`)، `:core:network` (**127** دالة Retrofit — تغطية **82/82** لمسارات Worker + `DeviceVerificationLogic` + `ProfileParityHelper` + `Batch20ParityHelper` + `RewardedAdHelper` مع ربط جهات الاستهداف `geo` وبوابات فرض الفيديو + `AlaisaiErrorFormatter` + `PostComposerParityHelper` + `ChannelSettingsHelper` + `SafeUrlHelper` + `OwnerSearchHelper` + `OwnerAccessHelper` + `RelayFailoverInterceptor`)، `:core:database` (Room `v3` — 12 جدولاً + `MIGRATION_2_3`)، `:core:media` (Media3/ExoPlayer + `GlobalPipController` للنافذة العائمة فوق التطبيق وزر الرئيسية + كاش محلي + `ResumableUploadEngine` + `UploadWorkScheduler`).
- **الميزات (`:feature:*`):** `:feature:feed` (الموجز + محرر النشر والوجهات الخارجية + `ChatModels`/`ChatController`/`ChatScreen`)، `:feature:wallet` (المحفظة بأقسام مطوية افتراضياً وقوائم منسدلة للهدايا والدفع، `مشترياتي` المشفّرة بـ Tink، الهدايا مع فرض معاينة الفيديو الإعلاني قبل الإرسال عند تفعيل البوابة، الوكلاء، الإعلانات الممولة والمكافآت وإعلانات الفيديو الحقيقية عبر Media3/ExoPlayer مع حراسة المؤقت ومطالبة `v1/eco/reward` بالمعرّف النصي، المتجر والباقات المدفوعة `v1/eco/spend`)، `:feature:owner` (لوحة منظّمة في 7 تبويبات واضحة: `نظرة عامة` · `الإعلانات والاستهداف` · `الكروت والمالية` · `الوكلاء والقناة` · `الوارد والبلاغات` · `الحماية والتدقيق` · `المستخدمون`، الرقابة واعتماد أجهزة الدخول الجديدة `newdevice`، البحث الشامل المطبّع عربياً مع الأقسام السريعة والتبديل التلقائي للتبويب، قوائم مطوية افتراضياً وتحديد متعدد، إخفاء ومسح واستعادة تنبيهات `eco_audit` محلياً، صندوق الوارد الكامل `v1/inbox`، أجهزة الاختبار `testdev`، محرر إعلانات الفيديو بقوائم منسدلة مدمجة وجهات استهداف جغرافية ورقمية `geo` ورفع متدفّق إلى R2 وزر **`🚀 حفظ ونشر`** للخادم والعملاء وحوارات `decorFitsSystemWindows = true` فوق أزرار الهاتف، إعدادات القناة المتقدمة `channel.json`، GitFlash للمالك فقط، مسح البلاغات، النسخ الاحتياطية على الخادم، الاقتصاد، طباعة الكروت A4 PDF)، `:feature:explorer` (المستكشف + شجرة 5 مستويات + `SafeZipExtractor`)، `:feature:addons` (`AddonPackageValidator` + `VaultStorageEngine` + `AddonProfileLockStore` للملف الشخصي والصورة والترحيب وقفل PBKDF2 + `Native Plugin SDK v1`)، `:feature:sync` (GitFlash Sync موحّد مغلق افتراضياً مع التثبيت التدريجي بالدفعات `commitInChunks` + `uploadFilesInChunks` + `UploadProgressStore` لحفظ التقدم واستئناف الرفع على GitHub والعيسائي كلاود + لوحة مزامنة موحّدة + RepoAddons + `MultiCloudHub` + متصفح WebDAV وSAF + `MirrorPolicyEngine` + `SyncWorkScheduler`)، `:feature:compat-runtime` (مشغّل معزول داخلي لتشغيل حزم `.alaisai-addon.json` الخارجية دون أزرار توافق في الواجهة).

## البناء والاختبارات عبر GitHub Actions
توجد **3** مسارات عمل جاهزة داخل `.github/workflows/`:
1. **`.github/workflows/android-ci.yml`** — يعمل تلقائياً عند `push` / `pull_request` / `workflow_dispatch`:
   - يحرس خلو `gradle/libs.versions.toml` من التبعيات غير المستقرة (`alpha`/`beta`/`rc`) ومن مراجع `security-crypto` المهملة.
   - يجمّع `:app` والوحدات الـ 13، ويشغّل `lintDebug`، ويتحقق صراحةً من تقارير XML لحزم الاختبار الـ **40** كافة (بما فيها `AddonProfileLockStoreTest` و`UploadProgressStoreTest` و`OwnerSearchHelperTest` و`SafeUrlHelperTest` و`ChannelSettingsHelperTest` و`AlaisaiErrorFormatterTest` و`PostComposerParityHelperTest` و`RewardedAdHelperTest` و`AlaisaiCloudGitFlashEngineTest` و`Batch20ParityHelperTest` و`ProfileParityHelperTest` و`DeviceVerificationLogicTest` و`GlobalPipGeometryAndControllerTest` و`MockWebServer` للعقود واعتماد المالك و`RelayFailover` وWebDAV وAlaisai Cloud وGitHub/GitFlash واختبارات المتجر والمكافآت وطباعة الكروت A4 — انظر [`TEST_PARITY_MAP.md`](./TEST_PARITY_MAP.md)).
2. **`.github/workflows/native-apk.yml`** — بناء APK (`debug` أو `release` موقّع + `.aab`) ورفع المخرج كـ Artifact باسم `alaisai-native-android`.
3. **`.github/workflows/native-screenshots.yml`** — تشغيل اختبارات واجهة Compose التفاعلية **`AlaisaiComposeUiInteractionTest`** (Robolectric، دون محاكي) + تسجيل **19** لقطة Compose حقيقية عبر Roborazzi + Robolectric (الوضع الداكن والفاتح، جوال وعريض، عربي `RTL` وإنجليزي `LTR`، بالإضافة إلى `s16` لرأس المنصة المضغوط و`s17` لشريط زمن الفيديو `LTR` و`s18` لسياسة الخصوصية و`s19` لدليل حذف الحساب).

### الأسرار المطلوبة في GitHub Secrets (لا تُرفع في Git أبداً)
- `FIREBASE_GOOGLE_SERVICES_B64`: ملف `app/google-services.json` مرمّزاً بـ Base64 (يُفكّ مؤقتاً أثناء البناء ثم يُحذف).
- لإصدارات `release` الموقّعة: `ANDROID_KEYSTORE_B64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

## التشغيل محلياً عبر Android Studio
- افتح جذر المستودع مباشرةً في Android Studio (JDK 17، Android SDK 35+، `minSdk = 24`, `targetSdk = 35`).
- راجع الوثائق المرجعية: [`BASELINE.md`](./BASELINE.md) · [`PARITY_MATRIX.md`](./PARITY_MATRIX.md) · [`CHANGELOG.md`](./CHANGELOG.md) · [`TEST_PARITY_MAP.md`](./TEST_PARITY_MAP.md) · [`NATIVE_PLUGIN_SDK.md`](./NATIVE_PLUGIN_SDK.md).
- أبقِ `FCM_SERVICE_ACCOUNT` حصراً في أسرار Cloudflare Worker.
