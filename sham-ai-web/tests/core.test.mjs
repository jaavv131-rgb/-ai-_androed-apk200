import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

test('catalogs.json has exact counts matching Android app and unique IDs', () => {
  const cat = JSON.parse(fs.readFileSync(path.join(root, 'src/data/catalogs.json'), 'utf8'));
  assert.equal(cat.effects.length, 301);
  assert.equal(new Set(cat.effects.map((e) => e.id)).size, 301);
  assert.equal(cat.effectCategories.length, 20);
  assert.equal(cat.effectThemes.length, 30);
  assert.equal(cat.textTemplates.length, 100);
  assert.equal(new Set(cat.textTemplates.map((t) => t.id)).size, 100);
  assert.equal(cat.textCategories.length, 20);
  assert.equal(cat.fonts.length, 28);
  assert.equal(cat.fontCategories.length, 11);

  for (const f of cat.fonts) {
    assert.ok(fs.existsSync(path.join(root, 'public/fonts', f.file)), `Missing font ${f.file}`);
  }
});

test('original Sham AI visual assets exist in public/assets', () => {
  for (const name of [
    'sham-logo.jpg',
    'sham-hero.jpg',
    'support-qr.jpg',
    'icon-192.png',
    'icon-round.png',
    'preview-front.jpg',
    'preview-back.jpg',
  ]) {
    const p = path.join(root, 'public/assets', name);
    assert.ok(fs.existsSync(p) && fs.statSync(p).size > 0, `Missing asset ${name}`);
  }
});

test('releases/latest.json ships NO fake APK URL', () => {
  const rel = JSON.parse(fs.readFileSync(path.join(root, 'public/releases/latest.json'), 'utf8'));
  assert.equal(rel.apkUrl, null);
  assert.equal(rel.packageName, 'com.aistudio.shamai.vxkqmr');
});

test('.env.example contains zero hardcoded secrets', () => {
  const env = fs.readFileSync(path.join(root, '.env.example'), 'utf8');
  assert.equal(/AIzaSy|sk-[a-zA-Z0-9]{10,}|PRIVATE KEY/.test(env), false);
  assert.match(env, /^VITE_FIREBASE_API_KEY=$/m);
  assert.match(env, /^VITE_FIREBASE_APP_ID=$/m);
});

test('keyframes math & cubic-bezier & speed curve clamp', async () => {
  const mod = await import('../src/lib/keyframes.ts');
  const kfs = [
    { id: '1', timeMs: 0, x: 0, y: 0, scale: 1, rotation: 0, opacity: 1, easing: 'LINEAR', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
    { id: '2', timeMs: 1000, x: 0.5, y: -0.5, scale: 2, rotation: 90, opacity: 0.5, easing: 'LINEAR', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
  ];
  const mid = mod.evaluateKeyframes(kfs, 500);
  assert.ok(Math.abs(mid.scale - 1.5) < 1e-6);
  assert.ok(Math.abs(mid.rotation - 45) < 1e-6);
  assert.equal(mod.solveCubicBezier(0, 0.25, 0.1, 0.25, 1), 0);
  assert.equal(mod.solveCubicBezier(1, 0.25, 0.1, 0.25, 1), 1);
  assert.equal(mod.sampleSpeedAt([], 250, 0.5), 100);
  assert.equal(mod.sampleSpeedAt([], 0.01, 0.5), 0.1);
});

test('editAiParser handles Arabic and English commands', async () => {
  const mod = await import('../src/lib/editAiParser.ts');
  const ar = mod.parseEditAiCommand('أضف نص "أهلاً بكم" واجعل السرعة 0.5x وأضف مؤثر نيون 9:16');
  assert.ok(ar.some((a) => a.type === 'add_text' && a.text === 'أهلاً بكم'));
  assert.ok(ar.some((a) => a.type === 'set_speed' && a.speed === 0.5));
  assert.ok(ar.some((a) => a.type === 'apply_effect' && a.query === 'neon'));
  assert.ok(ar.some((a) => a.type === 'set_aspect' && a.ratio === '9:16'));
  const en = mod.parseEditAiCommand('hide watermark and mute');
  assert.ok(en.some((a) => a.type === 'toggle_watermark' && a.enabled === false));
  assert.ok(en.some((a) => a.type === 'mute_all' && a.muted === true));
});

test('ZIP generator produces valid PK header and round-trips listing', async () => {
  const mod = await import('../src/lib/zip.ts');
  const bytes = mod.createZipBytes([
    { name: 'index.html', content: '<h1>Sham AI</h1>' },
    { name: 'app.js', content: 'console.log(1);' },
  ]);
  assert.equal(bytes[0], 0x50); // P
  assert.equal(bytes[1], 0x4b); // K
  assert.equal(bytes[2], 0x03);
  assert.equal(bytes[3], 0x04);
  const listed = mod.listZipEntries(bytes);
  assert.equal(listed.length, 2);
  assert.equal(listed[0].name, 'index.html');
});

test('crypto SHA-256 and AES-GCM vault round-trip', async () => {
  const mod = await import('../src/lib/crypto.ts');
  const h = await mod.sha256Hex('sham-ai');
  const expected = crypto.createHash('sha256').update('sham-ai').digest('hex');
  assert.equal(h, expected);
  const enc = await mod.encryptVault('secret-payload-123', 'master-pass');
  const dec = await mod.decryptVault(enc, 'master-pass');
  assert.equal(dec, 'secret-payload-123');
  await assert.rejects(() => mod.decryptVault(enc, 'wrong-pass'));
});
