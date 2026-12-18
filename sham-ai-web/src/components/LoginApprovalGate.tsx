import { useState } from 'react';
import { Shield, Clock, Ban, RefreshCw, LogOut, AlertTriangle, CheckCircle2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { LOGIN_PENDING_MESSAGE_AR } from '../services/loginApprovalService';

function formatDate(ms?: number): string {
  if (!ms) return '';
  try {
    return new Intl.DateTimeFormat('ar', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(ms));
  } catch {
    return '';
  }
}

export function LoginApprovalGate() {
  const {
    user,
    authReady,
    isConfigured,
    approvalStatus,
    approvalRecord,
    approvalError,
    loginWithGoogle,
    logout,
    retryApprovalCheck,
  } = useApp();
  const [busy, setBusy] = useState(false);
  const [localError, setLocalError] = useState<string | null>(null);

  const handleGoogleLogin = async () => {
    setBusy(true);
    setLocalError(null);
    try {
      await loginWithGoogle();
    } catch (err) {
      setLocalError(err instanceof Error ? err.message : 'فشل تسجيل الدخول بحساب Google.');
    } finally {
      setBusy(false);
    }
  };

  const name = approvalRecord?.displayName || user?.displayName || 'مستخدم Sham AI';
  const email = approvalRecord?.email || user?.email || '';
  const photo = approvalRecord?.photoUrl || (user?.photoURL?.startsWith('https://') ? user.photoURL : undefined);
  const requestedAt = formatDate(approvalRecord?.requestedAtMs);

  return (
    <div
      dir="rtl"
      style={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        padding: 20,
        background: 'radial-gradient(circle at top, rgba(16,185,129,0.14), #050807 60%)',
      }}
    >
      <div className="card stack" style={{ maxWidth: 460, width: '100%', textAlign: 'center', padding: 28 }}>
        {!isConfigured ? (
          <>
            <AlertTriangle size={44} color="#f59e0b" style={{ margin: '0 auto' }} />
            <h1 className="page-title" style={{ justifyContent: 'center' }}>Sham AI</h1>
            <p className="muted">
              الدخول إلى Sham AI محمي بنظام الموافقة الإدارية عبر Firebase. يرجى ضبط متغيرات البيئة (VITE_FIREBASE_API_KEY و VITE_FIREBASE_APP_ID) للمتابعة.
            </p>
          </>
        ) : !authReady || approvalStatus === 'loading' ? (
          <>
            <Clock size={42} color="var(--emerald)" style={{ margin: '0 auto' }} />
            <h2 className="section-title">جارٍ التحقق من حالة موافقة المطوّر…</h2>
          </>
        ) : approvalStatus === 'signed_out' || !user ? (
          <>
            <Shield size={48} color="var(--emerald)" style={{ margin: '0 auto' }} />
            <h1 className="page-title" style={{ justifyContent: 'center' }}>مرحباً بك في Sham AI</h1>
            <p className="muted">
              الدخول إلى المنصة يتطلب تسجيل الدخول بحساب Google ثم موافقة المطوّر الأساسي الشخصية.
            </p>
            <button
              type="button"
              className="btn btn-primary"
              disabled={busy}
              onClick={handleGoogleLogin}
              style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}
            >
              <CheckCircle2 size={18} />
              {busy ? 'جارٍ تسجيل الدخول…' : 'تسجيل الدخول باستخدام Google'}
            </button>
            {localError && <p style={{ color: '#f87171', fontSize: '0.85rem' }}>{localError}</p>}
          </>
        ) : approvalStatus === 'pending' ? (
          <>
            <Clock size={48} color="#f59e0b" style={{ margin: '0 auto' }} />
            <h2 className="page-title" style={{ justifyContent: 'center' }}>{LOGIN_PENDING_MESSAGE_AR}</h2>
            <p className="muted">
              تم إرسال طلبك تلقائياً إلى المطوّر الأساسي. ستُفتح المنصة تلقائياً فور الموافقة على حسابك.
            </p>
            <UserCard name={name} email={email} photo={photo} date={requestedAt} statusLabel="بانتظار الموافقة" color="#f59e0b" />
            <button type="button" className="btn btn-primary" onClick={retryApprovalCheck} style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}>
              <RefreshCw size={16} /> تحديث حالة الطلب
            </button>
            <button type="button" className="btn btn-secondary" onClick={logout} style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}>
              <LogOut size={16} /> تسجيل الخروج وتبديل الحساب
            </button>
          </>
        ) : approvalStatus === 'rejected' || approvalStatus === 'revoked' ? (
          <>
            <Ban size={48} color="#f87171" style={{ margin: '0 auto' }} />
            <h2 className="page-title" style={{ justifyContent: 'center', color: '#f87171' }}>
              {approvalStatus === 'revoked' ? 'تم إلغاء موافقة الدخول إلى حسابك' : 'تم رفض طلب تسجيل الدخول'}
            </h2>
            <p className="muted">
              {approvalStatus === 'revoked'
                ? 'أوقف المطوّر الأساسي صلاحية الوصول لهذا الحساب مؤقتاً. بياناتك المحفوظة لم تُحذف ولا يمكن تجاوز المنع بإعادة تسجيل الدخول.'
                : 'نأسف، لم يوافق المطوّر الأساسي على طلب دخول هذا الحساب إلى Sham AI.'}
            </p>
            <UserCard
              name={name}
              email={email}
              photo={photo}
              date={requestedAt}
              statusLabel={approvalStatus === 'revoked' ? 'ملغاة الموافقة' : 'مرفوض'}
              color="#f87171"
            />
            {approvalRecord?.decisionNote && (
              <div className="card-elevated" style={{ textAlign: 'right', borderColor: 'rgba(248,113,113,0.4)' }}>
                <strong style={{ color: '#f87171', fontSize: '0.85rem' }}>ملاحظة المطوّر:</strong>
                <p style={{ margin: '4px 0 0', fontSize: '0.9rem' }}>{approvalRecord.decisionNote}</p>
              </div>
            )}
            <button type="button" className="btn btn-secondary" onClick={logout} style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}>
              <LogOut size={16} /> تسجيل الخروج وتبديل الحساب
            </button>
          </>
        ) : (
          <>
            <AlertTriangle size={44} color="#f59e0b" style={{ margin: '0 auto' }} />
            <h2 className="section-title">تعذر التحقق من حالة الموافقة</h2>
            <p className="muted">{approvalError || 'يرجى التحقق من الاتصال بالإنترنت وإعادة المحاولة.'}</p>
            <button type="button" className="btn btn-primary" onClick={retryApprovalCheck} style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}>
              <RefreshCw size={16} /> إعادة المحاولة
            </button>
            <button type="button" className="btn btn-secondary" onClick={logout} style={{ width: '100%', justifyContent: 'center', minHeight: 48 }}>
              <LogOut size={16} /> تسجيل الخروج
            </button>
          </>
        )}
      </div>
    </div>
  );
}

function UserCard({
  name,
  email,
  photo,
  date,
  statusLabel,
  color,
}: {
  name: string;
  email: string;
  photo?: string;
  date: string;
  statusLabel: string;
  color: string;
}) {
  return (
    <div className="card-elevated" style={{ textAlign: 'right', display: 'flex', flexDirection: 'column', gap: 10 }}>
      <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
        {photo ? (
          <img src={photo} alt={name} style={{ width: 44, height: 44, borderRadius: '50%', objectFit: 'cover' }} />
        ) : (
          <div
            style={{
              width: 44,
              height: 44,
              borderRadius: '50%',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              background: 'rgba(16,185,129,0.16)',
              color,
              fontWeight: 700,
            }}
          >
            {name.charAt(0).toUpperCase()}
          </div>
        )}
        <div style={{ flex: 1, minWidth: 0 }}>
          <div style={{ fontWeight: 600, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{name}</div>
          {email && <div className="muted" style={{ fontSize: '0.82rem', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{email}</div>}
        </div>
      </div>
      <div className="row-between" style={{ fontSize: '0.82rem' }}>
        <span style={{ color, fontWeight: 600 }}>الحالة: {statusLabel}</span>
        {date && <span className="muted">{date}</span>}
      </div>
    </div>
  );
}
