import { useEffect, useMemo, useRef, useState } from 'react';
import { Search, Star, Sparkles } from 'lucide-react';
import { CATALOG } from '../../data/catalog';
import { computeEffectPreTransform, renderEffectPass } from '../../lib/effectsRenderer';
import { t } from '../../lib/i18n';
import type { AppLanguage, AppliedEffect, EffectPreset } from '../../types';

let sharedPreviewImg: HTMLImageElement | null = null;
function getPreviewImg(): HTMLImageElement {
  if (!sharedPreviewImg) {
    sharedPreviewImg = new Image();
    sharedPreviewImg.src = '/assets/preview-front.jpg';
  }
  return sharedPreviewImg;
}

function EffectThumb({ preset }: { preset: EffectPreset }) {
  const ref = useRef<HTMLCanvasElement | null>(null);
  const [hovered, setHovered] = useState(false);

  useEffect(() => {
    const canvas = ref.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const img = getPreviewImg();
    let raf = 0;
    let active = true;

    const draw = (ms: number) => {
      if (!active) return;
      const w = canvas.width;
      const h = canvas.height;
      ctx.clearRect(0, 0, w, h);
      ctx.fillStyle = '#0c121c';
      ctx.fillRect(0, 0, w, h);
      const params = {
        preset,
        timeMs: ms,
        durationMs: preset.durMs || 1800,
        intensity: preset.intensity || 0.85,
        speed: preset.speed || 1,
        dirDeg: preset.dirDeg || 0,
        tint: preset.tint || '#00e676',
      };
      const tr = computeEffectPreTransform(params, w, h);
      if (img.complete && img.naturalWidth > 0) {
        ctx.save();
        ctx.translate(w / 2 + tr.tx, h / 2 + tr.ty);
        ctx.rotate((tr.rot * Math.PI) / 180);
        if (Math.abs(tr.skewX) > 0.001) ctx.transform(1, 0, tr.skewX, 1, 0, 0);
        ctx.scale(tr.scale, tr.scale);
        const ar = img.naturalWidth / img.naturalHeight;
        const dw = ar > w / h ? h * ar : w;
        const dh = ar > w / h ? h : w / ar;
        ctx.drawImage(img, -dw / 2, -dh / 2, dw, dh);
        ctx.restore();
      }
      renderEffectPass(ctx, w, h, params);
      if (hovered) {
        raf = requestAnimationFrame(draw);
      }
    };

    const start = () => draw(hovered ? performance.now() : 650);
    if (img.complete) start();
    else img.addEventListener('load', start, { once: true });

    return () => {
      active = false;
      cancelAnimationFrame(raf);
      img.removeEventListener('load', start);
    };
  }, [preset, hovered]);

  return (
    <canvas
      ref={ref}
      width={120}
      height={84}
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      style={{ width: '100%', height: 78, objectFit: 'cover', borderRadius: 8, display: 'block', background: '#06090f' }}
    />
  );
}

interface EffectsDrawerProps {
  lang: AppLanguage;
  favorites: string[];
  selectedEffect: AppliedEffect | null;
  onToggleFavorite: (id: string) => void;
  onApply: (preset: EffectPreset) => void;
  onUpdateSelected: (patch: Partial<AppliedEffect>) => void;
}

export function EffectsDrawer({
  lang,
  favorites,
  selectedEffect,
  onToggleFavorite,
  onApply,
  onUpdateSelected,
}: EffectsDrawerProps) {
  const [mode, setMode] = useState<'cats' | 'themes' | 'favs'>('cats');
  const [selectedKey, setSelectedKey] = useState<string>('ALL');
  const [query, setQuery] = useState('');
  const [pageSize, setPageSize] = useState(24);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return CATALOG.effects.filter((fx) => {
      if (mode === 'favs' && !favorites.includes(fx.id)) return false;
      if (mode === 'cats' && selectedKey !== 'ALL' && fx.category !== selectedKey) return false;
      if (mode === 'themes' && selectedKey !== 'ALL') {
        const theme = CATALOG.effectThemes.find((th) => th.key === selectedKey);
        if (theme) {
          const hay = `${fx.id} ${fx.titleAr} ${fx.titleEn} ${fx.subAr} ${fx.subEn}`.toLowerCase();
          const matchCat = theme.categories.includes(fx.category);
          const matchKw = theme.keywords.some((kw) => hay.includes(kw.toLowerCase()));
          if (!matchCat && !matchKw) return false;
        }
      }
      if (!q) return true;
      return `${fx.titleAr} ${fx.titleEn} ${fx.subAr} ${fx.subEn} ${fx.id}`.toLowerCase().includes(q);
    });
  }, [mode, selectedKey, query, favorites]);

  const visible = filtered.slice(0, pageSize);

  return (
    <div className="stack-sm">
      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row" style={{ gap: 6 }}>
          <Sparkles size={16} color="var(--emerald)" />
          <strong style={{ fontSize: '0.9rem' }}>
            {t(lang, `مكتبة المؤثرات (${filtered.length} / ${CATALOG.effects.length})`, `Effects Library (${filtered.length} / ${CATALOG.effects.length})`)}
          </strong>
        </div>
        <div className="row" style={{ gap: 6 }}>
          <button type="button" className={`chip ${mode === 'cats' ? 'active' : ''}`} onClick={() => { setMode('cats'); setSelectedKey('ALL'); }}>
            {t(lang, '20 تصنيفاً', '20 Categories')}
          </button>
          <button type="button" className={`chip ${mode === 'themes' ? 'active' : ''}`} onClick={() => { setMode('themes'); setSelectedKey('ALL'); }}>
            {t(lang, '30 مجموعة', '30 Themes')}
          </button>
          <button type="button" className={`chip ${mode === 'favs' ? 'active' : ''}`} onClick={() => setMode('favs')}>
            <Star size={13} /> {favorites.length}
          </button>
        </div>
      </div>

      <div className="row" style={{ position: 'relative' }}>
        <Search size={15} style={{ position: 'absolute', insetInlineStart: 12, color: 'var(--text-muted)' }} />
        <input
          className="input"
          style={{ paddingInlineStart: 36 }}
          placeholder={t(lang, 'ابحث في 301 مؤثر (نيون، غليتش، مطر، سينما...)...', 'Search 301 effects (neon, glitch, rain...)...')}
          value={query}
          onChange={(e) => { setQuery(e.target.value); setPageSize(24); }}
        />
      </div>

      {mode === 'cats' && (
        <div className="chip-row">
          <button type="button" className={`chip ${selectedKey === 'ALL' ? 'active' : ''}`} onClick={() => { setSelectedKey('ALL'); setPageSize(24); }}>
            {t(lang, 'الكل', 'All')}
          </button>
          {CATALOG.effectCategories.map((c) => (
            <button key={c.enumKey} type="button" className={`chip ${selectedKey === c.enumKey ? 'active' : ''}`} onClick={() => { setSelectedKey(c.enumKey); setPageSize(24); }}>
              {lang === 'en' ? c.titleEn : c.titleAr}
            </button>
          ))}
        </div>
      )}

      {mode === 'themes' && (
        <div className="chip-row">
          <button type="button" className={`chip ${selectedKey === 'ALL' ? 'active' : ''}`} onClick={() => { setSelectedKey('ALL'); setPageSize(24); }}>
            {t(lang, 'كل المجموعات', 'All Themes')}
          </button>
          {CATALOG.effectThemes.map((th) => (
            <button key={th.key} type="button" className={`chip ${selectedKey === th.key ? 'active' : ''}`} onClick={() => { setSelectedKey(th.key); setPageSize(24); }}>
              {th.number}. {lang === 'en' ? th.titleEn : th.titleAr}
            </button>
          ))}
        </div>
      )}

      {selectedEffect && (
        <div className="card-emerald stack-sm">
          <strong style={{ fontSize: '0.82rem' }}>{t(lang, 'ضبط المؤثر المحدد', 'Selected Effect Controls')}</strong>
          <div className="grid-4">
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'الشدة', 'Intensity')}: {Math.round(selectedEffect.intensity * 100)}%
              <input className="range" type="range" min={0} max={1.5} step={0.05} value={selectedEffect.intensity} onChange={(e) => onUpdateSelected({ intensity: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'السرعة', 'Speed')}: {selectedEffect.speed.toFixed(1)}x
              <input className="range" type="range" min={0.2} max={3} step={0.1} value={selectedEffect.speed} onChange={(e) => onUpdateSelected({ speed: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'المدة (ث)', 'Duration (s)')}: {(selectedEffect.durationMs / 1000).toFixed(1)}
              <input className="range" type="range" min={400} max={12000} step={200} value={selectedEffect.durationMs} onChange={(e) => onUpdateSelected({ durationMs: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'اللون / الاتجاه', 'Tint / Angle')}
              <div className="row" style={{ gap: 6 }}>
                <input type="color" value={selectedEffect.tint} onChange={(e) => onUpdateSelected({ tint: e.target.value })} style={{ width: 32, height: 28, border: 'none', background: 'none' }} />
                <input className="range" type="range" min={0} max={360} step={15} value={selectedEffect.dirDeg} onChange={(e) => onUpdateSelected({ dirDeg: +e.target.value })} />
              </div>
            </label>
          </div>
        </div>
      )}

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(112px, 1fr))', gap: 8 }}>
        {visible.map((fx) => {
          const isFav = favorites.includes(fx.id);
          return (
            <div key={fx.id} className="card-elevated" style={{ padding: 6, position: 'relative', display: 'flex', flexDirection: 'column', gap: 4 }}>
              <button type="button" onClick={() => onApply(fx)} style={{ textAlign: 'start', width: '100%' }} title={lang === 'en' ? fx.subEn : fx.subAr}>
                <EffectThumb preset={fx} />
                <div style={{ fontSize: '0.74rem', fontWeight: 700, marginTop: 4, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', color: 'var(--text-bright)' }}>
                  {lang === 'en' ? fx.titleEn : fx.titleAr}
                </div>
              </button>
              <button
                type="button"
                aria-label="Favorite effect"
                onClick={() => onToggleFavorite(fx.id)}
                style={{ position: 'absolute', top: 8, insetInlineEnd: 8, width: 24, height: 24, borderRadius: 99, background: 'rgba(6,9,15,0.72)', display: 'grid', placeItems: 'center' }}
              >
                <Star size={12} fill={isFav ? '#f59e0b' : 'none'} color={isFav ? '#f59e0b' : '#fff'} />
              </button>
            </div>
          );
        })}
      </div>

      {visible.length < filtered.length && (
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => setPageSize((p) => p + 36)}>
          {t(lang, `عرض المزيد (${filtered.length - visible.length} متبقٍ)`, `Load more (${filtered.length - visible.length} left)`)}
        </button>
      )}
    </div>
  );
}
