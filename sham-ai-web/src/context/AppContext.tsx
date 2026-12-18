import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import { auth, isFirebaseConfigured, isPlatformOwner, signInWithGoogle, signOutUser } from '../services/firebase';
import {
  subscribeAllLoginRequestsForOwner,
  subscribeMyLoginApproval,
  type LoginApprovalGateState,
  type LoginApprovalRecord,
} from '../services/loginApprovalService';
import {
  checkIsAdmin,
  deleteAiMemory,
  pullAiMemory,
  pullConversations,
  pushAiMemory,
  pushConversation,
  syncUserProfile,
} from '../services/syncService';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { DEFAULT_SETTINGS, uid } from '../lib/i18n';
import type {
  AiMemoryItem,
  AppLanguage,
  AppSettings,
  BackgroundExportState,
  Conversation,
  RouteId,
  UserProfile,
} from '../types';

export interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

interface AppContextValue {
  route: RouteId;
  routeParam: string | null;
  navigate: (route: RouteId, param?: string | null) => void;
  user: User | null;
  profile: UserProfile | null;
  setProfile: (p: UserProfile | null) => void;
  authReady: boolean;
  isOwner: boolean;
  isAdmin: boolean;
  isConfigured: boolean;
  approvalStatus: LoginApprovalGateState;
  approvalRecord: LoginApprovalRecord | null;
  approvalError: string | null;
  pendingLoginCount: number;
  retryApprovalCheck: () => void;
  isOnline: boolean;
  settings: AppSettings;
  updateSettings: (patch: Partial<AppSettings>) => void;
  lang: AppLanguage;
  conversations: Conversation[];
  activeConvId: string | null;
  setActiveConvId: (id: string | null) => void;
  saveConversation: (conv: Conversation) => void;
  deleteConversation: (id: string) => void;
  memoryItems: AiMemoryItem[];
  addMemory: (content: string, category?: string, source?: AiMemoryItem['source']) => void;
  removeMemory: (id: string) => void;
  syncStatus: 'idle' | 'syncing' | 'synced' | 'error';
  lastSyncAt: number | null;
  syncNow: () => Promise<void>;
  bgExport: BackgroundExportState;
  setBgExport: (st: BackgroundExportState | ((prev: BackgroundExportState) => BackgroundExportState)) => void;
  installPrompt: BeforeInstallPromptEvent | null;
  triggerInstall: () => Promise<void>;
  toastMsg: string | null;
  showToast: (msg: string) => void;
  loginWithGoogle: () => Promise<void>;
  logout: () => Promise<void>;
}

const VALID_ROUTES: Set<string> = new Set([
  'home', 'library', 'command', 'profile', 'other_profile', 'settings', 'agents_hub',
  'auth_portal', 'account_info', 'coding_lab', 'video_editor', 'voice_assistant',
  'vision_screen', 'smart_search', 'smart_browser', 'sham_maps', 'media_studio',
  'files_manager', 'device_tools', 'daily_tools', 'social_feed', 'sham_chat',
  'social_hub', 'merchant_mode', 'smart_storage', 'support_reports', 'admin_panel',
  'fonts_appearance', 'download_app',
]);

function parseHash(): { route: RouteId; param: string | null } {
  const raw = window.location.hash.replace(/^#\/?/, '');
  if (!raw) return { route: 'home', param: null };
  const [seg, ...rest] = raw.split('/');
  const route = VALID_ROUTES.has(seg) ? (seg as RouteId) : 'home';
  return { route, param: rest.length ? decodeURIComponent(rest.join('/')) : null };
}

const AppContext = createContext<AppContextValue | null>(null);

export function AppProvider({ children }: { children: ReactNode }) {
  const initial = parseHash();
  const [route, setRoute] = useState<RouteId>(initial.route);
  const [routeParam, setRouteParam] = useState<string | null>(initial.param);
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [authReady, setAuthReady] = useState(!isFirebaseConfigured);
  const [isAdmin, setIsAdmin] = useState(false);
  const [approvalStatus, setApprovalStatus] = useState<LoginApprovalGateState>(
    isFirebaseConfigured ? 'loading' : 'signed_out',
  );
  const [approvalRecord, setApprovalRecord] = useState<LoginApprovalRecord | null>(null);
  const [approvalError, setApprovalError] = useState<string | null>(null);
  const [approvalRetryNonce, setApprovalRetryNonce] = useState(0);
  const [pendingLoginCount, setPendingLoginCount] = useState(0);
  const [isOnline, setIsOnline] = useState(typeof navigator !== 'undefined' ? navigator.onLine : true);
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [activeConvId, setActiveConvId] = useState<string | null>(null);
  const [memoryItems, setMemoryItems] = useState<AiMemoryItem[]>([]);
  const [syncStatus, setSyncStatus] = useState<'idle' | 'syncing' | 'synced' | 'error'>('idle');
  const [lastSyncAt, setLastSyncAt] = useState<number | null>(null);
  const [bgExport, setBgExport] = useState<BackgroundExportState>({
    active: false,
    projectName: '',
    progress: 0,
    statusText: '',
  });
  const [installPrompt, setInstallPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);

  const showToast = useCallback((msg: string) => {
    setToastMsg(msg);
  }, []);

  const retryApprovalCheck = useCallback(() => {
    setApprovalError(null);
    setApprovalRetryNonce((n) => n + 1);
  }, []);

  useEffect(() => {
    if (!toastMsg) return;
    const id = window.setTimeout(() => setToastMsg(null), 3400);
    return () => window.clearTimeout(id);
  }, [toastMsg]);

  // Hash navigation
  const navigate = useCallback((next: RouteId, param: string | null = null) => {
    const hash = param ? `#/${next}/${encodeURIComponent(param)}` : `#/${next}`;
    if (window.location.hash !== hash) {
      window.location.hash = hash;
    } else {
      setRoute(next);
      setRouteParam(param);
    }
    window.scrollTo({ top: 0, behavior: 'instant' as ScrollBehavior });
  }, []);

  useEffect(() => {
    const onHash = () => {
      const parsed = parseHash();
      setRoute(parsed.route);
      setRouteParam(parsed.param);
    };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  // Online/offline + PWA install prompt
  useEffect(() => {
    const up = () => setIsOnline(true);
    const down = () => setIsOnline(false);
    const onBip = (e: Event) => {
      e.preventDefault();
      setInstallPrompt(e as BeforeInstallPromptEvent);
    };
    window.addEventListener('online', up);
    window.addEventListener('offline', down);
    window.addEventListener('beforeinstallprompt', onBip);
    return () => {
      window.removeEventListener('online', up);
      window.removeEventListener('offline', down);
      window.removeEventListener('beforeinstallprompt', onBip);
    };
  }, []);

  // Hydrate IndexedDB
  useEffect(() => {
    (async () => {
      const [savedSettings, savedConvs, savedMem] = await Promise.all([
        idbGet<Partial<AppSettings>>(IDB_KEYS.SETTINGS, {}),
        idbGet<Conversation[]>(IDB_KEYS.CONVERSATIONS, []),
        idbGet<AiMemoryItem[]>(IDB_KEYS.MEMORY, []),
      ]);
      const merged: AppSettings = { ...DEFAULT_SETTINGS, ...savedSettings };
      setSettings(merged);
      setConversations(savedConvs);
      setMemoryItems(savedMem);
      // Re-register imported custom fonts
      for (const cf of merged.customFonts ?? []) {
        try {
          const face = new FontFace(cf.family, `url(${cf.dataUrl})`);
          await face.load();
          document.fonts.add(face);
        } catch {
          // ignore
        }
      }
    })();
  }, []);

  // Apply RTL/LTR, font family & scale to document
  useEffect(() => {
    document.documentElement.lang = settings.language;
    document.documentElement.dir = settings.language === 'en' ? 'ltr' : 'rtl';
    const fontFamily = settings.fontKey.startsWith('ShamCustom_')
      ? `'${settings.fontKey}', sans-serif`
      : `'ShamFont_${settings.fontKey}', 'ShamFont_CAIRO', system-ui, sans-serif`;
    document.documentElement.style.setProperty('--font-ui', fontFamily);
    document.documentElement.style.setProperty('--font-scale', String(settings.fontScale || 1));
  }, [settings.language, settings.fontKey, settings.fontScale]);

  const updateSettings = useCallback((patch: Partial<AppSettings>) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      void idbSet(IDB_KEYS.SETTINGS, next);
      return next;
    });
  }, []);

  const syncNow = useCallback(
    async (targetUser?: User | null) => {
      const u = targetUser ?? user;
      if (!u || !isFirebaseConfigured || !navigator.onLine) return;
      if (!isPlatformOwner(u) && approvalStatus !== 'approved') return;
      setSyncStatus('syncing');
      try {
        const [prof, adminFlag, remoteConvs, remoteMem] = await Promise.all([
          syncUserProfile(u, settings),
          checkIsAdmin(u),
          pullConversations(u.uid),
          pullAiMemory(u.uid),
        ]);
        if (prof) setProfile(prof);
        setIsAdmin(adminFlag);

        if (remoteConvs.length > 0) {
          setConversations((local) => {
            const byId = new Map<string, Conversation>();
            local.forEach((c) => byId.set(c.id, c));
            remoteConvs.forEach((rc) => {
              const ex = byId.get(rc.id);
              if (!ex || rc.updatedAt >= ex.updatedAt) {
                byId.set(rc.id, { ...rc, messages: rc.messages.length ? rc.messages : (ex?.messages ?? []) });
              }
            });
            const merged = Array.from(byId.values()).sort((a, b) => b.updatedAt - a.updatedAt);
            void idbSet(IDB_KEYS.CONVERSATIONS, merged);
            return merged;
          });
        }

        if (remoteMem.length > 0) {
          setMemoryItems((local) => {
            const byId = new Map<string, AiMemoryItem>();
            local.forEach((m) => byId.set(m.id, m));
            remoteMem.forEach((rm) => {
              const ex = byId.get(rm.id);
              if (!ex || rm.updatedAt >= ex.updatedAt) byId.set(rm.id, rm);
            });
            const merged = Array.from(byId.values()).sort((a, b) => b.updatedAt - a.updatedAt);
            void idbSet(IDB_KEYS.MEMORY, merged);
            return merged;
          });
        }

        // Flush pending memory queue
        const pending = await idbGet<AiMemoryItem[]>(IDB_KEYS.PENDING_MEMORY, []);
        if (pending.length > 0) {
          for (const item of pending) {
            await pushAiMemory(u.uid, item).catch(() => {});
          }
          await idbSet(IDB_KEYS.PENDING_MEMORY, []);
        }

        setSyncStatus('synced');
        setLastSyncAt(Date.now());
      } catch {
        setSyncStatus('error');
      }
    },
    [user, settings, approvalStatus],
  );

  // Firebase Auth listener
  useEffect(() => {
    if (!auth) {
      setAuthReady(true);
      setApprovalStatus('signed_out');
      return;
    }
    return onAuthStateChanged(auth, (u) => {
      setUser(u);
      setAuthReady(true);
      if (u) {
        setIsAdmin(isPlatformOwner(u));
        setApprovalStatus(isPlatformOwner(u) ? 'approved' : 'loading');
      } else {
        setProfile(null);
        setIsAdmin(false);
        setSyncStatus('idle');
        setApprovalStatus('signed_out');
        setApprovalRecord(null);
        setApprovalError(null);
        setPendingLoginCount(0);
      }
    });
  }, []);

  // Fail-closed real-time developer approval subscription
  useEffect(() => {
    if (!authReady) return;
    if (!user) {
      setApprovalStatus('signed_out');
      setApprovalRecord(null);
      setApprovalError(null);
      return;
    }
    if (isPlatformOwner(user)) {
      setApprovalStatus('approved');
      setApprovalRecord(null);
      setApprovalError(null);
      return;
    }
    return subscribeMyLoginApproval(
      user,
      (state, record) => {
        setApprovalStatus(state);
        setApprovalRecord(record);
        setApprovalError(null);
      },
      (msg) => {
        setApprovalError(msg);
        setApprovalStatus('error');
      },
    );
  }, [authReady, user, approvalRetryNonce]);

  // Run initial cloud sync strictly once approved
  useEffect(() => {
    if (user && approvalStatus === 'approved') {
      void syncNow(user);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [user, approvalStatus]);

  // Track pending login requests for the primary developer account
  useEffect(() => {
    if (!user || !isPlatformOwner(user)) {
      setPendingLoginCount(0);
      return;
    }
    let prevSeen = new Set<string>();
    let initialized = false;
    return subscribeAllLoginRequestsForOwner(user, (records) => {
      const pending = records.filter((r) => r.status === 'pending');
      setPendingLoginCount(pending.length);
      if (initialized) {
        const newlyAdded = pending.filter((r) => !prevSeen.has(r.userId));
        if (newlyAdded.length > 0) {
          const first = newlyAdded[0];
          const label = first.displayName || first.email;
          showToast(`طلب تسجيل دخول جديد من ${label}`);
          if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
            try {
              new Notification('طلب تسجيل دخول جديد — Sham AI', {
                body: `يرغب ${label} في تسجيل الدخول إلى Sham AI.`,
              });
            } catch {
              // ignore browser notification errors
            }
          }
        }
      }
      prevSeen = new Set(pending.map((r) => r.userId));
      initialized = true;
    });
  }, [user, showToast]);

  const saveConversation = useCallback(
    (conv: Conversation) => {
      setConversations((prev) => {
        const next = [conv, ...prev.filter((c) => c.id !== conv.id)].sort((a, b) => b.updatedAt - a.updatedAt);
        void idbSet(IDB_KEYS.CONVERSATIONS, next);
        return next;
      });
      if (user && approvalStatus === 'approved' && navigator.onLine) {
        void pushConversation(user.uid, conv).catch(() => {});
      }
    },
    [user, approvalStatus],
  );

  const deleteConversation = useCallback(
    (id: string) => {
      setConversations((prev) => {
        const next = prev.filter((c) => c.id !== id);
        void idbSet(IDB_KEYS.CONVERSATIONS, next);
        return next;
      });
      if (activeConvId === id) setActiveConvId(null);
    },
    [activeConvId],
  );

  const addMemory = useCallback(
    (content: string, category = 'general', source: AiMemoryItem['source'] = 'web') => {
      const clean = content.trim();
      if (!clean) return;
      const item: AiMemoryItem = {
        id: uid('mem'),
        content: clean,
        category,
        source,
        createdAt: Date.now(),
        updatedAt: Date.now(),
      };
      setMemoryItems((prev) => {
        const next = [item, ...prev];
        void idbSet(IDB_KEYS.MEMORY, next);
        return next;
      });
      if (user && approvalStatus === 'approved' && navigator.onLine) {
        void pushAiMemory(user.uid, item).catch(() => {});
      } else {
        void idbGet<AiMemoryItem[]>(IDB_KEYS.PENDING_MEMORY, []).then((q) =>
          idbSet(IDB_KEYS.PENDING_MEMORY, [...q, item]),
        );
      }
    },
    [user, approvalStatus],
  );

  const removeMemory = useCallback(
    (id: string) => {
      setMemoryItems((prev) => {
        const next = prev.filter((m) => m.id !== id);
        void idbSet(IDB_KEYS.MEMORY, next);
        return next;
      });
      if (user && approvalStatus === 'approved' && navigator.onLine) {
        void deleteAiMemory(user.uid, id).catch(() => {});
      }
    },
    [user, approvalStatus],
  );

  const triggerInstall = useCallback(async () => {
    if (!installPrompt) return;
    await installPrompt.prompt();
    await installPrompt.userChoice;
    setInstallPrompt(null);
  }, [installPrompt]);

  const loginWithGoogle = useCallback(async () => {
    await signInWithGoogle();
  }, []);

  const logout = useCallback(async () => {
    await signOutUser();
    showToast(settings.language === 'en' ? 'Signed out.' : 'تم تسجيل الخروج.');
  }, [settings.language, showToast]);

  return (
    <AppContext.Provider
      value={{
        route,
        routeParam,
        navigate,
        user,
        profile,
        setProfile,
        authReady,
        isOwner: isPlatformOwner(user),
        isAdmin: isAdmin || isPlatformOwner(user),
        isConfigured: isFirebaseConfigured,
        approvalStatus,
        approvalRecord,
        approvalError,
        pendingLoginCount,
        retryApprovalCheck,
        isOnline,
        settings,
        updateSettings,
        lang: settings.language,
        conversations,
        activeConvId,
        setActiveConvId,
        saveConversation,
        deleteConversation,
        memoryItems,
        addMemory,
        removeMemory,
        syncStatus,
        lastSyncAt,
        syncNow: () => syncNow(user),
        bgExport,
        setBgExport,
        installPrompt,
        triggerInstall,
        toastMsg,
        showToast,
        loginWithGoogle,
        logout,
      }}
    >
      {children}
    </AppContext.Provider>
  );
}

export function useApp(): AppContextValue {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used inside AppProvider');
  return ctx;
}
