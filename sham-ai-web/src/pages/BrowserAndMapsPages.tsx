import { useEffect, useState } from 'react';
import { ExternalLink, Globe, LocateFixed, MapPin, Navigation, Search, Star, Trash2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t, uid } from '../lib/i18n';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { formatAiError, generateSimpleText } from '../services/aiService';
import type { SavedPlace } from '../types';

export function SmartSearchPage() {
  const { lang, settings } = useApp();
  const [query, setQuery] = useState('');
  const [wikiResults, setWikiResults] = useState<{ title: string; snippet: string; url: string }[]>([]);
  const [aiSummary, setAiSummary] = useState('');
  const [busy, setBusy] = useState(false);

  const runSearch = async () => {
    const q = query.trim();
    if (!q || busy) return;
    setBusy(true);
    setAiSummary('');
    try {
      const domain = /[\u0600-\u06FF]/.test(q) ? 'ar.wikipedia.org' : 'en.wikipedia.org';
      const resp = await fetch(`https://${domain}/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(q)}&utf8=&format=json&origin=*`);
      const data = (await resp.json()) as { query?: { search?: { title: string; snippet: string; pageid: number }[] } };
      const items = (data.query?.search ?? []).slice(0, 6).map((s) => ({
        title: s.title,
        snippet: s.snippet.replace(/<[^>]+>/g, ''),
        url: `https://${domain}/?curid=${s.pageid}`,
      }));
      setWikiResults(items);
      const context = items.map((x) => `- ${x.title}: ${x.snippet}`).join('\n');
      try {
        const sum = await generateSimpleText(`لخّص إجابة شاملة وموثوقة للسؤال: «${q}» اعتماداً على هذه المقتطفات:\n${context}`, settings.modelTier);
        setAiSummary(sum);
      } catch (err) {
        setAiSummary(`⚠️ ${formatAiError(err, lang)}`);
      }
    } catch {
      setWikiResults([]);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Search size={24} color="var(--emerald)" /> {t(lang, 'البحث الذكي', 'Smart Search')}</h1>
      <p className="muted" style={{ fontSize: '0.82rem', margin: 0 }}>
        {t(lang, 'يستخدم واجهة Wikipedia المفتوحة (CORS) مع تلخيص Sham AI. قد تمنع محركات أخرى الجلب المباشر داخل المتصفح بسبب CORS.', 'Uses open Wikipedia API (CORS-enabled) with Sham AI synthesis. Other search engines restrict direct browser fetching due to CORS.')}
      </p>
      <div className="row">
        <input className="input" value={query} onChange={(e) => setQuery(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && void runSearch()} placeholder={t(lang, 'ابحث عن أي موضوع...', 'Search any topic...')} />
        <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void runSearch()}>
          {busy ? '...' : t(lang, 'بحث', 'Search')}
        </button>
      </div>
      {aiSummary && <div className="card-emerald" style={{ whiteSpace: 'pre-wrap' }}>{aiSummary}</div>}
      <div className="stack-sm">
        {wikiResults.map((r) => (
          <a key={r.url} href={r.url} target="_blank" rel="noreferrer" className="card stack-sm" style={{ color: 'inherit' }}>
            <div className="row-between">
              <strong style={{ color: 'var(--emerald-bright)' }}>{r.title}</strong>
              <ExternalLink size={14} />
            </div>
            <p className="muted" style={{ margin: 0, fontSize: '0.85rem' }}>{r.snippet}…</p>
          </a>
        ))}
      </div>
    </div>
  );
}

export function SmartBrowserPage() {
  const { lang, settings, showToast } = useApp();
  const [urlInput, setUrlInput] = useState('https://ar.wikipedia.org');
  const [loadedUrl, setLoadedUrl] = useState('https://ar.wikipedia.org');
  const [pastedText, setPastedText] = useState('');
  const [summary, setSummary] = useState('');
  const [busy, setBusy] = useState(false);

  const openUrl = () => {
    const clean = urlInput.trim();
    if (!clean) return;
    const normalized = /^https?:\/\//i.test(clean) ? clean : `https://${clean}`;
    setLoadedUrl(normalized);
    setUrlInput(normalized);
  };

  const summarize = async () => {
    if (!pastedText.trim() && !loadedUrl) return;
    setBusy(true);
    try {
      const out = await generateSimpleText(
        pastedText.trim() ? `لخّص هذا النص في نقاط واضحة:\n${pastedText.slice(0, 14000)}` : `قدّم نبذة معلوماتية عن الموقع: ${loadedUrl}`,
        settings.modelTier,
      );
      setSummary(out);
    } catch (err) {
      showToast(formatAiError(err, lang));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container stack">
      <h1 className="page-title"><Globe size={24} color="var(--emerald)" /> {t(lang, 'المتصفح الذكي', 'Smart Browser')}</h1>
      <div className="row">
        <input className="input" dir="ltr" value={urlInput} onChange={(e) => setUrlInput(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && openUrl()} />
        <button type="button" className="btn btn-primary" onClick={openUrl}>{t(lang, 'فتح', 'Go')}</button>
        <a className="btn btn-secondary" href={loadedUrl} target="_blank" rel="noreferrer"><ExternalLink size={16} /></a>
      </div>
      <div className="status-banner info" style={{ borderRadius: 10 }}>
        {t(lang, 'ملاحظة أمنية من المتصفحات: بعض المواقع تمنع عرضها داخل إطار (X-Frame-Options/CSP). عند الحاجة افتحها في تبويب جديد أو الصق نصها أدناه للتلخيص.', 'Browser security note: some sites block iframe embedding (X-Frame-Options/CSP). Open in a new tab or paste text below to summarize.')}
      </div>
      <iframe
        title="Smart Browser"
        src={loadedUrl}
        sandbox="allow-scripts allow-same-origin allow-forms allow-popups"
        style={{ width: '100%', height: 420, border: '1px solid var(--border-strong)', borderRadius: 14, background: '#fff' }}
      />
      <div className="card stack-sm">
        <label className="field-label">{t(lang, 'الصق نص صفحة لتلخيصها بالذكاء الاصطناعي', 'Paste page text to summarize with AI')}</label>
        <textarea className="textarea" value={pastedText} onChange={(e) => setPastedText(e.target.value)} />
        <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void summarize()}>
          {busy ? t(lang, 'جارٍ التلخيص...', 'Summarizing...') : t(lang, 'تلخيص الآن', 'Summarize')}
        </button>
        {summary && <div className="card-emerald" style={{ whiteSpace: 'pre-wrap' }}>{summary}</div>}
      </div>
    </div>
  );
}

export function ShamMapsPage() {
  const { lang, showToast } = useApp();
  const [center, setCenter] = useState({ lat: 33.5138, lon: 36.2765, label: 'دمشق' });
  const [zoomDelta, setZoomDelta] = useState(0.06);
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<{ display_name: string; lat: string; lon: string }[]>([]);
  const [routeFrom, setRouteFrom] = useState<{ lat: number; lon: number } | null>(null);
  const [routeMode, setRouteMode] = useState<'driving' | 'foot' | 'bike'>('driving');
  const [routeInfo, setRouteInfo] = useState<string | null>(null);
  const [favorites, setFavorites] = useState<SavedPlace[]>([]);

  useEffect(() => {
    void idbGet<SavedPlace[]>(IDB_KEYS.SAVED_PLACES, []).then(setFavorites);
  }, []);

  const searchPlace = async () => {
    if (!query.trim()) return;
    try {
      const resp = await fetch(`https://nominatim.openstreetmap.org/search?format=json&limit=5&q=${encodeURIComponent(query)}`);
      const data = (await resp.json()) as { display_name: string; lat: string; lon: string }[];
      setResults(data);
    } catch {
      showToast(t(lang, 'تعذر البحث في OpenStreetMap.', 'Could not query OpenStreetMap.'));
    }
  };

  const locateMe = () => {
    if (!navigator.geolocation) {
      showToast(t(lang, 'المتصفح لا يدعم تحديد الموقع.', 'Geolocation not supported.'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const pt = { lat: pos.coords.latitude, lon: pos.coords.longitude, label: t(lang, 'موقعي الحالي', 'My Location') };
        setCenter(pt);
        setRouteFrom({ lat: pt.lat, lon: pt.lon });
      },
      () => showToast(t(lang, 'تم رفض إذن الموقع أو تعذر تحديده.', 'Location permission denied or unavailable.')),
    );
  };

  const calcRoute = async () => {
    const start = routeFrom ?? { lat: 33.5138, lon: 36.2765 };
    try {
      const resp = await fetch(
        `https://router.project-osrm.org/route/v1/${routeMode}/${start.lon},${start.lat};${center.lon},${center.lat}?overview=false`,
      );
      const data = (await resp.json()) as { routes?: { distance: number; duration: number }[] };
      const r = data.routes?.[0];
      if (!r) {
        setRouteInfo(t(lang, 'لم يتم العثور على مسار.', 'No route found.'));
        return;
      }
      const km = (r.distance / 1000).toFixed(1);
      const mins = Math.round(r.duration / 60);
      setRouteInfo(t(lang, `المسافة: ${km} كم • الوقت المتوقع: ${mins} دقيقة`, `Distance: ${km} km • ETA: ${mins} min`));
    } catch {
      showToast(t(lang, 'تعذر حساب المسار عبر OSRM.', 'OSRM routing failed.'));
    }
  };

  const saveFav = () => {
    const next = [{ id: uid('pl'), name: center.label, lat: center.lat, lon: center.lon }, ...favorites];
    setFavorites(next);
    void idbSet(IDB_KEYS.SAVED_PLACES, next);
    showToast(t(lang, 'تم حفظ المكان في المفضلة.', 'Place saved to favorites.'));
  };

  const bbox = `${center.lon - zoomDelta},${center.lat - zoomDelta},${center.lon + zoomDelta},${center.lat + zoomDelta}`;
  const mapUrl = `https://www.openstreetmap.org/export/embed.html?bbox=${bbox}&layer=mapnik&marker=${center.lat},${center.lon}`;

  return (
    <div className="page-container stack">
      <div className="page-header">
        <div>
          <h1 className="page-title"><MapPin size={24} color="var(--emerald)" /> {t(lang, 'خرائط شام والملاحة', 'Sham Maps & Navigation')}</h1>
          <p className="page-subtitle">OpenStreetMap • Nominatim • OSRM</p>
        </div>
        <div className="row-wrap">
          <button type="button" className="btn btn-secondary btn-sm" onClick={locateMe}><LocateFixed size={15} /> {t(lang, 'موقعي', 'My GPS')}</button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setRouteFrom({ lat: center.lat, lon: center.lon })}>{t(lang, 'تعيين كنقطة انطلاق', 'Set Start')}</button>
          <button type="button" className="btn btn-primary btn-sm" onClick={saveFav}><Star size={14} /> {t(lang, 'حفظ', 'Save')}</button>
        </div>
      </div>

      <div className="row">
        <input className="input" value={query} onChange={(e) => setQuery(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && void searchPlace()} placeholder={t(lang, 'ابحث عن مدينة أو عنوان (مثال: حلب، دمشق)...', 'Search city or address...')} />
        <button type="button" className="btn btn-primary" onClick={() => void searchPlace()}><Search size={16} /></button>
      </div>

      {results.length > 0 && (
        <div className="stack-sm">
          {results.map((r, i) => (
            <button key={i} type="button" className="card-elevated" style={{ textAlign: 'start' }} onClick={() => { setCenter({ lat: +r.lat, lon: +r.lon, label: r.display_name.split(',')[0] }); setResults([]); }}>
              {r.display_name}
            </button>
          ))}
        </div>
      )}

      <iframe title="Sham Maps" src={mapUrl} style={{ width: '100%', height: 390, border: '1px solid var(--border-strong)', borderRadius: 16 }} />

      <div className="row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row">
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setZoomDelta((d) => Math.max(0.005, d * 0.6))}>+</button>
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => setZoomDelta((d) => Math.min(2, d * 1.6))}>-</button>
          <span className="muted" style={{ fontSize: '0.82rem' }}>{center.label} ({center.lat.toFixed(4)}, {center.lon.toFixed(4)})</span>
        </div>
        <div className="row">
          <select className="select" style={{ width: 'auto' }} value={routeMode} onChange={(e) => setRouteMode(e.target.value as 'driving' | 'foot' | 'bike')}>
            <option value="driving">{t(lang, 'سيارة', 'Driving')}</option>
            <option value="foot">{t(lang, 'مشي', 'Walking')}</option>
            <option value="bike">{t(lang, 'دراجة', 'Cycling')}</option>
          </select>
          <button type="button" className="btn btn-blue btn-sm" onClick={() => void calcRoute()}><Navigation size={14} /> {t(lang, 'احسب المسار', 'Route')}</button>
        </div>
      </div>
      {routeInfo && <div className="card-emerald">{routeInfo}</div>}

      {favorites.length > 0 && (
        <div className="card stack-sm">
          <h3 className="section-title">{t(lang, 'الأماكن المحفوظة', 'Saved Places')}</h3>
          {favorites.map((f) => (
            <div key={f.id} className="card-elevated row-between">
              <button type="button" style={{ textAlign: 'start' }} onClick={() => setCenter({ lat: f.lat, lon: f.lon, label: f.name })}>
                <strong>{f.name}</strong> <span className="muted" style={{ fontSize: '0.78rem' }}>{f.lat.toFixed(3)}, {f.lon.toFixed(3)}</span>
              </button>
              <button type="button" className="icon-btn" aria-label="Remove place" onClick={() => { const next = favorites.filter((x) => x.id !== f.id); setFavorites(next); void idbSet(IDB_KEYS.SAVED_PLACES, next); }}>
                <Trash2 size={15} color="#fca5a5" />
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
