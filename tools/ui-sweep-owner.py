# جولة شاشات المالك بحجم الهاتف على Worker محلي بمفتاح تجريبي (لا أسرار حقيقية): لوحة الإدارة بكل تبويباتها + شاشات المالك في المنصة.
# python3 tools/ui-sweep-owner.py [--shots dir]   (خادم الموقع على 8765)
import sys, os, json, subprocess, time, re, urllib.request
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'tests'))
from playwright.sync_api import sync_playwright
from seed import seeded
SH = sys.argv[sys.argv.index('--shots') + 1] if '--shots' in sys.argv else ''
OWN = 'dev-owner-key-0123456789'; PW = 'Sweep-pass-2026'; API = 'http://localhost:8788'; BASE = 'http://localhost:8765/index.html'
srv = subprocess.Popen(['node', '--no-warnings', 'tools/worker/serve.mjs', '8788'], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); time.sleep(1.5)
def call(path, body=None, tok=None):
    h = {'content-type': 'application/json'}; tok and h.update(authorization='Bearer ' + tok)
    rq = urllib.request.Request(API + path, data=json.dumps(body).encode() if body is not None else None, headers=h, method='POST' if body is not None else 'GET')
    return json.loads(urllib.request.urlopen(rq).read())
chan = json.dumps({'format': 'alaisai-channel', 'version': 1, 'seq': 5, 'updated': 1, 'contact': {}, 'pub': None, 'revoked': [], 'retain': {'archiveDays': 60, 'deleteDays': 240}, 'addons': {}, 'items': [], 'api': API})
OVER = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'ui-sweep.py'), encoding='utf-8').read().split('OVER = """')[1].split('"""')[0]
NONAME = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'ui-sweep.py'), encoding='utf-8').read().split('NONAME = """')[1].split('"""')[0]
issues = []
try:
    tok = call('/v1/auth/register', {'ident': 'own-sweep@x.com', 'name': 'عضو', 'password': 'secret-pass-1', 'did': 'ownsweepdevice001'})['token']
    for i in range(3): call('/v1/posts', {'text': 'منشور %d' % i, 'scopes': ['platform']}, tok)
    call('/v1/inbox', {'did': 'ownsweepdevice001', 'text': 'رسالة تجريبية للصندوق', 'kind': 'contact', 'name': 'زائر'})
    with sync_playwright() as p:
        br = seeded(p.chromium.launch(args=['--no-sandbox']))
        for vw in (320, 390):
            ctx = br.new_context(viewport={'width': vw, 'height': 780}, is_mobile=True, has_touch=True, service_workers='block'); page = ctx.new_page(); cur = ['start']
            ctx.route(re.compile(r'^https?://(?!localhost|127\.0\.0\.1)'), lambda r: r.abort())
            ctx.route('**/control/channel.json*', lambda r: r.fulfill(status=200, content_type='application/json', body=chan))
            page.on('console', lambda m: issues.append((vw, cur[0], 'console.' + m.type, m.text[:140] + ' @' + str((m.location or {}).get('url', ''))[-50:])) if m.type == 'error' and 'Failed to load resource' not in m.text else None)
            page.on('pageerror', lambda e: issues.append((vw, cur[0], 'pageerror', str(e)[:160])) if 'Service worker is disabled because the context is sandboxed' not in str(e) else None)
            page.on('response', lambda r: issues.append((vw, cur[0], 'HTTP %d' % r.status, r.url[-70:])) if r.status >= 500 and r.url.startswith('http://localhost') else None)
            def check(name):
                cur[0] = name; page.wait_for_timeout(700)
                o = page.evaluate(OVER)
                if o['docW'] > o['W'] + 1 or o['bad']: issues.append((vw, name, 'overflow', json.dumps(o, ensure_ascii=False)))
                nn = page.evaluate(NONAME)
                if nn: issues.append((vw, name, 'بلا اسم', ' | '.join(nn)))
                if SH: os.makedirs(SH, exist_ok=True); page.screenshot(path='%s/own-%d-%s.png' % (SH, vw, name))
            page.goto(BASE); page.wait_for_selector('#comm-btn'); page.wait_for_timeout(1500)
            # لوحة الإدارة: تعيين كلمة مرور محلية ثم كل التبويبات
            cur[0] = 'admin'; page.click('#admin-gate'); page.wait_for_timeout(500)
            if page.locator('input[name=p1]').count(): page.fill('input[name=p1]', PW); page.fill('input[name=p2]', PW); page.keyboard.press('Enter')
            page.wait_for_selector('.tabs', timeout=8000)
            page.evaluate("(k) => { Control.ownerKeyApi = async () => k; Control.ownerKey = async () => k; Control.isOwner = async () => true; Admin.owner = true; Admin.drawTabs(); }", OWN); page.wait_for_timeout(500)
            keys = page.evaluate("() => [...document.querySelectorAll('.tabs [data-act=tab]')].map((b) => b.dataset.tab)")
            print('[%d] تبويبات الإدارة: %s' % (vw, ' '.join(keys)))
            for k in keys:
                try:
                    page.locator('.tabs [data-tab=%s]' % k).click(timeout=3000); check('admin-' + k)
                except Exception as e:
                    issues.append((vw, 'admin-' + k, 'تعذّر الفتح', str(e)[:100].replace('\n', ' ')))
            # تبويبات «المنصة» الفرعية (إعلانات، إضافات، اشتراكات، تواصل، رسائل، أجهزة، نشر)
            page.locator('.tabs [data-tab=control]').click(); page.wait_for_timeout(800)
            for k in ['items', 'addons', 'subs', 'contact', 'inbox', 'dev', 'pub']:
                try:
                    page.locator('[data-c=sub][data-k=%s]' % k).click(timeout=3000); check('control-' + k)
                except Exception as e:
                    issues.append((vw, 'control-' + k, 'تعذّر الفتح', str(e)[:100].replace('\n', ' ')))
            # المنصة بوضع المالك
            page.goto(BASE); page.wait_for_selector('#comm-btn'); page.wait_for_timeout(1500); cur[0] = 'community-owner'
            page.click('#comm-btn'); page.wait_for_selector('.comm-sheet'); page.wait_for_timeout(1000)
            page.evaluate("(k) => { Community.owner = k; Community.render(); }", OWN); page.wait_for_timeout(800); check('community-owner-feed')
            for v in ['owner', 'guard', 'chan', 'dev', 'archived']:
                try:
                    t = page.locator('.comm-tab[data-v=%s], [data-c=go][data-v=%s]' % (v, v))
                    if t.count(): t.first.click(timeout=3000); check('community-' + v)
                except Exception as e:
                    issues.append((vw, 'community-' + v, 'تعذّر الفتح', str(e)[:100].replace('\n', ' ')))
            ctx.close()
        br.close()
finally:
    srv.terminate()
seen = set()
for vw, scr, kind, msg in issues:
    k = (kind, scr, msg[:60])
    if k in seen: continue
    seen.add(k); print('[%d] %-22s %-14s %s' % (vw, scr, kind, msg))
print('\nمشكلات: %d' % len(seen))
