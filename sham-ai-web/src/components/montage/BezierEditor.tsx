import { useRef } from 'react';
import type { AppLanguage } from '../../types';
import { t } from '../../lib/i18n';

interface BezierEditorProps {
  cx1: number;
  cy1: number;
  cx2: number;
  cy2: number;
  lang: AppLanguage;
  onChange: (cx1: number, cy1: number, cx2: number, cy2: number) => void;
}

const PRESETS: { label: string; v: [number, number, number, number] }[] = [
  { label: 'Smooth', v: [0.25, 0.1, 0.25, 1.0] },
  { label: 'Snappy', v: [0.16, 1.0, 0.3, 1.0] },
  { label: 'Punch', v: [0.68, -0.45, 0.26, 1.45] },
  { label: 'Soft In', v: [0.42, 0.0, 1.0, 1.0] },
];

export function BezierEditor({ cx1, cy1, cx2, cy2, lang, onChange }: BezierEditorProps) {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const pad = 18;
  const size = 140;

  const toX = (n: number) => pad + n * size;
  const toY = (n: number) => pad + (1 - n) * size;

  const dragPoint = (which: 1 | 2) => (e: React.PointerEvent<SVGCircleElement>) => {
    const svg = svgRef.current;
    if (!svg) return;
    (e.target as SVGCircleElement).setPointerCapture(e.pointerId);
    const move = (ev: PointerEvent) => {
      const r = svg.getBoundingClientRect();
      const nx = Math.max(0, Math.min(1, ((ev.clientX - r.left) / r.width * (size + pad * 2) - pad) / size));
      const ny = Math.max(-0.5, Math.min(1.5, 1 - ((ev.clientY - r.top) / r.height * (size + pad * 2) - pad) / size));
      const rx = Number(nx.toFixed(2));
      const ry = Number(ny.toFixed(2));
      if (which === 1) onChange(rx, ry, cx2, cy2);
      else onChange(cx1, cy1, rx, ry);
    };
    const up = () => {
      window.removeEventListener('pointermove', move);
      window.removeEventListener('pointerup', up);
    };
    window.addEventListener('pointermove', move);
    window.addEventListener('pointerup', up);
  };

  const d = `M ${toX(0)} ${toY(0)} C ${toX(cx1)} ${toY(cy1)}, ${toX(cx2)} ${toY(cy2)}, ${toX(1)} ${toY(1)}`;

  return (
    <div className="card-elevated stack-sm">
      <div className="row-between">
        <span style={{ fontSize: '0.8rem', fontWeight: 700 }}>
          {t(lang, 'منحنى Bezier المخصص', 'Custom Cubic-Bezier')}
        </span>
        <span className="mono muted" style={{ fontSize: '0.72rem' }}>
          ({cx1}, {cy1}, {cx2}, {cy2})
        </span>
      </div>
      <div className="row" style={{ alignItems: 'flex-start', flexWrap: 'wrap' }}>
        <svg
          ref={svgRef}
          viewBox={`0 0 ${size + pad * 2} ${size + pad * 2}`}
          style={{ width: 156, height: 156, background: '#06090f', borderRadius: 10, border: '1px solid var(--border-subtle)', touchAction: 'none' }}
        >
          <rect x={pad} y={pad} width={size} height={size} fill="none" stroke="rgba(255,255,255,0.08)" />
          <line x1={toX(0)} y1={toY(0)} x2={toX(1)} y2={toY(1)} stroke="rgba(255,255,255,0.12)" strokeDasharray="4 4" />
          <line x1={toX(0)} y1={toY(0)} x2={toX(cx1)} y2={toY(cy1)} stroke="#60a5fa" strokeWidth={1.5} />
          <line x1={toX(1)} y1={toY(1)} x2={toX(cx2)} y2={toY(cy2)} stroke="#4dffae" strokeWidth={1.5} />
          <path d={d} fill="none" stroke="#00e676" strokeWidth={3} strokeLinecap="round" />
          <circle cx={toX(cx1)} cy={toY(cy1)} r={7} fill="#3b82f6" stroke="#fff" strokeWidth={1.5} style={{ cursor: 'grab' }} onPointerDown={dragPoint(1)} />
          <circle cx={toX(cx2)} cy={toY(cy2)} r={7} fill="#00e676" stroke="#03150c" strokeWidth={1.5} style={{ cursor: 'grab' }} onPointerDown={dragPoint(2)} />
        </svg>
        <div className="stack-sm" style={{ flex: 1, minWidth: 130 }}>
          <div className="chip-wrap">
            {PRESETS.map((p) => (
              <button
                key={p.label}
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => onChange(p.v[0], p.v[1], p.v[2], p.v[3])}
              >
                {p.label}
              </button>
            ))}
          </div>
          <label className="muted" style={{ fontSize: '0.72rem' }}>P1 X: {cx1}</label>
          <input className="range" type="range" min={0} max={1} step={0.01} value={cx1} onChange={(e) => onChange(+e.target.value, cy1, cx2, cy2)} />
          <label className="muted" style={{ fontSize: '0.72rem' }}>P2 X: {cx2}</label>
          <input className="range" type="range" min={0} max={1} step={0.01} value={cx2} onChange={(e) => onChange(cx1, cy1, +e.target.value, cy2)} />
        </div>
      </div>
    </div>
  );
}
