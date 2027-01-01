# دليل تحصين `verifyGoogleToken` على Cloudflare Worker

> **ملاحظة:** هذه الوثيقة إرشادية فقط خارج `reference/Alaisai_OS_Pro_v2.33.2/` (للقراءة فقط). تُطبَّق هذه التعديلات داخل مستودع الخادم (Cloudflare Worker) نفسه، ولا تمسّ تطبيق Android الأصلي.

## لماذا يُوصى بهذا التحصين؟
في النسخة المرجعية الحالية `tools/worker/worker.js`، تتحقق دالة `verifyGoogleToken(idToken, env)` من الرمز عبر نقطة `https://oauth2.googleapis.com/tokeninfo` وتفحص:
- `sub`
- `email`
- `email_verified`
- `aud`

لكنها لا تتحقق صراحةً من حقل **`iss`** (الجهة المُصدِرة)، وتعتمد على طلب خارجي في كل تسجيل دخول بدلاً من التحقق المحلي من التوقيع عبر **Google JWKS**.

## الخطوة 1: تحقق صريح من `iss` و`exp` (تعديل سريع فوري)
أضف التحقق التالي مباشرةً بعد فحص `aud` داخل `verifyGoogleToken`:

```js
const VALID_ISSUERS = new Set([
  'https://accounts.google.com',
  'accounts.google.com',
]);

if (!VALID_ISSUERS.has(String(payload.iss || '').trim())) {
  return null;
}

const nowSec = Math.floor(Date.now() / 1000);
const expSec = Number(payload.exp || 0);
if (!Number.isFinite(expSec) || expSec <= nowSec) {
  return null;
}
```

## الخطوة 2 (موصى بها للإنتاج): التحقق المحلي عبر Google JWKS وWeb Crypto
1. اجلب المفاتيح العامة من `https://www.googleapis.com/oauth2/v3/certs` وخزّنها في ذاكرة Worker مؤقتاً وفق ترويسة `Cache-Control: max-age=...`.
2. طابق قيمة `kid` في ترويسة JWT مع المفتاح المناسب (مع إعادة جلب واحدة عند دوران المفاتيح).
3. تحقّق من التوقيع باستخدام `crypto.subtle.verify({ name: 'RSASSA-PKCS1-v1_5' }, key, sigBytes, signedBytes)`.
4. تحقّق من جميع الحقول: `iss`، `aud` (ضد قائمة `GOOGLE_CLIENT_IDS` المسموح بها)، `exp`، `sub`، `email`، و`email_verified === true`.

## الفائدة
- منع قبول أي رمز مُصدَر من جهة غير `accounts.google.com`.
- تقليل زمن الاستجابة والاعتماد على نقطة `tokeninfo`.
- جاهزية إنتاجية أعلى لمسار `POST /v1/auth/google`.
