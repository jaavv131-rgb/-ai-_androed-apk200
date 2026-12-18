import type { User } from 'firebase/auth';
import {
  collection,
  doc,
  getDoc,
  limit,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  writeBatch,
  updateDoc,
  type Unsubscribe,
} from 'firebase/firestore';
import { db, isPlatformOwner } from './firebase';

export const COLLECTION_LOGIN_REQUESTS = 'login_requests';
export const SUBCOLLECTION_LOGIN_HISTORY = 'history';
export const LOGIN_PENDING_MESSAGE_AR = 'طلب تسجيل الدخول قيد انتظار موافقة المطوّر';

export type LoginApprovalStatus = 'pending' | 'approved' | 'rejected' | 'revoked';
export type LoginApprovalGateState = 'signed_out' | 'loading' | 'pending' | 'approved' | 'rejected' | 'revoked' | 'error';

export interface LoginApprovalRecord {
  id: string;
  userId: string;
  displayName: string;
  email: string;
  emailVerified: boolean;
  photoUrl?: string;
  deviceInfo?: string;
  status: LoginApprovalStatus;
  reviewedBy?: string;
  reviewedByEmail?: string;
  reviewedAtMs?: number;
  revokedAtMs?: number;
  decisionNote?: string;
  decisionCount: number;
  requestedAtMs?: number;
  updatedAtMs?: number;
}

export interface LoginApprovalHistoryEvent {
  id: string;
  action: 'approved' | 're_approved' | 'rejected' | 'revoked';
  status: 'approved' | 'rejected' | 'revoked';
  previousStatus?: LoginApprovalStatus;
  actorUid: string;
  actorEmail?: string;
  note?: string;
  createdAtMs?: number;
}

function toMs(val: unknown): number | undefined {
  if (val instanceof Timestamp) return val.toMillis();
  if (val && typeof (val as { toMillis?: () => number }).toMillis === 'function') {
    return (val as { toMillis: () => number }).toMillis();
  }
  return undefined;
}

export function sanitizeHttpsPhotoUrl(raw: string | null | undefined): string | undefined {
  const trimmed = (raw ?? '').trim();
  if (!trimmed || trimmed.length > 500) return undefined;
  if (!/^https:\/\//i.test(trimmed)) return undefined;
  return `https://${trimmed.slice(8)}`;
}

function normalizeStatus(raw: unknown): LoginApprovalStatus {
  if (raw === 'approved' || raw === 'rejected' || raw === 'revoked' || raw === 'pending') {
    return raw;
  }
  return 'pending';
}

function parseRecord(id: string, data: Record<string, unknown>): LoginApprovalRecord {
  return {
    id,
    userId: typeof data.userId === 'string' ? data.userId : id,
    displayName: typeof data.displayName === 'string' ? data.displayName : '',
    email: typeof data.email === 'string' ? data.email : '',
    emailVerified: data.emailVerified === true,
    photoUrl: sanitizeHttpsPhotoUrl(typeof data.photoUrl === 'string' ? data.photoUrl : undefined),
    deviceInfo: typeof data.deviceInfo === 'string' && data.deviceInfo.trim() ? data.deviceInfo : undefined,
    status: normalizeStatus(data.status),
    reviewedBy: typeof data.reviewedBy === 'string' ? data.reviewedBy : undefined,
    reviewedByEmail: typeof data.reviewedByEmail === 'string' ? data.reviewedByEmail : undefined,
    reviewedAtMs: toMs(data.reviewedAt),
    revokedAtMs: toMs(data.revokedAt),
    decisionNote: typeof data.decisionNote === 'string' && data.decisionNote.trim() ? data.decisionNote : undefined,
    decisionCount: typeof data.decisionCount === 'number' ? data.decisionCount : 0,
    requestedAtMs: toMs(data.requestedAt),
    updatedAtMs: toMs(data.updatedAt),
  };
}

function webDeviceLabel(): string {
  if (typeof navigator === 'undefined') return 'Web Browser';
  const platform = (navigator.platform || 'Web').trim();
  const ua = navigator.userAgent || '';
  const browser = ua.includes('Edg/')
    ? 'Edge'
    : ua.includes('Chrome/')
      ? 'Chrome'
      : ua.includes('Firefox/')
        ? 'Firefox'
        : ua.includes('Safari/')
          ? 'Safari'
          : 'Browser';
  return `${browser} on ${platform} (Web)`.slice(0, 100);
}

/**
 * Ensures /login_requests/{uid} exists once for non-owner users (status = 'pending').
 * Never overwrites or resets an existing rejected/revoked/approved request.
 */
export async function ensureLoginRequest(user: User): Promise<LoginApprovalRecord | null> {
  if (!db) throw new Error('FIREBASE_NOT_CONFIGURED');
  if (isPlatformOwner(user)) return null;
  const email = (user.email ?? '').trim().toLowerCase().slice(0, 120);
  if (!email) throw new Error('لا يتوفر بريد إلكتروني مرتبط بحساب Google.');

  const ref = doc(db, COLLECTION_LOGIN_REQUESTS, user.uid);
  const snap = await getDoc(ref);
  if (snap.exists()) {
    return parseRecord(snap.id, snap.data() as Record<string, unknown>);
  }

  const fallbackName = email.split('@')[0] || 'مستخدم Sham AI';
  const displayName = ((user.displayName ?? '').trim() || fallbackName).slice(0, 80);
  const photoUrl = sanitizeHttpsPhotoUrl(user.photoURL);
  const deviceInfo = webDeviceLabel();

  const payload: Record<string, unknown> = {
    userId: user.uid,
    displayName,
    email,
    emailVerified: user.emailVerified === true,
    status: 'pending',
    requestedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (photoUrl) payload.photoUrl = photoUrl;
  if (deviceInfo) payload.deviceInfo = deviceInfo;

  await setDoc(ref, payload);
  const created = await getDoc(ref);
  return created.exists() ? parseRecord(created.id, created.data() as Record<string, unknown>) : null;
}

export function subscribeMyLoginApproval(
  user: User,
  onUpdate: (state: LoginApprovalGateState, record: LoginApprovalRecord | null) => void,
  onError: (message: string) => void,
): Unsubscribe {
  if (!db) {
    onError('إعدادات Firebase غير مكتملة.');
    return () => {};
  }
  if (isPlatformOwner(user)) {
    onUpdate('approved', null);
    return () => {};
  }
  let cancelled = false;
  let unsubSnap: Unsubscribe | null = null;

  onUpdate('loading', null);
  void ensureLoginRequest(user)
    .then((initial) => {
      if (cancelled || !db) return;
      if (initial) {
        onUpdate(initial.status, initial);
      }
      const ref = doc(db, COLLECTION_LOGIN_REQUESTS, user.uid);
      unsubSnap = onSnapshot(
        ref,
        (snap) => {
          if (cancelled) return;
          if (!snap.exists()) {
            onUpdate('pending', null);
            return;
          }
          const rec = parseRecord(snap.id, snap.data() as Record<string, unknown>);
          onUpdate(rec.status, rec);
        },
        () => {
          if (!cancelled) onError('تعذر الاتصال بقاعدة البيانات للتحقق من الموافقة.');
        },
      );
    })
    .catch(() => {
      if (!cancelled) onError('تعذر إرسال أو التحقق من طلب موافقة المطوّر.');
    });

  return () => {
    cancelled = true;
    unsubSnap?.();
  };
}

export function subscribeAllLoginRequestsForOwner(
  owner: User,
  onData: (records: LoginApprovalRecord[]) => void,
  onError?: () => void,
): Unsubscribe {
  if (!db || !isPlatformOwner(owner)) {
    onData([]);
    return () => {};
  }
  const q = query(collection(db, COLLECTION_LOGIN_REQUESTS), limit(200));
  return onSnapshot(
    q,
    (snap) => {
      const order: Record<LoginApprovalStatus, number> = {
        pending: 0,
        approved: 1,
        revoked: 2,
        rejected: 3,
      };
      const list = snap.docs
        .map((d) => parseRecord(d.id, d.data() as Record<string, unknown>))
        .sort((a, b) => {
          const diff = order[a.status] - order[b.status];
          if (diff !== 0) return diff;
          return (b.requestedAtMs ?? 0) - (a.requestedAtMs ?? 0);
        });
      onData(list);
    },
    () => onError?.(),
  );
}

export function subscribeLoginRequestHistoryForOwner(
  owner: User,
  targetUid: string,
  onData: (events: LoginApprovalHistoryEvent[]) => void,
): Unsubscribe {
  if (!db || !isPlatformOwner(owner) || !targetUid) {
    onData([]);
    return () => {};
  }
  const q = query(
    collection(db, COLLECTION_LOGIN_REQUESTS, targetUid, SUBCOLLECTION_LOGIN_HISTORY),
    limit(100),
  );
  return onSnapshot(q, (snap) => {
    const events: LoginApprovalHistoryEvent[] = snap.docs
      .map((d) => {
        const data = d.data() as Record<string, unknown>;
        return {
          id: d.id,
          action: (data.action as LoginApprovalHistoryEvent['action']) ?? 'approved',
          status: (data.status as LoginApprovalHistoryEvent['status']) ?? 'approved',
          previousStatus: typeof data.previousStatus === 'string' ? normalizeStatus(data.previousStatus) : undefined,
          actorUid: typeof data.actorUid === 'string' ? data.actorUid : '',
          actorEmail: typeof data.actorEmail === 'string' ? data.actorEmail : undefined,
          note: typeof data.note === 'string' && data.note.trim() ? data.note : undefined,
          createdAtMs: toMs(data.createdAt),
        };
      })
      .sort((a, b) => (b.createdAtMs ?? 0) - (a.createdAtMs ?? 0));
    onData(events);
  });
}

export async function reviewLoginRequest(
  owner: User,
  record: LoginApprovalRecord,
  newStatus: 'approved' | 'rejected' | 'revoked',
  note = '',
): Promise<void> {
  if (!db) throw new Error('FIREBASE_NOT_CONFIGURED');
  if (!isPlatformOwner(owner)) {
    throw new Error('هذا الإجراء مقصور على حساب المطوّر الأساسي فقط.');
  }
  const targetUid = record.userId || record.id;
  const trimmedNote = note.trim().slice(0, 500);
  const action: LoginApprovalHistoryEvent['action'] =
    newStatus === 'approved' ? (record.status === 'pending' ? 'approved' : 're_approved') : newStatus;

  const reqRef = doc(db, COLLECTION_LOGIN_REQUESTS, targetUid);
  const updatePayload: Record<string, unknown> = {
    status: newStatus,
    reviewedBy: owner.uid,
    reviewedAt: serverTimestamp(),
    decisionNote: trimmedNote,
    decisionCount: (record.decisionCount ?? 0) + 1,
    updatedAt: serverTimestamp(),
  };
  if (owner.email?.trim()) updatePayload.reviewedByEmail = owner.email.trim().slice(0, 120);
  if (newStatus === 'revoked') updatePayload.revokedAt = serverTimestamp();

  const rand = typeof crypto !== 'undefined' && crypto.randomUUID
    ? crypto.randomUUID().replace(/-/g, '_')
    : `${Date.now()}_${Math.random().toString(36).slice(2, 10)}`;
  const evtRef = doc(db, COLLECTION_LOGIN_REQUESTS, targetUid, SUBCOLLECTION_LOGIN_HISTORY, `evt_${rand}`);
  const evtPayload: Record<string, unknown> = {
    action,
    status: newStatus,
    previousStatus: record.status,
    actorUid: owner.uid,
    createdAt: serverTimestamp(),
  };
  if (owner.email?.trim()) evtPayload.actorEmail = owner.email.trim().slice(0, 120);
  if (trimmedNote) evtPayload.note = trimmedNote;

  const batch = writeBatch(db);
  batch.update(reqRef, updatePayload);
  batch.set(evtRef, evtPayload);
  await batch.commit();

  if (newStatus === 'revoked') {
    try {
      const userRef = doc(db, 'users', targetUid);
      const userSnap = await getDoc(userRef);
      if (userSnap.exists()) {
        const cur = Number((userSnap.data() as { minSessionEpoch?: number }).minSessionEpoch ?? 0);
        await updateDoc(userRef, {
          minSessionEpoch: Math.min(cur + 1, 1_000_000_000),
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // Best-effort session epoch bump; login_requests revocation already blocks Firestore access.
    }
  }
}
