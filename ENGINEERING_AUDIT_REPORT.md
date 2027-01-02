# تقرير المراجعة الهندسية الشاملة — Alaisai OS Pro Native (`android-native/`)

- **الإصدار المفحوص:** `2.33.2-native` (`versionCode = 23320`)
- **النطاق:** فحص مباشر للشيفرة المصدرية الفعلية داخل `android-native/` ومقارنتها مع المرجع للقراءة فقط `reference/Alaisai_OS_Pro_v2.33.2/`.
- **حالة البناء المحلي في هذه البيئة:** `BUILD VERIFIED: NO` (لا يوجد JDK أو Android SDK في بيئة التحليل؛ الفحص هنا فحص شيفرة ساكن + تحليل مسارات CI).
- **نتائج CI الخارجية التي أفاد بها المستخدم (قبل الدفعة أ):** `SonarCloud Code Analysis` ناجح، `Native Android APK / build` ناجح، `Android Native CI / verify` ناجح (43 حزمة JVM + `lintDebug`).
- **حالة الدفعة (أ) — الاستقرار وحماية البيانات وجاهزية الإصدار:** **مُنفَّذة في الشيفرة المصدرية — بانتظار التحقق الفعلي عبر GitHub Actions**.
- **حالة الدفعة (ب) — الأمان والذاكرة والشبكة وتحسين الاستقرار:** **مُنفَّذة في الشيفرة المصدرية — بانتظار التحقق الفعلي عبر GitHub Actions** (`50/50` حزمة اختبار JVM).
- **حالة الدفعة (ج) — ربط المحركات والوظائف بخدمات Android والخوادم وإصلاح خطأ CI:** **مُنفَّذة ومُتحقَّق منها عبر GitHub Actions بعد إصلاحات المستودع `b8896359`** (9 ملفات مُزامَنة حرفياً: `native-screenshots.yml`, `AndroidManifest.xml`, `AlaisaiMainShell.kt`, `AlaisaiWorkspaceViewModel.kt`, `CommunityWindow.kt`, `SessionStoreEngineTest.kt`, `SafeZipExtractor.kt`, `CloudTransportHardeningTest.kt`, `GoogleDrivePkceAndProviderTest.kt`).
- **حالة الدفعة (د) — تشفير الخزنة على القرص، توضيح صلاحية الإشعارات، `PushApi.status()`، اختبارات التغطية وأول `androidTest`:** **مُنفَّذة ومُتحقَّق منها باللون الأخضر على GitHub Actions (`aace0ce2`)** بعد إصلاح سطر واحد في `AlaisaiMainShell.kt:288` (`currentWindow?.name ?: "HOME"`).
- **حالة الدفعة (هـ) + إصلاح حواف الحوارات فوق أزرار الهاتف:** **مُنفَّذة في الشيفرة المصدرية — بانتظار التحقق الفعلي عبر GitHub Actions** (`62/62` حزمة اختبار JVM، **`337`** حالة `@Test`، **`1`** حزمة `androidTest` تحتوي **`5`** اختبارات دخان على الأجهزة الحقيقية، **`218`** ملف Kotlin = **`155`** رئيسي + **`62`** اختبار JVM + **`1`** `androidTest`). شمل الإصلاح `AlaisaiSafeInsets.kt` (`ProvideAlaisaiHostBarInsets` + `alaisaiDialogSafePadding()`), `LegalInfoDialog`, `QuickBrowserAddonWindow`, `ExplorerScreen`, `ModalBottomSheet` في `FeedScreen`, `FeedVideoOverlays`, و**71** موضع حوار/طبقة.
- **ملاحظة تدقيق `tools/worker/worker.js` (للقراءة فقط):** يفوّض `verifyGoogleToken` التحقق إلى Google `tokeninfo` ويفحص `sub`/`email`/`email_verified`/`aud`، لكنه لا يتحقق صراحةً من `iss` أو توقيع JWKS محلياً — وُثِّق مسار التحصين جاهزاً للتطبيق على جهة الخادم دون المساس بـ `reference/` في `android-native/docs/WORKER_GOOGLE_AUTH_HARDENING.md`.
- **ملاحظة حاسمة:** لا يُعدّ أي تعديل من الدفعة (هـ) مؤكداً تشغيلياً قبل نجاح CI على GitHub Actions واختبار الأجهزة الحقيقية (`BUILD VERIFIED: NO` محلياً).

---

## أولاً: ملخص التقييم الهندسي الصادق

المشروع يمتلك بنية معمارية حديثة ومشفّرة بعناية (Google Tink + Android Keystore، PBKDF2-SHA256 بـ 600,000 دورة، عزل WebView صارم دون `@JavascriptInterface`، حماية `Zip Slip`، عزل المسارات، و43 حزمة اختبار JVM + MockWebServer).
مع ذلك، أظهر الفحص المباشر للشيفرة **عدداً من العيوب الفعلية والفجوات الحرجة** التي تمنع اعتبار التطبيق جاهزاً بنسبة 100% للإنتاج.

---

## ثانياً: المشاكل والعيوب الموثّقة (مرتبة حسب الخطورة)

### 1. حظر اتصال WebDAV المحلي (`http://192.168.x.x`) رغم السماح به برمجياً
- **الملف والمسار:**
  - `android-native/app/src/main/res/xml/network_security_config.xml`
  - `android-native/feature/sync/src/main/java/io/github/bakil309275/alaisai/feature/sync/cloud/WebDavCloudProvider.kt:30-34`
  - `android-native/app/src/main/java/io/github/bakil309275/alaisai/ui/CloudHubWindow.kt:685`
  - `android-native/app/src/main/java/io/github/bakil309275/alaisai/ui/PersonalDevicesSection.kt:82`
- **السبب الجذري:** الإعداد العام `<base-config cleartextTrafficPermitted="false">` يمنع جميع اتصالات `http://` على Android 9+ (API 28+)، دون أي استثناء لعناوين الشبكة المحلية أو `localhost`/`127.0.0.1` التي تعد بها الواجهة و`WebDavCloudProvider`.
- **أثره على المستخدم:** فشل فعلي (`Cleartext HTTP traffic not permitted`) عند ربط خادم WebDAV منزلي أو فحص خادم محلي رغم نجاح اختبار `WebDavMockWebServerTest`.
- **الخطورة:** **عالية (High)**
- **الإصلاح المقترح:** إبقاء الحظر العام على الإنترنت العام، وتحديد السلوك بوضوح (إما توثيق اشتراط HTTPS فقط في الواجهة أو دعم استثناء مقيد جداً/موافقة صريحة عبر آلية آمنة ومختبرة على API 28–35).
- **الاختبار المطلوب:** اختبار `androidTest` / جهاز حقيقي يحاول الاتصال بخادم HTTP محلي وخادم HTTP عام على API 34/35.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة ب) — بانتظار اختبار جهاز حقيقي API 28–35** (أُبقي `<base-config cleartextTrafficPermitted="false">` عاماً دون سماح شامل بالـ HTTP، وأُضيف `<domain-config cleartextTrafficPermitted="true">` مقصوراً على `localhost` و`127.0.0.1` فقط مع `includeSubdomains="false"`. كما أُضيفت `CloudSecurityPolicy.isSameOrigin` و`isAndroidOsCleartextAllowed` ومنع تسريب ترويسات `Authorization` عبر إعادة التوجيه `301/302/303/307/308` داخل `WebDavCloudProvider` و`OkHttpCloudHttpTransport` و`SharedOkHttpPool`، وحُدِّثت واجهة `CloudHubWindow` لتنبيه المستخدم بصراحة إلى أن Android لا يدعم نطاقات RFC-1918 في XML وبالتالي تتطلب عناوين LAN مثل `192.168.x.x` بروتوكول HTTPS أو نفقاً محلياً).

### 2. غياب حفظ الحالة بعد قتل العملية (`rememberSaveable` = 0 و`SavedStateHandle` = 0)
- **الملف والمسار:** جميع ملفات `src/main` (`MainActivity.kt:76` مثال مباشر لـ `showSplash`، وكامل `AlaisaiMainShell.kt`, `FeedScreen.kt`, `GitFlashCloudsPanel.kt`).
- **السبب الجذري:** لا يستخدم أي ملف في المشروع `rememberSaveable` أو `SavedStateHandle`.
- **أثره على المستخدم:** عند قتل أندرويد للتطبيق في الخلفية أو تدوير الشاشة، تُفقد النافذة المفتوحة، المسودات، وحالة النماذج وتعود شاشة البداية.
- **الخطورة:** **عالية (High)**
- **الإصلاح المقترح:** حفظ معرّف النافذة النشطة، تبويبات الشاشات الرئيسية، `showSplash`، ومسودات المحرّرات عبر `SavedStateHandle` / `rememberSaveable` (مع استثناء الأسرار).
- **الاختبار المطلوب:** اختبار قتل العملية (`Don't keep activities` + `adb shell am kill`) واستعادة آخر شاشة دون فقدان البيانات غير الحساسة.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة أ) — بانتظار اختبار قتل العملية على CI/جهاز** (`rememberSaveable` = **133** موضعاً، `SavedStateHandle` = **21** موضعاً عبر `MainActivity`, `AlaisaiMainShell`, `AlaisaiWorkspaceViewModel`, `WalletViewModel`, `WalletScreen`, `OwnerViewModel`, `OwnerDashboardScreen`, `AdminControlWindow`, `GitFlashWindow`, `CloudHubWindow`, `FeedScreen` مع إبقاء جميع الأسرار/كلمات المرور/المفاتيح/رموز PIN خارج الحالة المحفوظة).

### 3. ترحيل قاعدة Room التدميري وغياب `exportSchema` و`Migration1To2`
- **الملف والمسار:**
  - `android-native/core/database/src/main/java/io/github/bakil309275/alaisai/core/database/AlaisaiDatabase.kt:44-45`
  - `android-native/core/database/src/main/java/io/github/bakil309275/alaisai/core/database/di/DatabaseModule.kt:83-84`
- **السبب الجذري:** `exportSchema = false` و`.fallbackToDestructiveMigration(dropAllTables = true)` مع وجود `Migration2To3` فقط دون `Migration1To2`.
- **أثره على المستخدم:** مسح كامل البيانات المحلية (الملاحظات، الاختصارات، المسودات، فهرس الخزنة، مصادر السحابة، بيانات الإضافات) بصمت عند أي خطأ ترحيل أو ترقية من إصدار 1.
- **الخطورة:** **عالية (High)**
- **الإصلاح المقترح:** تفعيل `exportSchema = true`، إزالة `fallbackToDestructiveMigration` عن نسخ الإنتاج، إضافة `Migration1To2` أو توثيق سياسة الترقية، وإنشاء اختبارات `MigrationTestHelper`.
- **الاختبار المطلوب:** اختبار ترحيل آلي من كل مخطط محفوظ إلى الإصدار 3 دون فقد صفوف.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة أ) — مع بقاء مخاطرة `v1 → v2` غير الموثّقة** (`exportSchema = true` مع `room.schemaLocation` في `core/database/build.gradle.kts`، وإزالة `fallbackToDestructiveMigration(dropAllTables = true)` من `DatabaseModule.kt`، وإضافة اختبار `AlaisaiDatabaseMigrationTest.kt` عبر Robolectric SDK 35 الذي يتحقق من حفظ صفوف الجداول العشرة والفهرس ومطابقة مخطط Room لـ `MIGRATION_2_3`. لم يُصطنع `MIGRATION_1_2` وهمي لغياب مخطط v1 التاريخي في المستودع؛ أي قاعدة v1 قديمة غير موثقة لن تُمسح بصمت لكنها تحتاج فحصاً/مخططاً تاريخياً إن وُجدت ميدانياً).

### 4. مخاطر `SecureSessionStore`: كتابة غير منتظَرة، `runBlocking`، وغياب التعافي عند تلف Keystore
- **الملف والمسار:** `android-native/core/security/src/main/java/io/github/bakil309275/alaisai/core/security/SecureSessionStore.kt:57-120`
- **السبب الجذري:**
  - `writeString` يحدّث الكاش ثم يطلق `ioScope.launch { persistString(...) }` دون انتظار أو معالجة خطأ؛ إذا أُغلقت العملية فوراً فقد يُفقد التوكن أو سجل القفل.
  - `ensureHydrated()` يستعمل `runBlocking(Dispatchers.IO)` عند أول قراءة (وقد تقع على الخيط الرئيسي مثل تهيئة `WalletViewModel.kt:63`).
  - تهيئة `AndroidKeysetManager.Builder()...build()` داخل المشيّد دون معالجة استثناء تلف مفتاح Android Keystore قد تسبّب حلقة انهيار عند التشغيل.
- **أثره على المستخدم:** احتمال فقدان آخر جلسة محفوظة، تعليق لحظي (ANR risk)، أو انهيار متكرر على أجهزة ذات Keystore غير مستقر.
- **الخطورة:** **عالية (High)**
- **الإصلاح المقترح:** إضافة دالة `suspend` حتمية لحفظ البيانات الحساسة (التوكن، مفتاح المالك، كلمة مرور الإدارة)، تهيئة غير حاجبة عند التشغيل، واستراتيجية تعافٍ آمنة تُصفّر فقط الـ keyset التالف وتُخبر المستخدم بإعادة تسجيل الدخول.
- **الاختبار المطلوب:** اختبار `androidTest` لحالات تلف الـ keyset والكتابة السريعة متبوعة بإعادة إنشاء الـ Store.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة أ) — بانتظار CI واختبار جهاز حقيقي** (فُصل المحرك النقي في `SessionStoreEngine.kt` مع طابور كتابة متسلسل بـ `Mutex` وإعادة محاولة عند فشل القرص، وإزالة `runBlocking` عن الخيط الرئيسي مع `startPreload()`/`awaitHydrated()`، ومعالجة تلف Android Keystore أو فشل فك التشفير بعزل وقفل غير تدميري **دون مسح أي بيانات مشفرة أو توكنات تلقائياً**، والحفاظ الكامل على معرّفات Tink/DataStore القديمة وAAD، وعدم حذف `alaisai_wallet_vault` القديم إلا بعد نجاح `*AndPersist`. أُضيف 9 اختبارات في `SessionStoreEngineTest.kt`. يبقى قفل المحاولات الزمني المعتمد على `currentTimeMillis` للدفعة ب).

### 5. CI لا يبني نسخة `Release` ولا يختبر R8/ProGuard، ولا يشغّل `:app:testDebugUnitTest`
- **الملف والمسار:**
  - `android-native/.github/workflows/native-apk.yml`
  - `android-native/.github/workflows/android-ci.yml`
  - `android-native/app/proguard-rules.pro`
  - `android-native/app/build.gradle.kts:31-38`
- **السبب الجذري:** عند `push` يبني `native-apk.yml` نسخة `debug` فقط (`isMinifyEnabled = false`)، وعند غياب أسرار التوقيع يعود بصمت إلى `debug`. كما أن `proguard-rules.pro` يبقي `core.network.model.**` فقط دون التصريح عن DTOs أخرى في الوحدات الأخرى (يُعتمد حالياً على قواعد AAR المرفقة بمكتبة serialization دون تحقق تشغيلي). كذلك لا يطلق `android-ci.yml` اختبارات `:app:testDebugUnitTest` (الـ 3 ملفات في `app/src/test`).
- **أثره على المستخدم:** احتمال انهيار نسخة Release عند الإطلاق (`SerializationException` أو حذف صنف بواسطة R8) رغم خضرة CI.
- **الخطورة:** **عالية (High)**
- **الإصلاح المقترح:** إضافة مهمة `assembleRelease` غير موقّعة أو `minifyReleaseWithR8` في CI، فشل صريح إذا طُلب `release` دون أسرار توقيع، وضم `:app:testDebugUnitTest` إلى `android-ci.yml` (أو التحقق منه).
- **الاختبار المطلوب:** بناء APK `release` مصغّر وتثبيته وتشغيل المسارات الأساسية (تسجيل، موجز، محفظة، إضافة معزولة، سحابة، GitFlash).
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة أ) — بانتظار تشغيل GitHub Actions** (وُسِّعت `app/proguard-rules.pro` لتغطية `kotlinx.serialization` عبر جميع وحدات `io.github.bakil309275.alaisai.**` + Room + Retrofit + Tink/protobuf-lite + `AlaisaiFirebaseMessagingService` + `@JavascriptInterface`؛ وأُضيف `:core:database:testDebugUnitTest` و`:app:testDebugUnitTest` إلى `android-ci.yml` ليغطي **48/48** حزمة؛ وعُدِّل `native-apk.yml` ليبني `assembleDebug assembleRelease` غير الموقّع عند كل `push` ويفشل صراحةً بـ `exit 1` إذا طُلب `release` دون أسرار توقيع. **ملاحظة:** لا يثبت ذلك خلوّ نسخة Release من أخطاء R8 حتى ينجح البناء الفعلي على GitHub Actions ويُختبر على جهاز).

### 6. ملفات الخزنة (`VaultStorageEngine`) محفوظة غير مشفّرة على القرص
- **الملف والمسار:** `android-native/feature/addons/src/main/java/io/github/bakil309275/alaisai/feature/addons/VaultStorageEngine.kt:174`
- **السبب الجذري:** الحقل `encryptedAtRest = false` يُحفظ ثابتاً؛ الحماية تعتمد على عزل نظام أندرويد واستثناء النسخ الاحتياطي فقط.
- **أثره على المستخدم:** على الأجهزة المخترقة (Root) أو عند الفحص الجنائي تُقرأ ملفات الخزنة مباشرة دون فك تشفير.
- **الخطورة:** **متوسطة-عالية (Medium-High)**
- **الإصلاح المقترح:** دعم التشفير المتدفق (`StreamingAead` من Google Tink) للبيانات الحسّاسة أو توضيح مستوى الحماية في الواجهة بدقة وعدم تسمية الملفات «مشفّرة» إن لم تكن كذلك.
- **الاختبار المطلوب:** قراءة ملف `.bin` مباشرة من القرص والتحقق من عدم ظهوره كنص صريح مع مطابقة `SHA-256` عند الاسترجاع.
- **حالة التحقق:** **مُعالَج في الشيفرة ومُتحقَّق منه في CI (`aace0ce2`)** (الدفعة د: `VaultFileCipher.kt` تشفير متدفق `AVLT1` `AES-256-GCM` متوافق مع `minSdk = 24`، قراءة خلفية للملفات القديمة دون فقدان بيانات، وموسَّع باختبار حقيقي على جهاز/محاكي داخل `AlaisaiDeviceSmokeTest.kt` في الدفعة هـ).

### 7. فجوات تكامل ميزات حقيقية (معلنة أو جزئية لكن غير مربوطة)
- **المواقع:**
  - `NativeUpdateEngine.kt` — **0 استدعاءات** في `src/main/`.
  - `GoogleDriveCloudProvider.kt` — **0 استدعاءات** في `CloudHubWindow`.
  - `AlaisaiApi.googleAuth()` (`POST v1/auth/google`) — **غير مستدعاة**.
  - `AlaisaiApi.getFileMeta()` و`PushApi.status()` — **غير مستدعاة**.
  - `CompatBridge.kt:20` — لا يصدّر `print` / `share` (`e2e43`) ولا `vault` (`e2e4`) للإضافات المعزولة.
  - `AlaisaiApp.kt:40-73` — مزامنة الخلفية تتحقق من `fetchRemoteFile` فقط ولا تنفّذ سحباً/تنبيهاً فعلياً.
- **أثره على المستخدم:** تفاوت بين ما يتوقعه المستخدم من المرجع (`e2e43`, `e2e4`, `Google Sign-In`, تحديثات، Google Drive في مركز السحابة) وما هو مربوط فعلياً.
- **الخطورة:** **متوسطة (Medium)**
- **الإصلاح المقترح:** ربط كل مكوّن بالواجهة والمحرك ضمن دفعة التكامل، أو إبقاء الدوال المجمّدة موثّقة صراحةً خارج الواجهة حتى تُنفّذ.
- **الاختبار المطلوب:** اختبارات تكامل لكل جسر ومزوّد وربط فعلي بالخادم.
- **حالة التحقق:** **مُعالَج أغلبه في الدفعتين (ج + د) ومُتحقَّق منه في CI (`aace0ce2`)** (تم ربط `NativeUpdateEngine`, `GoogleDriveCloudProvider` عبر PKCE، `POST v1/auth/google`، `CompatBridge` `print`/`share`/`vault` بموافقة صريحة، مزامنة الخلفية، و`PushApi.status()`. المتبقي غير المستدعى مباشرةً: `getFileMeta`/`getFileChunk`؛ بث قطع D1 يمرّ عبر `D1ChunkDataSource`).

### 8. مخاطر نفاد الذاكرة (`OutOfMemoryError`) عند قراءة الملفات والصور الكبيرة
- **الملفات والمسارات:**
  - `android-native/app/src/main/java/io/github/bakil309275/alaisai/ui/CommunityWindow.kt:2879` (`readBytes()` + `decodeByteArray` بلا `inSampleSize` أو حد حجم).
  - `android-native/app/src/main/java/io/github/bakil309275/alaisai/ui/AddonProfileAndLockUi.kt:91` (نفس المشكلة).
  - `android-native/feature/sync/src/main/java/io/github/bakil309275/alaisai/feature/sync/cloud/OkHttpCloudHttpTransport.kt:63` (`response.body?.bytes()` بلا حد حجم).
  - `android-native/feature/sync/src/main/java/io/github/bakil309275/alaisai/feature/sync/cloud/DirectCloudUploadEngine.kt:448-453` (`ByteArrayOutputStream` للرفع متعدد الأجزاء).
  - `android-native/feature/explorer/src/main/java/io/github/bakil309275/alaisai/feature/explorer/SafeZipExtractor.kt:34-87` (`readEntries()` يحمّل حتى `400 MB` في الذاكرة).
- **أثره على المستخدم:** انهيار التطبيق عند اختيار صور كاميرا كبيرة أو تنزيل/رفع ملفات ضخمة أو فك أرشيف ZIP كبير.
- **الخطورة:** **متوسطة-عالية (Medium-High)**
- **الإصلاح المقترح:** استخدام `inJustDecodeBounds` + `inSampleSize` للصور، تدفق OkHttp (`BufferedSink` / `InputStream`) للملفات الكبيرة، وحدّ أقصى لحجم قراءة `OkHttpCloudHttpTransport`، واستخدام `extractToDirectory()` بدلاً من `readEntries()` في المسارات الكبيرة.
- **الاختبار المطلوب:** اختبار ملف صورة 20 ميجابيكسل وملف رفع/تنزيل 100 ميجابايت على جهاز بذاكرة منخفضة.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة ب) — بانتظار CI واختبار أجهزة منخفضة الذاكرة** (أُنشئ `SafeImageDecoder.kt` بحساب `inSampleSize` وتحديد `MAX_DECODED_PIXELS = 4,000,000L` وتدفق `LimitedInputStream` + `readBoundedBytes` + `readPrefixBytes`؛ ورُبط بـ `CommunityWindow.encodeSquareAvatarDataUrl` و`AddonProfileAndLockUi.encodeAddonImageDataUrl`/`decodeAddonDataUrlBitmap` مع `try/finally recycle()`؛ واستُبدلت قراءات `readBytes()` الكاملة في `GitFlashDocumentHelper` و`ModuleHubWindows` (معاينة النص وتجزئة SHA-256 المتدفقة)؛ وحُوّل الرفع متعدد الأجزاء في `DirectCloudUploadEngine` إلى تدفق `bodyWriter`/`bodyLength` مع سقف `25 MB`؛ وقُيِّد `OkHttpCloudHttpTransport` و`RemoteJsonClient` بحدود استجابة متدفقة (`16 MB` و`4 MB`) وإلغاء `call.cancel()` عند إلغاء الكوروتين؛ وحُصِّن `SafeZipExtractor` بحدود ذاكرة محمولة `16 MB`/`48 MB` وفحص نسبة الضغط `>100x` فوق `1 MB` وحذف الملفات الجزئية عند الإلغاء أو الخطأ. اختبارات: `SafeImageDecoderTest`, `CloudTransportHardeningTest`, `ExplorerAndToolsTest`).

### 9. تسريب اتصالات/خيوط `OkHttpClient` وطلبات شبكة مكرّرة
- **الملفات والمسارات:**
  - `android-native/app/src/main/java/io/github/bakil309275/alaisai/ui/PersonalDevicesSection.kt:105-108` (إنشاء `OkHttpClient` جديد مع كل فحص).
  - `android-native/core/network/src/main/java/io/github/bakil309275/alaisai/core/network/di/NetworkModule.kt:97` (`OkHttpClient` مستقل لـ `AlaisaiCloudApi`).
  - `android-native/feature/wallet/src/main/java/io/github/bakil309275/alaisai/feature/wallet/ui/WalletViewModel.kt:154,200,222,272,294,330,349,389,492` (استدعاء `refresh()` الكامل — 5 طلبات متوازية — بعد كل عملية).
  - `android-native/feature/owner/src/main/java/io/github/bakil309275/alaisai/feature/owner/ui/OwnerViewModel.kt` (~15 استدعاء لـ `refresh()` الشامل).
- **الخطورة:** **متوسطة (Medium)**
- **الإصلاح المقترح:** تمرير عميل OkHttp مشترك (أو `newBuilder()`)، وتحويل `refresh()` إلى تحديث جزئي موجَّه (`refreshWalletOnly()`، `refreshAgentsOnly()` إلخ).
- **الاختبار المطلوب:** التحقق بعدد الطلبات عبر `MockWebServer` لكل إجراء مالي.
- **حالة التحقق:** **مُعالَج في الشيفرة (الدفعة ب) — بانتظار CI** (أُنشئ `SharedOkHttpPool.kt` بتجمّع اتصالات مشترك `ConnectionPool(8, 5m)` و`Dispatcher(32, 8)` مع تعطيل إعادة التوجيه التلقائي `followRedirects(false)`؛ واستُبدلت **جميع مواقع `OkHttpClient.Builder()` الستة** في `NetworkModule` و`RemoteJsonClient` و`OkHttpCloudHttpTransport` و`OkHttpGitHubHttpTransport` و`PersonalDevicesSection` لتشتق من المجمع المشترك (موضع `Builder()` الوحيد في `src/main` هو `SharedOkHttpPool.kt`). كما أُضيفت حراسة `Job?.isActive` لمنع الطلبات المكررة واستُبدلت استدعاءات `refresh()` الشاملة بمساعدات جزئية موجّهة في `WalletViewModel` (`refreshWalletOnly`, `refreshMyAgentOnly`) وفي `OwnerViewModel` (`refreshGuardOnly`, `refreshSubRequestsOnly`, `refreshCardsAndSummary`, `refreshLedgerAndSummary`, `refreshPayoutsAndSummary`, `refreshAgentsOnly`)).

### 10. نقاط أمنية وموثوقية إضافية متوسطة/منخفضة
- **إدخال `OAuth Client Secret` يدوياً في العميل** (`GitFlashCloudsPanel.kt:224` و`DirectCloudUploadEngine.kt:135`) — يجب الانتقال مستقبلاً إلى PKCE / Google Identity بدون `client_secret` على الهاتف. (**مثبتة**)
- **قفل المحاولات (`AddonProfileLockStore.kt`):** **مُعالَج في الدفعة (ب)** بإضافة `lockDurationMs` و`lockedAtWallMs` و`lockedAtElapsedMs` ومصدر وقت رتيب `elapsedMs` لمقاومة التلاعب بالساعة (تقديم/إرجاع) والحفاظ على القفل بعد إعادة التشغيل. (يبقى قفل المحاولات داخل `SecureSessionStore` للتحقق الميداني لاحقاً).
- **تصادم أسماء مفاتيح الإضافات** في `AddonProfileLockStore.kt`: **مُعالَج في الدفعة (ب)** بإضافة لاحقة `SHA-256` حتمية لأي معرّف يحتوي رموزاً/مسافات/أحرف غير ASCII أو يتجاوز 64 حرفاً مع إبقاء المعرّفات النقية مثل `biz`/`med`/`lawyer` كما هي.
- **CSP/Shim marker** في `CompatAddonAssetHandler.kt`: **مُعالَج في الدفعة (ب)** بإزالة تعليقات HTML أولاً ومطابقة وسم `<meta>` الفعلي بقيمة `content` المطابقة حرفياً للسياسة المتوقعة ووسم `<script data-alaisai-shim="alaisai-sandbox-shim-v1">` في `CompatBridge.kt`.
- **سماح `allowExternalNetwork = true`** في `CompatSandboxWebViewFactory.kt` و`CompatSecurityPolicy.kt`: **مُعالَج في الدفعة (ب)** بإضافة `allowedExternalHosts: Set<String> = emptySet()` اختيارياً (الافتراضي فارغ دون توسيع صلاحيات أي إضافة) لتقييد كلٍ من `connect-src` و`isAllowedRequestUrl` بنطاقات HTTPS دقيقة.
- **بصمة بناء `native-apk.yml`** تبني بصمت بدون `google-services.json` عند غياب `FIREBASE_GOOGLE_SERVICES_B64` ما يعطّل إشعارات FCM دون إشعار واضح. (**مثبتة**)
- **مؤقّت مكافآت الإعلانات** في `WalletScreen.kt:2011-2043` يعمل محلياً؛ يجب التحقق ميدانياً أن الخادم (`eco.js`) يفرض السقف اليومي والمهلة ولا يثق بالعميل وحده. (**غير مثبتة خادمياً** — يتطلب فحص خادم حي).
- **أيقونة الإشعارات** في `AlaisaiFirebaseMessagingService.kt:140,180` تستخدم `android.R.drawable.ic_dialog_info` العامة، و`serviceScope` لا يُلغى في `onDestroy()`. (**مثبتة**)
- **ملفات UI عملاقة:** **مُخفَّف في الدفعة (هـ)** — فُصلت حوارات `OwnerDashboardScreen.kt` (`4,585 → 3,380` سطراً) إلى `OwnerDashboardDialogs.kt` (`1,265` سطراً)، وفُصلت نماذج `AlaisaiWorkspaceViewModel.kt` (`4,312 → 4,093` سطراً) إلى `WorkspaceUiModels.kt` (`234` سطراً). (لا يزال تفكيك `CommunityWindow.kt` و`FeedScreen.kt` تحسيناً صيانياً اختيارياً لاحقاً.)
- **طلب إذن `POST_NOTIFICATIONS`:** **مُعالَج في الدفعة (د) ومُتحقَّق منه في CI (`aace0ce2`)** عبر `NotificationPermissionPolicy.kt` وحوار توضيح لطيف في `MainActivity.kt`.

---

## ثالثاً: ما تم التحقق منه وتبين أنه سليم (لمنع الإنذارات الكاذبة)

- **لا توجد بيانات وهمية/تجريبية** (`mock`/`fake`/`dummy`/`sampleData`) في مسارات الإنتاج (`src/main`).
- **لا توجد `TODO` أو `FIXME` أو `GlobalScope` أو `println` أو `android.util.Log` أو `catch` فارغ** في `src/main`.
- **لا توجد حقن `@JavascriptInterface` ولا تفعيل `allowFileAccess`/`allowContentAccess` ولا تجاوز شهادات SSL** في `src/main`.
- **تحرير الموارد**: `ChatScreen.kt:424-428` يحرّر `MediaRecorder` داخل `DisposableEffect`، و`ModuleHubWindows.kt:490` و`WalletScreen.kt:2004-2007` يحرّران `ExoPlayer`، وعمليات فتح التدفقات في `AlaisaiWorkspaceViewModel.kt:978,2999` و`OwnerViewModel.kt:1018` و`OwnerDashboardScreen.kt:3630` تستخدم `.use {}`.
- **القسمة على صفر في رفع فيديو المالك**: محمية بشرط `if (size <= 0L)` في `OwnerViewModel.kt:986`.
- **زر `onClick = {}` الوحيد** في `CommunityWindow.kt:2856` هو زر معطّل عمداً (`enabled = false`, `⏳ طلب مُرسَل`).
- **ترحيل بطاقات الخزنة القديمة** في `WalletViewModel.kt:61-77` ينقل البطاقات إلى `SecureSessionStore` المشفّر ويمسح ملف `SharedPreferences` القديم فوراً.
- **مستقبِلات `OwnerAlertBus` و`DeviceApprovalBus`** مربوطة فعلاً في `AlaisaiMainShell.kt:230,249`.
- **سجل العمليات ومصفوفة الشبكة**: `HttpLoggingInterceptor.Level.NONE` مع إخفاء ترويسات `Authorization`/`X-Owner-Key`/`X-Cloud-Key` في `NetworkModule.kt:45-52`، و`allowBackup="false"` مع استثناء كل المجالات في `backup_rules.xml` و`data_extraction_rules.xml`.

---

## رابعاً: خطة الاستكمال الهندسية (دفعات متماسكة مرتبة بالأولوية)

### الدفعة أ — الاستقرار، البيانات، ونسخة Release (**مُنفَّذة في الشيفرة — بانتظار GitHub Actions**)
1. [x] إصلاح `SecureSessionStore` + `SessionStoreEngine` + `SessionStoreEngineTest` (9 اختبارات).
2. [x] تأمين Room: `exportSchema = true`، إزالة `fallbackToDestructiveMigration`، استخراج `AlaisaiDatabaseMigrations`، وإضافة `AlaisaiDatabaseMigrationTest` (بقيت مخاطرة `v1 → v2` موثّقة بصراحة دون اختراع مخطط وهمي).
3. [x] حفظ الحالة عبر `rememberSaveable` (**133**) و`SavedStateHandle` (**21**) مع استبعاد جميع الأسرار.
4. [x] تقوية `app/proguard-rules.pro`، وضم `:core:database:testDebugUnitTest` و`:app:testDebugUnitTest` (**48/48** حزمة) إلى `android-ci.yml`، وبناء `assembleRelease` غير موقّع + فشل صريح دون أسرار التوقيع في `native-apk.yml`.

### الدفعة ب — الأمان والذاكرة والشبكة (**مُنفَّذة في الشيفرة — بانتظار GitHub Actions**)
1. [x] حسم سياسة WebDAV المحلية (`network_security_config.xml` مقصورة على `localhost`/`127.0.0.1` + منع تسريب المصادقة عبر إعادة التوجيه + تنبيه صريح في `CloudHubWindow` بشأن حاجة LAN IPs إلى HTTPS).
2. [x] إضافة `SafeImageDecoder` (`inSampleSize` + `try/finally recycle`)، وتدفق `bodyWriter`/`bodyLength`، وحدود استجابة متدفقة (`16 MB`/`4 MB`)، وإزالة `readBytes()` من `GitFlashDocumentHelper` و`ModuleHubWindows`، وتحصين `SafeZipExtractor` (حدود ذاكرة + نسبة ضغط + حذف الملفات الجزئية عند الإلغاء/الخطأ).
3. [x] إنشاء `SharedOkHttpPool` ومشاركته في جميع عملاء OkHttp الستة، وإضافة حراسة `Job?.isActive` وتحديثات جزئية موجّهة في `WalletViewModel` و`OwnerViewModel`.
4. [x] إصلاح تصادم `sanitizeSafeKey` وتقوية القفل ضد التلاعب بالساعة، وتشديد فحص `CSP`/`Shim` في `CompatAddonAssetHandler`، وإضافة `allowedExternalHosts` الدقيقة في `CompatSecurityPolicy`/`CompatSandboxWebViewFactory`.
5. [x] إضافة حزم اختبار **`SafeImageDecoderTest`** و**`CloudTransportHardeningTest`** وتوسيع `ExplorerAndToolsTest` و`AddonProfileLockStoreTest` و`CompatRuntimeSecurityTest` وتحديث `android-ci.yml` (**50/50** حزمة).
6. [ ] *(مؤجلة)* تشفير ملفات `VaultStorageEngine` على القرص (`encryptedAtRest = false`)، وتحديد أيقونة إشعارات مخصصة وإلغاء `serviceScope` في `onDestroy()`.

### الدفعة ج — إكمال الربط والتطابق مع المرجع
1. ربط أو حسم قرار: `NativeUpdateEngine`، `GoogleDriveCloudProvider` داخل `CloudHubWindow`، `POST v1/auth/google`، و`AlaisaiApp` background sync.
2. توسعة `CompatBridgeProtocol` لدعم `print` / `share` (`e2e43`) و`vault` (`e2e4`) عبر بوابة صلاحيات واضحة وموافقة المستخدم.
3. تحويل ربط Google Drive المباشر إلى تدفق PKCE / Google Identity بدلاً من إدخال `client_secret` يدوياً.
4. تحسين تجربة طلب صلاحية الإشعارات (`POST_NOTIFICATIONS`) وإضافة مفاتيح `key =` لـ `LazyColumn`.

### الدفعة د — تشفير الخزنة، الصلاحيات، وأول `androidTest` (**مُتحقَّق منها باللون الأخضر على GitHub Actions `aace0ce2`**)
1. [x] تشفير متدفق `AES-256-GCM` (`AVLT1`) في `VaultFileCipher.kt` مع الحفاظ على قراءة الملفات القديمة.
2. [x] حوار توضيح لطيف لـ `POST_NOTIFICATIONS`، وتنبيه `lastBootGuardRollbackNotice`، وربط `PushApi.status()`.
3. [x] استخراج `BackNavigationPolicy` (`e2e13`) و`BatchDParityHelpers` (`e2e9`/`e2e21`/`e2e31`) وإضافة أول `androidTest` (`AlaisaiDeviceSmokeTest.kt`).

### الدفعة هـ — التفكيك، تغطية `:core:design` و`:feature:owner`، توسيع `androidTest`، ودليل تحصين الخادم (**مُنفَّذة في الشيفرة — بانتظار GitHub Actions**)
1. [x] تفكيك `OwnerDashboardScreen.kt` (`4,585 → 3,380` سطراً) باستخراج `OwnerDashboardDialogs.kt` (`1,265` سطراً) وتفكيك `AlaisaiWorkspaceViewModel.kt` (`4,312 → 4,093` سطراً) باستخراج `WorkspaceUiModels.kt` (`234` سطراً).
2. [x] تفعيل اختبارات `:core:design` في Gradle وCI وإضافة `AlaisaiI18nIntegrityTest.kt` (التحقق من سلامة القاموس العربي/الإنجليزي، >= 1,500 مفتاح، بلا فراغات).
3. [x] إضافة `OwnerUiStateParityTest.kt` داخل `:feature:owner` (`OwnerUiState`، `OwnerAccessHelper`، `OwnerConfirmPrompt`) ومزامنة `android-ci.yml` ليغطي **61/61** حزمة اختبار JVM (**`333`** حالة `@Test`).
4. [x] توسيع `AlaisaiDeviceSmokeTest.kt` (`3 → 5` اختبارات): تشفير/فك تشفير الخزنة وكشف العبث على محرك Android الفعلي + تبديل الترجمة عربي/إنجليزي.
5. [x] إعداد دليل تحصين `verifyGoogleToken` للخادم في `android-native/docs/WORKER_GOOGLE_AUTH_HARDENING.md` دون المساس بـ `reference/`.
6. [ ] *(خطوة المستخدم)* رفع الحزمة وتشغيل GitHub Actions لتأكيد نجاح الـ **61/61** حزمة و`assembleRelease`، ثم استكمال أسرار Firebase/التوقيع ومعرّف Google Drive OAuth وتطبيق رقعة `verifyGoogleToken` اختيارياً.
