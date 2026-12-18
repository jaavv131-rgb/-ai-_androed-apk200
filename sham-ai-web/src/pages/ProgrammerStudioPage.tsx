import { useEffect, useMemo, useState } from 'react';
import {
  Bug,
  Code2,
  Download,
  FilePlus2,
  FolderArchive,
  Monitor,
  RefreshCw,
  Send,
  Smartphone,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { CODING_TEMPLATES, bundleProjectToHtml } from '../lib/codingTemplates';
import { t, uid } from '../lib/i18n';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { createZipBlob, triggerDownload } from '../lib/zip';
import { formatAiError, generateSimpleText } from '../services/aiService';
import { saveProjectIndex } from '../services/syncService';
import type { CodingFile, CodingProject } from '../types';

function makeProjectFromTemplate(tplId: string): CodingProject {
  const tpl = CODING_TEMPLATES.find((x) => x.id === tplId) ?? CODING_TEMPLATES[0];
  const now = Date.now();
  return {
    id: uid('code'),
    name: tpl.titleAr,
    description: tpl.descAr,
    template: tpl.id,
    files: tpl.files.map((f) => ({ ...f })),
    chat: [
      {
        id: uid('cc'),
        role: 'assistant',
        content: `تم إنشاء مشروع «${tpl.titleAr}». اطلب مني أي تعديل أو إضافة بالعربية أو الإنجليزية وسأبنيه في الخلفية وأحدّث المعاينة الحية فوراً!`,
        createdAt: now,
      },
    ],
    createdAt: now,
    updatedAt: now,
  };
}

function parseAiFiles(raw: string): CodingFile[] {
  const files: CodingFile[] = [];
  const regex = /```(?:file:)?([^\n`]*\.[a-zA-Z0-9]+)\n([\s\S]*?)```/g;
  let m: RegExpExecArray | null;
  while ((m = regex.exec(raw)) !== null) {
    const path = m[1].trim().replace(/^file:/i, '');
    const content = m[2];
    const ext = path.split('.').pop()?.toLowerCase() ?? 'txt';
    files.push({ path, language: ext === 'js' ? 'javascript' : ext, content });
  }
  if (files.length > 0) return files;
  // Try JSON array fallback
  const jsonMatch = raw.match(/\[[\s\S]*\{[\s\S]*"path"[\s\S]*\}[\s\S]*\]/);
  if (jsonMatch) {
    try {
      const arr = JSON.parse(jsonMatch[0]) as { path?: string; content?: string }[];
      return arr
        .filter((x) => x.path && typeof x.content === 'string')
        .map((x) => ({
          path: String(x.path),
          language: String(x.path).split('.').pop() || 'txt',
          content: String(x.content),
        }));
    } catch {
      return [];
    }
  }
  return [];
}

export default function ProgrammerStudioPage() {
  const { lang, settings, user, showToast } = useApp();
  const [projects, setProjects] = useState<CodingProject[]>([]);
  const [activeId, setActiveId] = useState<string>('');
  const [devMode, setDevMode] = useState(false);
  const [activeFilePath, setActiveFilePath] = useState('index.html');
  const [viewport, setViewport] = useState<'desktop' | 'mobile'>('desktop');
  const [reloadKey, setReloadKey] = useState(0);
  const [prompt, setPrompt] = useState('');
  const [busy, setBusy] = useState(false);
  const [previewErrors, setPreviewErrors] = useState<string[]>([]);
  const [newFileName, setNewFileName] = useState('');

  useEffect(() => {
    void idbGet<CodingProject[]>(IDB_KEYS.CODING_PROJECTS, []).then((list) => {
      if (list.length > 0) {
        setProjects(list);
        setActiveId(list[0].id);
        setActiveFilePath(list[0].files[0]?.path || 'index.html');
      } else {
        const starter = makeProjectFromTemplate('portfolio');
        setProjects([starter]);
        setActiveId(starter.id);
        void idbSet(IDB_KEYS.CODING_PROJECTS, [starter]);
      }
    });
  }, []);

  useEffect(() => {
    const onMsg = (ev: MessageEvent) => {
      if (ev.data && typeof ev.data === 'object' && ev.data.type === 'sham_preview_err') {
        setPreviewErrors((p) => [...p.slice(-5), String(ev.data.msg)]);
      }
    };
    window.addEventListener('message', onMsg);
    return () => window.removeEventListener('message', onMsg);
  }, []);

  const project = useMemo(() => projects.find((p) => p.id === activeId) ?? projects[0] ?? null, [projects, activeId]);

  const updateProject = (next: CodingProject) => {
    setProjects((prev) => {
      const updated = prev.map((p) => (p.id === next.id ? next : p));
      void idbSet(IDB_KEYS.CODING_PROJECTS, updated);
      return updated;
    });
    if (user && navigator.onLine) {
      void saveProjectIndex(user.uid, next.id, next.name, 'coding');
    }
  };

  const srcDoc = useMemo(() => (project ? bundleProjectToHtml(project.files) : ''), [project]);
  const activeFile = project?.files.find((f) => f.path === activeFilePath) ?? project?.files[0] ?? null;

  const runAiBuild = async (instruction: string, label?: string) => {
    if (!project || !instruction.trim() || busy) return;
    setBusy(true);
    setPreviewErrors([]);
    const userTurn = { id: uid('cc'), role: 'user' as const, content: label || instruction, createdAt: Date.now() };
    const working: CodingProject = { ...project, chat: [...project.chat, userTurn], updatedAt: Date.now() };
    updateProject(working);
    setPrompt('');

    try {
      const contextFiles = project.files.map((f) => `--- ${f.path} ---\n${f.content}`).join('\n\n');
      const sys =
        'أنت مهندس برمجيات خبير داخل استوديو مبرمج Sham AI. أرجع الملفات المعدّلة أو الجديدة باستخدام كتل كود بالصيغة:\n```file:index.html\n...\n```\nأضف شرحاً مختصراً جداً بالعربية لما تم بناؤه أو إصلاحه. استخدم HTML/CSS/JS نقي بدون مكتبات غير مثبتة.';
      const raw = await generateSimpleText(
        `المشروع الحالي (${project.name}):\n${contextFiles}\n\n${previewErrors.length ? `أخطاء المعاينة:\n${previewErrors.join('\n')}\n\n` : ''}الطلب:\n${instruction}`,
        settings.modelTier === 'SHAM' ? 'SHAM_PRO' : settings.modelTier,
        sys,
      );
      const parsed = parseAiFiles(raw);
      let nextFiles = [...project.files];
      for (const nf of parsed) {
        const idx = nextFiles.findIndex((f) => f.path === nf.path);
        if (idx >= 0) nextFiles[idx] = nf;
        else nextFiles.push(nf);
      }
      const summary = parsed.length > 0
        ? t(lang, `تم تحديث ${parsed.length} ملف(ات) في الخلفية: ${parsed.map((f) => f.path).join('، ')}. تم تحديث المعاينة الحية!`, `Updated ${parsed.length} file(s): ${parsed.map((f) => f.path).join(', ')}. Live preview refreshed!`)
        : raw.slice(0, 1800);
      updateProject({
        ...working,
        files: nextFiles,
        updatedAt: Date.now(),
        chat: [...working.chat, { id: uid('cc'), role: 'assistant', content: summary, createdAt: Date.now() }],
      });
      setReloadKey((k) => k + 1);
    } catch (err) {
      updateProject({
        ...working,
        chat: [...working.chat, { id: uid('cc'), role: 'assistant', content: `⚠️ ${formatAiError(err, lang)}`, createdAt: Date.now() }],
      });
    } finally {
      setBusy(false);
    }
  };

  const addNewProject = (tplId: string) => {
    const np = makeProjectFromTemplate(tplId);
    const updated = [np, ...projects];
    setProjects(updated);
    setActiveId(np.id);
    setActiveFilePath(np.files[0]?.path || 'index.html');
    void idbSet(IDB_KEYS.CODING_PROJECTS, updated);
  };

  const deleteCurrentProject = () => {
    if (!project || projects.length <= 1) return;
    const updated = projects.filter((p) => p.id !== project.id);
    setProjects(updated);
    setActiveId(updated[0].id);
    void idbSet(IDB_KEYS.CODING_PROJECTS, updated);
  };

  if (!project) return null;

  return (
    <div className="studio-shell">
      <div className="studio-toolbar">
        <div className="row" style={{ flexWrap: 'wrap' }}>
          <Code2 size={20} color="var(--emerald)" />
          <select className="select" style={{ width: 'auto', minWidth: 160 }} value={project.id} onChange={(e) => setActiveId(e.target.value)}>
            {projects.map((p) => (
              <option key={p.id} value={p.id}>{p.name}</option>
            ))}
          </select>
          <select
            className="select"
            style={{ width: 'auto' }}
            defaultValue=""
            onChange={(e) => { if (e.target.value) { addNewProject(e.target.value); e.target.value = ''; } }}
          >
            <option value="">{t(lang, '+ قالب جديد', '+ New Template')}</option>
            {CODING_TEMPLATES.map((tpl) => (
              <option key={tpl.id} value={tpl.id}>{lang === 'en' ? tpl.titleEn : tpl.titleAr}</option>
            ))}
          </select>
        </div>

        <div className="row-wrap">
          <button type="button" className={`btn btn-sm ${devMode ? 'btn-primary' : 'btn-secondary'}`} onClick={() => setDevMode((d) => !d)}>
            <Code2 size={14} /> {devMode ? t(lang, 'إخفاء الكود (وضع المحادثة)', 'Hide Code (Chat Mode)') : t(lang, 'وضع المطور (الأكواد)', 'Developer Mode')}
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={busy}
            onClick={() => void runAiBuild('افحص المشروع بالكامل واكتشف أي أخطاء برمجية أو مشاكل تصميم وأصلحها فوراً.', t(lang, 'تحليل وإصلاح الأخطاء تلقائياً', 'Analyze & auto-fix errors'))}
          >
            <Bug size={14} /> {t(lang, 'فحص وإصلاح', 'Fix Errors')}
          </button>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => triggerDownload(new Blob([srcDoc], { type: 'text/html;charset=utf-8' }), `${project.name}.html`)}
          >
            <Download size={14} /> HTML
          </button>
          <button
            type="button"
            className="btn btn-primary btn-sm"
            onClick={() => {
              const blob = createZipBlob(project.files.map((f) => ({ name: f.path, content: f.content })));
              triggerDownload(blob, `${project.name}.zip`);
              showToast(t(lang, 'تم تنزيل المشروع بصيغة ZIP.', 'Project downloaded as ZIP.'));
            }}
          >
            <FolderArchive size={14} /> ZIP
          </button>
          {projects.length > 1 && (
            <button type="button" className="btn btn-danger btn-sm" aria-label="Delete project" onClick={deleteCurrentProject}>
              <Trash2 size={14} />
            </button>
          )}
        </div>
      </div>

      <div className={`studio-split ${devMode ? 'three' : ''}`}>
        {devMode && (
          <div className="studio-pane" style={{ padding: 10, background: 'var(--bg-surface)' }}>
            <strong style={{ fontSize: '0.84rem', marginBottom: 8 }}>{t(lang, 'ملفات المشروع', 'Project Files')}</strong>
            <div className="stack-sm" style={{ flex: 1 }}>
              {project.files.map((f) => (
                <button
                  key={f.path}
                  type="button"
                  className={`nav-item ${activeFile?.path === f.path ? 'active' : ''}`}
                  style={{ minHeight: 36, fontSize: '0.82rem' }}
                  onClick={() => setActiveFilePath(f.path)}
                >
                  {f.path}
                </button>
              ))}
            </div>
            <div className="row" style={{ marginTop: 8 }}>
              <input className="input" style={{ padding: '6px 8px', fontSize: '0.8rem' }} placeholder="utils.js" value={newFileName} onChange={(e) => setNewFileName(e.target.value)} />
              <button
                type="button"
                className="icon-btn"
                aria-label="Add file"
                onClick={() => {
                  const p = newFileName.trim();
                  if (!p || project.files.some((x) => x.path === p)) return;
                  updateProject({ ...project, files: [...project.files, { path: p, language: p.split('.').pop() || 'txt', content: '' }] });
                  setActiveFilePath(p);
                  setNewFileName('');
                }}
              >
                <FilePlus2 size={16} />
              </button>
            </div>
          </div>
        )}

        {/* Left / Center Pane: Chat-first OR Code Editor */}
        <div className="studio-pane" style={{ padding: 12 }}>
          {devMode && activeFile ? (
            <div className="stack-sm" style={{ height: '100%' }}>
              <div className="row-between">
                <strong className="mono" style={{ fontSize: '0.84rem' }}>{activeFile.path}</strong>
                {project.files.length > 1 && (
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => {
                      const rest = project.files.filter((x) => x.path !== activeFile.path);
                      updateProject({ ...project, files: rest });
                      setActiveFilePath(rest[0].path);
                    }}
                  >
                    <Trash2 size={13} />
                  </button>
                )}
              </div>
              <textarea
                dir="ltr"
                className="textarea mono"
                style={{ flex: 1, minHeight: 280, fontSize: '0.82rem', lineHeight: 1.5 }}
                value={activeFile.content}
                onChange={(e) => {
                  const val = e.target.value;
                  updateProject({
                    ...project,
                    updatedAt: Date.now(),
                    files: project.files.map((f) => (f.path === activeFile.path ? { ...f, content: val } : f)),
                  });
                }}
              />
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
              <div className="row" style={{ marginBottom: 8 }}>
                <Sparkles size={16} color="var(--emerald)" />
                <strong style={{ fontSize: '0.9rem' }}>{t(lang, 'ابنِ مشروعك بالمحادثة (الكود في الخلفية)', 'Build via Chat (Code stays in background)')}</strong>
              </div>
              <div style={{ flex: 1, overflowY: 'auto' }} className="stack-sm">
                {project.chat.map((turn) => (
                  <div key={turn.id} className={`msg-bubble ${turn.role}`} style={{ maxWidth: '94%', fontSize: '0.88rem' }}>
                    {turn.content}
                  </div>
                ))}
              </div>
              <div className="row" style={{ marginTop: 10 }}>
                <input
                  className="input"
                  value={prompt}
                  onChange={(e) => setPrompt(e.target.value)}
                  onKeyDown={(e) => { if (e.key === 'Enter') void runAiBuild(prompt); }}
                  placeholder={t(lang, 'صف ما تريد بناءه أو تعديله (مثال: أضف زر وضع ليلي وألوان نيون)...', 'Describe what to build or modify...')}
                />
                <button type="button" className="btn btn-primary" disabled={busy || !prompt.trim()} onClick={() => void runAiBuild(prompt)}>
                  <Send size={15} />
                </button>
              </div>
            </div>
          )}
        </div>

        {/* Right Pane: Live Sandboxed Preview */}
        <div className="studio-pane" style={{ background: '#03060c' }}>
          <div className="row-between" style={{ padding: '6px 10px', borderBottom: '1px solid var(--border-subtle)', background: 'var(--bg-surface)' }}>
            <strong style={{ fontSize: '0.82rem' }}>{t(lang, 'المعاينة الحية', 'Live Preview')}</strong>
            <div className="row" style={{ gap: 4 }}>
              <button type="button" className={`icon-btn ${viewport === 'desktop' ? 'active' : ''}`} aria-label="Desktop view" onClick={() => setViewport('desktop')}>
                <Monitor size={16} color={viewport === 'desktop' ? 'var(--emerald)' : undefined} />
              </button>
              <button type="button" className={`icon-btn ${viewport === 'mobile' ? 'active' : ''}`} aria-label="Mobile view" onClick={() => setViewport('mobile')}>
                <Smartphone size={16} color={viewport === 'mobile' ? 'var(--emerald)' : undefined} />
              </button>
              <button type="button" className="icon-btn" aria-label="Reload preview" onClick={() => { setPreviewErrors([]); setReloadKey((k) => k + 1); }}>
                <RefreshCw size={16} />
              </button>
            </div>
          </div>
          {previewErrors.length > 0 && (
            <div className="status-banner" style={{ fontSize: '0.75rem', justifyContent: 'flex-start' }}>
              ⚠️ {previewErrors[previewErrors.length - 1]}
            </div>
          )}
          <div style={{ flex: 1, display: 'flex', justifyContent: 'center', alignItems: 'stretch', padding: viewport === 'mobile' ? 12 : 0 }}>
            <iframe
              key={reloadKey}
              title="Sham Programmer Preview"
              sandbox="allow-scripts allow-forms allow-modals"
              srcDoc={srcDoc}
              style={{
                width: viewport === 'mobile' ? 375 : '100%',
                maxWidth: '100%',
                height: '100%',
                border: viewport === 'mobile' ? '2px solid var(--border-strong)' : 'none',
                borderRadius: viewport === 'mobile' ? 18 : 0,
                background: '#fff',
              }}
            />
          </div>
        </div>
      </div>
    </div>
  );
}
