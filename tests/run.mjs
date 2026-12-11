// اختبارات الوحدات: node tests/run.mjs
import vm from 'node:vm'; import fs from 'node:fs'; import os from 'node:os'; import path from 'node:path'; import nodeCrypto from 'node:crypto'; import assert from 'node:assert/strict'; import { execFileSync } from 'node:child_process';
const ctx = { console, TextEncoder, TextDecoder, crypto: nodeCrypto.webcrypto, btoa, atob, Blob, setTimeout, clearTimeout, navigator: {}, localStorage: { getItem: () => null, setItem() {}, removeItem() {} }, document: { addEventListener() {}, readyState: 'loading', visibilityState: 'visible' }, matchMedia: () => ({ matches: false }) };
ctx.window = ctx; ctx.globalThis = ctx; vm.createContext(ctx);
ctx.Viewer = { head: (x) => '<head>' + x + '</head>' }; ctx.OS = { renderDesktop() {} }; ctx.DOMParser = class { parseFromString() { return { head: { querySelectorAll: () => [] }, body: { innerHTML: '' } }; } };
for (const f of ['src/version.js', 'src/ui.js', 'src/tree.js', 'src/security.js', 'src/storage.js', 'src/addons.js']) vm.runInContext(fs.readFileSync(f, 'utf8'), ctx, { filename: f }); // NOSONAR اختبار يشغّل ملفات المشروع نفسها داخل سياق معزول
const { Sec, Store, UI, Addons, Tree } = ctx;
let n = 0; const t = async (name, fn) => { try { await fn(); n++; console.log('✓', name); } catch (e) { console.log('✗', name, '\n ', e.message); process.exitCode = 1; } };

await t('عامل الخدمة يقبل طلب التحديث من نافذة من الأصل نفسه فقط', async () => {
  const handlers = new Map(), pending = [], origin = 'https://app.example';
  let skips = 0;
  const self = { location: { origin }, addEventListener: (type, fn) => handlers.set(type, fn), skipWaiting: async () => { skips++; } };
  vm.runInNewContext(fs.readFileSync('sw.js', 'utf8'), { self }); // NOSONAR اختبار: ملف sw.js من المشروع
  const message = handlers.get('message'), source = { type: 'window' }, waitUntil = (p) => pending.push(p);
  message({ origin: 'https://other.example', source, data: 'SKIP_WAITING', waitUntil });
  message({ origin, source: null, data: 'SKIP_WAITING', waitUntil });
  message({ origin, source, data: 'OTHER', waitUntil });
  assert.equal(skips, 0);
  message({ origin, source, data: 'SKIP_WAITING', waitUntil });
  assert.equal(pending.length, 1);
  await pending[0];
  assert.equal(skips, 1);
});

await t('عامل الخدمة يحذف كاش OTA الأقدم من الحزمة المضمَّنة ويُبقي الأحدث', async () => {
  const mk = async (otaVersion) => {
    const handlers = new Map(), origin = 'https://app.example', store = new Map();
    if (otaVersion) store.set('alaisai-ota', new Map([['release-manifest.json', JSON.stringify({ version: otaVersion })]]));
    const mkCache = (m) => ({ match: async (k) => (m.has(k) ? new Response(m.get(k)) : undefined), add: async () => {}, put: async () => {} });
    const caches = { has: async (n) => store.has(n), open: async (n) => { if (!store.has(n)) store.set(n, new Map()); return mkCache(store.get(n)); }, delete: async (n) => store.delete(n), keys: async () => [...store.keys()] };
    const self = { location: { origin }, addEventListener: (type, fn) => handlers.set(type, fn), skipWaiting: async () => {}, clients: { claim: async () => {} } };
    vm.runInNewContext(fs.readFileSync('sw.js', 'utf8'), { self, caches, Request, URL, location: { origin, hostname: 'app.example' } }); // NOSONAR اختبار: ملف sw.js من المشروع
    let p; handlers.get('activate')({ waitUntil: (x) => { p = x; } }); await p;
    return store.has('alaisai-ota');
  };
  const cur = /const VERSION = '([^']+)'/.exec(fs.readFileSync('sw.js', 'utf8'))[1];
  assert.equal(await mk('0.0.1'), false);
  assert.equal(await mk('2.0.0'), false);
  assert.equal(await mk(cur), true);
  assert.equal(await mk('99.0.0'), true);
  assert.equal(await mk(null), false);
});

await t('عامل الخدمة يعيد الملف المخزّن ويُبقي تحديث الكاش جارياً', async () => {
  const handlers = new Map(), origin = 'https://app.example', writes = [];
  const self = { location: { origin }, addEventListener: (type, fn) => handlers.set(type, fn) };
  const cache = { match: async () => new Response('old'), put: async (_req, res) => writes.push(await res.text()) };
  let finishFetch, response, background;
  const fetch = () => new Promise((resolve) => { finishFetch = resolve; });
  vm.runInNewContext(fs.readFileSync('sw.js', 'utf8'), { self, location: { origin, hostname: 'app.example' }, URL, caches: { open: async () => cache }, fetch }); // NOSONAR اختبار: ملف sw.js من المشروع
  handlers.get('fetch')({
    request: new Request(origin + '/file.js'),
    respondWith: (p) => { response = p; },
    waitUntil: (p) => { background = p; },
  });
  assert.equal(await (await response).text(), 'old');
  finishFetch(new Response('new'));
  await background;
  assert.deepEqual(writes, ['new']);
});

await t('sha256 يطابق Node على عدة مدخلات', () => {
  for (const len of [0, 1, 55, 56, 63, 64, 65, 119, 1000]) {
    const b = nodeCrypto.randomBytes(len);
    assert.equal(Buffer.from(Sec.sha256(b)).toString('hex'), nodeCrypto.createHash('sha256').update(b).digest('hex'), 'len ' + len);
  }
});
await t('تجزئة كلمة المرور والتحقق', async () => {
  const r = await Sec.hash('كلمة-قوية-9'); assert.ok(Sec.isHashRecord(r)); assert.equal(r.algo, 'pbkdf2-sha256');
  assert.ok(await Sec.verify('كلمة-قوية-9', r)); assert.ok(!await Sec.verify('خطأ', r));
  const r2 = await Sec.hash('كلمة-قوية-9'); assert.notEqual(r.salt, r2.salt); assert.notEqual(r.hash, r2.hash);
});
await t('سياسة كلمة المرور', () => {
  assert.ok(Sec.passwordIssue('1234')); assert.ok(Sec.passwordIssue('aaaaaaaa')); assert.ok(Sec.passwordIssue('password'));
  assert.equal(Sec.passwordIssue('Tr0ub4dor&3'), null);
});
await t('تشفير/فك تشفير النسخة', async () => {
  const env = await Sec.encrypt('{"a":"عربي"}', 'pass-123'); assert.ok(env.encrypted && !env.data.includes('عربي'));
  assert.equal(await Sec.decrypt(env, 'pass-123'), '{"a":"عربي"}');
  await assert.rejects(() => Sec.decrypt(env, 'wrong'));
});
await t('ترحيب بملف نسخة المستخدم القديم (v1)', async () => {
  const raw = JSON.parse(fs.readFileSync('tests/fixtures/legacy-backup-v1.json', 'utf8'));
  const db = await Store.migrate(raw);
  assert.equal(db.version, 2); assert.equal(db.config.pass, undefined);
  assert.ok(Sec.isHashRecord(db.config.passHash)); assert.ok(await Sec.verify('1234', db.config.passHash));
  assert.equal(db.config.mustChange, true, 'كلمة 1234 ضعيفة');
  assert.equal(db.config.visits, 1050);
  assert.equal(JSON.stringify(db.registry.map((a) => [a.id, a.type])), JSON.stringify([['app_1', 'html'], ['app_2', 'url'], ['app_3', 'notes']]));
  assert.equal(db.registry[1].content, 'https://www.bing.com');
  assert.ok(!JSON.stringify(db).includes('"pass"'));
});
await t('رفض ملفات غير صالحة', async () => {
  for (const bad of [null, [], 'x', {}, { registry: [] }, { config: {}, registry: 'x' }, { config: {}, registry: [], version: 99 }])
    await assert.rejects(() => Store.migrate(bad));
});
await t('تعقيم السجلات: معرفات مكررة، أنواع، أحجام', async () => {
  const db = await Store.migrate({ config: {}, registry: [
    { id: 'a', name: 'x'.repeat(500), icon: '😀'.repeat(20), type: 'evil', content: '<b>1</b>', order: 5 },
    { id: 'a', name: 'dup', content: 'z' }, { id: '__proto__', name: 'p' }, 'junk', null, { id: 'bad id!', name: 'q' }] });
  assert.equal(new Set(db.registry.map((a) => a.id)).size, db.registry.length);
  assert.ok(db.registry.every((a) => ['html', 'url', 'notes'].includes(a.type) && a.name.length <= 60 && a.icon.length <= 8));
  assert.equal(db.registry.length, 4);
});
await t('ملاحظة قديمة تُرحَّل', async () => {
  const db = await Store.migrate({ config: {}, registry: [] }, { legacyNote: 'ملاحظتي القديمة' });
  assert.equal(db.notes.length, 1); assert.equal(db.notes[0].body, 'ملاحظتي القديمة');
});
await t('ذهاب وإياب التصدير (v2) بلا فقدان', async () => {
  const d = Store.defaults(); d.config.passHash = await Sec.hash('Str0ng!pass'); d.notes.push({ id: 'n1', title: 't', body: 'b', updated: 5 });
  Store.db = d; const payload = JSON.parse(JSON.stringify(Store.exportPayload()));
  const back = await Store.migrate(payload);
  assert.equal(JSON.stringify(back.notes), JSON.stringify(d.notes)); assert.equal(JSON.stringify(back.registry), JSON.stringify(d.registry)); assert.ok(await Sec.verify('Str0ng!pass', back.config.passHash));
});
await t('UI.esc يهرّب الرموز الخطرة', () => assert.equal(UI.esc(`<img src=x onerror="a('b')">&`), '&lt;img src=x onerror=&quot;a(&#39;b&#39;)&quot;&gt;&amp;'));
await t('حزمة إضافة صالحة وأخرى خبيثة', async () => {
  const good = { format: 'alaisai-addon', version: 1, id: 'demo', files: [{ name: 'manifest.json', content: '{"name":"تجربة","icon":"🧪","version":"1.2.3"}' }, { name: 'main.js', content: '1' }] };
  const r = Addons.validatePackage(good); assert.equal(r.manifest.version, '1.2.3'); assert.equal(r.manifest.name, 'تجربة');
  for (const bad of [null, {}, { ...good, id: '../etc' }, { ...good, version: 2 }, { ...good, files: [] }, { ...good, files: [{ name: '../x.js', content: '' }] },
    { ...good, files: [good.files[0], good.files[0]] }, { ...good, files: [{ name: 'manifest.json', content: 'not json' }] },
    { ...good, files: [{ name: 'a.js', content: 'x' }] }, { ...good, files: [good.files[0], { name: 'big.js', content: 'x'.repeat(600000) }] }])
    assert.throws(() => Addons.validatePackage(bad));
});
await t('أسماء الإضافات بأي لغة ومسارات متداخلة', () => {
  for (const ok of ['إضافتي', 'my addon', 'لعبة-الألغاز v2', 'a'.repeat(60), 'مرحبا_world']) assert.ok(Addons.NAME_RE.test(ok), ok);
  for (const bad of ['', ' x', 'x ', '.hid', 'x.', 'a/b', 'a\\b', 'a:b', 'a?b', '..', '__proto__', 'a'.repeat(61), 'x\u0000y']) assert.ok(!Addons.NAME_RE.test(bad), JSON.stringify(bad));
  for (const ok of ['main.js', 'src/bridge/AisaiAdapter.js', 'بيانات/إعدادات.json', 'a/b/c/d/e/f/g/h.txt', 'src/.gitkeep']) assert.ok(Addons.FILE_RE.test(ok), ok);
  for (const bad of ['', '/x', 'x/', 'a//b', '../x', 'a/../b', 'a/./b', 'a/b/c/d/e/f/g/h/i.txt', 'a\\b', 'a/ b']) assert.ok(!Addons.FILE_RE.test(bad), bad);
  const pkg = { format: 'alaisai-addon', version: 1, id: 'لعبتي', files: [{ name: 'manifest.json', content: '{"name":"لعبتي"}' }, { name: 'src/bridge/AisaiAdapter.js', content: 'x' }] };
  const r = Addons.validatePackage(pkg); assert.equal(r.addon.name, 'لعبتي'); assert.equal(r.addon.files[1].name, 'src/bridge/AisaiAdapter.js');
});
await t('هيكل المجلدات وقائمة المجلد', () => {
  const files = ['manifest.json', 'src/a.js', 'src/bridge/AisaiAdapter.js', 'src/bridge/.gitkeep', 'data/فارغ/.gitkeep'].map((name) => ({ name, content: '' }));
  const root = Addons.listDir(files, ''); assert.deepEqual(JSON.parse(JSON.stringify(root.dirs)), ['data', 'src']); assert.equal(root.files.length, 1);
  const src = Addons.listDir(files, 'src'); assert.deepEqual(JSON.parse(JSON.stringify(src.dirs)), ['bridge']); assert.equal(src.files[0].name, 'src/a.js');
  const br = Addons.listDir(files, 'src/bridge'); assert.equal(br.files.length, 1, '.gitkeep مخفي');
});
await t('بناء مستند الإضافة: دمج script/link بالمسار وAlaisai.file', () => {
  const addon = { name: 'ت', files: [{ name: 'manifest.json', content: '{"name":"ت"}' },
    { name: 'index.html', content: '<link rel="stylesheet" href="css/app.css"><main id="a"></main><script src="./src/bridge/A.js"></script>' },
    { name: 'css/app.css', content: 'body{color:red}' }, { name: 'src/bridge/A.js', content: 'window.__A=1' }, { name: 'main.js', content: 'window.__M=1' }, { name: 'data/x.json', content: '{"k":1}' }] };
  const doc = Addons.buildDoc(addon);
  assert.ok(doc.includes('window.__A=1') && doc.includes('body{color:red}') && doc.includes('window.__M=1'));
  assert.ok(!doc.includes('src="./src/bridge/A.js"') && !doc.includes('href="css/app.css"'));
  assert.equal(doc.split('window.__A=1').length, 2, 'يُدمج مرة واحدة');
  assert.ok(doc.includes('Alaisai.file=') && doc.includes('data/x.json') && !doc.includes('"manifest.json"'));
});
await t('مقارنة الإصدارات', () => { assert.equal(Addons.cmpVer('1.10.0', '1.9.9'), 1); assert.equal(Addons.cmpVer('1.0.0', '1.0.0'), 0); assert.equal(Addons.cmpVer('0.9.0', '1.0.0'), -1); });
await t('اتساق رقم الإصدار (version.js / sw.js / package.json)', () => {
  const sw = fs.readFileSync('sw.js', 'utf8').match(/const VERSION = '([\d.]+)'/)[1], pk = JSON.parse(fs.readFileSync('package.json', 'utf8')).version;
  assert.equal(ctx.APP_VERSION, sw); assert.equal(ctx.APP_VERSION, pk); assert.equal(ctx.APP_CHANGELOG[0].v, ctx.APP_VERSION);
});
await t('كل ملفات SW CORE موجودة', () => {
  const core = [...fs.readFileSync('sw.js', 'utf8').match(/const CORE = \[([\s\S]*?)\];/)[1].matchAll(/'\.\/([^']*)'/g)].map((m) => m[1].split('?')[0]).filter(Boolean);
  const missing = core.filter((f) => !fs.existsSync(f)); assert.equal(missing.length, 0, missing.join(','));
});
await t('كل سكربتات index.html موجودة ومسجّلة في SW', () => {
  const html = fs.readFileSync('index.html', 'utf8'), sw = fs.readFileSync('sw.js', 'utf8');
  for (const m of html.matchAll(/<script[^>]+src="([^"]+)"/g)) { assert.ok(fs.existsSync(m[1]), m[1]); assert.ok(sw.includes(`'./${m[1]}'`), 'غير مخزّن في SW: ' + m[1]); }
});
await t('ملف ثنائي: ذهاب وإياب بلا فقد، والنص بـ BOM يبقى حرفياً', () => {
  const png = nodeCrypto.randomBytes(5000), rec = Addons.fromBytes('img/a.png', new Uint8Array(png));
  assert.equal(rec.bin, true); assert.ok(Addons.B64_RE.test(rec.content) && rec.content.length % 4 === 0);
  assert.deepEqual(Buffer.from(Addons.toBytes(rec)), png); assert.equal(Addons.rawSize(rec), 5000);
  const bom = Buffer.concat([Buffer.from([0xEF, 0xBB, 0xBF]), Buffer.from('مرحبا\r\nx')]), t1 = Addons.fromBytes('a.txt', new Uint8Array(bom));
  assert.ok(!t1.bin); assert.deepEqual(Buffer.from(Addons.toBytes(t1)), bom);
  const bad = Addons.fromBytes('data.json', new Uint8Array([0xff, 0xfe, 0x00, 0x41])); assert.equal(bad.bin, true);
  assert.equal(Addons.fromBytes('x.svg', new Uint8Array(Buffer.from('<svg/>'))).bin, undefined);
  assert.equal(Addons.fromBytes('big.txt', new Uint8Array(Buffer.alloc(600000, 97))).bin, true); // نص أكبر من الحد يُحفظ ثنائياً بدل أن يُرفض
  assert.ok(Addons.dataUrl(rec).startsWith('data:image/png;base64,'));
});
await t('حزمة إضافة بملف ثنائي: تُقبل وتُرفض التالفة', () => {
  const png = Buffer.from('iVBORw0KGgo=', 'base64').toString('base64');
  const pkg = { format: 'alaisai-addon', version: 1, id: 'صور', files: [{ name: 'manifest.json', content: '{"name":"s","version":"1.0.0"}' }, { name: 'img/a.png', content: png, bin: true }] };
  const r = Addons.validatePackage(pkg); assert.equal(r.addon.files[1].bin, true);
  assert.equal(Addons.toPackage(r.addon).files[1].bin, true);
  const bad = JSON.parse(JSON.stringify(pkg)); bad.files[1].content = 'ليس base64!'; assert.throws(() => Addons.validatePackage(bad));
});
await t('التخزين يحفظ الثنائي ويُسقط التالف', async () => {
  const d = await Store.migrate({ config: {}, registry: [], explorer: { addons: [{ name: 'p', files: [{ name: 'manifest.json', content: '{}' }, { name: 'a.png', content: 'iVBORw0KGgo=', bin: true }, { name: 'b.png', content: 'bad!!', bin: true }] }] } });
  assert.deepEqual(d.explorer.addons[0].files.map((f) => f.name), ['manifest.json', 'a.png']); assert.equal(d.explorer.addons[0].files[1].bin, true);
});
await t('الشجرة الهرمية: تنظيف حتى 5 مستويات وتسمية المسار', () => {
  const deep = (k) => (k ? [{ id: 'n' + k, name: 'م' + k, c: deep(k - 1) }] : []);
  const tr = Tree.clean(deep(7));
  assert.equal(Tree.flat(tr).length, 5); assert.equal(Tree.label(tr, 'n3'), 'م7 › م6 › م5 › م4 › م3');
});
await t('مولّد QR: أبعاد صحيحة ونمط الزوايا لكل إصدار', () => {
  const c2 = { window: {}, TextEncoder }; vm.createContext(c2); vm.runInContext(fs.readFileSync('src/qr.js', 'utf8'), c2); const QR = c2.window.QR; // NOSONAR اختبار: ملف qr.js من المشروع
  for (const [txt, ver] of [['a', 1], ['x'.repeat(30), 3], ['x'.repeat(60), 4], ['x'.repeat(120), 7], ['x'.repeat(200), 10]]) {
    const m = QR.matrix(txt); assert.equal(m.length, 17 + 4 * ver, txt.length + ''); assert.ok(m[0][0] && m[0][6] && m[6][0] && m[6][6] && !m[1][1] && m[2][2] && m[m.length - 1][0] && !m[m.length - 8][0], 'finder');
  }
  assert.throws(() => QR.matrix('x'.repeat(300)));
});
await t('التراجع الآمن: علم الإقلاع المتبقّي يحذف كاش OTA ويعيد التحميل، وغيابه لا يمسّ شيئاً', async () => {
  const run = async (store) => {
    const deleted = []; let reloads = 0, timers = [];
    const c = { console, setTimeout: (f, ms) => { timers.push(ms); return 0; }, Promise, Date, String, Request, Response, URL,
      navigator: { onLine: false }, window: { NATIVE_FORCE: true, addEventListener() {} }, document: { addEventListener() {}, readyState: 'loading', visibilityState: 'visible' },
      location: { hostname: 'localhost', protocol: 'https:', origin: 'https://localhost', reload: () => { reloads++; } },
      localStorage: { getItem: (k) => (k in store ? store[k] : null), setItem: (k, v) => { store[k] = String(v); }, removeItem: (k) => { delete store[k]; } },
      caches: { delete: async (n) => { deleted.push(n); return true; }, open: async () => ({ match: async () => null, put: async () => {} }) } };
    vm.createContext(c); vm.runInContext(fs.readFileSync('src/native-update.js', 'utf8'), c, { filename: 'src/native-update.js' }); // NOSONAR اختبار: ملف المشروع نفسه
    await new Promise((r) => setImmediate(r)); return { deleted, reloads, timers };
  };
  // بعد تحديث: ota_ver موجود والعلم غير مرفوع → يُرفع العلم ويُسقَط بعد 10 ثوانٍ
  let st = { ota_ver: '9.9.9' }, r = await run(st);
  assert.equal(st.ota_boot, '1'); assert.deepEqual(r.timers.filter((m) => m === 10000), [10000]); assert.equal(r.reloads, 0); assert.equal(r.deleted.length, 0);
  // أُغلق التطبيق قبل مرور 10 ثوانٍ: العلم باقٍ → حذف الكاش وتصفير الحالة وإعادة التحميل
  st = { ota_ver: '9.9.9', ota_boot: '1' }; r = await run(st);
  assert.deepEqual(r.deleted, ['alaisai-ota']); assert.equal(r.reloads, 1); assert.ok(!('ota_ver' in st) && !('ota_boot' in st) && st.ota_fail);
  // لا تحديث ولا علم: لا أثر
  st = {}; r = await run(st); assert.equal(r.deleted.length, 0); assert.equal(r.reloads, 0); assert.ok(!('ota_boot' in st));
});

await t('النافذة العائمة (أندرويد): أسهم متجهة للخارج حسب اتجاه الواجهة مع بقاء العقود والوظائف', () => {
  const prep = fs.readFileSync('tools/android-prepare.mjs', 'utf8');
  assert.ok(!prep.includes('ic_media_previous') && !prep.includes('ic_media_next'), 'يجب عدم استخدام أيقونات أندرويد الثابتة المتجهة للداخل');
  assert.ok(prep.includes('LAYOUT_DIRECTION_RTL') && prep.includes('pipIcon(rtl)') && prep.includes('pipIcon(!rtl)'));
  assert.ok(prep.includes('acts.add(pipAction("prev"') && prep.includes('acts.add(pipAction("next"') && prep.includes('AlaisaiPip') && prep.includes('alaisai-pip-act'));
});

await t('Store.flush يسلسل عمليات الحفظ المتزامنة دون استبدال الأحدث بالأقدم', async () => {
  const origSet = Store.set, written = [];
  let releaseFirst;
  Store.set = (k, val) => {
    if (k !== 'db') return origSet.call(Store, k, val);
    if (written.length === 0) return new Promise((res) => { releaseFirst = () => { written.push(val.config.visits); res(); }; });
    written.push(val.config.visits);
    return Promise.resolve();
  };
  try {
    Store.db = Store.defaults();
    Store.db.config.visits = 10;
    const p1 = Store.flush();
    await Promise.resolve();
    Store.db.config.visits = 25;
    const p2 = Store.flush();
    await new Promise((r) => setTimeout(r, 15));
    assert.equal(written.length, 0, 'الدفعة الثانية تنتظر اكتمال الأولى');
    releaseFirst();
    await Promise.all([p1, p2]);
    assert.deepEqual(written, [10, 25]);
  } finally {
    Store.set = origSet;
  }
});

await t('لوحة الحارس: حذف رسالة محاولة الدخول يحدث البطاقة والعداد لحظياً دون إعادة تحميل أو مسح الشاشة', async () => {
  let renderCalls = 0;
  const makeCard = (id, cat) => {
    let parent = null;
    const c = {
      dataset: { gid: String(id), gcat: cat, guid: '5' },
      isConnected: true,
      nextSibling: null,
      get parentNode() { return parent; },
      set parentNode(v) { parent = v; },
      querySelectorAll: () => [],
      remove() { if (parent) { parent.children = parent.children.filter((x) => x !== c); parent = null; } },
    };
    return c;
  };
  const gl = {
    children: [],
    isConnected: true,
    appendChild(x) { x.parentNode = this; this.children.push(x); },
    insertBefore(x, ref) { x.parentNode = this; const i = this.children.indexOf(ref); if (i >= 0) this.children.splice(i, 0, x); else this.children.push(x); },
    querySelector(s) { return s === '#guard-empty' ? this.children.find((x) => x.id === 'guard-empty') || null : s === '[data-gid]' ? this.children.find((x) => x.dataset && x.dataset.gid) || null : null; },
    querySelectorAll() { return this.children.filter((x) => x.dataset && x.dataset.gid); },
  };
  const c1 = makeCard(101, 'dev'); gl.appendChild(c1);
  const badgeDev = { dataset: { gcatCnt: 'dev' }, textContent: '1', hidden: false };
  const bodyEl = {
    isConnected: true,
    querySelector(s) { return s === '#guard-list' ? gl : null; },
    querySelectorAll(s) { return s === '[data-gcat-cnt]' ? [badgeDev] : s === '.ctl-card[data-gid]' || s === '#guard-list .ctl-card[data-gid]' ? gl.querySelectorAll() : []; },
  };
  let apiResolve;
  const cctx = {
    console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, Promise, Set, Map, URL, Blob, TextEncoder, TextDecoder,
    navigator: { onLine: true },
    document: { createElement: (tag) => { const el = { tagName: tag.toUpperCase(), id: '', className: '', textContent: '', dataset: {}, style: {}, parentNode: null, remove() { if (el.parentNode) { el.parentNode.children = el.parentNode.children.filter((x) => x !== el); el.parentNode = null; } } }; return el; }, getElementById: () => null },
    UI: { esc: (s) => String(s), toast() {}, confirm: async () => true, dialog: async () => false, loadScript: async () => {} },
    Store: { db: { registry: [] }, get: async () => null, set: async () => {} },
    Sec,
    Control: {
      api: () => 'https://api.example',
      call: () => new Promise((res) => { apiResolve = res; }),
      rxBar: () => '',
    },
  };
  cctx.window = cctx; cctx.globalThis = cctx;
  vm.createContext(cctx);
  vm.runInContext(fs.readFileSync('src/community.js', 'utf8'), cctx, { filename: 'src/community.js' });
  const Com = cctx.window.Community;
  Com.owner = 'owner-secret-key-1234';
  Com.sheet = { querySelector: (s) => (s === '#comm-body' ? bodyEl : null), querySelectorAll: () => [] };
  Com.view = 'guard'; Com.gcat = 'dev'; Com.gview = 'new';
  Com._guard = { cat: 'dev', view: 'new', counts: { dev: 1 } };
  Com.render = () => { renderCalls++; };

  const actP = Com.act('gact', { id: '101', act: 'delete' });
  await new Promise((r) => setImmediate(r));
  // التحديث اللحظي يتم قبل رد الخادم: البطاقة أُزيلت، العداد انخفض لـ 0، واللوحة لم تُمسح
  assert.equal(gl.querySelectorAll().length, 0);
  assert.equal(badgeDev.hidden, true);
  assert.equal(badgeDev.textContent, '');
  assert.ok(gl.querySelector('#guard-empty'));
  assert.equal(renderCalls, 0);

  // لو فشل الخادم يُعاد العنصر والعداد تلقائياً؛ ثم نختبر النجاح الكامل
  apiResolve({ ok: false, error: 'err' });
  await actP;
  assert.equal(gl.querySelectorAll().length, 1);
  assert.equal(badgeDev.hidden, false);
  assert.equal(badgeDev.textContent, '1');
  assert.equal(renderCalls, 0);

  const actOk = Com.act('gact', { id: '101', act: 'delete' });
  await new Promise((r) => setImmediate(r));
  apiResolve({ ok: true });
  await actOk;
  assert.equal(gl.querySelectorAll().length, 0);
  assert.equal(badgeDev.hidden, true);
  assert.equal(renderCalls, 0);
});

await t('fetchFile يوحّد الطلبات المتزامنة ويمنع تجاوز 100% أو فساد القطع', async () => {
  const chunks = [new Uint8Array([1, 2, 3, 4]), new Uint8Array([5, 6, 7, 8]), new Uint8Array([9, 10])];
  let fetches = 0;
  const ctx = {
    console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, Promise, Set, Map, URL, Blob, TextEncoder, TextDecoder,
    navigator: { onLine: true },
    document: { getElementById: () => null },
    UI: { esc: (s) => String(s), toast() {}, confirm: async () => true, dialog: async () => false, loadScript: async () => {} },
    Store: { db: { registry: [] }, get: async () => null, set: async () => {} },
    Sec,
    Control: {
      api: () => 'https://api.example',
      fetchApi: async (p) => {
        fetches++;
        const m = /\/v1\/files\/abc\/(\d+)$/.exec(p);
        if (!m) return { r: { ok: false, status: 404 } };
        const buf = chunks[+m[1]].buffer;
        await new Promise((r) => setTimeout(r, 15));
        return { r: { ok: true, arrayBuffer: async () => buf.slice(0) } };
      },
    },
  };
  ctx.window = ctx; ctx.globalThis = ctx;
  vm.createContext(ctx);
  vm.runInContext(fs.readFileSync('src/community.js', 'utf8'), ctx, { filename: 'src/community.js' });
  const Com = ctx.window.Community;
  const p1 = [], p2 = [];
  const [b1, b2] = await Promise.all([
    Com.fetchFile('abc', { mode: 'd1', chunks: 3, size: 10, type: 'video/mp4', onProgress: (a, b) => p1.push(Math.round(a * 100 / b)) }),
    Com.fetchFile('abc', { mode: 'd1', chunks: 3, size: 10, type: 'video/mp4', onProgress: (a, b) => p2.push(Math.round(a * 100 / b)) }),
  ]);
  assert.equal(fetches, 3);
  assert.equal(b1.size, 10);
  assert.equal(b2.size, 10);
  assert.deepEqual([...new Uint8Array(await b1.arrayBuffer())], [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);
  assert.ok(Math.max(...p1, ...p2) <= 100 && Math.max(...p1) === 100);
});

await t('Vid يتجاهل ويمحو الفيديو الفاسد من الكاش ويمنع حفظ استجابات غير صالحة', async () => {
  const memCache = new Map();
  const ls = {};
  const ctx = {
    console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, Promise, Set, Map, Blob,
    Response: class { constructor(b) { this.b = b; } async blob() { return this.b; } },
    caches: {
      open: async () => ({
        match: async (k) => memCache.get(k) || null,
        put: async (k, r) => memCache.set(k, r),
        delete: async (k) => memCache.delete(k),
      }),
      delete: async () => { memCache.clear(); },
    },
    localStorage: {
      getItem: (k) => (k in ls ? ls[k] : null),
      setItem: (k, v) => { ls[k] = String(v); },
    },
    navigator: { onLine: true },
    addEventListener: () => {},
    document: { getElementById: () => null, addEventListener: () => {}, querySelectorAll: () => [] },
    UI: { esc: (s) => String(s), toast() {} },
    URL: { createObjectURL: () => 'blob:x', revokeObjectURL() {} },
  };
  ctx.window = ctx; ctx.globalThis = ctx;
  vm.createContext(ctx);
  vm.runInContext(fs.readFileSync('src/vplayer.js', 'utf8'), ctx, { filename: 'src/vplayer.js' });
  const Vid = ctx.window.Vid;

  // لا يحفظ ملفاً حجمه لا يطابق الحجم المتوقع أو نوعه HTML
  assert.equal(await Vid.put('v1', new Blob(['bad'], { type: 'text/html' }), { size: 3, type: 'video/mp4' }), false);
  assert.equal(await Vid.put('v1', new Blob([new Uint8Array(5)], { type: 'video/mp4' }), { size: 10, type: 'video/mp4' }), false);
  assert.equal(Vid.has('v1'), false);

  // إن وُجد ملف تالف مسبقاً في الكاش يُمسح تلقائياً عند القراءة بالحجم المتوقع
  memCache.set('vid/v2', new ctx.Response(new Blob([new Uint8Array(14)], { type: 'video/mp4' })));
  Vid.setIdx({ v2: { t: Date.now(), s: 14, pin: 0, n: 'v.mp4' } });
  const res = await Vid.get('v2', 10);
  assert.equal(res, null);
  assert.equal(memCache.has('vid/v2'), false);
  assert.equal(Vid.has('v2'), false);
});

await t('مساحات التخزين تُبقي خيار Documents/AlaisaiPro حاضراً دائماً مع تعامل سليم في الويب والغلاف الأصلي', async () => {
  const dialogs = [];
  const added = [];
  const mkCtx = (nativeFs) => {
    const c = {
      console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, Promise, Set, Map, Blob, TextEncoder, TextDecoder, URL,
      UI: {
        esc: (s) => String(s),
        toast() {},
        confirm: async () => false,
        dialog: async (cfg) => { dialogs.push(cfg); if (dialogs.length === 1) return { t: 'capfs' }; return null; },
      },
      Store: { get: async () => null, set: async (k, v) => { if (k === 'cloud') added.push(v); } },
      Sync: { deviceKey: async () => null },
      Sec,
    };
    if (nativeFs) {
      c.Capacitor = {
        isNativePlatform: () => true,
        Plugins: { Filesystem: { checkPermissions: async () => ({ publicStorage: 'granted' }), writeFile: async () => {}, deleteFile: async () => {} } },
      };
    }
    c.window = c; c.globalThis = c;
    vm.createContext(c);
    vm.runInContext(fs.readFileSync('src/cloud.js', 'utf8'), c, { filename: 'src/cloud.js' });
    return c;
  };

  // في بيئة المتصفح/المعاينة: الخيار موجود في القائمة ولا يختفي
  const cWeb = mkCtx(false);
  await cWeb.window.Cloud.addDialog({ querySelector: () => null });
  const optWeb = dialogs[0].fields[0].options.map((x) => x[0]);
  assert.ok(optWeb.includes('capfs'));
  assert.equal(dialogs.length, 2); // نافذة توضيح واضحة في الويب

  // في غلاف أندرويد (Capacitor): يظهر ويربط فعلاً
  dialogs.length = 0; added.length = 0;
  const cNat = mkCtx(true);
  await cNat.window.Cloud.addDialog({ querySelector: () => null });
  assert.ok(dialogs[0].fields[0].options.map((x) => x[0]).includes('capfs'));
  assert.equal(cNat.window.Cloud.sources.length, 1);
  assert.equal(cNat.window.Cloud.sources[0].type, 'capfs');
  assert.equal(cNat.window.Cloud.sources[0].dir, 'DOCUMENTS');
});

await t('NativeUpdate يحترم وسم alaisai-native-remote ويعزل تحديثات OTA للمستودع الجديد', async () => {
  const mk = (metaContent) => {
    const c = { console, setTimeout: () => 0, Promise, Date, String, Request, Response, URL,
      navigator: { onLine: false },
      window: { NATIVE_FORCE: true, addEventListener() {} },
      document: { addEventListener() {}, readyState: 'loading', visibilityState: 'visible', querySelector: (s) => (s === 'meta[name="alaisai-native-remote"]' && metaContent ? { content: metaContent } : null) },
      location: { hostname: 'localhost', protocol: 'https:', origin: 'https://localhost', reload() {} },
      localStorage: { getItem: () => null, setItem() {}, removeItem() {} },
      caches: { delete: async () => true, open: async () => ({ match: async () => null, put: async () => {} }) } };
    vm.createContext(c);
    vm.runInContext(fs.readFileSync('src/native-update.js', 'utf8'), c, { filename: 'src/native-update.js' });
    return c.window.NativeUpdate.remote;
  };
  assert.equal(mk(null), 'https://bakil309275-cell.github.io/Alaisai_OS_Pro_Al-studio/');
  assert.equal(mk('https://bakil309275-cell.github.io/Custom_Fork'), 'https://bakil309275-cell.github.io/Custom_Fork/');
});

await t('NativeUpdate يتحقق من بصمة SHA-1 لكل ملف OTA ويرفض الملفات التالفة أو الخبيثة ذرياً', async () => {
  const gitSha = (txt) => {
    const b = Buffer.from(txt, 'utf8');
    return nodeCrypto.createHash('sha1').update('blob ' + b.length + '\0').update(b).digest('hex');
  };
  const validJs = "window.APP_VERSION='9.9.9';";
  const goodSha = gitSha(validJs);
  let remoteManifest = { version: '9.9.9', files: { 'src/version.js': goodSha, 'src/../evil.js': goodSha } };
  let servePayload = validJs;
  const otaCache = new Map();
  const c = {
    console, setTimeout: () => 0, Promise, Date, String, Array, Number, Object, Uint8Array, TextEncoder, Blob, Request, Response, URL,
    crypto: globalThis.crypto,
    navigator: { onLine: true },
    APP_VERSION: '2.21.9',
    window: { NATIVE_FORCE: true, APP_VERSION: '2.21.9', addEventListener() {} },
    document: { addEventListener() {}, readyState: 'loading', visibilityState: 'visible', querySelector: () => null },
    location: { hostname: 'localhost', protocol: 'https:', origin: 'https://localhost', reload() {} },
    localStorage: { _m: new Map(), getItem(k) { return this._m.get(k) ?? null; }, setItem(k, v) { this._m.set(k, String(v)); }, removeItem(k) { this._m.delete(k); } },
    caches: {
      delete: async () => true,
      open: async () => ({
        match: async (k) => {
          const hit = otaCache.get(typeof k === 'string' ? k : k.url);
          return hit ? { json: async () => JSON.parse(hit) } : null;
        },
        put: async (k, res) => {
          const key = typeof k === 'string' ? k : k.url;
          otaCache.set(key, await res.text());
        },
      }),
    },
    fetch: async (u) => {
      const s = String(u);
      if (s.includes('release-manifest.json?t=')) return { ok: true, json: async () => remoteManifest };
      if (s === 'release-manifest.json') return { ok: true, json: async () => ({ version: '2.21.9', files: {} }) };
      if (s.endsWith('/src/version.js')) {
        const b = Buffer.from(servePayload, 'utf8');
        return { ok: true, headers: { get: () => 'application/javascript' }, arrayBuffer: async () => b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength) };
      }
      return { ok: false };
    },
  };
  c.window.crypto = globalThis.crypto;
  vm.createContext(c);
  vm.runInContext(fs.readFileSync('src/native-update.js', 'utf8'), c, { filename: 'src/native-update.js' });

  // 1) حمولة معدّلة لا تطابق SHA-1 تُرفض دون تلويث الكاش
  servePayload = "alert('tampered');";
  const rTamper = await c.window.NativeUpdate.check();
  assert.equal(rTamper.state, 'error');
  assert.equal(otaCache.size, 0);

  // 2) بصمة غير صالحة في manifest تُرفض فوراً
  remoteManifest = { version: '9.9.9', files: { 'src/version.js': 'not-a-sha1' } };
  const rBadHex = await c.window.NativeUpdate.check();
  assert.equal(rBadHex.state, 'error');
  assert.equal(otaCache.size, 0);

  // 3) إصدار أقدم من الحزمة المضمّنة لا يُنزّل (منع التراجع)
  remoteManifest = { version: '2.20.0', files: { 'src/version.js': goodSha } };
  const rDown = await c.window.NativeUpdate.check();
  assert.equal(rDown.state, 'current');
  assert.equal(otaCache.size, 0);

  // 4) بصمة SHA-1 مطابقة تمرّ وتتجاهل المسار المتجاوز (..)
  servePayload = validJs;
  remoteManifest = { version: '9.9.9', files: { 'src/version.js': goodSha, 'src/../evil.js': goodSha } };
  const rOk = await c.window.NativeUpdate.check();
  assert.equal(rOk.state, 'updated');
  assert.equal(rOk.n, 1);
  assert.equal(otaCache.has('https://localhost/src/version.js'), true);
  assert.equal(otaCache.has('release-manifest.json'), true);
});

await t('android-prepare يعزل OTA ومعرّف التثبيت الجانبي تلقائياً لأي مستودع جديد دون المساس بالأصلي', () => {
  const mkRoot = () => {
    const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'alaisai-prep-'));
    fs.mkdirSync(path.join(tmp, 'src'), { recursive: true });
    fs.mkdirSync(path.join(tmp, 'native'), { recursive: true });
    fs.copyFileSync('src/version.js', path.join(tmp, 'src/version.js'));
    fs.copyFileSync('index.html', path.join(tmp, 'index.html'));
    fs.copyFileSync('sw.js', path.join(tmp, 'sw.js'));
    fs.copyFileSync('native/capacitor.config.json', path.join(tmp, 'native/capacitor.config.json'));
    return tmp;
  };
  const rNew = mkRoot();
  try {
    execFileSync(process.execPath, ['tools/android-prepare.mjs', 'www'], {
      env: { ...process.env, ALAISAI_PREPARE_ROOT: rNew, GITHUB_REPOSITORY: 'bakil309275-cell/Alaisai_OS_Pro_Al-studio', SIDE_BY_SIDE: 'auto' },
    });
    const html = fs.readFileSync(path.join(rNew, 'native/www/index.html'), 'utf8');
    const swTxt = fs.readFileSync(path.join(rNew, 'native/www/sw.js'), 'utf8');
    const cfg = JSON.parse(fs.readFileSync(path.join(rNew, 'native/capacitor.config.json'), 'utf8'));
    assert.ok(html.includes('<meta name="alaisai-native-remote" content="https://bakil309275-cell.github.io/Alaisai_OS_Pro_Al-studio/">'));
    assert.ok(swTxt.includes("const REMOTE = 'https://bakil309275-cell.github.io/Alaisai_OS_Pro_Al-studio/';"));
    assert.equal(cfg.appId, 'io.github.bakil309275.alaisai.studio');
    assert.equal(cfg.appName, 'العيسائي برو (AI Studio)');
  } finally {
    fs.rmSync(rNew, { recursive: true, force: true });
  }

  const rOrig = mkRoot();
  try {
    execFileSync(process.execPath, ['tools/android-prepare.mjs', 'www'], {
      env: { ...process.env, ALAISAI_PREPARE_ROOT: rOrig, GITHUB_REPOSITORY: 'bakil309275-cell/Alaisai_OS_Pro', SIDE_BY_SIDE: 'auto' },
    });
    const html = fs.readFileSync(path.join(rOrig, 'native/www/index.html'), 'utf8');
    const swTxt = fs.readFileSync(path.join(rOrig, 'native/www/sw.js'), 'utf8');
    const cfg = JSON.parse(fs.readFileSync(path.join(rOrig, 'native/capacitor.config.json'), 'utf8'));
    assert.ok(html.includes('<meta name="alaisai-native-remote" content="https://bakil309275-cell.github.io/Alaisai_OS_Pro/">'));
    assert.ok(swTxt.includes("const REMOTE = 'https://bakil309275-cell.github.io/Alaisai_OS_Pro/';"));
    assert.equal(cfg.appId, 'io.github.bakil309275.alaisai');
    assert.equal(cfg.appName, 'العيسائي برو');
  } finally {
    fs.rmSync(rOrig, { recursive: true, force: true });
  }
});

await t('حزمة المشروع في الخادم تُولَّد كاملة بصيغة ZIP وتُفك عبر Unzip.read دون فقدان أو تضمين node_modules', async () => {
  const { collectFiles, buildZip } = await import('../tools/project-zip.mjs');
  const files = collectFiles(process.cwd());
  const rels = new Set(files.map((f) => f.rel));
  assert.ok(rels.has('index.html') && rels.has('src/native-update.js') && rels.has('.nojekyll'));
  assert.ok(rels.has('.github/workflows/android-apk.yml') && rels.has('.github/workflows/pages.yml'));
  assert.ok(!files.some((f) => f.rel.startsWith('node_modules/') || f.rel.startsWith('.git/') || f.rel.startsWith('_site/')));
  const zipBuf = buildZip(files);
  const c2 = { console, DataView, Uint8Array, ArrayBuffer, TextDecoder, Response, DecompressionStream, Blob, File: class { constructor(parts, name) { this.parts = parts; this.name = name; this.size = parts.reduce((a, b) => a + (b.size ?? b.byteLength ?? 0), 0); } }, window: {} };
  c2.window = c2; c2.globalThis = c2;
  vm.createContext(c2);
  vm.runInContext(fs.readFileSync('src/unzip.js', 'utf8'), c2, { filename: 'src/unzip.js' });
  const unpacked = await c2.window.Unzip.read(new Blob([zipBuf]));
  assert.equal(unpacked.length, files.length);
  assert.ok(unpacked.some((u) => u.path === '.github/workflows/android-apk.yml'));

  const ghFiles = collectFiles(path.join(process.cwd(), '.github'), '.github');
  assert.deepEqual(ghFiles.map((f) => f.rel).sort(), [
    '.github/workflows/android-apk.yml',
    '.github/workflows/channel-prune.yml',
    '.github/workflows/ci.yml',
    '.github/workflows/pages.yml',
  ]);
  const ghUnpacked = await c2.window.Unzip.read(new Blob([buildZip(ghFiles)]));
  assert.equal(ghUnpacked.length, 4);
});

await t('GitFlash.commit يهيّئ المستودع الفارغ تلقائياً قبل رفع الـ blobs وإنشاء الـ commit', async () => {
  const calls = [];
  let seeded = false;
  const gctx = {
    console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, Promise, Set, Map, Blob, TextEncoder, TextDecoder, URL,
    navigator: { onLine: true },
    document: { getElementById: () => null },
    UI: { esc: (s) => String(s), toast() {}, confirm: async () => true, dialog: async () => false, prompt: async () => null, loadScript: async () => {} },
    Store: { get: async () => null, set: async () => {} },
    Sync: { deviceKey: async () => null },
    Sec,
    fetch: async (url, opt = {}) => {
      const p = String(url).replace('https://api.github.com', '');
      calls.push((opt.method || 'GET') + ' ' + p);
      if (p.endsWith('/git/ref/heads/main') && (!opt.method || opt.method === 'GET')) {
        if (!seeded) return { ok: false, status: 404, text: async () => 'Not Found' };
        return { ok: true, status: 200, json: async () => ({ object: { sha: 'commit0' } }) };
      }
      if (p.endsWith('/git/commits/commit0')) return { ok: true, status: 200, json: async () => ({ tree: { sha: 'tree0' } }) };
      if (p.includes('/contents/') && opt.method === 'PUT') { seeded = true; return { ok: true, status: 201, json: async () => ({ commit: { sha: 'commit0' } }) }; }
      if (!seeded && p.endsWith('/git/blobs')) return { ok: false, status: 409, text: async () => 'Git Repository is empty.' };
      if (p.endsWith('/git/blobs')) return { ok: true, status: 201, json: async () => ({ sha: 'blob1' }) };
      if (p.endsWith('/git/trees')) return { ok: true, status: 201, json: async () => ({ sha: 'tree1' }) };
      if (p.endsWith('/git/commits')) return { ok: true, status: 201, json: async () => ({ sha: 'commit1' }) };
      if (p.endsWith('/git/refs/heads/main') && opt.method === 'PATCH') return { ok: true, status: 200, json: async () => ({}) };
      return { ok: false, status: 404, text: async () => 'unexpected ' + p };
    },
  };
  gctx.window = gctx; gctx.globalThis = gctx;
  vm.createContext(gctx);
  vm.runInContext(fs.readFileSync('src/gitflash.js', 'utf8'), gctx, { filename: 'src/gitflash.js' });
  const GF = gctx.window.GitFlash;
  GF.st.cfg = { owner: 'bakil309275-cell', repo: 'Alaisai_OS_Pro_Al-studio', branch: 'main', token: 'tok_12345678901234567890' };
  GF.el = { querySelector: (s) => (s === '[name=conc]' ? { value: '4' } : null) };
  const ok = await GF.commit([{ path: '.nojekyll', content: '' }, { path: 'index.html', content: 'aGVsbG8=' }], 'initial push');
  assert.equal(ok, true);
  assert.ok(calls.some((c) => c === 'PUT /repos/bakil309275-cell/Alaisai_OS_Pro_Al-studio/contents/.nojekyll'));
  assert.ok(calls.some((c) => c === 'PATCH /repos/bakil309275-cell/Alaisai_OS_Pro_Al-studio/git/refs/heads/main'));
});

await t('GitFlash.pushProject يجلب الحزمة مجزّأة (Range) ويعيد المحاولة تلقائياً عند Failed to fetch', async () => {
  const { buildZip } = await import('../tools/project-zip.mjs');
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gfzip-'));
  try {
    const f1 = path.join(tmpDir, 'index.html');
    fs.writeFileSync(f1, '<h1>ok</h1>');
    const zipBuf = buildZip([{ rel: 'index.html', full: f1 }]);
    let failsLeft = 1, chunkCalls = 0, uploaded = null;
    const gctx = {
      console, setTimeout, clearTimeout, Date, Math, Object, Array, String, Number, Boolean, RegExp, Error, TypeError, Promise, Set, Map, Blob, Uint8Array, ArrayBuffer, DataView, TextEncoder, TextDecoder, URL, AbortController, Response, DecompressionStream,
      File: class { constructor(parts, name) { this.parts = parts; this.name = name; this.size = parts.reduce((a, b) => a + (b.size ?? b.byteLength ?? 0), 0); } },
      navigator: { onLine: true },
      document: { getElementById: () => null, createElement: () => ({ className: '', textContent: '', style: {} }) },
      UI: { esc: (s) => String(s), toast() {}, confirm: async () => true, dialog: async () => false, prompt: async () => null, loadScript: async () => {} },
      Store: { get: async () => null, set: async () => {} },
      Sync: { deviceKey: async () => null },
      Sec,
      fetch: async (url, opt = {}) => {
        const rg = opt.headers && (opt.headers.Range || opt.headers.range);
        if (failsLeft > 0) { failsLeft--; throw new TypeError('Failed to fetch'); }
        chunkCalls++;
        const m = /^bytes=(\d+)-(\d+)$/.exec(String(rg || ''));
        if (!m) return { ok: true, status: 200, headers: { get: () => null }, arrayBuffer: async () => zipBuf.buffer.slice(zipBuf.byteOffset, zipBuf.byteOffset + zipBuf.byteLength) };
        const start = Number(m[1]), end = Math.min(zipBuf.length - 1, start + 31, Number(m[2]));
        const slice = zipBuf.subarray(start, end + 1);
        return {
          ok: true, status: 206,
          headers: { get: (k) => (String(k).toLowerCase() === 'content-range' ? `bytes ${start}-${end}/${zipBuf.length}` : null) },
          arrayBuffer: async () => slice.buffer.slice(slice.byteOffset, slice.byteOffset + slice.byteLength),
        };
      },
    };
    gctx.window = gctx; gctx.globalThis = gctx;
    vm.createContext(gctx);
    vm.runInContext(fs.readFileSync('src/unzip.js', 'utf8'), gctx, { filename: 'src/unzip.js' });
    vm.runInContext(fs.readFileSync('src/gitflash.js', 'utf8'), gctx, { filename: 'src/gitflash.js' });
    const GF = gctx.window.GitFlash;
    const noop = { textContent: '', className: '', style: {}, appendChild() {}, querySelector() { return noop; } };
    GF.el = { classList: { add() {}, remove() {} }, querySelector: () => noop };
    GF.upload = async (files) => { uploaded = files; };
    await GF.pushProject('/__alaisai_project.zip?v=1');
    assert.equal(failsLeft, 0);
    assert.ok(chunkCalls >= 2);
    assert.equal(uploaded.length, 1);
    assert.equal(uploaded[0].path, 'index.html');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

console.log(`\n${n} اختبار ناجح`);



