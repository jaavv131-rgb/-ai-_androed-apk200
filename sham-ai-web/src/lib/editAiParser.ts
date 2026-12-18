import type { AspectRatioKey } from '../types';

export type EditAiAction =
  | { type: 'add_text'; text: string }
  | { type: 'set_speed'; speed: number }
  | { type: 'apply_effect'; query: string }
  | { type: 'add_zoom_keyframe'; from: number; to: number }
  | { type: 'split_clip' }
  | { type: 'toggle_watermark'; enabled?: boolean }
  | { type: 'set_aspect'; ratio: AspectRatioKey }
  | { type: 'mute_all'; muted: boolean }
  | { type: 'set_lut'; lut: string }
  | { type: 'detect_beats' }
  | { type: 'toggle_hdr'; enabled: boolean }
  | { type: 'unknown'; prompt: string };

export function parseEditAiCommand(raw: string): EditAiAction[] {
  const input = raw.trim();
  if (!input) return [];
  const lower = input.toLowerCase();
  const actions: EditAiAction[] = [];

  // Aspect ratio
  const aspectMatch = input.match(/\b(16:9|9:16|1:1|4:3|4:5)\b/);
  if (aspectMatch) {
    actions.push({ type: 'set_aspect', ratio: aspectMatch[1] as AspectRatioKey });
  } else if (/عمودي|تيك توك|ريلز|vertical|tiktok|reels|shorts/i.test(input)) {
    actions.push({ type: 'set_aspect', ratio: '9:16' });
  } else if (/مربع|square|انستغرام/i.test(input)) {
    actions.push({ type: 'set_aspect', ratio: '1:1' });
  } else if (/أفقي|يوتيوب|عرضي|landscape|youtube/i.test(input)) {
    actions.push({ type: 'set_aspect', ratio: '16:9' });
  }

  // Speed
  const speedMatch = input.match(/(\d+(?:\.\d+)?)\s*x\b/i) ??
    input.match(/(?:سرعة|speed)\s*(?:إلى|to|=)?\s*(\d+(?:\.\d+)?)/i);
  if (speedMatch) {
    const val = Math.max(0.1, Math.min(100, parseFloat(speedMatch[1])));
    if (!Number.isNaN(val)) actions.push({ type: 'set_speed', speed: val });
  } else if (/بطيء|slow\s*mo|سلو موشن/i.test(input)) {
    actions.push({ type: 'set_speed', speed: 0.5 });
  } else if (/سريع|سرّع|speed up|fast/i.test(input)) {
    actions.push({ type: 'set_speed', speed: 2.0 });
  }

  // Add text (quoted or after keyword)
  const quoted = input.match(/["«“']([^"»”']{1,120})["»”']/);
  if (/نص|عنوان|اكتب|أضف نص|add text|title|caption/i.test(input) && quoted) {
    actions.push({ type: 'add_text', text: quoted[1].trim() });
  } else {
    const afterKw = input.match(/(?:أضف نص|اكتب|add text|عنوان)\s*[:：]?\s*(.+)$/i);
    if (afterKw && afterKw[1].trim().length > 0 && afterKw[1].trim().length <= 80) {
      actions.push({ type: 'add_text', text: afterKw[1].trim() });
    }
  }

  // Split
  if (/قسّم|قسم|قص هنا|split|cut here/i.test(input)) {
    actions.push({ type: 'split_clip' });
  }

  // Watermark
  if (/العلامة المائية|watermark/i.test(input)) {
    if (/أخف|اخف|إزالة|ازالة|احذف|hide|remove|off/i.test(input)) {
      actions.push({ type: 'toggle_watermark', enabled: false });
    } else if (/أظهر|اظهر|فعّل|show|on|enable/i.test(input)) {
      actions.push({ type: 'toggle_watermark', enabled: true });
    } else {
      actions.push({ type: 'toggle_watermark' });
    }
  }

  // Mute / unmute
  if (/اكتم|كتم الصوت|mute/i.test(input)) {
    actions.push({ type: 'mute_all', muted: true });
  } else if (/فك الكتم|أعد الصوت|unmute/i.test(input)) {
    actions.push({ type: 'mute_all', muted: false });
  }

  // Zoom keyframe
  if (/زوم|تقريب|zoom in/i.test(input)) {
    actions.push({ type: 'add_zoom_keyframe', from: 1.0, to: 1.35 });
  } else if (/تبعيد|zoom out/i.test(input)) {
    actions.push({ type: 'add_zoom_keyframe', from: 1.35, to: 1.0 });
  }

  // LUT / color grading
  if (/أبيض وأسود|ابيض واسود|noir|black and white|b&w/i.test(input)) {
    actions.push({ type: 'set_lut', lut: 'noir' });
  } else if (/سينمائي|teal|cinematic/i.test(input)) {
    actions.push({ type: 'set_lut', lut: 'teal_orange' });
  } else if (/دافئ|غروب|warm|golden/i.test(input)) {
    actions.push({ type: 'set_lut', lut: 'warm_gold' });
  } else if (/بارد|ثلجي|cold|arctic/i.test(input)) {
    actions.push({ type: 'set_lut', lut: 'cold_blue' });
  } else if (/قديم|ريترو|vintage|retro/i.test(input)) {
    actions.push({ type: 'set_lut', lut: 'vintage' });
  }

  // Smart HDR
  if (/\bhdr\b/i.test(lower)) {
    actions.push({ type: 'toggle_hdr', enabled: !/off|إيقاف|تعطيل/i.test(lower) });
  }

  // Beats
  if (/إيقاع|نبض|beat/i.test(input)) {
    actions.push({ type: 'detect_beats' });
  }

  // Effect keywords
  const fxKeywords: [RegExp, string][] = [
    [/غليتش|جليتش|glitch/i, 'glitch'],
    [/نيون|neon/i, 'neon'],
    [/ضباب|تمويه|blur|halo/i, 'blur'],
    [/اهتزاز|هزة|shake/i, 'shake'],
    [/vhs|شريط/i, 'vhs'],
    [/نار|لهب|fire/i, 'fire'],
    [/مطر|rain/i, 'rain'],
    [/ثلج|snow/i, 'snow'],
    [/وهج|توهج|glow|bloom/i, 'glow'],
    [/فلاش|وميض|flash/i, 'flash'],
    [/أنمي|انمي|anime/i, 'anime'],
    [/دخان|ضباب|smoke|fog/i, 'smoke'],
    [/نجوم|شرار|spark|star/i, 'spark'],
    [/مرايا|مرآة|mirror/i, 'mirror'],
    [/عدسة|flare/i, 'flare'],
  ];
  for (const [rx, q] of fxKeywords) {
    if (rx.test(input)) {
      actions.push({ type: 'apply_effect', query: q });
      break;
    }
  }

  if (actions.length === 0) {
    actions.push({ type: 'unknown', prompt: input });
  }
  return actions;
}
