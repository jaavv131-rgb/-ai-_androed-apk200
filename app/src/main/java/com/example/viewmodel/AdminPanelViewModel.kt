package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.AdminStatsSummary
import com.example.data.remote.AppAnnouncementDto
import com.example.data.remote.BannedUserDto
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamStatusDto
import com.example.data.remote.SupportTicketDto
import com.example.data.remote.UserReportDto
import com.example.di.ShamContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminPanelViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.adminRepository

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _reports = MutableStateFlow<List<UserReportDto>>(emptyList())
    val reports: StateFlow<List<UserReportDto>> = _reports.asStateFlow()

    private val _tickets = MutableStateFlow<List<SupportTicketDto>>(emptyList())
    val tickets: StateFlow<List<SupportTicketDto>> = _tickets.asStateFlow()

    private val _directoryUsers = MutableStateFlow<List<ChatDirectoryProfileDto>>(emptyList())
    val directoryUsers: StateFlow<List<ChatDirectoryProfileDto>> = _directoryUsers.asStateFlow()

    private val _bannedUsers = MutableStateFlow<List<BannedUserDto>>(emptyList())
    val bannedUsers: StateFlow<List<BannedUserDto>> = _bannedUsers.asStateFlow()

    private val _statuses = MutableStateFlow<List<ShamStatusDto>>(emptyList())
    val statuses: StateFlow<List<ShamStatusDto>> = _statuses.asStateFlow()

    private val _announcements = MutableStateFlow<List<AppAnnouncementDto>>(emptyList())
    val announcements: StateFlow<List<AppAnnouncementDto>> = _announcements.asStateFlow()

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

    init {
        viewModelScope.launch {
            repo.observeIsAdmin(currentUserId).collect { verifiedAdmin ->
                _isAdmin.value = verifiedAdmin
                if (verifiedAdmin) {
                    startAdminStreams()
                } else {
                    stopAdminStreams()
                }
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
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    fun updateReportModeration(reportId: String, status: String, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.updateReportModeration(reportId, status, note)
                .onSuccess { _statusMessage.value = "تم تحديث حالة البلاغ." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun replyToTicketAsAdmin(ticketId: String, body: String, newStatus: String = "answered") {
        if (body.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            repo.sendAdminTicketReply(ticketId, body, newStatus)
                .onSuccess { _statusMessage.value = "تم إرسال رد الإدارة وتحديث التذكرة." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun banUser(targetUid: String, displayName: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.banUser(targetUid, displayName, reason)
                .onSuccess { _statusMessage.value = "تم حظر المستخدم ($displayName) على مستوى النظام." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun unbanUser(targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.unbanUser(targetUid)
                .onSuccess { _statusMessage.value = "تم رفع الحظر عن المستخدم." }
                .onFailure { _statusMessage.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repo.deleteStatusAsAdmin(statusId)
                .onSuccess { _statusMessage.value = "تمت إزالة الحالة من النظام." }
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
                .onSuccess { _statusMessage.value = "تم نشر الإعلان لجميع المستخدمين." }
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
}
