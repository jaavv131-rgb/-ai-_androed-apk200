package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PostAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.ShamModelTier
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.ProfileHighlightDto
import com.example.data.remote.RegularFeatureKey
import com.example.data.remote.SocialAnalyticsSummary
import com.example.data.remote.SocialFeatureKey
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.VerifiedProfileConfigDto
import com.example.data.remote.canUseVerifiedPerk
import com.example.ui.components.AccountStatusCard
import com.example.ui.components.ShamGlassCard
import com.example.ui.components.ShamGlowIconBox
import com.example.ui.components.social.CreateHighlightDialog
import com.example.ui.components.social.EditProfileDialog
import com.example.ui.components.social.HighlightsRingRow
import com.example.ui.components.social.PostDetailDialog
import com.example.ui.components.social.ProfileAnalyticsDialog
import com.example.ui.components.social.ProfileAvatarWithFrame
import com.example.ui.components.social.ProfileGridMode
import com.example.ui.components.social.ProfileMediaGrid
import com.example.ui.components.social.ReelCreatorDialog
import com.example.ui.components.social.ReelsViewerDialog
import com.example.ui.components.social.SimplePostComposerDialog
import com.example.ui.components.social.StoryCreatorDialog
import com.example.ui.components.social.StoryViewerDialog
import com.example.ui.components.social.StyledVerifiedDisplayName
import com.example.ui.components.social.VerificationRequestDialog
import com.example.ui.components.social.VerifiedBlueBadgeIcon
import com.example.ui.components.social.VerifiedCustomStatusPill
import com.example.ui.components.social.VerifiedPerksDialog
import com.example.ui.components.social.VerifiedProfileBackdrop
import com.example.ui.components.social.VerifiedProfileCoverBanner
import com.example.ui.components.social.decodeUriToBitmap
import com.example.ui.components.social.openExternalUrlSafe
import com.example.ui.components.social.sharePlainText
import com.example.ui.theme.ShamBlue
import com.example.ui.theme.ShamEmerald
import com.example.ui.theme.ShamObsidian
import com.example.ui.theme.ShamSilverBright
import com.example.ui.theme.ShamSilverMuted
import com.example.utils.PhoneControlHelper
import com.example.viewmodel.MainAppViewModel
import com.example.viewmodel.ShamCommunityViewModel
import com.example.viewmodel.SocialFeedViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun ProfileScreen(
    mainViewModel: MainAppViewModel,
    communityViewModel: ShamCommunityViewModel? = null,
    socialFeedViewModel: SocialFeedViewModel? = null,
    onOpenAgentsHub: () -> Unit,
    onOpenFonts: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenShamChat: () -> Unit = {},
    onOpenSocialFeed: () -> Unit = {},
    onOpenSmartStorage: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onAuthChanged: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val conversations by mainViewModel.conversations.collectAsStateWithLifecycle()
    val syncMessage by mainViewModel.syncMessage.collectAsStateWithLifecycle()
    val myUserProfile = communityViewModel?.myUserProfile?.collectAsStateWithLifecycle()?.value
    val myDirectoryProfile = communityViewModel?.myProfile?.collectAsStateWithLifecycle()?.value
    val communityBanner = communityViewModel?.statusBanner?.collectAsStateWithLifecycle()?.value

    val socialProfile = socialFeedViewModel?.myProfile?.collectAsStateWithLifecycle()?.value
    val platformSettings = socialFeedViewModel?.platformSettings?.collectAsStateWithLifecycle()?.value ?: PlatformSettingsDto()
    val verifiedConfig = socialFeedViewModel?.verifiedConfig?.collectAsStateWithLifecycle()?.value ?: VerifiedProfileConfigDto()
    val myPosts = socialFeedViewModel?.myPosts?.collectAsStateWithLifecycle()?.value.orEmpty()
    val publicPosts = socialFeedViewModel?.publicPosts?.collectAsStateWithLifecycle()?.value.orEmpty()
    val myReels = socialFeedViewModel?.myReels?.collectAsStateWithLifecycle()?.value.orEmpty()
    val myStories = socialFeedViewModel?.myStories?.collectAsStateWithLifecycle()?.value.orEmpty()
    val myHighlights = socialFeedViewModel?.myHighlights?.collectAsStateWithLifecycle()?.value.orEmpty()
    val myFollowers = socialFeedViewModel?.myFollowers?.collectAsStateWithLifecycle()?.value.orEmpty()
    val following = socialFeedViewModel?.following?.collectAsStateWithLifecycle()?.value.orEmpty()
    val savedIds = socialFeedViewModel?.savedPostIds?.collectAsStateWithLifecycle()?.value.orEmpty()
    val likedIds = socialFeedViewModel?.likedLocally?.collectAsStateWithLifecycle()?.value.orEmpty()
    val likedReels = socialFeedViewModel?.likedReelsLocally?.collectAsStateWithLifecycle()?.value.orEmpty()
    val localPinnedPostId = socialFeedViewModel?.localPinnedPostId?.collectAsStateWithLifecycle()?.value
    val analytics = socialFeedViewModel?.myAnalytics?.collectAsStateWithLifecycle()?.value ?: SocialAnalyticsSummary()
    val activeComments = socialFeedViewModel?.activeComments?.collectAsStateWithLifecycle()?.value.orEmpty()
    val activeReelComments = socialFeedViewModel?.activeReelComments?.collectAsStateWithLifecycle()?.value.orEmpty()
    val socialBanner = socialFeedViewModel?.statusBanner?.collectAsStateWithLifecycle()?.value

    val isVerified = (socialProfile?.verified == true) || (myUserProfile?.verified == true)
    val isPrivateAccount = socialProfile?.privateAccount ?: myUserProfile?.privateAccount ?: false
    val selectedTier = ShamModelTier.fromKey(settings.selectedModelKey)
    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val waUrl = stringResource(R.string.support_whatsapp_url)

    var showCreateMenu by remember { mutableStateOf(false) }
    var showVerifyDialog by remember { mutableStateOf(false) }
    var showPerksDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var showPostComposer by remember { mutableStateOf(false) }
    var showStoryCreator by remember { mutableStateOf(false) }
    var showReelCreator by remember { mutableStateOf(false) }
    var showHighlightCreator by remember { mutableStateOf(false) }
    var selectedGridTab by remember { mutableIntStateOf(0) }
    var selectedPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var activeReelIndex by remember { mutableStateOf<Int?>(null) }
    var viewingStories by remember { mutableStateOf<List<SocialStoryDto>?>(null) }
    var deleteHighlightTarget by remember { mutableStateOf<ProfileHighlightDto?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && socialFeedViewModel != null) {
            decodeUriToBitmap(context, uri)?.let { socialFeedViewModel.updateAvatar(it) }
        }
    }

    val isSignedInSocial = currentUser != null && socialFeedViewModel != null
    val displayName = socialProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: myUserProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: currentUser?.displayName?.takeIf { it.isNotBlank() }
        ?: "مستخدم Sham AI"
    val username = socialProfile?.username?.takeIf { it.isNotBlank() } ?: myUserProfile?.username?.takeIf { it.isNotBlank() }
    val avatarBase64 = socialProfile?.avatarBase64?.takeIf { it.isNotBlank() } ?: myDirectoryProfile?.avatarBase64
    val activeMyStories = remember(myStories) { myStories.filter { !it.isExpired() } }
    val acceptedFollowingCount = remember(following) { following.count { it.status == "accepted" } }
    val sortedMyPosts = remember(myPosts, localPinnedPostId) {
        myPosts.sortedWith(
            compareByDescending<SocialPostDto> { it.pinned || it.id == localPinnedPostId }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
        )
    }
    val savedPosts = remember(publicPosts, myPosts, savedIds) {
        (publicPosts + myPosts).distinctBy { it.id }.filter { it.id in savedIds }
    }
    val showCommunityTab = isVerified && verifiedConfig.privateCommunityEnabled &&
        canUseVerifiedPerk(true, platformSettings, VerifiedPerkKey.PRIVATE_COMMUNITY)
    val canUploadAvatar = platformSettings.isRegularEnabled(RegularFeatureKey.AVATAR_UPLOAD)
    val canPinAny = if (isVerified) {
        canUseVerifiedPerk(true, platformSettings, VerifiedPerkKey.POST_PIN_FIVE)
    } else {
        platformSettings.isRegularEnabled(RegularFeatureKey.PIN_ONE_POST)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isSignedInSocial) {
            VerifiedProfileBackdrop(isVerified = isVerified, settings = platformSettings, config = verifiedConfig)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("profile_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isSignedInSocial) {
                // Top Instagram-style bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (username != null) "@$username" else displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ShamSilverBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 18)
                    }
                    Box {
                        IconButton(
                            onClick = { showCreateMenu = true },
                            modifier = Modifier.testTag("profile_create_menu_btn")
                        ) {
                            Icon(Icons.Outlined.AddBox, contentDescription = "إنشاء محتوى", tint = ShamSilverBright)
                        }
                        DropdownMenu(expanded = showCreateMenu, onDismissRequest = { showCreateMenu = false }) {
                            if (platformSettings.isSocialEnabled(SocialFeatureKey.POSTS)) {
                                DropdownMenuItem(
                                    text = { Text("منشور جديد") },
                                    leadingIcon = { Icon(Icons.Outlined.PostAdd, contentDescription = null) },
                                    onClick = { showCreateMenu = false; showPostComposer = true }
                                )
                            }
                            if (platformSettings.isSocialEnabled(SocialFeatureKey.REELS)) {
                                DropdownMenuItem(
                                    text = { Text("ريل جديد") },
                                    leadingIcon = { Icon(Icons.Outlined.Movie, contentDescription = null) },
                                    onClick = { showCreateMenu = false; showReelCreator = true }
                                )
                            }
                            if (platformSettings.isSocialEnabled(SocialFeatureKey.STORIES)) {
                                DropdownMenuItem(
                                    text = { Text("قصة (24 ساعة)") },
                                    leadingIcon = { Icon(Icons.Outlined.AutoStories, contentDescription = null) },
                                    onClick = { showCreateMenu = false; showStoryCreator = true }
                                )
                            }
                            if (platformSettings.isSocialEnabled(SocialFeatureKey.HIGHLIGHTS)) {
                                DropdownMenuItem(
                                    text = { Text("هايلايت جديد") },
                                    leadingIcon = { Icon(Icons.Outlined.StarOutline, contentDescription = null) },
                                    onClick = { showCreateMenu = false; showHighlightCreator = true }
                                )
                            }
                        }
                    }
                    if (platformSettings.isRegularEnabled(RegularFeatureKey.SHARE_POSTS)) {
                        IconButton(
                            onClick = {
                                sharePlainText(context, "حسابي $displayName${if (username != null) " (@$username)" else ""} على Sham AI", "مشاركة الملف الشخصي")
                            },
                            modifier = Modifier.testTag("profile_share_btn")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "مشاركة الملف", tint = ShamSilverBright)
                        }
                    }
                    IconButton(onClick = onOpenAccountInfo) {
                        Icon(Icons.Outlined.Settings, contentDescription = "إعدادات الحساب", tint = ShamSilverBright)
                    }
                }

                VerifiedProfileCoverBanner(isVerified = isVerified, settings = platformSettings, config = verifiedConfig)

                // Avatar + counters
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        ProfileAvatarWithFrame(
                            avatarBase64 = avatarBase64,
                            displayName = displayName,
                            size = 84.dp,
                            hasActiveStory = activeMyStories.isNotEmpty(),
                            isVerified = isVerified,
                            settings = platformSettings,
                            config = verifiedConfig,
                            modifier = Modifier.clickable {
                                if (activeMyStories.isNotEmpty()) {
                                    viewingStories = activeMyStories
                                } else if (canUploadAvatar) {
                                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            }
                        )
                        if (canUploadAvatar) {
                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable {
                                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                    .testTag("profile_change_avatar_btn")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(ShamEmerald)
                                        .border(2.dp, ShamObsidian, CircleShape)
                                ) {
                                    Icon(Icons.Outlined.CameraAlt, contentDescription = "تغيير الصورة الشخصية", tint = ShamObsidian, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.weight(1f)) {
                        ProfileStatColumn(myPosts.size.toString(), "منشورات")
                        ProfileStatColumn(myFollowers.size.toString(), "متابعون")
                        ProfileStatColumn(acceptedFollowingCount.toString(), "يتابع")
                    }
                }

                // Name, status, bio, links
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StyledVerifiedDisplayName(
                            name = displayName,
                            isVerified = isVerified,
                            settings = platformSettings,
                            config = verifiedConfig
                        )
                        if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 16)
                    }
                    VerifiedCustomStatusPill(isVerified = isVerified, settings = platformSettings, config = verifiedConfig)
                    val bioText = if (canUseVerifiedPerk(isVerified, platformSettings, VerifiedPerkKey.PROFILE_EXTENDED_BIO) &&
                        verifiedConfig.extendedBio.isNotBlank()
                    ) {
                        verifiedConfig.extendedBio
                    } else {
                        socialProfile?.bio?.takeIf { it.isNotBlank() } ?: myDirectoryProfile?.bio.orEmpty()
                    }
                    if (bioText.isNotBlank()) {
                        Text(bioText, style = MaterialTheme.typography.bodySmall, color = ShamSilverBright)
                    }
                    if (platformSettings.isSocialEnabled(SocialFeatureKey.PROFILE_LINKS)) {
                        val links = (socialProfile?.links.orEmpty() + myDirectoryProfile?.links.orEmpty() + verifiedConfig.links)
                            .filter { it.isNotBlank() }.distinct().take(8)
                        links.forEach { link ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable { openExternalUrlSafe(context, link) }
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, tint = ShamBlue, modifier = Modifier.size(14.dp))
                                Text(link, style = MaterialTheme.typography.labelMedium, color = ShamBlue, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (isVerified && canUseVerifiedPerk(true, platformSettings, VerifiedPerkKey.EXTRA_PRIORITY_SUPPORT)) {
                        Surface(
                            color = ShamBlue.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Text(
                                text = "أولوية الدعم الفني مفعّلة",
                                fontSize = 11.sp,
                                color = ShamBlue,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Action buttons row
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.weight(1f).testTag("profile_edit_btn")
                    ) { Text("تعديل الملف", maxLines = 1, fontSize = 12.sp) }
                    if (isVerified || myPosts.isNotEmpty() || myReels.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showAnalyticsDialog = true },
                            modifier = Modifier.weight(1f).testTag("profile_analytics_btn")
                        ) {
                            Icon(Icons.Outlined.BarChart, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إحصاءات", maxLines = 1, fontSize = 12.sp)
                        }
                    }
                }

                // Highlights row
                if (platformSettings.isSocialEnabled(SocialFeatureKey.HIGHLIGHTS)) {
                    HighlightsRingRow(
                        highlights = myHighlights,
                        isOwnProfile = true,
                        canCreate = true,
                        onCreateHighlight = { showHighlightCreator = true },
                        onOpenHighlight = { hl ->
                            val linked = myStories.filter { it.id in hl.storyIds }
                            if (linked.isNotEmpty()) viewingStories = linked else deleteHighlightTarget = hl
                        }
                    )
                }

                // Media tabs
                val tabCount = if (showCommunityTab) 4 else 3
                val safeTab = selectedGridTab.coerceIn(0, tabCount - 1)
                ScrollableTabRow(selectedTabIndex = safeTab, edgePadding = 0.dp, containerColor = Color.Transparent) {
                    Tab(selected = safeTab == 0, onClick = { selectedGridTab = 0 }, icon = { Icon(Icons.Outlined.GridOn, contentDescription = "المنشورات") }, text = { Text("المنشورات") })
                    Tab(selected = safeTab == 1, onClick = { selectedGridTab = 1 }, icon = { Icon(Icons.Outlined.Movie, contentDescription = "الريلز") }, text = { Text("الريلز") })
                    Tab(selected = safeTab == 2, onClick = { selectedGridTab = 2 }, icon = { Icon(Icons.Outlined.BookmarkBorder, contentDescription = "المحفوظات") }, text = { Text("المحفوظات") })
                    if (showCommunityTab) {
                        Tab(selected = safeTab == 3, onClick = { selectedGridTab = 3 }, icon = { Icon(Icons.Outlined.Groups, contentDescription = "المجتمع") }, text = { Text("المجتمع") })
                    }
                }

                when (safeTab) {
                    0 -> ProfileMediaGrid(
                        posts = sortedMyPosts,
                        reels = myReels,
                        mode = ProfileGridMode.POSTS,
                        localPinnedPostId = localPinnedPostId,
                        onPostClick = { post ->
                            selectedPost = post
                            socialFeedViewModel.openComments(post.id)
                        },
                        onReelClick = {}
                    )
                    1 -> ProfileMediaGrid(
                        posts = sortedMyPosts,
                        reels = myReels,
                        mode = ProfileGridMode.REELS,
                        localPinnedPostId = localPinnedPostId,
                        onPostClick = {},
                        onReelClick = { idx -> activeReelIndex = idx }
                    )
                    2 -> ProfileMediaGrid(
                        posts = savedPosts,
                        reels = emptyList(),
                        mode = ProfileGridMode.POSTS,
                        localPinnedPostId = null,
                        onPostClick = { post ->
                            selectedPost = post
                            socialFeedViewModel.openComments(post.id)
                        },
                        onReelClick = {}
                    )
                    3 -> ShamGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("مجتمع المتابعين الخاص", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                            Text("مساحة مخصصة لمتابعيك (${myFollowers.size} متابع). انشر منشورات بخيار «المتابعون فقط» لمشاركتها هنا.", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShamGlowIconBox(
                        icon = Icons.Outlined.Person,
                        contentDescription = null,
                        boxSize = 40.dp,
                        iconTint = ShamEmerald
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("الملف الشخصي", style = MaterialTheme.typography.titleLarge, color = ShamSilverBright)
                            if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 18)
                        }
                        Text("حسابك وتفضيلاتك في Sham AI", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                }
            }

            AccountStatusCard(
                userEmail = currentUser?.email ?: myUserProfile?.email,
                displayName = myUserProfile?.displayName?.takeIf { it.isNotBlank() } ?: currentUser?.displayName,
                photoUrl = currentUser?.photoUrl?.toString(),
                avatarBase64 = avatarBase64,
                isSignedIn = currentUser != null,
                onSyncNow = { mainViewModel.syncNow() },
                onSignOut = onAuthChanged,
                onAuthSuccess = onAuthChanged
            )

            ShamGlassCard(
                onClick = onOpenAccountInfo,
                modifier = Modifier.testTag("profile_open_account_info")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ShamGlowIconBox(
                        icon = Icons.Outlined.ManageAccounts,
                        contentDescription = "معلومات الحساب",
                        boxSize = 36.dp,
                        iconTint = ShamEmerald
                    )
                    Column(Modifier.weight(1f)) {
                        Text("معلومات الحساب والأمان", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                        val subtitle = buildString {
                            if (!username.isNullOrBlank()) append("@$username • ")
                            append("الاسم، الصورة، اسم المستخدم، وأمان الأجهزة")
                        }
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    }
                    Text("إدارة", color = ShamEmerald, style = MaterialTheme.typography.labelLarge)
                }
            }

            if (isSignedInSocial) {
                ShamGlassCard(modifier = Modifier.testTag("profile_verification_card")) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Verified, contentDescription = null, tint = ShamBlue)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (isVerified) "حساب موثّق بالشارة الزرقاء" else "التوثيق بالشارة الزرقاء",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ShamSilverBright
                                )
                                Text(
                                    if (isVerified) "مزايا الحساب الموثّق مفعّلة ومجانية بالكامل" else "بطريقتين فقط: كاميرا مباشرة أو منح من المالك",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ShamSilverMuted
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (!isVerified && platformSettings.verificationRequestsEnabled) {
                                Button(
                                    onClick = { showVerifyDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = ShamBlue, contentColor = ShamObsidian),
                                    modifier = Modifier.weight(1f).testTag("profile_request_verification_btn")
                                ) { Text("طلب التوثيق بالكاميرا") }
                            }
                            OutlinedButton(
                                onClick = { showPerksDialog = true },
                                modifier = Modifier.weight(1f).testTag("profile_open_perks_btn")
                            ) { Text("مزايا الحساب الموثّق") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("حساب خاص (يتطلب موافقة للمتابعة)", style = MaterialTheme.typography.bodySmall, color = ShamSilverBright, modifier = Modifier.weight(1f))
                            Switch(
                                checked = isPrivateAccount,
                                enabled = platformSettings.isRegularEnabled(RegularFeatureKey.PUBLIC_PROFILE),
                                onCheckedChange = { socialFeedViewModel.setPrivateAccount(it) },
                                modifier = Modifier.testTag("profile_private_account_switch")
                            )
                        }
                    }
                }
            }

            (socialBanner ?: communityBanner ?: syncMessage)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
            }

            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ShamEmerald)
                        Text("ملخص الاستخدام النشط", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    }
                    Text("النموذج الحالي: ${selectedTier.displayName} — ${selectedTier.arabicDescription}", style = MaterialTheme.typography.bodySmall, color = ShamEmerald)
                    Text("الخط العربي المفعّل: ${settings.typography.selectedFont.arabicName}", style = MaterialTheme.typography.bodySmall, color = ShamBlue)
                    Text("المحادثات المحفوظة على الجهاز: ${conversations.size}", style = MaterialTheme.typography.bodySmall, color = ShamSilverMuted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Memory, contentDescription = null, tint = ShamBlue)
                        Text(
                            "المحرك المحلي: ${mainViewModel.deviceOfflineCapability.localProfileName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = ShamSilverMuted
                        )
                    }
                }
            }

            ShamGlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("وصول سريع", style = MaterialTheme.typography.titleMedium, color = ShamSilverBright)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenAgentsHub, modifier = Modifier.weight(1f).testTag("profile_open_agents")) {
                            Icon(Icons.Outlined.Apps, contentDescription = null, tint = ShamEmerald)
                            Spacer(Modifier.width(6.dp))
                            Text("الوكلاء")
                        }
                        OutlinedButton(onClick = onOpenFonts, modifier = Modifier.weight(1f).testTag("profile_open_fonts")) {
                            Icon(Icons.Outlined.FontDownload, contentDescription = null, tint = ShamBlue)
                            Spacer(Modifier.width(6.dp))
                            Text("الخطوط")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenLibrary, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = ShamEmerald)
                            Spacer(Modifier.width(6.dp))
                            Text("المكتبة")
                        }
                        OutlinedButton(onClick = onOpenShamChat, modifier = Modifier.weight(1f).testTag("profile_open_sham_chat")) {
                            Icon(Icons.Outlined.Forum, contentDescription = null, tint = ShamEmerald)
                            Spacer(Modifier.width(6.dp))
                            Text("Sham Chat")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenSupport, modifier = Modifier.weight(1f).testTag("profile_open_support")) {
                            Icon(Icons.Outlined.SupportAgent, contentDescription = null, tint = ShamBlue)
                            Spacer(Modifier.width(6.dp))
                            Text("الدعم والبلاغات")
                        }
                        Button(
                            onClick = { PhoneControlHelper.openWhatsAppChat(context, waUrl) },
                            colors = ButtonDefaults.buttonColors(containerColor = ShamEmerald, contentColor = ShamObsidian),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.SupportAgent, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("واتساب الدعم")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onOpenSocialFeed, modifier = Modifier.weight(1f).testTag("profile_open_social_feed")) {
                            Icon(Icons.Outlined.DynamicFeed, contentDescription = null, tint = ShamEmerald)
                            Spacer(Modifier.width(6.dp))
                            Text("الشبكة الاجتماعية")
                        }
                        OutlinedButton(onClick = onOpenSmartStorage, modifier = Modifier.weight(1f).testTag("profile_open_smart_storage")) {
                            Icon(Icons.Outlined.Storage, contentDescription = null, tint = ShamBlue)
                            Spacer(Modifier.width(6.dp))
                            Text("التخزين الذكي")
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (socialFeedViewModel != null) {
        if (showEditDialog) {
            EditProfileDialog(
                initialName = displayName,
                initialBio = socialProfile?.bio?.takeIf { it.isNotBlank() } ?: myDirectoryProfile?.bio.orEmpty(),
                initialLinks = socialProfile?.links?.takeIf { it.isNotEmpty() } ?: myDirectoryProfile?.links.orEmpty(),
                initialPrivate = isPrivateAccount,
                canEditBio = platformSettings.isRegularEnabled(RegularFeatureKey.BIO_EDIT),
                canTogglePrivate = platformSettings.isRegularEnabled(RegularFeatureKey.PUBLIC_PROFILE),
                onSave = { name, bio, links, priv ->
                    socialFeedViewModel.updateProfileDetails(name, bio, links)
                    if (priv != isPrivateAccount) socialFeedViewModel.setPrivateAccount(priv)
                },
                onDismiss = { showEditDialog = false }
            )
        }
        if (showPostComposer) {
            SimplePostComposerDialog(
                isVerified = isVerified,
                canAlbums = canUseVerifiedPerk(isVerified, platformSettings, VerifiedPerkKey.POST_ALBUMS),
                canSchedule = canUseVerifiedPerk(isVerified, platformSettings, VerifiedPerkKey.POST_SCHEDULE),
                canPin = canPinAny,
                canLink = canUseVerifiedPerk(isVerified, platformSettings, VerifiedPerkKey.POST_LINKS_CONTACT),
                onPublish = { text, vis, bmps, pinned, link, scheduledMs ->
                    socialFeedViewModel.createPost(text = text, visibility = vis, mediaBitmaps = bmps, pinned = pinned, linkUrl = link, scheduledAtMs = scheduledMs)
                },
                onDismiss = { showPostComposer = false }
            )
        }
        if (showStoryCreator) {
            StoryCreatorDialog(
                onPublish = { caption, bmp, bgHex, music, stickers ->
                    socialFeedViewModel.createStory(caption, bmp, bgHex, music, stickers)
                },
                onDismiss = { showStoryCreator = false }
            )
        }
        if (showReelCreator) {
            ReelCreatorDialog(
                onPublish = { caption, bmp, uri, dur, music, effect ->
                    socialFeedViewModel.createReel(caption, bmp, uri, dur, music, effect)
                },
                onDismiss = { showReelCreator = false }
            )
        }
        if (showHighlightCreator) {
            CreateHighlightDialog(
                myStories = myStories,
                onCreate = { title, emoji, accent, ids ->
                    socialFeedViewModel.createHighlight(title, emoji, accent, ids)
                },
                onDismiss = { showHighlightCreator = false }
            )
        }
        if (showAnalyticsDialog) {
            ProfileAnalyticsDialog(summary = analytics, isVerified = isVerified, onDismiss = { showAnalyticsDialog = false })
        }
        if (showVerifyDialog) {
            VerificationRequestDialog(viewModel = socialFeedViewModel, onDismiss = { showVerifyDialog = false })
        }
        if (showPerksDialog) {
            VerifiedPerksDialog(viewModel = socialFeedViewModel, onDismiss = { showPerksDialog = false })
        }
        selectedPost?.let { post ->
            PostDetailDialog(
                post = post,
                isMine = post.authorId == currentUser?.uid,
                isLiked = post.id in likedIds,
                isSaved = post.id in savedIds,
                isPinned = post.pinned || post.id == localPinnedPostId,
                canPin = post.authorId == currentUser?.uid && canPinAny,
                canLike = platformSettings.isSocialEnabled(SocialFeatureKey.LIKES),
                canComment = platformSettings.isSocialEnabled(SocialFeatureKey.COMMENTS),
                canSave = platformSettings.isRegularEnabled(RegularFeatureKey.SAVE_POSTS),
                comments = activeComments,
                onLike = { socialFeedViewModel.toggleLike(post.id) },
                onAddComment = { txt, parent -> socialFeedViewModel.addComment(post.id, txt, parent) },
                onSave = { socialFeedViewModel.toggleSave(post.id) },
                onShare = { sharePlainText(context, "${post.authorName}: ${post.text}", "مشاركة المنشور") },
                onPin = { socialFeedViewModel.togglePin(post) },
                onEdit = { newText -> socialFeedViewModel.editPost(post, newText) },
                onDelete = { socialFeedViewModel.deletePost(post.id) },
                onReport = { reason -> socialFeedViewModel.reportPost(post, reason) },
                onOpenAuthor = { if (post.authorId.isNotBlank() && post.authorId != currentUser?.uid) onOpenUserProfile(post.authorId) },
                onHashtagClick = { tag ->
                    socialFeedViewModel.searchByHashtag(tag)
                    onOpenSocialFeed()
                },
                onDismiss = {
                    selectedPost = null
                    socialFeedViewModel.openComments(null)
                }
            )
        }
        activeReelIndex?.let { startIdx ->
            ReelsViewerDialog(
                reels = myReels,
                initialIndex = startIdx,
                currentUserId = currentUser?.uid,
                likedReelIds = likedReels,
                comments = activeReelComments,
                canLike = platformSettings.isSocialEnabled(SocialFeatureKey.LIKES),
                canComment = platformSettings.isSocialEnabled(SocialFeatureKey.COMMENTS),
                onPageChanged = {},
                onToggleLike = { socialFeedViewModel.toggleReelLike(it) },
                onOpenComments = { socialFeedViewModel.openReelComments(it) },
                onAddComment = { reelId, txt, parent -> socialFeedViewModel.addReelComment(reelId, txt, parent) },
                onShare = { reel -> sharePlainText(context, "${reel.authorName}: ${reel.caption}", "مشاركة الريل") },
                onDelete = { socialFeedViewModel.deleteReel(it) },
                onReport = {},
                onOpenAuthor = {},
                onDismiss = { activeReelIndex = null }
            )
        }
        viewingStories?.let { list ->
            StoryViewerDialog(
                stories = list,
                currentUserId = currentUser?.uid,
                onViewed = {},
                onReact = { id, emoji -> socialFeedViewModel.reactToStory(id, emoji) },
                onDelete = { socialFeedViewModel.deleteStory(it) },
                onReport = {},
                onDismiss = { viewingStories = null }
            )
        }
        deleteHighlightTarget?.let { hl ->
            AlertDialog(
                onDismissRequest = { deleteHighlightTarget = null },
                title = { Text(hl.title) },
                text = { Text("لا توجد قصص نشطة مرتبطة بهذا الهايلايت. هل تريد حذفه؟") },
                confirmButton = {
                    TextButton(onClick = {
                        socialFeedViewModel.deleteHighlight(hl.id)
                        deleteHighlightTarget = null
                    }) { Text("حذف") }
                },
                dismissButton = { TextButton(onClick = { deleteHighlightTarget = null }) { Text("إغلاق") } }
            )
        }
    }
}
