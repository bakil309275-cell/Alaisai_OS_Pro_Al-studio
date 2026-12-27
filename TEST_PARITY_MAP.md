# خريطة تكافؤ الاختبارات — `/android-native/` مقابل `/tests/` (41 اختبار E2E)

> **ملاحظة:** هذه الخريطة تربط ملفات الاختبار الأصلية (**41 ملف `e2e*.py`** — ملاحظة: لا يوجد `e2e6.py` في اللقطة الأصلية، لذا النطاق هو `e2e.py` ثم `e2e2..e2e5` ثم `e2e7..e2e42`) + خوادم المحاكاة الـ 3 + `fixtures/legacy-backup-v1.json` بالاختبارات الأصلية في `/android-native/`.
> **قيد محفوظ:** ملف `push.js` غير موجود في اللقطة الأصلية ولم يُختلَق له سلوك اختباري.

## 1. العينات وخوادم المحاكاة

| المرجع في `/tests/` | الدور | النظير في `/android-native/` | الحالة |
| --- | --- | --- | --- |
| `fixtures/legacy-backup-v1.json` | عيّنة نسخة احتياطية قديمة (كلمة مرور نصية ضعيفة + 3 تطبيقات HTML/iframe) | `core/security/src/test/resources/fixtures/legacy-backup-v1.json` + `Batch10SecurityAndParityTest.kt` | **مغطّى (JVM Unit Test)** |
| `gh_mock.py` | محاكي GitHub API (المستودعات/الشجرة/commits) | `GitHubSyncMockWebServerTest.kt` (`MockWebServer` + التحقق من `force=false` وحراس `OkHttpGitHubHttpTransport`) + `SyncFeatureEnginesTest.kt` | **مغطّى (MockWebServer)** |
| `webdav_mock.mjs` | محاكي WebDAV (PROPFIND/PUT/GET/DELETE) | `WebDavMockWebServerTest.kt` (`OkHttpCloudHttpTransport` + `MockWebServer` على `127.0.0.1`) + `MultiCloudHubTest.kt` | **مغطّى (MockWebServer)** |
| `acloud_mock.mjs` | محاكي العيسائي كلاود (`alc_`) | `AlaisaiCloudMockWebServerTest.kt` (`MockWebServer`: `auth/me`، `sync`، `putEncrypted`/`getDecrypted` دون إرسال نص صريح، `401/413/429/404`، والمهلات) + `MultiCloudHubTest.kt` | **مغطّى (MockWebServer)** |

## 2. خريطة الربط للـ 41 اختبار E2E (`e2e*.py`)

| الملف | نطاق الاختبار الأصلي | النظير في `/android-native/` | الحالة |
| --- | --- | --- | --- |
| `e2e.py` | التدفق الشامل لسطح المكتب والتطبيقات | Compose UI Test مخطط (`app/src/androidTest`) | **مخطط (CI UI)** |
| `e2e2.py` | الإضافات والمتجر والمزامنة مع GitHub الوهمي | `AddonPackageValidatorTest.kt` + `SyncFeatureEnginesTest.kt` + `GitHubSyncMockWebServerTest.kt` | **مغطّى (JVM + MockWebServer)** |
| `e2e3.py` | رفع الملفات والمجلدات (نصية/ثنائية) في المستكشف | `ExplorerAndToolsTest.kt` | **مغطّى جزئياً (JVM)** |
| `e2e4.py` | خزنة الملفات (`Alaisai.vault`) | `VaultStorageEngineTest.kt` | **مغطّى (JVM)** |
| `e2e5.py` | مركز التحكم والإدارة المحلية | `AlaisaiCryptoEngineTest.kt` + UI مخطط لـ `AdminControlWindow` | **جزئي (JVM)** |
| `e2e7.py` | الواجهة الخلفية والتفاعل الأساسي | `ApiMockWebServerTest.kt` (`AlaisaiApi` + `EcoApi` عبر `MockWebServer`: نجاح، 401/403/404/500، ومهلة القراءة) | **مغطّى جزئياً (MockWebServer)** |
| `e2e8.py` | مركز التخزين الموحّد | `MultiCloudHubTest.kt` + `WebDavMockWebServerTest.kt` | **مغطّى (JVM + MockWebServer)** |
| `e2e9.py` | المشاركة والإطلاق وQR | Compose UI / Android Test مخطط لـ `ChannelShareWindows` | **مخطط (CI UI)** |
| `e2e10.py` | البداية الفارغة والشجرة الهرمية (مكتب المحامي) والرفع | `ExplorerAndToolsTest.kt` (`TreeOperations`) + `UploadAndMediaStateTest.kt` | **مغطّى جزئياً (JVM)** |
| `e2e11.py` | GitFlash مع GitHub الوهمي | `SyncFeatureEnginesTest.kt` (`GitFlashEngine`) + `GitHubSyncMockWebServerTest.kt` (`MockWebServer` `blobs`/`trees`/`commits`/`refs` بـ `force=false`) | **مغطّى (JVM + MockWebServer)** |
| `e2e12.py` | المنصة والاشتراكات | `MockWebServer` + UI Test مخطط لـ `:feature:wallet` | **مخطط (CI)** |
| `e2e13.py` | زر الرجوع التدريجي وسؤال الخروج | Compose UI Test مخطط لـ `BackHandler` | **مخطط (CI UI)** |
| `e2e14.py` | شريط الموجز والملف الشخصي ووجهات النشر | `FeedFilterHelperTest.kt` (`FeedCategoryFilter` + فلاتر الموجز) + UI Test مخطط لـ `:feature:feed` | **مغطّى جزئياً (JVM)** |
| `e2e15.py` | تجاوز الروابط البديلة + المجموعات + مطابقة الإصدار | `Batch10SecurityAndParityTest.kt` + `RelayFailoverMockWebServerTest.kt` (`MockWebServer`) | **مغطّى (JVM + MockWebServer)** |
| `e2e16.py` | الرفع المجزّأ + حذف الحساب + حماية إضافات المالك | `UploadAndMediaStateTest.kt` + `ValidatedAddonSandboxLauncherTest.kt` | **مغطّى جزئياً (JVM)** |
| `e2e17.py` | التحديث التلقائي والتراجع الآمن (`ota_boot`) | `Batch10SecurityAndParityTest.kt` (`NativeUpdateEngine`) | **مغطّى (JVM)** |
| `e2e18.py` | غلاف الفيديو والتشغيل الصامت وتفعيل R2 | `UploadAndMediaStateTest.kt` (`MediaPlaybackState`) + UI مخطط | **جزئي (JVM)** |
| `e2e19.py` | مساعد كلود والحارس والأجهزة الموثوقة | `MockWebServer` + UI Test مخطط لـ `:feature:owner` | **مخطط (CI)** |
| `e2e20.py` | المدد والأسعار + زر العين + وضع التطبيق الأصلي | Compose UI Test مخطط لـ `:feature:wallet` | **مخطط (CI UI)** |
| `e2e21.py` | المساعد دون إنترنت + رجوع الهاتف | Compose UI Test مخطط | **مخطط (CI UI)** |
| `e2e22.py` | مشغّل الفيديو الذكي والكاش | `UploadAndMediaStateTest.kt` + ExoPlayer instrumented مخطط | **جزئي (JVM)** |
| `e2e23.py` | الأصدقاء المباشر والمحادثة ومزامنة المجموعات | `ChatLayerTest.kt` (`ChatController` / `ChatPolicy`) | **مغطّى جزئياً (JVM)** |
| `e2e24.py` | بحث المالك الشامل | `MockWebServer` + UI Test مخطط لـ `:feature:owner` | **مخطط (CI)** |
| `e2e25.py` | التخزين الأساسي (Mirror) وأجهزة المالك وبحث الأشخاص | `MirrorPolicyEngineTest.kt` | **مغطّى جزئياً (JVM)** |
| `e2e26.py` | واجهة تحكم الفيديو وملء الشاشة | `FeedFilterHelperTest.kt` (`VideoPlayerMath`: نسبة العرض والخطوات والتنقل الرأسي) + UI Test مخطط لـ `FeedVideoOverlays` | **مغطّى جزئياً (JVM)** |
| `e2e27.py` | إعدادات مزودي التحقق للمالك والبلاغات | UI Test مخطط لـ `:feature:owner` | **مخطط (CI UI)** |
| `e2e28.py` | حواف الشاشة + حفظ المرآة في مجلد الهاتف | `MirrorPolicyEngineTest.kt` + `MultiCloudHubTest.kt` (`SAF`) | **مغطّى جزئياً (JVM)** |
| `e2e29.py` | النافذة العائمة للفيديو (PiP) وإعادة المحاولة | **`GlobalPipGeometryAndControllerTest.kt`** (`PipGeometryMath` + `GlobalPipController` + `onUserLeaveHint`) + `FeedFilterHelperTest.kt` (`VideoPlayerMath.clampSeekMs`) | **مغطّى (JVM)** |
| `e2e30.py` | جلب القناة عبر المرايا والتحويل لرابط بديل | `RelayFailoverMockWebServerTest.kt` (`MockWebServer` 5xx + انقطاع الخادم الأساسي) | **مغطّى (MockWebServer)** |
| `e2e31.py` | تحديث صفوف لوحة المالك في مكانها | Compose UI Test مخطط لـ `:feature:owner` | **مخطط (CI UI)** |
| `e2e32.py` | تنزيل/رفع الفيديو المتزامن ونسبة التقدم `<= 100%` | `UploadAndMediaStateTest.kt` | **مغطّى جزئياً (JVM)** |
| `e2e33.py` | اختيار اللغة والاتجاه (RTL/LTR) | `AlaisaiPhase1ScreenshotTest.s15_desktopEnglishLtrMobile` (`Roborazzi` + `LocalAlaisaiLanguage="en"` + `LayoutDirection.Ltr`) + `AlaisaiI18n.tr()` في 13 ملف Compose | **مغطّى جزئياً (Roborazzi LTR)** |
| `e2e34.py` | إتاحة الوصول (قارئات الشاشة والتسميات) | Compose Accessibility Test مخطط | **مخطط (CI UI)** |
| `e2e35.py` | التحميل الكسول لوحدات المشاركة والمستكشف | Gradle modularization (lazy feature entry) + Baseline Profile مخطط | **مكافئ معمارياً** |
| `e2e36.py` | عدم استبدال التطبيق بصفحة خطأ دون إنترنت | Room/DataStore Offline Architecture (لا Service Worker) | **مكافئ معمارياً** |
| `e2e37.py` | فك ZIP ورفض قنبلة الضغط وZip Slip | `ExplorerAndToolsTest.kt` (`SafeZipExtractor`) | **مغطّى (JVM)** |
| `e2e38.py` | إعادة محاولة طلبات القراءة عند 500 دون تكرار الكتابة | `RelayFailoverMockWebServerTest.kt` (`GET` يعيد المحاولة، `POST` لا يعيد المحاولة أبداً) | **مغطّى (MockWebServer)** |
| `e2e39.py` | WebDAV: رفض `http://` للإنترنت العام والسماح للمحلي فقط | `MultiCloudHubTest.kt` (`CloudSecurityPolicy.isDavUrlAllowed`) | **مغطّى (JVM)** |
| `e2e40.py` | عرض الموجز فوراً من الكاش المحلي أثناء التحديث | Paging 3 + Room (`FeedRemoteMediator`) — اختبار UI مخطط | **جزئي (معماري)** |
| `e2e41.py` | قبول رسائل الإشعار من أصل التطبيق فقط | `CompatRuntimeSecurityTest.kt` (`WebMessageListener` origin lock) | **مغطّى جزئياً (JVM)** |
| `e2e42.py` | العيسائي كلاود: رفض المفتاح الخاطئ + مرآة مشفرة واستعادة | `AlaisaiCloudMockWebServerTest.kt` (`MockWebServer`) + `MultiCloudHubTest.kt` + `MirrorPolicyEngineTest.kt` | **مغطّى (JVM + MockWebServer)** |

## 3. ملخص التغطية الحالي في `android-ci.yml`
- **حزم اختبارات وحدة JVM المفعّلة في CI (28 ملف اختبار):**
  1. `core/security`: `AlaisaiCryptoEngineTest.kt` + **`Batch10SecurityAndParityTest.kt`**
  2. `core/network`: **`Batch8ContractAndGuardTest.kt`** *(موسّع في الدفعتين #12/#13 بعقود الإعلانات والمكافآت والنسخ وتأكيد الكروت ومتجر `EcoSpend` وملكية `EcoMeResponse.owned`)* + **`ApiMockWebServerTest.kt`** + **`RelayFailoverMockWebServerTest.kt`**
  3. `feature/addons`: `AddonPackageValidatorTest.kt` + `VaultStorageEngineTest.kt` + `ValidatedAddonSandboxLauncherTest.kt` + **`LocalAddonAndKvStoreTest.kt`** + `NativePluginSdkTest.kt`
  4. `feature/compat-runtime`: `CompatRuntimeSecurityTest.kt`
  5. `feature/sync`: `SyncFeatureEnginesTest.kt` + **`SyncConfigHelperTest.kt`** + **`RollingBackupStoreTest.kt`** + **`GitFlashTreeHelperTest.kt`** + **`GitHubSyncMockWebServerTest.kt`** + `MultiCloudHubTest.kt` + **`WebDavMockWebServerTest.kt`** + **`AlaisaiCloudMockWebServerTest.kt`** + **`MirrorPolicyEngineTest.kt`**
  6. `core/media`: `UploadAndMediaStateTest.kt` + **`FileUploadCheckpointStoreTest.kt`** + **`GlobalPipGeometryAndControllerTest.kt`** *(هندسة السحب الحر ثنائي الأبعاد وتقييد نسبة `Rational` وترقية الفيديو عند زر الرئيسية)*
  7. `feature/explorer`: `ExplorerAndToolsTest.kt`
  8. `feature/feed`: **`ChatLayerTest.kt`** + **`FeedFilterHelperTest.kt`**
  9. `feature/wallet`: **`WalletRulesTest.kt`** *(موسّع في الدفعتين #12/#13 باختبارات `isValidAdId` و`formatRewardOutcome` و`validateSpendRequest` و`isOwned`)*
  10. `feature/owner`: **`A4CardGridLayoutTest.kt`** *(هندسة شبكة A4 3×8 = 24 كرتاً/صفحة ومنع التداخل والخروج عن الهوامش)*
- **لقطات Compose الحقيقية عبر Roborazzi (`native-screenshots.yml`):** **17 لقطة** (تشمل `s15_desktopEnglishLtrMobile` للإنجليزية واتجاه `LTR` و`s16_communityHeaderConnectingDarkMobile` لرأس المنصة المضغوط و`s17_videoTimelineAndRailDarkMobile` لشريط الزمن `LTR` `0:05 / 0:20` والأزرار بلا دوائر).
- **الخطوة اللاحقة في CI:** ربط Google Drive OAuth (بمجرد توفير Client ID وSHA-1 فعليَّين)، واختبارات Compose UI / التفاعلية على محاكي API 35.
