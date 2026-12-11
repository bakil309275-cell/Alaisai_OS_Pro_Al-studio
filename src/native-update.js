/* تحديث تطبيق أندرويد المغلَّف (Capacitor) من المستودع دون إعادة بناء APK.
 * التطبيق يحمل ملفاته داخله ويعمل منها (دون متصفح). عند وجود إنترنت يقارن release-manifest.json المنشور
 * بنسخته ويحمّل الملفات المتغيّرة فقط إلى مخزن «alaisai-ota» فيخدمها Service Worker قبل الملفات المضمَّنة.
 * إن تعطّل التطبيق مباشرة بعد تحديث يرجع تلقائياً إلى الملفات المضمَّنة (تراجع آمن). لا أثر في المتصفح العادي. */
(function () {
  'use strict';
  const NATIVE = location.hostname === 'localhost' && location.protocol === 'https:' && (window.Capacitor || window.NATIVE_FORCE);
  window.NativeUpdate = { native: !!NATIVE };
  if (!NATIVE) return;
  window.addEventListener('load', () => { if (window.UI && UI.loadScript) UI.loadScript('src/native-perms.js').catch(() => {}); });
  const META_REMOTE = (typeof document !== 'undefined' && typeof document.querySelector === 'function' && (document.querySelector('meta[name="alaisai-native-remote"]') || {}).content) || '';
  const REMOTE = (window.NATIVE_REMOTE || META_REMOTE || 'https://bakil309275-cell.github.io/Alaisai_OS_Pro_Al-studio/').trim().replace(/\/?$/, '/'), OTA = 'alaisai-ota'; window.NativeUpdate.remote = REMOTE;
  const OK = /^(index\.html|manifest\.json|privacy\.html|terms\.html|assets\/|src\/|catalog\/|addons\/|promo\/|store\/)/;
  const SHA1 = /^[0-9a-f]{40}$/;
  const safePath = (p) => typeof p === 'string' && OK.test(p) && !p.includes('\\') && !/[?#]/.test(p) && !p.split('/').some((s) => !s || s === '.' || s === '..');
  const verPart = (v) => String(v || '0').split('.').map((n) => Number.parseInt(n, 10) || 0);
  const verLess = (a, b) => { const x = verPart(a), y = verPart(b); for (let i = 0; i < 3; i++) { const d = (x[i] || 0) - (y[i] || 0); if (d) return d < 0; } return false; };
  const ls = (k, v) => { try { if (v === undefined) return localStorage.getItem(k); if (v === null) localStorage.removeItem(k); else localStorage.setItem(k, v); } catch (_) { /* لا شيء */ } return null; };

  async function gitBlobSha(buf) {
    const subtle = (typeof crypto !== 'undefined' && crypto.subtle) || (typeof window !== 'undefined' && window.crypto && window.crypto.subtle);
    if (!subtle) throw new Error('no-subtle');
    const u8 = new Uint8Array(buf);
    const hdr = new TextEncoder().encode('blob ' + u8.byteLength + '\0');
    const full = new Uint8Array(hdr.byteLength + u8.byteLength);
    full.set(hdr, 0);
    full.set(u8, hdr.byteLength);
    const dig = await subtle.digest('SHA-1', full);
    return Array.from(new Uint8Array(dig), (b) => b.toString(16).padStart(2, '0')).join('');
  }

  // تراجع آمن: إن بقي علم الإقلاع (لم يعش التطبيق 10 ثوانٍ بعد تحديث) نحذف التحديثات ونعود للمضمَّن
  (async () => {
    if (ls('ota_boot') === '1') { await caches.delete(OTA); ls('ota_boot', null); ls('ota_ver', null); ls('ota_fail', String(Date.now())); location.reload(); return; }
    if (ls('ota_ver')) { ls('ota_boot', '1'); setTimeout(() => ls('ota_boot', null), 10000); }
  })();

  async function localManifest() {
    const c = await caches.open(OTA), hit = await c.match('release-manifest.json');
    if (hit) return hit.json();
    const r = await fetch('release-manifest.json', { cache: 'no-store' }); return r.ok ? r.json() : null;
  }
  let inflight = null;
  async function runCheck() {
    if (!navigator.onLine) return { state: 'offline' };
    let rem; try { const r = await fetch(REMOTE + 'release-manifest.json?t=' + Date.now(), { cache: 'no-store' }); if (!r.ok) throw 0; rem = await r.json(); } catch (_) { return { state: 'error' }; }
    if (!rem || typeof rem.files !== 'object' || Array.isArray(rem.files)) return { state: 'error' };
    if (typeof window.APP_VERSION === 'string' && rem.version && verLess(rem.version, window.APP_VERSION)) return { state: 'current', version: window.APP_VERSION };
    const loc = (await localManifest()) || { version: '', files: {} };
    const locFiles = (loc && typeof loc.files === 'object' && !Array.isArray(loc.files)) ? loc.files : {};
    const todo = Object.keys(rem.files).filter((p) => safePath(p) && String(locFiles[p] || '').toLowerCase() !== String(rem.files[p] || '').toLowerCase());
    if (!todo.length) return { state: 'current', version: rem.version };
    if (todo.length > 400) return { state: 'error' };
    for (const p of todo) if (!SHA1.test(String(rem.files[p] || '').toLowerCase())) return { state: 'error' };
    const staged = []; let i = 0, bad = false;
    await Promise.all(Array.from({ length: 6 }, async () => {
      while (i < todo.length && !bad) {
        const p = todo[i++];
        const exp = String(rem.files[p] || '').toLowerCase();
        try {
          const r = await fetch(new URL(p, REMOTE).href, { cache: 'no-store' });
          if (!r.ok) throw 0;
          const buf = await r.arrayBuffer();
          if ((await gitBlobSha(buf)) !== exp) throw 0;
          const t = r.headers.get('content-type');
          staged.push([p, new Blob([buf], { type: t || 'application/octet-stream' }), t]);
        } catch (_) { bad = true; }
      }
    }));
    if (bad) return { state: 'error' };
    const c = await caches.open(OTA);
    for (const [p, b, t] of staged) { const rs = new Response(b, { headers: { 'content-type': t || 'application/octet-stream' } }); await c.put(new Request(new URL(p, location.origin + '/')), rs); if (p === 'index.html') await c.put(new Request(new URL('./', location.origin + '/')), new Response(b, { headers: { 'content-type': 'text/html; charset=utf-8' } })); }
    await c.put('release-manifest.json', new Response(JSON.stringify(rem), { headers: { 'content-type': 'application/json' } }));
    ls('ota_ver', rem.version || '1'); ls('ota_boot', null); ls('ota_last', String(Date.now()));
    return { state: 'updated', version: rem.version, n: staged.length };
  }
  async function check(manual) {
    if (inflight) return inflight;
    inflight = runCheck().finally(() => { inflight = null; });
    return inflight;
  }
  window.NativeUpdate.check = check;
  window.NativeUpdate.run = async function () {
    const r = await check(); if (r.state === 'updated') {
      const t = window.UI && UI.toast ? UI.toast('⬆️ تم تنزيل تحديث التطبيق (' + (r.version || '') + ')', 'success', 30000) : null;
      if (t) { const b = document.createElement('button'); b.className = 'btn btn-sm btn-primary'; b.textContent = 'إعادة التشغيل'; b.onclick = () => location.reload(); t.appendChild(b); } else location.reload();
    } return r;
  };
  // عند الإقلاع (بعد هدوء التحميل) ثم عند العودة للتطبيق
  const go = () => { const last = +ls('ota_chk') || 0; if (Date.now() - last < 3 * 3600000) return; ls('ota_chk', String(Date.now())); window.NativeUpdate.run().catch(() => {}); };
  window.addEventListener('load', () => setTimeout(go, 4000));
  document.addEventListener('visibilitychange', () => { if (!document.hidden) go(); });
})();
