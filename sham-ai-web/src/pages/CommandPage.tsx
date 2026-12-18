import { useState } from 'react';
import { CheckCircle2, Copy, Play, Terminal } from 'lucide-react';
import { useApp } from '../context/AppContext';
import { t, uid } from '../lib/i18n';
import { formatAiError, generateSimpleText } from '../services/aiService';

interface PlanStep {
  id: string;
  title: string;
  category: 'RESEARCH' | 'CODING' | 'ANALYSIS' | 'WRITING' | 'PLANNING';
  status: 'pending' | 'running' | 'done' | 'error';
  output?: string;
}

export default function CommandPage() {
  const { lang, settings, showToast } = useApp();
  const [goal, setGoal] = useState('');
  const [steps, setSteps] = useState<PlanStep[]>([]);
  const [planning, setPlanning] = useState(false);
  const [running, setRunning] = useState(false);

  const createPlan = async () => {
    if (!goal.trim() || planning) return;
    setPlanning(true);
    try {
      const raw = await generateSimpleText(
        `قسّم الهدف التالي إلى 4 خطوات عملية واضحة (سطر لكل خطوة بصيغة: CATEGORY|عنوان الخطوة). الفئات المسموحة: RESEARCH, CODING, ANALYSIS, WRITING, PLANNING.\nالهدف: ${goal}`,
        settings.modelTier,
        'أرجع الخطوات فقط بدون مقدمة أو شرح إضافي.',
      );
      const parsed: PlanStep[] = raw
        .split('\n')
        .map((l) => l.replace(/^[-*\d.)\s]+/, '').trim())
        .filter(Boolean)
        .slice(0, 6)
        .map((line) => {
          const [catRaw, ...rest] = line.split('|');
          const allowed = ['RESEARCH', 'CODING', 'ANALYSIS', 'WRITING', 'PLANNING'];
          const cat = allowed.includes(catRaw?.trim().toUpperCase())
            ? (catRaw.trim().toUpperCase() as PlanStep['category'])
            : 'PLANNING';
          return { id: uid('st'), category: cat, title: (rest.join('|') || line).trim(), status: 'pending' };
        });
      setSteps(parsed.length ? parsed : [{ id: uid('st'), category: 'PLANNING', title: goal.trim(), status: 'pending' }]);
    } catch (err) {
      showToast(formatAiError(err, lang));
    } finally {
      setPlanning(false);
    }
  };

  const runAll = async () => {
    if (running || steps.length === 0) return;
    setRunning(true);
    let context = `الهدف الرئيسي: ${goal}\n`;
    for (let i = 0; i < steps.length; i++) {
      const st = steps[i];
      setSteps((prev) => prev.map((x) => (x.id === st.id ? { ...x, status: 'running' } : x)));
      try {
        const out = await generateSimpleText(
          `${context}\nنفّذ الخطوة ${i + 1}: [${st.category}] ${st.title}\nقدّم نتيجة عملية ومباشرة.`,
          settings.modelTier,
        );
        context += `\nنتيجة الخطوة ${i + 1}: ${out.slice(0, 1200)}\n`;
        setSteps((prev) => prev.map((x) => (x.id === st.id ? { ...x, status: 'done', output: out } : x)));
      } catch (err) {
        const msg = formatAiError(err, lang);
        setSteps((prev) => prev.map((x) => (x.id === st.id ? { ...x, status: 'error', output: msg } : x)));
        break;
      }
    }
    setRunning(false);
  };

  return (
    <div className="page-container narrow stack">
      <div className="page-header">
        <div>
          <h1 className="page-title"><Terminal size={24} color="var(--emerald)" /> Sham Command</h1>
          <p className="page-subtitle">{t(lang, 'محرك تخطيط وتنفيذ المهام متعددة الخطوات بالذكاء الاصطناعي', 'Multi-step AI task planner and sequential executor')}</p>
        </div>
      </div>

      <div className="card stack">
        <label className="field-label">{t(lang, 'ما هو هدفك أو مشروعك؟', 'What is your goal?')}</label>
        <textarea className="textarea" value={goal} onChange={(e) => setGoal(e.target.value)} placeholder={t(lang, 'مثال: أعدّ خطة إطلاق متجر إلكتروني مع دراسة السوق ونصوص الإعلانات...', 'Example: Plan an e-commerce launch with market research and ad copy...')} />
        <div className="row-wrap">
          <button type="button" className="btn btn-primary" disabled={planning || !goal.trim()} onClick={() => void createPlan()}>
            {planning ? t(lang, 'جارٍ التخطيط...', 'Planning...') : t(lang, 'توليد خطة التنفيذ', 'Generate Plan')}
          </button>
          {steps.length > 0 && (
            <button type="button" className="btn btn-blue" disabled={running} onClick={() => void runAll()}>
              <Play size={15} /> {running ? t(lang, 'جارٍ التنفيذ...', 'Executing...') : t(lang, 'تنفيذ جميع الخطوات', 'Execute All Steps')}
            </button>
          )}
        </div>
      </div>

      {steps.map((st, idx) => (
        <div key={st.id} className="card stack-sm">
          <div className="row-between">
            <div className="row">
              <span className="badge">{st.category}</span>
              <strong>{idx + 1}. {st.title}</strong>
            </div>
            <span className={`badge ${st.status === 'done' ? '' : st.status === 'error' ? 'warn' : 'muted'}`}>
              {st.status === 'done' && <CheckCircle2 size={12} />} {st.status}
            </span>
          </div>
          {st.output && (
            <div className="card-elevated" style={{ whiteSpace: 'pre-wrap', fontSize: '0.88rem' }}>
              {st.output}
              <div style={{ marginTop: 8 }}>
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => { void navigator.clipboard.writeText(st.output || ''); showToast(t(lang, 'تم النسخ', 'Copied')); }}>
                  <Copy size={13} /> {t(lang, 'نسخ', 'Copy')}
                </button>
              </div>
            </div>
          )}
        </div>
      ))}
    </div>
  );
}
