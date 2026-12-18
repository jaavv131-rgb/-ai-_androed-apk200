package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AdminAuditLogDto
import com.example.data.remote.AdminRole
import com.example.data.remote.AdminRoleRecordDto
import com.example.data.remote.AdminStatsSummary
import com.example.data.remote.AppAnnouncementDto
import com.example.data.remote.BannedUserDto
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.LoginApprovalHistoryDto
import com.example.data.remote.LoginApprovalRequestDto
import com.example.data.remote.LoginApprovalStatus
import com.example.data.remote.PlatformSettingsDto
import com.example.data.remote.ShamStatusDto
import com.example.data.remote.SocialPostDto
import com.example.data.remote.SocialReelDto
import com.example.data.remote.SocialStoryDto
import com.example.data.remote.SupportTicketDto
import com.example.data.remote.SyncedProjectIndexDto
import com.example.data.remote.UserProfileDto
import com.example.data.remote.UserReportDto
import com.example.data.remote.VerificationRequestDto
import com.example.data.remote.VerificationStatus
import com.example.di.ShamContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminPanelViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.adminRepository
    private val governance = container.ownerGovernanceRepository
    private val loginApproval = container.loginApprovalRepository

    private val _adminRole = MutableStateFlow(AdminRole.NONE)
    val adminRole: StateFlow<AdminRole> = _adminRole.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isPlatformOwner = MutableStateFlow(false)
    val isPlatformOwner: StateFlow<Boolean> = _isPlatformOwner.asStateFlow()

    private val _reports = MutableStateFlow<List<UserReportDto>>(emptyList())
    val reports: StateFlow<List<UserReportDto>> = _reports.asStateFlow()

    private val _tickets = MutableStateFlow<List<SupportTicketDto>>(emptyList())
    val tickets: StateFlow<List<SupportTicketDto>> = _tickets.asStateFlow()

    private val _directoryUsers = MutableStateFlow<List<ChatDirectoryProfileDto>>(emptyList())
    val directoryUsers: StateFlow<List<ChatDirectoryProfileDto>> = _directoryUsers.asStateFlow()

    private val _allUsers = MutableStateFlow<List<UserProfileDto>>(emptyList())
    val allUsers: StateFlow<List<UserProfileDto>> = _allUsers.asStateFlow()

    private val _bannedUsers = MutableStateFlow<List<BannedUserDto>>(emptyList())
    val bannedUsers: StateFlow<List<BannedUserDto>> = _bannedUsers.asStateFlow()

    private val _statuses = MutableStateFlow<List<ShamStatusDto>>(emptyList())
    val statuses: StateFlow<List<ShamStatusDto>> = _statuses.asStateFlow()

    private val _announcements = MutableStateFlow<List<AppAnnouncementDto>>(emptyList())
    val announcements: StateFlow<List<AppAnnouncementDto>> = _announcements.asStateFlow()

    private val _socialPosts = MutableStateFlow<List<SocialPostDto>>(emptyList())
    val socialPosts: StateFlow<List<SocialPostDto>> = _socialPosts.asStateFlow()

    private val _socialStories = MutableStateFlow<List<SocialStoryDto>>(emptyList())
    val socialStories: StateFlow<List<SocialStoryDto>> = _socialStories.asStateFlow()

    private val _socialReels = MutableStateFlow<List<SocialReelDto>>(emptyList())
    val socialReels: StateFlow<List<SocialReelDto>> = _socialReels.asStateFlow()

    private val _verificationRequests = MutableStateFlow<List<VerificationRequestDto>>(emptyList())
    val verificationRequests: StateFlow<List<VerificationRequestDto>> = _verificationRequests.asStateFlow()

    private val _moderators = MutableStateFlow<List<AdminRoleRecordDto>>(emptyList())
    val moderators: StateFlow<List<AdminRoleRecordDto>> = _moderators.asStateFlow()

    private val _platformSettings = MutableStateFlow(PlatformSettingsDto())
    val platformSettings: StateFlow<PlatformSettingsDto> = _platformSettings.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AdminAuditLogDto>>(emptyList())
    val auditLogs: StateFlow<List<AdminAuditLogDto>> = _auditLogs.asStateFlow()

    private val _inspectedProjects = MutableStateFlow<List<SyncedProjectIndexDto>>(emptyList())
    val inspectedProjects: StateFlow<List<SyncedProjectIndexDto>> = _inspectedProjects.asStateFlow()

    private val _loginRequests = MutableStateFlow<List<LoginApprovalRequestDto>>(emptyList())
    val loginRequests: StateFlow<List<LoginApprovalRequestDto>> = _loginRequests.asStateFlow()

    val pendingLoginRequestsCount: StateFlow<Int> = _loginRequests
        .map { list -> list.count { it.approvalStatus == LoginApprovalStatus.PENDING } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    private val _selectedLoginRequestHistory = MutableStateFlow<List<LoginApprovalHistoryDto>>(emptyList())
    val selectedLoginRequestHistory: StateFlow<List<LoginApprovalHistoryDto>> = _selectedLoginRequestHistory.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val stats: StateFlow<AdminStatsSummary> = combine(
        _directoryUsers,
        _reports,
        _tickets,
        _bannedUsers,
        _statuses,
        _announcements
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val users = arr[0] as List<ChatDirectoryProfileDto>
        @Suppress("UNCHECKED_CAST")
        val reps = arr[1] as List<UserReportDto>
        @Suppress("UNCHECKED_CAST")
        val tks = arr[2] as List<SupportTicketDto>
        @Suppress("UNCHECKED_CAST")
        val bans = arr[3] as List<BannedUserDto>
        @Suppress("UNCHECKED_CAST")
        val sts = arr[4] as List<ShamStatusDto>
        @Suppress("UNCHECKED_CAST")
        val anns = arr[5] as List<AppAnnouncementDto>
        val now = System.currentTimeMillis()
        AdminStatsSummary(
            totalDirectoryUsers = users.size,
            pendingReports = reps.count { it.status == "pending" || it.status == "in_review" },
            openTickets = tks.count { it.status == "open" },
            bannedUsers = bans.size,
            activeStatuses = sts.count { (it.expiresAt?.toDate()?.time ?: Long.MAX_VALUE) > now },
            activeAnnouncements = anns.count { it.active }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AdminStatsSummary())

    private var adminStreamJob: Job? = null
    private var ownerStreamJob: Job? = null
    private var loginHistoryJob: Job? = null

    init {
        viewModelScope.launch {
            governance.observeAdminRole(currentUserId).collect { role ->
                _adminRole.value = role
                val verifiedAdmin = role != AdminRole.NONE
                val isOwner = role == AdminRole.OWNER
                _isAdmin.value = verifiedAdmin
                _isPlatformOwner.value = isOwner
                if (verifiedAdmin) startAdminStreams() else stopAdminStreams()
                if (isOwner) startOwnerStreams() else stopOwnerStreams()
            }
        }
    }

    private fun startAdminStreams() {
        if (adminStreamJob?.isActive == true) return
        adminStreamJob = viewModelScope.launch {
            launch { repo.observeAllReportsForAdmin().collect { _reports.value = it } }
            launch { repo.observeAllTicketsForAdmin().collect { _tickets.value = it } }
            launch { repo.observeDirectoryUsersForAdmin().collect { _directoryUsers.value = it } }
            launch { repo.observeBannedUsers().collect { _bannedUsers.value = it } }
            launch { repo.observeStatusesForAdmin().collect { _statuses.value = it } }
            launch { repo.observeAllAnnouncementsForAdmin().collect { _announcements.value = it } }
            launch { governance.observeSocialPostsForModeration().collect { _socialPosts.value = it } }
            launch { governance.observeStoriesForModeration().collect { _socialStories.value = it } }
            launch { governance.observeReelsForModeration().collect { _socialReels.value = it } }
        }
    }

    private fun stopAdminStreams() {
        adminStreamJob?.cancel()
        adminStreamJob = null
        _reports.value = emptyList()
        _tickets.value = emptyList()
        _directoryUsers.value = emptyList()
        _bannedUsers.value = emptyList()
        _statuses.value = emptyList()
        _announcements.value = emptyList()
        _socialPosts.value = emptyList()
        _socialStories.value = emptyList()
        _socialReels.value = emptyList()
    }

    private fun startOwnerStreams() {
        if (ownerStreamJob?.isActive == true) return
        ownerStreamJob = viewModelScope.launch {
            launch { governance.observeAllUsersForOwner().collect { _allUsers.value = it } }
            launch { governance.observeVerificationRequests().collect { _verificationRequests.value = it } }
            launch { governance.observeModerators().collect { _moderators.value = it } }
            launch { governance.observePlatformSettings().collect { _platformSettings.value = it } }
            launch { governance.observeAuditLogs().collect { _auditLogs.value = it } }
            launch { loginApproval.observeAllLoginRequestsForOwner().collect { _loginRequests.value = it } }
        }
    }

    private fun stopOwnerStreams() {
        ownerStreamJob?.cancel()
        ownerStreamJob = null
        loginHistoryJob?.cancel()
        loginHistoryJob = null
        _allUsers.value = emptyList()
        _verificationRequests.value = emptyList()
        _moderators.value = emptyList()
        _auditLogs.value = emptyList()
        _inspectedProjects.value = emptyList()
        _loginRequests.value = emptyList()
        _selectedLoginRequestHistory.value = emptyList()
    }

    fun clearMessage() { _statusMessage.value = null }

    fun updateReportModeration(reportId: String, status: String, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.updateReportModeration(reportId, status, note)
                .onSuccess {
                    governance.appendAuditLog("moderate_report", targetType = "report", targetId = reportId, reason = "$status: $note")
                    _statusMessage.value = "تم تحديث حالة البلاغ."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun replyToTicketAsAdmin(ticketId: String, body: String, newStatus: String = "answered") {
        if (body.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            repo.sendAdminTicketReply(ticketId, body, newStatus)
                .onSuccess {
                    governance.appendAuditLog("reply_ticket", targetType = "ticket", targetId = ticketId, reason = newStatus)
                    _statusMessage.value = "تم إرسال رد الإدارة وتحديث التذكرة."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun banUser(targetUid: String, displayName: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.banUser(targetUid, displayName, reason)
                .onSuccess {
                    governance.appendAuditLog("ban_user", targetUid = targetUid, targetType = "user", targetId = targetUid, reason = reason)
                    _statusMessage.value = "تم حظر المستخدم ($displayName) على مستوى النظام."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun unbanUser(targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.unbanUser(targetUid)
                .onSuccess {
                    governance.appendAuditLog("unban_user", targetUid = targetUid, targetType = "user", targetId = targetUid, reason = "رفع الحظر")
                    _statusMessage.value = "تم رفع الحظر عن المستخدم."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.deleteStatusAsAdmin(statusId)
                .onSuccess {
                    governance.appendAuditLog("delete_status", targetType = "status", targetId = statusId)
                    _statusMessage.value = "تمت إزالة الحالة من النظام."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteSocialPost(postId: String, authorUid: String, reason: String = "مخالفة السياسات") {
        viewModelScope.launch {
            _isBusy.value = true
            governance.deleteSocialPostAsAdmin(postId, authorUid, reason)
                .onSuccess { _statusMessage.value = "تم حذف المنشور وتسجيل العملية." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteSocialStory(storyId: String, authorUid: String, reason: String = "مخالفة السياسات") {
        viewModelScope.launch {
            _isBusy.value = true
            governance.deleteStoryAsAdmin(storyId, authorUid, reason)
                .onSuccess { _statusMessage.value = "تم حذف القصة وتسجيل العملية." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteSocialReel(reelId: String, authorUid: String, reason: String = "مخالفة السياسات") {
        viewModelScope.launch {
            _isBusy.value = true
            governance.deleteReelAsAdmin(reelId, authorUid, reason)
                .onSuccess { _statusMessage.value = "تم حذف الريل وتسجيل العملية." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun publishAnnouncement(title: String, body: String, severity: String) {
        if (title.trim().length < 2 || body.trim().length < 2) {
            _statusMessage.value = "أدخل عنواناً ونصاً للإعلان أولاً."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repo.publishAnnouncement(title, body, severity)
                .onSuccess {
                    governance.appendAuditLog("publish_announcement", targetType = "announcement", reason = title)
                    _statusMessage.value = "تم نشر الإعلان لجميع المستخدمين."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun toggleAnnouncement(annId: String, active: Boolean) {
        viewModelScope.launch {
            repo.toggleAnnouncementActive(annId, active)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun deleteAnnouncement(annId: String) {
        viewModelScope.launch {
            repo.deleteAnnouncement(annId)
                .onSuccess { _statusMessage.value = "تم حذف الإعلان." }
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    // --- Platform Owner-only Actions ---

    fun grantDirectBlueBadge(targetUid: String, displayName: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.grantDirectBlueBadge(targetUid, displayName, reason)
                .onSuccess { _statusMessage.value = "تم منح الشارة الزرقاء مباشرة لـ $displayName." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun revokeBlueBadge(targetUid: String, displayName: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.revokeBlueBadge(targetUid, displayName, reason)
                .onSuccess { _statusMessage.value = "تمت إزالة الشارة الزرقاء عن $displayName دون حذف ملفاته." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun setAccountDisabled(targetUid: String, disabled: Boolean, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.setAccountDisabled(targetUid, disabled, reason)
                .onSuccess { _statusMessage.value = if (disabled) "تم تعطيل الحساب." else "تم إعادة تفعيل الحساب." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun terminateUserSessions(targetUid: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.terminateUserSessions(targetUid, reason)
                .onSuccess { _statusMessage.value = "تم إنهاء جميع جلسات المستخدم." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun reviewVerification(request: VerificationRequestDto, decision: VerificationStatus, note: String, deletePhoto: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.reviewVerificationRequest(request, decision, note, deletePhoto)
                .onSuccess { _statusMessage.value = "تم تنفيذ القرار: ${decision.labelAr}." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteVerificationRequest(reqId: String, targetUid: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.deleteVerificationPhoto(reqId, targetUid, reason)
                .onSuccess { _statusMessage.value = "تم حذف صورة وطلب التوثيق." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun grantModerator(targetUid: String, displayName: String, email: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.grantModerator(targetUid, displayName, email, reason)
                .onSuccess { _statusMessage.value = "تم تعيين $displayName كمشرف." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun revokeModerator(targetUid: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.revokeModerator(targetUid, reason)
                .onSuccess { _statusMessage.value = "تم سحب صلاحية الإشراف." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun toggleVerifiedPerk(perkKey: String, enabled: Boolean) {
        viewModelScope.launch {
            governance.updatePerkFlag(perkKey, enabled)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleSocialFeature(flagKey: String, enabled: Boolean) {
        viewModelScope.launch {
            governance.updateSocialFlag(flagKey, enabled)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleRegularFeature(flagKey: String, enabled: Boolean) {
        viewModelScope.launch {
            governance.updateRegularFlag(flagKey, enabled)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleVerificationRequests(enabled: Boolean) {
        viewModelScope.launch {
            governance.updateVerificationRequestsEnabled(enabled)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun toggleMaintenanceMode(enabled: Boolean) {
        viewModelScope.launch {
            governance.updateMaintenanceMode(enabled)
                .onFailure { _statusMessage.value = it.localizedMessage }
        }
    }

    fun inspectUserProjects(targetUid: String?, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            governance.fetchUserProjectsForOwner(targetUid, reason)
                .onSuccess {
                    _inspectedProjects.value = it
                    _statusMessage.value = "تم جلب ${it.size} مشروع وتوثيق عملية الاطلاع في سجل التدقيق."
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun loadLoginRequestHistory(targetUid: String?) {
        loginHistoryJob?.cancel()
        loginHistoryJob = null
        if (targetUid.isNullOrBlank() || !_isPlatformOwner.value) {
            _selectedLoginRequestHistory.value = emptyList()
            return
        }
        loginHistoryJob = viewModelScope.launch {
            loginApproval.observeRequestHistoryForOwner(targetUid).collect {
                _selectedLoginRequestHistory.value = it
            }
        }
    }

    fun approveLoginRequest(request: LoginApprovalRequestDto, note: String = "") {
        reviewLoginRequestInternal(request, LoginApprovalStatus.APPROVED, note)
    }

    fun rejectLoginRequest(request: LoginApprovalRequestDto, note: String) {
        reviewLoginRequestInternal(request, LoginApprovalStatus.REJECTED, note)
    }

    fun revokeLoginApproval(request: LoginApprovalRequestDto, note: String) {
        reviewLoginRequestInternal(request, LoginApprovalStatus.REVOKED, note)
    }

    private fun reviewLoginRequestInternal(
        request: LoginApprovalRequestDto,
        newStatus: LoginApprovalStatus,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            loginApproval.reviewLoginRequest(request, newStatus, note)
                .onSuccess {
                    val label = request.displayName.ifBlank { request.email }
                    _statusMessage.value = when (newStatus) {
                        LoginApprovalStatus.APPROVED -> "تمت الموافقة على دخول $label إلى Sham AI."
                        LoginApprovalStatus.REJECTED -> "تم رفض طلب دخول $label."
                        LoginApprovalStatus.REVOKED -> "تم إلغاء موافقة دخول $label وحظر وصوله فوراً دون حذف بياناته."
                        LoginApprovalStatus.PENDING -> "تم تحديث الطلب."
                    }
                }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }
}
