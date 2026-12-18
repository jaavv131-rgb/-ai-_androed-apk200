import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  where,
} from 'firebase/firestore';
import type { User } from 'firebase/auth';
import { db, isPlatformOwner } from './firebase';
import { generateLinkCode, sha256Hex } from '../lib/crypto';
import type {
  AiMemoryItem,
  ApkReleaseInfo,
  AppSettings,
  ChatMessage,
  Conversation,
  NoteItem,
  UserProfile,
} from '../types';

function toMillis(v: unknown, fallback = Date.now()): number {
  if (v instanceof Timestamp) return v.toMillis();
  if (typeof v === 'number' && Number.isFinite(v)) return v;
  return fallback;
}

function safeId(raw: string): string {
  const clean = raw.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 80);
  return clean.length >= 2 ? clean : `id_${Date.now()}`;
}

export async function checkIsAdmin(user: User): Promise<boolean> {
  if (isPlatformOwner(user)) return true;
  if (!db) return false;
  try {
    const snap = await getDoc(doc(db, 'admins', user.uid));
    return snap.exists();
  } catch {
    return false;
  }
}

export async function syncUserProfile(user: User, settings: AppSettings): Promise<UserProfile | null> {
  if (!db) return null;
  const ref = doc(db, 'users', user.uid);
  const snap = await getDoc(ref);
  if (snap.exists()) {
    const d = snap.data();
    return {
      uid: user.uid,
      displayName: String(d.displayName || user.displayName || 'Sham User'),
      username: String(d.username || ''),
      email: String(d.email || user.email || ''),
      photoUrl: String(d.photoUrl || user.photoURL || ''),
      bio: String(d.bio || ''),
      verified: Boolean(d.verified || isPlatformOwner(user)),
      role: isPlatformOwner(user) ? 'owner' : 'user',
    };
  }
  const displayName = (user.displayName || 'Sham User').slice(0, 80);
  const payload = {
    userId: user.uid,
    displayName,
    email: (user.email || '').slice(0, 120),
    emailVerified: Boolean(user.emailVerified),
    photoUrl: (user.photoURL || '').slice(0, 400),
    bio: '',
    fontFamilyKey: settings.fontKey,
    fontScale: settings.fontScale,
    preferredModel: settings.modelTier,
    merchantModeEnabled: settings.merchantModeEnabled,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  await setDoc(ref, payload, { merge: true }).catch(() => {});
  return {
    uid: user.uid,
    displayName,
    username: '',
    email: payload.email,
    photoUrl: payload.photoUrl,
    bio: '',
    verified: isPlatformOwner(user),
    role: isPlatformOwner(user) ? 'owner' : 'user',
  };
}

export async function saveUserProfile(
  uid: string,
  patch: { displayName?: string; username?: string; bio?: string },
): Promise<void> {
  if (!db) throw new Error('Firebase not configured');
  const data: Record<string, unknown> = { updatedAt: serverTimestamp() };
  if (patch.displayName !== undefined) data.displayName = patch.displayName.slice(0, 80);
  if (patch.bio !== undefined) data.bio = patch.bio.slice(0, 400);
  if (patch.username !== undefined && /^[a-zA-Z0-9._]{3,30}$/.test(patch.username)) {
    data.username = patch.username;
    data.usernameLower = patch.username.toLowerCase();
  }
  await setDoc(doc(db, 'users', uid), data, { merge: true });
}

export async function fetchUserProfile(targetUid: string): Promise<UserProfile | null> {
  if (!db) return null;
  const snap = await getDoc(doc(db, 'users', targetUid));
  if (!snap.exists()) return null;
  const d = snap.data();
  return {
    uid: targetUid,
    displayName: String(d.displayName || 'Sham User'),
    username: String(d.username || ''),
    email: '',
    photoUrl: String(d.photoUrl || ''),
    bio: String(d.bio || ''),
    verified: Boolean(d.verified || d.platformOwner),
    role: d.platformOwner ? 'owner' : 'user',
  };
}

export async function pullConversations(uid: string): Promise<Conversation[]> {
  if (!db) return [];
  const q = query(collection(db, 'users', uid, 'conversations'), orderBy('updatedAt', 'desc'), limit(40));
  const snap = await getDocs(q);
  const out: Conversation[] = [];
  for (const d of snap.docs) {
    const data = d.data();
    const msgsSnap = await getDocs(
      query(collection(db, 'users', uid, 'conversations', d.id, 'messages'), orderBy('createdAt', 'asc'), limit(60)),
    ).catch(() => null);
    const messages: ChatMessage[] = msgsSnap
      ? msgsSnap.docs.map((m) => {
          const md = m.data();
          return {
            id: m.id,
            role: md.role === 'user' ? 'user' : 'assistant',
            content: String(md.content || ''),
            modelUsed: md.modelUsed ? String(md.modelUsed) : undefined,
            createdAt: toMillis(md.createdAt),
          };
        })
      : [];
    out.push({
      id: d.id,
      title: String(data.title || 'محادثة'),
      modelTier: (['SHAM', 'SHAM_PRO', 'SHAM_PRO_PLUS'].includes(data.modelTier) ? data.modelTier : 'SHAM') as Conversation['modelTier'],
      createdAt: toMillis(data.createdAt),
      updatedAt: toMillis(data.updatedAt),
      messages,
    });
  }
  return out;
}

export async function pushConversation(uid: string, conv: Conversation): Promise<void> {
  if (!db) return;
  const cid = safeId(conv.id);
  const last = conv.messages[conv.messages.length - 1];
  await setDoc(
    doc(db, 'users', uid, 'conversations', cid),
    {
      userId: uid,
      title: (conv.title || 'محادثة').slice(0, 120),
      modelTier: conv.modelTier,
      lastMessagePreview: (last?.content || '').slice(0, 200),
      messageCount: conv.messages.length,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    { merge: true },
  );
  // Push latest 2 messages cleanly
  for (const m of conv.messages.slice(-2)) {
    if (!m.content || m.content === '…') continue;
    await setDoc(
      doc(db, 'users', uid, 'conversations', cid, 'messages', safeId(m.id)),
      {
        userId: uid,
        role: m.role === 'user' ? 'user' : 'model',
        content: m.content.slice(0, 19_500),
        modelUsed: (m.modelUsed || conv.modelTier).slice(0, 48),
        hasAttachment: Boolean(m.attachments && m.attachments.length > 0),
        createdAt: serverTimestamp(),
      },
      { merge: true },
    ).catch(() => {});
  }
}

export async function pullAiMemory(uid: string): Promise<AiMemoryItem[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'users', uid, 'ai_memory'), orderBy('updatedAt', 'desc'), limit(50)));
  return snap.docs.map((d) => {
    const data = d.data();
    return {
      id: d.id,
      content: String(data.summary || ''),
      category: String(data.category || 'general'),
      source: (['auto', 'manual', 'android', 'web'].includes(data.source) ? data.source : 'web') as AiMemoryItem['source'],
      createdAt: toMillis(data.createdAt),
      updatedAt: toMillis(data.updatedAt),
    };
  });
}

export async function pushAiMemory(uid: string, item: AiMemoryItem): Promise<void> {
  if (!db) return;
  const id = safeId(item.id);
  await setDoc(
    doc(db, 'users', uid, 'ai_memory', id),
    {
      userId: uid,
      memoryKey: id,
      summary: item.content.slice(0, 480),
      category: (item.category || 'general').slice(0, 40),
      source: 'web',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    { merge: true },
  );
}

export async function deleteAiMemory(uid: string, id: string): Promise<void> {
  if (!db) return;
  await deleteDoc(doc(db, 'users', uid, 'ai_memory', safeId(id)));
}

export async function pullNotes(uid: string): Promise<NoteItem[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'users', uid, 'notes'), orderBy('updatedAt', 'desc'), limit(80)));
  return snap.docs.map((d) => {
    const data = d.data();
    return {
      id: d.id,
      title: String(data.title || ''),
      content: String(data.body || ''),
      updatedAt: toMillis(data.updatedAt),
    };
  });
}

export async function pushNote(uid: string, note: NoteItem): Promise<void> {
  if (!db) return;
  await setDoc(
    doc(db, 'users', uid, 'notes', safeId(note.id)),
    {
      userId: uid,
      title: (note.title || 'ملاحظة').slice(0, 140),
      body: note.content.slice(0, 9500),
      category: 'general',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    { merge: true },
  );
}

export async function deleteNote(uid: string, id: string): Promise<void> {
  if (!db) return;
  await deleteDoc(doc(db, 'users', uid, 'notes', safeId(id)));
}

export async function pushMerchantRecord(
  uid: string,
  id: string,
  recordType: 'product' | 'sale' | 'debt' | 'supplier' | 'expense',
  title: string,
  amount: number,
  quantity: number,
  settled: boolean,
): Promise<void> {
  if (!db) return;
  await setDoc(
    doc(db, 'users', uid, 'merchant_records', safeId(id)),
    {
      userId: uid,
      recordType,
      title: title.slice(0, 150),
      amount,
      quantity: Math.max(0, Math.round(quantity)),
      settled,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    { merge: true },
  );
}

export async function saveProjectIndex(
  uid: string,
  projectId: string,
  name: string,
  kind: 'coding' | 'montage',
): Promise<void> {
  if (!db) return;
  await setDoc(
    doc(db, 'user_projects_index', safeId(projectId)),
    {
      ownerUid: uid,
      name: name.slice(0, 120),
      kind,
      source: 'web',
      updatedAt: serverTimestamp(),
    },
    { merge: true },
  ).catch(() => {});
}

// APK Release inside platform_settings/global (no firestore.rules edits needed)
export async function fetchApkReleaseFromCloud(): Promise<ApkReleaseInfo | null> {
  if (!db) return null;
  try {
    const snap = await getDoc(doc(db, 'platform_settings', 'global'));
    if (!snap.exists()) return null;
    const rel = snap.data().apkRelease as ApkReleaseInfo | undefined;
    return rel && rel.versionName ? rel : null;
  } catch {
    return null;
  }
}

export async function publishApkReleaseToCloud(info: ApkReleaseInfo): Promise<void> {
  if (!db) throw new Error('Firebase not configured');
  await setDoc(
    doc(db, 'platform_settings', 'global'),
    { apkRelease: info, updatedAt: serverTimestamp() },
    { merge: true },
  );
}

// Social Feed
export interface SocialPostDoc {
  id: string;
  authorId: string;
  authorName: string;
  text: string;
  visibility: string;
  createdAt: number;
}

export async function listSocialPosts(): Promise<SocialPostDoc[]> {
  if (!db) return [];
  const q = query(collection(db, 'social_posts'), where('visibility', '==', 'public'), limit(35));
  const snap = await getDocs(q);
  return snap.docs
    .map((d) => {
      const data = d.data();
      return {
        id: d.id,
        authorId: String(data.authorId || ''),
        authorName: String(data.authorName || 'مستخدم Sham AI'),
        text: String(data.text || ''),
        visibility: String(data.visibility || 'public'),
        createdAt: toMillis(data.createdAt),
      };
    })
    .sort((a, b) => b.createdAt - a.createdAt);
}

export async function createSocialPost(user: User, text: string): Promise<void> {
  if (!db) throw new Error('Firebase not configured');
  const id = safeId(`post_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`);
  await setDoc(doc(db, 'social_posts', id), {
    authorId: user.uid,
    authorName: (user.displayName || 'Sham User').slice(0, 80),
    authorVerified: false,
    pinned: false,
    visibility: 'public',
    text: text.slice(0, 3900),
    viewsCount: 0,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function togglePostLike(postId: string, uid: string): Promise<boolean> {
  if (!db) return false;
  const ref = doc(db, 'social_posts', postId, 'likes', uid);
  const snap = await getDoc(ref);
  if (snap.exists()) {
    await deleteDoc(ref);
    return false;
  }
  await setDoc(ref, { userId: uid, createdAt: serverTimestamp() });
  return true;
}

export async function listPostComments(postId: string): Promise<{ id: string; authorName: string; text: string }[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'social_posts', postId, 'comments'), limit(40)));
  return snap.docs.map((d) => ({
    id: d.id,
    authorName: String(d.data().authorName || 'مستخدم'),
    text: String(d.data().text || ''),
  }));
}

export async function addPostComment(postId: string, user: User, text: string): Promise<void> {
  if (!db) return;
  const id = safeId(`c_${Date.now()}`);
  await setDoc(doc(db, 'social_posts', postId, 'comments', id), {
    authorId: user.uid,
    authorName: (user.displayName || 'Sham User').slice(0, 80),
    authorVerified: false,
    text: text.slice(0, 1400),
    createdAt: serverTimestamp(),
  });
}

// Sham Chat
export interface ShamChatDoc {
  id: string;
  title: string;
  lastMessageText: string;
  updatedAt: number;
}

export async function listShamChats(uid: string): Promise<ShamChatDoc[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'sham_chats'), where('participantIds', 'array-contains', uid), limit(30)));
  return snap.docs
    .map((d) => ({
      id: d.id,
      title: String(d.data().title || 'محادثة'),
      lastMessageText: String(d.data().lastMessageText || ''),
      updatedAt: toMillis(d.data().updatedAt),
    }))
    .sort((a, b) => b.updatedAt - a.updatedAt);
}

export async function listChatMessages(chatId: string): Promise<{ id: string; senderId: string; senderName: string; text: string; createdAt: number }[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'sham_chats', chatId, 'messages'), orderBy('createdAt', 'asc'), limit(60)));
  return snap.docs.map((d) => ({
    id: d.id,
    senderId: String(d.data().senderId || ''),
    senderName: String(d.data().senderName || ''),
    text: String(d.data().text || ''),
    createdAt: toMillis(d.data().createdAt),
  }));
}

export async function sendChatMessage(chatId: string, user: User, text: string): Promise<void> {
  if (!db) return;
  const id = safeId(`cm_${Date.now()}`);
  await setDoc(doc(db, 'sham_chats', chatId, 'messages', id), {
    chatId,
    senderId: user.uid,
    senderName: (user.displayName || 'Sham User').slice(0, 80),
    messageType: 'text',
    text: text.slice(0, 7500),
    edited: false,
    deletedForEveryone: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  await updateDoc(doc(db, 'sham_chats', chatId), {
    lastMessageText: text.slice(0, 380),
    lastSenderId: user.uid,
    lastMessageAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }).catch(() => {});
}

// Support & Reports & Announcements
export async function submitSupportTicket(user: User, category: string, subject: string, description: string): Promise<string> {
  if (!db) throw new Error('Firebase not configured');
  const code = `SUP-${Date.now().toString(36).toUpperCase().slice(-6)}`;
  const id = safeId(`tkt_${Date.now()}`);
  await setDoc(doc(db, 'support_tickets', id), {
    userId: user.uid,
    userName: (user.displayName || 'Sham User').slice(0, 80),
    userEmail: (user.email || '').slice(0, 120),
    trackingCode: code,
    category: category.slice(0, 50),
    subject: subject.slice(0, 150),
    description: description.slice(0, 3900),
    status: 'open',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return code;
}

export async function listSupportTickets(uid: string, admin: boolean): Promise<{ id: string; trackingCode: string; subject: string; status: string }[]> {
  if (!db) return [];
  const q = admin
    ? query(collection(db, 'support_tickets'), limit(40))
    : query(collection(db, 'support_tickets'), where('userId', '==', uid), limit(30));
  const snap = await getDocs(q);
  return snap.docs.map((d) => ({
    id: d.id,
    trackingCode: String(d.data().trackingCode || d.id),
    subject: String(d.data().subject || ''),
    status: String(d.data().status || 'open'),
  }));
}

export async function submitReport(user: User, targetType: string, targetId: string, category: string, description: string): Promise<string> {
  if (!db) throw new Error('Firebase not configured');
  const code = `RPT-${Date.now().toString(36).toUpperCase().slice(-6)}`;
  const id = safeId(`rpt_${Date.now()}`);
  await setDoc(doc(db, 'reports', id), {
    reporterId: user.uid,
    reporterName: (user.displayName || 'Sham User').slice(0, 80),
    trackingCode: code,
    targetType,
    targetId: targetId.slice(0, 150),
    category: category.slice(0, 50),
    description: description.slice(0, 2900),
    status: 'pending',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return code;
}

export async function listReports(uid: string, admin: boolean): Promise<{ id: string; trackingCode: string; category: string; status: string; description: string }[]> {
  if (!db) return [];
  const q = admin
    ? query(collection(db, 'reports'), limit(40))
    : query(collection(db, 'reports'), where('reporterId', '==', uid), limit(30));
  const snap = await getDocs(q);
  return snap.docs.map((d) => ({
    id: d.id,
    trackingCode: String(d.data().trackingCode || d.id),
    category: String(d.data().category || ''),
    status: String(d.data().status || 'pending'),
    description: String(d.data().description || ''),
  }));
}

export async function listAnnouncements(): Promise<{ id: string; title: string; body: string; severity: string }[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'app_announcements'), limit(20))).catch(() => null);
  if (!snap) return [];
  return snap.docs.map((d) => ({
    id: d.id,
    title: String(d.data().title || ''),
    body: String(d.data().body || ''),
    severity: String(d.data().severity || 'info'),
  }));
}

export async function createAnnouncement(user: User, title: string, body: string, severity = 'info'): Promise<void> {
  if (!db) throw new Error('Firebase not configured');
  const id = safeId(`ann_${Date.now()}`);
  await setDoc(doc(db, 'app_announcements', id), {
    title: title.slice(0, 140),
    body: body.slice(0, 2000),
    severity,
    active: true,
    createdBy: user.uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// Optional fallback one-time link codes & linked sessions
export async function createFallbackLinkCode(user: User): Promise<string> {
  if (!db) throw new Error('Firebase not configured');
  const code = generateLinkCode();
  const hash = await sha256Hex(code);
  const expiresAt = Timestamp.fromMillis(Date.now() + 10 * 60 * 1000);
  await setDoc(doc(db, 'web_link_codes', hash), {
    ownerUid: user.uid,
    ownerDisplayName: (user.displayName || 'Sham User').slice(0, 80),
    ownerPhotoUrl: (user.photoURL || '').slice(0, 400),
    codeHash: hash,
    status: 'pending',
    requiresConsent: true,
    createdAt: serverTimestamp(),
    expiresAt,
    updatedAt: serverTimestamp(),
  });
  return code;
}

export async function listLinkedSessions(uid: string): Promise<{ id: string; deviceLabel: string; status: string }[]> {
  if (!db) return [];
  const snap = await getDocs(query(collection(db, 'users', uid, 'linked_web_sessions'), limit(20)));
  return snap.docs.map((d) => ({
    id: d.id,
    deviceLabel: String(d.data().deviceLabel || 'Web Session'),
    status: String(d.data().status || 'active'),
  }));
}

export async function revokeLinkedSession(uid: string, sessionId: string): Promise<void> {
  if (!db) return;
  await updateDoc(doc(db, 'users', uid, 'linked_web_sessions', sessionId), {
    status: 'revoked',
    revokedAt: serverTimestamp(),
  }).catch(() => {});
}
