import { useEffect, useState } from 'react';
import { CheckCircle2, Ban, ShieldOff, Info, X } from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  reviewLoginRequest,
  subscribeAllLoginRequestsForOwner,
  subscribeLoginRequestHistoryForOwner,
  type LoginApprovalHistoryEvent,
  type LoginApprovalRecord,
  type LoginApprovalStatus,
} from '../services/loginApprovalService';

const STATUS_LABELS: Record<LoginApprovalStatus, string> = {
  pending: 'قيد الانتظار',
  approved: 'مقبول',
  rejected: 'مرفوض',
  revoked: 'ملغاة الموافقة',
};

const ACTION_LABELS: Record<LoginApprovalHistoryEvent['action'], string> = {
  approved: 'تمت الموافقة',
  re_approved: 'تمت إعادة الموافقة',
  rejected: 'تم الرفض',
  revoked: 'تم إلغاء الموافقة',
};

function fmt(ms?: number): string {
  if (!ms) return '—';
  try {
    return new Intl.DateTimeFormat('ar', {
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(ms));
  } catch {
    return '—';
  }
}

export function LoginRequestsAdminSection() {
  const { user, isOwner, showToast } = useApp();
  const [requests, setRequests] = useState<LoginApprovalRecord[]>([]);
  const [filter, setFilter] = useState<'pending' | 'all' | 'approved' | 'rejected' | 'revoked'>('pending');
  const [search, setSearch] = useState('');
  const [busyUid, setBusyUid] = useState<string | null>(null);
  const [inspected, setInspected] = useState<LoginApprovalRecord | null>(null);
  const [history, setHistory] = useState<LoginApprovalHistoryEvent[]>([]);

  useEffect(() => {
    if (!user || !isOwner) return;
    return subscribeAllLoginRequestsForOwner(user, setRequests);
  }, [user, isOwner]);

  useEffect(() => {
    if (!user || !isOwner || !inspected) {
      setHistory([]);
      return;
    }
    return subscribeLoginRequestHistoryForOwner(user, inspected.userId, setHistory);
  }, [user, isOwner, inspected]);

  if (!user || !isOwner) return null;

  const q = search.trim().toLowerCase();
  const filtered = requests.filter((r) => {
    const okFilter = filter === 'all' || r.status === filter;
    const okSearch =
      !q ||
      r.displayName.toLowerCase().includes(q) ||
      r.email.toLowerCase().includes(q) ||
      r.userId.toLowerCase().includes(q);
    return okFilter && okSearch;
  });

  const decide = async (rec: LoginApprovalRecord, next: 'approved' | 'rejected' | 'revoked', askNote = false) => {
    let note = '';
    if (askNote) {
      const promptMsg = next === 'revoked' ? 'سبب إلغاء الموافقة (اختياري):' : 'سبب الرفض (اختياري):';
      const entered = window.prompt(promptMsg, '');
      if (entered === null) return;
      note = entered;
    }
    setBusyUid(rec.userId);
    try {
      await reviewLoginRequest(user, rec, next, note);
      showToast(
        next === 'approved'
          ? `تمت الموافقة على ${rec.displayName || rec.email}`
          : next === 'rejected'
            ? `تم رفض طلب ${rec.displayName || rec.email}`
            : `تم إلغاء موافقة ${rec.displayName || rec.email}`,
      );
      if (inspected?.userId === rec.userId) {
        setInspected({ ...rec, status: next, decisionNote: note.trim() || undefined });
      }
    } catch (err) {
      showToast(err instanceof Error ? err.message : 'تعذر تنفيذ القرار.');
    } finally {
      setBusyUid(null);
    }
  };

  return (
    <div className="card stack">
      <div className="row-between">
        <h3 className="section-title">طلبات تسجيل الدخول ({requests.filter((r) => r.status === 'pending').length})</h3>
        <span className="badge">المطوّر الأساسي فقط</span>
      </div>

      <input
        className="input"
        placeholder="ابحث بالاسم أو البريد أو المعرّف…"
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
        {(
          [
            ['pending', `قيد الانتظار (${requests.filter((r) => r.status === 'pending').length})`],
            ['all', `السجل الكامل (${requests.length})`],
            ['approved', `المقبولون (${requests.filter((r) => r.status === 'approved').length})`],
            ['rejected', `المرفوضون (${requests.filter((r) => r.status === 'rejected').length})`],
            ['revoked', `الملغاة موافقتهم (${requests.filter((r) => r.status === 'revoked').length})`],
          ] as const
        ).map(([key, label]) => (
          <button
            key={key}
            type="button"
            className={`btn btn-sm ${filter === key ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => setFilter(key)}
          >
            {label}
          </button>
        ))}
      </div>

      {filtered.length === 0 ? (
        <p className="muted">لا توجد طلبات مطابقة للتصفية الحالية.</p>
      ) : (
        <div className="stack-sm">
          {filtered.map((rec) => {
            const isBusy = busyUid === rec.userId;
            return (
              <div key={rec.userId} className="card-elevated stack-sm">
                <div className="row-between" style={{ gap: 12 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 10, minWidth: 0 }}>
                    {rec.photoUrl ? (
                      <img src={rec.photoUrl} alt={rec.displayName} style={{ width: 40, height: 40, borderRadius: '50%', objectFit: 'cover' }} />
                    ) : (
                      <div style={{ width: 40, height: 40, borderRadius: '50%', background: 'rgba(16,185,129,0.16)', display: 'flex', alignItems: 'center', justifyContent: 'center', fontWeight: 700 }}>
                        {(rec.displayName || rec.email || '؟').charAt(0).toUpperCase()}
                      </div>
                    )}
                    <div style={{ minWidth: 0 }}>
                      <div style={{ fontWeight: 600 }}>{rec.displayName || 'مستخدم'}</div>
                      <div className="muted" style={{ fontSize: '0.82rem' }}>{rec.email}</div>
                      <div className="muted" style={{ fontSize: '0.76rem' }}>تاريخ الطلب: {fmt(rec.requestedAtMs)}</div>
                    </div>
                  </div>
                  <span className="badge">{STATUS_LABELS[rec.status]}</span>
                </div>

                {rec.decisionNote && <div style={{ fontSize: '0.84rem' }}>ملاحظة: {rec.decisionNote}</div>}

                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                  {rec.status === 'pending' && (
                    <>
                      <button type="button" className="btn btn-primary btn-sm" disabled={isBusy} onClick={() => decide(rec, 'approved')}>
                        <CheckCircle2 size={15} /> قبول
                      </button>
                      <button type="button" className="btn btn-secondary btn-sm" disabled={isBusy} onClick={() => decide(rec, 'rejected', true)}>
                        <Ban size={15} /> رفض
                      </button>
                    </>
                  )}
                  {rec.status === 'approved' && (
                    <button type="button" className="btn btn-secondary btn-sm" disabled={isBusy} onClick={() => decide(rec, 'revoked', true)}>
                      <ShieldOff size={15} /> إلغاء الموافقة
                    </button>
                  )}
                  {(rec.status === 'rejected' || rec.status === 'revoked') && (
                    <button type="button" className="btn btn-primary btn-sm" disabled={isBusy} onClick={() => decide(rec, 'approved')}>
                      <CheckCircle2 size={15} /> إعادة القبول
                    </button>
                  )}
                  <button type="button" className="btn btn-secondary btn-sm" onClick={() => setInspected(rec)}>
                    <Info size={15} /> التفاصيل
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      {inspected && (
        <div
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(0,0,0,0.72)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 16,
            zIndex: 1000,
          }}
        >
          <div className="card stack" style={{ maxWidth: 480, width: '100%', maxHeight: '85vh', overflowY: 'auto' }}>
            <div className="row-between">
              <h3 className="section-title">تفاصيل طلب {inspected.displayName || inspected.email}</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => setInspected(null)} aria-label="إغلاق">
                <X size={16} />
              </button>
            </div>
            <div className="stack-sm" style={{ fontSize: '0.88rem' }}>
              <div><strong>البريد:</strong> {inspected.email} ({inspected.emailVerified ? 'موثّق' : 'غير موثّق'})</div>
              <div><strong>UID:</strong> {inspected.userId}</div>
              <div><strong>الحالة:</strong> {STATUS_LABELS[inspected.status]}</div>
              {inspected.deviceInfo && <div><strong>الجهاز:</strong> {inspected.deviceInfo}</div>}
              <div><strong>تاريخ الطلب:</strong> {fmt(inspected.requestedAtMs)}</div>
              {inspected.reviewedAtMs && <div><strong>آخر قرار:</strong> {fmt(inspected.reviewedAtMs)}</div>}
              {inspected.decisionNote && <div><strong>ملاحظة القرار:</strong> {inspected.decisionNote}</div>}
            </div>
            <h4 className="section-title" style={{ fontSize: '0.95rem' }}>سجل القرارات ({history.length})</h4>
            {history.length === 0 ? (
              <p className="muted">لا توجد قرارات سابقة.</p>
            ) : (
              history.map((ev) => (
                <div key={ev.id} className="card-elevated" style={{ fontSize: '0.84rem' }}>
                  <strong>{ACTION_LABELS[ev.action]}</strong>
                  <div className="muted">{fmt(ev.createdAtMs)}</div>
                  {ev.note && <div>السبب: {ev.note}</div>}
                </div>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}
