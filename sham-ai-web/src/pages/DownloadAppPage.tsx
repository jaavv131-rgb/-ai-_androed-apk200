import { useEffect, useState } from 'react';
import { getDownloadURL, ref, uploadBytesResumable } from 'firebase/storage';
import { CheckCircle2, Download, ShieldAlert, Smartphone, Upload } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { sha256Hex } from '../lib/crypto';
import { formatBytes, t } from '../lib/i18n';
import { triggerDownload } from '../lib/zip';
import { storage } from '../services/firebase';
import { fetchApkReleaseFromCloud, publishApkReleaseToCloud } from '../services/syncService';
import type { ApkReleaseInfo } from '../types';

const FALLBACK_RELEASE: ApkReleaseInfo = {
  appName: 'Sham AI',
  packageName: 'com.aistudio.shamai.vxkqmr',
  versionName: '1.0',
  versionCode: 1,
  fileSizeBytes: 0,
  releaseDate: '2026-12-18',
  sha256: '',
  changelogAr: 'الإصدار الأول الرسمي — بانتظار رفع ملف APK من لوحة المالك.',
  changelogEn: 'Initial release — awaiting signed APK upload from the owner panel.',
  apkUrl: null,
  minAndroidVersion: 'Android 8.0+',
};

export default function DownloadAppPage() {
  const { lang, user, isOwner, showToast } = useApp();
  const [release, setRelease] = useState<ApkReleaseInfo>(FALLBACK_RELEASE);

  // Admin upload fields
  const [verName, setVerName] = useState('1.0');
  const [verCode, setVerCode] = useState(1);
  const [changelogAr, setChangelogAr] = useState('');
  const [changelogEn, setChangelogEn] = useState('');
  const [directUrl, setDirectUrl] = useState('');
  const [apkFile, setApkFile] = useState<File | null>(null);
  const [computedHash, setComputedHash] = useState('');
  const [uploadPct, setUploadPct] = useState<number | null>(null);
  const [publishing, setPublishing] = useState(false);

  useEffect(() => {
    (async () => {
      let localRel: ApkReleaseInfo = FALLBACK_RELEASE;
      try {
        const res = await fetch('/releases/latest.json', { cache: 'no-store' });
        if (res.ok) localRel = { ...FALLBACK_RELEASE, ...((await res.json()) as Partial<ApkReleaseInfo>) };
      } catch {
        // use fallback
      }
      let finalRel = localRel;
      if (user) {
        const cloud = await fetchApkReleaseFromCloud();
        if (cloud && (cloud.versionCode >= localRel.versionCode || cloud.apkUrl)) {
          finalRel = { ...localRel, ...cloud };
        }
      }
      setRelease(finalRel);
      setVerName(finalRel.versionName);
      setVerCode(finalRel.versionCode);
      setChangelogAr(finalRel.changelogAr);
      setChangelogEn(finalRel.changelogEn);
      setDirectUrl(finalRel.apkUrl || '');
      setComputedHash(finalRel.sha256 || '');
    })();
  }, [user]);

  const onPickApk = async (file: File) => {
    setApkFile(file);
    setComputedHash(t(lang, 'جارٍ حساب SHA-256...', 'Computing SHA-256...'));
    const hash = await sha256Hex(await file.arrayBuffer());
    setComputedHash(hash);
  };

  const buildDraftInfo = (url: string | null): ApkReleaseInfo => ({
    appName: 'Sham AI',
    packageName: 'com.aistudio.shamai.vxkqmr',
    versionName: verName.trim() || '1.0',
    versionCode: Math.max(1, Number(verCode) || 1),
    fileSizeBytes: apkFile ? apkFile.size : release.fileSizeBytes,
    releaseDate: new Date().toISOString().slice(0, 10),
    sha256: computedHash.length === 64 ? computedHash : release.sha256,
    changelogAr: changelogAr.trim(),
    changelogEn: changelogEn.trim(),
    apkUrl: url,
    minAndroidVersion: 'Android 8.0+',
  });

  const publishRelease = async () => {
    if (!isOwner || publishing) return;
    setPublishing(true);
    try {
      let url: string | null = directUrl.trim() || null;
      if (apkFile && storage && !url) {
        const storageRef = ref(storage, `releases/sham-ai-v${verName.trim() || '1.0'}.apk`);
        const task = uploadBytesResumable(storageRef, apkFile, { contentType: 'application/vnd.android.package-archive' });
        url = await new Promise<string>((resolve, reject) => {
          task.on(
            'state_changed',
            (snap) => setUploadPct(Math.round((snap.bytesTransferred / snap.totalBytes) * 100)),
            reject,
            async () => resolve(await getDownloadURL(task.snapshot.ref)),
          );
        });
        setUploadPct(null);
      }
      const next = buildDraftInfo(url);
      await publishApkReleaseToCloud(next);
      setRelease(next);
      setDirectUrl(url || '');
      showToast(t(lang, 'تم نشر بيانات الإصدار بنجاح!', 'Release metadata published!'));
    } catch (err) {
      showToast(err instanceof Error ? err.message : String(err));
    } finally {
      setPublishing(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <div className="card-emerald stack" style={{ padding: 26, textAlign: 'center' }}>
        <img src="/assets/sham-logo.jpg" alt="Sham AI Android" style={{ width: 88, height: 88, borderRadius: 24, margin: '0 auto', border: '2px solid var(--emerald)' }} />
        <h1 style={{ margin: 0 }}>{t(lang, 'تحميل تطبيق Sham AI', 'Download Sham AI App')}</h1>
        <p className="muted" style={{ margin: 0 }}>
          {t(lang, 'النسخة الأصلية الكاملة لأجهزة أندرويد — ترتبط تلقائياً بحسابك على الويب.', 'Official native Android release — automatically syncs with your web account.')}
        </p>

        <div className="grid-4" style={{ marginTop: 10 }}>
          <div className="card-elevated"><div className="muted" style={{ fontSize: '0.74rem' }}>{t(lang, 'الإصدار', 'Version')}</div><strong>v{release.versionName} ({release.versionCode})</strong></div>
          <div className="card-elevated"><div className="muted" style={{ fontSize: '0.74rem' }}>{t(lang, 'الحجم', 'File Size')}</div><strong>{release.fileSizeBytes > 0 ? formatBytes(release.fileSizeBytes) : t(lang, 'غير مرفوع بعد', 'Pending')}</strong></div>
          <div className="card-elevated"><div className="muted" style={{ fontSize: '0.74rem' }}>{t(lang, 'التاريخ', 'Release Date')}</div><strong>{release.releaseDate}</strong></div>
          <div className="card-elevated"><div className="muted" style={{ fontSize: '0.74rem' }}>{t(lang, 'النظام', 'OS')}</div><strong>{release.minAndroidVersion || 'Android 8.0+'}</strong></div>
        </div>

        {release.apkUrl ? (
          <a className="btn btn-primary" style={{ margin: '12px auto 0', minWidth: 260 }} href={release.apkUrl} download={`ShamAI-v${release.versionName}.apk`}>
            <Download size={18} /> {t(lang, `تحميل APK (v${release.versionName})`, `Download APK (v${release.versionName})`)}
          </a>
        ) : (
          <div className="stack-sm" style={{ marginTop: 12 }}>
            <button type="button" className="btn btn-secondary" disabled style={{ margin: '0 auto', minWidth: 260 }}>
              <Smartphone size={18} /> {t(lang, 'ملف APK غير مرفوع بعد', 'APK Not Uploaded Yet')}
            </button>
            <p className="muted" style={{ fontSize: '0.82rem', margin: 0 }}>
              {t(lang, 'لا نضع أي ملفات APK وهمية. سيظهر رابط التحميل المباشر هنا فور قيام مالك المنصة برفع النسخة الرسمية الموقّعة.', 'No placeholder APK is shipped. The download activates once the Platform Owner uploads the signed APK.')}
            </p>
          </div>
        )}

        {release.sha256 && (
          <div className="mono muted" style={{ fontSize: '0.7rem', wordBreak: 'break-all', marginTop: 6 }}>
            SHA-256: {release.sha256}
          </div>
        )}
      </div>

      <div className="card stack-sm">
        <h3 className="section-title"><CheckCircle2 size={18} color="var(--emerald)" /> {t(lang, 'ملاحظات الإصدار', 'Changelog')}</h3>
        <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{lang === 'en' ? release.changelogEn : release.changelogAr}</p>
      </div>

      <div className="card stack-sm">
        <h3 className="section-title"><ShieldAlert size={18} color="var(--warning)" /> {t(lang, 'ملاحظة هامة وخطوات التثبيت', 'Important Note & Install Steps')}</h3>
        <p className="muted" style={{ margin: 0, fontSize: '0.86rem' }}>
          {t(
            lang,
            'ملفات APK تُثبّت على هواتف أندرويد فقط ولا تعمل داخل المتصفح. 1) نزّل ملف APK على هاتفك الأندرويد. 2) افتح الملف واسمح بالتثبيت من هذا المصدر عند الطلب. 3) سجّل دخولك بنفس حساب Google لمزامنة جميع بياناتك تلقائياً.',
            'APK files install on Android devices only and cannot run inside a browser. 1) Download the APK on Android. 2) Open it and allow install from this source if prompted. 3) Sign in with the same Google account to sync automatically.',
          )}
        </p>
      </div>

      {isOwner && (
        <div className="card stack">
          <h3 className="section-title"><Upload size={18} color="var(--emerald)" /> {t(lang, 'لوحة المالك: رفع ونشر إصدار APK جديد', 'Owner Panel: Upload & Publish APK')}</h3>
          <div className="grid-2">
            <div><label className="field-label">versionName</label><input className="input" value={verName} onChange={(e) => setVerName(e.target.value)} /></div>
            <div><label className="field-label">versionCode</label><input className="input" type="number" value={verCode} onChange={(e) => setVerCode(+e.target.value)} /></div>
          </div>
          <div>
            <label className="field-label">{t(lang, 'اختر ملف .apk لحساب SHA-256 والحجم والرفع إلى Firebase Storage', 'Select .apk file (computes SHA-256 & size)')}</label>
            <input type="file" accept=".apk,application/vnd.android.package-archive" onChange={(e) => { const f = e.target.files?.[0]; if (f) void onPickApk(f); }} />
          </div>
          <div>
            <label className="field-label">{t(lang, 'أو الصق رابط HTTPS مباشر لملف APK (اختياري)', 'Or paste direct HTTPS APK URL (optional)')}</label>
            <input className="input" dir="ltr" value={directUrl} onChange={(e) => setDirectUrl(e.target.value)} placeholder="https://..." />
          </div>
          {computedHash && <div className="mono muted" style={{ fontSize: '0.72rem', wordBreak: 'break-all' }}>SHA-256: {computedHash}</div>}
          <textarea className="textarea" placeholder="التغييرات بالعربية..." value={changelogAr} onChange={(e) => setChangelogAr(e.target.value)} />
          <textarea className="textarea" placeholder="Changelog in English..." value={changelogEn} onChange={(e) => setChangelogEn(e.target.value)} />
          {uploadPct !== null && <div className="progress-track"><div className="progress-fill" style={{ width: `${uploadPct}%` }} /></div>}
          <div className="row-wrap">
            <button type="button" className="btn btn-primary" disabled={publishing} onClick={() => void publishRelease()}>
              {publishing ? t(lang, 'جارٍ النشر...', 'Publishing...') : t(lang, 'نشر إلى platform_settings/global', 'Publish to Firestore')}
            </button>
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => triggerDownload(new Blob([JSON.stringify(buildDraftInfo(directUrl.trim() || null), null, 2)], { type: 'application/json' }), 'latest.json')}
            >
              <Download size={15} /> {t(lang, 'تنزيل latest.json للاستضافة الثابتة', 'Download latest.json')}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
