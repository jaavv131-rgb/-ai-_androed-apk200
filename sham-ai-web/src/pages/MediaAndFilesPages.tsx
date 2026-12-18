import { useEffect, useRef, useState } from 'react';
import QRCode from 'qrcode';
import { Download, FolderOpen, Image as ImageIcon, QrCode, Sparkles } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { formatBytes, IMAGE_ASPECT_RATIOS, IMAGE_STYLES, t } from '../lib/i18n';
import { listZipEntries, triggerDownload } from '../lib/zip';
import { formatAiError, generateAiImage, generateSimpleText } from '../services/aiService';

export function MediaStudioPage() {
  const { lang, showToast } = useApp();
  const [tab, setTab] = useState<'gen' | 'convert' | 'qr'>('gen');

  // AI Image Gen
  const [prompt, setPrompt] = useState('');
  const [ratio, setRatio] = useState<string>('1:1');
  const [style, setStyle] = useState<string>('cinematic');
  const [genUrl, setGenUrl] = useState<string | null>(null);
  const [genBusy, setGenBusy] = useState(false);

  // Compressor / Resizer / Converter
  const [srcUrl, setSrcUrl] = useState<string | null>(null);
  const [outUrl, setOutUrl] = useState<string | null>(null);
  const [outSize, setOutSize] = useState(0);
  const [format, setFormat] = useState<'image/jpeg' | 'image/png' | 'image/webp'>('image/webp');
  const [quality, setQuality] = useState(0.82);
  const [maxWidth, setMaxWidth] = useState(1280);
  const imgRef = useRef<HTMLInputElement | null>(null);

  // QR
  const [qrText, setQrText] = useState('https://shamai.app');
  const [qrDataUrl, setQrDataUrl] = useState<string>('');

  useEffect(() => {
    if (!qrText.trim()) return;
    void QRCode.toDataURL(qrText, { width: 320, margin: 2, color: { dark: '#03150c', light: '#f3f4f6' } })
      .then(setQrDataUrl)
      .catch(() => {});
  }, [qrText]);

  const runGen = async () => {
    if (!prompt.trim() || genBusy) return;
    setGenBusy(true);
    try {
      const res = await generateAiImage(prompt, ratio, style);
      setGenUrl(res.dataUrl);
    } catch (err) {
      showToast(formatAiError(err, lang));
    } finally {
      setGenBusy(false);
    }
  };

  const runConvert = (url: string) => {
    const img = new Image();
    img.onload = () => {
      const scale = img.naturalWidth > maxWidth ? maxWidth / img.naturalWidth : 1;
      const c = document.createElement('canvas');
      c.width = Math.round(img.naturalWidth * scale);
      c.height = Math.round(img.naturalHeight * scale);
      c.getContext('2d')?.drawImage(img, 0, 0, c.width, c.height);
      c.toBlob((blob) => {
        if (!blob) return;
        setOutSize(blob.size);
        setOutUrl(URL.createObjectURL(blob));
      }, format, quality);
    };
    img.src = url;
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><ImageIcon size={24} color="var(--emerald)" /> {t(lang, 'استوديو الوسائط', 'Media Studio')}</h1>
      <div className="chip-row">
        <button type="button" className={`chip ${tab === 'gen' ? 'active' : ''}`} onClick={() => setTab('gen')}><Sparkles size={14} /> {t(lang, 'توليد صور AI', 'AI Image Gen')}</button>
        <button type="button" className={`chip ${tab === 'convert' ? 'active' : ''}`} onClick={() => setTab('convert')}><ImageIcon size={14} /> {t(lang, 'ضغط وتحويل الصور', 'Compress & Convert')}</button>
        <button type="button" className={`chip ${tab === 'qr' ? 'active' : ''}`} onClick={() => setTab('qr')}><QrCode size={14} /> {t(lang, 'صانع رمز QR', 'QR Generator')}</button>
      </div>

      {tab === 'gen' && (
        <div className="card stack">
          <textarea className="textarea" value={prompt} onChange={(e) => setPrompt(e.target.value)} placeholder={t(lang, 'صف الصورة التي تريد توليدها...', 'Describe the image to generate...')} />
          <div className="grid-2">
            <div>
              <label className="field-label">{t(lang, 'الأبعاد', 'Aspect Ratio')}</label>
              <select className="select" value={ratio} onChange={(e) => setRatio(e.target.value)}>
                {IMAGE_ASPECT_RATIOS.map((r) => <option key={r} value={r}>{r}</option>)}
              </select>
            </div>
            <div>
              <label className="field-label">{t(lang, 'الأسلوب', 'Style')}</label>
              <select className="select" value={style} onChange={(e) => setStyle(e.target.value)}>
                {IMAGE_STYLES.map((s) => <option key={s.key} value={s.key}>{lang === 'en' ? s.en : s.ar}</option>)}
              </select>
            </div>
          </div>
          <button type="button" className="btn btn-primary" disabled={genBusy || !prompt.trim()} onClick={() => void runGen()}>
            {genBusy ? t(lang, 'جارٍ التوليد...', 'Generating...') : t(lang, 'توليد الصورة (Nano Banana)', 'Generate Image')}
          </button>
          {genUrl && (
            <div className="stack-sm">
              <img src={genUrl} alt="Generated" style={{ borderRadius: 14, maxHeight: 440, objectFit: 'contain' }} />
              <a className="btn btn-secondary" href={genUrl} download="sham-ai-image.png"><Download size={16} /> {t(lang, 'تحميل', 'Download')}</a>
            </div>
          )}
        </div>
      )}

      {tab === 'convert' && (
        <div className="card stack">
          <input ref={imgRef} type="file" accept="image/*" hidden onChange={(e) => {
            const f = e.target.files?.[0];
            if (!f) return;
            const u = URL.createObjectURL(f);
            setSrcUrl(u);
            runConvert(u);
          }} />
          <button type="button" className="btn btn-secondary" onClick={() => imgRef.current?.click()}>{t(lang, 'اختر صورة', 'Pick Image')}</button>
          <div className="grid-3">
            <div>
              <label className="field-label">{t(lang, 'الصيغة', 'Format')}</label>
              <select className="select" value={format} onChange={(e) => setFormat(e.target.value as typeof format)}>
                <option value="image/webp">WebP</option>
                <option value="image/jpeg">JPEG</option>
                <option value="image/png">PNG</option>
              </select>
            </div>
            <div>
              <label className="field-label">{t(lang, 'الجودة', 'Quality')}: {Math.round(quality * 100)}%</label>
              <input className="range" type="range" min={0.1} max={1} step={0.05} value={quality} onChange={(e) => setQuality(+e.target.value)} />
            </div>
            <div>
              <label className="field-label">{t(lang, 'أقصى عرض (px)', 'Max Width')}</label>
              <input className="input" type="number" value={maxWidth} onChange={(e) => setMaxWidth(+e.target.value || 1280)} />
            </div>
          </div>
          {srcUrl && <button type="button" className="btn btn-primary" onClick={() => runConvert(srcUrl)}>{t(lang, 'تطبيق الضغط والتحويل', 'Convert Now')}</button>}
          {outUrl && (
            <div className="stack-sm">
              <img src={outUrl} alt="Converted" style={{ maxHeight: 300, objectFit: 'contain', borderRadius: 12 }} />
              <div className="row-between">
                <span className="badge">{formatBytes(outSize)}</span>
                <a className="btn btn-primary btn-sm" href={outUrl} download={`sham-converted.${format.split('/')[1]}`}><Download size={14} /> {t(lang, 'تنزيل', 'Download')}</a>
              </div>
            </div>
          )}
        </div>
      )}

      {tab === 'qr' && (
        <div className="card stack" style={{ alignItems: 'center' }}>
          <input className="input" value={qrText} onChange={(e) => setQrText(e.target.value)} placeholder={t(lang, 'أدخل رابطاً أو نصاً...', 'Enter URL or text...')} />
          {qrDataUrl && (
            <>
              <img src={qrDataUrl} alt="QR Code" style={{ width: 240, height: 240, borderRadius: 14, border: '2px solid var(--emerald)' }} />
              <button type="button" className="btn btn-primary" onClick={() => {
                fetch(qrDataUrl).then((r) => r.blob()).then((b) => triggerDownload(b, 'sham-qr.png'));
              }}>
                <Download size={16} /> {t(lang, 'تحميل PNG', 'Download PNG')}
              </button>
            </>
          )}
        </div>
      )}
    </div>
  );
}

export function FilesManagerPage() {
  const { lang, settings, showToast } = useApp();
  const [fileName, setFileName] = useState('');
  const [fileSize, setFileSize] = useState(0);
  const [content, setContent] = useState('');
  const [zipEntries, setZipEntries] = useState<{ name: string; size: number }[]>([]);
  const [question, setQuestion] = useState(t(lang, 'لخّص محتوى هذا الملف في نقاط رئيسية.', 'Summarize this file in key points.'));
  const [aiResult, setAiResult] = useState('');
  const [busy, setBusy] = useState(false);

  const openFile = async (f: File) => {
    setFileName(f.name);
    setFileSize(f.size);
    setZipEntries([]);
    setAiResult('');
    if (f.name.toLowerCase().endsWith('.zip')) {
      const buf = await f.arrayBuffer();
      setZipEntries(listZipEntries(new Uint8Array(buf)));
      setContent('');
    } else {
      const txt = await f.text().catch(() => '');
      setContent(txt.slice(0, 60_000));
    }
  };

  const askAi = async () => {
    if (!content.trim() || busy) return;
    setBusy(true);
    try {
      const out = await generateSimpleText(`${question}\n\n[الملف: ${fileName}]\n${content.slice(0, 24_000)}`, settings.modelTier);
      setAiResult(out);
    } catch (err) {
      showToast(formatAiError(err, lang));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><FolderOpen size={24} color="var(--emerald)" /> {t(lang, 'مدير الملفات', 'Files Manager')}</h1>
      <div className="card stack">
        <input type="file" onChange={(e) => { const f = e.target.files?.[0]; if (f) void openFile(f); }} />
        {fileName && (
          <div className="row-between">
            <strong>{fileName}</strong>
            <span className="badge muted">{formatBytes(fileSize)}</span>
          </div>
        )}
        {zipEntries.length > 0 && (
          <div className="card-elevated stack-sm">
            <strong>{t(lang, `محتويات الأرشيف (${zipEntries.length} ملف)`, `Archive contents (${zipEntries.length} files)`)}</strong>
            {zipEntries.map((z) => (
              <div key={z.name} className="row-between" style={{ fontSize: '0.82rem' }}>
                <span className="mono">{z.name}</span>
                <span className="muted">{formatBytes(z.size)}</span>
              </div>
            ))}
          </div>
        )}
        {content && (
          <>
            <textarea className="textarea mono" style={{ minHeight: 200, fontSize: '0.8rem' }} value={content} readOnly />
            <div className="row">
              <input className="input" value={question} onChange={(e) => setQuestion(e.target.value)} />
              <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void askAi()}>
                {busy ? '...' : t(lang, 'تحليل', 'Analyze')}
              </button>
            </div>
          </>
        )}
        {aiResult && <div className="card-emerald" style={{ whiteSpace: 'pre-wrap' }}>{aiResult}</div>}
      </div>
    </div>
  );
}
