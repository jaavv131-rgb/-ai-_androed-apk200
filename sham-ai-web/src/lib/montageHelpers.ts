import { CATALOG } from '../data/catalog';
import { DEFAULT_GRADING } from './effectsRenderer';
import { uid, VIDEO_PROJECT_TEMPLATES } from './i18n';
import type { MontageClip, MontageProject, MotionTrackData, TextOverlay } from '../types';

export function createStarterProject(templateId?: string): MontageProject {
  const tpl = VIDEO_PROJECT_TEMPLATES.find((x) => x.id === templateId);
  const clip: MontageClip = {
    id: uid('clip'),
    track: 'video',
    kind: 'image',
    name: tpl ? tpl.titleAr : 'معاينة Sham AI',
    src: '/assets/preview-front.jpg',
    sourceDurationMs: tpl?.durationMs ?? 5000,
    trimStartMs: 0,
    trimEndMs: tpl?.durationMs ?? 5000,
    startMs: 0,
    durationMs: tpl?.durationMs ?? 5000,
    speed: 1,
    speedCurve: [],
    slowMo: 'NONE',
    reversed: false,
    muted: false,
    volume: 1,
    flipH: false,
    flipV: false,
    rotation: 0,
    stabilize: false,
    removeBg: false,
    removeBgTolerance: 0.18,
    chromaKey: { enabled: false, color: '#00ff00', tolerance: 0.28, softness: 0.12 },
    grading: { ...DEFAULT_GRADING, lut: tpl?.lut ?? 'none' },
    keyframes: tpl
      ? [
          { id: uid('kf'), timeMs: 0, x: 0, y: 0, scale: 1.0, rotation: 0, opacity: 1, easing: 'EASE_IN_OUT', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
          { id: uid('kf'), timeMs: tpl.durationMs, x: 0, y: 0, scale: 1.16, rotation: 0, opacity: 1, easing: 'EASE_IN_OUT', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
        ]
      : [],
  };

  const effects = [];
  if (tpl) {
    const match = CATALOG.effects.find((fx) => `${fx.id} ${fx.titleEn} ${fx.titleAr}`.toLowerCase().includes(tpl.effectQuery));
    if (match) {
      effects.push({
        id: uid('afx'),
        effectId: match.id,
        startMs: 0,
        durationMs: tpl.durationMs,
        intensity: match.intensity,
        speed: match.speed,
        dirDeg: match.dirDeg,
        tint: match.tint,
      });
    }
  }

  const texts: TextOverlay[] = tpl
    ? [
        {
          id: uid('txt'),
          text: tpl.headlineAr,
          templateId: 'tpl_cinema',
          fontFamily: 'ShamFont_CAIRO',
          fontSize: 42,
          color: '#f3f4f6',
          bgColor: 'transparent',
          strokeColor: '#000000',
          strokeWidth: 2,
          shadowColor: 'rgba(0,230,118,0.65)',
          shadowRadius: 14,
          bold: true,
          letterSpacing: 0.04,
          animation: 'FADE_UP',
          animSpeed: 1,
          startMs: 300,
          durationMs: Math.max(1500, tpl.durationMs - 600),
          x: 0.5,
          y: 0.72,
          scale: 1,
          rotation: 0,
          opacity: 1,
          keyframes: [],
        },
        {
          id: uid('txt'),
          text: tpl.subAr,
          templateId: 'tpl_cinema',
          fontFamily: 'ShamFont_TAJAWAL',
          fontSize: 22,
          color: '#4dffae',
          bgColor: 'rgba(6,9,15,0.55)',
          strokeColor: '#000000',
          strokeWidth: 0,
          shadowColor: 'rgba(0,0,0,0.6)',
          shadowRadius: 6,
          bold: true,
          letterSpacing: 0.02,
          animation: 'FADE_IN_OUT',
          animSpeed: 1,
          startMs: 650,
          durationMs: Math.max(1200, tpl.durationMs - 1000),
          x: 0.5,
          y: 0.83,
          scale: 1,
          rotation: 0,
          opacity: 1,
          keyframes: [],
        },
      ]
    : [];

  return {
    id: uid('mp'),
    name: tpl ? tpl.titleAr : 'مشروع مونتاج جديد',
    aspectRatio: tpl?.aspectRatio ?? '16:9',
    fps: 30,
    watermarkEnabled: true,
    watermarkLabel: 'SHOR AI',
    smartHdr: false,
    clips: [clip],
    effects,
    texts,
    stickers: [],
    audios: [],
    tracks: [],
    beatMarkersMs: [],
    updatedAt: Date.now(),
  };
}

export function sampleTrackAt(track: MotionTrackData | undefined, timeMs: number): { x: number; y: number } | null {
  if (!track || track.samples.length === 0) return null;
  const s = track.samples;
  if (timeMs <= s[0].timeMs) return { x: s[0].x, y: s[0].y };
  const last = s[s.length - 1];
  if (timeMs >= last.timeMs) return { x: last.x, y: last.y };
  for (let i = 0; i < s.length - 1; i++) {
    const a = s[i];
    const b = s[i + 1];
    if (timeMs >= a.timeMs && timeMs <= b.timeMs) {
      const f = (timeMs - a.timeMs) / Math.max(1, b.timeMs - a.timeMs);
      return { x: a.x + (b.x - a.x) * f, y: a.y + (b.y - a.y) * f };
    }
  }
  return null;
}

export function drawAnimatedText(
  ctx: CanvasRenderingContext2D,
  tx: TextOverlay,
  w: number,
  h: number,
  localMs: number,
  kf: { x: number; y: number; scale: number; rotation: number; opacity: number },
  trackedPos: { x: number; y: number } | null,
): void {
  const dur = Math.max(200, tx.durationMs);
  const p = Math.max(0, Math.min(1, localMs / dur));
  const intro = Math.max(0, Math.min(1, (localMs * tx.animSpeed) / 480));
  const outro = Math.max(0, Math.min(1, ((dur - localMs) * tx.animSpeed) / 400));
  const t = (localMs * tx.animSpeed) / 1000;

  let ox = (trackedPos ? trackedPos.x : tx.x) * w + kf.x * w * 0.5;
  let oy = (trackedPos ? trackedPos.y : tx.y) * h + kf.y * h * 0.5;
  let scale = tx.scale * kf.scale;
  let alpha = tx.opacity * kf.opacity;
  let display = tx.text;

  switch (tx.animation) {
    case 'FADE_IN_OUT':
      alpha *= Math.min(intro, outro);
      break;
    case 'FADE_UP':
      alpha *= Math.min(intro, outro);
      oy += (1 - intro) * 32;
      break;
    case 'SLIDE_RTL':
      ox += (1 - intro) * w * 0.3;
      alpha *= outro;
      break;
    case 'BOUNCE_POP':
      scale *= 0.6 + 0.4 * Math.sin(Math.min(1, intro) * Math.PI * 0.68);
      break;
    case 'TYPEWRITER': {
      const count = Math.max(1, Math.round(tx.text.length * Math.min(1, p * 1.45)));
      display = tx.text.slice(0, count);
      break;
    }
    case 'WORD_BY_WORD': {
      const words = tx.text.split(/\s+/);
      const count = Math.max(1, Math.round(words.length * Math.min(1, p * 1.4)));
      display = words.slice(0, count).join(' ');
      break;
    }
    case 'WAVE_FLOAT':
      oy += Math.sin(t * 4) * 8;
      break;
    case 'GLITCH_TEXT':
      ox += Math.sin(t * 42) * 3.5;
      break;
    case 'CINEMATIC_TITLE':
      scale *= 0.92 + p * 0.14;
      alpha *= Math.min(intro, outro);
      break;
    default:
      break;
  }

  ctx.save();
  ctx.globalAlpha = Math.max(0, Math.min(1, alpha));
  ctx.translate(ox, oy);
  ctx.rotate(((tx.rotation + kf.rotation) * Math.PI) / 180);
  ctx.scale(scale, scale);

  const scaledFont = Math.max(12, Math.round(tx.fontSize * (h / 540)));
  ctx.font = `${tx.bold ? 800 : 500} ${scaledFont}px ${tx.fontFamily}, sans-serif`;
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';

  const metrics = ctx.measureText(display);
  const padX = scaledFont * 0.42;
  const padY = scaledFont * 0.28;
  if (tx.bgColor && tx.bgColor !== 'transparent') {
    ctx.fillStyle = tx.bgColor;
    ctx.beginPath();
    ctx.roundRect(-metrics.width / 2 - padX, -scaledFont / 2 - padY, metrics.width + padX * 2, scaledFont + padY * 2, 10);
    ctx.fill();
  }

  if (tx.shadowRadius > 0 || tx.animation === 'NEON_GLOW') {
    ctx.shadowColor = tx.animation === 'NEON_GLOW' ? '#00e676' : tx.shadowColor;
    ctx.shadowBlur = tx.animation === 'NEON_GLOW' ? 18 : tx.shadowRadius;
  }
  if (tx.strokeWidth > 0) {
    ctx.lineWidth = tx.strokeWidth * 2;
    ctx.strokeStyle = tx.strokeColor;
    ctx.strokeText(display, 0, 0);
  }
  ctx.fillStyle = tx.animation === 'GOLD_METALLIC' ? '#fbbf24' : tx.animation === 'ICE_TEXT' ? '#7dd3fc' : tx.animation === 'FIRE_TEXT' ? '#fb923c' : tx.color;
  ctx.fillText(display, 0, 0);
  ctx.restore();
}

export function getProjectDuration(project: MontageProject): number {
  let maxEnd = 3000;
  for (const c of project.clips) maxEnd = Math.max(maxEnd, c.startMs + c.durationMs);
  for (const e of project.effects) maxEnd = Math.max(maxEnd, e.startMs + e.durationMs);
  for (const x of project.texts) maxEnd = Math.max(maxEnd, x.startMs + x.durationMs);
  for (const s of project.stickers) maxEnd = Math.max(maxEnd, s.startMs + s.durationMs);
  for (const a of project.audios) maxEnd = Math.max(maxEnd, a.startMs + a.durationMs);
  return maxEnd;
}
