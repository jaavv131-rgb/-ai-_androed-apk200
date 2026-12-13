package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SyncedContactEntity
import com.example.data.remote.AppAnnouncementDto
import com.example.data.remote.BannedUserDto
import com.example.data.remote.BlockRecordDto
import com.example.data.remote.ChatDirectoryProfileDto
import com.example.data.remote.ShamChatMessageDto
import com.example.data.remote.ShamChatThreadDto
import com.example.data.remote.ShamSearchMode
import com.example.data.remote.ShamStatusDto
import com.example.data.remote.SupportReplyDto
import com.example.data.remote.SupportTicketDto
import com.example.data.remote.UserContactDto
import com.example.data.remote.UserProfileDto
import com.example.data.remote.UserReportDto
import com.example.di.ShamContainer
import com.example.service.ShamNotificationHelper
import com.example.utils.DocumentProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class PendingChatMedia(
    val messageType: String, // image | video_preview | file
    val displayName: String,
    val base64Data: String?,
    val extraText: String = ""
)

class ShamCommunityViewModel(
    private val container: ShamContainer,
    val currentUserId: String?
) : ViewModel() {

    private val repo = container.shamChatRepository
    private val contactsRepo = container.shamContactsRepository
    private val userSyncRepo = container.firestoreSyncRepository
    private val settingsStore = container.settingsStore
    private val dao = container.dao
    private val context = container.appContext

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _myUserProfile = MutableStateFlow<UserProfileDto?>(null)
    val myUserProfile: StateFlow<UserProfileDto?> = _myUserProfile.asStateFlow()

    private val _myProfile = MutableStateFlow<ChatDirectoryProfileDto?>(null)
    val myProfile: StateFlow<ChatDirectoryProfileDto?> = _myProfile.asStateFlow()

    private val _savedContacts = MutableStateFlow<List<UserContactDto>>(emptyList())
    val savedContacts: StateFlow<List<UserContactDto>> = _savedContacts.asStateFlow()

    private val _syncedContacts = MutableStateFlow<List<SyncedContactEntity>>(emptyList())
    val syncedContacts: StateFlow<List<SyncedContactEntity>> = _syncedContacts.asStateFlow()

    private val _hideNotificationPreview = MutableStateFlow(false)
    val hideNotificationPreview: StateFlow<Boolean> = _hideNotificationPreview.asStateFlow()

    // User Search Engine State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchMode = MutableStateFlow(ShamSearchMode.AUTO)
    val searchMode: StateFlow<ShamSearchMode> = _searchMode.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ChatDirectoryProfileDto>>(emptyList())
    val searchResults: StateFlow<List<ChatDirectoryProfileDto>> = _searchResults.asStateFlow()

    private val _isSearchingUsers = MutableStateFlow(false)
    val isSearchingUsers: StateFlow<Boolean> = _isSearchingUsers.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _blocks = MutableStateFlow<List<BlockRecordDto>>(emptyList())
    val blocks: StateFlow<List<BlockRecordDto>> = _blocks.asStateFlow()

    private val _chats = MutableStateFlow<List<ShamChatThreadDto>>(emptyList())
    val chats: StateFlow<List<ShamChatThreadDto>> = _chats.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeMessages = MutableStateFlow<List<ShamChatMessageDto>>(emptyList())
    val activeMessages: StateFlow<List<ShamChatMessageDto>> = _activeMessages.asStateFlow()

    private val _activePeerProfile = MutableStateFlow<ChatDirectoryProfileDto?>(null)
    val activePeerProfile: StateFlow<ChatDirectoryProfileDto?> = _activePeerProfile.asStateFlow()

    private val _pendingMedia = MutableStateFlow<PendingChatMedia?>(null)
    val pendingMedia: StateFlow<PendingChatMedia?> = _pendingMedia.asStateFlow()

    private val _myStatuses = MutableStateFlow<List<ShamStatusDto>>(emptyList())
    val myStatuses: StateFlow<List<ShamStatusDto>> = _myStatuses.asStateFlow()

    private val _sharedStatuses = MutableStateFlow<List<ShamStatusDto>>(emptyList())
    val sharedStatuses: StateFlow<List<ShamStatusDto>> = _sharedStatuses.asStateFlow()

    private val _myReports = MutableStateFlow<List<UserReportDto>>(emptyList())
    val myReports: StateFlow<List<UserReportDto>> = _myReports.asStateFlow()

    private val _mySupportTickets = MutableStateFlow<List<SupportTicketDto>>(emptyList())
    val mySupportTickets: StateFlow<List<SupportTicketDto>> = _mySupportTickets.asStateFlow()

    private val _activeTicketReplies = MutableStateFlow<List<SupportReplyDto>>(emptyList())
    val activeTicketReplies: StateFlow<List<SupportReplyDto>> = _activeTicketReplies.asStateFlow()

    private val _announcements = MutableStateFlow<List<AppAnnouncementDto>>(emptyList())
    val announcements: StateFlow<List<AppAnnouncementDto>> = _announcements.asStateFlow()

    // Admin Dashboard state
    private val _adminUsers = MutableStateFlow<List<UserProfileDto>>(emptyList())
    val adminUsers: StateFlow<List<UserProfileDto>> = _adminUsers.asStateFlow()

    private val _adminBannedUsers = MutableStateFlow<List<BannedUserDto>>(emptyList())
    val adminBannedUsers: StateFlow<List<BannedUserDto>> = _adminBannedUsers.asStateFlow()

    private val _adminReports = MutableStateFlow<List<UserReportDto>>(emptyList())
    val adminReports: StateFlow<List<UserReportDto>> = _adminReports.asStateFlow()

    private val _adminTickets = MutableStateFlow<List<SupportTicketDto>>(emptyList())
    val adminTickets: StateFlow<List<SupportTicketDto>> = _adminTickets.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var messagesJob: Job? = null
    private var ticketRepliesJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow
                .map { it.hideNotificationPreview }
                .distinctUntilChanged()
                .collect { _hideNotificationPreview.value = it }
        }
        viewModelScope.launch {
            dao.observeSyncedContacts().collect { _syncedContacts.value = it }
        }
        if (currentUserId != null) {
            bootstrapCommunitySession(currentUserId)
        }
    }

    private fun bootstrapCommunitySession(uid: String) {
        viewModelScope.launch {
            contactsRepo.ensureProfileAndDirectoryBootstrapped()
            repo.cleanupExpiredOwnerStatuses()
            _isAdmin.value = repo.checkIsAdmin()
            ShamNotificationHelper.syncFcmTokenIfSignedIn(context)
            ShamNotificationHelper.scheduleBackgroundSync(context)
        }
        viewModelScope.launch {
            userSyncRepo.observeProfile(uid)
                .catch { /* Safely ignore transient error */ }
                .collect { _myUserProfile.value = it }
        }
        viewModelScope.launch { repo.observeMyDirectoryProfile().collect { _myProfile.value = it } }
        viewModelScope.launch { contactsRepo.observeMySavedContacts().collect { _savedContacts.value = it } }
        viewModelScope.launch { repo.observeMyBlocks().collect { _blocks.value = it } }
        viewModelScope.launch { repo.observeMyChats().collect { _chats.value = it } }
        viewModelScope.launch { repo.observeMyStatuses().collect { _myStatuses.value = it } }
        viewModelScope.launch { repo.observeSharedStatuses().collect { _sharedStatuses.value = it } }
        viewModelScope.launch { repo.observeMyReports().collect { _myReports.value = it } }
        viewModelScope.launch { repo.observeMySupportTickets().collect { _mySupportTickets.value = it } }
        viewModelScope.launch { repo.observeAnnouncements().collect { _announcements.value = it } }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    // --- User Search Engine ---
    fun onUserSearchQueryChanged(query: String) {
        _searchQuery.value = query
        _searchError.value = null
        searchDebounceJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _isSearchingUsers.value = false
            return
        }
        searchDebounceJob = viewModelScope.launch {
            delay(380L)
            performUserSearch(query)
        }
    }

    fun onSearchModeChanged(mode: ShamSearchMode) {
        _searchMode.value = mode
        if (_searchQuery.value.trim().length >= 2) {
            performUserSearch(_searchQuery.value)
        }
    }

    fun performUserSearch(queryOverride: String? = null) {
        val q = (queryOverride ?: _searchQuery.value).trim()
        if (q.length < 2) {
            _searchResults.value = emptyList()
            _searchError.value = "أدخل حرفين على الأقل للبحث."
            return
        }
        viewModelScope.launch {
            _isSearchingUsers.value = true
            _searchError.value = null
            val savedSet = _savedContacts.value.map { it.contactUid }.toSet()
            val blockedSet = _blocks.value.map { it.blockedUid }.toSet()
            contactsRepo.searchShamUsers(
                rawQuery = q,
                mode = _searchMode.value,
                savedContactUids = savedSet,
                blockedUids = blockedSet,
                defaultCountryCode = _myUserProfile.value?.phoneCountryCode ?: "+963"
            ).onSuccess { list ->
                _searchResults.value = list
            }.onFailure { err ->
                _searchResults.value = emptyList()
                _searchError.value = err.localizedMessage ?: "تعذر إجراء البحث."
            }
            _isSearchingUsers.value = false
        }
    }

    fun clearUserSearch() {
        searchDebounceJob?.cancel()
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _searchError.value = null
    }

    // --- Contacts & Unverified Phone Management ---
    fun addContactToDirectory(peer: ChatDirectoryProfileDto) {
        viewModelScope.launch {
            contactsRepo.addSavedContact(peer, source = "search")
                .onSuccess { _statusBanner.value = "تمت إضافة ${peer.displayName} إلى جهات اتصال Sham Chat." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun removeSavedContact(contactUid: String) {
        viewModelScope.launch {
            contactsRepo.removeSavedContact(contactUid)
                .onSuccess { _statusBanner.value = "تمت إزالة جهة الاتصال." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun syncContactsWithDevice(defaultCountryCode: String = "+963") {
        viewModelScope.launch {
            _isBusy.value = true
            contactsRepo.syncDeviceContacts(defaultCountryCode, dao)
                .onSuccess { matched ->
                    _statusBanner.value = "تمت مزامنة جهات الاتصال بنجاح. تم العثور على $matched حساباً مسجلاً على Sham Chat."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "تعذر مزامنة جهات الاتصال."
                }
            _isBusy.value = false
        }
    }

    fun disableContactsSyncAndDelete() {
        viewModelScope.launch {
            _isBusy.value = true
            contactsRepo.disableContactsSyncAndDelete(dao)
                .onSuccess {
                    _statusBanner.value = "تم إيقاف مزامنة جهات الاتصال وحذف جميع بيانات المزامنة من الجهاز والسحابة."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun saveMyPhone(countryCode: String, rawLocalPhone: String, searchableByPhone: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            contactsRepo.saveMyPhoneNumber(countryCode, rawLocalPhone, searchableByPhone)
                .onSuccess { normalized ->
                    _statusBanner.value = "تم حفظ رقم الهاتف ($normalized) بحالة (غير موثّق)."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun deleteMyPhone() {
        viewModelScope.launch {
            _isBusy.value = true
            contactsRepo.deleteMyPhoneNumber()
                .onSuccess { _statusBanner.value = "تم حذف رقم الهاتف وإزالته من فهرس البحث." }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun updateMyProfileInfo(displayName: String, bio: String) {
        viewModelScope.launch {
            _isBusy.value = true
            contactsRepo.updateDisplayNameAndBio(displayName, bio)
                .onSuccess { _statusBanner.value = "تم تحديث الاسم والنبذة الشخصية." }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun setHideNotificationPreview(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setHideNotificationPreview(enabled)
            _hideNotificationPreview.value = enabled
        }
    }

    // --- Chats ---
    fun openChat(chatId: String) {
        _activeChatId.value = chatId
        messagesJob?.cancel()
        val chat = _chats.value.firstOrNull { it.id == chatId }
        val peerUid = if (chat?.chatType == "direct") {
            chat.participantIds.firstOrNull { it != currentUserId }
        } else null
        if (peerUid != null) {
            viewModelScope.launch { _activePeerProfile.value = repo.getPeerDirectoryProfile(peerUid) }
        } else {
            _activePeerProfile.value = null
        }

        messagesJob = viewModelScope.launch {
            repo.observeChatMessages(chatId).collect { msgs ->
                _activeMessages.value = msgs
                repo.markMessagesDeliveredAndRead(chatId, msgs)
            }
        }
    }

    fun closeActiveChat() {
        messagesJob?.cancel()
        _activeChatId.value = null
        _activeMessages.value = emptyList()
        _activePeerProfile.value = null
        _pendingMedia.value = null
    }

    fun startChatWithUser(peer: ChatDirectoryProfileDto) {
        if (_blocks.value.any { it.blockedUid == peer.userId }) {
            _statusBanner.value = "هذا الحساب في قائمة الحظر الخاصة بك. قم بإلغاء الحظر أولاً لمراسلته."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repo.startOrGetDirectChat(peer.userId, peer.displayName)
                .onSuccess { chatId -> openChat(chatId) }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun startChatWithSavedContact(contactUid: String, displayName: String) {
        if (_blocks.value.any { it.blockedUid == contactUid }) {
            _statusBanner.value = "هذا الحساب في قائمة الحظر الخاصة بك."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repo.startOrGetDirectChat(contactUid, displayName)
                .onSuccess { chatId -> openChat(chatId) }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun startDirectChatByEmail(email: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _statusBanner.value = null
            repo.findUserByEmail(email).onSuccess { (peerUid, peerName) ->
                val blocked = _blocks.value.any { it.blockedUid == peerUid }
                if (blocked) {
                    _statusBanner.value = "هذا الحساب في قائمة الحظر الخاصة بك. قم بإلغاء الحظر أولاً لمراسلته."
                } else {
                    repo.startOrGetDirectChat(peerUid, peerName)
                        .onSuccess { chatId -> openChat(chatId) }
                        .onFailure { _statusBanner.value = it.localizedMessage }
                }
            }.onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun createGroupChatWithMembers(
        title: String,
        selectedMembers: List<Pair<String, String>>,
        extraCommaSeparatedEmails: String = ""
    ) {
        if (title.isBlank()) {
            _statusBanner.value = "أدخل اسم المجموعة أولاً."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val resolved = selectedMembers.toMutableList()
            val extraEmails = extraCommaSeparatedEmails
                .split(",", "،", "\n")
                .map { it.trim() }
                .filter { it.contains("@") }
            extraEmails.forEach { email ->
                repo.findUserByEmail(email).onSuccess { resolved.add(it) }
            }
            val unique = resolved.distinctBy { it.first }
            if (unique.isEmpty()) {
                _statusBanner.value = "اختر عضواً واحداً على الأقل من جهات الاتصال أو بالبريد الإلكتروني."
            } else {
                repo.createGroupChat(title, unique)
                    .onSuccess { chatId -> openChat(chatId) }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }
            _isBusy.value = false
        }
    }

    fun createGroupChat(title: String, commaSeparatedEmails: String) {
        createGroupChatWithMembers(title, emptyList(), commaSeparatedEmails)
    }

    fun prepareImageAttachment(uri: Uri, name: String = "صورة") {
        viewModelScope.launch {
            _isBusy.value = true
            repo.compressUriToBase64Image(uri)
                .onSuccess { b64 ->
                    _pendingMedia.value = PendingChatMedia("image", name, b64)
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun prepareVideoAttachment(uri: Uri, name: String = "فيديو") {
        viewModelScope.launch {
            _isBusy.value = true
            repo.compressVideoPreviewToBase64(uri)
                .onSuccess { b64 ->
                    _pendingMedia.value = PendingChatMedia("video_preview", name, b64)
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun prepareFileAttachment(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            DocumentProcessor.readDocumentFromUri(context, uri)
                .onSuccess { doc ->
                    _pendingMedia.value = PendingChatMedia(
                        messageType = "file",
                        displayName = doc.fileName,
                        base64Data = null,
                        extraText = doc.extractedText.take(1200)
                    )
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun clearPendingMedia() {
        _pendingMedia.value = null
    }

    fun sendMessage(
        text: String,
        replyTo: ShamChatMessageDto? = null
    ) {
        val chatId = _activeChatId.value ?: return
        val media = _pendingMedia.value
        if (text.isBlank() && media == null) return
        val msgType = media?.messageType ?: "text"
        val finalText = when {
            text.isNotBlank() -> text
            media?.extraText?.isNotBlank() == true -> "${media.displayName}\n${media.extraText}"
            media != null -> media.displayName
            else -> ""
        }
        viewModelScope.launch {
            _pendingMedia.value = null
            repo.sendChatMessage(
                chatId = chatId,
                messageType = msgType,
                text = finalText,
                mediaData = media?.base64Data,
                mediaName = media?.displayName,
                replyToMessageId = replyTo?.id,
                replyToPreview = replyTo?.text?.take(120)
            ).onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun editMessage(messageId: String, newText: String) {
        val chatId = _activeChatId.value ?: return
        if (newText.isBlank()) return
        viewModelScope.launch {
            repo.editMessage(chatId, messageId, newText)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteMessageForEveryone(messageId: String) {
        val chatId = _activeChatId.value ?: return
        viewModelScope.launch {
            repo.deleteMessageForEveryone(chatId, messageId)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleReaction(msg: ShamChatMessageDto, code: String) {
        val chatId = _activeChatId.value ?: return
        viewModelScope.launch {
            repo.toggleMessageReaction(chatId, msg.id, msg.reactions, code)
        }
    }

    fun forwardMessageToChat(targetChatId: String, msg: ShamChatMessageDto) {
        viewModelScope.launch {
            repo.sendChatMessage(
                chatId = targetChatId,
                messageType = msg.messageType,
                text = msg.text,
                mediaData = msg.mediaData,
                mediaName = msg.mediaName,
                forwardedFrom = msg.senderName
            ).onSuccess {
                _statusBanner.value = "تمت إعادة توجيه الرسالة."
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun togglePin(chat: ShamChatThreadDto) {
        viewModelScope.launch { repo.togglePinChat(chat) }
    }

    fun toggleArchive(chat: ShamChatThreadDto) {
        viewModelScope.launch { repo.toggleArchiveChat(chat) }
    }

    fun blockUserSilently(peerUid: String, peerName: String) {
        viewModelScope.launch {
            repo.blockUser(peerUid, peerName)
                .onSuccess {
                    closeActiveChat()
                    _statusBanner.value = "تم حظر $peerName بصمت. لن يتلقى أي إشعار ولن يتمكن من مراسلتك."
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun unblockUser(peerUid: String) {
        viewModelScope.launch {
            repo.unblockUser(peerUid)
                .onSuccess { _statusBanner.value = "تم إلغاء الحظر." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updatePrivacy(
        lastSeen: String,
        photo: String,
        status: String,
        whoCanMessage: String,
        whoCanAddToGroups: String,
        whoCanFindMe: String = "all",
        searchableByName: Boolean = true,
        searchableByPhone: Boolean = false,
        searchableByEmail: Boolean = true,
        hideNotificationPreview: Boolean = _hideNotificationPreview.value
    ) {
        viewModelScope.launch {
            settingsStore.setHideNotificationPreview(hideNotificationPreview)
            _hideNotificationPreview.value = hideNotificationPreview
            contactsRepo.updatePrivacySettings(
                lastSeenVisibility = lastSeen,
                photoVisibility = photo,
                statusVisibility = status,
                whoCanMessage = whoCanMessage,
                whoCanAddToGroups = whoCanAddToGroups,
                whoCanFindMe = whoCanFindMe,
                searchableByName = searchableByName,
                searchableByPhone = searchableByPhone,
                searchableByEmail = searchableByEmail,
                hideNotificationPreview = hideNotificationPreview
            ).onSuccess {
                _statusBanner.value = "تم حفظ إعدادات الخصوصية والبحث."
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun updateAvatarFromUri(uri: Uri) {
        viewModelScope.launch {
            repo.compressUriToBase64Image(uri, maxDim = 480)
                .onSuccess { b64 ->
                    repo.updateChatAvatar(b64)
                        .onSuccess { _statusBanner.value = "تم تحديث الصورة الشخصية." }
                        .onFailure { _statusBanner.value = it.localizedMessage }
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- 24h Statuses ---
    fun availableContactPairs(): List<Pair<String, String>> {
        val uid = currentUserId ?: return emptyList()
        val blocked = _blocks.value.map { it.blockedUid }.toSet()
        val map = linkedMapOf<String, String>()
        _savedContacts.value.forEach { c ->
            if (c.contactUid != uid && c.contactUid !in blocked) {
                map[c.contactUid] = c.displayName.ifBlank { "جهة اتصال" }
            }
        }
        _syncedContacts.value.forEach { s ->
            val mUid = s.matchedUid
            if (!mUid.isNullOrBlank() && mUid != uid && mUid !in blocked && !map.containsKey(mUid)) {
                map[mUid] = s.matchedDisplayName ?: s.displayName
            }
        }
        _chats.value.forEach { chat ->
            chat.participantIds.forEach { pUid ->
                if (pUid != uid && pUid !in blocked && !map.containsKey(pUid)) {
                    map[pUid] = chat.participantNames[pUid] ?: chat.title.ifBlank { "مستخدم" }
                }
            }
        }
        return map.entries.map { it.key to it.value }
    }

    private fun knownContactUids(): List<String> =
        availableContactPairs().map { it.first }

    fun publishTextStatus(caption: String, audienceMode: String, customUids: List<String> = emptyList()) {
        if (caption.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            repo.publishStatus("text", caption, null, audienceMode, knownContactUids(), customUids)
                .onSuccess { _statusBanner.value = "تم نشر الحالة لمدة 24 ساعة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun publishMediaStatus(
        uri: Uri,
        isVideo: Boolean,
        caption: String,
        audienceMode: String,
        customUids: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val compressed = if (isVideo) repo.compressVideoPreviewToBase64(uri) else repo.compressUriToBase64Image(uri)
            compressed.onSuccess { b64 ->
                repo.publishStatus(
                    statusType = if (isVideo) "video_preview" else "image",
                    caption = caption,
                    mediaData = b64,
                    audienceMode = audienceMode,
                    contactUids = knownContactUids(),
                    selectedAudienceUids = customUids
                ).onSuccess { _statusBanner.value = "تم نشر الحالة لمدة 24 ساعة." }
                    .onFailure { _statusBanner.value = it.localizedMessage }
            }.onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun markStatusViewed(statusId: String) {
        val myName = _myProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: _myUserProfile.value?.displayName?.takeIf { it.isNotBlank() }
            ?: "مستخدم شام"
        viewModelScope.launch { repo.markStatusViewed(statusId, myName) }
    }

    fun replyToStatusPrivately(status: ShamStatusDto, replyText: String) {
        if (replyText.isBlank()) return
        viewModelScope.launch {
            repo.startOrGetDirectChat(status.ownerId, status.ownerName)
                .onSuccess { chatId ->
                    repo.sendChatMessage(
                        chatId = chatId,
                        messageType = "text",
                        text = replyText,
                        replyToPreview = "رد على الحالة: ${status.caption.take(60).ifBlank { "وسائط" }}"
                    ).onSuccess {
                        _statusBanner.value = "تم إرسال الرد الخاص إلى ${status.ownerName}."
                    }.onFailure { _statusBanner.value = it.localizedMessage }
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            repo.deleteStatus(statusId)
                .onSuccess { _statusBanner.value = "تم حذف الحالة." }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- Reports & Support ---
    fun submitReport(
        targetType: String,
        targetId: String,
        category: String,
        description: String,
        screenshotUri: Uri?,
        onDone: (String) -> Unit = {}
    ) {
        if (description.trim().length < 3) {
            _statusBanner.value = "اكتب تفاصيل البلاغ أولاً (3 أحرف على الأقل)."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val b64 = if (screenshotUri != null) repo.compressUriToBase64Image(screenshotUri, 840).getOrNull() else null
            repo.submitReport(targetType, targetId, category, description, b64)
                .onSuccess { code ->
                    _statusBanner.value = "تم إرسال البلاغ بنجاح. رمز المتابعة: $code"
                    onDone(code)
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun createSupportTicket(
        category: String,
        subject: String,
        description: String,
        screenshotUri: Uri?,
        onDone: (String) -> Unit = {}
    ) {
        if (subject.trim().length < 2 || description.trim().length < 3) {
            _statusBanner.value = "أدخل عنواناً ووصفاً للمشكلة."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val b64 = if (screenshotUri != null) repo.compressUriToBase64Image(screenshotUri, 840).getOrNull() else null
            repo.createSupportTicket(category, subject, description, b64)
                .onSuccess { code ->
                    _statusBanner.value = "تم فتح تذكرة الدعم بنجاح. رمز التتبع: $code"
                    onDone(code)
                }
                .onFailure { _statusBanner.value = it.localizedMessage }
            _isBusy.value = false
        }
    }

    fun openTicketReplies(ticketId: String) {
        ticketRepliesJob?.cancel()
        ticketRepliesJob = viewModelScope.launch {
            repo.observeTicketReplies(ticketId).collect { _activeTicketReplies.value = it }
        }
    }

    fun sendTicketReply(ticketId: String, body: String, asAdmin: Boolean) {
        if (body.isBlank()) return
        viewModelScope.launch {
            repo.addSupportTicketReply(ticketId, body, asAdmin)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    // --- Admin Panel ---
    fun refreshAdminDashboard() {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.adminFetchAllUsers().onSuccess { _adminUsers.value = it }
                repo.adminFetchBannedUsers().onSuccess { _adminBannedUsers.value = it }
                repo.adminFetchAllReports().onSuccess { _adminReports.value = it }
                repo.adminFetchAllTickets().onSuccess { _adminTickets.value = it }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun adminBanUser(targetUid: String, reason: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repo.adminBanUser(targetUid, reason).onSuccess {
                _statusBanner.value = "تم حظر الحساب من الخدمات المجتمعية."
                refreshAdminDashboard()
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminUnbanUser(targetUid: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repo.adminUnbanUser(targetUid).onSuccess {
                _statusBanner.value = "تم إلغاء حظر الحساب."
                refreshAdminDashboard()
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminUpdateReport(reportId: String, status: String, note: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repo.adminUpdateReportStatus(reportId, status, note).onSuccess {
                _statusBanner.value = "تم تحديث حالة البلاغ."
                refreshAdminDashboard()
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminDeleteReportedContent(targetType: String, targetId: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repo.adminDeleteReportedContent(targetType, targetId).onSuccess {
                _statusBanner.value = "تم حذف المحتوى المخالف."
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminUpdateTicketStatus(ticketId: String, status: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repo.adminUpdateTicketStatus(ticketId, status).onSuccess {
                _statusBanner.value = "تم تحديث حالة التذكرة."
                refreshAdminDashboard()
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun adminPublishAnnouncement(
        title: String,
        body: String,
        kind: String,
        versionName: String?,
        downloadUrl: String?,
        sha256: String?
    ) {
        if (!_isAdmin.value || title.isBlank() || body.isBlank()) return
        viewModelScope.launch {
            repo.adminPublishAnnouncement(title, body, kind, versionName, downloadUrl, sha256).onSuccess {
                _statusBanner.value = "تم نشر الإعلان/التحديث الرسمي لجميع المستخدمين."
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }
}
