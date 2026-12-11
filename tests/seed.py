"""بذرة اختبار: المشروع يبدأ بسطح مكتب فارغ، فتعيد الاختبارات القديمة التطبيقات الثلاثة عبر اعتراض storage.js فقط."""
SEED = ("registry: [{ id: 'app_1', name: 'الترحيب', icon: '✨', type: 'html', content: '<h1>مرحباً</h1>', order: 0 },"
        " { id: 'app_2', name: 'المتصفح', icon: '🌐', type: 'url', content: 'https://www.bing.com', order: 1 },"
        " { id: 'app_3', name: 'الملاحظات', icon: '📝', type: 'notes', content: '', order: 2 }],")

def _patch(route):
    r = route.fetch(); import re; body = re.sub(r'registry:\s*\[\],', lambda m: SEED, r.text(), count=1)  # يعمل على المصدر وعلى النسخة المصغّرة
    route.fulfill(response=r, body=body, headers={**r.headers, 'content-type': 'application/javascript'})

def seeded(browser):
    """يلفّ browser.new_context ليبذر كل سياق جديد."""
    orig = browser.new_context
    def nc(*a, **k):
        c = orig(*a, **k); c.route('**/src/storage.js*', _patch); c.add_init_script("try{localStorage.setItem('alaisai_has_apps','1')}catch(e){}"); return c
    browser.new_context = nc
    return browser

import json, subprocess, time, urllib.request, urllib.error
BASE = 'http://localhost:8765/index.html'
OWN = 'dev-owner-key-0123456789'

def make_check():
    fails = []
    def check(n, c, x=''):
        print(('✓ ' if c else '✗ ') + n, '' if c else x)
        if not c: fails.append(n)
    return fails, check

def chan_json(seq=99999, api='', **extra):
    d = {'format':'alaisai-channel','version':1,'seq':seq,'updated':1,'contact':{},'pub':None,'revoked':[],
         'retain':{'archiveDays':60,'deleteDays':240},'addons':{},'items':[],'api':api,'plans':[],'pay':[],'channels':[]}
    d.update(extra)
    return json.dumps(d)

def api_req(api_base, path, method='GET', body=None, tok=None):
    hdr = {'content-type':'application/json', **({'authorization':'Bearer '+tok} if tok else {})}
    rq = urllib.request.Request(api_base+path, method=method, data=json.dumps(body).encode() if body is not None else None, headers=hdr)
    try:
        with urllib.request.urlopen(rq) as r: return json.loads(r.read() or b'{}')
    except urllib.error.HTTPError as e: return {'_s':e.code, **json.loads(e.read() or b'{}')}

def start_worker(port, env=None):
    srv = subprocess.Popen(['node','--no-warnings','tools/worker/serve.mjs',str(port)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=env)
    for _ in range(40):
        try:
            with urllib.request.urlopen(f'http://localhost:{port}/v1/health', timeout=1) as r:
                if r.status == 200: return srv
        except Exception: time.sleep(0.15)
    stop_worker(srv)
    raise RuntimeError(f'worker {port} did not become ready')

def stop_worker(srv):
    srv.terminate()
    try: srv.wait(timeout=5)
    except Exception:
        srv.kill()
        try: srv.wait(timeout=5)
        except Exception: pass

def wait_channel(page, api_url=None, seq=99999):
    cond = f"window.UI && window.Addons && window.Store && Store.db && window.Control && Control.ch && Control.ch.seq === {int(seq)}"
    if api_url is not None:
        cond += f" && Control.api() === {json.dumps(api_url)}"
    page.wait_for_function(cond, timeout=15000)

def route_channel(ctx, api='', seq=99999, **extra):
    body = chan_json(seq=seq, api=api, **extra)
    ctx.route('**/control/channel.json*', lambda r: r.fulfill(status=200, content_type='application/json', body=body))
    return ctx

def open_comm(page, api_url=None, seq=99999):
    page.goto(BASE)
    wait_channel(page, api_url, seq)
    page.click('#comm-btn')
    page.wait_for_selector('.comm-sheet')

def reg_user(page, name, ident, pw='secret-pass-1', wait_sel='.comm-fbar'):
    page.click('.comm-tab[data-v=me]')
    page.click('[data-c=regtoggle]')
    page.fill('input[name=name]', name)
    page.fill('input[name=ident]', ident)
    page.fill('input[name=password]', pw)
    page.click('.comm-form button[type=submit]')
    if wait_sel:
        page.wait_for_selector(wait_sel)

def setup_signed_channel(ctx, page, api_url, **extra):
    ch_box = {'v': chan_json(seq=1, api='')}
    ctx.route('**/control/channel.json*', lambda r: r.fulfill(status=200, content_type='application/json', body=ch_box['v']))
    page.goto(BASE); page.wait_for_function("window.Control && window.Store && Store.db && Control.ch", timeout=15000)
    kp = page.evaluate("""async()=>{const k=await crypto.subtle.generateKey({name:'ECDSA',namedCurve:'P-256'},true,['sign','verify']);
      const pub=await crypto.subtle.exportKey('jwk',k.publicKey);delete pub.key_ops;delete pub.ext;
      return {pub,priv:await crypto.subtle.exportKey('jwk',k.privateKey)}}""")
    ch_box['v'] = chan_json(seq=99999, api=api_url, pub=kp['pub'], **extra)
    page.evaluate("sessionStorage.removeItem('alaisai_good_base')")
    page.reload(); wait_channel(page, api_url)
    page.wait_for_timeout(400)
    return kp
