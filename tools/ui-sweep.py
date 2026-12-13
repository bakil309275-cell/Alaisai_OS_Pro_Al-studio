# جولة أخطاء الواجهة بحجم الهاتف: تفتح كل شاشة رئيسية وتجمع أخطاء console وpageerror والطلبات الفاشلة والفيض الأفقي وأزرار بلا اسم.
# python3 tools/ui-sweep.py [--shots dir]   (خادم الموقع على 8765؛ يشغّل Worker محلياً 8788 ويملؤه)
import sys, os, json, subprocess, time, re, urllib.request
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'tests'))
from playwright.sync_api import sync_playwright
from seed import seeded
SH = sys.argv[sys.argv.index('--shots') + 1] if '--shots' in sys.argv else ''
API = 'http://localhost:8788'; BASE = 'http://localhost:8765/index.html'
srv = subprocess.Popen(['node', '--no-warnings', 'tools/worker/serve.mjs', '8788'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1.5)
def call(path, body=None, tok=None):
    h = {'content-type': 'application/json'}; tok and h.update(authorization='Bearer ' + tok)
    rq = urllib.request.Request(API + path, data=json.dumps(body).encode() if body is not None else None, headers=h, method='POST' if body is not None else 'GET')
    return json.loads(urllib.request.urlopen(rq).read())
chan = json.dumps({'format': 'alaisai-channel', 'version': 1, 'seq': 5, 'updated': 1, 'contact': {}, 'pub': None, 'revoked': [], 'retain': {'archiveDays': 60, 'deleteDays': 240}, 'addons': {}, 'items': [], 'api': API})
OVER = """() => { const W = document.documentElement.clientWidth, bad = []; document.querySelectorAll('body *').forEach((e) => { const r = e.getBoundingClientRect(); if (r.width && (r.right > W + 1 || r.left < -1) && getComputedStyle(e).position !== 'fixed' && !e.closest('[hidden],.sr-only,pre,code,table,.tbl,[data-scroll],.cm-scroller') && !(e.parentElement && /auto|scroll/.test(getComputedStyle(e.parentElement).overflowX))) bad.push(e.tagName.toLowerCase() + '.' + String(e.className).split(' ')[0] + ' ' + Math.round(r.left) + '..' + Math.round(r.right)); }); return { docW: document.documentElement.scrollWidth, W, bad: bad.slice(0, 5) }; }"""
NONAME = """() => [...document.querySelectorAll('button,a[href],[role=button],input:not([type=hidden]),select,textarea')].filter((e) => { const r = e.getBoundingClientRect(); if (!r.width || e.closest('[hidden]')) return false; return !(e.getAttribute('aria-label') || e.getAttribute('aria-labelledby') || e.title || (e.textContent || '').trim() || (e.id && document.querySelector('label[for="' + e.id + '"]')) || e.closest('label') || e.placeholder); }).slice(0, 5).map((e) => e.outerHTML.slice(0, 90))"""
issues = []
try:
    tok = call('/v1/auth/register', {'ident': 'sweep@x.com', 'name': 'جولة', 'password': 'secret-pass-1', 'did': 'sweepdevice000001'})['token']
    for i in range(6): call('/v1/posts', {'text': 'منشور %d' % i, 'scopes': ['platform']}, tok)
    with sync_playwright() as p:
        br = seeded(p.chromium.launch(args=['--no-sandbox']))
        for vw in (320, 390):
            ctx = br.new_context(viewport={'width': vw, 'height': 780}, is_mobile=True, has_touch=True, service_workers='block'); page = ctx.new_page(); cur = ['home']
            ctx.route(re.compile(r'^https?://(?!localhost|127\.0\.0\.1)'), lambda r: r.abort())
            ctx.route('**/control/channel.json*', lambda r: r.fulfill(status=200, content_type='application/json', body=chan))
            page.on('console', lambda m: issues.append((vw, cur[0], 'console.' + m.type, m.text[:140] + ' @' + str((m.location or {}).get('url', ''))[-50:])) if m.type == 'error' and 'Failed to load resource' not in m.text else None)
            page.on('pageerror', lambda e: issues.append((vw, cur[0], 'pageerror', str(e)[:160])) if 'Service worker is disabled because the context is sandboxed' not in str(e) else None)  # أثر حقن Playwright عند service_workers=block داخل iframe معزول، لا عيب في التطبيق
            page.on('response', lambda r: issues.append((vw, cur[0], 'HTTP %d' % r.status, r.url[-70:])) if r.status >= 400 and r.url.startswith('http://localhost') else None)
            page.goto(BASE); page.wait_for_selector('#comm-btn'); page.wait_for_timeout(1200)
            def check(name):
                cur[0] = name; page.wait_for_timeout(900)
                o = page.evaluate(OVER)
                if o['docW'] > o['W'] + 1 or o['bad']: issues.append((vw, name, 'overflow', json.dumps(o, ensure_ascii=False)))
                nn = page.evaluate(NONAME)
                if nn: issues.append((vw, name, 'بلا اسم', ' | '.join(nn)))
                if SH: os.makedirs(SH, exist_ok=True); page.screenshot(path='%s/%d-%s.png' % (SH, vw, name))
            def close():  # صفحة جديدة لكل شاشة: نظيفة من بقايا النوافذ السابقة
                page.goto(BASE); page.wait_for_selector('#comm-btn'); page.wait_for_timeout(1800)
            check('home')
            for bid, name in [('store-btn', 'store'), ('hub-btn', 'hub'), ('news-btn', 'news'), ('comm-btn', 'community'), ('share-btn', 'share'), ('claude-btn', 'claude'), ('admin-gate', 'admin-gate'), ('theme-toggle', 'theme')]:
                try:
                    cur[0] = name
                    if page.locator('#' + bid).evaluate('e => e.hidden'): continue  # زر مخفي بطبيعته (لا أخبار حالياً)
                    page.click('#' + bid, timeout=3000); check(name)
                    if bid == 'comm-btn':
                        for tab in ['feed', 'channel', 'me', 'sub']:
                            t = page.locator('.comm-tab[data-v=%s]' % tab)
                            if t.count(): t.first.click(); check('community-' + tab)
                except Exception as e:
                    issues.append((vw, name, 'تعذّر الفتح', str(e)[:100].replace('\n', ' ')))
                close()
            if vw == 390 and '--apps' in sys.argv:  # تثبيت كل إضافات المتجر ثم فتح كل تطبيق وجمع الأخطاء
                cur[0] = 'store-install'; page.click('#store-btn'); page.wait_for_timeout(1500); n = 0
                while n < 120 and page.locator('button:has-text("تثبيت")').count():
                    page.locator('button:has-text("تثبيت")').first.click(); page.wait_for_timeout(350); n += 1
                print('أُثبتت %d إضافة' % n); close(); cards = page.locator('.app-card').count(); print('تطبيقات على الشاشة: %d' % cards)
                for i in range(cards):
                    try:
                        page.goto(BASE); page.wait_for_selector('.app-card'); page.wait_for_timeout(700)
                        nm = (page.locator('.app-card').nth(i).inner_text() or '').strip().replace('\n', ' ')[:24]; cur[0] = 'app:' + nm
                        page.locator('.app-card').nth(i).click(); check('app-%d' % i)
                    except Exception as e:
                        issues.append((vw, 'app-%d' % i, 'تعذّر الفتح', str(e)[:100].replace('\n', ' ')))
            ctx.close()
        br.close()
finally:
    srv.terminate()
seen = set()
for vw, scr, kind, msg in issues:
    k = (kind, scr, msg[:60])
    if k in seen: continue
    seen.add(k); print('[%d] %-16s %-14s %s' % (vw, scr, kind, msg))
print('\nمشكلات: %d' % len(seen))
