import {
  CheckSquare,
  Code2,
  Cpu,
  Download,
  Eye,
  Film,
  FolderOpen,
  Globe,
  HardDrive,
  Image as ImageIcon,
  LifeBuoy,
  MapPin,
  MessageCircle,
  Mic,
  Search,
  Share2,
  Shield,
  Store,
  Terminal,
  Type,
  Users,
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { HUB_TILES, t } from '../lib/i18n';

function renderIcon(name: string) {
  const map: Record<string, React.ReactNode> = {
    code: <Code2 size={20} />,
    film: <Film size={20} />,
    image: <ImageIcon size={20} />,
    terminal: <Terminal size={20} />,
    mic: <Mic size={20} />,
    eye: <Eye size={20} />,
    search: <Search size={20} />,
    globe: <Globe size={20} />,
    map: <MapPin size={20} />,
    folder: <FolderOpen size={20} />,
    check: <CheckSquare size={20} />,
    store: <Store size={20} />,
    cpu: <Cpu size={20} />,
    harddrive: <HardDrive size={20} />,
    users: <Users size={20} />,
    message: <MessageCircle size={20} />,
    share: <Share2 size={20} />,
    type: <Type size={20} />,
    download: <Download size={20} />,
    life: <LifeBuoy size={20} />,
    shield: <Shield size={20} />,
  };
  return map[name] ?? <Terminal size={20} />;
}

const GROUPS = [
  { key: 'studios', ar: 'الاستوديوهات الإبداعية', en: 'Creative Studios' },
  { key: 'ai', ar: 'وكلاء الذكاء الاصطناعي', en: 'AI Agents' },
  { key: 'tools', ar: 'الأدوات والإنتاجية', en: 'Tools & Productivity' },
  { key: 'community', ar: 'المجتمع والتواصل', en: 'Community & Social' },
  { key: 'system', ar: 'النظام والتطبيق', en: 'System & App' },
] as const;

export default function AgentsHubPage() {
  const { lang, navigate, isAdmin } = useApp();

  return (
    <div className="page-container stack">
      <div className="page-header">
        <div>
          <h1 className="page-title">{t(lang, 'جميع أقسام Sham AI', 'All Sham AI Sections')}</h1>
          <p className="page-subtitle">{t(lang, 'النسخة المستنسخة الكاملة من جميع شاشات وأدوات تطبيق Sham AI على الويب', 'Complete web clone of all Sham AI Android screens & tools')}</p>
        </div>
      </div>

      {GROUPS.map((g) => {
        const tiles = HUB_TILES.filter((x) => x.category === g.key && (x.route !== 'admin_panel' || isAdmin));
        return (
          <section key={g.key} className="stack-sm">
            <h2 className="section-title">{lang === 'en' ? g.en : g.ar}</h2>
            <div className="grid-3">
              {tiles.map((tile) => (
                <button key={tile.route} type="button" className="hub-tile" onClick={() => navigate(tile.route)}>
                  <div className="row-between" style={{ width: '100%' }}>
                    <div className="hub-icon">{renderIcon(tile.icon)}</div>
                    {tile.badge && <span className="badge">{tile.badge}</span>}
                  </div>
                  <div style={{ fontWeight: 800, color: 'var(--text-bright)' }}>
                    {lang === 'en' ? tile.titleEn : tile.titleAr}
                  </div>
                  <div className="muted" style={{ fontSize: '0.8rem' }}>
                    {lang === 'en' ? tile.descEn : tile.descAr}
                  </div>
                </button>
              ))}
            </div>
          </section>
        );
      })}
    </div>
  );
}
