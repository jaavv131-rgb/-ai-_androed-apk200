export type RouteId =
  | 'home'
  | 'library'
  | 'command'
  | 'profile'
  | 'other_profile'
  | 'settings'
  | 'agents_hub'
  | 'auth_portal'
  | 'account_info'
  | 'coding_lab'
  | 'video_editor'
  | 'voice_assistant'
  | 'vision_screen'
  | 'smart_search'
  | 'smart_browser'
  | 'sham_maps'
  | 'media_studio'
  | 'files_manager'
  | 'device_tools'
  | 'daily_tools'
  | 'social_feed'
  | 'sham_chat'
  | 'social_hub'
  | 'merchant_mode'
  | 'smart_storage'
  | 'support_reports'
  | 'admin_panel'
  | 'fonts_appearance'
  | 'download_app';

export type ModelTierKey = 'SHAM' | 'SHAM_PRO' | 'SHAM_PRO_PLUS';
export type AppLanguage = 'ar' | 'en';
export type AspectRatioKey = '16:9' | '9:16' | '1:1' | '4:3' | '4:5';
export type SlowMoMode = 'NONE' | 'FRAME_BLEND' | 'OPTICAL_FLOW';
export type KeyframeEasing =
  | 'LINEAR'
  | 'EASE_IN'
  | 'EASE_OUT'
  | 'EASE_IN_OUT'
  | 'OVERSHOOT'
  | 'BEZIER';

export interface AppSettings {
  language: AppLanguage;
  modelTier: ModelTierKey;
  fontKey: string;
  fontScale: number;
  fontWeight: number;
  showWatermark: boolean;
  watermarkLabel: string;
  merchantModeEnabled: boolean;
  webSearchDefault: boolean;
  autoMemoryCapture: boolean;
  dialect: 'syrian' | 'msa' | 'english';
  favoriteFontKeys: string[];
  favoriteEffectIds: string[];
  customFonts: CustomFontRecord[];
}

export interface CustomFontRecord {
  key: string;
  name: string;
  family: string;
  dataUrl: string;
}

export interface UserProfile {
  uid: string;
  displayName: string;
  username: string;
  email: string;
  photoUrl: string;
  bio: string;
  verified: boolean;
  role: 'user' | 'admin' | 'owner';
  createdAt?: number;
}

export interface ChatAttachment {
  id: string;
  name: string;
  mimeType: string;
  size: number;
  dataUrl?: string;
  textContent?: string;
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  createdAt: number;
  modelUsed?: string;
  attachments?: ChatAttachment[];
}

export interface Conversation {
  id: string;
  title: string;
  modelTier: ModelTierKey;
  createdAt: number;
  updatedAt: number;
  messages: ChatMessage[];
}

export interface AiMemoryItem {
  id: string;
  content: string;
  category: string;
  source: 'auto' | 'manual' | 'android' | 'web';
  createdAt: number;
  updatedAt: number;
}

// Coding Studio
export interface CodingFile {
  path: string;
  language: string;
  content: string;
}

export interface CodingChatTurn {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  createdAt: number;
}

export interface CodingProject {
  id: string;
  name: string;
  description: string;
  template: string;
  files: CodingFile[];
  chat: CodingChatTurn[];
  createdAt: number;
  updatedAt: number;
}

// Montage Studio
export interface Keyframe {
  id: string;
  timeMs: number;
  x: number; // -1..1 normalized offset
  y: number; // -1..1 normalized offset
  scale: number; // 0.1..5
  rotation: number; // degrees
  opacity: number; // 0..1
  easing: KeyframeEasing;
  cx1: number;
  cy1: number;
  cx2: number;
  cy2: number;
}

export interface EvaluatedTransform {
  x: number;
  y: number;
  scale: number;
  rotation: number;
  opacity: number;
}

export interface SpeedPoint {
  t: number; // 0..1
  speed: number; // 0.1..100
}

export interface ColorGrading {
  brightness: number; // -1..1
  contrast: number; // -1..1
  saturation: number; // -1..1
  exposure: number; // -1..1
  temperature: number; // -1..1
  vignette: number; // 0..1
  sharpen: number; // 0..1
  lut: string;
}

export interface ChromaKeyConfig {
  enabled: boolean;
  color: string;
  tolerance: number; // 0..1
  softness: number; // 0..1
}

export interface MontageClip {
  id: string;
  track: 'video' | 'pip';
  kind: 'video' | 'image';
  name: string;
  src: string; // object URL or data URL
  sourceDurationMs: number;
  trimStartMs: number;
  trimEndMs: number;
  startMs: number;
  durationMs: number;
  speed: number;
  speedCurve: SpeedPoint[];
  slowMo: SlowMoMode;
  reversed: boolean;
  muted: boolean;
  volume: number;
  flipH: boolean;
  flipV: boolean;
  rotation: number;
  stabilize: boolean;
  removeBg: boolean;
  removeBgTolerance: number;
  chromaKey: ChromaKeyConfig;
  grading: ColorGrading;
  keyframes: Keyframe[];
  motionTrackId?: string;
}

export interface AppliedEffect {
  id: string;
  effectId: string;
  startMs: number;
  durationMs: number;
  intensity: number;
  speed: number;
  dirDeg: number;
  tint: string;
}

export interface TextOverlay {
  id: string;
  text: string;
  templateId: string;
  fontFamily: string;
  fontSize: number;
  color: string;
  bgColor: string;
  strokeColor: string;
  strokeWidth: number;
  shadowColor: string;
  shadowRadius: number;
  bold: boolean;
  letterSpacing: number;
  animation: string;
  animSpeed: number;
  startMs: number;
  durationMs: number;
  x: number; // 0..1
  y: number; // 0..1
  scale: number;
  rotation: number;
  opacity: number;
  keyframes: Keyframe[];
  motionTrackId?: string;
}

export interface StickerOverlay {
  id: string;
  emoji: string;
  startMs: number;
  durationMs: number;
  x: number;
  y: number;
  scale: number;
  rotation: number;
  opacity: number;
  keyframes: Keyframe[];
  motionTrackId?: string;
}

export interface AudioClip {
  id: string;
  name: string;
  src: string;
  startMs: number;
  durationMs: number;
  volume: number;
  muted: boolean;
  fadeInMs: number;
  fadeOutMs: number;
  denoise: boolean;
  bassDb: number;
  trebleDb: number;
}

export interface MotionTrackSample {
  timeMs: number;
  x: number; // normalized center 0..1
  y: number;
  w: number;
  h: number;
  confidence: number;
}

export interface MotionTrackData {
  id: string;
  label: string;
  clipId: string;
  mode: 'sad' | 'face' | 'manual';
  samples: MotionTrackSample[];
}

export interface MontageProject {
  id: string;
  name: string;
  aspectRatio: AspectRatioKey;
  fps: number;
  watermarkEnabled: boolean;
  watermarkLabel: string;
  smartHdr: boolean;
  clips: MontageClip[];
  effects: AppliedEffect[];
  texts: TextOverlay[];
  stickers: StickerOverlay[];
  audios: AudioClip[];
  tracks: MotionTrackData[];
  beatMarkersMs: number[];
  updatedAt: number;
}

export interface BackgroundExportState {
  active: boolean;
  projectName: string;
  progress: number; // 0..100
  statusText: string;
  downloadUrl?: string;
  fileName?: string;
  error?: string;
}

// Catalog JSON shapes (matching sham-ai-web/src/data/catalogs.json)
export interface EffectCategory {
  enumKey: string;
  key: string;
  titleAr: string;
  titleEn: string;
  order: number;
}

export interface EffectTheme {
  number: number;
  key: string;
  titleAr: string;
  titleEn: string;
  categories: string[];
  keywords: string[];
}

export interface EffectPreset {
  id: string;
  titleAr: string;
  titleEn: string;
  subAr: string;
  subEn: string;
  category: string;
  rendererKey: string;
  tint: string;
  intensity: number;
  speed: number;
  dirDeg: number;
  durMs: number;
  dirMode: string;
}

export interface TextCategory {
  enumKey: string;
  key: string;
  titleAr: string;
  titleEn: string;
}

export interface TextTemplate {
  id: string;
  category: string;
  titleAr: string;
  titleEn: string;
  sampleAr: string;
  sampleEn: string;
  fontKey: string;
  animation: string;
  textColor: string;
  bgColor: string;
  strokeColor: string;
  strokeWidth: number;
  fontSize: number;
  letterSpacing: number;
  bold: boolean;
  shadowColor: string;
  shadowRadius: number;
  animSpeed: number;
  durationMs: number;
  beatSync: boolean;
}

export interface FontCategory {
  enumKey: string;
  key: string;
  titleAr: string;
  titleEn: string;
  isArabic: boolean;
}

export interface FontEntry {
  key: string;
  nameAr: string;
  nameEn: string;
  category: string;
  file: string;
  family: string;
  tashkeel: boolean;
  sampleEn: string;
}

export interface CatalogData {
  effectCategories: EffectCategory[];
  effectThemes: EffectTheme[];
  effects: EffectPreset[];
  textCategories: TextCategory[];
  textTemplates: TextTemplate[];
  fontCategories: FontCategory[];
  fonts: FontEntry[];
}

// Daily & Merchant & Maps
export interface NoteItem {
  id: string;
  title: string;
  content: string;
  updatedAt: number;
}

export interface ReminderItem {
  id: string;
  title: string;
  dueAt: string;
  done: boolean;
}

export interface ExpenseItem {
  id: string;
  title: string;
  amount: number;
  currency: string;
  category: string;
  createdAt: number;
}

export interface VaultEntry {
  id: string;
  site: string;
  username: string;
  password: string;
  note: string;
}

export interface EncryptedVaultBlob {
  salt: string;
  iv: string;
  cipher: string;
  updatedAt: number;
}

export interface MerchantProduct {
  id: string;
  name: string;
  sku: string;
  price: number;
  stock: number;
}

export interface MerchantSale {
  id: string;
  customer: string;
  items: { productId: string; name: string; qty: number; price: number }[];
  total: number;
  currency: string;
  createdAt: number;
}

export interface MerchantDebt {
  id: string;
  person: string;
  kind: 'receivable' | 'payable';
  amount: number;
  currency: string;
  note: string;
  settled: boolean;
  updatedAt: number;
}

export interface SavedPlace {
  id: string;
  name: string;
  lat: number;
  lon: number;
  note?: string;
}

export interface ApkReleaseInfo {
  appName: string;
  packageName: string;
  versionName: string;
  versionCode: number;
  fileSizeBytes: number;
  releaseDate: string;
  sha256: string;
  changelogAr: string;
  changelogEn: string;
  apkUrl: string | null;
  minAndroidVersion?: string;
}
