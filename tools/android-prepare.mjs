// يجهّز مشروع أندرويد (Capacitor) للبناء، سواء في GitHub Actions أو محلياً (Android Studio):
//   node tools/android-prepare.mjs www      ← ينسخ ملفات الموقع إلى native/www
//   node tools/android-prepare.mjs patch    ← بعد «npx cap add android»: يضيف الأذونات ويضبط رقم الإصدار (ورقم البناء: BUILD_NUMBER)
import fs from 'node:fs'; import path from 'node:path';
const root = process.env.ALAISAI_PREPARE_ROOT ? path.resolve(process.env.ALAISAI_PREPARE_ROOT) : path.resolve(path.dirname(new URL(import.meta.url).pathname), '..'), nat = path.join(root, 'native'), mode = process.argv[2] || 'www';
const ver = (/APP_VERSION = '([\d.]+)'/.exec(fs.readFileSync(path.join(root, 'src/version.js'), 'utf8')) || [])[1] || '1.0.0';
const ORIGIN_REPO = 'bakil309275-cell/Alaisai_OS_Pro';
function isNewRepo() {
  const r = (process.env.GITHUB_REPOSITORY || '').trim();
  return !!(r && r.toLowerCase() !== ORIGIN_REPO.toLowerCase());
}
function deriveRemote() {
  const ex = (process.env.NATIVE_REMOTE || '').trim();
  if (/^https?:\/\/\S+/.test(ex)) return ex.replace(/\/?$/, '/');
  const m = /^([^/]+)\/([^/]+)$/.exec((process.env.GITHUB_REPOSITORY || '').trim());
  return m ? `https://${m[1].toLowerCase()}.github.io/${m[2]}/` : '';
}
function wantSideBySide() {
  const raw = (process.env.SIDE_BY_SIDE || 'auto').trim().toLowerCase();
  if (raw === '1' || raw === 'true' || raw === 'yes') return true;
  if (raw === '0' || raw === 'false' || raw === 'no') return false;
  return isNewRepo();
}
// الأذونات الكاملة التي يحتاجها التطبيق، تُمنح للمستخدم عند أول تشغيل (انظر src/native-perms.js)
const PERMS = ['INTERNET', 'ACCESS_NETWORK_STATE', 'POST_NOTIFICATIONS', 'RECORD_AUDIO', 'MODIFY_AUDIO_SETTINGS', 'CAMERA', 'VIBRATE', 'WAKE_LOCK']
const LEGACY = ['READ_EXTERNAL_STORAGE', 'WRITE_EXTERNAL_STORAGE']   // للمجلد على الهاتف في أندرويد 9 وأقدم فقط (maxSdkVersion=28);

// نشاط أندرويد الرئيسي: يدخل نمط «صورة داخل صورة» عند الخروج من التطبيق إن كان فيديو بصوت قيد التشغيل (تبلغه الصفحة عبر AlaisaiPip.set)
function mainActivity(pkg) {
  return `package ${pkg};

import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Rational;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import androidx.core.content.ContextCompat;
import com.getcapacitor.BridgeActivity;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends BridgeActivity {
  private static final String PIP_ACT = "${pkg}.PIP_ACTION";
  private volatile boolean wantPip = false;
  private volatile int pipW = 16;
  private volatile int pipH = 9;
  private BroadcastReceiver pipRx = null;

  public class PipBridge {
    @JavascriptInterface
    public int api() { return 2; }

    @JavascriptInterface
    public void set(boolean on, int w, int h) {
      wantPip = on;
      if (w > 0 && h > 0) { pipW = w; pipH = h; }
    }
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    WebView wv = getBridge().getWebView();
    if (wv != null) wv.addJavascriptInterface(new PipBridge(), "AlaisaiPip");
  }

  private PictureInPictureParams pipParams() {
    int w = Math.max(1, pipW);
    int h = Math.max(1, pipH);
    double r = (double) w / (double) h;
    if (r > 2.39) { w = 239; h = 100; } else if (r < 0.42) { w = 42; h = 100; }
    boolean rtl = getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
      || TextUtils.getLayoutDirectionFromLocale(Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL;
    ArrayList<RemoteAction> acts = new ArrayList<>();
    // في العربي (RTL) يظهر السابق على اليمين والتالي على اليسار: السهم يشير للخارج في كل اتجاه
    acts.add(pipAction("prev", pipIcon(rtl), "السابق", 1));
    acts.add(pipAction("next", pipIcon(!rtl), "التالي", 2));
    return new PictureInPictureParams.Builder().setAspectRatio(new Rational(w, h)).setActions(acts).build();
  }

  private Icon pipIcon(boolean pointRight) {
    final int s = 72;
    Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bmp);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setColor(Color.WHITE);
    p.setStyle(Paint.Style.FILL);
    Path tri = new Path();
    if (pointRight) {
      tri.moveTo(18f, 18f);
      tri.lineTo(46f, 36f);
      tri.lineTo(18f, 54f);
      tri.close();
      c.drawPath(tri, p);
      c.drawRect(50f, 18f, 56f, 54f, p);
    } else {
      c.drawRect(16f, 18f, 22f, 54f, p);
      tri.moveTo(54f, 18f);
      tri.lineTo(26f, 36f);
      tri.lineTo(54f, 54f);
      tri.close();
      c.drawPath(tri, p);
    }
    return Icon.createWithBitmap(bmp);
  }

  private RemoteAction pipAction(String d, Icon icon, String title, int code) {
    Intent it = new Intent(PIP_ACT).setPackage(getPackageName()).putExtra("d", d);
    PendingIntent pi = PendingIntent.getBroadcast(this, code, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    return new RemoteAction(icon, title, title, pi);
  }

  @Override
  public void onUserLeaveHint() {
    super.onUserLeaveHint();
    if (!wantPip || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
    try {
      enterPictureInPictureMode(pipParams());
    } catch (Exception ignored) {
      // الجهاز لا يدعم النافذة العائمة: يبقى السلوك المعتاد
    }
  }

  @Override
  public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
    if (isInPictureInPictureMode) {
      if (pipRx == null) {
        pipRx = new BroadcastReceiver() {
          @Override
          public void onReceive(Context ctx, Intent intent) {
            String d = intent.getStringExtra("d");
            WebView w = getBridge().getWebView();
            if (d != null && w != null) w.evaluateJavascript("window.dispatchEvent(new CustomEvent('alaisai-pip-act',{detail:'" + ("next".equals(d) ? "next" : "prev") + "'}))", null);
          }
        };
        ContextCompat.registerReceiver(this, pipRx, new IntentFilter(PIP_ACT), ContextCompat.RECEIVER_NOT_EXPORTED);
      }
    } else if (pipRx != null) {
      try { unregisterReceiver(pipRx); } catch (Exception ignored) { /* غير مسجَّل */ }
      pipRx = null;
    }
    WebView wv = getBridge().getWebView();
    if (wv != null) wv.evaluateJavascript("window.dispatchEvent(new CustomEvent('alaisai-pip',{detail:" + isInPictureInPictureMode + "}))", null);
  }

  @Override
  public void onDestroy() {
    if (pipRx != null) {
      try { unregisterReceiver(pipRx); } catch (Exception ignored) { /* غير مسجَّل */ }
      pipRx = null;
    }
    super.onDestroy();
  }
}
`;
}

if (mode === 'www') {
  const www = path.join(nat, 'www'); fs.rmSync(www, { recursive: true, force: true }); fs.mkdirSync(www, { recursive: true });
  for (const f of ['index.html', '404.html', 'privacy.html', 'terms.html', 'manifest.json', 'sw.js', 'favicon.ico', 'release-manifest.json', 'assets', 'src', 'claude', 'catalog', 'control', 'addons', 'promo', 'store']) { const s = path.join(root, f); if (fs.existsSync(s)) fs.cpSync(s, path.join(www, f), { recursive: true }); }
  const idx = path.join(www, 'index.html');
  if (!fs.existsSync(idx)) { console.error('✗ index.html مفقود'); process.exit(1); }
  const remoteUrl = deriveRemote();
  if (remoteUrl) {
    const safeUrl = remoteUrl.replace(/["<>]/g, '');
    let html = fs.readFileSync(idx, 'utf8').replace(/\s*<meta\s+name="alaisai-native-remote"[^>]*>/gi, '');
    html = html.replace(/<\/head>/i, `    <meta name="alaisai-native-remote" content="${safeUrl}">\n</head>`);
    fs.writeFileSync(idx, html);
    const swp = path.join(www, 'sw.js');
    if (fs.existsSync(swp)) {
      let sws = fs.readFileSync(swp, 'utf8');
      sws = sws.replace(/const REMOTE = 'https:\/\/[^']*';/, `const REMOTE = '${safeUrl}';`);
      fs.writeFileSync(swp, sws);
    }
    console.log('✓ مصدر تحديثات أندرويد (OTA): ' + safeUrl);
  }
  const cfgPath = path.join(nat, 'capacitor.config.json');
  if (wantSideBySide() && fs.existsSync(cfgPath)) {
    const cfg = JSON.parse(fs.readFileSync(cfgPath, 'utf8'));
    const nextId = (process.env.ANDROID_APP_ID || '').trim() || 'io.github.bakil309275.alaisai.studio';
    const nextName = (process.env.ANDROID_APP_NAME || '').trim() || 'العيسائي برو (AI Studio)';
    if (/^[a-z][\w]*(\.[a-z][\w]*)+$/.test(nextId)) cfg.appId = nextId;
    cfg.appName = nextName;
    fs.writeFileSync(cfgPath, JSON.stringify(cfg, null, 2) + '\n');
    console.log('✓ تثبيت جانبي مستقل للأندرويد: ' + cfg.appName + ' (' + cfg.appId + ')');
  }
  console.log('✓ نُسخت ملفات الموقع إلى native/www (الإصدار ' + ver + ')');
} else if (mode === 'patch') {
  const mf = path.join(nat, 'android/app/src/main/AndroidManifest.xml'), gr = path.join(nat, 'android/app/build.gradle');
  if (!fs.existsSync(mf)) { console.error('✗ شغّل «npx cap add android» داخل native أولاً'); process.exit(1); }
  let x = fs.readFileSync(mf, 'utf8'), add = '';
  for (const p of PERMS) if (!x.includes('android.permission.' + p + '"')) add += `    <uses-permission android:name="android.permission.${p}" />\n`;
  for (const p of LEGACY) if (!x.includes('android.permission.' + p + '"')) add += `    <uses-permission android:name="android.permission.${p}" android:maxSdkVersion="28" />\n`;
  for (const f of ['camera', 'microphone']) if (!x.includes('android.hardware.' + f)) add += `    <uses-feature android:name="android.hardware.${f}" android:required="false" />\n`;
  if (add) x = x.replace(/<application/, add + '    <application');
  // نافذة الفيديو العائمة (صورة داخل صورة): يُسمح بها في النشاط الرئيسي مع إبقاء تغيّرات الحجم تُعالَج دون إعادة إنشائه
  x = x.replace(/<activity\b[^>]*>/, (tag) => {
    if (!tag.includes('supportsPictureInPicture')) tag = tag.replace(/<activity\b/, '<activity android:supportsPictureInPicture="true"');
    return tag.replace(/android:configChanges="([^"]*)"/, (m, v) => { const l = v.split('|'); for (const t of ['screenSize', 'smallestScreenSize', 'screenLayout', 'orientation']) if (!l.includes(t)) l.push(t); return 'android:configChanges="' + l.join('|') + '"'; });
  });
  fs.writeFileSync(mf, x);
  const cfg = JSON.parse(fs.readFileSync(path.join(nat, 'capacitor.config.json'), 'utf8')), pkg = String(cfg.appId || ''), jd = path.join(nat, 'android/app/src/main/java', ...pkg.split('.'));
  if (/^[a-z][\w]*(\.[a-z][\w]*)+$/.test(pkg) && fs.existsSync(jd)) { fs.writeFileSync(path.join(jd, 'MainActivity.java'), mainActivity(pkg)); console.log('✓ MainActivity: دعم النافذة العائمة للفيديو'); }
  let g = fs.readFileSync(gr, 'utf8'); const vc = process.env.BUILD_NUMBER || String(Math.floor(Date.now() / 60000));
  g = g.replace(/versionCode \d+/, 'versionCode ' + vc).replace(/versionName "[^"]*"/, 'versionName "' + ver + '"'); fs.writeFileSync(gr, g);
  console.log('✓ أُضيفت الأذونات (' + (add.match(/uses-permission/g) || []).length + ' جديد) وضُبط الإصدار ' + ver + ' (' + vc + ')');
} else { console.error('استعمل: www أو patch'); process.exit(1); }
