import type { ChromaKeyConfig, ColorGrading, EffectPreset } from '../types';

function hashKey(str: string): number {
  let h = 2166136261;
  for (let i = 0; i < str.length; i++) {
    h ^= str.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

function seededRand(seed: number): () => number {
  let s = seed >>> 0;
  return () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 4294967296;
  };
}

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean.padEnd(6, '0');
  const num = parseInt(full.slice(0, 6), 16);
  if (Number.isNaN(num)) return [0, 230, 118];
  return [(num >> 16) & 255, (num >> 8) & 255, num & 255];
}

export const DEFAULT_GRADING: ColorGrading = {
  brightness: 0,
  contrast: 0,
  saturation: 0,
  exposure: 0,
  temperature: 0,
  vignette: 0,
  sharpen: 0,
  lut: 'none',
};

export const LUT_PRESETS: { id: string; ar: string; en: string; filter: string; tint?: string }[] = [
  { id: 'none', ar: 'أصلي', en: 'Original', filter: '' },
  { id: 'teal_orange', ar: 'سينمائي (Teal & Orange)', en: 'Teal & Orange', filter: 'contrast(1.16) saturate(1.22)', tint: 'rgba(20, 140, 150, 0.14)' },
  { id: 'noir', ar: 'أبيض وأسود درامي', en: 'Noir B&W', filter: 'grayscale(1) contrast(1.38) brightness(0.95)' },
  { id: 'warm_gold', ar: 'غروب ذهبي', en: 'Warm Gold', filter: 'sepia(0.28) saturate(1.28) brightness(1.04)', tint: 'rgba(245, 158, 11, 0.14)' },
  { id: 'cold_blue', ar: 'بارد أزرق', en: 'Arctic Blue', filter: 'saturate(0.9) hue-rotate(10deg) contrast(1.1)', tint: 'rgba(59, 130, 246, 0.16)' },
  { id: 'vintage', ar: 'فيلم قديم', en: 'Vintage Film', filter: 'sepia(0.42) contrast(0.95) brightness(1.04) saturate(0.85)' },
  { id: 'emerald_sham', ar: 'زمرد شام', en: 'Sham Emerald', filter: 'contrast(1.14) saturate(1.18)', tint: 'rgba(0, 230, 118, 0.13)' },
  { id: 'cyberpunk', ar: 'سايبربانك', en: 'Cyberpunk', filter: 'contrast(1.26) saturate(1.48) hue-rotate(-14deg)', tint: 'rgba(168, 85, 247, 0.14)' },
];

export function buildGradingFilter(g: ColorGrading, smartHdr: boolean): string {
  const b = Math.max(0.1, 1 + g.brightness * 0.7 + g.exposure * 0.55 + (smartHdr ? 0.05 : 0));
  const c = Math.max(0.2, 1 + g.contrast * 0.8 + g.sharpen * 0.18 + (smartHdr ? 0.14 : 0));
  const s = Math.max(0, 1 + g.saturation * 0.95 + (smartHdr ? 0.16 : 0));
  const sep = g.temperature > 0 ? g.temperature * 0.32 : 0;
  const hue = g.temperature < 0 ? g.temperature * 18 : 0;
  const lut = LUT_PRESETS.find((l) => l.id === g.lut)?.filter ?? '';
  return `brightness(${b.toFixed(2)}) contrast(${c.toFixed(2)}) saturate(${s.toFixed(2)}) sepia(${sep.toFixed(2)}) hue-rotate(${hue.toFixed(1)}deg) ${lut}`.trim();
}

export function applyGradingOverlays(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  g: ColorGrading,
  smartHdr: boolean,
): void {
  const lut = LUT_PRESETS.find((l) => l.id === g.lut);
  if (lut?.tint) {
    ctx.save();
    ctx.globalCompositeOperation = 'soft-light';
    ctx.fillStyle = lut.tint;
    ctx.fillRect(0, 0, w, h);
    ctx.restore();
  }
  if (g.vignette > 0.01) {
    ctx.save();
    const grad = ctx.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.28, w / 2, h / 2, Math.max(w, h) * 0.72);
    grad.addColorStop(0, 'rgba(0,0,0,0)');
    grad.addColorStop(1, `rgba(0,0,0,${(g.vignette * 0.88).toFixed(2)})`);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);
    ctx.restore();
  }
  if (smartHdr) {
    ctx.save();
    ctx.globalCompositeOperation = 'screen';
    const glow = ctx.createLinearGradient(0, 0, w, h);
    glow.addColorStop(0, 'rgba(255,255,255,0.06)');
    glow.addColorStop(0.5, 'rgba(0,230,118,0.04)');
    glow.addColorStop(1, 'rgba(59,130,246,0.06)');
    ctx.fillStyle = glow;
    ctx.fillRect(0, 0, w, h);
    ctx.restore();
  }
}

export function applyChromaOrCutout(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  chroma: ChromaKeyConfig,
  removeBg: boolean,
  removeBgTol: number,
): void {
  if (!chroma.enabled && !removeBg) return;
  const img = ctx.getImageData(0, 0, w, h);
  const d = img.data;
  const [kr, kg, kb] = chroma.enabled
    ? hexToRgb(chroma.color)
    : [
        Math.round((d[0] + d[(w - 1) * 4] + d[(h - 1) * w * 4] + d[(w * h - 1) * 4]) / 4),
        Math.round((d[1] + d[(w - 1) * 4 + 1] + d[(h - 1) * w * 4 + 1] + d[(w * h - 1) * 4 + 1]) / 4),
        Math.round((d[2] + d[(w - 1) * 4 + 2] + d[(h - 1) * w * 4 + 2] + d[(w * h - 1) * 4 + 2]) / 4),
      ];
  const tol = (chroma.enabled ? chroma.tolerance : removeBgTol) * 260;
  const soft = Math.max(8, (chroma.enabled ? chroma.softness : 0.16) * 140);
  for (let i = 0; i < d.length; i += 4) {
    const dr = d[i] - kr;
    const dg = d[i + 1] - kg;
    const db = d[i + 2] - kb;
    const dist = Math.sqrt(dr * dr + dg * dg + db * db);
    if (dist < tol) {
      d[i + 3] = 0;
    } else if (dist < tol + soft) {
      d[i + 3] = Math.round(((dist - tol) / soft) * d[i + 3]);
    }
  }
  ctx.putImageData(img, 0, 0);
}

export interface EffectRenderParams {
  preset: EffectPreset;
  timeMs: number;
  durationMs: number;
  intensity: number; // 0..1.5
  speed: number; // 0.2..3
  dirDeg: number;
  tint: string;
}

// Reusable scratch canvas for copy/offset effects (glitch, mirror, blur, pixelate)
let scratchCanvas: HTMLCanvasElement | null = null;
function getScratch(w: number, h: number): HTMLCanvasElement {
  if (!scratchCanvas) scratchCanvas = document.createElement('canvas');
  if (scratchCanvas.width !== w) scratchCanvas.width = w;
  if (scratchCanvas.height !== h) scratchCanvas.height = h;
  return scratchCanvas;
}

export function computeEffectPreTransform(
  params: EffectRenderParams,
  w: number,
  h: number,
): { tx: number; ty: number; scale: number; rot: number; skewX: number } {
  const { preset, timeMs, durationMs, intensity, speed, dirDeg } = params;
  const k = preset.rendererKey.toLowerCase();
  const cat = preset.category;
  const seed = hashKey(preset.id);
  const phase = (seed % 360) * (Math.PI / 180);
  const dur = Math.max(400, durationMs || preset.durMs || 1600);
  const u = ((timeMs * speed) % dur) / dur;
  const t = (timeMs * speed) / 1000;
  const rad = (dirDeg * Math.PI) / 180;
  let tx = 0;
  let ty = 0;
  let scale = 1;
  let rot = 0;
  let skewX = 0;

  if (k.includes('shake') || cat === 'MOTION_SHAKE' || k.includes('earthquake') || k.includes('pendulum')) {
    const freq = 14 + (seed % 18);
    const amp = Math.min(w, h) * 0.032 * intensity;
    tx += Math.sin(t * freq + phase) * amp;
    ty += Math.cos(t * (freq * 1.17) + phase) * amp * 0.8;
    rot += Math.sin(t * (freq * 0.65) + phase) * 3.5 * intensity;
  }
  if (k.includes('zoom') || cat === 'CAMERA_ZOOM' || k.includes('halo') || k.includes('dolly') || k.includes('push') || k.includes('pull')) {
    const pulse = k.includes('out') || k.includes('pull') ? 1 - u : k.includes('pulse') || k.includes('beat') ? Math.abs(Math.sin(t * 4.5 + phase)) : Math.sin(u * Math.PI);
    scale += pulse * 0.24 * intensity;
  }
  if (k.includes('3d') || cat === 'THREE_D' || k.includes('flip') || k.includes('swing') || k.includes('tilt')) {
    const swing = Math.sin(t * 2.6 + phase);
    skewX += swing * 0.22 * intensity;
    rot += Math.cos(t * 2.1 + phase) * 9 * intensity;
    scale += Math.abs(swing) * 0.1 * intensity;
  }
  if (k.includes('spin') || k.includes('rotate') || k.includes('whirl') || k.includes('vortex')) {
    rot += Math.sin(t * 3 + phase) * 28 * intensity;
    scale += 0.14 * intensity;
  }
  if (k.includes('pan') || k.includes('slide') || k.includes('whip') || k.includes('drift')) {
    const d = Math.sin(t * 3.2 + phase) * Math.min(w, h) * 0.08 * intensity;
    tx += Math.cos(rad) * d;
    ty += Math.sin(rad) * d;
    scale += 0.12 * intensity;
  }
  if (k.includes('float') || k.includes('bounce') || k.includes('wave')) {
    ty += Math.sin(t * 3.8 + phase) * h * 0.025 * intensity;
    rot += Math.sin(t * 2.4 + phase) * 2.5 * intensity;
  }
  return { tx, ty, scale, rot, skewX };
}

export function renderEffectPass(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  params: EffectRenderParams,
): void {
  const { preset, timeMs, durationMs, intensity, speed, dirDeg, tint } = params;
  if (intensity <= 0.01) return;
  const k = `${preset.rendererKey} ${preset.id} ${preset.titleEn}`.toLowerCase();
  const cat = preset.category;
  const seed = hashKey(preset.id);
  const rand = seededRand(seed);
  const phase = (seed % 360) * (Math.PI / 180);
  const dur = Math.max(400, durationMs || preset.durMs || 1600);
  const u = ((timeMs * speed) % dur) / dur;
  const t = (timeMs * speed) / 1000;
  const [tr, tg, tb] = hexToRgb(tint || preset.tint || '#00e676');
  const rad = (dirDeg * Math.PI) / 180;
  const alpha = Math.min(1, intensity);

  ctx.save();

  // 1. Blur / Halo / Soft focus / Tilt-shift / Motion blur
  if (k.includes('blur') || k.includes('halo') || k.includes('bokeh') || k.includes('fog') || k.includes('dream') || k.includes('mist')) {
    const sc = getScratch(w, h);
    const sctx = sc.getContext('2d');
    if (sctx) {
      sctx.clearRect(0, 0, w, h);
      sctx.drawImage(ctx.canvas, 0, 0, w, h);
      const amt = (k.includes('halo') ? (1 - Math.sin(u * Math.PI)) * 9 + 1.5 : 4.5 + (seed % 5)) * alpha;
      ctx.save();
      ctx.filter = `blur(${amt.toFixed(1)}px)`;
      ctx.globalAlpha = Math.min(0.88, 0.48 * alpha);
      ctx.drawImage(sc, 0, 0, w, h);
      ctx.restore();
    }
  }

  // 2. Glitch / RGB split / Chromatic / VHS / Scanlines / Digital / Cyber
  if (cat === 'GLITCH_DIGITAL' || k.includes('glitch') || k.includes('rgb') || k.includes('chrom') || k.includes('vhs') || k.includes('scan') || k.includes('crt') || k.includes('tv') || k.includes('pixel')) {
    const sc = getScratch(w, h);
    const sctx = sc.getContext('2d');
    if (sctx) {
      sctx.clearRect(0, 0, w, h);
      sctx.drawImage(ctx.canvas, 0, 0, w, h);
      if (k.includes('pixel') || k.includes('mosaic') || k.includes('8bit')) {
        const block = Math.max(4, Math.round((8 + (seed % 10)) * alpha));
        const pw = Math.max(2, Math.floor(w / block));
        const ph = Math.max(2, Math.floor(h / block));
        sctx.clearRect(0, 0, w, h);
        sctx.drawImage(ctx.canvas, 0, 0, pw, ph);
        ctx.imageSmoothingEnabled = false;
        ctx.drawImage(sc, 0, 0, pw, ph, 0, 0, w, h);
        ctx.imageSmoothingEnabled = true;
      } else {
        const shift = (3 + Math.abs(Math.sin(t * (9 + (seed % 11)) + phase)) * 11) * alpha;
        ctx.save();
        ctx.globalCompositeOperation = 'screen';
        ctx.globalAlpha = 0.45 * alpha;
        ctx.drawImage(sc, shift, 0);
        ctx.drawImage(sc, -shift, 0);
        ctx.restore();
        // Horizontal glitch slices
        const slices = 4 + (seed % 6);
        for (let i = 0; i < slices; i++) {
          const sy = ((Math.sin(t * 17 + i * 3.1 + seed) * 0.5 + 0.5) * h);
          const sh = 4 + ((seed + i * 19) % 18);
          const ox = Math.cos(t * 29 + i * 5.7 + seed) * 20 * alpha;
          ctx.drawImage(sc, 0, sy, w, sh, ox, sy, w, sh);
        }
        // Scanlines
        ctx.fillStyle = `rgba(0,0,0,${(0.18 * alpha).toFixed(2)})`;
        for (let y = 0; y < h; y += 4) {
          ctx.fillRect(0, y, w, 1.5);
        }
      }
    }
  }

  // 3. Mirror / Split / Kaleidoscope / Clone
  if (k.includes('mirror') || k.includes('split') || k.includes('kaleid') || k.includes('clone') || k.includes('grid') || k.includes('twin')) {
    const sc = getScratch(w, h);
    const sctx = sc.getContext('2d');
    if (sctx) {
      sctx.clearRect(0, 0, w, h);
      sctx.drawImage(ctx.canvas, 0, 0, w, h);
      ctx.save();
      if (k.includes('grid') || k.includes('4') || k.includes('kaleid')) {
        ctx.drawImage(sc, 0, 0, w / 2, h / 2);
        ctx.drawImage(sc, w / 2, 0, w / 2, h / 2);
        ctx.drawImage(sc, 0, h / 2, w / 2, h / 2);
        ctx.drawImage(sc, w / 2, h / 2, w / 2, h / 2);
      } else {
        ctx.translate(w, 0);
        ctx.scale(-1, 1);
        ctx.drawImage(sc, 0, 0, w / 2, h, 0, 0, w / 2, h);
      }
      ctx.restore();
    }
  }

  // 4. Light Leak / Lens Flare / Glow / Neon / Bloom / Anamorphic / Ray
  if (cat === 'LIGHT_LEAK' || k.includes('leak') || k.includes('flare') || k.includes('glow') || k.includes('neon') || k.includes('bloom') || k.includes('ray') || k.includes('sun') || k.includes('prism') || k.includes('rainbow') || k.includes('laser') || k.includes('aurora')) {
    ctx.save();
    ctx.globalCompositeOperation = 'screen';
    const lx = w * (0.2 + 0.6 * (0.5 + 0.5 * Math.sin(t * 1.4 + phase)));
    const ly = h * (0.2 + 0.6 * (0.5 + 0.5 * Math.cos(t * 1.1 + phase)));
    const r = Math.max(w, h) * (0.42 + (seed % 25) * 0.01);
    const g = ctx.createRadialGradient(lx, ly, 0, lx, ly, r);
    g.addColorStop(0, `rgba(${tr},${tg},${tb},${(0.72 * alpha).toFixed(2)})`);
    g.addColorStop(0.45, `rgba(${255 - tr * 0.3},${Math.min(255, tg + 40)},${tb},${(0.28 * alpha).toFixed(2)})`);
    g.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, w, h);
    if (k.includes('anamorph') || k.includes('flare') || k.includes('laser') || k.includes('neon')) {
      ctx.fillStyle = `rgba(${tr},${tg},${tb},${(0.5 * alpha).toFixed(2)})`;
      ctx.fillRect(0, ly - 3, w, 6);
    }
    ctx.restore();
  }

  // 5. Fire / Smoke / Lightning / Electric / Energy / Plasma
  if (cat === 'FIRE_SMOKE_LIGHTNING' || k.includes('fire') || k.includes('flame') || k.includes('smoke') || k.includes('lightn') || k.includes('thunder') || k.includes('electric') || k.includes('ember') || k.includes('lava') || k.includes('plasma')) {
    ctx.save();
    ctx.globalCompositeOperation = k.includes('smoke') ? 'source-over' : 'screen';
    if (k.includes('lightn') || k.includes('thunder') || k.includes('electric')) {
      ctx.strokeStyle = `rgba(${tr},${tg},${tb},${(0.85 * alpha).toFixed(2)})`;
      ctx.lineWidth = 2.5;
      ctx.beginPath();
      let bx = w * (0.2 + 0.6 * ((Math.sin(t * 7 + seed) + 1) * 0.5));
      let by = 0;
      ctx.moveTo(bx, by);
      for (let s = 1; s <= 10; s++) {
        bx += Math.sin(t * 23 + s * 4.3 + seed) * w * 0.08;
        by = (h / 10) * s;
        ctx.lineTo(bx, by);
      }
      ctx.stroke();
    } else if (k.includes('smoke')) {
      for (let i = 0; i < 9; i++) {
        const sx = ((rand() * w + t * 28 * (i % 2 === 0 ? 1 : -1)) % (w + 80)) - 40;
        const sy = h - ((rand() * h + t * (22 + i * 5)) % (h + 80));
        const sr = 35 + rand() * 55;
        const sg = ctx.createRadialGradient(sx, sy, 2, sx, sy, sr);
        sg.addColorStop(0, `rgba(210,220,235,${(0.28 * alpha).toFixed(2)})`);
        sg.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = sg;
        ctx.beginPath();
        ctx.arc(sx, sy, sr, 0, Math.PI * 2);
        ctx.fill();
      }
    } else {
      for (let i = 0; i < 18; i++) {
        const fx = rand() * w + Math.sin(t * 5 + i) * 14;
        const prog = (t * (0.7 + rand() * 0.6) + rand()) % 1;
        const fy = h - prog * h * 0.65;
        const fr = (1 - prog) * (16 + rand() * 26);
        const fg = ctx.createRadialGradient(fx, fy, 1, fx, fy, Math.max(2, fr));
        fg.addColorStop(0, `rgba(255,240,160,${(0.8 * alpha).toFixed(2)})`);
        fg.addColorStop(0.5, `rgba(255,95,20,${(0.45 * alpha).toFixed(2)})`);
        fg.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = fg;
        ctx.beginPath();
        ctx.arc(fx, fy, Math.max(2, fr), 0, Math.PI * 2);
        ctx.fill();
      }
    }
    ctx.restore();
  }

  // 6. Particles / Rain / Snow / Stars / Sparkles / Confetti / Hearts / Matrix
  if (cat === 'PARTICLES' || k.includes('rain') || k.includes('snow') || k.includes('star') || k.includes('spark') || k.includes('dust') || k.includes('confetti') || k.includes('petal') || k.includes('heart') || k.includes('bubble') || k.includes('matrix') || k.includes('particle')) {
    ctx.save();
    const count = 22 + (seed % 26);
    const isRain = k.includes('rain') || k.includes('matrix');
    const isSnow = k.includes('snow') || k.includes('bubble');
    for (let i = 0; i < count; i++) {
      const bx = rand();
      const by = rand();
      const sp = 0.25 + rand() * 0.85;
      const px = ((bx + (isRain ? 0.08 : Math.sin(t * 2 + i) * 0.04) * t) % 1 + 1) % 1 * w;
      const py = ((by + t * sp * (isSnow ? 0.35 : 0.85)) % 1 + 1) % 1 * h;
      const sz = 1.5 + rand() * (isSnow ? 4.5 : 3.5);
      if (isRain) {
        ctx.strokeStyle = k.includes('matrix')
          ? `rgba(0,230,118,${(0.65 * alpha).toFixed(2)})`
          : `rgba(190,225,255,${(0.55 * alpha).toFixed(2)})`;
        ctx.lineWidth = 1.3;
        ctx.beginPath();
        ctx.moveTo(px, py);
        ctx.lineTo(px + Math.cos(rad) * 4, py + 12 + sz * 2);
        ctx.stroke();
      } else {
        const twinkle = 0.45 + 0.55 * Math.abs(Math.sin(t * 4 + i * 1.9));
        ctx.fillStyle = k.includes('confetti')
          ? `hsla(${(i * 47 + seed) % 360}, 90%, 62%, ${(0.85 * alpha).toFixed(2)})`
          : isSnow
            ? `rgba(255,255,255,${(0.75 * twinkle * alpha).toFixed(2)})`
            : `rgba(${tr},${tg},${tb},${(0.88 * twinkle * alpha).toFixed(2)})`;
        ctx.beginPath();
        ctx.arc(px, py, sz, 0, Math.PI * 2);
        ctx.fill();
      }
    }
    ctx.restore();
  }

  // 7. Arabic Calligraphy & Damascus Geometric Ornaments
  if (cat === 'ARABIC_LETTERS' || k.startsWith('ar_') || k.includes('damasc') || k.includes('kufic') || k.includes('crescent') || k.includes('manuscript')) {
    ctx.save();
    ctx.translate(w / 2, h / 2);
    const r = Math.min(w, h) * (0.28 + 0.04 * Math.sin(t * 2 + phase));
    ctx.strokeStyle = `rgba(${tr},${tg},${tb},${(0.78 * alpha).toFixed(2)})`;
    ctx.lineWidth = 2;
    for (let j = 0; j < 2; j++) {
      ctx.save();
      ctx.rotate(t * (j === 0 ? 0.5 : -0.5) + (j * Math.PI) / 4);
      ctx.strokeRect(-r / 2, -r / 2, r, r);
      ctx.restore();
    }
    ctx.restore();
  }

  // 8. Frames / Overlays / Cinema / REC / Polaroid / Film / Vignette
  if (cat === 'FRAME_OVERLAY' || cat === 'CINEMATIC' || k.includes('frame') || k.includes('cinema') || k.includes('letterbox') || k.includes('rec') || k.includes('polaroid') || k.includes('border') || k.includes('film') || k.includes('noir')) {
    ctx.save();
    if (k.includes('cinema') || k.includes('letterbox') || cat === 'CINEMATIC') {
      const bar = h * 0.11 * Math.min(1, alpha);
      ctx.fillStyle = '#000';
      ctx.fillRect(0, 0, w, bar);
      ctx.fillRect(0, h - bar, w, bar);
    }
    if (k.includes('rec')) {
      ctx.strokeStyle = 'rgba(255,255,255,0.75)';
      ctx.lineWidth = 2;
      const m = 12;
      const c = 16;
      ctx.beginPath();
      ctx.moveTo(m, m + c); ctx.lineTo(m, m); ctx.lineTo(m + c, m);
      ctx.moveTo(w - m - c, m); ctx.lineTo(w - m, m); ctx.lineTo(w - m, m + c);
      ctx.moveTo(m, h - m - c); ctx.lineTo(m, h - m); ctx.lineTo(m + c, h - m);
      ctx.moveTo(w - m - c, h - m); ctx.lineTo(w - m, h - m); ctx.lineTo(w - m, h - m - c);
      ctx.stroke();
      if (Math.sin(t * 6) > 0) {
        ctx.fillStyle = '#ef4444';
        ctx.beginPath();
        ctx.arc(m + 14, m + 14, 5, 0, Math.PI * 2);
        ctx.fill();
      }
    } else if (cat === 'FRAME_OVERLAY' || k.includes('border') || k.includes('frame')) {
      ctx.strokeStyle = `rgba(${tr},${tg},${tb},${(0.85 * alpha).toFixed(2)})`;
      ctx.lineWidth = 4;
      ctx.strokeRect(8, 8, w - 16, h - 16);
    }
    ctx.restore();
  }

  // 9. Body / Energy Ring / Anime / Gaming / Hologram
  if (cat === 'ANIME_GAMING' || k.includes('body_') || k.includes('ring') || k.includes('aura') || k.includes('hologram') || k.includes('anime') || k.includes('comic') || k.includes('hud')) {
    ctx.save();
    ctx.strokeStyle = `rgba(${tr},${tg},${tb},${(0.8 * alpha).toFixed(2)})`;
    ctx.lineWidth = 2.5;
    const radRing = Math.min(w, h) * (0.24 + 0.08 * Math.sin(t * 4 + phase));
    ctx.beginPath();
    ctx.arc(w / 2, h / 2, radRing, t * 2, t * 2 + Math.PI * 1.45);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(w / 2, h / 2, radRing * 1.18, -t * 1.5, -t * 1.5 + Math.PI * 1.1);
    ctx.stroke();
    ctx.restore();
  }

  // 10. Audio SFX / Voice FX visual waveform indicator
  if (cat === 'AUDIO_SFX' || cat === 'AUDIO_VOICE_FX') {
    ctx.save();
    const bars = 24;
    const bw = (w * 0.72) / bars;
    const startX = w * 0.14;
    ctx.fillStyle = `rgba(${tr},${tg},${tb},${(0.75 * alpha).toFixed(2)})`;
    for (let i = 0; i < bars; i++) {
      const amp = (0.2 + 0.8 * Math.abs(Math.sin(t * (7 + (seed % 5)) + i * 0.65))) * h * 0.16 * alpha;
      ctx.fillRect(startX + i * bw + 1, h - 18 - amp, Math.max(2, bw - 3), amp);
    }
    ctx.restore();
  }

  // 11. Flash / Transitions / Crossfade / Color LUT / Fallback deterministic tint sheen
  if (k.includes('flash') || cat === 'TRANSITION') {
    const f = Math.pow(Math.max(0, 1 - Math.abs(u * 2 - 1)), 2) * 0.72 * alpha;
    ctx.fillStyle = k.includes('black') ? `rgba(0,0,0,${f.toFixed(2)})` : `rgba(255,255,255,${f.toFixed(2)})`;
    ctx.fillRect(0, 0, w, h);
  }

  if (cat === 'FILTER_LUT' || cat === 'PHOTO_FX' || cat === 'VIDEO_FX' || cat === 'ADS_PROMO' || cat === 'TEXT_ANIM') {
    ctx.save();
    ctx.globalCompositeOperation = 'soft-light';
    const angle = rad + (seed % 180) * (Math.PI / 180);
    const gx = Math.cos(angle) * w;
    const gy = Math.sin(angle) * h;
    const grad = ctx.createLinearGradient(0, 0, gx || w, gy || h);
    grad.addColorStop(0, `rgba(${tr},${tg},${tb},${(0.45 * alpha).toFixed(2)})`);
    grad.addColorStop(1, `rgba(${255 - tr},${tb},${tg},${(0.2 * alpha).toFixed(2)})`);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, w, h);
    ctx.restore();
  }

  // Subtle unique per-effect animated shimmer ring/sweep so every single one of 301 is distinct
  ctx.save();
  ctx.globalCompositeOperation = 'overlay';
  const sweepPos = ((u + (seed % 100) / 100) % 1) * (w + h) - h * 0.5;
  const sg = ctx.createLinearGradient(sweepPos, 0, sweepPos + w * 0.25, h * 0.35);
  sg.addColorStop(0, 'rgba(0,0,0,0)');
  sg.addColorStop(0.5, `rgba(${tr},${tg},${tb},${(0.16 * alpha).toFixed(2)})`);
  sg.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = sg;
  ctx.fillRect(0, 0, w, h);
  ctx.restore();

  ctx.restore();
}

export function drawCanvasWatermark(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  label: string,
  timeMs: number,
  logoImg: HTMLImageElement | null,
): void {
  const t = timeMs / 1000;
  const pad = Math.max(10, Math.round(Math.min(w, h) * 0.025));
  const pillH = Math.max(26, Math.round(Math.min(w, h) * 0.062));
  const text = (label || 'SHOR AI').toUpperCase();
  ctx.save();
  ctx.font = `800 ${Math.round(pillH * 0.42)}px ShamFont_ORBITRON, sans-serif`;
  const tw = ctx.measureText(text).width;
  const pillW = pillH + tw + 18;
  const x = pad;
  const y = h - pad - pillH;
  const r = pillH / 2;

  ctx.globalAlpha = 0.78 + 0.14 * Math.sin(t * 2.2);
  ctx.fillStyle = 'rgba(6, 9, 15, 0.72)';
  ctx.strokeStyle = 'rgba(0, 230, 118, 0.65)';
  ctx.lineWidth = 1.4;
  ctx.beginPath();
  ctx.roundRect(x, y, pillW, pillH, r);
  ctx.fill();
  ctx.stroke();

  const cx = x + pillH * 0.5;
  const cy = y + pillH * 0.5;
  const ir = pillH * 0.34;
  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(t * 0.7);
  ctx.strokeStyle = 'rgba(0, 230, 118, 0.78)';
  ctx.lineWidth = 1;
  ctx.strokeRect(-ir, -ir, ir * 2, ir * 2);
  ctx.rotate(Math.PI / 4);
  ctx.strokeStyle = 'rgba(96, 165, 250, 0.65)';
  ctx.strokeRect(-ir, -ir, ir * 2, ir * 2);
  ctx.restore();

  if (logoImg && logoImg.complete && logoImg.naturalWidth > 0) {
    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, ir * 0.78, 0, Math.PI * 2);
    ctx.clip();
    ctx.drawImage(logoImg, cx - ir * 0.78, cy - ir * 0.78, ir * 1.56, ir * 1.56);
    ctx.restore();
  }

  ctx.fillStyle = '#4dffae';
  ctx.textBaseline = 'middle';
  ctx.textAlign = 'left';
  ctx.fillText(text, x + pillH + 2, cy + 1);
  ctx.restore();
}
