package com.example.viewmodel

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.VerificationAiResult
import com.example.ai.VerificationAiChecker
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.FollowRecordDto
import com.example.data.remote.InAppNotificationDto
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.PostVisibility
import com.example.data.remote.ProfileHighlightDto
import com.example.data.remote.SocialAnalyticsSummary
import com.example.data.remote.SocialCommentDto
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialReelDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.UserProfileDto
import com.example.data.remote.VerificationRequestDto
import com.example.data.remote.VerifiedProfileConfigDto
import com.example.di.ShamContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SocialFeedViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.socialNetworkRepository
    private val aiChecker = container.verificationAiChecker

    val syncManager = container.offlineSyncManager

    val publicPosts: StateFlow<List<SocialPostDto>> = repo.observePublicFeed(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myPosts: StateFlow<List<SocialPostDto>> = repo.observeMyPosts(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedPostIds: StateFlow<Set<String>> = repo.observeSavedPostIds(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val following: StateFlow<List<FollowRecordDto>> = repo.observeMyFollowing(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingFollowRequests: StateFlow<List<FollowRecordDto>> = repo.observePendingFollowRequests(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val notifications: StateFlow<List<InAppNotificationDto>> = repo.observeNotifications(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myProfile: StateFlow<UserProfileDto?> = repo.observeMyProfile(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val platformSettings: StateFlow<PlatformSettingsDto> = repo.observePlatformSettings(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlatformSettingsDto())

    val verifiedConfig: StateFlow<VerifiedProfileConfigDto> = repo.observeVerifiedProfileConfig(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VerifiedProfileConfigDto())

    val myVerificationRequests: StateFlow<List<VerificationRequestDto>> = repo.observeMyVerificationRequests(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeStories: StateFlow<List<SocialStoryDto>> = repo.observeActivePublicStories(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myStories: StateFlow<List<SocialStoryDto>> = repo.observeUserStories(currentUserId.orEmpty(), currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myHighlights: StateFlow<List<ProfileHighlightDto>> = repo.observeUserHighlights(currentUserId.orEmpty(), currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val publicReels: StateFlow<List<SocialReelDto>> = repo.observePublicReels(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myReels: StateFlow<List<SocialReelDto>> = repo.observeUserReels(currentUserId.orEmpty(), currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myFollowers: StateFlow<List<FollowRecordDto>> = repo.observeMyFollowers(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myAnalytics: StateFlow<SocialAnalyticsSummary> = combine(
        myPosts, myReels, myStories, myFollowers, following
    ) { posts, reels, stories, followers, foll ->
        SocialAnalyticsSummary(
            totalPosts = posts.size,
            totalReels = reels.size,
            totalStories = stories.size,
            totalViews = posts.sumOf { it.viewsCount } + reels.sumOf { it.viewsCount },
            totalLikes = posts.sumOf { it.likesCount } + reels.sumOf { it.likesCount },
            totalComments = posts.sumOf { it.commentsCount } + reels.sumOf { it.commentsCount },
            followersCount = followers.size,
            followingCount = foll.count { it.status == "accepted" }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SocialAnalyticsSummary())

    private val _searchResults = MutableStateFlow<List<ChatDirectoryProfileDto>>(emptyList())
    val searchResults: StateFlow<List<ChatDirectoryProfileDto>> = _searchResults.asStateFlow()

    private val _activeHashtag = MutableStateFlow<String?>(null)
    val activeHashtag: StateFlow<String?> = _activeHashtag.asStateFlow()

    private val _hashtagResults = MutableStateFlow<List<SocialPostDto>>(emptyList())
    val hashtagResults: StateFlow<List<SocialPostDto>> = _hashtagResults.asStateFlow()

    private val _activeComments = MutableStateFlow<List<SocialCommentDto>>(emptyList())
    val activeComments: StateFlow<List<SocialCommentDto>> = _activeComments.asStateFlow()

    private val _activeReelComments = MutableStateFlow<List<SocialCommentDto>>(emptyList())
    val activeReelComments: StateFlow<List<SocialCommentDto>> = _activeReelComments.asStateFlow()

    private val _likedLocally = MutableStateFlow<Set<String>>(emptySet())
    val likedLocally: StateFlow<Set<String>> = _likedLocally.asStateFlow()

    private val _likedReelsLocally = MutableStateFlow<Set<String>>(emptySet())
    val likedReelsLocally: StateFlow<Set<String>> = _likedReelsLocally.asStateFlow()

    private val _localPinnedPostId = MutableStateFlow(repo.getLocalPinnedPostId(currentUserId))
    val localPinnedPostId: StateFlow<String?> = _localPinnedPostId.asStateFlow()

    private val _viewedProfile = MutableStateFlow<ChatDirectoryProfileDto?>(null)
    val viewedProfile: StateFlow<ChatDirectoryProfileDto?> = _viewedProfile.asStateFlow()

    private val _viewedVerifiedConfig = MutableStateFlow(VerifiedProfileConfigDto())
    val viewedVerifiedConfig: StateFlow<VerifiedProfileConfigDto> = _viewedVerifiedConfig.asStateFlow()

    private val _viewedPosts = MutableStateFlow<List<SocialPostDto>>(emptyList())
    val viewedPosts: StateFlow<List<SocialPostDto>> = _viewedPosts.asStateFlow()

    private val _viewedReels = MutableStateFlow<List<SocialReelDto>>(emptyList())
    val viewedReels: StateFlow<List<SocialReelDto>> = _viewedReels.asStateFlow()

    private val _viewedHighlights = MutableStateFlow<List<ProfileHighlightDto>>(emptyList())
    val viewedHighlights: StateFlow<List<ProfileHighlightDto>> = _viewedHighlights.asStateFlow()

    private val _viewedStories = MutableStateFlow<List<SocialStoryDto>>(emptyList())
    val viewedStories: StateFlow<List<SocialStoryDto>> = _viewedStories.asStateFlow()

    private val _isViewedUserBlocked = MutableStateFlow(false)
    val isViewedUserBlocked: StateFlow<Boolean> = _isViewedUserBlocked.asStateFlow()

    private val _aiCheckBusy = MutableStateFlow(false)
    val aiCheckBusy: StateFlow<Boolean> = _aiCheckBusy.asStateFlow()

    private val _aiCheckResult = MutableStateFlow<VerificationAiResult?>(null)
    val aiCheckResult: StateFlow<VerificationAiResult?> = _aiCheckResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var commentsJob: Job? = null
    private var reelCommentsJob: Job? = null
    private var viewedUserJob: Job? = null

    init {
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch { syncManager.drainQueue() }
        }
    }

    fun clearBanner() { _statusBanner.value = null }
    fun clearAiCheckResult() { _aiCheckResult.value = null }

    fun openComments(postId: String?) {
        commentsJob?.cancel()
        if (postId.isNullOrBlank()) {
            _activeComments.value = emptyList()
            return
        }
        commentsJob = viewModelScope.launch {
            repo.observeComments(postId).collect { _activeComments.value = it }
        }
    }

    fun createPost(
        text: String,
        visibility: PostVisibility,
        mediaBitmaps: List<Bitmap> = emptyList(),
        pinned: Boolean = false,
        styleKey: String = "default",
        linkUrl: String = "",
        contactLabel: String = "",
        mediaLayout: String = "stack",
        scheduledAtMs: Long = 0L,
        videoLocalUri: String = "",
        durationMs: Long = 0L
    ) {
        viewModelScope.launch {
            val encoded = mediaBitmaps.take(3).map { bmp ->
                VerificationAiChecker.encodeSelfieBase64(bmp, maxDim = if (mediaBitmaps.size > 1) 480 else 640)
                    .take(150_000)
            }
            repo.createPost(text, visibility, encoded, pinned, styleKey, linkUrl, contactLabel, mediaLayout, scheduledAtMs, videoLocalUri, durationMs)
                .onSuccess { syncedNow ->
                    _statusBanner.value = if (syncedNow) {
                        "تم نشر المنشور بنجاح."
                    } else {
                        "تم حفظ المنشور محلياً وسيتم نشره تلقائياً عند عودة الإنترنت."
                    }
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun editPost(post: SocialPostDto, newText: String) {
        viewModelScope.launch {
            val keepHistory = myProfile.value?.verified == true
            repo.editPost(post, newText, keepHistory)
                .onSuccess { _statusBanner.value = "تم تحديث المنشور." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repo.deletePost(postId)
                .onSuccess { _statusBanner.value = "تم حذف المنشور." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun togglePin(post: SocialPostDto) {
        viewModelScope.launch {
            if (myProfile.value?.verified == true) {
                val pinnedCount = myPosts.value.count { it.pinned }
                repo.togglePinPost(post, pinnedCount)
                    .onSuccess { _statusBanner.value = if (post.pinned) "تم إلغاء تثبيت المنشور." else "تم تثبيت المنشور." }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            } else {
                val uid = currentUserId ?: return@launch
                val next = repo.toggleLocalPinnedPostId(uid, post.id)
                _localPinnedPostId.value = next
                _statusBanner.value = if (next == null) "تم إلغاء تثبيت المنشور." else "تم تثبيت المنشور محلياً أعلى ملفك (حتى 5 منشورات سحابية للموثّقين)."
            }
        }
    }

    fun toggleLike(postId: String) {
        val current = postId in _likedLocally.value
        _likedLocally.value = if (current) _likedLocally.value - postId else _likedLocally.value + postId
        viewModelScope.launch {
            repo.toggleLike(postId, current)
        }
    }

    fun toggleSave(postId: String) {
        val current = postId in savedPostIds.value
        viewModelScope.launch {
            repo.toggleSavePost(postId, current)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addComment(postId: String, text: String, parentCommentId: String = "") {
        viewModelScope.launch {
            repo.addComment(postId, text, parentCommentId)
                .onSuccess { synced ->
                    if (!synced) _statusBanner.value = "تم حفظ التعليق محلياً وسيُرسل عند عودة الإنترنت."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun searchAccounts(query: String) {
        viewModelScope.launch {
            repo.searchAccounts(query)
                .onSuccess { _searchResults.value = it }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleFollow(targetUid: String, targetName: String, targetIsPrivate: Boolean) {
        val existing = following.value.firstOrNull { it.targetUid == targetUid }
        viewModelScope.launch {
            if (existing != null) {
                repo.unfollow(targetUid)
                    .onSuccess { _statusBanner.value = "تم إلغاء المتابعة / الطلب." }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            } else {
                repo.followOrRequest(targetUid, targetName, targetIsPrivate)
                    .onSuccess { status ->
                        _statusBanner.value = if (status == "pending") "تم إرسال طلب المتابعة." else "تمت متابعة $targetName."
                    }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
        }
    }

    fun respondFollowRequest(followerUid: String, accept: Boolean) {
        viewModelScope.launch {
            repo.respondFollowRequest(followerUid, accept)
                .onSuccess { _statusBanner.value = if (accept) "تم قبول طلب المتابعة." else "تم رفض طلب المتابعة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun setPrivateAccount(isPrivate: Boolean) {
        viewModelScope.launch {
            repo.setPrivateAccount(isPrivate)
                .onSuccess { _statusBanner.value = if (isPrivate) "أصبح حسابك خاصاً." else "أصبح حسابك عاماً." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun reportPost(post: SocialPostDto, reason: String) {
        viewModelScope.launch {
            repo.reportPost(post, reason)
                .onSuccess { _statusBanner.value = "تم إرسال البلاغ لمراجعة الإدارة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repo.markNotificationRead(id) }
    }

    fun inspectSelfieWithAi(bitmap: Bitmap) {
        viewModelScope.launch {
            _aiCheckBusy.value = true
            aiChecker.inspectSelfie(bitmap)
                .onSuccess { _aiCheckResult.value = it }
                .onFailure { err ->
                    _aiCheckResult.value = VerificationAiResult(
                        hasRealPerson = false,
                        clearAndWellLit = false,
                        likelyLiveNotScreen = false,
                        appropriate = true,
                        qualityScore = 0,
                        summaryAr = "تعذّر إكمال الفحص الأولي بالذكاء الاصطناعي (${err.localizedMessage ?: "خطأ اتصال"}). يمكنك المحاولة مجدداً أو إرسال الصورة لمراجعة مالك المنصة.",
                        issuesAr = listOf("فحص الذكاء الاصطناعي لم يكتمل")
                    )
                }
            _aiCheckBusy.value = false
        }
    }

    fun submitLiveCameraVerification(bitmap: Bitmap) {
        viewModelScope.launch {
            val encoded = VerificationAiChecker.encodeSelfieBase64(bitmap)
            val ai = _aiCheckResult.value
            val checks = if (ai != null) {
                listOf(
                    "وجه حقيقي واضح: ${if (ai.hasRealPerson) "نعم" else "لا"}",
                    "وضوح وإضاءة جيدة: ${if (ai.clearAndWellLit) "نعم" else "لا"}",
                    "لقطة مباشرة وليست من شاشة: ${if (ai.likelyLiveNotScreen) "نعم" else "غير مؤكد"}",
                    "محتوى مناسب: ${if (ai.appropriate) "نعم" else "لا"}"
                ) + ai.issuesAr
            } else emptyList()
            repo.submitLiveCameraVerificationRequest(
                selfieBase64 = encoded,
                aiPassed = ai?.passedPreliminaryCheck == true,
                aiScore = ai?.qualityScore ?: 0,
                aiSummary = ai?.summaryAr ?: "لم يُجرَ فحص أولي — بانتظار مراجعة مالك المنصة.",
                aiChecks = checks,
                profile = myProfile.value
            ).onSuccess {
                _aiCheckResult.value = null
                _statusBanner.value = "تم إرسال طلب التوثيق بسرية لمالك المنصة للمراجعة."
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun deleteMyVerificationRequest(reqId: String) {
        viewModelScope.launch {
            repo.deleteMyVerificationRequest(reqId)
                .onSuccess { _statusBanner.value = "تم حذف طلب وصورة التوثيق بنجاح." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun saveVerifiedProfileConfig(config: VerifiedProfileConfigDto) {
        viewModelScope.launch {
            val verified = myProfile.value?.verified == true
            repo.saveVerifiedProfileConfig(config, verified)
                .onSuccess { _statusBanner.value = "تم حفظ إعدادات الحساب الموثّق." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun openReelComments(reelId: String?) {
        reelCommentsJob?.cancel()
        if (reelId.isNullOrBlank()) {
            _activeReelComments.value = emptyList(); return
        }
        reelCommentsJob = viewModelScope.launch {
            repo.observeReelComments(reelId).collect { _activeReelComments.value = it }
        }
    }

    fun createStory(
        caption: String,
        mediaBitmap: Bitmap? = null,
        backgroundHex: Long = 0xFF064E3BL,
        musicLabel: String = "",
        stickers: List<String> = emptyList(),
        visibility: PostVisibility = PostVisibility.PUBLIC
    ) {
        viewModelScope.launch {
            val encoded = mediaBitmap?.let { VerificationAiChecker.encodeSelfieBase64(it, maxDim = 640).take(380_000) }.orEmpty()
            repo.createStory(caption, encoded, backgroundHex, musicLabel, stickers, visibility)
                .onSuccess { synced ->
                    _statusBanner.value = if (synced) "تم نشر القصة لمدة 24 ساعة." else "تم حفظ القصة محلياً وستُنشر عند عودة الإنترنت."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteStory(storyId: String) {
        viewModelScope.launch {
            repo.deleteStory(storyId)
                .onSuccess { _statusBanner.value = "تم حذف القصة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun markStoryViewed(storyId: String) {
        viewModelScope.launch { repo.markStoryViewed(storyId) }
    }

    fun reactToStory(storyId: String, emoji: String) {
        viewModelScope.launch {
            repo.reactToStory(storyId, emoji)
                .onSuccess { _statusBanner.value = "تم إرسال التفاعل $emoji." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun createHighlight(title: String, coverEmoji: String, accentHex: Long, storyIds: List<String>) {
        viewModelScope.launch {
            repo.createHighlight(title, coverEmoji, accentHex, storyIds)
                .onSuccess { _statusBanner.value = "تم إنشاء الهايلايت." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteHighlight(highlightId: String) {
        viewModelScope.launch {
            repo.deleteHighlight(highlightId)
                .onSuccess { _statusBanner.value = "تم حذف الهايلايت." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun createReel(
        caption: String,
        thumbnailBitmap: Bitmap? = null,
        videoLocalUri: String = "",
        durationMs: Long = 0L,
        musicLabel: String = "",
        effectLabel: String = "",
        visibility: PostVisibility = PostVisibility.PUBLIC
    ) {
        viewModelScope.launch {
            val encoded = thumbnailBitmap?.let { VerificationAiChecker.encodeSelfieBase64(it, maxDim = 540).take(320_000) }.orEmpty()
            repo.createReel(caption, encoded, videoLocalUri, durationMs, musicLabel, effectLabel, visibility)
                .onSuccess { synced ->
                    _statusBanner.value = if (synced) "تم نشر الريل بنجاح." else "تم حفظ الريل محلياً وسيُنشر عند عودة الإنترنت."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteReel(reelId: String) {
        viewModelScope.launch {
            repo.deleteReel(reelId)
                .onSuccess { _statusBanner.value = "تم حذف الريل." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleReelLike(reelId: String) {
        val current = reelId in _likedReelsLocally.value
        _likedReelsLocally.value = if (current) _likedReelsLocally.value - reelId else _likedReelsLocally.value + reelId
        viewModelScope.launch { repo.toggleReelLike(reelId, current) }
    }

    fun addReelComment(reelId: String, text: String, parentCommentId: String = "") {
        viewModelScope.launch {
            repo.addReelComment(reelId, text, parentCommentId)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun recordPostView(postId: String) {
        viewModelScope.launch { repo.incrementPostView(postId) }
    }

    fun recordReelView(reelId: String) {
        viewModelScope.launch { repo.incrementReelView(reelId) }
    }

    fun updateProfileDetails(displayName: String, bio: String, links: List<String>) {
        viewModelScope.launch {
            repo.updateMyProfileDetails(displayName, bio, links)
                .onSuccess { _statusBanner.value = "تم تحديث الملف الشخصي." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updateAvatar(bitmap: Bitmap) {
        viewModelScope.launch {
            val encoded = VerificationAiChecker.encodeSelfieBase64(bitmap, maxDim = 360).take(220_000)
            repo.updateMyAvatarBase64(encoded)
                .onSuccess { _statusBanner.value = "تم تحديث الصورة الشخصية." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun searchByHashtag(rawTag: String?) {
        val clean = rawTag?.trim()?.removePrefix("#")?.lowercase().orEmpty()
        if (clean.isBlank()) {
            _activeHashtag.value = null
            _hashtagResults.value = emptyList()
            return
        }
        _activeHashtag.value = clean
        viewModelScope.launch {
            repo.searchPostsByHashtag(clean)
                .onSuccess { _hashtagResults.value = it }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun reportContent(targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            repo.reportContent(targetType, targetId, reason)
                .onSuccess { _statusBanner.value = "تم إرسال البلاغ لمراجعة الإدارة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun loadOtherUserProfile(targetUid: String) {
        viewedUserJob?.cancel()
        if (targetUid.isBlank()) return
        viewedUserJob = viewModelScope.launch {
            _isViewedUserBlocked.value = repo.isUserBlocked(targetUid)
            launch { repo.observeDirectoryProfile(targetUid, currentUserId).collect { _viewedProfile.value = it } }
            launch { repo.observeVerifiedProfileConfig(targetUid).collect { _viewedVerifiedConfig.value = it } }
            launch { repo.observeUserPosts(targetUid, currentUserId).collect { _viewedPosts.value = it } }
            launch { repo.observeUserReels(targetUid, currentUserId).collect { _viewedReels.value = it } }
            launch { repo.observeUserHighlights(targetUid, currentUserId).collect { _viewedHighlights.value = it } }
            launch {
                repo.observeUserStories(targetUid, currentUserId).collect { list ->
                    _viewedStories.value = list.filter { !it.isExpired() }
                }
            }
        }
    }

    fun toggleBlockUser(targetUid: String, displayName: String) {
        viewModelScope.launch {
            if (_isViewedUserBlocked.value) {
                repo.unblockUser(targetUid)
                    .onSuccess {
                        _isViewedUserBlocked.value = false
                        _statusBanner.value = "تم إلغاء حظر $displayName."
                    }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            } else {
                repo.blockUser(targetUid, displayName)
                    .onSuccess {
                        _isViewedUserBlocked.value = true
                        _statusBanner.value = "تم حظر $displayName بنجاح."
                    }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
        }
    }
}
