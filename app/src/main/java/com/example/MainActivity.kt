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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.di.ShamContainer
import com.example.security.configureAppCheck
import com.example.service.ShamNotificationHelper
import com.example.service.ShamSyncWorker
import com.example.ui.components.ShamBackgroundScaffoldSurface
import com.example.ui.components.ShamIntroSplashOverlay
import com.example.ui.components.ShamUnifiedIcon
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
import com.example.ui.screens.MediaStudioScreen
import com.example.ui.screens.MerchantModeScreen
import com.example.ui.screens.PhoneControlScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsAndSupportScreen
import com.example.ui.screens.ShamChatScreen
import com.example.ui.screens.ShamCommandScreen
import com.example.ui.screens.ShamReportDialog
import com.example.ui.screens.ShamVisionScreen
import com.example.ui.screens.SignInMethodsScreen
import com.example.ui.screens.SocialHubScreen
import com.example.ui.screens.SupportAndReportsScreen
import com.example.ui.screens.VerificationAgentSettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.ShamAITheme
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamEmeraldBright
import com.example.ui.theme.ShamSilverMuted
import com.example.ui.theme.ShamSurfaceDark
import com.example.viewmodel.AccountManagementViewModel
import com.example.viewmodel.CodingStudioViewModel
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamAuthViewModel
import com.example.viewmodel.ShamCommunityViewModel
import com.example.viewmodel.ToolsWorkspaceViewModel
import com.example.viewmodel.VerificationAgentViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow

object ShamRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val COMMAND = "sham_command"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val AUTH = "auth_portal"
    const val ACCOUNT_INFO = "account_info"
    const val SIGN_IN_METHODS = "sign_in_methods"
    const val VERIFICATION_AGENT = "verification_agent"
    const val AGENTS = "agents"
    const val FONTS = "fonts_appearance"
    const val VOICE = "voice"
    const val VISION = "vision"
    const val BROWSER = "browser"
    const val BROWSER_SEARCH = "browser_search"
    const val MEDIA_STUDIO = "media_studio"
    const val FILES = "files"
    const val PHONE_CONTROL = "phone_control"
    const val CODING_LAB = "coding_lab"
    const val DAILY_TOOLS = "daily_tools"
    const val MERCHANT = "merchant"
    const val SOCIAL_HUB = "social_hub"
    const val SHAM_CHAT = "sham_chat"
    const val SUPPORT_CENTER = "support_center"
    const val REPORTS = "reports"
    const val ADMIN_PANEL = "admin_panel"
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
            var currentUserId by remember { mutableStateOf(Firebase.auth.currentUser?.uid) }
            var showColdLaunchSplash by rememberSaveable { mutableStateOf(true) }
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
                val cm = CredentialManager.create(this@MainActivity)
                attemptAutoSignIn(
                    context = this@MainActivity,
                    credentialManager = cm,
                    onAuthSuccess = { currentUserId = Firebase.auth.currentUser?.uid },
                    onUnauthenticated = { /* Guest mode stays active locally without blocking */ },
                    scope = scope
                )
            }

            LaunchedEffect(currentUserId) {
                if (currentUserId != null) {
                    ShamSyncWorker.schedulePeriodicSync(applicationContext)
                    ShamNotificationHelper.scheduleBackgroundSync(applicationContext)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                } else {
                    container.settingsStore.clearDeviceSessionEpoch()
                }
            }

            val sessionKey = currentUserId ?: "guest"
            key(sessionKey) {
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
                            return CodingStudioViewModel(container) as T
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
                val verificationAgentVm: VerificationAgentViewModel = viewModel(
                    key = "verif_agent_$sessionKey",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return VerificationAgentViewModel(container) as T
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
                            accountViewModel = accountVm,
                            shamAuthViewModel = shamAuthVm,
                            verificationAgentViewModel = verificationAgentVm,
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
    accountViewModel: AccountManagementViewModel,
    shamAuthViewModel: ShamAuthViewModel,
    verificationAgentViewModel: VerificationAgentViewModel,
    incomingIntent: Intent?,
    onIntentConsumed: () -> Unit,
    onRefreshAuth: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ShamRoutes.HOME
    val isAdmin by communityViewModel.isAdmin.collectAsStateWithLifecycle()
    var pendingReportTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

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
        val targetRoute = intent.getStringExtra("sham_target_route")
        if (!targetRoute.isNullOrBlank()) {
            when (targetRoute) {
                ShamRoutes.SHAM_CHAT,
                ShamRoutes.SUPPORT_CENTER,
                ShamRoutes.REPORTS,
                ShamRoutes.SOCIAL_HUB -> navigateToRoute(targetRoute)
            }
            intent.removeExtra("sham_target_route")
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
                                    }
                                )
                            }
                            composable(ShamRoutes.LIBRARY) {
                                LibraryScreen(
                                    viewModel = mainViewModel,
                                    onOpenConversation = { convId ->
                                        mainViewModel.selectConversation(convId)
                                        navigateToRoute(ShamRoutes.HOME)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.COMMAND) {
                                ShamCommandScreen(
                                    viewModel = mainViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.PROFILE) {
                                ProfileScreen(
                                    mainViewModel = mainViewModel,
                                    communityViewModel = communityViewModel,
                                    onOpenAgentsHub = { navigateToRoute(ShamRoutes.AGENTS) },
                                    onOpenFonts = { navController.navigate(ShamRoutes.FONTS) },
                                    onOpenLibrary = { navigateToRoute(ShamRoutes.LIBRARY) },
                                    onOpenShamChat = { navigateToRoute(ShamRoutes.SHAM_CHAT) },
                                    onOpenSupport = { navigateToRoute(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenAdminPanel = { navigateToRoute(ShamRoutes.ADMIN_PANEL) },
                                    onOpenAccountInfo = { navigateToRoute(ShamRoutes.ACCOUNT_INFO) },
                                    onOpenSignInMethods = { navigateToRoute(ShamRoutes.SIGN_IN_METHODS) },
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onAuthChanged = onRefreshAuth
                                )
                            }
                            composable(ShamRoutes.AUTH) {
                                AuthPortalScreen(
                                    viewModel = shamAuthViewModel,
                                    onAuthenticated = {
                                        onRefreshAuth()
                                        navController.popBackStack()
                                    },
                                    onOpenVerificationAgentSettings = {
                                        navigateToRoute(ShamRoutes.VERIFICATION_AGENT)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.ACCOUNT_INFO) {
                                AccountInfoScreen(
                                    viewModel = accountViewModel,
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onOpenSignInMethods = { navigateToRoute(ShamRoutes.SIGN_IN_METHODS) },
                                    onAuthChanged = onRefreshAuth,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.SIGN_IN_METHODS) {
                                SignInMethodsScreen(
                                    viewModel = accountViewModel,
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onAuthChanged = onRefreshAuth,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.VERIFICATION_AGENT) {
                                VerificationAgentSettingsScreen(
                                    viewModel = verificationAgentViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.AGENTS) {
                                AgentsHubScreen(
                                    viewModel = mainViewModel,
                                    isAdmin = isAdmin,
                                    onNavigate = navigateToRoute,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.SETTINGS) {
                                SettingsAndSupportScreen(
                                    mainViewModel = mainViewModel,
                                    toolsViewModel = toolsViewModel,
                                    isAdmin = isAdmin,
                                    onOpenFontsScreen = { navController.navigate(ShamRoutes.FONTS) },
                                    onOpenMerchantScreen = { navController.navigate(ShamRoutes.MERCHANT) },
                                    onOpenSupportCenter = { navController.navigate(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenReportsCenter = { navController.navigate(ShamRoutes.REPORTS) },
                                    onOpenAdminPanel = { navController.navigate(ShamRoutes.ADMIN_PANEL) },
                                    onOpenAccountInfo = { navController.navigate(ShamRoutes.ACCOUNT_INFO) },
                                    onOpenSignInMethods = { navController.navigate(ShamRoutes.SIGN_IN_METHODS) },
                                    onOpenAuthPortal = { navController.navigate(ShamRoutes.AUTH) },
                                    onOpenVerificationAgent = { navController.navigate(ShamRoutes.VERIFICATION_AGENT) },
                                    onAuthChanged = onRefreshAuth,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.FONTS) {
                                FontsAppearanceScreen(
                                    viewModel = mainViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.VOICE) {
                                VoiceAssistantScreen(
                                    viewModel = mainViewModel,
                                    onNavigateRoute = navigateToRoute,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.VISION) {
                                ShamVisionScreen(
                                    viewModel = mainViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.BROWSER) {
                                BrowserAndSearchScreen(
                                    viewModel = toolsViewModel,
                                    initialSearchTab = false,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.BROWSER_SEARCH) {
                                BrowserAndSearchScreen(
                                    viewModel = toolsViewModel,
                                    initialSearchTab = true,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.MEDIA_STUDIO) {
                                MediaStudioScreen(
                                    viewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.FILES) {
                                FilesManagerScreen(
                                    viewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.PHONE_CONTROL) {
                                PhoneControlScreen(
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.CODING_LAB) {
                                CodingStudioScreen(
                                    viewModel = codingStudioViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.DAILY_TOOLS) {
                                DailyToolsScreen(
                                    viewModel = toolsViewModel,
                                    container = container,
                                    onOpenFilesScreen = { navController.navigate(ShamRoutes.FILES) },
                                    onOpenMediaCompressor = { navController.navigate(ShamRoutes.MEDIA_STUDIO) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.MERCHANT) {
                                MerchantModeScreen(
                                    viewModel = toolsViewModel,
                                    container = container,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.SOCIAL_HUB) {
                                SocialHubScreen(
                                    viewModel = toolsViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.SHAM_CHAT) {
                                ShamChatScreen(
                                    viewModel = communityViewModel,
                                    onOpenSupport = { navigateToRoute(ShamRoutes.SUPPORT_CENTER) },
                                    onOpenReport = { targetType, targetId ->
                                        pendingReportTarget = targetType to targetId
                                    },
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.SUPPORT_CENTER) {
                                SupportAndReportsScreen(
                                    viewModel = communityViewModel,
                                    initialTab = 0,
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.REPORTS) {
                                SupportAndReportsScreen(
                                    viewModel = communityViewModel,
                                    initialTab = 1,
                                    onOpenAuthPortal = { navigateToRoute(ShamRoutes.AUTH) },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                            composable(ShamRoutes.ADMIN_PANEL) {
                                AdminPanelScreen(
                                    viewModel = communityViewModel,
                                    onBack = { navController.popBackStack() }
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
