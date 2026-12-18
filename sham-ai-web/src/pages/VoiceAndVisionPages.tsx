import { useRef, useState } from 'react';
import { Camera, Eye, Mic, MicOff, MonitorUp, Send, Volume2 } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t, uid } from '../lib/i18n';
import { formatAiError, generateSimpleText } from '../services/aiService';

interface SpeechRecLike {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: (e: { results: ArrayLike<{ 0: { transcript: string } }> }) => void;
  onerror: () => void;
  onend: () => void;
  start: () => void;
  stop: () => void;
}

export function VoiceAssistantPage() {
  const { lang, settings, showToast } = useApp();
  const [listening, setListening] = useState(false);
  const [transcript, setTranscript] = useState('');
  const [reply, setReply] = useState('');
  const [busy, setBusy] = useState(false);
  const recRef = useRef<SpeechRecLike | null>(null);

  const toggleListen = () => {
    if (listening) {
      recRef.current?.stop();
      setListening(false);
      return;
    }
    const w = window as unknown as { SpeechRecognition?: new () => SpeechRecLike; webkitSpeechRecognition?: new () => SpeechRecLike };
    const SR = w.SpeechRecognition ?? w.webkitSpeechRecognition;
    if (!SR) {
      showToast(t(lang, 'متصفحك لا يدعم Web Speech API للتعرف الصوتي.', 'Your browser does not support Web Speech API.'));
      return;
    }
    const rec = new SR();
    rec.lang = lang === 'en' ? 'en-US' : 'ar-SA';
    rec.continuous = false;
    rec.interimResults = true;
    rec.onresult = (e) => {
      let full = '';
      for (let i = 0; i < e.results.length; i++) full += e.results[i][0].transcript + ' ';
      setTranscript(full.trim());
    };
    rec.onerror = () => setListening(false);
    rec.onend = () => setListening(false);
    recRef.current = rec;
    setListening(true);
    rec.start();
  };

  const ask = async () => {
    if (!transcript.trim() || busy) return;
    setBusy(true);
    try {
      const out = await generateSimpleText(transcript, settings.modelTier, 'أجب بإيجاز ووضوح لأن الرد سيُقرأ صوتياً.');
      setReply(out);
      if ('speechSynthesis' in window) {
        window.speechSynthesis.cancel();
        const u = new SpeechSynthesisUtterance(out.slice(0, 1000));
        u.lang = /[\u0600-\u06FF]/.test(out) ? 'ar-SA' : 'en-US';
        window.speechSynthesis.speak(u);
      }
    } catch (err) {
      setReply(`⚠️ ${formatAiError(err, lang)}`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow stack" style={{ textAlign: 'center', paddingTop: 32 }}>
      <h1 className="page-title" style={{ justifyContent: 'center' }}><Mic size={24} color="var(--emerald)" /> {t(lang, 'المساعد الصوتي', 'Voice Assistant')}</h1>
      <p className="muted">{t(lang, 'تحدث باستخدام Web Speech API وسيجيبك شام بالذكاء الاصطناعي ويقرأ الرد صوتياً.', 'Speak via Web Speech API and hear Sham AI respond aloud.')}</p>

      <div style={{ margin: '18px auto' }}>
        <button
          type="button"
          onClick={toggleListen}
          aria-label="Toggle microphone"
          style={{
            width: 112,
            height: 112,
            borderRadius: '50%',
            background: listening ? 'var(--error)' : 'var(--emerald)',
            color: listening ? '#fff' : '#03150c',
            boxShadow: listening ? '0 0 36px rgba(239,68,68,0.6)' : '0 0 36px rgba(0,230,118,0.45)',
            display: 'grid',
            placeItems: 'center',
          }}
        >
          {listening ? <MicOff size={40} /> : <Mic size={40} />}
        </button>
      </div>

      <div className="card stack">
        <textarea className="textarea" value={transcript} onChange={(e) => setTranscript(e.target.value)} placeholder={t(lang, 'النص الملتقط من صوتك يظهر هنا...', 'Captured speech appears here...')} />
        <button type="button" className="btn btn-primary" disabled={busy || !transcript.trim()} onClick={() => void ask()}>
          <Send size={15} /> {busy ? t(lang, 'جارٍ الرد...', 'Thinking...') : t(lang, 'إرسال وسماع الرد', 'Send & Speak Reply')}
        </button>
      </div>

      {reply && (
        <div className="card-emerald stack-sm" style={{ textAlign: 'start' }}>
          <div className="row-between">
            <strong>Sham AI</strong>
            <button type="button" className="icon-btn" aria-label="Replay voice" onClick={() => {
              if ('speechSynthesis' in window) {
                window.speechSynthesis.cancel();
                const u = new SpeechSynthesisUtterance(reply);
                u.lang = /[\u0600-\u06FF]/.test(reply) ? 'ar-SA' : 'en-US';
                window.speechSynthesis.speak(u);
              }
            }}>
              <Volume2 size={18} />
            </button>
          </div>
          <div style={{ whiteSpace: 'pre-wrap' }}>{reply}</div>
        </div>
      )}
    </div>
  );
}

export function VisionScreenPage() {
  const { lang, settings, showToast } = useApp();
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [prompt, setPrompt] = useState(t(lang, 'اشرح ما يظهر في هذه الصورة بالتفصيل.', 'Explain what appears in this image in detail.'));
  const [answer, setAnswer] = useState('');
  const [busy, setBusy] = useState(false);
  const fileRef = useRef<HTMLInputElement | null>(null);

  const captureStream = async (kind: 'screen' | 'camera') => {
    try {
      const stream =
        kind === 'screen'
          ? await navigator.mediaDevices.getDisplayMedia({ video: true })
          : await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      const video = document.createElement('video');
      video.srcObject = stream;
      await video.play();
      const canvas = document.createElement('canvas');
      canvas.width = Math.min(1280, video.videoWidth || 1280);
      canvas.height = Math.round(canvas.width * ((video.videoHeight || 720) / (video.videoWidth || 1280)));
      canvas.getContext('2d')?.drawImage(video, 0, 0, canvas.width, canvas.height);
      stream.getTracks().forEach((tr) => tr.stop());
      setImageUrl(canvas.toDataURL('image/jpeg', 0.85));
    } catch {
      showToast(t(lang, 'تم إلغاء الالتقاط أو المتصفح لا يدعم هذه الميزة.', 'Capture cancelled or unsupported by browser.'));
    }
  };

  const analyze = async () => {
    if (!imageUrl || busy) return;
    setBusy(true);
    try {
      const out = await generateSimpleText(prompt, settings.modelTier, undefined, [
        { id: uid('v'), name: 'capture.jpg', mimeType: 'image/jpeg', size: imageUrl.length, dataUrl: imageUrl },
      ]);
      setAnswer(out);
    } catch (err) {
      setAnswer(`⚠️ ${formatAiError(err, lang)}`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="page-container narrow stack">
      <h1 className="page-title"><Eye size={24} color="var(--emerald)" /> {t(lang, 'الرؤية ومشاركة الشاشة', 'Vision & Screen Share')}</h1>
      <div className="row-wrap">
        <button type="button" className="btn btn-primary" onClick={() => void captureStream('screen')}><MonitorUp size={16} /> {t(lang, 'التقاط الشاشة', 'Capture Screen')}</button>
        <button type="button" className="btn btn-secondary" onClick={() => void captureStream('camera')}><Camera size={16} /> {t(lang, 'التقاط من الكاميرا', 'Camera Snapshot')}</button>
        <input ref={fileRef} type="file" accept="image/*" hidden onChange={(e) => {
          const f = e.target.files?.[0];
          if (!f) return;
          const r = new FileReader();
          r.onload = () => setImageUrl(String(r.result || ''));
          r.readAsDataURL(f);
        }} />
        <button type="button" className="btn btn-secondary" onClick={() => fileRef.current?.click()}>{t(lang, 'رفع صورة', 'Upload Image')}</button>
      </div>

      {imageUrl && (
        <div className="card stack">
          <img src={imageUrl} alt="Captured frame" style={{ maxHeight: 360, objectFit: 'contain', borderRadius: 12, background: '#000' }} />
          <input className="input" value={prompt} onChange={(e) => setPrompt(e.target.value)} />
          <button type="button" className="btn btn-primary" disabled={busy} onClick={() => void analyze()}>
            {busy ? t(lang, 'جارٍ التحليل...', 'Analyzing...') : t(lang, 'تحليل بالذكاء الاصطناعي', 'Analyze with AI')}
          </button>
        </div>
      )}

      {answer && <div className="card-emerald" style={{ whiteSpace: 'pre-wrap' }}>{answer}</div>}
    </div>
  );
}
