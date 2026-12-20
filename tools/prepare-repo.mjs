// يضبط جميع روابط المستودع وعناوين Pages/OTA لاسم مستودع مخصّص (افتراضياً: bakil309275-cell/Alaisai_OS_Pro_Al-studio)
// الاستعمال: node tools/prepare-repo.mjs [owner/repo]
import fs from 'node:fs';
import path from 'node:path';

const target = (process.argv[2] || 'bakil309275-cell/Alaisai_OS_Pro_Al-studio').trim();
const m = /^([A-Za-z0-9_.-]+)\/([A-Za-z0-9_.-]+)$/.exec(target);
if (!m) {
  console.error('✗ صيغة غير صالحة. استعمل: node tools/prepare-repo.mjs owner/repo');
  process.exit(1);
}
const [, owner, repo] = m;
const ownerLower = owner.toLowerCase();
const pagesUrl = `https://${ownerLower}.github.io/${repo}/`;
const ghUrl = `https://github.com/${owner}/${repo}`;

const FILES = [
  'index.html', 'privacy.html', 'terms.html', 'delete-account.html', '404.html', 'robots.txt', 'sitemap.xml',
  'src/native-update.js', 'src/control.js', 'src/gitflash.js', 'src/main.js',
  'sw.js', 'tools/worker/worker.js', 'tests/e2e17.py',
];

let changed = 0;
for (const rel of FILES) {
  if (!fs.existsSync(rel)) continue;
  let src = fs.readFileSync(rel, 'utf8');
  const before = src;
  src = src
    .replace(/https:\/\/[a-z0-9-]+\.github\.io\/Alaisai_OS_Pro(?:_Al-studio)?\//gi, pagesUrl)
    .replace(/https:\/\/github\.com\/[A-Za-z0-9_.-]+\/Alaisai_OS_Pro(?:_Al-studio)?/gi, ghUrl)
    .replace(/https:\/\/cdn\.jsdelivr\.net\/gh\/[A-Za-z0-9_.-]+\/Alaisai_OS_Pro(?:_Al-studio)?@/gi, `https://cdn.jsdelivr.net/gh/${owner}/${repo}@`)
    .replace(/https:\/\/raw\.githubusercontent\.com\/[A-Za-z0-9_.-]+\/Alaisai_OS_Pro(?:_Al-studio)?\//gi, `https://raw.githubusercontent.com/${owner}/${repo}/`)
    .replace(/(owner:\s*')[^']*(')/g, `$1${owner}$2`)
    .replace(/(repo:\s*')Alaisai_OS_Pro(?:_Al-studio)?(')/g, `$1${repo}$2`)
    .replace(/(cfg\.repo \|\| sc\.repo \|\| ')Alaisai_OS_Pro(?:_Al-studio)?(')/g, `$1${repo}$2`)
    .replace(/(cfg\.owner \|\| sc\.owner \|\| ')[^']*(')/g, `$1${owner}$2`);
  if (src !== before) {
    fs.writeFileSync(rel, src);
    changed++;
  }
}

const root = path.resolve('.');
console.log(`✓ تم ضبط ${changed} ملفات على ${owner}/${repo} (${pagesUrl}) في ${root}`);
