const DB_NAME = 'sham_ai_web_db';
const DB_VERSION = 1;
const STORE_NAME = 'kv';

let dbPromise: Promise<IDBDatabase> | null = null;

function openDb(): Promise<IDBDatabase> {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}

export async function idbGet<T>(key: string, fallback: T): Promise<T> {
  try {
    const db = await openDb();
    return await new Promise<T>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const req = tx.objectStore(STORE_NAME).get(key);
      req.onsuccess = () => resolve((req.result as T | undefined) ?? fallback);
      req.onerror = () => reject(req.error);
    });
  } catch {
    return fallback;
  }
}

export async function idbSet<T>(key: string, value: T): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).put(value, key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function idbDelete(key: string): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).delete(key);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function idbExportAll(): Promise<Record<string, unknown>> {
  const db = await openDb();
  return await new Promise((resolve, reject) => {
    const out: Record<string, unknown> = {};
    const tx = db.transaction(STORE_NAME, 'readonly');
    const store = tx.objectStore(STORE_NAME);
    const keysReq = store.getAllKeys();
    const valsReq = store.getAll();
    tx.oncomplete = () => {
      keysReq.result.forEach((k, i) => {
        out[String(k)] = valsReq.result[i];
      });
      resolve(out);
    };
    tx.onerror = () => reject(tx.error);
  });
}

export async function idbImportAll(data: Record<string, unknown>): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const store = tx.objectStore(STORE_NAME);
    for (const [k, v] of Object.entries(data)) {
      store.put(v, k);
    }
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function idbClearAll(): Promise<void> {
  const db = await openDb();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    tx.objectStore(STORE_NAME).clear();
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export const IDB_KEYS = {
  SETTINGS: 'settings',
  CONVERSATIONS: 'conversations',
  MEMORY: 'ai_memory',
  PENDING_MEMORY: 'pending_memory',
  CODING_PROJECTS: 'coding_projects',
  MONTAGE_PROJECTS: 'montage_projects',
  NOTES: 'notes',
  REMINDERS: 'reminders',
  EXPENSES: 'expenses',
  VAULT: 'vault_encrypted',
  CLIPBOARD: 'clipboard_history',
  MERCHANT_PRODUCTS: 'merchant_products',
  MERCHANT_SALES: 'merchant_sales',
  MERCHANT_DEBTS: 'merchant_debts',
  SAVED_PLACES: 'saved_places',
  SOCIAL_DRAFTS: 'social_drafts',
} as const;
