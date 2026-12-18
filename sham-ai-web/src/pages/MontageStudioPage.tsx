import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Copy,
  Download,
  Film,
  FlipHorizontal,
  FlipVertical,
  ImagePlus,
  Layers,
  Mic,
  Music,
  Pause,
  Play,
  RotateCw,
  Save,
  Scissors,
  Sparkles,
  Trash2,
  Volume2,
  VolumeX,
  Wand2,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { CATALOG } from '../data/catalog';
import { parseEditAiCommand } from '../lib/editAiParser';
import {
  applyChromaOrCutout,
  applyGradingOverlays,
  buildGradingFilter,
  computeEffectPreTransform,
  DEFAULT_GRADING,
  drawCanvasWatermark,
  LUT_PRESETS,
  renderEffectPass,
} from '../lib/effectsRenderer';
import { aspectDimensions, formatTimeMs, t, uid, VIDEO_PROJECT_TEMPLATES } from '../lib/i18n';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { evaluateKeyframes, sampleSpeedAt } from '../lib/keyframes';
import { createStarterProject, drawAnimatedText, getProjectDuration, sampleTrackAt } from '../lib/montageHelpers';
import { saveProjectIndex } from '../services/syncService';
import { EffectsDrawer } from '../components/montage/EffectsDrawer';
import { TextAndFontsDrawer } from '../components/montage/TextAndFontsDrawer';
import { KeyframeAndTrackPanel } from '../components/montage/KeyframeAndTrackPanel';
import { MontageTimeline, type SelectedItem } from '../components/montage/MontageTimeline';
import type { AspectRatioKey, MontageClip, MontageProject, MotionTrackSample, SlowMoMode } from '../types';

type ToolTab = 'edit' | 'speed' | 'color' | 'keyframes' | 'tracking' | 'effects' | 'text' | 'stickers' | 'audio_ai';
const STICKERS = ['🔥', '✨', '💚', '⭐', '🎬', '⚡', '👑', '🚀', '💯', '🎉', '🇸🇾', '🎵', '❤️', '💎', '🤖', '🏆', '📸', '🌟'];

export default function MontageStudioPage() {
  const { lang, settings, updateSettings, user, setBgExport, showToast } = useApp();
  const [projects, setProjects] = useState<MontageProject[]>([]);
  const [activeId, setActiveId] = useState('');
  const [selected, setSelected] = useState<SelectedItem>(null);
  const [tab, setTab] = useState<ToolTab>('edit');
  const [playing, setPlaying] = useState(false);
  const [playheadMs, setPlayheadMs] = useState(0);
  const [zoom, setZoom] = useState(80);
  const [showExport, setShowExport] = useState(false);
  const [exportRes, setExportRes] = useState<480 | 720 | 1080 | 2160>(720);
  const [exportFps, setExportFps] = useState<24 | 30 | 60>(30);
  const [editAiInput, setEditAiInput] = useState('');
  const [ttsText, setTtsText] = useState('');
  const [trackingArming, setTrackingArming] = useState(false);
  const [trackBox, setTrackBox] = useState({ x: 0.5, y: 0.45, w: 0.16, h: 0.16 });
  const [trackingBusy, setTrackingBusy] = useState(false);
  const [selectedTrackId, setSelectedTrackId] = useState<string | null>(null);
  const [captioning, setCaptioning] = useState(false);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const mediaCacheRef = useRef<Map<string, HTMLImageElement | HTMLVideoElement>>(new Map());
  const audioCacheRef = useRef<Map<string, HTMLAudioElement>>(new Map());
  const logoImgRef = useRef<HTMLImageElement | null>(null);
  const mediaInputRef = useRef<HTMLInputElement | null>(null);
  const pipInputRef = useRef<HTMLInputElement | null>(null);
  const audioInputRef = useRef<HTMLInputElement | null>(null);
  const playheadRef = useRef(0);
  playheadRef.current = playheadMs;

  useEffect(() => {
    const img = new Image();
    img.src = '/assets/sham-logo.jpg';
    logoImgRef.current = img;
    void idbGet<MontageProject[]>(IDB_KEYS.MONTAGE_PROJECTS, []).then((list) => {
      if (list.length > 0) {
        setProjects(list);
        setActiveId(list[0].id);
        if (list[0].clips[0]) setSelected({ kind: 'clip', id: list[0].clips[0].id });
      } else {
        const starter = createStarterProject('vpt_reels_neon');
        setProjects([starter]);
        setActiveId(starter.id);
        if (starter.clips[0]) setSelected({ kind: 'clip', id: starter.clips[0].id });
        void idbSet(IDB_KEYS.MONTAGE_PROJECTS, [starter]);
      }
    });
  }, []);

  const project = useMemo(() => projects.find((p) => p.id === activeId) ?? projects[0] ?? null, [projects, activeId]);
  const totalDurationMs = useMemo(() => (project ? getProjectDuration(project) : 5000), [project]);

  const updateProject = useCallback(
    (updater: (p: MontageProject) => MontageProject) => {
      setProjects((prev) =>
        prev.map((p) => (p.id === (activeId || prev[0]?.id) ? { ...updater(p), updatedAt: Date.now() } : p)),
      );
    },
    [activeId],
  );

  const persistProjects = async () => {
    await idbSet(IDB_KEYS.MONTAGE_PROJECTS, projects);
    if (project && user && navigator.onLine) {
      void saveProjectIndex(user.uid, project.id, project.name, 'montage');
    }
    showToast(t(lang, 'تم حفظ مشروع المونتاج.', 'Montage project saved.'));
  };

  const getMediaElement = useCallback((clip: MontageClip): HTMLImageElement | HTMLVideoElement => {
    let el = mediaCacheRef.current.get(clip.src);
    if (!el) {
      if (clip.kind === 'video') {
        const v = document.createElement('video');
        v.src = clip.src;
        v.muted = true;
        v.playsInline = true;
        v.preload = 'auto';
        el = v;
      } else {
        const im = new Image();
        im.src = clip.src;
        el = im;
      }
      mediaCacheRef.current.set(clip.src, el);
    }
    return el;
  }, []);

  const renderFrame = useCallback(
    (ctx: CanvasRenderingContext2D, w: number, h: number, timeMs: number) => {
      if (!project) return;
      ctx.save();
      ctx.clearRect(0, 0, w, h);
      ctx.fillStyle = '#03050a';
      ctx.fillRect(0, 0, w, h);

      const activeFx = project.effects
        .filter((e) => timeMs >= e.startMs && timeMs <= e.startMs + e.durationMs)
        .map((e) => ({ e, preset: CATALOG.effects.find((p) => p.id === e.effectId) }))
        .filter((x): x is { e: typeof x.e; preset: NonNullable<typeof x.preset> } => Boolean(x.preset));

      const drawClipLayer = (clip: MontageClip) => {
        if (timeMs < clip.startMs || timeMs > clip.startMs + clip.durationMs) return;
        const el = getMediaElement(clip);
        const localMs = timeMs - clip.startMs;
        const normT = localMs / Math.max(1, clip.durationMs);
        const curSpeed = sampleSpeedAt(clip.speedCurve, clip.speed, normT);
        if (el instanceof HTMLVideoElement) {
          const targetSec = Math.max(
            0,
            Math.min(
              (el.duration || clip.sourceDurationMs / 1000) - 0.04,
              clip.reversed
                ? (clip.trimEndMs - localMs * curSpeed) / 1000
                : (clip.trimStartMs + localMs * curSpeed) / 1000,
            ),
          );
          if (Math.abs(el.currentTime - targetSec) > 0.09 && el.readyState >= 1) {
            try { el.currentTime = targetSec; } catch { /* ignore */ }
          }
          if (el.readyState < 2) return;
        } else if (!el.complete || el.naturalWidth === 0) {
          return;
        }

        const kf = evaluateKeyframes(clip.keyframes, timeMs);
        const track = project.tracks.find((tr) => tr.id === clip.motionTrackId);
        const tracked = sampleTrackAt(track, timeMs);

        let fxTx = 0, fxTy = 0, fxScale = 1, fxRot = 0, fxSkew = 0;
        if (clip.track === 'video') {
          for (const { e, preset } of activeFx) {
            const pre = computeEffectPreTransform({ preset, timeMs: timeMs - e.startMs, durationMs: e.durationMs, intensity: e.intensity, speed: e.speed, dirDeg: e.dirDeg, tint: e.tint }, w, h);
            fxTx += pre.tx; fxTy += pre.ty; fxScale *= pre.scale; fxRot += pre.rot; fxSkew += pre.skewX;
          }
        }

        const stabScale = clip.stabilize ? 1.08 : 1;
        const baseScale = (clip.track === 'pip' ? 0.42 : 1) * kf.scale * fxScale * stabScale;
        const cx = (tracked ? tracked.x * w : w / 2) + kf.x * w * 0.5 + fxTx;
        const cy = (tracked ? tracked.y * h : h / 2) + kf.y * h * 0.5 + fxTy;
        const nw = el instanceof HTMLVideoElement ? el.videoWidth || w : el.naturalWidth || w;
        const nh = el instanceof HTMLVideoElement ? el.videoHeight || h : el.naturalHeight || h;
        const cover = Math.max(w / nw, h / nh);
        const dw = nw * cover;
        const dh = nh * cover;

        ctx.save();
        ctx.globalAlpha = kf.opacity;
        ctx.filter = buildGradingFilter(clip.grading, project.smartHdr);
        ctx.translate(cx, cy);
        ctx.rotate(((clip.rotation + kf.rotation + fxRot) * Math.PI) / 180);
        if (Math.abs(fxSkew) > 0.001) ctx.transform(1, 0, fxSkew, 1, 0, 0);
        ctx.scale(baseScale * (clip.flipH ? -1 : 1), baseScale * (clip.flipV ? -1 : 1));
        ctx.drawImage(el, -dw / 2, -dh / 2, dw, dh);
        ctx.restore();

        if (clip.chromaKey.enabled || clip.removeBg) {
          applyChromaOrCutout(ctx, w, h, clip.chromaKey, clip.removeBg, clip.removeBgTolerance);
        }
        applyGradingOverlays(ctx, w, h, clip.grading, project.smartHdr);
      };

      project.clips.filter((c) => c.track === 'video').forEach(drawClipLayer);
      project.clips.filter((c) => c.track === 'pip').forEach(drawClipLayer);

      // Post-process effects
      for (const { e, preset } of activeFx) {
        renderEffectPass(ctx, w, h, {
          preset,
          timeMs: timeMs - e.startMs,
          durationMs: e.durationMs,
          intensity: e.intensity,
          speed: e.speed,
          dirDeg: e.dirDeg,
          tint: e.tint,
        });
      }

      // Texts
      for (const tx of project.texts) {
        if (timeMs < tx.startMs || timeMs > tx.startMs + tx.durationMs) continue;
        const kf = evaluateKeyframes(tx.keyframes, timeMs);
        const tracked = sampleTrackAt(project.tracks.find((tr) => tr.id === tx.motionTrackId), timeMs);
        drawAnimatedText(ctx, tx, w, h, timeMs - tx.startMs, kf, tracked);
      }

      // Stickers
      for (const st of project.stickers) {
        if (timeMs < st.startMs || timeMs > st.startMs + st.durationMs) continue;
        const kf = evaluateKeyframes(st.keyframes, timeMs);
        const tracked = sampleTrackAt(project.tracks.find((tr) => tr.id === st.motionTrackId), timeMs);
        ctx.save();
        ctx.globalAlpha = st.opacity * kf.opacity;
        ctx.translate((tracked ? tracked.x : st.x) * w + kf.x * w * 0.5, (tracked ? tracked.y : st.y) * h + kf.y * h * 0.5);
        ctx.rotate(((st.rotation + kf.rotation) * Math.PI) / 180);
        ctx.scale(st.scale * kf.scale, st.scale * kf.scale);
        ctx.font = `${Math.round(h * 0.14)}px sans-serif`;
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillText(st.emoji, 0, 0);
        ctx.restore();
      }

      // Tracking box preview
      if (tab === 'tracking') {
        ctx.save();
        ctx.strokeStyle = '#00e676';
        ctx.lineWidth = 2;
        ctx.strokeRect((trackBox.x - trackBox.w / 2) * w, (trackBox.y - trackBox.h / 2) * h, trackBox.w * w, trackBox.h * h);
        ctx.restore();
      }

      if (project.watermarkEnabled) {
        drawCanvasWatermark(ctx, w, h, project.watermarkLabel, timeMs, logoImgRef.current);
      }
      ctx.restore();
    },
    [project, getMediaElement, tab, trackBox],
  );

  // Playback loop
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || !project) return;
    const { w, h } = aspectDimensions(project.aspectRatio, 420);
    if (canvas.width !== w) canvas.width = w;
    if (canvas.height !== h) canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    if (!playing) {
      renderFrame(ctx, w, h, playheadMs);
      return;
    }
    let raf = 0;
    let last = performance.now();
    const tick = (now: number) => {
      const dt = now - last;
      last = now;
      const next = playheadRef.current + dt;
      if (next >= totalDurationMs) {
        setPlayheadMs(0);
        setPlaying(false);
        return;
      }
      setPlayheadMs(next);
      renderFrame(ctx, w, h, next);
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [playing, project, playheadMs, totalDurationMs, renderFrame]);

  // Sync audio elements during play
  useEffect(() => {
    if (!project) return;
    for (const a of project.audios) {
      let el = audioCacheRef.current.get(a.src);
      if (!el) {
        el = new Audio(a.src);
        audioCacheRef.current.set(a.src, el);
      }
      el.volume = a.muted ? 0 : a.volume;
      if (playing && playheadMs >= a.startMs && playheadMs <= a.startMs + a.durationMs) {
        if (el.paused) {
          el.currentTime = Math.max(0, (playheadMs - a.startMs) / 1000);
          void el.play().catch(() => {});
        }
      } else if (!el.paused) {
        el.pause();
      }
    }
  }, [playing, project, playheadMs]);

  const handleImportMedia = (file: File, track: 'video' | 'pip') => {
    if (!project) return;
    const isVideo = file.type.startsWith('video/');
    const url = URL.createObjectURL(file);
    const addClip = (durMs: number) => {
      const lastEnd = track === 'video' ? project.clips.filter((c) => c.track === 'video').reduce((m, c) => Math.max(m, c.startMs + c.durationMs), 0) : playheadMs;
      const clip: MontageClip = {
        id: uid('clip'),
        track,
        kind: isVideo ? 'video' : 'image',
        name: file.name,
        src: url,
        sourceDurationMs: durMs,
        trimStartMs: 0,
        trimEndMs: durMs,
        startMs: lastEnd,
        durationMs: durMs,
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
        grading: { ...DEFAULT_GRADING },
        keyframes: [],
      };
      updateProject((p) => ({ ...p, clips: [...p.clips, clip] }));
      setSelected({ kind: 'clip', id: clip.id });
    };
    if (isVideo) {
      const v = document.createElement('video');
      v.src = url;
      v.onloadedmetadata = () => addClip(Math.max(500, Math.round((v.duration || 5) * 1000)));
    } else {
      addClip(4000);
    }
  };

  const handleImportAudio = async (file: File) => {
    const url = URL.createObjectURL(file);
    const a = new Audio(url);
    a.onloadedmetadata = () => {
      const dur = Math.max(500, Math.round((a.duration || 8) * 1000));
      updateProject((p) => ({
        ...p,
        audios: [...p.audios, { id: uid('aud'), name: file.name, src: url, startMs: playheadMs, durationMs: dur, volume: 0.85, muted: false, fadeInMs: 200, fadeOutMs: 400, denoise: false, bassDb: 0, trebleDb: 0 }],
      }));
    };
  };

  const runBeatDetection = async () => {
    if (!project || project.audios.length === 0) {
      showToast(t(lang, 'أضف ملفاً صوتياً أولاً لاكتشاف الإيقاع.', 'Add an audio track first to detect beats.'));
      return;
    }
    try {
      const resp = await fetch(project.audios[0].src);
      const buf = await resp.arrayBuffer();
      const actx = new AudioContext();
      const decoded = await actx.decodeAudioData(buf);
      const ch = decoded.getChannelData(0);
      const copy = new Float32Array(ch);
      const worker = new Worker(new URL('../workers/motionTrack.worker.ts', import.meta.url), { type: 'module' });
      worker.onmessage = (ev) => {
        if (ev.data.type === 'beats_done') {
          updateProject((p) => ({ ...p, beatMarkersMs: ev.data.beats }));
          showToast(t(lang, `تم اكتشاف ${ev.data.beats.length} نبضة إيقاع.`, `Detected ${ev.data.beats.length} beats.`));
          worker.terminate();
        }
      };
      worker.postMessage({ type: 'beats', sampleRate: decoded.sampleRate, pcm: copy.buffer, sensitivity: 1.42 }, [copy.buffer]);
      await actx.close();
    } catch {
      showToast(t(lang, 'تعذر تحليل الصوت.', 'Could not analyze audio.'));
    }
  };

  const runAutoTrack = async (algo: 'sad' | 'face') => {
    if (!project || trackingBusy) return;
    setTrackingBusy(true);
    try {
      const off = document.createElement('canvas');
      const sw = 160;
      const sh = 90;
      off.width = sw;
      off.height = sh;
      const octx = off.getContext('2d', { willReadFrequently: true });
      if (!octx) return;

      const stepMs = 220;
      const maxSpan = Math.min(totalDurationMs, 6000);
      const frames: { timeMs: number; gray: ArrayBuffer }[] = [];
      const transfers: ArrayBuffer[] = [];

      for (let ms = 0; ms <= maxSpan; ms += stepMs) {
        renderFrame(octx, sw, sh, ms);
        const img = octx.getImageData(0, 0, sw, sh).data;
        const gray = new Uint8Array(sw * sh);
        for (let i = 0, j = 0; i < img.length; i += 4, j++) {
          gray[j] = Math.round(img[i] * 0.299 + img[i + 1] * 0.587 + img[i + 2] * 0.114);
        }
        frames.push({ timeMs: ms, gray: gray.buffer });
        transfers.push(gray.buffer);
      }

      if (algo === 'face' && 'FaceDetector' in window) {
        const FaceDet = (window as unknown as { FaceDetector: new () => { detect: (s: HTMLCanvasElement) => Promise<{ boundingBox: DOMRectReadOnly }[]> } }).FaceDetector;
        const det = new FaceDet();
        const samples: MotionTrackSample[] = [];
        for (let ms = 0; ms <= maxSpan; ms += stepMs) {
          renderFrame(octx, sw, sh, ms);
          const faces = await det.detect(off);
          if (faces[0]) {
            const b = faces[0].boundingBox;
            samples.push({ timeMs: ms, x: (b.x + b.width / 2) / sw, y: (b.y + b.height / 2) / sh, w: b.width / sw, h: b.height / sh, confidence: 0.95 });
          }
        }
        if (samples.length > 0) {
          const id = uid('trk');
          updateProject((p) => ({ ...p, tracks: [...p.tracks, { id, label: `Face #${p.tracks.length + 1}`, clipId: p.clips[0]?.id || '', mode: 'face', samples }] }));
          setSelectedTrackId(id);
          setTrackingBusy(false);
          return;
        }
      }

      const worker = new Worker(new URL('../workers/motionTrack.worker.ts', import.meta.url), { type: 'module' });
      worker.onmessage = (ev) => {
        if (ev.data.type === 'track_done') {
          const id = uid('trk');
          updateProject((p) => ({
            ...p,
            tracks: [...p.tracks, { id, label: `Track #${p.tracks.length + 1}`, clipId: p.clips[0]?.id || '', mode: 'sad', samples: ev.data.samples }],
          }));
          setSelectedTrackId(id);
          showToast(t(lang, `تم تتبع ${ev.data.samples.length} إطار بنجاح.`, `Tracked ${ev.data.samples.length} frames.`));
          worker.terminate();
          setTrackingBusy(false);
        }
      };
      worker.postMessage({ type: 'track', width: sw, height: sh, frames, box: trackBox }, transfers);
    } catch {
      setTrackingBusy(false);
    }
  };

  const startExport = async () => {
    if (!project) return;
    setShowExport(false);
    setPlaying(false);
    const { w, h } = aspectDimensions(project.aspectRatio, exportRes);
    const outCanvas = document.createElement('canvas');
    outCanvas.width = w;
    outCanvas.height = h;
    const octx = outCanvas.getContext('2d');
    if (!octx) return;

    const mime = MediaRecorder.isTypeSupported('video/mp4')
      ? 'video/mp4'
      : MediaRecorder.isTypeSupported('video/webm;codecs=vp9')
        ? 'video/webm;codecs=vp9'
        : 'video/webm';
    const ext = mime.includes('mp4') ? 'mp4' : 'webm';
    const stream = outCanvas.captureStream(exportFps);
    const chunks: Blob[] = [];
    const recorder = new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: exportRes >= 1080 ? 8_000_000 : 4_000_000 });
    recorder.ondataavailable = (e) => { if (e.data.size > 0) chunks.push(e.data); };
    recorder.onstop = () => {
      const blob = new Blob(chunks, { type: mime });
      const url = URL.createObjectURL(blob);
      setBgExport({
        active: false,
        projectName: project.name,
        progress: 100,
        statusText: t(lang, `اكتمل التصدير (${(blob.size / 1048576).toFixed(1)} MB)`, `Export ready (${(blob.size / 1048576).toFixed(1)} MB)`),
        downloadUrl: url,
        fileName: `${project.name}.${ext}`,
      });
    };

    recorder.start();
    const totalFrames = Math.max(1, Math.ceil((totalDurationMs / 1000) * exportFps));
    const step = 1000 / exportFps;
    for (let i = 0; i <= totalFrames; i++) {
      const ms = Math.min(totalDurationMs, i * step);
      renderFrame(octx, w, h, ms);
      if (i % 4 === 0) {
        setBgExport({
          active: true,
          projectName: project.name,
          progress: Math.round((i / totalFrames) * 100),
          statusText: `${exportRes}p • ${exportFps}fps • ${Math.round((i / totalFrames) * 100)}%`,
        });
      }
      await new Promise((r) => setTimeout(r, Math.max(8, Math.round(step * 0.55))));
    }
    recorder.stop();
  };

  const runEditAi = () => {
    if (!project || !editAiInput.trim()) return;
    const actions = parseEditAiCommand(editAiInput);
    let executed = 0;
    for (const act of actions) {
      if (act.type === 'set_aspect') { updateProject((p) => ({ ...p, aspectRatio: act.ratio })); executed++; }
      else if (act.type === 'toggle_watermark') { updateProject((p) => ({ ...p, watermarkEnabled: act.enabled ?? !p.watermarkEnabled })); executed++; }
      else if (act.type === 'toggle_hdr') { updateProject((p) => ({ ...p, smartHdr: act.enabled })); executed++; }
      else if (act.type === 'mute_all') { updateProject((p) => ({ ...p, clips: p.clips.map((c) => ({ ...c, muted: act.muted })), audios: p.audios.map((a) => ({ ...a, muted: act.muted })) })); executed++; }
      else if (act.type === 'set_speed') { updateProject((p) => ({ ...p, clips: p.clips.map((c, i) => (selected?.kind === 'clip' ? c.id === selected.id : i === 0) ? { ...c, speed: act.speed } : c) })); executed++; }
      else if (act.type === 'set_lut') { updateProject((p) => ({ ...p, clips: p.clips.map((c) => ({ ...c, grading: { ...c.grading, lut: act.lut } })) })); executed++; }
      else if (act.type === 'add_text') {
        const tpl = CATALOG.textTemplates[0];
        updateProject((p) => ({
          ...p,
          texts: [...p.texts, { id: uid('txt'), text: act.text, templateId: tpl.id, fontFamily: 'ShamFont_CAIRO', fontSize: 38, color: '#f3f4f6', bgColor: 'rgba(6,9,15,0.55)', strokeColor: '#000', strokeWidth: 1, shadowColor: 'rgba(0,0,0,0.7)', shadowRadius: 8, bold: true, letterSpacing: 0, animation: 'FADE_UP', animSpeed: 1, startMs: playheadMs, durationMs: 2800, x: 0.5, y: 0.78, scale: 1, rotation: 0, opacity: 1, keyframes: [] }],
        }));
        executed++;
      } else if (act.type === 'apply_effect') {
        const fx = CATALOG.effects.find((x) => `${x.id} ${x.titleEn} ${x.titleAr}`.toLowerCase().includes(act.query));
        if (fx) {
          updateProject((p) => ({ ...p, effects: [...p.effects, { id: uid('afx'), effectId: fx.id, startMs: playheadMs, durationMs: fx.durMs, intensity: fx.intensity, speed: fx.speed, dirDeg: fx.dirDeg, tint: fx.tint }] }));
          executed++;
        }
      } else if (act.type === 'add_zoom_keyframe') {
        updateProject((p) => ({
          ...p,
          clips: p.clips.map((c, i) => i === 0 ? {
            ...c,
            keyframes: [
              { id: uid('kf'), timeMs: c.startMs, x: 0, y: 0, scale: act.from, rotation: 0, opacity: 1, easing: 'EASE_IN_OUT', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
              { id: uid('kf'), timeMs: c.startMs + c.durationMs, x: 0, y: 0, scale: act.to, rotation: 0, opacity: 1, easing: 'EASE_IN_OUT', cx1: 0.25, cy1: 0.1, cx2: 0.25, cy2: 1 },
            ],
          } : c),
        }));
        executed++;
      } else if (act.type === 'detect_beats') { void runBeatDetection(); executed++; }
    }
    showToast(executed > 0 ? t(lang, `تم تنفيذ ${executed} أمر مونتاج!`, `Executed ${executed} edit command(s)!`) : t(lang, 'جرّب: أضف نص "مرحباً"، اجعل السرعة 0.5x، أضف مؤثر نيون، 9:16', 'Try: add text "Hello", speed 0.5x, neon effect, 9:16'));
    setEditAiInput('');
  };

  const toggleAutoCaption = () => {
    const SR = (window as unknown as { SpeechRecognition?: new () => { lang: string; continuous: boolean; onresult: (e: { results: ArrayLike<{ 0: { transcript: string } }> }) => void; onend: () => void; start: () => void; stop: () => void }; webkitSpeechRecognition?: new () => { lang: string; continuous: boolean; onresult: (e: { results: ArrayLike<{ 0: { transcript: string } }> }) => void; onend: () => void; start: () => void; stop: () => void } }).SpeechRecognition ??
      (window as unknown as { webkitSpeechRecognition?: new () => { lang: string; continuous: boolean; onresult: (e: { results: ArrayLike<{ 0: { transcript: string } }> }) => void; onend: () => void; start: () => void; stop: () => void } }).webkitSpeechRecognition;
    if (!SR) {
      showToast(t(lang, 'المتصفح لا يدعم Web Speech API للتفريغ التلقائي.', 'Browser does not support Web Speech API.'));
      return;
    }
    const rec = new SR();
    rec.lang = lang === 'en' ? 'en-US' : 'ar-SA';
    rec.continuous = false;
    setCaptioning(true);
    rec.onresult = (e) => {
      const txt = e.results[0]?.[0]?.transcript || '';
      if (txt) {
        updateProject((p) => ({
          ...p,
          texts: [...p.texts, { id: uid('cap'), text: txt, templateId: 'cap', fontFamily: 'ShamFont_CAIRO', fontSize: 28, color: '#fff', bgColor: 'rgba(0,0,0,0.68)', strokeColor: '#000', strokeWidth: 0, shadowColor: '#000', shadowRadius: 4, bold: true, letterSpacing: 0, animation: 'FADE_IN_OUT', animSpeed: 1, startMs: playheadMs, durationMs: 2600, x: 0.5, y: 0.86, scale: 1, rotation: 0, opacity: 1, keyframes: [] }],
        }));
      }
    };
    rec.onend = () => setCaptioning(false);
    rec.start();
  };

  if (!project) return null;

  const selClip = selected?.kind === 'clip' ? project.clips.find((c) => c.id === selected.id) ?? null : null;
  const selEffect = selected?.kind === 'effect' ? project.effects.find((e) => e.id === selected.id) ?? null : null;
  const selText = selected?.kind === 'text' ? project.texts.find((x) => x.id === selected.id) ?? null : null;
  const selSticker = selected?.kind === 'sticker' ? project.stickers.find((s) => s.id === selected.id) ?? null : null;
  const selAudio = selected?.kind === 'audio' ? project.audios.find((a) => a.id === selected.id) ?? null : null;

  const updateSelClip = (patch: Partial<MontageClip>) => {
    if (!selClip) return;
    updateProject((p) => ({ ...p, clips: p.clips.map((c) => (c.id === selClip.id ? { ...c, ...patch } : c)) }));
  };

  const deleteSelected = () => {
    if (!selected) return;
    updateProject((p) => ({
      ...p,
      clips: selected.kind === 'clip' ? p.clips.filter((c) => c.id !== selected.id) : p.clips,
      effects: selected.kind === 'effect' ? p.effects.filter((e) => e.id !== selected.id) : p.effects,
      texts: selected.kind === 'text' ? p.texts.filter((x) => x.id !== selected.id) : p.texts,
      stickers: selected.kind === 'sticker' ? p.stickers.filter((s) => s.id !== selected.id) : p.stickers,
      audios: selected.kind === 'audio' ? p.audios.filter((a) => a.id !== selected.id) : p.audios,
    }));
    setSelected(null);
  };

  const splitSelectedClip = () => {
    if (!selClip) return;
    if (playheadMs <= selClip.startMs + 200 || playheadMs >= selClip.startMs + selClip.durationMs - 200) return;
    const leftDur = playheadMs - selClip.startMs;
    const rightDur = selClip.durationMs - leftDur;
    const right: MontageClip = {
      ...selClip,
      id: uid('clip'),
      startMs: playheadMs,
      durationMs: rightDur,
      trimStartMs: selClip.trimStartMs + leftDur * selClip.speed,
      keyframes: [],
    };
    updateProject((p) => ({
      ...p,
      clips: p.clips.flatMap((c) => (c.id === selClip.id ? [{ ...c, durationMs: leftDur, trimEndMs: c.trimStartMs + leftDur * c.speed }, right] : [c])),
    }));
  };

  const kfTarget = selClip
    ? { label: selClip.name, kfs: selClip.keyframes, bound: selClip.motionTrackId, setKfs: (kfs: MontageClip['keyframes']) => updateSelClip({ keyframes: kfs }), bind: (id: string | undefined) => updateSelClip({ motionTrackId: id }) }
    : selText
      ? { label: selText.text.slice(0, 20), kfs: selText.keyframes, bound: selText.motionTrackId, setKfs: (kfs: MontageClip['keyframes']) => updateProject((p) => ({ ...p, texts: p.texts.map((x) => (x.id === selText.id ? { ...x, keyframes: kfs } : x)) })), bind: (id: string | undefined) => updateProject((p) => ({ ...p, texts: p.texts.map((x) => (x.id === selText.id ? { ...x, motionTrackId: id } : x)) })) }
      : selSticker
        ? { label: selSticker.emoji, kfs: selSticker.keyframes, bound: selSticker.motionTrackId, setKfs: (kfs: MontageClip['keyframes']) => updateProject((p) => ({ ...p, stickers: p.stickers.map((s) => (s.id === selSticker.id ? { ...s, keyframes: kfs } : s)) })), bind: (id: string | undefined) => updateProject((p) => ({ ...p, stickers: p.stickers.map((s) => (s.id === selSticker.id ? { ...s, motionTrackId: id } : s)) })) }
        : null;

  return (
    <div className="studio-shell">
      {/* Top Toolbar */}
      <div className="studio-toolbar">
        <div className="row-wrap">
          <Film size={19} color="var(--emerald)" />
          <input className="input" style={{ width: 155, padding: '6px 8px', fontSize: '0.84rem' }} value={project.name} onChange={(e) => updateProject((p) => ({ ...p, name: e.target.value }))} />
          <select
            className="select"
            style={{ width: 'auto', padding: '6px 8px', fontSize: '0.8rem' }}
            defaultValue=""
            onChange={(e) => {
              if (!e.target.value) return;
              const np = createStarterProject(e.target.value === 'blank' ? undefined : e.target.value);
              setProjects((prev) => [np, ...prev]);
              setActiveId(np.id);
              setPlayheadMs(0);
              e.target.value = '';
            }}
          >
            <option value="">{t(lang, '+ قالب جاهز (6)', '+ Template (6)')}</option>
            <option value="blank">{t(lang, 'مشروع فارغ', 'Blank Project')}</option>
            {VIDEO_PROJECT_TEMPLATES.map((tpl) => (
              <option key={tpl.id} value={tpl.id}>{lang === 'en' ? tpl.titleEn : tpl.titleAr}</option>
            ))}
          </select>
          <select className="select" style={{ width: 'auto', padding: '6px 8px', fontSize: '0.8rem' }} value={project.aspectRatio} onChange={(e) => updateProject((p) => ({ ...p, aspectRatio: e.target.value as AspectRatioKey }))}>
            {(['16:9', '9:16', '1:1', '4:3', '4:5'] as AspectRatioKey[]).map((r) => (
              <option key={r} value={r}>{r}</option>
            ))}
          </select>
        </div>

        <div className="row-wrap">
          <input ref={mediaInputRef} type="file" accept="video/*,image/*" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) handleImportMedia(f, 'video'); e.target.value = ''; }} />
          <input ref={pipInputRef} type="file" accept="video/*,image/*" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) handleImportMedia(f, 'pip'); e.target.value = ''; }} />
          <input ref={audioInputRef} type="file" accept="audio/*" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) void handleImportAudio(f); e.target.value = ''; }} />
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => mediaInputRef.current?.click()}><ImagePlus size={14} /> {t(lang, 'وسائط', 'Media')}</button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => pipInputRef.current?.click()}><Layers size={14} /> PIP</button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => audioInputRef.current?.click()}><Music size={14} /> {t(lang, 'صوت', 'Audio')}</button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => void persistProjects()}><Save size={14} /></button>
          <button type="button" className="btn btn-primary btn-sm" onClick={() => setShowExport(true)}><Download size={14} /> {t(lang, 'تصدير', 'Export')}</button>
        </div>
      </div>

      {/* Preview Canvas */}
      <div className="montage-preview-wrap">
        <canvas
          ref={canvasRef}
          className="montage-canvas"
          style={{ cursor: trackingArming ? 'crosshair' : 'default' }}
          onClick={(e) => {
            if (!trackingArming) return;
            const r = e.currentTarget.getBoundingClientRect();
            setTrackBox((b) => ({ ...b, x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height }));
            setTrackingArming(false);
          }}
        />
      </div>

      {/* Transport & Sham Edit AI bar */}
      <div className="row-between" style={{ padding: '6px 12px', background: 'var(--bg-surface)', borderTop: '1px solid var(--border-subtle)', flexWrap: 'wrap' }}>
        <div className="row">
          <button type="button" className="btn btn-primary btn-sm" onClick={() => setPlaying((p) => !p)}>
            {playing ? <Pause size={15} /> : <Play size={15} />}
          </button>
          <span className="mono" style={{ fontSize: '0.8rem' }}>{formatTimeMs(playheadMs)} / {formatTimeMs(totalDurationMs)}</span>
          <input className="range" style={{ width: 90 }} type="range" min={30} max={200} value={zoom} onChange={(e) => setZoom(+e.target.value)} aria-label="Timeline zoom" />
        </div>
        <div className="row" style={{ flex: 1, maxWidth: 420 }}>
          <Wand2 size={15} color="var(--emerald)" />
          <input
            className="input"
            style={{ padding: '6px 10px', fontSize: '0.8rem' }}
            placeholder={t(lang, 'Sham Edit AI: أضف نص "مرحباً"، سرعة 0.5x، مؤثر نيون...', 'Sham Edit AI: add text "Hi", 0.5x, neon effect...')}
            value={editAiInput}
            onChange={(e) => setEditAiInput(e.target.value)}
            onKeyDown={(e) => { if (e.key === 'Enter') runEditAi(); }}
          />
          <button type="button" className="btn btn-secondary btn-sm" onClick={runEditAi}>{t(lang, 'نفّذ', 'Run')}</button>
        </div>
      </div>

      {/* Multi-Track Timeline */}
      <MontageTimeline
        project={project}
        totalDurationMs={totalDurationMs}
        playheadMs={playheadMs}
        zoom={zoom}
        selected={selected}
        lang={lang}
        onSeek={(ms) => { setPlaying(false); setPlayheadMs(ms); }}
        onSelect={setSelected}
      />

      {/* Tool Tabs */}
      <div className="chip-row" style={{ padding: '8px 12px', background: 'var(--bg-obsidian)', borderTop: '1px solid var(--border-subtle)' }}>
        {(
          [
            ['edit', 'التعديل', 'Edit'],
            ['speed', 'السرعة', 'Speed'],
            ['color', 'الألوان والعزل', 'Color & Key'],
            ['keyframes', 'Keyframes', 'Keyframes'],
            ['tracking', 'تتبع الحركة', 'Tracking'],
            ['effects', 'المؤثرات (301)', 'Effects (301)'],
            ['text', 'النصوص والخطوط', 'Text & Fonts'],
            ['stickers', 'الملصقات', 'Stickers'],
            ['audio_ai', 'الصوت والذكاء', 'Audio & AI'],
          ] as [ToolTab, string, string][]
        ).map(([id, ar, en]) => (
          <button key={id} type="button" className={`chip ${tab === id ? 'active' : ''}`} onClick={() => setTab(id)}>
            {lang === 'en' ? en : ar}
          </button>
        ))}
      </div>

      {/* Active Tool Drawer */}
      <div style={{ padding: '10px 14px 16px', background: 'var(--bg-surface)', maxHeight: 260, overflowY: 'auto', borderTop: '1px solid var(--border-subtle)' }}>
        {tab === 'edit' && (
          <div className="row-wrap">
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={splitSelectedClip}><Scissors size={14} /> {t(lang, 'تقسيم', 'Split')}</button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateProject((p) => ({ ...p, clips: [...p.clips, { ...selClip, id: uid('clip'), startMs: selClip.startMs + selClip.durationMs }] }))}><Copy size={14} /> {t(lang, 'تكرار', 'Duplicate')}</button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateSelClip({ rotation: (selClip.rotation + 90) % 360 })}><RotateCw size={14} /> 90°</button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateSelClip({ flipH: !selClip.flipH })}><FlipHorizontal size={14} /></button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateSelClip({ flipV: !selClip.flipV })}><FlipVertical size={14} /></button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateSelClip({ reversed: !selClip.reversed })}>{selClip?.reversed ? '⏪ Reversed' : '⏩ Reverse'}</button>
            <button type="button" className="btn btn-secondary btn-sm" disabled={!selClip} onClick={() => selClip && updateSelClip({ stabilize: !selClip.stabilize })}>{selClip?.stabilize ? '✓ ' : ''}{t(lang, 'تثبيت', 'Stabilize')}</button>
            <button type="button" className={`btn btn-sm ${project.watermarkEnabled ? 'btn-primary' : 'btn-secondary'}`} onClick={() => updateProject((p) => ({ ...p, watermarkEnabled: !p.watermarkEnabled }))}>SHOR AI WM</button>
            <button type="button" className="btn btn-danger btn-sm" disabled={!selected} onClick={deleteSelected}><Trash2 size={14} /> {t(lang, 'حذف المحدد', 'Delete')}</button>
          </div>
        )}

        {tab === 'speed' && (
          <div className="stack-sm">
            {selClip ? (
              <>
                <div className="grid-3">
                  <label className="stack-sm" style={{ fontSize: '0.8rem' }}>
                    {t(lang, 'السرعة', 'Speed')}: {selClip.speed.toFixed(1)}x (0.1x–100x)
                    <input className="range" type="range" min={0.1} max={10} step={0.1} value={Math.min(10, selClip.speed)} onChange={(e) => updateSelClip({ speed: +e.target.value })} />
                    <input className="input" type="number" min={0.1} max={100} step={0.1} value={selClip.speed} onChange={(e) => updateSelClip({ speed: Math.max(0.1, Math.min(100, +e.target.value || 1)) })} />
                  </label>
                  <label className="stack-sm" style={{ fontSize: '0.8rem' }}>
                    {t(lang, 'الحركة البطيئة', 'Slow-Mo Mode')}
                    <select className="select" value={selClip.slowMo} onChange={(e) => updateSelClip({ slowMo: e.target.value as SlowMoMode })}>
                      <option value="NONE">NONE</option>
                      <option value="FRAME_BLEND">FRAME_BLEND</option>
                      <option value="OPTICAL_FLOW">OPTICAL_FLOW</option>
                    </select>
                  </label>
                  <div className="stack-sm" style={{ fontSize: '0.8rem' }}>
                    {t(lang, 'منحنيات سريعة', 'Speed Curves')}
                    <div className="chip-wrap">
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => updateSelClip({ speedCurve: [] })}>Normal</button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => updateSelClip({ speedCurve: [{ t: 0, speed: 2 }, { t: 0.5, speed: 0.4 }, { t: 1, speed: 2 }] })}>Hero</button>
                      <button type="button" className="btn btn-secondary btn-sm" onClick={() => updateSelClip({ speedCurve: [{ t: 0, speed: 0.5 }, { t: 0.7, speed: 3 }, { t: 1, speed: 1 }] })}>Bullet</button>
                    </div>
                  </div>
                </div>
              </>
            ) : <p className="muted">{t(lang, 'اختر مقطعاً أولاً.', 'Select a clip first.')}</p>}
          </div>
        )}

        {tab === 'color' && selClip && (
          <div className="stack-sm">
            <div className="chip-row">
              {LUT_PRESETS.map((l) => (
                <button key={l.id} type="button" className={`chip ${selClip.grading.lut === l.id ? 'active' : ''}`} onClick={() => updateSelClip({ grading: { ...selClip.grading, lut: l.id } })}>
                  {lang === 'en' ? l.en : l.ar}
                </button>
              ))}
              <button type="button" className={`chip ${project.smartHdr ? 'active' : ''}`} onClick={() => updateProject((p) => ({ ...p, smartHdr: !p.smartHdr }))}>
                <Sparkles size={12} /> Smart HDR
              </button>
            </div>
            <div className="grid-4">
              {(['brightness', 'contrast', 'saturation', 'exposure', 'temperature', 'vignette', 'sharpen'] as const).map((k) => (
                <label key={k} className="stack-sm" style={{ fontSize: '0.74rem' }}>
                  {k}: {selClip.grading[k].toFixed(2)}
                  <input className="range" type="range" min={k === 'vignette' || k === 'sharpen' ? 0 : -1} max={1} step={0.05} value={selClip.grading[k]} onChange={(e) => updateSelClip({ grading: { ...selClip.grading, [k]: +e.target.value } })} />
                </label>
              ))}
            </div>
            <div className="row-wrap">
              <button type="button" className={`btn btn-sm ${selClip.chromaKey.enabled ? 'btn-primary' : 'btn-secondary'}`} onClick={() => updateSelClip({ chromaKey: { ...selClip.chromaKey, enabled: !selClip.chromaKey.enabled } })}>
                Chroma Key
              </button>
              <input type="color" value={selClip.chromaKey.color} onChange={(e) => updateSelClip({ chromaKey: { ...selClip.chromaKey, color: e.target.value } })} />
              <button type="button" className={`btn btn-sm ${selClip.removeBg ? 'btn-primary' : 'btn-secondary'}`} onClick={() => updateSelClip({ removeBg: !selClip.removeBg })}>
                {t(lang, 'عزل الخلفية (محلي)', 'Remove BG (Local)')}
              </button>
            </div>
          </div>
        )}

        {(tab === 'keyframes' || tab === 'tracking') && (
          <KeyframeAndTrackPanel
            mode={tab}
            lang={lang}
            playheadMs={playheadMs}
            targetLabel={kfTarget?.label ?? null}
            keyframes={kfTarget?.kfs ?? []}
            onChangeKeyframes={(next) => kfTarget?.setKfs(next)}
            trackingArming={trackingArming}
            onToggleArmTracking={() => setTrackingArming((a) => !a)}
            onRunAutoTrack={(algo) => void runAutoTrack(algo)}
            trackingBusy={trackingBusy}
            tracks={project.tracks}
            selectedTrackId={selectedTrackId}
            onSelectTrack={setSelectedTrackId}
            onBindTrack={(id) => kfTarget?.bind(id)}
            boundTrackId={kfTarget?.bound}
            onDeleteTrack={(id) => updateProject((p) => ({ ...p, tracks: p.tracks.filter((x) => x.id !== id) }))}
            onNudgeTrackSample={(id, dx, dy) =>
              updateProject((p) => ({
                ...p,
                tracks: p.tracks.map((tr) =>
                  tr.id === id
                    ? { ...tr, samples: tr.samples.map((s) => (Math.abs(s.timeMs - playheadMs) < 350 ? { ...s, x: s.x + dx, y: s.y + dy } : s)) }
                    : tr,
                ),
              }))
            }
          />
        )}

        {tab === 'effects' && (
          <EffectsDrawer
            lang={lang}
            favorites={settings.favoriteEffectIds}
            selectedEffect={selEffect}
            onToggleFavorite={(id) =>
              updateSettings({
                favoriteEffectIds: settings.favoriteEffectIds.includes(id)
                  ? settings.favoriteEffectIds.filter((x) => x !== id)
                  : [...settings.favoriteEffectIds, id],
              })
            }
            onApply={(preset) => {
              const afx = { id: uid('afx'), effectId: preset.id, startMs: playheadMs, durationMs: preset.durMs || 2000, intensity: preset.intensity, speed: preset.speed, dirDeg: preset.dirDeg, tint: preset.tint };
              updateProject((p) => ({ ...p, effects: [...p.effects, afx] }));
              setSelected({ kind: 'effect', id: afx.id });
            }}
            onUpdateSelected={(patch) =>
              selEffect && updateProject((p) => ({ ...p, effects: p.effects.map((e) => (e.id === selEffect.id ? { ...e, ...patch } : e)) }))
            }
          />
        )}

        {tab === 'text' && (
          <TextAndFontsDrawer
            lang={lang}
            selectedText={selText}
            favoriteFonts={settings.favoriteFontKeys}
            customFonts={settings.customFonts}
            onAddTemplate={(tpl) => {
              const tx = {
                id: uid('txt'),
                text: lang === 'en' ? tpl.sampleEn : tpl.sampleAr,
                templateId: tpl.id,
                fontFamily: `ShamFont_${tpl.fontKey}`,
                fontSize: tpl.fontSize,
                color: tpl.textColor,
                bgColor: tpl.bgColor,
                strokeColor: tpl.strokeColor,
                strokeWidth: tpl.strokeWidth,
                shadowColor: tpl.shadowColor,
                shadowRadius: tpl.shadowRadius,
                bold: tpl.bold,
                letterSpacing: tpl.letterSpacing,
                animation: tpl.animation,
                animSpeed: tpl.animSpeed,
                startMs: playheadMs,
                durationMs: tpl.durationMs,
                x: 0.5,
                y: 0.72,
                scale: 1,
                rotation: 0,
                opacity: 1,
                keyframes: [],
              };
              updateProject((p) => ({ ...p, texts: [...p.texts, tx] }));
              setSelected({ kind: 'text', id: tx.id });
            }}
            onUpdateText={(patch) =>
              selText && updateProject((p) => ({ ...p, texts: p.texts.map((x) => (x.id === selText.id ? { ...x, ...patch } : x)) }))
            }
            onToggleFavoriteFont={(key) =>
              updateSettings({
                favoriteFontKeys: settings.favoriteFontKeys.includes(key)
                  ? settings.favoriteFontKeys.filter((x) => x !== key)
                  : [...settings.favoriteFontKeys, key],
              })
            }
            onImportCustomFont={(rec) => updateSettings({ customFonts: [...settings.customFonts, rec] })}
          />
        )}

        {tab === 'stickers' && (
          <div className="chip-wrap">
            {STICKERS.map((em) => (
              <button
                key={em}
                type="button"
                className="btn btn-secondary"
                style={{ fontSize: '1.4rem', minWidth: 52 }}
                onClick={() => {
                  const st = { id: uid('st'), emoji: em, startMs: playheadMs, durationMs: 2800, x: 0.5, y: 0.35, scale: 1, rotation: 0, opacity: 1, keyframes: [] };
                  updateProject((p) => ({ ...p, stickers: [...p.stickers, st] }));
                  setSelected({ kind: 'sticker', id: st.id });
                }}
              >
                {em}
              </button>
            ))}
          </div>
        )}

        {tab === 'audio_ai' && (
          <div className="stack-sm">
            <div className="row-wrap">
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => void runBeatDetection()}>
                <Music size={14} /> {t(lang, 'كشف الإيقاع (Beat Sync)', 'Detect Beats')}
              </button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={toggleAutoCaption} disabled={captioning}>
                <Mic size={14} /> {captioning ? t(lang, 'جارٍ الاستماع...', 'Listening...') : t(lang, 'ترجمة تلقائية (صوت إلى نص)', 'Auto Captions')}
              </button>
              {selAudio && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => updateProject((p) => ({ ...p, audios: p.audios.map((a) => (a.id === selAudio.id ? { ...a, muted: !a.muted } : a)) }))}
                >
                  {selAudio.muted ? <VolumeX size={14} /> : <Volume2 size={14} />} {selAudio.name}
                </button>
              )}
            </div>
            <div className="row">
              <input className="input" value={ttsText} onChange={(e) => setTtsText(e.target.value)} placeholder={t(lang, 'نص لتحويله إلى صوت (TTS)...', 'Text-to-speech preview...')} />
              <button
                type="button"
                className="btn btn-primary btn-sm"
                onClick={() => {
                  if (!ttsText.trim() || !('speechSynthesis' in window)) return;
                  const u = new SpeechSynthesisUtterance(ttsText);
                  u.lang = /[\u0600-\u06FF]/.test(ttsText) ? 'ar-SA' : 'en-US';
                  window.speechSynthesis.speak(u);
                }}
              >
                TTS
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Export Modal */}
      {showExport && (
        <div className="modal-backdrop" onClick={() => setShowExport(false)}>
          <div className="modal-card stack" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: 0 }}>{t(lang, 'تصدير الفيديو', 'Export Video')}</h3>
            <div className="grid-2">
              <div>
                <label className="field-label">{t(lang, 'الدقة', 'Resolution')}</label>
                <select className="select" value={exportRes} onChange={(e) => setExportRes(+e.target.value as 480 | 720 | 1080 | 2160)}>
                  <option value={480}>480p (SD)</option>
                  <option value={720}>720p (HD)</option>
                  <option value={1080}>1080p (Full HD)</option>
                  <option value={2160}>4K (Ultra HD)</option>
                </select>
              </div>
              <div>
                <label className="field-label">FPS</label>
                <select className="select" value={exportFps} onChange={(e) => setExportFps(+e.target.value as 24 | 30 | 60)}>
                  <option value={24}>24 fps</option>
                  <option value={30}>30 fps</option>
                  <option value={60}>60 fps</option>
                </select>
              </div>
            </div>
            <label className="row" style={{ fontSize: '0.86rem' }}>
              <input type="checkbox" checked={project.watermarkEnabled} onChange={(e) => updateProject((p) => ({ ...p, watermarkEnabled: e.target.checked }))} />
              {t(lang, 'تضمين العلامة المائية المتحركة (SHOR AI)', 'Bake animated SHOR AI watermark')}
            </label>
            <label className="row" style={{ fontSize: '0.86rem' }}>
              <input type="checkbox" checked={project.smartHdr} onChange={(e) => updateProject((p) => ({ ...p, smartHdr: e.target.checked }))} />
              {t(lang, 'تفعيل تحسين الألوان الذكي (Smart HDR)', 'Enable Smart HDR tone-map')}
            </label>
            <p className="muted" style={{ fontSize: '0.78rem', margin: 0 }}>
              {t(lang, 'يعمل التصدير عبر MediaRecorder داخل المتصفح (MP4 أو WebM حسب دعم متصفحك) ويستمر بشريط عائم.', 'Exports in-browser via MediaRecorder (MP4/WebM per browser support) with a floating progress banner.')}
            </p>
            <div className="row-between">
              <button type="button" className="btn btn-secondary" onClick={() => setShowExport(false)}>{t(lang, 'إلغاء', 'Cancel')}</button>
              <button type="button" className="btn btn-primary" onClick={() => void startExport()}>{t(lang, 'بدء التصدير', 'Start Export')}</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
