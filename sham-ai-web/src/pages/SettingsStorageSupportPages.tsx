import { useEffect, useRef, useState } from 'react';
import {
  Download,
  HardDrive,
  KeyRound,
  LifeBuoy,
  RefreshCw,
  Settings as SettingsIcon,
  Shield,
  Smartphone,
  Trash2,
  Type,
  Upload,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { LoginRequestsAdminSection } from '../components/LoginRequestsAdminSection';
import { CATALOG } from '../data/catalog';
import { formatBytes, MODEL_TIERS, t } from '../lib/i18n';
import { idbClearAll, idbExportAll, idbImportAll } from '../lib/idb';
import { triggerDownload } from '../lib/zip';
import {
  createAnnouncement,
  createFallbackLinkCode,
  listAnnouncements,
  listReports,
  listSupportTickets,
  submitReport,
  submitSupportTicket,
} from '../services/syncService';
import type { ModelTierKey } from '../types';

export function SettingsPage() {
  const { lang, settings, updateSettings, user, isAdmin, syncStatus, syncNow, navigate, showToast } = useApp();
  const [linkCode, setLinkCode] = useState<string | null>(null);
  const importRef = useRef<HTMLInputElement | null>(null);

  const exportBackup = async () => {
    const data = await idbExportAll();
    triggerDownload(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }), `sham-ai-backup-${Date.now()}.json`);
    showToast(t(lang, 'تم تنزيل النسخة الاحتياطية.', 'Backup exported.'));
  };

  const importBackup = async (file: File) => {
    try {
      const parsed = JSON.parse(await file.text()) as Record<string, unknown>;
      await idbImportAll(parsed);
      showToast(t(lang, 'تم استعادة النسخة الاحتياطية. أعد تحميل الصفحة.', 'Backup restored. Reload the page.'));
    } catch {
      showToast(t(lang, 'ملف النسخة الاحتياطية غير صالح.', 'Invalid backup JSON file.'));
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><SettingsIcon size={24} color="var(--emerald)" /> {t(lang, 'الإعدادات', 'Settings')}</h1>

      <div className="card-emerald row-between" style={{ flexWrap: 'wrap' }}>
        <div>
          <strong>{user ? user.email : t(lang, 'الربط التلقائي بالحساب', 'Automatic Account Linking')}</strong>
          <div className="muted" style={{ fontSize: '0.82rem' }}>
            {user
              ? t(lang, `مرتبط تلقائياً مع تطبيق أندرويد • الحالة: ${syncStatus}`, `Auto-linked with Android app • Status: ${syncStatus}`)
              : t(lang, 'سجّل الدخول بنفس حساب Google في التطبيق للمزامنة التلقائية بدون أكواد.', 'Sign in with the same Google account as Android for automatic sync.')}
          </div>
        </div>
        {user ? (
          <button type="button" className="btn btn-secondary btn-sm" onClick={() => void syncNow()}>
            <RefreshCw size={14} /> {t(lang, 'مزامنة', 'Sync')}
          </button>
        ) : (
          <button type="button" className="btn btn-primary btn-sm" onClick={() => navigate('auth_portal')}>
            {t(lang, 'تسجيل الدخول', 'Sign In')}
          </button>
        )}
      </div>

      <div className="card stack">
        <h3 className="section-title">{t(lang, 'نموذج الذكاء الاصطناعي واللهجة', 'AI Model & Dialect')}</h3>
        <div className="chip-wrap">
          {(Object.keys(MODEL_TIERS) as ModelTierKey[]).map((k) => (
            <button key={k} type="button" className={`chip ${settings.modelTier === k ? 'active' : ''}`} onClick={() => updateSettings({ modelTier: k })}>
              {lang === 'en' ? MODEL_TIERS[k].labelEn : MODEL_TIERS[k].labelAr}
            </button>
          ))}
        </div>
        <select className="select" value={settings.dialect} onChange={(e) => updateSettings({ dialect: e.target.value as typeof settings.dialect })}>
          <option value="syrian">{t(lang, 'عربية بلمسة سورية لطيفة', 'Arabic (Syrian touch)')}</option>
          <option value="msa">{t(lang, 'العربية الفصحى الحديثة', 'Modern Standard Arabic')}</option>
          <option value="english">English</option>
        </select>
        <label className="row" style={{ fontSize: '0.88rem' }}>
          <input type="checkbox" checked={settings.autoMemoryCapture} onChange={(e) => updateSettings({ autoMemoryCapture: e.target.checked })} />
          {t(lang, 'حفظ تلقائي لعبارات «تذكر أن…» في الذاكرة الموحدة', 'Auto-capture "remember that..." phrases into unified memory')}
        </label>
        <label className="row" style={{ fontSize: '0.88rem' }}>
          <input type="checkbox" checked={settings.merchantModeEnabled} onChange={(e) => updateSettings({ merchantModeEnabled: e.target.checked })} />
          {t(lang, 'تفعيل وضع التاجر', 'Enable Merchant Mode')}
        </label>
      </div>

      <div className="grid-2">
        <button type="button" className="hub-tile" onClick={() => navigate('fonts_appearance')}>
          <Type size={20} color="var(--emerald)" />
          <strong>{t(lang, 'الخطوط والمظهر', 'Fonts & Appearance')}</strong>
          <span className="muted" style={{ fontSize: '0.8rem' }}>{t(lang, '28 خطاً، الحجم، RTL/LTR', '28 fonts, scale, RTL/LTR')}</span>
        </button>
        <button type="button" className="hub-tile" onClick={() => navigate('smart_storage')}>
          <HardDrive size={20} color="var(--emerald)" />
          <strong>{t(lang, 'التخزين الذكي', 'Smart Storage')}</strong>
        </button>
        <button type="button" className="hub-tile" onClick={() => navigate('download_app')}>
          <Smartphone size={20} color="var(--emerald)" />
          <strong>{t(lang, 'تحميل تطبيق Sham AI', 'Download Android APK')}</strong>
        </button>
        <button type="button" className="hub-tile" onClick={() => navigate('support_reports')}>
          <LifeBuoy size={20} color="var(--emerald)" />
          <strong>{t(lang, 'الدعم والبلاغات', 'Support & Reports')}</strong>
        </button>
        {isAdmin && (
          <button type="button" className="hub-tile" onClick={() => navigate('admin_panel')}>
            <Shield size={20} color="var(--emerald)" />
            <strong>{t(lang, 'لوحة الإدارة', 'Admin Panel')}</strong>
          </button>
        )}
      </div>

      {user && (
        <div className="card stack-sm">
          <div className="row"><KeyRound size={17} color="var(--emerald)" /><strong>{t(lang, 'كود ربط احتياطي (اختياري)', 'Fallback Link Code (Optional)')}</strong></div>
          <p className="muted" style={{ margin: 0, fontSize: '0.8rem' }}>{t(lang, 'لا تحتاجه عادةً لأن الربط يتم تلقائياً بحساب Google. متاح فقط إذا رغبت بربط جهاز آخر.', 'Normally unnecessary because Google Sign-In links automatically. Use only to link a secondary device.')}</p>
          <button type="button" className="btn btn-secondary btn-sm" onClick={async () => {
            try { setLinkCode(await createFallbackLinkCode(user)); } catch (e) { showToast(e instanceof Error ? e.message : String(e)); }
          }}>{t(lang, 'إنشاء كود مؤقت (10 دقائق)', 'Generate 10-min Code')}</button>
          {linkCode && <div className="card-elevated mono" style={{ textAlign: 'center', fontSize: '1.1rem', color: 'var(--emerald-bright)' }}>{linkCode}</div>}
        </div>
      )}

      <div className="card row-wrap">
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => void exportBackup()}><Download size={14} /> {t(lang, 'تصدير نسخة JSON', 'Export JSON Backup')}</button>
        <input ref={importRef} type="file" accept="application/json" hidden onChange={(e) => { const f = e.target.files?.[0]; if (f) void importBackup(f); }} />
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => importRef.current?.click()}><Upload size={14} /> {t(lang, 'استيراد نسخة', 'Import Backup')}</button>
        <button type="button" className="btn btn-danger btn-sm" onClick={async () => { await idbClearAll(); showToast(t(lang, 'تم مسح البيانات المحلية.', 'Local data cleared.')); }}><Trash2 size={14} /> {t(lang, 'مسح المحلي', 'Wipe Local')}</button>
      </div>
    </div>
  );
}

export function FontsAppearancePage() {
  const { lang, settings, updateSettings } = useApp();
  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Type size={24} color="var(--emerald)" /> {t(lang, 'الخطوط والمظهر', 'Fonts & Appearance')}</h1>
      <div className="card stack">
        <div className="row-between">
          <strong>{t(lang, 'لغة الواجهة والاتجاه', 'Language & Direction')}</strong>
          <div className="row">
            <button type="button" className={`chip ${settings.language === 'ar' ? 'active' : ''}`} onClick={() => updateSettings({ language: 'ar' })}>العربية (RTL)</button>
            <button type="button" className={`chip ${settings.language === 'en' ? 'active' : ''}`} onClick={() => updateSettings({ language: 'en' })}>English (LTR)</button>
          </div>
        </div>
        <label className="stack-sm">
          {t(lang, 'حجم الخط', 'Font Scale')}: {Math.round(settings.fontScale * 100)}%
          <input className="range" type="range" min={0.85} max={1.3} step={0.05} value={settings.fontScale} onChange={(e) => updateSettings({ fontScale: +e.target.value })} />
        </label>
        <label className="row">
          <input type="checkbox" checked={settings.showWatermark} onChange={(e) => updateSettings({ showWatermark: e.target.checked })} />
          {t(lang, 'إظهار العلامة المائية المتحركة (SHOR AI)', 'Show animated watermark (SHOR AI)')}
        </label>
      </div>
      <div className="grid-3">
        {CATALOG.fonts.map((f) => (
          <button
            key={f.key}
            type="button"
            className={`card ${settings.fontKey === f.key ? 'card-emerald' : ''}`}
            style={{ textAlign: 'start' }}
            onClick={() => updateSettings({ fontKey: f.key })}
          >
            <div style={{ fontFamily: f.family, fontSize: '1.15rem', color: 'var(--text-bright)' }}>{f.nameAr}</div>
            <div className="muted" style={{ fontSize: '0.78rem' }}>{f.nameEn}</div>
          </button>
        ))}
      </div>
    </div>
  );
}

export function SmartStoragePage() {
  const { lang, showToast } = useApp();
  const [usage, setUsage] = useState(0);
  const [quota, setQuota] = useState(0);

  const refresh = () => {
    navigator.storage?.estimate?.().then((est) => {
      setUsage(est.usage ?? 0);
      setQuota(est.quota ?? 0);
    }).catch(() => {});
  };
  useEffect(refresh, []);
  const pct = quota > 0 ? Math.min(100, (usage / quota) * 100) : 0;

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><HardDrive size={24} color="var(--emerald)" /> {t(lang, 'التخزين الذكي', 'Smart Storage')}</h1>
      <div className="card stack">
        <div className="row-between">
          <strong>{formatBytes(usage)} / {formatBytes(quota)}</strong>
          <span className="badge">{pct.toFixed(1)}%</span>
        </div>
        <div className="progress-track"><div className="progress-fill" style={{ width: `${pct}%` }} /></div>
        <div className="row-wrap">
          <button type="button" className="btn btn-secondary" onClick={refresh}>{t(lang, 'تحديث', 'Refresh')}</button>
          <button type="button" className="btn btn-danger" onClick={async () => {
            if ('caches' in window) {
              const keys = await caches.keys();
              await Promise.all(keys.map((k) => caches.delete(k)));
            }
            refresh();
            showToast(t(lang, 'تم تنظيف الذاكرة المؤقتة (Cache).', 'Cache cleared.'));
          }}>{t(lang, 'تنظيف الكاش', 'Clear Cache')}</button>
        </div>
      </div>
    </div>
  );
}

export function SupportReportsPage() {
  const { lang, user, showToast, navigate } = useApp();
  const [subject, setSubject] = useState('');
  const [desc, setDesc] = useState('');
  const [rptDesc, setRptDesc] = useState('');
  const [tickets, setTickets] = useState<{ id: string; trackingCode: string; subject: string; status: string }[]>([]);
  const wa = import.meta.env.VITE_SUPPORT_WHATSAPP?.trim();

  useEffect(() => {
    if (!user) return;
    void listSupportTickets(user.uid, false).then(setTickets).catch(() => {});
  }, [user]);

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><LifeBuoy size={24} color="var(--emerald)" /> {t(lang, 'الدعم والبلاغات', 'Support & Reports')}</h1>
      <div className="grid-2">
        <div className="card stack">
          <h3 className="section-title">{t(lang, 'تذكرة دعم فني', 'Support Ticket')}</h3>
          <input className="input" placeholder={t(lang, 'الموضوع', 'Subject')} value={subject} onChange={(e) => setSubject(e.target.value)} />
          <textarea className="textarea" placeholder={t(lang, 'اشرح المشكلة...', 'Describe the issue...')} value={desc} onChange={(e) => setDesc(e.target.value)} />
          <button type="button" className="btn btn-primary" onClick={async () => {
            if (!user) { navigate('auth_portal'); return; }
            if (subject.trim().length < 2 || desc.trim().length < 3) return;
            try {
              const code = await submitSupportTicket(user, 'general', subject.trim(), desc.trim());
              showToast(t(lang, `تم إرسال التذكرة: ${code}`, `Ticket submitted: ${code}`));
              setSubject(''); setDesc('');
              setTickets(await listSupportTickets(user.uid, false));
            } catch (e) { showToast(e instanceof Error ? e.message : String(e)); }
          }}>{t(lang, 'إرسال التذكرة', 'Submit Ticket')}</button>
        </div>

        <div className="card stack" style={{ alignItems: 'center', textAlign: 'center' }}>
          <h3 className="section-title">{t(lang, 'رمز الدعم المباشر', 'Direct Support QR')}</h3>
          <img src="/assets/support-qr.jpg" alt="Support QR" style={{ width: 180, height: 180, borderRadius: 12, objectFit: 'cover' }} />
          {wa && <a className="btn btn-secondary btn-sm" href={`https://wa.me/${wa}`} target="_blank" rel="noreferrer">WhatsApp</a>}
        </div>
      </div>

      <div className="card stack">
        <h3 className="section-title">{t(lang, 'إبلاغ عن مشكلة أو مخالفة', 'Submit Report')}</h3>
        <textarea className="textarea" value={rptDesc} onChange={(e) => setRptDesc(e.target.value)} placeholder={t(lang, 'تفاصيل البلاغ...', 'Report details...')} />
        <button type="button" className="btn btn-secondary" onClick={async () => {
          if (!user) { navigate('auth_portal'); return; }
          if (rptDesc.trim().length < 3) return;
          try {
            const code = await submitReport(user, 'app_bug', 'web_client', 'general', rptDesc.trim());
            showToast(`Report: ${code}`); setRptDesc('');
          } catch (e) { showToast(e instanceof Error ? e.message : String(e)); }
        }}>{t(lang, 'إرسال البلاغ', 'Send Report')}</button>
      </div>

      {tickets.length > 0 && (
        <div className="card stack-sm">
          <h3 className="section-title">{t(lang, 'تذاكرك', 'Your Tickets')}</h3>
          {tickets.map((tk) => <div key={tk.id} className="row-between"><span>{tk.trackingCode} — {tk.subject}</span><span className="badge">{tk.status}</span></div>)}
        </div>
      )}
    </div>
  );
}

export function AdminPanelPage() {
  const { lang, user, isAdmin, navigate, showToast } = useApp();
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [announcements, setAnnouncements] = useState<{ id: string; title: string; body: string }[]>([]);
  const [reports, setReports] = useState<{ id: string; trackingCode: string; category: string; status: string; description: string }[]>([]);
  const [tickets, setTickets] = useState<{ id: string; trackingCode: string; subject: string; status: string }[]>([]);

  useEffect(() => {
    if (!user || !isAdmin) return;
    void listAnnouncements().then(setAnnouncements).catch(() => {});
    void listReports(user.uid, true).then(setReports).catch(() => {});
    void listSupportTickets(user.uid, true).then(setTickets).catch(() => {});
  }, [user, isAdmin]);

  if (!isAdmin) {
    return <div className="page-container narrow card" style={{ marginTop: 28 }}>{t(lang, 'هذه الصفحة مخصصة لمالك المنصة والمشرفين فقط.', 'Restricted to Platform Owner and admins.')}</div>;
  }

  return (
    <div className="page-container stack">
      <div className="page-header">
        <h1 className="page-title"><Shield size={24} color="var(--emerald)" /> {t(lang, 'لوحة الإدارة', 'Admin Panel')}</h1>
        <button type="button" className="btn btn-primary" onClick={() => navigate('download_app')}><Smartphone size={16} /> {t(lang, 'إدارة ورفع APK', 'Manage APK Release')}</button>
      </div>
      <LoginRequestsAdminSection />
      <div className="card stack">
        <h3 className="section-title">{t(lang, 'نشر إعلان عام', 'Publish Announcement')}</h3>
        <input className="input" placeholder={t(lang, 'العنوان', 'Title')} value={title} onChange={(e) => setTitle(e.target.value)} />
        <textarea className="textarea" placeholder={t(lang, 'نص الإعلان...', 'Announcement body...')} value={body} onChange={(e) => setBody(e.target.value)} />
        <button type="button" className="btn btn-primary" onClick={async () => {
          if (!user || !title.trim()) return;
          try { await createAnnouncement(user, title.trim(), body.trim()); setTitle(''); setBody(''); setAnnouncements(await listAnnouncements()); showToast('Published'); }
          catch (e) { showToast(e instanceof Error ? e.message : String(e)); }
        }}>{t(lang, 'نشر', 'Publish')}</button>
      </div>
      <div className="grid-2">
        <div className="card stack-sm"><h3 className="section-title">{t(lang, `البلاغات (${reports.length})`, `Reports (${reports.length})`)}</h3>{reports.map((r) => <div key={r.id} className="card-elevated"><strong>{r.trackingCode}</strong> ({r.status})<div className="muted" style={{ fontSize: '0.8rem' }}>{r.description.slice(0, 120)}</div></div>)}</div>
        <div className="card stack-sm"><h3 className="section-title">{t(lang, `التذاكر (${tickets.length})`, `Tickets (${tickets.length})`)}</h3>{tickets.map((tk) => <div key={tk.id} className="card-elevated row-between"><span>{tk.trackingCode} — {tk.subject}</span><span className="badge">{tk.status}</span></div>)}</div>
      </div>
      {announcements.length > 0 && <div className="card stack-sm"><h3 className="section-title">{t(lang, 'الإعلانات النشطة', 'Announcements')}</h3>{announcements.map((a) => <div key={a.id} className="card-elevated"><strong>{a.title}</strong><p style={{ margin: '4px 0 0' }}>{a.body}</p></div>)}</div>}
    </div>
  );
}
