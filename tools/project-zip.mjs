// حزم ملفات المشروع مضغوطة (ZIP) باستعمال وحدات Node الأساسية فقط (دون express أو أي اعتماديات خارجية)
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const SKIP_DIRS = new Set(['node_modules', '.git', '_site', 'relay-out', '__pycache__', '.playwright-cli', '.pytest_cache']);
const SKIP_PREFIXES = ['native/www', 'native/android', 'native/out', 'tools/sectors/out', 'public/assets/aistudio'];

export function collectFiles(dir, relBase = '', rootReal = fs.realpathSync(dir), out = []) {
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const rel = relBase ? `${relBase}/${ent.name}` : ent.name;
    if (ent.name === '.DS_Store' || ent.name === 'bun.lock' || ent.name.endsWith('.log') || ent.name.endsWith('.pyc')) continue;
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

export function buildZip(files) {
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
