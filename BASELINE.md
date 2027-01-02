# وثيقة تثبيت النسخة المرجعية — Alaisai OS Pro Native (`BASELINE.md`)

> **حالة هذه الوثيقة:** مُثبَّتة (الخطوة 1 — توثيق وتثبيت المرجع فقط)
> **سياسة المستودع الأصلي:** **للقراءة فقط (Read-Only)** — يُمنع تعديل أو دفع أي ملف خارج `/android-native/`.

---

## 1. الإصدار المرجعي المعتمد (Baseline Version)

| البند | القيمة المعتمدة |
| --- | --- |
| **الإصدار المرجعي الموحّد (Baseline)** | **`2.33.2`** |
| **إصدار تطبيق Android Native الحالي** | `versionName = "2.33.2-native"` / `versionCode = 23320` (`android-native/app/build.gradle.kts`) — تطبيق أندرويد أصلي متكامل |
| **`applicationId` / `namespace`** | `io.github.bakil309275.alaisai` |
| **اسم التطبيق** | `العيسائي برو` |
| **لون الخلفية المرجعي** | `#0b1124` (من `native/capacitor.config.json`) |
| **نطاق الخادم الرئيسي (Worker)** | `https://alaisai-pro-api.bakil309275.workers.dev/` |
| **الوسيط الاحتياطي (Relay Failover)** | `https://alaisai-relay-vercel-v2-6hoz.vercel.app/` |
| **واجهة العيسائي كلاود** | `https://alaisai-cloud.bakil309275.workers.dev/api/` |
| **حالة المجلد `native/` في الأصل** | غلاف **Capacitor 8** فقط (`webDir: "www"`, `androidScheme: "https"`) — مرجع للـ `appId` والأذونات والخلفية فقط، ولا يُستخدم كمعمارية Compose |

---

## 2. توثيق تعارض الإصدارات داخل المستودع الفعلي

عند فحص المستودع للقراءة فقط، وُجد **تضارب إصدارات صريح** يجب أن يكون معروفاً ومثبّتاً قبل أي تنفيذ لاحق:

| المصدر / الملف | الإصدار المسجّل | الحجم / الدليل الفني | الملاحظة |
| --- | --- | --- | --- |
| `package.json` | **`2.22.0`** | 20 سطراً | آخر إصدار موثّق في حزمة الويب |
| `src/version.js` | **`2.22.0`** | 285 سطراً (`window.APP_VERSION = '2.22.0'`) | يوثّق في `2.21.28` رفع PBKDF2 إلى `600,000` دورة، وفي `2.22.0` ربط Alaisai Cloud |
| `release-manifest.json` | **`2.22.0`** | 2 سطر / بصمات الملفات | يُستخدم سابقاً لتحديثات Capacitor OTA |
| `CHANGELOG.md` | **`2.22.0`** | مؤرّخ `2026-12-14` | يوثّق `acloud` واختبار `e2e42.py` |
| `tools/worker/worker.js` | نسخة أقدم بدون `eco`/`push` | **1,651 سطراً** / **53** مسار `/v1/` | لا يستورد `./eco.js` ولا `./push.js` |
| `public/assets/aistudio/worker_c3a0b9d2.js` | **حزمة الخادم الأحدث (`2.30.0`)** | **1,897 سطراً** / **54** مسار `/v1/` | يستورد `./eco.js` و`./push.js` ويدعم `devices`, `guard`, `claude`, `search` |
| `public/assets/aistudio/eco_7ef9d864.js` | **وحدة المنظومة المالية (`2.30.0`)** | **395 سطراً** / **29** مسار `/v1/` | المحفظة، كروت الشحن، الهدايا، طلبات السحب، و`pushStatus` |
| `android-native/app/build.gradle.kts` | **`2.33.2-native`** | `versionCode = 23320` | تطبيق أندرويد أصلي متكامل يطابق المرجع `2.33.2` |

> **القرار الهندسي المعتمد:** يُثبَّت خط الأساس على **`2.30.0`** باعتباره يمثّل العقد الأحدث للخادم (`worker_c3a0b9d2.js` + `eco_7ef9d864.js`) مع كامل وظائف واجهة الويب الموثّقة حتى `2.22.0`، ولا يُرجع إلى `tools/worker/worker.js` القديم في أي تصميم لواجهات الشبكة.

### حالة ملفات المرجع في اللقطة الحالية (`v2.33.2`)
- **ملف `tools/worker/push.js` (`71` سطراً) متوفر ومطابق حرفياً:** يعرّف المسارات الأربعة `/v1/push/register` و`/v1/push/owner` و`/v1/push/off` و`/v1/push/status`، وتطابقه واجهة `PushApi.kt` بالكامل. (يتطلب التسليم الحي على الهاتف فقط تزويد `FIREBASE_GOOGLE_SERVICES_B64` و`FCM_SERVICE_ACCOUNT` في أسرار GitHub/Cloudflare.)
- **مواءمة الإصدار:** `src/version.js` في النسخة المرجعية الحالية `v2.33.2` يطابق `BASELINE_VERSION = 2.33.2` بالكامل.
- **مؤشرات النسخة الحالية (الدفعة هـ + إصلاح حواف الحوارات فوق أزرار الهاتف — بعد تأكيد نجاح الدفعة د باللون الأخضر على `aace0ce2`):** **`218`** ملف Kotlin (**155** رئيسي + **62** اختبار JVM + **1** `androidTest`)، **`62/62`** حزمة اختبار JVM مفعّلة ومطابَقة 1:1 في `android-ci.yml` (**`337`** حالة `@Test`) + `AlaisaiDeviceSmokeTest` (**`5`** اختبارات دخان)، إضافة `AlaisaiSafeInsets.kt` و`alaisaiDialogSafePadding()` عبر **71** موضع حوار + `LegalInfoDialog` + `QuickBrowserAddonWindow` + `ExplorerScreen` + `ModalBottomSheet` في `FeedScreen` + عناصر تحكم الفيديو الكامل، تفكيك `OwnerDashboardDialogs.kt` و`WorkspaceUiModels.kt`، تفعيل اختبارات `:core:design` (`AlaisaiI18nIntegrityTest`, `AlaisaiSafeInsetsTest`) وإضافة `OwnerUiStateParityTest`، وتوثيق تحصين `verifyGoogleToken` في `docs/WORKER_GOOGLE_AUTH_HARDENING.md`. *(حالة البناء المحلي: `BUILD VERIFIED: NO` لعدم توفّر JDK/Android SDK؛ بانتظار التحقق عبر GitHub Actions.)*

---

## 3. جرد المرجع الأصلي مقابل المشروع الأصلي (Android Native)

### أ. المستودع الأصلي (للقراءة فقط)
- **ملفات `src/*.js` + `src/lang/en.js`:** **33 ملفاً** (إجمالي سطور `src/` + `package.json` + `index.html` + `server.js` = **7,788 سطراً**).
- **حزمة الخادم الأحدث:** `worker_c3a0b9d2.js` (1,897 سطراً) + `eco_7ef9d864.js` (395 سطراً).
- **مساعد Claude:** `claude/ui.js` (100 سطر)، `claude/persona.json` (16 سطراً)، `claude/guard-rules.json` (19 سطراً)، `claude/README.md` (29 سطراً)، و`claude/knowledge/` (**19 ملفاً**).
- **الإضافات الجاهزة (`addons/`):** **8 إضافات كاملة** (HTML/CSS/JS/WOFF2/مكتبات محلية).
- **الاختبارات الآلية (`tests/`):** **41 ملف `e2e*.py`** + `audit.py` + `run.mjs` + خوادم محاكاة (`gh_mock.py`, `webdav_mock.mjs`, `acloud_mock.mjs`) + `tests/fixtures/legacy-backup-v1.json`.
- **الوثائق (`docs/`):** `ANDROID_APK.md`, `ANDROID_STUDIO.md`, `LAUNCH_KIT.md`, `OWNER_GUIDE.md`, `PERSONAL_SERVER.md`.
- **التحكم والكتالوج:** `control/channel.json`, `catalog/index.json` + `catalog/addons/` (8 حزم `.alaisai-addon.json`).

### ب. مشروع `/android-native/` الحالي (بعد الدفعة #18.1: إصلاح بناء CI + اكتمال التحقق عند الدخول من جهاز جديد + الاستعانة بالمالك + إصلاح `newdevice` + إشعار الدخول بضغطة واحدة ← 1,008 مفاتيح ترجمة و29 حزمة اختبار)
- **عدد ملفات Kotlin:** **146 ملف `.kt`** (**115** إنتاجي + **31** اختباري؛ تشمل `DeviceVerificationLogic.kt` و`DeviceVerificationLogicTest.kt` الجديدة، `GlobalPipController.kt` و`GlobalPipOverlay.kt` و`GlobalPipGeometryAndControllerTest.kt`، `A4CardPdfPrinter.kt`، `FeedVideoOverlays.kt`، `AlaisaiCryptoEngine` + `AddonPackageValidator` + `LocalAddonPackageStore` + `FileAddonKvStore` + `VaultStorageEngine` + `:feature:compat-runtime` (7b) + `CompatAddonSandboxView` + `Native Plugin SDK v1` (7c) + `EncryptedGitHubSyncEngine` + `OkHttpGitHubHttpTransport` + `SyncConfigHelper` + `RollingBackupStore` + `GitFlashTreeHelper` + `GitFlashWindow` + ربط `RepoAddonsMirrorEngine` + ربط `WorkManagerSyncScheduler`/`SyncWorkerBridge` + مركز السحابة المتعدد 9c وربط `SAF`/`putEncrypted` + متصفح ملفات WebDAV وSAF الحقيقي + الرفع المجزّأ ومخزن نقاط الحفظ الدائم `FileUploadCheckpointStore` وكاش/حالة الفيديو + `:feature:explorer` + `NativeUpdateEngine` + `AppVersionInfo`/`WhatsNewGate` + `ChatModels`/`ChatController`/`ChatScreen` + `MirrorPolicyEngine` + المالية والمحفظة والإعلانات والمكافآت ومتجر الصرف مع الاستهداف الجغرافي السريع `:feature:wallet` + لوحة المالك والنسخ الاحتياطية ومسح البلاغات وطباعة الكروت A4 PDF واعتماد أجهزة الدخول الجديدة `newdevice` `:feature:owner` + عقود الاقتصاد 31/31 + حارس الجهاز الموثوق وطلب اعتماد المالك 24 ساعة وإشعار الدخول المباشر بضغطة واحدة + متصفح التخزين المحلي Room في `AdminTab.STORAGE` + إدارة أذونات Android الحية + تعريب `tr()` عبر **1,008** مفاتيح ترجمة فريدة + حزم الإضافات الـ 9 في `assets/addons/`).
- **عدد وحدات Gradle (13 وحدة مربوطة جميعها داخل `:app`):** `:app`, `:core:design`, `:core:security`, `:core:network`, `:core:database`, `:core:media`, `:feature:feed`, `:feature:wallet`, `:feature:owner`, `:feature:explorer`, `:feature:addons`, `:feature:sync`, `:feature:compat-runtime`.
- **خطة الفصل اللاحق الاختيارية:** **`:feature:admin`** يُفصل لاحقاً إذا تجاوز `AdminControlWindow.kt` (الموجود حالياً داخل `:app`) حدود الصيانة أو عند إضافة خدمات نسخ/استعادة ومراقبة موسّعة.
- **جداول Room الحالية (`AlaisaiDatabase` **version = 3** مع `MIGRATION_2_3` — 12 كياناً):** `posts`, `feed_remote_keys`, `post_reactions`, `draft_posts`, `outbox_actions`, `installed_addons`, `desktop_shortcuts`, `notes_items`, `local_logs`, `cloud_sources`, **`vault_entries`**, **`addon_packages`**.
- **نقاط نهاية Retrofit الحالية (117 تعريفاً):** `AlaisaiApi.kt` (77)، `EcoApi.kt` (31)، `PushApi.kt` (4)، `AlaisaiCloudApi.kt` (5).
- **سلسلة الأدوات (`gradle/libs.versions.toml` — خالية من `alpha`/`beta`/`rc`):**
  - `agp = 8.9.1`, `kotlin = 2.1.20`, `ksp = 2.1.20-1.0.32`, `googleServices = 4.4.2`
  - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 24`
  - `composeBom = 2025.03.01`, `hilt = 2.55`, `room = 2.7.1`, `paging = 3.3.6`, `datastore = 1.1.4`, `tinkAndroid = 1.16.0`, `webkit = 1.12.1`, `work = 2.10.0`, `documentfile = 1.0.1`
  - `media3 = 1.5.1`, `coil = 3.1.0`, `retrofit = 2.11.0`, `okhttp = 4.12.0` (`+ okhttp-mockwebserver`), `kotlinxSerializationJson = 1.8.0`, `firebaseBom = 33.10.0`
- **الاختبارات الآلية في `/android-native/` (29 حزمة وحدة JVM في CI + 2 اختبارات Roborazzi/الساعة بـ 17 لقطة + `fixtures/legacy-backup-v1.json` + [`TEST_PARITY_MAP.md`](./TEST_PARITY_MAP.md)):** `AlaisaiCryptoEngineTest.kt` + `Batch10SecurityAndParityTest.kt` + `Batch8ContractAndGuardTest.kt` + **`ApiMockWebServerTest.kt`** *(موسّع بـ `newDeviceOwnerApprovalFlow_wireContractMatchesWorkerJs`)* + **`RelayFailoverMockWebServerTest.kt`** + **`DeviceVerificationLogicTest.kt`** + `AddonPackageValidatorTest.kt` + `VaultStorageEngineTest.kt` + `ValidatedAddonSandboxLauncherTest.kt` + `LocalAddonAndKvStoreTest.kt` + `CompatRuntimeSecurityTest.kt` + `NativePluginSdkTest.kt` + `SyncFeatureEnginesTest.kt` + `SyncConfigHelperTest.kt` + `RollingBackupStoreTest.kt` + `GitFlashTreeHelperTest.kt` + **`GitHubSyncMockWebServerTest.kt`** + `MultiCloudHubTest.kt` + **`WebDavMockWebServerTest.kt`** + **`AlaisaiCloudMockWebServerTest.kt`** + `MirrorPolicyEngineTest.kt` + `UploadAndMediaStateTest.kt` + `FileUploadCheckpointStoreTest.kt` + **`GlobalPipGeometryAndControllerTest.kt`** + `ExplorerAndToolsTest.kt` + `ChatLayerTest.kt` + `FeedFilterHelperTest.kt` *(موسّع بـ `FeedCategoryFilter` و`VideoPlayerMath`)* + `WalletRulesTest.kt` + **`A4CardGridLayoutTest.kt`**.

---

## 4. حالة الانحرافات الحرجة على خط الأساس

1. **مكتبة الأمان:** **مُعالَج (الخطوة 2)** — أُزيلت `androidx.security:security-crypto:1.1.0-alpha06` بالكامل واستُبدلت بـ **Android Keystore + Google Tink `1.16.0` + Jetpack DataStore `1.1.4`** مع قواعد منع النسخ الاحتياطي التلقائي (`allowBackup="false"`, `data_extraction_rules.xml`, `backup_rules.xml`) وحجب ترويسات التفويض في سجلات OkHttp (`Level.NONE`).
2. **توافق PBKDF2 والنسخ الاحتياطي:** **مُعالَج كأساس برمجي واختباري (الخطوة 2)** — تمت إضافة `AlaisaiCryptoEngine.kt` (`pbkdf2-sha256` بـ `600,000` دورة، ترقية تلقائية لسجلات `120,000` السابقة، توافق `sha256-iter 60,000`، غلاف `alaisai-backup v2` AES-256-GCM، وتشغيل كامل خارج الخيط الرئيسي على `Dispatchers.Default`) + اختبارات `AlaisaiCryptoEngineTest.kt`.
3. **الوحدات المعمارية:** **مُعالَج كهياكل (الخطوة 2)** — أُنشئت `:feature:explorer`, `:feature:addons`, `:feature:sync`, `:feature:compat-runtime` وسُجّلت في `settings.gradle.kts` (مع إبقاء فصل `:feature:admin` كخطة اختيارية لاحقة).
4. **بنية CI:** **مُعالَج (الخطوة 2)** — أُضيف `.github/workflows/android-ci.yml` لحراسة خلو `libs.versions.toml` من `alpha`/`beta`/`rc` ومن مراجع `security-crypto` المهملة وتشغيل `projects` و`:core:security:testDebugUnitTest` و`lintDebug` وتجميع الوحدات الجديدة. (تبقى مكافئات الـ 41 `e2e*.py` للخطوات اللاحقة.)
5. **حالة `push.js`:** **مُطابَق بالكامل** — ملف `tools/worker/push.js` (`71` سطراً) متوفر في النسخة المرجعية `v2.33.2` وتطابقه واجهة `PushApi.kt` حرفياً (يلزم فقط أسرار Firebase لتفعيل التسليم الحي على الجهاز).
6. **توافق `targetSdk`:** القيمة الحالية `35`؛ يُخطط للتأكد من جاهزية الترقية إلى `36` عند توافر API 36 SDK في بيئة CI.

---

## 5. معايير التزام الخطوات القادمة

- **لا تعديل** على `src/`, `index.html`, `package.json`, `native/`, `addons/`, `tests/`, `tools/`, `docs/` في المستودع الأصلي.
- **لا غلاف WebView** للتطبيق الأساسي؛ يُسمح بـ `WebViewAssetLoader` المعزول **فقط** كـ **محرك توافق** لتشغيل الإضافات الـ 8 القديمة (`.alaisai-addon.json`).
- **كل سر ومفتاح (PAT / Cloud Key / Owner Key / User Token)** يُحفظ مشفّراً بالعتاد ولا يدخل النسخ الاحتياطية التلقائية لأندرويد أو سجلات البناء.
- **تفاصيل التكافؤ الكاملة** لكل ملف وشاشة وخدمة وإضافة موثّقة في [`PARITY_MATRIX.md`](./PARITY_MATRIX.md).
