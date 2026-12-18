import { getAI, getGenerativeModel, GoogleAIBackend, ResponseModality, type Part } from 'firebase/ai';
import { firebaseApp, isFirebaseConfigured } from './firebase';
import { IMAGE_GEN_MODEL, MODEL_TIERS } from '../lib/i18n';
import type { AiMemoryItem, ChatAttachment, ChatMessage, ModelTierKey } from '../types';

export function isAiAvailable(): boolean {
  return isFirebaseConfigured && Boolean(firebaseApp);
}

function getAiInstance() {
  if (!firebaseApp) {
    throw new Error('FIREBASE_NOT_CONFIGURED');
  }
  return getAI(firebaseApp, { backend: new GoogleAIBackend() });
}

function buildSystemInstruction(
  dialect: 'syrian' | 'msa' | 'english',
  memory: AiMemoryItem[],
  extra?: string,
): string {
  const langRule =
    dialect === 'english'
      ? 'Respond clearly in natural English unless the user writes in Arabic.'
      : dialect === 'msa'
        ? 'أجب باللغة العربية الفصحى الحديثة الواضحة والمهنية ما لم يطلب المستخدم لغة أخرى.'
        : 'أجب بالعربية الواضحة والودودة (ويمكنك استخدام لمسة سورية لطيفة وطبيعية عند المحادثة اليومية، والفصحى للبرمجة والمواضيع التقنية).';

  const memBlock =
    memory.length > 0
      ? `\n\nذاكرة المستخدم الموحدة (استخدمها لتخصيص الإجابة دون اختلاق):\n${memory
          .slice(0, 20)
          .map((m) => `- ${m.content}`)
          .join('\n')}`
      : '';

  return [
    'أنت Sham AI، مساعد ذكاء اصطناعي سوري احترافي شامل على منصة الويب.',
    langRule,
    'كن صادقاً ودقيقاً دائماً. لا تدّعِ وجود نموذج ذكاء اصطناعي يعمل بدون إنترنت داخل المتصفح، ولا تدّعِ تنفيذ إجراءات لم تقم بها.',
    extra ?? '',
    memBlock,
  ]
    .filter(Boolean)
    .join('\n');
}

function attachmentsToParts(attachments: ChatAttachment[] | undefined): Part[] {
  if (!attachments || attachments.length === 0) return [];
  const parts: Part[] = [];
  for (const att of attachments) {
    if (att.dataUrl && att.mimeType.startsWith('image/')) {
      const comma = att.dataUrl.indexOf(',');
      if (comma > 0) {
        parts.push({
          inlineData: {
            mimeType: att.mimeType,
            data: att.dataUrl.slice(comma + 1),
          },
        });
      }
    } else if (att.textContent) {
      parts.push({ text: `\n[ملف مرفق: ${att.name}]\n${att.textContent.slice(0, 24_000)}\n` });
    }
  }
  return parts;
}

export async function streamChatReply(options: {
  tier: ModelTierKey;
  history: ChatMessage[];
  userText: string;
  attachments?: ChatAttachment[];
  memory: AiMemoryItem[];
  dialect: 'syrian' | 'msa' | 'english';
  systemExtra?: string;
  signal?: AbortSignal;
  onChunk: (delta: string, full: string) => void;
}): Promise<{ text: string; modelUsed: string }> {
  if (!navigator.onLine) throw new Error('OFFLINE');
  const ai = getAiInstance();
  const tierInfo = MODEL_TIERS[options.tier] ?? MODEL_TIERS.SHAM;
  const modelsToTry = [tierInfo.primaryModel, tierInfo.fallbackModel];
  const systemInstruction = buildSystemInstruction(options.dialect, options.memory, options.systemExtra);

  const recentHistory = options.history.slice(-14).map((m) => ({
    role: m.role === 'user' ? ('user' as const) : ('model' as const),
    parts: [{ text: m.content }] as Part[],
  }));

  const currentParts: Part[] = [{ text: options.userText }, ...attachmentsToParts(options.attachments)];
  let lastError: unknown;

  for (const modelName of modelsToTry) {
    try {
      const model = getGenerativeModel(ai, {
        model: modelName,
        systemInstruction,
        generationConfig: { maxOutputTokens: tierInfo.maxOutputTokens },
      });
      const result = await model.generateContentStream({
        contents: [...recentHistory, { role: 'user', parts: currentParts }],
      });
      let full = '';
      for await (const chunk of result.stream) {
        if (options.signal?.aborted) break;
        const delta = chunk.text();
        if (delta) {
          full += delta;
          options.onChunk(delta, full);
        }
      }
      return { text: full, modelUsed: modelName };
    } catch (err) {
      lastError = err;
      if (options.signal?.aborted) throw err;
    }
  }
  throw lastError instanceof Error ? lastError : new Error(String(lastError));
}

export async function generateSimpleText(
  prompt: string,
  tier: ModelTierKey = 'SHAM',
  systemExtra?: string,
  attachments?: ChatAttachment[],
): Promise<string> {
  if (!navigator.onLine) throw new Error('OFFLINE');
  const ai = getAiInstance();
  const info = MODEL_TIERS[tier];
  let lastErr: unknown;
  for (const modelName of [info.primaryModel, info.fallbackModel]) {
    try {
      const model = getGenerativeModel(ai, {
        model: modelName,
        systemInstruction: systemExtra,
        generationConfig: { maxOutputTokens: info.maxOutputTokens },
      });
      const res = await model.generateContent([{ text: prompt }, ...attachmentsToParts(attachments)]);
      return res.response.text();
    } catch (err) {
      lastErr = err;
    }
  }
  throw lastErr instanceof Error ? lastErr : new Error(String(lastErr));
}

export async function generateAiImage(
  prompt: string,
  aspectRatio: string,
  style: string,
): Promise<{ dataUrl: string; textNote?: string }> {
  if (!navigator.onLine) throw new Error('OFFLINE');
  const ai = getAiInstance();
  const model = getGenerativeModel(ai, {
    model: IMAGE_GEN_MODEL,
    generationConfig: {
      responseModalities: [ResponseModality.TEXT, ResponseModality.IMAGE],
    },
  });
  const fullPrompt = `${prompt}. Style: ${style}. Aspect ratio: ${aspectRatio}. High quality, crisp details.`;
  const res = await model.generateContent(fullPrompt);
  const candidates = res.response.candidates ?? [];
  let textNote = '';
  for (const cand of candidates) {
    for (const part of cand.content?.parts ?? []) {
      if ('inlineData' in part && part.inlineData?.data) {
        const mime = part.inlineData.mimeType || 'image/png';
        return { dataUrl: `data:${mime};base64,${part.inlineData.data}`, textNote: textNote || undefined };
      }
      if ('text' in part && part.text) {
        textNote += part.text;
      }
    }
  }
  throw new Error(textNote || 'IMAGE_NOT_RETURNED');
}

export function extractMemoryCandidate(text: string): string | null {
  const trimmed = text.trim();
  const arMatch = trimmed.match(/^(?:تذكر\s+أن|تذكر\s+ان|احفظ\s+في\s+ذاكرتك|لا\s+تنسَ?\s+أن)\s*[:：]?\s*(.{4,220})$/i);
  if (arMatch) return arMatch[1].trim();
  const enMatch = trimmed.match(/^(?:remember\s+that|save\s+to\s+memory)\s*[:：]?\s*(.{4,220})$/i);
  if (enMatch) return enMatch[1].trim();
  return null;
}

export function formatAiError(err: unknown, lang: 'ar' | 'en'): string {
  const msg = err instanceof Error ? err.message : String(err);
  if (msg === 'FIREBASE_NOT_CONFIGURED') {
    return lang === 'en'
      ? 'Firebase Web config is not set yet. Copy .env.example to .env and add VITE_FIREBASE_API_KEY and VITE_FIREBASE_APP_ID to enable real AI and cloud sync.'
      : 'إعدادات Firebase للويب غير مُضافة بعد. انسخ الملف .env.example إلى .env وأضف قيم VITE_FIREBASE_API_KEY و VITE_FIREBASE_APP_ID لتفعيل الذكاء الاصطناعي والمزامنة السحابية.';
  }
  if (msg === 'OFFLINE') {
    return lang === 'en'
      ? 'You are offline. AI models run online in the cloud on the web version (local offline AI is not supported in browsers).'
      : 'أنت غير متصل بالإنترنت. نماذج الذكاء الاصطناعي في نسخة الويب تعمل عبر الإنترنت فقط (لا يوجد نموذج ذكاء اصطناعي محلي داخل المتصفح).';
  }
  return lang === 'en' ? `AI request failed: ${msg}` : `تعذّر إتمام الطلب من الذكاء الاصطناعي: ${msg}`;
}
