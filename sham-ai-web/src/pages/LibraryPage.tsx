import { useMemo, useState } from 'react';
import { BookOpen, Download, MessageSquare, Search, Trash2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t } from '../lib/i18n';
import { triggerDownload } from '../lib/zip';

export default function LibraryPage() {
  const { lang, conversations, setActiveConvId, deleteConversation, navigate } = useApp();
  const [query, setQuery] = useState('');

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return conversations;
    return conversations.filter(
      (c) => c.title.toLowerCase().includes(q) || c.messages.some((m) => m.content.toLowerCase().includes(q)),
    );
  }, [conversations, query]);

  return (
    <div className="page-container narrow stack">
      <div className="page-header">
        <div>
          <h1 className="page-title"><BookOpen size={24} color="var(--emerald)" /> {t(lang, 'مكتبة المحادثات', 'Conversations Library')}</h1>
          <p className="page-subtitle">{t(lang, `${conversations.length} محادثة محفوظة ومتزامنة`, `${conversations.length} saved & synced conversations`)}</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={() => { setActiveConvId(null); navigate('home'); }}>
          <MessageSquare size={16} /> {t(lang, 'محادثة جديدة', 'New Chat')}
        </button>
      </div>

      <div style={{ position: 'relative' }}>
        <Search size={16} style={{ position: 'absolute', insetInlineStart: 12, top: 14, color: 'var(--text-muted)' }} />
        <input className="input" style={{ paddingInlineStart: 38 }} placeholder={t(lang, 'ابحث في المحادثات...', 'Search conversations...')} value={query} onChange={(e) => setQuery(e.target.value)} />
      </div>

      {filtered.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 36 }}>
          <p className="muted">{t(lang, 'لا توجد محادثات مطابقة بعد.', 'No matching conversations yet.')}</p>
        </div>
      ) : (
        <div className="stack-sm">
          {filtered.map((c) => (
            <div key={c.id} className="card row-between" style={{ flexWrap: 'wrap' }}>
              <button
                type="button"
                style={{ textAlign: 'start', flex: 1, minWidth: 200 }}
                onClick={() => { setActiveConvId(c.id); navigate('home'); }}
              >
                <div style={{ fontWeight: 700, color: 'var(--text-bright)' }}>{c.title}</div>
                <div className="muted" style={{ fontSize: '0.78rem' }}>
                  {c.messages.length} {t(lang, 'رسالة', 'messages')} • {c.modelTier} • {new Date(c.updatedAt).toLocaleString()}
                </div>
              </button>
              <div className="row">
                <button
                  type="button"
                  className="icon-btn"
                  aria-label="Export conversation"
                  onClick={() => {
                    const md = `# ${c.title}\n\n` + c.messages.map((m) => `### ${m.role}\n${m.content}`).join('\n\n');
                    triggerDownload(new Blob([md], { type: 'text/markdown;charset=utf-8' }), `${c.id}.md`);
                  }}
                >
                  <Download size={17} />
                </button>
                <button type="button" className="icon-btn" aria-label="Delete conversation" onClick={() => deleteConversation(c.id)}>
                  <Trash2 size={17} color="#fca5a5" />
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
