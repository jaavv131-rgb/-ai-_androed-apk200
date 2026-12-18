import { useEffect, useState } from 'react';
import { Bell, CheckSquare, Copy, Cpu, Lock, Plus, Printer, Share2, Store, Trash2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { decryptVault, encryptVault } from '../lib/crypto';
import { t, uid } from '../lib/i18n';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { deleteNote, pullNotes, pushMerchantRecord, pushNote } from '../services/syncService';
import type { EncryptedVaultBlob, ExpenseItem, MerchantDebt, MerchantProduct, MerchantSale, NoteItem, ReminderItem, VaultEntry } from '../types';

export function DailyToolsPage() {
  const { lang, user, showToast } = useApp();
  const [tab, setTab] = useState<'notes' | 'reminders' | 'expenses' | 'vault' | 'clip'>('notes');
  const [notes, setNotes] = useState<NoteItem[]>([]);
  const [nTitle, setNTitle] = useState('');
  const [nBody, setNBody] = useState('');
  const [reminders, setReminders] = useState<ReminderItem[]>([]);
  const [rTitle, setRTitle] = useState('');
  const [rDue, setRDue] = useState('');
  const [expenses, setExpenses] = useState<ExpenseItem[]>([]);
  const [eTitle, setETitle] = useState('');
  const [eAmt, setEAmt] = useState('');
  const [clipItems, setClipItems] = useState<string[]>([]);

  // Vault
  const [pass, setPass] = useState('');
  const [unlocked, setUnlocked] = useState(false);
  const [vault, setVault] = useState<VaultEntry[]>([]);
  const [vSite, setVSite] = useState('');
  const [vUser, setVUser] = useState('');
  const [vPass, setVPass] = useState('');

  useEffect(() => {
    void idbGet<NoteItem[]>(IDB_KEYS.NOTES, []).then(async (local) => {
      setNotes(local);
      if (user && navigator.onLine) {
        const remote = await pullNotes(user.uid).catch(() => []);
        if (remote.length > 0) {
          const map = new Map<string, NoteItem>();
          local.forEach((x) => map.set(x.id, x));
          remote.forEach((x) => map.set(x.id, x));
          const merged = Array.from(map.values()).sort((a, b) => b.updatedAt - a.updatedAt);
          setNotes(merged);
          void idbSet(IDB_KEYS.NOTES, merged);
        }
      }
    });
    void idbGet<ReminderItem[]>(IDB_KEYS.REMINDERS, []).then(setReminders);
    void idbGet<ExpenseItem[]>(IDB_KEYS.EXPENSES, []).then(setExpenses);
    void idbGet<string[]>(IDB_KEYS.CLIPBOARD, []).then(setClipItems);
  }, [user]);

  const addNote = () => {
    if (!nTitle.trim()) return;
    const item: NoteItem = { id: uid('note'), title: nTitle.trim(), content: nBody.trim(), updatedAt: Date.now() };
    const next = [item, ...notes];
    setNotes(next);
    void idbSet(IDB_KEYS.NOTES, next);
    if (user && navigator.onLine) void pushNote(user.uid, item).catch(() => {});
    setNTitle(''); setNBody('');
  };

  const unlockVault = async () => {
    if (!pass) return;
    const blob = await idbGet<EncryptedVaultBlob | null>(IDB_KEYS.VAULT, null);
    if (!blob) {
      setVault([]); setUnlocked(true); return;
    }
    try {
      const plain = await decryptVault(blob, pass);
      setVault(JSON.parse(plain) as VaultEntry[]);
      setUnlocked(true);
    } catch {
      showToast(t(lang, 'كلمة المرور الرئيسية غير صحيحة.', 'Wrong master passphrase.'));
    }
  };

  const saveVault = async (entries: VaultEntry[]) => {
    setVault(entries);
    const enc = await encryptVault(JSON.stringify(entries), pass);
    await idbSet(IDB_KEYS.VAULT, enc);
  };

  const totalExp = expenses.reduce((s, e) => s + e.amount, 0);

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><CheckSquare size={24} color="var(--emerald)" /> {t(lang, 'الأدوات اليومية', 'Daily Tools')}</h1>
      <div className="chip-row">
        {(['notes', 'reminders', 'expenses', 'vault', 'clip'] as const).map((k) => (
          <button key={k} type="button" className={`chip ${tab === k ? 'active' : ''}`} onClick={() => setTab(k)}>
            {k === 'notes' ? t(lang, 'الملاحظات', 'Notes') : k === 'reminders' ? t(lang, 'التذكيرات', 'Reminders') : k === 'expenses' ? t(lang, 'المصاريف', 'Expenses') : k === 'vault' ? t(lang, 'خزنة كلمات المرور', 'Password Vault') : t(lang, 'الحافظة', 'Clipboard')}
          </button>
        ))}
      </div>

      {tab === 'notes' && (
        <div className="stack">
          <div className="card stack-sm">
            <input className="input" placeholder={t(lang, 'عنوان الملاحظة', 'Note title')} value={nTitle} onChange={(e) => setNTitle(e.target.value)} />
            <textarea className="textarea" placeholder={t(lang, 'المحتوى...', 'Body...')} value={nBody} onChange={(e) => setNBody(e.target.value)} />
            <button type="button" className="btn btn-primary" onClick={addNote}><Plus size={15} /> {t(lang, 'حفظ الملاحظة', 'Save Note')}</button>
          </div>
          {notes.map((n) => (
            <div key={n.id} className="card row-between" style={{ alignItems: 'flex-start' }}>
              <div><strong>{n.title}</strong><p style={{ margin: '4px 0 0', whiteSpace: 'pre-wrap' }}>{n.content}</p></div>
              <button type="button" className="icon-btn" aria-label="Delete note" onClick={() => {
                const next = notes.filter((x) => x.id !== n.id); setNotes(next); void idbSet(IDB_KEYS.NOTES, next);
                if (user) void deleteNote(user.uid, n.id).catch(() => {});
              }}><Trash2 size={15} color="#fca5a5" /></button>
            </div>
          ))}
        </div>
      )}

      {tab === 'reminders' && (
        <div className="stack">
          <div className="card row-wrap">
            <input className="input" style={{ flex: 2 }} placeholder={t(lang, 'تذكير جديد...', 'New reminder...')} value={rTitle} onChange={(e) => setRTitle(e.target.value)} />
            <input className="input" style={{ flex: 1 }} type="datetime-local" value={rDue} onChange={(e) => setRDue(e.target.value)} />
            <button type="button" className="btn btn-primary" onClick={async () => {
              if (!rTitle.trim()) return;
              if ('Notification' in window && Notification.permission === 'default') await Notification.requestPermission();
              const next = [{ id: uid('rem'), title: rTitle.trim(), dueAt: rDue, done: false }, ...reminders];
              setReminders(next); void idbSet(IDB_KEYS.REMINDERS, next); setRTitle('');
            }}><Bell size={15} /></button>
          </div>
          {reminders.map((r) => (
            <div key={r.id} className="card row-between">
              <label className="row">
                <input type="checkbox" checked={r.done} onChange={() => { const next = reminders.map((x) => (x.id === r.id ? { ...x, done: !x.done } : x)); setReminders(next); void idbSet(IDB_KEYS.REMINDERS, next); }} />
                <span style={{ textDecoration: r.done ? 'line-through' : 'none' }}>{r.title}</span>
              </label>
              <span className="muted" style={{ fontSize: '0.78rem' }}>{r.dueAt}</span>
            </div>
          ))}
        </div>
      )}

      {tab === 'expenses' && (
        <div className="stack">
          <div className="card-emerald row-between"><strong>{t(lang, 'إجمالي المصاريف', 'Total Expenses')}</strong><strong style={{ fontSize: '1.3rem' }}>{totalExp.toFixed(2)}</strong></div>
          <div className="card row-wrap">
            <input className="input" style={{ flex: 2 }} placeholder={t(lang, 'البند', 'Item')} value={eTitle} onChange={(e) => setETitle(e.target.value)} />
            <input className="input" style={{ flex: 1 }} type="number" placeholder="0" value={eAmt} onChange={(e) => setEAmt(e.target.value)} />
            <button type="button" className="btn btn-primary" onClick={() => {
              const amt = parseFloat(eAmt); if (!eTitle.trim() || Number.isNaN(amt)) return;
              const next = [{ id: uid('exp'), title: eTitle.trim(), amount: amt, currency: 'USD', category: 'general', createdAt: Date.now() }, ...expenses];
              setExpenses(next); void idbSet(IDB_KEYS.EXPENSES, next); setETitle(''); setEAmt('');
            }}><Plus size={15} /></button>
          </div>
          {expenses.map((e) => (
            <div key={e.id} className="card row-between"><span>{e.title}</span><strong>{e.amount.toFixed(2)}</strong></div>
          ))}
        </div>
      )}

      {tab === 'vault' && (
        <div className="card stack">
          <div className="row"><Lock size={18} color="var(--emerald)" /><strong>{t(lang, 'خزنة مشفرة محلياً بـ AES-256-GCM + PBKDF2', 'Local AES-256-GCM + PBKDF2 Vault')}</strong></div>
          {!unlocked ? (
            <div className="row">
              <input className="input" type="password" placeholder={t(lang, 'كلمة المرور الرئيسية للخزنة', 'Master passphrase')} value={pass} onChange={(e) => setPass(e.target.value)} />
              <button type="button" className="btn btn-primary" onClick={() => void unlockVault()}>{t(lang, 'فتح', 'Unlock')}</button>
            </div>
          ) : (
            <>
              <div className="grid-3">
                <input className="input" placeholder={t(lang, 'الموقع/التطبيق', 'Site')} value={vSite} onChange={(e) => setVSite(e.target.value)} />
                <input className="input" placeholder={t(lang, 'اسم المستخدم', 'Username')} value={vUser} onChange={(e) => setVUser(e.target.value)} />
                <input className="input" placeholder={t(lang, 'كلمة المرور', 'Password')} value={vPass} onChange={(e) => setVPass(e.target.value)} />
              </div>
              <button type="button" className="btn btn-primary btn-sm" onClick={() => {
                if (!vSite.trim()) return;
                void saveVault([{ id: uid('v'), site: vSite, username: vUser, password: vPass, note: '' }, ...vault]);
                setVSite(''); setVUser(''); setVPass('');
              }}><Plus size={14} /> {t(lang, 'حفظ مشفّر', 'Save Encrypted')}</button>
              {vault.map((v) => (
                <div key={v.id} className="card-elevated row-between">
                  <div><strong>{v.site}</strong> <span className="muted">({v.username})</span></div>
                  <div className="row">
                    <button type="button" className="btn btn-secondary btn-sm" onClick={() => { void navigator.clipboard.writeText(v.password); showToast(t(lang, 'تم نسخ كلمة المرور', 'Password copied')); }}><Copy size={13} /></button>
                    <button type="button" className="btn btn-danger btn-sm" onClick={() => void saveVault(vault.filter((x) => x.id !== v.id))}><Trash2 size={13} /></button>
                  </div>
                </div>
              ))}
            </>
          )}
        </div>
      )}

      {tab === 'clip' && (
        <div className="card stack">
          <button type="button" className="btn btn-primary" onClick={async () => {
            try {
              const txt = await navigator.clipboard.readText();
              if (!txt) return;
              const next = [txt, ...clipItems.filter((x) => x !== txt)].slice(0, 30);
              setClipItems(next); void idbSet(IDB_KEYS.CLIPBOARD, next);
            } catch {
              showToast(t(lang, 'اسمح للمتصفح بقراءة الحافظة.', 'Allow browser clipboard access.'));
            }
          }}>{t(lang, 'التقاط النص الحالي من الحافظة', 'Capture Current Clipboard')}</button>
          {clipItems.map((c, i) => (
            <div key={i} className="card-elevated row-between">
              <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{c}</span>
              <button type="button" className="btn btn-secondary btn-sm" onClick={() => { void navigator.clipboard.writeText(c); showToast(t(lang, 'تم النسخ', 'Copied')); }}><Copy size={13} /></button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export function MerchantModePage() {
  const { lang, user, showToast } = useApp();
  const [products, setProducts] = useState<MerchantProduct[]>([]);
  const [sales, setSales] = useState<MerchantSale[]>([]);
  const [debts, setDebts] = useState<MerchantDebt[]>([]);
  const [pName, setPName] = useState('');
  const [pPrice, setPPrice] = useState('');
  const [pStock, setPStock] = useState('10');
  const [dPerson, setDPerson] = useState('');
  const [dAmt, setDAmt] = useState('');
  const [dKind, setDKind] = useState<'receivable' | 'payable'>('receivable');

  useEffect(() => {
    void idbGet<MerchantProduct[]>(IDB_KEYS.MERCHANT_PRODUCTS, []).then(setProducts);
    void idbGet<MerchantSale[]>(IDB_KEYS.MERCHANT_SALES, []).then(setSales);
    void idbGet<MerchantDebt[]>(IDB_KEYS.MERCHANT_DEBTS, []).then(setDebts);
  }, []);

  const addProduct = () => {
    const price = parseFloat(pPrice); const stock = parseInt(pStock, 10);
    if (!pName.trim() || Number.isNaN(price)) return;
    const prod: MerchantProduct = { id: uid('prd'), name: pName.trim(), sku: uid('SKU').slice(0, 8), price, stock: Number.isNaN(stock) ? 0 : stock };
    const next = [prod, ...products];
    setProducts(next); void idbSet(IDB_KEYS.MERCHANT_PRODUCTS, next);
    if (user) void pushMerchantRecord(user.uid, prod.id, 'product', prod.name, prod.price, prod.stock, false).catch(() => {});
    setPName(''); setPPrice('');
  };

  const quickSell = (prod: MerchantProduct) => {
    if (prod.stock <= 0) return;
    const nextProds = products.map((p) => (p.id === prod.id ? { ...p, stock: p.stock - 1 } : p));
    setProducts(nextProds); void idbSet(IDB_KEYS.MERCHANT_PRODUCTS, nextProds);
    const sale: MerchantSale = { id: uid('sal'), customer: t(lang, 'زبون نقدي', 'Walk-in'), items: [{ productId: prod.id, name: prod.name, qty: 1, price: prod.price }], total: prod.price, currency: 'USD', createdAt: Date.now() };
    const nextSales = [sale, ...sales];
    setSales(nextSales); void idbSet(IDB_KEYS.MERCHANT_SALES, nextSales);
    if (user) void pushMerchantRecord(user.uid, sale.id, 'sale', prod.name, prod.price, 1, true).catch(() => {});
    showToast(t(lang, `تم تسجيل بيع ${prod.name}`, `Sold ${prod.name}`));
  };

  const addDebt = () => {
    const amount = parseFloat(dAmt);
    if (!dPerson.trim() || Number.isNaN(amount)) return;
    const debt: MerchantDebt = { id: uid('dbt'), person: dPerson.trim(), kind: dKind, amount, currency: 'USD', note: '', settled: false, updatedAt: Date.now() };
    const next = [debt, ...debts];
    setDebts(next); void idbSet(IDB_KEYS.MERCHANT_DEBTS, next);
    if (user) void pushMerchantRecord(user.uid, debt.id, 'debt', debt.person, debt.amount, 1, false).catch(() => {});
    setDPerson(''); setDAmt('');
  };

  const totalSales = sales.reduce((s, x) => s + x.total, 0);

  return (
    <div className="page-container stack">
      <div className="page-header no-print">
        <h1 className="page-title"><Store size={24} color="var(--emerald)" /> {t(lang, 'وضع التاجر', 'Merchant Mode')}</h1>
        <button type="button" className="btn btn-secondary" onClick={() => window.print()}><Printer size={16} /> {t(lang, 'طباعة الفواتير', 'Print Invoice')}</button>
      </div>
      <div className="grid-3">
        <div className="card"><div className="muted">{t(lang, 'المنتجات', 'Products')}</div><strong style={{ fontSize: '1.4rem' }}>{products.length}</strong></div>
        <div className="card"><div className="muted">{t(lang, 'إجمالي المبيعات', 'Total Sales')}</div><strong style={{ fontSize: '1.4rem', color: 'var(--emerald-bright)' }}>{totalSales.toFixed(2)}</strong></div>
        <div className="card"><div className="muted">{t(lang, 'الديون المفتوحة', 'Open Debts')}</div><strong style={{ fontSize: '1.4rem' }}>{debts.filter((d) => !d.settled).length}</strong></div>
      </div>

      <div className="grid-2">
        <div className="card stack">
          <h3 className="section-title">{t(lang, 'المخزون ونقطة البيع (POS)', 'Inventory & POS')}</h3>
          <div className="row-wrap no-print">
            <input className="input" style={{ flex: 2 }} placeholder={t(lang, 'اسم المنتج', 'Product')} value={pName} onChange={(e) => setPName(e.target.value)} />
            <input className="input" style={{ flex: 1 }} type="number" placeholder={t(lang, 'السعر', 'Price')} value={pPrice} onChange={(e) => setPPrice(e.target.value)} />
            <input className="input" style={{ width: 70 }} type="number" placeholder="Qty" value={pStock} onChange={(e) => setPStock(e.target.value)} />
            <button type="button" className="btn btn-primary btn-sm" onClick={addProduct}><Plus size={14} /></button>
          </div>
          {products.map((p) => (
            <div key={p.id} className="card-elevated row-between">
              <div><strong>{p.name}</strong> <span className="muted">({p.stock}) • {p.price}</span></div>
              <button type="button" className="btn btn-primary btn-sm no-print" disabled={p.stock <= 0} onClick={() => quickSell(p)}>{t(lang, 'بيع 1', 'Sell 1')}</button>
            </div>
          ))}
        </div>

        <div className="card stack">
          <h3 className="section-title">{t(lang, 'الديون والموردون', 'Debts & Suppliers')}</h3>
          <div className="row-wrap no-print">
            <input className="input" style={{ flex: 2 }} placeholder={t(lang, 'الاسم', 'Person')} value={dPerson} onChange={(e) => setDPerson(e.target.value)} />
            <input className="input" style={{ flex: 1 }} type="number" placeholder={t(lang, 'المبلغ', 'Amount')} value={dAmt} onChange={(e) => setDAmt(e.target.value)} />
            <select className="select" style={{ width: 'auto' }} value={dKind} onChange={(e) => setDKind(e.target.value as typeof dKind)}>
              <option value="receivable">{t(lang, 'لنا', 'Owed to us')}</option>
              <option value="payable">{t(lang, 'علينا', 'We owe')}</option>
            </select>
            <button type="button" className="btn btn-primary btn-sm" onClick={addDebt}><Plus size={14} /></button>
          </div>
          {debts.map((d) => (
            <div key={d.id} className="card-elevated row-between">
              <div><strong>{d.person}</strong> <span className={`badge ${d.kind === 'receivable' ? '' : 'warn'}`}>{d.amount}</span></div>
              <button type="button" className="btn btn-secondary btn-sm no-print" onClick={() => {
                const next = debts.map((x) => (x.id === d.id ? { ...x, settled: !x.settled } : x));
                setDebts(next); void idbSet(IDB_KEYS.MERCHANT_DEBTS, next);
              }}>{d.settled ? t(lang, 'تم السداد ✓', 'Settled ✓') : t(lang, 'تسديد', 'Settle')}</button>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function DeviceToolsPage() {
  const { lang, showToast } = useApp();
  const [battery, setBattery] = useState<string>(t(lang, 'غير متاح في هذا المتصفح', 'Unavailable in this browser'));
  const [wakeActive, setWakeActive] = useState(false);

  useEffect(() => {
    const nav = navigator as unknown as { getBattery?: () => Promise<{ level: number; charging: boolean }> };
    nav.getBattery?.().then((b) => setBattery(`${Math.round(b.level * 100)}% ${b.charging ? '⚡' : ''}`)).catch(() => {});
  }, []);

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Cpu size={24} color="var(--emerald)" /> {t(lang, 'أدوات الجهاز السريعة', 'Device Quick Tools')}</h1>
      <div className="grid-2">
        <button type="button" className="card hub-tile" onClick={() => { if (document.fullscreenElement) void document.exitFullscreen(); else void document.documentElement.requestFullscreen().catch(() => {}); }}>
          <strong>{t(lang, 'ملء الشاشة', 'Toggle Fullscreen')}</strong>
          <span className="muted">{t(lang, 'تفعيل أو إيقاف وضع ملء الشاشة', 'Enter or exit fullscreen')}</span>
        </button>
        <button type="button" className="card hub-tile" onClick={async () => {
          const wl = (navigator as unknown as { wakeLock?: { request: (t: string) => Promise<unknown> } }).wakeLock;
          if (!wl) { showToast(t(lang, 'غير مدعوم في هذا المتصفح', 'Unsupported')); return; }
          try { await wl.request('screen'); setWakeActive(true); showToast('Wake Lock active'); } catch { showToast('Blocked'); }
        }}>
          <strong>{t(lang, 'إبقاء الشاشة مضاءة', 'Screen Wake Lock')} {wakeActive ? '✓' : ''}</strong>
          <span className="muted">{t(lang, 'منع قفل الشاشة أثناء المونتاج', 'Prevent sleep during editing')}</span>
        </button>
        <button type="button" className="card hub-tile" onClick={async () => {
          if (navigator.share) await navigator.share({ title: 'Sham AI', url: window.location.href }).catch(() => {});
          else { await navigator.clipboard.writeText(window.location.href); showToast(t(lang, 'تم نسخ الرابط', 'Link copied')); }
        }}>
          <Share2 size={18} color="var(--emerald)" />
          <strong>{t(lang, 'مشاركة المنصة', 'Share Sham AI')}</strong>
        </button>
        <div className="card">
          <strong>{t(lang, 'معلومات الجهاز', 'Device Info')}</strong>
          <div className="muted" style={{ fontSize: '0.82rem', marginTop: 6 }}>
            {t(lang, 'البطارية', 'Battery')}: {battery}<br />
            {t(lang, 'الأنوية', 'CPU Cores')}: {navigator.hardwareConcurrency || '-'}<br />
            {t(lang, 'الاتصال', 'Online')}: {navigator.onLine ? 'Yes' : 'No'}
          </div>
        </div>
      </div>

      <div className="card stack-sm">
        <h3 className="section-title">{t(lang, 'ميزات أندرويد غير المتاحة تقنياً في المتصفح', 'Android-Only Hardware Controls (Browser Limitation)')}</h3>
        <p className="muted" style={{ margin: 0, fontSize: '0.84rem' }}>
          {t(lang, 'بسبب قيود الأمان في المتصفحات، لا يمكن التحكم في الفلاش/السطوع/Wi-Fi/البلوتوث/المكالمات/SMS أو جهات الاتصال مباشرة من الويب. استخدم تطبيق Sham AI الرسمي على أندرويد لهذه الوظائف.', 'Due to browser security sandboxing, direct flashlight, brightness, Wi-Fi, Bluetooth, calls/SMS, and system contacts cannot be controlled from the web. Use the native Sham AI Android app for those.')}
        </p>
      </div>
    </div>
  );
}
