import { useMemo, useRef, useState } from 'react';
import { Plus, Star, Type, Upload } from 'lucide-react';
import { CATALOG } from '../../data/catalog';
import { t, uid } from '../../lib/i18n';
import type { AppLanguage, CustomFontRecord, TextOverlay, TextTemplate } from '../../types';

interface TextAndFontsDrawerProps {
  lang: AppLanguage;
  selectedText: TextOverlay | null;
  favoriteFonts: string[];
  customFonts: CustomFontRecord[];
  onAddTemplate: (tpl: TextTemplate) => void;
  onUpdateText: (patch: Partial<TextOverlay>) => void;
  onToggleFavoriteFont: (key: string) => void;
  onImportCustomFont: (rec: CustomFontRecord) => void;
}

export function TextAndFontsDrawer({
  lang,
  selectedText,
  favoriteFonts,
  customFonts,
  onAddTemplate,
  onUpdateText,
  onToggleFavoriteFont,
  onImportCustomFont,
}: TextAndFontsDrawerProps) {
  const [tab, setTab] = useState<'templates' | 'fonts' | 'style'>('templates');
  const [tplCat, setTplCat] = useState('ALL');
  const [fontCat, setFontCat] = useState('ALL');
  const [limit, setLimit] = useState(24);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const templates = useMemo(
    () => (tplCat === 'ALL' ? CATALOG.textTemplates : CATALOG.textTemplates.filter((x) => x.category === tplCat)),
    [tplCat],
  );

  const fonts = useMemo(
    () => (fontCat === 'ALL' ? CATALOG.fonts : CATALOG.fonts.filter((f) => f.category === fontCat)),
    [fontCat],
  );

  const handleFontUpload = async (file: File) => {
    const reader = new FileReader();
    reader.onload = async () => {
      const dataUrl = String(reader.result || '');
      const cleanName = file.name.replace(/\.(ttf|otf|woff2?)$/i, '');
      const family = `ShamCustom_${uid('f')}`;
      try {
        const face = new FontFace(family, `url(${dataUrl})`);
        await face.load();
        document.fonts.add(face);
        const rec: CustomFontRecord = { key: family, name: cleanName, family, dataUrl };
        onImportCustomFont(rec);
        if (selectedText) onUpdateText({ fontFamily: family });
      } catch {
        // Ignore invalid font binary
      }
    };
    reader.readAsDataURL(file);
  };

  return (
    <div className="stack-sm">
      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row" style={{ gap: 6 }}>
          <Type size={16} color="var(--emerald)" />
          <strong style={{ fontSize: '0.9rem' }}>
            {t(lang, `قوالب النص (100) والخطوط (${CATALOG.fonts.length + customFonts.length})`, `Text Templates (100) & Fonts (${CATALOG.fonts.length + customFonts.length})`)}
          </strong>
        </div>
        <div className="row" style={{ gap: 6 }}>
          <button type="button" className={`chip ${tab === 'templates' ? 'active' : ''}`} onClick={() => setTab('templates')}>
            {t(lang, 'القوالب', 'Templates')}
          </button>
          <button type="button" className={`chip ${tab === 'fonts' ? 'active' : ''}`} onClick={() => setTab('fonts')}>
            {t(lang, 'الخطوط', 'Fonts')}
          </button>
          <button type="button" className={`chip ${tab === 'style' ? 'active' : ''}`} onClick={() => setTab('style')} disabled={!selectedText}>
            {t(lang, 'تعديل النص', 'Edit Text')}
          </button>
        </div>
      </div>

      {tab === 'templates' && (
        <>
          <div className="chip-row">
            <button type="button" className={`chip ${tplCat === 'ALL' ? 'active' : ''}`} onClick={() => { setTplCat('ALL'); setLimit(24); }}>
              {t(lang, 'الكل (100)', 'All (100)')}
            </button>
            {CATALOG.textCategories.map((c) => (
              <button key={c.enumKey} type="button" className={`chip ${tplCat === c.enumKey ? 'active' : ''}`} onClick={() => { setTplCat(c.enumKey); setLimit(24); }}>
                {lang === 'en' ? c.titleEn : c.titleAr}
              </button>
            ))}
          </div>
          <div className="grid-4">
            {templates.slice(0, limit).map((tpl) => (
              <button
                key={tpl.id}
                type="button"
                className="card-elevated"
                onClick={() => onAddTemplate(tpl)}
                style={{ textAlign: 'center', minHeight: 74, display: 'flex', flexDirection: 'column', justifyContent: 'center', alignItems: 'center', gap: 4 }}
              >
                <span
                  style={{
                    fontFamily: `ShamFont_${tpl.fontKey}, var(--font-ui)`,
                    color: tpl.textColor,
                    background: tpl.bgColor !== 'transparent' ? tpl.bgColor : undefined,
                    padding: tpl.bgColor !== 'transparent' ? '2px 8px' : undefined,
                    borderRadius: 6,
                    fontWeight: tpl.bold ? 800 : 500,
                    fontSize: '0.92rem',
                    textShadow: tpl.shadowRadius > 0 ? `0 2px ${Math.min(10, tpl.shadowRadius)}px ${tpl.shadowColor}` : undefined,
                  }}
                >
                  {lang === 'en' ? tpl.sampleEn : tpl.sampleAr}
                </span>
                <span className="muted" style={{ fontSize: '0.68rem', display: 'inline-flex', alignItems: 'center', gap: 3 }}>
                  <Plus size={10} /> {lang === 'en' ? tpl.titleEn : tpl.titleAr}
                </span>
              </button>
            ))}
          </div>
          {limit < templates.length && (
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => setLimit((n) => n + 32)}>
              {t(lang, `عرض المزيد (${templates.length - limit})`, `Load more (${templates.length - limit})`)}
            </button>
          )}
        </>
      )}

      {tab === 'fonts' && (
        <>
          <div className="row-between" style={{ flexWrap: 'wrap' }}>
            <div className="chip-row" style={{ flex: 1 }}>
              <button type="button" className={`chip ${fontCat === 'ALL' ? 'active' : ''}`} onClick={() => setFontCat('ALL')}>
                {t(lang, 'الكل', 'All')}
              </button>
              {CATALOG.fontCategories.map((c) => (
                <button key={c.enumKey} type="button" className={`chip ${fontCat === c.enumKey ? 'active' : ''}`} onClick={() => setFontCat(c.enumKey)}>
                  {lang === 'en' ? c.titleEn : c.titleAr}
                </button>
              ))}
            </div>
            <input ref={fileRef} type="file" accept=".ttf,.otf,.woff,.woff2" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) handleFontUpload(f); e.target.value = ''; }} />
            <button type="button" className="btn btn-secondary btn-sm" onClick={() => fileRef.current?.click()}>
              <Upload size={14} /> {t(lang, 'استيراد خط', 'Import Font')}
            </button>
          </div>
          <div className="grid-3">
            {customFonts.map((cf) => (
              <button key={cf.key} type="button" className="card-elevated row-between" onClick={() => selectedText && onUpdateText({ fontFamily: cf.family })}>
                <span style={{ fontFamily: cf.family, fontSize: '1rem' }}>{cf.name}</span>
                <span className="badge blue">{t(lang, 'مخصص', 'Custom')}</span>
              </button>
            ))}
            {fonts.map((f) => {
              const fav = favoriteFonts.includes(f.key);
              return (
                <div key={f.key} className="card-elevated row-between">
                  <button
                    type="button"
                    style={{ textAlign: 'start', flex: 1 }}
                    onClick={() => selectedText && onUpdateText({ fontFamily: f.family })}
                  >
                    <div style={{ fontFamily: f.family, fontSize: '1.05rem', color: 'var(--text-bright)' }}>
                      {lang === 'en' ? f.sampleEn : f.nameAr}
                    </div>
                    <div className="muted" style={{ fontSize: '0.72rem' }}>{f.nameEn}</div>
                  </button>
                  <button type="button" aria-label="Favorite font" className="icon-btn" onClick={() => onToggleFavoriteFont(f.key)}>
                    <Star size={14} fill={fav ? '#f59e0b' : 'none'} color={fav ? '#f59e0b' : 'var(--text-muted)'} />
                  </button>
                </div>
              );
            })}
          </div>
        </>
      )}

      {tab === 'style' && selectedText && (
        <div className="card-elevated stack-sm">
          <input className="input" value={selectedText.text} onChange={(e) => onUpdateText({ text: e.target.value })} />
          <div className="grid-4">
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'الحجم', 'Size')}: {Math.round(selectedText.fontSize)}
              <input className="range" type="range" min={14} max={110} value={selectedText.fontSize} onChange={(e) => onUpdateText({ fontSize: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'سرعة الحركة', 'Anim Speed')}: {selectedText.animSpeed.toFixed(1)}x
              <input className="range" type="range" min={0.3} max={3} step={0.1} value={selectedText.animSpeed} onChange={(e) => onUpdateText({ animSpeed: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'سماكة الحد', 'Stroke')}: {selectedText.strokeWidth.toFixed(1)}
              <input className="range" type="range" min={0} max={8} step={0.5} value={selectedText.strokeWidth} onChange={(e) => onUpdateText({ strokeWidth: +e.target.value })} />
            </label>
            <label className="stack-sm" style={{ fontSize: '0.75rem' }}>
              {t(lang, 'الظل', 'Shadow')}: {Math.round(selectedText.shadowRadius)}
              <input className="range" type="range" min={0} max={24} value={selectedText.shadowRadius} onChange={(e) => onUpdateText({ shadowRadius: +e.target.value })} />
            </label>
          </div>
          <div className="row-wrap">
            <label className="row" style={{ fontSize: '0.78rem' }}>
              {t(lang, 'لون النص', 'Color')}
              <input type="color" value={selectedText.color} onChange={(e) => onUpdateText({ color: e.target.value })} />
            </label>
            <label className="row" style={{ fontSize: '0.78rem' }}>
              {t(lang, 'لون الحد', 'Stroke')}
              <input type="color" value={selectedText.strokeColor} onChange={(e) => onUpdateText({ strokeColor: e.target.value })} />
            </label>
            <select className="select" style={{ width: 'auto' }} value={selectedText.animation} onChange={(e) => onUpdateText({ animation: e.target.value })}>
              {['NONE', 'FADE_IN_OUT', 'FADE_UP', 'SLIDE_RTL', 'BOUNCE_POP', 'TYPEWRITER', 'WORD_BY_WORD', 'NEON_GLOW', 'GLITCH_TEXT', 'WAVE_FLOAT', 'CINEMATIC_TITLE', 'GOLD_METALLIC', 'FIRE_TEXT', 'ICE_TEXT', 'THREE_D_EXTRUDE'].map((a) => (
                <option key={a} value={a}>{a}</option>
              ))}
            </select>
          </div>
        </div>
      )}
    </div>
  );
}
