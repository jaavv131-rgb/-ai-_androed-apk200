import { formatTimeMs, t } from '../../lib/i18n';
import type { AppLanguage, MontageProject } from '../../types';

export type SelectedItem =
  | { kind: 'clip'; id: string }
  | { kind: 'effect'; id: string }
  | { kind: 'text'; id: string }
  | { kind: 'sticker'; id: string }
  | { kind: 'audio'; id: string }
  | null;

interface MontageTimelineProps {
  project: MontageProject;
  totalDurationMs: number;
  playheadMs: number;
  zoom: number; // px per second
  selected: SelectedItem;
  lang: AppLanguage;
  onSeek: (ms: number) => void;
  onSelect: (item: SelectedItem) => void;
}

export function MontageTimeline({
  project,
  totalDurationMs,
  playheadMs,
  zoom,
  selected,
  lang,
  onSeek,
  onSelect,
}: MontageTimelineProps) {
  const widthPx = Math.max(640, ((totalDurationMs + 1500) / 1000) * zoom);
  const px = (ms: number) => (ms / 1000) * zoom;

  const handleRulerClick = (e: React.MouseEvent<HTMLDivElement>) => {
    const r = e.currentTarget.getBoundingClientRect();
    const x = Math.max(0, e.clientX - r.left);
    onSeek(Math.min(totalDurationMs, (x / zoom) * 1000));
  };

  const secCount = Math.ceil((totalDurationMs + 1000) / 1000);
  const mainClips = project.clips.filter((c) => c.track === 'video');
  const pipClips = project.clips.filter((c) => c.track === 'pip');

  return (
    <div className="timeline-wrap" dir="ltr">
      <div style={{ position: 'relative', width: widthPx }}>
        {/* Time ruler */}
        <div
          onClick={handleRulerClick}
          style={{
            height: 22,
            borderBottom: '1px solid var(--border-subtle)',
            position: 'relative',
            cursor: 'pointer',
            marginBottom: 6,
          }}
        >
          {Array.from({ length: secCount + 1 }).map((_, s) => (
            <span
              key={s}
              style={{
                position: 'absolute',
                left: s * zoom,
                fontSize: '0.66rem',
                color: 'var(--text-muted)',
                borderLeft: '1px solid var(--border-subtle)',
                paddingLeft: 3,
              }}
            >
              {formatTimeMs(s * 1000).slice(0, 5)}
            </span>
          ))}
          {project.beatMarkersMs.map((b, i) => (
            <span
              key={i}
              title={`Beat ${formatTimeMs(b)}`}
              style={{
                position: 'absolute',
                left: px(b),
                bottom: 0,
                width: 4,
                height: 8,
                background: '#f59e0b',
                borderRadius: 2,
              }}
            />
          ))}
        </div>

        {/* Main Video Track */}
        <div className="timeline-track">
          <span style={{ position: 'absolute', left: 4, top: -1, fontSize: '0.6rem', color: 'var(--text-muted)', pointerEvents: 'none' }}>
            {t(lang, 'فيديو', 'VIDEO')}
          </span>
          {mainClips.map((c) => (
            <div
              key={c.id}
              className={`timeline-clip ${selected?.kind === 'clip' && selected.id === c.id ? 'selected' : ''}`}
              style={{ left: px(c.startMs), width: Math.max(24, px(c.durationMs)), background: '#065f46' }}
              onClick={() => onSelect({ kind: 'clip', id: c.id })}
            >
              {c.name}
              {c.keyframes.map((k) => (
                <span key={k.id} className="kf-diamond" style={{ left: px(Math.max(0, k.timeMs - c.startMs)) }} />
              ))}
            </div>
          ))}
        </div>

        {/* PIP Track */}
        {pipClips.length > 0 && (
          <div className="timeline-track">
            {pipClips.map((c) => (
              <div
                key={c.id}
                className={`timeline-clip ${selected?.kind === 'clip' && selected.id === c.id ? 'selected' : ''}`}
                style={{ left: px(c.startMs), width: Math.max(24, px(c.durationMs)), background: '#1d4ed8' }}
                onClick={() => onSelect({ kind: 'clip', id: c.id })}
              >
                PIP: {c.name}
                {c.keyframes.map((k) => (
                  <span key={k.id} className="kf-diamond" style={{ left: px(Math.max(0, k.timeMs - c.startMs)) }} />
                ))}
              </div>
            ))}
          </div>
        )}

        {/* Effects Track */}
        <div className="timeline-track">
          <span style={{ position: 'absolute', left: 4, top: -1, fontSize: '0.6rem', color: 'var(--text-muted)', pointerEvents: 'none' }}>FX</span>
          {project.effects.map((fx) => (
            <div
              key={fx.id}
              className={`timeline-clip ${selected?.kind === 'effect' && selected.id === fx.id ? 'selected' : ''}`}
              style={{ left: px(fx.startMs), width: Math.max(22, px(fx.durationMs)), background: '#7c3aed' }}
              onClick={() => onSelect({ kind: 'effect', id: fx.id })}
            >
              {fx.effectId}
            </div>
          ))}
        </div>

        {/* Text & Stickers Track */}
        <div className="timeline-track">
          <span style={{ position: 'absolute', left: 4, top: -1, fontSize: '0.6rem', color: 'var(--text-muted)', pointerEvents: 'none' }}>TXT</span>
          {project.texts.map((tx) => (
            <div
              key={tx.id}
              className={`timeline-clip ${selected?.kind === 'text' && selected.id === tx.id ? 'selected' : ''}`}
              style={{ left: px(tx.startMs), width: Math.max(22, px(tx.durationMs)), background: '#0e7490' }}
              onClick={() => onSelect({ kind: 'text', id: tx.id })}
            >
              {tx.text}
              {tx.keyframes.map((k) => (
                <span key={k.id} className="kf-diamond" style={{ left: px(Math.max(0, k.timeMs - tx.startMs)) }} />
              ))}
            </div>
          ))}
          {project.stickers.map((st) => (
            <div
              key={st.id}
              className={`timeline-clip ${selected?.kind === 'sticker' && selected.id === st.id ? 'selected' : ''}`}
              style={{ left: px(st.startMs), width: Math.max(24, px(st.durationMs)), background: '#b45309' }}
              onClick={() => onSelect({ kind: 'sticker', id: st.id })}
            >
              {st.emoji}
            </div>
          ))}
        </div>

        {/* Audio Track */}
        {project.audios.length > 0 && (
          <div className="timeline-track">
            {project.audios.map((a) => (
              <div
                key={a.id}
                className={`timeline-clip ${selected?.kind === 'audio' && selected.id === a.id ? 'selected' : ''}`}
                style={{ left: px(a.startMs), width: Math.max(24, px(a.durationMs)), background: '#0f766e' }}
                onClick={() => onSelect({ kind: 'audio', id: a.id })}
              >
                ♪ {a.name}
              </div>
            ))}
          </div>
        )}

        {/* Playhead */}
        <div className="timeline-playhead" style={{ left: px(playheadMs) }} />
      </div>
    </div>
  );
}
