# مصفوفة التطابق الفعلي — Alaisai OS Pro Native (`2.33.2-native`)

> **ملاحظة صدق هندسي:** استُبدلت التقديرات المتفائلة السابقة (المبنية على خط الأساس `2.30.0` ونسبة `95.2%` و`33` حزمة اختبار) بجردٍ مباشر للشيفرة المصدرية الفعلية في `android-native/` مقابل `reference/Alaisai_OS_Pro_v2.33.2/`.  
> لا يُدّعى اكتمال `100%` لأي وحدة دون دليل اختبار حقيقي (تشغيلي أو ميداني).

## الأرقام الموثّقة مباشرةً من الشيفرة

| المؤشر | القيمة الفعلية | الملاحظة |
| --- | ---: | --- |
| ملفات المرجع `reference/.../src/*.js` | **33** | تشمل `commerce.js`, `community.js`, `cloud.js`, `gitflash.js`, وغيرها |
| ملفات الاختبار المرجعية `tests/e2e*.py` | **53** | من `e2e.py` حتى `e2e54.py` (`e2e6.py` غير موجود في المرجع) |
| ملفات Kotlin الرئيسية (`src/main`) | **154** | موزّعة على `:app`, `:core:*`, `:feature:*` (+2 في الدفعة هـ: `OwnerDashboardDialogs.kt`, `WorkspaceUiModels.kt`) |
| ملفات اختبار Kotlin (`src/test`) | **61** | **61/61** حزمة JVM مدرجة ومطابَقة 1:1 في `android-ci.yml` (`333` حالة `@Test`؛ تشمل `:core:design:AlaisaiI18nIntegrityTest` و`:feature:owner:OwnerUiStateParityTest` في الدفعة هـ — الدفعة د خضراء على `aace0ce2`) |
| اختبارات `src/androidTest` (Instrumentation) | **1** | `AlaisaiDeviceSmokeTest.kt` (**5** اختبارات دخان للأجهزة الحقيقية/المحاكيات تشمل تشفير الخزنة وكشف العبث والترجمة) |
| مفاتيح الترجمة `AlaisaiI18n.kt` | **1,714** | 0 تكرار |
| توقعات Retrofit المعلنة | **128** | **2** دالتان غير مستدعاتين مباشرةً (`getFileMeta`, `getFileChunk`؛ بث قطع D1 يمرّ عبر `D1ChunkDataSource` + `OkHttpClient`) بعد ربط `PushApi.status()` في الدفعة د |
| استخدام `rememberSaveable` / `SavedStateHandle` | **137 / 6 مواضع (3 ملفات)** | مُفعّلة للحالة غير الحساسة فقط عبر `AlaisaiWorkspaceViewModel`, `OwnerViewModel`, `WalletViewModel` والشاشات (0 أسرار مخزّنة في الحالة المحفوظة) |
| نسبة التطابق التقديرية الموزونة (على مستوى الشيفرة) | **~88.1%** | محسوبة بشفافية على 36 بنداً (33 `src/*.js` + 3 `tools/worker/*.js`): `12×1.0 + 22×0.85 + 2×0.50 = 31.7 / 36` — تستثني التشغيل الميداني على الأجهزة الحقيقية |
| إصدار التطبيق (`app/build.gradle.kts`) | `2.33.2-native` | `versionCode = 23320`, `compileSdk/targetSdk = 35`, `minSdk = 24` |

## التصنيفات القياسية

- **مكتملة ومربوطة فعلياً**
- **مكتملة برمجياً لكنها غير مربوطة**
- **منفذة جزئياً**
- **غير منفذة**
- **تحتاج اختباراً ميدانياً**

---

## جدول التطابق التفصيلي لوحدات المرجع (33 وحدة `src/*.js` + الخادم)

| وحدة المرجع | المقابل الأصلي في `android-native/` | الحالة الفعلية | الفجوة أو الملاحظة الموثّقة |
| --- | --- | --- | --- |
| `src/security.js` | `AlaisaiCryptoEngine.kt`, `SecureSessionStore.kt`, `SessionStoreEngine.kt` | تحتاج اختباراً ميدانياً | تم تأمين `SecureSessionStore` في الدفعة (أ): طابور كتابة `Mutex` مع إعادة محاولة، إزالة `runBlocking` من الخيط الرئيسي، وقفل غير تدميري عند تلف Keystore دون مسح البيانات + `SessionStoreEngineTest` (9 اختبارات). يبقى قفل المحاولات المعتمد على `currentTimeMillis` للدفعة ب واختبار Keystore على جهاز حقيقي. |
| `src/i18n.js` + `src/lang/` | `AlaisaiI18n.kt`, `AlaisaiI18nIntegrityTest.kt` | مكتملة ومربوطة فعلياً | 1,714 مفتاحاً فريداً مع دعم RTL/LTR + اختبار سلامة `:core:design` (الدفعة هـ) واختبار على الجهاز الحقيقي. |
| `src/theme-boot.js` + `src/ui.js` | `core/design/*`, `MainActivity.kt` | مكتملة ومربوطة فعلياً | السمة الداكنة/الفاتحة والألوان الديناميكية والاتجاه مربوطة؛ وحُوّل `showSplash` في `MainActivity.kt` إلى `rememberSaveable` (الدفعة أ). |
| `src/nav.js` | `AlaisaiMainShell.kt` + `BackHandler` | تحتاج اختباراً ميدانياً | التنقل وزر الرجوع واستعادة مكدّس النوافذ والتبويب النشط والبحث عبر `rememberSaveable` و`SavedStateHandle` (الدفعة أ)؛ تحتاج اختبار قتل عملية فعلي (`Don't keep activities`) على جهاز. |
| `src/main.js` | `AlaisaiMainShell.kt`, `AlaisaiWorkspaceViewModel.kt`, `WorkspaceUiModels.kt` | منفذة جزئياً | الدفعة (هـ): استخراج نماذج الحالة إلى `WorkspaceUiModels.kt` (`234` سطراً) وتقليص `AlaisaiWorkspaceViewModel.kt` إلى `4,093` سطراً. |
| `src/version.js` | `AppVersionInfo.kt`, `WhatsNewDialog` | مكتملة ومربوطة فعلياً | مرتبطة بالإصدار `2.33.2-native` وتُعرض في الحوار. |
| `src/apps.js` | `AlaisaiMainShell.kt`, `AdminControlWindow.kt`, `QuickBrowserAddonWindow.kt` | مكتملة ومربوطة فعلياً | إطلاق الإضافات الرسمية والمستوردة ومودال إضافة/تعديل التطبيق والمتصفح السريع (9 تصنيفات و30 موقعاً) مربوطة. |
| `src/catalog.js` | `AddonCatalogAdapter.kt`, `StoreWindow.kt` | مكتملة ومربوطة فعلياً | دمج الكتالوج المحلي والبعيد مع فحص `SHA-256` عند التنزيل وزر التحديث. تحتاج اختباراً ميدانياً ضد GitHub Pages الحي. |
| `src/repo-addons.js` | `RepoAddonsMirrorEngine.kt`, `publishAddonToRepository` | تحتاج اختباراً ميدانياً | النشر الذرّي إلى `addons/` و`catalog/index.json` مربوط عبر `GitFlashEngine.commitAtomic`؛ يحتاج اختبار تعارض التحديث المتزامن على مستودع فعلي. |
| `src/addons.js` | `CompatSandboxWebViewFactory.kt`, `CompatBridge.kt`, `CompatAddonAssetHandler.kt`, `AddonProfileLockStore.kt`, `AddonProfileAndLockUi.kt`, `CompatAddonHost.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج): إضافة قدرات `print`/`share`/`vault` مغلقة افتراضياً (`false`) في `CompatSandboxBundle` مع التحقق من MIME/اسم الملف/الحجم وعزل `addon:<id>` وحوارات موافقة صريحة قبل `PrintManager` و`FileProvider` (`compat_share/`). (`CompatRuntimeSecurityTest`: **19** اختباراً.) |
| `src/vault.js` | `VaultStorageEngine.kt`, `VaultFileCipher.kt`, `RoomVaultIndexStore.kt`, `AddonsDataModule.kt` | تحتاج اختباراً ميدانياً | الدفعة (د): تشفير فعلي متدفق **AES-256-GCM** (`AVLT1`) بمفتاح محفوظ في Android Keystore/Tink (`encryptedAtRest = true`) مع AAD مربوط بنطاق الجهاز ومعرّف السجل + استمرار قراءة الملفات القديمة غير المشفّرة دون فقدان بيانات. |
| `src/storage.js` | `RollingBackupStore.kt`, `AlaisaiDatabase.kt`, `DatabaseModule.kt` | تحتاج اختباراً ميدانياً | الدفعة (أ): تفعيل `exportSchema = true` وإزالة `fallbackToDestructiveMigration` وإضافة `AlaisaiDatabaseMigrationTest` لـ `MIGRATION_2_3`. تبقى مخاطرة عدم توفّر مخطط تاريخي `v1 → v2` موثّقة بصراحة دون اختراع SQL وهمي. |
| `src/explorer.js` + `src/tree.js` | `ExplorerController.kt`, `ExplorerScreen.kt`, `TreeModel.kt` | مكتملة ومربوطة فعلياً | مربوطة بالمحرك والشاشة واختبار `ExplorerAndToolsTest`. تحتاج اختباراً ميدانياً للمجلدات الكبيرة (SAF). |
| `src/unzip.js` | `SafeZipExtractor.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب): حدود ذاكرة محمولة (`16 MB`/`48 MB`) لـ `readEntries()`، فحص نسبة الضغط `>100x` فوق `1 MB`، وحذف جميع الملفات الجزئية عند الإلغاء أو الفشل. |
| `src/uploader.js` | `ResumableUploadEngine.kt`, `UploadWorkScheduler.kt` | تحتاج اختباراً ميدانياً | منطق التجزئة ونقاط الاستئناف مختبر بوحدات JVM؛ يتطلب اختباراً فعلياً مع انقطاع الشبكة وWorkManager على جهاز حقيقي. |
| `src/vplayer.js` | `VideoPlayerFactory.kt`, `D1ChunkDataSource.kt`, `MediaCacheProvider.kt`, `GlobalPipController.kt`, `GlobalPipOverlay.kt` | تحتاج اختباراً ميدانياً | بث قطع D1 وExoPlayer والنافذة العائمة PiP مربوطة ومُنظَّفة بـ `onDispose`؛ تتطلب اختباراً على أجهزة فعلية وإصدارات أندرويد مختلفة. |
| `src/chat.js` | `ChatController.kt`, `ChatScreen.kt`, `ModuleHubWindows.kt` | مكتملة ومربوطة فعلياً | الرسائل النصية والصوتية وحالة الكتابة مربوطة، و`MediaRecorder` و`ExoPlayer` يُحرَّران في `DisposableEffect`. تحتاج اختباراً ميدانياً لصلاحية الميكروفون وجودة الصوت. |
| `src/community.js` | `CommunityWindow.kt`, `FeedScreen.kt`, `FeedViewModel.kt`, `FeedRepository.kt`, `FeedRemoteMediator.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب): تصغير الصور عبر `SafeImageDecoder` (`inSampleSize` + `try/finally recycle`) لمنع `OOM`؛ يتطلب اختباراً ميدانياً على صور كاميرا كبيرة. |
| `src/commerce.js` | `WalletScreen.kt`, `WalletViewModel.kt`, `WalletRepository.kt`, `EcoApi.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب): حراسة `refreshJob` وتحديثات جزئية (`refreshWalletOnly`, `refreshMyAgentOnly`) بدلاً من 5 طلبات متوازية بعد كل إجراء. مؤقت مكافآت الإعلان يحتاج تأكيد التحقق الخادمي الفعلي. |
| `src/control.js` + `src/ownersearch.js` | `OwnerDashboardScreen.kt`, `OwnerDashboardDialogs.kt`, `OwnerViewModel.kt`, `A4CardPdfPrinter.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب + هـ): حراسة `Job?.isActive` + تحديثات جزئية + فصل جميع الحوارات إلى `OwnerDashboardDialogs.kt` (`4,585 → 3,380` سطراً) + إضافة `OwnerUiStateParityTest.kt`. |
| `src/admin.js` | `AdminControlWindow.kt`, `AlaisaiWorkspaceViewModel.kt` | مكتملة ومربوطة فعلياً | الإعدادات، سياسة زر الملف الشخصي لكل إضافة، السجلات، وإضافة/تعديل التطبيقات مربوطة. |
| `src/devices.js` | `PersonalDevicesSection.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب): إعادة استخدام `SharedOkHttpPool` (بدلاً من إنشاء `OkHttpClient` جديد لكل فحص) وقراءة استجابة محدودة (`64 KB`)؛ ودعم HTTP مقيّد بـ `localhost`/`127.0.0.1` فقط. |
| `src/cloud.js` | `CloudHubWindow.kt`, `AlaisaiCloudProvider.kt`, `WebDavCloudProvider.kt`, `SafFolderCloudProvider.kt`, `GoogleDriveCloudProvider.kt`, `GoogleDrivePkceAuth.kt`, `OAuthRedirectBus.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج): استكمال `GoogleDriveCloudProvider` كـ `BrowsableCloudProvider` (رفع متدفق `>256 KB` وسقف `25 MB`)، وربط OAuth 2.0 **PKCE (`S256`)** دون أي `client_secret` مع تخزين مشفّر للرموز وإلغاء الربط داخل `CloudHubWindow` و`OAuthRedirectBus`. يحتاج اختباراً حياً بمعرّف OAuth حقيقي. |
| `src/gitflash.js` | `GitFlashWindow.kt`, `GitFlashCloudPanel.kt`, `GitFlashCloudsPanel.kt`, `GitFlashEngine.kt`, `DirectCloudUploadEngine.kt` | تحتاج اختباراً ميدانياً | الدفعة (ب + ج): تدفق `bodyWriter`/`bodyLength`، سقف `25 MB` لكل ملف، حدود استجابة `16 MB`، إلغاء `call.cancel()`، وربط Google Drive PKCE (`zero client_secret`) مع `CloudHubWindow`. |
| `src/sync.js` | `EncryptedGitHubSyncEngine.kt`, `SyncWorkScheduler.kt`, `BackgroundSyncCoordinator.kt`, `AlaisaiApp.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج): ترقية منفّذ `WorkManager` ليفحص SHA البعيد ويكتشف التعارضات دون مسح البيانات المحلية أو حفظ عبارة التشفير، مع حفظ الحالة غير السرية وإشعار تنبيه آمن. |
| `src/mirror.js` | `MirrorPolicyEngine.kt` | مكتملة برمجياً لكنها غير مربوطة بالكامل | السياسة مختبرة بوحدات JVM؛ تحتاج تحققاً ميدانياً لتبديل المرايا عند حجب الرابط الأساسي. |
| `src/share.js` + `src/qr.js` | `ChannelShareWindows.kt`, `QrCodeGenerator.kt` | مكتملة ومربوطة فعلياً | توليد QR والمشاركة مربوطان. تحتاج اختباراً ميدانياً لقراءة QR من جهاز ثانٍ. |
| `src/native-update.js` | `NativeUpdateEngine.kt`, `UpdateGuardStore.kt`, `NativeUpdateLifecycleService.kt`, `NativeUpdateCoordinator.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج): ربط كامل بدورة حياة التطبيق (`onAppStart` + `markUiRenderedSafe`)، قائمة نطاقات HTTPS موثوقة، منع الرجوع للإصدار الأقدم، معالجة الانقطاع، وحوار موافقة صريحة قبل فتح متصفح النظام/مُثبِّت Android. |
| `src/native-perms.js` | `MainActivity.kt`, `NotificationPermissionPolicy.kt`, `ChatScreen.kt` | تحتاج اختباراً ميدانياً | الدفعة (د): استبدال طلب `POST_NOTIFICATIONS` المفاجئ بحوار توضيح عربي/إنجليزي لطيف بعد انتهاء شاشة البداية وحفظ خيار التخطي (`alaisai_ui_prefs`) + فحص الصلاحية قبل الإشعارات. |
| `tools/worker/worker.js` | `AlaisaiApi.kt`, `GoogleAuthContractHelper.kt`, `CommunityWindow.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج + هـ): ربط `POST v1/auth/google` عبر `GoogleAuthContractHelper` وتوثيق رقعة تحصين `iss`/`JWKS` لـ `verifyGoogleToken` في `docs/WORKER_GOOGLE_AUTH_HARDENING.md` دون المساس بـ `reference/`. |
| `tools/worker/eco.js` | `EcoApi.kt` | تحتاج اختباراً ميدانياً | جميع نقاط `EcoApi` مستخدمة ومربوطة؛ يتطلب اختباراً كاملاً على خادم إنتاجي فعلي. |
| `tools/worker/push.js` | `PushApi.kt`, `FcmTokenRegistrar.kt`, `AlaisaiFirebaseMessagingService.kt`, `FcmNotificationPolicy.kt`, `OwnerViewModel.kt` | تحتاج اختباراً ميدانياً | الدفعة (ج + د): ربط `PushApi.status()` مباشرةً عبر `FcmTokenRegistrar.fetchStatus()` في `OwnerViewModel` (مع بديل `ecoApi`)، إلغاء `serviceScope` في `onDestroy()`، أيقونة `ic_stat_alaisai.xml`، `VISIBILITY_PRIVATE`، وقائمة سماح للبيانات الممرَّرة. |

---

## ملخص سريع للحالات

| التصنيف | العدد (من 32 صف وحدة) |
| --- | ---: |
| مكتملة ومربوطة فعلياً | **9** |
| مكتملة برمجياً لكنها غير مربوطة (أو جزئياً) | **2** (`NativeUpdateEngine`, `MirrorPolicyEngine`) |
| منفذة جزئياً | **11** |
| غير منفذة | **0** (توجد **ميزات فرعية** غير منفذة مثل `Google Sign-In` و`print/share/vault` في جسر الإضافات وتشفير ملفات الخزنة) |
| تحتاج اختباراً ميدانياً | **10** |

> **الحكم الصريح:** تم إنجاز الدفعات (أ–هـ) داخل `android-native/` مع تحقّق CI أخضر كامل للدفعة (د) على `aace0ce2`. تبقى الدفعة (هـ) بانتظار تأكيد GitHub Actions (`61/61` حزمة) ثم استكمال الأسرار والربط الخارجي والاختبار الميداني على جهاز حقيقي. *(نسبة التطابق المرجعية على مستوى الشيفرة تبقى **~88.1%** دون تضخيم — ركّزت الدفعة هـ على جودة الصيانة وتغطية الاختبارات.)*
