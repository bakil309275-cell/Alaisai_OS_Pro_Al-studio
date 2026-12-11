import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { collectFiles, buildZip } from './tools/project-zip.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const app = express();
const PORT = Number(process.env.PORT) || 3000;
const HOST = '0.0.0.0';
const ZIP_PATH = '/__alaisai_project.zip';
const GITHUB_ZIP_PATH = '/__alaisai_github.zip';
const GITHUB_WF_ENTRIES = Object.freeze([
  ['android-apk.yml', path.join(__dirname, '.github', 'workflows', 'android-apk.yml')],
  ['pages.yml', path.join(__dirname, '.github', 'workflows', 'pages.yml')],
  ['ci.yml', path.join(__dirname, '.github', 'workflows', 'ci.yml')],
  ['channel-prune.yml', path.join(__dirname, '.github', 'workflows', 'channel-prune.yml')],
]);

app.disable('x-powered-by');

app.get(['/', '/index.html'], (req, res) => {
  const stamp = Date.now();
  const html = fs.readFileSync(path.join(__dirname, 'index.html'), 'utf8')
    .replace(/<\/head>/i, `    <meta name="alaisai-project-zip" content="${ZIP_PATH}?v=${stamp}">\n    <meta name="alaisai-github-zip" content="${GITHUB_ZIP_PATH}?v=${stamp}">\n</head>`);
  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.setHeader('Cache-Control', 'no-store');
  res.send(html);
});

let zipCache = { key: '', buf: null, at: 0 };

function getProjectZip(v) {
  const key = String(v || '');
  const now = Date.now();
  if (zipCache.buf && key && zipCache.key === key && now - zipCache.at < 60000) return zipCache.buf;
  const buf = buildZip(collectFiles(__dirname));
  zipCache = { key, buf, at: now };
  return buf;
}

function sendZip(req, res, zip, filename) {
  res.setHeader('Content-Type', 'application/zip');
  res.setHeader('Content-Disposition', `attachment; filename="${filename}"`);
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Accept-Ranges', 'bytes');
  const total = zip.length;
  const range = req.headers.range;
  if (range) {
    const m = /^bytes=(\d+)-(\d*)$/.exec(String(range));
    const start = m ? Number(m[1]) : -1;
    const end = m && m[2] ? Math.min(total - 1, Number(m[2])) : total - 1;
    if (!m || start < 0 || start >= total || end < start) {
      res.setHeader('Content-Range', `bytes */${total}`);
      return res.status(416).end();
    }
    res.status(206);
    res.setHeader('Content-Range', `bytes ${start}-${end}/${total}`);
    res.setHeader('Content-Length', String(end - start + 1));
    return req.method === 'HEAD' ? res.end() : res.send(zip.subarray(start, end + 1));
  }
  res.setHeader('Content-Length', String(total));
  return req.method === 'HEAD' ? res.end() : res.send(zip);
}

app.get(ZIP_PATH, (req, res) => {
  sendZip(req, res, getProjectZip(req.query.v), 'Alaisai_OS_Pro_Al-studio.zip');
});

app.get(GITHUB_ZIP_PATH, (req, res) => {
  sendZip(req, res, buildZip(collectFiles(path.join(__dirname, '.github'), '.github')), 'alaisai-github-folder.zip');
});

app.get('/__github_workflows/:name', (req, res) => {
  const raw = String(req.params.name || '');
  const match = GITHUB_WF_ENTRIES.find(([key]) => key === raw);
  if (!match) return res.status(404).end();
  const [safeName, filePath] = match;
  res.setHeader('Content-Type', 'text/yaml; charset=utf-8');
  res.setHeader('Content-Disposition', `attachment; filename="${safeName}"`);
  res.setHeader('Cache-Control', 'no-store');
  res.send(fs.readFileSync(filePath));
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
