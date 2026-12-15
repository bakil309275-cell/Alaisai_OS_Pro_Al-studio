/* المنظومة الاقتصادية والمالية في العيسائي برو:
 * المحفظة والنقاط، الشحن بكروت 9 أرقام ووسائل الدفع، الهدايا وعمولة المنصة القابلة للتعديل،
 * إعلانات المكافآت مع رفع فيديو من الجهاز (IndexedDB) أو رابط، الترويج والاستهداف، القنوات المدفوعة،
 * متجر الإضافات بعمولة، ولوحة تحكم المالك (6 أقسام + طباعة الكروت A4).
 * يعمل بالكامل محلياً عبر Store + IndexedDB مع احترام السمات (داكن/فاتح) وتهريب النصوص عبر UI.esc. */
(function () {
  'use strict';
  const E = UI.esc;
  const K = 'commerce';
  const MEDIA_DB = 'alaisai_eco_media';
  const MEDIA_STORE = 'videos';
  const BTN_SM = 'btn btn-sm';
  const MSG_NO_BAL = '⚠️ الرصيد غير كافٍ.';
  const MSG_SAVED = '✅ تم الحفظ';
  const LBL_PRICE = 'السعر ($)';

  const DEFAULT_STATE = () => ({
    userBalance: 15.00,
    ownerProfit: 142.50,
    creatorsEscrow: 64.00,
    platformCommissionPct: 25,
    addonCommissionPct: 20,
    selectedPayMethodId: 'pm-jaib',
    ownerSub: 'cards-gen',
    sheetCols: 4,
    userGiftInventory: [
      { giftName: 'وردة تقدير', icon: '🌹', count: 1 }
    ],
    generatedVoucherCards: [
      { pin: '849201735', ref: 'REF-2026-0001', pkgName: 'الباقة الذهبية', price: 5.00, size: '550 نقطة', duration: '90 يوم', used: false },
      { pin: '391048267', ref: 'REF-2026-0002', pkgName: 'الباقة الذهبية', price: 5.00, size: '550 نقطة', duration: '90 يوم', used: false },
      { pin: '720594183', ref: 'REF-2026-0003', pkgName: 'باقة البداية', price: 1.00, size: '100 نقطة', duration: '30 يوم', used: false },
      { pin: '518392046', ref: 'REF-2026-0004', pkgName: 'باقة التجار', price: 10.00, size: '1,150 نقطة', duration: '180 يوم', used: false }
    ],
    geoTargets: [
      { id: 'geo-1', name: 'منصة العيسائي برو العامة (كافة المستخدمين)', type: 'منصة عامة', note: '' },
      { id: 'geo-2', name: 'كل اليمن', type: 'دولة', note: '' },
      { id: 'geo-3', name: 'محافظة تعز', type: 'محافظة', note: '' },
      { id: 'geo-4', name: 'مديرية سامع - تعز', type: 'مديرية', note: '' },
      { id: 'geo-5', name: 'أمانة العاصمة صنعاء', type: 'محافظة', note: '' },
      { id: 'geo-6', name: 'محافظة عدن', type: 'محافظة', note: '' },
      { id: 'geo-7', name: 'إضافة: دفتر ديون التجار Pro', type: 'إضافة', note: '' },
      { id: 'geo-8', name: 'المغتربين ودول الخليج', type: 'نطاق إقليمي', note: '' }
    ],
    giftsCatalog: [
      { id: 'g-1', icon: '🌹', name: 'وردة تقدير', price: 0.50 },
      { id: 'g-2', icon: '❤️', name: 'قلب الدعم', price: 0.25 },
      { id: 'g-3', icon: '☕', name: 'قهوة المبرمج', price: 1.00 },
      { id: 'g-4', icon: '👏', name: 'تصفيق حار', price: 1.50 },
      { id: 'g-5', icon: '🔥', name: 'شعلة الحماس', price: 2.00 },
      { id: 'g-6', icon: '💎', name: 'ألماسة زرقاء', price: 3.00 },
      { id: 'g-7', icon: '🏆', name: 'درع الإبداع', price: 5.00 },
      { id: 'g-8', icon: '👑', name: 'تاج الملك', price: 10.00 },
      { id: 'g-9', icon: '🚀', name: 'صاروخ الانطلاق', price: 15.00 },
      { id: 'g-10', icon: '🦁', name: 'أسد المنصة', price: 25.00 },
      { id: 'g-11', icon: '🏎️', name: 'سيارة فارهة', price: 50.00 },
      { id: 'g-12', icon: '🌌', name: 'مجرة العيسائي', price: 100.00 }
    ],
    paymentMethods: [
      { id: 'pm-jaib', icon: '👛', name: 'محفظة جيب (Jaib)', type: 'محفظة إلكترونية', account: '777000111' },
      { id: 'pm-jawali', icon: '📱', name: 'جوالي (Jawali)', type: 'محفظة محلية', account: '770000000' },
      { id: 'pm-onecash', icon: '💸', name: 'ون كاش (OneCash)', type: 'محفظة محلية', account: '771111111' },
      { id: 'pm-kuraimi', icon: '🏦', name: 'الكريمي / ام فلوس', type: 'بنك / تحويل سريع', account: '300123456' },
      { id: 'pm-floosak', icon: '📲', name: 'فلوسك / كاش', type: 'محفظة محلية', account: '772222222' },
      { id: 'pm-card', icon: '🎟️', name: 'كرت شحن (9 أرقام)', type: 'تعبئة فورية', account: 'أدخل رمز الكرت المكون من 9 أرقام' },
      { id: 'pm-global', icon: '🌍', name: 'Visa / PayPal', type: 'دفع دولي', account: 'بوابة الدفع الدولية' }
    ],
    cardPackages: [
      { id: 'cp-1', name: 'باقة البداية', price: 1.00, size: '100 نقطة', duration: '30 يوم' },
      { id: 'cp-2', name: 'باقة التوفير', price: 2.00, size: '220 نقطة', duration: '30 يوم' },
      { id: 'cp-3', name: 'الباقة الذهبية', price: 5.00, size: '550 نقطة', duration: '90 يوم' },
      { id: 'cp-4', name: 'باقة التجار', price: 10.00, size: '1,150 نقطة', duration: '180 يوم' },
      { id: 'cp-5', name: 'باقة VIP السنوية', price: 25.00, size: '3,000 نقطة', duration: '365 يوم' }
    ],
    rewardedAds: [
      {
        id: 'ra-1', title: 'إعلان مكتبة العيسائي القانونية', sponsor: 'العيسائي للبرمجيات',
        mediaMode: 'banner', videoKey: '', videoUrl: '', videoName: '', duration: 5,
        rewardType: 'gift', giftId: 'g-1', amount: 0.25, rewardLabel: 'هدية 🌹 وردة تقدير (0.50$)'
      },
      {
        id: 'ra-2', title: 'عرض باقات الاستضافة السحابية', sponsor: 'Alaisai Cloud',
        mediaMode: 'banner', videoKey: '', videoUrl: '', videoName: '', duration: 6,
        rewardType: 'gift', giftId: 'g-3', amount: 0.25, rewardLabel: 'هدية ☕ قهوة المبرمج (1.00$)'
      },
      {
        id: 'ra-3', title: 'إعلان متجر تقنية المستقبل', sponsor: 'تقنية المستقبل',
        mediaMode: 'banner', videoKey: '', videoUrl: '', videoName: '', duration: 5,
        rewardType: 'balance', giftId: 'g-1', amount: 0.25, rewardLabel: 'رصيد 0.25$ (25 نقطة)'
      }
    ],
    subscriptionPlans: [
      {
        id: 'sub-free', name: 'الباقة المجانية', price: 0, badge: 'مفعلة حالياً', tone: 'ok',
        features: ['تصفح المنصة والمجموعات والنشر الفوري', 'مساحة العيسائي كلاود: 500 ميجابايت', 'إمكانية ربح هدايا عبر مشاهدة الإعلانات']
      },
      {
        id: 'sub-vip', name: 'باقة العيسائي VIP (شهري)', price: 3.00, badge: 'الأكثر شعبية', tone: 'warn',
        features: ['شارة التوثيق الذهبية بجانب الاسم', 'مساحة العيسائي كلاود 20 غيغابايت', 'نشر متزامن لفيسبوك والإضافات بضغطة زر', 'تصفح خالٍ تماماً من الإعلانات']
      },
      {
        id: 'sub-biz', name: 'باقة الأعمال والقنوات (شهري)', price: 8.00, badge: 'للمشاريع', tone: 'info',
        features: ['إنشاء قنوات ومجموعات مدفوعة للمشتركين', 'مساحة كلاود 100 غيغابايت + نسخ احتياطي', 'رصيد إعلاني مجاني بقيمة 2$ شهرياً']
      }
    ],
    activePlans: ['الباقة المجانية'],
    vipChannels: [
      {
        id: 'ch-vip-legal', icon: '⚖️', name: 'قناة الاستشارات والصياغة القانونية VIP',
        price: 2.00, unit: 'شهر', desc: 'نماذج الدعاوى، المذكرات القانونية، والاستشارات المتخصصة.', joined: false
      }
    ],
    adPackages: [
      { id: 'ap-1', name: 'باقة التاجر المحلي (أسبوع)', price: 5.00, desc: 'ظهور في الموجز العام' },
      { id: 'ap-2', name: 'باقة الانتشار السريع (أسبوع)', price: 12.00, desc: 'تثبيت أعلى الموجز + إشعار' },
      { id: 'ap-3', name: 'باقة العلامة التجارية (أسبوع)', price: 20.00, desc: 'واجهة التطبيق + كافة الإضافات' }
    ],
    activeAds: [
      { id: 'ad-1', business: 'متجر تقنية المستقبل', text: 'أحدث الهواتف والإكسسوارات بأسعار منافسة وضمان حقيقي.', pkgPrice: 12, region: 'محافظة تعز', views: 1420 }
    ],
    addonsCatalog: [
      { id: 'eco-debts-pro', name: 'دفتر ديون التجار Pro', price: 4.00, desc: 'إدارة حسابات العملاء والديون بدون إنترنت', purchased: false },
      { id: 'eco-apiary', name: 'منظم المناحل الذكي', price: 3.50, desc: 'تتبع خلايا النحل ومواسم الفرز والعلاج', purchased: false }
    ],
    ledgerEntries: [
      { title: 'حملة إعلانية - متجر تقنية المستقبل', total: 12.00, net: 12.00, share: 0.00 },
      { title: 'اشتراك باقة VIP شهري', total: 3.00, net: 3.00, share: 0.00 },
      { title: 'هدية دعم صانع محتوى', total: 4.00, net: 1.00, share: 3.00 }
    ],
    ownerPreview: false
  });

  const ARR_KEYS = [
    'userGiftInventory', 'generatedVoucherCards', 'geoTargets', 'giftsCatalog',
    'paymentMethods', 'cardPackages', 'rewardedAds', 'subscriptionPlans',
    'activePlans', 'vipChannels', 'adPackages', 'activeAds', 'addonsCatalog', 'ledgerEntries'
  ];

  const okVideoUrl = (u) => /^(https:\/\/[^\s"'<>]{4,500}|data:video\/[a-z0-9.+-]+;base64,[A-Za-z0-9+/=]+|blob:.+)$/i.test(String(u || '').trim());
  const round2 = (n) => Math.round((Number(n) || 0) * 100) / 100;

  // ---------- مخزن وسائط الفيديو المحلي (IndexedDB منفصل حتى لا يتضخم Store) ----------
  const MediaStore = {
    _db: null,
    _mem: new Map(),
    _urls: new Map(),
    open() {
      if (this._db) return Promise.resolve(this._db);
      if (typeof indexedDB === 'undefined') return Promise.resolve(null);
      return new Promise((res) => {
        try {
          const req = indexedDB.open(MEDIA_DB, 1);
          req.onupgradeneeded = () => {
            if (!req.result.objectStoreNames.contains(MEDIA_STORE)) req.result.createObjectStore(MEDIA_STORE);
          };
          req.onsuccess = () => { this._db = req.result; res(this._db); };
          req.onerror = () => res(null);
        } catch (_) { res(null); }
      });
    },
    async put(key, blob) {
      this.revoke(key);
      this._mem.set(key, blob);
      const db = await this.open();
      if (!db) return;
      return new Promise((res) => {
        try {
          const tx = db.transaction(MEDIA_STORE, 'readwrite');
          tx.objectStore(MEDIA_STORE).put(blob, key);
          tx.oncomplete = () => res();
          tx.onerror = tx.onabort = () => res();
        } catch (_) { res(); }
      });
    },
    async getBlob(key) {
      if (!key) return null;
      if (this._mem.has(key)) return this._mem.get(key);
      const db = await this.open();
      if (!db) return null;
      return new Promise((res) => {
        try {
          const req = db.transaction(MEDIA_STORE).objectStore(MEDIA_STORE).get(key);
          req.onsuccess = () => {
            const b = req.result || null;
            if (b) this._mem.set(key, b);
            res(b);
          };
          req.onerror = () => res(null);
        } catch (_) { res(null); }
      });
    },
    async urlFor(key) {
      if (!key) return '';
      if (this._urls.has(key)) return this._urls.get(key);
      const b = await this.getBlob(key);
      if (!b || typeof URL === 'undefined' || !URL.createObjectURL) return '';
      const u = URL.createObjectURL(b);
      this._urls.set(key, u);
      return u;
    },
    revoke(key) {
      const u = this._urls.get(key);
      if (u && typeof URL !== 'undefined' && URL.revokeObjectURL) {
        try { URL.revokeObjectURL(u); } catch (_) { /* تجاهل إلغاء الرابط */ }
      }
      this._urls.delete(key);
    },
    async del(key) {
      this.revoke(key);
      this._mem.delete(key);
      const db = await this.open();
      if (!db) return;
      return new Promise((res) => {
        try {
          const tx = db.transaction(MEDIA_STORE, 'readwrite');
          tx.objectStore(MEDIA_STORE).delete(key);
          tx.oncomplete = () => res();
          tx.onerror = tx.onabort = () => res();
        } catch (_) { res(); }
      });
    }
  };

  const _crudBtns = (prefix, id) => {
    const eid = E(id);
    return '<td class="eco-nowrap">'
      + `<button type="button" class="${BTN_SM}" data-eco="${prefix}-modal" data-id="${eid}" aria-label="تعديل">✏️</button> `
      + `<button type="button" class="${BTN_SM} btn-danger" data-eco="${prefix}-del" data-id="${eid}" aria-label="حذف">🗑️</button>`
      + '</td>';
  };

  const _createOverlay = (html) => {
    const root = document.getElementById('dialog-root');
    if (!root) return null;
    const ov = document.createElement('div');
    ov.className = 'dialog-overlay';
    ov.innerHTML = html;
    root.appendChild(ov);
    return ov;
  };

  const Commerce = {
    st: DEFAULT_STATE(),
    ready: null,
    _listeners: new Set(),

    init() {
      if (this.ready) return this.ready;
      this.ready = (async () => {
        try {
          const saved = await Store.get(K);
          if (saved && typeof saved === 'object') {
            const def = DEFAULT_STATE();
            this.st = Object.assign(def, saved);
            for (const arrK of ARR_KEYS) {
              if (!Array.isArray(this.st[arrK])) this.st[arrK] = def[arrK];
            }
          }
        } catch (_) { /* استخدام الحالة الافتراضية عند تعذّر القراءة */ }
        return this.st;
      })();
      return this.ready;
    },
    async save() {
      try { await Store.set(K, this.st); } catch (_) { /* تجاهل تعذّر الكتابة المؤقت */ }
      this._emit();
    },
    onChange(fn) { this._listeners.add(fn); return () => this._listeners.delete(fn); },
    _emit() { this._listeners.forEach((fn) => { try { fn(this.st); } catch (_) { /* تجاهل خطأ المستمع */ } }); },
    refreshHosts() {
      this._emit();
      if (window.Community && Community.sheet) {
        if (typeof Community.refreshEco === 'function') Community.refreshEco();
        else {
          if (typeof Community.nav === 'function') Community.nav();
          if (typeof Community.render === 'function') Community.render();
        }
      }
      if (window.Admin && Admin.tab === 'commerce' && Admin.view && Admin.view.isConnected) {
        this.renderOwnerDashboard(Admin.view);
      }
      const catEco = document.getElementById('cat-eco-box');
      if (window.Catalog && catEco) this.renderCatalogSection(catEco);
    },

    // ---------- دوال الحساب والتنسيق والعمليات الأساسية ----------
    formatPkgPointsDisplay(sizeVal) {
      const s = String(sizeVal ?? '').trim();
      if (!s) return '';
      if (/نقطة|رصيد/.test(s)) return s;
      const num = Number(s.replaceAll(',', ''));
      if (!Number.isNaN(num) && Number.isFinite(num)) return num.toLocaleString('en-US') + ' نقطة';
      return s;
    },
    formatPkgDurationDisplay(durVal) {
      const s = String(durVal ?? '').trim();
      if (!s) return '';
      if (/يوم|أيام/.test(s)) return s;
      const num = Number(s);
      if (!Number.isNaN(num) && Number.isFinite(num)) return num + ' يوم';
      return s;
    },
    extractNumericField(val, fallback) {
      const m = /\d+(\.\d+)?/.exec(String(val ?? '').replaceAll(',', ''));
      return m ? m[0] : fallback;
    },
    generate9DigitPin() {
      const seen = new Set(this.st.generatedVoucherCards.map((v) => v.pin));
      const range = 900000000;
      const limit = Math.floor(0x100000000 / range) * range;
      if (typeof crypto !== 'undefined' && crypto.getRandomValues) {
        const u = new Uint32Array(1);
        for (let t = 0; t < 120; t++) {
          crypto.getRandomValues(u);
          if (u[0] >= limit) continue;
          const pin = String(100000000 + (u[0] % range));
          if (!seen.has(pin)) return pin;
        }
      }
      let seq = 100000000 + seen.size;
      while (seen.has(String(seq))) seq++;
      return String(seq);
    },
    calcSplit(price, pct) {
      const p = Number(price) || 0;
      const c = Math.max(0, Math.min(100, Number(pct) || 0));
      const platCut = round2(p * (c / 100));
      const creatorCut = round2(p - platCut);
      return { platCut, creatorCut };
    },
    addLedgerRow(title, total, net, share) {
      this.st.ledgerEntries.unshift({ title: String(title || ''), total: round2(total), net: round2(net), share: round2(share) });
      if (this.st.ledgerEntries.length > 200) this.st.ledgerEntries.length = 200;
    },
    clearLedger() {
      this.st.ledgerEntries = [];
      this.save();
    },
    getPoints() { return Math.round((Number(this.st.userBalance) || 0) * 100); },
    getMediaBadgeText(ad) {
      if (ad.mediaMode === 'upload' && (ad.videoKey || ad.videoUrl)) return '🎥 ' + (ad.videoName || 'فيديو');
      if (ad.mediaMode === 'url' && ad.videoUrl) return '🔗 رابط فيديو';
      return '🖼️ بطاقة';
    },

    // ---------- منطق الشحن، الهدايا، الباقات، الترويج، الإضافات ----------
    redeemRecharge(pkgId, rawRef) {
      const ref = String(rawRef || '').trim();
      if (!ref) return { ok: false, error: 'يرجى إدخال رقم العملية أو رقم الكرت (9 أرقام).' };
      const usedAlready = this.st.generatedVoucherCards.find((v) => v.pin === ref && v.used);
      if (usedAlready) return { ok: false, error: '⚠️ هذا الكرت مستخدم مسبقاً ولا يمكن إعادة شحنه.' };

      const matched = this.st.generatedVoucherCards.find((v) => v.pin === ref && !v.used);
      const pkg = this.st.cardPackages.find((c) => c.id === pkgId) || this.st.cardPackages[0];
      if (!matched && !pkg) return { ok: false, error: 'اختر باقة صالحة للشحن.' };

      let amount = pkg ? Number(pkg.price) || 0 : 0;
      let label = pkg ? `${pkg.name} (${pkg.size})` : 'شحن رصيد';
      if (matched) {
        matched.used = true;
        amount = Number(matched.price) || 0;
        label = `${matched.pkgName} (${matched.pin} | ${matched.ref})`;
      }
      this.st.userBalance = round2(this.st.userBalance + amount);
      this.addLedgerRow(`شحن: ${label}`, amount, amount, 0);
      this.save();
      return { ok: true, amount, label, matchedVoucher: !!matched };
    },
    sendGift(giftId, targetLabel) {
      const g = this.st.giftsCatalog.find((x) => x.id === giftId);
      if (!g) return { ok: false, error: 'الهدية غير موجودة.' };
      if (this.st.userBalance < g.price) return { ok: false, error: MSG_NO_BAL };
      const { platCut, creatorCut } = this.calcSplit(g.price, this.st.platformCommissionPct);
      this.st.userBalance = round2(this.st.userBalance - g.price);
      this.st.ownerProfit = round2(this.st.ownerProfit + platCut);
      this.st.creatorsEscrow = round2(this.st.creatorsEscrow + creatorCut);
      const who = targetLabel ? ` إلى ${targetLabel}` : '';
      this.addLedgerRow(`هدية${who}: ${g.icon} ${g.name}`, g.price, platCut, creatorCut);
      this.save();
      return { ok: true, gift: g, platCut, creatorCut };
    },
    useFreeGift(idx, targetLabel) {
      const item = this.st.userGiftInventory[idx];
      if (!item) return { ok: false, error: 'الهدية غير متوفرة.' };
      item.count -= 1;
      const sentName = item.giftName;
      const sentIcon = item.icon;
      if (item.count <= 0) this.st.userGiftInventory.splice(idx, 1);
      const who = targetLabel ? ` إلى ${targetLabel}` : '';
      this.addLedgerRow(`هدية مجانية${who}: ${sentIcon} ${sentName}`, 0, 0, 0);
      this.save();
      return { ok: true, giftName: sentName, icon: sentIcon };
    },
    buyPlan(planName, price, extra = {}) {
      const p = Number(price) || 0;
      if (this.st.userBalance < p) return { ok: false, error: `رصيدك الحالي (${this.st.userBalance.toFixed(2)}$) أقل من ${p.toFixed(2)}$.` };
      this.st.userBalance = round2(this.st.userBalance - p);
      this.st.ownerProfit = round2(this.st.ownerProfit + p);
      if (extra.channelId) {
        const ch = this.st.vipChannels.find((c) => c.id === extra.channelId);
        if (ch) ch.joined = true;
      } else if (planName && !this.st.activePlans.includes(planName)) {
        this.st.activePlans.push(planName);
      }
      this.addLedgerRow(`اشتراك: ${planName}`, p, p, 0);
      this.save();
      return { ok: true, planName, price: p };
    },
    launchAd({ business, text, pkgPrice, region }) {
      const b = String(business || '').trim();
      const t = String(text || '').trim();
      const p = Number(pkgPrice) || 0;
      const r = String(region || (this.st.geoTargets[0] && this.st.geoTargets[0].name) || 'عام');
      if (!b || !t) return { ok: false, error: '⚠️ أكمل بيانات الإعلان.' };
      if (this.st.userBalance < p) return { ok: false, error: MSG_NO_BAL };
      this.st.userBalance = round2(this.st.userBalance - p);
      this.st.ownerProfit = round2(this.st.ownerProfit + p);
      const ad = { id: 'ad-' + Date.now().toString(36), business: b, text: t, pkgPrice: p, region: r, views: 1 };
      this.st.activeAds.unshift(ad);
      this.addLedgerRow(`إعلان: ${b}`, p, p, 0);
      this.save();
      return { ok: true, ad };
    },
    buyAddon(addonIdOrName, price) {
      const cat = this.st.addonsCatalog.find((a) => a.id === addonIdOrName || a.name === addonIdOrName);
      const p = cat ? Number(cat.price) : (Number(price) || 0);
      const nm = cat ? cat.name : String(addonIdOrName || '');
      if (cat && cat.purchased) return { ok: false, error: 'هذه الإضافة مملوكة بالفعل.' };
      if (this.st.userBalance < p) return { ok: false, error: MSG_NO_BAL };
      const { platCut, creatorCut } = this.calcSplit(p, this.st.addonCommissionPct);
      this.st.userBalance = round2(this.st.userBalance - p);
      this.st.ownerProfit = round2(this.st.ownerProfit + platCut);
      this.st.creatorsEscrow = round2(this.st.creatorsEscrow + creatorCut);
      if (cat) cat.purchased = true;
      this.addLedgerRow(`إضافة: ${nm}`, p, platCut, creatorCut);
      this.save();
      return { ok: true, name: nm, platCut, devCut: creatorCut };
    },
    grantAdReward(adId) {
      const ad = this.st.rewardedAds.find((r) => r.id === adId);
      if (!ad) return { ok: false, error: 'الإعلان غير موجود.' };
      if (ad.rewardType === 'gift') {
        const g = this.st.giftsCatalog.find((x) => x.id === ad.giftId) || this.st.giftsCatalog[0];
        if (g) {
          const ex = this.st.userGiftInventory.find((i) => i.giftName === g.name);
          if (ex) ex.count += 1;
          else this.st.userGiftInventory.push({ giftName: g.name, icon: g.icon, count: 1 });
        }
      } else {
        const amt = Number(ad.amount) || 0;
        this.st.userBalance = round2(this.st.userBalance + amt);
        this.addLedgerRow(`مكافأة إعلان: ${ad.title}`, amt, 0, amt);
      }
      this.save();
      return { ok: true, ad };
    },
    generateVoucherBatch(pkgId, qtyRaw) {
      const pkg = this.st.cardPackages.find((c) => c.id === pkgId);
      const qty = Number.parseInt(qtyRaw, 10) || 0;
      if (!pkg || qty < 1 || qty > 100) return { ok: false, error: '⚠️ العدد يجب أن يكون بين 1 و 100' };
      const ptsTxt = this.formatPkgPointsDisplay(pkg.size);
      const durTxt = this.formatPkgDurationDisplay(pkg.duration);
      const startSeq = this.st.generatedVoucherCards.length + 1;
      const year = new Date().getFullYear();
      const created = [];
      for (let i = 0; i < qty; i++) {
        const card = {
          pin: this.generate9DigitPin(),
          ref: 'REF-' + year + '-' + String(startSeq + i).padStart(4, '0'),
          pkgName: pkg.name,
          price: Number(pkg.price) || 0,
          size: ptsTxt,
          duration: durTxt,
          used: false
        };
        this.st.generatedVoucherCards.unshift(card);
        created.push(card);
      }
      this.save();
      return { ok: true, created };
    },

    // ---------- CRUD للمالك ----------
    setCommission(val) {
      const n = Number.parseFloat(val);
      if (Number.isNaN(n) || n < 0 || n > 100) return false;
      this.st.platformCommissionPct = n;
      this.save();
      return true;
    },
    saveCardPkg(editId, { name, price, size, duration }) {
      const nm = String(name || '').trim();
      const pr = Number.parseFloat(price);
      const sz = String(size || '').trim();
      const du = String(duration || '').trim();
      if (!nm || Number.isNaN(pr) || pr < 0 || !sz || !du) return false;
      const item = { id: editId || 'cp-' + Date.now(), name: nm, price: pr, size: this.formatPkgPointsDisplay(sz), duration: this.formatPkgDurationDisplay(du) };
      this._upsert(this.st.cardPackages, editId, item);
      return true;
    },
    delCardPkg(id) { this.st.cardPackages = this.st.cardPackages.filter((c) => c.id !== id); this.save(); },
    saveGeo(editId, { name, type, note }) {
      const nm = String(name || '').trim();
      if (!nm) return false;
      const item = { id: editId || 'geo-' + Date.now(), name: nm, type: String(type || '').trim() || 'نطاق', note: String(note || '').trim() };
      this._upsert(this.st.geoTargets, editId, item);
      return true;
    },
    delGeo(id) { this.st.geoTargets = this.st.geoTargets.filter((g) => g.id !== id); this.save(); },
    saveGift(editId, { icon, name, price }) {
      const nm = String(name || '').trim();
      const pr = Number.parseFloat(price);
      const ic = String(icon || '').trim() || '🎁';
      if (!nm || Number.isNaN(pr) || pr <= 0) return false;
      const item = { id: editId || 'g-' + Date.now(), icon: ic, name: nm, price: pr };
      this._upsert(this.st.giftsCatalog, editId, item);
      return true;
    },
    delGift(id) { this.st.giftsCatalog = this.st.giftsCatalog.filter((g) => g.id !== id); this.save(); },
    savePayment(editId, { icon, name, type, account }) {
      const nm = String(name || '').trim();
      const ac = String(account || '').trim();
      const ic = String(icon || '').trim() || '💳';
      const tp = String(type || '').trim() || 'وسيلة دفع';
      if (!nm || !ac) return false;
      const id = editId || 'pm-' + Date.now();
      const item = { id, icon: ic, name: nm, type: tp, account: ac };
      if (!editId) this.st.selectedPayMethodId = id;
      this._upsert(this.st.paymentMethods, editId, item);
      return true;
    },
    delPayment(id) {
      this.st.paymentMethods = this.st.paymentMethods.filter((p) => p.id !== id);
      if (this.st.selectedPayMethodId === id && this.st.paymentMethods.length) this.st.selectedPayMethodId = this.st.paymentMethods[0].id;
      this.save();
    },
    _upsert(arr, editId, item) {
      if (editId) {
        const i = arr.findIndex((x) => x.id === editId);
        if (i > -1) arr[i] = item;
      } else {
        arr.push(item);
      }
      this.save();
    },
    _resolveRewardMedia(editId, data) {
      if (data.mediaMode === 'url') {
        const u = String(data.videoUrl || '').trim();
        return Promise.resolve({ videoKey: '', videoUrl: (u && okVideoUrl(u)) ? u : '', videoName: '' });
      }
      if (data.mediaMode !== 'upload') return Promise.resolve({ videoKey: '', videoUrl: '', videoName: '' });
      if (data.videoFile) {
        const key = 'vid_' + (editId || data._id);
        return MediaStore.put(key, data.videoFile).then(() => ({ videoKey: key, videoUrl: '', videoName: data.videoFile.name || 'فيديو' }));
      }
      const prev = editId ? this.st.rewardedAds.find((r) => r.id === editId) : null;
      return Promise.resolve(prev
        ? { videoKey: prev.videoKey || '', videoUrl: prev.videoUrl || '', videoName: prev.videoName || '' }
        : { videoKey: '', videoUrl: '', videoName: '' });
    },
    async saveRewardAd(editId, data) {
      const title = String(data.title || '').trim();
      if (!title) return false;
      const id = editId || 'ra-' + Date.now();
      const sponsor = String(data.sponsor || '').trim() || 'المنصة';
      const mediaMode = ['upload', 'url', 'banner'].includes(data.mediaMode) ? data.mediaMode : 'banner';
      const duration = Math.max(3, Math.min(120, Number.parseInt(data.duration, 10) || 5));
      const rewardType = data.rewardType === 'balance' ? 'balance' : 'gift';
      const giftId = data.giftId || (this.st.giftsCatalog[0] && this.st.giftsCatalog[0].id) || 'g-1';
      const amount = Math.max(0.05, Number.parseFloat(data.amount) || 0.25);
      const media = await this._resolveRewardMedia(editId, Object.assign({ _id: id }, data));
      const g = this.st.giftsCatalog.find((x) => x.id === giftId) || this.st.giftsCatalog[0] || { icon: '🎁', name: 'هدية', price: 0.5 };
      const rewardLabel = rewardType === 'gift'
        ? `هدية ${g.icon} ${g.name} (${Number(g.price).toFixed(2)}$)`
        : `رصيد ${amount.toFixed(2)}$ (${Math.round(amount * 100)} نقطة)`;
      const item = Object.assign({ id, title, sponsor, mediaMode, duration, rewardType, giftId, amount, rewardLabel }, media);
      this._upsert(this.st.rewardedAds, editId, item);
      return true;
    },
    async delRewardAd(id) {
      const ad = this.st.rewardedAds.find((r) => r.id === id);
      if (ad && ad.videoKey) await MediaStore.del(ad.videoKey);
      this.st.rewardedAds = this.st.rewardedAds.filter((r) => r.id !== id);
      this.save();
    },

    // ---------- أدوات العرض والربط التفاعلي ----------
    walletBadgeHtml() {
      const pts = E(this.getPoints().toLocaleString('en-US'));
      return '<button type="button" class="eco-wallet-pill" data-c="go" data-v="mine" title="رصيد محفظتك ونقاطك — اضغط للشحن والاشتراكات">'
        + `💰 <span class="eco-wallet-lbl">المحفظة: </span><strong dir="ltr">${this.st.userBalance.toFixed(2)}$</strong><span class="eco-wallet-pts"> <small>(${pts} نقطة)</small></span></button>`;
    },

    _giftsGridHtml(attrName) {
      return '<div class="eco-gifts-grid">' + this.st.giftsCatalog.map((g) => '<button type="button" class="eco-gift-btn" ' + attrName + '="' + E(g.id) + '">'
        + `<span class="eco-gift-ico" aria-hidden="true">${E(g.icon)}</span>`
        + `<span class="eco-gift-nm">${E(g.name)}</span>`
        + `<span class="eco-gift-pr" dir="ltr">${Number(g.price).toFixed(2)}$</span>`
        + '</button>').join('') + '</div>';
    },

    _freeInventoryHtml(attrName) {
      const inv = this.st.userGiftInventory;
      if (!inv.length) return '<span class="muted sm">لا توجد هدايا مجانية حالياً. شاهد إعلاناً للحصول على هدية!</span>';
      return inv.map((item, idx) => `<button type="button" class="${BTN_SM} eco-btn-purple" ${attrName}="${idx}">${E(item.icon)} ${E(item.giftName)} (${Number(item.count)})</button>`).join('');
    },

    _promoBoxHtml(ads) {
      if (!ads.length) return '';
      const rows = ads.map((a) => '<div class="eco-promo-item">'
        + `<div class="eco-row-between"><strong>${E(a.business)}</strong><span class="badge">مروّج</span></div>`
        + `<p class="sm">${E(a.text)}</p>`
        + `<small class="muted">📍 ${E(a.region)} · 👁 ${Number(a.views || 0).toLocaleString('en-US')}</small>`
        + '</div>').join('');
      return '<div class="ctl-card eco-promo-box">'
        + `<div class="eco-card-hd"><strong>📣 عروض وحملات مروّجة</strong><button type="button" class="${BTN_SM}" data-eco="go-ads">📈 أعلن هنا</button></div>`
        + rows + '</div>';
    },

    _rewardAdsListHtml(ads) {
      if (!ads.length) return '<p class="muted sm">لا توجد إعلانات مكافآت حالياً.</p>';
      return ads.map((ad) => '<div class="eco-rad-card">'
        + '<div class="grow">'
        + `<div class="eco-rad-title"><strong>🎬 ${E(ad.title)}</strong> <span class="badge">${E(this.getMediaBadgeText(ad))}</span></div>`
        + `<div class="muted sm">${E(ad.sponsor)} · ${Number(ad.duration)} ثوانٍ</div>`
        + `<div class="eco-rad-rew"><span class="badge">🎁 ${E(ad.rewardLabel)}</span></div>`
        + '</div>'
        + `<button type="button" class="${BTN_SM} eco-btn-purple" data-eco="watch-ad" data-id="${E(ad.id)}">▶ مشاهدة</button>`
        + '</div>').join('');
    },

    /** قسيمة مدمجة للموجز: الحملات المروجة + دعم صناع المحتوى + حقيبة الهدايا + إعلانات المكافآت + الإضافات المدفوعة */
    renderFeedExtras(host, opts = {}) {
      if (!host) return;
      const s = this.st;
      const pct = Number(s.platformCommissionPct) || 0;
      const ads = opts.hasLiveFeed ? s.activeAds.slice(0, 2) : s.activeAds;
      const promoHtml = this._promoBoxHtml(ads);
      const giftsHtml = this._giftsGridHtml('data-eco="gift-pick" data-id');
      const freeHtml = this._freeInventoryHtml('data-eco="free-gift" data-idx');
      const radHtml = this._rewardAdsListHtml(s.rewardedAds);
      const addonsHtml = this.renderAddonsRowsHtml();

      host.innerHTML = '<div class="eco-sec">'
        + promoHtml
        + '<div class="ctl-card">'
        + `<div class="eco-card-hd"><strong>🎁 دعم صناع المحتوى والهدايا</strong><span class="badge">عمولة المنصة: ${pct}%</span></div>`
        + '<p class="muted sm">أرسل هدية من محفظتك لأي صانع محتوى أو استخدم هداياك المجانية. يمكنك أيضاً إرسال هدية مباشرة من أسفل أي منشور.</p>'
        + giftsHtml
        + `<div class="eco-inv-box"><strong>🎒 حقيبة الهدايا المجانية:</strong><div class="eco-inv-list">${freeHtml}</div></div>`
        + '</div>'
        + '<div class="ctl-card">'
        + '<div class="eco-card-hd"><strong>🎬 شاهد إعلاناً واحصل على هدية</strong><span class="badge">فيديو / بطاقة مكافأة</span></div>'
        + `<div class="eco-rad-list">${radHtml}</div>`
        + '</div>'
        + '<div class="ctl-card">'
        + `<div class="eco-card-hd"><strong>🧩 متجر الإضافات المميزة</strong><span class="badge">عمولة المتجر ${Number(s.addonCommissionPct)}%</span></div>`
        + addonsHtml
        + '</div></div>';
      this.bindEvents(host, opts.targetLabel || '');
    },

    renderAddonsRowsHtml() {
      return this.st.addonsCatalog.map((a) => {
        const action = a.purchased
          ? '<span class="badge eco-badge-ok">✔ تم الشراء</span>'
          : `<button type="button" class="${BTN_SM} btn-primary" data-eco="buy-addon" data-id="${E(a.id)}">شراء (${Number(a.price).toFixed(2)}$)</button>`;
        return '<div class="eco-addon-row">'
          + `<div class="grow"><strong>${E(a.name)}</strong><div class="muted sm">${E(a.desc)} · <b dir="ltr">${Number(a.price).toFixed(2)}$</b></div></div>`
          + action + '</div>';
      }).join('');
    },

    renderCatalogSection(host) {
      if (!host) return;
      host.innerHTML = '<div class="ctl-card eco-catalog-card">'
        + '<div class="eco-card-hd"><strong>🧩 إضافات مميزة من الاقتصاد الرقمي</strong>'
        + `<span class="badge">رصيدك: ${this.st.userBalance.toFixed(2)}$ · عمولة المتجر ${Number(this.st.addonCommissionPct)}%</span></div>`
        + '<p class="muted sm">اشترِ الإضافات المدفوعة مباشرة من محفظتك، مع تقاسم شفاف لحصة المطور وعمولة المنصة.</p>'
        + this.renderAddonsRowsHtml() + '</div>';
      this.bindEvents(host);
    },

    /** القنوات المدفوعة VIP داخل تبويب القناة */
    renderChannelsSection(host) {
      if (!host) return;
      const cards = this.st.vipChannels.map((ch) => {
        const btn = ch.joined
          ? '<span class="badge eco-badge-ok">✔ مشترك في القناة</span>'
          : `<button type="button" class="${BTN_SM} eco-btn-gold" data-eco="buy-vip-chan" data-id="${E(ch.id)}">اشتراك من المحفظة (${Number(ch.price).toFixed(2)}$)</button>`;
        return '<div class="ctl-card eco-vip-card">'
          + `<div class="eco-card-hd"><strong>${E(ch.icon)} ${E(ch.name)}</strong><span class="badge eco-badge-gold">${Number(ch.price).toFixed(2)}$ / ${E(ch.unit)}</span></div>`
          + `<p class="muted sm">${E(ch.desc)}</p>${btn}</div>`;
      }).join('');
      host.innerHTML = `<div class="eco-sec"><h4 class="eco-subttl">💎 القنوات المدفوعة (VIP)</h4>${cards}</div>`;
      this.bindEvents(host);
    },

    _pkgOptionsHtml(s) {
      return s.cardPackages.map((cp) => {
        const pts = E(this.formatPkgPointsDisplay(cp.size));
        const dur = E(this.formatPkgDurationDisplay(cp.duration));
        return `<option value="${E(cp.id)}">${E(cp.name)} — ${Number(cp.price).toFixed(2)}$ (${pts} | ${dur})</option>`;
      }).join('');
    },

    _subPlansHtml(s) {
      return s.subscriptionPlans.map((pl) => {
        const active = s.activePlans.includes(pl.name);
        let cls = 'eco-plan-card';
        if (pl.tone === 'warn') cls += ' gold';
        else if (pl.tone === 'info') cls += ' accent';
        const badgeTxt = pl.price === 0 ? E(pl.badge) : Number(pl.price).toFixed(2) + '$ / شهر';
        const feats = pl.features.map((f) => `<li>${E(f)}</li>`).join('');
        let actHtml = '';
        if (pl.price > 0) {
          actHtml = active
            ? '<span class="badge eco-badge-ok">✔ الباقة مفعلة حالياً</span>'
            : `<button type="button" class="${BTN_SM} eco-btn-gold" data-eco="buy-plan" data-name="${E(pl.name)}" data-price="${Number(pl.price)}">اشتراك (${Number(pl.price).toFixed(2)}$)</button>`;
        }
        return `<div class="${cls}"><div class="eco-card-hd"><strong>${E(pl.name)}</strong><span class="badge">${badgeTxt}</span></div><ul class="eco-feat-list">${feats}</ul>${actHtml}</div>`;
      }).join('');
    },

    /** قسم الشحن والباقات داخل تبويب اشتراكي */
    renderSubSection(host) {
      if (!host) return;
      const s = this.st;
      if (!s.paymentMethods.find((p) => p.id === s.selectedPayMethodId) && s.paymentMethods.length) {
        s.selectedPayMethodId = s.paymentMethods[0].id;
      }
      const activePm = s.paymentMethods.find((p) => p.id === s.selectedPayMethodId);
      const pmBtns = s.paymentMethods.map((pm) => {
        const selCls = pm.id === s.selectedPayMethodId ? ' selected' : '';
        return `<button type="button" class="eco-pay-opt${selCls}" data-eco="sel-pm" data-id="${E(pm.id)}"><span class="eco-pay-ico" aria-hidden="true">${E(pm.icon)}</span><strong>${E(pm.name)}</strong><small class="muted">${E(pm.type)}</small></button>`;
      }).join('');
      const instrHtml = activePm ? `<div class="notice eco-pay-instr"><strong>${E(activePm.name)}:</strong> <span dir="auto">${E(activePm.account)}</span></div>` : '';
      const hasOwnerKey = window.Community && Community.owner;
      const previewBox = hasOwnerKey ? '' : '<div class="ctl-card">'
        + `<div class="eco-card-hd"><strong>🧪 معاينة لوحة تحكم المالك المالية</strong><span class="badge">${s.ownerPreview ? 'مفعل محلياً' : 'وضع المعاينة'}</span></div>`
        + '<p class="muted sm">يمكنك هنا تفعيل معاينة لوحة المالك المالية محلياً لتجربة توليد كروت 9 أرقام والطباعة A4 وتعديل العمولة وإعلانات الفيديو (تُفتح أيضاً دائماً من ⚙️ لوحة التحكم ← 💼 المالية والكروت).</p>'
        + `<button type="button" class="${BTN_SM}${s.ownerPreview ? '' : ' btn-primary'}" data-eco="toggle-preview">${s.ownerPreview ? 'إخفاء تبويب المعاينة من الشريط' : '🛡️ فتح تبويب المالك للمعاينة'}</button></div>`;

      host.innerHTML = '<div class="eco-sec">'
        + '<div class="ctl-card eco-wallet-card">'
        + `<div class="eco-card-hd"><strong>💰 محفظتي والنقاط</strong><strong class="eco-money" dir="ltr">${s.userBalance.toFixed(2)}$</strong></div>`
        + `<p class="muted sm">الرصيد المتاح: <b>${E(this.getPoints().toLocaleString('en-US'))} نقطة</b> (كل 1$ = 100 نقطة) · يُستخدم لشحن الباقات والهدايا والترويج والإضافات.</p>`
        + '</div>'
        + '<div class="ctl-card">'
        + '<div class="eco-card-hd"><strong>💳 شحن رصيد المحفظة</strong></div>'
        + '<p class="muted sm">1. اختر وسيلة الدفع:</p>'
        + `<div class="eco-pay-grid">${pmBtns}</div>${instrHtml}`
        + '<label class="lbl" for="eco-pkg-sel">2. اختر الباقة / فئة الكرت:</label>'
        + `<select id="eco-pkg-sel" class="field">${this._pkgOptionsHtml(s)}</select>`
        + '<label class="lbl" for="eco-pin-inp">3. رقم الحوالة / العملية أو رمز الكرت (9 أرقام):</label>'
        + '<input id="eco-pin-inp" type="text" class="field" dir="ltr" maxlength="60" placeholder="مثال: 849201735 أو رقم الحوالة">'
        + '<div class="comm-bar"><button type="button" class="btn btn-primary" data-eco="recharge">✅ تأكيد الشحن وإضافة الرصيد</button></div>'
        + '</div>'
        + `<div class="ctl-card"><div class="eco-card-hd"><strong>👑 باقات اشتراك العيسائي برو</strong></div><div class="eco-plans-list">${this._subPlansHtml(s)}</div></div>`
        + previewBox + '</div>';
      this.bindEvents(host);
    },

    /** تبويب الترويج (ads) */
    renderAdsView(host) {
      if (!host) return;
      const s = this.st;
      const pkgOpts = s.adPackages.map((p) => `<option value="${Number(p.price)}">${E(p.name)} (${Number(p.price).toFixed(2)}$) - ${E(p.desc)}</option>`).join('');
      const regOpts = s.geoTargets.map((g) => `<option value="${E(g.name)}">${E(g.name)} (${E(g.type)})</option>`).join('');
      const activeList = s.activeAds.length ? s.activeAds.map((ad) => '<div class="eco-promo-item">'
        + `<div class="eco-row-between"><strong>${E(ad.business)}</strong><span class="badge">نشط (${Number(ad.pkgPrice)}$)</span></div>`
        + `<p class="sm">${E(ad.text)}</p>`
        + `<small class="muted">📍 ${E(ad.region)} · المشاهدات: ${Number(ad.views || 0).toLocaleString('en-US')}</small></div>`).join('')
        : '<p class="muted sm">لا توجد حملات نشطة.</p>';

      host.innerHTML = '<div class="eco-sec"><div class="ctl-card">'
        + `<div class="eco-card-hd"><strong>📣 إنشاء حملة ترويجية جديدة</strong>${this.walletBadgeHtml()}</div>`
        + '<label class="lbl" for="eco-ad-biz">اسم النشاط التجاري أو الإضافة:</label>'
        + '<input id="eco-ad-biz" type="text" class="field" maxlength="80" placeholder="مثال: متجر العيسائي">'
        + '<label class="lbl" for="eco-ad-txt">نص الإعلان الترويجي:</label>'
        + '<textarea id="eco-ad-txt" class="field" rows="2" maxlength="400" placeholder="اكتب تفاصيل عرضك التجاري هنا..."></textarea>'
        + '<label class="lbl" for="eco-ad-pkg">اختر باقة الترويج:</label>'
        + `<select id="eco-ad-pkg" class="field">${pkgOpts}</select>`
        + '<label class="lbl" for="eco-ad-reg">الاستهداف الجغرافي / المنصة:</label>'
        + `<select id="eco-ad-reg" class="field">${regOpts}</select>`
        + '<div class="comm-bar"><button type="button" class="btn btn-success" data-eco="launch-ad">🚀 إطلاق الحملة الإعلانية</button></div>'
        + '</div><div class="ctl-card">'
        + `<div class="eco-card-hd"><strong>📋 الحملات الإعلانية النشطة</strong><span class="badge">${s.activeAds.length} حملات نشطة</span></div>`
        + activeList + '</div></div>';
      this.bindEvents(host);
    },

    renderVoucherCardsHtml() {
      return this.st.generatedVoucherCards.map((vc) => {
        const cls = vc.used ? ' used' : '';
        const pinLbl = vc.used ? 'مستخدم ✔' : 'رقم الكرت (9 أرقام)';
        return `<div class="eco-vc-item${cls}">`
          + `<div class="eco-vc-hd"><span>🛡️ العيسائي برو</span><span class="eco-vc-pr">${Number(vc.price).toFixed(2)}$</span></div>`
          + `<div class="eco-vc-pkg">${E(vc.pkgName)} • ${E(vc.size)}</div>`
          + `<div class="eco-vc-pin"><small>${pinLbl}</small><strong dir="ltr">${E(vc.pin)}</strong></div>`
          + `<div class="eco-vc-ft"><span>المدة: ${E(vc.duration)}</span><span dir="ltr">${E(vc.ref)}</span></div></div>`;
      }).join('');
    },

    _renderCardsTab(s) {
      const cols = Number(s.sheetCols) === 3 ? 3 : 4;
      const pkgRows = s.cardPackages.map((cp) => '<tr>'
        + `<td><strong>${E(cp.name)}</strong></td>`
        + `<td><span class="badge">${Number(cp.price).toFixed(2)}$</span></td>`
        + `<td>${E(this.formatPkgPointsDisplay(cp.size))}</td>`
        + `<td>${E(this.formatPkgDurationDisplay(cp.duration))}</td>`
        + _crudBtns('pkg', cp.id) + '</tr>').join('');

      return '<div class="ctl-card eco-batch-card">'
        + '<div class="eco-card-hd"><strong>🖨️ إنتاج وطباعة كروت الشحن والباقات</strong></div>'
        + '<div class="eco-grid-2">'
        + `<div><label class="lbl" for="eco-batch-pkg">اختر الباقة / فئة الكرت:</label><select id="eco-batch-pkg" class="field">${this._pkgOptionsHtml(s)}</select></div>`
        + '<div><label class="lbl" for="eco-batch-qty">عدد الكروت المراد إنتاجها:</label><input id="eco-batch-qty" type="number" class="field" min="1" max="100" value="8" dir="ltr"></div>'
        + '<div><label class="lbl" for="eco-sheet-cols">تخطيط الورقة (عدد الرصات):</label>'
        + `<select id="eco-sheet-cols" class="field" data-eco-cols><option value="3"${cols === 3 ? ' selected' : ''}>3 رصات في الورقة</option><option value="4"${cols === 4 ? ' selected' : ''}>4 رصات في الورقة</option></select></div>`
        + '<div class="eco-align-end"><button type="button" class="btn eco-btn-gold eco-btn-block" data-eco="gen-batch">⚡ إنتاج الكروت</button></div>'
        + '</div>'
        + `<div class="eco-voucher-bar"><strong>✅ عدد الكروت: <span>${s.generatedVoucherCards.length}</span></strong>`
        + `<div class="comm-bar"><button type="button" class="${BTN_SM}" data-eco="copy-vouchers">📋 نسخ</button><button type="button" class="${BTN_SM} btn-primary" data-eco="print-vouchers">🖨️ طباعة A4</button></div></div>`
        + `<div class="eco-vouchers-grid${cols === 4 ? ' cols-4' : ''}" id="eco-vouchers-grid">${this.renderVoucherCardsHtml()}</div>`
        + '</div>'
        + `<div class="eco-row-between eco-mb"><strong>فئات الباقات والكروت:</strong><button type="button" class="${BTN_SM} btn-primary" data-eco="pkg-modal">➕ إضافة باقة أو كرت</button></div>`
        + '<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>اسم الباقة / الكرت</th><th>السعر ($)</th><th>النقاط / الرصيد</th><th>مدة الصلاحية</th><th>إجراءات</th></tr></thead>'
        + `<tbody>${pkgRows}</tbody></table></div>`;
    },

    _renderGeoTab(s) {
      const rows = s.geoTargets.map((g) => '<tr>'
        + `<td><strong>${E(g.name)}</strong></td>`
        + `<td><span class="badge">${E(g.type)}</span></td>`
        + `<td class="muted">${E(g.note || '-')}</td>`
        + _crudBtns('geo', g.id) + '</tr>').join('');
      return `<div class="eco-row-between eco-mb"><strong>جهات الاستهداف الجغرافي والرقمي:</strong><button type="button" class="${BTN_SM} btn-primary" data-eco="geo-modal">➕ إضافة جهة استهداف</button></div>`
        + '<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>الجهة / النطاق</th><th>التصنيف</th><th>ملاحظات</th><th>إجراءات</th></tr></thead>'
        + `<tbody>${rows}</tbody></table></div>`;
    },

    _renderGiftsTab(s, pct) {
      const rows = s.giftsCatalog.map((g) => {
        const sp = this.calcSplit(g.price, pct);
        return `<tr><td class="eco-ico-cell">${E(g.icon)}</td><td><strong>${E(g.name)}</strong></td><td dir="ltr">${Number(g.price).toFixed(2)}$</td>`
          + `<td class="eco-pos" dir="ltr">${sp.platCut.toFixed(2)}$</td><td class="eco-escrow" dir="ltr">${sp.creatorCut.toFixed(2)}$</td>${_crudBtns('gift', g.id)}</tr>`;
      }).join('');
      return '<div class="ctl-card"><div class="eco-row-between"><label for="eco-comm-inp"><strong>نسبة عمولة المنصة من الهدايا (%):</strong></label>'
        + `<div class="comm-bar"><input id="eco-comm-inp" type="number" class="field eco-num-sm" min="0" max="100" step="1" value="${pct}" dir="ltr">`
        + `<button type="button" class="${BTN_SM} btn-success" data-eco="comm-save">حفظ النسبة</button><button type="button" class="${BTN_SM}" data-eco="comm-zero">0%</button></div></div></div>`
        + `<div class="eco-row-between eco-mb"><strong>قائمة الهدايا:</strong><button type="button" class="${BTN_SM} eco-btn-gold" data-eco="gift-modal">➕ إضافة هدية</button></div>`
        + `<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>الرمز</th><th>الاسم</th><th>السعر</th><th>حصة المنصة (${pct}%)</th><th>حصة الصانع</th><th>إجراءات</th></tr></thead>`
        + `<tbody>${rows}</tbody></table></div>`;
    },

    _renderPaymentsTab(s) {
      const rows = s.paymentMethods.map((pm) => `<tr><td class="eco-ico-cell">${E(pm.icon)}</td><td><strong>${E(pm.name)}</strong></td><td>${E(pm.type)}</td><td dir="auto">${E(pm.account)}</td>${_crudBtns('pay', pm.id)}</tr>`).join('');
      return `<div class="eco-row-between eco-mb"><strong>وسائل الدفع وحسابات الاستلام:</strong><button type="button" class="${BTN_SM} btn-primary" data-eco="pay-modal">➕ إضافة وسيلة دفع</button></div>`
        + `<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>الأيقونة</th><th>الاسم</th><th>النوع</th><th>بيانات الحساب</th><th>إجراءات</th></tr></thead><tbody>${rows}</tbody></table></div>`;
    },

    _renderRadTab(s) {
      const rows = s.rewardedAds.map((ad) => `<tr><td><strong>${E(ad.title)}</strong></td><td><span class="badge">${E(this.getMediaBadgeText(ad))}</span></td><td>${Number(ad.duration)} ث</td><td>${E(ad.rewardLabel)}</td>${_crudBtns('rad', ad.id)}</tr>`).join('');
      return `<div class="eco-row-between eco-mb"><strong>إعلانات المكافآت ورفع الفيديو:</strong><button type="button" class="${BTN_SM} eco-btn-purple" data-eco="rad-modal">➕ إضافة إعلان / فيديو</button></div>`
        + `<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>العنوان</th><th>الوسائط</th><th>المدة</th><th>المكافأة</th><th>إجراءات</th></tr></thead><tbody>${rows}</tbody></table></div>`;
    },

    _renderLedgerTab(s) {
      const rows = s.ledgerEntries.length ? s.ledgerEntries.map((row) => `<tr><td>${E(row.title)}</td><td dir="ltr">${Number(row.total).toFixed(2)}$</td><td class="eco-pos" dir="ltr">${Number(row.net).toFixed(2)}$</td><td class="eco-escrow" dir="ltr">${Number(row.share).toFixed(2)}$</td></tr>`).join('')
        : '<tr><td colspan="4" class="muted">السجل فارغ حالياً.</td></tr>';
      return `<div class="eco-row-between eco-mb"><strong>السجل المالي:</strong><button type="button" class="${BTN_SM} btn-danger" data-eco="ledger-clear">🗑️ مسح السجل</button></div>`
        + `<div class="eco-table-wrap"><table class="eco-table"><thead><tr><th>العملية</th><th>الإجمالي</th><th>ربح المنصة</th><th>حصة الصانع</th></tr></thead><tbody>${rows}</tbody></table></div>`;
    },

    /** لوحة تحكم المالك المالية الكاملة (6 تبويبات فرعية + KPIs + طباعة A4) */
    renderOwnerDashboard(host) {
      if (!host) return;
      const s = this.st;
      const sub = s.ownerSub || 'cards-gen';
      const pct = Number(s.platformCommissionPct) || 0;
      const SUBS = [
        ['cards-gen', '🎟️ توليد وطباعة الكروت والباقات'],
        ['geo', '🌍 الاستهداف الجغرافي والمنصات'],
        ['gifts', '🎁 الهدايا ونسبة العمولة'],
        ['payments', '💳 وسائل الدفع والحسابات'],
        ['reward-ads', '🎬 إعلانات المكافآت والفيديو'],
        ['ledger', '📒 السجل المالي']
      ];
      const RENDERERS = {
        'cards-gen': () => this._renderCardsTab(s),
        geo: () => this._renderGeoTab(s),
        gifts: () => this._renderGiftsTab(s, pct),
        payments: () => this._renderPaymentsTab(s),
        'reward-ads': () => this._renderRadTab(s),
        ledger: () => this._renderLedgerTab(s)
      };
      const bodyHtml = (RENDERERS[sub] || RENDERERS.ledger)();
      const subTabs = SUBS.map(([k, lbl]) => `<button type="button" class="${BTN_SM}" role="tab" aria-selected="${sub === k}" data-eco="owner-sub" data-sub="${k}">${lbl}</button>`).join('');

      host.innerHTML = '<div class="eco-owner-wrap">'
        + '<div class="ctl-stats">'
        + `<div><b class="eco-pos" dir="ltr">${s.ownerProfit.toFixed(2)}$</b><span>صافي أرباح الخزينة</span></div>`
        + `<div><b class="eco-escrow" dir="ltr">${s.creatorsEscrow.toFixed(2)}$</b><span>مستحقات الصناع والمطورين</span></div>`
        + `<div><b>${pct}%</b><span>عمولة الهدايا الحالية</span></div>`
        + `<div><b>${s.generatedVoucherCards.length}</b><span>إجمالي الكروت المولدة</span></div>`
        + `</div><div class="tabs sub" role="tablist">${subTabs}</div>${bodyHtml}</div>`;
      this.bindEvents(host);
    },

    /** طباعة A4 نظيفة للكروت داخل #eco-print-root خارج التمرير */
    printVouchers() {
      let pr = document.getElementById('eco-print-root');
      if (!pr) { pr = document.createElement('div'); pr.id = 'eco-print-root'; document.body.appendChild(pr); }
      const cols = Number(this.st.sheetCols) === 3 ? 3 : 4;
      pr.innerHTML = `<div class="eco-vouchers-grid${cols === 4 ? ' cols-4' : ''}">${this.renderVoucherCardsHtml()}</div>`;
      window.print();
    },

    // ---------- النوافذ المنبثقة التفاعلية ----------
    openGiftModalForTarget(targetLabel) {
      const s = this.st;
      const pct = Number(s.platformCommissionPct) || 0;
      const who = targetLabel ? 'إلى ' + E(targetLabel) : 'لصانع المحتوى';
      const freeBox = s.userGiftInventory.length
        ? `<div class="eco-inv-box"><strong>🎒 هداياك المجانية:</strong><div class="eco-inv-list">${this._freeInventoryHtml('data-gfree')}</div></div>`
        : '';
      const ov = _createOverlay('<div class="dialog" role="dialog" aria-modal="true" aria-label="إرسال هدية">'
        + `<h3>🎁 إرسال هدية ${who}</h3>`
        + `<p class="muted sm">رصيدك: <b dir="ltr">${s.userBalance.toFixed(2)}$</b> · عمولة المنصة: ${pct}%</p>`
        + this._giftsGridHtml('data-gpick')
        + freeBox
        + '<div class="dialog-actions"><button type="button" class="btn" data-gx>إغلاق</button></div></div>');
      if (!ov) return;
      const close = () => ov.remove();
      ov.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } });
      ov.addEventListener('click', (e) => {
        if (e.target === ov || e.target.closest('[data-gx]')) return close();
        const pk = e.target.closest('[data-gpick]');
        if (pk) { close(); return this.openSendGiftConfirm(pk.dataset.gpick, targetLabel); }
        const fr = e.target.closest('[data-gfree]');
        if (fr) {
          const r = this.useFreeGift(+fr.dataset.gfree, targetLabel);
          close();
          if (r.ok) { UI.toast(`🎉 تم إرسال ${r.giftName}`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        }
      });
    },

    openSendGiftConfirm(giftId, targetLabel) {
      const g = this.st.giftsCatalog.find((x) => x.id === giftId);
      if (!g) return;
      const pct = Number(this.st.platformCommissionPct) || 0;
      const { platCut, creatorCut } = this.calcSplit(g.price, pct);
      const ov = _createOverlay('<div class="dialog" role="dialog" aria-modal="true" aria-label="تأكيد إرسال الهدية">'
        + `<h3>${E(g.icon)} إرسال هدية${targetLabel ? ' — ' + E(targetLabel) : ''}</h3>`
        + `<div class="eco-center-lg"><div class="eco-big-ico" aria-hidden="true">${E(g.icon)}</div><strong>${E(g.name)}</strong></div>`
        + '<div class="ctl-card">'
        + `<div class="eco-row-between"><span>القيمة:</span><strong dir="ltr">${Number(g.price).toFixed(2)}$</strong></div>`
        + `<div class="eco-row-between eco-escrow"><span>حصة الصانع (${100 - pct}%):</span><strong dir="ltr">${creatorCut.toFixed(2)}$</strong></div>`
        + `<div class="eco-row-between eco-pos"><span>عمولة المنصة (${pct}%):</span><strong dir="ltr">${platCut.toFixed(2)}$</strong></div>`
        + '</div><div class="dialog-actions"><button type="button" class="btn eco-btn-gold" data-gsend>🎁 إرسال</button><button type="button" class="btn" data-gx>إلغاء</button></div></div>');
      if (!ov) return;
      const close = () => ov.remove();
      ov.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } });
      ov.addEventListener('click', (e) => {
        if (e.target === ov || e.target.closest('[data-gx]')) return close();
        if (e.target.closest('[data-gsend]')) {
          const r = this.sendGift(giftId, targetLabel);
          close();
          if (r.ok) { UI.toast(`🎁 تم إرسال ${r.gift.name}`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        }
      });
    },

    async watchRewardedAd(adId) {
      const ad = this.st.rewardedAds.find((r) => r.id === adId);
      if (!ad) return;
      let src = '';
      if (ad.mediaMode === 'upload' && ad.videoKey) src = await MediaStore.urlFor(ad.videoKey);
      if (!src && (ad.mediaMode === 'upload' || ad.mediaMode === 'url') && okVideoUrl(ad.videoUrl)) src = ad.videoUrl;
      const total = Math.max(3, Number(ad.duration) || 5);
      const mediaEl = src
        ? `<video class="eco-ad-video" src="${E(src)}" controls autoplay playsinline></video>`
        : '<div class="eco-big-ico" aria-hidden="true">📺</div>';
      const ov = _createOverlay('<div class="dialog" role="dialog" aria-modal="true" aria-label="مشاهدة الإعلان">'
        + '<h3>🎬 مشاهدة الإعلان</h3>'
        + `<div class="eco-center-lg"><strong>${E(ad.title)}</strong><p class="muted sm">${E(ad.sponsor)}</p>${mediaEl}`
        + '<div class="eco-progress"><div id="eco-ad-bar" class="eco-progress-fill"></div></div>'
        + `<div id="eco-ad-timer" class="eco-ad-timer">${total} ثوانٍ...</div></div>`
        + '<div class="dialog-actions"><button type="button" class="btn" data-gx>إغلاق</button></div></div>');
      if (!ov) return;
      let elapsed = 0;
      let done = false;
      const timer = setInterval(() => {
        if (!ov.isConnected) { clearInterval(timer); return; }
        elapsed += 0.25;
        const bar = ov.querySelector('#eco-ad-bar');
        const txt = ov.querySelector('#eco-ad-timer');
        if (bar) bar.style.width = Math.min(100, (elapsed / total) * 100) + '%';
        if (txt) {
          const rem = Math.max(0, Math.ceil(total - elapsed));
          txt.textContent = rem > 0 ? `${rem} ثوانٍ...` : '🎉 اكتملت المشاهدة';
        }
        if (elapsed >= total && !done) {
          done = true;
          clearInterval(timer);
          const res = this.grantAdReward(ad.id);
          this.refreshHosts();
          if (res.ok) {
            UI.toast('🎁 مبروك! حصلت على: ' + ad.rewardLabel, 'success', 4500);
            const act = ov.querySelector('.dialog-actions');
            if (act) act.innerHTML = `<span class="badge eco-badge-ok">🎁 ${E(ad.rewardLabel)}</span> <button type="button" class="btn btn-primary" data-gx>تم</button>`;
          }
        }
      }, 250);
      const close = () => { clearInterval(timer); ov.remove(); };
      ov.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } });
      ov.addEventListener('click', (e) => { if (e.target === ov || e.target.closest('[data-gx]')) close(); });
    },

    openRewardAdModal(editId) {
      const item = editId ? this.st.rewardedAds.find((r) => r.id === editId) : null;
      const cur = item || {
        title: '', sponsor: '', mediaMode: 'upload', videoKey: '', videoUrl: '', videoName: '',
        duration: 5, rewardType: 'gift', giftId: (this.st.giftsCatalog[0] && this.st.giftsCatalog[0].id) || 'g-1', amount: 0.25
      };
      const giftOpts = this.st.giftsCatalog.map((g) => `<option value="${E(g.id)}"${cur.giftId === g.id ? ' selected' : ''}>${E(g.icon)} ${E(g.name)} (${Number(g.price).toFixed(2)}$)</option>`).join('');
      const fStat = cur.videoName ? '✅ ' + E(cur.videoName) : '';
      const urlVal = cur.mediaMode === 'url' ? E(cur.videoUrl) : '';
      const ov = _createOverlay('<form class="dialog" role="dialog" aria-modal="true" aria-label="إعلان مكافأة">'
        + `<h3>${editId ? '✏️ تعديل إعلان / فيديو' : '➕ إضافة إعلان / فيديو'}</h3>`
        + `<label class="lbl" for="eco-rad-title">العنوان:</label><input id="eco-rad-title" name="title" class="field" required maxlength="100" value="${E(cur.title)}">`
        + `<label class="lbl" for="eco-rad-spons">المعلن:</label><input id="eco-rad-spons" name="sponsor" class="field" maxlength="80" value="${E(cur.sponsor)}">`
        + '<label class="lbl" for="eco-rad-mode">نوع المحتوى:</label>'
        + `<select id="eco-rad-mode" name="mediaMode" class="field"><option value="upload"${cur.mediaMode === 'upload' ? ' selected' : ''}>🎥 رفع فيديو من الجهاز</option><option value="url"${cur.mediaMode === 'url' ? ' selected' : ''}>🔗 رابط فيديو</option><option value="banner"${cur.mediaMode === 'banner' ? ' selected' : ''}>🖼️ بطاقة إعلان</option></select>`
        + `<div id="eco-rad-up-wrap"${cur.mediaMode === 'upload' ? '' : ' hidden'}><label class="lbl" for="eco-rad-file">ملف الفيديو (يُحفظ في IndexedDB):</label><input id="eco-rad-file" name="file" type="file" class="field" accept="video/mp4,video/webm,video/ogg,video/*"><p class="muted sm" id="eco-rad-fstat">${fStat}</p></div>`
        + `<div id="eco-rad-url-wrap"${cur.mediaMode === 'url' ? '' : ' hidden'}><label class="lbl" for="eco-rad-url">رابط الفيديو (https://):</label><input id="eco-rad-url" name="videoUrl" type="url" class="field" dir="ltr" value="${urlVal}"></div>`
        + `<label class="lbl" for="eco-rad-dur">المدة (بالثواني 3 - 120):</label><input id="eco-rad-dur" name="duration" type="number" class="field" min="3" max="120" dir="ltr" value="${Number(cur.duration) || 5}">`
        + `<label class="lbl" for="eco-rad-rtype">نوع المكافأة:</label><select id="eco-rad-rtype" name="rewardType" class="field"><option value="gift"${cur.rewardType === 'gift' ? ' selected' : ''}>هدية مجانية</option><option value="balance"${cur.rewardType === 'balance' ? ' selected' : ''}>رصيد للمحفظة</option></select>`
        + `<div id="eco-rad-gwrap"${cur.rewardType === 'gift' ? '' : ' hidden'}><label class="lbl" for="eco-rad-gid">الهدية:</label><select id="eco-rad-gid" name="giftId" class="field">${giftOpts}</select></div>`
        + `<div id="eco-rad-awrap"${cur.rewardType === 'balance' ? '' : ' hidden'}><label class="lbl" for="eco-rad-amt">قيمة الرصيد ($):</label><input id="eco-rad-amt" name="amount" type="number" class="field" step="0.05" min="0.05" dir="ltr" value="${Number(cur.amount) || 0.25}"></div>`
        + '<div class="dialog-actions"><button type="submit" class="btn btn-primary">💾 حفظ</button><button type="button" class="btn" data-gx>إلغاء</button></div></form>');
      if (!ov) return;
      const f = ov.querySelector('form');
      let pickedFile = null;
      f.elements.mediaMode.onchange = () => {
        const m = f.elements.mediaMode.value;
        ov.querySelector('#eco-rad-up-wrap').hidden = m !== 'upload';
        ov.querySelector('#eco-rad-url-wrap').hidden = m !== 'url';
      };
      f.elements.rewardType.onchange = () => {
        const t = f.elements.rewardType.value;
        ov.querySelector('#eco-rad-gwrap').hidden = t !== 'gift';
        ov.querySelector('#eco-rad-awrap').hidden = t !== 'balance';
      };
      f.elements.file.onchange = () => {
        const fl = f.elements.file.files && f.elements.file.files[0];
        if (!fl) return;
        pickedFile = fl;
        const st = ov.querySelector('#eco-rad-fstat');
        if (st) st.textContent = '✅ ' + fl.name;
      };
      const close = () => ov.remove();
      ov.addEventListener('keydown', (e) => { if (e.key === 'Escape') { e.stopPropagation(); close(); } });
      ov.addEventListener('click', (e) => { if (e.target === ov || e.target.closest('[data-gx]')) close(); });
      f.onsubmit = async (e) => {
        e.preventDefault();
        const ok = await this.saveRewardAd(editId || null, {
          title: f.elements.title.value, sponsor: f.elements.sponsor.value, mediaMode: f.elements.mediaMode.value,
          videoFile: pickedFile, videoUrl: f.elements.videoUrl.value, duration: f.elements.duration.value,
          rewardType: f.elements.rewardType.value, giftId: f.elements.giftId.value, amount: f.elements.amount.value
        });
        if (!ok) return UI.toast('أدخل عنوان الإعلان', 'warn');
        close();
        UI.toast(MSG_SAVED, 'success');
        this.refreshHosts();
      };
    },

    // ---------- معالجات الأحداث المفوّضة (تعقيد معرفي منخفض) ----------
    _actionMap() {
      return {
        'go-ads': () => { if (window.Community) Community.go('ads'); },
        'toggle-preview': async () => {
          this.st.ownerPreview = !this.st.ownerPreview;
          await this.save();
          UI.toast(this.st.ownerPreview ? '🛡️ فُعّل تبويب المالك للمعاينة في الشريط' : 'تم إخفاء تبويب المعاينة', 'info');
          this.refreshHosts();
        },
        'gift-pick': (ds, tgt) => this.openSendGiftConfirm(ds.id, tgt),
        'free-gift': (ds, tgt) => {
          const r = this.useFreeGift(+ds.idx, tgt);
          if (r.ok) { UI.toast(`🎉 تم إرسال ${r.giftName}`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        },
        'watch-ad': (ds) => this.watchRewardedAd(ds.id),
        'buy-addon': (ds) => {
          const r = this.buyAddon(ds.id);
          if (r.ok) { UI.toast(`🧩 تم شراء "${r.name}"`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        },
        'buy-vip-chan': async (ds) => {
          const ch = this.st.vipChannels.find((c) => c.id === ds.id);
          if (!ch) return;
          if (!(await UI.confirm(`تفعيل "${ch.name}" مقابل ${Number(ch.price).toFixed(2)}$ من المحفظة؟`, { title: '👑 تأكيد الاشتراك', okText: '✅ تأكيد', danger: false }))) return;
          const r = this.buyPlan(`اشتراك ${ch.name}`, ch.price, { channelId: ch.id });
          if (r.ok) { UI.toast(`🎉 تم الاشتراك في ${ch.name}`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        },
        'sel-pm': async (ds) => { this.st.selectedPayMethodId = ds.id; await this.save(); this.refreshHosts(); },
        recharge: (_ds, _tgt, host) => {
          const pkgEl = host.querySelector('#eco-pkg-sel');
          const refEl = host.querySelector('#eco-pin-inp');
          const r = this.redeemRecharge(pkgEl ? pkgEl.value : '', refEl ? refEl.value : '');
          if (!r.ok) return UI.toast(r.error, 'warn', 4500);
          if (refEl) refEl.value = '';
          UI.toast(`✅ تمت إضافة ${r.amount.toFixed(2)}$ إلى المحفظة`, 'success', 4000);
          this.refreshHosts();
        },
        'buy-plan': async (ds) => {
          const nm = ds.name;
          const pr = Number(ds.price) || 0;
          if (!(await UI.confirm(`تفعيل "${nm}" مقابل ${pr.toFixed(2)}$؟`, { title: '👑 تأكيد الاشتراك', okText: '✅ تأكيد', danger: false }))) return;
          const r = this.buyPlan(nm, pr);
          if (r.ok) { UI.toast(`🎉 تم تفعيل ${nm}`, 'success'); this.refreshHosts(); }
          else UI.toast(r.error, 'warn');
        },
        'launch-ad': (_ds, _tgt, host) => {
          const biz = host.querySelector('#eco-ad-biz');
          const txt = host.querySelector('#eco-ad-txt');
          const pkg = host.querySelector('#eco-ad-pkg');
          const reg = host.querySelector('#eco-ad-reg');
          const r = this.launchAd({ business: biz ? biz.value : '', text: txt ? txt.value : '', pkgPrice: pkg ? pkg.value : 0, region: reg ? reg.value : '' });
          if (!r.ok) return UI.toast(r.error, 'warn');
          if (biz) biz.value = '';
          if (txt) txt.value = '';
          UI.toast('🚀 تم إطلاق الحملة الإعلانية', 'success');
          this.refreshHosts();
        },
        'owner-sub': async (ds, _tgt, host) => { this.st.ownerSub = ds.sub; await this.save(); this.renderOwnerDashboard(host); },
        'gen-batch': (_ds, _tgt, host) => {
          const pkgEl = host.querySelector('#eco-batch-pkg');
          const qtyEl = host.querySelector('#eco-batch-qty');
          const r = this.generateVoucherBatch(pkgEl ? pkgEl.value : '', qtyEl ? qtyEl.value : 1);
          if (!r.ok) return UI.toast(r.error, 'warn');
          UI.toast(`🎟️ تم إنتاج ${r.created.length} كرت`, 'success');
          this.refreshHosts();
        },
        'copy-vouchers': async () => {
          const txt = this.st.generatedVoucherCards.map((v) => `${v.pkgName} (${Number(v.price).toFixed(2)}$) | ${v.pin} | ${v.ref}`).join('\n');
          try { if (navigator.clipboard) await navigator.clipboard.writeText(txt); } catch (_) { /* عرض مربع النسخ كبديل */ }
          await UI.dialog({ title: '📋 نسخ الكروت', okText: 'تم', hideCancel: true, fields: [{ id: 'c', type: 'textarea', rows: 8, mono: true, value: txt }] });
        },
        'print-vouchers': () => this.printVouchers(),
        'pkg-modal': (ds) => this._openPkgDialog(ds.id),
        'pkg-del': (ds) => { this.delCardPkg(ds.id); this.refreshHosts(); },
        'geo-modal': (ds) => this._openGeoDialog(ds.id),
        'geo-del': (ds) => { this.delGeo(ds.id); this.refreshHosts(); },
        'comm-save': (_ds, _tgt, host) => {
          const inp = host.querySelector('#eco-comm-inp');
          if (inp && this.setCommission(inp.value)) { UI.toast(`✅ النسبة: ${this.st.platformCommissionPct}%`, 'success'); this.refreshHosts(); }
          else UI.toast('أدخل نسبة بين 0 و 100', 'warn');
        },
        'comm-zero': () => { this.setCommission(0); UI.toast('✅ النسبة: 0%', 'success'); this.refreshHosts(); },
        'gift-modal': (ds) => this._openGiftDialog(ds.id),
        'gift-del': (ds) => { this.delGift(ds.id); this.refreshHosts(); },
        'pay-modal': (ds) => this._openPayDialog(ds.id),
        'pay-del': (ds) => { this.delPayment(ds.id); this.refreshHosts(); },
        'rad-modal': (ds) => this.openRewardAdModal(ds.id || null),
        'rad-del': async (ds) => { await this.delRewardAd(ds.id); UI.toast('🗑️ تم الحذف', 'info'); this.refreshHosts(); },
        'ledger-clear': () => { this.clearLedger(); UI.toast('🗑️ تم مسح السجل', 'info'); this.refreshHosts(); }
      };
    },

    async _openPkgDialog(id) {
      const item = id ? this.st.cardPackages.find((c) => c.id === id) : { name: '', price: 1.00, size: '100', duration: '30' };
      const v = await UI.dialog({
        title: id ? '✏️ تعديل الباقة أو الكرت' : '➕ إنشاء باقة أو كرت',
        okText: '💾 حفظ',
        fields: [
          { id: 'name', label: 'اسم الباقة أو الكرت', value: item.name, required: true, maxlength: 60 },
          { id: 'price', label: LBL_PRICE, type: 'number', value: String(item.price), required: true },
          { id: 'size', label: 'النقاط / الرصيد', type: 'number', value: this.extractNumericField(item.size, '100'), required: true },
          { id: 'duration', label: 'مدة الصلاحية (بالأيام)', type: 'number', value: this.extractNumericField(item.duration, '30'), required: true }
        ]
      });
      if (v && this.saveCardPkg(id || null, v)) { UI.toast(MSG_SAVED, 'success'); this.refreshHosts(); }
    },

    async _openGeoDialog(id) {
      const item = id ? this.st.geoTargets.find((g) => g.id === id) : { name: '', type: 'محافظة', note: '' };
      const v = await UI.dialog({
        title: id ? '✏️ تعديل جهة استهداف' : '➕ إضافة جهة استهداف',
        okText: '💾 حفظ',
        fields: [
          { id: 'name', label: 'الجهة / المنطقة / المنصة / الإضافة', value: item.name, required: true, maxlength: 100 },
          { id: 'type', label: 'التصنيف', value: item.type, maxlength: 40 },
          { id: 'note', label: 'ملاحظات', value: item.note, maxlength: 120 }
        ]
      });
      if (v && this.saveGeo(id || null, v)) { UI.toast(MSG_SAVED, 'success'); this.refreshHosts(); }
    },

    async _openGiftDialog(id) {
      const item = id ? this.st.giftsCatalog.find((g) => g.id === id) : { icon: '🎁', name: '', price: 1.00 };
      const v = await UI.dialog({
        title: id ? '✏️ تعديل هدية' : '➕ إضافة هدية',
        okText: '💾 حفظ',
        fields: [
          { id: 'icon', label: 'الرمز (إيموجي)', value: item.icon, maxlength: 8 },
          { id: 'name', label: 'الاسم', value: item.name, required: true, maxlength: 50 },
          { id: 'price', label: LBL_PRICE, type: 'number', value: String(item.price), required: true }
        ]
      });
      if (v && this.saveGift(id || null, v)) { UI.toast(MSG_SAVED, 'success'); this.refreshHosts(); }
    },

    async _openPayDialog(id) {
      const item = id ? this.st.paymentMethods.find((p) => p.id === id) : { icon: '💳', name: '', type: 'محفظة إلكترونية', account: '' };
      const v = await UI.dialog({
        title: id ? '✏️ تعديل وسيلة دفع' : '➕ إضافة وسيلة دفع',
        okText: '💾 حفظ',
        fields: [
          { id: 'icon', label: 'الأيقونة', value: item.icon, maxlength: 8 },
          { id: 'name', label: 'الاسم', value: item.name, required: true, maxlength: 60 },
          { id: 'type', label: 'النوع', value: item.type, maxlength: 40 },
          { id: 'account', label: 'بيانات الحساب / التعليمات', type: 'textarea', rows: 2, value: item.account, required: true, maxlength: 200 }
        ]
      });
      if (v && this.savePayment(id || null, v)) { UI.toast(MSG_SAVED, 'success'); this.refreshHosts(); }
    },

    bindEvents(host, targetLabel = '') {
      if (host._ecoBound) { host._ecoTarget = targetLabel; return; }
      host._ecoBound = 1;
      host._ecoTarget = targetLabel;
      const actions = this._actionMap();
      host.addEventListener('change', (e) => {
        const selCols = e.target.closest('[data-eco-cols]');
        if (!selCols) return;
        this.st.sheetCols = selCols.value === '3' ? 3 : 4;
        this.save();
        const g = host.querySelector('#eco-vouchers-grid');
        if (g) g.classList.toggle('cols-4', this.st.sheetCols === 4);
      });
      host.addEventListener('click', (e) => {
        const b = e.target.closest('[data-eco]');
        if (!b) return;
        const fn = actions[b.dataset.eco];
        if (fn) fn(b.dataset, host._ecoTarget || '', host);
      });
    }
  };

  window.Commerce = Commerce;
})();
