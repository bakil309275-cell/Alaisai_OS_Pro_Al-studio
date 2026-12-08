import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const app = express();
const PORT = Number(process.env.PORT) || 3000;
const HOST = '0.0.0.0';
const ZIP_PATH = '/__alaisai_project.zip';
const GITHUB_ZIP_PATH = '/__alaisai_github.zip';
const GITHUB_WF_FILES = new Set(['android-apk.yml', 'pages.yml', 'ci.yml', 'channel-prune.yml']);
const SKIP_DIRS = new Set(['node_modules', '.git', '_site', 'relay-out', '__pycache__']);
const SKIP_PREFIXES = ['native/www', 'native/android', 'native/out', 'tools/sectors/out'];

function collectFiles(dir, relBase = '', rootReal = fs.realpathSync(__dirname), out = []) {
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const rel = relBase ? `${relBase}/${ent.name}` : ent.name;
    if (ent.name === '.DS_Store' || ent.name.endsWith('.log') || ent.name.endsWith('.pyc')) continue;
    if (SKIP_PREFIXES.some((p) => rel === p || rel.startsWith(p + '/'))) continue;
    const full = path.join(dir, ent.name);
    const st = fs.lstatSync(full);
    if (st.isSymbolicLink()) continue;
    const real = fs.realpathSync(full);
    if (!real.startsWith(rootReal + path.sep) && real !== rootReal) continue;
    if (ent.isDirectory()) {
      if (SKIP_DIRS.has(ent.name)) continue;
      collectFiles(full, rel, rootReal, out);
    } else if (st.isFile()) {
      out.push({ rel, full });
    }
  }
  return out;
}

function buildZip(files) {
  const localParts = [];
  const centralParts = [];
  let offset = 0;
  for (const f of files) {
    const nameBuf = Buffer.from(f.rel, 'utf8');
    const raw = fs.readFileSync(f.full);
    const crc = zlib.crc32(raw) >>> 0;
    const def = zlib.deflateRawSync(raw);
    const useDef = def.length < raw.length;
    const method = useDef ? 8 : 0;
    const data = useDef ? def : raw;

    const lh = Buffer.alloc(30);
    lh.writeUInt32LE(0x04034b50, 0);
    lh.writeUInt16LE(20, 4);
    lh.writeUInt16LE(0x0800, 6);
    lh.writeUInt16LE(method, 8);
    lh.writeUInt16LE(0, 10);
    lh.writeUInt16LE(0x5421, 12);
    lh.writeUInt32LE(crc, 14);
    lh.writeUInt32LE(data.length, 18);
    lh.writeUInt32LE(raw.length, 22);
    lh.writeUInt16LE(nameBuf.length, 26);
    lh.writeUInt16LE(0, 28);
    localParts.push(lh, nameBuf, data);

    const ch = Buffer.alloc(46);
    ch.writeUInt32LE(0x02014b50, 0);
    ch.writeUInt16LE(20, 4);
    ch.writeUInt16LE(20, 6);
    ch.writeUInt16LE(0x0800, 8);
    ch.writeUInt16LE(method, 10);
    ch.writeUInt16LE(0, 12);
    ch.writeUInt16LE(0x5421, 14);
    ch.writeUInt32LE(crc, 16);
    ch.writeUInt32LE(data.length, 20);
    ch.writeUInt32LE(raw.length, 24);
    ch.writeUInt16LE(nameBuf.length, 28);
    ch.writeUInt16LE(0, 30);
    ch.writeUInt16LE(0, 32);
    ch.writeUInt16LE(0, 34);
    ch.writeUInt16LE(0, 36);
    ch.writeUInt32LE(0, 38);
    ch.writeUInt32LE(offset, 42);
    centralParts.push(ch, nameBuf);

    offset += lh.length + nameBuf.length + data.length;
  }
  const cd = Buffer.concat(centralParts);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(0, 4);
  eocd.writeUInt16LE(0, 6);
  eocd.writeUInt16LE(files.length, 8);
  eocd.writeUInt16LE(files.length, 10);
  eocd.writeUInt32LE(cd.length, 12);
  eocd.writeUInt32LE(offset, 16);
  eocd.writeUInt16LE(0, 20);
  return Buffer.concat([...localParts, cd, eocd]);
}

app.disable('x-powered-by');

app.get(['/', '/index.html'], (req, res) => {
  const html = fs.readFileSync(path.join(__dirname, 'index.html'), 'utf8')
    .replace(/<\/head>/i, `    <meta name="alaisai-project-zip" content="${ZIP_PATH}">\n    <meta name="alaisai-github-zip" content="${GITHUB_ZIP_PATH}">\n</head>`);
  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.send(html);
});

app.get(ZIP_PATH, (req, res) => {
  const zip = buildZip(collectFiles(__dirname));
  res.setHeader('Content-Type', 'application/zip');
  res.setHeader('Content-Disposition', 'attachment; filename="Alaisai_OS_Pro_Al-studio.zip"');
  res.setHeader('Cache-Control', 'no-store');
  res.send(zip);
});

app.get(GITHUB_ZIP_PATH, (req, res) => {
  const zip = buildZip(collectFiles(path.join(__dirname, '.github'), '.github'));
  res.setHeader('Content-Type', 'application/zip');
  res.setHeader('Content-Disposition', 'attachment; filename="alaisai-github-folder.zip"');
  res.setHeader('Cache-Control', 'no-store');
  res.send(zip);
});

app.get('/__github_workflows/:name', (req, res) => {
  const name = String(req.params.name || '');
  if (!GITHUB_WF_FILES.has(name)) return res.status(404).end();
  res.setHeader('Content-Type', 'text/yaml; charset=utf-8');
  res.setHeader('Content-Disposition', `attachment; filename="${name}"`);
  res.setHeader('Cache-Control', 'no-store');
  res.send(fs.readFileSync(path.join(__dirname, '.github', 'workflows', name)));
});

app.use('/.well-known', express.static(path.join(__dirname, '.well-known')));
app.use(express.static(__dirname, {
  dotfiles: 'ignore',
  index: 'index.html',
}));

app.use((req, res) => {
  res.status(404).sendFile(path.join(__dirname, '404.html'));
});

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  app.listen(PORT, HOST, () => {
    console.log(`Alaisai OS Pro server listening on http://${HOST}:${PORT}`);
  });
}

export { collectFiles, buildZip };
