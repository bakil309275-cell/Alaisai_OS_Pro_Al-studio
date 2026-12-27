# مواصفة Alaisai Native Plugin SDK v1 (`Phase 7c`)

> **الموقع داخل المشروع:** `/android-native/feature/addons/src/main/java/io/github/bakil309275/alaisai/feature/addons/sdk/`
> **الإصدار الحالي للعقد:** `NATIVE_PLUGIN_SDK_API_VERSION = 1`
> **القاعدة المعمارية:** جميع الإضافات الجديدة تُبنى أصلياً بـ **Kotlin + Jetpack Compose** دون أي `WebView`. تبقى الإضافات الثمانية القديمة فقط ضمن `:feature:compat-runtime` (المرحلة 7b).

---

## 1. الفصل بين الإضافات القديمة (7b) وإضافات SDK الأصلية (7c)

يميز `UnifiedAddonCatalog` (`AddonCatalogAdapter.kt`) بوضوح بين نوعي التشغيل داخل الكتالوج والمشغّل ويمنع تضارب المعرّفات بينهما:

| النوع (`AddonRuntimeKind`) | المحرّك | التنسيق | استخدام WebView |
| --- | --- | --- | --- |
| `COMPAT_WEB_SANDBOX` *(7b)* | `:feature:compat-runtime` (`WebViewAssetLoader` + `WebMessageListener`) | `.alaisai-addon.json` (بعد فحص `AddonPackageValidator`) | نعم (معزول تماماً) |
| `NATIVE_COMPOSE_SDK` *(7c)* | `:feature:addons` (`NativePluginRegistry` + Jetpack Compose) | واجهة `AlaisaiNativePlugin` | **لا (أصلي 100%)** |

---

## 2. دورة حياة الإضافة (Lifecycle)

يُدار كل ملحق أصلي بشكل مستقل عبر `NativePluginRegistry` وفق الآلة الحالة التالية:

```text
REGISTERED → INITIALIZED → STARTED ↔ PAUSED → STOPPED → DISPOSED
                 │             │         │         │
                 └─────────────┴─────────┴─────────┴──→ FAILED (معزول)
```

- أي انتقال غير مسموح (مثل `pause` قبل `start`) يُرفض بـ `PluginResult.Denied`.
- أي استثناء غير معالج في أي مرحلة (`onInitialize`, `onStart`, `onPause`, `onStop`, `onDispose`, `renderEntryPoint`) ينقل **تلك الإضافة وحدها** إلى `FAILED` ويسجّل `PluginFaultRecord` منظّفاً (دون stack trace أو أسرار) دون التأثير على التطبيق المضيف أو بقية الإضافات.
- استثناءات `CancellationException` تُعاد كما هي لسلامة Coroutines.

---

## 3. نموذج الصلاحيات المعلنة (`PluginPermission`)

الصلاحيات محدودة وواضحة ومعلنة مسبقاً في `NativePluginManifest.declaredPermissions` (مبدأ أقل امتياز):

| المعرّف | مستوى الخطورة | الوصف |
| --- | --- | --- |
| `storage.local.read` | `LOW` | قراءة مفاتيح الإضافة من مساحتها المعزولة فقط (`native-plugin:<id>`) |
| `storage.local.write` | `LOW` | كتابة وحذف مفاتيح الإضافة ضمن حصتها |
| `ui.toast` | `LOW` | عرض تنبيه قصير (حد أقصى 240 حرفاً) |
| `network.https.allowed_hosts` | `MEDIUM` | طلبات HTTPS لنطاقات DNS عامة مصرّح بها حرفياً في `allowedNetworkHosts` |
| `share.sheet` | `MEDIUM` | مشاركة نص عبر نافذة أندرويد (حد أقصى 4,000 حرف) |
| `clipboard.write` | `MEDIUM` | نسخ نص إلى الحافظة (حد أقصى 4,000 حرف) |
| `vault.namespace` | `HIGH` | صلاحية محجوزة لمساحة خزنة الإضافة مستقبلاً |

> **محظورات مطلقة:** لا يوفر `NativePluginContext` أي وصول إلى `Context` الخام، أو `SecureSessionStore`، أو مفاتيح المالك/السحابة/GitHub PAT، أو جداول Room مباشرة، أو نظام الملفات الخام، أو جهات الاتصال/الموقع/الكاميرا/الميكروفون.

---

## 4. حدود التخزين والشبكة (`PluginResourceLimits`)

- **التخزين المعزول:** مساحة مستقلة `native-plugin:<id>` — افتراضياً `2 MB` و`500` مفتاح (سقف أقصى صارم `20 MB` و`2,000` مفتاح).
- **الشبكة الآمنة:**
  - `HTTPS` فقط مع رفض `http://`، ورفض حيل `userinfo` (`user@host`).
  - قائمة بيضاء حرفية للنطاقات العامة في `allowedNetworkHosts`؛ يُرفض أي wildcard (`*`) أو `localhost` أو `.internal`/`.local` أو عناوين IP لمنع SSRF.
  - إزالة ترويسات الأسرار تلقائياً قبل التنفيذ (`Authorization`, `Proxy-Authorization`, `Cookie`, `Set-Cookie`, `X-Owner-Key`, `X-Cloud-Key`, `X-GitHub-Token`).
  - حد حجم جسم الطلب افتراضياً `1 MB` (أقصى `5 MB`)، وحد معدل `30` طلباً/دقيقة افتراضياً (أقصى `120`).

---

## 5. مثال إضافة أصلية مصغّرة

```kotlin
class QuickCounterPlugin : AlaisaiNativePlugin {
    override val manifest = NativePluginManifest(
        id = "quick-counter",
        name = "عدّاد سريع",
        version = "1.0.0",
        declaredPermissions = setOf(
            PluginPermission.STORAGE_LOCAL_READ,
            PluginPermission.STORAGE_LOCAL_WRITE,
        ),
    )

    override fun renderEntryPoint(context: NativePluginContext): @Composable () -> Unit = {
        // واجهة Jetpack Compose أصلية دون WebView
    }
}
```
