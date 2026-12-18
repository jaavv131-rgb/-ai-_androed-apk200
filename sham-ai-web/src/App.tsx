import { lazy, Suspense } from 'react';
import { AppProvider, useApp } from './context/AppContext';
import { Shell } from './components/Shell';
import { LoginApprovalGate } from './components/LoginApprovalGate';
import HomeChatPage from './pages/HomeChatPage';
import LibraryPage from './pages/LibraryPage';
import AgentsHubPage from './pages/AgentsHubPage';
import { AccountInfoPage, AuthPortalPage, OtherUserProfilePage, ProfilePage } from './pages/AuthAndAccountPages';

const CommandPage = lazy(() => import('./pages/CommandPage'));
const ProgrammerStudioPage = lazy(() => import('./pages/ProgrammerStudioPage'));
const MontageStudioPage = lazy(() => import('./pages/MontageStudioPage'));
const DownloadAppPage = lazy(() => import('./pages/DownloadAppPage'));

const VoiceAssistantPage = lazy(() => import('./pages/VoiceAndVisionPages').then((m) => ({ default: m.VoiceAssistantPage })));
const VisionScreenPage = lazy(() => import('./pages/VoiceAndVisionPages').then((m) => ({ default: m.VisionScreenPage })));
const SmartSearchPage = lazy(() => import('./pages/BrowserAndMapsPages').then((m) => ({ default: m.SmartSearchPage })));
const SmartBrowserPage = lazy(() => import('./pages/BrowserAndMapsPages').then((m) => ({ default: m.SmartBrowserPage })));
const ShamMapsPage = lazy(() => import('./pages/BrowserAndMapsPages').then((m) => ({ default: m.ShamMapsPage })));
const MediaStudioPage = lazy(() => import('./pages/MediaAndFilesPages').then((m) => ({ default: m.MediaStudioPage })));
const FilesManagerPage = lazy(() => import('./pages/MediaAndFilesPages').then((m) => ({ default: m.FilesManagerPage })));
const DailyToolsPage = lazy(() => import('./pages/ToolsAndMerchantPages').then((m) => ({ default: m.DailyToolsPage })));
const MerchantModePage = lazy(() => import('./pages/ToolsAndMerchantPages').then((m) => ({ default: m.MerchantModePage })));
const DeviceToolsPage = lazy(() => import('./pages/ToolsAndMerchantPages').then((m) => ({ default: m.DeviceToolsPage })));
const SocialFeedPage = lazy(() => import('./pages/CommunityAndSocialPages').then((m) => ({ default: m.SocialFeedPage })));
const ShamChatPage = lazy(() => import('./pages/CommunityAndSocialPages').then((m) => ({ default: m.ShamChatPage })));
const SocialHubPage = lazy(() => import('./pages/CommunityAndSocialPages').then((m) => ({ default: m.SocialHubPage })));
const SettingsPage = lazy(() => import('./pages/SettingsStorageSupportPages').then((m) => ({ default: m.SettingsPage })));
const FontsAppearancePage = lazy(() => import('./pages/SettingsStorageSupportPages').then((m) => ({ default: m.FontsAppearancePage })));
const SmartStoragePage = lazy(() => import('./pages/SettingsStorageSupportPages').then((m) => ({ default: m.SmartStoragePage })));
const SupportReportsPage = lazy(() => import('./pages/SettingsStorageSupportPages').then((m) => ({ default: m.SupportReportsPage })));
const AdminPanelPage = lazy(() => import('./pages/SettingsStorageSupportPages').then((m) => ({ default: m.AdminPanelPage })));

function RouterView() {
  const { route } = useApp();
  switch (route) {
    case 'home': return <HomeChatPage />;
    case 'library': return <LibraryPage />;
    case 'command': return <CommandPage />;
    case 'profile': return <ProfilePage />;
    case 'other_profile': return <OtherUserProfilePage />;
    case 'auth_portal': return <AuthPortalPage />;
    case 'account_info': return <AccountInfoPage />;
    case 'agents_hub': return <AgentsHubPage />;
    case 'coding_lab': return <ProgrammerStudioPage />;
    case 'video_editor': return <MontageStudioPage />;
    case 'voice_assistant': return <VoiceAssistantPage />;
    case 'vision_screen': return <VisionScreenPage />;
    case 'smart_search': return <SmartSearchPage />;
    case 'smart_browser': return <SmartBrowserPage />;
    case 'sham_maps': return <ShamMapsPage />;
    case 'media_studio': return <MediaStudioPage />;
    case 'files_manager': return <FilesManagerPage />;
    case 'daily_tools': return <DailyToolsPage />;
    case 'merchant_mode': return <MerchantModePage />;
    case 'device_tools': return <DeviceToolsPage />;
    case 'social_feed': return <SocialFeedPage />;
    case 'sham_chat': return <ShamChatPage />;
    case 'social_hub': return <SocialHubPage />;
    case 'settings': return <SettingsPage />;
    case 'fonts_appearance': return <FontsAppearancePage />;
    case 'smart_storage': return <SmartStoragePage />;
    case 'support_reports': return <SupportReportsPage />;
    case 'admin_panel': return <AdminPanelPage />;
    case 'download_app': return <DownloadAppPage />;
    default: return <HomeChatPage />;
  }
}

function GatedApp() {
  const { isConfigured, approvalStatus, isOwner, pendingLoginCount, route, navigate } = useApp();
  if (!isConfigured || approvalStatus !== 'approved') {
    return <LoginApprovalGate />;
  }
  return (
    <Shell>
      {isOwner && pendingLoginCount > 0 && route !== 'admin_panel' && (
        <div
          role="button"
          tabIndex={0}
          onClick={() => navigate('admin_panel')}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ' ') navigate('admin_panel');
          }}
          style={{
            margin: '12px 16px 0',
            padding: '10px 14px',
            borderRadius: 12,
            border: '1px solid rgba(245,158,11,0.75)',
            background: 'rgba(245,158,11,0.12)',
            color: '#fef3c7',
            cursor: 'pointer',
            textAlign: 'center',
            fontSize: '0.9rem',
          }}
        >
          لديك {pendingLoginCount} طلب تسجيل دخول بانتظار موافقتك — اضغط لفتح لوحة الإدارة
        </div>
      )}
      <Suspense fallback={<div style={{ padding: 36, textAlign: 'center', color: 'var(--text-muted)' }}>Sham AI…</div>}>
        <RouterView />
      </Suspense>
    </Shell>
  );
}

export default function App() {
  return (
    <AppProvider>
      <GatedApp />
    </AppProvider>
  );
}
