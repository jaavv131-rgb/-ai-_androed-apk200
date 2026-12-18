import type { AppLanguage, AppSettings, AspectRatioKey, ModelTierKey, RouteId } from '../types';

export const DEFAULT_SETTINGS: AppSettings = {
  language: 'ar',
  modelTier: 'SHAM',
  fontKey: 'CAIRO',
  fontScale: 1,
  fontWeight: 500,
  showWatermark: true,
  watermarkLabel: 'SHOR AI',
  merchantModeEnabled: false,
  webSearchDefault: false,
  autoMemoryCapture: true,
  dialect: 'syrian',
  favoriteFontKeys: ['CAIRO', 'TAJAWAL', 'AMIRI', 'ORBITRON'],
  favoriteEffectIds: [],
  customFonts: [],
};

export interface ModelTierInfo {
  key: ModelTierKey;
  labelAr: string;
  labelEn: string;
  descAr: string;
  descEn: string;
  primaryModel: string;
  fallbackModel: string;
  maxOutputTokens: number;
}

export const MODEL_TIERS: Record<ModelTierKey, ModelTierInfo> = {
  SHAM: {
    key: 'SHAM',
    labelAr: 'شام',
    labelEn: 'Sham',
    descAr: 'سريع وخفيف للمحادثات والمهام اليومية',
    descEn: 'Fast and light for daily chat and tasks',
    primaryModel: 'gemini-3.5-flash-lite',
    fallbackModel: 'gemini-4-hydrogen',
    maxOutputTokens: 2048,
  },
  SHAM_PRO: {
    key: 'SHAM_PRO',
    labelAr: 'شام برو',
    labelEn: 'Sham Pro',
    descAr: 'متوازن للتحليل والبرمجة والكتابة الاحترافية',
    descEn: 'Balanced for analysis, coding, and writing',
    primaryModel: 'gemini-4-hydrogen',
    fallbackModel: 'gemini-3.5-flash-lite',
    maxOutputTokens: 4096,
  },
  SHAM_PRO_PLUS: {
    key: 'SHAM_PRO_PLUS',
    labelAr: 'شام برو بلس',
    labelEn: 'Sham Pro Plus',
    descAr: 'أعمق إجابة وسياق أطول للمشاريع المعقدة',
    descEn: 'Deepest answers and extended output for complex work',
    primaryModel: 'gemini-4-hydrogen',
    fallbackModel: 'gemini-3.5-flash-lite',
    maxOutputTokens: 8192,
  },
};

export const IMAGE_GEN_MODEL = 'gemini-nano-banana-2.1';

export const IMAGE_ASPECT_RATIOS = ['1:1', '16:9', '9:16', '4:3', '3:4'] as const;

export const IMAGE_STYLES = [
  { key: 'photorealistic', ar: 'واقعي فائق', en: 'Photorealistic' },
  { key: 'cinematic', ar: 'سينمائي', en: 'Cinematic' },
  { key: 'digital_art', ar: 'فن رقمي', en: 'Digital Art' },
  { key: '3d_render', ar: 'ثلاثي الأبعاد', en: '3D Render' },
  { key: 'anime', ar: 'أنمي', en: 'Anime' },
  { key: 'islamic_art', ar: 'زخرفة دمشقية', en: 'Damascus Ornament' },
  { key: 'minimal_logo', ar: 'تصميم شعار بسيط', en: 'Minimal Logo' },
  { key: 'oil_painting', ar: 'لوحة زيتية', en: 'Oil Painting' },
] as const;

export interface VideoProjectTemplateDef {
  id: string;
  titleAr: string;
  titleEn: string;
  descAr: string;
  descEn: string;
  aspectRatio: AspectRatioKey;
  headlineAr: string;
  headlineEn: string;
  subAr: string;
  subEn: string;
  effectQuery: string;
  lut: string;
  durationMs: number;
}

export const VIDEO_PROJECT_TEMPLATES: VideoProjectTemplateDef[] = [
  {
    id: 'vpt_reels_neon',
    titleAr: 'ريلز نيون سريع',
    titleEn: 'Neon Reels Intro',
    descAr: 'عمودي 9:16 مع وهج زمردي وحركة تقريب',
    descEn: 'Vertical 9:16 with emerald glow and zoom',
    aspectRatio: '9:16',
    headlineAr: 'Sham AI Studio',
    headlineEn: 'Sham AI Studio',
    subAr: 'ابدأ قصتك الآن',
    subEn: 'START YOUR STORY',
    effectQuery: 'neon',
    lut: 'teal_orange',
    durationMs: 5000,
  },
  {
    id: 'vpt_cinema_trailer',
    titleAr: 'برومو سينمائي',
    titleEn: 'Cinematic Trailer',
    descAr: 'أفقي 16:9 مع إضاءة درامية وعنوان فخم',
    descEn: 'Widescreen 16:9 with dramatic grading',
    aspectRatio: '16:9',
    headlineAr: 'لحظة لا تُنسى',
    headlineEn: 'UNFORGETTABLE',
    subAr: 'إنتاج استوديو شام',
    subEn: 'A SHAM STUDIO FILM',
    effectQuery: 'cinema',
    lut: 'noir',
    durationMs: 6000,
  },
  {
    id: 'vpt_product_ad',
    titleAr: 'إعلان منتج تجاري',
    titleEn: 'Product Promo',
    descAr: 'مربع 1:1 مناسب للمتاجر ومنصات التواصل',
    descEn: 'Square 1:1 built for stores and socials',
    aspectRatio: '1:1',
    headlineAr: 'عرض خاص لفترة محدودة',
    headlineEn: 'LIMITED OFFER',
    subAr: 'اطلب الآن بأفضل جودة',
    subEn: 'ORDER TODAY',
    effectQuery: 'glow',
    lut: 'warm_gold',
    durationMs: 5000,
  },
  {
    id: 'vpt_vlog_warm',
    titleAr: 'فلوغ يومي دافئ',
    titleEn: 'Warm Daily Vlog',
    descAr: 'ألوان غروب ناعمة مع إطار أنيق',
    descEn: 'Soft sunset palette with clean frame',
    aspectRatio: '16:9',
    headlineAr: 'يوم في دمشق',
    headlineEn: 'A DAY IN DAMASCUS',
    subAr: 'ذكريات وحكايات',
    subEn: 'MEMORIES & STORIES',
    effectQuery: 'leak',
    lut: 'warm_gold',
    durationMs: 6000,
  },
  {
    id: 'vpt_gaming_glitch',
    titleAr: 'مونتاج ألعاب Glitch',
    titleEn: 'Gaming Glitch Cut',
    descAr: 'تشويش RGB واهتزاز ديناميكي',
    descEn: 'RGB split and dynamic camera shake',
    aspectRatio: '16:9',
    headlineAr: 'VICTORY MODE',
    headlineEn: 'VICTORY MODE',
    subAr: 'أقوى اللقطات',
    subEn: 'BEST HIGHLIGHTS',
    effectQuery: 'glitch',
    lut: 'cold_blue',
    durationMs: 4500,
  },
  {
    id: 'vpt_story_damascus',
    titleAr: 'ستوري تراثي دمشقي',
    titleEn: 'Damascus Heritage Story',
    descAr: 'زخرفة عربية ذهبية وأناقة كلاسيكية',
    descEn: 'Arabic golden geometry and classic style',
    aspectRatio: '9:16',
    headlineAr: 'أصالة وإبداع',
    headlineEn: 'HERITAGE & CRAFT',
    subAr: 'Sham AI',
    subEn: 'Sham AI',
    effectQuery: 'damascus',
    lut: 'vintage',
    durationMs: 5500,
  },
];

export interface HubTileDef {
  route: RouteId;
  titleAr: string;
  titleEn: string;
  descAr: string;
  descEn: string;
  category: 'studios' | 'ai' | 'tools' | 'community' | 'system';
  icon: string;
  badge?: string;
}

export const HUB_TILES: HubTileDef[] = [
  { route: 'coding_lab', titleAr: 'استوديو المبرمج', titleEn: 'Programmer Studio', descAr: 'ابنِ مواقع وتطبيقات بالمحادثة مع معاينة حية', descEn: 'Chat-first builder with live preview & ZIP export', category: 'studios', icon: 'code', badge: 'AI' },
  { route: 'video_editor', titleAr: 'استوديو المونتاج', titleEn: 'Montage Studio', descAr: '301 مؤثر، 100 قالب نص، Keyframes وتتبع حركة', descEn: '301 FX, 100 text templates, keyframes & tracking', category: 'studios', icon: 'film', badge: '301 FX' },
  { route: 'media_studio', titleAr: 'استوديو الوسائط', titleEn: 'Media Studio', descAr: 'توليد صور، ضغط وتحويل، وصانع رموز QR', descEn: 'AI image gen, image optimizer & QR generator', category: 'studios', icon: 'image' },
  { route: 'command', titleAr: 'Sham Command', titleEn: 'Sham Command', descAr: 'تخطيط وتنفيذ المهام المعقدة خطوة بخطوة', descEn: 'Multi-step AI task planner & executor', category: 'ai', icon: 'terminal' },
  { route: 'voice_assistant', titleAr: 'المساعد الصوتي', titleEn: 'Voice Assistant', descAr: 'تحدث مع شام بالصوت واستمع للردود', descEn: 'Speak and listen using Web Speech API', category: 'ai', icon: 'mic' },
  { route: 'vision_screen', titleAr: 'الرؤية ومشاركة الشاشة', titleEn: 'Vision & Screen', descAr: 'تحليل الشاشة أو الكاميرا أو الصور بالذكاء', descEn: 'Analyze screen capture, camera, or images', category: 'ai', icon: 'eye' },
  { route: 'smart_search', titleAr: 'البحث الذكي', titleEn: 'Smart Search', descAr: 'بحث فوري مع تلخيص ذكي للمصادر', descEn: 'Instant search with AI synthesis', category: 'ai', icon: 'search' },
  { route: 'smart_browser', titleAr: 'المتصفح الذكي', titleEn: 'Smart Browser', descAr: 'استعراض الروابط وتلخيص الصفحات', descEn: 'Browse URLs and summarize web pages', category: 'ai', icon: 'globe' },
  { route: 'sham_maps', titleAr: 'خرائط شام والملاحة', titleEn: 'Sham Maps', descAr: 'OpenStreetMap، بحث، مسارات ومفضلة', descEn: 'OpenStreetMap, Nominatim search & OSRM routing', category: 'tools', icon: 'map' },
  { route: 'files_manager', titleAr: 'مدير الملفات', titleEn: 'Files Manager', descAr: 'قراءة وتحليل وتلخيص الملفات والمستندات', descEn: 'Inspect, analyze & summarize files', category: 'tools', icon: 'folder' },
  { route: 'daily_tools', titleAr: 'الأدوات اليومية', titleEn: 'Daily Tools', descAr: 'ملاحظات، تذكيرات، مصاريف، خزنة مشفرة وحافظة', descEn: 'Notes, reminders, expenses, AES vault & clipboard', category: 'tools', icon: 'check' },
  { route: 'merchant_mode', titleAr: 'وضع التاجر', titleEn: 'Merchant Mode', descAr: 'المخزون، نقطة البيع، الفواتير والديون', descEn: 'Inventory, POS invoices & debt ledger', category: 'tools', icon: 'store' },
  { route: 'device_tools', titleAr: 'أدوات الجهاز السريعة', titleEn: 'Device Quick Tools', descAr: 'ملء الشاشة، البطارية، الحافظة والمشاركة', descEn: 'Fullscreen, wake lock, battery & share', category: 'tools', icon: 'cpu' },
  { route: 'smart_storage', titleAr: 'التخزين الذكي', titleEn: 'Smart Storage', descAr: 'مراقبة المساحة والنسخ الاحتياطي والتنظيف', descEn: 'Storage quota, JSON backup & cleanup', category: 'tools', icon: 'harddrive' },
  { route: 'social_feed', titleAr: 'المجتمع والمنشورات', titleEn: 'Social Feed', descAr: 'منشورات، إعجابات وتعليقات متزامنة', descEn: 'Synced community posts, likes & comments', category: 'community', icon: 'users' },
  { route: 'sham_chat', titleAr: 'دردشة شام', titleEn: 'Sham Chat', descAr: 'رسائل فورية مرتبطة بحسابك في التطبيق', descEn: 'Real-time chats synced with your app', category: 'community', icon: 'message' },
  { route: 'social_hub', titleAr: 'مدير التواصل الاجتماعي', titleEn: 'Social Manager', descAr: 'إدارة 10 منصات وكتابة محتوى وجدولة محلية', descEn: '10 platforms drafts, AI captions & local schedule', category: 'community', icon: 'share' },
  { route: 'fonts_appearance', titleAr: 'الخطوط والمظهر', titleEn: 'Fonts & Appearance', descAr: '28 خطاً أصلياً، الحجم، اللغة والعلامة المائية', descEn: '28 original fonts, scale, RTL/LTR & watermark', category: 'system', icon: 'type' },
  { route: 'download_app', titleAr: 'تحميل تطبيق Sham AI', titleEn: 'Download Android App', descAr: 'مركز تحميل ملف APK الرسمي لأجهزة أندرويد', descEn: 'Official Android APK release hub', category: 'system', icon: 'download', badge: 'APK' },
  { route: 'support_reports', titleAr: 'الدعم والبلاغات', titleEn: 'Support & Reports', descAr: 'تذاكر الدعم، البلاغات ورمز التواصل', descEn: 'Support tickets, reports & contact QR', category: 'system', icon: 'life' },
  { route: 'admin_panel', titleAr: 'لوحة الإدارة', titleEn: 'Admin Panel', descAr: 'إدارة الإعلانات، البلاغات وإصدارات التطبيق', descEn: 'Owner & admin console', category: 'system', icon: 'shield' },
];

export function t(lang: AppLanguage, ar: string, en: string): string {
  return lang === 'en' ? en : ar;
}

export function uid(prefix = 'id'): string {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`;
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB'];
  let idx = 0;
  let val = bytes;
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024;
    idx++;
  }
  return `${val.toFixed(val >= 10 || idx === 0 ? 0 : 1)} ${units[idx]}`;
}

export function formatTimeMs(ms: number): string {
  const totalSec = Math.max(0, ms / 1000);
  const mins = Math.floor(totalSec / 60);
  const secs = Math.floor(totalSec % 60);
  const tenths = Math.floor((totalSec * 10) % 10);
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}.${tenths}`;
}

export function aspectDimensions(ratio: AspectRatioKey, maxHeight: number): { w: number; h: number } {
  const map: Record<AspectRatioKey, [number, number]> = {
    '16:9': [16, 9],
    '9:16': [9, 16],
    '1:1': [1, 1],
    '4:3': [4, 3],
    '4:5': [4, 5],
  };
  const [rw, rh] = map[ratio] ?? [16, 9];
  const h = Math.round(maxHeight / 2) * 2;
  const w = Math.round(((h * rw) / rh) / 2) * 2;
  return { w: Math.max(120, w), h: Math.max(120, h) };
}
