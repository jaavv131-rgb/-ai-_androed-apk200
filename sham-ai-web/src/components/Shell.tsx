import type { ReactNode } from 'react';
import {
  BookOpen,
  Code2,
  Download,
  Film,
  Grid2x2,
  MessageSquare,
  Settings,
  Smartphone,
  Terminal,
  User as UserIcon,
  WifiOff,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t } from '../lib/i18n';
import { AnimatedWatermark } from './AnimatedWatermark';
import type { RouteId } from '../types';

export function Shell({ children }: { children: ReactNode }) {
  const {
    route,
    navigate,
    user,
    lang,
    isOnline,
    isConfigured,
    settings,
    bgExport,
    setBgExport,
    installPrompt,
    triggerInstall,
    toastMsg,
  } = useApp();

  const primaryTabs: { id: RouteId; ar: string; en: string; icon: ReactNode }[] = [
    { id: 'home', ar: 'المحادثة', en: 'Chat', icon: <MessageSquare size={20} /> },
    { id: 'library', ar: 'المكتبة', en: 'Library', icon: <BookOpen size={20} /> },
    { id: 'command', ar: 'Command', en: 'Command', icon: <Terminal size={20} /> },
    { id: 'profile', ar: 'ملفي', en: 'Profile', icon: <UserIcon size={20} /> },
    { id: 'settings', ar: 'الإعدادات', en: 'Settings', icon: <Settings size={20} /> },
  ];

  const isStudioFull = route === 'coding_lab' || route === 'video_editor' || route === 'home';

  return (
    <div className="app-shell">
      {/* Desktop Sidebar */}
      <aside className="sidebar">
        <div className="brand-row">
          <img src="/assets/sham-logo.jpg" alt="Sham AI" className="brand-logo" />
          <div>
            <div className="brand-title">Sham AI</div>
            <div className="brand-sub">
              <span className="syria-bar" />
              <span>{t(lang, 'منصة الويب', 'Web Platform')}</span>
            </div>
          </div>
        </div>

        <nav className="stack-sm">
          {primaryTabs.map((tab) => (
            <button
              key={tab.id}
              type="button"
              className={`nav-item ${route === tab.id ? 'active' : ''}`}
              onClick={() => navigate(tab.id)}
            >
              {tab.icon}
              <span>{lang === 'en' ? tab.en : tab.ar}</span>
            </button>
          ))}

          <div className="nav-group-label">{t(lang, 'الاستوديوهات والأدوات', 'Studios & Tools')}</div>
          <button type="button" className={`nav-item ${route === 'agents_hub' ? 'active' : ''}`} onClick={() => navigate('agents_hub')}>
            <Grid2x2 size={19} />
            <span>{t(lang, 'جميع الأقسام (21+)', 'All Sections (21+)')}</span>
          </button>
          <button type="button" className={`nav-item ${route === 'coding_lab' ? 'active' : ''}`} onClick={() => navigate('coding_lab')}>
            <Code2 size={19} />
            <span>{t(lang, 'استوديو المبرمج', 'Programmer Studio')}</span>
          </button>
          <button type="button" className={`nav-item ${route === 'video_editor' ? 'active' : ''}`} onClick={() => navigate('video_editor')}>
            <Film size={19} />
            <span>{t(lang, 'استوديو المونتاج', 'Montage Studio')}</span>
          </button>

          <div className="nav-group-label">{t(lang, 'التطبيق', 'Mobile App')}</div>
          <button type="button" className={`nav-item ${route === 'download_app' ? 'active' : ''}`} onClick={() => navigate('download_app')}>
            <Smartphone size={19} color="var(--emerald)" />
            <span>{t(lang, 'تحميل تطبيق Sham AI', 'Download App (APK)')}</span>
          </button>
          {installPrompt && (
            <button type="button" className="nav-item" onClick={() => void triggerInstall()}>
              <Download size={19} />
              <span>{t(lang, 'تثبيت كتطبيق ويب (PWA)', 'Install Web App (PWA)')}</span>
            </button>
          )}
        </nav>

        <div style={{ marginTop: 'auto', paddingTop: 14, borderTop: '1px solid var(--border-subtle)' }}>
          <button
            type="button"
            className="nav-item"
            onClick={() => navigate(user ? 'profile' : 'auth_portal')}
          >
            {user?.photoURL ? (
              <img src={user.photoURL} alt="" style={{ width: 28, height: 28, borderRadius: '50%', objectFit: 'cover' }} />
            ) : (
              <UserIcon size={20} />
            )}
            <div style={{ overflow: 'hidden' }}>
              <div style={{ fontSize: '0.84rem', fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {user ? user.displayName || user.email : t(lang, 'تسجيل الدخول', 'Sign In')}
              </div>
              <div className="muted" style={{ fontSize: '0.68rem' }}>
                {user ? t(lang, 'مربوط تلقائياً بالتطبيق', 'Synced with Android') : t(lang, 'وضع محلي', 'Local mode')}
              </div>
            </div>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="main-area">
        {/* Mobile Top Bar */}
        <header className="mobile-topbar">
          <button type="button" className="row" style={{ gap: 8 }} onClick={() => navigate('home')}>
            <img src="/assets/sham-logo.jpg" alt="Sham AI" className="brand-logo" style={{ width: 32, height: 32 }} />
            <strong style={{ color: 'var(--text-bright)', fontSize: '1rem' }}>Sham AI</strong>
          </button>
          <div className="row" style={{ gap: 4 }}>
            <button type="button" className="icon-btn" aria-label="Download App" onClick={() => navigate('download_app')}>
              <Smartphone size={20} color="var(--emerald)" />
            </button>
            <button type="button" className="icon-btn" aria-label="All Sections" onClick={() => navigate('agents_hub')}>
              <Grid2x2 size={20} />
            </button>
          </div>
        </header>

        {!isOnline && (
          <div className="status-banner">
            <WifiOff size={15} />
            <span>
              {t(
                lang,
                'أنت غير متصل بالإنترنت — الأدوات المحلية تعمل، بينما الذكاء الاصطناعي والمزامنة يتطلبان اتصالاً.',
                'Offline — local tools work, while AI models and cloud sync require internet.',
              )}
            </span>
          </div>
        )}

        {!isConfigured && isOnline && route !== 'video_editor' && route !== 'coding_lab' && (
          <div className="status-banner info">
            <span>
              {t(
                lang,
                'وضع محلي (إعدادات Firebase غير مُضافة في .env بعد). أضف مفاتيح تطبيق الويب لتفعيل الذكاء الاصطناعي وتسجيل الدخول.',
                'Local mode (Firebase Web keys not set in .env yet). Add them to enable AI & Google Sign-In.',
              )}
            </span>
          </div>
        )}

        <main className="page-content">{children}</main>

        {/* Mobile Bottom Navigation */}
        <nav className="bottom-nav">
          {primaryTabs.map((tab) => (
            <button
              key={tab.id}
              type="button"
              className={`bottom-nav-btn ${route === tab.id ? 'active' : ''}`}
              onClick={() => navigate(tab.id)}
            >
              {tab.icon}
              <span>{lang === 'en' ? tab.en : tab.ar}</span>
            </button>
          ))}
        </nav>
      </div>

      {/* Floating Background Export Progress */}
      {(bgExport.active || bgExport.downloadUrl || bgExport.error) && (
        <div className="export-float-banner stack-sm">
          <div className="row-between">
            <strong style={{ fontSize: '0.84rem' }}>{bgExport.projectName || t(lang, 'تصدير الفيديو', 'Video Export')}</strong>
            <button
              type="button"
              aria-label="Close export status"
              onClick={() => setBgExport({ active: false, projectName: '', progress: 0, statusText: '' })}
            >
              <X size={16} />
            </button>
          </div>
          <div className="muted" style={{ fontSize: '0.76rem' }}>{bgExport.statusText}</div>
          {bgExport.active && (
            <div className="progress-track">
              <div className="progress-fill" style={{ width: `${bgExport.progress}%` }} />
            </div>
          )}
          {bgExport.downloadUrl && (
            <a className="btn btn-primary btn-sm" href={bgExport.downloadUrl} download={bgExport.fileName || 'sham-ai-export.webm'}>
              <Download size={14} /> {t(lang, 'تنزيل الفيديو', 'Download Video')}
            </a>
          )}
          {bgExport.error && <div style={{ color: '#fca5a5', fontSize: '0.76rem' }}>{bgExport.error}</div>}
        </div>
      )}

      {!isStudioFull && <AnimatedWatermark visible={settings.showWatermark} label={settings.watermarkLabel} />}
      {toastMsg && <div className="toast" role="status">{toastMsg}</div>}
    </div>
  );
}
