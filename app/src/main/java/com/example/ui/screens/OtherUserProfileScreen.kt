package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.ProfileHighlightDto
import com.example.data.remote.RegularFeatureKey
import com.example.data.remote.SocialFeatureKey
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.canUseVerifiedPerk
import com.example.ui.components.social.HighlightsRingRow
import com.example.ui.components.social.PostDetailDialog
import com.example.ui.components.social.ProfileAvatarWithFrame
import com.example.ui.components.social.ProfileGridMode
import com.example.ui.components.social.ProfileMediaGrid
import com.example.ui.components.social.ReelsViewerDialog
import com.example.ui.components.social.StoryViewerDialog
import com.example.ui.components.social.StyledVerifiedDisplayName
import com.example.ui.components.social.VerifiedBlueBadgeIcon
import com.example.ui.components.social.VerifiedCustomStatusPill
import com.example.ui.components.social.VerifiedProfileBackdrop
import com.example.ui.components.social.VerifiedProfileCoverBanner
import com.example.ui.components.social.openExternalUrlSafe
import com.example.ui.components.social.sharePlainText
import com.example.viewmodel.SocialFeedViewModel

@Composable
fun OtherUserProfileScreen(
    targetUid: String,
    viewModel: SocialFeedViewModel,
    onBack: () -> Unit,
    onMessageUser: (uid: String, displayName: String) -> Unit,
    onHashtagClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentUid = viewModel.currentUserId
    val profile by viewModel.viewedProfile.collectAsStateWithLifecycle()
    val config by viewModel.viewedVerifiedConfig.collectAsStateWithLifecycle()
    val posts by viewModel.viewedPosts.collectAsStateWithLifecycle()
    val reels by viewModel.viewedReels.collectAsStateWithLifecycle()
    val highlights by viewModel.viewedHighlights.collectAsStateWithLifecycle()
    val stories by viewModel.viewedStories.collectAsStateWithLifecycle()
    val isBlocked by viewModel.isViewedUserBlocked.collectAsStateWithLifecycle()
    val following by viewModel.following.collectAsStateWithLifecycle()
    val settings by viewModel.platformSettings.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedLocally.collectAsStateWithLifecycle()
    val likedReels by viewModel.likedReelsLocally.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()
    val activeReelComments by viewModel.activeReelComments.collectAsStateWithLifecycle()

    LaunchedEffect(targetUid) {
        viewModel.loadOtherUserProfile(targetUid)
    }
    BackHandler(onBack = onBack)

    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "مستخدم Sham AI"
    val username = profile?.username?.takeIf { it.isNotBlank() }
    val isVerified = profile?.verified == true
    val isPrivate = profile?.privateAccount == true
    val isMine = !currentUid.isNullOrBlank() && currentUid == targetUid
    val followRecord = remember(following, targetUid) { following.firstOrNull { it.targetUid == targetUid } }
    val isAcceptedFollower = followRecord?.status == "accepted"
    val isPendingFollower = followRecord?.status == "pending"

    var selectedTab by remember { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var selectedPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var activeReelIndex by remember { mutableStateOf<Int?>(null) }
    var activeStories by remember { mutableStateOf<List<SocialStoryDto>?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportTargetType by remember { mutableStateOf("user") }
    var reportTargetId by remember { mutableStateOf(targetUid) }
    var reportReason by remember { mutableStateOf("") }

    val sortedPosts = remember(posts) {
        posts.sortedWith(compareByDescending<SocialPostDto> { it.pinned }
            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L })
    }

    Box(modifier = modifier.fillMaxSize()) {
        VerifiedProfileBackdrop(isVerified = isVerified, settings = settings, config = config)

        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("other_user_profile_screen")
        ) {
            item(key = "top_bar") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("other_profile_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (username != null) "@$username" else displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 16)
                    }
                    if (!isMine && !currentUid.isNullOrBlank()) {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = "خيارات الملف")
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("مشاركة الملف") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        sharePlainText(context, "حساب $displayName${if (username != null) " (@$username)" else ""} على Sham AI", "مشاركة الملف")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("إبلاغ عن الحساب") },
                                    leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        reportTargetType = "user"
                                        reportTargetId = targetUid
                                        reportReason = ""
                                        showReportDialog = true
                                    },
                                    modifier = Modifier.testTag("other_profile_report_btn")
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isBlocked) "إلغاء حظر المستخدم" else "حظر المستخدم") },
                                    leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.toggleBlockUser(targetUid, displayName)
                                    },
                                    modifier = Modifier.testTag("other_profile_block_btn")
                                )
                            }
                        }
                    }
                }
            }

            item(key = "cover") {
                Box(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    VerifiedProfileCoverBanner(isVerified = isVerified, settings = settings, config = config)
                }
            }

            item(key = "header") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        ProfileAvatarWithFrame(
                            avatarBase64 = profile?.avatarBase64,
                            displayName = displayName,
                            size = 84.dp,
                            hasActiveStory = stories.isNotEmpty() && !isBlocked,
                            isVerified = isVerified,
                            settings = settings,
                            config = config,
                            modifier = Modifier.clickable(enabled = stories.isNotEmpty() && !isBlocked) {
                                activeStories = stories
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.weight(1f)) {
                            ProfileStatColumn(sortedPosts.size.toString(), "منشورات")
                            ProfileStatColumn((profile?.followersCount ?: 0L).toString(), "متابعون")
                            ProfileStatColumn((profile?.followingCount ?: 0L).toString(), "يتابع")
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StyledVerifiedDisplayName(
                            name = displayName,
                            isVerified = isVerified,
                            settings = settings,
                            config = config
                        )
                        if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 16)
                    }

                    VerifiedCustomStatusPill(isVerified = isVerified, settings = settings, config = config)

                    val bioText = if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_EXTENDED_BIO) && config.extendedBio.isNotBlank()) {
                        config.extendedBio
                    } else {
                        profile?.bio.orEmpty()
                    }
                    if (bioText.isNotBlank()) {
                        Text(bioText, style = MaterialTheme.typography.bodySmall)
                    }

                    if (settings.isSocialEnabled(SocialFeatureKey.PROFILE_LINKS)) {
                        val links = (profile?.links.orEmpty() + config.links).filter { it.isNotBlank() }.distinct().take(8)
                        links.forEach { link ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable { openExternalUrlSafe(context, link) }
                            ) {
                                Icon(Icons.Outlined.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                Text(link, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (!isMine && !currentUid.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (settings.isSocialEnabled(SocialFeatureKey.FOLLOWS)) {
                                Button(
                                    onClick = { viewModel.toggleFollow(targetUid, displayName, isPrivate) },
                                    colors = if (isAcceptedFollower || isPendingFollower) {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors()
                                    },
                                    modifier = Modifier.weight(1f).testTag("other_profile_follow_btn")
                                ) {
                                    Text(
                                        when {
                                            isAcceptedFollower -> "إلغاء المتابعة"
                                            isPendingFollower -> "طلب معلّق"
                                            else -> "متابعة"
                                        }
                                    )
                                }
                            }
                            if (settings.isSocialEnabled(SocialFeatureKey.DIRECT_MESSAGES) && !isBlocked) {
                                OutlinedButton(
                                    onClick = { onMessageUser(targetUid, displayName) },
                                    modifier = Modifier.weight(1f).testTag("other_profile_message_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("مراسلة")
                                }
                            }
                        }
                        if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.PROFILE_CONTACT_BUTTON) &&
                            config.contactButtonLabel.isNotBlank() && config.contactButtonTarget.isNotBlank() && !isBlocked
                        ) {
                            OutlinedButton(
                                onClick = { openExternalUrlSafe(context, config.contactButtonTarget) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(config.contactButtonLabel)
                            }
                        }
                    }
                }
            }

            if (isBlocked) {
                item(key = "blocked") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(20.dp)) {
                            Icon(Icons.Outlined.Block, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("لقد قمت بحظر هذا المستخدم", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text("ألغِ الحظر من القائمة العلوية لعرض محتواه أو مراسلته.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            } else if (isPrivate && !isAcceptedFollower && !isMine) {
                item(key = "private_lock") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(34.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("هذا الحساب خاص", fontWeight = FontWeight.Bold)
                            Text("أرسل طلب متابعة للاطلاع على منشوراته ومقاطع الريلز الخاصة به.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                if (settings.isSocialEnabled(SocialFeatureKey.HIGHLIGHTS) && highlights.isNotEmpty()) {
                    item(key = "highlights") {
                        Box(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 12.dp)) {
                            HighlightsRingRow(
                                highlights = highlights,
                                isOwnProfile = false,
                                canCreate = false,
                                onCreateHighlight = {},
                                onOpenHighlight = { hl: ProfileHighlightDto ->
                                    val matching = stories.filter { it.id in hl.storyIds }
                                    if (matching.isNotEmpty()) activeStories = matching
                                }
                            )
                        }
                    }
                }

                item(key = "tabs") {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = { Icon(Icons.Outlined.GridOn, contentDescription = "المنشورات") },
                            text = { Text("المنشورات") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = { Icon(Icons.Outlined.Movie, contentDescription = "الريلز") },
                            text = { Text("الريلز") }
                        )
                    }
                }

                item(key = "grid") {
                    ProfileMediaGrid(
                        posts = sortedPosts,
                        reels = reels,
                        mode = if (selectedTab == 0) ProfileGridMode.POSTS else ProfileGridMode.REELS,
                        localPinnedPostId = null,
                        onPostClick = { post ->
                            selectedPost = post
                            viewModel.openComments(post.id)
                            viewModel.recordPostView(post.id)
                        },
                        onReelClick = { idx -> activeReelIndex = idx },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }

    selectedPost?.let { post ->
        PostDetailDialog(
            post = post,
            isMine = post.authorId == currentUid,
            isLiked = post.id in likedIds,
            isSaved = post.id in savedIds,
            isPinned = post.pinned,
            canPin = false,
            canLike = settings.isSocialEnabled(SocialFeatureKey.LIKES),
            canComment = settings.isSocialEnabled(SocialFeatureKey.COMMENTS),
            canSave = settings.isRegularEnabled(RegularFeatureKey.SAVE_POSTS),
            comments = activeComments,
            onLike = { viewModel.toggleLike(post.id) },
            onAddComment = { txt, parent -> viewModel.addComment(post.id, txt, parent) },
            onSave = { viewModel.toggleSave(post.id) },
            onShare = { sharePlainText(context, "${post.authorName}: ${post.text}", "مشاركة المنشور") },
            onPin = {},
            onEdit = {},
            onDelete = {},
            onReport = { reason -> viewModel.reportPost(post, reason) },
            onOpenAuthor = {},
            onHashtagClick = { tag ->
                viewModel.searchByHashtag(tag)
                onHashtagClick(tag)
            },
            onDismiss = {
                selectedPost = null
                viewModel.openComments(null)
            }
        )
    }

    activeReelIndex?.let { startIdx ->
        ReelsViewerDialog(
            reels = reels,
            initialIndex = startIdx,
            currentUserId = currentUid,
            likedReelIds = likedReels,
            comments = activeReelComments,
            canLike = settings.isSocialEnabled(SocialFeatureKey.LIKES),
            canComment = settings.isSocialEnabled(SocialFeatureKey.COMMENTS),
            onPageChanged = { reel -> viewModel.recordReelView(reel.id) },
            onToggleLike = { viewModel.toggleReelLike(it) },
            onOpenComments = { viewModel.openReelComments(it) },
            onAddComment = { reelId, txt, parent -> viewModel.addReelComment(reelId, txt, parent) },
            onShare = { reel -> sharePlainText(context, "${reel.authorName}: ${reel.caption}", "مشاركة الريل") },
            onDelete = {},
            onReport = { reel ->
                reportTargetType = "reel"
                reportTargetId = reel.id
                reportReason = ""
                showReportDialog = true
            },
            onOpenAuthor = {},
            onDismiss = { activeReelIndex = null }
        )
    }

    activeStories?.let { list ->
        StoryViewerDialog(
            stories = list,
            currentUserId = currentUid,
            onViewed = { viewModel.markStoryViewed(it) },
            onReact = { id, emoji -> viewModel.reactToStory(id, emoji) },
            onDelete = {},
            onReport = { st ->
                reportTargetType = "story"
                reportTargetId = st.id
                reportReason = ""
                showReportDialog = true
            },
            onDismiss = { activeStories = null }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("إرسال بلاغ للإدارة") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    placeholder = { Text("اذكر سبب البلاغ…") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.reportContent(reportTargetType, reportTargetId, reportReason)
                    showReportDialog = false
                }) { Text("إرسال") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
internal fun ProfileStatColumn(count: String, label: String, modifier: Modifier = Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(count, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
