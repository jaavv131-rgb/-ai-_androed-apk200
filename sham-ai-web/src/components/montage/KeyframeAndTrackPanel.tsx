import { useState } from 'react';
import { Copy, ClipboardPaste, Crosshair, Diamond, Plus, Trash2 } from 'lucide-react';
import { BezierEditor } from './BezierEditor';
import { copyKeyframe, evaluateKeyframes, scaleKeyframes, shiftKeyframes } from '../../lib/keyframes';
import { formatTimeMs, t, uid } from '../../lib/i18n';
import type { AppLanguage, Keyframe, KeyframeEasing, MotionTrackData } from '../../types';

const EASINGS: KeyframeEasing[] = ['LINEAR', 'EASE_IN', 'EASE_OUT', 'EASE_IN_OUT', 'OVERSHOOT', 'BEZIER'];

interface KeyframeAndTrackPanelProps {
  mode: 'keyframes' | 'tracking';
  lang: AppLanguage;
  playheadMs: number;
  targetLabel: string | null;
  keyframes: Keyframe[];
  onChangeKeyframes: (next: Keyframe[]) => void;
  // Tracking
  trackingArming: boolean;
  onToggleArmTracking: () => void;
  onRunAutoTrack: (algo: 'sad' | 'face') => void;
  trackingBusy: boolean;
  tracks: MotionTrackData[];
  selectedTrackId: string | null;
  onSelectTrack: (id: string) => void;
  onBindTrack: (trackId: string | undefined) => void;
  onDeleteTrack: (trackId: string) => void;
  onNudgeTrackSample: (trackId: string, dx: number, dy: number) => void;
  boundTrackId?: string;
}

export function KeyframeAndTrackPanel({
  mode,
  lang,
  playheadMs,
  targetLabel,
  keyframes,
  onChangeKeyframes,
  trackingArming,
  onToggleArmTracking,
  onRunAutoTrack,
  trackingBusy,
  tracks,
  selectedTrackId,
  onSelectTrack,
  onBindTrack,
  onDeleteTrack,
  onNudgeTrackSample,
  boundTrackId,
}: KeyframeAndTrackPanelProps) {
  const [selectedKfId, setSelectedKfId] = useState<string | null>(null);
  const [copiedKf, setCopiedKf] = useState<Keyframe | null>(null);

  const sorted = [...keyframes].sort((a, b) => a.timeMs - b.timeMs);
  const activeKf = sorted.find((k) => k.id === selectedKfId) ?? sorted[0] ?? null;

  const addKeyframeAtPlayhead = () => {
    const cur = evaluateKeyframes(sorted, playheadMs);
    const kf: Keyframe = {
      id: uid('kf'),
      timeMs: Math.round(playheadMs),
      ...cur,
      easing: 'EASE_IN_OUT',
      cx1: 0.25,
      cy1: 0.1,
      cx2: 0.25,
      cy2: 1,
    };
    onChangeKeyframes([...sorted.filter((x) => Math.abs(x.timeMs - kf.timeMs) > 60), kf]);
    setSelectedKfId(kf.id);
  };

  const updateKf = (patch: Partial<Keyframe>) => {
    if (!activeKf) return;
    onChangeKeyframes(sorted.map((k) => (k.id === activeKf.id ? { ...k, ...patch } : k)));
  };

  if (mode === 'tracking') {
    const activeTrack = tracks.find((tr) => tr.id === selectedTrackId) ?? tracks[0] ?? null;
    return (
      <div className="stack-sm">
        <div className="row-between" style={{ flexWrap: 'wrap' }}>
          <div className="row" style={{ gap: 6 }}>
            <Crosshair size={16} color="var(--emerald)" />
            <strong style={{ fontSize: '0.9rem' }}>{t(lang, 'تتبع الحركة (Motion Tracking)', 'Motion Tracking')}</strong>
          </div>
          <div className="row-wrap">
            <button type="button" className={`btn btn-sm ${trackingArming ? 'btn-primary' : 'btn-secondary'}`} onClick={onToggleArmTracking}>
              {trackingArming ? t(lang, 'انقر على الهدف في الفيديو...', 'Click target on preview...') : t(lang, 'تحديد نقطة على المعاينة', 'Pick Target on Canvas')}
            </button>
            <button type="button" className="btn btn-primary btn-sm" disabled={trackingBusy} onClick={() => onRunAutoTrack('sad')}>
              {trackingBusy ? t(lang, 'جارٍ التتبع...', 'Tracking...') : t(lang, 'تتبع تلقائي (Worker)', 'Auto Track (Worker)')}
            </button>
            <button type="button" className="btn btn-blue btn-sm" disabled={trackingBusy} onClick={() => onRunAutoTrack('face')}>
              {t(lang, 'تتبع الوجه', 'Face Track')}
            </button>
          </div>
        </div>
        <p className="muted" style={{ margin: 0, fontSize: '0.8rem' }}>
          {t(
            lang,
            'حدّد هدفاً على المعاينة ثم اضغط تتبع تلقائي (يعمل بخوارزمية SAD داخل Web Worker بدون تجميد الواجهة). بعد ذلك اربط المسار بأي نص أو ملصق أو طبقة PIP محددة.',
            'Click a target on the preview, run Auto Track (SAD block matching inside a Web Worker), then bind the track to any selected text, sticker, or PIP layer.',
          )}
        </p>

        {tracks.length > 0 && (
          <div className="chip-row">
            {tracks.map((tr) => (
              <button key={tr.id} type="button" className={`chip ${activeTrack?.id === tr.id ? 'active' : ''}`} onClick={() => onSelectTrack(tr.id)}>
                {tr.label} ({tr.samples.length})
              </button>
            ))}
          </div>
        )}

        {activeTrack && (
          <div className="card-elevated row-between" style={{ flexWrap: 'wrap' }}>
            <div className="stack-sm">
              <strong style={{ fontSize: '0.84rem' }}>{activeTrack.label}</strong>
              <span className="muted" style={{ fontSize: '0.75rem' }}>
                {activeTrack.mode.toUpperCase()} • {activeTrack.samples.length} {t(lang, 'نقطة مسار', 'waypoints')}
              </span>
            </div>
            <div className="row-wrap">
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNudgeTrackSample(activeTrack.id, -0.02, 0)}>←</button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNudgeTrackSample(activeTrack.id, 0.02, 0)}>→</button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNudgeTrackSample(activeTrack.id, 0, -0.02)}>↑</button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => onNudgeTrackSample(activeTrack.id, 0, 0.02)}>↓</button>
              <button
                type="button"
                className={`btn btn-sm ${boundTrackId === activeTrack.id ? 'btn-primary' : 'btn-blue'}`}
                onClick={() => onBindTrack(boundTrackId === activeTrack.id ? undefined : activeTrack.id)}
                disabled={!targetLabel}
              >
                {boundTrackId === activeTrack.id ? t(lang, 'فك الربط', 'Unbind') : t(lang, `ربط بـ ${targetLabel ?? 'العنصر'}`, `Bind to ${targetLabel ?? 'layer'}`)}
              </button>
              <button type="button" className="btn btn-danger btn-sm" onClick={() => onDeleteTrack(activeTrack.id)}>
                <Trash2 size={14} />
              </button>
            </div>
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="stack-sm">
      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row" style={{ gap: 6 }}>
          <Diamond size={16} color="var(--warning)" />
          <strong style={{ fontSize: '0.9rem' }}>
            {t(lang, 'إطارات الحركة (Keyframes)', 'Keyframes')} {targetLabel ? `• ${targetLabel}` : ''}
          </strong>
        </div>
        <div className="row-wrap">
          <button type="button" className="btn btn-primary btn-sm" disabled={!targetLabel} onClick={addKeyframeAtPlayhead}>
            <Plus size={14} /> {t(lang, `إضافة عند ${formatTimeMs(playheadMs)}`, `Add at ${formatTimeMs(playheadMs)}`)}
          </button>
          <button type="button" className="btn btn-secondary btn-sm" disabled={!activeKf} onClick={() => activeKf && setCopiedKf(activeKf)}>
            <Copy size={14} />
          </button>
          <button type="button" className="btn btn-secondary btn-sm" disabled={!copiedKf} onClick={() => copiedKf && onChangeKeyframes([...sorted, copyKeyframe(copiedKf, playheadMs, () => uid('kf'))])}>
            <ClipboardPaste size={14} />
          </button>
          <button type="button" className="btn btn-secondary btn-sm" disabled={sorted.length === 0} onClick={() => onChangeKeyframes(shiftKeyframes(sorted, 200))}>
            +0.2s
          </button>
          <button type="button" className="btn btn-secondary btn-sm" disabled={sorted.length === 0} onClick={() => onChangeKeyframes(scaleKeyframes(sorted, 1.25))}>
            1.25x
          </button>
        </div>
      </div>

      {!targetLabel ? (
        <p className="muted" style={{ margin: 0, fontSize: '0.82rem' }}>
          {t(lang, 'اختر مقطعاً أو نصاً أو ملصقاً من الشريط الزمني لإضافة Keyframes له.', 'Select a clip, PIP, text, or sticker on the timeline to edit keyframes.')}
        </p>
      ) : (
        <>
          <div className="chip-row">
            {sorted.map((k, idx) => (
              <button key={k.id} type="button" className={`chip ${activeKf?.id === k.id ? 'active' : ''}`} onClick={() => setSelectedKfId(k.id)}>
                ◆ #{idx + 1} ({formatTimeMs(k.timeMs)})
              </button>
            ))}
          </div>

          {activeKf && (
            <div className="card-elevated stack-sm">
              <div className="grid-4">
                <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
                  X: {activeKf.x.toFixed(2)}
                  <input className="range" type="range" min={-0.8} max={0.8} step={0.02} value={activeKf.x} onChange={(e) => updateKf({ x: +e.target.value })} />
                </label>
                <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
                  Y: {activeKf.y.toFixed(2)}
                  <input className="range" type="range" min={-0.8} max={0.8} step={0.02} value={activeKf.y} onChange={(e) => updateKf({ y: +e.target.value })} />
                </label>
                <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
                  {t(lang, 'الحجم', 'Scale')}: {activeKf.scale.toFixed(2)}x
                  <input className="range" type="range" min={0.2} max={3.5} step={0.05} value={activeKf.scale} onChange={(e) => updateKf({ scale: +e.target.value })} />
                </label>
                <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
                  {t(lang, 'الدوران', 'Rotation')}: {Math.round(activeKf.rotation)}°
                  <input className="range" type="range" min={-180} max={180} step={2} value={activeKf.rotation} onChange={(e) => updateKf({ rotation: +e.target.value })} />
                </label>
              </div>
              <div className="row-between" style={{ flexWrap: 'wrap' }}>
                <label className="row" style={{ fontSize: '0.78rem', minWidth: 180 }}>
                  {t(lang, 'الشفافية', 'Opacity')}: {Math.round(activeKf.opacity * 100)}%
                  <input className="range" type="range" min={0} max={1} step={0.05} value={activeKf.opacity} onChange={(e) => updateKf({ opacity: +e.target.value })} />
                </label>
                <div className="row" style={{ gap: 8 }}>
                  <select className="select" style={{ width: 'auto' }} value={activeKf.easing} onChange={(e) => updateKf({ easing: e.target.value as KeyframeEasing })}>
                    {EASINGS.map((es) => (
                      <option key={es} value={es}>{es}</option>
                    ))}
                  </select>
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => onChangeKeyframes(sorted.filter((x) => x.id !== activeKf.id))}
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              </div>
              {activeKf.easing === 'BEZIER' && (
                <BezierEditor
                  cx1={activeKf.cx1}
                  cy1={activeKf.cy1}
                  cx2={activeKf.cx2}
                  cy2={activeKf.cy2}
                  lang={lang}
                  onChange={(cx1, cy1, cx2, cy2) => updateKf({ cx1, cy1, cx2, cy2 })}
                />
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
}
