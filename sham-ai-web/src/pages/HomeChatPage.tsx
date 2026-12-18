import { useEffect, useMemo, useRef, useState } from 'react';
import {
  Copy,
  Globe,
  Paperclip,
  Plus,
  RefreshCw,
  Send,
  Sparkles,
  Square,
  Volume2,
  X,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { MODEL_TIERS, t, uid } from '../lib/i18n';
import { extractMemoryCandidate, formatAiError, streamChatReply } from '../services/aiService';
import type { ChatAttachment, ChatMessage, Conversation, ModelTierKey } from '../types';

async function readAttachmentFile(file: File): Promise<ChatAttachment> {
  const base: ChatAttachment = {
    id: uid('att'),
    name: file.name,
    mimeType: file.type || 'application/octet-stream',
    size: file.size,
  };
  if (file.type.startsWith('image/')) {
    const dataUrl = await new Promise<string>((res) => {
      const r = new FileReader();
      r.onload = () => res(String(r.result || ''));
      r.readAsDataURL(file);
    });
    return { ...base, dataUrl };
  }
  const textContent = await file.text().catch(() => '');
  return { ...base, textContent: textContent.slice(0, 28_000) };
}

async function fetchQuickWebContext(query: string): Promise<string> {
  try {
    const url = `https://ar.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(query.slice(0, 100))}`;
    const res = await fetch(url);
    if (!res.ok) return '';
    const data = (await res.json()) as { title?: string; extract?: string };
    return data.extract ? `[ملخص ويب سريع - ${data.title}]: ${data.extract}` : '';
  } catch {
    return '';
  }
}

export default function HomeChatPage() {
  const {
    lang,
    settings,
    updateSettings,
    conversations,
    activeConvId,
    setActiveConvId,
    saveConversation,
    memoryItems,
    addMemory,
    navigate,
    showToast,
  } = useApp();

  const [input, setInput] = useState('');
  const [attachments, setAttachments] = useState<ChatAttachment[]>([]);
  const [webSearch, setWebSearch] = useState(settings.webSearchDefault);
  const [streaming, setStreaming] = useState(false);
  const abortRef = useRef<AbortController | null>(null);
  const listRef = useRef<HTMLDivElement | null>(null);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const activeConv = useMemo(
    () => conversations.find((c) => c.id === activeConvId) ?? null,
    [conversations, activeConvId],
  );

  useEffect(() => {
    listRef.current?.scrollTo({ top: listRef.current.scrollHeight, behavior: 'smooth' });
  }, [activeConv?.messages.length, streaming]);

  const startNew = () => {
    abortRef.current?.abort();
    setStreaming(false);
    setActiveConvId(null);
    setInput('');
    setAttachments([]);
  };

  const sendPrompt = async (overrideText?: string) => {
    const text = (overrideText ?? input).trim();
    if ((!text && attachments.length === 0) || streaming) return;

    if (settings.autoMemoryCapture && text) {
      const mem = extractMemoryCandidate(text);
      if (mem) {
        addMemory(mem, 'preference', 'auto');
        showToast(t(lang, 'تم الحفظ في ذاكرة Sham AI الموحدة.', 'Saved to unified Sham AI memory.'));
      }
    }

    const now = Date.now();
    const userMsg: ChatMessage = {
      id: uid('m'),
      role: 'user',
      content: text || t(lang, 'تحليل المرفقات', 'Analyze attachments'),
      createdAt: now,
      attachments: attachments.length ? attachments : undefined,
    };

    const baseConv: Conversation = activeConv
      ? { ...activeConv }
      : {
          id: uid('conv'),
          title: (text || attachments[0]?.name || 'محادثة جديدة').slice(0, 60),
          modelTier: settings.modelTier,
          createdAt: now,
          updatedAt: now,
          messages: [],
        };

    const aiMsgId = uid('m');
    const placeholder: ChatMessage = {
      id: aiMsgId,
      role: 'assistant',
      content: '…',
      createdAt: now + 1,
    };

    const updatedConv: Conversation = {
      ...baseConv,
      updatedAt: now,
      messages: [...baseConv.messages, userMsg, placeholder],
    };
    setActiveConvId(updatedConv.id);
    saveConversation(updatedConv);
    setInput('');
    const sentAttachments = [...attachments];
    setAttachments([]);
    setStreaming(true);

    const ac = new AbortController();
    abortRef.current = ac;

    try {
      let extra = '';
      if (webSearch && text) {
        const snippet = await fetchQuickWebContext(text);
        if (snippet) extra = snippet;
      }
      const result = await streamChatReply({
        tier: settings.modelTier,
        history: baseConv.messages,
        userText: userMsg.content,
        attachments: sentAttachments,
        memory: memoryItems,
        dialect: settings.dialect,
        systemExtra: extra,
        signal: ac.signal,
        onChunk: (_d, full) => {
          saveConversation({
            ...updatedConv,
            updatedAt: Date.now(),
            messages: updatedConv.messages.map((m) => (m.id === aiMsgId ? { ...m, content: full } : m)),
          });
        },
      });
      saveConversation({
        ...updatedConv,
        updatedAt: Date.now(),
        messages: updatedConv.messages.map((m) =>
          m.id === aiMsgId ? { ...m, content: result.text || '…', modelUsed: result.modelUsed } : m,
        ),
      });
    } catch (err) {
      if (!ac.signal.aborted) {
        const msg = formatAiError(err, lang);
        saveConversation({
          ...updatedConv,
          updatedAt: Date.now(),
          messages: updatedConv.messages.map((m) => (m.id === aiMsgId ? { ...m, content: `⚠️ ${msg}` } : m)),
        });
      }
    } finally {
      setStreaming(false);
    }
  };

  const speakText = (txt: string) => {
    if (!('speechSynthesis' in window)) return;
    window.speechSynthesis.cancel();
    const u = new SpeechSynthesisUtterance(txt.slice(0, 1200));
    u.lang = /[\u0600-\u06FF]/.test(txt) ? 'ar-SA' : 'en-US';
    window.speechSynthesis.speak(u);
  };

  return (
    <div className="chat-layout">
      <div className="chat-topbar">
        <div className="chip-row" style={{ flex: 1 }}>
          {(Object.keys(MODEL_TIERS) as ModelTierKey[]).map((key) => {
            const info = MODEL_TIERS[key];
            return (
              <button
                key={key}
                type="button"
                className={`chip ${settings.modelTier === key ? 'active' : ''}`}
                onClick={() => updateSettings({ modelTier: key })}
                title={lang === 'en' ? info.descEn : info.descAr}
              >
                <Sparkles size={13} />
                {lang === 'en' ? info.labelEn : info.labelAr}
              </button>
            );
          })}
        </div>
        <button type="button" className="btn btn-secondary btn-sm" onClick={startNew}>
          <Plus size={15} /> {t(lang, 'محادثة جديدة', 'New Chat')}
        </button>
      </div>

      <div ref={listRef} className="chat-messages">
        {!activeConv ? (
          <div style={{ margin: 'auto', textAlign: 'center', maxWidth: 560, padding: '24px 8px' }} className="stack">
            <img
              src="/assets/sham-logo.jpg"
              alt="Sham AI"
              style={{ width: 82, height: 82, borderRadius: 24, margin: '0 auto', border: '2px solid var(--emerald)', boxShadow: '0 0 28px rgba(0,230,118,0.28)' }}
            />
            <h1 style={{ margin: 0, fontSize: '1.65rem', color: 'var(--text-bright)' }}>
              {t(lang, 'أهلاً بك في Sham AI', 'Welcome to Sham AI')}
            </h1>
            <p className="muted" style={{ margin: 0 }}>
              {t(
                lang,
                'مساعدك الذكي المتكامل للويب — يدعم العربية واللهجة السورية والإنجليزية، وتحليل الصور والملفات، والذاكرة الموحدة مع تطبيق أندرويد.',
                'Your integrated AI web platform — supports Arabic, Syrian dialect & English, vision/files, and unified memory with Android.',
              )}
            </p>
            <div className="chip-wrap" style={{ justifyContent: 'center', marginTop: 6 }}>
              {[
                { ar: 'افتح استوديو المونتاج', en: 'Open Montage Studio', action: () => navigate('video_editor') },
                { ar: 'افتح استوديو المبرمج', en: 'Open Programmer Studio', action: () => navigate('coding_lab') },
                { ar: 'ولّد صورة ذكية', en: 'Generate AI Image', action: () => navigate('media_studio') },
                { ar: 'تذكر أني أفضل الشرح المختصر', en: 'Remember I prefer concise answers', action: () => setInput(t(lang, 'تذكر أني أفضل الشرح المختصر', 'Remember that I prefer concise answers')) },
                { ar: 'خطة لتعلم البرمجة في شهر', en: '1-month coding plan', action: () => void sendPrompt(t(lang, 'اكتب لي خطة عملية لتعلم تطوير الويب في شهر', 'Write a practical 1-month plan to learn web dev')) },
              ].map((s, i) => (
                <button key={i} type="button" className="chip" onClick={s.action}>
                  {lang === 'en' ? s.en : s.ar}
                </button>
              ))}
            </div>
            <p className="muted" style={{ fontSize: '0.75rem', marginTop: 8 }}>
              {t(lang, 'ملاحظة: الذكاء الاصطناعي يعمل عبر الإنترنت فقط في نسخة الويب.', 'Note: AI models run online only in the web version.')}
            </p>
          </div>
        ) : (
          activeConv.messages.map((m) => (
            <div key={m.id} className={`msg-bubble ${m.role}`}>
              {m.attachments && m.attachments.length > 0 && (
                <div className="row-wrap" style={{ marginBottom: 8 }}>
                  {m.attachments.map((att) =>
                    att.dataUrl ? (
                      <img key={att.id} src={att.dataUrl} alt={att.name} style={{ maxWidth: 200, maxHeight: 160, borderRadius: 10 }} />
                    ) : (
                      <span key={att.id} className="badge muted">{att.name}</span>
                    ),
                  )}
                </div>
              )}
              <div>{m.content}</div>
              {m.role === 'assistant' && m.content !== '…' && (
                <div className="msg-actions">
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => {
                      void navigator.clipboard.writeText(m.content);
                      showToast(t(lang, 'تم النسخ', 'Copied'));
                    }}
                  >
                    <Copy size={13} />
                  </button>
                  <button type="button" className="btn btn-ghost btn-sm" onClick={() => speakText(m.content)}>
                    <Volume2 size={13} />
                  </button>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => {
                      const prevUser = [...activeConv.messages].reverse().find((x) => x.role === 'user');
                      if (prevUser) void sendPrompt(prevUser.content);
                    }}
                  >
                    <RefreshCw size={13} />
                  </button>
                  {m.modelUsed && <span className="muted" style={{ fontSize: '0.68rem', alignSelf: 'center', marginInlineStart: 'auto' }}>{m.modelUsed}</span>}
                </div>
              )}
            </div>
          ))
        )}
      </div>

      <div className="chat-composer">
        {attachments.length > 0 && (
          <div className="chip-wrap" style={{ marginBottom: 8 }}>
            {attachments.map((att) => (
              <span key={att.id} className="badge blue">
                {att.name}
                <button type="button" onClick={() => setAttachments((p) => p.filter((x) => x.id !== att.id))} aria-label="Remove attachment">
                  <X size={12} />
                </button>
              </span>
            ))}
          </div>
        )}
        <div className="composer-box">
          <input
            ref={fileRef}
            type="file"
            multiple
            accept="image/*,.txt,.md,.json,.csv,.js,.ts,.html,.css,.py,.kt,.xml"
            hidden
            onChange={async (e) => {
              const files = Array.from(e.target.files ?? []);
              const parsed = await Promise.all(files.slice(0, 4).map(readAttachmentFile));
              setAttachments((p) => [...p, ...parsed]);
              e.target.value = '';
            }}
          />
          <button type="button" className="icon-btn" aria-label="Attach file" onClick={() => fileRef.current?.click()}>
            <Paperclip size={19} />
          </button>
          <button
            type="button"
            className="icon-btn"
            aria-label="Toggle quick web context"
            title={t(lang, 'بحث ويب سريع (ويكيبيديا بسبب قيود CORS)', 'Quick web context (Wikipedia due to browser CORS)')}
            onClick={() => setWebSearch((w) => !w)}
            style={{ color: webSearch ? 'var(--emerald)' : undefined }}
          >
            <Globe size={19} />
          </button>
          <textarea
            className="composer-input"
            rows={1}
            placeholder={t(lang, 'اكتب رسالتك إلى Sham AI...', 'Message Sham AI...')}
            value={input}
            onChange={(e) => setInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                void sendPrompt();
              }
            }}
          />
          {streaming ? (
            <button type="button" className="btn btn-danger btn-sm" onClick={() => abortRef.current?.abort()}>
              <Square size={14} /> {t(lang, 'إيقاف', 'Stop')}
            </button>
          ) : (
            <button type="button" className="btn btn-primary btn-sm" onClick={() => void sendPrompt()} disabled={!input.trim() && attachments.length === 0}>
              <Send size={15} />
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
