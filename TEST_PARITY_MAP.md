# خريطة تطابق الاختبارات الفعلية — Alaisai OS Pro Native (`2.33.2-native`)

> **تحديث صدق هندسي:** النسخة السابقة من هذه الوثيقة توقفت عند `e2e42.py` وذكرت `28` ملف اختبار فقط.  
> يفحص هذا الملف جميع اختبارات المرجع الفعلية (**53** ملفاً: `e2e.py`–`e2e54.py`، علماً أن `e2e6.py` غير موجود في المرجع) مقابل **62** ملف اختبار JVM فعلي (**`337`** حالة `@Test`) + **1** ملف `androidTest` (**`5`** اختبارات دخان) في `android-native/`.

## توزيع حزم الاختبار الفعلية في `android-native/`

- **مشغَّلة في `android-ci.yml` (`testDebugUnitTest` + `lintDebug`):** **62/62** حزمة JVM موزّعة على `:core:security` (5 — تشمل `VaultFileCipherTest`)، `:core:database` (1)، `:core:design` (2 — **`AlaisaiI18nIntegrityTest`** و**`AlaisaiSafeInsetsTest`**)، `:core:network` (14 — تشمل `BatchDParityHelpersTest`)، `:core:media` (3)، `:feature:addons` (8 — `VaultStorageEngineTest` موسَّعة لتشفير القرص)، `:feature:compat-runtime` (1 — 19 اختباراً)، `:feature:explorer` (1)، `:feature:feed` (2)، `:feature:wallet` (1)، `:feature:owner` (2 — تشمل **`OwnerUiStateParityTest`**)، `:feature:sync` (15)، `:app` (7 — تشمل `NotificationPermissionPolicyTest` و`BackNavigationPolicyTest`).
- **اختبارات الأجهزة الحقيقية (`app/src/androidTest/`):** **1** ملف (`AlaisaiDeviceSmokeTest.kt`: **5** اختبارات دخان — اسم الحزمة و`FileProvider`، `NetworkSecurityConfig`، فتح Room دون مسح تدميري، تشفير/فك تشفير الخزنة `AES-256-GCM` وكشف العبث على Android الفعلي، وتبديل اللغة عربي/إنجليزي).
- **فحص Release / R8 في `native-apk.yml`:** يبني `assembleDebug assembleRelease` (غير موقّع للتحقق من R8/ProGuard) عند كل `push`، ويفشل صراحةً (`exit 1`) إذا طُلب `build_type == release` دون أسرار توقيع.
- **غير موجودة إطلاقاً (فجوة موثّقة بصراحة):**
  - مخطط تاريخي `v1 → v2` لـ Room (غير موجود في المستودع؛ أُضيفت اختبارات `MIGRATION_2_3` فقط دون اختراع SQL وهمي).

---

## المطابقة الكاملة لاختبارات المرجع (`e2e.py` – `e2e54.py`)

| اختبار المرجع | الموضوع | المقابل في `android-native/` | الحالة |
| --- | --- | --- | --- |
| `e2e.py` | الاختبار الشامل في المتصفح | `AlaisaiPhase1ScreenshotTest`, `AlaisaiComposeUiInteractionTest` | جزئي (لا يوجد E2E على محاكي/جهاز) |
| `e2e2.py` | الإضافات والمتجر والمزامنة (GitHub) | `AddonPackageValidatorTest`, `GitHubSyncMockWebServerTest`, `LocalAddonAndKvStoreTest` | مغطّى جزئياً (وحدات + MockWebServer) |
| `e2e3.py` | رفع ملفات ومجلدات في المستكشف | `ExplorerAndToolsTest` | مغطّى بوحدة JVM |
| `e2e4.py` | خزنة الملفات للإضافات (`Alaisai.vault`) | `VaultStorageEngineTest`, `CompatRuntimeSecurityTest` | مغطّى بوحدات JVM (جسر `vault` مغلق افتراضياً ومعزول لكل إضافة `addon:<id>`) |
| `e2e5.py` | مركز التحكم | `AlaisaiComposeUiInteractionTest` | جزئي |
| `e2e7.py` | الواجهة الخلفية والتفاعل | `ApiMockWebServerTest`, `GoogleAuthContractHelperTest` | مغطّى بـ MockWebServer ووحدات JVM |
| `e2e8.py` | مركز التخزين الموحّد | `MultiCloudHubTest`, `AlaisaiCloudMockWebServerTest`, `GoogleDrivePkceAndProviderTest` | مغطّى بوحدات JVM (يشمل PKCE `S256` وCRUD والتدفق لـ Google Drive) |
| `e2e9.py` | المشاركة وQR | `BatchDParityHelpersTest` (`ShareAndQrPolicy`) | مغطّى بوحدة JVM (تطهير الروابط وحظر المخططات الخطرة في QR) |
| `e2e10.py` | البداية الفارغة ومكتب المحامي ونافذة الرفع | `UploadAndMediaStateTest`, `AddonHostPoliciesAndBrowserTest` | جزئي |
| `e2e11.py` | GitFlash (GitHub) | `GitFlashTreeHelperTest`, `UploadProgressStoreTest`, `GitHubSyncMockWebServerTest` | مغطّى بوحدات + MockWebServer |
| `e2e12.py` | المنصة والاشتراكات | `ApiMockWebServerTest`, `ChannelSettingsHelperTest` | مغطّى بوحدات + MockWebServer |
| `e2e13.py` | زر الرجوع تدريجياً وسؤال الخروج | `BackNavigationPolicyTest` | مغطّى بوحدة JVM ومربوط بـ `BackHandler` |
| `e2e14.py` | شريط الموجز، الملف الشخصي، وجهات النشر | `ProfileParityHelperTest`, `PostComposerParityHelperTest`, `FeedFilterHelperTest` | مغطّى لمنطق المساعدات فقط |
| `e2e15.py` | تجاوز الروابط المحجوبة وتشخيص الاتصال | `RelayFailoverMockWebServerTest`, `MirrorPolicyEngineTest` | مغطّى بوحدات + MockWebServer |
| `e2e16.py` | رفع D1/R2، حذف الحساب، صلاحيات المالك | `FileUploadCheckpointStoreTest`, `OwnerAccessHelper` | جزئي (لا يوجد اختبار Instrumentation) |
| `e2e17.py` | تحديث التطبيق والتراجع الآمن | `Batch10SecurityAndParityTest`, `NativeUpdateLifecycleServiceTest` | مغطّى بوحدات JVM (حارس الإقلاع، منع الرجوع، النطاقات الموثوقة، الموافقة الصريحة) |
| `e2e18.py` | الفيديو بغلاف والتشغيل الصامت وتفعيل R2 | — | **غير مغطّى باختبار وسائط فعلي** |
| `e2e19.py` | كلود والحارس وتحقق الجهاز الجديد | `DeviceVerificationLogicTest`, `Batch10SecurityAndParityTest` | جزئي |
| `e2e20.py` | المدد والأسعار ووضع التطبيق الأصلي | `ChannelSettingsHelperTest`, `Batch20ParityHelperTest` | مغطّى لمنطق المساعدات |
| `e2e21.py` | المساعد دون إنترنت ورجوع الهاتف | `BatchDParityHelpersTest` (`OfflineAssistantFallback`) | مغطّى بوحدة JVM |
| `e2e22.py` | مشغل الفيديو الذكي | `GlobalPipGeometryAndControllerTest` | جزئي (يحتاج اختبار جهاز) |
| `e2e23.py` | الأصدقاء المباشر ومزامنة المجموعات | `ChatLayerTest` | مغطّى للمنطق فقط |
| `e2e24.py` | بحث المالك الشامل | `OwnerSearchHelperTest` | مغطّى للمنطق فقط |
| `e2e25.py` | التخزين الأساسي وأجهزة المالك وبحث الأشخاص | `MirrorPolicyEngineTest`, `SafeUrlHelperTest` | جزئي |
| `e2e26.py` | واجهة تحكم الفيديو وملء الشاشة | — | **غير مغطّى باختبار UI آلي** |
| `e2e27.py` | مزودو التحقق ونافذة البلاغات | `ApiMockWebServerTest` | جزئي |
| `e2e28.py` | شريط الحالة وتوافق أندرويد في الحفظ | — | **غير مغطّى باختبار جهاز** |
| `e2e29.py` | النافذة العائمة PiP وإعادة المحاولة | `GlobalPipGeometryAndControllerTest` | جزئي |
| `e2e30.py` | المرايا وتحويل الرابط البديل | `RelayFailoverMockWebServerTest`, `MirrorPolicyEngineTest` | مغطّى |
| `e2e31.py` | تحديث صف الحذف/الحظر في مكانه | `BatchDParityHelpersTest` (`InPlaceRowUpdater`) | مغطّى بوحدة JVM |
| `e2e32.py` | تنزيل الفيديو المتزامن وحد 100% | `UploadAndMediaStateTest` | جزئي |
| `e2e33.py` | تبديل اللغة عربي ↔ إنجليزي والاتجاه | `AlaisaiI18nIntegrityTest`, `AlaisaiDeviceSmokeTest`, `AlaisaiPhase1ScreenshotTest` | مغطّى بوحدة JVM + `androidTest` |
| `e2e34.py` | إتاحة الوصول (Content Descriptions) | — | **غير مغطّى باختبار آلي** |
| `e2e35.py` | التحميل الكسول للمشاركة والمستكشف | — | **لا ينطبق/غير مقاس بأداء فعلي** |
| `e2e36.py` | عزل صفحة الخصوصية في الكاش | — | **لا ينطبق (Compose أصلي)** |
| `e2e37.py` | فك الضغط ورفض قنابل الضغط | `ExplorerAndToolsTest` | مغطّى بوحدة JVM (يشمل نسبة الضغط وحدود الذاكرة وتنظيف الإلغاء) |
| `e2e38.py` | إعادة محاولة القراءة فقط عند عطل 500 | `RelayFailoverMockWebServerTest` | مغطّى بـ MockWebServer |
| `e2e39.py` | WebDAV: رفض HTTP العام وقبول المحلي | `WebDavMockWebServerTest`, `CloudTransportHardeningTest` | **مُحسَّن في الدفعة (ب)**: HTTP مقيّد بـ `localhost`/`127.0.0.1` في XML + منع إعادة التوجيه العابرة للنطاق + تنبيه صريح لـ LAN IPs (يتطلب اختبار API 28–35) |
| `e2e40.py` | الموجز: عرض فوري من الكاش المحلي | — | **غير مغطّى باختبار Room/Paging** |
| `e2e41.py` | التحقق من أصل رسالة الأخبار | `CompatRuntimeSecurityTest` | مغطّى أمنياً لجسر الإضافات |
| `e2e42.py` | العيسائي كلاود: المفتاح والمرآة المشفرة | `AlaisaiCloudMockWebServerTest`, `AlaisaiCryptoEngineTest` | مغطّى بـ MockWebServer |
| `e2e43.py` | **الطباعة والمشاركة من الإضافات المعزولة** | `CompatRuntimeSecurityTest` | مغطّى أمنياً لجسر `print`/`share` (مغلق افتراضياً بموافقة صريحة عبر `FileProvider`) |
| `e2e44.py` | **سجل العملاء والجداول في إضافات القطاعات** | — | **غير مغطّى باختبار UI/بيانات** |
| `e2e45.py` | **واجهة المنظومة المالية دون أرقام وهمية** | `WalletRulesTest` | جزئي (قواعد فقط؛ يحتاج اختبار UI+خادم) |
| `e2e46.py` | **جهة الدفع وطلب الكرت/الباقة وإشعار الوصول** | `WalletRulesTest` | جزئي |
| `e2e47.py` | **التحقق من الطلبات وحالة «جارٍ…» وإشعار الجرس** | — | **غير مغطّى باختبار UI/Integration** |
| `e2e48.py` | **دليل الوكلاء المتدرج وعروض الكميات** | `WalletRulesTest` | جزئي |
| `e2e49.py` | **التقرير المالي لإدارة الأعمال + مشاركة وطباعة** | — | **غير مغطّى باختبار UI** |
| `e2e50.py` | **الحماية والثقة (حدود التحويل، التوثيق، النسخة)** | `WalletRulesTest`, `RollingBackupStoreTest` | جزئي |
| `e2e51.py` | **إشعارات Firebase FCM وتنبيه المالك الصوتي** | — | **غير مغطّى باختبار FCM/جهاز** |
| `e2e52.py` | **إدارة الأعمال المتقدمة (موردين/قوالب/فواتير)** | — | **غير مغطّى باختبار UI/حفظ** |
| `e2e53.py` | **GitFlash → العيسائي كلاود** | `AlaisaiCloudGitFlashEngineTest` | مغطّى بوحدة JVM |
| `e2e54.py` | **الخصوصية وحذف الحساب وأجهزة الاختبار والروابط** | `Batch20ParityHelperTest` | جزئي (الواجهة موجودة بدون اختبار UI كامل) |

## اختبارات الدفعة (أ) الجديدة لحماية البيانات

- **`SessionStoreEngineTest.kt`** (`:core:security`): 9 اختبارات تتحقق من الكتابات المتسلسلة السريعة، إعادة المحاولة عند فشل القرص، عزل فشل Keystore أو فك التشفير لمفتاح واحد دون مسح البيانات، عدم الحجب على الخيط الرئيسي، سباق الكتابة قبل التحميل، رفض AAD غير المطابق، الاستبدال القسري الصريح، والكتابة/الحذف الدفعي الذرّي.
- **`AlaisaiDatabaseMigrationTest.kt`** (`:core:database` — Robolectric SDK 35): يزرع بيانات مستخدم فعلية في الجداول العشرة السابقة للإصدار 3، يشغّل `AlaisaiDatabaseMigrations.MIGRATION_2_3` ويتحقق من حفظ جميع الصفوف وإنشاء `index_vault_entries_ns` والتكرار الآمن (Idempotency)، ثم يفتح القاعدة عبر `Room.databaseBuilder` للتحقق من مطابقة مخطط Room وعمليات DAO الجديدة.

## اختبارات الدفعة (ب) الجديدة للأمان والذاكرة والشبكة

- **`SafeImageDecoderTest.kt`** (`:app`): اختبار `computeInSampleSize` للصور الكبيرة (`8000×6000`، `12MP`، البانوراما `20MP`، الأبعاد غير الصالحة)، والتوقف المبكر في `readBoundedBytes` عند تجاوز الحد، واقتطاع `readPrefixBytes` دون تحميل الملف كاملاً.
- **`CloudTransportHardeningTest.kt`** (`:feature:sync`): اختبار `isSameOrigin` و`isAndroidOsCleartextAllowed`، حظر إعادة التوجيه العابرة للنطاق في WebDAV دون تسريب `Authorization`، تدفق `bodyWriter`/`bodyLength`، رفض الاستجابة الكبيرة `too_large`، إلغاء الكوروتين `CancellationException` وانقطاع الشبكة `IOException`، رفض ملف Drive فوق `25 MB` قبل الإرسال، وأخطاء المصادقة `401` دون تسريب الرمز.
- **توسعة `ExplorerAndToolsTest.kt` (`:feature:explorer`):** اختبار نسبة الضغط `>100x` لقنابل ZIP، حدود الذاكرة المحمولة، وحذف الملفات الجزئية عند الإلغاء.
- **توسعة `AddonProfileLockStoreTest.kt` (`:feature:addons`):** اختبار منع تصادم المفاتيح (الرموز، المسافات، البادئة الطويلة >64 حرفاً، العربية) مع بقاء المفاتيح النقية، واختبار مقاومة القفل لتقديم أو إرجاع ساعة النظام واستمراره بعد إعادة التشغيل.
- **توسعة `CompatRuntimeSecurityTest.kt` (`:feature:compat-runtime`):** اختبار تزوير علامات CSP/Shim داخل تعليقات HTML أو وسم `<meta>` مضعَّف، واختبار القائمة البيضاء الدقيقة `allowedExternalHosts` لكل من `connect-src` وطلبات الشبكة.

## اختبارات الدفعة (هـ) الجديدة لتغطية التصميم ولوحة المالك والجهاز

- **`AlaisaiI18nIntegrityTest.kt`** (`:core:design` — أول حزمة اختبار في الوحدة): التحقق من أن قاموس الإنجليزية يحتوي >= 1,500 مفتاح بلا مفاتيح أو قيم فارغة، ومن دقة الترجمة والرجوع الآمن للعربية عند غياب المفتاح.
- **`OwnerUiStateParityTest.kt`** (`:feature:owner`): التحقق من الحالة الافتراضية المقفلة لـ `OwnerUiState` دون أسرار، وقواعد `OwnerAccessHelper` (`isOwnerKeyLengthValid` و`401/403`)، واستدعاء `OwnerConfirmPrompt` عند التأكيد الصريح فقط.
- **توسعة `AlaisaiDeviceSmokeTest.kt`** (`app/src/androidTest/` — `3 → 5` اختبارات): إضافة اختبار تشفير وفك تشفير الخزنة `AES-256-GCM` وكشف العبث (`GeneralSecurityException`) على محرك Android الفعلي، واختبار تبديل الترجمة عربي/إنجليزي.

## فجوات الاختبار الحرجة المتبقية

1. **مخطط Room التاريخي `v1 → v2`**: غير موجود في المستودع؛ أُغلق مسار `v2 → v3` وتُفعّل `exportSchema = true` مع إزالة الترحيل التدميري، وبقي مسار `v1 → v2` موثّقاً كمخاطرة إن وُجدت نسخ قديمة جداً ميدانياً.
2. **تشغيل `AlaisaiDeviceSmokeTest` على جهاز حقيقي/محاكي** + فحص ميداني لـ FCM وExoPlayer/PiP و`MediaRecorder` و`WebDAV`.
3. **تشغيل GitHub Actions** فعلياً للتحقق من نجاح الـ **62/62** حزمة JVM + `lintDebug` + **`assembleRelease` (R8)** بعد الدفعة (هـ) وإصلاح حواف الحوارات (`BUILD VERIFIED: NO` محلياً لعدم توفّر JDK/Android SDK).
4. تغطية اختبارات UI الكاملة للبنود `e2e44`–`e2e54` (التقارير المالية، الإشعارات الحية، وبوابة الطلبات).
