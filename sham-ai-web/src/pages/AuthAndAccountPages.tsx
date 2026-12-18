import { useEffect, useState } from 'react';
import { BadgeCheck, Brain, LogIn, LogOut, RefreshCw, Save, Trash2, User as UserIcon } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t } from '../lib/i18n';
import { fetchUserProfile, listLinkedSessions, revokeLinkedSession, saveUserProfile } from '../services/syncService';
import type { UserProfile } from '../types';

export function AuthPortalPage() {
  const { lang, isConfigured, loginWithGoogle, navigate, showToast } = useApp();
  const [busy, setBusy] = useState(false);

  const handleGoogle = async () => {
    setBusy(true);
    try {
      await loginWithGoogle();
      showToast(t(lang, 'تم تسجيل الدخول وربط حسابك تلقائياً!', 'Signed in and automatically linked!'));
      navigate('home');
    } catch (err) {
      showToast(err instanceof Error ? err.message : String(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow" style={{ paddingTop: 40 }}>
      <div className="card-emerald stack" style={{ maxWidth: 460, margin: '0 auto', textAlign: 'center', padding: 28 }}>
        <img src="/assets/sham-logo.jpg" alt="Sham AI" style={{ width: 78, height: 78, borderRadius: 22, margin: '0 auto', border: '2px solid var(--emerald)' }} />
        <h1 style={{ margin: 0 }}>{t(lang, 'تسجيل الدخول إلى Sham AI', 'Sign in to Sham AI')}</h1>
        <p className="muted" style={{ margin: 0, fontSize: '0.9rem' }}>
          {t(
            lang,
            'سجّل دخولك بنفس حساب Google المستخدم في تطبيق Sham AI على أندرويد ليتم الربط والمزامنة تلقائياً بدون أي أكواد ربط سرية.',
            'Sign in with the same Google account used in Sham AI Android to link and sync automatically — no manual secret codes required.',
          )}
        </p>
        {!isConfigured && (
          <div className="status-banner info" style={{ borderRadius: 10 }}>
            {t(lang, 'أضف قيم VITE_FIREBASE_API_KEY و VITE_FIREBASE_APP_ID في ملف .env لتفعيل تسجيل الدخول.', 'Add VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID in .env to enable sign-in.')}
          </div>
        )}
        <button type="button" className="btn btn-primary" disabled={!isConfigured || busy} onClick={() => void handleGoogle()}>
          <LogIn size={17} /> {busy ? t(lang, 'جارٍ الدخول...', 'Signing in...') : t(lang, 'المتابعة باستخدام Google', 'Continue with Google')}
        </button>
        <button type="button" className="btn btn-secondary" onClick={() => navigate('home')}>
          {t(lang, 'المتابعة محلياً بدون حساب', 'Continue Locally Without Account')}
        </button>
      </div>
    </div>
  );
}

export function ProfilePage() {
  const {
    lang,
    user,
    profile,
    isOwner,
    conversations,
    memoryItems,
    addMemory,
    removeMemory,
    syncStatus,
    lastSyncAt,
    syncNow,
    navigate,
    logout,
  } = useApp();
  const [newMem, setNewMem] = useState('');

  return (
    <div className="page-container narrow stack">
      <div className="card-emerald row-between" style={{ flexWrap: 'wrap' }}>
        <div className="row" style={{ gap: 14 }}>
          {user?.photoURL ? (
            <img src={user.photoURL} alt="" style={{ width: 68, height: 68, borderRadius: '50%', border: '2px solid var(--emerald)', objectFit: 'cover' }} />
          ) : (
            <div style={{ width: 68, height: 68, borderRadius: '50%', background: 'var(--bg-elevated)', display: 'grid', placeItems: 'center' }}>
              <UserIcon size={30} color="var(--emerald)" />
            </div>
          )}
          <div>
            <div className="row" style={{ gap: 6 }}>
              <h2 style={{ margin: 0 }}>{profile?.displayName || user?.displayName || t(lang, 'مستخدم محلي', 'Local User')}</h2>
              {(profile?.verified || isOwner) && <BadgeCheck size={18} color="#3b82f6" />}
              {isOwner && <span className="badge">{t(lang, 'مالك المنصة', 'Owner')}</span>}
            </div>
            <div className="muted" style={{ fontSize: '0.84rem' }}>
              {profile?.username ? `@${profile.username}` : user?.email || t(lang, 'غير مسجل الدخول', 'Not signed in')}
            </div>
            {profile?.bio && <p style={{ margin: '6px 0 0', fontSize: '0.88rem' }}>{profile.bio}</p>}
          </div>
        </div>
        <div className="row-wrap">
          {user ? (
            <>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => void syncNow()}>
                <RefreshCw size={14} /> {syncStatus === 'syncing' ? t(lang, 'جارٍ المزامنة...', 'Syncing...') : t(lang, 'مزامنة الآن', 'Sync Now')}
              </button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => navigate('account_info')}>
                {t(lang, 'تعديل الحساب', 'Edit Account')}
              </button>
              <button type="button" className="btn btn-danger btn-sm" onClick={() => void logout()}>
                <LogOut size={14} /> {t(lang, 'خروج', 'Sign Out')}
              </button>
            </>
          ) : (
            <button type="button" className="btn btn-primary" onClick={() => navigate('auth_portal')}>
              <LogIn size={16} /> {t(lang, 'تسجيل الدخول والربط التلقائي', 'Sign In & Auto-Link')}
            </button>
          )}
        </div>
      </div>

      <div className="grid-3">
        <div className="card"><div className="muted">{t(lang, 'المحادثات', 'Conversations')}</div><strong style={{ fontSize: '1.5rem' }}>{conversations.length}</strong></div>
        <div className="card"><div className="muted">{t(lang, 'عناصر الذاكرة', 'Memory Items')}</div><strong style={{ fontSize: '1.5rem' }}>{memoryItems.length}</strong></div>
        <div className="card"><div className="muted">{t(lang, 'حالة الربط', 'Link Status')}</div><strong style={{ fontSize: '0.95rem', color: user ? 'var(--emerald-bright)' : 'var(--text-muted)' }}>{user ? (lastSyncAt ? t(lang, `متزامن (${new Date(lastSyncAt).toLocaleTimeString()})`, `Synced (${new Date(lastSyncAt).toLocaleTimeString()})`) : t(lang, 'مرتبط', 'Linked')) : t(lang, 'محلي فقط', 'Local only')}</strong></div>
      </div>

      <div className="card stack">
        <h3 className="section-title"><Brain size={18} color="var(--emerald)" /> {t(lang, 'ذاكرة Sham AI الموحدة', 'Unified AI Memory')}</h3>
        <div className="row">
          <input className="input" value={newMem} onChange={(e) => setNewMem(e.target.value)} placeholder={t(lang, 'أضف معلومة ليتذكرها شام في الويب والتطبيق...', 'Add a fact for Sham AI to remember...')} />
          <button type="button" className="btn btn-primary" onClick={() => { if (newMem.trim()) { addMemory(newMem, 'manual', 'web'); setNewMem(''); } }}>
            {t(lang, 'حفظ', 'Save')}
          </button>
        </div>
        {memoryItems.length === 0 ? (
          <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>{t(lang, 'لا توجد ذكريات محفوظة بعد.', 'No memories saved yet.')}</p>
        ) : (
          <div className="stack-sm">
            {memoryItems.map((m) => (
              <div key={m.id} className="card-elevated row-between">
                <span>{m.content}</span>
                <button type="button" className="icon-btn" aria-label="Delete memory" onClick={() => removeMemory(m.id)}>
                  <Trash2 size={15} color="#fca5a5" />
                </button>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export function AccountInfoPage() {
  const { lang, user, profile, setProfile, showToast, navigate } = useApp();
  const [displayName, setDisplayName] = useState(profile?.displayName || user?.displayName || '');
  const [username, setUsername] = useState(profile?.username || '');
  const [bio, setBio] = useState(profile?.bio || '');
  const [sessions, setSessions] = useState<{ id: string; deviceLabel: string; status: string }[]>([]);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!user) return;
    void listLinkedSessions(user.uid).then(setSessions).catch(() => {});
  }, [user]);

  if (!user) {
    return (
      <div className="page-container narrow card" style={{ textAlign: 'center', marginTop: 28 }}>
        <p>{t(lang, 'يرجى تسجيل الدخول أولاً لإدارة بيانات الحساب.', 'Please sign in first to edit account info.')}</p>
        <button type="button" className="btn btn-primary" onClick={() => navigate('auth_portal')}>{t(lang, 'تسجيل الدخول', 'Sign In')}</button>
      </div>
    );
  }

  const save = async () => {
    setSaving(true);
    try {
      await saveUserProfile(user.uid, { displayName: displayName.trim(), username: username.trim().replace(/^@/, ''), bio: bio.trim() });
      setProfile({ ...(profile ?? { uid: user.uid, email: user.email || '', photoUrl: user.photoURL || '', verified: false, role: 'user', displayName: '', username: '', bio: '' }), displayName: displayName.trim(), username: username.trim().replace(/^@/, ''), bio: bio.trim() });
      showToast(t(lang, 'تم تحديث بيانات الحساب ومزامنتها.', 'Account info saved & synced.'));
    } catch (err) {
      showToast(err instanceof Error ? err.message : String(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title">{t(lang, 'معلومات الحساب', 'Account Info')}</h1>
      <div className="card stack">
        <div>
          <label className="field-label">{t(lang, 'الاسم الظاهر', 'Display Name')}</label>
          <input className="input" value={displayName} onChange={(e) => setDisplayName(e.target.value)} />
        </div>
        <div>
          <label className="field-label">{t(lang, 'اسم المستخدم (@username)', 'Username')}</label>
          <input className="input" value={username} onChange={(e) => setUsername(e.target.value)} />
        </div>
        <div>
          <label className="field-label">{t(lang, 'النبذة التعريفية', 'Bio')}</label>
          <textarea className="textarea" value={bio} onChange={(e) => setBio(e.target.value)} />
        </div>
        <button type="button" className="btn btn-primary" disabled={saving} onClick={() => void save()}>
          <Save size={16} /> {saving ? t(lang, 'جارٍ الحفظ...', 'Saving...') : t(lang, 'حفظ التغييرات', 'Save Changes')}
        </button>
      </div>

      <div className="card stack-sm">
        <h3 className="section-title">{t(lang, 'الجلسات المرتبطة', 'Linked Sessions')}</h3>
        {sessions.length === 0 ? (
          <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>{t(lang, 'لا توجد جلسات ربط يدوية مسجلة. حسابك متزامن تلقائياً عبر Google.', 'No manual link sessions. Your account syncs automatically via Google.')}</p>
        ) : (
          sessions.map((s) => (
            <div key={s.id} className="card-elevated row-between">
              <div><strong>{s.deviceLabel}</strong> <span className="badge muted">{s.status}</span></div>
              {s.status === 'active' && (
                <button type="button" className="btn btn-danger btn-sm" onClick={async () => { await revokeLinkedSession(user.uid, s.id); setSessions((p) => p.filter((x) => x.id !== s.id)); }}>
                  {t(lang, 'إلغاء الربط', 'Revoke')}
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}

export function OtherUserProfilePage() {
  const { lang, routeParam } = useApp();
  const [prof, setProf] = useState<UserProfile | null>(null);

  useEffect(() => {
    if (!routeParam) return;
    void fetchUserProfile(routeParam).then(setProf).catch(() => setProf(null));
  }, [routeParam]);

  return (
    <div className="page-container narrow stack">
      <div className="card row" style={{ gap: 16 }}>
        <div style={{ width: 64, height: 64, borderRadius: '50%', background: 'var(--bg-elevated)', display: 'grid', placeItems: 'center' }}>
          <UserIcon size={28} color="var(--emerald)" />
        </div>
        <div>
          <h2 style={{ margin: 0 }}>{prof?.displayName || t(lang, 'ملف مستخدم', 'User Profile')}</h2>
          <div className="muted">{prof?.username ? `@${prof.username}` : routeParam || ''}</div>
          {prof?.bio && <p style={{ margin: '6px 0 0' }}>{prof.bio}</p>}
        </div>
      </div>
    </div>
  );
}
