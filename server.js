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
