package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.PostVisibility
import com.example.data.remote.RegularFeatureKey
import com.example.data.remote.SocialFeatureKey
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.VerifiedPerkKey
import com.example.data.remote.canUseVerifiedPerk
import com.example.ui.components.SyncStatusBanner
import com.example.ui.components.social.AnnotatedSocialText
import com.example.ui.components.social.NestedCommentsDialog
import com.example.ui.components.social.ProfileAvatarWithFrame
import com.example.ui.components.social.ProfileGridMode
import com.example.ui.components.social.ProfileMediaGrid
import com.example.ui.components.social.ReelCreatorDialog
import com.example.ui.components.social.ReelsViewerDialog
import com.example.ui.components.social.StoriesRingRow
import com.example.ui.components.social.StoryCreatorDialog
import com.example.ui.components.social.StoryViewerDialog
import com.example.ui.components.social.VerificationRequestDialog
import com.example.ui.components.social.VerifiedBlueBadgeIcon
import com.example.ui.components.social.VerifiedPerksDialog
import com.example.ui.components.social.openExternalUrlSafe
import com.example.ui.components.social.sharePlainText
import com.example.viewmodel.SocialFeedViewModel
import androidx.compose.runtime.mutableLongStateOf

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SocialFeedScreen(
    viewModel: SocialFeedViewModel,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uid = viewModel.currentUserId
    val publicPosts by viewModel.publicPosts.collectAsStateWithLifecycle()
    val myPosts by viewModel.myPosts.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val following by viewModel.following.collectAsStateWithLifecycle()
    val pendingRequests by viewModel.pendingFollowRequests.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val profile by viewModel.myProfile.collectAsStateWithLifecycle()
    val settings by viewModel.platformSettings.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()
    val likedIds by viewModel.likedLocally.collectAsStateWithLifecycle()
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val activeStories by viewModel.activeStories.collectAsStateWithLifecycle()
    val publicReels by viewModel.publicReels.collectAsStateWithLifecycle()
    val activeHashtag by viewModel.activeHashtag.collectAsStateWithLifecycle()
    val hashtagResults by viewModel.hashtagResults.collectAsStateWithLifecycle()
    val activeReelComments by viewModel.activeReelComments.collectAsStateWithLifecycle()
    val likedReels by viewModel.likedReelsLocally.collectAsStateWithLifecycle()
    val localPinnedPostId by viewModel.localPinnedPostId.collectAsStateWithLifecycle()

    val isVerified = profile?.verified == true
    val canPinAny = if (isVerified) {
        canUseVerifiedPerk(true, settings, VerifiedPerkKey.POST_PIN_FIVE)
    } else {
        settings.isRegularEnabled(RegularFeatureKey.PIN_ONE_POST)
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var draftText by remember { mutableStateOf("") }
    var draftVisibility by remember { mutableStateOf(PostVisibility.PUBLIC) }
    var draftBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var draftPinned by remember { mutableStateOf(false) }
    var draftLink by remember { mutableStateOf("") }
    var scheduleOffsetHours by remember { mutableLongStateOf(0L) }
    var searchQuery by remember { mutableStateOf("") }
    var commentsPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var editingPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var editBuffer by remember { mutableStateOf("") }
    var historyPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var reportingPost by remember { mutableStateOf<SocialPostDto?>(null) }
    var reportTargetOverride by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reportReason by remember { mutableStateOf("") }
    var showVerifyDialog by remember { mutableStateOf(false) }
    var showPerksDialog by remember { mutableStateOf(false) }
    var showStoryCreator by remember { mutableStateOf(false) }
    var viewingStories by remember { mutableStateOf<List<SocialStoryDto>?>(null) }
    var showReelCreator by remember { mutableStateOf(false) }
    var activeReelIndex by remember { mutableStateOf<Int?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        val maxAllowed = if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.POST_ALBUMS)) 3 else 1
        val loaded = uris.take(maxAllowed).mapNotNull { uri ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
        }
        if (loaded.isNotEmpty()) draftBitmaps = loaded.take(maxAllowed)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("الشبكة الاجتماعية", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (isVerified) VerifiedBlueBadgeIcon(sizeDp = 18)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("social_feed_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    if (!uid.isNullOrBlank()) {
                        IconButton(
                            onClick = { if (isVerified) showPerksDialog = true else showVerifyDialog = true },
                            modifier = Modifier.testTag("social_feed_verify_btn")
                        ) {
                            Icon(Icons.Outlined.Verified, contentDescription = "التوثيق ومزايا الحساب")
                        }
                    }
                }
            )
        },
        modifier = modifier.testTag("social_feed_screen")
    ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
        ) {
            SyncStatusBanner(syncManager = viewModel.syncManager, modifier = Modifier.widthIn(max = 680.dp))
            Spacer(Modifier.height(6.dp))

            if (uid.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .padding(top = 24.dp)
                        .testTag("social_feed_signed_out_card")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(36.dp))
                        Text("الشبكة الاجتماعية تتطلب تسجيل الدخول", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "سجّل الدخول بحساب Google لنشر المنشورات ومتابعة الحسابات وتلقّي الإشعارات والتقديم على شارة التوثيق. تبقى جميع الأدوات المحلية متاحة بدون تسجيل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onOpenAuth, modifier = Modifier.testTag("social_feed_signin_btn")) {
                            Text("تسجيل الدخول بحساب Google")
                        }
                    }
                }
                return@Scaffold
            }

            if (!banner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(banner.orEmpty(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearBanner() }) { Text("تم") }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            val unreadCount = notifications.count { !it.read }
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp, modifier = Modifier.widthIn(max = 680.dp)) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الرئيسية") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("منشوراتي") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("البحث (${pendingRequests.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("الإشعارات ($unreadCount)") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("المحفوظات (${savedIds.size})") })
                Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("الريلز (${publicReels.size})") }, modifier = Modifier.testTag("social_tab_reels"))
            }
            Spacer(Modifier.height(8.dp))

            val allKnown = remember(publicPosts, myPosts) {
                (publicPosts + myPosts).distinctBy { it.id }
                    .sortedWith(compareByDescending<SocialPostDto> { it.pinned }
                        .thenByDescending { it.createdAt?.toDate()?.time ?: 0L })
            }
            val acceptedFollowingIds = remember(following) {
                following.filter { it.status == "accepted" }.map { it.targetUid }.toSet()
            }

            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                if (selectedTab == 0 && settings.isSocialEnabled(SocialFeatureKey.STORIES)) {
                    item(key = "stories_row") {
                        StoriesRingRow(
                            stories = activeStories,
                            currentUserId = uid,
                            myAvatarBase64 = profile?.avatarBase64,
                            canCreate = true,
                            onCreateStory = { showStoryCreator = true },
                            onOpenAuthorStories = { viewingStories = it },
                            modifier = Modifier.widthIn(max = 680.dp)
                        )
                    }
                }
                if ((selectedTab == 0 || selectedTab == 1) && settings.isSocialEnabled(SocialFeatureKey.POSTS)) {
                    item(key = "composer") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                                OutlinedTextField(
                                    value = draftText,
                                    onValueChange = { draftText = it },
                                    placeholder = { Text("شارك فكرة أو تحديثاً مع مجتمع Sham AI…") },
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth().testTag("social_composer_input")
                                )
                                if (draftBitmaps.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(draftBitmaps) { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "صورة مرفقة للمنشور",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))
                                            )
                                        }
                                    }
                                    TextButton(onClick = { draftBitmaps = emptyList() }) { Text("إزالة الصور") }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PostVisibility.entries.forEach { vis ->
                                        FilterChip(
                                            selected = draftVisibility == vis,
                                            onClick = { draftVisibility = vis },
                                            label = { Text(vis.labelAr) }
                                        )
                                    }
                                    if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.POST_PIN_FIVE)) {
                                        FilterChip(
                                            selected = draftPinned,
                                            onClick = { draftPinned = !draftPinned },
                                            label = { Text("تثبيت") }
                                        )
                                    }
                                }
                                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.POST_SCHEDULE)) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(0L to "الآن", 1L to "+1س", 6L to "+6س", 24L to "+24س").forEach { (hrs, lbl) ->
                                            FilterChip(
                                                selected = scheduleOffsetHours == hrs,
                                                onClick = { scheduleOffsetHours = hrs },
                                                label = { Text(lbl) }
                                            )
                                        }
                                    }
                                }
                                if (canUseVerifiedPerk(isVerified, settings, VerifiedPerkKey.POST_LINKS_CONTACT)) {
                                    OutlinedTextField(
                                        value = draftLink,
                                        onValueChange = { draftLink = it },
                                        placeholder = { Text("رابط اختياري (https://…)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    IconButton(
                                        onClick = {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        modifier = Modifier.testTag("social_composer_add_photo")
                                    ) {
                                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "إضافة صور")
                                    }
                                    Text(
                                        text = "الصور تُضغط تلقائياً",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            val scheduledMs = if (scheduleOffsetHours > 0L) {
                                                System.currentTimeMillis() + scheduleOffsetHours * 3_600_000L
                                            } else 0L
                                            viewModel.createPost(
                                                text = draftText,
                                                visibility = draftVisibility,
                                                mediaBitmaps = draftBitmaps,
                                                pinned = draftPinned,
                                                linkUrl = draftLink,
                                                scheduledAtMs = scheduledMs
                                            )
                                            draftText = ""
                                            draftBitmaps = emptyList()
                                            draftPinned = false
                                            draftLink = ""
                                            scheduleOffsetHours = 0L
                                        },
                                        modifier = Modifier.testTag("social_composer_publish_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("نشر")
                                    }
                                }
                            }
                        }
                    }
                }

                when (selectedTab) {
                    0 -> {
                        if (!activeHashtag.isNullOrBlank()) {
                            item(key = "active_hashtag") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                ) {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.searchByHashtag(null) },
                                        label = { Text("#$activeHashtag  ✕") }
                                    )
                                }
                            }
                        }
                        val feedList = if (!activeHashtag.isNullOrBlank()) hashtagResults else publicPosts
                        if (feedList.isEmpty()) {
                            item {
                                Text(
                                    if (!activeHashtag.isNullOrBlank()) "لا توجد منشورات بالوسم #$activeHashtag." else "لا توجد منشورات عامة بعد. كن أول من ينشر!",
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        } else {
                            items(feedList, key = { it.id }) { post ->
                                SocialPostCard(
                                    post = post,
                                    isMine = post.authorId == uid,
                                    isLiked = post.id in likedIds,
                                    isSaved = post.id in savedIds,
                                    isPinned = post.pinned || (post.authorId == uid && post.id == localPinnedPostId),
                                    canPin = post.authorId == uid && canPinAny,
                                    onOpenAuthor = { if (post.authorId.isNotBlank() && post.authorId != uid) onOpenUserProfile(post.authorId) },
                                    onHashtagClick = { tag -> viewModel.searchByHashtag(tag) },
                                    onMentionClick = { mention ->
                                        searchQuery = mention
                                        viewModel.searchAccounts(mention)
                                        selectedTab = 2
                                    },
                                    onLike = { viewModel.toggleLike(post.id) },
                                    onComment = {
                                        commentsPost = post
                                        viewModel.openComments(post.id)
                                        viewModel.recordPostView(post.id)
                                    },
                                    onSave = { viewModel.toggleSave(post.id) },
                                    onShare = { sharePlainText(context, "${post.authorName}: ${post.text}", "مشاركة المنشور") },
                                    onEdit = { editingPost = post; editBuffer = post.text },
                                    onDelete = { viewModel.deletePost(post.id) },
                                    onPin = { viewModel.togglePin(post) },
                                    onHistory = { historyPost = post },
                                    onReport = { reportingPost = post; reportReason = "" },
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                )
                            }
                        }
                    }
                    1 -> {
                        val mine = myPosts.sortedWith(compareByDescending<SocialPostDto> { it.pinned || it.id == localPinnedPostId }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L })
                        if (mine.isEmpty()) {
                            item { Text("لم تنشر أي منشور بعد.", modifier = Modifier.padding(24.dp)) }
                        } else {
                            items(mine, key = { it.id }) { post ->
                                SocialPostCard(
                                    post = post,
                                    isMine = true,
                                    isLiked = post.id in likedIds,
                                    isSaved = post.id in savedIds,
                                    isPinned = post.pinned || post.id == localPinnedPostId,
                                    canPin = canPinAny,
                                    onOpenAuthor = {},
                                    onHashtagClick = { tag -> viewModel.searchByHashtag(tag); selectedTab = 0 },
                                    onMentionClick = { mention -> searchQuery = mention; viewModel.searchAccounts(mention); selectedTab = 2 },
                                    onLike = { viewModel.toggleLike(post.id) },
                                    onComment = { commentsPost = post; viewModel.openComments(post.id) },
                                    onSave = { viewModel.toggleSave(post.id) },
                                    onShare = { sharePlainText(context, post.text, "مشاركة المنشور") },
                                    onEdit = { editingPost = post; editBuffer = post.text },
                                    onDelete = { viewModel.deletePost(post.id) },
                                    onPin = { viewModel.togglePin(post) },
                                    onHistory = { historyPost = post },
                                    onReport = {},
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                )
                            }
                        }
                    }
                    2 -> {
                        item(key = "search_bar") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("ابحث عن حساب أو @username أو #وسم…") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    val q = searchQuery.trim()
                                    if (q.startsWith("#")) {
                                        viewModel.searchByHashtag(q)
                                        selectedTab = 0
                                    } else {
                                        viewModel.searchAccounts(q)
                                    }
                                }) {
                                    Icon(Icons.Outlined.Search, contentDescription = "بحث")
                                }
                            }
                        }
                        if (pendingRequests.isNotEmpty()) {
                            item { Text("طلبات المتابعة الواردة", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                            items(pendingRequests, key = { it.id }) { req ->
                                Card(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                        Text(req.followerName.ifBlank { req.followerUid }, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { viewModel.respondFollowRequest(req.followerUid, true) }) { Text("قبول") }
                                        TextButton(onClick = { viewModel.respondFollowRequest(req.followerUid, false) }) { Text("رفض") }
                                    }
                                }
                            }
                        }
                        items(searchResults.filter { it.userId != uid }, key = { it.userId }) { acc ->
                            val isFollowing = acc.userId in acceptedFollowingIds
                            val isPending = following.any { it.targetUid == acc.userId && it.status == "pending" }
                            Card(
                                onClick = { onOpenUserProfile(acc.userId) },
                                modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(acc.displayName, fontWeight = FontWeight.Bold)
                                            if (acc.verified) VerifiedBlueBadgeIcon(sizeDp = 15)
                                        }
                                        if (!acc.username.isNullOrBlank()) {
                                            Text("@${acc.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    OutlinedButton(onClick = { viewModel.toggleFollow(acc.userId, acc.displayName, acc.privateAccount) }) {
                                        Text(when {
                                            isFollowing -> "إلغاء المتابعة"
                                            isPending -> "معلّق"
                                            else -> "متابعة"
                                        })
                                    }
                                }
                            }
                        }
                        val matchingPosts = if (searchQuery.trim().length >= 2) {
                            allKnown.filter { it.text.contains(searchQuery.trim(), ignoreCase = true) }
                        } else emptyList()
                        items(matchingPosts, key = { "sp_${it.id}" }) { p ->
                            Card(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(p.authorName, fontWeight = FontWeight.Bold)
                                    Text(p.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    3 -> {
                        if (notifications.isEmpty()) {
                            item { Text("لا توجد إشعارات حالياً.", modifier = Modifier.padding(24.dp)) }
                        } else {
                            items(notifications, key = { it.id }) { n ->
                                Card(
                                    onClick = { if (!n.read) viewModel.markNotificationRead(n.id) },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (n.read) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.secondaryContainer
                                    ),
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                                        Text(n.title, fontWeight = FontWeight.Bold)
                                        Text(n.body, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    4 -> {
                        val saved = allKnown.filter { it.id in savedIds }
                        if (saved.isEmpty()) {
                            item { Text("لم تحفظ أي منشورات بعد.", modifier = Modifier.padding(24.dp)) }
                        } else {
                            items(saved, key = { "sv_${it.id}" }) { post ->
                                SocialPostCard(
                                    post = post,
                                    isMine = post.authorId == uid,
                                    isLiked = post.id in likedIds,
                                    isSaved = true,
                                    isPinned = post.pinned,
                                    canPin = false,
                                    onOpenAuthor = { if (post.authorId.isNotBlank() && post.authorId != uid) onOpenUserProfile(post.authorId) },
                                    onHashtagClick = { tag -> viewModel.searchByHashtag(tag); selectedTab = 0 },
                                    onMentionClick = { mention -> searchQuery = mention; viewModel.searchAccounts(mention); selectedTab = 2 },
                                    onLike = { viewModel.toggleLike(post.id) },
                                    onComment = { commentsPost = post; viewModel.openComments(post.id) },
                                    onSave = { viewModel.toggleSave(post.id) },
                                    onShare = { sharePlainText(context, "${post.authorName}: ${post.text}", "مشاركة المنشور") },
                                    onEdit = {},
                                    onDelete = {},
                                    onPin = {},
                                    onHistory = { historyPost = post },
                                    onReport = {},
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                )
                            }
                        }
                    }
                    5 -> {
                        if (settings.isSocialEnabled(SocialFeatureKey.REELS)) {
                            item(key = "create_reel_btn") {
                                Button(
                                    onClick = { showReelCreator = true },
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp).testTag("social_create_reel_btn")
                                ) { Text("إنشاء ريل جديد") }
                            }
                            item(key = "reels_grid") {
                                ProfileMediaGrid(
                                    posts = emptyList(),
                                    reels = publicReels,
                                    mode = ProfileGridMode.REELS,
                                    localPinnedPostId = null,
                                    onPostClick = {},
                                    onReelClick = { idx -> activeReelIndex = idx },
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)
                                )
                            }
                        } else {
                            item { Text("ميزة الريلز معطّلة حالياً من قِبل الإدارة.", modifier = Modifier.padding(24.dp)) }
                        }
                    }
                }
            }
        }
    }

    commentsPost?.let { post ->
        NestedCommentsDialog(
            title = "التعليقات",
            comments = activeComments,
            onSend = { txt, parentId -> viewModel.addComment(post.id, txt, parentId) },
            onDismiss = { commentsPost = null; viewModel.openComments(null) }
        )
    }

    editingPost?.let { post ->
        AlertDialog(
            onDismissRequest = { editingPost = null },
            title = { Text("تعديل المنشور") },
            text = {
                OutlinedTextField(value = editBuffer, onValueChange = { editBuffer = it }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.editPost(post, editBuffer)
                    editingPost = null
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { editingPost = null }) { Text("إلغاء") } }
        )
    }

    historyPost?.let { post ->
        AlertDialog(
            onDismissRequest = { historyPost = null },
            title = { Text("سجل تعديلات المنشور") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (post.editHistory.isEmpty()) Text("لا توجد تعديلات سابقة.")
                    else post.editHistory.forEachIndexed { idx, old ->
                        Text("نسخة ${idx + 1}: $old", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyPost = null }) { Text("إغلاق") } }
        )
    }

    reportingPost?.let { post ->
        AlertDialog(
            onDismissRequest = { reportingPost = null },
            title = { Text("الإبلاغ عن منشور") },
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
                    viewModel.reportPost(post, reportReason)
                    reportingPost = null
                }) { Text("إرسال البلاغ") }
            },
            dismissButton = { TextButton(onClick = { reportingPost = null }) { Text("إلغاء") } }
        )
    }

    reportTargetOverride?.let { (tType, tId) ->
        AlertDialog(
            onDismissRequest = { reportTargetOverride = null },
            title = { Text("الإبلاغ عن محتوى") },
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
                    viewModel.reportContent(tType, tId, reportReason)
                    reportTargetOverride = null
                }) { Text("إرسال البلاغ") }
            },
            dismissButton = { TextButton(onClick = { reportTargetOverride = null }) { Text("إلغاء") } }
        )
    }

    if (showStoryCreator) {
        StoryCreatorDialog(
            onPublish = { caption, bmp, bgHex, music, stickers ->
                viewModel.createStory(caption, bmp, bgHex, music, stickers)
            },
            onDismiss = { showStoryCreator = false }
        )
    }
    viewingStories?.let { list ->
        StoryViewerDialog(
            stories = list,
            currentUserId = uid,
            onViewed = { viewModel.markStoryViewed(it) },
            onReact = { id, emoji -> viewModel.reactToStory(id, emoji) },
            onDelete = { viewModel.deleteStory(it) },
            onReport = { st -> reportTargetOverride = "story" to st.id; reportReason = "" },
            onDismiss = { viewingStories = null }
        )
    }
    if (showReelCreator) {
        ReelCreatorDialog(
            onPublish = { caption, bmp, uri, dur, music, effect ->
                viewModel.createReel(caption, bmp, uri, dur, music, effect)
            },
            onDismiss = { showReelCreator = false }
        )
    }
    activeReelIndex?.let { idx ->
        ReelsViewerDialog(
            reels = publicReels,
            initialIndex = idx,
            currentUserId = uid,
            likedReelIds = likedReels,
            comments = activeReelComments,
            canLike = settings.isSocialEnabled(SocialFeatureKey.LIKES),
            canComment = settings.isSocialEnabled(SocialFeatureKey.COMMENTS),
            onPageChanged = { reel -> viewModel.recordReelView(reel.id) },
            onToggleLike = { viewModel.toggleReelLike(it) },
            onOpenComments = { viewModel.openReelComments(it) },
            onAddComment = { reelId, txt, parent -> viewModel.addReelComment(reelId, txt, parent) },
            onShare = { reel -> sharePlainText(context, "${reel.authorName}: ${reel.caption}", "مشاركة الريل") },
            onDelete = { viewModel.deleteReel(it) },
            onReport = { reel -> reportTargetOverride = "reel" to reel.id; reportReason = "" },
            onOpenAuthor = { authorId -> onOpenUserProfile(authorId) },
            onDismiss = { activeReelIndex = null }
        )
    }
    if (showVerifyDialog) {
        VerificationRequestDialog(viewModel = viewModel, onDismiss = { showVerifyDialog = false })
    }
    if (showPerksDialog) {
        VerifiedPerksDialog(viewModel = viewModel, onDismiss = { showPerksDialog = false })
    }
}

@Composable
private fun SocialPostCard(
    post: SocialPostDto,
    isMine: Boolean,
    isLiked: Boolean,
    isSaved: Boolean,
    isPinned: Boolean,
    canPin: Boolean,
    onOpenAuthor: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onMentionClick: (String) -> Unit,
    onLike: () -> Unit,
    onComment: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onHistory: () -> Unit,
    onReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, if (isPinned) cs.primary.copy(alpha = 0.5f) else cs.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).clickable(enabled = !isMine, onClick = onOpenAuthor)
                ) {
                    ProfileAvatarWithFrame(avatarBase64 = post.authorAvatarBase64, displayName = post.authorName, size = 36.dp)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(post.authorName.ifBlank { "مستخدم" }, fontWeight = FontWeight.Bold)
                            if (post.authorVerified) VerifiedBlueBadgeIcon(sizeDp = 15)
                            if (isPinned) Icon(Icons.Outlined.PushPin, contentDescription = "مثبّت", tint = cs.primary, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            "${if (post.authorUsername.isNotBlank()) "@${post.authorUsername} • " else ""}${PostVisibility.fromKey(post.visibility).labelAr} • ${post.viewsCount} مشاهدة",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                if (post.editHistory.isNotEmpty()) {
                    IconButton(onClick = onHistory) {
                        Icon(Icons.Outlined.History, contentDescription = "سجل التعديلات", modifier = Modifier.size(18.dp))
                    }
                }
                if (canPin) {
                    IconButton(onClick = onPin) {
                        Icon(Icons.Outlined.PushPin, contentDescription = if (post.pinned) "إلغاء التثبيت" else "تثبيت", modifier = Modifier.size(18.dp))
                    }
                }
                if (isMine) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, contentDescription = "تعديل", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف", tint = cs.error, modifier = Modifier.size(18.dp))
                    }
                } else {
                    IconButton(onClick = onReport) {
                        Icon(Icons.Outlined.Flag, contentDescription = "إبلاغ", modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (post.text.isNotBlank()) {
                AnnotatedSocialText(
                    text = post.text,
                    onHashtagClick = onHashtagClick,
                    onMentionClick = onMentionClick
                )
            }
            if (post.mediaBase64List.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(post.mediaBase64List) { b64 ->
                        val bmp = remember(b64) {
                            runCatching {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }.getOrNull()
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "صورة في المنشور",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = if (post.mediaBase64List.size == 1) 280.dp else 180.dp, height = 180.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    }
                }
            }
            if (post.linkUrl.isNotBlank()) {
                Text(
                    text = post.linkUrl,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(cs.primaryContainer.copy(alpha = 0.4f))
                        .clickable { openExternalUrlSafe(context, post.linkUrl) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onLike) {
                        Icon(
                            if (isLiked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "إعجاب",
                            tint = if (isLiked) cs.error else cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onComment) {
                        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "تعليقات")
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Outlined.Share, contentDescription = "مشاركة")
                    }
                }
                IconButton(onClick = onSave) {
                    Icon(
                        if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (isSaved) "إزالة من المحفوظات" else "حفظ"
                    )
                }
            }
        }
    }
}
