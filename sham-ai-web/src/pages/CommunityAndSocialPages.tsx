import { useEffect, useState } from 'react';
import { Heart, MessageCircle, Send, Share2, Users } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t, uid } from '../lib/i18n';
import { IDB_KEYS, idbGet, idbSet } from '../lib/idb';
import { formatAiError, generateSimpleText } from '../services/aiService';
import {
  addPostComment,
  createSocialPost,
  listChatMessages,
  listPostComments,
  listShamChats,
  listSocialPosts,
  sendChatMessage,
  togglePostLike,
  type ShamChatDoc,
  type SocialPostDoc,
} from '../services/syncService';

export function SocialFeedPage() {
  const { lang, user, navigate, showToast } = useApp();
  const [posts, setPosts] = useState<SocialPostDoc[]>([]);
  const [text, setText] = useState('');
  const [openComments, setOpenComments] = useState<string | null>(null);
  const [comments, setComments] = useState<{ id: string; authorName: string; text: string }[]>([]);
  const [commentText, setCommentText] = useState('');

  const load = async () => {
    if (!user) return;
    try { setPosts(await listSocialPosts()); } catch { /* ignore */ }
  };

  useEffect(() => { void load(); }, [user]);

  if (!user) {
    return (
      <div className="page-container narrow card" style={{ textAlign: 'center', marginTop: 28 }}>
        <h2>{t(lang, 'المجتمع والمنشورات', 'Social Feed')}</h2>
        <p className="muted">{t(lang, 'سجّل الدخول بحساب Google لمشاهدة ونشر المنشورات المتزامنة مع تطبيق Sham AI.', 'Sign in with Google to view and publish posts synced with Sham AI Android.')}</p>
        <button type="button" className="btn btn-primary" onClick={() => navigate('auth_portal')}>{t(lang, 'تسجيل الدخول', 'Sign In')}</button>
      </div>
    );
  }

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Users size={24} color="var(--emerald)" /> {t(lang, 'المجتمع والمنشورات', 'Social Feed')}</h1>
      <div className="card stack-sm">
        <textarea className="textarea" value={text} onChange={(e) => setText(e.target.value)} placeholder={t(lang, 'شارك فكرة مع مجتمع Sham AI...', 'Share a post with Sham AI community...')} />
        <button type="button" className="btn btn-primary" onClick={async () => {
          if (!text.trim()) return;
          try { await createSocialPost(user, text.trim()); setText(''); await load(); showToast(t(lang, 'تم النشر!', 'Published!')); }
          catch (err) { showToast(err instanceof Error ? err.message : String(err)); }
        }}><Send size={15} /> {t(lang, 'نشر', 'Post')}</button>
      </div>
      {posts.map((p) => (
        <div key={p.id} className="card stack-sm">
          <button type="button" style={{ textAlign: 'start' }} onClick={() => navigate('other_profile', p.authorId)}>
            <strong>{p.authorName}</strong>
            <div className="muted" style={{ fontSize: '0.75rem' }}>{new Date(p.createdAt).toLocaleString()}</div>
          </button>
          <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{p.text}</p>
          <div className="row">
            <button type="button" className="btn btn-ghost btn-sm" onClick={async () => {
              const liked = await togglePostLike(p.id, user.uid).catch(() => false);
              showToast(liked ? '❤️' : t(lang, 'تم إلغاء الإعجاب', 'Unliked'));
            }}><Heart size={15} /> {t(lang, 'إعجاب', 'Like')}</button>
            <button type="button" className="btn btn-ghost btn-sm" onClick={async () => {
              if (openComments === p.id) { setOpenComments(null); return; }
              setOpenComments(p.id);
              setComments(await listPostComments(p.id).catch(() => []));
            }}><MessageCircle size={15} /> {t(lang, 'تعليقات', 'Comments')}</button>
          </div>
          {openComments === p.id && (
            <div className="card-elevated stack-sm">
              {comments.map((c) => <div key={c.id} style={{ fontSize: '0.84rem' }}><strong>{c.authorName}:</strong> {c.text}</div>)}
              <div className="row">
                <input className="input" value={commentText} onChange={(e) => setCommentText(e.target.value)} placeholder={t(lang, 'اكتب تعليقاً...', 'Write a comment...')} />
                <button type="button" className="btn btn-primary btn-sm" onClick={async () => {
                  if (!commentText.trim()) return;
                  await addPostComment(p.id, user, commentText.trim());
                  setCommentText('');
                  setComments(await listPostComments(p.id).catch(() => []));
                }}><Send size={14} /></button>
              </div>
            </div>
          )}
        </div>
      ))}
    </div>
  );
}

export function ShamChatPage() {
  const { lang, user, navigate } = useApp();
  const [chats, setChats] = useState<ShamChatDoc[]>([]);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [msgs, setMsgs] = useState<{ id: string; senderId: string; senderName: string; text: string }[]>([]);
  const [input, setInput] = useState('');

  useEffect(() => {
    if (!user) return;
    void listShamChats(user.uid).then((list) => {
      setChats(list);
      if (list[0]) setActiveId(list[0].id);
    }).catch(() => {});
  }, [user]);

  useEffect(() => {
    if (!activeId) return;
    void listChatMessages(activeId).then(setMsgs).catch(() => {});
  }, [activeId]);

  if (!user) {
    return (
      <div className="page-container narrow card" style={{ textAlign: 'center', marginTop: 28 }}>
        <h2>{t(lang, 'دردشة شام', 'Sham Chat')}</h2>
        <button type="button" className="btn btn-primary" onClick={() => navigate('auth_portal')}>{t(lang, 'تسجيل الدخول', 'Sign In')}</button>
      </div>
    );
  }

  return (
    <div className="page-container stack">
      <h1 className="page-title"><MessageCircle size={24} color="var(--emerald)" /> {t(lang, 'دردشة شام', 'Sham Chat')}</h1>
      <div className="grid-2" style={{ gridTemplateColumns: 'minmax(220px, 300px) 1fr' }}>
        <div className="card stack-sm">
          {chats.length === 0 ? <p className="muted">{t(lang, 'لا توجد محادثات بعد.', 'No chats yet.')}</p> : chats.map((c) => (
            <button key={c.id} type="button" className={`nav-item ${activeId === c.id ? 'active' : ''}`} onClick={() => setActiveId(c.id)}>
              <div><div>{c.title}</div><div className="muted" style={{ fontSize: '0.72rem' }}>{c.lastMessageText.slice(0, 36)}</div></div>
            </button>
          ))}
        </div>
        <div className="card stack" style={{ minHeight: 380 }}>
          <div style={{ flex: 1, overflowY: 'auto' }} className="stack-sm">
            {msgs.map((m) => (
              <div key={m.id} className={`msg-bubble ${m.senderId === user.uid ? 'user' : 'assistant'}`}>
                <div className="muted" style={{ fontSize: '0.7rem' }}>{m.senderName}</div>
                {m.text}
              </div>
            ))}
          </div>
          {activeId && (
            <div className="row">
              <input className="input" value={input} onChange={(e) => setInput(e.target.value)} onKeyDown={async (e) => {
                if (e.key === 'Enter' && input.trim()) {
                  await sendChatMessage(activeId, user, input.trim());
                  setInput('');
                  setMsgs(await listChatMessages(activeId).catch(() => []));
                }
              }} placeholder={t(lang, 'اكتب رسالة...', 'Type a message...')} />
              <button type="button" className="btn btn-primary" onClick={async () => {
                if (!input.trim()) return;
                await sendChatMessage(activeId, user, input.trim());
                setInput('');
                setMsgs(await listChatMessages(activeId).catch(() => []));
              }}><Send size={15} /></button>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

const PLATFORMS = ['Facebook', 'Instagram', 'X (Twitter)', 'YouTube', 'TikTok', 'Snapchat', 'LinkedIn', 'Telegram', 'WhatsApp Business', 'Threads'] as const;

export function SocialHubPage() {
  const { lang, settings, showToast } = useApp();
  const [platform, setPlatform] = useState<string>('Instagram');
  const [topic, setTopic] = useState('');
  const [draft, setDraft] = useState('');
  const [saved, setSaved] = useState<{ id: string; platform: string; text: string; createdAt: number }[]>([]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    void idbGet<typeof saved>(IDB_KEYS.SOCIAL_DRAFTS, []).then(setSaved);
  }, []);

  const generateCaption = async () => {
    if (!topic.trim() || busy) return;
    setBusy(true);
    try {
      const out = await generateSimpleText(`اكتب منشوراً احترافياً لمنصة ${platform} مع هاشتاغات مناسبة حول: ${topic}`, settings.modelTier);
      setDraft(out);
    } catch (err) {
      showToast(formatAiError(err, lang));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Share2 size={24} color="var(--emerald)" /> {t(lang, 'مدير التواصل الاجتماعي (10 منصات)', 'Social Manager (10 Platforms)')}</h1>
      <div className="chip-row">
        {PLATFORMS.map((pl) => <button key={pl} type="button" className={`chip ${platform === pl ? 'active' : ''}`} onClick={() => setPlatform(pl)}>{pl}</button>)}
      </div>
      <div className="card stack">
        <div className="row">
          <input className="input" value={topic} onChange={(e) => setTopic(e.target.value)} placeholder={t(lang, 'فكرة المنشور لتوليد محتوى بالذكاء...', 'Post topic for AI caption...')} />
          <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void generateCaption()}>{busy ? '...' : t(lang, 'توليد', 'Generate')}</button>
        </div>
        <textarea className="textarea" value={draft} onChange={(e) => setDraft(e.target.value)} placeholder={t(lang, 'نص المسودة...', 'Draft content...')} />
        <div className="row-wrap">
          <button type="button" className="btn btn-secondary" onClick={() => {
            if (!draft.trim()) return;
            const next = [{ id: uid('sd'), platform, text: draft, createdAt: Date.now() }, ...saved];
            setSaved(next); void idbSet(IDB_KEYS.SOCIAL_DRAFTS, next); setDraft('');
          }}>{t(lang, 'حفظ كمسودة محلية', 'Save Local Draft')}</button>
          <button type="button" className="btn btn-ghost" onClick={() => { void navigator.clipboard.writeText(draft); showToast(t(lang, 'تم النسخ', 'Copied')); }}>{t(lang, 'نسخ النص', 'Copy')}</button>
        </div>
      </div>
      {saved.map((d) => (
        <div key={d.id} className="card stack-sm">
          <div className="row-between"><span className="badge">{d.platform}</span><span className="muted" style={{ fontSize: '0.75rem' }}>{new Date(d.createdAt).toLocaleString()}</span></div>
          <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{d.text}</p>
        </div>
      ))}
    </div>
  );
}
