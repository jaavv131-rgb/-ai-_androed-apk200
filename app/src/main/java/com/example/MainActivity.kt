package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.remote.LoginApprovalStatus
import com.example.data.remote.LoginApprovalUiState
import com.example.di.ShamContainer
import com.example.security.configureAppCheck
import com.example.service.ShamNotificationHelper
import com.example.service.ShamSyncWorker
import com.example.sync.OfflineSyncManager
import com.example.ui.components.ShamBackgroundScaffoldSurface
import com.example.ui.components.ShamIntroSplashOverlay
import com.example.ui.components.ShamUnifiedIcon
import com.example.ui.components.acquireGoogleIdToken
import com.example.ui.components.attemptAutoSignIn
import com.example.ui.components.signOutGoogle
import com.example.ui.screens.AccountInfoScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AgentsHubScreen
import com.example.ui.screens.AuthPortalScreen
import com.example.ui.screens.BrowserAndSearchScreen
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.DailyToolsScreen
import com.example.ui.screens.FilesManagerScreen
import com.example.ui.screens.FontsAppearanceScreen
import com.example.ui.screens.HomeAndChatScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LoginApprovalGateScreen
import com.example.ui.screens.MediaStudioScreen
import com.example.ui.screens.MerchantModeScreen
import com.example.ui.screens.OtherUserProfileScreen
import com.example.ui.screens.PhoneControlScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsAndSupportScreen
import com.example.ui.screens.ShamChatScreen
import com.example.ui.screens.ShamCommandScreen
import com.example.ui.screens.ShamMapsScreen
import com.example.ui.screens.ShamReportDialog
import com.example.ui.screens.ShamSmartStorageScreen
import com.example.ui.screens.ShamVisionScreen
import com.example.ui.screens.SocialFeedScreen
import com.example.ui.screens.SocialHubScreen
import com.example.ui.screens.SupportAndReportsScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.WebsiteLinkScreen
import com.example.ui.theme.ShamAITheme
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.ui.theme.ShamWarning
import com.example.video.VideoExportState
import com.example.viewmodel.AccountManagementViewModel
import com.example.viewmodel.AdminPanelViewModel
import com.example.viewmodel.CodingStudioViewModel
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamAuthViewModel
import com.example.viewmodel.ShamCommunityViewModel
import com.example.viewmodel.ShamMapsViewModel
import com.example.viewmodel.SmartStorageViewModel
import com.example.viewmodel.SocialFeedViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.example.viewmodel.VideoEditorViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object ShamRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val COMMAND = "sham_command"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val AUTH = "auth_portal"
    const val ACCOUNT_INFO = "account_info"
    const val AGENTS = "agents"
    const val FONTS = "fonts_appearance"
    const val VOICE = "voice"
    const val VISION = "vision"
    const val BROWSER = "browser"
    const val BROWSER_SEARCH = "browser_search"
    const val MEDIA_STUDIO = "media_studio"
    const val VIDEO_EDITOR = "video_editor"
    const val FILES = "files"
    const val PHONE_CONTROL = "phone_control"
    const val CODING_LAB = "coding_lab"
    const val DAILY_TOOLS = "daily_tools"
    const val MERCHANT = "merchant"
    const val SOCIAL_HUB = "social_hub"
    const val SHAM_CHAT = "sham_chat"
    const val MAPS = "maps"
    const val ADMIN_PANEL = "admin_panel"
    const val SUPPORT_CENTER = "support_center"
    const val REPORTS = "reports"
    const val SMART_STORAGE = "smart_storage"
    const val SOCIAL_FEED = "social_feed"
    const val WEBSITE_LINK = "website_link"
    const val USER_PROFILE = "user_profile/{uid}"
    fun userProfile(uid: String): String = "user_profile/$uid"
}

private data class BottomNavDest(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private val latestIntentFlow = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure App Check immediately before setContent or any Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        latestIntentFlow.value = intent
        ShamNotificationHelper.ensureChannels(applicationContext)

        val container = ShamContainer(applicationContext)

        setContent {
            val scope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(this@MainActivity) }
            var currentUserId by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }
            var showColdLaunchSplash by rememberSaveable { mutableStateOf(true) }
            var approvalRetryNonce by remember { mutableIntStateOf(0) }
            var isGateSigningIn by remember { mutableStateOf(false) }
            var gateAuthError by remember { mutableStateOf<String?>(null) }
            val incomingIntent by latestIntentFlow.collectAsStateWithLifecycle()

            val notificationPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ -> }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUserId = auth.currentUser?.uid
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            LaunchedEffect(Unit) {
                attemptAutoSignIn(
                    context = this@MainActivity,
                    credentialManager = credentialManager,
                    onAuthSuccess = { currentUserId = Firebase.auth.currentUser?.uid },
                    onUnauthenticated = { /* Remains on fail-closed Google login gate */ },
                    scope = scope
                )
            }

            val approvalState by remember(currentUserId, approvalRetryNonce) {
                container.loginApprovalRepository.observeMyApprovalState(currentUserId)
            }.collectAsStateWithLifecycle(
                initialValue = if (currentUserId == null) LoginApprovalUiState.SignedOut else LoginApprovalUiState.Loading
            )
            val isApproved = currentUserId != null && approvalState is LoginApprovalUiState.Approved

            LaunchedEffect(currentUserId, isApproved) {
                if (isApproved) {
                    runCatching { container.shamContactsRepository.ensureProfileAndDirectoryBootstrapped() }
                    ShamSyncWorker.schedulePeriodicSync(applicationContext)
                    ShamNotificationHelper.scheduleBackgroundSync(applicationContext)
                    runCatching { container.offlineSyncManager.drainQueue() }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    if (currentUserId == null) {
                        container.settingsStore.clearDeviceSessionEpoch()
                    }
                    // Immediately cancel all feature ViewModel scopes & Firestore listeners when unapproved or revoked
                    viewModelStore.clear()
                }
            }

            if (!isApproved) {
                val firebaseUser = Firebase.auth.currentUser
                ShamAITheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LoginApprovalGateScreen(
                            state = if (currentUserId == null) LoginApprovalUiState.SignedOut else approvalState,
                            userDisplayName = firebaseUser?.displayName,
                            userEmail = firebaseUser?.email,
                            userPhotoUrl = firebaseUser?.photoUrl?.toString(),
                            isSigningIn = isGateSigningIn,
                            authError = gateAuthError,
                            onGoogleSignInClick = {
                                if (isGateSigningIn) return@LoginApprovalGateScreen
                                isGateSigningIn = true
                                gateAuthError = null
                                acquireGoogleIdToken(
                                    context = this@MainActivity,
                                    credentialManager = credentialManager,
                                    onTokenReceived = { token ->
                                        scope.launch {
                                            container.shamAuthRepository.completeGoogleAuth(token)
                                                .onSuccess {
                                                    gateAuthError = null
                                                    currentUserId = Firebase.auth.currentUser?.uid
                                                    approvalRetryNonce++
                                                }
                                                .onFailure { err ->
                                                    gateAuthError = err.localizedMessage ?: "فشل تسجيل الدخول بحساب Google."
                                                }
                                            isGateSigningIn = false
                                        }
                                    },
                                    onError = { msg ->
                                        gateAuthError = msg
                                        isGateSigningIn = false
                                    },
                                    scope = scope,
                                    onCancelled = { isGateSigningIn = false }
                                )
                            },
                            onRetry = {
                                gateAuthError = null
                                approvalRetryNonce++
                            },
                            onSignOut = {
                                gateAuthError = null
                                isGateSigningIn = false
                                signOutGoogle(credentialManager, scope) {
                                    currentUserId = Firebase.auth.currentUser?.uid
                                }
                            }
                        )

                        ShamIntroSplashOverlay(
                            visible = showColdLaunchSplash,
                            onFinished = { showColdLaunchSplash = false }
                        )
                    }
                }
                return@setContent
            }

            val sessionKey = currentUserId ?: return@setContent
            key("approved_$sessionKey") {
                val mainVm: MainAppViewModel = viewModel(
                    key = "main_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return MainAppViewModel(container, currentUserId) as T
                        }
                    }
                )
                val toolsVm: ToolsWorkspaceViewModel = viewModel(
                    key = "tools_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return ToolsWorkspaceViewModel(container, currentUserId) as T
                        }
                    }
                )
                val communityVm: ShamCommunityViewModel = viewModel(
                    key = "community_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return ShamCommunityViewModel(container, currentUserId) as T
                        }
                    }
                )
                val codingStudioVm: CodingStudioViewModel = viewModel(
                    key = "coding_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return CodingStudioViewModel(container, currentUserId) as T
                        }
                    }
                )
                val accountVm: AccountManagementViewModel = viewModel(
                    key = "account_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return AccountManagementViewModel(container, currentUserId) as T
                        }
                    }
                )
                val shamAuthVm: ShamAuthViewModel = viewModel(
                    key = "auth_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return ShamAuthViewModel(container) as T
                        }
                    }
                )
                val mapsVm: ShamMapsViewModel = viewModel(
                    key = "maps_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return ShamMapsViewModel(container) as T
                        }
                    }
                )
                val adminVm: AdminPanelViewModel = viewModel(
                    key = "admin_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return AdminPanelViewModel(container, currentUserId) as T
                        }
                    }
                )
                val videoEditorVm: VideoEditorViewModel = viewModel(
                    key = "video_editor_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return VideoEditorViewModel(container, currentUserId) as T
                        }
                    }
                )
                val smartStorageVm: SmartStorageViewModel = viewModel(
                    key = "smart_storage_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return SmartStorageViewModel(container.smartStorageEngine) as T
                        }
                    }
                )
                val socialFeedVm: SocialFeedViewModel = viewModel(
                    key = "social_feed_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return SocialFeedViewModel(container, currentUserId) as T
                        }
                    }
                )
                val settings by mainVm.settings.collectAsStateWithLifecycle()
                val observedProfile by communityVm.myUserProfile.collectAsStateWithLifecycle()

                LaunchedEffect(currentUserId, observedProfile?.minSessionEpoch) {
                    val uid = currentUserId ?: return@LaunchedEffect
                    val remoteEpoch = observedProfile?.minSessionEpoch ?: return@LaunchedEffect
                    val invalidated = container.accountManagementRepository
                        .checkAndSyncLocalSessionEpoch(remoteEpoch, uid)
                    if (invalidated) {
                        container.settingsStore.clearDeviceSessionEpoch()
                        signOutGoogle(CredentialManager.create(this@MainActivity), scope) {
                            currentUserId = Firebase.auth.currentUser?.uid
                        }
                        Toast.makeText(
                            applicationContext,
                            "تم تسجيل الخروج من هذا الجهاز لأنك أنهيت الجلسات من جهاز آخر.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                ShamAITheme(typographyPrefs = settings.typography) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ShamAppShell(
                            container = container,
                            mainViewModel = mainVm,
                            toolsViewModel = toolsVm,
                            communityViewModel = communityVm,
                            codingStudioViewModel = codingStudioVm,
                            videoEditorViewModel = videoEditorVm,
                            accountViewModel = accountVm,
                            shamAuthViewModel = shamAuthVm,
                            mapsViewModel = mapsVm,
                            adminViewModel = adminVm,
                            smartStorageViewModel = smartStorageVm,
                            socialFeedViewModel = socialFeedVm,
                            offlineSyncManager = container.offlineSyncManager,
                            incomingIntent = incomingIntent,
                            onIntentConsumed = { latestIntentFlow.value = null },
                            onRefreshAuth = { currentUserId = Firebase.auth.currentUser?.uid }
                        )

                        ShamIntroSplashOverlay(
                            visible = showColdLaunchSplash,
                            onFinished = { showColdLaunchSplash = false }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntentFlow.value = intent
    }
}

@Composable
private fun ShamAppShell(
    container: ShamContainer,
    mainViewModel: MainAppViewModel,
    toolsViewModel: ToolsWorkspaceViewModel,
    communityViewModel: ShamCommunityViewModel,
    codingStudioViewModel: CodingStudioViewModel,
    videoEditorViewModel: VideoEditorViewModel,
    accountViewModel: AccountManagementViewModel,
    shamAuthViewModel: ShamAuthViewModel,
    mapsViewModel: ShamMapsViewModel,
    adminViewModel: AdminPanelViewModel,
    smartStorageViewModel: SmartStorageViewModel,
    socialFeedViewModel: SocialFeedViewModel,
    offlineSyncManager: OfflineSyncManager,
    incomingIntent: Intent?,
    onIntentConsumed: () -> Unit,
    onRefreshAuth: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ShamRoutes.HOME
    val isAdmin by communityViewModel.isAdmin.collectAsStateWithLifecycle()
    val isPlatformOwner by adminViewModel.isPlatformOwner.collectAsStateWithLifecycle()
    val loginRequests by adminViewModel.loginRequests.collectAsStateWithLifecycle()
    val pendingLoginCount by adminViewModel.pendingLoginRequestsCount.collectAsStateWithLifecycle()
    val exportState by container.videoExportManager.state.collectAsStateWithLifecycle()
    val activeExportTitle by container.videoExportManager.activeProjectTitle.collectAsStateWithLifecycle()
    var pendingReportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingAdminTab by remember { mutableStateOf<String?>(null) }
    var dismissedPendingBannerCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(isPlatformOwner, adminViewModel.currentUserId, loginRequests) {
        val ownerUid = adminViewModel.currentUserId
        if (isPlatformOwner && !ownerUid.isNullOrBlank()) {
            val pendingTriples = loginRequests
                .filter { it.approvalStatus == LoginApprovalStatus.PENDING }
                .map { Triple(it.effectiveUid, it.displayName, it.email) }
            ShamNotificationHelper.notifyNewPendingLoginRequests(
                context = container.appContext,
                ownerUid = ownerUid,
                pendingRequests = pendingTriples
            )
        }
    }

    val primaryTabs = remember {
        listOf(
            BottomNavDest(ShamRoutes.HOME, "المحادثة", Icons.AutoMirrored.Outlined.Chat, "nav_home"),
            BottomNavDest(ShamRoutes.LIBRARY, "المكتبة", Icons.Outlined.BookmarkBorder, "nav_library"),
            BottomNavDest(ShamRoutes.COMMAND, "Command", Icons.Outlined.Terminal, "nav_command"),
            BottomNavDest(ShamRoutes.PROFILE, "الملف الشخصي", Icons.Outlined.Person, "nav_profile"),
            BottomNavDest(ShamRoutes.SETTINGS, "الإعدادات", Icons.Outlined.Settings, "nav_settings")
        )
    }
    val showPrimaryBar = currentRoute in primaryTabs.map { it.route }

    val navigateToRoute: (String) -> Unit = { route ->
        if (route in primaryTabs.map { it.route }) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val dataUri = intent.data
        if (dataUri != null && dataUri.scheme == "shamai" && dataUri.host == "oauth") {
            toolsViewModel.handleSocialOAuthCallback(dataUri)
            navigateToRoute(ShamRoutes.SOCIAL_HUB)
            onIntentConsumed()
            return@LaunchedEffect
        }
        if (dataUri != null && dataUri.scheme == "shamai" && dataUri.host == "link") {
            navigateToRoute(ShamRoutes.WEBSITE_LINK)
            onIntentConsumed()
            return@LaunchedEffect
        }
        val targetRoute = intent.getStringExtra("sham_target_route")
        if (!targetRoute.isNullOrBlank()) {
            val adminTabExtra = intent.getStringExtra("sham_admin_tab")
            if (targetRoute == ShamRoutes.ADMIN_PANEL && !adminTabExtra.isNullOrBlank()) {
                pendingAdminTab = adminTabExtra
            }
            when (targetRoute) {
                ShamRoutes.SHAM_CHAT,
                ShamRoutes.MAPS,
                ShamRoutes.ADMIN_PANEL,
                ShamRoutes.SUPPORT_CENTER,
                ShamRoutes.REPORTS,
                ShamRoutes.SOCIAL_HUB,
                ShamRoutes.SOCIAL_FEED,
                ShamRoutes.WEBSITE_LINK,
                ShamRoutes.SMART_STORAGE -> navigateToRoute(targetRoute)
            }
            intent.removeExtra("sham_target_route")
            intent.removeExtra("sham_admin_tab")
            onIntentConsumed()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 840.dp

        ShamBackgroundScaffoldSurface {
            Row(modifier = Modifier.fillMaxSize()) {
                if (isWideScreen && showPrimaryBar) {
                    NavigationRail(
                        containerColor = ShamSurfaceDark,
                        contentColor = ShamEmerald
                    ) {
                        primaryTabs.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToRoute(dest.route) },
                                icon = {
                                    ShamUnifiedIcon(
                                        icon = dest.icon,
                                        contentDescription = dest.label,
                                        boxSize = 30.dp,
                                        selected = selected,
                                        tint = if (selected) ShamEmeraldBright else ShamEmerald
                                    )
                                },
                                label = {
                                    Text(
                                        dest.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ShamEmeraldBright,
                                    selectedTextColor = ShamEmerald,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = ShamEmerald,
                                    unselectedTextColor = ShamSilverMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
                    bottomBar = {
                        if (!isWideScreen && showPrimaryBar) {
                            Column {
                                HorizontalDivider(thickness = 0.8.dp, color = ShamEmerald.copy(alpha = 0.18f))
                                NavigationBar(
                                    containerColor = ShamSurfaceDark,
                                    tonalElevation = 2.dp
                                ) {
                                    primaryTabs.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToRoute(dest.route) },
                                            icon = {
                                                ShamUnifiedIcon(
                                                    icon = dest.icon,
                                                    contentDescription = dest.label,
                                                    boxSize = 28.dp,
                                                    selected = selected,
                                                    tint = if (selected) ShamEmeraldBright else ShamEmerald
                                                )
                                            },
                                            label = {
                                                Text(
                                                    dest.label,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = ShamEmeraldBright,
                                                selectedTextColor = ShamEmerald,
                                                indicatorColor = Color.Transparent,
                                                unselectedIconColor = ShamEmerald,
                                                unselectedTextColor = ShamSilverMuted
                                            ),
                                            modifier = Modifier.testTag(dest.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding()
                    ) {
                        val openAuth: () -> Unit = { navigateToRoute(ShamRoutes.AUTH) }
                        val popBack: () -> Unit = { navController.popBackStack() }

                        NavHost(
                            navController = navController,
                            startDestination = ShamRoutes.HOME,
                            enterTransition = { fadeIn() },
                            exitTransition = { fadeOut() }
                        ) {
                            composable(ShamRoutes.HOME) {
                                HomeAndChatScreen(
                                    viewModel = mainViewModel,
                                    onNavigate = navigateToRoute,
                                    onOpenUrlInBrowser = { url ->
                                        toolsViewModel.addTab(url)
                                        navController.navigate(ShamRoutes.BROWSER)
                                    },
                                    syncManager = offlineSyncManager
                                )
                            }
                            composable(ShamRoutes.LIBRARY) {
                                LibraryScreen(
                                    viewModel = mainViewModel,
                                    onOpenConversation = { convId ->
                                        mainViewModel.selectConversation(convId)
                                        navigateToRoute(ShamRoutes.HOME)
                                    },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.COMMAND) {
                                ShamCommandScreen(viewModel = mainViewModel, onBack = popBack)
                            }
                            composable(ShamRoutes.PROFILE) {
                                ProfileScreen(
                                    mainViewModel = mainViewModel,
                                    communityViewModel = communityViewModel,
                                    socialFeedViewModel = socialFeedViewModel,
                                    onOpenAgentsHub = { navigateToRoute(ShamRoutes.AGENTS) },
                                    onOpenFonts = { navController.navigate(ShamRoutes.FONTS) },
                                    onOpenLibrary = { navigateToRoute(ShamRoutes.LIBRARY) },
                                    onOpenShamChat = { navigateToRoute(ShamRoutes.SHAM_CHAT) },
                                    onOpenSocialFeed = { navigateToRoute(ShamRoutes.SOCIAL_FEED) },
                                    onOpenSmartStorage = { navigateToRoute(ShamRoutes.SMART_STORAGE) },
                                    onOpenSupport = { navigateToRoute(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenAccountInfo = { navigateToRoute(ShamRoutes.ACCOUNT_INFO) },
                                    onAuthChanged = onRefreshAuth,
                                    onOpenUserProfile = { targetUid ->
                                        if (targetUid.isNotBlank()) navController.navigate(ShamRoutes.userProfile(targetUid))
                                    }
                                )
                            }
                            composable(ShamRoutes.AUTH) {
                                AuthPortalScreen(
                                    viewModel = shamAuthViewModel,
                                    onAuthenticated = {
                                        onRefreshAuth()
                                        navController.popBackStack()
                                    },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.ACCOUNT_INFO) {
                                AccountInfoScreen(
                                    viewModel = accountViewModel,
                                    onAuthChanged = onRefreshAuth,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.AGENTS) {
                                AgentsHubScreen(
                                    viewModel = mainViewModel,
                                    isAdmin = isAdmin,
                                    onNavigate = navigateToRoute,
                                    onBack = popBack,
                                    pendingLoginRequestsCount = if (isPlatformOwner) pendingLoginCount else 0
                                )
                            }
                            composable(ShamRoutes.SETTINGS) {
                                SettingsAndSupportScreen(
                                    mainViewModel = mainViewModel,
                                    toolsViewModel = toolsViewModel,
                                    onOpenFontsScreen = { navController.navigate(ShamRoutes.FONTS) },
                                    onOpenMerchantScreen = { navController.navigate(ShamRoutes.MERCHANT) },
                                    onOpenSupportCenter = { navController.navigate(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenReportsCenter = { navController.navigate(ShamRoutes.REPORTS) },
                                    onOpenAccountInfo = { navController.navigate(ShamRoutes.ACCOUNT_INFO) },
                                    onOpenAuthPortal = openAuth,
                                    onOpenSmartStorage = { navigateToRoute(ShamRoutes.SMART_STORAGE) },
                                    onOpenWebsiteLink = { navigateToRoute(ShamRoutes.WEBSITE_LINK) },
                                    syncManager = offlineSyncManager,
                                    onAuthChanged = onRefreshAuth,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.WEBSITE_LINK) {
                                WebsiteLinkScreen(
                                    repository = container.websiteLinkRepository,
                                    syncMessageFlow = mainViewModel.syncMessage,
                                    isOnline = { mainViewModel.isOnline() },
                                    onSyncNow = { mainViewModel.syncNow() },
                                    onOpenAuthPortal = openAuth,
                                    onMemoryChanged = { mainViewModel.refreshAiMemoryCache() },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.FONTS) {
                                FontsAppearanceScreen(
                                    viewModel = mainViewModel,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.VOICE) {
                                VoiceAssistantScreen(
                                    viewModel = mainViewModel,
                                    onNavigateRoute = navigateToRoute,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.VISION) {
                                ShamVisionScreen(viewModel = mainViewModel, onBack = popBack)
                            }
                            composable(ShamRoutes.BROWSER) {
                                BrowserAndSearchScreen(
                                    viewModel = toolsViewModel,
                                    initialSearchTab = false,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.BROWSER_SEARCH) {
                                BrowserAndSearchScreen(
                                    viewModel = toolsViewModel,
                                    initialSearchTab = true,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.MEDIA_STUDIO) {
                                MediaStudioScreen(
                                    viewModel = toolsViewModel,
                                    onOpenVideoEditor = { navController.navigate(ShamRoutes.VIDEO_EDITOR) },
                                    onOpenReport = { type, id -> pendingReportTarget = type to id },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.VIDEO_EDITOR) {
                                VideoEditorScreen(
                                    viewModel = videoEditorViewModel,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.FILES) {
                                FilesManagerScreen(
                                    viewModel = toolsViewModel,
                                    onOpenReport = { type, id -> pendingReportTarget = type to id },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.PHONE_CONTROL) {
                                PhoneControlScreen(onBack = popBack)
                            }
                            composable(ShamRoutes.CODING_LAB) {
                                CodingStudioScreen(viewModel = codingStudioViewModel, onBack = popBack)
                            }
                            composable(ShamRoutes.DAILY_TOOLS) {
                                DailyToolsScreen(
                                    viewModel = toolsViewModel,
                                    container = container,
                                    onOpenFilesScreen = { navController.navigate(ShamRoutes.FILES) },
                                    onOpenMediaCompressor = { navController.navigate(ShamRoutes.MEDIA_STUDIO) },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.MERCHANT) {
                                MerchantModeScreen(
                                    viewModel = toolsViewModel,
                                    container = container,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.SOCIAL_HUB) {
                                SocialHubScreen(viewModel = toolsViewModel, onBack = popBack)
                            }
                            composable(ShamRoutes.SHAM_CHAT) {
                                ShamChatScreen(
                                    viewModel = communityViewModel,
                                    onOpenSupport = { navigateToRoute(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenReport = { targetType, targetId ->
                                        pendingReportTarget = targetType to targetId
                                    },
                                    onOpenLocationInMaps = { lat, lng, label ->
                                        mapsViewModel.focusExternalLocation(lat, lng, label)
                                        navigateToRoute(ShamRoutes.MAPS)
                                    },
                                    onOpenMapsPicker = { navigateToRoute(ShamRoutes.MAPS) },
                                    onAuthSuccess = onRefreshAuth,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.MAPS) {
                                ShamMapsScreen(
                                    viewModel = mapsViewModel,
                                    canShareToShamChat = true,
                                    onShareLocationToShamChat = { lat, lng, label ->
                                        communityViewModel.stageLocationForShamChat(lat, lng, label)
                                        navigateToRoute(ShamRoutes.SHAM_CHAT)
                                    },
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.ADMIN_PANEL) {
                                AdminPanelScreen(
                                    viewModel = adminViewModel,
                                    onBack = popBack,
                                    initialTabKey = pendingAdminTab,
                                    onInitialTabConsumed = { pendingAdminTab = null }
                                )
                            }
                            composable(ShamRoutes.SUPPORT_CENTER) {
                                SupportAndReportsScreen(
                                    viewModel = communityViewModel,
                                    initialTab = 0,
                                    onAuthSuccess = onRefreshAuth,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.REPORTS) {
                                SupportAndReportsScreen(
                                    viewModel = communityViewModel,
                                    initialTab = 1,
                                    onAuthSuccess = onRefreshAuth,
                                    onBack = popBack
                                )
                            }
                            composable(ShamRoutes.SMART_STORAGE) {
                                ShamSmartStorageScreen(
                                    viewModel = smartStorageViewModel,
                                    onBack = popBack,
                                    onOpenRoute = navigateToRoute
                                )
                            }
                            composable(ShamRoutes.SOCIAL_FEED) {
                                SocialFeedScreen(
                                    viewModel = socialFeedViewModel,
                                    onBack = popBack,
                                    onOpenAuth = openAuth,
                                    onOpenUserProfile = { targetUid ->
                                        if (targetUid.isNotBlank()) navController.navigate(ShamRoutes.userProfile(targetUid))
                                    }
                                )
                            }
                            composable(ShamRoutes.USER_PROFILE) { entry ->
                                val targetUid = entry.arguments?.getString("uid").orEmpty()
                                OtherUserProfileScreen(
                                    targetUid = targetUid,
                                    viewModel = socialFeedViewModel,
                                    onBack = popBack,
                                    onMessageUser = { peerUid, peerName ->
                                        communityViewModel.startChatWithSavedContact(peerUid, peerName)
                                        navigateToRoute(ShamRoutes.SHAM_CHAT)
                                    },
                                    onHashtagClick = { navigateToRoute(ShamRoutes.SOCIAL_FEED) }
                                )
                            }
                        }

                        if (isPlatformOwner &&
                            pendingLoginCount > 0 &&
                            pendingLoginCount != dismissedPendingBannerCount &&
                            currentRoute != ShamRoutes.ADMIN_PANEL
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ShamSurfaceDark.copy(alpha = 0.96f))
                                    .border(1.dp, ShamWarning.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        pendingAdminTab = "login_requests"
                                        navigateToRoute(ShamRoutes.ADMIN_PANEL)
                                    }
                                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("pending_login_requests_banner")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = "طلبات تسجيل دخول معلقة",
                                    tint = ShamWarning
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "لديك $pendingLoginCount طلب تسجيل دخول بانتظار موافقتك",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ShamSilverBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "اضغط لفتح قسم طلبات تسجيل الدخول والمراجعة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShamWarning,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { dismissedPendingBannerCount = pendingLoginCount },
                                    modifier = Modifier.testTag("dismiss_pending_login_banner_btn")
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = "إخفاء التنبيه", tint = ShamSilverMuted)
                                }
                            }
                        }

                        val exporting = exportState as? VideoExportState.Exporting
                        if (exporting != null && currentRoute != ShamRoutes.VIDEO_EDITOR) {
                            val pct = (exporting.progress * 100f).toInt().coerceIn(0, 100)
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ShamSurfaceDark.copy(alpha = 0.96f))
                                    .border(1.dp, ShamEmerald.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                    .clickable { navigateToRoute(ShamRoutes.VIDEO_EDITOR) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("background_export_banner"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "تصدير بالخلفية: ${activeExportTitle.ifBlank { "مشروع فيديو" }}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ShamSilverBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ShamEmeraldBright
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { exporting.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = ShamEmerald,
                                    trackColor = ShamEmerald.copy(alpha = 0.2f)
                                )
                            }
                        }

                        pendingReportTarget?.let { (targetType, targetId) ->
                            ShamReportDialog(
                                targetType = targetType,
                                targetId = targetId,
                                onSubmit = { category, description, screenshotUri ->
                                    communityViewModel.submitReport(
                                        targetType = targetType,
                                        targetId = targetId,
                                        category = category,
                                        description = description,
                                        screenshotUri = screenshotUri,
                                        onDone = { pendingReportTarget = null }
                                    )
                                    pendingReportTarget = null
                                },
                                onDismiss = { pendingReportTarget = null }
                            )
                        }
                    }
                }
            }
        }
    }
}
