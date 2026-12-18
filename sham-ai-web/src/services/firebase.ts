import { initializeApp, getApps, type FirebaseApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type Auth,
  type User,
} from 'firebase/auth';
import { getFirestore, type Firestore } from 'firebase/firestore';
import { getStorage, type FirebaseStorage } from 'firebase/storage';
import { initializeAppCheck, ReCaptchaV3Provider } from 'firebase/app-check';

export const PLATFORM_OWNER_EMAIL = 'jaavv131@gmail.com';
export const DEFAULT_PROJECT_ID = 'gen-lang-client-0183007718';
export const DEFAULT_DATABASE_ID = 'ai-studio-android-shamai-cb500bf3-8086-41d9-8b23-340797ef915f';

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY?.trim() || '',
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN?.trim() ||
    `${import.meta.env.VITE_FIREBASE_PROJECT_ID?.trim() || DEFAULT_PROJECT_ID}.firebaseapp.com`,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID?.trim() || DEFAULT_PROJECT_ID,
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET?.trim() ||
    `${import.meta.env.VITE_FIREBASE_PROJECT_ID?.trim() || DEFAULT_PROJECT_ID}.firebasestorage.app`,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID?.trim() || '292321241623',
  appId: import.meta.env.VITE_FIREBASE_APP_ID?.trim() || '',
};

export const DATABASE_ID = import.meta.env.VITE_FIREBASE_DATABASE_ID?.trim() || DEFAULT_DATABASE_ID;

export const isFirebaseConfigured = Boolean(firebaseConfig.apiKey && firebaseConfig.appId);

let appInstance: FirebaseApp | null = null;
let authInstance: Auth | null = null;
let dbInstance: Firestore | null = null;
let storageInstance: FirebaseStorage | null = null;
let appCheckInitialized = false;

if (isFirebaseConfigured) {
  appInstance = getApps()[0] ?? initializeApp(firebaseConfig);
  authInstance = getAuth(appInstance);
  dbInstance = getFirestore(appInstance, DATABASE_ID);
  storageInstance = getStorage(appInstance);

  const recaptchaKey = import.meta.env.VITE_RECAPTCHA_SITE_KEY?.trim();
  if (recaptchaKey && !appCheckInitialized && typeof window !== 'undefined') {
    try {
      initializeAppCheck(appInstance, {
        provider: new ReCaptchaV3Provider(recaptchaKey),
        isTokenAutoRefreshEnabled: true,
      });
      appCheckInitialized = true;
    } catch {
      // App Check initialization is optional on unconfigured local origins.
    }
  }
}

export const firebaseApp = appInstance;
export const auth = authInstance;
export const db = dbInstance;
export const storage = storageInstance;

export function isPlatformOwner(user: User | null | undefined): boolean {
  return Boolean(
    user?.emailVerified === true &&
      user?.email &&
      user.email.trim().toLowerCase() === PLATFORM_OWNER_EMAIL.toLowerCase(),
  );
}

export async function signInWithGoogle(): Promise<User | null> {
  if (!authInstance) {
    throw new Error('FIREBASE_NOT_CONFIGURED');
  }
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  try {
    const res = await signInWithPopup(authInstance, provider);
    return res.user;
  } catch (err) {
    const code = (err as { code?: string })?.code ?? '';
    if (code === 'auth/popup-blocked' || code === 'auth/operation-not-supported-in-this-environment') {
      await signInWithRedirect(authInstance, provider);
      return null;
    }
    throw err;
  }
}

export async function signOutUser(): Promise<void> {
  if (!authInstance) return;
  await signOut(authInstance);
}
